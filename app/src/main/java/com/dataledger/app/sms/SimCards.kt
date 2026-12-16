package com.dataledger.app.sms

import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.dataledger.app.data.Carrier

/** 一张物理/逻辑 SIM（双卡时两张） */
data class SimCard(
    val subId: Int,
    val slotIndex: Int,
    val carrier: Carrier?,
    val displayName: String,
    val iccid: String? = null,
)

/**
 * SIM 卡与运营商的自动识别（双卡支持的基础）：
 * - 从 SubscriptionManager 读取卡槽、subId、运营商名与 MCC/MNC；
 * - 号码号段（前 3 位）作为兜底判断（携号转网/虚拟运营商可能不准，以 SIM 信息为准）。
 */
object SimCards {

    fun active(context: Context): List<SimCard> {
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val infos = try {
            sm.activeSubscriptionInfoList ?: emptyList()
        } catch (e: SecurityException) {
            return emptyList()
        }
        return infos.sortedBy { it.simSlotIndex }.map { info ->
            val name = info.carrierName?.toString().orEmpty()
            val carrier = detectFromName(name) ?: detectFromMccMnc(info.mccString, info.mncString)
            SimCard(
                subId = info.subscriptionId,
                slotIndex = info.simSlotIndex,
                carrier = carrier,
                displayName = "SIM ${info.simSlotIndex + 1}" + if (name.isNotBlank()) " · $name" else "",
                iccid = runCatching { info.iccId }.getOrNull(),
            )
        }
    }

    private fun detectFromName(name: String): Carrier? = when {
        name.contains("电信") || name.contains("Telecom", ignoreCase = true) ||
            name.contains("CTEXCEL", ignoreCase = true) -> Carrier.TELECOM
        name.contains("移动") || name.contains("Mobile", ignoreCase = true) ||
            name.contains("CMCC", ignoreCase = true) -> Carrier.MOBILE
        name.contains("联通") || name.contains("Unicom", ignoreCase = true) -> Carrier.UNICOM
        else -> null
    }

    private fun detectFromMccMnc(mcc: String?, mnc: String?): Carrier? {
        if (mcc != "460") return null
        return when (mnc) {
            "00", "02", "04", "07", "08" -> Carrier.MOBILE
            "01", "06", "09", "10" -> Carrier.UNICOM
            "03", "05", "11", "12" -> Carrier.TELECOM
            else -> null
        }
    }

    /** 号段初判（中国大陆）：仅作无 SIM 信息时的兜底 */
    fun fromPhoneNumber(phone: String?): Carrier? {
        val digits = phone?.filter { it.isDigit() }?.takeLast(11) ?: return null
        if (digits.length != 11 || !digits.startsWith("1")) return null
        val p = digits.take(3)
        return when (p) {
            "133", "149", "153", "173", "177", "180", "181", "189", "190", "191", "193", "199" ->
                Carrier.TELECOM
            "134", "135", "136", "137", "138", "139", "147", "150", "151", "152", "157", "158",
            "159", "172", "178", "182", "183", "184", "187", "188", "195", "197", "198" ->
                Carrier.MOBILE
            "130", "131", "132", "145", "146", "155", "156", "166", "167", "175", "176", "185",
            "186", "196" -> Carrier.UNICOM
            else -> null
        }
    }

    /** 本机号码（部分系统/卡槽可能返回 null 或需 READ_PHONE_STATE） */
    fun lineNumber(context: Context): String? {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        return try {
            tm.line1Number
        } catch (e: SecurityException) {
            null
        }
    }

    /** subId → "卡1/卡2" 显示名 */
    fun slotLabel(context: Context, subId: Int?): String? {
        if (subId == null) return null
        val sim = active(context).firstOrNull { it.subId == subId } ?: return "卡"
        return "卡${sim.slotIndex + 1}"
    }

    /**
     * 给「双卡改造前」的旧快照（subId=null）推断归属 SIM：
     * 1) 快照里有手机号 → 与各卡本机号比对（需 READ_PHONE_STATE，部分机型读不到号码）；
     * 2) 该运营商只匹配到一张 SIM → 直接归属它；
     * 3) 否则返回 null（首页归入「未区分」组，绝不丢弃）。
     */
    fun matchSnapshot(context: Context, carrier: Carrier, phoneNumber: String?): Int? {
        val sims = active(context)
        if (sims.isEmpty()) return null
        val lastDigits = phoneNumber?.filter { it.isDigit() }?.takeLast(11)?.takeIf { it.length == 11 }
        if (lastDigits != null) {
            val tm = context.getSystemService(TelephonyManager::class.java)
            for (sim in sims) {
                val number = runCatching {
                    tm?.createForSubscriptionId(sim.subId)?.line1Number
                }.getOrNull()?.filter { it.isDigit() }?.takeLast(11)
                if (number != null && number == lastDigits) return sim.subId
            }
        }
        val sameCarrier = sims.filter { it.carrier == carrier }
        if (sameCarrier.size == 1) return sameCarrier[0].subId
        // 旧版发送走的是 SmsManager.getDefault() → 默认短信 SIM 就是来源
        val defaultSms = runCatching { SubscriptionManager.getDefaultSmsSubscriptionId() }.getOrNull()
        if (defaultSms != null && sims.any { it.subId == defaultSms }) return defaultSms
        // 最后兜底：同运营商第一张卡，否则第一张卡
        return (sameCarrier.firstOrNull() ?: sims.firstOrNull())?.subId
    }
}
