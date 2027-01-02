package com.slideindex.app.overlay

import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.gesture.ActionExecutor
import com.slideindex.app.gesture.GestureSession
import com.slideindex.app.gesture.PanelGridSession
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.ContinuousAdjustController
import com.slideindex.app.overlay.ringlauncher.RingLauncherOverlayWindow
import com.slideindex.app.search.ring.AppRingLauncherSearchHost
import com.slideindex.app.util.HapticHelper

/**
 * Bridges [GestureSession] to [EdgeGestureSessionCoordinator] without a circular construction dependency.
 */
internal class GestureSessionCallbackBridge : GestureSession.Callbacks {
    lateinit var delegate: GestureSession.Callbacks

    override fun onSessionStart(mode: OverlayPanelMode) = delegate.onSessionStart(mode)
    override fun onLeaveOpenFingerTrackingFinished() = delegate.onLeaveOpenFingerTrackingFinished()
    override fun onSessionEnd() = delegate.onSessionEnd()
    override fun onOpenShellCommandPanel(continuousPick: Boolean) =
        delegate.onOpenShellCommandPanel(continuousPick)
    override fun onShellCommandPanelContinuousRelease() =
        delegate.onShellCommandPanelContinuousRelease()
    override fun onShowHoneycombLauncher(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean = delegate.onShowHoneycombLauncher(continuousPick, rawX, rawY)
    override fun onHoneycombLauncherPointerMove(rawX: Float, rawY: Float) =
        delegate.onHoneycombLauncherPointerMove(rawX, rawY)
    override fun onHoneycombLauncherContinuousRelease(rawX: Float, rawY: Float) =
        delegate.onHoneycombLauncherContinuousRelease(rawX, rawY)
    override fun onShowRingLauncher(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean = delegate.onShowRingLauncher(continuousPick, rawX, rawY)
    override fun onRingLauncherPointerMove(rawX: Float, rawY: Float) =
        delegate.onRingLauncherPointerMove(rawX, rawY)
    override fun onRingLauncherContinuousRelease(rawX: Float, rawY: Float) =
        delegate.onRingLauncherContinuousRelease(rawX, rawY)
    override fun onShowDualRingLauncher(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean = delegate.onShowDualRingLauncher(continuousPick, rawX, rawY)
    override fun onDualRingLauncherPointerMove(rawX: Float, rawY: Float) =
        delegate.onDualRingLauncherPointerMove(rawX, rawY)
    override fun onDualRingLauncherContinuousRelease(rawX: Float, rawY: Float) =
        delegate.onDualRingLauncherContinuousRelease(rawX, rawY)
    override fun onShowFingertipRing(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean = delegate.onShowFingertipRing(continuousPick, rawX, rawY)
    override fun onFingertipRingPointerMove(rawX: Float, rawY: Float) =
        delegate.onFingertipRingPointerMove(rawX, rawY)
    override fun onFingertipRingContinuousRelease(rawX: Float, rawY: Float) =
        delegate.onFingertipRingContinuousRelease(rawX, rawY)
    override fun onShowFloatNav(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean = delegate.onShowFloatNav(continuousPick, rawX, rawY)
    override fun onFloatNavPointerMove(rawX: Float, rawY: Float) =
        delegate.onFloatNavPointerMove(rawX, rawY)
    override fun onFloatNavContinuousRelease(rawX: Float, rawY: Float) =
        delegate.onFloatNavContinuousRelease(rawX, rawY)
    override fun onFloatNavCanceled() = delegate.onFloatNavCanceled()
    override fun onShowAdjustPanel(
        mode: com.slideindex.app.util.ContinuousAdjustController.Mode,
        fraction: Float,
        anchorRawY: Float,
        deferWindowLayout: Boolean
    ) = delegate.onShowAdjustPanel(mode, fraction, anchorRawY, deferWindowLayout)
    override fun onRequestInvalidate() = delegate.onRequestInvalidate()
    override fun hapticGestureStart() = delegate.hapticGestureStart()
    override fun hapticLongThreshold() = delegate.hapticLongThreshold()
    override fun hapticCompoundTurn() = delegate.hapticCompoundTurn()
    override fun hapticReturnSwipe() = delegate.hapticReturnSwipe()
    override fun hapticHover() = delegate.hapticHover()
    override fun hapticLongPress() = delegate.hapticLongPress()
    override fun hapticConfirmLaunch() = delegate.hapticConfirmLaunch()
    override fun scheduleDelayed(runnable: Runnable, delayMs: Long) =
        delegate.scheduleDelayed(runnable, delayMs)
    override fun cancelDelayed(runnable: Runnable) = delegate.cancelDelayed(runnable)
}

internal class EdgeGestureSessionCoordinator(
    private val view: android.view.View,
    private val gestureSession: GestureSession,
    private val panelGridSession: PanelGridSession,
    private val panelEnterAnimator: OverlayPanelEnterAnimator,
    private val adjustPanelController: AdjustPanelOverlayController,
    private val taskSwitcherController: TaskSwitcherOverlayController,
    private val quickLauncherController: QuickLauncherOverlayController,
    private val shellCoordinator: ShellPanelOverlayController,
    private val gestureAnimationCoordinator: GestureAnimationCoordinator,
    private val layoutCoordinator: EdgeGestureLayoutCoordinator,
    private val actionExecutor: ActionExecutor,
    private val settingsProvider: () -> AppSettings,
    private val runAfterLayout: (() -> Unit) -> Unit,
    private val onSessionStartCallback: () -> Unit,
    private val onAdjustPanelLayoutCallback: (Float) -> Unit,
    private val notifyPresentationTouchRequirementChanged: () -> Unit,
    private val requestInvalidate: () -> Unit,
    private val indexPanelContentRect: () -> android.graphics.RectF,
    private val onIndexSessionStart: () -> Unit = {},
    private val notifyAccessibilityStructure: () -> Unit = {}
) : GestureSession.Callbacks {
    private var lastAdjustInvalidateMs = 0L
    private val ringLauncherSearchHost = AppRingLauncherSearchHost(view.context.applicationContext)

    @Suppress("DEPRECATION")
    private fun invalidateIndexPanel() {
        val rect = indexPanelContentRect()
        if (rect.isEmpty) {
            requestInvalidate()
            return
        }
        val pad = view.resources.displayMetrics.density * 4f
        view.invalidate(
            (rect.left - pad).toInt().coerceAtLeast(0),
            (rect.top - pad).toInt().coerceAtLeast(0),
            (rect.right + pad).toInt().coerceAtMost(view.width.coerceAtLeast(1)),
            (rect.bottom + pad).toInt().coerceAtMost(view.height.coerceAtLeast(1))
        )
    }

    override fun onSessionStart(mode: OverlayPanelMode) {
        EdgeDiag.log(
            "session",
            "onSessionStart mode=$mode（panelMode 即将=${mode}，enter 动画 reset 到 progress=0）" // i18n-ignore
        )
        layoutCoordinator.syncZoneLayout()
        panelEnterAnimator.cancel()
        when (mode) {
            OverlayPanelMode.TASK_SWITCHER -> {
                panelEnterAnimator.resetToHidden()
                taskSwitcherController.onSessionStart()
            }
            OverlayPanelMode.INDEX, OverlayPanelMode.QUICK_LAUNCHER,
            OverlayPanelMode.SHELL_COMMANDS -> {
                panelEnterAnimator.resetToHidden()
                if (mode == OverlayPanelMode.SHELL_COMMANDS) {
                    shellCoordinator.onSessionStart()
                }
                if (mode == OverlayPanelMode.QUICK_LAUNCHER) {
                    quickLauncherController.onSessionStart()
                }
                if (mode == OverlayPanelMode.INDEX) {
                    onIndexSessionStart()
                }
            }
            OverlayPanelMode.NONE -> {
                panelEnterAnimator.resetToComplete()
                if (gestureSession.isAdjustMode()) {
                    adjustPanelController.onSessionStartAdjustMode()
                }
            }
        }
        panelGridSession.reset()
        onSessionStartCallback()
        notifyPresentationTouchRequirementChanged()
        notifyAccessibilityStructure()
        if (mode != OverlayPanelMode.NONE || gestureSession.isAdjustMode()) {
            gestureAnimationCoordinator.onSessionStartDismissIfNeeded()
        }
        if (mode != OverlayPanelMode.NONE) {
            runAfterLayout {
                if (gestureSession.panelMode() != mode) {
                    EdgeDiag.log(
                        "enter",
                        "闸门拦截：期望 mode=$mode 但当前 panelMode=${gestureSession.panelMode()} " + // i18n-ignore
                            "→ 跳过 onLayoutReady/startEnter（面板会停在 progress=0，表现为完全不可见）" // i18n-ignore
                    )
                    return@runAfterLayout
                }
                layoutCoordinator.syncZoneLayout()
                if (mode == OverlayPanelMode.TASK_SWITCHER) {
                    taskSwitcherController.onLayoutReady()
                }
                if (mode == OverlayPanelMode.QUICK_LAUNCHER) {
                    quickLauncherController.onLayoutReady()
                }
                EdgeDiag.log(
                    "enter",
                    "startEnter mode=$mode active=${gestureSession.isActive()} " +
                        "viewSize=${view.width}x${view.height} attached=${view.isAttachedToWindow}"
                )
                panelEnterAnimator.startEnter(
                    panelMode = mode,
                    onShellEnterEnded = { shellCoordinator.onPanelEnterAnimationEnded() },
                    onQuickLauncherEnterEnded = {
                        EdgeDiag.log(
                            "enter",
                            "快速启动器进场动画结束 progress=${panelEnterAnimator.progress} " + // i18n-ignore
                                "panelMode=${gestureSession.panelMode()}"
                        )
                        quickLauncherController.onPanelEnterAnimationEnded()
                    }
                )
            }
        }
    }

    override fun onSessionEnd() {
        EdgeDiag.logStack("session", "onSessionEnd（面板窗口会被解除全屏直触/摘除）") // i18n-ignore
        panelEnterAnimator.cancel()
        adjustPanelController.onSessionEnd()
        panelEnterAnimator.resetToComplete()
        layoutCoordinator.syncZoneLayout()
        panelGridSession.reset()
        taskSwitcherController.onSessionEnd()
        quickLauncherController.onSessionEnd()
        shellCoordinator.onSessionEnd()
        HoneycombAppPickerOverlayWindow.onGestureSessionEnd()
        RingLauncherOverlayWindow.onGestureSessionEnd()
        com.slideindex.app.overlay.fingertip.FingertipRingOverlayWindow.onGestureSessionEnd()
        com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.onGestureSessionEnd()
        com.slideindex.app.overlay.carousel.AppCarouselSwitcherOverlay.onGestureSessionEnd()
        com.slideindex.app.overlay.quickwheel.QuickWheelOverlayWindow.onGestureSessionEnd()
        com.slideindex.app.duallauncher.DualRingOverlayWindow.onGestureSessionEnd()
        layoutCoordinator.notifyOverlayLayoutIfNeeded()
        notifyPresentationTouchRequirementChanged()
        notifyAccessibilityStructure()
    }

    /**
     * 会话被**异常终止**时的收尾（UP/CANCEL 丢失、输入层接管判定旧流作废、看门狗超时）。
     *
     * 与 [onSessionEnd] 刻意分开：不碰 leave-open 面板，只收掉「完全靠外部事件流驱动」的
     * 独立浮层。这类浮层的窗口是全屏可触摸的，事件流一断就再没有任何东西能关掉它 ——
     * 真机表现就是「整屏点不动，只能再按一次触钮」。
     *
     * 快捷轮盘和双环的 `onGestureSessionEnd()` 自己判断 externalTracking，不会误关
     * 用户正在点的普通面板。其余同类浮层（圆环 / 蜂巢 / 指尖环 / 轮播）的收尾入口不区分
     * externalTracking，直接接到硬复位路径会把正常交互的面板一起关掉，等单独确认后再接。
     */
    fun onSessionAborted() {
        com.slideindex.app.overlay.quickwheel.QuickWheelOverlayWindow.onGestureSessionEnd()
        com.slideindex.app.duallauncher.DualRingOverlayWindow.onGestureSessionEnd()
    }

    override fun onLeaveOpenFingerTrackingFinished() {
        EdgeDiag.log("leaveOpen", "onLeaveOpenFingerTrackingFinished → 重算触摸/窗口需求") // i18n-ignore
        notifyPresentationTouchRequirementChanged()
    }

    override fun onOpenShellCommandPanel(continuousPick: Boolean) {
        shellCoordinator.onOpenShellCommandPanel(continuousPick)
    }

    override fun onShellCommandPanelContinuousRelease() {
        shellCoordinator.onShellCommandPanelContinuousRelease()
    }

    override fun onShowHoneycombLauncher(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean {
        val settings = settingsProvider()
        return HoneycombAppPickerOverlayWindow.show(
            context = view.context,
            settings = settings,
            anchorRawX = rawX,
            anchorRawY = rawY,
            externalTracking = continuousPick,
            panelSide = gestureSession.sessionSide,
            onLaunch = { item, longPressArmed ->
                actionExecutor.launchQuickItem(
                    item,
                    settings,
                    longPressArmed = longPressArmed,
                    panelSide = gestureSession.sessionSide,
                )
            }
        )
    }

    override fun onHoneycombLauncherPointerMove(rawX: Float, rawY: Float) {
        HoneycombAppPickerOverlayWindow.updatePointer(rawX, rawY)
    }

    override fun onHoneycombLauncherContinuousRelease(rawX: Float, rawY: Float) {
        HoneycombAppPickerOverlayWindow.confirmSelection(rawX = rawX, rawY = rawY)
        gestureSession.clearHoneycombContinuousPick()
    }

    override fun onShowRingLauncher(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean {
        if (continuousPick) {
            gestureAnimationCoordinator.hide()
        }
        val settings = settingsProvider()
        return RingLauncherOverlayWindow.show(
            context = view.context,
            settings = settings,
            anchorRawX = rawX,
            anchorRawY = rawY,
            externalTracking = continuousPick,
            onLaunch = { item, longPressArmed ->
                actionExecutor.launchQuickItem(
                    item,
                    settings,
                    longPressArmed = longPressArmed,
                    // 圆环槽位绑「快速启动器」这类边缘托管面板时，面板要贴圆环这一侧、按触发高度落位；
                    // 不传锚点会退化成屏幕正中（见 ActionExecutorOverlayPanels.showEdgeHostedPanel）。
                    anchorRawY = rawY,
                    panelSide = gestureSession.sessionSide,
                )
            },
            edgePanelSide = gestureSession.sessionSide,
            searchHost = ringLauncherSearchHost,
        )
    }

    override fun onRingLauncherPointerMove(rawX: Float, rawY: Float) {
        RingLauncherOverlayWindow.updatePointer(rawX, rawY)
    }

    override fun onRingLauncherContinuousRelease(rawX: Float, rawY: Float) {
        RingLauncherOverlayWindow.confirmSelection(
            rawX = rawX,
            rawY = rawY,
            actionExecutor = actionExecutor,
            settings = settingsProvider()
        )
        gestureSession.clearRingLauncherContinuousPick()
    }

    override fun onShowDualRingLauncher(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean {
        if (continuousPick) {
            gestureAnimationCoordinator.hide()
        }
        val settings = settingsProvider()
        val side = gestureSession.sessionSide
        val (inwardDirX, inwardDirY) = when (side) {
            PanelSide.LEFT -> 1f to 0f
            PanelSide.RIGHT -> -1f to 0f
            PanelSide.TOP -> 0f to 1f
            PanelSide.BOTTOM -> 0f to -1f
        }
        return com.slideindex.app.duallauncher.DualRingOverlayWindow.show(
            context = view.context,
            settings = settings,
            anchorFromLeft = side == PanelSide.LEFT,
            externalTracking = continuousPick,
            initialRawX = rawX,
            initialRawY = rawY,
            inwardDirX = inwardDirX,
            inwardDirY = inwardDirY,
            rotationByVertical = side.isHorizontalEdge,
            executeAction = { action ->
                actionExecutor.execute(action, settings)
            },
        )
    }

    override fun onDualRingLauncherPointerMove(rawX: Float, rawY: Float) {
        com.slideindex.app.duallauncher.DualRingOverlayWindow.updatePointer(rawX, rawY)
    }

    override fun onDualRingLauncherContinuousRelease(rawX: Float, rawY: Float) {
        com.slideindex.app.duallauncher.DualRingOverlayWindow.confirmSelection(rawX, rawY)
        gestureSession.clearDualRingLauncherContinuousPick()
    }

    override fun onShowFingertipRing(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean {
        gestureAnimationCoordinator.hide()
        val settings = settingsProvider()
        val shown = com.slideindex.app.overlay.fingertip.FingertipRingOverlayWindow.show(
            context = view.context,
            settings = settings,
            anchorRawX = rawX,
            anchorRawY = rawY,
            externalTracking = continuousPick,
            executeGesture = if (continuousPick) {
                null
            } else {
                com.slideindex.app.overlay.panels.GestureActionRunner { action, s, armed, ax, ay, side ->
                    actionExecutor.execute(
                        action = action,
                        settings = s,
                        longPressArmed = armed,
                        anchorRawX = ax,
                        anchorRawY = ay,
                    )
                }
            }
        )
        if (shown && continuousPick) {
            com.slideindex.app.overlay.fingertip.FingertipRingOverlayWindow.updatePointer(rawX, rawY)
        }
        return shown
    }

    override fun onFingertipRingPointerMove(rawX: Float, rawY: Float) {
        com.slideindex.app.overlay.fingertip.FingertipRingOverlayWindow.updatePointer(rawX, rawY)
    }

    override fun onFingertipRingContinuousRelease(rawX: Float, rawY: Float) {
        com.slideindex.app.overlay.fingertip.FingertipRingOverlayWindow.confirmSelection(
            rawX = rawX,
            rawY = rawY,
            settings = settingsProvider(),
            executeGesture = com.slideindex.app.overlay.panels.GestureActionRunner { action, s, armed, ax, ay, side ->
                actionExecutor.execute(
                    action = action,
                    settings = s,
                    longPressArmed = armed,
                    anchorRawX = ax,
                    anchorRawY = ay,
                )
            },
        )
        gestureSession.clearFingertipRingContinuousPick()
    }

    override fun onShowFloatNav(
        continuousPick: Boolean,
        rawX: Float,
        rawY: Float
    ): Boolean = com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.show(
        context = view.context,
        settings = settingsProvider(),
        anchorRawX = rawX,
        anchorRawY = rawY,
        side = gestureSession.sessionSide,
        continuousTracking = continuousPick,
        toggleIfVisible = !continuousPick,
    )

    override fun onFloatNavPointerMove(rawX: Float, rawY: Float) {
        com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.updatePointer(rawX, rawY)
    }

    override fun onFloatNavContinuousRelease(rawX: Float, rawY: Float) {
        com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.confirmTrackingRelease(rawX, rawY)
        gestureSession.clearFloatNavContinuousPick()
    }

    override fun onFloatNavCanceled() {
        com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.cancelTracking()
    }

    override fun onShowAdjustPanel(
        mode: ContinuousAdjustController.Mode,
        fraction: Float,
        anchorRawY: Float,
        deferWindowLayout: Boolean
    ) {
        // 与 EdgeGestureOverlayView.showAdjustPanel 同一口径：亮度 / 音量面板可关，调节照写。
        if (!mode.isAdjustPanelVisible(view.context)) {
            return
        }
        onAdjustPanelLayoutCallback(anchorRawY)
        adjustPanelController.showAdjustPanel(mode.toPanelMode(), fraction, anchorRawY)
    }

    override fun onRequestInvalidate() {
        if (gestureSession.panelMode() == OverlayPanelMode.INDEX) {
            invalidateIndexPanel()
        } else {
            requestInvalidate()
        }
    }

    override fun hapticGestureStart() {
        logHapticPlay("gestureStart")
        HapticHelper.gestureStart(view, settingsProvider())
    }

    override fun hapticLongThreshold() {
        logHapticPlay("longThreshold")
        HapticHelper.longThreshold(view, settingsProvider())
    }

    override fun hapticCompoundTurn() {
        logHapticPlay("compoundTurn")
        HapticHelper.compoundTurn(view, settingsProvider())
    }

    override fun hapticReturnSwipe() {
        logHapticPlay("returnSwipe")
        HapticHelper.returnSwipe(view, settingsProvider())
    }

    override fun hapticHover() {
        logHapticPlay("hover")
        HapticHelper.hover(view, settingsProvider())
    }

    override fun hapticLongPress() {
        logHapticPlay("longPress")
        HapticHelper.longPress(view, settingsProvider())
    }

    /** 临时诊断日志：看清"哪条会话实例播了一次震动"（仅 debug 生效）。 */
    private fun logHapticPlay(kind: String) {
        if (!com.slideindex.app.BuildConfig.DEBUG) return
        android.util.Log.i(
            "GestureHaptic",
            "play=$kind session=${System.identityHashCode(this)} t=${System.currentTimeMillis()}",
        )
    }

    override fun hapticConfirmLaunch() = HapticHelper.confirmLaunch(view, settingsProvider())

    override fun scheduleDelayed(runnable: Runnable, delayMs: Long) {
        view.postDelayed(runnable, delayMs)
    }

    override fun cancelDelayed(runnable: Runnable) {
        view.removeCallbacks(runnable)
    }

    fun hapticLetterTick() = HapticHelper.letterTick(view, settingsProvider())

    fun hapticAppTick() = HapticHelper.appTick(view, settingsProvider())

    fun requestInvalidateThrottled() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastAdjustInvalidateMs < 16L) return
        lastAdjustInvalidateMs = now
        requestInvalidate()
    }
}
