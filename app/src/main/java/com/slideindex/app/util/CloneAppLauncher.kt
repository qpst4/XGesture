package com.slideindex.app.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.util.Log
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.service.CloneLaunchTrampolineActivity
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FreeWindowMode
import com.slideindex.app.settings.resolvedFreeWindowMode
import com.slideindex.app.settings.usesNubiaFreeformIdentifier
import com.slideindex.app.settings.usesSunshineBroadcast

/**
 * 应用启动器：同一个包可以启动主实例（user 0）或分身 / 工作资料（其他 user）。
 *
 * 为什么主实例也要走这里：浮层不是 Activity，直接 `startActivity` 会被系统当成
 * 「后台第三方应用打开应用」拦下要确认（Flyme 实测会弹 `AppSwitchWarningActivity`）。
 * 分身一直走下面这条链所以从不弹；主实例（全屏启动）接过来才能保持一致。
 *
 * 两条路径，按"稳"排序：
 * 1. 有特权（Shizuku / root）时仍走 shell：`resolve-activity --user N` + `am start --user N`，
 *    能绕过 Android 10+ 的后台启动（BAL）限制，行为与之前完全一致。
 * 2. 没有特权时退回公开 API：`LauncherApps.getActivityList(pkg, user)` + `startMainActivity(...)`。
 *    这条路径不需要 Shizuku，但要求调用方有可见窗口（浮层场景满足），否则可能被 BAL 静默拦下。
 */
internal object CloneAppLauncher {
    private const val TAG = "CloneAppLauncher"
    private const val PER_USER_RANGE = 100_000

    fun launch(
        context: Context,
        packageName: String,
        userId: Int,
        settings: AppSettings? = null,
        fullscreen: Boolean = true,
    ): Boolean {
        if (userId < 0) return false
        val privileged = TaskManagerUtil.hasPrivilegedAccess()
        EdgeDiag.log(
            TAG,
            "launch pkg=$packageName user=$userId fullscreen=$fullscreen settings=${settings != null} " +
                "privileged=$privileged",
        )
        // 小窗：主实例失败时返回 false，让调用方回退旧的 FreeWindowLauncher（保留 OEM 三档）；
        // 分身失败则回落全屏（跨 user 没有别的窗口参数通道）。
        if (!fullscreen && settings != null) {
            if (launchFreeWindow(context, packageName, userId, settings, privileged)) return true
            if (userId == 0) return false
        }
        return launchFullscreen(context, packageName, userId, privileged)
    }

    private fun launchFullscreen(
        context: Context,
        packageName: String,
        userId: Int,
        privileged: Boolean,
    ): Boolean {
        // 分身可能被单独冻在这个 user 里：启动前先尽力恢复，否则用户点一下只会失败。
        // 主实例（0）的冻结/暂停由冰箱链路先处理，这里不替用户改主实例状态。
        if (userId > 0) ensureEnabledInUser(context, packageName, userId, privileged)
        // 优先 Binder 直调：shell 身份 + 一次事务，不启动 `am` 子进程。
        if (privileged && launchViaPrivilegedApi(context, packageName, userId)) {
            return true
        }
        if (privileged && launchViaShell(context, packageName, userId)) {
            return true
        }
        // 前台跳板：直接从浮层调 startMainActivity 会被 AppSwitchWarning 拦下（Flyme 确认后仍 -93）。
        if (launchViaTrampoline(context, packageName, userId)) {
            return true
        }
        return launchViaLauncherApps(context, packageName, userId)
    }

    /**
     * 全屏的 Binder 直调：`ILauncherApps.startActivityAsUser(component, user, null)`。
     *
     * 和小窗走同一个服务方法，只是不带 ActivityOptions。相比 `am start` 少一次子进程启动，
     * 失败（旧服务 / root 模式 / 反射签名不匹配）再由调用方回退 shell。
     */
    private fun launchViaPrivilegedApi(
        context: Context,
        packageName: String,
        userId: Int,
    ): Boolean {
        val component = resolveLaunchComponent(context, packageName, userId) ?: return false
        val launched = TaskManagerUtil.startActivityInUser(component, userId, null)
        if (launched) {
            Log.i(TAG, "launch fullscreen via privileged start $packageName@$userId")
        }
        return launched
    }

