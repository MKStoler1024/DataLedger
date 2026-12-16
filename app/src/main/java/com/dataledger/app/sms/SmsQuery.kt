package com.dataledger.app.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import com.dataledger.app.util.DiagLog
import com.dataledger.app.data.Carrier

/**
 * 发送查询指令。双卡时 subId 非空用对应卡的 SmsManager。
 */
object SmsQuery {
    private const val TAG = "DataLedger"

    fun sendQuery(context: Context, carrier: Carrier, command: String, subId: Int? = null) {
        val sms: SmsManager = when {
            subId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
            subId != null -> {
                @Suppress("DEPRECATION") // API 28–30 没有 createForSubscriptionId
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                context.getSystemService(SmsManager::class.java)
            else -> {
                @Suppress("DEPRECATION") // API 28–30 没有 getSystemService(SmsManager)
                SmsManager.getDefault()
            }
        }
        val sentIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            0,
            Intent("dataledger.SMS_SENT").setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        sms.sendTextMessage(carrier.smsNumber, null, command, sentIntent, null)
        DiagLog.i("Send", "${carrier.displayName} → ${carrier.smsNumber} $command (subId=$subId)")
        runCatching { QueryNotifier.notifyQuerying(context, carrier) }
    }
}
