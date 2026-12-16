package com.dataledger.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.util.DiagLog

/** 开机、时间/时区变化、精确闹钟授权变化、应用更新后重排定时查询 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val handled = action in setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
        if (!handled) return
        val appContext = context.applicationContext
        val config = LedgerRepository.get(appContext).state.value.scheduleConfig
        QueryScheduler.apply(appContext, config)
        DiagLog.i("Boot", "$action 重排定时 enabled=${config.enabled} times=${config.times}")
    }
}
