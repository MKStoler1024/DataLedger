package com.dataledger.app.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dataledger.app.data.ScheduleConfig
import com.dataledger.app.data.ScheduleType
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** 定时查询调度：星期过滤 + 固定时间/间隔，AlarmManager 精确闹钟，触发去重 + 定期核对 */
object QueryScheduler {
    private const val REQ_ALARM = 1001
    const val EXTRA_SCHEDULED = "scheduled_time"
    private const val PREFS = "schedule_state"
    private const val KEY_LAST_FIRED = "last_fired"

    private fun alarmIntent(context: Context, scheduled: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context.applicationContext,
            REQ_ALARM,
            Intent(context.applicationContext, AlarmReceiver::class.java)
                .putExtra(EXTRA_SCHEDULED, scheduled),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun apply(context: Context, config: ScheduleConfig, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val wm = WorkManager.getInstance(app)
        val next = if (config.enabled) nextTrigger(config, now) else null
        if (next == null) {
            am.cancel(alarmIntent(app, 0L))
            wm.cancelUniqueWork("schedule_reconcile")
            return
        }
        wm.enqueueUniquePeriodicWork(
            "schedule_reconcile",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ScheduleReconcileWorker>(30, TimeUnit.MINUTES).build(),
        )
        val pending = alarmIntent(app, next)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }

    fun runTestNow(context: Context) {
        WorkManager.getInstance(context.applicationContext).enqueue(
            OneTimeWorkRequestBuilder<ScheduledQueryWorker>()
                .setInputData(workDataOf(ScheduledQueryWorker.KEY_FORCE to true))
                .build()
        )
    }

    /** 同一触发点只处理一次（防止重复投递/时钟回拨） */
    fun claim(context: Context, scheduled: Long): Boolean {
        if (scheduled <= 0L) return true
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_LAST_FIRED, 0L) == scheduled) return false
        prefs.edit().putLong(KEY_LAST_FIRED, scheduled).apply()
        return true
    }

    fun nextTrigger(config: ScheduleConfig, now: Long): Long? {
        if (config.type == ScheduleType.INTERVAL) {
            val interval = config.intervalMinutes.coerceAtLeast(15) * 60_000L
            val start = config.startTimeMs ?: now
            return if (start > now) start else start + ((now - start) / interval + 1) * interval
        }
        if (config.times.isEmpty()) return null
        val days = if (config.daysOfWeek.isEmpty()) (1..7).toSet() else config.daysOfWeek
        var best: Long? = null
        for (t in config.times) {
            val parts = t.split(':')
            val h = parts.getOrNull(0)?.toIntOrNull() ?: continue
            val m = parts.getOrNull(1)?.toIntOrNull() ?: continue
            for (offset in 0..7) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.DAY_OF_YEAR, offset)
                    set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
                    set(Calendar.MINUTE, m.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis <= now) continue
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                val iso = if (dow == Calendar.SUNDAY) 7 else dow - 1
                if (iso !in days) continue
                val ts = cal.timeInMillis
                if (best == null || ts < best) best = ts
                break
            }
        }
        return best
    }
}
