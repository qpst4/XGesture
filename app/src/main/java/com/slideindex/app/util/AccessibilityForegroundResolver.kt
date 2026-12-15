package com.slideindex.app.util

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import com.slideindex.app.perf.PerfProbe
import com.slideindex.app.service.OverlayService
import com.slideindex.app.service.SlideIndexAccessibilityService
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 从无障碍窗口树解析当前前台宿主包名；比单条 WINDOW_STATE_CHANGED 更可靠（游戏/全屏视频）。
 *
 * ### 为什么必须缓存
 *
 * 真机实测（PerfProbe，51 秒交互）：本函数被调用 **1349 次（26.5 次/秒）**，
 * 累计 **13415.7ms ≈ 整段交互时间的 26%**，平均每次 **9.9ms**（正好一帧），
 * 最大 **820ms**，其中 **552 次超过一帧预算**。
 *
 * 原因是 `resolveHostPackageInner` 每次都要做一串跨进程调用：
 * `rootInActiveWindow` → `service.windows` 遍历两遍 → 每个窗口 `window.root` →
 * `imm.enabledInputMethodList`。而**前台包名一秒最多变几次**，
 * 绝大多数调用拿到的是同一个值 —— 纯重复劳动。
 *
 * 因此这里加**短 TTL 缓存**，并在无障碍窗口事件到来时主动失效（见
 * [SlideIndexAccessibilityService.onAccessibilityEvent]）。
 */
object AccessibilityForegroundResolver {

    /**
     * 缓存兜底有效期。
     *
     * **主要失效来源是事件，不是 TTL**：真实前台切换会伴随 `TYPE_WINDOW_STATE_CHANGED`，
     * 该事件里会主动调用 [invalidate]。实测把 TTL 从 150ms 放到 5000ms，
     * 冷查询次数几乎不变（3.4 → 2.9 次/秒）—— 说明绝大多数缓存失效都由事件触发，
     * TTL 到期大多被事件抢先。
     *
     * 因此 TTL 的作用是**兜底**：少数不发 `TYPE_WINDOW_STATE_CHANGED` 的场景
     * （游戏、部分全屏视频）下，保证最多 [CACHE_TTL_MS] 后自行纠正。
     * 取 1000ms 是在"兜底及时性"和"极端情况下少几次冷查询"之间的折中；
     * 注意 150ms 与 5000ms 的性能差异尚未在同会话 A/B 中量出，不要据此认定 TTL 可换性能。
     */
    private const val CACHE_TTL_MS = 1000L

    @Volatile
    private var cacheValid = false

    @Volatile
    private var cachedAtMs = 0L

    @Volatile
    private var cachedPackage: String? = null

    private val asyncRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val asyncRefreshInFlight = AtomicBoolean(false)

    /**
     * 输入法包名集合：变化极少，而 `imm.enabledInputMethodList` 是跨进程查询。
     * 缓存到下次显式失效（IME 变化会带来窗口事件）。
     */
    @Volatile
    private var imePackagesCache: Set<String>? = null

    /** 无障碍窗口事件到来时调用，丢弃前台包名与 IME 包名缓存。 */
    fun invalidate() {
        cacheValid = false
        imePackagesCache = null
    }

    /** 当前是否持有未过期的前台包名缓存（用于页内弹窗/看图/状态栏隐藏事件免冷查窗口树）。 */
    fun hasFreshCache(): Boolean =
        cacheValid && !cachedPackage.isNullOrBlank() &&
            SystemClock.uptimeMillis() - cachedAtMs < CACHE_TTL_MS

    fun resolve(context: Context): String? {
        val service = context as? AccessibilityService
            ?: SlideIndexAccessibilityService.accessibilityInstance()
        // 主进程没有无障碍实例，改读 overlay 进程广播过来的镜像。
        return service?.let(::resolveHostPackage)
            ?: com.slideindex.app.overlay.OverlayStatePort.foregroundPackage()
    }

    fun resolveHostPackage(service: AccessibilityService): String? {
        val now = SystemClock.uptimeMillis()
        if (cacheValid && now - cachedAtMs < CACHE_TTL_MS) {
            return cachedPackage
        }
        // 主线程禁止同步冷查 rootInActiveWindow / window.root：对端应用或系统无障碍服务卡顿时
        // 单次 AccessibilityInteractionClient 超时即达 5000ms，会直接打满 InputDispatcher ANR。
        // 主线程先返回上一份缓存兜底，同时切后台协程异步刷新并在包名变化时回推宿主。
        if (Looper.myLooper() == Looper.getMainLooper()) {
            triggerAsyncRefresh(service)
            return cachedPackage
        }
        val selfPackage = service.packageName
        val resolved = PerfProbe.probe("A11Y.resolveHostPackage.cold") {
            resolveHostPackageInner(service, selfPackage)
        }
        cachedPackage = resolved
        cachedAtMs = now
        cacheValid = true
        return resolved
    }

    private fun triggerAsyncRefresh(service: AccessibilityService) {
        if (!asyncRefreshInFlight.compareAndSet(false, true)) return
        val selfPackage = service.packageName
        val previousPackage = cachedPackage
        asyncRefreshScope.launch {
            try {
                val resolved = PerfProbe.probe("A11Y.resolveHostPackage.async") {
                    resolveHostPackageInner(service, selfPackage)
                }
                cachedPackage = resolved
                cachedAtMs = SystemClock.uptimeMillis()
                cacheValid = true
                if (!resolved.isNullOrBlank() && resolved != previousPackage) {
                    withContext(Dispatchers.Main) {
                        (service as? SlideIndexAccessibilityService)
                            ?.onAsyncForegroundPackageResolved(resolved)
                    }
                }
            } finally {
                asyncRefreshInFlight.set(false)
            }
        }
    }

