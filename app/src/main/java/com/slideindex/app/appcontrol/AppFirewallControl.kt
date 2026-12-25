package com.slideindex.app.appcontrol

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.util.TaskManagerUtil

/**
 * 除 Internet 断网外的三类原版防火墙规则（Windows 风格逐应用）：
 * - BACKGROUND_DATA：仅限制后台蜂窝数据（netpolicy UID 黑名单）；
 * - ALL_BACKGROUND：禁止所有后台执行（AppOps + standby bucket）；
 * - LAN：Android 17+ 的本地网络权限（ACCESS_LOCAL_NETWORK）。
 *
 * Internet 断网的真源是 system Connectivity（见 [AppNetworkControl]）；这三类系统命令缺少
 * 可靠的批量回读，和原版一样把已成功应用的规则集合保存在本机 prefs。仅作为命令结果的镜像，
 * 不作为别的设备的恢复依据；每次开机后写进系统后一直有效。写操作成功后才改镜像。
 */
internal data class AppFirewallRules(
    val backgroundDataBlocked: Set<String> = emptySet(),
    val allBackgroundBlocked: Set<String> = emptySet(),
    val lanBlocked: Set<String> = emptySet(),
) {
    val activeCount: Int
        get() = backgroundDataBlocked.size + allBackgroundBlocked.size + lanBlocked.size
}

internal data class FirewallActionResult(
    val success: Boolean,
    val blocked: Boolean = false,
    val detail: String = "",
)

internal data class FirewallRestoreResult(
    val restoredCount: Int,
    val failedCount: Int,
)

internal object AppFirewallControl {
    private const val PREFS_NAME = "app_control_firewall_rules"
    private const val KEY_BG_DATA = "background_data_blocked"
    private const val KEY_ALL_BG = "all_background_blocked"
    private const val KEY_LAN = "lan_blocked"
    private const val COMMAND_TIMEOUT_MS = 15_000L
    private const val LAN_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    fun isLanSupported(sdk: Int = Build.VERSION.SDK_INT): Boolean = sdk >= 37

