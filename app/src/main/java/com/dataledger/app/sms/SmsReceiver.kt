package com.dataledger.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.ledger.LedgerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 运营商回复短信 → 解析 → 按账期覆盖快照 + 事件流水。
 * 解析顺序：AI API（已启用且配置完整）→ 失败/未启用则回退本地规则 SmsParser。
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = LedgerRepository.get(context)
                val engine = LedgerEngine()
                val now = System.currentTimeMillis()
                for (msg in messages) {
                    val sender = msg.displayOriginatingAddress ?: continue
                    val body = msg.messageBody ?: continue
                    val carrier = Carrier.fromSender(sender) ?: continue

                    val ai = repo.state.value.aiConfig
                    val parsed = if (ai.enabled) {
                        AiSmsInterpreter.interpret(ai, carrier, sender, body)
                    } else {
                        null
                    } ?: SmsParser.parse(sender, body) ?: continue

                    val resetDay = repo.state.value.plan(parsed.carrier).resetDay
                    val periodKey = engine.currentPeriod(now, resetDay)
                    repo.ingestSms(parsed.carrier, parsed, periodKey, now)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
