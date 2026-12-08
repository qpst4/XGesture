package com.slideindex.app.util

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Bundle
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * 本应用界面（Activity）此刻是否在前台。
 *
 * 历史多进程（`:overlay`）阶段需要走 `ActivityManager.runningAppProcesses` 跨进程查询；
 * 合并回单进程后，通过 [install] 注册进程内 [Application.ActivityLifecycleCallbacks] 维护
 * 已启动 Activity 计数，正常路径零 Binder IPC（单测等未调用 [install] 的场景仍回退 AMS）。
 */
object SelfAppForeground {

    private val installed = AtomicBoolean(false)
    private val startedActivities = AtomicInteger(0)

    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) return
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    startedActivities.incrementAndGet()
                }

                override fun onActivityStopped(activity: Activity) {
                    startedActivities.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }

    fun isForeground(context: Context): Boolean {
        if (installed.get()) {
            return startedActivities.get() > 0
        }
        return runCatching {
            val manager = context.getSystemService(ActivityManager::class.java)
                ?: return@runCatching false
            val selfPackage = context.packageName
            manager.runningAppProcesses?.any { info ->
                info.processName == selfPackage &&
                    info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
            } ?: false
        }.getOrDefault(false)
    }
}
