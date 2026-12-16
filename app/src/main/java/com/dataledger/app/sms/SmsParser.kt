package com.dataledger.app.sms

import com.dataledger.app.data.Carrier
import com.dataledger.app.data.QuotaItem

/** 一条运营商回复的解析结果（本地规则或 AI 输出都会转成它） */
data class SmsParseResult(
    val carrier: Carrier,
    val phoneNumber: String?,
    val items: List<QuotaItem>,
    val rawBody: String = "",
    val balanceYuan: Double? = null,
    val isPurchaseAck: Boolean = false,
    val purchaseMB: Double? = null,
    /** AI 配文提示；本地规则解析时为 null */
    val aiHint: String? = null,
    /** AI 判断短信中带有「共享流量查询」提示（如移动 CXLL 回复里的 GXLL 提示） */
    val shareQueryHint: Boolean = false,
    /** AI 判断这条短信是共享流量查询（GXLL）的回复 */
    val isSharedReply: Boolean = false,
)

/**
 * 短信解析器（纯 JVM，可单测）。电信 108 示例：
 *   5G畅享59元套餐:国内通话总量200分钟已使用0分钟;
 *   手机上网国内流量(09)总量6224.05MB已使用0.00(上月结转)MB;
 * 规则：带冒号新起套餐名，不带冒号继承上一个；「(上月结转)」标记结转；MB/GB/KB 归一到 MB。
 */
object SmsParser {

    private val phoneRegex = Regex("""号码[:：]?\s*(\d{11})""")
    private val balanceRegex = Regex("""(?:话费余额|账户余额|可用余额|余额)[^\d]{0,8}(\d+(?:\.\d+)?)\s*元""")
    private val purchaseRegex = Regex("""(?:成功订购|订购成功|已为您办理)[^\d]{0,30}?(\d+(?:\.\d+)?)\s*(GB|G|MB|M)""")

    // 电信单条：数据 / 通话。标记「(上月结转)」位于「已使用 X」之后、单位之前。
    private val telecomDataRegex = Regex(
        """总量\s*([\d.]+)\s*(GB|MB|G|M|KB|K)\s*已使用\s*([\d.]+)\s*(?:[（(]([^)）]*)[)）])?\s*(GB|MB|G|M|KB|K)?"""
    )
    private val telecomVoiceRegex = Regex(
        """总量\s*([\d.]+)\s*分钟\s*已使用\s*([\d.]+)\s*(?:[（(]([^)）]*)[)）])?\s*分钟"""
    )

    fun parse(sender: String, body: String): SmsParseResult? {
        val carrier = Carrier.fromSender(sender) ?: return null
        val text = body.replace("\r", "").replace("\n", "").trim()
        val phone = phoneRegex.find(text)?.groupValues?.get(1)
        val balance = balanceRegex.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        val purchase = purchaseRegex.find(text)
        val isPurchaseAck = purchase != null
        val purchaseMB = purchase?.let { toMB(it.groupValues[1].toDouble(), it.groupValues[2]) }

        val items = when (carrier) {
            Carrier.TELECOM -> parseTelecom(text)
            else -> parseGeneric(text)
        }
        if (items.isEmpty() && balance == null && !isPurchaseAck) return null
        return SmsParseResult(
            carrier = carrier,
            phoneNumber = phone,
            items = items,
            rawBody = text,
            balanceYuan = balance,
            isPurchaseAck = isPurchaseAck,
            purchaseMB = purchaseMB,
        )
    }

