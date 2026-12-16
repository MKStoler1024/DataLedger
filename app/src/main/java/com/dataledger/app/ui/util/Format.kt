package com.dataledger.app.ui.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 1GB = 1024MB，与运营商短信口径一致 */
fun formatMB(mb: Double): String = when {
    mb >= 1024 -> String.format(Locale.US, "%.2f GB", mb / 1024)
    mb >= 1 -> String.format(Locale.US, "%.0f MB", mb)
    else -> String.format(Locale.US, "%.1f KB", mb * 1024)
}

fun formatMinutes(minutes: Double): String =
    String.format(Locale.US, "%.0f 分钟", minutes)

fun formatYuan(yuan: Double): String = String.format(Locale.US, "%.2f 元", yuan)

// DateTimeFormatter 线程安全，顶层常量；不在 composition 里创建（compose-coding-rules P1）
private val timeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault())

fun formatTimestamp(ts: Long): String = timeFormatter.format(Instant.ofEpochMilli(ts))
