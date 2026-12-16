package com.dataledger.app.ledger

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.LedgerState
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.data.RecordKind
import com.dataledger.app.data.UsageCategory
import com.dataledger.app.data.UsageSnapshot
import com.dataledger.app.data.category
import com.dataledger.app.data.isDirectional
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
    val directionalTotalMB: Double = 0.0,
    val directionalUsedMB: Double = 0.0,
    val directionalRemainingMB: Double = 0.0,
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

/** 账本引擎（纯计算）：账期按归零日划分；结转来自短信标记；购买按账期累计 */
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
        val general = data.filter { !it.isDirectional() }
        val directional = data.filter { it.isDirectional() }
        val voice = items.filter { it.category() == UsageCategory.VOICE }
        return QuotaSummary(
            totalMB = general.sumOf { it.total },
            usedMB = general.sumOf { it.used },
            remainingMB = general.sumOf { it.remaining },
            carryoverTotalMB = general.filter { it.isCarryover }.sumOf { it.total },
            carryoverRemainingMB = general.filter { it.isCarryover }.sumOf { it.remaining },
            voiceTotalMinutes = voice.sumOf { it.total },
            voiceUsedMinutes = voice.sumOf { it.used },
            purchaseMB = purchaseMB,
            itemCount = items.size,
            directionalTotalMB = directional.sumOf { it.total },
            directionalUsedMB = directional.sumOf { it.used },
            directionalRemainingMB = directional.sumOf { it.remaining },
        )
    }

    /** 所有运营商仪表盘数据；按 (运营商, subscriptionId) 分组，双卡同运营商不互覆 */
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
