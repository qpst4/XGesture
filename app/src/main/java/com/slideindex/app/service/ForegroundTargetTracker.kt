package com.slideindex.app.service

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.overlay.CloneAppsIndex
import com.slideindex.app.settings.DockRecentAppsStore
import com.slideindex.app.util.TaskManagerUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 当前前台快照。
 *
 * [packageName] 只来自无障碍窗口事件（包级消费者用）；[target] 带 user。
 * `target == null` 而 `packageName != null` 表示：知道前面是哪个包，但无法确认是主实例还是分身，
 * 调用方必须按 unknown 处理，不能默认主实例（user 0）。
 */
data class ForegroundSnapshot(
    val packageName: String? = null,
    val className: String? = null,
    val target: AppTarget? = null,
    val taskId: Int? = null,
    val resolvedAtElapsedMs: Long = 0L,
)

/**
 * 全 app 唯一的“当前前台目标”来源。
 *
 * 分层：
 * - 观察层：无障碍窗口事件只送 [observeWindow]（包名 + Activity 类名 + 类名是否合法）。
 * - 身份层：这里在后台用特权任务服务核对当前前台 task 的 userId（最近任务行第 5 列）；
 *   没有分身实例的包可以直接推出 user 0，其余查不到就是 Unknown。
 *
 * 不再用“启动时 hint”推 user：那种一次性线索遇到键盘/窗口事件就会被当回主实例。
 */
object ForegroundTargetTracker {
    private const val TAG = "ForegroundTargetTracker"
    private const val DEBOUNCE_MS = 120L
    private const val RETRY_DELAY_MS = 250L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var appContext: Context? = null

    private val _state = MutableStateFlow(ForegroundSnapshot())
    val state: StateFlow<ForegroundSnapshot> = _state.asStateFlow()

    /** 只给 Dock 高亮等按目标消费的方便（feature 模块不能引用 :app 的 ForegroundSnapshot）。 */
    private val _target = MutableStateFlow<AppTarget?>(null)
    val target: StateFlow<AppTarget?> = _target.asStateFlow()

    private var generation: Long = 0L
    private var resolveJob: Job? = null

    private data class ResolvedTarget(val userId: Int, val taskId: Int?)

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * 无障碍层看到的“前台窗口”。
     *
     * 每次真实 Activity 的窗口事件都要调用——**同包名也要调**：主实例↔分身切换时
     * packageName 不变，只有重新查 task 的 userId 才能看出变化。
     *
     * @param isRealActivity ActivityClassValidator 的结果；false 时只在包名变化时清空类名，
     *                       不把弹出层 / 输入法类名当作 Activity。
     */
    fun observeWindow(packageName: String?, className: String?, isRealActivity: Boolean) {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return
        val cur = _state.value
        val samePackage = cur.packageName == pkg
        val nextClass = when {
            isRealActivity && !className.isNullOrBlank() -> className
            samePackage -> cur.className
            else -> null
        }
        val next = ForegroundSnapshot(
            packageName = pkg,
            className = nextClass,
            // 包名已经换了，旧 target 就失效；同包名则先保留旧值，解析结果回来再更新。
            target = if (samePackage) cur.target else null,
            taskId = if (samePackage) cur.taskId else null,
            resolvedAtElapsedMs = if (samePackage) cur.resolvedAtElapsedMs else 0L,
        )
        if (next != cur) publish(next)
        scheduleResolve(pkg)
    }

    private fun publish(next: ForegroundSnapshot) {
        val previous = _state.value
        _state.value = next
        _target.value = next.target
        if (previous.target != next.target) {
            Log.i(
                TAG,
                "target=${next.target} taskId=${next.taskId} pkg=${next.packageName}",
            )
        }
    }

    private fun scheduleResolve(packageName: String) {
        generation += 1
        val currentGeneration = generation
        resolveJob?.cancel()
        resolveJob = scope.launch {
            delay(DEBOUNCE_MS)
            var result = resolve(packageName)
            if (result == null) {
                // 窗口事件可能比系统任务栈更新得早：稍等一次重试，避免切完立刻显示 Unknown。
                delay(RETRY_DELAY_MS)
                result = resolve(packageName)
            }
            if (currentGeneration != generation) return@launch
            val current = _state.value
            if (current.packageName != packageName) return@launch
            if (result == null) {
                val unknown = current.copy(target = null, taskId = null, resolvedAtElapsedMs = SystemClock.elapsedRealtime())
                if (unknown != current) publish(unknown)
                return@launch
            }
            val resolvedTarget = AppTarget(packageName, result.userId)
            val next = current.copy(
                target = resolvedTarget,
                taskId = result.taskId,
                resolvedAtElapsedMs = SystemClock.elapsedRealtime(),
            )
            if (next != current) publish(next)
            appContext?.let { DockRecentAppsStore.recordTarget(it, resolvedTarget) }
        }
    }

    /**
     * 用当前前台 task 的 userId 核对。没有分身实例的包可以直接推出 user 0（无需特权）；
     * 有分身但查不到/服务过旧 → null（Unknown）。
     */
    private suspend fun resolve(packageName: String): ResolvedTarget? = withContext(Dispatchers.IO) {
        val hasClone = runCatching {
            CloneAppsIndex.clonePackages().containsKey(packageName)
        }.getOrDefault(false)
        if (!hasClone) return@withContext ResolvedTarget(0, null)

        if (!TaskManagerUtil.hasPrivilegedAccess()) return@withContext null
        val refs = runCatching { TaskManagerUtil.refreshRecentTasks() }
            .getOrNull()
            .orEmpty()
        if (refs.isEmpty()) return@withContext null
        val matching = refs.filter { taskMatchesPackage(it, packageName) }
        if (matching.isEmpty()) return@withContext null
        val frontTaskId = runCatching { TaskManagerUtil.getFrontTaskId() }.getOrNull()
        // 有权威的前台 taskId 时必须命中那一条；否则只按最近任务顺序取第一条同包任务的 user。
        val picked = if (frontTaskId != null) {
            matching.firstOrNull { it.taskId == frontTaskId }
        } else {
            matching.firstOrNull()
        } ?: return@withContext null
        if (picked.userId < 0) return@withContext null
        ResolvedTarget(picked.userId, picked.taskId)
    }

    private fun taskMatchesPackage(
        ref: TaskManagerUtil.RecentTaskRef,
        packageName: String,
    ): Boolean {
        fun matches(value: String?): Boolean {
            val v = value?.trim().orEmpty()
            if (v.isEmpty()) return false
            if (v == packageName) return true
            if (v.startsWith("$packageName/")) return true
            // Flyme 的 class-style identifier（如 `com.ss.android.ugc.aweme.SplashActivity`）。
            if (v.startsWith("$packageName.")) return true
            return false
        }
        return matches(ref.identifier) || matches(ref.topComponent)
    }
}
