@file:Suppress("unused")

/**
 * Based on [Root Activity Launcher](https://github.com/zacharee/RootActivityLauncher) (GPL-3.0).
 */
package com.slideindex.app.search.ral

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.settings.PrivilegeMode
import com.slideindex.app.shizuku.TaskManagerShellExecutor
import com.slideindex.app.util.TaskManagerUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.SystemServiceHelper

internal sealed interface ActivityLaunchStrategy : LaunchStrategy {
    data object Normal : ActivityLaunchStrategy {
        override val priority: Int = 100
        override val label: String = "Normal"

        override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> =
            try {
                val intent = Intent(args.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                withContext(Dispatchers.Main) {
                    startActivity(intent)
                }
                emptyList()
            } catch (error: Throwable) {
                Log.e(PrivilegedActivityLauncher.TAG, "Failure to normally start Activity", error)
                listOf(error)
            }
    }

    data object Iterative : ActivityLaunchStrategy, IterativeLaunchStrategy {
        override val priority: Int = 10
        override val label: String = "Iterative"

        override fun extraFlags(): Int = Intent.FLAG_ACTIVITY_NEW_TASK

        override suspend fun Context.performLaunch(args: LaunchArgs, intent: Intent) {
            withContext(Dispatchers.Main) {
                startActivity(intent)
            }
        }
    }

    data object SamsungExploit : ActivityLaunchStrategy {
        override val priority: Int = 1
        override val label: String = "SamsungExploit"

        override suspend fun Context.canRun(args: LaunchArgs): Boolean = isTouchWiz

        override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> =
            try {
                val wrapperIntent = Intent("com.samsung.server.telecom.USER_SELECT_WIFI_SERVICE_CALL")
                wrapperIntent.putExtra("extra_call_intent", args.intent)
                applicationContext.sendBroadcast(wrapperIntent)
                emptyList()
            } catch (error: Exception) {
                Log.e(PrivilegedActivityLauncher.TAG, "Failure to launch with Samsung exploit", error)
                listOf(error)
            }
    }

    data object ShizukuJava : ActivityLaunchStrategy, BinderActivityLaunchStrategy, ShizukuLaunchStrategy {
        override val label: String = "ShizukuJava"
    }

    /**
     * Shizuku 通道的 shell 兜底。
     *
     * ShizukuJava 走隐藏 API 的 IActivityManager；部分 Android 版本/ROM 会因隐藏 API
     * 变更而失败。此时用 Shizuku 授权的 adb 身份执行同一条 `am start`，多一档成功率。
     */
    data object ShizukuShell : ActivityLaunchStrategy {
        override val priority: Int = 2
        override val label: String = "ShizukuShell"
        override val supportsWindowMode: Boolean = true

        override suspend fun Context.canRun(args: LaunchArgs): Boolean =
            PrivilegeGateway.isShizukuMode() && TaskManagerUtil.peekPrivilegedAccess()

        override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> {
            val result = withContext(Dispatchers.IO) {
                TaskManagerUtil.runShellCommandLine(
                    command = Root.makeCommand(args),
                    useRoot = false,
                    timeoutMs = SHELL_TIMEOUT_MS,
                )
            }
            return if (result.exitCode == 0) {
                emptyList()
            } else {
                listOf(Exception(result.output.ifBlank { "Shizuku shell am start failed" }))
            }
        }

        private const val SHELL_TIMEOUT_MS = 5_000L
    }

    data object AssistantJava : ActivityLaunchStrategy, ShizukuLaunchStrategy {
        override val priority: Int = 0
        override val label: String = "AssistantJava"

        private const val SECURE_ASSISTANT = "assistant"

        private fun Context.hasWriteSecureSettings(): Boolean =
            checkCallingOrSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED

        override suspend fun Context.canRun(args: LaunchArgs): Boolean =
            hasWriteSecureSettings() ||
                (PrivilegeGateway.isShizukuMode() &&
                    Shizuku.pingBinder() &&
                    (hasShizukuPermission || requestShizukuPermission()))

        override suspend fun Context.callLaunch(intent: Intent) {
            if (!hasWriteSecureSettings()) {
                val packageManager = HiddenFrameworkAccess.bindPackageManager(
                    wrapBinder(SystemServiceHelper.getSystemService("package")),
                )
                HiddenFrameworkAccess.grantRuntimePermission(
                    packageManager = packageManager,
                    packageName = packageName,
                    permission = android.Manifest.permission.WRITE_SECURE_SETTINGS,
                )
            }

            val currentAssistant = Settings.Secure.getString(contentResolver, SECURE_ASSISTANT)
            val replacedAssistant = intent.component?.flattenToString()

            try {
                Settings.Secure.putString(contentResolver, SECURE_ASSISTANT, replacedAssistant)
                try {
                    withContext(Dispatchers.Main) {
                        val searchManager = getSystemService(Context.SEARCH_SERVICE) as SearchManager
                        HiddenFrameworkAccess.launchAssist(
                            searchManager,
                            intent.extras ?: HiddenFrameworkAccess.emptyAssistExtras(),
                        )
                    }
                } catch (_: Throwable) {
                    if (Shizuku.pingBinder() && (hasShizukuPermission || requestShizukuPermission())) {
                        HiddenFrameworkAccess.injectAssistKeyEvents()
                    } else {
                        throw IllegalStateException("Shizuku was unavailable for injecting key events.")
                    }
                }
                delay(500)
            } finally {
                try {
                    Settings.Secure.putString(contentResolver, SECURE_ASSISTANT, currentAssistant)
                } catch (error: Throwable) {
                    error.printStackTrace()
                }
            }
        }
    }

