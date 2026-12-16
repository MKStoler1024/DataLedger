package com.dataledger.app.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 应用内日志：内存缓冲 + 文件追加，设置页可查看/分享/清空 */
object DiagLog {
    private const val MAX_LINES = 500
    private const val MAX_FILE_BYTES = 256 * 1024
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val buffer = ArrayDeque<String>()
    private var file: File? = null
    private var initialized = false

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        file = File(app.filesDir, "diag.log")
        runCatching {
            file?.takeIf { it.exists() }?.readLines()?.takeLast(MAX_LINES)?.forEach { buffer.addLast(it) }
            val pkg = app.packageManager.getPackageInfo(app.packageName, 0)
            append("── 启动 ${pkg.versionName} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL} ──")
        }
    }

    fun i(tag: String, msg: String) = write("I", tag, msg)
    fun w(tag: String, msg: String) = write("W", tag, msg)
    fun e(tag: String, msg: String, t: Throwable? = null) =
        write("E", tag, msg + (t?.let { "\n" + it.stackTraceToString() } ?: ""))

    @Synchronized
    private fun write(level: String, tag: String, msg: String) {
        if (initialized) when (level) {
            "I" -> Log.i(tag, msg)
            "W" -> Log.w(tag, msg)
            else -> Log.e(tag, msg)
        }
        append("${fmt.format(Date())} $level/$tag: $msg")
    }

    @Synchronized
    private fun append(line: String) {
        buffer.addLast(line)
        while (buffer.size > MAX_LINES) buffer.removeFirst()
        val f = file ?: return
        runCatching {
            if (!f.exists()) f.createNewFile()
            f.appendText(line + "\n")
            if (f.length() > MAX_FILE_BYTES) {
                val keep = f.readLines().takeLast(MAX_LINES)
                f.writeText(keep.joinToString("\n", postfix = "\n"))
            }
        }
    }

    @Synchronized
    fun lines(): List<String> = buffer.toList()

    @Synchronized
    fun clear() {
        buffer.clear()
        runCatching { file?.writeText("") }
    }

    fun shareText(): String = lines().joinToString("\n")

    fun share(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText())
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "分享日志")) }
    }

    /** 崩溃堆栈写入日志后继续交给系统默认处理 */
    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            e("CRASH", "线程 ${thread.name} 未捕获异常", e)
            previous?.uncaughtException(thread, e)
        }
    }
}
