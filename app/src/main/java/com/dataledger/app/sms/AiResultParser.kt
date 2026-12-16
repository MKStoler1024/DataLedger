package com.dataledger.app.sms

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.QuotaItem
import com.dataledger.app.util.MiniJson

/**
 * 把 AI 返回的标准化 JSON 转成 SmsParseResult。
 * 严格校验：数字必须有限且非负；items 必须给出 total/used；无效条目丢弃；
 * 若 AI 输出里没有任何有效数据则返回 null（调用方回退到本地规则解析）。
 *
 * AI 输出约定（与 AiSmsInterpreter 的系统提示一致）：
 * {"phone_number":"...","balance_yuan":1.2,
 *  "items":[{"package_name":"","resource":"","unit":"MB","total":0,"used":0,"is_carryover":false,"is_voice":false}],
 *  "purchase":{"detected":false,"mb":0},"hint":"..."}
 */
object AiResultParser {

    private val phoneRegex = Regex("""^\d{11}$""")

    fun parse(content: String, carrier: Carrier, rawBody: String): SmsParseResult? {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = MiniJson.parse(content.substring(start, end + 1)) as? MiniJson.Obj ?: return null
        val map = root.map

        val items = mutableListOf<QuotaItem>()
        (map["items"] as? MiniJson.Arr)?.items?.forEach { v ->
            val o = (v as? MiniJson.Obj)?.map ?: return@forEach
            val unit = (o["unit"] as? MiniJson.Str)?.value
                ?.takeIf { it == "分钟" || it.equals("MB", ignoreCase = true) } ?: "MB"
            val total = (o["total"] as? MiniJson.Num)?.value?.takeIf { it.isFinite() && it >= 0 } ?: return@forEach
            val used = (o["used"] as? MiniJson.Num)?.value?.takeIf { it.isFinite() && it >= 0 } ?: return@forEach
            items += QuotaItem(
                packageName = (o["package_name"] as? MiniJson.Str)?.value.orEmpty(),
                resource = (o["resource"] as? MiniJson.Str)?.value.orEmpty(),
                unit = unit,
                total = total,
                used = used,
                isCarryover = (o["is_carryover"] as? MiniJson.Bool)?.value ?: false,
                isVoice = ((o["is_voice"] as? MiniJson.Bool)?.value ?: false) || unit == "分钟",
            )
        }

        val phone = (map["phone_number"] as? MiniJson.Str)?.value?.takeIf { phoneRegex.matches(it) }
        val balance = (map["balance_yuan"] as? MiniJson.Num)?.value?.takeIf { it.isFinite() && it >= 0 }
        val purchase = (map["purchase"] as? MiniJson.Obj)?.map
        val purchaseDetected = (purchase?.get("detected") as? MiniJson.Bool)?.value == true
        val purchaseMB = (purchase?.get("mb") as? MiniJson.Num)?.value?.takeIf { it.isFinite() && it > 0 }
        val hasPurchase = purchaseDetected && purchaseMB != null
        val hint = (map["hint"] as? MiniJson.Str)?.value?.trim()?.takeIf { it.isNotEmpty() }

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
        )
    }
}
