package com.dataledger.app.sms

/**
 * 长短信（>70 个中文字符）会被拆成多个 PDU 分片，getMessagesFromIntent 返回多条 SmsMessage。
 * 必须按发件人把分片按顺序拼接成完整正文后再解析，否则只会解析到被截断的片段，
 * 并且多个分片各自解析、各自覆盖快照会导致丢数据。
 */
object SmsParts {
    fun concat(parts: List<Pair<String, String>>): Map<String, String> {
        val grouped = LinkedHashMap<String, StringBuilder>()
        for ((sender, body) in parts) {
            val key = sender.trim()
            if (key.isEmpty()) continue
            grouped.getOrPut(key) { StringBuilder() }.append(body)
        }
        return grouped.mapValues { it.value.toString() }
    }
}
