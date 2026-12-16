package com.dataledger.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.util.DiagLog

/** 开机自启动：重新应用定时查询配置（WorkManager 持久化任务 + 幂等重排） */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        val config = LedgerRepository.get(appContext).state.value.scheduleConfig
        QueryScheduler.apply(appContext, config)
        DiagLog.i("Boot", "开机自启动 定时查询 enabled=${config.enabled} interval=${config.intervalHours}h")
    }
}