    data object Root : ActivityLaunchStrategy, RootLaunchStrategy {
        override val priority: Int = 1
        override val label: String = "Root"
        override val supportsWindowMode: Boolean = true

        override fun makeCommand(args: LaunchArgs): String {
            val intent = args.intent
            val component = intent.component
            val hasExtras = intent.extras?.isEmpty() == false
            val uri = runCatching {
                intent.toUri(Intent.URI_INTENT_SCHEME)
            }.getOrNull()
            val builder = StringBuilder("am start")
            intent.action?.takeIf { it.isNotBlank() }?.let {
                builder.append(" -a ").append(shellQuote(it))
            }
            intent.categories?.forEach { category ->
                builder.append(" -c ").append(shellQuote(category))
            }
            if (intent.flags != 0) {
                builder.append(" -f ").append(intent.flags)
            }
            args.windowMode?.takeIf { it != 1 }?.let {
                builder.append(" --windowingMode ").append(it)
            }
            when {
                // 带 extras 的显式组件只能走 intent URI；action/categories/flags 已由上面的参数补上
                uri != null && (component == null || hasExtras) ->
                    builder.append(' ').append(shellQuote(uri))
                component != null ->
                    builder.append(" -n ").append(shellQuote(component.flattenToShortString()))
                uri != null ->
                    builder.append(' ').append(shellQuote(uri))
            }
            return builder.toString()
        }
    }

    /**
     * Android 14/15 的 `am start-in-vsync` 免提权兜底。
     *
     * 这是 LinkGo 的梯次 2：普通 app 进程通过 `sh -c` 调用 am，不要求 Root/Shizuku。
     * 是否真的可用与 ROM 强相关，所以失败后继续走 Assistant，而不是直接报错。
     */
    data object VsyncShell : ActivityLaunchStrategy {
        override val priority: Int = 1
        override val label: String = "VsyncShell"
        override val supportsWindowMode: Boolean = true

        override suspend fun Context.canRun(args: LaunchArgs): Boolean =
            args.intent.component != null && Build.VERSION.SDK_INT in 34..35

        override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> {
            val intent = args.intent
            val component = intent.component
                ?: return listOf(IllegalStateException("VsyncShell requires an explicit component"))
            val command = buildCommand(intent, component, args.windowMode)
            val first = TaskManagerShellExecutor.shellCommandWithOutput(
                VSYNC_TIMEOUT_MS,
                "sh",
                "-c",
                command,
            )
            if (first.exitCode == 0) return emptyList()

            // 显式参数不带 extras；再试一次完整 Intent URI，覆盖 intent:// 场景。
            val uri = runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
            if (uri != null) {
                val fallback = TaskManagerShellExecutor.shellCommandWithOutput(
                    VSYNC_TIMEOUT_MS,
                    "sh",
                    "-c",
                    "am start-in-vsync " + shellQuote(uri),
                )
                if (fallback.exitCode == 0) return emptyList()
            }
            return listOf(
                Exception(
                    first.output.ifBlank {
                        "am start-in-vsync failed (exit=${first.exitCode})"
                    }
                )
            )
        }

        private fun buildCommand(
            intent: Intent,
            component: android.content.ComponentName,
            windowMode: Int?,
        ): String {
            val builder = StringBuilder("am start-in-vsync -n ")
                .append(shellQuote(component.flattenToShortString()))
            intent.action?.takeIf { it.isNotBlank() }?.let {
                builder.append(" -a ").append(shellQuote(it))
            }
            intent.dataString?.let {
                builder.append(" -d ").append(shellQuote(it))
            }
            if (intent.flags != 0) {
                builder.append(" -f ").append(intent.flags)
            }
            windowMode?.takeIf { it != 1 }?.let {
                builder.append(" --windowingMode ").append(it)
            }
            return builder.toString()
        }

        private const val VSYNC_TIMEOUT_MS = 3_500L
    }
}

internal val activityLaunchStrategies: List<ActivityLaunchStrategy> = listOf(
    ActivityLaunchStrategy.Normal,
    ActivityLaunchStrategy.Iterative,
    ActivityLaunchStrategy.ShizukuJava,
    ActivityLaunchStrategy.ShizukuShell,
    ActivityLaunchStrategy.SamsungExploit,
    ActivityLaunchStrategy.Root,
    ActivityLaunchStrategy.VsyncShell,
    ActivityLaunchStrategy.AssistantJava,
).sortedByDescending { it.priority }

internal fun ActivityLaunchStrategy.allowedForCurrentPrivilegeMode(): Boolean =
    when (PrivilegeGateway.mode) {
        PrivilegeMode.ROOT -> when (this) {
            // Assistant 在 Root 模式下也可能靠 WRITE_SECURE_SETTINGS 工作，
            // 不再按模式整类禁用；canRun 会自己做能力判断。
            is ActivityLaunchStrategy.ShizukuJava -> false
            else -> true
        }
        PrivilegeMode.SHIZUKU -> this !is RootLaunchStrategy
    }

/** 单引号包裹；值里的单引号按 POSIX shell 规则转义。 */
internal fun shellQuote(value: String): String =
    "'" + value.replace("'", "'\\''") + "'"