    /**
     * 小窗启动：shell 身份 + 完整 ActivityOptions（bounds / windowingMode）。
     *
     * 公开 API 里跨 user 带窗口参数的只有 `LauncherApps.startMainActivity(..., opts)`，
     * 但第三方身份会过 Flyme 的「选择应用（主/分身）」；`am start` 又只有 `--windowingMode`、
     * 没有 bounds。所以这里走 UserService 里的 `ILauncherApps.startActivityAsUser`：
     * 调用方是 shell，不会被拦，options 原样带上。
     *
     * 失败时的回退契约见函数末尾：主实例交回上层走旧 FreeWindowLauncher（带 bounds），
     * 分身才允许降级到不带 bounds 的 `am start --windowingMode`。
     */
    private fun launchFreeWindow(
        context: Context,
        packageName: String,
        userId: Int,
        settings: AppSettings,
        privileged: Boolean,
    ): Boolean {
        val mode = settings.resolvedFreeWindowMode()
        EdgeDiag.log(
            TAG,
            "freeWindow pkg=$packageName user=$userId mode=$mode enabled=${settings.freeWindowEnabled} " +
                "privileged=$privileged",
        )
        if (!settings.freeWindowEnabled || !privileged) {
            EdgeDiag.log(TAG, "freeWindow bail: enabled=${settings.freeWindowEnabled} privileged=$privileged")
            return false
        }
        if (mode.usesSunshineBroadcast() || mode.usesNubiaFreeformIdentifier() || mode == FreeWindowMode.ORIGINOS) {
            // 这三档的开窗动作不在 ActivityOptions 里（广播 / _WindowReply / 分享代理），
            // 主实例交给调用方的旧 FreeWindowLauncher；分身这三档不支持小窗。
            EdgeDiag.log(TAG, "freeWindow bail: OEM channel mode=$mode")
            return false
        }
        val options = FreeWindowLauncher.launchOptionsBundle(context, settings)
        if (options == null) {
            EdgeDiag.log(TAG, "freeWindow bail: no options")
            return false
        }
        if (userId > 0) ensureEnabledInUser(context, packageName, userId, privileged = true)
        val component = resolveLaunchComponent(context, packageName, userId)
        if (component == null) {
            EdgeDiag.log(TAG, "freeWindow bail: component unresolved pkg=$packageName user=$userId")
            return false
        }
        val launched = TaskManagerUtil.startActivityInUser(component, userId, options)
        EdgeDiag.log(TAG, "freeWindow direct result=$launched pkg=$packageName user=$userId mode=$mode")
        if (launched) {
            Log.i(TAG, "launch free-window via privileged start $packageName@$userId mode=$mode")
            return true
        }
        // 主实例：直调失败就交回上层，让调用方回退旧的 FreeWindowLauncher（带 bounds）。
        // 不能降级到 `am start --windowingMode`：它没有 bounds，位置和大小会回系统默认；
        // 更糟的是 exit 0 会被当成成功，把本来能用的旧路径也挡掉（1.90 真机回归）。
        if (userId == 0) {
            EdgeDiag.log(TAG, "freeWindow direct failed -> old FreeWindowLauncher pkg=$packageName")
            return false
        }
        // 分身没有旧路径可回退：用 shell 的 --windowingMode 兜底，至少能开成小窗。
        EdgeDiag.log(TAG, "freeWindow direct failed -> am fallback pkg=$packageName user=$userId mode=$mode")
        return launchViaShellWindowed(context, packageName, userId, mode.windowingMode)
    }

