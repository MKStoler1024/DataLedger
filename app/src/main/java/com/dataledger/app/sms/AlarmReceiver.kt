package com.dataledger.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.util.DiagLog

/** 闹钟到点：发查询 + 排下一次 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val wake = (app.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "DataLedger:alarm")
        wake.acquire(10_000)
        try {
            val config = LedgerRepository.get(app).state.value.scheduleConfig
            DiagLog.i("Alarm", "定时到点 enabled=${config.enabled} times=${config.times}")
            val request = OneTimeWorkRequestBuilder<ScheduledQueryWorker>()
                .setInputData(workDataOf(ScheduledQueryWorker.KEY_FORCE to true))
                .build()
            WorkManager.getInstance(app).enqueue(request)
            QueryScheduler.apply(app, config)
        } finally {
            if (wake.isHeld) wake.release()
        }
    }
}
