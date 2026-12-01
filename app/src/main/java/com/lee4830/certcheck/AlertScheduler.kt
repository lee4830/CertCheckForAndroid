package com.lee4830.certcheck

import android.content.Context
import androidx.work.*
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object AlertScheduler {
    const val TAG="certificate-alerts"
    fun workName(endpoint: Endpoint) = "expiry-" + MessageDigest.getInstance("SHA-256").digest(endpoint.label.toByteArray()).joinToString("") { "%02x".format(it) }
    fun sync(context: Context, store: LocalStore) {
        AlertNotifications.createChannel(context)
        val manager=WorkManager.getInstance(context)
        if (!store.notificationsEnabled() || !AlertNotifications.allowed(context)) {
            manager.cancelAllWorkByTag(TAG)
            AlertNotifications.cancelAll(context)
            return
        }
        store.favoriteItems().forEach { favorite ->
            if (!favorite.alertsEnabled) cancel(context,favorite.endpoint)
            else {
                val request=PeriodicWorkRequestBuilder<ExpiryWorker>(6,TimeUnit.HOURS)
                    .setInputData(workDataOf("host" to favorite.endpoint.host,"port" to favorite.endpoint.port))
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.MINUTES)
                    .addTag(TAG).build()
                manager.enqueueUniquePeriodicWork(workName(favorite.endpoint),ExistingPeriodicWorkPolicy.KEEP,request)
            }
        }
    }
    fun cancel(context: Context, endpoint: Endpoint) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(endpoint))
        AlertNotifications.cancel(context,endpoint)
    }
}
