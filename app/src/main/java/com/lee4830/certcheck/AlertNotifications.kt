package com.lee4830.certcheck

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AlertNotifications {
    const val CHANNEL = "certificate_expiry"
    fun createChannel(context: Context) {
        manager(context).createNotificationChannel(NotificationChannel(CHANNEL,"인증서 만료 알림",NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "즐겨찾기 인증서 만료 30일·15일·3일 전 알림"
        })
    }
    private fun manager(context: Context) = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return manager(context).areNotificationsEnabled() && manager(context).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    fun cancel(context: Context, endpoint: Endpoint) = manager(context).cancel(endpoint.label,1)
    fun cancelAll(context: Context) = manager(context).cancelAll()
    fun post(context: Context, favorite: Favorite, stage: Int, cached: Boolean): Boolean {
        if (!allowed(context)) return false
        val r=favorite.inspection ?: return false
        val days=calendarDays(r.notAfter)
        val expiry=SimpleDateFormat("yyyy.MM.dd",Locale.KOREA).format(Date(r.notAfter))
        val title="${favorite.title} · ${if (days==0) "오늘 만료" else "만료 ${days}일 전"}"
        val source=if(cached) "재조회 실패 · 저장된 인증서 기준" else "최신 조회 기준"
        val body="${favorite.endpoint.label}\n만료일 $expiry · ${stage}일 구간 알림\n$source"
        val intent=Intent(context,MainActivity::class.java).putExtra("openFavorites",true).apply {
            flags=Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending=PendingIntent.getActivity(context,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return try {
            manager(context).notify(favorite.endpoint.label,1,Notification.Builder(context,CHANNEL)
                .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText("${favorite.endpoint.label} · $expiry 만료")
                .setStyle(Notification.BigTextStyle().bigText(body)).setContentIntent(pending).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_REMINDER).build())
            true
        } catch (_: SecurityException) { false }
    }
}
