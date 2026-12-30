package com.slideindex.app.overlay.dock

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.DockBarAlignment
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockEdge
import com.slideindex.app.settings.DockRecentAppsStore
import com.slideindex.app.settings.DockSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal interface DockHostCallbacks {
    fun executeAction(action: GestureAction, rawX: Float, rawY: Float)
    fun launchApp(packageName: String, cloneUserId: Int)
    fun launchAppFreeform(packageName: String, cloneUserId: Int)
    fun closeApp(packageName: String)
    fun forceStopApp(packageName: String)
    fun openAppInfo(packageName: String)
    fun openDockSettings()
    fun resolveActionLabel(action: GestureAction, customLabel: String): String
    fun hasBrightnessAccess(): Boolean
    fun readBrightnessFraction(): Float
    fun writeBrightnessFraction(fraction: Float, duringGesture: Boolean, commitAutoAdj: Boolean): Boolean
    fun readAutoBrightnessEnabled(): Boolean
    fun toggleAutoBrightness(): Boolean?
    fun queryAppShortcuts(packageName: String): List<Pair<String, String>> = emptyList()
    fun launchAppShortcut(packageName: String, shortcutId: String) {}
}

/** Dock 当前在屏幕坐标系下的触摸热区，供输入层原生接管构建 gate 表。 */
data class DockTakeoverHitBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val edge: DockEdge,
)

/**
 * Dock 栏双窗口管理器（Visual 不可触摸 + Touch 透明动态命中盒）与 6 状态手势/物理驱动引擎。
 */
