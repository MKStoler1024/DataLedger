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

/** 单张 SIM 的系统统计用量 */
data class SimUsage(
    val subId: Int,
    val bytes: Long,
)

sealed interface LocalUsageResult {
    data class Ok(
        val totalBytes: Long,
        val apps: List<AppUsage>,
        /** 分卡用量（双卡且机型支持时才有；单卡为空） */
        val perSim: List<SimUsage> = emptyList(),
    ) : LocalUsageResult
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
    fun queryMobile(
        context: Context,
        start: Long,
        end: Long,
        sims: List<Pair<Int, String?>> = emptyList(),
    ): LocalUsageResult {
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

            // 双卡时按 SIM 的 ICCID 分别查询用量（部分机型可能不支持分卡查询，失败则忽略）
            val perSim = if (sims.size > 1) {
                sims.mapNotNull { (subId, iccid) ->
                    val id = iccid?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val bytes = runCatching {
                        val s = nsm.querySummary(ConnectivityManager.TYPE_MOBILE, id, start, end)
                        var total = 0L
                        val b = NetworkStats.Bucket()
                        try {
                            while (s.hasNextBucket()) {
                                s.getNextBucket(b)
                                total += b.rxBytes + b.txBytes
                            }
                        } finally {
                            s.close()
                        }
                        total
                    }.getOrNull() ?: return@mapNotNull null
                    SimUsage(subId, bytes)
                }
            } else {
                emptyList()
            }

            LocalUsageResult.Ok(totalBytes = apps.sumOf { it.bytes }, apps = apps, perSim = perSim)
        }.getOrElse {
            LocalUsageResult.Error(it.message ?: "读取流量统计失败")
        }
    }
}