    /** 电信结构化解析：按分号拆条，维护「当前套餐名」 */
    private fun parseTelecom(text: String): List<QuotaItem> {
        val body = telecomBody(text)
        var currentPackage = ""
        val items = mutableListOf<QuotaItem>()
        for (raw in body.split(';', '；')) {
            val seg = raw.trim().trim('.', '。', ' ')
            if (seg.isEmpty()) continue
            val totalIdx = seg.indexOf("总量")
            if (totalIdx < 0) continue

            val colonIdx = seg.indexOfFirst { it == ':' || it == '：' }
            val hasPackage = colonIdx in 0 until totalIdx
            val packageName: String
            val resource: String
            if (hasPackage) {
                packageName = seg.substring(0, colonIdx).trim()
                resource = seg.substring(colonIdx + 1, totalIdx).trim()
                currentPackage = packageName
            } else {
                packageName = currentPackage
                resource = seg.substring(0, totalIdx).trim()
            }

            val voice = telecomVoiceRegex.find(seg)
            if (voice != null) {
                items += QuotaItem(
                    packageName = packageName,
                    resource = resource.ifEmpty { "国内通话" },
                    unit = "分钟",
                    total = voice.groupValues[1].toDouble(),
                    used = voice.groupValues[2].toDouble(),
                    isCarryover = isCarryoverMarker(voice.groupValues.getOrNull(3)),
                    isVoice = true,
                )
                continue
            }
            val data = telecomDataRegex.find(seg) ?: continue
            val totalUnit = data.groupValues[2].uppercase()
            val usedUnit = data.groupValues.getOrNull(5)?.takeIf { it.isNotEmpty() }?.uppercase() ?: totalUnit
            items += QuotaItem(
                packageName = packageName,
                resource = resource.ifEmpty { "国内流量" },
                unit = "MB",
                total = toMB(data.groupValues[1].toDouble(), totalUnit),
                used = toMB(data.groupValues[3].toDouble(), usedUnit),
                isCarryover = isCarryoverMarker(data.groupValues.getOrNull(4)),
                isVoice = false,
            )
        }
        return items
    }

    /** 取「…如下：」之后的正文，截掉尾部的「如查询更多信息…」 */
    private fun telecomBody(text: String): String {
        val start = text.indexOf("如下")
        var body = if (start >= 0) {
            val tail = text.substring(start)
            val idx = tail.indexOfFirst { it == ':' || it == '：' }
            if (idx >= 0) tail.substring(idx + 1) else tail
        } else text
        val cut = body.indexOf("如查询更多")
        if (cut >= 0) body = body.substring(0, cut)
        return body
    }

    private fun isCarryoverMarker(marker: String?): Boolean =
        marker != null && marker.contains("结转")

    /** 移动/联通：优先「已使用+剩余」合并；否则匹配多段「XX流量剩余N单位」 */
    private fun parseGeneric(text: String): List<QuotaItem> {
        val used = amountNear(text, listOf("已使用", "已用", "使用量"))
        val remaining = amountNear(text, listOf("剩余", "可用", "结余"))
        if (used != null || remaining != null) {
            val usedMB = used ?: 0.0
            val remainingMB = remaining ?: 0.0
            val total = usedMB + remainingMB
            if (total > 0) {
                return listOf(
                    QuotaItem(
                        packageName = "",
                        resource = if (text.contains("共享")) "共享流量" else "套餐合计（查询）",
                        unit = "MB",
                        total = total,
                        used = usedMB,
                        isCarryover = false,
                        isVoice = false,
                    )
                )
            }
        }
        // 中国移动 CXLL 等：只有剩余量，可能有多段（通用/定向）
        val items = mutableListOf<QuotaItem>()
        remainingRegex.findAll(text).forEach { m ->
            val label = m.groupValues[1].trim()
                .removePrefix("本月").removePrefix("您本月").removePrefix("您").trim()
                .ifEmpty { "流量" }
            val mb = toMB(m.groupValues[2].toDouble(), m.groupValues[3].uppercase())
            items += QuotaItem(
                packageName = "",
                resource = label,
                unit = "MB",
                total = mb,
                used = 0.0,
                isCarryover = false,
                isVoice = false,
            )
        }
        return items
    }

    private val remainingRegex = Regex(
        """([\u4e00-\u9fa5]{1,12}?)剩余量?[:：]?\s*([\d.]+)\s*(GB|MB|G|M|KB|K)"""
    )

    private val amountRegex = Regex("""(\d+(?:\.\d+)?)\s*(GB|G|MB|M|KB|K)""")

    private fun amountNear(text: String, keywords: List<String>): Double? {
        for (kw in keywords) {
            val idx = text.indexOf(kw)
            if (idx < 0) continue
            // 只取关键词之后的数值，避免把前一个数字误当成本关键词的值
            val start = idx + kw.length
            val window = text.substring(start, minOf(text.length, start + 40))
            val m = amountRegex.find(window) ?: continue
            return toMB(m.groupValues[1].toDouble(), m.groupValues[2].uppercase())
        }
        return null
    }

    private fun toMB(value: Double, unit: String): Double = when (unit.uppercase()) {
        "GB", "G" -> value * 1024
        "MB", "M" -> value
        "KB", "K" -> value / 1024
        else -> value
    }
}
