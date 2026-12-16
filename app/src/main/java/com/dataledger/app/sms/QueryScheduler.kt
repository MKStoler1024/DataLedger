package com.dataledger.app.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dataledger.app.data.ScheduleConfig
import java.util.Calendar

/** 定时查询调度：每天多个时间点，AlarmManager 精确闹钟（不可用时降级为普通闹钟） */
object QueryScheduler {
    private const val REQ_ALARM = 1001

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context.applicationContext,
            REQ_ALARM,
            Intent(context.applicationContext, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun apply(context: Context, config: ScheduleConfig, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pending = alarmIntent(app)
        am.cancel(pending)
        if (!config.enabled || config.times.isEmpty()) {
            androidx.work.WorkManager.getInstance(app).cancelUniqueWork("schedule_reconcile")
            return
        }
        // 每 30 分钟核对一次，防止漏触发/被系统清理
        androidx.work.WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            "schedule_reconcile",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            androidx.work.PeriodicWorkRequestBuilder<ScheduleReconcileWorker>(30, java.util.concurrent.TimeUnit.MINUTES).build(),
        )

        val next = nextTrigger(config.times, now) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }

    /** 「立即测试」：完整走一遍 定时 Worker 发查询 → 短信回复 → AI 解析 → 通知 */
    fun runTestNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ScheduledQueryWorker>()
            .setInputData(workDataOf(ScheduledQueryWorker.KEY_FORCE to true))
            .build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }

    fun nextTrigger(times: List<String>, now: Long): Long? {
        var best: Long? = null
        for (t in times) {
            val parts = t.split(':')
            val h = parts.getOrNull(0)?.toIntOrNull() ?: continue
            val m = parts.getOrNull(1)?.toIntOrNull() ?: continue
            val cal = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
                set(Calendar.MINUTE, m.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
            }
            val ts = cal.timeInMillis
            if (best == null || ts < best) best = ts
        }
        return best
    }
}
