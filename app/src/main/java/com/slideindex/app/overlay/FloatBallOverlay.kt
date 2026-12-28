package com.slideindex.app.overlay

import android.content.BroadcastReceiver
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import androidx.core.net.toUri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.slideindex.app.fvgesture.FvCustomGestureOutcome
import com.slideindex.app.fvgesture.resolveCustomGesture
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.view.isVisible
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import com.slideindex.app.clipboard.ClipboardAccess
import com.slideindex.app.clipboardfloat.ClipboardPasteCoordinator
import com.slideindex.app.clipboardfloat.PasteResult
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.overlay.compositor.OverlayCompositor
import com.slideindex.app.overlay.compositor.OverlayScene
import com.slideindex.app.overlay.compositor.OverlaySceneController
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.perf.PickPerf
import com.slideindex.app.inspire.PickPrefetchCache
import com.slideindex.app.service.AccessibilityTextExtractor
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.gesture.ActionExecutor
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.settings.FloatBallSettings
import com.slideindex.app.settings.FloatBallPositionMode
import com.slideindex.app.settings.FloatBallSide
import com.slideindex.app.overlay.ringlauncher.RingLauncherOverlayWindow
import com.slideindex.app.ui.miuix.theme.resolveAppAccentArgb
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.HapticHelper
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RECT_MIN_SIDE_DP = 48f
/** FV n2.g.f22819b0: regional rect must be >= 3dp on both sides or screenshot is cancelled. */
internal const val REGIONAL_RECT_MIN_SIDE_DP = 3f
/** Slop-phase pick cross fades in from this alpha to 1.0 before full drag starts. */
private const val PICK_PREVIEW_ALPHA_MIN = 0.25f

/**
 * Persistent float ball: ball acts as joystick, crosshair/plus acts as screen pointer.
 * Independent from [FloatingPointerOverlayWindow] (edge-gesture virtual pointer).
 */
@SuppressLint("StaticFieldLeak")
object FloatBallOverlay : PickGuardSession {
    internal const val TAG = "FloatBallOverlay"
    private const val EDGE_MARGIN_DP = 8f

    /** 圆环工具栏「移动」：进入移动模式时球朝屏幕中心内移的距离（纯提示，不落盘）。 */
    private const val MOVE_MODE_HINT_DP = 14f

    /** 圆环「移动」入口的自动退出时间：用户点了但没拖，几秒后自动复位（长按直接拖动不排这个超时）。 */
    private const val MOVE_MODE_TIMEOUT_MS = 6000L

    /** 移动模式松手时手指几乎没动：不改位置模式（避免误长按把停靠球切成自由位置）。 */
    private const val MOVE_MODE_MIN_TRAVEL_DP = 2f
    /** FV O0: reschedule cache rebuild after finger moves this many dp. */
    private const val CACHE_REFRESH_MOVE_DP = 3f
    /** FV O0 / I0: delay before rebuilding preview bounds cache during drag. */
    private const val CACHE_REFRESH_MS = 100L
    /** FV G4: defer first preview-bounds cache build after drag starts. */
    private const val INITIAL_CACHE_DELAY_MS = 300L
    /** Dwell after paste hint before upgrading to a11y text pick (A). */
    private const val DRAG_PASTE_PICK_UPGRADE_MS = 800L
    /** Defer chrome z-order sync until side-panel enter animation settles. */
    private const val CHROME_RAISE_DEFER_MS = 320L
    /** 确认"chrome 真的被系统摘掉"的等待时长（排除窗口过渡瞬间的误判）。 */
    internal const val CHROME_REBUILD_CONFIRM_MS = 250L
    /** After deferred pick screenshot lands, let panel layout settle before chrome WM work. */
    private const val PICK_SCREENSHOT_CHROME_SETTLE_MS = 48L
    /** Fallback when deferred screenshot never arrives. */
    private const val PICK_SCREENSHOT_CHROME_FALLBACK_MS = 900L
    private const val FLOAT_BALL_PASSTHROUGH_FRAMES_BEFORE_INJECT = 6
    private const val FLOAT_BALL_PASSTHROUGH_RESTORE_DELAY_MS = 140L

    /** 闲置隐身：显形 / 隐身的淡入淡出时长。 */
    internal const val BALL_REVEAL_FADE_MS = 120L
    internal const val BALL_HIDE_FADE_MS = 200L
    /** 闲置判定时长上限（与设置层 clamp 一致）。 */
    internal const val BALL_IDLE_DELAY_MAX_MS = 10_000

    /** "提交后的 Y 预览值"顶住多久；设置落盘正常都在几十毫秒内，超时就放手避免卡住旧值。 */
    private const val PENDING_POSITION_Y_TIMEOUT_MS = 1_500L
    /** 浮点比较容差：设置落盘经过序列化，不能要求按位相等。 */
    internal const val POSITION_Y_EPSILON = 0.0005f
    /** X 同 Y：浮点比较容差。 */
    internal const val POSITION_X_EPSILON = 0.0005f

    private var passivePickPreviewAlpha = 1f
    private var passivePickPreviewAnchor: Offset? = null

    internal val mainHandler = Handler(Looper.getMainLooper())
    internal var overlayScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal var pendingPickAnchor: Offset? = null


    internal var dragScreenBounds: OverlayScreenBounds? = null

    internal val dragSession = FloatBallDragSession()

    internal var windowManager: WindowManager? = null

    /** 球的三扇窗（显示/触摸/线条）各一个挂载器；按 view 登记。 */
    private val windowAttachments =
        java.util.IdentityHashMap<View, com.slideindex.app.overlay.WindowAttachment>()

    private fun attachmentFor(view: View): com.slideindex.app.overlay.WindowAttachment =
        windowAttachments.getOrPut(view) {
            com.slideindex.app.overlay.WindowAttachment("float-ball-${view.javaClass.simpleName}")
        }