    fun hasCellularCapability(context: Context): Boolean = try {
        val pm = context.applicationContext?.packageManager ?: context.packageManager
        pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_GSM) ||
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_CDMA) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_DATA) ||
                    pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)))
    } catch (_: Throwable) {
        true
    }

    fun readRules(context: Context): AppFirewallRules {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppFirewallRules(
            backgroundDataBlocked = prefs.getStringSet(KEY_BG_DATA, emptySet()).orEmpty().toSet(),
            allBackgroundBlocked = prefs.getStringSet(KEY_ALL_BG, emptySet()).orEmpty().toSet(),
            lanBlocked = prefs.getStringSet(KEY_LAN, emptySet()).orEmpty().toSet(),
        )
    }

    /** 应用卸载成功后清掉本机镜像，避免恢复全部和生效规则数还引用已不存在的包。 */
    fun forgetPackage(context: Context, packageName: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (key in listOf(KEY_BG_DATA, KEY_ALL_BG, KEY_LAN)) {
            val remaining = prefs.getStringSet(key, emptySet()).orEmpty() - packageName
            editor.putStringSet(key, remaining)
        }
        editor.apply()
    }

    fun toggleBackgroundData(
        context: Context,
        packageName: String,
        blocked: Boolean,
    ): FirewallActionResult = toggleExclusiveRule(
        context = context,
        packageName = packageName,
        blocked = blocked,
        supported = hasCellularCapability(context),
        requiresUid = true,
        primaryKey = KEY_BG_DATA,
        otherKey = KEY_ALL_BG,
        enableCommand = { pkg -> "cmd netpolicy add restrict-background-blacklist ${uid(context, pkg)}" },
        disableCommand = { pkg -> "cmd netpolicy remove restrict-background-blacklist ${uid(context, pkg)}" },
        clearOtherCommand = { pkg ->
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow && am set-standby-bucket $pkg active"
        },
    )

    fun toggleAllBackground(
        context: Context,
        packageName: String,
        blocked: Boolean,
    ): FirewallActionResult = toggleExclusiveRule(
        context = context,
        packageName = packageName,
        blocked = blocked,
        supported = true,
        requiresUid = false,
        primaryKey = KEY_ALL_BG,
        otherKey = KEY_BG_DATA,
        enableCommand = { pkg ->
            "appops set $pkg RUN_ANY_IN_BACKGROUND ignore && am set-standby-bucket $pkg restricted"
        },
        disableCommand = { pkg ->
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow && am set-standby-bucket $pkg active"
        },
        clearOtherCommand = { pkg ->
            "cmd netpolicy remove restrict-background-blacklist ${uid(context, pkg)}"
        },
    )

    fun toggleLan(
        context: Context,
        packageName: String,
        blocked: Boolean,
    ): FirewallActionResult {
        if (!isLanSupported()) return FirewallActionResult(false, blocked, "lan_unsupported")
        if (!AppNetworkControl.isValidPackageName(packageName)) {
            return FirewallActionResult(false, blocked, "invalid_package")
        }
        if (!TaskManagerUtil.hasPrivilegedAccess()) {
            return FirewallActionResult(false, blocked, "no_privilege")
        }
        val command = if (blocked) {
            "pm revoke $packageName $LAN_PERMISSION"
        } else {
            "pm grant $packageName $LAN_PERMISSION"
        }
        val result = runShell(command)
        if (!result.success) return FirewallActionResult(false, blocked, result.output.take(240))
        updateSet(context, KEY_LAN, packageName, blocked)
        return FirewallActionResult(true, blocked)
    }

    /**
     * 原版把 BACKGROUND_DATA 与 ALL_BACKGROUND 视作互斥：开启一个会撤销另一个留下的系统规则。
     * 只有两个步骤都成功才更新镜像，避免 UI 显示“已切到 ALL BG”但旧 netpolicy 还残留。
     */
    private fun toggleExclusiveRule(
        context: Context,
        packageName: String,
        blocked: Boolean,
        supported: Boolean,
        requiresUid: Boolean,
        primaryKey: String,
        otherKey: String,
        enableCommand: (String) -> String,
        disableCommand: (String) -> String,
        clearOtherCommand: (String) -> String,
    ): FirewallActionResult {
        if (!supported) return FirewallActionResult(false, blocked, "unsupported")
        if (!AppNetworkControl.isValidPackageName(packageName)) {
            return FirewallActionResult(false, blocked, "invalid_package")
        }
        if (!TaskManagerUtil.hasPrivilegedAccess()) {
            return FirewallActionResult(false, blocked, "no_privilege")
        }
        if (requiresUid && uid(context, packageName) == null) {
            return FirewallActionResult(false, blocked, "missing_package")
        }
        val primary = runShell(if (blocked) enableCommand(packageName) else disableCommand(packageName))
        if (!primary.success) return FirewallActionResult(false, blocked, primary.output.take(240))

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wasOtherBlocked = blocked && prefs.getStringSet(otherKey, emptySet()).orEmpty().contains(packageName)
        if (wasOtherBlocked) {
            val clear = runShell(clearOtherCommand(packageName))
            if (!clear.success) return FirewallActionResult(false, blocked, clear.output.take(240))
        }

        val editor = prefs.edit()
        editor.putStringSet(primaryKey, updatedSet(prefs.getStringSet(primaryKey, emptySet()), packageName, blocked))
        if (wasOtherBlocked) {
            editor.putStringSet(otherKey, updatedSet(prefs.getStringSet(otherKey, emptySet()), packageName, false))
        }
        editor.apply()
        return FirewallActionResult(true, blocked)
    }

    fun restoreAll(context: Context, internetBlocked: Set<String>): FirewallRestoreResult {
        if (!TaskManagerUtil.hasPrivilegedAccess()) return FirewallRestoreResult(0, 0)
        var restored = 0
        var failed = 0
        for (packageName in internetBlocked) {
            if (AppNetworkControl.setBlocked(packageName, false).success) restored++ else failed++
        }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val bgData = prefs.getStringSet(KEY_BG_DATA, emptySet()).orEmpty().toMutableSet()
        val allBg = prefs.getStringSet(KEY_ALL_BG, emptySet()).orEmpty().toMutableSet()
        val lan = prefs.getStringSet(KEY_LAN, emptySet()).orEmpty().toMutableSet()

        for (packageName in bgData.toList()) {
            val packageUid = uid(context, packageName)
            if (packageUid == null) {
                bgData.remove(packageName)
                continue
            }
            val result = runShell("cmd netpolicy remove restrict-background-blacklist $packageUid")
            if (result.success) {
                bgData.remove(packageName)
                restored++
            } else {
                failed++
            }
        }
        for (packageName in allBg.toList()) {
            val result = runShell(
                "appops set $packageName RUN_ANY_IN_BACKGROUND allow && am set-standby-bucket $packageName active"
            )
            if (result.success) {
                allBg.remove(packageName)
                restored++
            } else {
                failed++
            }
        }
        for (packageName in lan.toList()) {
            if (!isLanSupported()) {
                lan.remove(packageName)
                continue
            }
            val result = runShell("pm grant $packageName $LAN_PERMISSION")
            if (result.success) {
                lan.remove(packageName)
                restored++
            } else {
                failed++
            }
        }
        prefs.edit()
            .putStringSet(KEY_BG_DATA, bgData)
            .putStringSet(KEY_ALL_BG, allBg)
            .putStringSet(KEY_LAN, lan)
            .apply()
        return FirewallRestoreResult(restored, failed)
    }

    private fun uid(context: Context, packageName: String): Int? = try {
        val ai = context.packageManager.getApplicationInfo(packageName, 0)
        ai.uid
    } catch (_: Throwable) {
        null
    }

    private fun updateSet(context: Context, key: String, packageName: String, blocked: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putStringSet(key, updatedSet(prefs.getStringSet(key, emptySet()), packageName, blocked))
            .apply()
    }

    private fun updatedSet(existing: Set<String>?, packageName: String, blocked: Boolean): Set<String> {
        val next = existing.orEmpty().toMutableSet()
        if (blocked) next += packageName else next -= packageName
        return next
    }

    private fun runShell(command: String): TaskManagerUtil.ShellCommandResult =
        TaskManagerUtil.runShellCommandLine(
            command = command,
            useRoot = PrivilegeGateway.isRootMode(),
            timeoutMs = COMMAND_TIMEOUT_MS,
        )
}
