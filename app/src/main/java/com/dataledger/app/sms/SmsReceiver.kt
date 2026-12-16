package com.dataledger.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.dataledger.app.util.DiagLog
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/**
 * 运营商回复短信入口（10001 / 10086 / 10010）。
 * 只做：拼接分片 → 入队 SmsQueue → 入队 WorkManager（广播约 10s 会 ANR，AI 解析不能放这里）。
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return

        val parts = messages.mapNotNull { msg ->
            val sender = msg.displayOriginatingAddress ?: return@mapNotNull null
            val body = msg.messageBody ?: ""
            sender to body
        }
        val bodies = SmsParts.concat(parts)
        if (bodies.isEmpty()) return

        val now = System.currentTimeMillis()
        // 双卡：广播 extras 里的 subscription 即接收该短信的 SIM subscriptionId
        val subId = intent.getIntExtra("subscription", -1).takeIf { it >= 0 }
        val pending = bodies.map { (sender, body) -> PendingSms(sender, body, now, subId) }
        val appContext = context.applicationContext

        SmsQueue.enqueue(appContext, pending)
        DiagLog.i("SMS", "入队 senders=${bodies.keys} totalChars=${bodies.values.sumOf { it.length }}")

        WorkManager.getInstance(appContext).enqueue(
            OneTimeWorkRequestBuilder<SmsProcessWorker>().build()
        )
    }

    private companion object {
        const val TAG = "DataLedger"
    }
}
