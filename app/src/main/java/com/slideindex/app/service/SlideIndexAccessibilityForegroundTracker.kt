package com.slideindex.app.service

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import android.view.accessibility.AccessibilityEvent
import com.slideindex.app.overlay.EdgeOverlayHost
import com.slideindex.app.util.AccessibilityForegroundResolver
import com.slideindex.app.util.SelfAppForeground

internal class SlideIndexAccessibilityForegroundTracker(
    private val service: SlideIndexAccessibilityService,
    private val overlayHost: () -> EdgeOverlayHost?,
    private val onMaybeOtp: () -> Unit,
    private val onSyncLockScreen: () -> Unit,
    /** 用户配置的“切换上一应用”黑名单包名。 */
    private val excludedPackageProvider: () -> Set<String>
) {
    var prevPackageName: String? = null
        private set
    var currPackageName: String? = null
        private set
    var currClassName: String? = null
        private set

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 上一次真正执行过窗口变更重活的时间戳（[SystemClock.uptimeMillis]）。 */
    private var lastWindowChangeWorkAtMs = 0L

    /** 冷却窗口内是否已排了一次尾随执行，保证事件风暴结束后仍以最终状态收口。 */
    private var windowChangeWorkScheduled = false

    private val coalescedWindowChangeWork = Runnable { runWindowChangeWork() }

    /** 上一次真正读过 `service.windows` 判定锁屏的时间戳。 */
    private var lastLockScreenWorkAtMs = 0L

    /** 系统已启用输入法的包名；带 60s TTL 缓存，避免每次切页面/切 App 同步走 IMMS IPC。 */
    private var cachedImePackages: Set<String>? = null
    private var imePackagesCachedAtMs = 0L

    /** `getLaunchIntentForPackage` 缓存：单次切页面最多被查 3 遍，缓存 60s 避免重复打 PMS IPC。 */
    private data class LaunchIntentCacheEntry(val hasLaunchIntent: Boolean, val cachedAtMs: Long)
    private val launchIntentCache = android.util.LruCache<String, LaunchIntentCacheEntry>(256)

    fun handleWindowStateChanged(event: AccessibilityEvent) {
        // 锁屏判定要读一次 `service.windows`（+ KeyguardManager）。它和前台解析、IME 探测串在
        // 同一个事件回调里，逐条执行等于一次切前台付 3~4 次全量窗口遍历。
        // 锁屏态不会在一帧内翻转，真正的硬边界是亮灭屏广播，所以这里同样走 TTL 节流。
        syncLockScreenThrottled()
        val selfPackage = service.applicationContext.packageName
        val resolvedPackage = AccessibilityForegroundResolver.resolveHostPackage(service)
        val eventPackage = event.packageName?.toString()?.takeIf { it.isNotBlank() }
        val selfAppForeground = isSelfAppForeground()
        // 本包事件只有一种情况该进历史：本应用页面真的在前台。
        // 本应用浮层盖在别的应用上时，主进程不在前台，仍按“非本包宿主”处理。
        val allowSelfPackage = eventPackage == selfPackage && selfAppForeground
        val packageName = resolveForegroundPackageForTracking(
            resolvedPackage = resolvedPackage,
            eventPackage = eventPackage,
            selfPackage = selfPackage,
            hasLaunchIntent = ::hasLaunchIntent,
            allowSelfPackage = allowSelfPackage
        )
        if (packageName.isNullOrBlank() || (packageName == selfPackage && !allowSelfPackage)) {
            overlayHost()?.refreshOverlaySuppression()
            return
        }
        val className = event.className?.toString()?.takeIf { it.isNotBlank() } ?: ""
        if (!isImePackageOrClass(packageName, className)) {
            val isRealActivity =
                com.slideindex.app.util.ActivityClassValidator.isRealActivity(service, packageName, className)
            if (isRealActivity) currClassName = className
            // 统一由 ForegroundTargetTracker 解析目标（自带 user）；同包名的事件也必须送进去：
            // 主实例 ↔ 分身切换时 packageName 不变，只能靠重新查前台 task 的 userId 识别。
            ForegroundTargetTracker.observeWindow(packageName, className, isRealActivity)
        }

        overlayHost()?.updateForegroundPackage(packageName)
        com.slideindex.app.overlay.OverlayStatePort.publish(service, "foregroundPackage")
        // 前台已切到**别的应用**，说明"为外部编辑页让位"的挂起态该结束了：
        // 若圆环/轮盘还卡在挂起态（跨进程回调丢失、或编辑页没走正常返回），在这里兜底恢复，
        // 避免出现"圆环/轮盘不显示、悬浮球也不见"的悬挂状态。
        //
        // 注意：必须确认"我们自己的界面也不在前台"才允许自愈。
        // 进编辑页的那一瞬间，前台事件里先到的是过渡态的"非本应用"包名，
        // 若不加这层判断，会把刚挂起的圆环立刻恢复出来（真机：第一次进自定义图标页圆环不收起）。
        if (!selfAppForeground) {
            runCatching { com.slideindex.app.overlay.ringlauncher.RingLauncherOverlayWindow.selfHealAfterExternalActivity() }
            runCatching { com.slideindex.app.overlay.corner.CornerGestureHost.selfHealAfterExternalActivity() }
        }
        when (val update = computeWindowStatePackageUpdate(
                packageName = packageName,
                selfPackageName = service.applicationContext.packageName,
                prevPackageName = prevPackageName,
                currPackageName = currPackageName,
                hasLaunchIntent = hasLaunchIntent(packageName),
                allowSelfPackage = allowSelfPackage,
                excludedPackages = excludedPackages()
            )) {
            null,
            is WindowStatePackageUpdate.ForegroundOnly,
            -> return
            WindowStatePackageUpdate.SamePackage -> onMaybeOtp()
            is WindowStatePackageUpdate.Tracked -> {
                val changedPackage = update.currPackageName != currPackageName
                prevPackageName = update.prevPackageName
                currPackageName = update.currPackageName
                if (changedPackage) {
                    com.slideindex.app.display.DisplayEyeCareEngine.onAppSwitch(service)
                }
                onMaybeOtp()
            }
        }
    }

    /**
     * 本应用（主进程，编辑页等 UI 所在进程）此刻是否在前台。
     *
     * 用来避免"前台事件过渡态"误判：进入自己的编辑页那一瞬间，前台事件里可能先到
     * 一个非本应用的包名，这时不能当成"外部编辑页已经离开"，否则会把刚挂起的
     * 圆环 / 轮盘立刻恢复出来。
     */
    private fun isSelfAppForeground(): Boolean =
        SelfAppForeground.isForeground(service.applicationContext)

    /**
     * `TYPE_WINDOWS_CHANGED` 的处理入口。
     *
     * 这类事件由输入法弹收、Toast、弹窗、列表内容变化高频触发（真机上前台是第三方短视频页时
     * 可持续到每秒几十条），而下面每一步都是跨进程或全窗口树遍历级别的开销：
     * `onSyncLockScreen()` 要读一次 `service.windows`，`resolveHostPackage()` 在缓存失效时
     * 还要再遍历两遍窗口树并取每个窗口的 `root`。逐条执行等于把主线程交给事件风暴。
     *
     * 因此这里做**前沿 + 尾随合并**：冷却窗口内的重复事件不再各自执行，只在窗口结束时补一次，
     * 既把重活压到 ≤ [WINDOWS_CHANGED_COALESCE_MS] 一次，又保证最终状态一定会被处理到
     * （不会像纯节流那样把最后一个事件丢掉、停在过期包名上）。
     */
    fun handleWindowsChanged() {
        val now = SystemClock.uptimeMillis()
        val elapsed = now - lastWindowChangeWorkAtMs
        if (elapsed >= WINDOWS_CHANGED_COALESCE_MS) {
            runWindowChangeWork()
            return
        }
        if (windowChangeWorkScheduled) return
        windowChangeWorkScheduled = true
        mainHandler.postDelayed(coalescedWindowChangeWork, WINDOWS_CHANGED_COALESCE_MS - elapsed)
    }

    private fun runWindowChangeWork() {
        mainHandler.removeCallbacks(coalescedWindowChangeWork)
        windowChangeWorkScheduled = false
        lastWindowChangeWorkAtMs = SystemClock.uptimeMillis()

        syncLockScreenThrottled()
        val selfPackage = service.applicationContext.packageName
        val selfAppForeground = isSelfAppForeground()
        // 本应用页面在前台时，resolver 的兜底可能还停在上一个外部应用；
        // 仅当 isSelfAppForeground() 为真时才补查一次 activeRoot，避免常规切 App 时在主线程发同步 A11y IPC。
        val resolvedPackage = if (selfAppForeground &&
            service.rootInActiveWindow?.packageName?.toString() == selfPackage
        ) {
            selfPackage
        } else {
            AccessibilityForegroundResolver.resolveHostPackage(service)
        }
        if (resolvedPackage != null) {
            // 窗口树有时比 WINDOW_STATE_CHANGED 先看到新包名（例如只有窗口增删的事件）。
            // 包名一变就更新快照并重新解析 user；同包名（主↔分身）的切换仍由窗口状态事件负责。
            if (ForegroundTargetTracker.state.value.packageName != resolvedPackage) {
                ForegroundTargetTracker.observeWindow(resolvedPackage, null, isRealActivity = false)
            }
            overlayHost()?.updateForegroundPackage(resolvedPackage)
            com.slideindex.app.overlay.OverlayStatePort.publish(service, "windowsChanged")
        } else {
            overlayHost()?.refreshOverlaySuppression()
        }
    }

    /**
     * 锁屏判定也要读 `service.windows`（见 `SlideIndexAccessibilityWatchdog.syncLockScreenState`），
     * 所以按 [LOCK_SCREEN_WORK_TTL_MS] 节流。锁屏态不会在一帧内来回翻转，节流不影响正确性；
     * 真正的硬边界（亮灭屏广播）走 `syncLockScreenState()`，不走这里。
     */
    private fun syncLockScreenThrottled() {
        val now = SystemClock.uptimeMillis()
        if (now - lastLockScreenWorkAtMs < LOCK_SCREEN_WORK_TTL_MS) return
        lastLockScreenWorkAtMs = now
        onSyncLockScreen()
    }

    /** 只读窥视「上一个应用程序」即将切回的目标包名（不改状态），用于动态图标与小窗打开。 */
    fun peekPreviousPackageName(): String? {
        val plan = computeLaunchPreviousAppPlan(
            prevPackageName = prevPackageName,
            currPackageName = currPackageName,
            activePackageName = resolveActivePackageForPreviousApp(
                resolvedHostPackage = AccessibilityForegroundResolver.resolveHostPackage(service),
                rootActivePackage = service.rootInActiveWindow?.packageName?.toString(),
                selfPackage = service.applicationContext.packageName,
                hasLaunchIntent = ::hasLaunchIntent,
                allowSelfPackage = isSelfAppForeground()
            ),
            excludedPackages = excludedPackages()
        ) ?: return null
        return when (plan) {
            is LaunchPreviousAppPlan.LaunchCurrent -> plan.packageName
            is LaunchPreviousAppPlan.SwapToPrevious -> plan.targetPackage
        }
    }

    fun launchPreviousApp(): Boolean {
        val plan = computeLaunchPreviousAppPlan(
            prevPackageName = prevPackageName,
            currPackageName = currPackageName,
            activePackageName = resolveActivePackageForPreviousApp(
                resolvedHostPackage = AccessibilityForegroundResolver.resolveHostPackage(service),
                rootActivePackage = service.rootInActiveWindow?.packageName?.toString(),
                selfPackage = service.applicationContext.packageName,
                hasLaunchIntent = ::hasLaunchIntent,
                allowSelfPackage = isSelfAppForeground()
            ),
            excludedPackages = excludedPackages()
        ) ?: return false
        return when (plan) {
            is LaunchPreviousAppPlan.LaunchCurrent -> {
                val launched = launchPackage(plan.packageName)
                if (launched) {
                    // 先通知宿主：它靠旧值判重并刷新按应用隐藏/分档；提前改全局包名会让这次通知被跳过。
                    overlayHost()?.updateForegroundPackage(plan.packageName)
                    OverlayService.foregroundPackage = plan.packageName
                }
                launched
            }
            is LaunchPreviousAppPlan.SwapToPrevious -> {
                if (launchPackage(plan.targetPackage)) {
                    prevPackageName = plan.newPrevPackageName
                    currPackageName = plan.newCurrPackageName
                    overlayHost()?.updateForegroundPackage(plan.newCurrPackageName)
                    OverlayService.foregroundPackage = plan.newCurrPackageName
                    true
                } else {
                    false
                }
            }
        }
    }

    private fun launchPackage(packageName: String): Boolean {
        val intent = service.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            service.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun hasLaunchIntent(packageName: String): Boolean {
        val now = SystemClock.uptimeMillis()
        val cached = launchIntentCache.get(packageName)
        if (cached != null && now - cached.cachedAtMs < PACKAGE_CACHE_TTL_MS) {
            return cached.hasLaunchIntent
        }
        val result = service.packageManager.getLaunchIntentForPackage(packageName) != null
        launchIntentCache.put(packageName, LaunchIntentCacheEntry(result, now))
        return result
    }

    private fun excludedPackages(): Set<String> {
        val imes = currentImePackages()
        val userExcluded = excludedPackageProvider()
        if (userExcluded.isEmpty()) return imes
        return userExcluded + imes
    }

    private fun currentImePackages(): Set<String> {
        val now = SystemClock.uptimeMillis()
        val cached = cachedImePackages
        if (cached != null && now - imePackagesCachedAtMs < PACKAGE_CACHE_TTL_MS) {
            return cached
        }
        val fresh = detectImePackages()
        cachedImePackages = fresh
        imePackagesCachedAtMs = now
        return fresh
    }

    private fun detectImePackages(): Set<String> {
        val inputMethodManager = runCatching {
            service.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        }.getOrNull() ?: return emptySet()
        return runCatching {
            inputMethodManager.enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun isImePackageOrClass(packageName: String, className: String): Boolean {
        if (packageName.isBlank()) return false
        if (packageName in currentImePackages()) return true
        if (className.contains("inputmethod", ignoreCase = true) ||
            className.contains("InputMethodService", ignoreCase = true) ||
            className.startsWith("android.inputmethodservice.") ||
            className == "android.widget.PopupWindow" ||
            className == "android.widget.Toast"
        ) {
            return true
        }
        return false
    }

    companion object {
        /**
         * `TYPE_WINDOWS_CHANGED` 的最短处理间隔。与无障碍配置里的 `notificationTimeout="100"`
         * 同量级：即使系统把事件按 10 次/秒投递过来，重活也只按这个间隔跑一次。
         */
        private const val WINDOWS_CHANGED_COALESCE_MS = 200L

        /** 锁屏判定（读 `service.windows`）的最短间隔。 */
        private const val LOCK_SCREEN_WORK_TTL_MS = 500L

        /** 包级静态属性（launchIntent / 已启用输入法列表）内存缓存有效期。 */
        private const val PACKAGE_CACHE_TTL_MS = 60_000L
    }
}

internal sealed interface WindowStatePackageUpdate {
    data class ForegroundOnly(val packageName: String) : WindowStatePackageUpdate
    data object SamePackage : WindowStatePackageUpdate
    data class Tracked(
        val prevPackageName: String?,
        val currPackageName: String?,
        val packageName: String
    ) : WindowStatePackageUpdate
}

internal fun computeWindowStatePackageUpdate(
    packageName: String,
    selfPackageName: String,
    prevPackageName: String?,
    currPackageName: String?,
    hasLaunchIntent: Boolean,
    allowSelfPackage: Boolean = false,
    excludedPackages: Set<String> = emptySet()
): WindowStatePackageUpdate? {
    if (packageName.isBlank()) return null
    if (packageName == selfPackageName && !allowSelfPackage) return null
    if (packageName in excludedPackages) return null
    if (!hasLaunchIntent) {
        return WindowStatePackageUpdate.ForegroundOnly(packageName)
    }
    if (currPackageName == packageName) {
        return WindowStatePackageUpdate.SamePackage
    }
    var newPrev = currPackageName
    val newCurr = packageName
    if (newPrev == null) {
        newPrev = newCurr
    }
    return WindowStatePackageUpdate.Tracked(
        prevPackageName = newPrev,
        currPackageName = newCurr,
        packageName = packageName
    )
}

internal sealed interface LaunchPreviousAppPlan {
    data class LaunchCurrent(val packageName: String) : LaunchPreviousAppPlan
    data class SwapToPrevious(
        val targetPackage: String,
        val newPrevPackageName: String?,
        val newCurrPackageName: String?
    ) : LaunchPreviousAppPlan
}

internal fun resolveForegroundPackageForTracking(
    resolvedPackage: String?,
    eventPackage: String?,
    selfPackage: String,
    hasLaunchIntent: (String) -> Boolean,
    allowSelfPackage: Boolean = false
): String? {
    val resolved = resolvedPackage
        ?.takeIf {
            it.isNotBlank() &&
                (allowSelfPackage || it != selfPackage) &&
                hasLaunchIntent(it)
        }
    val event = eventPackage
        ?.takeIf {
            it.isNotBlank() &&
                (allowSelfPackage || it != selfPackage) &&
                hasLaunchIntent(it)
        }
    // 全屏 overlay（如小组件面板）仍显示时，resolveHostPackage 可能滞后于真实前台；
    // WINDOW_STATE_CHANGED 的 event 反映最新切换，与 resolved 冲突时以 event 为准。
    if (event != null && resolved != null && event != resolved) {
        return event
    }
    return resolved ?: eventPackage?.takeUnless {
        it.isBlank() || (!allowSelfPackage && it == selfPackage)
    }
}

internal fun resolveActivePackageForPreviousApp(
    resolvedHostPackage: String?,
    rootActivePackage: String?,
    selfPackage: String,
    hasLaunchIntent: (String) -> Boolean,
    allowSelfPackage: Boolean = false
): String? {
    val resolved = resolvedHostPackage
        ?.takeIf {
            it.isNotBlank() &&
                (allowSelfPackage || it != selfPackage) &&
                hasLaunchIntent(it)
        }
    val root = rootActivePackage
        ?.takeIf {
            it.isNotBlank() &&
                (allowSelfPackage || it != selfPackage) &&
                hasLaunchIntent(it)
        }
    // 主进程在前台且 activeRoot 就是本应用：此时 root 是真实页面，不能被滞后的底层宿主覆盖。
    if (allowSelfPackage && root == selfPackage) return root
    // 本应用浮层盖在第三方应用上时，rootInActiveWindow 指向本应用，应以 resolveHostPackage 的底层宿主为准。
    return when {
        resolved != null && root != null && resolved != root -> resolved
        resolved != null -> resolved
        else -> root
    }
}

internal fun computeLaunchPreviousAppPlan(
    prevPackageName: String?,
    currPackageName: String?,
    activePackageName: String?,
    excludedPackages: Set<String> = emptySet()
): LaunchPreviousAppPlan? {
    val prevPkgName = prevPackageName?.takeIf { it !in excludedPackages }
    val curPkgName = currPackageName?.takeIf { it !in excludedPackages }
    if (prevPkgName.isNullOrEmpty() || curPkgName.isNullOrEmpty()) return null
    if (activePackageName != curPkgName) {
        return LaunchPreviousAppPlan.LaunchCurrent(curPkgName)
    }
    if (prevPkgName == curPkgName) return null
    return LaunchPreviousAppPlan.SwapToPrevious(
        targetPackage = prevPkgName,
        newPrevPackageName = curPkgName,
        newCurrPackageName = prevPkgName
    )
}
