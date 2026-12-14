package com.slideindex.app.clipboardoverlay.capsule

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.doOnLayout
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.overlay.ImeBoundsDetector
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.ScreenOffDismissReceiver
import com.slideindex.app.overlay.WindowAttachment
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.ClipboardLinkCapsuleLimits
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import com.slideindex.app.util.LockScreenState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 剪贴板链接悬浮胶囊（移植自 LinkGo-X `overlay/ClipboardCapsuleOverlay.kt`）。
 *
 * 保留的行为：
 * - 贴边渲染：单链接一颗胶囊、多链接纵向阵列，靠屏幕左侧或右侧停靠；
 * - 手势：轻点直达 / 下滑小窗打开 / 任意水平方向甩出关闭 / 长按 320ms 后拖动改位置（松手吸附到最近竖边并落盘）；
 * - 自动消失（默认 5 秒）与「点击外部立即收起」；
 * - 键盘弹出时整体上移，避免贴在键盘后面；
 * - 深度解析完成后原地刷新某一条的目标应用（宽度弹性动画由 Compose 的 animateContentSize 负责）。
 *
 * 与 LinkGo-X 的差异（都是本项目宿主约束，不是行为裁剪）：
 * - UI 用 Compose 写（项目统一控件栈 / 主题 / 手势），不再手绘 Canvas；
 * - 键盘避让只在挂窗时算一次顶缘（`ImeBoundsDetector`），胶囊生命周期只有几秒，不再挂全局 IME 监听；
 * - 窗口改用 `OverlayWindowTypes.captureOverlayWindowType`，无障碍在线时走 ACCESSIBILITY_OVERLAY。
 */
internal object ClipboardLinkCapsuleOverlay {

    private const val TAG = "ClipboardLinkCapsule"

    private const val ENTER_ANIM_MS = 260
    private const val EXIT_ANIM_MS = 200
    private const val SNAP_ANIM_MS = 160
    private const val STAGGER_DELAY_MS = 45L
    private const val EDGE_MARGIN_DP = 0
    private const val EDGE_SAFETY_PADDING_DP = 16
    private const val TOUCH_OVERSCROLL_DP = 16
    private const val MIN_EDGE_DP = 8
    private const val IME_GAP_DP = 12
    private const val ACTION_ANIM_MS = 100L
    /** 退场动画没回调时的兜底余量：正常路径由动画结束回调摘窗，这里只防动画被取消。 */
    private const val EXIT_FALLBACK_GRACE_MS = 600L

    /** 一次展示的可变 UI 状态；窗口存活期间只有一个实例。 */
    internal class CapsuleUiState {
        var chips by mutableStateOf<List<CapsuleChip>>(emptyList())
        var edge by mutableStateOf(ClipboardLinkCapsuleLimits.EDGE_DEFAULT)
        /** 胶囊高度（dp）：图标、字号、内边距按它等比派生。 */
        var sizeDp by mutableFloatStateOf(ClipboardLinkCapsuleLimits.SIZE_DEFAULT_DP)
        /** 多链接阵列的纵向间距（dp）。 */
        var spacingDp by mutableFloatStateOf(ClipboardLinkCapsuleLimits.SPACING_DEFAULT_DP)
        /** 显示样式：sentence / icon_and_name / name / icon。 */
        var displayStyle by mutableStateOf(ClipboardLinkCapsuleLimits.DISPLAY_SENTENCE)
        /** 每次挂窗 +1，Compose 靠它重放入场动画（首帧化好后再 +1，避免先画在左上角）。 */
        var enterNonce by mutableIntStateOf(0)
        var exiting by mutableStateOf(false)
        var launchingIndex by mutableIntStateOf(-1)
        var launchingReverse by mutableStateOf(false)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val attachment = WindowAttachment("clipboard-link-capsule")

    private var rootView: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var hostContext: Context? = null
    private var windowManager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var uiState: CapsuleUiState? = null
    private var screenOffReceiver: ScreenOffDismissReceiver? = null
    private var settingsRepository: SettingsRepository? = null

    private var screenW = 0
    private var screenH = 0
    private var baseY = 0
    private var anchorEdge = ClipboardLinkCapsuleLimits.EDGE_DEFAULT
    private var anchorYRatio = ClipboardLinkCapsuleLimits.Y_RATIO_DEFAULT
    private var dismissOnOutside = true

