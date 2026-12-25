package com.slideindex.app.appcontrol

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.storage.StorageManager
import android.app.usage.StorageStatsManager
import android.util.Log
import com.slideindex.app.data.AppInfo
import com.slideindex.app.shell.ShellExecutionMode
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.TaskManagerUtil
import com.slideindex.app.widget.component.PrivilegeChannel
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
    /** true 表示原版 PSS 通道不可用，当前条目是运行情况微件 RSS 的降级值。 */
    val usingRssFallback: Boolean = false,
)

internal object AppSpaceScanner {
    private const val TAG = "AppSpaceScanner"
    private const val PSS_TIMEOUT_MS = 25_000L
    private const val PSS_COMMAND =
        """dumpsys meminfo 2>/dev/null | sed -n '/Total PSS by process:/,/^$/p'; echo '===SWAP==='; grep '^VmSwap:' /proc/[0-9]*/status 2>/dev/null"""
    private val PSS_LINE =
        Regex("""^\s*([\d,]+)K:\s+([A-Za-z0-9_.-]+)(?::\S+)?\s+\(pid\s+(\d+).*$""")

    /**
     * 原版 Lightspeed 口径：`dumpsys meminfo` 的 PSS 减去 /proc VmSwap 得到活跃 RAM，
     * 再用运行情况微件的显式特权通道路由（能执行 >7 秒的长命令，超时 25 秒）。
     * 命令失败或解析不到时，才降级到 [RunningStatusRepository] 的 ps RSS + VmSwap。
     */
    suspend fun scanRam(context: Context, knownPackages: Set<String>): AppRamScanResult =
        withContext(Dispatchers.IO) {
            val pss = runCatching { scanPssRam(knownPackages) }.getOrElse {
                Log.w(TAG, "PSS scan failed: ${it.message.orEmpty()}")
                null
            }
            if (!pss.isNullOrEmpty()) {
                return@withContext AppRamScanResult(pss, available = true)
            }
            Log.w(TAG, "PSS unavailable; falling back to RunningStatusRepository RSS")
            scanWidgetRam(context, knownPackages)
        }

    private fun scanPssRam(knownPackages: Set<String>): List<AppRamUse>? {
        val mode = when (RunningStatusRepository.resolvePrivilegeChannel()) {
            PrivilegeChannel.ROOT -> ShellExecutionMode.ROOT
            PrivilegeChannel.SHIZUKU -> ShellExecutionMode.SHIZUKU
            PrivilegeChannel.NONE -> return null
        }
        val result = TaskManagerUtil.runShellCommandLineExplicit(
            command = PSS_COMMAND,
            mode = mode,
            timeoutMs = PSS_TIMEOUT_MS,
        )
        if (!result.output.contains("Total PSS by process:")) {
            Log.w(
                TAG,
                "PSS command unavailable exit=${result.exitCode} mode=$mode: ${result.output.take(160)}",
            )
            return null
        }
        val entries = parsePssMeminfo(result.output, knownPackages)
        if (entries.isEmpty()) {
            Log.w(TAG, "PSS section has no known package")
            return null
        }
        return entries
    }

    /** 原版算法：PSS 含换出，RAM = PSS - VmSwap（不低于 PSS 的 35%）；按包累加各进程。 */
    internal fun parsePssMeminfo(output: String, knownPackages: Set<String>): List<AppRamUse> {
        val swapByPid = RunningStatusRepository.parsePidSwapMb(
            output.substringAfter("===SWAP===", ""),
        )
        val pssPart = output.substringBefore("===SWAP===")
        val byPackage = linkedMapOf<String, FloatArray>()
        pssPart.lineSequence().forEach { line ->
            val match = PSS_LINE.matchEntire(line) ?: return@forEach
            val packageName = match.groupValues[2]
            if (packageName !in knownPackages) return@forEach
            val pssKb = match.groupValues[1].replace(",", "").toFloatOrNull() ?: return@forEach
            val pid = match.groupValues[3].toIntOrNull() ?: return@forEach
            val swapKb = (swapByPid[pid] ?: 0f) * 1024f
            val activeRamKb = (pssKb - swapKb).coerceAtLeast(pssKb * 0.35f)
            val totals = byPackage.getOrPut(packageName) { FloatArray(2) }
            totals[0] += activeRamKb / 1024f
            totals[1] += swapKb / 1024f
        }
        return byPackage.map { (pkg, totals) -> AppRamUse(pkg, totals[0], totals[1]) }
            .sortedWith(compareByDescending<AppRamUse> { it.ramMb }.thenBy { it.packageName })
    }

    private suspend fun scanWidgetRam(
        context: Context,
        knownPackages: Set<String>,
    ): AppRamScanResult {
        val snapshot = runCatching { RunningStatusRepository.collectSnapshot(context) }
            .getOrElse {
                Log.w(TAG, "running-status snapshot failed: ${it.message.orEmpty()}")
                return AppRamScanResult(emptyList(), available = false)
            }
        if (snapshot.processes.isEmpty()) {
            Log.w(TAG, "running-status snapshot has no processes")
            return AppRamScanResult(emptyList(), available = false)
        }
        val byPackage = linkedMapOf<String, FloatArray>()
        for (process in snapshot.processes) {
            val packageName = process.packageName
            if (packageName !in knownPackages) continue
            val totals = byPackage.getOrPut(packageName) { FloatArray(2) }
            totals[0] += process.memoryMb
            totals[1] += process.swapMb
        }
        return AppRamScanResult(
            entries = byPackage.map { (pkg, totals) -> AppRamUse(pkg, totals[0], totals[1]) },
            available = true,
            usingRssFallback = true,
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
