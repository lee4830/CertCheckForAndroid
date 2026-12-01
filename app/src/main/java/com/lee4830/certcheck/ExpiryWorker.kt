package com.lee4830.certcheck

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

class ExpiryWorker(context: Context, parameters: WorkerParameters) : Worker(context,parameters) {
    @Volatile private var inspector: CertificateInspector? = null
    @Volatile private var request: Future<Inspection>? = null
    override fun doWork(): Result {
        val host=inputData.getString("host") ?: return Result.failure()
        val endpoint=Endpoint(host,inputData.getInt("port",443))
        val store=LocalStore.open(applicationContext)
        fun enabled() = !isStopped && store.notificationsEnabled() && store.favoriteItems().any { it.endpoint==endpoint && it.alertsEnabled } && AlertNotifications.allowed(applicationContext)
        if (!enabled()) return Result.success()
        val client=CertificateInspector()
        inspector=client
        val executor=Executors.newSingleThreadExecutor()
        var cached=false
        try {
            if (!enabled()) return Result.success()
            val future=executor.submit<Inspection> { client.inspect(endpoint) }
            request=future
            val result=future.get(15,TimeUnit.SECONDS)
            if (isStopped) return Result.success()
            store.updateFavoriteCertificate(endpoint,result,System.currentTimeMillis())
        } catch (_: Exception) {
            cached=true
        } finally {
            client.cancel()
            request?.cancel(true)
            executor.shutdownNow()
        }
        if (!enabled()) return Result.success()
        val favorite=store.favoriteItems().firstOrNull { it.endpoint==endpoint } ?: return Result.success()
        val result=favorite.inspection ?: return Result.retry()
        val stage=alertStage(result.notAfter) ?: return Result.success()
        store.deliverAlert(endpoint,result,stage) { current ->
            if (isStopped) false else AlertNotifications.post(applicationContext,current,stage,cached)
        }
        return Result.success()
    }
    override fun onStopped() {
        inspector?.cancel()
        request?.cancel(true)
        super.onStopped()
    }
}
