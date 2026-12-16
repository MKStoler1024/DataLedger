package com.dataledger.app.monitor

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Process

data class AppUsage(
    val packageName: String,
    val label: String,
    val bytes: Long,
)

sealed interface LocalUsageResult {
    data class Ok(val totalBytes: Long, val apps: List<AppUsage>) : LocalUsageResult
    data object NoPermission : LocalUsageResult
    data class Error(val message: String) : LocalUsageResult
}

/**
 * 本机系统流量统计（「使用情况访问」权限 + NetworkStatsManager）。
 * 与运营商短信口径互为交叉验证：运营商侧是本账期套餐余量，这里是本机系统侧移动数据消耗。
 */
object LocalUsageReader {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    @Suppress("DEPRECATION") // NetworkStatsManager.querySummary 只接受 ConnectivityManager.TYPE_MOBILE
    fun queryMobile(context: Context, start: Long, end: Long): LocalUsageResult {
        if (!hasUsageAccess(context)) return LocalUsageResult.NoPermission
        val nsm = context.getSystemService(NetworkStatsManager::class.java)
            ?: return LocalUsageResult.Error("系统不支持流量统计")
        return runCatching {
            val stats = nsm.querySummary(ConnectivityManager.TYPE_MOBILE, null, start, end)
            val byUid = mutableMapOf<Int, Long>()
            val bucket = NetworkStats.Bucket()
            try {
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val uid = bucket.uid
                    byUid[uid] = (byUid[uid] ?: 0L) + bucket.rxBytes + bucket.txBytes
                }
            } finally {
                stats.close()
            }
            val pm = context.packageManager
            val apps = byUid.entries
                .filter { it.value > 0 }
                .map { (uid, bytes) ->
                    val pkgs = pm.getPackagesForUid(uid)
                    val pkg = pkgs?.firstOrNull() ?: "uid:$uid"
                    val label = try {
                        pkgs?.firstOrNull()?.let {
                            pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString()
                        } ?: pkg
                    } catch (e: PackageManager.NameNotFoundException) {
                        pkg
                    }
                    AppUsage(pkg, label, bytes)
                }
                .sortedByDescending { it.bytes }
            LocalUsageResult.Ok(totalBytes = apps.sumOf { it.bytes }, apps = apps)
        }.getOrElse {
            LocalUsageResult.Error(it.message ?: "读取流量统计失败")
        }
    }
}
