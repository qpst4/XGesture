package com.slideindex.app.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.settings.PreviousAppMode
import com.slideindex.app.util.TaskManagerUtil
import java.util.concurrent.Executors

/**
 * 「上一个应用程序」的任务级实现（与 OHO+ 一致）。
 *
 * 和旧的包名两槽位实现（[SlideIndexAccessibilityForegroundTracker.launchPreviousApp]）的本质区别：
 * 这里操作的是系统最近任务栈——把「当前任务之外、最近使用序最靠前的那个任务」用
 * `startActivityFromRecents` / `moveTaskToFront` 顶到前台。因此：
 *
 * - 任务还在 → 切回原任务（界面状态由系统恢复），不是重新启动；
 * - 任务被从最近任务里划掉 → 候选里没有它，自然顺延到下一个（OHO+ 的行为）；
 * - 分身 / 同包多任务按 taskId 区分，包名实现做不到。
 *
 * 所有特权调用都在单线程 worker 上执行：`switchToTask` 是同步 binder，不能在无障碍主线程跑；
 * 串行队列同时保证了「连按两下」按顺序推进（第二下拿到的任务栈已经包含第一下的结果）。
 */
internal class PreviousAppSwitcher(
    context: Context,
    /** 当前前台包名（由无障碍窗口树解析，桌面/自身也在内），在工作线程调用。 */
    private val currentPackage: () -> String?,
    /** 用户配置的「上一应用」黑名单。 */
    private val excludedPackages: () -> Set<String>,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "previous-app-switch").apply { isDaemon = true }
    }

    /** 上一次成功切到的任务；用于连续按时的锚点（无障碍前台包名有延迟）。 */
    private var lastSwitchedTaskId = 0
    private var lastSwitchedAtMs = 0L

    /**
     * 请求切到上一应用；实际执行异步进行。
     *
     * @param onFallback 任务级不可用（无特权 / 列表取不到 / 切换失败）且当前是「自动」模式时的回退，
     *   在主线程调用。
     */
    fun switch(mode: PreviousAppMode, onFallback: () -> Unit): Boolean {
        worker.execute {
            runCatching { runSwitch(mode, onFallback) }
                .onFailure { Log.w(TAG, "switch failed", it) }
        }
        return true
    }

    fun shutdown() {
        worker.shutdownNow()
    }

    private fun runSwitch(mode: PreviousAppMode, onFallback: () -> Unit) {
        if (!TaskManagerUtil.hasPrivilegedAccess()) {
            // 旧实现（按包名重新启动）不依赖特权，所以「自动」直接回退；严格模式提示用户。
            postToMain {
                if (mode == PreviousAppMode.AUTO) {
                    onFallback()
                } else {
                    Toast.makeText(
                        appContext,
                        R.string.previous_app_mode_requires_privilege,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            return
        }

        val selfPackage = appContext.packageName
        val homePackage = resolveHomePackage()
        val excluded = excludedPackages()
        val current = currentPackage()
        val now = SystemClock.elapsedRealtime()
        var anchorTaskId = lastSwitchedTaskId.takeIf { now - lastSwitchedAtMs <= ANCHOR_TTL_MS } ?: 0

        var tasks = loadTasks()
        if (tasks.isEmpty()) {
            // 列表拿不到（服务未就绪 / 探测失败）：按「不可用」处理，而不是静默什么都不做。
            postToMain { if (mode == PreviousAppMode.AUTO) onFallback() }
            return
        }

        val attempted = LinkedHashSet<Int>()
        while (true) {
            val target = selectPreviousAppTask(
                tasks = tasks,
                currentPackage = current,
                anchorTaskId = anchorTaskId,
                selfPackage = selfPackage,
                homePackage = homePackage,
                excludedPackages = excluded,
                excludedTaskIds = attempted,
            )
            if (target == null) {
                // 没有可切的上一应用（例如只剩一个任务）：不做动作，也不要退化成「重新打开」。
                return
            }
            if (TaskManagerUtil.switchToTask(target.taskId, target.identifier, target.topComponent)) {
                lastSwitchedTaskId = target.taskId
                lastSwitchedAtMs = SystemClock.elapsedRealtime()
                Log.i(TAG, "switch -> task=${target.taskId} pkg=${target.packageName} mode=$mode")
                return
            }
            // 任务可能刚被划掉（缓存/竞态）：排除它，重取列表再试下一个。
            attempted += target.taskId
            anchorTaskId = 0
            if (attempted.size >= MAX_ATTEMPTS) break
            tasks = loadTasks()
            if (tasks.isEmpty()) break
        }

        if (mode == PreviousAppMode.AUTO) {
            postToMain(onFallback)
        }
    }

    private fun loadTasks(): List<PreviousTaskCandidate> =
        runCatching {
            TaskManagerUtil.refreshRecentTasks().mapNotNull { it.toPreviousTaskCandidate() }
        }.getOrElse { error ->
            Log.w(TAG, "refreshRecentTasks failed", error)
            emptyList()
        }

    private fun resolveHomePackage(): String? = runCatching {
        appContext.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName
    }.getOrNull()

    private fun postToMain(block: () -> Unit) {
        mainHandler.post(block)
    }

    private companion object {
        const val TAG = "PreviousAppSwitcher"

        /** 连按时把上次切到的任务当作「当前任务」的时间窗；超过它就以无障碍解析结果为准。 */
        const val ANCHOR_TTL_MS = 3_000L

        /** 最多尝试切几个任务（第一个失败通常意味着任务刚被划掉）。 */
        const val MAX_ATTEMPTS = 2
    }
}

/** 供「上一应用」选择的目标任务（与 [TaskManagerUtil.RecentTaskRef] 解耦，便于纯函数单测）。 */
internal data class PreviousTaskCandidate(
    val taskId: Int,
    val packageName: String,
    val identifier: String,
    val topComponent: String,
)

internal fun TaskManagerUtil.RecentTaskRef.toPreviousTaskCandidate(): PreviousTaskCandidate? {
    if (taskId <= 0) return null
    val packageName = identifier.substringBefore('/').trim()
    if (packageName.isEmpty()) return null
    return PreviousTaskCandidate(
        taskId = taskId,
        packageName = packageName,
        identifier = identifier,
        topComponent = topComponent ?: identifier.takeIf { it.contains('/') } ?: "",
    )
}

/**
 * 从最近任务列表（MRU，队首为当前任务）里选出「上一应用」的目标。
 *
 * 规则：
 * 1. 先过滤掉桌面、黑名单、非法 taskId、已尝试失败的任务；
 *    **自身不再被过滤**——「上一个应用」完全可能就是本软件（例如：从 XGesture 设置页切到微信，
 *    再按「上一个应用」应该回到 XGesture）。自身只是"当前任务"，取它后面的下一个，不会自切。
 * 2. [anchorTaskId] > 0 时以它为当前任务（连续按的场景，无障碍前台包名还没更新），取它后面的第一个；
 * 3. 否则按 [currentPackage] 定位当前任务，取它后面的第一个；
 * 4. 当前任务不在列表里（在前面的是桌面 / 自身 / 取不到前台包名）时，取过滤后的第一个。
 *
 * 返回 null 表示没有可切的「上一应用」，调用方不应退化成重新启动。
 */
internal fun selectPreviousAppTask(
    tasks: List<PreviousTaskCandidate>,
    currentPackage: String?,
    anchorTaskId: Int,
    selfPackage: String,
    homePackage: String?,
    excludedPackages: Set<String>,
    excludedTaskIds: Set<Int> = emptySet(),
): PreviousTaskCandidate? {
    val usable = tasks.filter { task ->
        task.taskId > 0 &&
            task.taskId !in excludedTaskIds &&
            task.packageName.isNotBlank() &&
            // ⚠️ 不要过滤 selfPackage：真机上「上一个应用」可能就是本软件，
            // 过滤掉之后会被直接跳过（表现为"按了没反应，跳到更早的应用"）。
            task.packageName != homePackage &&
            task.packageName !in excludedPackages
    }
    if (usable.isEmpty()) return null

    val anchorIndex = if (anchorTaskId > 0) {
        usable.indexOfFirst { it.taskId == anchorTaskId }
    } else {
        -1
    }
    if (anchorIndex >= 0) return usable.getOrNull(anchorIndex + 1)

    val currentIndex = usable.indexOfFirst { it.packageName == currentPackage }
    if (currentIndex >= 0) return usable.getOrNull(currentIndex + 1)
    // 定位不到当前任务（前台包名取不到 / 当前 app 不在列表里）：取第一个"非自身"的任务，
    // 避免在看不到当前位置时把"切到自己"当成一次切换（那看起来就是按了没反应）。
    return usable.firstOrNull { it.packageName != selfPackage } ?: usable.first()
}
