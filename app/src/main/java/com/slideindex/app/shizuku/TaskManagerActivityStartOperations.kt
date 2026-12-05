package com.slideindex.app.shizuku

import android.content.ComponentName
import android.os.Bundle
import android.os.IBinder
import android.os.UserHandle
import android.util.Log
import java.lang.reflect.Method

/**
 * 在特权进程（shell / root）里以「系统身份」启动指定 user 下的应用，并带上 ActivityOptions。
 *
 * 为什么要绕到特权进程：
 * - 公开的跨 user API 只有 `LauncherApps.startMainActivity(component, user, bounds, opts)`，
 *   它支持 opts，但第三方身份会过 Flyme 的「选择应用（主/分身）」，前台跳板也挡不住；
 * - `am start` 虽然能避选择器，却只支持 `--windowingMode`，没有 `--bounds`，小窗尺寸会丢。
 *
 * 服务端直接调隐藏的 `ILauncherApps.startActivityAsUser`：调用方 uid 是 shell，OEM 不拦，
 * ActivityOptions 原样透传。不同 Android 版本的方法名/参数表不一样，这里按名字 + 参数个数
 * 逐个尝试（Android 14+ 是 `startActivityAsUser`，更早的是 `startMainActivity`）。
 */
internal object TaskManagerActivityStartOperations {
    private const val TAG = "TaskManagerActivityStart"
    private const val SHELL_PACKAGE = "com.android.shell"
    private const val PER_USER_RANGE = 100_000

    fun startActivityInUser(componentFlat: String?, userId: Int, options: Bundle?): Boolean {
        val component = componentFlat
            ?.let { ComponentName.unflattenFromString(it) }
            ?: return false
        if (userId < 0) return false
        val user = runCatching {
            UserHandle.getUserHandleForUid(userId * PER_USER_RANGE)
        }.getOrNull() ?: return false
        val service = launcherAppsService() ?: return false
        val methods = service.javaClass.methods

        // Android 14+：startActivityAsUser(caller, callingPackage, featureId, component, bounds, opts, user)
        methods.firstOrNull { it.name == "startActivityAsUser" && it.parameterTypes.size == 7 }?.let { method ->
            if (invoke(method, service, null, SHELL_PACKAGE, null, component, null, options, user)) {
                return true
            }
        }
        // 旧版：startMainActivity(component, user, bounds, opts)
        methods.firstOrNull { it.name == "startMainActivity" && it.parameterTypes.size == 4 }?.let { method ->
            if (invoke(method, service, component, user, null, options)) {
                return true
            }
        }
        // 部分版本多一个 callingPackage：startMainActivity(callingPackage, component, user, bounds, opts)
        methods.firstOrNull { it.name == "startMainActivity" && it.parameterTypes.size == 5 }?.let { method ->
            if (invoke(method, service, SHELL_PACKAGE, component, user, null, options)) {
                return true
            }
        }
        Log.w(TAG, "no usable start method for $component@$userId")
        return false
    }

    private fun invoke(method: Method, service: Any, vararg args: Any?): Boolean = try {
        method.invoke(service, *args)
        Log.i(TAG, "start via ${method.name}/${method.parameterTypes.size}")
        true
    } catch (error: Exception) {
        val cause = (error as? java.lang.reflect.InvocationTargetException)?.cause ?: error
        Log.w(
            TAG,
            "invoke ${method.name}/${method.parameterTypes.size} failed: " +
                "${cause.javaClass.simpleName}: ${cause.message}",
        )
        false
    }

    private fun launcherAppsService(): Any? = runCatching {
        val serviceManager = Class.forName("android.os.ServiceManager")
        val binder = serviceManager.getMethod("getService", String::class.java)
            .invoke(null, "launcherapps") as? IBinder ?: return@runCatching null
        val stub = Class.forName("android.content.pm.ILauncherApps\$Stub")
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    }.getOrNull()
}
