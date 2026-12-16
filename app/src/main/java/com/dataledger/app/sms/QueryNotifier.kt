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
import com.dataledger.app.data.UsageSnapshot
import com.dataledger.app.ui.util.formatMB

/** 查询完成后发系统通知（受设置里的「查询完成后系统通知」开关控制） */
object QueryNotifier {
    private const val CHANNEL_ID = "query_complete"
    private const val NOTIFICATION_ID = 1001

    fun notifyQueryComplete(context: Context, snapshot: UsageSnapshot) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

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
