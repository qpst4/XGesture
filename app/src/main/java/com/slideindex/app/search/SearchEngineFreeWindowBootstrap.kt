package com.slideindex.app.search

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.CloneAppLauncher
import com.slideindex.app.util.FreeWindowLauncher
import com.slideindex.app.util.TaskManagerUtil
import java.util.concurrent.atomic.AtomicInteger

/**
 * 搜索引擎的小窗预热：未导出的搜索页在 Shizuku 非 root 下只能走 Assistant 启动。
 *
 * 为什么需要它：shell 没有 START_ANY_ACTIVITY，`am start` / binder 启动未导出 Activity 都会
 * 失败，最后由 AssistantJava 拉起；那条路不带 windowingMode，会把已有全屏任务或新建任务开成
 * 全屏。Assistant 的 NEW_TASK 会复用同包任务，所以先把目标包的任务变成 freeform，搜索页
 * 随后就会落在这个任务里。
 *
 * 预热必须走应用索引里已验证的小窗启动链（CloneAppLauncher / 任务搬移），不能直接
 * startActivity：有分身的 App 会被 Flyme 当成第三方跳转拦截并弹「选择应用」。
 */
internal object SearchEngineFreeWindowBootstrap {
    private const val TAG = "SearchEngineBootstrap"
    private const val TASK_WAIT_TIMEOUT_MS = 1_200L
    private const val TASK_WAIT_INTERVAL_MS = 60L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger(0)

    /**
     * 异步把 [packageName] 的主用户任务预热成小窗，完成后在主线程执行 [onDone]。
     *
     * 不等待预热结果：失败时 [onDone] 仍会执行，调用方继续走原来的启动路径（最坏保持现状），
     * 不额外弹一条失败提示。返回 false 表示条件不满足，调用方应立即自己启动。
     */
    fun preheatAndThen(
        context: Context,
        packageName: String,
        settings: AppSettings,
        onDone: () -> Unit,
    ): Boolean {
        if (packageName.isBlank() || !settings.freeWindowEnabled) return false
        if (!TaskManagerUtil.hasPermission()) return false
        val appContext = context.applicationContext
        val token = generation.incrementAndGet()
        Thread {
            val ready = runCatching { ensureFreeWindowTask(appContext, packageName, settings) }
                .onFailure { Log.w(TAG, "preheat failed pkg=$packageName", it) }
                .getOrDefault(false)
            EdgeDiag.log(TAG, "preheat pkg=$packageName ready=$ready")
            mainHandler.post {
                if (generation.get() == token) onDone()
            }
        }.apply { name = "SearchEnginePreheat" }.start()
        return true
    }

    private fun ensureFreeWindowTask(
        context: Context,
        packageName: String,
        settings: AppSettings,
    ): Boolean {
        // 已有任务：原地搬进小窗并回读校验。只认主用户，避免把分身任务搬上来。
        mainUserTaskId(packageName)?.let { taskId ->
            if (TaskManagerUtil.moveTaskToFreeWindow(taskId, settings)) return true
        }

        // 没有任务（或搬移失败）：按应用索引已验证的小窗链起宿主。
        val launched = runCatching {
            CloneAppLauncher.launch(context, packageName, 0, settings, fullscreen = false)
        }.getOrDefault(false) || runCatching {
            FreeWindowLauncher.launchPackageInFreeWindow(context, packageName, settings)
        }.getOrDefault(false)
        if (!launched) return false

        // launch() 返回 true 只代表请求已受理；等任务真正出现后，再确认它确实是 freeform。
        val deadline = SystemClock.elapsedRealtime() + TASK_WAIT_TIMEOUT_MS
        while (true) {
            mainUserTaskId(packageName)?.let { taskId ->
                // 搬移自带重试与回读校验；这里失败一次就结束，不能在轮询里反复重试。
                return TaskManagerUtil.moveTaskToFreeWindow(taskId, settings)
            }
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) return false
            Thread.sleep(minOf(TASK_WAIT_INTERVAL_MS, remaining))
        }
    }

    /** 只看当前用户（主实例）的任务；老服务读不到 userId 时按 -1 兼容。 */
    private fun mainUserTaskId(packageName: String): Int? =
        TaskManagerUtil.refreshRecentTasks()
            .firstOrNull { task ->
                (task.userId == 0 || task.userId < 0) && isTaskForPackage(task, packageName)
            }
            ?.taskId

    private fun isTaskForPackage(task: TaskManagerUtil.RecentTaskRef, packageName: String): Boolean {
        val component = task.topComponent?.takeIf { it.isNotBlank() } ?: task.identifier
        return component == packageName ||
            component.substringBefore('/') == packageName ||
            component.startsWith("$packageName.")
    }
}
