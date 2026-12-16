package com.dataledger.app.sms

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.util.MiniJson

/**
 * AI 标准化 JSON → SmsParseResult。严格校验：数字非负有限，无效条目丢弃，全无效返回 null。
 * 输出约定：{"phone_number","balance_yuan","items":[{package_name,resource,unit,total,used,is_carryover,is_voice}],"purchase":{detected,mb},"hint"}
 */
object AiResultParser {

    private val phoneRegex = Regex("""^\d{11}$""")

    private fun number(v: MiniJson.Value?): Double? = when (v) {
        is MiniJson.Num -> v.value.takeIf { it.isFinite() }
        is MiniJson.Str -> v.value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    private fun str(v: MiniJson.Value?): String? = (v as? MiniJson.Str)?.value

    private fun bool(v: MiniJson.Value?): Boolean = (v as? MiniJson.Bool)?.value ?: false

    fun parse(content: String, carrier: Carrier, rawBody: String): SmsParseResult? {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = MiniJson.parse(content.substring(start, end + 1)) as? MiniJson.Obj ?: return null
        val map = root.map

        val items = mutableListOf<QuotaItem>()
        (map["items"] as? MiniJson.Arr)?.items?.forEach { v ->
            val o = (v as? MiniJson.Obj)?.map ?: return@forEach
            val unitRaw = (o["unit"] as? MiniJson.Str)?.value?.trim().orEmpty()
            val isVoice = unitRaw == "分钟"
            val factor = if (!isVoice && unitRaw.equals("GB", true) || unitRaw == "G") 1024.0 else 1.0
            val totalV = number(o["total"])
            val usedV = number(o["used"])
            val remV = number(o["remaining"] ?: o["remaining_mb"] ?: o["remainingMB"])
            val pair: Pair<Double, Double> = when {
                totalV != null -> (totalV * factor) to ((usedV ?: 0.0) * factor)
                remV != null -> (remV * factor) to 0.0
                else -> return@forEach
            }
            val (total, used) = if (totalV == null && usedV != null && remV != null) {
                ((usedV + remV) * factor) to (usedV * factor)
            } else pair
            if (!total.isFinite() || !used.isFinite() || total < 0 || used < 0) return@forEach
            items += QuotaItem(
                packageName = str(o["package_name"] ?: o["packageName"]).orEmpty(),
                resource = str(o["resource"] ?: o["name"]).orEmpty(),
                unit = if (isVoice) "分钟" else "MB",
                total = total,
                used = used,
                isCarryover = bool(o["is_carryover"] ?: o["isCarryover"]),
                isVoice = isVoice || bool(o["is_voice"] ?: o["isVoice"]),
            )
        }

        val phone = str(map["phone_number"] ?: map["phoneNumber"])?.takeIf { phoneRegex.matches(it) }
        val balance = number(map["balance_yuan"] ?: map["balanceYuan"])?.takeIf { it >= 0 }
        val purchase = (map["purchase"] as? MiniJson.Obj)?.map
        val purchaseDetected = bool(purchase?.get("detected"))
        val purchaseMB = number(purchase?.get("mb"))?.takeIf { it > 0 }
        val hasPurchase = purchaseDetected && purchaseMB != null
        val hint = str(map["hint"])?.trim()?.takeIf { it.isNotEmpty() }
        val shareQueryHint = bool(map["share_query_hint"] ?: map["shareQueryHint"])
        val isSharedReply = bool(map["is_shared_reply"] ?: map["isSharedReply"])

        if (items.isEmpty() && balance == null && !hasPurchase) return null
        return SmsParseResult(
            carrier = carrier,
            phoneNumber = phone,
            items = items,
            rawBody = rawBody,
            balanceYuan = balance,
            isPurchaseAck = hasPurchase,
            purchaseMB = if (hasPurchase) purchaseMB else null,
            aiHint = hint,
            shareQueryHint = shareQueryHint,
            isSharedReply = isSharedReply,
        )
    }
}
