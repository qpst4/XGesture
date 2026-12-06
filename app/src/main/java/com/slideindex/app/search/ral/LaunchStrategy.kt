/**
 * Based on [Root Activity Launcher](https://github.com/zacharee/RootActivityLauncher) (GPL-3.0).
 */
package com.slideindex.app.search.ral

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.shizuku.TaskManagerShellExecutor
import com.slideindex.app.util.TaskManagerUtil
import rikka.shizuku.Shizuku

internal interface LaunchStrategy {
    val priority: Int
        get() = 0

    val label: String

    suspend fun Context.canRun(args: LaunchArgs): Boolean = true

    /** 该策略是否能把 windowMode 带进启动命令；不支持的策略在需要小窗时排到后面。 */
    val supportsWindowMode: Boolean
        get() = false

    suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable>
}

internal interface CommandLaunchStrategy : LaunchStrategy {
    fun makeCommand(args: LaunchArgs): String
}

internal interface BinderWrapperLaunchStrategy : LaunchStrategy, BinderWrapper {
    suspend fun Context.callLaunch(intent: Intent)

    override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> =
        try {
            callLaunch(args.intent)
            emptyList()
        } catch (error: Throwable) {
            Log.e(PrivilegedActivityLauncher.TAG, "Failure to launch through ${this::class.java.simpleName}", error)
            listOf(error)
        }
}

internal interface ShizukuLaunchStrategy : BinderWrapperLaunchStrategy, ShizukuBinderWrapperHost {
    override suspend fun Context.canRun(args: LaunchArgs): Boolean =
        PrivilegeGateway.isShizukuMode() &&
            Shizuku.pingBinder() && (hasShizukuPermission || requestShizukuPermission())
}

internal interface BinderActivityLaunchStrategy : BinderWrapperLaunchStrategy {
    override val priority: Int
        get() = 2

    override suspend fun Context.callLaunch(intent: Intent) {
        val wrappedBinder = wrapBinder(HiddenFrameworkAccess.activityServiceBinder())
        val activityManager = HiddenFrameworkAccess.bindActivityManager(wrappedBinder)
        val (_, callingPackage) = getUidAndPackage()
        val result = HiddenFrameworkAccess.startActivity(activityManager, callingPackage, intent)
        HiddenFrameworkAccess.requireStartSuccess(result)
    }
}

internal interface RootLaunchStrategy : CommandLaunchStrategy {
    override suspend fun Context.canRun(args: LaunchArgs): Boolean =
        PrivilegeGateway.isRootMode() && TaskManagerUtil.peekPrivilegedAccess()

    override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> {
        val result = TaskManagerUtil.runShellCommandLine(
            makeCommand(args),
            useRoot = true,
            timeoutMs = TaskManagerShellExecutor.SHELL_COMMAND_TIMEOUT_MS,
        )
        return if (result.exitCode == 0) {
            emptyList()
        } else {
            listOf(Exception(result.output.ifBlank { "am start failed (exit=${result.exitCode})" }))
        }
    }
}

internal interface IterativeLaunchStrategy : LaunchStrategy {
    fun extraFlags(): Int? = null

    override suspend fun Context.canRun(args: LaunchArgs): Boolean =
        args.filters.isNotEmpty()

    suspend fun Context.performLaunch(args: LaunchArgs, intent: Intent)

    override suspend fun Context.tryLaunch(args: LaunchArgs): List<Throwable> {
        val errors = mutableListOf<Throwable>()
        args.filters.forEach { filter ->
            try {
                val variant = Intent(args.intent)
                extraFlags()?.let(variant::addFlags)
                variant.categories?.clear()
                variant.action = if (filter.countActions() > 0) {
                    filter.getAction(0)
                } else {
                    Intent.ACTION_MAIN
                }
                variant.data = if (filter.countDataSchemes() > 0) {
                    "${filter.getDataScheme(0)}://yes".toUri()
                } else {
                    null
                }
                filter.categoriesIterator()?.forEach(variant::addCategory)
                performLaunch(args, variant)
                return emptyList()
            } catch (error: Throwable) {
                Log.e(PrivilegedActivityLauncher.TAG, "Error with alternative filter", error)
                errors += error
            }
        }
        return errors
    }
}
