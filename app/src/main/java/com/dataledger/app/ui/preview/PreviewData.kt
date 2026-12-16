package com.dataledger.app.ui.preview

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.data.UsageSnapshot
import com.dataledger.app.ledger.CarrierDashboard
import com.dataledger.app.ledger.LedgerEngine

/** 预览用样本：与真机电信 108 短信内容一致 */
fun previewCarriers(now: Long = 1_800_000_000_000L): List<CarrierDashboard> {
    val items = listOf(
        QuotaItem("5G畅享59元套餐", "国内通话", "分钟", 200.0, 0.0, false, true),
        QuotaItem("5G畅享59元套餐", "手机上网国内流量(09)", "MB", 6224.05, 0.0, true, false),
        QuotaItem("5G畅享59元套餐", "手机上网国内流量(09)", "MB", 10240.0, 0.0, false, false),
        QuotaItem("100G校园通用流量包", "手机上网国内流量(08)", "MB", 102400.0, 102400.0, false, false),
        QuotaItem("40G校园通用流量包", "手机上网国内流量(08)", "MB", 40960.0, 23900.98, false, false),
        QuotaItem("校园100分钟超值包", "国内通话", "分钟", 100.0, 1.0, false, true),
    )
    val snapshot = UsageSnapshot(
        id = 1,
        carrier = Carrier.TELECOM,
        phoneNumber = "15303651701",
        fetchedAt = now,
        periodKey = "2026-12",
        items = items,
        rawBody = "",
        balanceYuan = 46.8,
    )
    val engine = LedgerEngine()
    val summary = engine.summarize(snapshot, purchaseMB = 0.0)
    return listOf(
        CarrierDashboard(
            carrier = Carrier.TELECOM,
            snapshot = snapshot,
            summary = summary,
            periodKey = "2026-12",
            isStale = false,
        )
    )
}
