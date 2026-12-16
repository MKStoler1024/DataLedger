package com.dataledger.app.ui.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** 1GB = 1024MB，与运营商短信口径一致 */
fun formatMB(mb: Double): String = when {
    mb <= 0.0 -> "0 MB"
    mb >= 1024 -> String.format(Locale.US, "%.2f GB", mb / 1024)
    mb >= 1 -> String.format(Locale.US, "%.0f MB", mb)
    else -> String.format(Locale.US, "%.1f KB", mb * 1024)
}

/** 同一单位取整后 剩余 = 总量 - 已用，保证界面数字自洽 */
data class SizeTexts(val remaining: String, val used: String, val total: String)

fun sizeTexts(totalMB: Double, usedMB: Double): SizeTexts {
    val t = totalMB.coerceAtLeast(0.0)
    val u = usedMB.coerceIn(0.0, t)
    return if (t >= 1024) {
        val tt = (t / 1024 * 100).roundToInt() / 100.0
        val uu = (u / 1024 * 100).roundToInt() / 100.0
        SizeTexts(
            remaining = String.format(Locale.US, "%.2f GB", (tt - uu).coerceAtLeast(0.0)),
            used = String.format(Locale.US, "%.2f GB", uu),
            total = String.format(Locale.US, "%.2f GB", tt),
        )
    } else {
        val tt = t.roundToInt()
        val uu = u.roundToInt()
        SizeTexts("${(tt - uu).coerceAtLeast(0)} MB", "$uu MB", "$tt MB")
    }
}

fun formatMinutes(minutes: Double): String =
    String.format(Locale.US, "%.0f 分钟", minutes)

fun formatYuan(yuan: Double): String = String.format(Locale.US, "%.2f 元", yuan)

// 顶层常量，线程安全
private val timeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault())

fun formatTimestamp(ts: Long): String = timeFormatter.format(Instant.ofEpochMilli(ts))
