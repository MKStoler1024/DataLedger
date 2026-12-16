package com.dataledger.app.sms

import android.content.Context
import com.dataledger.app.util.DiagLog
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRepository
import com.dataledger.app.ledger.LedgerEngine

/** 后台解析待处理短信：AI（若启用）→ 回退本地规则 → 落账 + 通知 */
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
                DiagLog.i("Worker", "处理短信 sender=${sms.sender} chars=${sms.body.length} subId=${sms.subId}")
                DiagLog.i("Worker", "正文: ${sms.body.take(500)}")

                val ai = repo.state.value.aiConfig
                if (ai.enabled) DiagLog.i("AI", "开始解析 model=${ai.model} url=${ai.baseUrl}")
                val aiResult = if (ai.enabled) {
                    runCatching { AiSmsInterpreter.interpret(ai, carrier, sms.sender, sms.body) }
                        .getOrNull()
                } else {
                    DiagLog.i("AI", "未启用，使用本地规则")
                    null
                }
                if (ai.enabled && aiResult == null) DiagLog.w("Worker", "AI 无结果，回退本地规则")
                val parsed = aiResult ?: SmsParser.parse(sms.sender, sms.body)
                if (parsed == null) {
                    DiagLog.w("Worker", "解析失败：本地规则不匹配，跳过")
                    continue
                }
                DiagLog.i(
                    "Worker",
                    "解析完成 source=${if (aiResult != null) "AI" else "LOCAL"} items=${parsed.items.size} hint=${!parsed.aiHint.isNullOrBlank()}"
                )

                val resetDay = repo.state.value.plan(parsed.carrier).resetDay
                val periodKey = engine.currentPeriod(sms.receivedAt, resetDay)
                val isShareReply = parsed.isSharedReply || sms.body.contains("共享")
                repo.ingestSms(parsed.carrier, parsed, periodKey, sms.receivedAt, sms.subId, merge = isShareReply)

                // 首轮 AI 解析发现共享流量查询提示 → 按设置自动发第二轮查询（移动 GXLL）
                if (!isShareReply && parsed.shareQueryHint && ai.enabled && ai.autoShareQuery) {
                    val shareCmd = parsed.carrier.shareQuery
                    if (shareCmd != null) {
                        runCatching { SmsQuery.sendQuery(context, parsed.carrier, shareCmd, sms.subId) }
                            .onSuccess { DiagLog.i("Worker", "触发共享流量二次查询 ${parsed.carrier.displayName} $shareCmd (subId=${sms.subId})") }
                            .onFailure { DiagLog.w("Worker", "共享流量二次查询发送失败: ${it.message}") }
                    }
                }

                if (parsed.items.isNotEmpty() && repo.state.value.scheduleConfig.notifyOnComplete) {
                    repo.state.value.snapshots
                        .filter { it.carrier == parsed.carrier }
                        .maxByOrNull { it.fetchedAt }
                        ?.let { QueryNotifier.notifyQueryComplete(context, it) }
                }
            } catch (e: Exception) {
                DiagLog.e("Worker", "处理短信失败，保留待重试", e)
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
