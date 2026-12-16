package com.dataledger.app.sms

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 待解析短信（已按发件人拼好长短信分片） */
data class PendingSms(
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val subId: Int? = null,
)

/**
 * 短信待处理队列：BroadcastReceiver 里只做几次毫秒级文件操作 + 入队，
 * 真正的 AI 网络调用放到 WorkManager Worker 里执行，避免广播 10s 超时 ANR。
 */
object SmsQueue {
    private const val FILE_NAME = "sms_queue.json"

    private fun file(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    @Synchronized
    fun enqueue(context: Context, items: List<PendingSms>) {
        if (items.isEmpty()) return
        write(context, read(context) + items)
    }

    @Synchronized
    fun drain(context: Context): List<PendingSms> {
        val list = read(context)
        if (list.isNotEmpty()) write(context, emptyList())
        return list
    }

    private fun read(context: Context): List<PendingSms> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PendingSms(
                    sender = o.optString("sender"),
                    body = o.optString("body"),
                    receivedAt = o.optLong("receivedAt"),
                    subId = if (o.isNull("subId")) null else o.optInt("subId"),
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun write(context: Context, list: List<PendingSms>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("sender", item.sender)
                    put("body", item.body)
                    put("receivedAt", item.receivedAt)
                    put("subId", item.subId?.let { it } ?: JSONObject.NULL)
                }
            )
        }
        val text = arr.toString()
        val f = file(context)
        val tmp = File(f.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(text)
        if (f.exists()) f.delete()
        if (!tmp.renameTo(f)) {
            f.writeText(text)
            tmp.delete()
        }
    }
}
