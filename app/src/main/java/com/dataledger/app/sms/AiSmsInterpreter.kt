package com.dataledger.app.sms

import com.dataledger.app.util.DiagLog
import com.dataledger.app.data.AiConfig
import com.dataledger.app.data.Carrier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * OpenAI 兼容 chat/completions 解析短信。失败返回 null，由调用方回退本地 SmsParser。
 * 运行在 Worker 中，超时 60s。
 */
object AiSmsInterpreter {
    private const val TAG = "DataLedger"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val MAX_RESPONSE_CHARS = 200_000

    private const val DEFAULT_RULES = """你是手机流量账单解析器。输入是运营商（中国电信/中国移动/中国联通）查询回复短信。
只输出一个 JSON 对象，不要 Markdown 代码块，不要任何解释。结构如下：
{"phone_number":"11位手机号或null","balance_yuan":数字或null,"items":[{"package_name":"套餐/流量包名","resource":"资源名","unit":"MB或分钟","total":数字,"used":数字,"is_carryover":false,"is_voice":false}],"purchase":{"detected":false,"mb":0},"hint":"","share_query_hint":false,"is_shared_reply":false}
规则：
1. 每个「套餐/流量包 + 资源」是一条 item；中文短信「总量 X 已使用 Y」分别对应 total/used；GB 换算成 MB（1GB=1024MB）。
2. 语音资源用 unit="分钟"、is_voice=true；流量用 unit="MB"、is_voice=false。
3. 出现「上月结转」「结转」标记的条目 is_carryover=true。
4. 套餐外购买/订购成功信息填入 purchase（detected、mb），没有则 detected=false、mb=0。
5. 看不出的字段用 null 或空字符串，不要编造数字；无有效数据时 items 为空数组且 balance_yuan 为 null。
6. 只有「剩余 X」没有总量/已用：total=X、used=0；只有已用与剩余：total=已用+剩余。unit 只用 MB 或 分钟（无已用数据 used 填 0）。
7. 短信里若出现「回复“GXLL”查询共享流量」之类提示可查询共享流量，share_query_hint=true；否则 false。
8. 若这条短信本身是共享流量查询（如 GXLL）的回复（出现共享流量/家庭共享流量/共享余量等内容），is_shared_reply=true；否则 false。"""

    fun buildSystemPrompt(config: AiConfig): String {
        val hintRule = if (config.hintEnabled) {
            "hint 为一句不超过 60 字的中文配文提示：点出本月剩余、结转、即将耗尽或套餐外使用等值得注意的信息；不确定就写空字符串。"
        } else {
            "hint 必须为空字符串。"
        }
        val extra = config.hintInstruction.trim()
        return buildString {
            append(DEFAULT_RULES)
            append('\n')
            append(hintRule)
            if (extra.isNotEmpty()) {
                append("\n用户额外要求（只约束解析风格与配文，不得改变 JSON 结构）：")
                append(extra)
            }
        }
    }

    private fun chatCompletionsUrl(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    /** 拉取模型列表（OpenAI 兼容 GET /models） */
    fun fetchModels(baseUrl: String, apiKey: String): Result<List<String>> = runCatching {
        if (apiKey.isBlank()) error("缺少 API Key")
        val base = baseUrl.trim().trimEnd('/').removeSuffix("/chat/completions").trimEnd('/')
        val conn = (URL("$base/models").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty().take(MAX_RESPONSE_CHARS)
            if (code !in 200..299) error("HTTP $code")
            val arr = JSONObject(text).optJSONArray("data") ?: error("响应缺少 data")
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
            }.distinct().sorted()
        } finally {
            conn.disconnect()
        }
    }

    /** 优先天翼（Xing / TeleAI）模型以节省费用，否则取第一个 */
    fun pickPreferredModel(models: List<String>): String? =
        models.firstOrNull {
            it.contains("Xing", ignoreCase = true) ||
                it.contains("TeleAI", ignoreCase = true) ||
                it.contains("天翼")
        } ?: models.firstOrNull()

    suspend fun interpret(
        config: AiConfig,
        carrier: Carrier,
        sender: String,
        body: String,
    ): SmsParseResult? = withContext(Dispatchers.IO) {
        if (!config.enabled || config.baseUrl.isBlank() || config.model.isBlank() || config.apiKey.isBlank()) {
            DiagLog.w("AI", "配置不完整或未启用，跳过")
            return@withContext null
        }
        val startedAt = System.currentTimeMillis()
        runCatching {
            val payload = JSONObject().apply {
                put("model", config.model)
                put("temperature", 0)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", buildSystemPrompt(config)))
                    put(
                        JSONObject().put("role", "user")
                            .put("content", "发送号码：$sender\n短信内容：\n$body")
                    )
                })
            }
            val conn = (URL(chatCompletionsUrl(config.baseUrl)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty().take(MAX_RESPONSE_CHARS)
                if (code !in 200..299) {
                    DiagLog.w("AI", "HTTP $code: ${text.take(200)}")
                    return@runCatching null
                }
                val content = JSONObject(text)
                    .optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content").orEmpty()
                if (content.isBlank()) {
                    DiagLog.w("AI", "响应缺少 choices[0].message.content")
                    return@runCatching null
                }
                val parsed = AiResultParser.parse(content, carrier, body)
                DiagLog.i("AI", "返回 ${content.length} 字符，用时 ${System.currentTimeMillis() - startedAt}ms，校验=${if (parsed != null) "通过" else "失败"}")
                if (parsed == null) DiagLog.w("AI", "原文: ${content.take(800)}")
                parsed
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            DiagLog.w("AI", "调用失败，用时 ${System.currentTimeMillis() - startedAt}ms: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }
}