internal class DockOverlayManager(
    private val hostContext: Context,
    private val scope: CoroutineScope,
    private val callbacks: DockHostCallbacks,
    private val onTakeoverHitBoxChanged: () -> Unit = {},
) {
    private val windowManager: WindowManager =
        hostContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val powerManager: PowerManager? =
        hostContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (hostContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            hostContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
    private var globalHapticEnabled: Boolean = true

    private val renderState = DockRenderState()
    private val toolbarWindow = DockToolbarWindow(
        hostContext = hostContext,
        brightnessBridge = object : DockBrightnessBridge {
            override fun hasAccess(): Boolean = callbacks.hasBrightnessAccess()
            override fun readFraction(): Float = callbacks.readBrightnessFraction()
            override fun writeFraction(fraction: Float, duringGesture: Boolean, commitAutoAdj: Boolean): Boolean =
                callbacks.writeBrightnessFraction(fraction, duringGesture, commitAutoAdj)
            override fun readAutoEnabled(): Boolean = callbacks.readAutoBrightnessEnabled()
            override fun toggleAuto(): Boolean? = callbacks.toggleAutoBrightness()
        },
        onExecuteAction = { action -> callbacks.executeAction(action, 0f, 0f) },
    )
    private val itemAnimStates = LinkedHashMap<String, DockItemAnimState>()
    private var longPressJob: Job? = null
    private var folderTargetOpen: Boolean = false
    private var folderChildHoverScales = FloatArray(0)
    private var folderChildHoverVels = FloatArray(0)
    private var folderChildFocusAlphas = FloatArray(0)
    private var folderChildAlphaVels = FloatArray(0)
    private var excludedRecentPackages: Set<String> = emptySet()

    private var visualRoot: FrameLayout? = null
    private var visualComposeView: ComposeView? = null
    private var visualOwner: OverlayComposeOwner? = null
    private var visualParams: WindowManager.LayoutParams? = null

    private var touchView: DockTouchView? = null
    private var touchParams: WindowManager.LayoutParams? = null
    private var currentWindowType: Int = 0
    private var windowsAttached: Boolean = false
    private var waitingForScreenLayout = false
    private var pendingToolbarRestore = false
    private val visualLocation = IntArray(2)

    // 控制器/可见态
    private var overlayActive: Boolean = false
    private var collapsed: Boolean = false
    private var lastHitBoxCollapsedState: Boolean = false
    @Volatile
    private var currentTakeoverHitBox: DockTakeoverHitBox? = null

    @Volatile
    private var touchViewVisible: Boolean = false
    private var hideTimerJob: Job? = null
    private var recentTargets: List<AppTarget> = emptyList()
    private var foregroundTarget: AppTarget? = null

    // 手势状态机（1=空闲, 2=按下待定, 3=拉起展开, 4=放大平移, 6=拉回收起）
    private var gestureState: Int = STATE_IDLE
    private var isDraggingFold: Boolean = false
    private var startedCollapsed: Boolean = false
    private var startedInFolder: Boolean = false
    private var appMenuActionBounds: Map<DockAppMenuAction, androidx.compose.ui.geometry.Rect> = emptyMap()
    private var appMenuShortcutBounds: Map<String, androidx.compose.ui.geometry.Rect> = emptyMap()
    private var appMenuShortcutsJob: Job? = null
    private var appMenuEverHovered: Boolean = false
    private var appMenuOriginInFolder: Boolean = false
    private var appMenuOriginBarIndex: Int = -1
    private var appMenuOriginFolderChildIndex: Int = -1
    private var dwellAnchorX: Float = 0f
    private var dwellAnchorY: Float = 0f
    private var downRawX: Float = 0f
    private var downRawY: Float = 0f
    private var foldStartProgress: Float = 1f
    private var foldStartAxisPx: Float = 0f
    private var hapticArmed: Boolean = true
    private var maxNormalDepthPx: Float = 0f
    private var velocityTracker: VelocityTracker? = null

    // 放大镜与指针状态
    private var pointerActive: Boolean = false
    private var pointerAway: Boolean = false
    private var pointerAlongStagePx: Float = 0f
    private var hoveredBarIndex: Int = -1
    private var hoveredFolderChildIndex: Int = -1
    private var panPx: Float = 0f

    // 点击 320ms 抬升动画
    private var clickLiftStartMs: Long = 0L

    // 帧循环
    private var animatorRunning: Boolean = false
    private var lastFrameNanos: Long = -1L
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!animatorRunning) return
            if (waitingForScreenLayout) {
                // 本帧只显示小横条，下一帧再推进展开弹簧。
                if (isVisualWindowReady()) {
                    waitingForScreenLayout = false
                    visualRoot?.alpha = 1f
                    touchView?.visibility = View.VISIBLE
                    touchViewVisible = touchView != null
                    pendingToolbarRestore = !collapsed
                    updateTouchWindowHitBox()
                }
                lastFrameNanos = -1L
                Choreographer.getInstance().postFrameCallback(this)
                return
            }
            val dt = if (lastFrameNanos < 0L) {
                0.008333334f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.050f)
            }
            lastFrameNanos = frameTimeNanos
            val keepRunning = stepFrame(dt)
            if (keepRunning && windowsAttached) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                animatorRunning = false
                lastFrameNanos = -1L
            }
        }
    }

    val isAttached: Boolean
        get() = windowsAttached

    val isCollapsed: Boolean
        get() = collapsed

    fun updateData(
        config: DockConfig,
        recentTargets: List<AppTarget>,
        fgTarget: AppTarget?,
        excludedRecentPkgs: Set<String> = excludedRecentPackages,
    ) {
        val edgeChanged = renderState.config.edge != config.edge
        renderState.config = config
        this.recentTargets = recentTargets
        foregroundTarget = fgTarget
        excludedRecentPackages = excludedRecentPkgs
        refreshPalette()
        rebuildDisplayAndGeometry(resetFolderIfInvalid = true)
        if (windowsAttached) {
            if (edgeChanged || waitingForScreenLayout) {
                updateVisualWindowLayout()
            }
            updateTouchWindowHitBox()
            syncToolbarWindow()
            ensureAnimatorRunning()
        }
    }

    /** 应用级「震动」总开关；与 Dock 自己的震动开关同时为真才会震。 */
    fun setGlobalHapticEnabled(enabled: Boolean) {
        if (globalHapticEnabled == enabled) return
        globalHapticEnabled = enabled
        syncToolbarWindow()
    }

    fun onConfigurationChanged() {
        refreshPalette()
        rebuildDisplayAndGeometry(resetFolderIfInvalid = false)
        if (windowsAttached) {
            updateVisualWindowLayout()
            updateTouchWindowHitBox()
            ensureAnimatorRunning()
        }
    }

    /**
     * 应用内语言切换后重建全部 Dock Compose 窗口。
     *
     * Dock 主窗与工具栏只在挂载时取一次 themedContext；旧 ComposeView 会继续持有切换前的
     * Configuration，导致长按菜单等资源仍显示旧语言。这里摘掉整组窗口，激活态下再用新
     * context 重挂，保留折叠/展开态。
     */
    fun recreateForLocaleChange() {
        if (!windowsAttached) return
        val wasActive = overlayActive
        hide(removeWindow = true, animated = false)
        renderState.appMenuState = null
        appMenuActionBounds = emptyMap()
        appMenuEverHovered = false
        if (wasActive) show(animated = false)
    }

    fun show(animated: Boolean = true) {
        hideTimerJob?.cancel()
        hideTimerJob = null
        overlayActive = true
        refreshPalette()
        rebuildDisplayAndGeometry(resetFolderIfInvalid = false)

        if (!windowsAttached) {
            attachWindows()
            if (animated) {
                renderState.presence = 0f
                renderState.presenceVel = 0f
                renderState.foldProgress = if (collapsed) 0f else 0.15f
                renderState.foldVel = 0f
            } else {
                renderState.presence = 1f
                renderState.presenceVel = 0f
                renderState.foldProgress = if (collapsed) 0f else 1f
                renderState.foldVel = 0f
            }
        } else {
            visualRoot?.visibility = View.VISIBLE
            if (!waitingForScreenLayout) {
                touchView?.visibility = View.VISIBLE
                touchViewVisible = touchView != null
            }
        }
        updateVisualWindowLayout()
        updateTouchWindowHitBox()
        syncToolbarWindow()
        ensureAnimatorRunning()
    }

    fun currentTakeoverHitBox(): DockTakeoverHitBox? =
        if (overlayActive && windowsAttached) currentTakeoverHitBox else null

    fun canAcceptForwardedTouchAt(x: Float, y: Float): Boolean {
        val box = currentTakeoverHitBox() ?: return false
        if (!touchViewVisible) return false
        return x >= box.left && x <= box.right && y >= box.top && y <= box.bottom
    }

    fun handleForwardedTouch(event: MotionEvent): Boolean {
        val tView = touchView ?: return false
        if (!overlayActive || !windowsAttached || tView.visibility != View.VISIBLE) return false
        return tView.onTouchEvent(event)
    }

    fun cancelForwardedTouch() {
        val tView = touchView ?: return
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        try {
            tView.onTouchEvent(cancel)
        } finally {
            cancel.recycle()
        }
    }

    private fun publishTakeoverHitBox(box: DockTakeoverHitBox?) {
        if (currentTakeoverHitBox != box) {
            currentTakeoverHitBox = box
            onTakeoverHitBoxChanged()
        }
    }

    fun hide(removeWindow: Boolean, animated: Boolean) {
        overlayActive = false
        pendingToolbarRestore = false
        if (waitingForScreenLayout) {
            waitingForScreenLayout = false
            visualRoot?.visibility = View.INVISIBLE
            visualRoot?.alpha = 1f
        }
        publishTakeoverHitBox(null)
        longPressJob?.cancel()
        longPressJob = null
        dismissAppMenu()
        renderState.edgeRepositionTarget = null
        renderState.edgeRepositionAlignment = null
        updateVisualWindowLayout()
        if (removeWindow) {
            toolbarWindow.dismiss()
        } else {
            toolbarWindow.hideWindow()
        }
        closeFolder(clearSelection = true)
        clearPointerState()
        val interactive = powerManager?.isInteractive ?: true
        if (!windowsAttached) return
        if (!animated || !interactive) {
            hideTimerJob?.cancel()
            hideTimerJob = null
            if (removeWindow) {
                detachWindows()
            } else {
                visualRoot?.visibility = View.INVISIBLE
                touchView?.visibility = View.INVISIBLE
                touchViewVisible = false
            }
            return
        }
        ensureAnimatorRunning()
        hideTimerJob?.cancel()
        hideTimerJob = scope.launch {
            delay(550L)
            if (!overlayActive) {
                if (removeWindow) {
                    detachWindows()
                } else {
                    visualRoot?.visibility = View.INVISIBLE
                    touchView?.visibility = View.INVISIBLE
                    touchViewVisible = false
                }
            }
        }
    }

    fun setCollapsed(targetCollapsed: Boolean, initialVelocity: Float = 0f) {
        collapsed = targetCollapsed
        pendingToolbarRestore = false
        if (targetCollapsed) {
            dismissAppMenu()
            renderState.edgeRepositionTarget = null
            renderState.edgeRepositionAlignment = null
            updateVisualWindowLayout()
            closeFolder(clearSelection = true)
            clearPointerState()
        }
        renderState.foldVel = initialVelocity
        updateTouchWindowHitBox()
        syncToolbarWindow()
        ensureAnimatorRunning()
    }

    fun toggleCollapsed() {
        setCollapsed(!collapsed, 0f)
    }

    fun destroy() {
        longPressJob?.cancel()
        longPressJob = null
        hideTimerJob?.cancel()
        hideTimerJob = null
        toolbarWindow.dismiss()
        stopAnimator()
        detachWindows()
    }

    private fun refreshPalette() {
        val uiMode = hostContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isDark = uiMode == Configuration.UI_MODE_NIGHT_YES
        renderState.palette = DockPalette.resolve(renderState.config, isSystemDark = isDark)
    }

    private fun readRealScreenSize(): Point {
        val out = Point()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay?.getRealSize(out)
        if (out.x <= 0 || out.y <= 0) {
            val dm = hostContext.resources.displayMetrics
            out.set(dm.widthPixels, dm.heightPixels)
        }
        return out
    }

    private fun rebuildDisplayAndGeometry(resetFolderIfInvalid: Boolean) {
        val screen = readRealScreenSize()
        val prevGeometry = renderState.barGeometry
        val screenSizeChanged = prevGeometry != null &&
            (prevGeometry.screenW != screen.x || prevGeometry.screenH != screen.y)
        if (screenSizeChanged && overlayActive && windowsAttached) {
            prepareScreenLayout()
        }
        val prevEntries = renderState.displayModel.entries
        val prevFrame = renderState.layoutFrame
        val prevCentersById = HashMap<String, Float>(prevEntries.size)
        if (prevFrame != null && !screenSizeChanged) {
            prevEntries.forEachIndexed { i, entry ->
                if (i < prevFrame.itemCenterStagePx.size) {
                    val existingOffset = itemAnimStates[entry.id]?.offsetPx ?: 0f
                    prevCentersById[entry.id] = prevFrame.itemCenterStagePx[i] + existingOffset
                }
            }
        }

        val density = hostContext.resources.displayMetrics.density
        val fallbackLabel = hostContext.getString(R.string.dock_fallback_open_settings)
        val model = DockGeometry.computeDisplayModel(
            context = hostContext,
            config = renderState.config,
            recentTargets = recentTargets,
            foregroundTarget = foregroundTarget,
            excludedRecentPackages = excludedRecentPackages,
            screenW = screen.x,
            screenH = screen.y,
            density = density,
            actionLabelResolver = callbacks::resolveActionLabel,
            fallbackLabel = fallbackLabel,
        )
        renderState.displayModel = model

        val geom = DockGeometry.computeBarGeometry(
            config = renderState.config,
            displayModel = model,
            screenW = screen.x,
            screenH = screen.y,
            density = density,
        )
        renderState.barGeometry = geom

        // 按 entry.id 同步动画槽位（新项淡入，旧项保留 scale 并计算换位偏移）
        val activeIds = HashSet<String>(model.entries.size)
        val scales = FloatArray(model.entries.size)
        val appears = FloatArray(model.entries.size)
        model.entries.forEachIndexed { i, entry ->
            activeIds.add(entry.id)
            val anim = itemAnimStates.getOrPut(entry.id) {
                DockItemAnimState(scale = 1f, appear = if (prevEntries.isEmpty()) 1f else 0f)
            }
            scales[i] = anim.scale
            appears[i] = anim.appear
        }
        itemAnimStates.keys.retainAll(activeIds)

        panPx = panPx.coerceIn(0f, geom.overflowPx)
        val frame = DockGeometry.computeLayoutFrame(geom, scales, panPx)
        renderState.layoutFrame = frame

        val offsets = FloatArray(model.entries.size)
        model.entries.forEachIndexed { i, entry ->
            val anim = itemAnimStates[entry.id] ?: return@forEachIndexed
            if (screenSizeChanged) {
                // 转屏后旧坐标已失效，图标直接跟随新栏体布局。
                anim.offsetPx = 0f
                anim.offsetVel = 0f
                return@forEachIndexed
            }
            val oldCenter = prevCentersById[entry.id]
            if (oldCenter != null && i < frame.itemCenterStagePx.size) {
                val delta = oldCenter - frame.itemCenterStagePx[i]
                if (abs(delta) > 0.5f) {
                    anim.offsetPx = delta
                }
            }
            offsets[i] = anim.offsetPx
        }
        renderState.itemScales = scales
        renderState.itemOffsetsPx = offsets
        renderState.itemAppears = appears

        // 保留或重置已打开文件夹
        val openFolderId = renderState.openFolderEntry?.id
        if (openFolderId != null) {
            val newIdx = model.entries.indexOfFirst { it.id == openFolderId && it is DockEntry.Folder }
            if (newIdx >= 0) {
                val folder = model.entries[newIdx] as DockEntry.Folder
                renderState.openFolderIndex = newIdx
                renderState.openFolderEntry = folder
                val anchorAlong = frame.itemCenterStagePx.getOrElse(newIdx) { geom.capsuleCenterAlongPx }
                renderState.openFolderGeometry = DockGeometry.computeFolderGeometry(geom, anchorAlong, folder.children.size)
            } else if (resetFolderIfInvalid) {
                closeFolder(clearSelection = true)
            }
        }
        renderState.frameTick++
    }

    private fun prepareScreenLayout() {
        waitingForScreenLayout = true
        visualRoot?.alpha = 0f
        touchView?.visibility = View.INVISIBLE
        touchViewVisible = false
        publishTakeoverHitBox(null)
        longPressJob?.cancel()
        longPressJob = null
        velocityTracker?.recycle()
        velocityTracker = null
        gestureState = STATE_IDLE
        isDraggingFold = false
        clearPointerState()
        dismissAppMenu()
        renderState.edgeRepositionTarget = null
        renderState.edgeRepositionAlignment = null
        closeFolder(clearSelection = true)
        renderState.folderOpenProgress = 0f
        renderState.folderOpenVel = 0f
        renderState.presence = 1f
        renderState.presenceVel = 0f
        renderState.foldProgress = 0f
        renderState.foldVel = 0f
        toolbarWindow.hideWindow()
    }

    private fun isVisualWindowReady(): Boolean {
        val root = visualRoot ?: return false
        val stage = renderState.barGeometry?.stageRect ?: return false
        if (!root.isAttachedToWindow || root.isLayoutRequested ||
            root.width != stage.width() || root.height != stage.height()
        ) return false
        root.getLocationOnScreen(visualLocation)
        return visualLocation[0] == stage.left && visualLocation[1] == stage.top
    }

    private fun attachWindows() {
        if (windowsAttached) return
        val windowType = OverlayWindowTypes.overlayWindowType(hostContext)
        currentWindowType = windowType

        val geom = renderState.barGeometry ?: return
        val themedCtx = OverlayCompose.themedContext(hostContext)

        // 1. Visual 窗口（不可触摸）
        val owner = OverlayComposeOwner()
        val composeView = OverlayCompose.createComposeView(themedCtx, owner).apply {
            setContent {
                DockPhysicalLayout {
                    DockOverlayContent(
                        state = renderState,
                        onDismissAppMenu = { dismissAppMenu() },
                        onAppMenuExitComplete = {
                            if (!renderState.appMenuVisible) {
                                renderState.appMenuState = null
                            }
                        },
                        onAppMenuAction = { menu, action -> handleAppMenuAction(menu, action) },
                        onAppMenuBoundsChanged = { appMenuActionBounds = it },
                        onAppMenuShortcutBoundsChanged = { appMenuShortcutBounds = it },
                        onAppMenuShortcutClick = { menu, shortcutId -> handleAppMenuShortcut(menu, shortcutId) },
                    )
                }
            }
        }
        val root = FrameLayout(themedCtx).apply {
            OverlayCompose.bindOwners(this, owner)
            clipChildren = false
            clipToPadding = false
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        val vParams = createBaseWindowParams(
            windowType = windowType,
            touchable = false,
            title = "XGestureDock:Visual",
        ).apply {
            applyVisualWindowBounds(this, geom)
        }

        // 2. Touch 窗口（透明动态命中盒）
        val tView = DockTouchView(hostContext)
        val tParams = createBaseWindowParams(
            windowType = windowType,
            touchable = true,
            title = "XGestureDock:Touch",
        ).apply {
            width = 48
            height = 48
        }

        runCatching {
            OverlayWindowTypes.sanitizeOplusAntiFraudOverlay(vParams, hostContext)
            windowManager.addView(root, vParams)
            windowManager.addView(tView, tParams)
            visualOwner = owner
            visualComposeView = composeView
            visualRoot = root
            visualParams = vParams
            touchView = tView
            touchViewVisible = tView.visibility == View.VISIBLE
            touchParams = tParams
            windowsAttached = true
            updateTouchWindowHitBox()
        }.onFailure {
            runCatching { windowManager.removeViewImmediate(root) }
            runCatching { windowManager.removeViewImmediate(tView) }
            OverlayCompose.teardownOverlayCompose(composeView, owner)
            windowsAttached = false
        }
    }

    private fun detachWindows() {
        stopAnimator()
        waitingForScreenLayout = false
        val root = visualRoot
        val composeView = visualComposeView
        val owner = visualOwner
        val tView = touchView
        visualRoot = null
        visualComposeView = null
        visualOwner = null
        visualParams = null
        touchView = null
        touchViewVisible = false
        touchParams = null
        windowsAttached = false

        if (tView != null) {
            runCatching { windowManager.removeViewImmediate(tView) }
        }
        if (root != null) {
            runCatching { windowManager.removeViewImmediate(root) }
        }
        OverlayCompose.teardownOverlayCompose(composeView, owner)
    }

    private fun createBaseWindowParams(
        windowType: Int,
        touchable: Boolean,
        title: String,
    ): WindowManager.LayoutParams {
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            if (!touchable) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0

        return WindowManager.LayoutParams(
            100,
            100,
            windowType,
            baseFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = DockWindowGravity.TOP_LEFT
            windowAnimations = 0
            setTitle(title)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
    }

    private fun syncToolbarWindow() {
        val geom = renderState.barGeometry
        val cfg = renderState.config
        val show = overlayActive && windowsAttached && !waitingForScreenLayout && !pendingToolbarRestore &&
            !collapsed && cfg.showToolbar &&
            geom != null &&
            !pointerActive && gestureState != STATE_MAGNIFY_PAN && gestureState != STATE_FOLD_CLOSE_DRAG &&
            renderState.appMenuState == null && !folderTargetOpen && renderState.edgeRepositionTarget == null
        val windowType = if (currentWindowType != 0) currentWindowType else OverlayWindowTypes.overlayWindowType(hostContext)
        if (!show || geom == null) {
            toolbarWindow.sync(
                show = false,
                edge = cfg.edge,
                palette = renderState.palette,
                normalAnchorPx = 0,
                alongAnchorPx = 0,
                dockSpanPx = 0,
                screenWidthPx = geom?.screenW ?: 0,
                windowType = windowType,
                hapticEnabled = isHapticFeedbackEnabled(),
            )
            return
        }
        val frame = renderState.layoutFrame
        val screenLongPx = if (cfg.edge.isVertical) geom.screenH else geom.screenW
        val dockSpanPx = (frame?.barContentLenPx ?: geom.barContentLenPx)
            .roundToInt()
            .coerceIn((220f * geom.density).roundToInt(), max((220f * geom.density).roundToInt(), screenLongPx - (16f * geom.density).roundToInt()))
        val alongOrigin = if (cfg.edge.isVertical) geom.stageRect.top else geom.stageRect.left
        val dockAlongPx = ((frame?.barStartAlongStagePx ?: (geom.capsuleCenterAlongPx - dockSpanPx * 0.5f)) + alongOrigin)
            .roundToInt()
            .coerceIn((8f * geom.density).roundToInt(), max((8f * geom.density).roundToInt(), screenLongPx - dockSpanPx - (8f * geom.density).roundToInt()))
        val normalAnchorPx = ((DockGeometry.BAR_EDGE_MARGIN_DP + geom.barThicknessDp + 6f) * geom.density).roundToInt()
        toolbarWindow.sync(
            show = true,
            edge = cfg.edge,
            palette = renderState.palette,
            normalAnchorPx = normalAnchorPx,
            alongAnchorPx = dockAlongPx,
            dockSpanPx = dockSpanPx,
            screenWidthPx = geom.screenW,
            windowType = windowType,
            hapticEnabled = isHapticFeedbackEnabled(),
        )
    }

    private fun setVisualTouchable(touchable: Boolean) {
        val root = visualRoot ?: return
        val params = visualParams ?: return
        val newFlags = if (touchable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (params.flags != newFlags && windowsAttached) {
            params.flags = newFlags
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    private fun dismissAppMenu() {
        appMenuShortcutsJob?.cancel()
        appMenuShortcutsJob = null
        appMenuActionBounds = emptyMap()
        appMenuShortcutBounds = emptyMap()
        appMenuEverHovered = false
        appMenuOriginInFolder = false
        appMenuOriginBarIndex = -1
        appMenuOriginFolderChildIndex = -1
        if (renderState.appMenuVisible || renderState.appMenuState != null) {
            renderState.appMenuVisible = false
            setVisualTouchable(false)
            syncToolbarWindow()
        }
    }

    private fun loadAppMenuShortcutsAsync(packageName: String) {
        appMenuShortcutsJob?.cancel()
        appMenuShortcutsJob = null
        if (!renderState.config.showAppShortcutsInMenu) return
        appMenuShortcutsJob = scope.launch {
            val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { callbacks.queryAppShortcuts(packageName) }.getOrDefault(emptyList())
            }.take(6).map { (id, label) -> DockAppShortcutEntry(id = id, label = label) }
            val current = renderState.appMenuState
            if (loaded.isNotEmpty() && renderState.appMenuVisible && current != null && current.packageName == packageName) {
                renderState.appMenuState = current.copy(appShortcuts = loaded)
            }
        }
    }

    private fun handleAppMenuShortcut(menu: DockAppMenuState, shortcutId: String) {
        dismissAppMenu()
        closeFolder(clearSelection = true)
        callbacks.launchAppShortcut(menu.packageName, shortcutId)
    }

    private fun handleAppMenuAction(menu: DockAppMenuState, action: DockAppMenuAction) {
        dismissAppMenu()
        closeFolder(clearSelection = true)
        when (action) {
            DockAppMenuAction.FREE_WINDOW -> callbacks.launchAppFreeform(menu.packageName, menu.cloneUserId)
            DockAppMenuAction.CLOSE_APP -> {
                callbacks.closeApp(menu.packageName)
                if (menu.fromRecentSection) {
                    DockRecentAppsStore.removeTarget(hostContext, menu.packageName, menu.cloneUserId)
                }
            }
            DockAppMenuAction.FORCE_STOP -> {
                callbacks.forceStopApp(menu.packageName)
                if (menu.fromRecentSection) {
                    DockRecentAppsStore.removeTarget(hostContext, menu.packageName, menu.cloneUserId)
                }
            }
            DockAppMenuAction.APP_INFO -> callbacks.openAppInfo(menu.packageName)
        }
    }

    private fun scheduleLongPressOrDwell(
        rawX: Float,
        rawY: Float,
        geom: DockBarGeometry,
        allowEdgeReposition: Boolean,
    ) {
        longPressJob?.cancel()
        longPressJob = scope.launch {
            kotlinx.coroutines.delay(if (allowEdgeReposition) 450L else 420L)
            val validState = if (allowEdgeReposition) {
                gestureState == STATE_PRESS
            } else {
                gestureState == STATE_PRESS || gestureState == STATE_MAGNIFY_PAN
            }
            if (!overlayActive || !validState || startedCollapsed || pointerAway) return@launch
            val frame = renderState.layoutFrame ?: return@launch

            // 1. 文件夹内静止/长按：若配置开启则对 App 子项弹方向菜单
            val folderGeom = renderState.openFolderGeometry
            val openFolder = renderState.openFolderEntry
            if (folderTargetOpen && folderGeom != null && openFolder != null && renderState.config.appLongPressMenuEnabled) {
                val childIdx = DockGeometry.hitTestFolderChildIndex(rawX, rawY, folderGeom, 10f * geom.density)
                val child = openFolder.children.getOrNull(childIdx)
                val pkg = extractEntryPackage(child)
                if (child != null && pkg != null) {
                    performCrispHaptic(strong = true)
                    hideBubble()
                    val cx = folderGeom.cellCenterScreenX[childIdx]
                    val cy = folderGeom.cellCenterScreenY[childIdx]
                    val childAlong = DockGeometry.alongStageCoord(cx, cy, geom)
                    val childOuterDp = (DockGeometry.normalDistanceFromEdge(cx, cy, geom) + folderGeom.childIconPx * 0.6f) / geom.density + 6f
                    appMenuActionBounds = emptyMap()
                    appMenuShortcutBounds = emptyMap()
                    appMenuEverHovered = false
                    appMenuOriginInFolder = true
                    appMenuOriginFolderChildIndex = childIdx
                    appMenuOriginBarIndex = -1
                    renderState.appMenuVisible = true
                    renderState.appMenuState = DockAppMenuState(
                        packageName = pkg,
                        cloneUserId = extractEntryCloneUserId(child),
                        label = child.label,
                        anchorAlongStagePx = childAlong,
                        anchorNormalDp = childOuterDp,
                        fromRecentSection = openFolder.group == DockFolderGroup.RECENT,
                    )
                    loadAppMenuShortcutsAsync(pkg)
                    // 保留当前指针与文件夹悬停状态，方便用户不松手继续在图标间丝滑切换
                    pointerActive = true
                    hoveredFolderChildIndex = childIdx
                    renderState.hoveredFolderChildIndex = childIdx
                    dwellAnchorX = rawX
                    dwellAnchorY = rawY
                    gestureState = STATE_APP_MENU_SELECT
                    setVisualTouchable(true)
                    syncToolbarWindow()
                    ensureAnimatorRunning()
                    return@launch
                }
            }

            // 2. 栏内静止/长按
            val barIdx = DockGeometry.hitTestBarIndex(rawX, rawY, geom, frame, -1)
            val entry = renderState.displayModel.entries.getOrNull(barIdx) ?: return@launch
            val pkg = extractEntryPackage(entry)
            if (pkg != null && renderState.config.appLongPressMenuEnabled) {
                performCrispHaptic(strong = true)
                hideBubble()
                val anchorAlong = frame.itemCenterStagePx.getOrElse(barIdx) { geom.capsuleCenterAlongPx }
                val normalDp = DockGeometry.BAR_EDGE_MARGIN_DP + geom.barThicknessDp + 10f
                appMenuActionBounds = emptyMap()
                appMenuShortcutBounds = emptyMap()
                appMenuEverHovered = false
                appMenuOriginInFolder = false
                appMenuOriginBarIndex = barIdx
                appMenuOriginFolderChildIndex = -1
                renderState.appMenuVisible = true
                renderState.appMenuState = DockAppMenuState(
                    packageName = pkg,
                    cloneUserId = extractEntryCloneUserId(entry),
                    label = entry.label,
                    anchorAlongStagePx = anchorAlong,
                    anchorNormalDp = normalDp,
                    fromRecentSection = entry is DockEntry.RecentApp,
                )
                loadAppMenuShortcutsAsync(pkg)
                // 保留当前指针与放大镜高亮状态，方便用户不松手继续沿 Dock 栏左右滑切换
                pointerActive = true
                hoveredBarIndex = barIdx
                dwellAnchorX = rawX
                dwellAnchorY = rawY
                gestureState = STATE_APP_MENU_SELECT
                setVisualTouchable(true)
                syncToolbarWindow()
                ensureAnimatorRunning()
            } else if (allowEdgeReposition && entry is DockEntry.PinnedAction && pkg == null) {
                // 长按非 App 固定功能按钮：进入拖动重设 Dock 贴边位置模式
                performCrispHaptic(strong = true)
                hideBubble()
                clearPointerState()
                closeFolder(clearSelection = true)
                gestureState = STATE_EDGE_REPOSITION
                renderState.edgeRepositionPointerStageX = rawX
                renderState.edgeRepositionPointerStageY = rawY
                renderState.edgeRepositionTarget = renderState.config.edge
                renderState.edgeRepositionAlignment = renderState.config.barAlignment
                updateVisualWindowLayout()
                syncToolbarWindow()
            }
        }
    }

    private fun hitTestAppMenuAction(rawX: Float, rawY: Float, geom: DockBarGeometry): DockAppMenuAction? {
        if (appMenuActionBounds.isEmpty()) return null
        val pt = androidx.compose.ui.geometry.Offset(
            rawX - geom.stageRect.left,
            rawY - geom.stageRect.top,
        )
        return appMenuActionBounds.entries.firstOrNull { (_, rect) -> rect.contains(pt) }?.key
    }

    private fun hitTestAppMenuShortcut(rawX: Float, rawY: Float, geom: DockBarGeometry): String? {
        if (appMenuShortcutBounds.isEmpty()) return null
        val pt = androidx.compose.ui.geometry.Offset(
            rawX - geom.stageRect.left,
            rawY - geom.stageRect.top,
        )
        return appMenuShortcutBounds.entries.firstOrNull { (_, rect) -> rect.contains(pt) }?.key
    }

    private fun extractEntryPackage(entry: DockEntry?): String? = when (entry) {
        is DockEntry.RecentApp -> entry.packageName
        is DockEntry.PinnedAction -> entry.resolvedPackageName
        else -> null
    }

    private fun extractEntryCloneUserId(entry: DockEntry?): Int = when (entry) {
        is DockEntry.RecentApp -> entry.cloneUserId
        is DockEntry.PinnedAction -> (entry.action as? GestureAction.LaunchApp)?.cloneUserId ?: 0
        else -> 0
    }

    private fun pickNearestEdge(rawX: Float, rawY: Float, geom: DockBarGeometry): DockEdge {
        val dLeft = rawX
        val dRight = geom.screenW - rawX
        val dBottom = geom.screenH - rawY
        val dTop = rawY
        return when {
            dTop <= dBottom && dTop <= dLeft && dTop <= dRight -> DockEdge.TOP
            dBottom <= dLeft && dBottom <= dRight -> DockEdge.BOTTOM
            dLeft <= dRight -> DockEdge.LEFT
            else -> DockEdge.RIGHT
        }
    }

    private fun pickEdgeAlignment(
        rawX: Float,
        rawY: Float,
        edge: DockEdge,
        geom: DockBarGeometry,
    ): DockBarAlignment {
        val fraction = if (edge.isVertical) {
            (rawY / max(1f, geom.screenH.toFloat())).coerceIn(0f, 1f)
        } else {
            (rawX / max(1f, geom.screenW.toFloat())).coerceIn(0f, 1f)
        }
        return when {
            fraction < 1f / 3f -> DockBarAlignment.START
            fraction > 2f / 3f -> DockBarAlignment.END
            else -> DockBarAlignment.CENTER
        }
    }

    private fun updateVisualWindowLayout() {
        val root = visualRoot ?: return
        val params = visualParams ?: return
        val geom = renderState.barGeometry ?: return
        if (applyVisualWindowBounds(params, geom) && windowsAttached) {
            OverlayWindowTypes.sanitizeOplusAntiFraudOverlay(params, hostContext)
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    private fun applyVisualWindowBounds(params: WindowManager.LayoutParams, geom: DockBarGeometry): Boolean {
        val isRepositioning = renderState.edgeRepositionTarget != null
        // 底部窗口直接锚定屏幕底边，转屏时无需等待旧的顶部偏移更新。
        val anchorBottom = !isRepositioning && geom.edge == DockEdge.BOTTOM
        val targetGravity = if (anchorBottom) DockWindowGravity.BOTTOM_LEFT else DockWindowGravity.TOP_LEFT
        val targetX = if (isRepositioning) 0 else geom.stageRect.left
        val targetY = if (isRepositioning || anchorBottom) 0 else geom.stageRect.top
        val targetW = if (isRepositioning) geom.screenW else geom.stageRect.width()
        val targetH = if (isRepositioning) geom.screenH else geom.stageRect.height()
        if (params.gravity == targetGravity && params.x == targetX && params.y == targetY &&
            params.width == targetW && params.height == targetH
        ) {
            return false
        }
        params.gravity = targetGravity
        params.x = targetX
        params.y = targetY
        params.width = targetW
        params.height = targetH
        return true
    }

    /** 动态更新透明触摸命中盒与系统手势排除矩形。 */
    private fun updateTouchWindowHitBox() {
        val tView = touchView ?: return
        val params = touchParams ?: return
        val geom = renderState.barGeometry ?: return
        val frame = renderState.layoutFrame ?: return
        val config = renderState.config
        val density = geom.density

        val box = Rect()
        val useCapsuleHitBox = collapsed && renderState.foldProgress < 0.35f
        lastHitBoxCollapsedState = useCapsuleHitBox
        if (useCapsuleHitBox) {
            val m = config.capsuleEdgeMarginDp.coerceIn(
                DockConfig.MIN_CAPSULE_EDGE_MARGIN_DP,
                DockConfig.MAX_CAPSULE_EDGE_MARGIN_DP,
            )
            val m0 = max(m - 2f, 0f)
            val hitThickPx = max(18, ((max(m + config.capsuleThicknessDp + 6f, m0 + 18f) - m0) * density).roundToInt())
            val hitLongPx = max(32, ((config.capsuleLengthDp + 6f) * density).roundToInt())
            val startNormalPx = (m0 * density).roundToInt()
            val screenCenterAlong = (geom.capsuleCenterAlongPx + geom.alongOriginPx).roundToInt()

            when (geom.edge) {
                DockEdge.LEFT -> {
                    val top = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenH - hitLongPx))
                    box.set(startNormalPx, top, min(geom.screenW, startNormalPx + hitThickPx), min(geom.screenH, top + hitLongPx))
                }
                DockEdge.RIGHT -> {
                    val top = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenH - hitLongPx))
                    val right = max(0, geom.screenW - startNormalPx)
                    box.set(max(0, right - hitThickPx), top, right, min(geom.screenH, top + hitLongPx))
                }
                DockEdge.BOTTOM -> {
                    val left = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenW - hitLongPx))
                    val bottom = max(0, geom.screenH - startNormalPx)
                    box.set(left, max(0, bottom - hitThickPx), min(geom.screenW, left + hitLongPx), bottom)
                }
                DockEdge.TOP -> {
                    val left = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenW - hitLongPx))
                    val top = (geom.stageRect.top + startNormalPx).coerceIn(0, max(0, geom.screenH - hitThickPx))
                    box.set(left, top, min(geom.screenW, left + hitLongPx), min(geom.screenH, top + hitThickPx))
                }
            }
        } else {
            val hitLongPx = (frame.barContentLenPx + 12f * density).roundToInt()
                .coerceIn(32, if (geom.edge.isVertical) geom.screenH else geom.screenW)
            val hitThickPx = (geom.barThicknessPx + (DockGeometry.BAR_EDGE_MARGIN_DP + 4f) * density).roundToInt()
                .coerceIn(32, if (geom.edge.isVertical) geom.screenW else geom.screenH)
            val screenCenterAlong = (frame.contentCenterAlongStagePx + geom.alongOriginPx).roundToInt()

            when (geom.edge) {
                DockEdge.LEFT -> {
                    val top = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenH - hitLongPx))
                    box.set(0, top, hitThickPx, min(geom.screenH, top + hitLongPx))
                }
                DockEdge.RIGHT -> {
                    val top = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenH - hitLongPx))
                    box.set(max(0, geom.screenW - hitThickPx), top, geom.screenW, min(geom.screenH, top + hitLongPx))
                }
                DockEdge.BOTTOM -> {
                    val left = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenW - hitLongPx))
                    box.set(left, max(0, geom.screenH - hitThickPx), min(geom.screenW, left + hitLongPx), geom.screenH)
                }
                DockEdge.TOP -> {
                    val left = (screenCenterAlong - hitLongPx / 2).coerceIn(0, max(0, geom.screenW - hitLongPx))
                    val top = geom.stageRect.top.coerceIn(0, max(0, geom.screenH - hitThickPx))
                    box.set(left, top, min(geom.screenW, left + hitLongPx), min(geom.screenH, top + hitThickPx))
                }
            }

            // 文件夹打开时取并集（面板外扩 12dp / 10dp）
            val folderGeom = renderState.openFolderGeometry
            if (folderTargetOpen && folderGeom != null && renderState.openFolderEntry != null) {
                val padX = (12f * density).roundToInt()
                val padY = (10f * density).roundToInt()
                val fRect = Rect(
                    (folderGeom.panelRectScreenPx.left - padX).coerceAtLeast(0),
                    (folderGeom.panelRectScreenPx.top - padY).coerceAtLeast(0),
                    (folderGeom.panelRectScreenPx.right + padX).coerceAtMost(geom.screenW),
                    (folderGeom.panelRectScreenPx.bottom + padY).coerceAtMost(geom.screenH),
                )
                box.union(fRect)
            }
        }

        val wantWatchOutside = !collapsed && (config.collapseOnOutsideTouch || folderTargetOpen)
        val newFlags = if (wantWatchOutside) {
            params.flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
        }

        val w = max(24, box.width())
        val h = max(24, box.height())
        if (params.x != box.left || params.y != box.top || params.width != w || params.height != h || params.flags != newFlags) {
            params.x = box.left
            params.y = box.top
            params.width = w
            params.height = h
            params.flags = newFlags
            if (windowsAttached) {
                runCatching { windowManager.updateViewLayout(tView, params) }
            }
        }

        // 系统手势排除（仅 TYPE_ACCESSIBILITY_OVERLAY 时整触摸窗排除）
        if (currentWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
            ViewCompat.setSystemGestureExclusionRects(tView, listOf(Rect(0, 0, w, h)))
        } else {
            ViewCompat.setSystemGestureExclusionRects(tView, emptyList())
        }

        if (overlayActive && windowsAttached && tView.visibility == View.VISIBLE && w > 0 && h > 0) {
            publishTakeoverHitBox(
                DockTakeoverHitBox(
                    left = box.left,
                    top = box.top,
                    right = box.left + w,
                    bottom = box.top + h,
                    edge = geom.edge,
                ),
            )
        } else {
            publishTakeoverHitBox(null)
        }
    }

    private fun ensureAnimatorRunning() {
        if (animatorRunning || !windowsAttached) return
        animatorRunning = true
        lastFrameNanos = -1L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stopAnimator() {
        if (!animatorRunning) return
        animatorRunning = false
        lastFrameNanos = -1L
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    /** 统一 120Hz 逐帧物理推进，返回是否还需要下一帧。 */
    private fun stepFrame(dt: Float): Boolean {
        val geom = renderState.barGeometry ?: return false
        val entries = renderState.displayModel.entries
        var needsMore = false

        // 1. 显隐 r 与展开收起 s 弹簧
        val targetR = if (!overlayActive && renderState.foldProgress <= 0.14f) 0f else 1f
        val rOmega = if (targetR > 0.5f) 26.0f else 28.0f
        val rZeta = if (targetR > 0.5f) 1.0f else 0.88f
        val nextR = DockSpring.stepUnderdamped(renderState.presence, renderState.presenceVel, targetR, rOmega, rZeta, dt)
        renderState.presence = nextR.value
        renderState.presenceVel = nextR.velocity
        if (abs(nextR.value - targetR) > 0.001f || abs(nextR.velocity) > 0.005f) needsMore = true

        if (!isDraggingFold) {
            val targetS = if (overlayActive && !collapsed && (renderState.presence >= 0.55f || renderState.foldProgress >= 0.05f)) 1f else 0f
            val sOmega: Float
            val sZeta: Float
            when {
                targetS > 0.5f -> {
                    sOmega = 16.5f; sZeta = 0.84f
                }
                !overlayActive -> {
                    sOmega = 22.0f; sZeta = 1.0f
                }
                else -> {
                    sOmega = 18.5f; sZeta = 1.0f
                }
            }
            val nextS = DockSpring.stepUnderdamped(renderState.foldProgress, renderState.foldVel, targetS, sOmega, sZeta, dt)
            renderState.foldProgress = nextS.value
            renderState.foldVel = nextS.velocity
            if (pendingToolbarRestore && nextS.value >= 0.55f) {
                pendingToolbarRestore = false
                syncToolbarWindow()
            }
            if (abs(nextS.value - targetS) > 0.001f || abs(nextS.velocity) > 0.005f) {
                needsMore = true
            }
            val nowCapsuleHitBox = collapsed && renderState.foldProgress < 0.35f
            if (nowCapsuleHitBox != lastHitBoxCollapsedState) {
                updateTouchWindowHitBox()
            }
        } else {
            needsMore = true
        }

        // 2. 溢出边缘自动平移（26dp 热区、6dp/帧最大位移）
        val curFrame = renderState.layoutFrame
        if (pointerActive && !pointerAway && gestureState == STATE_MAGNIFY_PAN && geom.overflowPx > 1f && curFrame != null) {
            val hotZone = 26f * geom.density
            val maxStep = 6f * geom.density * (dt / 0.016f)
            val leftEdge = curFrame.barStartAlongStagePx + hotZone
            val rightEdge = curFrame.barStartAlongStagePx + curFrame.barContentLenPx - hotZone
            if (pointerAlongStagePx < leftEdge) {
                val ratio = ((leftEdge - pointerAlongStagePx) / hotZone).coerceIn(0f, 1f)
                panPx = (panPx - maxStep * ratio).coerceIn(0f, geom.overflowPx)
                needsMore = true
            } else if (pointerAlongStagePx > rightEdge) {
                val ratio = ((pointerAlongStagePx - rightEdge) / hotZone).coerceIn(0f, 1f)
                panPx = (panPx + maxStep * ratio).coerceIn(0f, geom.overflowPx)
                needsMore = true
            }
        }

        // 3. 图标放大镜、换位偏移与淡入弹簧
        val magActive = pointerActive && !pointerAway && !collapsed && renderState.foldProgress >= 0.72f
        val folderOpenIdx = renderState.openFolderIndex
        val hasOpenFolder = folderTargetOpen && renderState.openFolderEntry != null && folderOpenIdx >= 0
        val scalesOut = FloatArray(entries.size)
        val offsetsOut = FloatArray(entries.size)
        val appearsOut = FloatArray(entries.size)
        val prevCenters = curFrame?.itemCenterStagePx
        val radiusPx = geom.fitIconPx * 2.15f

        for (i in entries.indices) {
            val anim = itemAnimStates.getOrPut(entries[i].id) { DockItemAnimState() }
            val targetScale = when {
                magActive && hasOpenFolder -> if (i == folderOpenIdx) 1.24f else 1.0f
                magActive -> {
                    val center = prevCenters?.getOrElse(i) { geom.capsuleCenterAlongPx } ?: geom.capsuleCenterAlongPx
                    val norm = (abs(pointerAlongStagePx - center) / max(radiusPx, 1f)).coerceIn(0f, 1f)
                    val envelope = ((cos(norm * PI.toFloat()) + 1f) * 0.5f).pow(1.22f)
                    1f + 0.72f * envelope
                }
                hasOpenFolder && i == folderOpenIdx -> 1.12f
                else -> 1f
            }
            val magOmega = if (magActive) 28.0f else 19.0f
            val nextScale = DockSpring.stepCriticallyDamped(anim.scale, anim.scaleVel, targetScale, magOmega, dt)
            anim.scale = nextScale.value
            anim.scaleVel = nextScale.velocity
            scalesOut[i] = anim.scale
            if (abs(anim.scale - targetScale) > 0.0012f || abs(anim.scaleVel) > 0.01f) needsMore = true

            val nextOffset = DockSpring.stepCriticallyDamped(anim.offsetPx, anim.offsetVel, 0f, 10.8f, dt)
            anim.offsetPx = nextOffset.value
            anim.offsetVel = nextOffset.velocity
            offsetsOut[i] = anim.offsetPx
            if (abs(anim.offsetPx) > 0.3f || abs(anim.offsetVel) > 0.5f) needsMore = true

            val nextAppear = DockSpring.stepCriticallyDamped(anim.appear, anim.appearVel, 1f, 13.5f, dt)
            anim.appear = nextAppear.value
            anim.appearVel = nextAppear.velocity
            appearsOut[i] = anim.appear
            if (abs(anim.appear - 1f) > 0.002f || abs(anim.appearVel) > 0.01f) needsMore = true
        }
        renderState.itemScales = scalesOut
        renderState.itemOffsetsPx = offsetsOut
        renderState.itemAppears = appearsOut
        val newFrame = DockGeometry.computeLayoutFrame(geom, scalesOut, panPx)
        renderState.layoutFrame = newFrame

        // 4. 文件夹展开与收起弹簧 + 子项悬停聚焦平滑过渡
        val targetFolderL = if (folderTargetOpen && renderState.openFolderEntry != null && !pointerAway && !collapsed) 1f else 0f
        renderState.folderIsOpening = targetFolderL > 0.5f
        val fOmega = if (targetFolderL > 0.5f) 22.0f else 26.0f
        val fZeta = if (targetFolderL > 0.5f) 0.88f else 1.0f
        val nextL = DockSpring.stepUnderdamped(renderState.folderOpenProgress, renderState.folderOpenVel, targetFolderL, fOmega, fZeta, dt)
        renderState.folderOpenProgress = nextL.value
        renderState.folderOpenVel = nextL.velocity
        if (abs(nextL.value - targetFolderL) > 0.001f || abs(nextL.velocity) > 0.005f) {
            needsMore = true
        } else if (targetFolderL == 0f && renderState.openFolderEntry != null) {
            renderState.folderOpenProgress = 0f
            renderState.folderOpenVel = 0f
            renderState.openFolderEntry = null
            renderState.openFolderGeometry = null
            renderState.openFolderIndex = -1
            updateTouchWindowHitBox()
        }

        val folderChildrenCount = renderState.openFolderEntry?.children?.size ?: 0
        if (folderChildrenCount > 0) {
            if (folderChildHoverScales.size != folderChildrenCount) {
                folderChildHoverScales = FloatArray(folderChildrenCount) { 1f }
                folderChildHoverVels = FloatArray(folderChildrenCount)
                folderChildFocusAlphas = FloatArray(folderChildrenCount) { 1f }
                folderChildAlphaVels = FloatArray(folderChildrenCount)
            }
            val hoverIdx = hoveredFolderChildIndex
            val hasHover = hoverIdx in 0 until folderChildrenCount
            for (i in 0 until folderChildrenCount) {
                val targetHoverScale = when {
                    i == hoverIdx -> 1.16f
                    hasHover -> 0.95f
                    else -> 1f
                }
                val targetFocusAlpha = if (hasHover && i != hoverIdx) 0.64f else 1f
                val sStep = DockSpring.stepCriticallyDamped(folderChildHoverScales[i], folderChildHoverVels[i], targetHoverScale, 24.0f, dt)
                folderChildHoverScales[i] = sStep.value
                folderChildHoverVels[i] = sStep.velocity
                val aStep = DockSpring.stepCriticallyDamped(folderChildFocusAlphas[i], folderChildAlphaVels[i], targetFocusAlpha, 22.0f, dt)
                folderChildFocusAlphas[i] = aStep.value
                folderChildAlphaVels[i] = aStep.velocity
                if (abs(sStep.value - targetHoverScale) > 0.002f || abs(aStep.value - targetFocusAlpha) > 0.003f) {
                    needsMore = true
                }
            }
            renderState.folderChildHoverScales = folderChildHoverScales.copyOf()
            renderState.folderChildFocusAlphas = folderChildFocusAlphas.copyOf()
        }

        // 5. 点击 320ms 抬升包络
        if (renderState.clickLiftIndex >= 0) {
            val elapsed = SystemClock.uptimeMillis() - clickLiftStartMs
            val t = (elapsed / 320f).coerceIn(0f, 1f)
            if (t >= 1f) {
                renderState.clickLiftIndex = -1
                renderState.clickLiftProgress = 0f
            } else {
                renderState.clickLiftProgress = (1f - 0.3f * t) * sin(PI.toFloat() * t)
                needsMore = true
            }
        }

        // 6. 气泡标签弹簧
        if (stepBubble(dt, geom, newFrame)) {
            needsMore = true
        }

        renderState.frameTick++
        return needsMore
    }

    private fun stepBubble(dt: Float, geom: DockBarGeometry, frame: DockLayoutFrame): Boolean {
        val bubble = renderState.bubble
        val now = SystemClock.uptimeMillis()
        val canShow = !collapsed && renderState.foldProgress >= 0.72f
        val wantVisible = canShow && bubble.targetVisible && bubble.text.isNotBlank()
        val effectiveVisible = wantVisible || (canShow && bubble.alpha > 0.02f && now - bubble.shownAtMs < 85L && bubble.text.isNotBlank())

        val targetAlpha = if (effectiveVisible) 1f else 0f
        val aOmega = if (effectiveVisible) 26.5f else if (!canShow) 34.0f else 24.5f
        val aZeta = if (effectiveVisible) 0.84f else 1.0f
        val nextAlpha = DockSpring.stepUnderdamped(bubble.alpha, bubble.alphaVel, targetAlpha, aOmega, aZeta, dt)
        bubble.alpha = nextAlpha.value
        bubble.alphaVel = nextAlpha.velocity

        val customNormal = bubble.customTargetNormalDp
        val targetNormalDp: Float
        val targetAlong: Float
        if (customNormal != null) {
            targetNormalDp = customNormal
            targetAlong = bubble.anchorAlongStagePx
        } else {
            val targetIdx = hoveredBarIndex.takeIf { it in frame.itemCenterStagePx.indices } ?: -1
            val metrics = DockGeometry.computeBubbleMetrics(geom.fitIconDp)
            val itemScale = if (targetIdx >= 0) renderState.itemScales.getOrElse(targetIdx) { 1f } else 1f
            val iconExtentDp = geom.fitIconDp * (frame.fitScale * itemScale) + DockGeometry.SIDE_PADDING_DP
            targetNormalDp = max(metrics.barGapDp + iconExtentDp, metrics.barGapDp + geom.barThicknessDp) + DockGeometry.BAR_EDGE_MARGIN_DP
            targetAlong = if (targetIdx >= 0) frame.itemCenterStagePx[targetIdx] else bubble.anchorAlongStagePx
        }

        if (bubble.alpha <= 0.015f && !effectiveVisible && abs(bubble.alphaVel) < 0.15f) {
            bubble.alpha = 0f
            bubble.alphaVel = 0f
            bubble.bounce = 0f
            bubble.bounceVel = 0f
            return false
        }

        // 淡出阶段保持气泡在原地消失，不再往栏体或其他位置飘移
        if (effectiveVisible) {
            if (bubble.alongStagePx == 0f && targetAlong != 0f) {
                bubble.alongStagePx = targetAlong
                bubble.normalDp = targetNormalDp
            } else {
                val nextAlong = DockSpring.stepUnderdamped(bubble.alongStagePx, bubble.alongVel, targetAlong, 34.0f, 0.9f, dt)
                bubble.alongStagePx = nextAlong.value
                bubble.alongVel = nextAlong.velocity
                val nextNormal = DockSpring.stepUnderdamped(bubble.normalDp, bubble.normalVel, targetNormalDp, 34.0f, 0.9f, dt)
                bubble.normalDp = nextNormal.value
                bubble.normalVel = nextNormal.velocity
            }
        }
        val nextBounce = DockSpring.stepUnderdamped(bubble.bounce, bubble.bounceVel, 0f, 30.0f, 0.78f, dt)
        bubble.bounce = nextBounce.value
        bubble.bounceVel = nextBounce.velocity

        return effectiveVisible ||
            abs(bubble.alpha - targetAlpha) > 0.005f ||
            abs(bubble.alphaVel) > 0.02f ||
            abs(bubble.bounce) > 0.005f
    }

    private fun updateBubbleTarget(
        text: String,
        isCancel: Boolean,
        anchorAlongPx: Float,
        customNormalDp: Float? = null,
    ) {
        val bubble = renderState.bubble
        val changed = bubble.text != text || bubble.isCancel != isCancel
        bubble.text = text
        bubble.isCancel = isCancel
        bubble.anchorAlongStagePx = anchorAlongPx
        bubble.customTargetNormalDp = customNormalDp
        bubble.targetVisible = text.isNotBlank()
        if (changed && text.isNotBlank()) {
            bubble.shownAtMs = SystemClock.uptimeMillis()
            if (bubble.alpha > 0.32f) {
                bubble.bounceVel = min(bubble.bounceVel + 1.65f, 2.6f)
            } else {
                bubble.alongStagePx = anchorAlongPx
                if (customNormalDp != null) {
                    bubble.normalDp = customNormalDp
                }
            }
        }
    }

    private fun hideBubble() {
        renderState.bubble.targetVisible = false
        renderState.bubble.customTargetNormalDp = null
    }

    private fun openFolder(index: Int, folder: DockEntry.Folder) {
        val geom = renderState.barGeometry ?: return
        val frame = renderState.layoutFrame ?: return
        val anchorAlong = frame.itemCenterStagePx.getOrElse(index) { geom.capsuleCenterAlongPx }
        val childCount = folder.children.size
        folderChildHoverScales = FloatArray(childCount) { 1f }
        folderChildHoverVels = FloatArray(childCount)
        folderChildFocusAlphas = FloatArray(childCount) { 1f }
        folderChildAlphaVels = FloatArray(childCount)
        renderState.folderChildHoverScales = folderChildHoverScales.copyOf()
        renderState.folderChildFocusAlphas = folderChildFocusAlphas.copyOf()
        folderTargetOpen = true
        renderState.folderIsOpening = true
        renderState.openFolderIndex = index
        renderState.openFolderEntry = folder
        renderState.openFolderGeometry = DockGeometry.computeFolderGeometry(geom, anchorAlong, folder.children.size)
        hoveredFolderChildIndex = -1
        renderState.hoveredFolderChildIndex = -1
        hideBubble()
        updateTouchWindowHitBox()
        syncToolbarWindow()
        ensureAnimatorRunning()
    }

    private fun closeFolder(clearSelection: Boolean) {
        if (!folderTargetOpen && renderState.openFolderEntry == null) return
        folderTargetOpen = false
        if (clearSelection) {
            hoveredFolderChildIndex = -1
            renderState.hoveredFolderChildIndex = -1
        }
        updateTouchWindowHitBox()
        syncToolbarWindow()
        ensureAnimatorRunning()
    }

    private fun clearPointerState() {
        pointerActive = false
        pointerAway = false
        hoveredBarIndex = -1
        hoveredFolderChildIndex = -1
        renderState.hoveredFolderChildIndex = -1
        hideBubble()
    }

    private fun isHapticFeedbackEnabled(): Boolean =
        globalHapticEnabled && renderState.config.dockHapticEnabled

    private fun performHaptic(constant: Int) {
        if (!isHapticFeedbackEnabled()) return
        touchView?.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
    }

    private fun performCrispHaptic(strong: Boolean) {
        if (!isHapticFeedbackEnabled()) return
        val vib = vibrator
        if (vib != null && vib.hasVibrator() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val effectId = if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_TICK
            val done = runCatching {
                vib.vibrate(VibrationEffect.createPredefined(effectId))
                true
            }.getOrDefault(false)
            if (done) return
        }
        performHaptic(if (strong) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun updateHoverFromCoords(rawX: Float, rawY: Float, geom: DockBarGeometry) {
        val frame = renderState.layoutFrame ?: return
        pointerAlongStagePx = DockGeometry.alongStageCoord(rawX, rawY, geom)

        val folderGeom = renderState.openFolderGeometry
        val openFolder = renderState.openFolderEntry
        if (folderTargetOpen && folderGeom != null && openFolder != null) {
            val inFolderPanel = folderGeom.contains(rawX, rawY, 10f * geom.density)
            if (inFolderPanel) {
                pointerAway = false
                val childIdx = DockGeometry.hitTestFolderChildIndex(rawX, rawY, folderGeom, 10f * geom.density)
                if (childIdx != hoveredFolderChildIndex) {
                    hoveredFolderChildIndex = childIdx
                    renderState.hoveredFolderChildIndex = childIdx
                    if (childIdx >= 0) performHaptic(HapticFeedbackConstants.CLOCK_TICK)
                }
                val child = openFolder.children.getOrNull(childIdx)
                if (child != null && child.label.isNotBlank()) {
                    val metrics = DockGeometry.computeBubbleMetrics(geom.fitIconDp)
                    val cxScreen = folderGeom.cellCenterScreenX[childIdx]
                    val cyScreen = folderGeom.cellCenterScreenY[childIdx]
                    val childAlongStage = DockGeometry.alongStageCoord(cxScreen, cyScreen, geom)
                    val childNormalCenterPx = DockGeometry.normalDistanceFromEdge(cxScreen, cyScreen, geom)
                    val childOuterEdgeDp = (childNormalCenterPx + folderGeom.childIconPx * 0.58f) / geom.density
                    val bubbleNormalDp = childOuterEdgeDp + metrics.barGapDp
                    updateBubbleTarget(
                        text = child.label,
                        isCancel = false,
                        anchorAlongPx = childAlongStage,
                        customNormalDp = bubbleNormalDp,
                    )
                } else {
                    hideBubble()
                }
                return
            }

            // 离开文件夹面板后：如果滑回栏内其它非文件夹项，自动关闭文件夹并切回栏内高亮
            hoveredFolderChildIndex = -1
            renderState.hoveredFolderChildIndex = -1
            val barIdx = DockGeometry.hitTestBarIndex(rawX, rawY, geom, frame, hoveredBarIndex)
            if (barIdx >= 0 && barIdx != renderState.openFolderIndex) {
                closeFolder(clearSelection = true)
            } else {
                hideBubble()
                return
            }
        }

        val normalDist = DockGeometry.normalDistanceFromEdge(rawX, rawY, geom)
        val awayThreshold = geom.barThicknessPx + 76f * geom.density + DockGeometry.BAR_EDGE_MARGIN_DP * geom.density
        val isAwayNow = normalDist > awayThreshold

        val idx = if (isAwayNow) {
            hoveredBarIndex
        } else {
            DockGeometry.hitTestBarIndex(rawX, rawY, geom, frame, hoveredBarIndex)
        }
        if (idx != hoveredBarIndex && !isAwayNow) {
            hoveredBarIndex = idx
            if (idx >= 0) performHaptic(HapticFeedbackConstants.CLOCK_TICK)
        }

        if (isAwayNow != pointerAway) {
            pointerAway = isAwayNow
            if (isAwayNow) {
                performHaptic(HapticFeedbackConstants.CLOCK_TICK)
                val cancelText = hostContext.getString(R.string.dock_release_to_cancel)
                val anchor = if (hoveredBarIndex in frame.itemCenterStagePx.indices) {
                    frame.itemCenterStagePx[hoveredBarIndex]
                } else {
                    pointerAlongStagePx
                }
                updateBubbleTarget(cancelText, isCancel = true, anchorAlongPx = anchor)
            }
        }

        if (!pointerAway) {
            val entry = renderState.displayModel.entries.getOrNull(hoveredBarIndex)
            if (entry is DockEntry.Folder && gestureState == STATE_MAGNIFY_PAN) {
                // 手指在 Dock 栏上滑到文件夹时自动展开，方便继续滑入宫格直达子项
                openFolder(hoveredBarIndex, entry)
                return
            }
            if (entry != null && entry.label.isNotBlank() && entry !is DockEntry.Folder) {
                val anchor = frame.itemCenterStagePx.getOrElse(hoveredBarIndex) { pointerAlongStagePx }
                updateBubbleTarget(entry.label, isCancel = false, anchorAlongPx = anchor)
            } else {
                hideBubble()
            }
        }
    }

    private fun handleClickAt(rawX: Float, rawY: Float, candidateBarIndex: Int) {
        if (pointerAway) {
            closeFolder(clearSelection = true)
            return
        }
        val geom = renderState.barGeometry ?: return
        val frame = renderState.layoutFrame ?: return

        // 1. 文件夹子项点击
        val folderGeom = renderState.openFolderGeometry
        val openFolder = renderState.openFolderEntry
        if (folderTargetOpen && folderGeom != null && openFolder != null) {
            val childIdx = DockGeometry.hitTestFolderChildIndex(rawX, rawY, folderGeom, 10f * geom.density)
            if (childIdx in openFolder.children.indices) {
                val child = openFolder.children[childIdx]
                executeEntry(child, barIndex = -1, rawX = rawX, rawY = rawY)
                if (renderState.config.collapseOnOutsideTouch) {
                    setCollapsed(true)
                } else {
                    closeFolder(clearSelection = true)
                }
                return
            }
        }

        // 2. 栏内项命中
        val barIdx = if (candidateBarIndex in renderState.displayModel.entries.indices) {
            candidateBarIndex
        } else {
            DockGeometry.hitTestBarIndex(rawX, rawY, geom, frame, -1)
        }
        val entry = renderState.displayModel.entries.getOrNull(barIdx) ?: run {
            closeFolder(clearSelection = true)
            return
        }

        if (entry is DockEntry.Folder) {
            performHaptic(HapticFeedbackConstants.CLOCK_TICK)
            if (folderTargetOpen && renderState.openFolderEntry?.id == entry.id) {
                closeFolder(clearSelection = true)
            } else {
                openFolder(barIdx, entry)
            }
            return
        }

        closeFolder(clearSelection = true)
        executeEntry(entry, barIndex = barIdx, rawX = rawX, rawY = rawY)
    }

    private fun resolveBarEntryAnchorScreen(barIndex: Int, fallbackX: Float, fallbackY: Float): Pair<Float, Float> {
        val geom = renderState.barGeometry ?: return fallbackX to fallbackY
        val frame = renderState.layoutFrame ?: return fallbackX to fallbackY
        if (barIndex !in frame.itemCenterStagePx.indices) return fallbackX to fallbackY
        val alongStage = frame.itemCenterStagePx[barIndex]
        val normalOffset = (DockGeometry.BAR_EDGE_MARGIN_DP + geom.barThicknessDp * 0.5f) * geom.density
        return when (geom.edge) {
            DockEdge.LEFT -> (geom.stageRect.left + normalOffset) to (geom.stageRect.top + alongStage)
            DockEdge.RIGHT -> (geom.stageRect.right - normalOffset) to (geom.stageRect.top + alongStage)
            DockEdge.BOTTOM -> (geom.stageRect.left + alongStage) to (geom.stageRect.bottom - normalOffset)
            DockEdge.TOP -> (geom.stageRect.left + alongStage) to (geom.stageRect.top + normalOffset)
        }
    }

    private fun executeEntry(entry: DockEntry, barIndex: Int, rawX: Float, rawY: Float) {
        performHaptic(HapticFeedbackConstants.CONTEXT_CLICK)
        when (entry) {
            is DockEntry.PinnedAction -> {
                if (entry.action.type == GestureActionType.TOGGLE_DOCK) {
                    setCollapsed(true)
                    return
                }
                if (barIndex >= 0) {
                    renderState.clickLiftIndex = barIndex
                    clickLiftStartMs = SystemClock.uptimeMillis()
                    ensureAnimatorRunning()
                }
                if (entry.action == com.slideindex.app.gesture.GestureAction.DockAppDrawer) {
                    val (anchorX, anchorY) = resolveBarEntryAnchorScreen(barIndex, rawX, rawY)
                    DockAppDrawerOverlay.setPendingAnchor(anchorX, anchorY)
                }
                callbacks.executeAction(entry.action, rawX, rawY)
            }
            is DockEntry.RecentApp -> {
                if (barIndex >= 0) {
                    renderState.clickLiftIndex = barIndex
                    clickLiftStartMs = SystemClock.uptimeMillis()
                    ensureAnimatorRunning()
                }
                callbacks.launchApp(entry.packageName, entry.cloneUserId)
            }
            is DockEntry.FallbackSettings -> {
                callbacks.openDockSettings()
            }
            is DockEntry.Folder -> Unit
        }
    }

    @SuppressLint("ViewConstructor")
    private inner class DockTouchView(context: Context) : View(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val geom = renderState.barGeometry ?: return false
            val action = event.actionMasked
            val rawX = event.rawX
            val rawY = event.rawY

            if (action == MotionEvent.ACTION_OUTSIDE) {
                if (gestureState == STATE_IDLE) {
                    closeFolder(clearSelection = true)
                    if (!collapsed && renderState.config.collapseOnOutsideTouch) {
                        setCollapsed(true)
                    }
                }
                return true
            }

            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = rawX
                    downRawY = rawY
                    hapticArmed = true
                    maxNormalDepthPx = DockGeometry.normalDistanceFromEdge(rawX, rawY, geom)
                    startedCollapsed = collapsed || renderState.foldProgress < 0.88f

                    val folderGeom = renderState.openFolderGeometry
                    startedInFolder = !startedCollapsed && folderTargetOpen && folderGeom != null &&
                        folderGeom.contains(rawX, rawY, 8f * geom.density)

                    if (!startedInFolder && folderTargetOpen) {
                        val normalDist = DockGeometry.normalDistanceFromEdge(rawX, rawY, geom)
                        if (normalDist > geom.barThicknessPx + 14f * geom.density) {
                            closeFolder(clearSelection = true)
                            if (renderState.config.collapseOnOutsideTouch) {
                                setCollapsed(true)
                            }
                        }
                    }

                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    gestureState = STATE_PRESS
                    isDraggingFold = false

                    if (startedCollapsed) {
                        clearPointerState()
                    } else {
                        pointerActive = true
                        pointerAway = false
                        dwellAnchorX = rawX
                        dwellAnchorY = rawY
                        updateHoverFromCoords(rawX, rawY, geom)
                        scheduleLongPressOrDwell(rawX, rawY, geom, allowEdgeReposition = true)
                        syncToolbarWindow()
                        ensureAnimatorRunning()
                    }
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val dx = rawX - downRawX
                    val dy = rawY - downRawY
                    val dist = hypot(dx, dy)
                    if (dist > touchSlop && gestureState == STATE_PRESS) {
                        longPressJob?.cancel()
                        longPressJob = null
                    }
                    val inward = DockGeometry.inwardNormalDelta(dx, dy, geom.edge)
                    val outward = -inward
                    val parallel = DockGeometry.parallelDelta(dx, dy, geom.edge)
                    val normalDist = DockGeometry.normalDistanceFromEdge(rawX, rawY, geom)
                    val nearBar = !startedInFolder && !pointerAway && normalDist <= geom.barThicknessPx + 8f * geom.density

                    when (gestureState) {
                        STATE_APP_MENU_SELECT -> {
                            val menu = renderState.appMenuState
                            if (menu != null) {
                                val hit = hitTestAppMenuAction(rawX, rawY, geom)
                                val hitShortcut = if (hit == null) hitTestAppMenuShortcut(rawX, rawY, geom) else null
                                if (hit != null || hitShortcut != null) {
                                    appMenuEverHovered = true
                                    if (hit != menu.hoveredAction || hitShortcut != menu.hoveredShortcutId) {
                                        renderState.appMenuState = menu.copy(
                                            hoveredAction = hit,
                                            hoveredShortcutId = hitShortcut,
                                        )
                                        performCrispHaptic(strong = false)
                                    }
                                } else {
                                    // 未命中菜单区：检查是否滑到了栏内或文件夹内的其他图标。
                                    // 朝菜单方向跨到更靠内侧的一行/一列只是去菜单的必经之路，不算滑切。
                                    val frame = renderState.layoutFrame
                                    val switchedInFolder = if (appMenuOriginInFolder && folderTargetOpen) {
                                        val fg = renderState.openFolderGeometry
                                        if (fg != null) {
                                            val curChildIdx = DockGeometry.hitTestFolderChildIndex(
                                                rawX, rawY, fg, 10f * geom.density,
                                            )
                                            curChildIdx >= 0 &&
                                                curChildIdx != appMenuOriginFolderChildIndex &&
                                                !DockGeometry.isFolderChildTowardMenu(
                                                    folderGeom = fg,
                                                    originIndex = appMenuOriginFolderChildIndex,
                                                    targetIndex = curChildIdx,
                                                    geom = geom,
                                                )
                                        } else {
                                            false
                                        }
                                    } else {
                                        false
                                    }
                                    val switchedOnBar = if (!appMenuOriginInFolder && frame != null) {
                                        val curBarIdx = DockGeometry.hitTestBarIndex(rawX, rawY, geom, frame, -1)
                                        curBarIdx >= 0 && curBarIdx != appMenuOriginBarIndex
                                    } else {
                                        false
                                    }

                                    if (switchedInFolder || switchedOnBar) {
                                        dismissAppMenu()
                                        gestureState = if (switchedInFolder) STATE_PRESS else STATE_MAGNIFY_PAN
                                        pointerActive = true
                                        pointerAway = false
                                        updateHoverFromCoords(rawX, rawY, geom)
                                        if (renderState.config.appLongPressMenuEnabled) {
                                            dwellAnchorX = rawX
                                            dwellAnchorY = rawY
                                            scheduleLongPressOrDwell(rawX, rawY, geom, allowEdgeReposition = false)
                                        }
                                        syncToolbarWindow()
                                        ensureAnimatorRunning()
                                    } else if (menu.hoveredAction != null || menu.hoveredShortcutId != null) {
                                        renderState.appMenuState = menu.copy(
                                            hoveredAction = null,
                                            hoveredShortcutId = null,
                                        )
                                    }
                                }
                            }
                        }
                        STATE_EDGE_REPOSITION -> {
                            renderState.edgeRepositionPointerStageX = rawX
                            renderState.edgeRepositionPointerStageY = rawY
                            val nextEdge = pickNearestEdge(rawX, rawY, geom)
                            val nextAlign = pickEdgeAlignment(rawX, rawY, nextEdge, geom)
                            if (renderState.edgeRepositionTarget != nextEdge ||
                                renderState.edgeRepositionAlignment != nextAlign
                            ) {
                                performCrispHaptic(strong = false)
                                renderState.edgeRepositionTarget = nextEdge
                                renderState.edgeRepositionAlignment = nextAlign
                            }
                        }
                        STATE_PRESS -> {
                            if (startedCollapsed) {
                                if (inward >= 0.38f * touchSlop && inward >= abs(parallel) * 0.55f) {
                                    gestureState = STATE_FOLD_OPEN_DRAG
                                    isDraggingFold = true
                                    foldStartProgress = renderState.foldProgress.coerceIn(0f, 1f)
                                    foldStartAxisPx = inward
                                    hapticArmed = renderState.foldProgress < 0.42f
                                    ensureAnimatorRunning()
                                }
                            } else if (!startedInFolder) {
                                val closeThreshold = max(1.15f * touchSlop, 12f * geom.density)
                                if (nearBar && outward > closeThreshold && outward > abs(parallel) * 1.25f) {
                                    gestureState = STATE_FOLD_CLOSE_DRAG
                                    isDraggingFold = true
                                    foldStartProgress = renderState.foldProgress.coerceIn(0f, 1f)
                                    foldStartAxisPx = outward
                                    hapticArmed = true
                                    clearPointerState()
                                    closeFolder(clearSelection = true)
                                    ensureAnimatorRunning()
                                } else {
                                    updateHoverFromCoords(rawX, rawY, geom)
                                    if (dist > touchSlop) {
                                        gestureState = STATE_MAGNIFY_PAN
                                    }
                                    ensureAnimatorRunning()
                                }
                            } else {
                                updateHoverFromCoords(rawX, rawY, geom)
                                if (renderState.config.appLongPressMenuEnabled &&
                                    !pointerAway &&
                                    hypot(rawX - dwellAnchorX, rawY - dwellAnchorY) > 6f * geom.density
                                ) {
                                    dwellAnchorX = rawX
                                    dwellAnchorY = rawY
                                    scheduleLongPressOrDwell(rawX, rawY, geom, allowEdgeReposition = false)
                                }
                                ensureAnimatorRunning()
                            }
                        }

                        STATE_FOLD_OPEN_DRAG -> {
                            val rawFold = foldStartProgress + (inward - foldStartAxisPx) / geom.foldDragDenomPx
                            val fold = DockSpring.rubberBandFold(rawFold)
                            renderState.foldProgress = fold
                            if (hapticArmed && fold >= 0.42f) {
                                performHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                hapticArmed = false
                            } else if (!hapticArmed && fold < 0.30f) {
                                hapticArmed = true
                            }
                            renderState.frameTick++
                        }

                        STATE_MAGNIFY_PAN -> {
                            maxNormalDepthPx = max(maxNormalDepthPx, normalDist)
                            val pullBack = maxNormalDepthPx - normalDist
                            val closeThreshold = max(1.15f * touchSlop, 12f * geom.density)
                            if (nearBar && pullBack >= closeThreshold && outward >= 3f * geom.density && outward > 1.2f * abs(parallel)) {
                                gestureState = STATE_FOLD_CLOSE_DRAG
                                isDraggingFold = true
                                foldStartProgress = renderState.foldProgress.coerceIn(0f, 1f)
                                foldStartAxisPx = outward
                                hapticArmed = true
                                clearPointerState()
                                closeFolder(clearSelection = true)
                                ensureAnimatorRunning()
                            } else {
                                updateHoverFromCoords(rawX, rawY, geom)
                                if (renderState.config.appLongPressMenuEnabled &&
                                    !pointerAway &&
                                    hypot(rawX - dwellAnchorX, rawY - dwellAnchorY) > 6f * geom.density
                                ) {
                                    dwellAnchorX = rawX
                                    dwellAnchorY = rawY
                                    scheduleLongPressOrDwell(rawX, rawY, geom, allowEdgeReposition = false)
                                }
                                ensureAnimatorRunning()
                            }
                        }

                        STATE_FOLD_CLOSE_DRAG -> {
                            val rawFold = foldStartProgress - (outward - foldStartAxisPx) / geom.foldDragDenomPx
                            val fold = DockSpring.rubberBandFold(rawFold)
                            renderState.foldProgress = fold
                            if (hapticArmed && fold <= 0.58f) {
                                performHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                hapticArmed = false
                            } else if (!hapticArmed && fold > 0.70f) {
                                hapticArmed = true
                            }
                            renderState.frameTick++
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    val isCancel = action == MotionEvent.ACTION_CANCEL
                    val vt = velocityTracker
                    var normVel = 0f
                    if (vt != null) {
                        vt.addMovement(event)
                        vt.computeCurrentVelocity(1000)
                        val vx = vt.xVelocity
                        val vy = vt.yVelocity
                        val inwardVel = DockGeometry.inwardNormalDelta(vx, vy, geom.edge)
                        normVel = (inwardVel / geom.foldDragDenomPx).coerceIn(-14f, 14f)
                        vt.recycle()
                        velocityTracker = null
                    }

                    val prevState = gestureState
                    val candidateIdx = hoveredBarIndex
                    val wasAway = pointerAway
                    gestureState = STATE_IDLE
                    isDraggingFold = false
                    clearPointerState()
                    syncToolbarWindow()

                    if (prevState == STATE_APP_MENU_SELECT) {
                        val menu = renderState.appMenuState
                        val hit = if (!isCancel) hitTestAppMenuAction(rawX, rawY, geom) ?: menu?.hoveredAction else null
                        val hitShortcut = if (!isCancel && hit == null) {
                            hitTestAppMenuShortcut(rawX, rawY, geom) ?: menu?.hoveredShortcutId
                        } else {
                            null
                        }
                        if (menu != null && hit != null) {
                            performCrispHaptic(strong = true)
                            handleAppMenuAction(menu, hit)
                        } else if (menu != null && hitShortcut != null) {
                            performCrispHaptic(strong = true)
                            handleAppMenuShortcut(menu, hitShortcut)
                        } else if (isCancel || appMenuEverHovered) {
                            dismissAppMenu()
                        } else if (menu != null) {
                            renderState.appMenuState = menu.copy(hoveredAction = null, hoveredShortcutId = null)
                        }
                        ensureAnimatorRunning()
                        return true
                    }

                    if (prevState == STATE_EDGE_REPOSITION) {
                        val targetEdge = renderState.edgeRepositionTarget
                        val targetAlign = renderState.edgeRepositionAlignment ?: renderState.config.barAlignment
                        renderState.edgeRepositionTarget = null
                        renderState.edgeRepositionAlignment = null
                        updateVisualWindowLayout()
                        syncToolbarWindow()
                        if (!isCancel && targetEdge != null &&
                            (targetEdge != renderState.config.edge || targetAlign != renderState.config.barAlignment)
                        ) {
                            performCrispHaptic(strong = true)
                            DockSettingsStore.update(hostContext) {
                                it.copy(edge = targetEdge, barAlignment = targetAlign)
                            }
                        }
                        return true
                    }

                    if (isCancel) {
                        closeFolder(clearSelection = true)
                        setCollapsed(collapsed, 0f)
                        return true
                    }

                    when (prevState) {
                        STATE_PRESS -> {
                            if (startedCollapsed) {
                                performHaptic(HapticFeedbackConstants.CONTEXT_CLICK)
                                setCollapsed(false, 0f)
                            } else {
                                handleClickAt(rawX, rawY, candidateIdx)
                            }
                        }
                        STATE_FOLD_OPEN_DRAG -> {
                            val predicted = renderState.foldProgress + 0.13f * normVel
                            setCollapsed(targetCollapsed = predicted < 0.35f, initialVelocity = normVel)
                        }
                        STATE_MAGNIFY_PAN -> {
                            if (!wasAway) {
                                handleClickAt(rawX, rawY, candidateIdx)
                            }
                        }
                        STATE_FOLD_CLOSE_DRAG -> {
                            val predicted = renderState.foldProgress + 0.13f * normVel
                            val shouldCollapse = predicted <= 0.65f
                            if (shouldCollapse && hapticArmed) {
                                performHaptic(HapticFeedbackConstants.CONTEXT_CLICK)
                            }
                            setCollapsed(targetCollapsed = shouldCollapse, initialVelocity = normVel)
                        }
                    }
                    ensureAnimatorRunning()
                    return true
                }
            }
            return false
        }

        override fun onHoverEvent(event: MotionEvent): Boolean {
            val geom = renderState.barGeometry ?: return false
            if (!overlayActive || collapsed || renderState.foldProgress < 0.9f || gestureState != STATE_IDLE) {
                return false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                    pointerActive = true
                    updateHoverFromCoords(event.rawX, event.rawY, geom)
                    ensureAnimatorRunning()
                    return true
                }
                MotionEvent.ACTION_HOVER_EXIT -> {
                    clearPointerState()
                    ensureAnimatorRunning()
                    return true
                }
            }
            return false
        }
    }

    companion object {
        private const val STATE_IDLE = 1
        private const val STATE_PRESS = 2
        private const val STATE_FOLD_OPEN_DRAG = 3
        private const val STATE_MAGNIFY_PAN = 4
        private const val STATE_FOLD_CLOSE_DRAG = 6
        private const val STATE_EDGE_REPOSITION = 7
        private const val STATE_APP_MENU_SELECT = 8
    }
}
