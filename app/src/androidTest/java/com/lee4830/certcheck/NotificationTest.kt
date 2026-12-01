package com.lee4830.certcheck

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.*
import androidx.work.testing.TestWorkerBuilder
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class NotificationTest {
    @Test fun acceptingRenewedCertificateClearsObsoleteNotification() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        if(Build.VERSION.SDK_INT>=33) instrumentation.uiAutomation.grantRuntimePermission(context.packageName,"android.permission.POST_NOTIFICATIONS")
        context.getSharedPreferences("certcheck",0).edit().clear().commit()
        val store=LocalStore.open(context)
        val endpoint=Endpoint("renewal.invalid",443)
        store.addFavorite(endpoint);store.setFavoriteAlerts(endpoint,true);store.setNotificationsEnabled(true)
        AlertNotifications.createChannel(context)
        val now=System.currentTimeMillis()
        val old=Inspection(0,now+2*86400000L,"s","i","old","TLS",true,true,null)
        store.updateFavoriteCertificate(endpoint,old,now)
        assertTrue(store.deliverAlert(endpoint,old,3) { AlertNotifications.post(context,it,3,false) })
        val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        var deadline=System.currentTimeMillis()+3000
        while(manager.activeNotifications.none{it.tag==endpoint.label} && System.currentTimeMillis()<deadline) Thread.sleep(50)
        assertTrue(manager.activeNotifications.any{it.tag==endpoint.label})
        store.addHistory(HistoryEntry("renewed",endpoint,now+1,old.copy(fingerprint="new",notAfter=now+90*86400000L),null))
        deadline=System.currentTimeMillis()+3000
        while(manager.activeNotifications.any{it.tag==endpoint.label} && System.currentTimeMillis()<deadline) Thread.sleep(50)
        assertFalse(manager.activeNotifications.any{it.tag==endpoint.label})
        assertTrue(store.favoriteItems().single().sentStages.isEmpty())
        store.setNotificationsEnabled(false);AlertScheduler.sync(context,store)
    }
    @Test fun workerPostsCachedExpiryOnceAndStopsAfterOptOut() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(context.packageName,"android.permission.POST_NOTIFICATIONS")
        val store = LocalStore.open(context)
        context.getSharedPreferences("certcheck",0).edit().clear().commit()
        val endpoint=Endpoint("127.0.0.1",1)
        val end=LocalDate.now().plusDays(15).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        store.addFavorite(endpoint)
        store.setNickname(endpoint,"알림 테스트")
        store.setFavoriteAlerts(endpoint,true)
        store.setNotificationsEnabled(true)
        store.updateFavoriteCertificate(endpoint, Inspection(0,end,"test","test","fixture","TLSv1.3",false,true,"self-signed"),System.currentTimeMillis())
        AlertNotifications.createChannel(context)
        val executor=Executors.newSingleThreadExecutor()
        try {
            val worker=TestWorkerBuilder<ExpiryWorker>(context,executor,inputData=workDataOf("host" to endpoint.host,"port" to endpoint.port)).build()
            assertEquals(ListenableWorker.Result.success(),worker.doWork())
            val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val postedDeadline=System.currentTimeMillis()+3000
            while (manager.activeNotifications.none { it.tag==endpoint.label } && System.currentTimeMillis()<postedDeadline) Thread.sleep(50)
            assertEquals(1,manager.activeNotifications.count { it.tag==endpoint.label })
            assertEquals(setOf(15),store.favoriteItems().single().sentStages)
            assertEquals(ListenableWorker.Result.success(),worker.doWork())
            assertEquals(1,manager.activeNotifications.count { it.tag==endpoint.label })
            store.setFavoriteAlerts(endpoint,false)
            AlertScheduler.cancel(context,endpoint)
            worker.doWork()
            val deadline=System.currentTimeMillis()+3000
            while (manager.activeNotifications.any { it.tag==endpoint.label } && System.currentTimeMillis()<deadline) Thread.sleep(50)
            assertEquals(0,manager.activeNotifications.count { it.tag==endpoint.label })
        } finally {
            store.setNotificationsEnabled(false)
            AlertScheduler.sync(context,store)
            executor.shutdownNow()
        }
    }
    @Test fun schedulerKeepsOnePeriodicRequestAndCancelsItWhenDisabled() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        if (Build.VERSION.SDK_INT>=33) instrumentation.uiAutomation.grantRuntimePermission(context.packageName,"android.permission.POST_NOTIFICATIONS")
        val store=LocalStore.open(context)
        context.getSharedPreferences("certcheck",0).edit().clear().commit()
        val endpoint=Endpoint("schedule-test.invalid",443)
        store.addFavorite(endpoint); store.setFavoriteAlerts(endpoint,true); store.setNotificationsEnabled(true)
        AlertScheduler.sync(context,store)
        AlertScheduler.sync(context,store)
        val manager=WorkManager.getInstance(context)
        val active=manager.getWorkInfosForUniqueWork(AlertScheduler.workName(endpoint)).get(5,TimeUnit.SECONDS).filter { !it.state.isFinished }
        assertEquals(1,active.size)
        store.setNotificationsEnabled(false)
        AlertScheduler.sync(context,store)
        manager.cancelAllWorkByTag(AlertScheduler.TAG).result.get(5,TimeUnit.SECONDS)
        assertTrue(manager.getWorkInfosForUniqueWork(AlertScheduler.workName(endpoint)).get(5,TimeUnit.SECONDS).none { !it.state.isFinished })
    }
}
