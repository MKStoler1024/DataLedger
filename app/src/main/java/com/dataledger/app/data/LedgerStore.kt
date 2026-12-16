package com.dataledger.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** JSON 文件持久化：tmp+rename 写入，损坏回退空账本 */
class LedgerStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "ledger.json")

    @Synchronized
    fun load(): LedgerState {
        if (!file.exists()) return LedgerState()
        return runCatching { decode(JSONObject(file.readText())) }.getOrElse { LedgerState() }
    }

    @Synchronized
    fun save(state: LedgerState) {
        val text = encode(state).toString()
        val tmp = File(file.parentFile, "ledger.json.tmp")
        tmp.writeText(text)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    private fun encode(state: LedgerState): JSONObject {
        val root = JSONObject()
        root.put("snapshots", JSONArray().apply {
            state.snapshots.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("carrier", s.carrier.name)
                    put("phoneNumber", s.phoneNumber ?: JSONObject.NULL)
                    put("fetchedAt", s.fetchedAt)
                    put("periodKey", s.periodKey)
                    put("rawBody", s.rawBody)
                    put("balanceYuan", s.balanceYuan?.let { it } ?: JSONObject.NULL)
                    put("aiHint", s.aiHint ?: JSONObject.NULL)
                    put("subId", s.subId?.let { it } ?: JSONObject.NULL)
                    put("items", JSONArray().apply {
                        s.items.forEach { i ->
                            put(JSONObject().apply {
                                put("packageName", i.packageName)
                                put("resource", i.resource)
                                put("unit", i.unit)
                                put("total", i.total)
                                put("used", i.used)
                                put("isCarryover", i.isCarryover)
                                put("isVoice", i.isVoice)
                            })
                        }
                    })
                })
            }
        })
        root.put("records", JSONArray().apply {
            state.records.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("carrier", r.carrier.name)
                    put("timestamp", r.timestamp)
                    put("kind", r.kind.name)
                    put("amount", r.amount)
                    put("note", r.note)
                    put("subId", r.subId?.let { it } ?: JSONObject.NULL)
                })
            }
        })
        root.put("plans", JSONArray().apply {
            state.plans.values.forEach { p ->
                put(JSONObject().apply {
                    put("carrier", p.carrier.name)
                    put("resetDay", p.resetDay)
                })
            }
        })
        root.put("ai", JSONObject().apply {
            put("enabled", state.aiConfig.enabled)
            put("baseUrl", state.aiConfig.baseUrl)
            put("model", state.aiConfig.model)
            put("apiKey", state.aiConfig.apiKey)
            put("hintEnabled", state.aiConfig.hintEnabled)
            put("hintInstruction", state.aiConfig.hintInstruction)
            put("autoShareQuery", state.aiConfig.autoShareQuery)
        })
        root.put("ui", JSONObject().apply {
            put("themeMode", state.uiConfig.themeMode.name)
            put("dynamicColor", state.uiConfig.dynamicColor)
        })
        root.put("schedule", JSONObject().apply {
            put("enabled", state.scheduleConfig.enabled)
            put("type", state.scheduleConfig.type.name)
            put("times", JSONArray(state.scheduleConfig.times))
            put("daysOfWeek", JSONArray(state.scheduleConfig.daysOfWeek.sorted()))
            put("startTimeMs", state.scheduleConfig.startTimeMs?.let { it } ?: JSONObject.NULL)
            put("intervalMinutes", state.scheduleConfig.intervalMinutes)
            put("carrier", state.scheduleConfig.carrier.name)
            put("notifyOnComplete", state.scheduleConfig.notifyOnComplete)
            put("subId", state.scheduleConfig.subId?.let { it } ?: JSONObject.NULL)
        })
        return root
    }

    private fun decode(root: JSONObject): LedgerState {
        val snapshots = mutableListOf<UsageSnapshot>()
        root.optJSONArray("snapshots")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val carrier = runCatching { Carrier.valueOf(o.getString("carrier")) }.getOrNull() ?: continue
                val items = mutableListOf<QuotaItem>()
                o.optJSONArray("items")?.let { ia ->
                    for (j in 0 until ia.length()) {
                        val io = ia.getJSONObject(j)
                        items += QuotaItem(
                            packageName = io.optString("packageName"),
                            resource = io.optString("resource"),
                            unit = io.optString("unit", "MB"),
                            total = io.optDouble("total", 0.0),
                            used = io.optDouble("used", 0.0),
                            isCarryover = io.optBoolean("isCarryover", false),
                            isVoice = io.optBoolean("isVoice", false),
                        )
                    }
                }
                snapshots += UsageSnapshot(
                    id = o.optLong("id"),
                    carrier = carrier,
                    phoneNumber = if (o.isNull("phoneNumber")) null else o.optString("phoneNumber"),
                    fetchedAt = o.optLong("fetchedAt"),
                    periodKey = o.optString("periodKey"),
                    items = items,
                    rawBody = o.optString("rawBody"),
                    balanceYuan = if (o.isNull("balanceYuan")) null else o.optDouble("balanceYuan"),
                    aiHint = if (o.isNull("aiHint")) null else o.optString("aiHint"),
                    subId = if (o.isNull("subId")) null else o.optInt("subId"),
                )
            }
        }
        val records = mutableListOf<LedgerRecord>()
        root.optJSONArray("records")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val carrier = runCatching { Carrier.valueOf(o.getString("carrier")) }.getOrNull() ?: continue
                records += LedgerRecord(
                    id = o.optLong("id"),
                    carrier = carrier,
                    timestamp = o.optLong("timestamp"),
                    kind = runCatching { RecordKind.valueOf(o.getString("kind")) }.getOrDefault(RecordKind.MANUAL_USAGE),
                    amount = o.optDouble("amount"),
                    note = o.optString("note"),
                    subId = if (o.isNull("subId")) null else o.optInt("subId"),
                )
            }
        }
        val plans = mutableMapOf<Carrier, PlanConfig>()
        root.optJSONArray("plans")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val carrier = runCatching { Carrier.valueOf(o.getString("carrier")) }.getOrNull() ?: continue
                plans[carrier] = PlanConfig(carrier = carrier, resetDay = o.optInt("resetDay", 1).coerceIn(1, 28))
            }
        }
        val aiConfig = root.optJSONObject("ai")?.let { ai ->
            AiConfig(
                enabled = ai.optBoolean("enabled", false),
                baseUrl = ai.optString("baseUrl", "https://api.openai.com/v1"),
                model = ai.optString("model"),
                apiKey = ai.optString("apiKey"),
                hintEnabled = ai.optBoolean("hintEnabled", true),
                hintInstruction = ai.optString("hintInstruction"),
                autoShareQuery = ai.optBoolean("autoShareQuery", false),
            )
        } ?: AiConfig()
        val uiConfig = root.optJSONObject("ui")?.let { ui ->
            UiConfig(
                themeMode = ThemeMode.fromName(ui.optString("themeMode", ThemeMode.SYSTEM.name)),
                dynamicColor = ui.optBoolean("dynamicColor", true),
            )
        } ?: UiConfig()
        val scheduleConfig = root.optJSONObject("schedule")?.let { s ->
            ScheduleConfig(
                enabled = s.optBoolean("enabled", false),
                type = runCatching { ScheduleType.valueOf(s.optString("type", "FIXED_TIME")) }.getOrDefault(ScheduleType.FIXED_TIME),
                times = s.optJSONArray("times")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
                } ?: emptyList(),
                daysOfWeek = s.optJSONArray("daysOfWeek")?.let { arr ->
                    (0 until arr.length()).map { i -> arr.optInt(i) }.toSet()
                } ?: emptySet(),
                startTimeMs = if (s.isNull("startTimeMs")) null else s.optLong("startTimeMs"),
                intervalMinutes = s.optInt("intervalMinutes", 360),
                carrier = runCatching { Carrier.valueOf(s.optString("carrier", "TELECOM")) }.getOrDefault(Carrier.TELECOM),
                notifyOnComplete = s.optBoolean("notifyOnComplete", true),
                subId = if (s.isNull("subId")) null else s.optInt("subId"),
            )
        } ?: ScheduleConfig()
        return LedgerState(
            snapshots = snapshots,
            records = records,
            plans = plans,
            aiConfig = aiConfig,
            uiConfig = uiConfig,
            scheduleConfig = scheduleConfig,
        )
    }
}
