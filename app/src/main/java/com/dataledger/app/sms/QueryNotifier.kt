package com.dataledger.app.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.dataledger.app.MainActivity
import com.dataledger.app.R
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.UsageSnapshot
import com.dataledger.app.ui.util.formatMB

/** 查询完成后发系统通知（受设置里的「查询完成后系统通知」开关控制） */
object QueryNotifier {
    private const val CHANNEL_ID = "query_complete"
    private const val CHANNEL_LIVE = "query_live"
    private const val NOTIFICATION_ID = 1001
    private const val NOTIFICATION_LIVE = 1002

    private fun notificationsAllowed(context: Context, nm: android.app.NotificationManager): Boolean {
        if (!nm.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return true
    }

    /** 查询进行中：常驻通知（ColorOS 流体云会展示实时活动） */
    fun notifyQuerying(context: Context, carrier: Carrier) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!notificationsAllowed(context, nm)) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_LIVE, "查询进行中", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_stat_query)
            .setContentTitle("正在查询${carrier.displayName}")
            .setContentText("等待运营商回复…")
            .setOngoing(true)
            .setProgress(0, 0, true)
            .build()
        nm.notify(NOTIFICATION_LIVE, notification)
    }

    fun cancelQuerying(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_LIVE)
    }

    fun notifyQueryComplete(context: Context, snapshot: UsageSnapshot) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        cancelQuerying(context)
        if (!notificationsAllowed(context, nm)) return

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "查询完成提醒", NotificationManager.IMPORTANCE_DEFAULT)
        )

        val data = snapshot.items.filter { !it.isVoice }
        val remaining = data.sumOf { it.remaining }
        val carryover = data.filter { it.isCarryover }.sumOf { it.remaining }
        val text = buildString {
            append("剩余 ${formatMB(remaining)}")
            if (carryover > 0) append("，含结转 ${formatMB(carryover)}")
            snapshot.aiHint?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_query)
            .setContentTitle("${snapshot.carrier.displayName} 查询完成")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(NOTIFICATION_ID, notification)
    }
}
