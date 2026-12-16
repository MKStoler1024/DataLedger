package com.dataledger.app.ledger

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.LedgerRecord
import com.dataledger.app.data.LedgerState
import com.dataledger.app.data.PlanConfig
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.data.RecordKind
import com.dataledger.app.data.UsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LedgerEngineTest {

    private val engine = LedgerEngine()

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            set(year, month - 1, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun periodKeyFollowsResetDay() {
        val dec16 = millis(2026, 12, 16)
        assertEquals("2026-12", engine.currentPeriod(dec16, resetDay = 1))
        // 16 日尚未到 20 日归零日 → 仍属 11 月账期
        assertEquals("2026-11", engine.currentPeriod(dec16, resetDay = 20))
        assertEquals("2026-12", engine.currentPeriod(millis(2026, 12, 20, 0), resetDay = 20))
    }

    @Test
    fun summarizesCarryoverAndData() {
        val snapshot = UsageSnapshot(
            id = 1,
            carrier = Carrier.TELECOM,
            phoneNumber = null,
            fetchedAt = millis(2026, 12, 16),
            periodKey = "2026-12",
            items = listOf(
                QuotaItem("5G畅享59元套餐", "手机上网国内流量(09)", "MB", 6224.05, 0.0, true, false),
                QuotaItem("5G畅享59元套餐", "手机上网国内流量(09)", "MB", 10240.0, 0.0, false, false),
                QuotaItem("40G校园通用流量包", "手机上网国内流量(08)", "MB", 40960.0, 23900.98, false, false),
                QuotaItem("5G畅享59元套餐", "国内通话", "分钟", 200.0, 0.0, false, true),
                QuotaItem("校园100分钟超值包", "国内通话", "分钟", 100.0, 1.0, false, true),
            ),
            rawBody = "",
        )
        val s = engine.summarize(snapshot, purchaseMB = 2048.0)
        assertEquals(6224.05 + 10240.0 + 40960.0, s.totalMB, 0.01)
        assertEquals(23900.98, s.usedMB, 0.01)
        assertEquals(6224.05 + 10240.0 + 17059.02, s.remainingMB, 0.01)
        assertEquals(6224.05, s.carryoverTotalMB, 0.01)
        assertEquals(6224.05, s.carryoverRemainingMB, 0.01)
        assertEquals(300.0, s.voiceTotalMinutes, 0.01)
        assertEquals(1.0, s.voiceUsedMinutes, 0.01)
        assertEquals(2048.0, s.purchaseMB, 0.01)
    }

    @Test
    fun purchaseRecordsCountOnlyWithinPeriod() {
        val dec16 = millis(2026, 12, 16)
        val records = listOf(
            LedgerRecord(1, Carrier.TELECOM, millis(2026, 12, 5), RecordKind.PURCHASE, 1024.0, "本月"),
            LedgerRecord(2, Carrier.TELECOM, millis(2026, 11, 20), RecordKind.PURCHASE, 2048.0, "上月"),
            LedgerRecord(3, Carrier.TELECOM, millis(2026, 12, 6), RecordKind.BILL, 50.0, "话费不算购买"),
            LedgerRecord(4, Carrier.MOBILE, millis(2026, 12, 7), RecordKind.PURCHASE, 4096.0, "别家"),
        )
        assertEquals(1024.0, engine.purchaseMBInPeriod(records, Carrier.TELECOM, "2026-12", 1), 0.01)
        dec16 // 仅用于说明账期
    }

    @Test
    fun dashboardMarksStaleSnapshotAsOldPeriod() {
        val snapshot = UsageSnapshot(
            id = 1,
            carrier = Carrier.TELECOM,
            phoneNumber = null,
            fetchedAt = millis(2026, 11, 30),
            periodKey = "2026-11",
            items = listOf(QuotaItem("", "流量", "MB", 1024.0, 100.0, false, false)),
            rawBody = "",
        )
        val state = LedgerState(
            snapshots = listOf(snapshot),
            plans = mapOf(Carrier.TELECOM to PlanConfig(Carrier.TELECOM, resetDay = 1)),
        )
        val dash = engine.dashboard(state, millis(2026, 12, 16))
        val telecom = dash.first { it.carrier == Carrier.TELECOM }
        assertTrue(telecom.isStale)
        assertFalse(dash.first { it.carrier == Carrier.MOBILE }.isStale)
        assertEquals(924.0, telecom.summary.remainingMB, 0.01)
    }
}