    /**
     * 分身的 shell 兜底：`am start --user N --windowingMode M -n component`。
     *
     * 没有 bounds，只能决定窗口模式、决定不了位置与大小；主实例**不允许**走这里
     * （要保留旧 FreeWindowLauncher 的带 bounds 路径），只有没有旧路径可回退的分身才用。
     */
    private fun launchViaShellWindowed(
        context: Context,
        packageName: String,
        userId: Int,
        windowingMode: Int,
    ): Boolean {
        val component = resolveLaunchComponent(context, packageName, userId)
            ?.flattenToShortString()
            ?: resolveLaunchComponentViaShell(packageName, userId)
        if (component == null) {
            EdgeDiag.log(TAG, "am fallback: component unresolved pkg=$packageName user=$userId")
            return false
        }
        EdgeDiag.log(
            TAG,
            "am fallback cmd=am start --user $userId --windowingMode $windowingMode -n $component",
        )
        val result = runCatching {
            TaskManagerUtil.runShellCommandOutput(
                "am", "start",
                "--user", userId.toString(),
                "--windowingMode", windowingMode.toString(),
                "-n", component,
            )
        }.getOrNull()
        if (result == null) {
            EdgeDiag.log(TAG, "am fallback: command failed to run")
            return false
        }
        Log.i(
            TAG,
            "launch free-window via shell $packageName@$userId mode=$windowingMode -> exit=${result.exitCode}",
        )
        EdgeDiag.log(TAG, "am fallback exit=${result.exitCode} out=${result.output.take(300)}")
        return result.exitCode == 0
    }

