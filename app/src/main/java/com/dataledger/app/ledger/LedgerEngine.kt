package com.dataledger.app.ledger

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.LedgerState
import com.dataledger.app.data.RecordKind
import com.dataledger.app.data.UsageSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 一个运营商当前账期的汇总 */
data class QuotaSummary(
    val totalMB: Double = 0.0,
    val usedMB: Double = 0.0,
    val remainingMB: Double = 0.0,
    val carryoverTotalMB: Double = 0.0,
    val carryoverRemainingMB: Double = 0.0,
    val voiceTotalMinutes: Double = 0.0,
    val voiceUsedMinutes: Double = 0.0,
    val purchaseMB: Double = 0.0,
    val itemCount: Int = 0,
)

data class CarrierDashboard(
    val carrier: Carrier,
    val snapshot: UsageSnapshot?,
    val summary: QuotaSummary,
    val periodKey: String,
    /** 快照属于上一个账期：展示时标注「上期数据」，提示重新查询 */
    val isStale: Boolean,
)

/**
 * 账本引擎（纯计算，可单测）：
 * - 账期按「归零日」划分：resetDay 之前仍属上一账期，到达归零日自动进入新账期（等价于每月归零）。
 * - 结转识别来自短信里的「(上月结转)」标记，而不是自行猜测。
 * - 套餐外购买来自购买确认短信或手动记录的流水，按账期累计。
 */
class LedgerEngine {

    fun currentPeriod(now: Long, resetDay: Int): String {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        if (cal.get(Calendar.DAY_OF_MONTH) < resetDay) cal.add(Calendar.MONTH, -1)
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date(cal.timeInMillis))
    }

    /** 账期 [start, end) 的毫秒区间：key 月 resetDay 日 00:00 起 */
    fun periodRange(periodKey: String, resetDay: Int): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            time = SimpleDateFormat("yyyy-MM", Locale.US).parse(periodKey) ?: Date(0)
            set(Calendar.DAY_OF_MONTH, resetDay.coerceIn(1, 28))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        return start to cal.timeInMillis
    }

    fun purchaseMBInPeriod(
        records: List<LedgerRecord>,
        carrier: Carrier,
        periodKey: String,
        resetDay: Int,
    ): Double {
        val (start, end) = periodRange(periodKey, resetDay)
        return records
            .filter { it.carrier == carrier && it.kind == RecordKind.PURCHASE && it.timestamp in start until end }
            .sumOf { it.amount }
    }

    fun summarize(snapshot: UsageSnapshot?, purchaseMB: Double): QuotaSummary {
        if (snapshot == null) return QuotaSummary(purchaseMB = purchaseMB)
        val data = snapshot.items.filter { !it.isVoice }
        val voice = snapshot.items.filter { it.isVoice }
        return QuotaSummary(
            totalMB = data.sumOf { it.total },
            usedMB = data.sumOf { it.used },
            remainingMB = data.sumOf { it.remaining },
            carryoverTotalMB = data.filter { it.isCarryover }.sumOf { it.total },
            carryoverRemainingMB = data.filter { it.isCarryover }.sumOf { it.remaining },
            voiceTotalMinutes = voice.sumOf { it.total },
            voiceUsedMinutes = voice.sumOf { it.used },
            purchaseMB = purchaseMB,
            itemCount = snapshot.items.size,
        )
    }

    /** 所有运营商仪表盘数据；快照取该运营商最近一次查询 */
    fun dashboard(state: LedgerState, now: Long): List<CarrierDashboard> =
        Carrier.entries.map { carrier ->
            val plan = state.plan(carrier)
            val periodKey = currentPeriod(now, plan.resetDay)
            val snapshot = state.snapshots.filter { it.carrier == carrier }.maxByOrNull { it.fetchedAt }
            val purchase = purchaseMBInPeriod(state.records, carrier, periodKey, plan.resetDay)
            CarrierDashboard(
                carrier = carrier,
                snapshot = snapshot,
                summary = summarize(snapshot, purchase),
                periodKey = periodKey,
                isStale = snapshot != null && snapshot.periodKey != periodKey,
            )
        }
}