    private var autoDismissMs = 5_000L
    private var dragging = false
    private var snapping = false
    private var snapAnimator: ValueAnimator? = null
    private var onAction: ((CapsuleChip, Boolean) -> Unit)? = null

    private val configCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            // 转屏后窗口尺寸/坐标语义都变了：这次胶囊直接收起，比放到错位置更合理。
            dismiss(reason = "config")
        }

        override fun onLowMemory() = Unit
    }

    private val dismissRunnable = Runnable { dismiss(reason = "timeout") }
    private val removeRunnable = Runnable { removeNow() }
    private val actionRunnable = Runnable { performPendingAction() }

    val isShowing: Boolean get() = rootView?.isAttachedToWindow == true

    /**
     * 弹出一组胶囊。返回 false 表示这次没挂上窗（缺悬浮窗权限 / 锁屏 / 空阵列），
     * 调用方仍可只依赖通知，不要据此中断其它反馈。
     */
    fun show(
        context: Context,
        plan: CapsulePlan,
        settings: AppSettings,
        onAction: (chip: CapsuleChip, reverse: Boolean) -> Unit,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, plan, settings, onAction) }
            return true
        }
        if (plan.isEmpty) return false
        if (LockScreenState.isActive(context)) {
            Log.d(TAG, "skip show: screen locked")
            return false
        }
        val host = MessageOverlayHost.resolveHostContext(context) ?: run {
            Log.d(TAG, "skip show: no overlay host (permission missing)")
            return false
        }
        removeNow()

        val state = CapsuleUiState().apply {
            chips = plan.chips
            edge = ClipboardLinkCapsuleLimits.normalizeEdge(settings.clipboardLinkCapsuleEdge)
            sizeDp = ClipboardLinkCapsuleLimits.coerceSizeDp(settings.clipboardLinkCapsuleSizeDp)
            spacingDp = ClipboardLinkCapsuleLimits.coerceSpacingDp(settings.clipboardLinkCapsuleSpacingDp)
            displayStyle =
                ClipboardLinkCapsuleLimits.normalizeDisplayStyle(settings.clipboardLinkCapsuleDisplayStyle)
        }
        uiState = state
        this.onAction = onAction
        hostContext = host
        settingsRepository = OverlayDependencyAccess.overlayDependencies(host)?.settingsRepository
        anchorEdge = state.edge
        anchorYRatio = ClipboardLinkCapsuleLimits.coerceYRatio(settings.clipboardLinkCapsuleYRatio)
        dismissOnOutside = settings.clipboardLinkCapsuleDismissOnTouchOutside
        autoDismissMs = ClipboardLinkCapsuleLimits.coerceAutoDismissSeconds(
            settings.clipboardLinkCapsuleAutoDismissSeconds,
        ) * 1_000L

        return runCatching { attach(host, settings) }.getOrElse { error ->
            Log.e(TAG, "attach failed", error)
            removeNow()
            false
        }
    }

    /** 深度解析完成后原地换掉某一条的目标应用/文案；窗口没在展示时静默忽略。 */
    fun updateChip(index: Int, target: CapsuleTarget) {
        mainHandler.post {
            val state = uiState ?: return@post
            if (index !in state.chips.indices) return@post
            if (state.exiting) return@post
            val current = state.chips[index]
            state.chips = state.chips.toMutableList().also {
                it[index] = current.copy(
                    label = target.label?.takeIf(String::isNotBlank) ?: current.label,
                    kind = target.kind,
                    icon = target.icon ?: current.icon,
                    // 解析结果（或超时兜底）落地后，把图标位的 spinner 换回来。
                    resolving = false,
                    // 点击执行的目标也跟着换成最新一次结果。
                    route = target.route ?: current.route,
                )
            }
        }
    }

    fun dismiss() {
        mainHandler.post { dismiss(reason = "external") }
    }

    /**
     * 短链解析完成后整体替换胶囊阵列（数量可能从 1 个变成多个）。
     *
     * 为什么不是 [updateChip]：短链解析后真实地址可能命中**多条**规则，逐条替换表达不了
     * 「一条链接 → 多个胶囊」，只能整份换掉。
     */
    fun updatePlan(plan: CapsulePlan) {
        mainHandler.post {
            val state = uiState ?: return@post
            if (state.exiting) return@post
            state.chips = plan.chips
        }
    }

    /**
     * 兜底：把所有胶囊的「图标位转圈」收掉。
     *
     * 正常路径由 [updateChip] 负责；但只要有一条分支没走到（多链接、多规则、解析超时），
     * 没清掉的 spinner 会一直转到胶囊自动收起。这里提供一个不挑 index 的出口。
     */
    fun clearResolving() {
        mainHandler.post {
            val state = uiState ?: return@post
            if (state.exiting) return@post
            if (state.chips.none { it.resolving }) return@post
            state.chips = state.chips.map { chip ->
                if (chip.resolving) chip.copy(resolving = false) else chip
            }
        }
    }

    /** 立即摘窗（不经退场动画），给"要确认下一个胶囊"的链路用。 */
    fun removeNow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { removeNow() }
            return
        }
        mainHandler.removeCallbacks(dismissRunnable)
        mainHandler.removeCallbacks(removeRunnable)
        mainHandler.removeCallbacks(actionRunnable)
        screenOffReceiver?.unregister()
        screenOffReceiver = null
        hostContext?.let { runCatching { it.unregisterComponentCallbacks(configCallbacks) } }
        snapAnimator?.cancel()
        snapAnimator = null
        snapping = false
        dragging = false

        val view = rootView
        val compose = composeView
        val owner = composeOwner
        rootView = null
        composeView = null
        composeOwner = null
        layoutParams = null
        windowManager = null
        hostContext = null
        settingsRepository = null
        onAction = null
        uiState = null
        if (view != null) {
            attachment.detach()
            OverlayCompose.teardownOverlayCompose(compose, owner)
        } else if (owner != null) {
            owner.destroy()
        }
    }

    private fun attach(host: Context, settings: AppSettings): Boolean {
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val (widthPx, heightPx) = OverlayScreenMetrics.sizePx(host)
        screenW = widthPx
        screenH = heightPx

        val state = uiState ?: return false
        val themed = OverlayCompose.themedContext(host)
        val owner = OverlayComposeOwner()
        val compose = OverlayCompose.createComposeView(themed, owner).apply {
            isClickable = true
            isFocusable = false
            setContent {
                OverlayAwareModuleTheme(settings) {
                    CapsuleColumn(
                        state = state,
                        isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                            Configuration.UI_MODE_NIGHT_YES,
                        onTap = { index -> requestAction(index, reverse = false) },
                        onSwipeDown = { index -> requestAction(index, reverse = true) },
                        onSwipeDismiss = { dismiss(reason = "swipe") },
                        onPressStart = ::onChipPressStart,
                        onPressEnd = ::onChipPressEnd,
                        onDragStart = ::onChipDragStart,
                        onDragBy = ::onChipDragBy,
                        onDragEnd = ::onChipDragEnd,
                        onExitFinished = { onExitAnimationFinished() },
                    )
                }
            }
        }
        val root = CapsuleRootView(themed) { if (dismissOnOutside) dismiss(reason = "outside") }.apply {
            isClickable = true
            isFocusable = false
            // 三个 tree owner 必须挂在「窗口根视图」上：recomposer 是从根视图往上找 owner 的，
            // 只挂在子 ComposeView 上时，附窗即抛
            // `IllegalStateException: ViewTreeLifecycleOwner not found from <容器>`。
            // 与 ClipboardPreviewOverlayWindow / WidgetPopupOverlayWindow 同一套写法。
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            // 与 LinkGo-X 一致：留出阴影/下滑动效的余量（左 8 上 6 右 8 下 26）。
            setPadding(dp(8), dp(6), dp(8), dp(26))
            addView(
                compose,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            OverlayWindowTypes.captureOverlayWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                (if (dismissOnOutside) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0),
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "ClipboardLinkCapsule"
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
            // 右侧停靠的首帧先放到屏幕外：WRAP_CONTENT 的真实宽度要等布局之后才知道。
            x = if (anchorEdge == ClipboardLinkCapsuleLimits.EDGE_LEFT) 0 else screenW
            y = 0
        }
        layoutParams = params

        val added = attachment.attach(WindowAttachment.fromWindowManager(wm), root, params)
        if (!added) {
            Log.w(TAG, "attach failed")
            OverlayCompose.disposeComposeView(compose)
            owner.destroy()
            return false
        }
        windowManager = wm
        rootView = root
        composeView = compose
        composeOwner = owner
        screenOffReceiver = ScreenOffDismissReceiver {
            // 屏幕关了就别等退场动画：动画依赖 Choreographer，息屏后可能一直不跑，窗口会挂着。
            removeNow()
        }.also {
            it.register(host)
        }
        runCatching { host.registerComponentCallbacks(configCallbacks) }

        // 先让 Compose 把胶囊按最终尺寸布局出来，再定位、再放行入场动画。
        root.doOnLayout {
            val current = rootView
            if (current !== root || layoutParams == null) return@doOnLayout
            applyInitialPosition()
            state.enterNonce += 1
            scheduleDismiss()
        }
        // 深度解析换了文案后胶囊会变宽：右停靠时要跟着挪 x，否则会被屏幕右缘裁掉。
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (!dragging && !snapping && layoutParams != null) applyHorizontalAnchor()
        }
        return true
    }

    private fun applyHorizontalAnchor() {
        val view = rootView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val width = view.width.takeIf { it > 0 } ?: return
        val target = snappedX(width)
        if (params.x == target) return
        params.x = target
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun applyInitialPosition() {
        val view = rootView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val width = view.width.takeIf { it > 0 } ?: return
        val height = view.height.takeIf { it > 0 } ?: return
        baseY = clampY((anchorYRatio * screenH).roundToInt() - height / 2)
        val imeBounds = currentImeBounds()
        if (imeBounds != null) {
            val gap = dp(IME_GAP_DP)
            if (baseY + height + gap > imeBounds.top) {
                baseY = clampY(imeBounds.top - height - gap)
            }
        }
        params.x = snappedX(width)
        params.y = baseY
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun currentImeBounds(): android.graphics.Rect? {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return null
        return runCatching { ImeBoundsDetector.detectImeBounds(service) }.getOrNull()
    }

    private fun snappedX(width: Int): Int {
        val margin = dp(EDGE_MARGIN_DP)
        val safety = dp(EDGE_SAFETY_PADDING_DP)
        return if (uiState?.edge == ClipboardLinkCapsuleLimits.EDGE_LEFT) {
            margin - safety
        } else {
            screenW - width - margin + safety
        }
    }

    private fun clampY(y: Int): Int {
        val min = dp(MIN_EDGE_DP)
        val max = (screenH - (rootView?.height ?: 0) - dp(MIN_EDGE_DP)).coerceAtLeast(min)
        return y.coerceIn(min, max)
    }

    private fun scheduleDismiss() {
        mainHandler.removeCallbacks(dismissRunnable)
        mainHandler.postDelayed(dismissRunnable, autoDismissMs)
    }

    private fun dismiss(reason: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss(reason) }
            return
        }
        val state = uiState ?: return
        if (state.exiting) return
        Log.d(TAG, "dismiss reason=$reason")
        mainHandler.removeCallbacks(dismissRunnable)
        mainHandler.removeCallbacks(actionRunnable)
        state.exiting = true
        state.launchingIndex = -1
        val stagger = (state.chips.size - 1).coerceAtLeast(0) * STAGGER_DELAY_MS
        mainHandler.removeCallbacks(removeRunnable)
        // 正常路径：最后一条的退场动画播完由 CapsuleColumn 回调 onExitAnimationFinished() 摘窗。
        // 这里只做兜底——退场是「位移 200ms + 淡出 200ms」两段顺序动画，估算值必须覆盖两段，
        // 否则动画被取消时窗口会一直挂着。之前按一段 200ms + 80ms 估算，导致淡出中途就被摘窗。
        mainHandler.postDelayed(removeRunnable, EXIT_ANIM_MS * 2 + stagger + EXIT_FALLBACK_GRACE_MS)
    }

    /** 最后一条的退场动画播完：摘窗跟着动画走，不再靠估算时间（对齐 LinkGo-X 的 withEndAction）。 */
    private fun onExitAnimationFinished() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onExitAnimationFinished() }
            return
        }
        mainHandler.removeCallbacks(removeRunnable)
        removeNow()
    }

    private fun requestAction(index: Int, reverse: Boolean) {
        val state = uiState ?: return
        if (state.exiting) return
        if (index !in state.chips.indices) return
        mainHandler.removeCallbacks(dismissRunnable)
        state.launchingIndex = index
        state.launchingReverse = reverse
        mainHandler.removeCallbacks(actionRunnable)
        // 与 LinkGo-X 一致：先播被点/被下滑那一颗的离场动效，再触发跳转，最后摘窗。
        mainHandler.postDelayed(actionRunnable, ACTION_ANIM_MS)
    }

    private fun performPendingAction() {
        val state = uiState ?: return
        val index = state.launchingIndex
        val chip = state.chips.getOrNull(index) ?: return
        val reverse = state.launchingReverse
        val callback = onAction
        dismiss(reason = "action")
        // 先让窗口保持挂载（后台启动 Activity 豁免），跳转由协调器在下一帧执行。
        mainHandler.post { callback?.invoke(chip, reverse) }
    }

    private fun onChipPressStart() {
        // 手指按住期间暂停倒计时（与 LinkGo-X 在 ACTION_DOWN 里移除 dismiss 回调一致）。
        mainHandler.removeCallbacks(dismissRunnable)
    }

    private fun onChipPressEnd() {
        val state = uiState ?: return
        if (state.exiting || state.launchingIndex >= 0 || dragging || snapping) return
        scheduleDismiss()
    }

    private fun onChipDragStart() {
        if (snapping) return
        dragging = true
        mainHandler.removeCallbacks(dismissRunnable)
        snapAnimator?.cancel()
        snapAnimator = null
    }

    private fun onChipDragBy(dx: Float, dy: Float) {
        if (!dragging || snapping) return
        val view = rootView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val overscroll = dp(TOUCH_OVERSCROLL_DP)
        val width = view.width.takeIf { it > 0 } ?: return
        params.x = (params.x + dx.roundToInt())
            .coerceIn(-overscroll, (screenW - width + overscroll).coerceAtLeast(-overscroll))
        params.y = clampY(params.y + dy.roundToInt())
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun onChipDragEnd() {
        if (!dragging || snapping) return
        dragging = false
        val view = rootView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val width = view.width.takeIf { it > 0 } ?: return
        val height = view.height.takeIf { it > 0 } ?: return
        snapping = true
        val onRight = params.x + width / 2f >= screenW / 2f
        val edge = if (onRight) {
            ClipboardLinkCapsuleLimits.EDGE_RIGHT
        } else {
            ClipboardLinkCapsuleLimits.EDGE_LEFT
        }
        uiState?.edge = edge
        anchorEdge = edge
        val targetX = snappedX(width)
        val targetY = params.y
        baseY = targetY
        val ratio = if (screenH > 0) {
            ((targetY + height / 2f) / screenH).coerceIn(0f, 1f)
        } else {
            anchorYRatio
        }
        anchorYRatio = ratio
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = SNAP_ANIM_MS.toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                if (!snapping || rootView !== view || layoutParams !== params) return@addUpdateListener
                params.x = animator.animatedValue as Int
                runCatching { wm.updateViewLayout(view, params) }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (rootView !== view || layoutParams !== params) return
                    params.x = targetX
                    runCatching { wm.updateViewLayout(view, params) }
                    snapping = false
                    persistAnchor(edge, ratio)
                    scheduleDismiss()
                }
            })
            start()
        }
    }

    private fun persistAnchor(edge: String, yRatio: Float) {
        val repository = settingsRepository ?: return
        persistScope.launch {
            runCatching { repository.setClipboardLinkCapsuleAnchor(edge, yRatio) }
                .onFailure { Log.w(TAG, "persist capsule anchor failed", it) }
        }
    }

    private fun dp(value: Int): Int =
        (value * (hostContext?.resources?.displayMetrics?.density ?: 1f)).roundToInt()

    /**
     * 窗口根：只负责接收 `ACTION_OUTSIDE`（点了胶囊外的屏幕区域），其余事件全部交给 Compose。
     * 与 `ClipboardOverlayView.dispatchTouchEvent` 同一套做法。
     */
    private class CapsuleRootView(
        context: Context,
        private val onOutsideTouch: () -> Unit,
    ) : FrameLayout(context) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                onOutsideTouch()
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
    }
}