    private fun resolveLaunchComponentViaShell(packageName: String, userId: Int): String? = runCatching {
        TaskManagerUtil.runShellCommandOutput(
            "cmd", "package", "resolve-activity", "--brief", "--user", userId.toString(), packageName,
        ).output.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.contains('/') && !it.startsWith("priority=") }
    }.getOrNull()

    private fun resolveLaunchComponent(
        context: Context,
        packageName: String,
        userId: Int,
    ): ComponentName? {
        if (userId == 0) {
            return runCatching {
                context.packageManager.getLaunchIntentForPackage(packageName)?.component
            }.getOrNull()
        }
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return null
        val user = userHandle(userId) ?: return null
        return runCatching {
            launcherApps.getActivityList(packageName, user).firstOrNull()?.componentName
        }.getOrNull()
    }

    /**
     * 主实例小窗的异步入口：失败时在主线程执行 [fallback]（调用方回退旧 FreeWindowLauncher）。
     */
    fun launchWindowedAsync(
        context: Context,
        packageName: String,
        settings: AppSettings,
        fallback: () -> Unit,
    ): Boolean {
        if (packageName.isBlank()) {
            fallback()
            return false
        }
        Thread {
            val launched = runCatching {
                launch(context, packageName, 0, settings, fullscreen = false)
            }.getOrDefault(false)
            if (!launched) {
                EdgeDiag.log(TAG, "launchWindowedAsync fallback pkg=$packageName")
                Handler(Looper.getMainLooper()).post { fallback() }
            }
        }.start()
        return true
    }

    /**
     * 主实例全屏启动：和分身走同一条链（有特权 shell / 无特权前台跳板）。
     *
     * 失败时在主线程执行 [fallback]（调用方原来的 startActivity 路径）；返回 true 只表示已派发。
     * 小窗要带 ActivityOptions，shell 带不了，别走这里。
     */
    fun launchMainAsync(context: Context, packageName: String, fallback: () -> Unit): Boolean {
        if (packageName.isBlank()) {
            fallback()
            return false
        }
        Thread {
            val launched = runCatching { launch(context, packageName, 0) }.getOrDefault(false)
            if (!launched) {
                Handler(Looper.getMainLooper()).post { fallback() }
            }
        }.start()
        return true
    }

    private fun launchViaTrampoline(context: Context, packageName: String, userId: Int): Boolean =
        runCatching {
            context.startActivity(CloneLaunchTrampolineActivity.intent(context, packageName, userId))
            Log.i(TAG, "launch via trampoline $packageName@$userId")
            true
        }.getOrElse { error ->
            Log.w(TAG, "trampoline start failed for $packageName@$userId", error)
            false
        }

    /**
     * 分身在它自己的 user 里可能被冻结（enabled=false）或暂停（FLAG_SUSPENDED）。
     * 有特权时用 `pm enable --user` / `pm unsuspend --user` 恢复；没有特权只能记日志。
     */
    private fun ensureEnabledInUser(
        context: Context,
        packageName: String,
        userId: Int,
        privileged: Boolean,
    ) {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return
        val user = userHandle(userId) ?: return
        val info = runCatching {
            launcherApps.getApplicationInfo(packageName, PackageManager.MATCH_DISABLED_COMPONENTS, user)
        }.getOrNull() ?: return
        val suspended = (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
        if (info.enabled && !suspended) return
        if (!privileged) {
            Log.w(TAG, "$packageName@$userId is disabled/suspended and no privileged access to restore")
            return
        }
        if (!info.enabled) {
            val result = TaskManagerUtil.runShellCommandOutput(
                "pm", "enable", "--user", userId.toString(), packageName,
            )
            Log.i(TAG, "restore enabled $packageName@$userId -> exit=${result.exitCode}")
        }
        if (suspended) {
            val result = TaskManagerUtil.runShellCommandOutput(
                "pm", "unsuspend", "--user", userId.toString(), packageName,
            )
            Log.i(TAG, "restore unsuspend $packageName@$userId -> exit=${result.exitCode}")
        }
    }

    private fun userHandle(userId: Int): UserHandle? = runCatching {
        UserHandle.getUserHandleForUid(userId * PER_USER_RANGE)
    }.getOrNull()

    private fun launchViaShell(context: Context, packageName: String, userId: Int): Boolean {
        // 主实例的 launcher Activity 本地就能解析：省一次 shell 往返，也保证和原来的
        // getLaunchIntentForPackage 选的是同一个入口（含 CATEGORY_INFO 的包）。
        val localComponent = if (userId == 0) {
            runCatching { context.packageManager.getLaunchIntentForPackage(packageName)?.component }
                .getOrNull()
                ?.flattenToShortString()
        } else {
            null
        }
        val component = localComponent ?: runCatching {
            TaskManagerUtil.runShellCommandOutput(
                "cmd", "package", "resolve-activity", "--brief", "--user", userId.toString(), packageName,
            ).output.lineSequence()
                .map { it.trim() }
                .lastOrNull { it.contains('/') && !it.startsWith("priority=") }
        }.getOrNull()
        if (component != null) {
            val result = TaskManagerUtil.runShellCommandOutput(
                "am", "start", "--user", userId.toString(), "-n", component,
            )
            Log.i(TAG, "launch via shell $packageName@$userId -> exit=${result.exitCode}")
            if (result.exitCode == 0) return true
        }
        return runCatching {
            TaskManagerUtil.runShellCommandOutput(
                "monkey", "--user", userId.toString(), "-p", packageName,
                "-c", "android.intent.category.LAUNCHER", "1",
            ).exitCode == 0
        }.getOrDefault(false)
    }

    private fun launchViaLauncherApps(context: Context, packageName: String, userId: Int): Boolean {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return false
        val user = userHandle(userId) ?: return false
        val activity = runCatching {
            launcherApps.getActivityList(packageName, user).firstOrNull()
        }.getOrNull() ?: return false
        return runCatching {
            launcherApps.startMainActivity(activity.componentName, user, null, null)
            Log.i(TAG, "launch via LauncherApps $packageName@$userId")
            true
        }.getOrElse { error ->
            Log.w(TAG, "LauncherApps launch failed for $packageName@$userId", error)
            false
        }
    }
}
