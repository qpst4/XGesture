package com.slideindex.app.gesture
import com.slideindex.app.overlay.asGestureActionRunner

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.slideindex.app.R
import com.slideindex.app.circle.CircleToSearchTrigger
import com.slideindex.app.data.AppRepository
import com.slideindex.app.gesture.executor.ActionExecutorLaunch
import com.slideindex.app.gesture.executor.ActionExecutorMediaSystem
import com.slideindex.app.gesture.executor.ActionExecutorOverlayPanels
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.macro.MacroActionRunner
import com.slideindex.app.pagescroll.PageScrollActionRunner
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.overlay.FloatBallStashPanel
import com.slideindex.app.overlay.FloatBallVisibilityToggle
import com.slideindex.app.overlay.panels.PanelFloatBallHooks
import com.slideindex.app.overlay.PickResultFromHistoryCoordinator
import com.slideindex.app.overlay.StashPanelInitialTab
import com.slideindex.app.overlay.SystemMagnifierController
import com.slideindex.app.overlay.movescreen.MoveScreenOverlay
import com.slideindex.app.overlay.movescreen.MoveScreenTarget
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.clipboard.ClipboardFocusReader
import com.slideindex.app.overlay.HoneycombAppPickerOverlayWindow
import com.slideindex.app.overlay.ringlauncher.RingLauncherOverlayWindow
import com.slideindex.app.search.ring.AppRingLauncherSearchHost
import com.slideindex.app.overlay.holographic.HolographicLauncherOverlayWindow
import com.slideindex.app.overlay.quickwheel.QuickWheelOverlayWindow
import com.slideindex.app.overlay.OhoQuickToolsOverlayWindow
import com.slideindex.app.overlay.filebrowser.FileBrowserOverlayWindow
import com.slideindex.app.overlay.quickmenu.QuickMenuOverlayWindow
import com.slideindex.app.overlay.quickmenu.QuickMenuTool
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.WidgetPopupOverlayWindow
import com.slideindex.app.copy.UniversalCopyOverlay
import com.slideindex.app.di.MessageGestureActionsAccess
import com.slideindex.app.freezer.FreezerLaunchState
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.freezer.FreezerOverlayWindow
import com.slideindex.app.freezer.FreezerTab
import com.slideindex.app.overlay.volumepanel.VolumePanelOverlayWindow
import com.slideindex.app.remind.RemindDurationPickerOverlay
import com.slideindex.app.timeddnd.TimedDndDurationPickerOverlay
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.service.resolveStashPanelInitialTab
import com.slideindex.app.translate.overlay.ScreenTranslationController
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandDisplayResolver
import com.slideindex.app.shell.ShellCommandModeResolver
import com.slideindex.app.shell.ShellCommandResultDelivery
import com.slideindex.app.shell.ShellResultDisplay
import com.slideindex.app.util.ShellCommandRunner
import com.slideindex.app.util.AssistantLauncher
import com.slideindex.app.util.VoiceActionHelper
import com.slideindex.app.util.ContinuousAdjustController
import com.slideindex.app.util.FlashlightHelper
import com.slideindex.app.util.FreeWindowTriggerAnchor
import com.slideindex.app.util.InputMethodHelper
import com.slideindex.app.util.InputTapUtil
import com.slideindex.app.util.NfcToggleHelper
import com.slideindex.app.util.OverlayBrightnessControl
import com.slideindex.app.util.QuickToolsHelper
import com.slideindex.app.util.ScreenRecordHelper
import com.slideindex.app.util.SystemGestureActions
import com.slideindex.app.util.OverlaySnoozeController
import com.slideindex.app.search.SearchEngineLauncher
import com.slideindex.app.util.VolumeControlHelper

