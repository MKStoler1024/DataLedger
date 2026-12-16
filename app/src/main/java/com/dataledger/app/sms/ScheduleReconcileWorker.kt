package com.dataledger.app.sms

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dataledger.app.data.LedgerRepository

/** 定期核对并重排闹钟（漏触发、系统清理后的兜底） */
class ScheduleReconcileWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val config = LedgerRepository.get(applicationContext).state.value.scheduleConfig
        if (config.enabled) QueryScheduler.apply(applicationContext, config)
        return Result.success()
    }
}
