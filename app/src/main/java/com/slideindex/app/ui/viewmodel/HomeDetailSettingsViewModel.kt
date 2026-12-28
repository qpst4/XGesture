package com.slideindex.app.ui.viewmodel

import android.content.Context
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcutPinHelper
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.TriggerDesignPreset
import com.slideindex.app.gesture.TriggerRectanglePresetLogic
import com.slideindex.app.gesture.TriggerHandleDesign
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.gesture.GestureAngles
import com.slideindex.app.settings.BubbleStyle
import com.slideindex.app.settings.CapsuleStyle
import com.slideindex.app.settings.GestureHintStyle
import com.slideindex.app.settings.ExcludedAppScopes
import com.slideindex.app.settings.AppCarouselSwitcherSettings
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CircleToSearchSettings
import com.slideindex.app.settings.AndroidBackColorSource
import com.slideindex.app.settings.CornerSlotSubMenuConfig
import com.slideindex.app.settings.FreeWindowLayoutFractions
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.settings.PreviousAppMode
import com.slideindex.app.settings.TaskSwitcherCloseMode
import kotlinx.coroutines.flow.first
import com.slideindex.app.settings.KeyboardTriggerBehavior
import com.slideindex.app.settings.WaveStyle
import com.slideindex.app.settings.withAddedBottomTriggerHandle
import com.slideindex.app.settings.withAddedTopTriggerHandle
import com.slideindex.app.settings.withAddedTriggerHandlePair
import com.slideindex.app.settings.withDefaultTriggerModeSynced
import com.slideindex.app.settings.withGestureSlotsMirroredFromSide
import com.slideindex.app.settings.withRemovedTriggerHandle
import com.slideindex.app.settings.withRemovedTriggerHandleLayoutOnly
import com.slideindex.app.settings.withSlotConfigSynced
import com.slideindex.app.settings.withTriggerAlignOppositeGestures
import com.slideindex.app.settings.GestureProfile
import com.slideindex.app.settings.GestureProfileSnapshot
import com.slideindex.app.settings.extractGestureProfileSnapshot
import com.slideindex.app.settings.gestureProfileById
import com.slideindex.app.settings.materializeGestureProfile
import com.slideindex.app.settings.removeGestureProfile
import com.slideindex.app.settings.upsertGestureProfile
import com.slideindex.app.settings.withGestureProfileSnapshotApplied
import com.slideindex.app.settings.forLandscapeEditing
import com.slideindex.app.settings.forLandscapeHandleEditing
import com.slideindex.app.settings.mergeLandscapeEdits
import com.slideindex.app.ui.trigger.TriggerSettingsLandscapeSession
import com.slideindex.app.ui.feedback.UserMessageBus
import com.slideindex.app.touchtakeover.client.NativeTouchTakeoverCoordinator
import com.slideindex.app.touchtakeover.client.NativeTouchTakeoverStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.viewModelScope
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@HiltViewModel
class HomeDetailSettingsViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    userMessageBus: UserMessageBus,
    @ApplicationContext context: Context,
    private val nativeTouchTakeoverCoordinator: NativeTouchTakeoverCoordinator,
) : SettingsViewModel(settingsRepository, userMessageBus, context) {
    val nativeTouchTakeoverStatus: StateFlow<NativeTouchTakeoverStatus> =
        nativeTouchTakeoverCoordinator.status
    private val triggerDesignWriteMutex = Mutex()
    private val landscapeInitMutex = Mutex()

    /** 档内编辑串行化：每笔都是"读整份 → 改一处 → 整片写回"，并发会互相覆盖。 */
    private val gestureProfileWriteMutex = Mutex()

    private fun landscapeEditing(): Boolean = TriggerSettingsLandscapeSession.active

    private fun mergeLandscapeOptimistic(settings: AppSettings, edited: AppSettings): AppSettings =
        if (landscapeEditing()) settings.mergeLandscapeEdits(edited) else edited

    private fun landscapeWorking(settings: AppSettings): AppSettings =
        if (landscapeEditing()) settings.forLandscapeEditing() else settings

    private fun applyLandscapeOptimistic(settings: AppSettings, block: (AppSettings) -> AppSettings): AppSettings {
        val working = landscapeWorking(settings)
        val edited = block(working)
        return mergeLandscapeOptimistic(settings, edited)
    }

    /** 首次进入横屏触钮时复制竖屏配置；后台静默执行，失败时不弹 snackbar。 */
    fun ensureLandscapeTriggerHandlesInitialized() {
        viewModelScope.launch {
            landscapeInitMutex.withLock {
                settingsRepository.ensureLandscapeTriggerHandlesInitialized()
            }
        }
    }

    /** 「复制竖屏设置」：用竖屏触钮配置全量覆盖横屏；失败会弹 snackbar。 */
    fun copyPortraitToLandscape() {
        viewModelScope.launch {
            landscapeInitMutex.withLock {
                settingsRepository.copyPortraitToLandscape().onFailure {
                    userMessageBus.showError(appContext.getString(R.string.settings_save_failed))
                }
            }
        }
    }

    fun setActivityShortcuts(value: List<com.slideindex.app.activity.ActivityShortcut>) =
        launchSettingsWrite {
            settingsRepository.setActivityShortcuts(value).onSuccess {
                ActivityShortcutPinHelper.syncPinnedShortcuts(appContext, value)
            }
        }

    fun setKeyboardTriggerBehavior(behavior: KeyboardTriggerBehavior, landscape: Boolean) = launchSettingsWrite {
        if (landscape) {
            settingsRepository.setKeyboardTriggerBehaviorLandscape(behavior)
        } else {
            settingsRepository.setKeyboardTriggerBehaviorPortrait(behavior)
        }
    }

    fun setIndexHeightFraction(value: Float) = launchSettingsWrite {
        settingsRepository.setIndexHeightFraction(value)
    }

    fun setIndexVerticalPositionFraction(value: Float) = launchSettingsWrite {
        settingsRepository.setIndexVerticalPositionFraction(value)
    }

    fun setAppsPerRow(value: Int) = launchSettingsWrite {
        settingsRepository.setAppsPerRow(value)
    }

    /** 应用索引自定义项目 / 应用改名改图标：单次读改写同一 JSON，避免两个编辑互相覆盖。 */
    fun updateIndexCustomization(
        transform: (com.slideindex.app.settings.IndexCustomization) -> com.slideindex.app.settings.IndexCustomization,
    ) = launchSettingsWrite {
        val current = settingsRepository.settings.first().customIndexJson
        val next = transform(
            com.slideindex.app.settings.IndexCustomizationCodec.decode(current),
        )
        settingsRepository.setCustomIndexJson(
            com.slideindex.app.settings.IndexCustomizationCodec.encode(next),
        )
    }

    fun updateCustomWidgets(
        transform: (List<com.slideindex.app.settings.CustomWidgetConfig>) -> List<com.slideindex.app.settings.CustomWidgetConfig>,
    ) = launchSettingsWrite {
        val current = settingsRepository.settings.first().customWidgetsJson
        val next = transform(
            com.slideindex.app.settings.CustomWidgetCodec.decode(current),
        )
        settingsRepository.setCustomWidgetsJson(
            com.slideindex.app.settings.CustomWidgetCodec.encode(next),
        )
    }

    fun setPanelOpacity(value: Float) = launchSettingsWrite {
        settingsRepository.setPanelOpacity(value)
    }

    fun setTaskSwitcherPanelWidthDp(value: Int) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherPanelWidthDp(value.coerceIn(180, 340))
    }

    fun setTaskSwitcherCloseMode(mode: TaskSwitcherCloseMode) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherCloseMode(mode)
    }

    fun setTaskSwitcherOffsetXDp(value: Int) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherOffsetXDp(value)
    }

    fun setTaskSwitcherOffsetYDp(value: Int) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherOffsetYDp(value)
    }

    fun setTaskSwitcherCursorEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherCursorEnabled(enabled)
    }

    fun setTaskSwitcherCursorScale(scale: Float) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherCursorScale(scale)
    }

    fun setTaskSwitcherCursorDismissSec(seconds: Float) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherCursorDismissSec(seconds)
    }

    fun setTaskSwitcherCursorCancelSec(seconds: Float) = launchSettingsWrite {
        settingsRepository.setTaskSwitcherCursorCancelSec(seconds)
    }

    fun setPreviousAppMode(mode: PreviousAppMode) = launchSettingsWrite {
        settingsRepository.setPreviousAppMode(mode)
    }

    fun setPreviousAppSmallWindow(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setPreviousAppSmallWindow(enabled)
    }

    fun setMusicRecognitionEngine(engine: com.slideindex.app.settings.MusicRecognitionEngine) =
        launchSettingsWrite {
            settingsRepository.setMusicRecognitionEngine(engine)
        }

    fun setScreenshotTrimStatusBar(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setScreenshotTrimStatusBar(enabled)
    }

    fun setCircleToSearchSettings(settings: CircleToSearchSettings) = launchSettingsWrite {
        settingsRepository.setCircleToSearchSettings(settings)
    }

    fun setScreenOffAnimationEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setScreenOffAnimationEnabled(enabled)
    }

    fun setExpandPanelCentered(centered: Boolean) = launchSettingsWrite {
        settingsRepository.setExpandPanelCentered(centered)
    }

    fun setExpandPanelBottomMarginDp(marginDp: Int) = launchSettingsWrite {
        settingsRepository.setExpandPanelBottomMarginDp(marginDp)
    }

    fun setShowToggleStateDots(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setShowToggleStateDots(enabled)
    }

    fun setShowToggleStateToast(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setShowToggleStateToast(enabled)
    }

    fun setScreenOffAnimationStyle(style: Int) = launchSettingsWrite {
        settingsRepository.setScreenOffAnimationStyle(style)
    }

    fun setScreenOffAnimationDurationMs(durationMs: Int) = launchSettingsWrite {
        settingsRepository.setScreenOffAnimationDurationMs(durationMs)
    }

    fun setRemindPresetMinutes(minutes: List<Int>) = launchSettingsWrite {
        settingsRepository.setRemindPresetMinutes(minutes)
    }

    fun setRemindUseSystemTimer(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setRemindUseSystemTimer(enabled)
    }

    fun setHideEmptyIndexLetters(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setHideEmptyIndexLetters(enabled)
    }

    fun setDebugPerformanceMonitorEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setDebugPerformanceMonitorEnabled(enabled)
    }

    fun addHiddenApp(packageName: String) = launchSettingsWrite {
        settingsRepository.addHiddenApp(packageName)
    }

    fun removeHiddenApp(packageName: String) = launchSettingsWrite {
        settingsRepository.removeHiddenApp(packageName)
    }

    fun addPreviousAppExcludedApp(packageName: String) = launchSettingsWrite {
        settingsRepository.addPreviousAppExcludedPackage(packageName)
    }

    fun removePreviousAppExcludedApp(packageName: String) = launchSettingsWrite {
        settingsRepository.removePreviousAppExcludedPackage(packageName)
    }

    fun addAutoFillExcludedApp(packageName: String) = launchSettingsWrite {
        settingsRepository.addAutoFillExcludedPackage(packageName)
    }

    fun removeAutoFillExcludedApp(packageName: String) = launchSettingsWrite {
        settingsRepository.removeAutoFillExcludedPackage(packageName)
    }

    fun addExcludedTriggerApp(packageName: String) = launchSettingsWrite {
        settingsRepository.addExcludedTriggerApp(packageName)
    }

    fun removeExcludedTriggerApp(packageName: String) = launchSettingsWrite {
        settingsRepository.removeExcludedTriggerApp(packageName)
    }

    fun setExcludedAppSuppressTriggers(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setExcludedAppSuppressTriggers(enabled)
    }

    fun setExcludedAppSuppressCornerWheel(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setExcludedAppSuppressCornerWheel(enabled)
    }

    fun setExcludedAppSuppressFloatBall(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setExcludedAppSuppressFloatBall(enabled)
    }

    fun setExcludedAppScopes(packageName: String, scopes: ExcludedAppScopes) = launchSettingsWrite {
        settingsRepository.setExcludedAppScopes(packageName, scopes)
    }

    fun setFreeWindowEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setFreeWindowEnabled(enabled)
    }

    fun setAppLaunchPolicyId(policyId: Int) = launchSettingsWrite {
        settingsRepository.setAppLaunchPolicyId(policyId)
    }

    fun setLongPressLaunchDurationMs(durationMs: Int) = launchSettingsWrite {
        settingsRepository.setLongPressLaunchDurationMs(durationMs)
    }

    fun setFreeWindowModeId(modeId: Int) = launchSettingsWrite {
        settingsRepository.setFreeWindowModeId(modeId)
    }

    /** 「跟随触发位置」：小窗按触发侧贴边、按触发高度居中。 */
    fun setFreeWindowFollowTriggerSide(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setFreeWindowFollowTriggerSide(enabled)
    }

    fun setFreeWindowSwapExisting(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setFreeWindowSwapExisting(enabled)
    }

    /**
     * 一次性保存竖屏与横屏两套小窗尺寸位置；两套互不影响，运行时按当前显示方向取用。
     */
    fun setFreeWindowLayout(
        portrait: FreeWindowLayoutFractions,
        landscape: FreeWindowLayoutFractions,
    ) = launchSettingsWrite {
        settingsRepository.setFreeWindowLayout(portrait = portrait, landscape = landscape)
    }

    fun addBottomTriggerHandle() = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings ->
            applyLandscapeOptimistic(settings) {
                it.withAddedBottomTriggerHandle()
            }
        },
    ) {
        settingsRepository.addBottomTriggerHandle(landscapeEditing())
    }

    fun addTopTriggerHandle() = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings ->
            applyLandscapeOptimistic(settings) {
                it.withAddedTopTriggerHandle()
            }
        },
    ) {
        settingsRepository.addTopTriggerHandle(landscapeEditing())
    }

    fun addTriggerHandlePair() = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings ->
            applyLandscapeOptimistic(settings) {
                it.withAddedTriggerHandlePair()
            }
        },
    ) {
        settingsRepository.addTriggerHandlePair(landscapeEditing())
    }

    fun removeTriggerHandle(side: PanelSide, handleId: String) = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings ->
            applyLandscapeOptimistic(settings) { working ->
                if (landscapeEditing()) {
                    working.withRemovedTriggerHandle(side, handleId)
                } else {
                    settings.withRemovedTriggerHandle(side, handleId)
                }
            }
        },
    ) {
        settingsRepository.removeTriggerHandle(side, handleId, landscapeEditing())
    }

    fun setSlotConfig(
        side: PanelSide,
        trigger: GestureTriggerType,
        action: GestureAction,
        mode: GestureTriggerMode,
        handleId: String,
    ) = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings ->
            applyLandscapeOptimistic(settings) {
                // 组合手势的短滑/长滑是两档独立配置：只写目标档位，不做任何连带写入。
                it.withSlotConfigSynced(side, trigger, action, mode, handleId)
            }
        },
    ) {
        settingsRepository.setSlotConfig(
            side,
            trigger,
            action,
            mode,
            handleId,
            landscapeEditing(),
        )
    }

    fun setDefaultTriggerMode(side: PanelSide, mode: GestureTriggerMode, handleId: String) =
        launchOptimisticSettingsWrite(
            optimisticUpdate = { settings ->
                applyLandscapeOptimistic(settings) {
                    it.withDefaultTriggerModeSynced(side, mode, handleId)
                }
            },
        ) {
            settingsRepository.setDefaultTriggerMode(side, mode, handleId, landscapeEditing())
        }

    fun setTriggerAlignOppositeGestures(handleId: String, sourceSide: PanelSide, enabled: Boolean) =
        launchOptimisticSettingsWrite(
            optimisticUpdate = { settings ->
                applyLandscapeOptimistic(settings) { working ->
                    var updated = working.withTriggerAlignOppositeGestures(handleId, enabled)
                    if (enabled && sourceSide.isHorizontalEdge) {
                        updated = updated.withGestureSlotsMirroredFromSide(sourceSide, handleId)
                    }
                    updated
                }
            },
        ) {
            settingsRepository.setTriggerAlignOppositeGestures(
                handleId,
                sourceSide,
                enabled,
                landscapeEditing(),
            )
        }

    fun setShortSwipeDistanceDp(side: PanelSide, handleId: String, value: Float) = launchSettingsWrite {
        settingsRepository.setShortSwipeDistanceDp(side, handleId, value, landscapeEditing())
    }

    fun setLongSwipeDistanceDp(side: PanelSide, handleId: String, value: Float) = launchSettingsWrite {
        settingsRepository.setLongSwipeDistanceDp(side, handleId, value, landscapeEditing())
    }

    fun setSwipeHoverDurationMs(value: Int) = launchSettingsWrite {
        settingsRepository.setSwipeHoverDurationMs(value)
    }

    fun setEdgeLongPressMs(value: Int) = launchSettingsWrite {
        settingsRepository.setEdgeLongPressMs(value.coerceIn(200, 1200))
    }

    fun setTriggerDoubleTapIntervalMs(value: Int) = launchSettingsWrite {
        settingsRepository.setTriggerDoubleTapIntervalMs(value)
    }

    fun setEdgeTriggerWidthDp(side: PanelSide, value: Float) = launchSettingsWrite {
        settingsRepository.setEdgeTriggerWidthDp(side, value)
    }

    fun setTriggerEdgeWidthDp(side: PanelSide, handleId: String, value: Float) = launchSettingsWrite {
        settingsRepository.setTriggerEdgeWidthDp(side, handleId, value, landscapeEditing())
    }

    fun setTriggerVerticalRange(side: PanelSide, handleId: String, top: Float, bottom: Float) =
        launchSettingsWrite {
            settingsRepository.setTriggerVerticalRange(side, handleId, top, bottom, landscapeEditing())
        }

    fun setTriggerHandleEnabled(side: PanelSide, handleId: String, enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setTriggerHandleEnabled(side, handleId, enabled, landscapeEditing())
    }

    fun setTriggerAlignOppositeSide(handleId: String, sourceSide: PanelSide, enabled: Boolean) =
        launchSettingsWrite {
            settingsRepository.setTriggerAlignOppositeSide(
                handleId = handleId,
                sourceSide = sourceSide,
                enabled = enabled,
                landscape = landscapeEditing(),
            )
        }

    fun setTriggerAlignOppositeDesign(handleId: String, sourceSide: PanelSide, enabled: Boolean) =
        launchSettingsWrite {
            settingsRepository.setTriggerAlignOppositeDesign(
                handleId = handleId,
                sourceSide = sourceSide,
                enabled = enabled,
                landscape = landscapeEditing(),
            )
        }

    fun setInterceptSystemBackGesture(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setInterceptSystemBackGesture(enabled)
    }

    fun setTriggerLayoutPreviewEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setTriggerLayoutPreviewEnabled(enabled)
    }

    fun setTriggerPassthrough(side: PanelSide, handleId: String, enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setTriggerPassthrough(side, handleId, enabled, landscapeEditing())
    }

    fun setSystemGestureTakeoverTop(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setSystemGestureTakeoverTop(enabled)
    }

    fun setSystemGestureTakeoverSides(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setSystemGestureTakeoverSides(enabled)
    }

    fun setSystemGestureTakeoverBottom(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setSystemGestureTakeoverBottom(enabled)
    }

    fun setNativeTouchTakeoverEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setNativeTouchTakeoverEnabled(enabled)
    }

    fun setNativeTouchTakeoverTop(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setNativeTouchTakeoverTop(enabled)
    }

    fun setNativeTouchTakeoverSides(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setNativeTouchTakeoverSides(enabled)
    }

    fun setNativeTouchTakeoverBottom(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setNativeTouchTakeoverBottom(enabled)
    }

    fun setNativeTouchTakeoverDock(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setNativeTouchTakeoverDock(enabled)
    }

    fun refreshNativeTouchTakeoverStatus() {
        nativeTouchTakeoverCoordinator.refreshStatus()
    }

    fun emergencyReleaseNativeTouchTakeover() {
        nativeTouchTakeoverCoordinator.emergencyRelease()
    }

    fun setLimitMaxInterceptLength(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setLimitMaxInterceptLength(enabled)
    }

    fun setTriggerHandleDesign(side: PanelSide, handleId: String, design: TriggerHandleDesign) =
        launchRepositoryWrite {
            triggerDesignWriteMutex.withLock {
                settingsRepository.setTriggerHandleDesign(side, handleId, design, landscapeEditing())
            }
        }

    fun applyTriggerDesignPreset(side: PanelSide, handleId: String, preset: TriggerDesignPreset) =
        launchRepositoryWrite {
            triggerDesignWriteMutex.withLock {
                settingsRepository.applyTriggerDesignPreset(side, handleId, preset, landscapeEditing())
            }
        }

    suspend fun saveGestureAngles(angles: GestureAngles): Boolean =
        settingsRepository.setGestureAngles(angles)
            .onFailure {
                userMessageBus.showError(appContext.getString(R.string.settings_save_failed))
            }
            .isSuccess

    fun setGestureHintStyle(style: GestureHintStyle) = launchSettingsWrite {
        settingsRepository.setGestureHintStyle(style)
    }

    fun setGestureHintFingerOffsetDp(value: Float) = launchSettingsWrite {
        settingsRepository.setGestureHintFingerOffsetDp(value)
    }

    fun updateWaveStyle(style: WaveStyle) = launchSettingsWrite {
        settingsRepository.updateWaveStyle(style)
    }

    fun updateCapsuleStyle(style: CapsuleStyle) = launchSettingsWrite {
        settingsRepository.updateCapsuleStyle(style)
    }

    fun updateBubbleStyle(style: BubbleStyle) = launchSettingsWrite {
        settingsRepository.updateBubbleStyle(style)
    }

    fun setAndroidBackColorSource(source: AndroidBackColorSource) = launchSettingsWrite {
        settingsRepository.setAndroidBackColorSource(source)
    }

    fun setCornerGestureEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureEnabled(enabled)
    }

    fun setCornerGestureLeftEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureLeftEnabled(enabled)
    }

    fun setCornerGestureRightEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureRightEnabled(enabled)
    }

    fun setCornerGestureVerticalEdgeWidthDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureVerticalEdgeWidthDp(value)
    }

    fun setCornerGestureVerticalEdgeHeightDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureVerticalEdgeHeightDp(value)
    }

    fun setCornerGestureHorizontalEdgeWidthDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureHorizontalEdgeWidthDp(value)
    }

    fun setCornerGestureHorizontalEdgeHeightDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureHorizontalEdgeHeightDp(value)
    }

    fun setCornerGestureTriggerSlopDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureTriggerSlopDp(value)
    }

    fun setCornerGestureHideInLandscape(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureHideInLandscape(enabled)
    }

    fun setCornerGestureLandscapePreventFalseTouch(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureLandscapePreventFalseTouch(enabled)
    }

    fun setCornerGestureOverrideSystemNav(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureOverrideSystemNav(enabled)
    }

    fun setCornerGestureInnerDiameterDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureInnerDiameterDp(value)
    }

    fun setCornerGestureOffsetXDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureOffsetXDp(value)
    }

    fun setCornerGestureOffsetYDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureOffsetYDp(value)
    }

    fun setCornerGestureRingSpacingDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureRingSpacingDp(value)
    }

    fun setCornerGestureBubbleSizeDp(value: Float) = launchSettingsWrite {
        settingsRepository.setCornerGestureBubbleSizeDp(value)
    }

    fun setCornerGestureSlotIconShape(shape: PanelIconShape) = launchSettingsWrite {
        settingsRepository.setCornerGestureSlotIconShape(shape)
    }

    fun setCornerGestureWheelLayerCount(value: Int) = launchSettingsWrite {
        settingsRepository.setCornerGestureWheelLayerCount(value)
    }

    fun setCornerLayerSlotCounts(counts: List<Int>) = launchSettingsWrite {
        settingsRepository.setCornerLayerSlotCounts(counts)
    }

    fun setCornerGestureCancelOutsideWheel(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureCancelOutsideWheel(enabled)
    }

    fun setCornerGestureProgressiveLayers(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureProgressiveLayers(enabled)
    }

    fun setCornerGestureSlotHaptic(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureSlotHaptic(enabled)
    }

    fun setCornerGestureShowSelectedName(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureShowSelectedName(enabled)
    }

    fun setCornerGestureShowEditButton(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureShowEditButton(enabled)
    }

    fun setCornerGestureSelectedHintIconSizeDp(value: Int) = launchSettingsWrite {
        settingsRepository.setCornerGestureSelectedHintIconSizeDp(value)
    }

    fun setCornerGestureBackgroundStyle(style: Int) = launchSettingsWrite {
        settingsRepository.setCornerGestureBackgroundStyle(style)
    }

    fun setCornerGestureBlurDp(value: Int) = launchSettingsWrite {
        settingsRepository.setCornerGestureBlurDp(value)
    }

    fun setCornerGestureBlurWheelOnly(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureBlurWheelOnly(enabled)
    }

    fun setCornerGestureFollowGlobalMaterial(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureFollowGlobalMaterial(enabled)
    }

    fun setCornerGestureDimPercent(value: Int) = launchSettingsWrite {
        settingsRepository.setCornerGestureDimPercent(value)
    }

    fun setCornerGestureUnifiedSlots(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setCornerGestureUnifiedSlots(enabled)
    }

    fun setCornerGestureEmptySlotBehavior(
        behavior: com.slideindex.app.settings.CornerEmptySlotBehavior,
    ) = launchSettingsWrite {
        settingsRepository.setCornerGestureEmptySlotBehavior(behavior)
    }

    fun setCornerGestureInnerZoneAction(action: GestureAction) = launchSettingsWrite {
        settingsRepository.setCornerGestureInnerZoneAction(action)
    }

    fun setCornerGestureLeftSlotAction(index: Int, action: GestureAction) = launchSettingsWrite {
        settingsRepository.setCornerGestureLeftSlotAction(index, action)
    }

    fun setCornerGestureRightSlotAction(index: Int, action: GestureAction) = launchSettingsWrite {
        settingsRepository.setCornerGestureRightSlotAction(index, action)
    }

    /**
     * 空槽自动填充：用当前可启动应用的包名按顺序填入 `GestureAction.None` 槽位。
     * 不清掉已有动作；统一模式下只写左侧，由 mutator 同步右侧。
     */
    fun setCornerSlotAction(corner: String, slotIndex: Int, action: GestureAction) = launchSettingsWrite {
        val overlay = settingsRepository.overlaySettings.first()
        val unified = overlay.cornerGestureSettings.unifiedSlots
        when {
            unified -> settingsRepository.setCornerGestureLeftSlotAction(slotIndex, action)
            corner == "right" -> settingsRepository.setCornerGestureRightSlotAction(slotIndex, action)
            else -> settingsRepository.setCornerGestureLeftSlotAction(slotIndex, action)
        }
    }

    fun setCornerSlotSubMenu(corner: String, slotIndex: Int, config: CornerSlotSubMenuConfig) = launchSettingsWrite {
        val overlay = settingsRepository.overlaySettings.first()
        val unified = overlay.cornerGestureSettings.unifiedSlots
        val isLeft = unified || corner != "right"
        settingsRepository.setCornerSlotSubMenu(isLeft, slotIndex, config)
    }

    fun setFingertipRingSlotCount(count: Int) = launchSettingsWrite {
        settingsRepository.setFingertipRingSlotCount(count)
    }

    fun setFingertipRingSlotAction(index: Int, action: GestureAction) = launchSettingsWrite {
        settingsRepository.setFingertipRingSlotAction(index, action)
    }

    fun setFingertipRingOrbitRadiusPx(value: Float) = launchSettingsWrite {
        settingsRepository.setFingertipRingOrbitRadiusPx(value)
    }

    fun setFingertipRingIconSizePx(value: Float) = launchSettingsWrite {
        settingsRepository.setFingertipRingIconSizePx(value)
    }

    fun setAppCarouselSwitcherSettings(settings: AppCarouselSwitcherSettings) = launchSettingsWrite {
        settingsRepository.setAppCarouselSwitcherSettings(settings)
    }

    // 侧滑手势「按应用分档」（issue #26 v2）：一个档 = 一整套独立触钮集合。

    fun setIndependentAppGestureEnabled(enabled: Boolean) = launchSettingsWrite {
        settingsRepository.setIndependentAppGestureEnabled(enabled)
    }

    /** 新建 / 覆盖一个档（按 id 覆盖）。建档时调用方负责把当时的全局整片复制进 [profile]。 */
    fun upsertGestureProfile(profile: GestureProfile) = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings -> settings.upsertGestureProfile(profile) },
    ) {
        settingsRepository.upsertGestureProfile(profile)
    }

    /** 改名 / 增删绑定的 App（整档替换）。 */
    fun updateGestureProfile(profile: GestureProfile) = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings -> settings.upsertGestureProfile(profile) },
    ) {
        settingsRepository.updateGestureProfile(profile)
    }

    fun removeGestureProfile(id: String) = launchOptimisticSettingsWrite(
        optimisticUpdate = { settings -> settings.removeGestureProfile(id) },
    ) {
        settingsRepository.removeGestureProfile(id)
    }

    fun setGestureProfileSnapshot(id: String, snapshot: GestureProfileSnapshot) = launchSettingsWrite {
        settingsRepository.setGestureProfileSnapshot(id, snapshot)
    }

    /**
     * **档内触钮配置编辑的写入口**：把 [transform]（与全局路径同一批纯函数）作用在
     * 「全局 + 该档那一片」的副本上，再整片写回该档。
     *
     * 与全局方法的区别只有两处：读之前先 `materializeGestureProfile`，写的时候把整片快照交回档。
     * 横屏编辑态（[TriggerSettingsLandscapeSession]）的口径与全局完全一致：
     * 先把横屏字段映射到主字段、改完再 [mergeLandscapeEdits] 写回横屏字段。
     *
     * 只属于快照、且不走横屏字段映射的设置（例如键盘触发行为 / 收窄比例）请用
     * [editGestureProfileSnapshot]，不要在这里改 `gestureProfiles` 列表：提取快照读的是
     * 副本的 `edgeTrigger`，只改列表会被旧值覆盖。
     */
    fun editGestureProfile(
        profileId: String,
        optimistic: Boolean = false,
        transform: (AppSettings) -> AppSettings,
    ) {
        /** 档不存在（已被删）时返回 null：调用方原样返回设置，不做任何写入。 */
        fun nextSnapshot(settings: AppSettings): GestureProfileSnapshot? {
            if (settings.gestureProfileById(profileId) == null) return null
            val base = settings.materializeGestureProfile(profileId)
            val edited = transform(landscapeWorking(base))
            return mergeLandscapeOptimistic(base, edited).extractGestureProfileSnapshot()
        }

        val applyTo: (AppSettings) -> AppSettings = { settings ->
            nextSnapshot(settings)?.let { settings.withGestureProfileSnapshotApplied(profileId, it) }
                ?: settings
        }
        val persist: suspend () -> Result<Unit> = {
            gestureProfileWriteMutex.withLock {
                val snapshot = nextSnapshot(settingsRepository.settings.first())
                if (snapshot == null) {
                    Result.success(Unit)
                } else {
                    settingsRepository.setGestureProfileSnapshot(profileId, snapshot)
                }
            }
        }
        if (optimistic) {
            launchOptimisticSettingsWrite(optimisticUpdate = applyTo, block = persist)
        } else {
            launchSettingsWrite(block = persist)
        }
    }

    /**
     * 档内直接改快照本身（例如键盘触发行为 / 收窄比例）。
     *
     * 这类字段在快照里本来就按竖屏、横屏各存一份，直接改快照即可，不需要也不应该经过
     * [editGestureProfile] 的横屏字段映射（`forLandscapeEditing` / `mergeLandscapeEdits` 不搬运它们）。
     */
    fun editGestureProfileSnapshot(
        profileId: String,
        optimistic: Boolean = false,
        transform: (GestureProfileSnapshot) -> GestureProfileSnapshot,
    ) {
        fun applyTo(settings: AppSettings): AppSettings {
            val profile = settings.gestureProfileById(profileId) ?: return settings
            return settings.withGestureProfileSnapshotApplied(profileId, transform(profile.snapshot))
        }

        val persist: suspend () -> Result<Unit> = {
            gestureProfileWriteMutex.withLock {
                val profile = settingsRepository.settings.first().gestureProfileById(profileId)
                if (profile == null) {
                    Result.success(Unit)
                } else {
                    settingsRepository.setGestureProfileSnapshot(profileId, transform(profile.snapshot))
                }
            }
        }
        if (optimistic) {
            launchOptimisticSettingsWrite(optimisticUpdate = ::applyTo, block = persist)
        } else {
            launchSettingsWrite(block = persist)
        }
    }
}
