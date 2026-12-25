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
    val ramMb: Float,
    val swapMb: Float = 0f,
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
)

internal object AppSpaceScanner {
    private const val TAG = "AppSpaceScanner"

    /**
     * 复用既有「运行情况」微件的 RunningStatusRepository 采集通道（ps RSS + /proc VmSwap，
     * 不跑会超过 7 秒的 dumpsys meminfo）。按包名合并同名主进程/子进程的 RSS 与换出量。
     */
    suspend fun scanRam(context: Context, knownPackages: Set<String>): AppRamScanResult =
        withContext(Dispatchers.IO) {
            val snapshot = runCatching { RunningStatusRepository.collectSnapshot(context) }
                .getOrElse {
                    Log.w(TAG, "running-status snapshot failed: ${it.message.orEmpty()}")
                    return@withContext AppRamScanResult(emptyList(), available = false)
                }
            if (snapshot.processes.isEmpty()) {
                Log.w(TAG, "running-status snapshot has no processes")
                return@withContext AppRamScanResult(emptyList(), available = false)
            }
            val byPackage = linkedMapOf<String, FloatArray>()
            for (process in snapshot.processes) {
                val packageName = process.packageName
                if (packageName !in knownPackages) continue
                val totals = byPackage.getOrPut(packageName) { FloatArray(2) }
                totals[0] += process.memoryMb
                totals[1] += process.swapMb
            }
            AppRamScanResult(
                entries = byPackage.map { (pkg, totals) ->
                    AppRamUse(pkg, totals[0], totals[1])
                },
                available = true,
            )
        }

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
