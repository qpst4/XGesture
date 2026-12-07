package com.slideindex.app.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.slideindex.app.settings.AppSettings
import java.util.concurrent.atomic.AtomicInteger

/**
 * 「宿主预热」：先把目标包开成小窗任务，再把真正的启动动作发进去。
 *
 * 为什么需要它：
 * - `LauncherApps.startShortcut` 不接受 ActivityOptions，快捷方式只能靠这招落进小窗；
 * - 应用内直达的 Component / Intent 走普通 `startActivity` 时，若目标 App 已有全屏任务，
 *   affinity 会复用旧任务，`setLaunchBounds` 不生效；先预热能把任务本身变成 freeform。
 *
 * 失败（目标没有 launcher Activity / 拿不到 options）返回 false，调用方回退原路径。
 */
object FreeWindowBootstrap {
    /** 宿主窗口建好到目标 Intent 发出之间的等待；沿用快捷方式链路的 480ms。 */
    const val HOST_BOOTSTRAP_DELAY_MS = 480L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger(0)

    fun run(
        context: Context,
        packageName: String,
        settings: AppSettings,
        start: () -> Unit,
    ): Boolean {
        if (packageName.isBlank() || !settings.freeWindowEnabled) return false
        // 连点两个条目时只执行最后一次，避免旧回调把新页面顶掉。
        val token = generation.incrementAndGet()
        if (!FreeWindowLauncher.launchPackageInFreeWindow(context, packageName, settings)) {
            return false
        }
        mainHandler.postDelayed(
            {
                if (generation.get() == token) start()
            },
            HOST_BOOTSTRAP_DELAY_MS,
        )
        return true
    }
}
