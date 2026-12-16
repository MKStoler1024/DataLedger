package com.dataledger.app.sms

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.ledger.LedgerEngine

/**
 * 后台处理待解析短信：AI（若启用）→ 失败回退本地规则 → 按账期覆盖快照/事件流水。
 * 运行在 WorkManager 的工作线程上，可长时间等待 AI 接口，不会再触发广播 ANR。
 */
class SmsProcessWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val pending = SmsQueue.drain(context)
        if (pending.isEmpty()) return Result.success()

        val repo = LedgerRepository.get(context)
        val engine = LedgerEngine()
        val failed = mutableListOf<PendingSms>()

        for (sms in pending) {
            try {
                val carrier = Carrier.fromSender(sms.sender) ?: continue
                Log.i(TAG, "处理短信: sender=${sms.sender} chars=${sms.body.length}")

                val ai = repo.state.value.aiConfig
                val aiResult = if (ai.enabled) {
                    runCatching { AiSmsInterpreter.interpret(ai, carrier, sms.sender, sms.body) }
                        .getOrNull()
                } else {
                    null
                }
                val parsed = aiResult ?: SmsParser.parse(sms.sender, sms.body) ?: continue
                Log.i(
                    TAG,
                    "解析完成: source=${if (aiResult != null) "AI" else "LOCAL"} items=${parsed.items.size} hint=${!parsed.aiHint.isNullOrBlank()}"
                )

                val resetDay = repo.state.value.plan(parsed.carrier).resetDay
                val periodKey = engine.currentPeriod(sms.receivedAt, resetDay)
                repo.ingestSms(parsed.carrier, parsed, periodKey, sms.receivedAt, sms.subId)

                if (parsed.items.isNotEmpty() && repo.state.value.scheduleConfig.notifyOnComplete) {
                    repo.state.value.snapshots
                        .filter { it.carrier == parsed.carrier }
                        .maxByOrNull { it.fetchedAt }
                        ?.let { QueryNotifier.notifyQueryComplete(context, it) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "处理短信失败，将保留待下次重试", e)
                failed += sms
            }
        }
        if (failed.isNotEmpty()) SmsQueue.enqueue(context, failed)
        return Result.success()
    }

    private companion object {
        const val TAG = "DataLedger"
    }
}
