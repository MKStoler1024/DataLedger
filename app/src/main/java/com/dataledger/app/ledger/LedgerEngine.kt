package com.dataledger.app.ledger

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.LedgerState
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.data.RecordKind
import com.dataledger.app.data.UsageCategory
import com.dataledger.app.data.UsageSnapshot
import com.dataledger.app.data.category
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
    /** 来源 SIM 的 subscriptionId（双卡时同一运营商会出现多张卡） */
    val simSubId: Int? = null,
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
        return summarizeItems(snapshot.items, purchaseMB)
    }

    /** 对任意条目集合做汇总（首页分类筛选用） */
    fun summarizeItems(items: List<QuotaItem>, purchaseMB: Double = 0.0): QuotaSummary {
        val data = items.filter { !it.isVoice && it.category() == UsageCategory.DATA }
        val voice = items.filter { it.category() == UsageCategory.VOICE }
        return QuotaSummary(
            totalMB = data.sumOf { it.total },
            usedMB = data.sumOf { it.used },
            remainingMB = data.sumOf { it.remaining },
            carryoverTotalMB = data.filter { it.isCarryover }.sumOf { it.total },
            carryoverRemainingMB = data.filter { it.isCarryover }.sumOf { it.remaining },
            voiceTotalMinutes = voice.sumOf { it.total },
            voiceUsedMinutes = voice.sumOf { it.used },
            purchaseMB = purchaseMB,
            itemCount = items.size,
        )
    }

    /**
     * 所有运营商仪表盘数据；按 (运营商, subscriptionId) 分组，双卡同一运营商不会互相覆盖。
     * 无快照的运营商仍返回一条 snapshot=null 的占位（调用方自行过滤）。
     */
    fun dashboard(state: LedgerState, now: Long): List<CarrierDashboard> =
        Carrier.entries.flatMap { carrier ->
            val plan = state.plan(carrier)
            val periodKey = currentPeriod(now, plan.resetDay)
            val purchase = purchaseMBInPeriod(state.records, carrier, periodKey, plan.resetDay)
            val groups = state.snapshots.filter { it.carrier == carrier }.groupBy { it.subId }
            if (groups.isEmpty()) {
                listOf(
                    CarrierDashboard(
                        carrier = carrier,
                        snapshot = null,
                        summary = QuotaSummary(purchaseMB = purchase),
                        periodKey = periodKey,
                        isStale = false,
                    )
                )
            } else {
                groups.map { (subId, list) ->
                    val snapshot = list.maxByOrNull { it.fetchedAt }
                    CarrierDashboard(
                        carrier = carrier,
                        snapshot = snapshot,
                        summary = summarize(snapshot, purchase),
                        periodKey = periodKey,
                        isStale = snapshot != null && snapshot.periodKey != periodKey,
                        simSubId = subId,
                    )
                }
            }
        }
}
