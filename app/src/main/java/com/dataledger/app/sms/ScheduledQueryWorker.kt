package com.dataledger.app.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dataledger.app.data.LedgerRepository

/**
 * 定时短信查询 Worker：向配置的运营商发送查询指令。
 * 回复短信由 SmsReceiver 收下 → SmsProcessWorker 解析 → 入库 → 按开关发通知。
 */
class ScheduledQueryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val repo = LedgerRepository.get(context)
        val config = repo.state.value.scheduleConfig
        val force = inputData.getBoolean(KEY_FORCE, false)
        if (!force && !config.enabled) {
            Log.i(TAG, "定时查询未启用，跳过")
            return Result.success()
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.w(TAG, "缺少 SEND_SMS 权限，无法定时查询")
            return Result.failure()
        }
        return runCatching {
            SmsQuery.sendQuery(context, config.carrier, config.carrier.dataQuery, config.subId)
            Log.i(TAG, "定时查询已发送: ${config.carrier.displayName} ${config.carrier.dataQuery} (subId=${config.subId})")
            Result.success()
        }.getOrElse { e ->
            Log.w(TAG, "定时查询发送失败: ${e.javaClass.simpleName}: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        const val KEY_FORCE = "force"
        private const val TAG = "DataLedger"
    }
}