class ActionExecutor(
    internal val context: Context,
    private val appRepository: AppRepository,
    private val clickPassthroughHandler: ((Float, Float, () -> Unit) -> Unit)? = null,
    overlayBrightness: OverlayBrightnessControl? = null,
    private val side: PanelSide? = null,
    onShellCommandsPersist: ((List<ShellCommand>) -> Unit)? = null
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mediaSystem = ActionExecutorMediaSystem(context, overlayBrightness)
    private val overlayPanels = ActionExecutorOverlayPanels(context, onShellCommandsPersist)
    private val launchHelper = ActionExecutorLaunch(context, appRepository, mainHandler)
    /** 圆环手写检索与搜索面板共用同一份库/别名/范围规则。 */
    private val ringLauncherSearchHost = AppRingLauncherSearchHost(context.applicationContext)

    /** 在指定 user 下启动应用（应用索引里的"分身"条目走这条路）。 */
    fun launchAppInUser(
        packageName: String,
        userId: Int,
        settings: AppSettings,
        fullscreen: Boolean = true,
    ): Boolean =
        launchHelper.launchAppInUser(packageName, userId, settings, fullscreen)

    fun beginContinuousAdjust(mode: ContinuousAdjustController.Mode, rawY: Float): Boolean =
        mediaSystem.beginContinuousAdjust(mode, rawY)

    // ---- 「页面滚动」的按住拖动方式：由手势会话驱动 ----

    fun beginPageScrollHoldDrag(rawY: Float) = PageScrollActionRunner.beginHoldDrag(context, rawY)

    fun updatePageScrollHoldDrag(rawY: Float) = PageScrollActionRunner.updateHoldDrag(rawY)

    fun endPageScrollHoldDrag() = PageScrollActionRunner.endHoldDrag()

    fun beginMagnifierHold(rawX: Float, rawY: Float) =
        SystemMagnifierController.start(rawX, rawY, fullscreen = true)

    fun updateMagnifierHold(rawX: Float, rawY: Float) = SystemMagnifierController.update(rawX, rawY)

    fun endMagnifierHold() = SystemMagnifierController.stop()

    // ---- 「移动屏幕」：持续触发下抓屏、整屏跟手平移，松手在准星落点注入点击 ----

    fun beginMoveScreen(rawX: Float, rawY: Float, settings: AppSettings): Boolean =
        MoveScreenOverlay.start(context, settings, rawX, rawY)

    fun updateMoveScreen(rawX: Float, rawY: Float) =
        MoveScreenOverlay.onPointerMove(rawX, rawY)

    fun finishMoveScreen(rawX: Float, rawY: Float): MoveScreenTarget? =
        MoveScreenOverlay.confirm(rawX, rawY)

    fun dispatchMoveScreenTarget(target: MoveScreenTarget) =
        MoveScreenOverlay.dispatch(target)

    fun endMoveScreen() = MoveScreenOverlay.cancel()

    fun updateContinuousAdjust(mode: ContinuousAdjustController.Mode, rawY: Float) {
        mediaSystem.updateContinuousAdjust(mode, rawY)
    }

    fun endContinuousAdjust() {
        mediaSystem.endContinuousAdjust()
    }

    fun applyAdjustOnce(
        mode: ContinuousAdjustController.Mode,
        anchorRawY: Float,
        targetRawY: Float
    ): Float? = mediaSystem.applyAdjustOnce(mode, anchorRawY, targetRawY)

    fun readCurrentAdjustFraction(mode: ContinuousAdjustController.Mode): Float =
        mediaSystem.readCurrentAdjustFraction(mode)

    fun clearBrightnessPreview() {
        mediaSystem.clearBrightnessPreview()
    }

    fun adjustMode(): ContinuousAdjustController.Mode? = mediaSystem.adjustMode()

    fun adjustFraction(): Float = mediaSystem.adjustFraction()

    fun readRingerMode(): Int = mediaSystem.readRingerMode()

    fun cycleRingerMode(): Int? = mediaSystem.cycleRingerMode()

    fun readInterruptionFilter(): Int = mediaSystem.readInterruptionFilter()

    fun toggleDnd(): Int? = mediaSystem.toggleDnd()

    fun readAutoBrightnessEnabled(): Boolean = mediaSystem.readAutoBrightnessEnabled()

    fun toggleAutoBrightness(): Boolean? = mediaSystem.toggleAutoBrightness()

    fun readDarkModeEnabled(): Boolean = mediaSystem.readDarkModeEnabled()

    fun toggleDarkMode(): Boolean? = mediaSystem.toggleDarkMode()

    fun readVolumeFraction(stream: VolumeControlHelper.Stream): Float =
        mediaSystem.readVolumeFraction(stream)

    fun setVolumeFraction(stream: VolumeControlHelper.Stream, fraction: Float) {
        mediaSystem.setVolumeFraction(stream, fraction)
    }

    fun setBrightnessFraction(fraction: Float, previewOnly: Boolean = false) {
        mediaSystem.setBrightnessFraction(fraction, previewOnly)
    }

    fun execute(
        action: GestureAction,
        settings: AppSettings,
        longPressArmed: Boolean = false,
        anchorRawX: Float? = null,
        anchorRawY: Float? = null,
        continueTouch: Boolean = false,
        panelSide: PanelSide? = null,
        // 悬浮球和边缘手势的按下点。
        gestureTouchDownRawX: Float? = null,
        gestureTouchDownRawY: Float? = null,
        // 触发方（悬浮球手势）已经震过：启动器浮层开场不再叠第二下。
        triggerHapticked: Boolean = false,
        triggerCenterRawX: Float? = null,
        triggerCenterRawY: Float? = null,
    ): Boolean {
        val resolvedSide = panelSide ?: side
        val touchDownAnchor = FloatBallOverlayAnchorPolicy.anchorsAtTouchDown(
            action = action,
            enabled = settings.floatBallOverlayAnchorAtTouchDown
        )
        val overlayAnchorX =
            FloatBallOverlayAnchorPolicy.resolve(touchDownAnchor, anchorRawX, gestureTouchDownRawX)
        val overlayAnchorY =
            FloatBallOverlayAnchorPolicy.resolve(touchDownAnchor, anchorRawY, gestureTouchDownRawY)
        // 「跟随触发位置」的自由窗口要用：记下本次触发的侧与高度（开关关闭时无人读取）。
        FreeWindowTriggerAnchor.record(
            side = resolvedSide,
            rawY = overlayAnchorY ?: anchorRawY ?: gestureTouchDownRawY,
            rawX = overlayAnchorX ?: anchorRawX ?: gestureTouchDownRawX,
        )
        val executed = when (action) {
            GestureAction.TextUndo,
            GestureAction.TextRedo,
            GestureAction.ClipboardPaste,
            GestureAction.TextCopy,
            GestureAction.TextCut,
            GestureAction.TextSelectAll,
            GestureAction.TextDelete,
            GestureAction.TextClearAll,
            GestureAction.TextClearBeforeCursor,
            GestureAction.SelectBeforeCursor,
            GestureAction.SelectAfterCursor,
            GestureAction.SelectWordAtCursor,
            GestureAction.EditToolbar,
            is GestureAction.MoveCursor,
            -> SlideIndexAccessibilityService.accessibilityInstance()?.textEditing?.perform(action) ?: run {
                android.widget.Toast.makeText(context, R.string.text_editing_no_focus, android.widget.Toast.LENGTH_SHORT).show()
                false
            }
            is GestureAction.CompositeRef -> executeCompositeRef(
                action = action,
                settings = settings,
                longPressArmed = longPressArmed,
                anchorRawX = anchorRawX,
                anchorRawY = anchorRawY,
                continueTouch = continueTouch,
                panelSide = panelSide,
                gestureTouchDownRawX = gestureTouchDownRawX,
                gestureTouchDownRawY = gestureTouchDownRawY,
                triggerCenterRawX = triggerCenterRawX,
                triggerCenterRawY = triggerCenterRawY,
            )
            is GestureAction.Composite -> executeComposite(
                action = action,
                settings = settings,
                longPressArmed = longPressArmed,
                anchorRawX = anchorRawX,
                anchorRawY = anchorRawY,
                continueTouch = continueTouch,
                panelSide = panelSide,
                gestureTouchDownRawX = gestureTouchDownRawX,
                gestureTouchDownRawY = gestureTouchDownRawY,
                triggerCenterRawX = triggerCenterRawX,
                triggerCenterRawY = triggerCenterRawY,
            )
            GestureAction.OpenIndex,
            GestureAction.TaskSwitcher,
            -> overlayPanels.showEdgeHostedPanel(action, anchorRawY, resolvedSide)
            is GestureAction.QuickLauncher -> {
                // 从另一层启动器里点「快速启动器」时，先收掉当前浮层，否则边沿 Host 不会接管。
                HoneycombAppPickerOverlayWindow.dismiss()
                RingLauncherOverlayWindow.dismiss()
                overlayPanels.showEdgeHostedPanel(action, overlayAnchorY, resolvedSide)
            }
            GestureAction.ShellCommandPanel -> overlayPanels.openShellCommandPanelStandalone()
            is GestureAction.ExecuteShellCommand -> executeShellCommand(action, settings)
            // 「运行宏」：宏的执行是"拉目标 App → 逐步骤注入手势"，整条流程在宏自己的工作线程上跑，
            // 这里只负责受理（返回 true 表示已接手，避免上层再走别的兜底分支）。
            is GestureAction.RunMacro -> MacroActionRunner.run(context, action)
            // 「晃动菜单」只由晃动 Host 处理（它要建立会话、等第二次带方向的晃动）；
            // 被别的槽位误绑时不能在这里真的弹菜单，直接返回 false。
            is GestureAction.OpenShakeMenu -> false
            // 「页面滚动」：打开/关闭竖排控制条，并让引擎持续续接划动手势。
            GestureAction.PageScroll -> PageScrollActionRunner.toggle(
                context = context,
                side = resolvedSide ?: PanelSide.RIGHT,
                anchorRawY = overlayAnchorY ?: (context.resources.displayMetrics.heightPixels / 2f),
            )
            // 「放大镜」：普通触发是开关式（再触发/60 秒后关）；持续触发由会话另走 hold 路径。
            GestureAction.Magnifier -> {
                val metrics = context.resources.displayMetrics
                SystemMagnifierController.toggle(
                    x = overlayAnchorX ?: (metrics.widthPixels / 2f),
                    y = overlayAnchorY ?: (metrics.heightPixels / 2f),
                )
                true
            }
            is GestureAction.OpenLink -> {
                if (action.url.isBlank()) return false
                SearchEngineLauncher.launchOpenableUri(context, action.url, settings, longPressArmed)
            }
            GestureAction.None, GestureAction.ClickPassthrough,
            GestureAction.CornerInnerCancel, GestureAction.CornerInnerPinWheel,
            -> false
            GestureAction.AdjustVolume -> overlayPanels.showEdgeHostedPanel(GestureAction.AdjustVolume, anchorRawY, resolvedSide)
            is GestureAction.AdjustBrightness -> {
                overlayPanels.showEdgeHostedPanel(action, anchorRawY, resolvedSide)
            }
            is GestureAction.SimulatePointerSwipe -> {
                val x = anchorRawX ?: return false
                val y = anchorRawY ?: return false
                if (FloatingPointerOverlayWindow.isVisible) {
                    FloatingPointerOverlayWindow.schedulePointerSwipe(x, y, action.config)
                } else {
                    InputTapUtil.dispatchPointerSwipeAsync(x, y, action.config)
                }
                true
            }
            GestureAction.PointerGestureRecorder,
            GestureAction.PointerRealtimeGesture,
            GestureAction.PointerPinchZoom,
            GestureAction.PointerRealtimeScroll,
            GestureAction.OpenFloatingPointerRadialMenu,
            GestureAction.FingertipRing,
            GestureAction.MoveScreen,
            -> false
            GestureAction.QuickToolsOverlay ->
                overlayPanels.showStandaloneOverlay(anchorRawY) { y ->
                    OhoQuickToolsOverlayWindow.show(context, settings, resolvedSide, y)
                }
            GestureAction.QuickMenu ->
                // **打开 / 收起**：原来只有"打开"（show 幂等），所以手势再按一次没有任何反应。
                // 收起后 Session 不再被丢弃（见 QuickMenuOverlayWindow.dismiss），所以再打开还停在原来那一页。
                if (QuickMenuOverlayWindow.isShowing) {
                    QuickMenuOverlayWindow.dismiss()
                    // 与另一分支保持同一个返回类型（这个 when 的结果是 Boolean）
                    true
                } else {
                    overlayPanels.showStandaloneOverlay(anchorRawY) { y ->
                        QuickMenuOverlayWindow.show(context, settings, resolvedSide, y)
                    }
                }
            is GestureAction.InjectText ->
                // 绑定了具体条目 → 直接注入，不弹面板；否则开面板选。
                if (action.entryId.isNotBlank()) {
                    com.slideindex.app.inject.InjectTextOverlayWindow.runEntryById(
                        context = context,
                        entryId = action.entryId,
                    )
                } else if (com.slideindex.app.inject.InjectTextOverlayWindow.isShowing) {
                    // 已经开着就保持开着：手势连续触发不该把面板关掉（关面板点「关闭」或点面板外）。
                    com.slideindex.app.inject.InjectTextOverlayWindow.show(context)
                    true
                } else {
                    overlayPanels.showStandaloneOverlay(anchorRawY) { _ ->
                        com.slideindex.app.inject.InjectTextOverlayWindow.show(context)
                        true
                    }
                }
            GestureAction.ScreenColorPicker ->
                // 「屏幕取色」= 快捷菜单 + 预置到取色页：绑定后一次触发就能开始取色，不用再点一层。
                // 收起语义与「快捷菜单」保持一致（面板已经开着就关掉），否则连点两下会像没反应。
                if (QuickMenuOverlayWindow.isShowing) {
                    QuickMenuOverlayWindow.dismiss()
                    true
                } else {
                    overlayPanels.showStandaloneOverlay(anchorRawY) { y ->
                        QuickMenuOverlayWindow.show(
                            context = context,
                            settings = settings,
                            side = resolvedSide,
                            anchorRawY = y,
                            initialTool = QuickMenuTool.COLOR_PICKER,
                        )
                    }
                }
            GestureAction.HoneycombLauncher ->
                overlayPanels.showStandaloneOverlay(anchorRawY) { y ->
                    val x = anchorRawX ?: (context.resources.displayMetrics.widthPixels / 2f)
                    HoneycombAppPickerOverlayWindow.show(
                        context = context,
                        settings = settings,
                        anchorRawX = x,
                        anchorRawY = y,
                        externalTracking = false,
                        panelSide = resolvedSide,
                        onLaunch = { item, longPressArmed ->
                            launchQuickItem(
                                item,
                                settings,
                                longPressArmed = longPressArmed,
                                anchorRawY = y,
                                panelSide = panelSide,
                            )
                        }
                    )
                }
            GestureAction.RingLauncher ->
                overlayPanels.showStandaloneOverlay(overlayAnchorY) { y ->
                    val x = overlayAnchorX ?: (context.resources.displayMetrics.widthPixels / 2f)
                    RingLauncherOverlayWindow.show(
                        context = context,
                        settings = settings,
                        anchorRawX = x,
                        anchorRawY = y,
                        externalTracking = continueTouch,
                        triggerHapticked = triggerHapticked,
                        edgePanelSide = resolvedSide,
                        searchHost = ringLauncherSearchHost,
                        onLaunch = { item, longPressArmed ->
                            launchQuickItem(
                                item,
                                settings,
                                longPressArmed = longPressArmed,
                                anchorRawY = y,
                                panelSide = panelSide,
                            )
                        }
                    )
                }
            GestureAction.AppCarouselSwitcher -> {
                val x = anchorRawX ?: (context.resources.displayMetrics.widthPixels / 2f)
                val y = anchorRawY ?: (context.resources.displayMetrics.heightPixels / 2f)
                com.slideindex.app.overlay.carousel.AppCarouselSwitcherOverlay.show(
                    context,
                    settings,
                    x,
                    y,
                    externalTracking = continueTouch,
                    closeHost = com.slideindex.app.overlay.carousel.AppCarouselCloseDispatcher,
                    privilegedAccess = com.slideindex.app.util.TaskManagerUtil.peekPrivilegedAccess(),
                    panelSide = resolvedSide,
                )
            }
            GestureAction.HolographicLauncher ->
                overlayPanels.showStandaloneOverlay(anchorRawY) { _ ->
                    HolographicLauncherOverlayWindow.show(
                        context = context,
                        settings = settings,
                        executeGesture = { action, actionSettings -> execute(action, actionSettings) },
                    )
                }
            is GestureAction.QuickWheel -> {
                HoneycombAppPickerOverlayWindow.dismiss()
                RingLauncherOverlayWindow.dismiss()
                overlayPanels.showStandaloneOverlay(anchorRawY) { y ->
                    val x = anchorRawX ?: (context.resources.displayMetrics.widthPixels / 2f)
                    QuickWheelOverlayWindow.show(
                        context = context,
                        settings = settings,
                        wheelId = action.wheelId,
                        anchorRawX = x,
                        anchorRawY = y,
                        actionExecutor = asGestureActionRunner(),
                        externalTracking = continueTouch,
                        shape = action.shape,
                        manualSectorMask = action.manualSectorMask,
                        anchorMode = action.anchorMode,
                        touchDownRawX = gestureTouchDownRawX,
                        touchDownRawY = gestureTouchDownRawY,
                        triggerCenterRawX = triggerCenterRawX,
                        triggerCenterRawY = triggerCenterRawY,
                    )
                }
            }
            is GestureAction.FloatComponent -> if (
                com.slideindex.app.widget.component.ComponentFloatOverlayWindow
                    .isComponentShowing(action.componentType)
            ) {
                // 二次触发同一个微件组件 = 关闭当前微件（反馈 #2）。不同类型仍由下方 show
                // 走原来的“关掉旧的、弹出新的”；收起胶囊也算显示中。
                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.dismiss()
                true
            } else when (action.componentType) {
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD -> {
                    val shown = com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context,
                        com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                    ) {
                        com.slideindex.app.widget.component.ClipboardCard(resetCategoryOnEnter = true)
                    }
                    shown
                }
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_HOT_NEWS ->
                    com.slideindex.app.widget.component.HotNewsFloatOverlayWindow.show(context)
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_NOTIFICATION_CENTER ->
                    com.slideindex.app.widget.component.NotificationCenterFloatOverlayWindow.show(context)
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_APP_LAUNCHER ->
                    com.slideindex.app.widget.component.launcher.AppLauncherFloatOverlayWindow.show(context)
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_RUNNING_STATUS ->
                    com.slideindex.app.widget.component.RunningStatusFloatOverlayWindow.show(context)
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_IMAGE_SEARCH ->
                    com.slideindex.app.widget.component.imagesearch.ImageSearchFloatOverlayWindow.show(context)
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_AI_TRANSLATION ->
                    com.slideindex.app.widget.component.aitranslate.AiTranslationFloatOverlayWindow.show(context)
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE ->
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context = context,
                        componentType = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE,
                    ) {
                        com.slideindex.app.widget.component.collage.PhotoCollageCard(
                            onHideHostForPicker = {
                                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.suspendForExternalUi()
                            },
                            onShowHostAfterPicker = {
                                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.resumeAfterExternalUi()
                            },
                        )
                    }
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME ->
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context = context,
                        componentType = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME,
                        windowBlur = true,
                    ) {
                        com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumeCard(
                            topExtraPadding = com.slideindex.app.widget.component.ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                            bottomExtraPadding = 6.dp,
                        )
                    }
                com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CARRIER_USAGE ->
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context = context,
                        componentType = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CARRIER_USAGE,
                        windowBlur = true,
                    ) {
                        com.slideindex.app.widget.component.carrier.CarrierUsageCard(
                            topExtraPadding = com.slideindex.app.widget.component.ComponentFloatOverlayWindow.CHROME_TOP_HEIGHT,
                            bottomExtraPadding = 6.dp,
                        )
                    }
                else -> if (com.slideindex.app.widget.component.BuiltinComponentCatalog.isCustomComponentType(action.componentType)) {
                    com.slideindex.app.widget.component.CustomWidgetComponentFloatOverlayWindow.show(
                        context = context,
                        componentType = action.componentType,
                        settings = settings,
                    )
                } else {
                    com.slideindex.app.widget.component.HotNewsFloatOverlayWindow.show(context)
                }
            }
            is GestureAction.WidgetPopupOverlay ->
                overlayPanels.showStandaloneOverlay(anchorRawY) { y ->
                    WidgetPopupOverlayWindow.show(
                        context = context,
                        settings = settings,
                        side = resolvedSide,
                        anchorRawY = y,
                        initialPageId = action.panelId,
                    )
                }
            GestureAction.TodoRecognize -> {
                val mode = com.slideindex.app.todo.TodoStore.loadRecognitionMode(context)
                CoroutineScope(Dispatchers.Main.immediate).launch {
                    val result = com.slideindex.app.todo.TodoRecognitionRunner.run(context, mode)
                    result.fold(
                        onSuccess = { count ->
                            android.widget.Toast.makeText(
                                context,
                                if (count > 0) {
                                    context.getString(com.slideindex.app.R.string.todo_recognition_success, count)
                                } else {
                                    context.getString(com.slideindex.app.R.string.todo_recognition_none)
                                },
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onFailure = { error ->
                            android.widget.Toast.makeText(
                                context,
                                context.getString(
                                    com.slideindex.app.R.string.todo_recognition_failed,
                                    error.message.orEmpty(),
                                ),
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
                true
            }
            GestureAction.QuickTodo -> {
                val intent = Intent(
                    context,
                    com.slideindex.app.ui.todo.TodoQuickAddActivity::class.java,
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }
            GestureAction.TodoSidebar -> {
                com.slideindex.app.ui.todo.TodoSidebarActivity.launch(context)
                true
            }
            GestureAction.VoiceTodo -> {
                val intent = Intent(
                    context,
                    com.slideindex.app.ui.todo.TodoVoiceActivity::class.java,
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }
            GestureAction.StashPanel -> {
                val initialTab = com.slideindex.app.di.OverlayDependencyAccess
                    .overlayDependencies(context)
                    ?.settingsRepository
                    ?.readSnapshot()
                    ?.stashPanelHandleOpenTab
                    ?.let(::resolveStashPanelInitialTab)
                    ?: StashPanelInitialTab.Stash
                FloatBallStashPanel.toggle(
                    context = context,
                    initialTab = initialTab,
                    panelSide = resolvedSide
                )
            }
            GestureAction.ClipboardPanel -> FloatBallStashPanel.toggle(
                context = context,
                initialTab = StashPanelInitialTab.Clipboard,
                panelSide = resolvedSide
            )
            GestureAction.ClipboardFloat -> {
                // 改弹内置剪贴板组件（与 FloatComponent 分支同源），同样二次触发关闭。
                val type = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD
                if (com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isComponentShowing(type)) {
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.dismiss()
                } else {
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context = context,
                        componentType = type,
                    ) {
                        com.slideindex.app.widget.component.ClipboardCard(resetCategoryOnEnter = true)
                    }
                }
                true
            }
            GestureAction.ClipboardPick -> {
                ClipboardFocusReader.read(context) { payload ->
                    PickResultFromHistoryCoordinator.openFromClipboardPayload(context, payload)
                }
                true
            }
            GestureAction.FloatingPointer -> {
                FloatingPointerOverlayWindow.toggle(
                    context,
                    settings,
                    anchorRawX,
                    anchorRawY,
                    continueTouch
                )
                true
            }
            is GestureAction.LaunchApp ->
                launchHelper.launchApp(
                    action.packageName,
                    settings,
                    longPressArmed,
                    action.windowMode,
                    cloneUserId = action.cloneUserId,
                )
            is GestureAction.LaunchShortcut -> {
                launchHelper.launchGestureShortcut(action, settings, longPressArmed)
                true
            }
            GestureAction.Back, GestureAction.Home, GestureAction.Recents ->
                SlideIndexAccessibilityService.perform(action)
            GestureAction.CloseCurrentApp -> {
                launchHelper.closeCurrentApp()
                true
            }
            GestureAction.ForceStopCurrentApp -> {
                launchHelper.forceStopCurrentApp()
                true
            }
            is GestureAction.FreeWindowCurrentApp -> {
                launchHelper.freeWindowForegroundApp(
                    settings,
                    action.swapExisting || settings.freeWindowSwapExisting,
                )
                true
            }
            is GestureAction.XiaomiMiniWindow -> {
                com.slideindex.app.shizuku.MiuiMiniWindowOps.launchForeground(
                    context = context,
                    position = action.position,
                    triggerRawX = anchorRawX,
                )
            }
            is GestureAction.Delay -> true
            GestureAction.LongScreenshot ->
                com.slideindex.app.service.SlideIndexAccessibilityService.startLongScreenshot()
            is GestureAction.Flashlight -> when (action.mode) {
                ToggleMode.TOGGLE -> FlashlightHelper.toggle(context)
                ToggleMode.ON -> FlashlightHelper.set(context, enabled = true)
                ToggleMode.OFF -> FlashlightHelper.set(context, enabled = false)
            }
            is GestureAction.ToggleDnd -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync { VolumeControlHelper.applyDnd(context, action.mode) }
            } else {
                VolumeControlHelper.applyDnd(context, action.mode) != null
            }
            GestureAction.TimedDnd -> {
                TimedDndDurationPickerOverlay.show(context)
                true
            }
            GestureAction.ScreenRecord -> {
                ScreenRecordHelper.toggle(context)
                true
            }
            is GestureAction.ToggleWifi -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync { QuickToolsHelper.applyWifi(context, action.mode) }
            } else {
                QuickToolsHelper.applyWifi(context, action.mode) == true
            }
            is GestureAction.ToggleMobileData -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync { QuickToolsHelper.applyMobileData(context, action.mode) }
            } else {
                QuickToolsHelper.applyMobileData(context, action.mode) == true
            }
            is GestureAction.ToggleNfc -> {
                // NFC 的开关调用走反射 / binder，绝不放主线程（历史上 `svc nfc` 不退出，直接把主线程卡到 ANR）。
                val mode = action.mode
                CoroutineScope(Dispatchers.IO).launch { performNfcToggle(mode) }
                true
            }
            is GestureAction.ToggleBluetooth -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync { toggleBluetoothAction(action.mode) }
            } else {
                toggleBluetoothAction(action.mode)
            }
            is GestureAction.ToggleSync -> QuickToolsHelper.applyAutoSync(context, action.mode) == true
            is GestureAction.ToggleDarkMode -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync {
                    com.slideindex.app.util.BrightnessControlHelper.applyDarkMode(context, action.mode)
                }
            } else {
                com.slideindex.app.util.BrightnessControlHelper.applyDarkMode(context, action.mode) != null
            }
            is GestureAction.ToggleAirplane -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync { applyAirplaneAction(action.mode) }
            } else {
                applyAirplaneAction(action.mode)
            }
            is GestureAction.ToggleLocation -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync { applyLocationAction(action.mode) }
            } else {
                applyLocationAction(action.mode)
            }
            is GestureAction.ToggleHotspot ->
                // 状态查询最坏要等 2.5s（等系统回调），和打开设置页一样不能压在主线程。
                executeRootAsync { applyHotspotAction(action.mode) }
            is GestureAction.ToggleShakeGesture -> {
                val mode = action.mode
                CoroutineScope(Dispatchers.IO).launch {
                    val deps = com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(context)
                        ?: return@launch
                    val repository = deps.settingsRepository
                    val enabled = repository.settings.first().shakeGestureSettings.enabled
                    val target = mode.resolve(enabled)
                    if (enabled != target) repository.setShakeGesturesEnabled(target)
                    com.slideindex.app.overlay.OverlayToastWindow.show(
                        context,
                        context.getString(
                            if (target) {
                                R.string.gesture_action_toggle_shake_on
                            } else {
                                R.string.gesture_action_toggle_shake_off
                            }
                        ),
                    )
                }
                true
            }
            // 「全局触控开关」：只翻「全局触控」页的多指手势总开关；coordinator 监听 store 自动起停观察器。
            is GestureAction.ToggleMultiTouch -> {
                val deps = com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(context)
                    ?: return false
                val store = deps.multiTouchGestureSettingsStore
                val enabled = store.state.value.enabled
                val target = action.mode.resolve(enabled)
                if (enabled != target) store.setEnabled(target)
                com.slideindex.app.overlay.OverlayToastWindow.show(
                    context,
                    context.getString(
                        if (target) {
                            R.string.gesture_action_toggle_multi_touch_on
                        } else {
                            R.string.gesture_action_toggle_multi_touch_off
                        }
                    ),
                )
                true
            }
            // 「悬浮球显示」：只翻悬浮球总开关，边缘手势与触钮不受影响；状态落盘、跨重启保持。
            is GestureAction.ToggleFloatBall -> {
                when (action.mode) {
                    ToggleMode.TOGGLE -> FloatBallVisibilityToggle.toggle(context)
                    ToggleMode.ON -> FloatBallVisibilityToggle.set(context, visible = true)
                    ToggleMode.OFF -> FloatBallVisibilityToggle.set(context, visible = false)
                }
                true
            }
            GestureAction.ToggleDock -> {
                if (!SlideIndexAccessibilityService.toggleDock()) {
                    android.widget.Toast.makeText(
                        context.applicationContext,
                        context.getString(com.slideindex.app.R.string.dock_not_enabled),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                true
            }
            GestureAction.ToggleDockEnabled -> {
                // 总开关与“折叠/展开”是两件事：这里只切 DockConfig.enabled 并持久化，
                // 现有 DockController 的 settings Flow 会自然刷新显示/隐藏。
                val current = com.slideindex.app.settings.DockSettingsStore.read(context).enabled
                com.slideindex.app.settings.DockSettingsStore.update(context) {
                    it.copy(enabled = !current)
                }
                true
            }
            GestureAction.DockAppDrawer -> {
                com.slideindex.app.overlay.dock.DockAppDrawerOverlay.toggle(
                    context = context,
                    hapticEnabled = settings.hapticEnabled,
                    // 与挑应用页同一个数据源：主实例 + CloneAppsIndex 补出的分身。
                    loadApps = { ctx ->
                        com.slideindex.app.ui.picker.PickerApps.load(
                            ctx,
                            appRepository,
                            settings.freezerAppPackages,
                        )
                    },
                ) { pkg, cloneUserId, freeWindow ->
                    launchAppInUser(
                        packageName = pkg,
                        userId = cloneUserId,
                        settings = settings,
                        fullscreen = !freeWindow,
                    )
                }
                true
            }
            is GestureAction.MoveFloatBall -> {
                PanelFloatBallHooks.enterFreeMoveMode?.invoke()
                true
            }
            is GestureAction.ToggleAutoBrightness -> if (PrivilegeGateway.isRootMode()) {
                executeRootAsync {
                    com.slideindex.app.util.BrightnessControlHelper
                        .applyAutoBrightness(context, action.mode)
                }
            } else {
                com.slideindex.app.util.BrightnessControlHelper
                    .applyAutoBrightness(context, action.mode) != null
            }
            GestureAction.SwitchInputMethod -> {
                // 配置了具体输入法就直切；没配置（或目标已卸载）时保持原来的「弹系统选择器」。
                val targetImeId = com.slideindex.app.util.InputMethodActionPrefs.readSwitchTarget(context)
                if (targetImeId.isBlank()) {
                    InputMethodHelper.switchInputMethod(context)
                } else {
                    com.slideindex.app.util.CycleKeyboardHelper.switchToInputMethod(context, targetImeId)
                }
            }
            GestureAction.CycleInputMethod -> com.slideindex.app.util.CycleKeyboardHelper.cycleKeyboard(context)
            GestureAction.MicrophoneMenu -> {
                com.slideindex.app.overlay.MicrophoneControlOverlay.show(context)
                true
            }
            GestureAction.LaunchAssistant -> {
                AssistantLauncher.launchDefault(context)
                true
            }
            GestureAction.CircleToSearch ->
                CircleToSearchTrigger.execute(context, settings.circleToSearch)
            GestureAction.VoiceSearch -> VoiceActionHelper.launchVoiceSearch(context)
            GestureAction.VoiceAssistant -> VoiceActionHelper.launchVoiceCommand(context)
            is GestureAction.ToggleAutoRotate -> {
                com.slideindex.app.diagnostic.EdgeDiag.log("ActionExecutor", "执行动作: 自动旋转") // i18n-ignore
                if (PrivilegeGateway.isRootMode()) {
                    executeRootAsync { QuickToolsHelper.applyAutoRotate(context, action.mode) }
                } else {
                    QuickToolsHelper.applyAutoRotate(context, action.mode) != null
                }
            }
            GestureAction.ForcePortrait -> {
                com.slideindex.app.diagnostic.EdgeDiag.log("ActionExecutor", "执行动作: 强制竖屏") // i18n-ignore
                QuickToolsHelper.forcePortrait(context)
            }
            GestureAction.ForceLandscape -> {
                com.slideindex.app.diagnostic.EdgeDiag.log("ActionExecutor", "执行动作: 强制横屏") // i18n-ignore
                QuickToolsHelper.forceLandscape(context)
            }
            is GestureAction.ToggleMute ->
                VolumeControlHelper.applyRingerMode(context, action.ringerMode)
            is GestureAction.RingerRing ->
                VolumeControlHelper.applyRingerTarget(context, RingerMode.RING, action.mode)
            is GestureAction.RingerVibrate ->
                VolumeControlHelper.applyRingerTarget(context, RingerMode.VIBRATE, action.mode)
            is GestureAction.RingerSilent ->
                VolumeControlHelper.applyRingerTarget(context, RingerMode.SILENT, action.mode)
            GestureAction.LockScreenAndSilenceRing -> {
                SystemGestureActions.silenceRinger(context)
                lockWithTransition(context, settings, source = "LockScreenAndSilenceRing") {
                    SlideIndexAccessibilityService.perform(GestureAction.LockScreen)
                }
            }
            GestureAction.LockScreenAndMuteAll -> {
                SystemGestureActions.muteAllVolumes(context)
                lockWithTransition(context, settings, source = "LockScreenAndMuteAll") {
                    SlideIndexAccessibilityService.perform(GestureAction.LockScreen)
                }
            }
            GestureAction.MediaPlayPause -> SystemGestureActions.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            GestureAction.MediaPrevious -> SystemGestureActions.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            GestureAction.MediaNext -> SystemGestureActions.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            is GestureAction.MediaMute -> SystemGestureActions.applyMediaMute(context, action.mode)
            GestureAction.MusicRecognition -> com.slideindex.app.util.MusicRecognitionLauncher.launch(context, settings)
            is GestureAction.AvControlCenter -> com.slideindex.app.overlay.avcenter.AvCenterOverlayWindow.show(
                context,
                com.slideindex.app.overlay.avcenter.AvCenterTab.fromIndex(action.initialTab),
            )
            GestureAction.DualRingLauncher -> com.slideindex.app.duallauncher.DualRingOverlayWindow.show(
                context = context,
                settings = settings,
                executeAction = { target ->
                    execute(target, settings)
                },
            )
            GestureAction.MasterCloak -> {
                com.slideindex.app.cloak.MasterCloakController.toggle(context)
                true
            }
            GestureAction.OpenInternetPanel -> SystemGestureActions.openNativeInternetPanel(context)
            GestureAction.OpenVolumePanel -> SystemGestureActions.openNativeVolumePanel(context)
            GestureAction.OpenVolumeSlider -> SystemGestureActions.openNativeVolumeHud(context)
            GestureAction.VolumeUp -> {
                SystemGestureActions.volumeUp(context)
                true
            }
            GestureAction.VolumeDown -> {
                SystemGestureActions.volumeDown(context)
                true
            }
            GestureAction.CurrentAppInfo -> SystemGestureActions.openCurrentAppInfo(context)
            GestureAction.ScreenOffKeepAwake -> {
                com.slideindex.app.overlay.PseudoScreenOffOverlayWindow.toggle(context)
                true
            }
            GestureAction.TouchBlock ->
                com.slideindex.app.overlay.TouchBlockOverlayWindow.toggle(context)
            GestureAction.ScreenControl ->
                com.slideindex.app.screencontrol.ScreenControlOverlay.toggle(
                    context,
                    overlayAnchorX,
                    settings.overlayBlurEnabled,
                )
            GestureAction.FloatNav ->
                com.slideindex.app.overlay.floatnav.FloatNavOverlayWindow.toggle(
                    context = context,
                    settings = settings,
                    anchorRawX = overlayAnchorX,
                    anchorRawY = overlayAnchorY,
                    side = resolvedSide,
                )
            GestureAction.ScreenDraw ->
                com.slideindex.app.screendraw.ScreenDrawOverlay.toggle(context)
            GestureAction.GalleryImageEdit ->
                com.slideindex.app.service.GalleryImageEditTrampolineActivity.launch(context)
            GestureAction.WechatScan ->
                com.slideindex.app.payqr.PayQrActionLauncher.open(
                    context,
                    com.slideindex.app.payqr.PayQrActionLauncher.PayQrAction.WECHAT_SCAN,
                )
            GestureAction.WechatPayCode ->
                com.slideindex.app.payqr.PayQrActionLauncher.open(
                    context,
                    com.slideindex.app.payqr.PayQrActionLauncher.PayQrAction.WECHAT_PAY_CODE,
                )
            GestureAction.AlipayPayCode ->
                com.slideindex.app.payqr.PayQrActionLauncher.open(
                    context,
                    com.slideindex.app.payqr.PayQrActionLauncher.PayQrAction.ALIPAY_PAY_CODE,
                )
            GestureAction.AlipayScan ->
                com.slideindex.app.payqr.PayQrActionLauncher.open(
                    context,
                    com.slideindex.app.payqr.PayQrActionLauncher.PayQrAction.ALIPAY_SCAN,
                )
            GestureAction.QrScan ->
                com.slideindex.app.quickaction.QrScanActionLauncher.open(context)
            GestureAction.QuickShare ->
                com.slideindex.app.quickaction.QuickShareActionLauncher.open(context)
            GestureAction.SelectToSpeak ->
                com.slideindex.app.quickaction.SelectToSpeakActionLauncher.open(context)
            GestureAction.PinToScreen -> {
                com.slideindex.app.overlay.PinToScreenDialog.show(context)
                true
            }
            GestureAction.PinCollage -> {
                // 收集屏幕上所有钉图的图片（按钉图顺序），作为图片源打开拼图工具。
                val pinned = com.slideindex.app.overlay.ScreenPinManager.collectPinnedImageBitmaps()
                if (pinned.isEmpty() && com.slideindex.app.widget.component.collage.PinCollagePrefs
                        .openPickerWhenNoPins(context)
                ) {
                    // 没有钉图时直接进入系统图片选择器；选完再打开拼图工具。
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.suspendForExternalUi()
                    com.slideindex.app.service.StashComposerImageTrampolineActivity.launch(context) { paths ->
                        com.slideindex.app.widget.component.ComponentFloatOverlayWindow.resumeAfterExternalUi()
                        if (paths.isNotEmpty()) {
                            CoroutineScope(Dispatchers.Default).launch {
                                val picked = com.slideindex.app.widget.component.collage
                                    .decodeCollageBitmaps(paths)
                                if (picked.isNotEmpty()) {
                                    withContext(Dispatchers.Main) {
                                        com.slideindex.app.widget.component.ComponentFloatOverlayWindow.dismiss()
                                        com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                                            context = context,
                                            componentType = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE,
                                        ) {
                                            com.slideindex.app.widget.component.collage.PhotoCollageCard(
                                                initialImages = picked,
                                                onHideHostForPicker = {
                                                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.suspendForExternalUi()
                                                },
                                                onShowHostAfterPicker = {
                                                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.resumeAfterExternalUi()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    true
                } else if (pinned.isEmpty()) {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.pin_collage_no_pins),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    true
                } else {
                    // 参数：执行后是否关闭屏幕上所有钉图（先取完图片拷贝再关，避免原图被回收）。
                    if (com.slideindex.app.widget.component.collage.PinCollagePrefs
                            .closePinsOnExecute(context)
                    ) {
                        runCatching {
                            com.slideindex.app.overlay.ScreenPinManager.dismissAll()
                        }.onFailure {
                            android.util.Log.w("PinCollage", "dismissAll pins failed", it)
                        }
                    }
                    // 已经显示着拼图工具时，show() 对同类型组件会直接早退，新的 initialImages 进不去；
                    // 先关掉旧窗，保证每次执行「钉图拼图」都拿到本次收集的图片。
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.dismiss()
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.show(
                        context = context,
                        componentType = com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE,
                    ) {
                        com.slideindex.app.widget.component.collage.PhotoCollageCard(
                            initialImages = pinned,
                            onHideHostForPicker = {
                                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.suspendForExternalUi()
                            },
                            onShowHostAfterPicker = {
                                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.resumeAfterExternalUi()
                            },
                        )
                    }
                }
            }
            GestureAction.ForegroundActivityInspector -> {
                com.slideindex.app.overlay.ForegroundActivityInspectorOverlayWindow.toggle(context)
                true
            }
            is GestureAction.SimulateKeyEvent -> SystemGestureActions.simulateKeyEvent(context, action.keyCode, action.isLongPress)
            // 通知三件套：阅读最新一条 / 小窗阅读 / 清空通知栏。
            // 目标通知与权限判断都在 MessageGestureActions 里，这里只做转交。
            GestureAction.ReadLatestMessage ->
                MessageGestureActionsAccess.get(context)?.readLatest(context, settings, smallWindow = false)
                    ?: false
            GestureAction.ReadLatestMessageInSmallWindow ->
                MessageGestureActionsAccess.get(context)?.readLatest(context, settings, smallWindow = true)
                    ?: false
            GestureAction.ClearNotifications ->
                MessageGestureActionsAccess.get(context)?.clearNotifications(context) ?: false
            GestureAction.Screenshot ->
                // 「去掉状态栏」只能自取帧：系统截屏不返回位图，没有可裁的东西。
                if (settings.screenshotTrimStatusBar) {
                    SlideIndexAccessibilityService.captureScreenshotTrimmed(context)
                } else {
                    SlideIndexAccessibilityService.perform(action)
                }
            GestureAction.LockScreen ->
                lockWithTransition(context, settings, source = "LockScreen") {
                    SlideIndexAccessibilityService.perform(action)
                }
            GestureAction.PreviousApp,
            GestureAction.OpenNotifications,
            GestureAction.OpenQuickSettings,
            GestureAction.PowerMenu,
            GestureAction.KeepScreenOn,
            GestureAction.ScrollToTop,
            GestureAction.ScrollToBottom,
            -> SlideIndexAccessibilityService.perform(action)
            GestureAction.FullscreenScreenshotPick ->
                SlideIndexAccessibilityService.pickFullscreen(
                    context,
                    settings.floatBallOcrFallbackEnabled,
                    settings.floatBallOcrModelId
                )
            GestureAction.RegionalScreenshotPick -> {
                if (!continueTouch) return false
                com.slideindex.app.overlay.RegionalPickOverlay.show(
                    context = context,
                    appSettings = settings,
                    anchorRawX = anchorRawX,
                    anchorRawY = anchorRawY,
                    continueTouch = continueTouch
                )
                true
            }
            GestureAction.SearchPanel ->
                overlayPanels.showSearchPanel(context, settings, resolvedSide)
            GestureAction.FileBrowser ->
                FileBrowserOverlayWindow.show(context, settings)
            GestureAction.VolumePanel -> VolumePanelOverlayWindow.show(context)
            GestureAction.ScreenTranslate -> {
                SlideIndexAccessibilityService.performScreenTranslate()
                true
            }
            GestureAction.Remind,
            GestureAction.Remind1m,
            GestureAction.Remind3m,
            GestureAction.Remind5m,
            GestureAction.Remind10m,
            GestureAction.Remind15m,
            -> {
                RemindDurationPickerOverlay.show(context, settings)
                true
            }
            GestureAction.UniversalCopy -> {
                SlideIndexAccessibilityService.performUniversalCopy()
                true
            }
            GestureAction.ScreenSearch -> {
                SlideIndexAccessibilityService.performScreenSearch()
                true
            }
            GestureAction.FreezerPanel -> {
                // 与暂存面板同规则：开着再触发就收起，否则打开了却关不掉（动作只调 show）。
                if (FreezerOverlayWindow.isShowing) {
                    FreezerOverlayWindow.dismiss()
                } else {
                    FreezerLaunchState.setPendingInitialTab(FreezerTab.FROZEN)
                    FreezerOverlayWindow.show(context)
                }
                true
            }
            GestureAction.Refreeze -> {
                CoroutineScope(Dispatchers.IO).launch {
                    // 按每个成员自己的意图还原（上次暂停的还它暂停），没有意图的按冰箱工作模式兜底。
                    FreezerOperations.restoreIntents(
                        context = context,
                        targets = settings.freezerAppPackages.map(AppTarget::parse),
                        fallbackPause = settings.freezerWorkMode.isPause,
                    )
                }
                true
            }
            GestureAction.SnoozeOverlays -> {
                OverlaySnoozeController.snooze(context)
                true
            }
            GestureAction.SmartScreenshot -> {
                SlideIndexAccessibilityService.performSmartScreenshot()
            }
        }
        if (executed) ToggleStateFeedback.afterExecute(context, action)
        return executed
    }

    fun launchQuickItem(
        item: QuickLauncherItem,
        settings: AppSettings,
        longPressArmed: Boolean = false,
        anchorRawX: Float? = null,
        anchorRawY: Float? = null,
        panelSide: PanelSide? = null,
    ): Boolean {
        // 蜂窝 / 轮盘 / 圆环里挑应用是直接启动、不经过 execute()，所以在这里补记触发锚点。
        FreeWindowTriggerAnchor.record(
            side = panelSide ?: side,
            rawY = anchorRawY,
            rawX = anchorRawX,
        )
        return launchHelper.launchQuickItem(item, settings, longPressArmed, anchorRawY) { action, appSettings, armed, y ->
            // 从圆环/蜂窝/面板里点开的条目同样要知道“当前在哪一侧”，否则打开的面板只能按
            // 宿主默认（左优先）落地：真机反馈右侧圆环里点快速启动器槽位，面板弹到左边。
            execute(
                action,
                appSettings,
                armed,
                anchorRawX = anchorRawX,
                anchorRawY = y,
                panelSide = panelSide,
            )
        }
    }

    fun switchToRecentTask(
        taskId: Int,
        rawIdentifier: String,
        topComponent: String,
        packageName: String,
        settings: AppSettings
    ) = launchHelper.switchToRecentTask(taskId, rawIdentifier, topComponent, packageName, settings)

    fun dispatchClickPassthrough(rawX: Float, rawY: Float, onComplete: () -> Unit = {}) {
        val handler = clickPassthroughHandler
        if (handler != null) {
            handler(rawX, rawY, onComplete)
        } else {
            InputTapUtil.dispatchTap(rawX, rawY)
            onComplete()
        }
    }

    /**
     * NFC 开关（在 IO 线程执行）：优先按「操作方式」设成目标态；切换模式沿用旧的取反逻辑。
     * 优先进程内反射，其次 Shizuku binder，最后降级系统设置页。
     */
    private fun performNfcToggle(mode: ToggleMode) {
        val outcome = when (mode) {
            ToggleMode.TOGGLE -> NfcToggleHelper.toggle(context)
            ToggleMode.ON -> NfcToggleHelper.set(context, enable = true)
            ToggleMode.OFF -> NfcToggleHelper.set(context, enable = false)
        }
        when (outcome) {
            NfcToggleHelper.Outcome.TOGGLED -> Unit
            NfcToggleHelper.Outcome.UNSUPPORTED -> NfcToggleHelper.notifyUnsupported(context)
            NfcToggleHelper.Outcome.NEEDS_SETTINGS -> NfcToggleHelper.openSettings(context)
        }
    }

    /** 蓝牙开关：无特权时降级打开蓝牙设置页（「打开 / 关闭」同样是设不成才降级）。 */
    /**
     * Root 模式下特权 shell 命令不能在主线程同步拿到结果：TaskManagerUtil 会把命令丢给特权线程并
     * 立刻返回失败（见 `runPrivilegedOpsBlocking`）。这类动作在 root 模式下改到 IO 线程执行，
     * 返回 true 表示"已派发"，与 NFC 的处理一致。
     */
    /**
     * 组合动作：按顺序执行子动作。
     *
     * 第一项立即执行，其余每项延后 180ms（避免连续打开面板/启动 Activity 互相打断）；
     * 不递归嵌套（解析和选择器都已过滤 Composite）。
     */
    /**
     * 组合动作（引用）：按 id 去组合库取步骤再执行。
     *
     * 库里的组合被删掉时按“无动作”处理（不崩、不误执行别的动作）。
     */
    private fun executeCompositeRef(
        action: GestureAction.CompositeRef,
        settings: AppSettings,
        longPressArmed: Boolean,
        anchorRawX: Float?,
        anchorRawY: Float?,
        continueTouch: Boolean,
        panelSide: PanelSide?,
        gestureTouchDownRawX: Float?,
        gestureTouchDownRawY: Float?,
        triggerCenterRawX: Float?,
        triggerCenterRawY: Float?,
    ): Boolean {
        val preset = com.slideindex.app.ui.composite.CompositeActionPresetStore
            .load(context)
            .firstOrNull { it.id == action.presetId }
        if (preset == null) {
            android.util.Log.w("ActionExecutor", "composite preset missing: ${'$'}{action.presetId}")
            return false
        }
        return executeComposite(
            action = GestureAction.Composite(preset.actions),
            settings = settings,
            longPressArmed = longPressArmed,
            anchorRawX = anchorRawX,
            anchorRawY = anchorRawY,
            continueTouch = continueTouch,
            panelSide = panelSide,
            gestureTouchDownRawX = gestureTouchDownRawX,
            gestureTouchDownRawY = gestureTouchDownRawY,
            triggerCenterRawX = triggerCenterRawX,
            triggerCenterRawY = triggerCenterRawY,
        )
    }

    private fun executeComposite(
        action: GestureAction.Composite,
        settings: AppSettings,
        longPressArmed: Boolean,
        anchorRawX: Float?,
        anchorRawY: Float?,
        continueTouch: Boolean,
        panelSide: PanelSide?,
        gestureTouchDownRawX: Float?,
        gestureTouchDownRawY: Float?,
        triggerCenterRawX: Float?,
        triggerCenterRawY: Float?,
    ): Boolean {
        val children = action.actions.filter {
            it.type != GestureActionType.NONE && it !is GestureAction.Composite
        }
        if (children.isEmpty()) return false
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var atMs = 0L
        var hasScheduledAction = false
        children.forEach { child ->
            if (child is GestureAction.Delay) {
                atMs += child.durationMs.coerceIn(0, 120_000).toLong()
                // 等待后紧接的动作不应再额外加动作间间隔。
                hasScheduledAction = false
                return@forEach
            }
            if (hasScheduledAction) atMs += 180L
            val run = Runnable {
                // 组合动作沿用触发它的那次手势几何，子动作里的快捷轮盘才能拿到触钮中心。
                execute(
                    action = child,
                    settings = settings,
                    longPressArmed = longPressArmed,
                    anchorRawX = anchorRawX,
                    anchorRawY = anchorRawY,
                    continueTouch = continueTouch,
                    panelSide = panelSide,
                    gestureTouchDownRawX = gestureTouchDownRawX,
                    gestureTouchDownRawY = gestureTouchDownRawY,
                    triggerCenterRawX = triggerCenterRawX,
                    triggerCenterRawY = triggerCenterRawY,
                )
            }
            if (atMs <= 0L) run.run() else handler.postDelayed(run, atMs)
            hasScheduledAction = true
        }
        return true
    }

    private inline fun executeRootAsync(crossinline block: () -> Unit): Boolean {
        CoroutineScope(Dispatchers.IO).launch { block() }
        return true
    }

    /** 热点：没有特权通道 / 服务版本太旧时降级打开无线设置页。 */
    private fun applyHotspotAction(mode: ToggleMode): Boolean {
        val result = QuickToolsHelper.applyHotspot(context, mode)
        if (result == null) {
            QuickToolsHelper.openHotspotSettings(context)
            return false
        }
        return result
    }

    /** 飞行模式：没有特权通道 / 命令失败时降级打开系统设置页。 */
    private fun applyAirplaneAction(mode: ToggleMode): Boolean {
        val result = QuickToolsHelper.applyAirplaneMode(context, mode)
        if (result == null) {
            QuickToolsHelper.openAirplaneModeSettings(context)
            return false
        }
        return result
    }

    /** 定位：没有特权通道 / 命令失败时降级打开系统定位设置页。 */
    private fun applyLocationAction(mode: ToggleMode): Boolean {
        val result = QuickToolsHelper.applyLocation(context, mode)
        if (result == null) {
            QuickToolsHelper.openLocationSettings(context)
            return false
        }
        return result
    }

    private fun toggleBluetoothAction(mode: ToggleMode): Boolean {
        if (QuickToolsHelper.applyBluetooth(context, mode) == null) {
            QuickToolsHelper.openBluetoothSettings(context)
            return false
        }
        return true
    }

    /**
     * 手势 / 快速启动器触发的「执行 Shell 命令」。
     *
     * 动作 payload 只有命令文本，所以先按文本回查命令面板里的条目，取用户给它设的「结果显示」；
     * 查不到（手填文本、原命令被改名或删除）就沿用旧行为：成功静默、失败 Toast。
     * 执行方式仍跟随全局权限模式，不跟命令条目走 —— 见 [ShellCommandModeResolver.currentDefault]。
     */
    private fun executeShellCommand(
        action: GestureAction.ExecuteShellCommand,
        settings: AppSettings,
    ): Boolean {
        val commandLine = action.command.trim()
        if (commandLine.isEmpty()) return false
        val saved = ShellCommandDisplayResolver.resolve(
            commandLine = commandLine,
            savedCommands = settings.shellCommands,
        )
        val label = ShellCommandResultDelivery.labelFor(
            saved = saved,
            fallback = ShellCommandResultDelivery.defaultLabel(commandLine),
        )
        val display = saved?.resultDisplay ?: ShellResultDisplay.NONE
        Thread {
            val outcome = ShellCommandRunner.execute(
                context = context,
                command = ShellCommand(
                    label = label,
                    command = commandLine,
                    // 动作没有单独的执行方式：跟随全局权限模式，
                    // 避免 1.62 之后被固定成默认的 Shizuku。
                    executionMode = ShellCommandModeResolver.currentDefault(),
                )
            )
            mainHandler.post {
                ShellCommandResultDelivery.deliver(
                    context = context,
                    label = label,
                    display = display,
                    outcome = outcome,
                )
            }
        }.start()
        return true
    }

    internal companion object {
        const val TAG = "ActionExecutor"
    }
}

/**
 * 锁屏统一入口：开了过渡动画就「先播动画、播完再锁」，关着就直接锁。
 *
 * 三个锁屏动作（纯锁屏 / 锁屏+静音 / 锁屏+静音全部）共用这一处，
 * 免得「随机样式」之类的改动要在三份复制里各改一遍。
 */
private fun lockWithTransition(
    context: Context,
    settings: AppSettings,
    source: String,
    lock: () -> Boolean,
): Boolean {
    if (!settings.screenOffAnimationEnabled) return lock()
    com.slideindex.app.overlay.LockScreenTransitionOverlay.show(
        context = context,
        style = settings.screenOffAnimationStyle,
        durationMs = settings.screenOffAnimationDurationMs.toLong(),
        source = source,
    ) { lock() }
    return true
}
