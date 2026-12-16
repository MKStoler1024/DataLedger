package com.dataledger.app.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import com.dataledger.app.data.Carrier

/**
 * 主动短信查询。指令（公开核实）：
 * - 电信 108 → 10001（套餐余量）；102 → 10001（话费）
 * - 移动 CXLL → 10086；CXHF → 10086
 * - 联通 CXLL → 10010；CXYE → 10010
 *
 * 双卡：subId 非空时使用对应卡的 SmsManager 发送（createForSubscriptionId）。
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
        Log.i(TAG, "查询指令已发送: ${carrier.displayName} → ${carrier.smsNumber} $command (subId=$subId)")
    }
}
