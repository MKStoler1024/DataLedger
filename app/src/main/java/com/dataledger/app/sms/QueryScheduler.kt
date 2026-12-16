package com.dataledger.app.sms

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dataledger.app.data.ScheduleConfig
import java.util.concurrent.TimeUnit

/** 管理 PeriodiWork 定时查询任务；开机由 BootReceiver 再调用一次幂等应用配置 */
object QueryScheduler {
    private const val PERIODIC_WORK_NAME = "periodic_sms_query"

    fun apply(context: Context, config: ScheduleConfig) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!config.enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ScheduledQueryWorker>(
            config.intervalHours.toLong(),
            TimeUnit.HOURS,
        ).build()
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** 「立即测试」：完整走一遍 定时 Worker 发查询 → 短信回复 → AI 解析 → 通知 */
    fun runTestNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ScheduledQueryWorker>()
            .setInputData(workDataOf(ScheduledQueryWorker.KEY_FORCE to true))
            .build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }
}
