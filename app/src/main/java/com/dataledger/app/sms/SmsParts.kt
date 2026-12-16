package com.dataledger.app.sms

/** 长短信拆成多个 PDU 分片，按发件人拼接后再解析 */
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
