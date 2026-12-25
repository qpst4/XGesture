package com.slideindex.app.appcontrol

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.slideindex.app.data.AppInfo
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.util.TaskManagerUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class AppDrainReport(
    val cpu: List<CpuAppLoad>,
    val wakeLocks: List<WakeLockAppLoad>,
    val battery: List<BatteryAppUse>,
    val scannedAtMs: Long,
    val cpuAvailable: Boolean,
    val wakeLocksAvailable: Boolean,
    val batteryAvailable: Boolean,
) {
    val anyAvailable: Boolean
        get() = cpuAvailable || wakeLocksAvailable || batteryAvailable

    val partial: Boolean
        get() = listOf(cpuAvailable, wakeLocksAvailable, batteryAvailable).count { it } in 1..2
}

/**
 * 只读抓取系统诊断并解析。输出只驻留内存供本页展示，不落盘，避免把使用习惯变成历史数据。
 */
internal object AppDrainScanner {
    private const val TAG = "AppDrainScanner"
    private const val CPU_TIMEOUT_MS = 15_000L
    private const val POWER_TIMEOUT_MS = 15_000L
    private const val BATTERY_TIMEOUT_MS = 25_000L

    /**
     * 不能把整份 `dumpsys` 直接交给 Shizuku 的兜底 shell：它先 waitFor 再读 stdout，
     * 实测整份 `dumpsys power` 约 249KB、`batterystats --charged` 约 385KB，超过管道缓冲后
     * 子进程写不进去、父进程等退出，2.5 秒后必报超时。先在设备端裁到解析器真正需要的段：
     * 活跃 WakeLock 整段、耗电估算里的 UID 行。裁后分别约 0.4KB / 5KB。
     */
    private const val POWER_COMMAND =
        """dumpsys power | sed -n '/^Wake Locks:/,/^$/p'"""
    private const val BATTERY_COMMAND =
        """dumpsys batterystats --charged | sed -n '/Estimated power use (mAh)/,/^$/p' | grep -E 'Estimated power use|^[[:space:]]*UID '"""

    suspend fun scan(context: Context, apps: List<AppInfo>): AppDrainReport =
        withContext(Dispatchers.IO) {
            val useRoot = PrivilegeGateway.isRootMode()
            val cpuResult = runDump("dumpsys cpuinfo", useRoot, CPU_TIMEOUT_MS)
            val powerResult = runDump(POWER_COMMAND, useRoot, POWER_TIMEOUT_MS)
            val batteryResult = runDump(
                BATTERY_COMMAND,
                useRoot,
                BATTERY_TIMEOUT_MS,
            )

            val knownPackages = apps.mapTo(HashSet()) { it.packageName }
            val uidToPackages = buildUidToPackages(context.applicationContext, apps)
            val cpuAvailable = cpuResult.success && cpuResult.output.isNotBlank()
            if (!cpuAvailable) {
                Log.w(TAG, "cpuinfo unavailable exit=${cpuResult.exitCode}: ${cpuResult.output.take(160)}")
            }
            val powerAvailable = powerResult.success && powerResult.output.contains("Wake Locks:")
            if (!powerAvailable) {
                Log.w(TAG, "power unavailable exit=${powerResult.exitCode}: ${powerResult.output.take(160)}")
            }
            val batteryAvailable = batteryResult.success &&
                batteryResult.output.contains("Estimated power use (mAh)")
            if (!batteryAvailable) {
                Log.w(TAG, "batterystats unavailable exit=${batteryResult.exitCode}: ${batteryResult.output.take(160)}")
            }

            AppDrainReport(
                cpu = if (cpuAvailable) {
                    AppDrainParsers.parseCpuInfo(cpuResult.output, knownPackages)
                } else {
                    emptyList()
                },
                wakeLocks = if (powerAvailable) {
                    AppDrainParsers.parseActiveWakeLocks(powerResult.output, uidToPackages)
                } else {
                    emptyList()
                },
                battery = if (batteryAvailable) {
                    AppDrainParsers.parseBatteryUsage(batteryResult.output, uidToPackages)
                } else {
                    emptyList()
                },
                scannedAtMs = System.currentTimeMillis(),
                cpuAvailable = cpuAvailable,
                wakeLocksAvailable = powerAvailable,
                batteryAvailable = batteryAvailable,
            )
        }

    /** 过滤后的输出仍可能遇到临时超时；只对超时类失败重试一次，不重跑权限/命令错误。 */
    private suspend fun runDump(
        command: String,
        useRoot: Boolean,
        timeoutMs: Long,
    ): TaskManagerUtil.ShellCommandResult {
        val first = runShell(command, useRoot, timeoutMs)
        if (first.success) return first
        val timedOut = first.exitCode == -1 ||
            first.output.contains("timed out", ignoreCase = true)
        if (!timedOut) return first
        delay(250)
        return runShell(command, useRoot, timeoutMs)
    }

    private fun runShell(
        command: String,
        useRoot: Boolean,
        timeoutMs: Long,
    ): TaskManagerUtil.ShellCommandResult = try {
        TaskManagerUtil.runShellCommandLine(
            command = command,
            useRoot = useRoot,
            timeoutMs = timeoutMs,
        )
    } catch (error: Throwable) {
        TaskManagerUtil.ShellCommandResult(-1, error.message ?: error.javaClass.simpleName)
    }

    private fun buildUidToPackages(
        context: Context,
        apps: List<AppInfo>,
    ): Map<Int, List<String>> {
        val pm = context.packageManager
        val result = linkedMapOf<Int, MutableList<String>>()
        apps.forEach { app ->
            val uid = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(
                        app.packageName,
                        PackageManager.ApplicationInfoFlags.of(
                            PackageManager.MATCH_DISABLED_COMPONENTS.toLong(),
                        ),
                    ).uid
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(
                        app.packageName,
                        PackageManager.MATCH_DISABLED_COMPONENTS,
                    ).uid
                }
            }.getOrNull() ?: return@forEach
            result.getOrPut(uid) { mutableListOf() }.add(app.packageName)
        }
        // UID 1000 等系统共享 UID 会对应多个包，按 UID 汇总无法归属到单个应用；
        // 共享 UID 的应用也同理。丢弃歧义 UID，避免把同一个系统 WakeLock/耗电算到十几个包头上。
        return result
            .filter { (uid, packages) ->
                uid >= Process.FIRST_APPLICATION_UID && packages.size == 1
            }
            .mapValues { (_, packages) -> packages.toList() }
    }
}