    private fun attachWindow(
        view: View,
        params: WindowManager.LayoutParams,
        manager: WindowManager? = windowManager,
    ): Boolean {
        val wm = manager ?: return false
        return attachmentFor(view).attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
            view,
            params,
        )
    }

    private fun detachWindow(view: View, immediate: Boolean = false): Boolean {
        val attachment = windowAttachments.remove(view) ?: return false
        return attachment.detach(immediate)
    }
    internal var displayView: FloatBallDisplayHost? = null

    /**
     * 当前这批球窗口创建时所用的无障碍服务代次。
     *
     * 用途：服务被系统摘掉再重连后，旧窗口会被系统整片删除，但 `View.isAttachedToWindow`
     * 在真机上**仍可能返回 true**（本仓库多处注释记录过），于是 `showOrUpdate()` 会误判
     * “球还在显示”，永远不再重建 —— 表现就是“重开无障碍后悬浮球消失，只能重启 App”。
     * 代次变化即强制重建，不信任何视图树状态。
     */
    internal var windowGeneration: Int = -1

    /** 球体独立小窗（球大小、常驻可见）；拖动只改它的坐标。 */
    private var ballIconWindow: FloatBallIconWindow? = null

    /** 左右两条边缘线各自的独立窄窗。 */
    internal var lineWindowLeft: FloatBallLineWindow? = null
    internal var lineWindowRight: FloatBallLineWindow? = null

    /** 落在"触发区条带窗"里的那条线：条带窗自己画线 + 自己收触摸，省掉独立触摸窗。 */
    internal var stripLineView: FloatBallLineView? = null

    /** 诊断：本次拖动已打印的球心日志条数。 */
    private var dragCenterLogCount = 0

    /** 诊断：上一次拖动布局的时间点（用于检测主线程停顿）。 */
    private var lastDragLayoutAtMs = 0L
    internal var displayLayoutParams: WindowManager.LayoutParams? = null
    internal var displayOwner: OverlayComposeOwner? = null
    internal var touchHost: FloatBallTouchHostLayout? = null
    internal var touchLayoutParams: WindowManager.LayoutParams? = null
    internal var lineTouchHost: FloatBallStripHost? = null
    internal var lineTouchLayoutParams: WindowManager.LayoutParams? = null

    /**
     * 触摸窗被撑成全屏前的参数快照（key = 该窗的 LayoutParams）。
     *
     * 手势期间为了接住"手指移出球体范围"的 MOVE/UP，触摸窗会被临时撑成整屏；
     * 收尾时必须缩回原尺寸，否则会留下一个常驻的 1080×2340 透明窗——
     * 它不可见，但每次重绘都是整屏重绘（真机实测能跑到 120fps）。
     */
    internal val fullscreenTouchBackup = HashMap<Any, IntArray>()
    private var ballIdleChromeOwner: OverlayComposeOwner? = null
    private var lineIdleChromeOwner: OverlayComposeOwner? = null
    private var ballIdleChromeView: ComposeView? = null
    private var lineIdleChromeView: ComposeView? = null
    internal var ballIconView: FloatBallIconView? = null
    internal var cursorPreviewView: FloatBallCursorPreviewView? = null
    internal val screenOffDismissReceiver = ScreenOffDismissReceiver { hideCursor() }
    internal var appContext: Context? = null
    internal var positionYPreviewRestore: Float? = null

    /** 水平位置预览的还原点（自由位置 CUSTOM 的滑条用，语义同 [positionYPreviewRestore]）。 */
    internal var positionXPreviewRestore: Float? = null

    /**
     * 已提交、但还没被设置回流确认的 Y 预览值。
     *
     * 滑条松手时"写设置"是异步落盘的：如果这时立刻丢掉预览值，球会先回到已保存的旧位置，
     * 等新值落盘回流后再跳过去（用户看到的就是"先回原位、再跳到正确位置"）。
     * 这里把提交值顶住，直到 incoming 的设置值追上（或超时兜底），与 [committedActiveSideUntilPersist] 同一套做法。
     */
    internal var pendingPositionYFraction: Float? = null

    internal val clearPendingPositionYRunnable = Runnable { pendingPositionYFraction = null }

    /** 已提交、但还没被设置回流确认的 X 预览值（同 [pendingPositionYFraction]）。 */
    internal var pendingPositionXFraction: Float? = null

    internal val clearPendingPositionXRunnable = Runnable { pendingPositionXFraction = null }
    internal var appearancePreviewRestore: FloatBallAppearancePreview.Snapshot? = null

    // —— 闲置隐身 ——
    /** 当前是否处于「显示」状态（false = 按闲置不透明度绘制）。 */
    internal var ballRevealed = true
    /** 手指是否正按在球上。 */
    internal var ballPressed = false
    /** 设置预览等强制显示期间：不做闲置隐身。 */
    private var ballForceRevealed = false
    /** 最近一次写入 alpha 后视镜：null = 跟随设置不透明度。 */
    internal var ballAlphaOverrideValue: Float? = null
    internal var ballAlphaAnimator: ValueAnimator? = null
    internal var ballIdleHideRunnable: Runnable? = null
    /** 当前挂着的隐身计时用的是多长判定时长（-1 = 没有计时）。 */
    internal var ballIdleHideDelayMs = -1

    internal var sceneState: FloatBallSceneState? = null

    internal val settingsState: MutableState<AppSettings>?
        get() = sceneState?.settingsState
    internal val cursorVisibleState: MutableState<Boolean>?
        get() = sceneState?.cursorVisible
    internal val cursorPausedState: MutableState<Boolean>?
        get() = sceneState?.cursorPaused
    internal val cursorAnchorState: MutableState<Offset>?
        get() = sceneState?.cursorAnchor
    internal val selectionStartState: MutableState<Offset?>?
        get() = sceneState?.selectionStart
    val selectionPreviewBoundsState: MutableState<Rect?>?
        get() = sceneState?.selectionPreviewBounds
    internal val stripZonePreviewState: MutableState<Boolean>?
        get() = sceneState?.stripZonePreview
    private val styleVisualGenerationState: androidx.compose.runtime.MutableIntState?
        get() = sceneState?.styleVisualGeneration
    private val ballDraggingState: MutableState<Boolean>?
        get() = sceneState?.ballDragging

    internal var onPositionPersisted: ((xFraction: Float, yFraction: Float) -> Unit)? = null
    internal var onActiveSidePersisted: ((FloatBallSide) -> Unit)? = null
    private var pauseRunnable: Runnable? = null
    private var passiveLineRestoreRunnable: Runnable? = null
    private var deferredGifResumeRunnable: Runnable? = null
    private var deferredDragStartGeneration = 0
    private var lastPauseScheduleX = Float.NaN
    private var lastPauseScheduleY = Float.NaN
    private var cacheRefreshRunnable: Runnable? = null
    private var initialCacheRunnable: Runnable? = null
    private var lastCacheRefreshX = Float.NaN
    private var lastCacheRefreshY = Float.NaN
    private var lastDragPasteHintActive = false
    /** Locked at hover pause when paste icon is shown (FV getSelectedRect). */
    var lockedDragPasteEditableRect: Rect? = null
    /** After paste-hint dwell, release commits a11y pick (A) instead of paste. */
    var dragPastePickUpgraded = false
    private var dragPasteUpgradeRunnable: Runnable? = null
    internal var captureSuppressed = false
    internal var chromeDetachedForCapture = false
    private var isDragging = false
    internal var chromeZOrderFront = true
    /** Panel opened during drag; defer WM remove/add until [restoreAfterDragEnd]. */
    private var chromeRaiseDeferredForDrag = false
    /** Non-null: only re-add triggers on these sides; null = all sides (center/fullscreen panels). */
    private var edgeChromeRaiseSides: Set<PanelSide>? = null
    private var pendingChromeRaiseRunnable: Runnable? = null

    /** 正在等待"确认 chrome 真的被摘掉"的重建窗口（见 showOrUpdate）。 */
    internal var pendingChromeRebuild = false
    private var pendingPickScreenshotChromeFallback: Runnable? = null

    /**
     * 触摸窗状态：空闲 WM 小块（球区/线条区）；手势在 [ACTION_DOWN] 命中后同窗扩全屏，UP 后缩回。
     * 拖拽中禁止 bringOverlayToFront / 换窗，避免丢 MOVE/UP。
     */


    internal fun isDraggingNow(): Boolean = isDragging

    internal fun setDragging(dragging: Boolean) {
        val wasDragging = isDragging
        isDragging = dragging
        when {
            dragging && !wasDragging -> {
                cancelPassiveLineRestore()
                cancelDeferredGifResume()
                cancelDeferredDragStart()
                // ⚠ 顺序很重要：先让 display 层把球摆好、再显示、最后才删掉空闲层。
                // 以前是「先删空闲层 → 再显示 display 层 → 最后才布局」，中间会有一帧
                // 两层都没画出球 —— 在「两侧都是线 / 双贴边」这类走 splitIdleChrome 的模式
                // 里，按下悬浮球的瞬间就会看到球原地闪一下。
                sceneState?.ballDragging?.value = true
                // 拖动前把 display 窗口扩回全屏，再按拖动中的实际球心布局，避免球先跳停靠位或被小窗裁切。
                expandDisplayWindowToFullscreen()
                settingsState?.value?.let { applyDragBallLayout(it) }
                displayView?.visibility = View.VISIBLE
                clearSplitIdleChrome()
            }
            !dragging && wasDragging -> {
                cancelDeferredDragStart()
                ballIconView?.setDragging(false)
                scheduleDeferredGifResume()
            }
            else -> {
                sceneState?.ballDragging?.value = dragging
            }
        }
        if (!dragging) {
            sceneState?.ballCenterPx?.value = null
        }
        // 拖动开始/结束都要同步原生线条窗（拖动中隐藏，松手恢复）。
        settingsState?.value?.let { applyLineLayout(it) }
        // 从对侧线条拉出来的手势没有「按下球区」这一步，靠拖动状态保证球全程可见。
        settingsState?.value?.let { syncBallIdleAlpha(it, animate = !dragging) }
    }

    internal fun cancelDeferredGifResume() {
        deferredGifResumeRunnable?.let { mainHandler.removeCallbacks(it) }
        deferredGifResumeRunnable = null
    }

    /** Resume GIF one frame after Compose restore — spreads release CPU spike. */
    private fun scheduleDeferredGifResume() {
        cancelDeferredGifResume()
        val host = displayView ?: run {
            sceneState?.ballDragging?.value = false
            return
        }
        val runnable = Runnable {
            deferredGifResumeRunnable = null
            if (!isDragging) {
                sceneState?.ballDragging?.value = false
            }
        }
        deferredGifResumeRunnable = runnable
        host.postOnAnimation(runnable)
    }

    internal fun cancelDeferredDragStart() {
        deferredDragStartGeneration++
    }

    /** 拖出当帧刷新拖拽布局与光标层。 */
    private fun applyImmediateDragStartVisual(
        deferBallWindowMutation: Boolean,
        showCursorLayers: Boolean = true
    ) {
        cancelDeferredDragStart()
        if (!isDragging) return
        ballDraggingState?.value = true
        ballIconView?.setDragging(true)
        if (!deferBallWindowMutation || !dragOriginatedFromLine) {
            flushDragChromeLayout(syncAnchorState = true)
        }
        if (showCursorLayers) {
            setCursorLayersVisible(true)
        }
        settingsState?.value?.let { updateChromeVisibility(it) }
    }

    internal var dragOriginatedFromLine = false
    internal var lineDragEndedWithGesture = false
    internal var dragActiveSideOverrideState: MutableState<FloatBallSide?>? = null
    internal var dragActiveSideOverride: FloatBallSide?
        get() = dragActiveSideOverrideState?.value
        set(value) {
            dragActiveSideOverrideState?.value = value
        }
    internal var passthroughRestorePending = false
    internal var committedActiveSideUntilPersist: FloatBallSide? = null

    /**
     * 移动模式（圆环工具栏「移动」/ 长按挪球）：拖动时只跟手、不取词；
     * 松手把落点写成自由位置（[FloatBallPositionMode.CUSTOM] + 横竖比例），不再吸附回边缘。
     * 圆环入口会先存成内存态并在未拖动时超时复位；长按入口抬手即结束，不排超时。
     */
    internal var moveModeActive = false
    internal var moveModeExitRunnable: Runnable? = null
    internal var activeSideAtDragStart: FloatBallSide? = null
    var finishDragRequested = false
    internal var dragChromeLayoutFrameScheduled = false
    internal var cursorCommitFrameScheduled = false
    internal var pendingCursorFrameAnchor: Offset? = null
    internal var currentDragPickAnchor = Offset.Zero
    private var cursorPreviewActive = false
    private var boundsLookupGeneration = 0
    /** Latched after yellow pause + small finger move; stays until drag ends (FV regional mode). */
    var regionalPickActive = false
    internal val gestureHintWindow = FloatBallGestureHintWindow()
    internal var currentGestureHintType: FloatBallGestureType? = null
    /** slop 内球体已跟手，超 slop 后升级为完整取词拖。 */
    var slopPhaseBallFollowActive = false

    /** 拖动死区进度（0..1，1 = 已走满死区），由手势检测器的 onPreviewProgress 提供。 */
    private var slopPreviewProgress = 0f
    var slopPhaseFromLineStrip = false

    val isShowing: Boolean get() = displayView != null

    /** Display + touch + hint WM layers must stay above panel windows for z-order. */
    fun bringChromeAbovePanels() {
        scheduleChromeAbovePanels(delayMs = 0L)
    }

    /** Called when another overlay window is added above float-ball chrome. */
    fun notifyPanelAttachedAboveChrome(edgeSide: PanelSide? = null) {
        chromeZOrderFront = false
        edgeChromeRaiseSides = when (edgeSide) {
            null -> null
            else -> (edgeChromeRaiseSides ?: emptySet()) + edgeSide
        }
        if (isDragging) {
            chromeRaiseDeferredForDrag = true
        }
        SlideIndexAccessibilityService.notifyEdgeChromeBelowPanel()
    }

    /**
     * 是否有音量/亮度条正在边缘浮层上显示（条会占住全屏触摸，且和球同层）。
     *
     * 条显示期间，它所在的全屏 presentation 会切成可触摸（见 `EdgeGestureLayoutCoordinator`），
     * 而球和它是**同类型窗口**：z 序只能靠 remove/add 抢。实际顺序是「条先出现（手指还按着，
     * 拖动中不抬球）→ 松手后把球抬到条上面」，于是球正好盖住条的中段（球 48dp、条 52dp
     * 且都贴同一边，条的锚点又是手指位置）——手指一落就滑到球上，条收不到那一拍。
     *
     * 因此条显示期间球**让出触摸**、并且**不再抢 z 序**（见 [syncTouchForPanelState] 与
     * [bringChromeAbovePanelsNow] 的早退）。查询是实时的，没有额外状态位，
     * 窗口被摘/退场动画开始/服务重启后自然恢复为 false。
     */
    fun isAdjustBarCoveringBall(): Boolean =
        SlideIndexAccessibilityService.edgePresentationHasAdjustPanel()

    /**
     * 面板/音量条的触摸需求变化后，同步球触摸窗的穿透状态。
     *
     * 只在「该让触摸 / 该收回来」时改一次 flags，**不做 remove/add**，所以不会翻层级。
     * 手势进行中一律不动窗口 flags：WM 改 flags 会给正在拖动的窗口发 ACTION_CANCEL；
     * 那一拍由 [restoreAfterDragEnd] → [setBallTouchHostPassthrough] 按同一份实时条件补上。
     */
    fun syncTouchForPanelState() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { syncTouchForPanelState() }
            return
        }
        if (isDragging) return
        settingsState?.value?.let { syncBallTouchWindowLayout(it) }
    }

    /**
     * Edge gesture ended with no content panel: presentation is gone or was tracking-only.
     * Clears deferred z-order flags without WM remove/add (avoids trigger/ball flash on tap).
     */
    fun restoreChromeZOrderIfIdle() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreChromeZOrderIfIdle() }
            return
        }
        cancelPendingChromeRaise()
        cancelPickPanelChromeRaiseDeferred()
        chromeRaiseDeferredForDrag = false
        edgeChromeRaiseSides = null
        chromeZOrderFront = true
    }

    /**
     * Defer chrome raise until deferred pick screenshot is applied (or [onPickPanelDeferredScreenshotSkipped]).
     * Avoids stacking WM remove/add with [FloatBallPickResultPanel.updatePickScreenshot].
     */
    fun scheduleChromeAbovePanelsAfterDeferredPickScreenshot() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { scheduleChromeAbovePanelsAfterDeferredPickScreenshot() }
            return
        }
        cancelPickPanelChromeRaiseDeferred()
        val fallback = Runnable {
            pendingPickScreenshotChromeFallback = null
            scheduleChromeAbovePanels(delayMs = 0L)
        }
        pendingPickScreenshotChromeFallback = fallback
        mainHandler.postDelayed(fallback, PICK_SCREENSHOT_CHROME_FALLBACK_MS)
    }

    fun onPickPanelScreenshotApplied() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onPickPanelScreenshotApplied() }
            return
        }
        cancelPickPanelChromeRaiseDeferred()
        OverlayCompositor.bringAboveContentPanels()
        scheduleChromeAbovePanels(delayMs = PICK_SCREENSHOT_CHROME_SETTLE_MS)
    }

    fun onPickPanelDeferredScreenshotSkipped() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onPickPanelDeferredScreenshotSkipped() }
            return
        }
        cancelPickPanelChromeRaiseDeferred()
        scheduleChromeAbovePanels(delayMs = PICK_SCREENSHOT_CHROME_SETTLE_MS)
    }

    fun cancelPickPanelChromeRaiseDeferred() {
        pendingPickScreenshotChromeFallback?.let { mainHandler.removeCallbacks(it) }
        pendingPickScreenshotChromeFallback = null
    }

    /**
     * Forcefully re-adds FloatBall overlays to WindowManager top z-order to guarantee visibility above panels.
     */
    fun bringChromeAbovePanelsForce() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { bringChromeAbovePanelsForce() }
            return
        }
        chromeZOrderFront = false
        bringChromeAbovePanelsNow(forceExplicitReAdd = true)
    }

    /**
     * Coalesces chrome z-order work and defers it past panel enter animations when possible.
     * Uses [WindowManager.updateViewLayout] when chrome is already on top; otherwise re-adds views.
     */
    fun scheduleChromeAbovePanels(delayMs: Long = CHROME_RAISE_DEFER_MS) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { scheduleChromeAbovePanels(delayMs) }
            return
        }
        if (captureSuppressed) return
        if (OverlaySceneController.isEdgeGestureActive()) return
        if (isDragging) {
            if (!chromeZOrderFront) {
                chromeRaiseDeferredForDrag = true
            }
            return
        }
        pendingChromeRaiseRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingChromeRaiseRunnable = null
            bringChromeAbovePanelsNow(forceExplicitReAdd = false)
        }
        pendingChromeRaiseRunnable = runnable
        if (delayMs <= 0L) {
            mainHandler.post(runnable)
        } else {
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    private var chromeRaiseCount = 0

    private fun bringChromeAbovePanelsNow(forceExplicitReAdd: Boolean = false) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { bringChromeAbovePanelsNow(forceExplicitReAdd) }
            return
        }
        if (OverlaySceneController.isEdgeGestureActive()) return
        if (passthroughRestorePending) return
        if (captureSuppressed) return
        if (isDragging) {
            if (!chromeZOrderFront) {
                chromeRaiseDeferredForDrag = true
            }
            return
        }
        // 音量条显示期间：球已经让出触摸（见 isAdjustBarCoveringBall），这里再 remove/add 抬球
        // 只会让球盖住条、并在松手那一帧翻一次层级。只补一次触摸窗同步，不动窗口顺序。
        if (isAdjustBarCoveringBall()) {
            EdgeDiag.log(
                "zorder",
                "音量条显示中：跳过 chrome 抬升（球让触摸）chromeFront=$chromeZOrderFront", // i18n-ignore: EdgeDiag 诊断日志
            )
            settingsState?.value?.let { syncBallTouchWindowLayout(it) }
            return
        }
        // 只有「面板真的还压在 chrome 上面」时，remove+add 抬 z 序才是必须的。
        // 面板已经收掉之后再做这一遍，收益为零、代价是每个窗口 3~14ms 不在窗口树里：
        // 日志实测一次收尾会有 6 个窗口被逐个拆装（88ms 真空），用户正好在那段时间点屏幕就会丢触摸。
        val panelAboveNow = OverlaySceneController.scene is OverlayScene.ContentPanelVisible ||
            SlideIndexAccessibilityService.edgePresentationNeedsChromeRaise()
        val forceReAdd = forceExplicitReAdd || (!chromeZOrderFront && panelAboveNow)
        EdgeDiag.log(
            "zorder",
            "bringChromeAbovePanelsNow explicit=$forceExplicitReAdd " +
                "chromeFront=$chromeZOrderFront panelAbove=$panelAboveNow → forceReAdd=$forceReAdd"
        )
        val edgeSides = edgeChromeRaiseSides
        edgeChromeRaiseSides = null
        settingsState?.value?.let { settings ->
            recoverIdleTouchCaptureLayouts(settings)
            val touchEnabled = !passthroughRestorePending && !captureSuppressed
            val splitIdle = shouldUseSplitIdleChrome(settings)
            if (touchEnabled) {
                if (!splitIdle) {
                    val display = displayView
                    val displayLp = displayLayoutParams
                    if (display != null && displayLp != null) {
                        bringOverlayToFront(display, displayLp, forceReAdd = forceReAdd)
                    }
                }
                val lineTouch = lineTouchHost
                val lineTouchLp = lineTouchLayoutParams
                if (lineTouch != null && lineTouchLp != null && lineTouch.isVisible) {
                    bringOverlayToFront(lineTouch, lineTouchLp, forceReAdd = forceReAdd)
                }
                val touch = touchHost
                val touchLp = touchLayoutParams
                if (touch != null && touchLp != null) {
                    bringOverlayToFront(touch, touchLp, forceReAdd = forceReAdd)
                }
            }
        }
        gestureHintWindow.bringToFront()
        SlideIndexAccessibilityService.bringEdgeChromeAbovePanels(forceReAdd = forceReAdd, sides = edgeSides)
        chromeZOrderFront = true
    }

    /** Run deferred z-order raise one frame after drag-end layout restore. */
    private fun flushDeferredChromeRaiseIfNeeded() {
        val needsRaise = chromeRaiseDeferredForDrag || !chromeZOrderFront
        chromeRaiseDeferredForDrag = false
        if (!needsRaise) return
        val host = displayView
        if (host != null) {
            host.postOnAnimation { scheduleChromeAbovePanels(delayMs = 0L) }
        } else {
            scheduleChromeAbovePanels(delayMs = 0L)
        }
    }

    internal fun cancelPendingChromeRaise() {
        pendingChromeRaiseRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingChromeRaiseRunnable = null
    }

    fun setStripZonePreviewActive(active: Boolean) =
        FloatBallPositionPreview.setStripZonePreviewActive(active)

    fun previewPositionYFraction(fraction: Float) =
        FloatBallPositionPreview.previewPositionYFraction(fraction)

    fun endPositionYPreview(restoreIfNeeded: Boolean) =
        FloatBallPositionPreview.endPositionYPreview(restoreIfNeeded)

    fun clearPositionYPreviewRestore() = FloatBallPositionPreview.clearPositionYPreviewRestore()

    internal fun cancelPendingPositionY() = FloatBallPositionPreview.cancelPendingPositionY()

    // —— 水平位置（自由位置 CUSTOM） ——

    fun previewPositionXFraction(fraction: Float) =
        FloatBallPositionPreview.previewPositionXFraction(fraction)

    fun endPositionXPreview(restoreIfNeeded: Boolean) =
        FloatBallPositionPreview.endPositionXPreview(restoreIfNeeded)

    internal fun cancelPendingPositionX() = FloatBallPositionPreview.cancelPendingPositionX()

    fun previewAppearance(
        sizeDp: Float? = null,
        opacity: Float? = null,
        edgeInsetDp: Float? = null,
        lineHeightFraction: Float? = null,
        lineWidthDp: Float? = null,
        lineOpacity: Float? = null
    ) = FloatBallAppearancePreview.previewAppearance(
        sizeDp,
        opacity,
        edgeInsetDp,
        lineHeightFraction,
        lineWidthDp,
        lineOpacity
    )

    fun endAppearancePreview(restoreIfNeeded: Boolean) =
        FloatBallAppearancePreview.endAppearancePreview(restoreIfNeeded)

    internal fun invalidateChrome() {
        ballIconView?.invalidate()
        displayView?.invalidate()
    }

    fun clearAppearancePreviewRestore() =
        FloatBallAppearancePreview.clearAppearancePreviewRestore()

    // —— 闲置隐身 ——

    internal fun syncBallIdleAlpha(settings: AppSettings, animate: Boolean) =
        FloatBallIdleVisuals.syncBallIdleAlpha(settings, animate)

    internal fun cancelBallAlphaAnimation() = FloatBallIdleVisuals.cancelBallAlphaAnimation()

    internal fun onFloatBallPressed() = FloatBallIdleVisuals.onFloatBallPressed()

    internal fun onFloatBallReleased() = FloatBallIdleVisuals.onFloatBallReleased()

    internal fun isBallForceRevealed(): Boolean = ballForceRevealed

    internal fun setBallForceRevealedFlag(value: Boolean) {
        ballForceRevealed = value
    }

    internal fun setBallForceRevealed(active: Boolean) =
        FloatBallIdleVisuals.setBallForceRevealed(active)

    internal fun cancelBallIdleHide() = FloatBallIdleVisuals.cancelBallIdleHide()

    fun refreshStyleVisual() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshStyleVisual() }
            return
        }
        styleVisualGenerationState?.let { state ->
            state.intValue = state.intValue + 1
        }
        ballIconView?.invalidate()
        settingsState?.value?.let { applyAllLayouts(it) }
    }

    /**
     * 圆环启动器工具栏「移动」按钮。
     *
     * 交互（与用户约定）：
     * 1. 进入移动模式，球朝屏幕中心方向**内移约 14dp** 作为"已进入移动模式"的视觉提示；
     * 2. 这期间拖动球只跟手，**不取词**（不弹光标/放大镜/取词面板）；
     * 3. **松手时球停在落点**（自由位置：写 CUSTOM + 横竖比例），不再按边吸附；
     * 4. 若一直没拖，几秒后自动复位（长按直接拖动不走这条超时）。
     */
    fun enterFreeMoveMode() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { enterFreeMoveMode() }
            return
        }
        val hostContext = appContext ?: return
        val settings = settingsState?.value ?: return
        val metrics = displayView?.resources?.displayMetrics ?: return
        Toast.makeText(hostContext, R.string.float_ball_free_move_hint, Toast.LENGTH_SHORT).show()
        moveModeActive = true
        // 关键：必须让检测器也知道，否则拖球会被当成立式手势（抬手走 onPickCancel，球被复位）。
        touchHost?.setMoveMode(true)
        scheduleMoveModeTimeout()
        // 内移提示：用 sceneState.ballCenterPx 当"当前球心覆盖值"，后续布局都会沿用它，
        // 直到 applyBallLayout 把它清空（回到正常停靠位）。
        val (screenWidthPx, screenHeightPx) = FloatBallScreenMetrics.sizePx(hostContext, windowManager)
        val activeSide = effectiveActiveSide(settings)
        val (centerX, centerY) =
            FloatBallLayout.ballCenterPx(settings, metrics, activeSide, screenWidthPx, screenHeightPx)
        val nudge = MOVE_MODE_HINT_DP * metrics.density
        val inward = if (centerX < screenWidthPx / 2f) nudge else -nudge
        sceneState?.ballCenterPx?.value = Offset(centerX + inward, centerY)
        syncDisplayBallLayout(settings)
    }

    /** 退出移动模式并让球回到正常停靠布局（没拖就超时复位也走这里）。 */
    fun exitMoveMode() {
        if (!moveModeActive) return
        moveModeActive = false
        touchHost?.setMoveMode(false)
        moveModeExitRunnable?.let { mainHandler.removeCallbacks(it) }
        moveModeExitRunnable = null
        sceneState?.ballCenterPx?.value = null
        settingsState?.value?.let { applyBallLayout(it) }
    }

    /**
     * 长按手势直接接管为拖动挪球（手指不抬起直接拖动挪球，抬手停在落点）。
     *
     * 不排 [scheduleMoveModeTimeout]：那个超时是给圆环「移动」入口「还没开始拖」用的；
     * 这里用户已经在拖，若 6 秒后照样复位，球会在手指还按着时被弹回原位置。
     */
    fun enterDirectMoveDrag(downX: Float, downY: Float, currentX: Float, currentY: Float) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { enterDirectMoveDrag(downX, downY, currentX, currentY) }
            return
        }
        val settings = settingsState?.value ?: return
        val view = displayView ?: return
        val metrics = view.resources.displayMetrics

        moveModeActive = true
        // 上一次圆环「移动」留下的超时不能带进这次拖动，否则它到点会把球从手指下弹走。
        moveModeExitRunnable?.let { mainHandler.removeCallbacks(it) }
        moveModeExitRunnable = null
        touchHost?.beginDirectMove(downX, downY, currentX, currentY)

        cancelCursorPickPreview()
        armDragSessionAtFinger(
            settings = settings,
            metrics = metrics,
            touchDownX = downX,
            touchDownY = downY,
            fingerX = currentX,
            fingerY = currentY,
            fromEdgeGesture = false
        )
        setDragging(true)
        ballDraggingState?.value = true
        ballIconView?.setDragging(true)
        flushDragChromeLayout(syncAnchorState = true)
        updatePickAndBallFromFinger(moveBallWindow = true)
    }

    private fun scheduleMoveModeTimeout() {
        moveModeExitRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { exitMoveMode() }
        moveModeExitRunnable = runnable
        mainHandler.postDelayed(runnable, MOVE_MODE_TIMEOUT_MS)
    }

    /**
     * 移动模式下落手：**球停在落点**，把落点写成自由位置（CUSTOM + 横竖比例）。
     *
     * 以前这里按落点选边、只存竖直位置，球会吸附回边缘；用户要的是「挪到哪就停在哪」。
     * 先做**乐观更新**（立刻停在落点，不等数据库回程），再异步写设置。
     */
    fun finishMoveModeRelease(settings: AppSettings) {
        val density = displayView?.resources?.displayMetrics?.density ?: 1f
        // 手指没动过（误长按 / 点「移动」又直接松手）：维持原停靠/自由位置，不把球切成 CUSTOM。
        val moved = dragSession.fingerTravelPx() > MOVE_MODE_MIN_TRAVEL_DP * density
        // 必须在退出拖动态之前取：拖动中这里读的是 dragSession 里跟手的真实球心。
        val fractions = if (moved) FloatBallDragFinish.currentBallCenterFraction() else null
        moveModeActive = false
        touchHost?.setMoveMode(false)
        moveModeExitRunnable?.let { mainHandler.removeCallbacks(it) }
        moveModeExitRunnable = null
        sceneState?.ballCenterPx?.value = null

        if (fractions == null) {
            applyBallLayout(settings)
            return
        }
        val (xFraction, yFraction) = fractions
        val updated = settings.copy(
            floatBall = settings.floatBall.copy(
                floatBallPositionMode = FloatBallPositionMode.CUSTOM,
                floatBallCustomCenterXFraction = xFraction,
                floatBallPositionYFraction = yFraction
            )
        )
        settingsState?.value = updated
        applyBallLayout(updated)

        val hostContext = appContext ?: return
        val deps = OverlayDependencyAccess.overlayDependencies(hostContext) ?: return
        overlayScope.launch {
            // 模式 + 位置一次落盘：分两次写会先回流一次旧模式，球闪一下边缘。
            deps.settingsRepository.setFloatBallFreePosition(xFraction, yFraction)
        }
    }

    /** 应用内语言切换后重建悬浮球窗口，使 Compose/资源使用新 Locale。 */
    fun recreateForLocaleChange() = FloatBallLifecycle.recreateForLocaleChange()

    fun showOrUpdate(
        context: Context,
        settings: AppSettings,
        onPositionPersisted: (xFraction: Float, yFraction: Float) -> Unit,
        onActiveSidePersisted: (FloatBallSide) -> Unit = {}
    ) = FloatBallShow.showOrUpdate(context, settings, onPositionPersisted, onActiveSidePersisted)

    fun dismiss(destroyPickPanelShell: Boolean = false) =
        FloatBallDismiss.dismiss(destroyPickPanelShell)


    fun relayout() = FloatBallLifecycle.relayout()

    fun onKeyboardImeChanged() = FloatBallLifecycle.onKeyboardImeChanged()

    internal fun relayoutNow() {
        if (captureSuppressed) return
        val currentSettings = settingsState?.value ?: return
        if (isDragging) {
            val host = displayView ?: return
            dragScreenBounds = FloatBallScreenMetrics.bounds(host.context, windowManager)
            dragSession.refreshPointerTravel(
                settings = currentSettings,
                screenWidth = dragScreenBounds!!.width,
                screenHeight = dragScreenBounds!!.height
            )
            updatePickAndBallFromFinger(moveBallWindow = true)
        } else {
            dragScreenBounds = null
            recoverIdleTouchCaptureLayouts(currentSettings)
            applyAllLayouts(currentSettings)
        }
        bumpScreenLayoutGeneration()
    }

    internal fun bumpScreenLayoutGeneration() {
        sceneState?.screenLayoutGeneration?.let { state ->
            state.intValue = state.intValue + 1
        }
    }

    fun suppressForScreenshotCapture() = FloatBallCaptureChrome.suppressForScreenshotCapture()

    fun suppressChromeForRegionalPick() = suppressForScreenshotCapture()

    /** Hide float-ball chrome during edge regional pick without WM layout churn. */
    fun hideChromeForEdgeRegionalPick() = FloatBallCaptureChrome.hideChromeForEdgeRegionalPick()

    fun restoreAfterScreenshotCapture() = FloatBallCaptureChrome.restoreAfterScreenshotCapture()

    fun restoreChromeAfterRegionalPick() = restoreAfterScreenshotCapture()

    fun hideChromeForRingLauncher() = FloatBallCaptureChrome.hideChromeForRingLauncher()

    fun restoreChromeAfterRingLauncher() = FloatBallCaptureChrome.restoreChromeAfterRingLauncher()

    /** 圆环/蜂窝展示期间强制收起悬浮球触摸层（供启动器在抬手后二次确认）。 */
    fun suppressTouchHostsForActiveLauncherOverlay() =
        FloatBallCaptureChrome.suppressTouchHostsForActiveLauncherOverlay()

    fun ballCenterForRingLauncher(settings: AppSettings): Pair<Float, Float>? {
        val view = displayView ?: return null
        val metrics = view.resources.displayMetrics
        val (screenWidthPx, screenHeightPx) = FloatBallScreenMetrics.sizePx(view.context, windowManager)
        val activeSide = effectiveActiveSide(settings)
        val (centerX, centerY) = FloatBallLayout.ballCenterPx(
            settings = settings,
            metrics = metrics,
            activeSide = activeSide,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx
        )
        return centerX to centerY
    }

    /**
     * 浮层布局用的密度提示（让圆环与球的手感同源，并纠正部分 ROM 上 applicationContext 密度偏低）。
     *
     * 只回传**密度**，不回传屏幕宽：宽度必须由调用方按**当前方向**自己算。历史上这里回传的是
     * `(density, screenWidth)` 一整对，调用方一兜底常量就把假宽度（1080f）和假密度（1f）
     * 一起带了进来，圆环整圈按 1dp=1px 画（只有正常的 36%）。
     *
     * 返回 null 表示"没有更好的参考值"：球窗没建起来（未开启 / 被排除应用、临时暂停、锁屏
     * 抑制而 dismiss）时都属于这种情况，调用方按真实屏幕度量算即可。
     */
    fun ballDensityHint(settings: AppSettings? = null): Float? {
        val view = displayView ?: return null
        val viewDensity = view.resources.displayMetrics.density
        // 有设置时按球的实际尺寸反推；没有就退回球视图自己的密度。
        return settings?.let { ballLayoutDensityHint(it, viewDensity) } ?: viewDensity
    }

    private fun ballLayoutDensityHint(settings: AppSettings, viewDensity: Float): Float {
        // 用**高度**反推密度：不处理模式下宽度会按原图比例撑开，拿宽度除以 dp 值会得到一个错误的密度。
        val ballPx = FloatBallLayout.ballSize(settings, viewDensity).heightPx.toFloat()
        return ballPx / settings.floatBallSizeDp.coerceIn(36f, 96f)
    }

    internal fun detachChromeWindowsForCapture() {
        if (chromeDetachedForCapture) return
        if (windowManager == null) return
        displayView?.let { view ->
            if (view.isAttachedToWindow) {
                detachWindow(view, immediate = true)
            }
        }
        touchHost?.let { view ->
            if (view.isAttachedToWindow) {
                detachWindow(view, immediate = true)
            }
        }
        lineTouchHost?.let { view ->
            if (view.isAttachedToWindow) {
                detachWindow(view, immediate = true)
            }
        }
        chromeDetachedForCapture = true
    }

    internal fun reattachChromeWindowsAfterCapture() {
        if (!chromeDetachedForCapture) return
        val wm = windowManager ?: return
        val display = displayView
        val touch = touchHost
        val lineTouch = lineTouchHost
        val displayLp = displayLayoutParams
        val touchLp = touchLayoutParams
        val lineTouchLp = lineTouchLayoutParams
        if (display != null && displayLp != null && !display.isAttachedToWindow) {
            attachWindow(display, displayLp, wm)
            com.slideindex.app.perf.OverlayDrawProbe.attach(display, "ball-display")
        }
        if (touch != null && touchLp != null && !touch.isAttachedToWindow) {
            attachWindow(touch, touchLp, wm)
            com.slideindex.app.perf.OverlayDrawProbe.attach(touch, "ball-touch")
        }
        if (lineTouch != null && lineTouchLp != null && !lineTouch.isAttachedToWindow) {
            attachWindow(lineTouch, lineTouchLp, wm)
            com.slideindex.app.perf.OverlayDrawProbe.attach(lineTouch, "ball-line-touch")
        }
        chromeDetachedForCapture = false
    }

    /** Ends drag UI when the screen turns off; chrome windows stay attached. */
    fun onScreenOff() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onScreenOff() }
            return
        }
        hideCursor()
    }

    internal fun ensureWindows(hostContext: Context, settings: AppSettings) {
        FloatBallStashPanel.warmUpBelowChrome(hostContext)
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val overlayContext = OverlayCompose.themedContext(hostContext)
        val state = FloatBallSceneState(settings)
        sceneState = state
        dragActiveSideOverrideState = mutableStateOf(null)

        val cursorPreview = FloatBallCursorPreviewView(overlayContext).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // 用 INVISIBLE 而非 GONE：Pixel Fold 展开切屏时常驻 GONE 浮窗子视图易触发 WindowManager 延迟（#151）
            visibility = View.INVISIBLE
        }
        val ballIcon = FloatBallIconView(overlayContext)

        val dragCallbacks = object {
            fun onGestureHint(gestureType: FloatBallGestureType?) {
                currentGestureHintType = gestureType
                updateGestureHintWindow()
            }

            fun onPreviewStart(screenX: Float, screenY: Float) {
                slopPreviewProgress = 0f
                showCursorPickPreview(screenX, screenY)
            }

            fun onPreviewProgress(progress: Float) {
                slopPreviewProgress = progress
                if (!slopPhaseBallFollowActive) {
                    updateCursorPickPreviewAlpha(progress)
                }
            }

            fun onPreviewMove(
                touchDownX: Float,
                touchDownY: Float,
                fingerX: Float,
                fingerY: Float,
                fromLineStrip: Boolean
            ) {
                updateSlopPhaseBallFollow(
                    fromLineStrip = fromLineStrip,
                    touchDownX = touchDownX,
                    touchDownY = touchDownY,
                    fingerX = fingerX,
                    fingerY = fingerY
                )
            }

            fun onPreviewCancel() {
                cancelSlopPhaseBallFollow()
                cancelCursorPickPreview()
            }

            fun onStart(touchDownX: Float, touchDownY: Float, fingerX: Float, fingerY: Float) {
                if (isDragging && dragOriginatedFromLine) return
                if (slopPhaseBallFollowActive && slopPhaseFromLineStrip) {
                    cancelSlopPhaseBallFollow()
                }
                if (!slopPhaseBallFollowActive) {
                    activeSideAtDragStart = null
                    dragOriginatedFromLine = false
                    lineDragEndedWithGesture = false
                    dragActiveSideOverride = null
                }
                // 球窗是触摸模态的：拖动全程不需要扩窗，只需关掉线条窗的拦截。
                setLineTouchHostEnabled(false)
                showCursorAtScreenTouch(
                    touchDownX = touchDownX,
                    touchDownY = touchDownY,
                    fingerX = fingerX,
                    fingerY = fingerY,
                    deferBallWindowMutation = true
                )
            }

            fun onDrag(fingerX: Float, fingerY: Float) {
                onFingerDrag(fingerX, fingerY, fromLineStrip = false)
                onDragMoved()
            }

            fun onEnd() {
                if (dragOriginatedFromLine) return
                completeDragGesture()
            }

            fun onCancel() {
                if (dragOriginatedFromLine) return
                val hadPauseIntent = cursorPausedState?.value == true || selectionStartState?.value != null
                if (!hadPauseIntent && !regionalPickActive) {
                    val anchor = currentPickAnchor()
                    val density = displayView?.resources?.displayMetrics?.density ?: 1f
                    if (anchor != null) {
                        com.slideindex.app.link.LinkRadarOverlay.onPointerTapRequested(anchor.x, anchor.y, 22f * density)
                    }
                }
                activeSideAtDragStart = null
                dragOriginatedFromLine = false
                lineDragEndedWithGesture = false
                dragActiveSideOverride = null
                hideCursor()
            }

            /**
             * 第二根手指取消黄框/区域选择：清选中态、回红十字，但保留本次拖动。
             *
             * 这里**不走** onCancel：本次取词只是取消选中，第一根手指还要继续瞄准；
             * 后续是否提交由检测器在重新黄框后恢复。
             */
            fun onSelectionCancel() {
                restoreActiveDragFromPauseOrigin()
                // 选中态取消后先不显示旧目标的预览框；下一次移动再按新位置重新命中。
                selectionPreviewBoundsState?.value = null
                syncCursorChromeAppearance()
                // 取消后原地停不稳：必须以当前锚点为基线，移动超过取消容差才重新起暂停计时。
                val anchor = currentPickAnchor()
                lastPauseScheduleX = anchor?.x ?: Float.NaN
                lastPauseScheduleY = anchor?.y ?: Float.NaN
            }
        }

        val displayDialogOwner = OverlayComposeOwner()
        val displayHost = FloatBallDisplayHost(
            context = overlayContext,
            lineChromeOwner = displayDialogOwner,
            ballIconView = ballIcon,
            cursorPreviewView = cursorPreview
        ).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val touchLayout = FloatBallTouchHostLayout(
            context = overlayContext,
            sceneState = state,
            settingsProvider = { state.settingsState.value },
            activeSideProvider = { effectiveActiveSide(state.settingsState.value) },
            screenSizeProvider = { FloatBallScreenMetrics.sizePx(overlayContext, wm) }
        ).apply {
            updateSettings(settings)
            bindBallCallbacks(
                onDragStart = { touchDownX, touchDownY, fingerX, fingerY ->
                    dragCallbacks.onStart(touchDownX, touchDownY, fingerX, fingerY)
                },
                onDrag = { fingerX, fingerY -> dragCallbacks.onDrag(fingerX, fingerY) },
                onDragEnd = { dragCallbacks.onEnd() },
                onDragCancel = { dragCallbacks.onCancel() },
                onGesture = { gestureType, rawX, rawY, touchDownX, touchDownY ->
                    hideGestureHintWindow()
                    // 移动模式下绝不执行悬浮球手势（含长按/双击）：这次拖动只是挪球。
                    if (!moveModeActive) {
                        performFloatBallGesture(
                            state.settingsState.value,
                            gestureType,
                            rawX,
                            rawY,
                            touchDownRawX = touchDownX,
                            touchDownRawY = touchDownY
                        )
                    }
                },
                onGestureHint = { hint ->
                    if (moveModeActive) {
                        hideGestureHintWindow()
                    } else {
                        dragCallbacks.onGestureHint(hint)
                    }
                },
                onPickPreviewStart = dragCallbacks::onPreviewStart,
                onPickPreviewProgress = dragCallbacks::onPreviewProgress,
                onPickPreviewMove = { touchDownX, touchDownY, fingerX, fingerY ->
                    dragCallbacks.onPreviewMove(touchDownX, touchDownY, fingerX, fingerY, fromLineStrip = false)
                },
                onPickPreviewCancel = dragCallbacks::onPreviewCancel,
                onPickSelectionCancel = dragCallbacks::onSelectionCancel,
                onLauncherCaptureCancel = {},
            onLauncherCaptureMove = { x, y ->
                    handleFloatBallLauncherCaptureMove(x, y)
                },
                onLauncherCaptureUp = { x, y ->
                    handleFloatBallLauncherCaptureUp(
                        rawX = x,
                        rawY = y,
                        fromLineStrip = false,
                        settings = state.settingsState.value
                    )
                },
                // FV「自定义手势」：只有库里存在自定义手势且画的是曲线时才介入（见 handleFloatBallCustomGesture）。
                onCustomGestureResolve = { path, rawX, rawY, touchDownX, touchDownY ->
                    handleFloatBallCustomGesture(
                        settings = state.settingsState.value,
                        path = path,
                        rawX = rawX,
                        rawY = rawY,
                        touchDownRawX = touchDownX,
                        touchDownRawY = touchDownY
                    )
                }
            )
        }

        val lineTouchLayout = FloatBallStripHost(
            context = overlayContext,
            sceneState = state,
            settingsProvider = { state.settingsState.value },
            activeSideProvider = { effectiveActiveSide(state.settingsState.value) },
            screenSizeProvider = { FloatBallScreenMetrics.sizePx(overlayContext, wm) }
        ).apply {
            updateSettings(settings)
            bindDragCallbacks(
                onDragStart = { touchDownX, touchDownY, fingerX, fingerY ->
                    prepareLineDrag(touchDownX, touchDownY, fingerX, fingerY)
                },
                onDrag = { fingerX, fingerY ->
                    onFingerDrag(fingerX, fingerY, fromLineStrip = true)
                    onDragMoved()
                },
                onDragEnd = {
                    if (isDragging && !dragOriginatedFromLine) return@bindDragCallbacks
                    // 与球侧一致：换边在 finishDrag 里于取词提交之后执行。
                    completeDragGesture()
                },
                onDragCancel = {
                    if (isDragging && !dragOriginatedFromLine) return@bindDragCallbacks
                    when {
                        lineDragEndedWithGesture -> {
                            lineDragEndedWithGesture = false
                            commitLineDragSideSwap()
                            cancelDragWithoutPick()
                        }
                        hasPickPauseIntentForCommit() -> completeDragGesture()
                        else -> {
                            revertLineDragSideSwapIfNeeded()
                            cancelDragWithoutPick()
                        }
                    }
                },
                onGesture = { gestureType, rawX, rawY, touchDownX, touchDownY ->
                    lineDragEndedWithGesture = true
                    hideGestureHintWindow()
                    performFloatBallGesture(
                        state.settingsState.value,
                        gestureType,
                        rawX,
                        rawY,
                        fromLineStrip = true,
                        touchDownRawX = touchDownX,
                        touchDownRawY = touchDownY
                    )
                },
                onGestureHint = dragCallbacks::onGestureHint,
                onPickPreviewStart = dragCallbacks::onPreviewStart,
                onPickPreviewProgress = dragCallbacks::onPreviewProgress,
                onPickPreviewMove = { touchDownX, touchDownY, fingerX, fingerY ->
                    dragCallbacks.onPreviewMove(touchDownX, touchDownY, fingerX, fingerY, fromLineStrip = true)
                },
                onPickPreviewCancel = dragCallbacks::onPreviewCancel,
                onPickSelectionCancel = dragCallbacks::onSelectionCancel,
                onLauncherCaptureCancel = {},
            onLauncherCaptureMove = { x, y ->
                    handleFloatBallLauncherCaptureMove(x, y)
                },
                onLauncherCaptureUp = { x, y ->
                    handleFloatBallLauncherCaptureUp(
                        rawX = x,
                        rawY = y,
                        fromLineStrip = true,
                        settings = state.settingsState.value
                    )
                },
                // 边缘线条（触钮）与球共用同一套 FV 自定义手势判定。
                // 必须带 fromLineStrip=true：线条恒在球停靠侧的对侧，面板侧别再靠它换算。
                onCustomGestureResolve = { path, rawX, rawY, touchDownX, touchDownY ->
                    handleFloatBallCustomGesture(
                        settings = state.settingsState.value,
                        path = path,
                        rawX = rawX,
                        rawY = rawY,
                        touchDownRawX = touchDownX,
                        touchDownRawY = touchDownY,
                        fromLineStrip = true
                    )
                }
            )
        }

        val displayLp = buildDisplayLayoutParams(hostContext, "XG:ball-display")
        // 对齐 FV：球触摸窗是"触摸模态"的小窗，手指拖出窗外也能继续收事件，因此拖动不需要扩窗。
        val touchLp = buildTouchLayoutParams(hostContext, "XG:ball-touch", touchModal = true)
        val lineTouchLp = buildTouchLayoutParams(hostContext, "XG:ball-line")

        val displayAdded = attachWindow(displayHost, displayLp, wm)
        if (displayAdded) {
            com.slideindex.app.perf.OverlayDrawProbe.attach(displayHost, "ball-display")
        }
        if (!displayAdded) {
            Log.e(TAG, "failed to add display overlay")
            displayDialogOwner.destroy()
            return
        }

        // 线条改成两条独立窄窗（纯 View 绘制），运行时不再走全屏 Compose 线层。
        lineWindowLeft = FloatBallLineWindow(hostContext, alignRight = false).also { it.attach() }
        lineWindowRight = FloatBallLineWindow(hostContext, alignRight = true).also { it.attach() }

        // 【单窗】球图标直接挂进触摸窗：窗口既画球又是命中区，不再有第二个"球窗"要同步位置。

        val touchAdded = attachWindow(touchLayout, touchLp, wm)
        if (touchAdded) {
            com.slideindex.app.perf.OverlayDrawProbe.attach(touchLayout, "ball-touch")
        }
        if (!touchAdded) {
            Log.e(TAG, "failed to add ball touch overlay")
            detachWindow(displayHost)
            displayDialogOwner.destroy()
            return
        }

        // 【P2】触发区条带窗自己画线：线窗不再需要为这条边单独开一个窗。
        val stripLine = FloatBallLineView(hostContext).also { line ->
            lineTouchLayout.addView(
                line,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        stripLineView = stripLine

        val lineTouchAdded = attachWindow(lineTouchLayout, lineTouchLp, wm)
        if (lineTouchAdded) {
            com.slideindex.app.perf.OverlayDrawProbe.attach(lineTouchLayout, "ball-line-touch")
        }
        if (!lineTouchAdded) {
            Log.e(TAG, "failed to add line touch overlay")
            detachWindow(touchLayout)
            detachWindow(displayHost)
            displayDialogOwner.destroy()
            return
        }

        windowManager = wm
        windowGeneration = com.slideindex.app.service.SlideIndexAccessibilityService
            .overlayHostGeneration()
        displayView = displayHost
        displayLayoutParams = displayLp
        displayOwner = displayDialogOwner
        touchHost = touchLayout
        touchLayoutParams = touchLp
        lineTouchHost = lineTouchLayout
        lineTouchLayoutParams = lineTouchLp
        // 手势"按住才成立"状态卡死（UP/CANCEL 丢失）时，收回全屏触摸窗。
        touchLayout.onCaptureStalled = { recoverStuckTouchCapture() }
        lineTouchLayout.onCaptureStalled = { recoverStuckTouchCapture() }
        // 闲置隐身：按下命中球区就显形，抬手/取消后按闲置时长安排隐身。
        touchLayout.onBallPressed = { onFloatBallPressed() }
        touchLayout.onBallReleased = { onFloatBallReleased() }
        ballIconView = ballIcon
        cursorPreviewView = cursorPreview
        appContext = hostContext
        screenOffDismissReceiver.register(hostContext)
        gestureHintWindow.attach(hostContext, wm)

        applyAllLayouts(settings)
        scheduleChromeAbovePanels(delayMs = 0L)
        displayHost.post { scheduleChromeAbovePanels(delayMs = 0L) }
    }

    private fun releaseAllTouchCaptures() {
        touchHost?.forceEndGestureCapture()
        lineTouchHost?.cancelGesture()
        collapseBallTouchHostFromFullscreen()
        collapseLineTouchHostFromFullscreen()
    }

    /**
     * 取词/侧边条手势卡死（UP/CANCEL 丢失）兜底。
     *
     * 手势没收到收尾事件时，触摸窗会一直停在全屏可触摸状态，整屏都会被它吃掉。
     * 这里按"取消"语义收尾：清掉拖拽状态 → 解除全屏捕获 → 回到空闲布局。
     */
    private fun recoverStuckTouchCapture() {
        clearLauncherAssociatedDragState()
        releaseAllTouchCaptures()
        settingsState?.value?.let { recoverIdleTouchCaptureLayouts(it) }
    }

    /** 空闲态：从全屏捕获缩回触钮区，并同步 WM 几何（z-order 重挂前必须调用）。 */
    internal fun recoverIdleTouchCaptureLayouts(settings: AppSettings) {
        // 启动器接管手势期间不能复位/隐藏触摸窗：窗口一缩一藏，系统就会给正在拖动的窗口
        // 发 ACTION_CANCEL，表现为"线侧长按后不松手选不中槽位"。
        if (isLauncherCaptureActive()) return
        if (isDragging) return
        collapseBallTouchHostFromFullscreen()
        collapseLineTouchHostFromFullscreen()
        syncTouchWindowLayout(settings)
        ensureDisplayPassthrough()
        syncSplitIdleChrome(settings)
    }

    private fun shouldUseSplitIdleChrome(settings: AppSettings): Boolean {
        // 空闲层已停用：线条由原生窄窗绘制、球由 display 层绘制，不再需要
        // 「display 层 GONE 时用触摸窗里的 Compose 顶替」这一套，避免每次空闲创建 Compose 组合。
        return false
    }

    internal fun syncSplitIdleChrome(settings: AppSettings) {
        if (!shouldUseSplitIdleChrome(settings)) {
            clearSplitIdleChrome()
            if (isDragging || cursorPreviewActive) {
                expandDisplayWindowToFullscreen()
                displayView?.visibility = View.VISIBLE
            } else {
                syncDisplayBallLayout(settings)
            }
            return
        }
        displayView?.visibility = View.GONE
        val overlayContext = touchHost?.context ?: displayView?.context ?: return
        val state = sceneState ?: return
        if (ballIdleChromeView == null) {
            val owner = OverlayComposeOwner()
            ballIdleChromeOwner = owner
            ballIdleChromeView = OverlayCompose.createComposeView(overlayContext, owner).apply {
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setContent {
                    FloatBallIdleBallChrome(
                        sceneState = state,
                        dragActiveSideOverrideState = dragActiveSideOverrideState!!
                    )
                }
            }
        }
        if (lineIdleChromeView == null) {
            val owner = OverlayComposeOwner()
            lineIdleChromeOwner = owner
            lineIdleChromeView = OverlayCompose.createComposeView(overlayContext, owner).apply {
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setContent {
                    FloatBallIdleLineChrome(sceneState = state)
                }
            }
        }
        touchHost?.setIdleChrome(ballIdleChromeView, ballIdleChromeOwner)
        lineTouchHost?.setIdleChrome(lineIdleChromeView, lineIdleChromeOwner)
    }

    internal fun clearSplitIdleChrome() {
        touchHost?.setIdleChrome(null, null)
        lineTouchHost?.setIdleChrome(null, null)
    }

    internal fun destroySplitIdleChrome() {
        clearSplitIdleChrome()
        OverlayCompose.disposeComposeView(ballIdleChromeView)
        OverlayCompose.disposeComposeView(lineIdleChromeView)
        ballIdleChromeView = null
        lineIdleChromeView = null
        ballIdleChromeOwner?.destroy()
        ballIdleChromeOwner = null
        lineIdleChromeOwner?.destroy()
        lineIdleChromeOwner = null
    }

    private fun ensureDisplayPassthrough() {
        val view = displayView ?: return
        val wm = windowManager ?: return
        val params = displayLayoutParams ?: return
        val needsNotTouchable = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
        if (!needsNotTouchable) return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (view.isAttachedToWindow) {
            runCatching { wm.updateViewLayout(view, params) }
                .onFailure { Log.w(TAG, "ensureDisplayPassthrough failed", it) }
        }
    }

    private fun syncTouchCaptureLayouts() {
        settingsState?.value?.let {
            syncBallTouchWindowLayout(it)
            syncLineTouchWindowLayout(it)
        }
    }

    internal fun setLineTouchHostEnabled(enabled: Boolean) =
        FloatBallTouchWindowLayout.setLineTouchHostEnabled(enabled)

    internal fun expandBallTouchCapture() =
        FloatBallTouchWindowLayout.expandBallTouchCapture()

    internal fun expandLineTouchCapture() =
        FloatBallTouchWindowLayout.expandLineTouchCapture()

    internal fun expandTouchHostToFullscreen(
        view: View?,
        params: WindowManager.LayoutParams?
    ) =
        FloatBallTouchWindowLayout.expandTouchHostToFullscreen(view, params)

    internal fun collapseLineTouchHostFromFullscreen() =
        FloatBallTouchWindowLayout.collapseLineTouchHostFromFullscreen()

    internal fun collapseBallTouchHostFromFullscreen() =
        FloatBallTouchWindowLayout.collapseBallTouchHostFromFullscreen()

    internal fun isTouchHostFullscreen(params: WindowManager.LayoutParams): Boolean =
        params.width == WindowManager.LayoutParams.MATCH_PARENT &&
            params.height == WindowManager.LayoutParams.MATCH_PARENT

    /**
     * 全屏捕获收尾的兜底还原。
     *
     * `sync*WindowLayout` 在 sceneState 为空或被拖动态挡住时会直接 return，
     * 光靠它收不回来；这里按撑大前的快照还原尺寸与 flags。没有快照（旧会话遗留的
     * 全屏窗）就缩到 1×1 并置为不可触摸，避免整屏窗常驻、每帧整屏重绘。
     */
    fun restoreTouchHostFromFullscreen(
        view: View,
        params: WindowManager.LayoutParams,
        wm: WindowManager,
    ) =
        FloatBallTouchWindowLayout.isTouchHostFullscreen(params)

    internal fun setBallTouchHostPassthrough(passthrough: Boolean) =
        FloatBallTouchWindowLayout.setBallTouchHostPassthrough(passthrough)

    internal fun setLineTouchHostPassthrough(passthrough: Boolean) =
        FloatBallTouchWindowLayout.setLineTouchHostPassthrough(passthrough)


    /** 空闲态：球体触摸窗仅覆盖球区（WM 小块，避免挡屏）。 */
    internal fun syncBallTouchWindowLayout(settings: AppSettings) {
        if (isDragging && !captureSuppressed) return
        val view = touchHost ?: return
        val wm = windowManager ?: return
        val params = touchLayoutParams ?: return
        val state = sceneState ?: return
        val isLandscape = isLandscapeLayout()
        if (FloatBallLayout.isKeyboardTriggerDisabled(settings, isLandscape)) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            params.width = 1
            params.height = 1
            runCatching { wm.updateViewLayout(view, params) }
            return
        }
        val metrics = view.resources.displayMetrics
        val (screenW, screenH) = FloatBallScreenMetrics.sizePx(view.context, wm)
        val activeSide = effectiveActiveSide(settings)
        val bounds = state.ballTouchBounds(
            settings = settings,
            metrics = metrics,
            activeSide = activeSide,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = isLandscape,
        )
        if (captureSuppressed || passthroughRestorePending || isAdjustBarCoveringBall()) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        params.x = bounds.left
        params.y = bounds.top
        params.width = bounds.width().coerceAtLeast(1)
        params.height = bounds.height().coerceAtLeast(1)
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "syncBallTouchWindowLayout failed", it) }
    }

    /** 空闲态：线条触摸窗仅覆盖线条触发区。 */
    internal fun syncLineTouchWindowLayout(settings: AppSettings) {
        if (isLauncherCaptureActive()) return
        if (isDragging) {
            if (!dragOriginatedFromLine) {
                setLineTouchHostEnabled(false)
            }
            return
        }
        val view = lineTouchHost ?: return
        val wm = windowManager ?: return
        val params = lineTouchLayoutParams ?: return
        val state = sceneState ?: return
        val isLandscape = isLandscapeLayout()
        val showLine = state.lineVisible.value &&
            FloatBallLayout.shouldShowLine(settings) &&
            !captureSuppressed &&
            !passthroughRestorePending &&
            !FloatBallLayout.isKeyboardTriggerDisabled(settings, isLandscape)
        if (!showLine) {
            setLineTouchHostEnabled(false)
            return
        }
        val metrics = view.resources.displayMetrics
        val (screenW, screenH) = FloatBallScreenMetrics.sizePx(view.context, wm)
        val inactiveSide = FloatBallSide.opposite(effectiveActiveSide(settings))
        val bounds = state.lineHitRect(
            settings = settings,
            metrics = metrics,
            inactiveSide = inactiveSide,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = isLandscape,
        )
        view.visibility = View.VISIBLE
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        params.x = bounds.left
        params.y = bounds.top
        params.width = bounds.width().coerceAtLeast(1)
        params.height = bounds.height().coerceAtLeast(1)
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "syncLineTouchWindowLayout failed", it) }
    }

    internal fun syncTouchWindowLayout(settings: AppSettings) {
        syncBallTouchWindowLayout(settings)
        syncLineTouchWindowLayout(settings)
    }

    /**
     * 输入层接管（system_server 模块）用的现场命中复核。
     *
     * 由 binder 线程调用，因此只读快照数据（设置快照、场景状态、屏幕尺寸），不触碰 View 结构；
     * 球的位置会随停靠/自定义/键盘弹出/横屏变化，所以这里**当次现算**，
     * 不用缓存矩形——算不到就返回 false，模块据此放行，绝不吞掉无人处理的触摸。
     */
    fun canAcceptForwardedTouchAt(target: Int, x: Float, y: Float): Boolean {
        val view = displayView ?: touchHost ?: lineTouchHost ?: return false
        val state = sceneState ?: return false
        val settings = state.settingsState.value
        if (!settings.floatBallEnabled || captureSuppressed || passthroughRestorePending || isDragging) return false
        val isLandscape = isLandscapeLayout()
        if (FloatBallLayout.isKeyboardTriggerDisabled(settings, isLandscape)) return false
        val metrics = view.resources.displayMetrics
        val (screenW, screenH) = FloatBallScreenMetrics.sizePx(view.context, windowManager)
        val activeSide = effectiveActiveSide(settings)
        return when (target) {
            com.slideindex.app.xposed.bridge.ModuleHookBridgeContract.TARGET_FLOAT_BALL ->
                state.ballHitRect(
                    settings = settings,
                    metrics = metrics,
                    activeSide = activeSide,
                    screenWidthPx = screenW,
                    screenHeightPx = screenH,
                    isLandscape = isLandscape,
                ).contains(x.roundToInt(), y.roundToInt())

            com.slideindex.app.xposed.bridge.ModuleHookBridgeContract.TARGET_FLOAT_LINE ->
                FloatBallLayout.shouldShowLine(settings) &&
                    state.lineHitRect(
                        settings = settings,
                        metrics = metrics,
                        inactiveSide = FloatBallSide.opposite(activeSide),
                        screenWidthPx = screenW,
                        screenHeightPx = screenH,
                        isLandscape = isLandscape,
                    ).contains(x.roundToInt(), y.roundToInt())

            else -> false
        }
    }

    /** 输入层转发来的触摸：交给对应的触摸窗，复用既有手势检测（必须在主线程调用）。 */
    fun handleForwardedTouch(target: Int, event: android.view.MotionEvent): Boolean = when (target) {
        com.slideindex.app.xposed.bridge.ModuleHookBridgeContract.TARGET_FLOAT_BALL ->
            touchHost?.handleForwardedTouch(event) ?: false
        com.slideindex.app.xposed.bridge.ModuleHookBridgeContract.TARGET_FLOAT_LINE ->
            lineTouchHost?.handleForwardedTouch(event) ?: false
        else -> false
    }

    /**
     * 输入层会话结束：结束该目标的手势并收回空闲布局。
     *
     * [selectionCancel] = 多指/桥断等非正常结束：先清掉黄框/区域选中，再收手势。
     * 否则线条侧的 cancel 会因“黄框暂停 = 提交”而弹出取词面板。
     */
    fun cancelForwardedTouch(target: Int, selectionCancel: Boolean = false) {
        when (target) {
            com.slideindex.app.xposed.bridge.ModuleHookBridgeContract.TARGET_FLOAT_BALL -> {
                touchHost?.forceEndGestureCapture()
                collapseBallTouchHostFromFullscreen()
            }
            com.slideindex.app.xposed.bridge.ModuleHookBridgeContract.TARGET_FLOAT_LINE -> {
                if (selectionCancel) lineTouchHost?.cancelPickSelection()
                lineTouchHost?.cancelGesture()
                collapseLineTouchHostFromFullscreen()
            }
        }
    }

    private fun buildDisplayLayoutParams(
        context: Context,
        title: String = "XG:ball-display",
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.overlayWindowType(context),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.title = title
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
    }

    private fun buildTouchLayoutParams(
        context: Context,
        title: String = "XG:ball-touch",
        /** true = 触摸模态：球窗按下后，手指移出窗口也继续收到 MOVE/UP（FV 的做法，拖动无需扩窗）。 */
        touchModal: Boolean = false,
    ): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (!touchModal) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        return WindowManager.LayoutParams(
            1,
            1,
            OverlayWindowTypes.overlayWindowType(context),
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.title = title
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
    }

    internal fun hideGestureHintWindow() {
        currentGestureHintType = null
        gestureHintWindow.hide()
    }

    private fun updateGestureHintWindow() {
        val gestureType = currentGestureHintType
        if (gestureType == null || !isDragging) {
            gestureHintWindow.hide()
            return
        }
        val settings = settingsState?.value ?: run {
            gestureHintWindow.hide()
            return
        }
        val action = settings.floatBallGestureActions[gestureType] ?: GestureAction.None
        if (action is GestureAction.None) {
            gestureHintWindow.hide()
            return
        }
        val view = displayView ?: return
        val metrics = view.resources.displayMetrics
        val density = metrics.density
        gestureHintWindow.update(
            action = action,
            // 跟主题强调色走（不是 themeColorArgb 那个默认紫）：与球/线条保持一致。
            accentArgb = resolveAppAccentArgb(view.context, settings),
            fingerX = dragSession.dragFingerX,
            fingerY = dragSession.dragFingerY,
            dockSide = effectiveActiveSide(settings),
            density = density
        )
    }

    private fun isOverlayLauncherAction(action: GestureAction): Boolean =
        action == GestureAction.RingLauncher || action == GestureAction.HoneycombLauncher

    private fun createFloatBallActionExecutor(
        hostContext: Context,
        deps: com.slideindex.app.di.OverlayDependencies
    ): ActionExecutor = ActionExecutor(
        context = hostContext,
        appRepository = deps.appRepository,
        onShellCommandsPersist = { commands ->
            overlayScope.launch {
                deps.settingsRepository.setShellCommands(commands)
            }
        }
    )




    private fun handleFloatBallLauncherCaptureMove(rawX: Float, rawY: Float) {
        RingLauncherOverlayWindow.updatePointer(rawX, rawY)
        HoneycombAppPickerOverlayWindow.updatePointer(rawX, rawY)
    }

    private fun handleFloatBallLauncherCaptureUp(
        rawX: Float,
        rawY: Float,
        fromLineStrip: Boolean,
        settings: AppSettings
    ) {
        val hostContext = overlayHostContext()
            ?: displayView?.context?.applicationContext
        val deps = hostContext?.let { OverlayDependencyAccess.overlayDependencies(it) }
        if (hostContext == null || deps == null) {
            RingLauncherOverlayWindow.dismiss()
            HoneycombAppPickerOverlayWindow.dismiss()
            releaseFloatBallLauncherCapture(fromLineStrip)
            return
        }
        val actionExecutor = createFloatBallActionExecutor(hostContext, deps)
        when {
            RingLauncherOverlayWindow.isShowing -> {
                RingLauncherOverlayWindow.confirmSelection(
                    rawX = rawX,
                    rawY = rawY,
                    actionExecutor = actionExecutor,
                    settings = settings
                )
            }
            HoneycombAppPickerOverlayWindow.isShowing -> {
                HoneycombAppPickerOverlayWindow.confirmSelection(rawX = rawX, rawY = rawY)
            }
        }
        releaseFloatBallLauncherCapture(fromLineStrip)
        if (!RingLauncherOverlayWindow.isShowing && !HoneycombAppPickerOverlayWindow.isShowing) {
            displayView?.visibility = View.VISIBLE
        }
    }


    /**
     * 结束「长按 → 圆环 / 蜂窝接管手势」，并收尾触摸窗与可见性。
     *
     * ⚠ 顺序不变量：球图标显示与否由 [syncDisplayBallLayout] 里的
     * `ballVisible && !isLauncherCaptureActive()` 决定，所以**可见性只能在接管标记解除之后重算**。
     * 圆环的恢复流程（`FloatBallCaptureChrome.restoreChromeAfterRingLauncher`）同样跑在抬手调用栈里，
     * 那时候标记还在——谁抢在解除之前算，球就会被重新写成 GONE，而且之后没有人再算第二次。
     * 真机表现：长按呼出圆环、原地松手取消后，悬浮球消失且不再出现。
     */
    private fun releaseFloatBallLauncherCapture(fromLineStrip: Boolean) {
        if (fromLineStrip) {
            lineTouchHost?.cancelLauncherCaptureMode()
        } else {
            touchHost?.cancelLauncherCaptureMode()
        }
        if (RingLauncherOverlayWindow.isShowing || HoneycombAppPickerOverlayWindow.isShowing) {
            // 启动器还在：球继续藏（display 窗由启动器侧收，不在这里恢复，免得盖住圆环），
            // 只重算一次球图标 + 收触摸窗，避免全屏触摸层继续抢事件。
            settingsState?.value?.let { syncDisplayBallLayout(it, layoutOnly = true) }
            suppressTouchHostsForLauncherOverlay()
            return
        }
        clearLauncherAssociatedDragState()
        releaseAllTouchCaptures()
        // 接管已解除、启动器已关闭：统一重算一次可见性（球 / 线条 / 触摸窗）。
        // 少了这一下，球图标会一直停在接管期间写下的 GONE。
        settingsState?.value?.let { updateChromeVisibility(it) }
    }

    internal fun isLauncherCaptureActive(): Boolean =
        touchHost?.isLauncherCaptureMode() == true || lineTouchHost?.isLauncherCaptureMode() == true

    /**
     * 圆环/蜂窝展示期间：隐藏并穿透悬浮球触摸窗。
     * 避免 updateViewLayout 把全屏触摸窗抬到启动器之上（部分 OEM 上会挡住圆环）。
     */
    internal fun suppressTouchHostsForLauncherOverlay() {
        if (!RingLauncherOverlayWindow.isShowing && !HoneycombAppPickerOverlayWindow.isShowing) return
        // 正在用"长按 → 不松手拖到槽位"的接管手势时不能隐藏/取消触摸窗：
        // 那会直接 CANCEL 掉正在进行的拖动，导致松手前无法选择槽位。
        if (isLauncherCaptureActive()) return
        clearLauncherAssociatedDragState()
        touchHost?.forceEndGestureCapture()
        lineTouchHost?.cancelGesture()
        touchHost?.visibility = View.GONE
        lineTouchHost?.visibility = View.GONE
        setBallTouchHostPassthrough(true)
        setLineTouchHostPassthrough(true)
        applyTouchHostOverlayPassthroughFlags()
    }

    internal fun applyTouchHostOverlayPassthroughFlags() {
        val wm = windowManager ?: return
        touchHost?.let { view ->
            val params = touchLayoutParams ?: return@let
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (view.isAttachedToWindow) {
                runCatching { wm.updateViewLayout(view, params) }
            }
        }
        lineTouchHost?.let { view ->
            val params = lineTouchLayoutParams ?: return@let
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (view.isAttachedToWindow) {
                runCatching { wm.updateViewLayout(view, params) }
            }
        }
    }

    private fun clearLauncherAssociatedDragState() {
        if (!isDragging && !slopPhaseBallFollowActive) return
        clearCursorUi(restoreLayout = false)
        slopPhaseBallFollowActive = false
        dragActiveSideOverride = null
        activeSideAtDragStart = null
        dragOriginatedFromLine = false
        lineDragEndedWithGesture = false
        setDragging(false)
    }

    private fun showFloatBallLauncherOverlay(
        settings: AppSettings,
        action: GestureAction,
        anchorX: Float,
        anchorY: Float,
        externalTracking: Boolean,
        fromLineStrip: Boolean,
        actionExecutor: ActionExecutor,
        hostContext: Context,
        panelSide: PanelSide? = null,
        touchRawX: Float = anchorX,
        touchRawY: Float = anchorY,
        triggerHapticked: Boolean = false,
    ) {
        cancelCursorPickPreview()
        clearSplitIdleChrome()
        hideGestureHintWindow()
        if (externalTracking) {
            displayView?.visibility = View.GONE
            if (fromLineStrip) {
                expandLineTouchCapture()
                lineTouchHost?.beginLauncherCaptureMode()
            } else {
                expandBallTouchCapture()
                // 窗口即将扩成全屏：球图标在窗内是 (0,0)，不藏起来会跑到屏幕左上角。
                ballIconView?.visibility = View.GONE
                touchHost?.beginLauncherCaptureMode()
            }
        }
        val onLaunch: (com.slideindex.app.launcher.QuickLauncherItem, Boolean) -> Unit = { item, longPressArmed ->
            releaseFloatBallLauncherCapture(fromLineStrip)
            displayView?.visibility = View.VISIBLE
            // 圆环里点开的条目（例如「快速启动器」槽位）要跟圆环落在同一侧，
            // 否则打开的面板会按宿主默认落到左边。
            actionExecutor.launchQuickItem(
                item,
                settings,
                longPressArmed = longPressArmed,
                panelSide = panelSide,
            )
        }
        val shown = when (action) {
            GestureAction.RingLauncher -> RingLauncherOverlayWindow.show(
                context = hostContext,
                settings = settings,
                anchorRawX = anchorX,
                anchorRawY = anchorY,
                externalTracking = externalTracking,
                onLaunch = onLaunch,
                // 长按呼出（按住跟手）时，可自动选中悬浮球正下方的第一个槽位，松手即启动。
                // 其它方式打开的圆环由手指/点击决定，不预设高亮。
                initialHighlightSlot = if (externalTracking && settings.floatBallLongPressAutoSelectRingSlot) 0 else -1,
                // 自动选中的"手指动过没有"以**按下那一刻的手指位置**为基准（不是锚点/球心）：
                // 球触摸区 48dp 见方，锚点却固定在贴边 20dp，拿锚点算会让按在球边天生超阈值。
                autoSelectOriginX = touchRawX,
                autoSelectOriginY = touchRawY,
                triggerHapticked = triggerHapticked,
                searchHost = com.slideindex.app.search.ring.AppRingLauncherSearchHost(
                    hostContext.applicationContext,
                ),
            )
            GestureAction.HoneycombLauncher -> HoneycombAppPickerOverlayWindow.show(
                context = hostContext,
                settings = settings,
                anchorRawX = anchorX,
                anchorRawY = anchorY,
                externalTracking = externalTracking,
                onLaunch = onLaunch
            )
            else -> false
        }
        if (!shown) {
            releaseFloatBallLauncherCapture(fromLineStrip)
            displayView?.visibility = View.VISIBLE
        } else if (!externalTracking) {
            releaseFloatBallLauncherCapture(fromLineStrip)
            displayView?.visibility = View.VISIBLE
        }
    }

    private fun performFloatBallGesture(
        settings: AppSettings,
        gestureType: FloatBallGestureType,
        rawX: Float,
        rawY: Float,
        fromLineStrip: Boolean = false,
        touchDownRawX: Float? = null,
        touchDownRawY: Float? = null
    ) {
        val action = settings.floatBallGestureActions[gestureType] ?: GestureAction.None
        if (action is GestureAction.None) return
        // 手势成立就震一下（触钮的 hapticGestureStart 同理，按阈值触发、与动作无关）。
        // 例外：绑定「返回」时，部分机型（如 Flyme）在返回真正生效时系统自己会震一次，
        // 再叠加我们的就是"两下"，所以返回单独给了开关（默认开）。
        // 主页 / 最近任务系统不震，一律由我们播。
        val skipBackHaptic = action == GestureAction.Back &&
            !settings.floatBallBackGestureHapticEnabled
        // 记下"触发这一下是否已经震过"：圆环开场自带一次震动，不传这个标记会叠成"两下"。
        val triggerHapticked = if (!skipBackHaptic) {
            displayView?.let { HapticHelper.floatBallGestureStart(it, settings) } == true
        } else {
            false
        }
        if (action == GestureAction.MoveFloatBall && gestureType == FloatBallGestureType.LONG_PRESS && !fromLineStrip) {
            enterDirectMoveDrag(
                downX = touchDownRawX ?: rawX,
                downY = touchDownRawY ?: rawY,
                currentX = rawX,
                currentY = rawY
            )
            return
        }
        executeFloatBallAction(
            settings = settings,
            action = action,
            rawX = rawX,
            rawY = rawY,
            fromLineStrip = fromLineStrip,
            touchDownRawX = touchDownRawX,
            touchDownRawY = touchDownRawY,
            // 只有长按才把「悬浮窗启动器」锚到球心（与历史行为一致）。
            anchorAtBallCenterForLauncher = gestureType == FloatBallGestureType.LONG_PRESS,
            triggerHapticked = triggerHapticked
        )
    }

    /**
     * FV「自定义手势」的运行时入口（见 `docs/reverse/fv-custom-gesture/03-runtime-pipeline.md`）。
     *
     * 判定交给 `resolveCustomGesture`（纯函数，三态与 FV 的 `q1.o.H()` 一一对应）：
     *  - `Native`   ：画的是直线手势 -> 返回 false，让悬浮球的原生方向手势继续处理；
     *  - `Consumed` ：画了曲线但没匹配到 -> 返回 true（消费掉，本次什么都不做，FV 语义）；
     *  - `Matched`  ：命中 -> 执行该手势绑定的动作并返回 true。
     *
     * 库里没有任何自定义手势时 `resolveCustomGesture` 直接返回 `Native`，因此未使用该功能的
     * 用户行为零变化。
     *
     * [fromLineStrip] 必须由调用方如实传入：它是「本次从哪一侧触发的」唯一来源。
     * 双贴边 / 双线模式下线条恒在球停靠侧的**对侧**，面板侧别要靠它取「线条侧」
     * （见 [executeFloatBallAction] → `FloatBallLayout.panelSideForLineStrip`）；
     * 写死 false 会让面板按球停靠侧打开，表现就是从线条触发时面板跑到对侧。
     */
    private fun handleFloatBallCustomGesture(
        settings: AppSettings,
        path: FloatArray,
        rawX: Float,
        rawY: Float,
        touchDownRawX: Float,
        touchDownRawY: Float,
        fromLineStrip: Boolean = false
    ): Boolean = when (val outcome = resolveCustomGesture(path)) {
        FvCustomGestureOutcome.Native -> false
        FvCustomGestureOutcome.Consumed -> true
        is FvCustomGestureOutcome.Matched -> {
            Log.i(TAG, "custom gesture matched: id=${outcome.gestureId}, action=${outcome.action}")
            executeFloatBallAction(
                settings = settings,
                action = outcome.action,
                rawX = rawX,
                rawY = rawY,
                fromLineStrip = fromLineStrip,
                touchDownRawX = touchDownRawX,
                touchDownRawY = touchDownRawY,
                anchorAtBallCenterForLauncher = false
            )
            true
        }
    }

    /** 悬浮球动作的统一执行体：原生方向手势与 FV 自定义手势都走这里。 */
    private fun executeFloatBallAction(
        settings: AppSettings,
        action: GestureAction,
        rawX: Float,
        rawY: Float,
        fromLineStrip: Boolean,
        touchDownRawX: Float?,
        touchDownRawY: Float?,
        anchorAtBallCenterForLauncher: Boolean,
        triggerHapticked: Boolean = false
    ) {
        if (action is GestureAction.None) return
        if (action is GestureAction.ClickPassthrough) {
            if (passthroughRestorePending) return
            // 只拦"我们自己注入的回声"，不拦用户的新点击（旧实现是 1500ms 全拦，接管区里必失效）。
            EdgeDiag.log(
                "passthrough",
                "悬浮球放行 at=($rawX,$rawY) pending=${ModuleForwardedTouchGate.isInjectionPending()} " + // i18n-ignore: EdgeDiag 诊断日志
                    "echo=${ModuleForwardedTouchGate.isInjectedEcho(rawX, rawY)}"
            )
            OverlayPassthrough.run(
                hideTriggers = ::hideFloatBallOverlaysForPassthrough,
                showTriggers = ::restoreFloatBallOverlaysAfterPassthrough,
                rawX = rawX,
                rawY = rawY,
                onComplete = {},
                framesBeforeInject = FLOAT_BALL_PASSTHROUGH_FRAMES_BEFORE_INJECT,
                restoreDelayMs = FLOAT_BALL_PASSTHROUGH_RESTORE_DELAY_MS
            )
            return
        }
        val hostContext = overlayHostContext()
            ?: displayView?.context?.applicationContext
            ?: return
        val deps = OverlayDependencyAccess.overlayDependencies(hostContext) ?: return
        val panelSide = if (fromLineStrip && FloatBallLayout.usesEdgeLines(settings)) {
            FloatBallLayout.panelSideForLineStrip(settings)
        } else {
            FloatBallLayout.panelSideFor(settings)
        }
        val actionExecutor = ActionExecutor(
            context = hostContext,
            appRepository = deps.appRepository,
            onShellCommandsPersist = { commands ->
                overlayScope.launch {
                    deps.settingsRepository.setShellCommands(commands)
                }
            }
        )
        if (anchorAtBallCenterForLauncher && isOverlayLauncherAction(action)) {
            val (anchorX, anchorY) = if (fromLineStrip) {
                rawX to rawY
            } else {
                ballCenterForRingLauncher(settings) ?: (rawX to rawY)
            }
            showFloatBallLauncherOverlay(
                settings = settings,
                action = action,
                anchorX = anchorX,
                anchorY = anchorY,
                externalTracking = true,
                fromLineStrip = fromLineStrip,
                actionExecutor = actionExecutor,
                hostContext = hostContext,
                panelSide = panelSide,
                // 长按成立时手指没动过（检测器一有 MOVE 就撤掉长按计时器），所以这里拿
                // 抬手坐标 / 按下坐标都等于"圆环弹出那一刻手指的位置"。
                touchRawX = touchDownRawX ?: rawX,
                touchRawY = touchDownRawY ?: rawY,
                triggerHapticked = triggerHapticked,
            )
            return
        }
        actionExecutor.execute(
            action = action,
            settings = settings,
            anchorRawX = rawX,
            anchorRawY = rawY,
            panelSide = panelSide,
            gestureTouchDownRawX = touchDownRawX,
            gestureTouchDownRawY = touchDownRawY,
            triggerHapticked = triggerHapticked
        )
    }

    private fun hideFloatBallOverlaysForPassthrough() {
        if (passthroughRestorePending) return
        passthroughRestorePending = true
        cancelPendingChromeRaise()
        cancelCursorPickPreview()
        hideGestureHintWindow()
        setBallTouchHostPassthrough(true)
        setLineTouchHostPassthrough(true)
        setFloatBallPassthroughWindowsVisible(false)
    }

    private fun restoreFloatBallOverlaysAfterPassthrough() {
        if (!passthroughRestorePending) return
        passthroughRestorePending = false
        setBallTouchHostPassthrough(false)
        setLineTouchHostPassthrough(false)
        setFloatBallPassthroughWindowsVisible(true)
        settingsState?.value?.let { updateChromeVisibility(it) }
    }

    private fun setFloatBallPassthroughWindowsVisible(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        displayView?.visibility = visibility
        touchHost?.visibility = visibility
        lineTouchHost?.visibility = visibility
        if (!visible) {
            gestureHintWindow.hide()
        }
    }

    private fun setCursorLayersVisible(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        cursorPreviewView?.visibility = visibility
        if (visible) {
            syncCursorChromeAppearance()
        } else {
            syncCursorPreviewAppearance()
        }
    }

    private fun syncCursorChromeAppearance() {
        syncCursorPreviewAppearance()
    }

    internal fun syncCursorPreviewAppearance() {
        val view = cursorPreviewView ?: return
        val settings = settingsState?.value
        val layersVisible = cursorVisibleState?.value == true
        val crossVisible = layersVisible || cursorPreviewActive
        val crossAlpha = if (cursorPreviewActive && !isDragging) {
            passivePickPreviewAlpha
        } else {
            1f
        }
        // 三态样式与指针、区域取词共用同一份设置；球这条路径原本一个颜色都不设。
        settings?.let { view.applyHintChrome(it) }
        view.setChromeState(
            visible = layersVisible,
            paused = cursorPausedState?.value == true,
            selectionStart = selectionStartState?.value,
            selectionPreviewBounds = selectionPreviewBoundsState?.value,
            pickAnchor = currentPickAnchor() ?: Offset.Zero,
            regionalDragActive = regionalPickActive,
            crossVisible = crossVisible,
            crossAlpha = crossAlpha,
            crossPaused = cursorPausedState?.value == true,
            crossArmDp = settings?.floatBallPickCrossArmDp?.coerceIn(4f, 16f) ?: 7.5f,
            hintMode = resolveCursorHintMode()
        )
    }

    /** 悬停提示：区域截图→截图图标；输入框→粘贴；其余→取词 A。 */
    private fun resolveCursorHintMode(): FloatBallCursorPreviewView.HintMode {
        if (cursorVisibleState?.value != true || cursorPausedState?.value != true) {
            return FloatBallCursorPreviewView.HintMode.HIDDEN
        }
        if (regionalPickActive) {
            return FloatBallCursorPreviewView.HintMode.SCREENSHOT
        }
        val settings = settingsState?.value
        if (settings?.floatBallDragPasteEnabled == true && !dragPastePickUpgraded) {
            val anchor = currentPickAnchor()
            if (anchor != null && FloatBallPreviewBoundsCache.hitTestEditableAt(anchor.x, anchor.y) != null) {
                return FloatBallCursorPreviewView.HintMode.PASTE
            }
        }
        return FloatBallCursorPreviewView.HintMode.TEXT
    }

    fun currentPickAnchor(): Offset? {
        if (cursorPreviewActive && !isDragging) {
            return passivePickPreviewAnchor
        }
        if (isDragging) return currentDragPickAnchor
        return cursorAnchorState?.value
    }

    internal fun restorePassiveOverlayLayout(
        settings: AppSettings,
        @Suppress("UNUSED_PARAMETER") fixZOrder: Boolean = true,
        deferLineRestore: Boolean = false,
        skipBallLayout: Boolean = false
    ) {
        setBallTouchable(true)
        if (!skipBallLayout) {
            applyBallLayout(settings)
        }
        if (deferLineRestore) {
            updateChromeVisibility(settings)
            schedulePassiveLineRestore()
        } else {
            applyLineLayout(settings)
            updateChromeVisibility(settings)
        }
    }

    internal fun cancelPassiveLineRestore() {
        passiveLineRestoreRunnable?.let { mainHandler.removeCallbacks(it) }
        passiveLineRestoreRunnable = null
    }

    /** Show line strip one frame after ball Compose/GIF restore — spreads release CPU spike. */
    private fun schedulePassiveLineRestore() {
        cancelPassiveLineRestore()
        val host = displayView ?: return
        val runnable = Runnable {
            passiveLineRestoreRunnable = null
            if (captureSuppressed) return@Runnable
            val settings = settingsState?.value ?: return@Runnable
            applyLineLayout(settings)
            updateChromeVisibility(settings)
        }
        passiveLineRestoreRunnable = runnable
        host.postOnAnimation(runnable)
    }

    fun restoreAfterDragEnd(settings: AppSettings) {
        dragCenterLogCount = 0
        lastDragLayoutAtMs = 0L
        clearCursorUi(restoreLayout = false)
        cancelPassiveLineRestore()
        applyBallLayout(settings)
        setDragging(false)
        FloatBallPickResultPanel.releaseWarmUpShell()
        setBallTouchHostPassthrough(false)
        restorePassiveOverlayLayout(
            settings = settings,
            fixZOrder = false,
            deferLineRestore = false,
            skipBallLayout = true
        )
        releaseAllTouchCaptures()
        syncTouchCaptureLayouts()
        flushDeferredChromeRaiseIfNeeded()
    }

    internal fun areChromeWindowsAttached(): Boolean {
        val display = displayView ?: return false
        val touch = touchHost ?: return false
        if (!display.isAttachedToWindow || !touch.isAttachedToWindow) return false
        val line = lineTouchHost
        return line == null || line.isAttachedToWindow
    }

    private fun bringOverlayToFront(
        view: View,
        params: WindowManager.LayoutParams,
        forceReAdd: Boolean = false
    ) {
        val wm = windowManager ?: return
        if (!view.isAttachedToWindow) {
            if (!forceReAdd) return
            detachWindow(view)
            if (attachWindow(view, params, wm)) {
                view.requestLayout()
                view.invalidate()
            } else {
                Log.w(TAG, "bringOverlayToFront re-add failed")
            }
            com.slideindex.app.perf.OverlayDrawProbe.attach(view, "ball-front")
            return
        }
        if (forceReAdd) {
            val startedAt = android.os.SystemClock.elapsedRealtime()
            runCatching {
                detachWindow(view)
                EdgeDiag.log("zorder", "窗口 remove+add: ${params.title} 开始") // i18n-ignore: EdgeDiag 诊断日志
                attachWindow(view, params, wm)
                view.requestLayout()
                view.invalidate()
            }.onFailure { Log.w(TAG, "bringOverlayToFront forceReAdd failed", it) }
            EdgeDiag.log(
                "zorder",
                "窗口 remove+add: ${params.title} 完成 cost=${android.os.SystemClock.elapsedRealtime() - startedAt}ms" // i18n-ignore: EdgeDiag 诊断日志
            )
            com.slideindex.app.perf.OverlayDrawProbe.attach(view, "ball-front")
            return
        }
        runCatching {
            wm.updateViewLayout(view, params)
            view.requestLayout()
            view.invalidate()
        }.onFailure { Log.w(TAG, "bringOverlayToFront updateViewLayout failed", it) }
    }


    internal fun applyAllLayouts(settings: AppSettings, relayoutChrome: Boolean = true) {
        applyBallLayout(settings)
        if (relayoutChrome) {
            applyLineLayout(settings)
        }
        updateChromeVisibility(settings)
        syncBallIdleAlpha(settings, animate = false)
    }

    fun applyBallLayout(settings: AppSettings) {
        sceneState?.ballCenterPx?.value = null
        syncDisplayBallLayout(settings)
    }

    private fun expandDisplayWindowToFullscreen() {
        val host = displayView ?: return
        val wm = windowManager ?: return
        val params = displayLayoutParams ?: return
        val alreadyFull = params.x == 0 &&
            params.y == 0 &&
            params.width == WindowManager.LayoutParams.MATCH_PARENT &&
            params.height == WindowManager.LayoutParams.MATCH_PARENT
        if (alreadyFull) return
        params.x = 0
        params.y = 0
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv()
        if (host.isAttachedToWindow) {
            runCatching { wm.updateViewLayout(host, params) }
                .onFailure { Log.w(TAG, "expandDisplayWindowToFullscreen failed", it) }
        }
    }

    /**
     * 非拖动空闲态把 `XG:ball-display` 收缩到悬浮球自身矩形（带 NO_LIMITS 支持贴边半藏），
     * 避免平时啥也不画却常驻占用 ~30 MB 的 1080×2340 全屏三缓冲显存。
     */
    private fun shrinkDisplayWindowToBall(left: Int, top: Int, widthPx: Int, heightPx: Int) {
        val host = displayView ?: return
        val wm = windowManager ?: return
        val params = displayLayoutParams ?: return
        val w = widthPx.coerceAtLeast(1)
        val h = heightPx.coerceAtLeast(1)
        val needsNoLimits = (params.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS) == 0
        val same = params.x == left && params.y == top && params.width == w && params.height == h && !needsNoLimits
        if (!same) {
            params.x = left
            params.y = top
            params.width = w
            params.height = h
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            if (host.isAttachedToWindow) {
                runCatching { wm.updateViewLayout(host, params) }
                    .onFailure { Log.w(TAG, "shrinkDisplayWindowToBall failed", it) }
            }
        }
    }

    internal fun syncDisplayBallLayout(
        settings: AppSettings,
        layoutOnly: Boolean = false,
        overrideCenter: Offset? = null
    ) {
        val host = displayView ?: return
        val state = sceneState ?: return
        val metrics = host.resources.displayMetrics
        val activeSide = effectiveActiveSide(settings)
        val (screenWidthPx, screenHeightPx) = FloatBallScreenMetrics.sizePx(host.context, windowManager)
        val isLandscape = isLandscapeLayout()
        val center = overrideCenter ?: state.ballCenterPx.value ?: state.dockBallCenter(
            settings,
            metrics,
            activeSide,
            screenWidthPx,
            screenHeightPx,
            isLandscape,
        )
        val (left, top) = state.ballWindowTopLeft(settings, metrics, activeSide, center, screenHeightPx)
        val ballSize = FloatBallLayout.ballSize(settings, metrics.density)
        // 「圆环接管手势」期间球一律不显示：display 层此时可能被扩成全屏，球不参与接管。
        val showBall = state.ballVisible.value && !isLauncherCaptureActive()
        val fullScreenMode = isDragging || cursorPreviewActive
        if (fullScreenMode) {
            expandDisplayWindowToFullscreen()
            if (host.visibility != View.VISIBLE) host.visibility = View.VISIBLE
            host.layoutBall(left, top, ballSize.widthPx, ballSize.heightPx)
            host.setBallVisible(showBall)
        } else if (!showBall) {
            host.setBallVisible(false)
            if (host.visibility != View.GONE) host.visibility = View.GONE
        } else {
            shrinkDisplayWindowToBall(left, top, ballSize.widthPx, ballSize.heightPx)
            if (host.visibility != View.VISIBLE) host.visibility = View.VISIBLE
            host.layoutBall(0, 0, ballSize.widthPx, ballSize.heightPx)
            host.setBallVisible(true)
        }
        if (!layoutOnly) {
            ballIconView?.bind(
                settings = settings,
                activeSide = activeSide,
                styleGeneration = state.styleVisualGeneration.intValue
            )
        }
        ballIconView?.setDragging(state.ballDragging.value)
    }

    fun applyLineLayout(settings: AppSettings) {
        if (!FloatBallLayout.shouldShowLine(settings)) {
            sceneState?.lineVisible?.value = false
            syncNativeLines(settings, visible = false)
            return
        }
        sceneState?.lineVisible?.value = !isDragging || dragOriginatedFromLine
        syncNativeLines(settings, visible = !isDragging || dragOriginatedFromLine)
    }

    /**
     * 两条边缘线（纯 View 窄窗）：颜色 = 主题强调色 × 线条不透明度，宽度 4dp，整屏高。
     * 单边模式只画"非球所在侧"那条；双线模式两边都画。
     */
    private fun syncNativeLines(settings: AppSettings, visible: Boolean) {
        val left = lineWindowLeft ?: return
        val right = lineWindowRight ?: return
        val ctx = appContext ?: return
        val metrics = ctx.resources.displayMetrics
        val density = metrics.density
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        val lineWidthPx = 4f * density
        val alpha = settings.floatBallLineOpacity.coerceIn(0f, 1f)
        val base = resolveAppAccentArgb(ctx, settings)
        val color = (base and 0x00FFFFFF) or ((alpha * 255).toInt().coerceIn(0, 255) shl 24)
        val bothLines = FloatBallLayout.isBothLines(settings)
        val activeSide = effectiveActiveSide(settings)
        val previewing = sceneState?.stripZonePreview?.value == true
        // 触发区预览带只在设置预览时出现，透明度取线条色的 28%（和原 Compose 预览一致）。
        val previewAlpha = if (previewing) (alpha * 0.28f).coerceIn(0.08f, 0.45f) else 0f
        val stripSide = FloatBallSide.opposite(activeSide)
        stripLineView?.let { line ->
            line.alignRight = stripSide == FloatBallSide.RIGHT
            line.lineWidthPx = lineWidthPx
            line.lineColor = color
            line.lineStartPx = 0f
            line.lineLengthPx = 0f
            line.previewAlpha = previewAlpha
            line.visibility = if (visible) View.VISIBLE else View.GONE
        }
        // 单线模式：线由条带窗画；线窗只在双线模式下画"球所在那一侧"。
        // 双线模式：左窗画左边那条、右窗画右边那条；球所在侧那条由"球侧窗"负责。
        // ⚠ 之前两个条件写反了：球在右侧时反而让左窗再画一次左边，
        //    结果球侧（右）那条永远不画 —— 表现就是"一侧有线、对侧没有线但能触发"。
        val showLeft = visible && bothLines && activeSide == FloatBallSide.LEFT
        val showRight = visible && bothLines && activeSide == FloatBallSide.RIGHT
        val leftStrip = FloatBallLayout.lineStripBounds(
            settings, metrics, FloatBallSide.LEFT, screenW, screenH,
        )
        val rightStrip = FloatBallLayout.lineStripBounds(
            settings, metrics, FloatBallSide.RIGHT, screenW, screenH,
        )
        left.apply(
            stripLeft = leftStrip.left,
            stripTop = leftStrip.top,
            stripWidth = leftStrip.width(),
            stripHeight = leftStrip.height(),
            lineWidthPx = lineWidthPx,
            color = color,
            previewAlpha = previewAlpha,
            visible = showLeft,
        )
        right.apply(
            stripLeft = rightStrip.left,
            stripTop = rightStrip.top,
            stripWidth = rightStrip.width(),
            stripHeight = rightStrip.height(),
            lineWidthPx = lineWidthPx,
            color = color,
            previewAlpha = previewAlpha,
            visible = showRight,
        )
    }

    internal fun updateChromeVisibility(settings: AppSettings) {
        val state = sceneState ?: return
        if (captureSuppressed) {
            state.chromeVisible.value = false
            syncTouchWindowLayout(settings)
            ballIconView?.visibility = View.GONE
            return
        }
        if (FloatBallLayout.isKeyboardTriggerDisabled(settings, isLandscapeLayout())) {
            state.chromeVisible.value = false
            state.ballVisible.value = false
            state.lineVisible.value = false
            syncTouchWindowLayout(settings)
            ballIconView?.visibility = View.GONE
            return
        }
        state.chromeVisible.value = true
        if (isDragging || passiveLineRestoreRunnable != null) {
            state.ballVisible.value = true
            state.lineVisible.value = dragOriginatedFromLine && FloatBallLayout.shouldShowLine(settings)
            if (!dragOriginatedFromLine) {
                setLineTouchHostEnabled(false)
            }
            // ⚠ 拖动中必须用拖动会话里的球心布局：`syncDisplayBallLayout` 没有 overrideCenter 时
            // 会回落到 dockBallCenter，于是任何一次周期性 relayout（拖动中约 200ms 一次）都会把
            // 球打回停靠位一帧、下一帧再跳回手指 —— 观感就是拖动时轻微抖动。
            if (isDragging) {
                applyDragBallLayout(settings)
            } else {
                syncDisplayBallLayout(settings)
            }
            return
        }
        // 「两侧都是线」空闲时只画线、不画球（球在开始拖动时才浮现）。
        // 以前这条规则由空闲层里的 FloatBallIdleBallChrome 提前 return 保证；
        // 现在球由独立小窗常显，必须在这里把球隐掉，否则会变成"一边球一边线"。
        state.ballVisible.value = !FloatBallLayout.isBothLines(settings)
        state.lineVisible.value = FloatBallLayout.shouldShowLine(settings)
        touchHost?.ballStripTouchable = true
        lineTouchHost?.stripTouchable = true
        syncTouchWindowLayout(settings)
        syncSplitIdleChrome(settings)
        syncDisplayBallLayout(settings)
    }

    internal fun effectiveActiveSide(settings: AppSettings): FloatBallSide =
        dragActiveSideOverride ?: FloatBallLayout.resolvedActiveSide(settings)

    internal fun prepareLineDrag(
        touchDownX: Float,
        touchDownY: Float,
        fingerX: Float,
        fingerY: Float
    ) =
        FloatBallDragFinish.prepareLineDrag(touchDownX, touchDownY, fingerX, fingerY)

    internal fun commitLineDragSideSwap() =
        FloatBallDragFinish.commitLineDragSideSwap()

    internal fun revertLineDragSideSwapIfNeeded() =
        FloatBallDragFinish.revertLineDragSideSwapIfNeeded()

    internal fun cancelDragWithoutPick() =
        FloatBallDragFinish.cancelDragWithoutPick()

    internal fun completeDragGesture() =
        FloatBallDragFinish.completeDragGesture()

    internal fun applyActiveSide(targetSide: FloatBallSide) =
        FloatBallDragFinish.applyActiveSide(targetSide)

    internal fun restoreDockPosition(settings: AppSettings) =
        FloatBallDragFinish.restoreDockPosition(settings)

    internal fun onFingerDrag(fingerX: Float, fingerY: Float, fromLineStrip: Boolean = false) =
        FloatBallDragFinish.onFingerDrag(fingerX, fingerY, fromLineStrip)

    internal fun finishDrag(settings: AppSettings) =
        FloatBallDragFinish.finishDrag(settings)

    internal fun handlePickOnRelease(settings: AppSettings) =
        FloatBallDragFinish.handlePickOnRelease(settings)

    internal fun tryFloatBallDragPaste(settings: AppSettings, anchor: Offset): Boolean =
        FloatBallDragFinish.tryFloatBallDragPaste(settings, anchor)

    internal fun snapBallToEdge(settings: AppSettings) =
        FloatBallDragFinish.snapBallToEdge(settings)

    internal fun showCursorPickPreview(
        @Suppress("UNUSED_PARAMETER") screenX: Float,
        @Suppress("UNUSED_PARAMETER") screenY: Float,
    ) =
        FloatBallDragFinish.showCursorPickPreview(screenX, screenY)

    internal fun prepareLineDragStateForSlop(touchDownX: Float? = null) =
        FloatBallDragFinish.prepareLineDragStateForSlop(touchDownX)

    private fun revertLineDragStateForSlop() {
        if (!slopPhaseFromLineStrip) return
        slopPhaseFromLineStrip = false
        dragOriginatedFromLine = false
        dragActiveSideOverride = null
    }

    private fun resolveDragBallCenter(
        settings: AppSettings,
        metrics: android.util.DisplayMetrics,
        touchDownX: Float,
        touchDownY: Float,
        fingerX: Float,
        fingerY: Float,
        fromEdgeGesture: Boolean,
        screenWidth: Float,
        screenWidthPx: Int,
        screenHeightPx: Int
    ): Pair<Float, Float> {
        val activeSide = if (fromEdgeGesture) {
            if (fingerX < screenWidth / 2f) FloatBallSide.LEFT else FloatBallSide.RIGHT
        } else {
            effectiveActiveSide(settings)
        }
        return when {
            dragOriginatedFromLine -> {
                touchDownX to FloatBallLayout.clampBallCenterY(touchDownY, screenHeightPx)
            }
            fromEdgeGesture -> fingerX to fingerY
            else -> FloatBallLayout.ballCenterPx(
                settings,
                metrics,
                activeSide,
                screenWidthPx,
                screenHeightPx
            )
        }
    }

    private fun armDragSessionAtFinger(
        settings: AppSettings,
        metrics: android.util.DisplayMetrics,
        touchDownX: Float,
        touchDownY: Float,
        fingerX: Float,
        fingerY: Float,
        fromEdgeGesture: Boolean
    ) {
        val density = metrics.density
        val bounds = FloatBallScreenMetrics.bounds(displayView!!.context, windowManager)
        val ballSize = FloatBallLayout.ballSize(settings, density)
        val screenWidth = bounds.width
        val screenHeight = bounds.height
        val (screenWidthPx, screenHeightPx) = FloatBallScreenMetrics.sizePx(displayView!!.context, windowManager)
        val (ballCenterX, ballCenterY) = resolveDragBallCenter(
            settings = settings,
            metrics = metrics,
            touchDownX = touchDownX,
            touchDownY = touchDownY,
            fingerX = fingerX,
            fingerY = fingerY,
            fromEdgeGesture = fromEdgeGesture,
            screenWidth = screenWidth,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx
        )
        // 按下点不在球身上（从线条/边缘拖出来）时，球应当**出现在手指处**，而不是带着
        // 「球心 − 按下点」的摇杆偏移（按线条时那个偏移能有 200px，球就会一直在手指上方）。
        // 线侧拖出时 ballCenterX 已直接设为 touchDownX，必须显式排除，避免恒误判为 pressOnBall=true。
        val pressOnBall = !dragOriginatedFromLine && !fromEdgeGesture &&
            kotlin.math.abs(touchDownX - ballCenterX) <= ballSize.widthPx / 2f &&
            kotlin.math.abs(touchDownY - ballCenterY) <= ballSize.heightPx / 2f
        val effectiveCenterX = if (pressOnBall) ballCenterX else touchDownX
        val effectiveCenterY = if (pressOnBall) ballCenterY else touchDownY
        val pickDockSide = when {
            fromEdgeGesture -> if (fingerX < screenWidth / 2f) FloatBallSide.LEFT else FloatBallSide.RIGHT
            // 按在球上：用球停靠的那一侧；按在线上/其它地方：用按下点所在侧的边，
            // 保证「球从哪算、红十字就从哪算」，不会一边手指、一边对侧。
            dragOriginatedFromLine -> if (touchDownX < screenWidth / 2f) FloatBallSide.LEFT else FloatBallSide.RIGHT
            pressOnBall -> effectiveActiveSide(settings)
            else -> if (touchDownX < screenWidth / 2f) FloatBallSide.LEFT else FloatBallSide.RIGHT
        }
        dragSession.armAtTouch(
            settings = settings,
            touchDownX = touchDownX,
            touchDownY = touchDownY,
            fingerX = fingerX,
            fingerY = fingerY,
            ballCenterX = effectiveCenterX,
            ballCenterY = effectiveCenterY,
            ballSize = ballSize,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            density = density,
            pickDockSide = pickDockSide,
            pressOnBall = pressOnBall
        )
        dragScreenBounds = bounds
    }

    private fun updateSlopPhaseBallFollow(
        fromLineStrip: Boolean,
        touchDownX: Float,
        touchDownY: Float,
        fingerX: Float,
        fingerY: Float
    ) {
        val view = displayView ?: return
        val settings = settingsState?.value ?: return
        if (isDragging && dragOriginatedFromLine != fromLineStrip) return
        if (slopPhaseBallFollowActive && slopPhaseFromLineStrip != fromLineStrip) {
            cancelSlopPhaseBallFollow()
        }
        if (!slopPhaseBallFollowActive) {
            // 对齐 FV：没有拖动死区。按下那一刻（位移为 0）什么都不做；
            // 手指一离开按下点就建立会话、球立刻跟手（不再等死区走满）。
            if (fingerX == touchDownX && fingerY == touchDownY) return
            if (fromLineStrip) {
                prepareLineDragStateForSlop(touchDownX)
            } else {
                // 对齐 FV：球拖动全程**不改窗口尺寸**。
                // 收到 ACTION_DOWN 的窗口会持续收到后续 MOVE（手指移出窗口也一样），
                // 扩窗只会多一次尺寸变更（updateViewLayout）——那 1~2 帧就是"手指动了球没动"的空档。
                setLineTouchHostEnabled(false)
            }
            slopPhaseBallFollowActive = true
            slopPhaseFromLineStrip = fromLineStrip
            cancelCursorPickPreview()
            // ⚠ 先 armed 再 setDragging：setDragging(true) 会把 display 层显示出来并布局，
            // 此时必须已经能用 dragSession 算出"球在手指处"的位置，否则会先按停靠位画一帧、
            // 再把球挪到手指 —— 看起来就是"球先跳到别处再跳回手指"。
            armDragSessionAtFinger(
                settings = settings,
                metrics = view.resources.displayMetrics,
                touchDownX = touchDownX,
                touchDownY = touchDownY,
                fingerX = fingerX,
                fingerY = fingerY,
                fromEdgeGesture = false
            )
            setDragging(true)
            ballDraggingState?.value = true
            ballIconView?.setDragging(true)
            flushDragChromeLayout(syncAnchorState = true)
        } else {
            dragSession.updateFingerPosition(fingerX, fingerY)
        }
        updatePickAndBallFromFinger(moveBallWindow = true)
        flushDragChromeLayout()
    }

    internal fun cancelSlopPhaseBallFollow() {
        slopPreviewProgress = 0f
        if (!slopPhaseBallFollowActive) return
        slopPhaseBallFollowActive = false
        revertLineDragStateForSlop()
        dragSession.reset()
        sceneState?.ballCenterPx?.value = null
        if (isDragging) {
            setDragging(false)
            settingsState?.value?.let { restorePassiveOverlayLayout(it, fixZOrder = false, deferLineRestore = true) }
        }
    }

    private fun updateCursorPickPreviewAlpha(progress: Float) {
        if (!cursorPreviewActive || isDragging) return
        passivePickPreviewAlpha = pickPreviewAlpha(progress)
        syncCursorPreviewAppearance()
    }

    internal fun cancelCursorPickPreview() {
        if (!cursorPreviewActive || isDragging) return
        cursorPreviewActive = false
        passivePickPreviewAlpha = 1f
        passivePickPreviewAnchor = null
        cursorPreviewView?.visibility = View.GONE
        syncCursorPreviewAppearance()
    }

    private fun computePassivePickAnchor(): Offset {
        val view = displayView ?: return Offset.Zero
        val settings = settingsState?.value ?: return Offset.Zero
        val metrics = view.resources.displayMetrics
        val density = metrics.density
        val bounds = FloatBallScreenMetrics.bounds(view.context, windowManager)
        val ballSize = FloatBallLayout.ballSize(settings, density)
        val (screenWidthPx, screenHeightPx) = FloatBallScreenMetrics.sizePx(view.context, windowManager)
        val activeSide = effectiveActiveSide(settings)
        val (ballCenterX, ballCenterY) = FloatBallLayout.ballCenterPx(
            settings,
            metrics,
            activeSide,
            screenWidthPx,
            screenHeightPx
        )
        return FloatBallPickAnchor.pickPointForBallCenter(
            settings = settings,
            ballCenterX = ballCenterX,
            ballCenterY = ballCenterY,
            ballHeightPx = ballSize.heightPx.toFloat(),
            screenWidth = bounds.width,
            screenHeight = bounds.height,
            density = density,
            dockSide = activeSide
        )
    }

    private fun pickPreviewAlpha(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        return PICK_PREVIEW_ALPHA_MIN + (1f - PICK_PREVIEW_ALPHA_MIN) * eased
    }

    fun showCursorAtScreenTouch(
        touchDownX: Float,
        touchDownY: Float,
        fingerX: Float,
        fingerY: Float,
        deferBallWindowMutation: Boolean = false,
        fromEdgeGesture: Boolean = false
    ) {
        val view = displayView ?: return
        val settings = settingsState?.value ?: return
        val metrics = view.resources.displayMetrics

        val t0 = android.os.SystemClock.uptimeMillis()
        val promotingFromSlop = slopPhaseBallFollowActive
        if (!promotingFromSlop) {
            armDragSessionAtFinger(
                settings = settings,
                metrics = metrics,
                touchDownX = touchDownX,
                touchDownY = touchDownY,
                fingerX = fingerX,
                fingerY = fingerY,
                fromEdgeGesture = fromEdgeGesture
            )
            setDragging(true)
        } else {
            slopPhaseBallFollowActive = false
            dragSession.updateFingerPosition(fingerX, fingerY)
        }
        val tA = android.os.SystemClock.uptimeMillis()

        if (!fromEdgeGesture && dragOriginatedFromLine && !deferBallWindowMutation) {
            setBallTouchable(false)
        }
        // 移动模式：这条拖动只用来挪球 —— 不进取词（不显示光标/放大镜/选区）。
        if (moveModeActive) {
            cancelDragChromeLayoutFrame()
            cancelCursorCommitFrame()
            pendingPickAnchor = null
            selectionStartState?.value = null
            selectionPreviewBoundsState?.value = null
            cursorVisibleState?.value = false
            cursorPausedState?.value = false
            dragScreenBounds = FloatBallScreenMetrics.bounds(view.context, windowManager)
            setCursorLayersVisible(false)
            // 跟手更新球窗口（applyDragBallLayout 用的是 dragSession 的手指坐标）
            flushDragChromeLayout()
            return
        }
        // 关闭「拖动悬浮球取词」：这条拖动不进取词链路 —— 不显示十字/预览/选区，松手也不弹面板。
        // 与移动模式的区别：球照旧跟手，滑动手势与线条换边照旧，只是不取词。
        if (!settings.floatBallDragPickEnabled) {
            cancelDragChromeLayoutFrame()
            cancelCursorCommitFrame()
            pendingPickAnchor = null
            selectionStartState?.value = null
            selectionPreviewBoundsState?.value = null
            cursorVisibleState?.value = false
            cursorPausedState?.value = false
            dragScreenBounds = FloatBallScreenMetrics.bounds(view.context, windowManager)
            setCursorLayersVisible(false)
            flushDragChromeLayout()
            if (!promotingFromSlop) {
                applyImmediateDragStartVisual(
                    deferBallWindowMutation || fromEdgeGesture,
                    showCursorLayers = false,
                )
            } else {
                settingsState?.value?.let { updateChromeVisibility(it) }
            }
            return
        }
        cancelDragChromeLayoutFrame()
        cancelCursorCommitFrame()
        pendingPickAnchor = null
        cancelBoundsLookupGeneration()
        cancelCacheRefresh()
        cancelInitialPreviewBoundsCache()
        lastCacheRefreshX = Float.NaN
        lastCacheRefreshY = Float.NaN
        dragScreenBounds = FloatBallScreenMetrics.bounds(view.context, windowManager)
        PickPrefetchCache.invalidate()
        FloatBallPreviewBoundsCache.invalidate()
        val tB = android.os.SystemClock.uptimeMillis()
        regionalPickActive = false
        selectionStartState?.value = null
        selectionPreviewBoundsState?.value = null
        cursorVisibleState?.value = true
        cursorPausedState?.value = false
        cursorPreviewActive = false
        passivePickPreviewAlpha = 1f
        updatePickAndBallFromFinger(moveBallWindow = true)
        flushDragChromeLayout(syncAnchorState = true)
        val tC = android.os.SystemClock.uptimeMillis()
        syncCursorPreviewAppearance()
        val tD = android.os.SystemClock.uptimeMillis()
        if (!promotingFromSlop) {
            applyImmediateDragStartVisual(deferBallWindowMutation || fromEdgeGesture)
        } else {
            setCursorLayersVisible(true)
            settingsState?.value?.let { updateChromeVisibility(it) }
        }
        if (cursorPreviewView?.visibility != View.VISIBLE) {
            setCursorLayersVisible(true)
        }
        val tE = android.os.SystemClock.uptimeMillis()
        lastPauseScheduleX = Float.NaN
        lastPauseScheduleY = Float.NaN
        schedulePauseTimer()
        val anchor = currentPickAnchor()
        if (anchor != null) {
            lastPauseScheduleX = anchor.x
            lastPauseScheduleY = anchor.y
        }
        scheduleInitialPreviewBoundsCache()
        val service = SlideIndexAccessibilityService.accessibilityInstance()
        if (service != null) {
            com.slideindex.app.link.LinkRadarOverlay.startSession(
                service = service,
                initialX = anchor?.x ?: Float.NaN,
                initialY = anchor?.y ?: Float.NaN,
                initialRadiusPx = 22f * metrics.density,
            )
            com.slideindex.app.link.LinkRadarOverlay.setOnTargetBannerReadyListener { holdMs ->
                if (isDragging && cursorVisibleState?.value == true && cursorPausedState?.value != true) {
                    if (holdMs <= 0) {
                        cancelPauseTimer()
                    } else {
                        schedulePauseTimer(overrideDelayMs = holdMs.toLong())
                    }
                }
            }
        }
    }

    fun setBallTouchable(touchable: Boolean) {
        touchHost?.ballStripTouchable = touchable
    }

    fun clearCursorUi(restoreLayout: Boolean = true) {
        slopPreviewProgress = 0f
        slopPhaseBallFollowActive = false
        slopPhaseFromLineStrip = false
        dragOriginatedFromLine = false
        lineDragEndedWithGesture = false
        dragActiveSideOverride = null
        selectionPreviewBoundsState?.value = null
        setBallTouchable(true)
        if (restoreLayout) {
            settingsState?.value?.let { restorePassiveOverlayLayout(it) }
        }
        cancelPauseTimer()
        cancelCacheRefresh()
        cancelInitialPreviewBoundsCache()
        cancelDragChromeLayoutFrame()
        cancelCursorCommitFrame()
        boundsLookupGeneration++
        FloatBallPreviewBoundsCache.invalidate()
        lastPauseScheduleX = Float.NaN
        lastPauseScheduleY = Float.NaN
        lastCacheRefreshX = Float.NaN
        lastCacheRefreshY = Float.NaN
        lastDragPasteHintActive = false
        lockedDragPasteEditableRect = null
        dragPastePickUpgraded = false
        cancelDragPastePickUpgradeTimer()
        dragScreenBounds = null
        currentDragPickAnchor = Offset.Zero
        regionalPickActive = false
        passivePickPreviewAlpha = 1f
        dragSession.reset()
        hideGestureHintWindow()
        cursorPreviewActive = false
        passivePickPreviewAlpha = 1f
        cursorVisibleState?.value = false
        cursorPausedState?.value = false
        selectionStartState?.value = null
        setCursorLayersVisible(false)
        com.slideindex.app.link.LinkRadarOverlay.stopSession()
    }

    internal fun hideCursor(restorePassive: Boolean = true) {
        activeSideAtDragStart = null
        if (isDragging) {
            clearCursorUi(restoreLayout = false)
            setDragging(false)
            setBallTouchHostPassthrough(false)
            releaseAllTouchCaptures()
            syncTouchCaptureLayouts()
            if (restorePassive) {
                settingsState?.value?.let {
                    restorePassiveOverlayLayout(it, fixZOrder = false, deferLineRestore = true)
                }
            }
            flushDeferredChromeRaiseIfNeeded()
            return
        }
        clearCursorUi(restoreLayout = restorePassive)
    }

    private fun onDragMoved() {
        // 移动模式：只挪球，不调度取词那一套（暂停计时、预览缓存）。
        if (moveModeActive) return
        // 关掉「拖动悬浮球取词」后同理：拖动期间不排悬停计时、不刷预览缓存。
        if (settingsState?.value?.floatBallDragPickEnabled == false) return
        val start = selectionStartState?.value
        if (start != null) {
            val anchor = currentPickAnchor()
            if (anchor != null) {
                updateRegionalPickModeOnMove(anchor, start)
            }
            syncCursorPreviewAppearance()
            return
        }
        if (cursorPausedState?.value == true) {
            cursorPausedState?.value = false
            com.slideindex.app.link.LinkRadarOverlay.setTargetSuppressed(false)
            syncCursorChromeAppearance()
        }
        schedulePauseTimerIfMoved()
        // 对齐 FV：拖动中不查无障碍节点；等手指停住（onCursorPaused）后再刷新预览缓存。
    }

    private fun updateRegionalPickModeOnMove(anchor: Offset, start: Offset) {
        val density = displayView?.resources?.displayMetrics?.density ?: 1f
        val cancelSlopDp = settingsState?.value?.floatBallRegionalCancelSlopDp ?: 16f
        val movePx = cancelSlopDp * density
        val distFromStart = hypot(anchor.x - start.x, anchor.y - start.y)

        if (regionalPickActive) {
            if (distFromStart < movePx) {
                restoreActiveDragFromPauseOrigin()
            }
            return
        }
        if (distFromStart >= movePx) {
            enterRegionalPickMode()
        }
    }

    private fun enterRegionalPickMode() {
        regionalPickActive = true
        com.slideindex.app.link.LinkRadarOverlay.setTargetSuppressed(true)
        boundsLookupGeneration++
        PickPrefetchCache.invalidate()
        lockedDragPasteEditableRect = null
        dragPastePickUpgraded = false
        cancelDragPastePickUpgradeTimer()
        selectionPreviewBoundsState?.value = null
        syncCursorChromeAppearance()
    }

    /** Screenshot mode: plus back at pause origin → red cross, resume normal drag. */
    private fun restoreActiveDragFromPauseOrigin() {
        regionalPickActive = false
        com.slideindex.app.link.LinkRadarOverlay.setTargetSuppressed(false)
        cursorPausedState?.value = false
        selectionStartState?.value = null
        unlockActivePickGestureFromPause()
        cancelPauseTimer()
        lockedDragPasteEditableRect = null
        dragPastePickUpgraded = false
        cancelDragPastePickUpgradeTimer()
        lastPauseScheduleX = Float.NaN
        lastPauseScheduleY = Float.NaN
        boundsLookupGeneration++
        PickPrefetchCache.invalidate()
        FloatBallPickResultPanel.releaseWarmUpShell()
        applyPreviewBoundsFromCache()
        syncCursorChromeAppearance()
    }

    /** Reset pause countdown when finger moves beyond the cancel slop distance. */
    private fun schedulePauseTimerIfMoved() {
        val anchor = currentPickAnchor() ?: return
        val density = displayView?.resources?.displayMetrics?.density ?: 1f
        val cancelSlopDp = settingsState?.value?.floatBallRegionalCancelSlopDp ?: 16f
        val movePx = cancelSlopDp * density
        if (!lastPauseScheduleX.isNaN() && !lastPauseScheduleY.isNaN()) {
            if (hypot(anchor.x - lastPauseScheduleX, anchor.y - lastPauseScheduleY) < movePx) {
                return
            }
        }
        lastPauseScheduleX = anchor.x
        lastPauseScheduleY = anchor.y
        schedulePauseTimer()
    }

    /** Yellow cross: finger held still long enough to lock regional pick start. */
    private fun schedulePauseTimer(overrideDelayMs: Long? = null) {
        cancelPauseTimer()
        if (overrideDelayMs == null && com.slideindex.app.link.LinkRadarOverlay.hasTarget()) {
            val radarHoldMs = com.slideindex.app.link.LinkRadarOverlay.currentRadarHoverHoldMs()
            if (radarHoldMs <= 0) {
                return
            }
            val runnable = Runnable { onCursorPaused() }
            pauseRunnable = runnable
            mainHandler.postDelayed(runnable, radarHoldMs.toLong())
            return
        }
        val runnable = Runnable { onCursorPaused() }
        pauseRunnable = runnable
        val pauseMs = overrideDelayMs ?: (settingsState?.value?.floatBallHoverPauseDelayMs ?: 400).toLong()
        mainHandler.postDelayed(runnable, pauseMs)
    }

    /** FV G4: async full-tree scan into preview bounds cache. */
    private fun startPreviewBoundsCache() {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return
        val includeEditable = settingsState?.value?.floatBallDragPasteEnabled == true
        FloatBallPreviewBoundsCache.refresh(
            service = service,
            includeEditable = includeEditable,
            onReady = {
                if (!isDragging || cursorVisibleState?.value != true) return@refresh
                applyPreviewBoundsFromCache()
            }
        )
    }

    /** FV G4: first cache build waits ~300ms so fast drags skip the heavy a11y walk. */
    private fun scheduleInitialPreviewBoundsCache() {
        cancelInitialPreviewBoundsCache()
        val runnable = Runnable {
            initialCacheRunnable = null
            if (!isDragging || cursorVisibleState?.value != true) return@Runnable
            val anchor = currentPickAnchor()
            if (anchor != null) {
                lastCacheRefreshX = anchor.x
                lastCacheRefreshY = anchor.y
            }
            startPreviewBoundsCache()
        }
        initialCacheRunnable = runnable
        mainHandler.postDelayed(runnable, INITIAL_CACHE_DELAY_MS)
    }

    private fun cancelInitialPreviewBoundsCache() {
        initialCacheRunnable?.let { mainHandler.removeCallbacks(it) }
        initialCacheRunnable = null
    }

    /** FV O0: rebuild cache after finger moves, without blocking MOVE. */
    private fun schedulePreviewCacheRefresh() {
        if (cursorPausedState?.value == true) return
        if (selectionStartState?.value != null) return
        val anchor = currentPickAnchor() ?: return
        val density = displayView?.resources?.displayMetrics?.density ?: 1f
        val movePx = CACHE_REFRESH_MOVE_DP * density
        if (!lastCacheRefreshX.isNaN() && !lastCacheRefreshY.isNaN()) {
            if (hypot(anchor.x - lastCacheRefreshX, anchor.y - lastCacheRefreshY) < movePx) {
                return
            }
        }
        cancelCacheRefresh()
        val runnable = Runnable {
            cacheRefreshRunnable = null
            if (!isDragging || cursorVisibleState?.value != true) return@Runnable
            if (cursorPausedState?.value == true) return@Runnable
            val latest = currentPickAnchor() ?: return@Runnable
            lastCacheRefreshX = latest.x
            lastCacheRefreshY = latest.y
            startPreviewBoundsCache()
        }
        cacheRefreshRunnable = runnable
        mainHandler.postDelayed(runnable, CACHE_REFRESH_MS)
    }

    /** FV o1.r(x,y): instant hit-test on cached rects — coalesced to one pass per animation frame. */
    internal fun applyPreviewBoundsFromCache() {
        if (!isDragging || cursorVisibleState?.value != true) return
        if (regionalPickActive) return
        if (cursorPausedState?.value == true && selectionStartState?.value != null) return
        val anchor = currentPickAnchor() ?: return
        val pasteHintActive = settingsState?.value?.floatBallDragPasteEnabled == true &&
            !dragPastePickUpgraded &&
            FloatBallPreviewBoundsCache.hitTestEditableAt(anchor.x, anchor.y) != null
        if (pasteHintActive != lastDragPasteHintActive) {
            lastDragPasteHintActive = pasteHintActive
            syncCursorChromeAppearance()
        }
        val bounds = FloatBallPreviewBoundsCache.hitTestAt(anchor.x, anchor.y) ?: return
        val current = selectionPreviewBoundsState?.value
        val density = displayView?.resources?.displayMetrics?.density ?: 1f
        val slopPx = (2f * density).roundToInt()
        if (current == null || !previewBoundsStableEquals(current, bounds, slopPx)) {
            selectionPreviewBoundsState?.value = bounds
            syncCursorChromeAppearance()
        }
    }

    private fun lockActivePickGestureFromPause() {
        if (dragOriginatedFromLine) {
            lineTouchHost?.lockPickFromPause()
        } else {
            touchHost?.lockPickFromPause()
        }
    }

    /** 黄框/A 悬停：界面已暂停，松手应提交取词而非 cancel。 */
    private fun hasPickPauseIntentForCommit(): Boolean {
        if (cursorPausedState?.value == true) return true
        if (selectionStartState?.value != null) return true
        return false
    }

    private fun unlockActivePickGestureFromPause() {
        touchHost?.unlockPickFromPause()
        lineTouchHost?.unlockPickFromPause()
    }

    /**
     * 取词挡层是否还需要存在。
     *
     * 悬浮球的触摸窗在拖动时**只有球区那么大**（扩全屏那条只管圆环接管），
     * 所以第二根手指落在屏幕中间会命中下面的 App —— 和边缘触控条、悬浮指针是同一个问题。
     */
    override fun isPickGuardNeeded(): Boolean =
        cursorPausedState?.value == true || regionalPickActive

    /**
     * 第二根手指：取消黄框/区域选择，回到红十字；**不**重新锁黄。
     *
     * 检测器自己会在第二指按下时清掉暂停锁定并抑制抬手提交，[onSelectionCancel] 还会把暂停计时
     * 基线挪到当前锚点——不动就保持红，移动超过取消容差才重新计时。这里不能再调 [onCursorPaused]，
     * 否则会立刻重新变黄，和 FV 的手感相反。
     */
    private fun cancelBallPickSelection(): Boolean =
        if (dragOriginatedFromLine) {
            lineTouchHost?.cancelPickSelection() == true
        } else {
            touchHost?.cancelPickSelection() == true
        }

    /**
     * 输入层接管的多指豁免用：悬浮球当前是否处于"可取消的选中态"（黄框 / 区域选择）。
     *
     * 同步判断 + 回主线程取消的写法，与 `FloatingPointerHoverSelectController.canCancelPickToActive`
     * 同构：模块侧要在 **binder 线程**立刻决定这一下第二指是"只取消选中"还是"结束会话"。
     */
    fun canCancelPickSelectionForModule(): Boolean =
        cursorPausedState?.value == true || regionalPickActive

    /** 输入层接管的多指豁免：取消选中、回红十字，保留本次拖动（会话继续）。 */
    fun cancelPickSelectionForModule(): Boolean = cancelBallPickSelection()

    private fun onCursorPaused() {
        if (cursorVisibleState?.value != true) return
        if (cursorPausedState?.value == true) return
        // 如果链接雷达正在后台联网解析短链或加载预览，挂起变黄，等横幅显示出最终目标应用后再按配置的停留时长计时。
        if (com.slideindex.app.link.LinkRadarOverlay.isResolvingShortLinkNow()) {
            schedulePauseTimer(overrideDelayMs = 250L)
            return
        }
        if (com.slideindex.app.link.LinkRadarOverlay.hasTarget() &&
            com.slideindex.app.link.LinkRadarOverlay.currentRadarHoverHoldMs() <= 0
        ) {
            return
        }
        val anchor = currentPickAnchor() ?: return
        // 对齐 GestureEVO：一旦进入悬停锁定（红框变黄框），链接雷达横幅立刻退场消失，把画面与松手权让给取词。
        com.slideindex.app.link.LinkRadarOverlay.setTargetSuppressed(true)
        // 对齐 FV：手指停住后才做一次节点查询/预览缓存刷新（不在拖动热路径里查）。
        schedulePreviewCacheRefresh()
        cancelPauseTimer()
        regionalPickActive = false
        cursorAnchorState?.value = anchor
        selectionStartState?.value = anchor
        cursorPausedState?.value = true
        lockActivePickGestureFromPause()
        // 黄框一出现就挂挡层：球窗在拖动中只有球区大小，第二根手指否则会漏到下面的 App。
        PickTouchGuard.arm(
            owner = this,
            context = appContext,
            onExtraFinger = { cancelBallPickSelection() }
        )
        val settings = settingsState?.value
        val editableForPaste = if (settings?.floatBallDragPasteEnabled == true) {
            FloatBallPreviewBoundsCache.hitTestEditableAt(anchor.x, anchor.y)
        } else {
            null
        }
        if (editableForPaste != null) {
            dragPastePickUpgraded = false
            cancelDragPastePickUpgradeTimer()
            lockedDragPasteEditableRect = Rect(editableForPaste)
            // Paste mode: frame the editable rect, not the outer text container (QQ zaq).
            selectionPreviewBoundsState?.value = Rect(editableForPaste)
            scheduleDragPastePickUpgrade()
        } else {
            lockedDragPasteEditableRect = null
            dragPastePickUpgraded = false
            cancelDragPastePickUpgradeTimer()
            val bounds = FloatBallPreviewBoundsCache.hitTestAt(anchor.x, anchor.y)
            if (bounds != null) {
                selectionPreviewBoundsState?.value = bounds
                maybeStartPickPrefetch()
            } else {
                launchPreviewBoundsLookupFallback(anchor)
            }
        }
        syncCursorChromeAppearance()
    }

    /** One-shot tree lookup when cache is not ready at pause time. */
    private fun launchPreviewBoundsLookupFallback(anchor: Offset) {
        val generation = ++boundsLookupGeneration
        val x = anchor.x
        val y = anchor.y
        overlayScope.launch(Dispatchers.Default) {
            val bounds = SlideIndexAccessibilityService.findControlBoundsAt(
                rawX = x,
                rawY = y
            )
            withContext(Dispatchers.Main) {
                if (generation != boundsLookupGeneration) return@withContext
                if (!isDragging || cursorVisibleState?.value != true) return@withContext
                if (cursorPausedState?.value != true) return@withContext
                if (regionalPickActive) return@withContext
                if (bounds != null) {
                    selectionPreviewBoundsState?.value = bounds
                    maybeStartPickPrefetch()
                    syncCursorChromeAppearance()
                }
            }
        }
    }

    private fun cancelBoundsLookupGeneration() {
        boundsLookupGeneration++
    }

    private fun previewBoundsStableEquals(current: Rect, next: Rect, slopPx: Int): Boolean {
        return kotlin.math.abs(current.left - next.left) <= slopPx &&
            kotlin.math.abs(current.top - next.top) <= slopPx &&
            kotlin.math.abs(current.right - next.right) <= slopPx &&
            kotlin.math.abs(current.bottom - next.bottom) <= slopPx
    }

    private fun cancelCacheRefresh() {
        cacheRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        cacheRefreshRunnable = null
    }

    fun ensurePreviewBoundsForPick() {
        if (selectionPreviewBoundsState?.value != null) return
        val anchor = currentPickAnchor() ?: return
        val cached = FloatBallPreviewBoundsCache.hitTestAt(anchor.x, anchor.y)
        if (cached != null) {
            selectionPreviewBoundsState?.value = cached
            syncCursorChromeAppearance()
        }
    }

    private fun maybeStartPickPrefetch() {
        if (cursorPausedState?.value != true) return
        val bounds = selectionPreviewBoundsState?.value ?: return
        val host = appContext ?: return
        FloatBallPickResultPanel.warmUp(host)
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return
        PickPrefetchCache.startPreviewA11yPrefetch(
            service = service,
            rect = bounds,
            generation = boundsLookupGeneration
        )
    }

    fun rectBetween(start: Offset, end: Offset): Rect {
        val left = min(start.x, end.x).roundToInt()
        val top = min(start.y, end.y).roundToInt()
        val right = max(start.x, end.x).roundToInt()
        val bottom = max(start.y, end.y).roundToInt()
        return Rect(left, top, right, bottom)
    }

    internal fun cancelPauseTimer() {
        pauseRunnable?.let { mainHandler.removeCallbacks(it) }
        pauseRunnable = null
    }

    /** FV: second dwell on editable upgrades paste hint to a11y text pick (A). */
    private fun scheduleDragPastePickUpgrade() {
        cancelDragPastePickUpgradeTimer()
        if (settingsState?.value?.floatBallDragPasteEnabled != true) return
        val runnable = Runnable { upgradeDragPasteToPick() }
        dragPasteUpgradeRunnable = runnable
        mainHandler.postDelayed(runnable, DRAG_PASTE_PICK_UPGRADE_MS)
    }

    private fun cancelDragPastePickUpgradeTimer() {
        dragPasteUpgradeRunnable?.let { mainHandler.removeCallbacks(it) }
        dragPasteUpgradeRunnable = null
    }

    private fun upgradeDragPasteToPick() {
        dragPasteUpgradeRunnable = null
        if (!isDragging || cursorVisibleState?.value != true) return
        if (cursorPausedState?.value != true) return
        if (settingsState?.value?.floatBallDragPasteEnabled != true) return
        if (regionalPickActive) return
        val anchor = currentPickAnchor() ?: return
        if (FloatBallPreviewBoundsCache.hitTestEditableAt(anchor.x, anchor.y) == null) return
        dragPastePickUpgraded = true
        lockedDragPasteEditableRect = null
        lastDragPasteHintActive = false
        val bounds = FloatBallPreviewBoundsCache.hitTestAt(anchor.x, anchor.y)
        if (bounds != null) {
            selectionPreviewBoundsState?.value = bounds
            maybeStartPickPrefetch()
        } else {
            launchPreviewBoundsLookupFallback(anchor)
        }
        syncCursorChromeAppearance()
    }

    internal fun cancelDragChromeLayoutFrame() =
        FloatBallDragChromeLayout.cancelDragChromeLayoutFrame()

    internal fun scheduleDragChromeLayoutOnNextFrame() =
        FloatBallDragChromeLayout.scheduleDragChromeLayoutOnNextFrame()

    internal fun flushDragChromeLayout(syncAnchorState: Boolean = false) =
        FloatBallDragChromeLayout.flushDragChromeLayout(syncAnchorState)

    internal fun commitDragChromeLayoutFrame(forceAnchorState: Boolean = false) =
        FloatBallDragChromeLayout.commitDragChromeLayoutFrame(forceAnchorState)

    internal fun cancelCursorCommitFrame() =
        FloatBallDragChromeLayout.cancelCursorCommitFrame()

    internal fun scheduleCursorCommitOnNextFrame() =
        FloatBallDragChromeLayout.scheduleCursorCommitOnNextFrame()

    internal fun commitPickAnchor() =
        FloatBallDragChromeLayout.commitPickAnchor()

    internal fun applyPickAnchor(pick: Offset) =
        FloatBallDragChromeLayout.applyPickAnchor(pick)

    internal fun applyDragBallLayout(settings: AppSettings) =
        FloatBallDragChromeLayout.applyDragBallLayout(settings)


    fun updatePickAndBallFromFinger(moveBallWindow: Boolean) {
        val view = displayView ?: return
        val settings = settingsState?.value ?: return
        val metrics = view.resources.displayMetrics
        val density = metrics.density
        val bounds = dragScreenBounds ?: FloatBallScreenMetrics.bounds(view.context, windowManager)
            .also { dragScreenBounds = it }
        val ballSize = FloatBallLayout.ballSize(settings, density)
        val marginPx = (EDGE_MARGIN_DP * density).roundToInt()
        val screenWidth = bounds.width
        val screenHeight = bounds.height

        // 移动模式：这次拖动只是挪球，不计算/提交取词锚点。
        if (!moveModeActive) {
            val pick = dragSession.computePick(
                settings = settings,
                ballSize = ballSize,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                density = density,
                marginPx = marginPx
            )
            applyPickAnchor(pick)
            if (settings.floatBallDragPickEnabled) {
                com.slideindex.app.link.LinkRadarOverlay.onPointerPositionChanged(
                    x = pick.x,
                    y = pick.y,
                    radiusPx = 22f * density,
                )
            }
        }

        if (!moveBallWindow) return
        flushDragChromeLayout()
    }

    internal fun floatBallStyleSignature(settings: AppSettings?): String {
        if (settings == null) return ""
        return buildString {
            append(settings.floatBallStyleType.storageKey)
            append('|')
            append(settings.floatBallGifUri)
            append('|')
            append(settings.floatBallCustomImageUri)
            append('|')
            // 开关与宽高比会改变**窗口尺寸**（不只画面）：签名里少了它们，改开关后不会重新 layout，
            // 球窗口还是旧的方形，图片被挤在方框里。
            append(settings.floatBallCustomImageNoCrop)
            append('|')
            append(settings.floatBallCustomImageAspect)
            append('|')
            append(settings.floatBallSlideshowUris.joinToString(","))
            append('|')
            // 间隔本身不改窗口尺寸，但改完必须让 FloatBallIconView 重新 bind 以重建计时器。
            append(
                com.slideindex.app.settings.FloatBallSettings.normalizeSlideshowIntervalSeconds(
                    settings.floatBallSlideshowIntervalSeconds,
                ),
            )
        }
    }

    internal fun isLandscapeLayout(): Boolean {
        val view = displayView ?: touchHost ?: lineTouchHost ?: return false
        return view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }
}
