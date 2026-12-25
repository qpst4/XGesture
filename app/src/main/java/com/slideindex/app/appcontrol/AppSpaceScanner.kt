package com.slideindex.app.appcontrol

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.storage.StorageManager
import android.app.usage.StorageStatsManager
import android.util.Log
import com.slideindex.app.data.AppInfo
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.widget.component.RunningStatusRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AppRamUse(
    val packageName: String,
    /** 排序用的活跃内存：PSS 模式下是 PSS - 换出（保底 35% PSS）；RSS 模式是 RSS。 */
    val ramMb: Float,
    val swapMb: Float = 0f,
    /** 原始 PSS（不扣换出）；RSS 降级时为 0。 */
    val pssMb: Float = 0f,
)

internal data class AppStorageUse(
    val packageName: String,
    val label: String,
    val totalBytes: Long,
    val appBytes: Long,
    val userDataBytes: Long,
    val cacheBytes: Long,
    val isSystemApp: Boolean,
    val statsResolved: Boolean,
)

internal data class AppStorageScanResult(
    val entries: List<AppStorageUse>,
    val hasUsageAccess: Boolean,
    val available: Boolean,
)

internal data class AppRamScanResult(
    val entries: List<AppRamUse>,
    val available: Boolean,
    /** true 表示原版 PSS 通道不可用，当前条目是运行情况微件 RSS 的降级值。 */
    val usingRssFallback: Boolean = false,
)

internal object AppSpaceScanner {
    private const val TAG = "AppSpaceScanner"

    /**
     * 与「运行情况」微件共用 RunningStatusRepository 的 PSS 快照：PSS 以 20 秒缓存/异步节流
     * 采集，应用管控中心打开时用 requireFreshPss 等一次新鲜结果。
     * PSS 成功：RAM = PSS - VmSwap（保底 35% PSS）；PSS 不可用：降级为微件的 RSS + VmSwap。
     */
    suspend fun scanRam(context: Context, knownPackages: Set<String>): AppRamScanResult =
        withContext(Dispatchers.IO) {
            val snapshot = runCatching {
                RunningStatusRepository.collectSnapshot(context, requireFreshPss = true)
            }.getOrElse {
                Log.w(TAG, "running-status snapshot failed: ${it.message.orEmpty()}")
                return@withContext AppRamScanResult(emptyList(), available = false)
            }
            if (snapshot.processes.isEmpty()) {
                Log.w(TAG, "running-status snapshot has no processes")
                return@withContext AppRamScanResult(emptyList(), available = false)
            }
            if (!snapshot.memoryIsPss) {
                Log.w(TAG, "PSS unavailable; using RunningStatusRepository RSS fallback")
            }
            val byPackage = linkedMapOf<String, FloatArray>()
            for (process in snapshot.processes) {
                if (process.packageName !in knownPackages) continue
                val totals = byPackage.getOrPut(process.packageName) { FloatArray(3) }
                if (snapshot.memoryIsPss && process.pssMb > 0f) {
                    totals[0] += activePssRamMb(process.pssMb, process.swapMb)
                    totals[1] += process.swapMb
                    totals[2] += process.pssMb
                } else {
                    totals[0] += process.memoryMb
                    totals[1] += process.swapMb
                }
            }
            AppRamScanResult(
                entries = byPackage.map { (pkg, totals) ->
                    AppRamUse(packageName = pkg, ramMb = totals[0], swapMb = totals[1], pssMb = totals[2])
                },
                available = true,
                usingRssFallback = !snapshot.memoryIsPss,
            )
        }

    /** 原版算法：PSS 含换出，活跃 RAM = PSS - VmSwap，且不低于 PSS 的 35%。 */
    internal fun activePssRamMb(pssMb: Float, swapMb: Float): Float =
        (pssMb - swapMb).coerceAtLeast(pssMb * 0.35f)

    suspend fun scanStorage(
        context: Context,
        apps: List<AppInfo>,
        includeSystemApps: Boolean,
    ): AppStorageScanResult = withContext(Dispatchers.IO) {
        val hasUsage = PermissionHelper.hasUsageAccess(context)
        val ssm = if (hasUsage) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else {
            null
        }
        val pm = context.packageManager
        val labels = apps.associate { it.packageName to it.label }
        val packages = try {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        } catch (_: Throwable) {
            emptyList()
        }
        val entries = ArrayList<AppStorageUse>(packages.size)
        for (pi in packages) {
            val ai = pi.applicationInfo ?: continue
            val pkg = pi.packageName ?: continue
            if (pkg == "android") continue
            val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (!includeSystemApps && isSys && !isUpdatedSystem) continue
            val label = labels[pkg]
                ?: try {
                    pm.getApplicationLabel(ai).toString()
                } catch (_: Throwable) {
                    pkg.substringAfterLast('.')
                }
            var apkSum = try {
                File(ai.sourceDir).length()
            } catch (_: Throwable) {
                0L
            }
            ai.splitPublicSourceDirs?.forEach { splitPath ->
                apkSum += try {
                    File(splitPath).length()
                } catch (_: Throwable) {
                    0L
                }
            }
            if (ssm != null) {
                try {
                    val uuid = ai.storageUuid ?: StorageManager.UUID_DEFAULT
                    val stats = ssm.queryStatsForPackage(uuid, pkg, Process.myUserHandle())
                    val cache = stats.cacheBytes.coerceAtLeast(0L)
                    val data = stats.dataBytes.coerceAtLeast(0L)
                    val code = stats.appBytes.coerceAtLeast(0L)
                    entries += AppStorageUse(
                        packageName = pkg,
                        label = label,
                        totalBytes = code + data,
                        appBytes = code,
                        userDataBytes = (data - cache).coerceAtLeast(0L),
                        cacheBytes = cache,
                        isSystemApp = isSys && !isUpdatedSystem,
                        statsResolved = true,
                    )
                } catch (_: Throwable) {
                    entries += storageFallback(pkg, label, apkSum, isSys && !isUpdatedSystem)
                }
            } else {
                entries += storageFallback(pkg, label, apkSum, isSys && !isUpdatedSystem)
            }
        }
        AppStorageScanResult(
            entries = entries.sortedWith(
                compareByDescending<AppStorageUse> { it.totalBytes }.thenBy { it.label.lowercase() }
            ),
            hasUsageAccess = hasUsage,
            available = true,
        )
    }

    private fun storageFallback(pkg: String, label: String, apkSum: Long, isSystem: Boolean) =
        AppStorageUse(
            packageName = pkg,
            label = label,
            totalBytes = apkSum,
            appBytes = apkSum,
            userDataBytes = -1L,
            cacheBytes = -1L,
            isSystemApp = isSystem,
            statsResolved = false,
        )

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "--"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
            else -> String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }
}