    /**
     * 用无障碍事件自带的包名**直接播种**缓存（不查窗口树）。
     *
     * 背景：`WINDOW_STATE_CHANGED` 是"打开新 app"的必经事件。以前这里先 [invalidate]，
     * 紧接着的 [resolveHostPackage] 就**必然冷查**（历史实测 avg 9.9ms、max 820ms），
     * 正好压在浮层主线程上 —— 手势提示动画、面板、触钮都在同一根线程，于是"一开 app 就卡"。
     *
     * 事件包名在多数情况下就是宿主 Activity 的包名，所以改成：
     * - 事件包名**可信**（不是自己 / 输入法 / `android` / SystemUI，且 className 像 Activity）→
     *   直接写进缓存并续期，后续解析命中缓存，**零 IPC**；
     * - 不可信 → 返回 false，调用方维持原来的 [invalidate] + 冷查兜底。
     *
     * 判错的影响被两层兜住：TTL（[CACHE_TTL_MS]）到期自动重查；下一条不可信窗口事件也会失效重查。
     * 另外"离开按应用分档"本来就有迟滞（`EdgeOverlayHost.syncActiveGestureProfile`），
     * 短暂误判不会让触钮来回跳。
     *
     * @return true = 已播种，调用方**不要**再 [invalidate]。
     */
    fun acceptFromEvent(
        service: AccessibilityService,
        packageName: String?,
        className: String?,
    ): Boolean {
        val pkg = packageName?.takeIf { it.isNotBlank() } ?: return false
        if (!isTrustedForegroundEvent(service, pkg, className.orEmpty())) return false
        cachedPackage = pkg
        cachedAtMs = SystemClock.uptimeMillis()
        cacheValid = true
        return true
    }

    /**
     * 事件包名是否可信到可以直接当"前台包名"用。
     *
     * 规则来自通行的输入法/系统窗口过滤：系统窗口（`android`、SystemUI）、输入法、自己的包名，
     * 以及"长得像弹窗"的类名（Dialog/Popup/Toast…）都不算"切到了新 app"。
     */
    private fun isTrustedForegroundEvent(
        service: AccessibilityService,
        packageName: String,
        className: String,
    ): Boolean {
        if (packageName == ANDROID_PACKAGE || packageName == SYSTEM_UI_PACKAGE) return false
        if (!isUsableHostPackage(service, packageName, service.packageName)) return false
        if (className.isBlank()) return false
        if (NON_ACTIVITY_CLASS_HINTS.any { className.contains(it, ignoreCase = true) }) return false
        return className.contains("Activity", ignoreCase = true) ||
            className.contains("Fragment", ignoreCase = true) ||
            !className.startsWith("android.", ignoreCase = true)
    }

    private fun resolveHostPackageInner(service: AccessibilityService, selfPackage: String): String? {
        resolveFromActiveRoot(service, selfPackage)?.let { return it }
        resolveFromApplicationWindows(service, selfPackage, requireFocused = true)?.let { return it }
        resolveFromApplicationWindows(service, selfPackage, requireFocused = false)?.let { return it }
        val tracked = OverlayService.foregroundPackage
            ?: SlideIndexAccessibilityService.currentForegroundPackage()
        return tracked?.takeIf { isUsableHostPackage(service, it, selfPackage) }
    }

    private fun resolveFromActiveRoot(service: AccessibilityService, selfPackage: String): String? {
        val root = service.rootInActiveWindow ?: return null
        return try {
            root.packageName?.toString()
                ?.takeIf { isUsableHostPackage(service, it, selfPackage) }
        } finally {
            recycleNode(root)
        }
    }

    private fun resolveFromApplicationWindows(
        service: AccessibilityService,
        selfPackage: String,
        requireFocused: Boolean,
    ): String? {
        for (window in service.windows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            if (requireFocused && !window.isFocused && !window.isActive) continue
            val root = window.root ?: continue
            val packageName = try {
                root.packageName?.toString()
                    ?.takeIf { isUsableHostPackage(service, it, selfPackage) }
            } finally {
                recycleNode(root)
            }
            if (packageName != null) return packageName
        }
        return null
    }

    private fun isUsableHostPackage(
        service: AccessibilityService,
        packageName: String,
        selfPackage: String,
    ): Boolean {
        if (packageName.isBlank() || packageName == selfPackage) return false
        return !isInputMethodPackage(service, packageName)
    }

    private fun isInputMethodPackage(service: AccessibilityService, packageName: String): Boolean {
        if (packageName.contains("inputmethod", ignoreCase = true)) return true
        return imePackages(service).contains(packageName)
    }

    /** IME 包名集合，带缓存；查询失败时不缓存，下次重建。 */
    private fun imePackages(service: AccessibilityService): Set<String> {
        imePackagesCache?.let { return it }
        val imm = service.getSystemService(InputMethodManager::class.java) ?: return emptySet()
        val packages = runCatching {
            imm.enabledInputMethodList.mapTo(HashSet()) { it.packageName }
        }.getOrNull() ?: return emptySet()
        imePackagesCache = packages
        return packages
    }

    private fun recycleNode(node: AccessibilityNodeInfo?) {
        if (node == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        @Suppress("DEPRECATION")
        node.recycle()
    }

    private const val ANDROID_PACKAGE = "android"
    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

    /** 类名里出现这些词说明是弹窗/浮层，不代表"切到了新 app"。 */
    private val NON_ACTIVITY_CLASS_HINTS = listOf(
        "PopupWindow",
        "Dialog",
        "Toast",
        "PopupMenu",
        "DropDownListView",
    )
}
