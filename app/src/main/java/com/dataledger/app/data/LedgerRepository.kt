package com.dataledger.app.data

import android.content.Context
import com.dataledger.app.sms.SmsParseResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 进程内单例仓库：ViewModel 与 Worker 共用，写操作同步落盘 */
class LedgerRepository private constructor(context: Context) {
    private val store = LedgerStore(context)
    private val lock = Any()
    private val _state = MutableStateFlow(store.load())
    val state: StateFlow<LedgerState> = _state.asStateFlow()

    private fun commit(transform: (LedgerState) -> LedgerState) {
        synchronized(lock) {
            val next = transform(_state.value)
            store.save(next)
            _state.value = next
        }
    }

    /** 短信到达：按运营商+账期+卡覆盖快照；购买/余额记流水 */
    fun ingestSms(
        carrier: Carrier,
        parsed: SmsParseResult,
        periodKey: String,
        now: Long = System.currentTimeMillis(),
        subId: Int? = null,
        merge: Boolean = false,
    ) = commit { s ->
        var snapshots = s.snapshots
        var records = s.records
        var snapshotId = (s.snapshots.maxOfOrNull { it.id } ?: 0L) + 1
        var recordId = (s.records.maxOfOrNull { it.id } ?: 0L) + 1

        if (parsed.items.isNotEmpty()) {
            val existing = snapshots.firstOrNull {
                it.carrier == carrier && it.periodKey == periodKey && it.subId == subId
            }
            val mergedItems = if (merge && existing != null) {
                existing.items.filterNot { it.resource.contains("共享") || it.packageName.contains("共享") } + parsed.items
            } else {
                parsed.items
            }
            snapshots = snapshots.filterNot {
                it.carrier == carrier && it.periodKey == periodKey && it.subId == subId
            } +
                UsageSnapshot(
                    id = existing?.id ?: snapshotId++,
                    carrier = carrier,
                    phoneNumber = parsed.phoneNumber,
                    fetchedAt = now,
                    periodKey = periodKey,
                    items = mergedItems,
                    rawBody = parsed.rawBody,
                    balanceYuan = parsed.balanceYuan,
                    aiHint = parsed.aiHint ?: existing?.aiHint,
                    subId = subId,
                )
        }
        if (parsed.isPurchaseAck && parsed.purchaseMB != null) {
            records = records + LedgerRecord(
                id = recordId++,
                carrier = carrier,
                timestamp = now,
                kind = RecordKind.PURCHASE,
                amount = parsed.purchaseMB,
                note = "短信确认订购",
            )
        }
        if (parsed.items.isEmpty() && parsed.balanceYuan != null) {
            records = records + LedgerRecord(
                id = recordId,
                carrier = carrier,
                timestamp = now,
                kind = RecordKind.BILL,
                amount = parsed.balanceYuan,
                note = "话费余额查询",
            )
        }
        s.copy(snapshots = snapshots, records = records)
    }

    fun addRecord(carrier: Carrier, kind: RecordKind, amount: Double, note: String, timestamp: Long = System.currentTimeMillis(), subId: Int? = null) =
        commit { s ->
            val id = (s.records.maxOfOrNull { it.id } ?: 0L) + 1
            s.copy(records = s.records + LedgerRecord(id, carrier, timestamp, kind, amount, note, subId))
        }

    /** 撤销删除：用原时间戳重新插入（id 重新分配） */
    fun restoreRecord(record: LedgerRecord) = commit { s ->
        val id = (s.records.maxOfOrNull { it.id } ?: 0L) + 1
        s.copy(records = s.records + record.copy(id = id))
    }

    fun deleteRecord(id: Long) = commit { s ->
        s.copy(records = s.records.filterNot { it.id == id })
    }

    fun updatePlan(plan: PlanConfig) = commit { s ->
        s.copy(plans = s.plans + (plan.carrier to plan))
    }

    fun updateAiConfig(config: AiConfig) = commit { s ->
        s.copy(aiConfig = config)
    }

    fun updateUiConfig(config: UiConfig) = commit { s ->
        s.copy(uiConfig = config)
    }

    fun updateScheduleConfig(config: ScheduleConfig) = commit { s ->
        s.copy(scheduleConfig = config)
    }

    /** 旧快照归属迁移：把 subId=null 的快照补上 SIM（若已有同 key 快照则合并：保留较新的，删除旧的） */
    fun updateSnapshotSubId(snapshotId: Long, subId: Int) = commit { s ->
        val target = s.snapshots.firstOrNull { it.id == snapshotId } ?: return@commit s
        val duplicate = s.snapshots.firstOrNull {
            it.id != snapshotId && it.carrier == target.carrier &&
                it.periodKey == target.periodKey && it.subId == subId
        }
        val updated = target.copy(subId = subId)
        val snapshots = s.snapshots.filterNot {
            it.id == snapshotId || (duplicate != null && it.id == duplicate.id)
        } + listOfNotNull(if (duplicate == null || updated.fetchedAt >= duplicate.fetchedAt) updated else duplicate)
        s.copy(snapshots = snapshots)
    }

    companion object {
        @Volatile private var INSTANCE: LedgerRepository? = null

        fun get(context: Context): LedgerRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: LedgerRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
