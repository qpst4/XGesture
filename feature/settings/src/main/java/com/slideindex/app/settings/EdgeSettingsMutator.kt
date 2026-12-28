package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.util.ServiceEnabledStore
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.GestureAngles
import com.slideindex.app.gesture.GestureRule
import com.slideindex.app.gesture.GestureRuleCodec
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.TriggerHandle
import com.slideindex.app.gesture.TriggerHandleCodec
import com.slideindex.app.gesture.TriggerHandleDesign
import com.slideindex.app.gesture.TriggerRectanglePresetLogic
import com.slideindex.app.gesture.TriggerDesignPreset
import com.slideindex.app.gesture.coerceInLimits
import com.slideindex.app.overlay.PanelSide
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EdgeSettingsMutator @Inject constructor(
  private val editor: SettingsPreferencesEditor,
  @ApplicationContext private val context: Context,
) {
    suspend fun setServiceEnabled(enabled: Boolean): Result<Unit> =
        editor.edit { it[SettingsPreferenceKeys.SERVICE_ENABLED] = enabled }
            .also { result ->
                if (result.isSuccess) {
                    ServiceEnabledStore.write(context, enabled)
                }
            }
    suspend fun setOnboardingCompleted(completed: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.ONBOARDING_COMPLETED] = completed }
    suspend fun setLeftEdgeEnabled(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.LEFT_EDGE_ENABLED] = enabled }
    suspend fun setRightEdgeEnabled(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.RIGHT_EDGE_ENABLED] = enabled }

    /** 对齐开启但左右手势槽位 desync 时，合并并写入 DataStore（已一致则 no-op）。 */
    suspend fun persistOppositeGestureSlotRepairIfNeeded(): Result<Unit> = editor.edit { prefs ->
        val current = SettingsSnapshotReader.read(prefs, context)
        if (!current.hasOppositeGestureSlotDesync()) return@edit
        val repaired = current.withRepairedOppositeGestureSlotsIfNeeded()
        prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(repaired.gestureRules)
        prefs[SettingsPreferenceKeys.LEFT_DEFAULT_TRIGGER_MODE] = repaired.leftDefaultTriggerMode.id
        prefs[SettingsPreferenceKeys.RIGHT_DEFAULT_TRIGGER_MODE] = repaired.rightDefaultTriggerMode.id
    }

    suspend fun setEdgeTriggerWidthDp(side: PanelSide, value: Float) = editor.edit { prefs ->
        val width = value.coerceIn(TriggerHandle.MIN_EDGE_WIDTH_DP, side.maxTriggerEdgeWidthDp())
        when (side) {
            PanelSide.LEFT -> prefs[SettingsPreferenceKeys.LEFT_EDGE_TRIGGER_WIDTH] = width
            PanelSide.RIGHT -> prefs[SettingsPreferenceKeys.RIGHT_EDGE_TRIGGER_WIDTH] = width
            PanelSide.BOTTOM -> prefs[SettingsPreferenceKeys.BOTTOM_EDGE_TRIGGER_WIDTH] = width
            PanelSide.TOP -> prefs[SettingsPreferenceKeys.TOP_EDGE_TRIGGER_WIDTH] = width
        }
    }

    suspend fun setTriggerEdgeWidthDp(side: PanelSide, handleId: String, value: Float, landscape: Boolean = false) =
        editTriggerHandleProfile(landscape) { current ->
            if (current.triggerHandle(side, handleId) == null) return@editTriggerHandleProfile current
            current.withUpdatedTriggerHandleEdgeWidth(side, handleId, value)
        }

    suspend fun setTriggerTopFraction(side: PanelSide, value: Float) = editor.edit { prefs ->
        val top = value.coerceIn(0.05f, 0.80f)
        when (side) {
            PanelSide.LEFT -> prefs[SettingsPreferenceKeys.LEFT_TRIGGER_TOP] = top
            PanelSide.RIGHT -> prefs[SettingsPreferenceKeys.RIGHT_TRIGGER_TOP] = top
            PanelSide.BOTTOM -> Unit
            PanelSide.TOP -> Unit
        }
    }

    suspend fun setTriggerHeightFraction(side: PanelSide, value: Float) = editor.edit { prefs ->
        val height = value.coerceIn(0.15f, 0.90f)
        when (side) {
            PanelSide.LEFT -> prefs[SettingsPreferenceKeys.LEFT_TRIGGER_HEIGHT] = height
            PanelSide.RIGHT -> prefs[SettingsPreferenceKeys.RIGHT_TRIGGER_HEIGHT] = height
            PanelSide.BOTTOM -> Unit
            PanelSide.TOP -> Unit
        }
    }

    suspend fun setTriggerVerticalRange(
        side: PanelSide,
        handleId: String,
        topFraction: Float,
        bottomFraction: Float,
        landscape: Boolean = false,
    ) = editTriggerHandleProfile(landscape) { current ->
        val minBound = 0f
        val maxBound = 1f
        var top = topFraction.coerceIn(minBound, maxBound)
        var bottom = bottomFraction.coerceIn(minBound, maxBound)
        if (bottom < top) {
            val swap = top
            top = bottom
            bottom = swap
        }
        val height = bottom - top
        val sourceHandle = current.triggerHandle(side, handleId)
        var updated = current.withUpdatedTriggerHandle(side, handleId, top, height)
        if (side.isHorizontalEdge && sourceHandle?.alignOppositeSide != false) {
            val otherSide = side.opposite()
            if (otherSide.isHorizontalEdge && updated.triggerHandle(otherSide, handleId) != null) {
                updated = updated.withUpdatedTriggerHandle(otherSide, handleId, top, height)
            }
        }
        updated
    }

    suspend fun setTriggerHandleEnabled(
        side: PanelSide,
        handleId: String,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = editTriggerHandleProfile(landscape) { current ->
        if (current.triggerHandle(side, handleId) == null) return@editTriggerHandleProfile current
        current.withUpdatedTriggerHandleEnabled(side, handleId, enabled)
    }

    suspend fun addBottomTriggerHandle(landscape: Boolean = false) =
        if (landscape) {
            editLandscapeProfile { it.withAddedBottomTriggerHandle() }
        } else {
            editTriggerHandleProfile(landscape = false, writeGestureRules = true) {
                it.withAddedBottomTriggerHandle()
            }
        }

    suspend fun addTopTriggerHandle(landscape: Boolean = false) =
        if (landscape) {
            editLandscapeProfile { it.withAddedTopTriggerHandle() }
        } else {
            editTriggerHandleProfile(landscape = false, writeGestureRules = true) {
                it.withAddedTopTriggerHandle()
            }
        }

    suspend fun addTriggerHandlePair(landscape: Boolean = false) =
        if (landscape) {
            editLandscapeProfile { it.withAddedTriggerHandlePair() }
        } else {
            editTriggerHandleProfile(landscape = false, writeGestureRules = true) {
                it.withAddedTriggerHandlePair()
            }
        }

    suspend fun removeTriggerHandle(
        side: PanelSide,
        handleId: String,
        landscape: Boolean = false,
    ) = if (landscape) {
        editLandscapeProfile { current ->
            current.withRemovedTriggerHandle(side, handleId)
        }
    } else {
        editor.edit { prefs ->
            val current = SettingsTriggerStore.readTriggerSettings(prefs)
            val updated = current.withRemovedTriggerHandle(side, handleId)
            SettingsTriggerStore.writeTriggerHandles(prefs, updated)
            prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(updated.gestureRules)
            val primary = updated.allTriggerHandles(side).firstOrNull()
            when (side) {
                PanelSide.LEFT -> primary?.let {
                    prefs[SettingsPreferenceKeys.LEFT_TRIGGER_TOP] = it.topFraction
                    prefs[SettingsPreferenceKeys.LEFT_TRIGGER_HEIGHT] = it.heightFraction
                }
                PanelSide.RIGHT -> primary?.let {
                    prefs[SettingsPreferenceKeys.RIGHT_TRIGGER_TOP] = it.topFraction
                    prefs[SettingsPreferenceKeys.RIGHT_TRIGGER_HEIGHT] = it.heightFraction
                }
                PanelSide.BOTTOM, PanelSide.TOP -> Unit
            }
        }
    }

    suspend fun ensureLandscapeTriggerHandlesInitialized() = editor.edit { prefs ->
        val current = SettingsSnapshotReader.read(prefs, context)
        val updated = when {
            !current.landscapeTriggersInitialized && !current.hasStoredLandscapeTriggerHandles() ->
                current.withLandscapeCopiedFromPortrait()
            !current.landscapeTriggersInitialized ->
                current.withLandscapeGesturesMigratedIfNeeded()
                    .withRepairedLandscapeHandleLayoutIfOverlapping()
            else -> current.withLandscapeGesturesMigratedIfNeeded()
        }
        if (updated != current) {
            SettingsTriggerStore.writeLandscapeSettings(prefs, updated)
        }
    }

    /** 用竖屏触钮页配置全量覆盖横屏；其他页面的配置保持独立。 */
    suspend fun copyPortraitToLandscape(): Result<Unit> = editor.edit { prefs ->
        val current = SettingsSnapshotReader.read(prefs, context)
        SettingsTriggerStore.writeLandscapeSettings(prefs, current.withLandscapeCopiedFromPortrait())
    }

    suspend fun setTriggerAlignOppositeSide(
        handleId: String,
        sourceSide: PanelSide,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = editTriggerHandleProfile(landscape) { current ->
        var updated = current.withTriggerAlignOppositeSide(handleId, enabled)
        if (enabled && sourceSide.isHorizontalEdge) {
            val source = updated.triggerHandle(sourceSide, handleId)
            if (source != null) {
                val otherSide = sourceSide.opposite()
                if (otherSide.isHorizontalEdge && updated.triggerHandle(otherSide, handleId) != null) {
                    updated = updated.withUpdatedTriggerHandle(
                        side = otherSide,
                        handleId = handleId,
                        topFraction = source.topFraction,
                        heightFraction = source.heightFraction,
                    )
                    updated = updated.withSyncedTriggerHandle(
                        sourceSide = sourceSide,
                        handleId = handleId,
                        handle = source,
                    )
                }
            }
        }
        updated
    }

    suspend fun setTriggerAlignOppositeDesign(
        handleId: String,
        sourceSide: PanelSide,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = editTriggerHandleProfile(landscape) { current ->
        var updated = current.withTriggerAlignOppositeDesign(handleId, enabled)
        if (enabled) {
            val source = updated.triggerHandle(sourceSide, handleId) ?: return@editTriggerHandleProfile updated
            updated = updated.withSyncedTriggerHandleDesignState(
                sourceSide = sourceSide,
                handleId = handleId,
                sourceHandle = source,
            )
        }
        updated
    }

    suspend fun setTriggerAlignOppositeGestures(
        handleId: String,
        sourceSide: PanelSide,
        enabled: Boolean,
        landscape: Boolean = false,
    ) = if (landscape) {
        editLandscapeProfile { current ->
            var updated = current.withTriggerAlignOppositeGestures(handleId, enabled)
            if (enabled && sourceSide.isHorizontalEdge) {
                updated = updated.withGestureSlotsMirroredFromSide(sourceSide, handleId)
            }
            updated
        }
    } else {
        editor.edit { prefs ->
            var current = SettingsTriggerStore.readTriggerSettings(prefs)
                .withTriggerAlignOppositeGestures(handleId, enabled)
            if (enabled && sourceSide.isHorizontalEdge) {
                current = current.withGestureSlotsMirroredFromSide(sourceSide, handleId)
            }
            SettingsTriggerStore.writeTriggerHandles(prefs, current)
            prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(current.gestureRules)
            if (enabled && sourceSide.isHorizontalEdge) {
                val resolved = current.defaultTriggerModeFor(sourceSide)
                current = current.withDefaultTriggerModeSynced(sourceSide, resolved, handleId)
                prefs[SettingsPreferenceKeys.LEFT_DEFAULT_TRIGGER_MODE] = current.leftDefaultTriggerMode.id
                prefs[SettingsPreferenceKeys.RIGHT_DEFAULT_TRIGGER_MODE] = current.rightDefaultTriggerMode.id
            }
        }
    }

    suspend fun setTriggerHandleDesign(
        side: PanelSide,
        handleId: String,
        design: TriggerHandleDesign,
        landscape: Boolean = false,
    ) = editTriggerHandleProfile(landscape) { current ->
        val sourceHandle = current.triggerHandle(side, handleId) ?: return@editTriggerHandleProfile current
        val updatedHandle = TriggerRectanglePresetLogic.updateDesign(sourceHandle, design)
        current.withSyncedTriggerHandleDesignState(
            sourceSide = side,
            handleId = handleId,
            sourceHandle = updatedHandle,
        )
    }

    suspend fun applyTriggerDesignPreset(
        side: PanelSide,
        handleId: String,
        preset: TriggerDesignPreset,
        landscape: Boolean = false,
    ) = editTriggerHandleProfile(landscape) { current ->
        val sourceHandle = current.triggerHandle(side, handleId) ?: return@editTriggerHandleProfile current
        val updatedHandle = TriggerRectanglePresetLogic.switchPreset(sourceHandle, preset)
        current.withSyncedTriggerHandleDesignState(
            sourceSide = side,
            handleId = handleId,
            sourceHandle = updatedHandle,
        )
    }

    suspend fun setInterceptSystemBackGesture(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.INTERCEPT_SYSTEM_BACK] = enabled }

    suspend fun setTriggerLayoutPreviewEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.TRIGGER_LAYOUT_PREVIEW] = enabled }

    suspend fun setTriggerPassthrough(side: PanelSide, handleId: String, enabled: Boolean, landscape: Boolean) =
        editTriggerHandleProfile(landscape) { it.withUpdatedTriggerPassthrough(side, handleId, enabled) }

    suspend fun setSystemGestureTakeoverTop(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.SYSTEM_GESTURE_TAKEOVER_TOP] = enabled }

    suspend fun setSystemGestureTakeoverSides(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.SYSTEM_GESTURE_TAKEOVER_SIDES] = enabled }

    suspend fun setSystemGestureTakeoverBottom(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.SYSTEM_GESTURE_TAKEOVER_BOTTOM] = enabled }

    suspend fun setNativeTouchTakeoverEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.NATIVE_TOUCH_TAKEOVER_ENABLED] = enabled }

    suspend fun setNativeTouchTakeoverTop(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.NATIVE_TOUCH_TAKEOVER_TOP] = enabled }

    suspend fun setNativeTouchTakeoverSides(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.NATIVE_TOUCH_TAKEOVER_SIDES] = enabled }

    suspend fun setNativeTouchTakeoverBottom(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.NATIVE_TOUCH_TAKEOVER_BOTTOM] = enabled }

    suspend fun setNativeTouchTakeoverDock(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.NATIVE_TOUCH_TAKEOVER_DOCK] = enabled }
    suspend fun setLimitMaxInterceptLength(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.LIMIT_MAX_INTERCEPT_LENGTH] = enabled }

    suspend fun setDefaultTriggerMode(
        side: PanelSide,
        mode: GestureTriggerMode,
        handleId: String = TriggerHandle.DEFAULT_ID,
        landscape: Boolean = false,
    ) = if (landscape) {
        editLandscapeProfile { current ->
            val resolved = if (mode == GestureTriggerMode.DEFAULT) GestureTriggerMode.ON_RELEASE else mode
            current.withDefaultTriggerModeSynced(side, resolved, handleId)
        }
    } else {
        editor.edit { prefs ->
            val resolved = if (mode == GestureTriggerMode.DEFAULT) GestureTriggerMode.ON_RELEASE else mode
            val current = SettingsTriggerStore.readTriggerSettings(prefs)
            val updated = current.withDefaultTriggerModeSynced(side, resolved, handleId)
            prefs[SettingsPreferenceKeys.LEFT_DEFAULT_TRIGGER_MODE] = updated.leftDefaultTriggerMode.id
            prefs[SettingsPreferenceKeys.RIGHT_DEFAULT_TRIGGER_MODE] = updated.rightDefaultTriggerMode.id
            prefs[SettingsPreferenceKeys.BOTTOM_DEFAULT_TRIGGER_MODE] = updated.bottomDefaultTriggerMode.id
            prefs[SettingsPreferenceKeys.TOP_DEFAULT_TRIGGER_MODE] = updated.topDefaultTriggerMode.id
        }
    }

    suspend fun setShortSwipeDistanceDp(
        side: PanelSide,
        handleId: String,
        value: Float,
        landscape: Boolean = false,
    ) = editor.edit { prefs ->
        SettingsTriggerStore.updateTriggerSwipeDistances(
            prefs,
            context,
            side,
            handleId,
            shortSwipeDistanceDp = value,
            landscape = landscape,
        )
    }

    suspend fun setLongSwipeDistanceDp(
        side: PanelSide,
        handleId: String,
        value: Float,
        landscape: Boolean = false,
    ) = editor.edit { prefs ->
        SettingsTriggerStore.updateTriggerSwipeDistances(
            prefs,
            context,
            side,
            handleId,
            longSwipeDistanceDp = value,
            landscape = landscape,
        )
    }

    suspend fun setGestureHintEnabled(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.GESTURE_HINT_ENABLED] = enabled }

    suspend fun setGestureHintStyle(style: GestureHintStyle) = editor.edit {
        it[SettingsPreferenceKeys.GESTURE_HINT_STYLE] = style.id
        style.toAnimationType()?.let { type ->
            val current = AnimationStyleCodec.decode(it[SettingsPreferenceKeys.ANIMATION_STYLES])
            it[SettingsPreferenceKeys.ANIMATION_STYLES] = AnimationStyleCodec.encode(current.selectType(type))
        }
    }

    suspend fun setGestureHintFingerOffsetDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.GESTURE_HINT_FINGER_OFFSET_DP] = value
    }

    suspend fun setAndroidBackColorSource(source: AndroidBackColorSource) = editor.edit {
        it[SettingsPreferenceKeys.ANDROID_BACK_COLOR_SOURCE] = source.id
    }

    suspend fun setSwipeHoverDurationMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.SWIPE_HOVER_DURATION_MS] =
            value.coerceIn(
                SwipeHoverDurationLimits.MIN_MS,
                SwipeHoverDurationLimits.MAX_MS,
            )
    }

    suspend fun setTriggerDoubleTapIntervalMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.TRIGGER_DOUBLE_TAP_INTERVAL_MS] = value.coerceIn(0, 800)
    }

    suspend fun setAnimationStyles(styles: AnimationStyles) = editor.edit {
        it[SettingsPreferenceKeys.ANIMATION_STYLES] = AnimationStyleCodec.encode(styles)
    }

    suspend fun updateWaveStyle(style: WaveStyle) = editor.edit { prefs ->
        val current = AnimationStyleCodec.decode(prefs[SettingsPreferenceKeys.ANIMATION_STYLES])
        prefs[SettingsPreferenceKeys.ANIMATION_STYLES] = AnimationStyleCodec.encode(
            current.updateStyle(AnimationStyles.TYPE_WAVE, AnimationStyleCodec.encodeWave(style)),
        )
    }

    suspend fun updateCapsuleStyle(style: CapsuleStyle) = editor.edit { prefs ->
        val current = AnimationStyleCodec.decode(prefs[SettingsPreferenceKeys.ANIMATION_STYLES])
        prefs[SettingsPreferenceKeys.ANIMATION_STYLES] = AnimationStyleCodec.encode(
            current.updateStyle(AnimationStyles.TYPE_CAPSULE, AnimationStyleCodec.encodeCapsule(style)),
        )
    }

    suspend fun updateBubbleStyle(style: BubbleStyle) = editor.edit { prefs ->
        val current = AnimationStyleCodec.decode(prefs[SettingsPreferenceKeys.ANIMATION_STYLES])
        prefs[SettingsPreferenceKeys.ANIMATION_STYLES] = AnimationStyleCodec.encode(
            current.updateStyle(AnimationStyles.TYPE_BUBBLE, AnimationStyleCodec.encodeBubble(style)),
        )
    }

    suspend fun setGestureAngles(angles: GestureAngles) = editor.edit { prefs ->
        GestureAnglesCodec.writeAngles(prefs, angles)
    }

    suspend fun setIndexHeightFraction(value: Float) = editor.edit { it[SettingsPreferenceKeys.INDEX_HEIGHT] = value }
    suspend fun setIndexVerticalPositionFraction(value: Float) =
        editor.edit { it[SettingsPreferenceKeys.INDEX_VERTICAL_POSITION] = value.coerceIn(0f, 1f) }
    suspend fun setHideEmptyIndexLetters(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.HIDE_EMPTY_INDEX_LETTERS] = enabled }
    suspend fun setAppsPerRow(value: Int) = editor.edit { it[SettingsPreferenceKeys.APPS_PER_ROW] = value.coerceIn(2, 5) }

    suspend fun setQuickLauncherColumnsPerPage(value: Int) =
        editor.edit { it[SettingsPreferenceKeys.QUICK_LAUNCHER_COLUMNS_PER_PAGE] = value.coerceIn(2, 6) }

    suspend fun setQuickLauncherRowsPerPage(value: Int) =
        editor.edit { it[SettingsPreferenceKeys.QUICK_LAUNCHER_ROWS_PER_PAGE] = value.coerceIn(2, 9) }

    suspend fun setPanelOpacity(value: Float) = editor.edit { it[SettingsPreferenceKeys.PANEL_OPACITY] = value }

    /** 任务切换器面板宽度（dp）。 */
    suspend fun setTaskSwitcherPanelWidthDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_PANEL_WIDTH_DP] = value.coerceIn(180, 340)
    }

    /** 任务切换器“X”按钮关闭模式。 */
    suspend fun setTaskSwitcherCloseMode(mode: TaskSwitcherCloseMode) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_CLOSE_MODE] = mode.id
    }

    /** 任务切换器固定水平偏移（dp，-100..100）。 */
    suspend fun setTaskSwitcherOffsetXDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_OFFSET_X_DP] =
            TaskSwitcherSettingsLimits.coerceOffsetDp(value)
    }

    /** 任务切换器固定垂直偏移（dp，-100..100）。 */
    suspend fun setTaskSwitcherOffsetYDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_OFFSET_Y_DP] =
            TaskSwitcherSettingsLimits.coerceOffsetDp(value)
    }

    /** 任务切换器触控光标开关。 */
    suspend fun setTaskSwitcherCursorEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_CURSOR_ENABLED] = enabled
    }

    /** 触控光标放大比例（1.0–5.0，步长 0.1）。 */
    suspend fun setTaskSwitcherCursorScale(scale: Float) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_CURSOR_SCALE] =
            TaskSwitcherSettingsLimits.coerceCursorScale(scale)
    }

    /** 光标处在收起侧多久后收起面板（秒，0–1.5，步长 0.1）。 */
    suspend fun setTaskSwitcherCursorDismissSec(seconds: Float) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_CURSOR_DISMISS_SEC] =
            TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(seconds)
    }

    /** 光标超出面板其余外侧多久后隐藏光标（秒，0–1.5，步长 0.1）。 */
    suspend fun setTaskSwitcherCursorCancelSec(seconds: Float) = editor.edit {
        it[SettingsPreferenceKeys.TASK_SWITCHER_CURSOR_CANCEL_SEC] =
            TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(seconds)
    }

    /** 「上一个应用程序」动作的切换方式（任务级切换 / 重新打开）。 */
    suspend fun setPreviousAppMode(mode: PreviousAppMode) = editor.edit {
        it[SettingsPreferenceKeys.PREVIOUS_APP_MODE] = mode.id
    }

    /** 「上一个应用程序」动作是否以小窗打开。 */
    suspend fun setPreviousAppSmallWindow(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.PREVIOUS_APP_SMALL_WINDOW] = enabled
    }

    /** 「音乐识别」动作的识别方式。 */
    suspend fun setMusicRecognitionEngine(engine: MusicRecognitionEngine) = editor.edit {
        it[SettingsPreferenceKeys.MUSIC_RECOGNITION_ENGINE] = engine.id
    }

    /** 「截屏」动作：自取帧保存时是否裁掉状态栏。 */
    suspend fun setScreenshotTrimStatusBar(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SCREENSHOT_TRIM_STATUS_BAR] = enabled
    }

    /** 即圈即搜（MiCTS）设置：整份规范化后写入主设置 DataStore。 */
    suspend fun setCircleToSearchSettings(settings: CircleToSearchSettings) = editor.edit { prefs ->
        val normalized = settings.normalized()
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_DEFAULT_TRIGGER_DELAY_MS] =
            normalized.defaultTriggerDelayMs
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_TILE_TRIGGER_DELAY_MS] =
            normalized.tileTriggerDelayMs
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_VIBRATE] = normalized.vibrate
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_ASYNC_TRIGGER] = normalized.asyncTrigger
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_TRIGGER_SERVICE] =
            normalized.triggerService.ordinal
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_GESTURE_TRIGGER] =
            normalized.triggerByLongPressGesture
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_HOME_TRIGGER] =
            normalized.triggerByLongPressHome
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_DEVICE_SPOOF] = normalized.deviceSpoof
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_SPOOF_MANUFACTURER] =
            normalized.spoofManufacturer
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_SPOOF_BRAND] = normalized.spoofBrand
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_SPOOF_MODEL] = normalized.spoofModel
        prefs[SettingsPreferenceKeys.CIRCLE_TO_SEARCH_SPOOF_DEVICE] = normalized.spoofDevice
    }

    /** 「锁屏」动作：锁屏前是否先播 3 秒收暗过渡动画。 */
    suspend fun setScreenOffAnimationEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SCREEN_OFF_ANIMATION_ENABLED] = enabled
    }

    /** 锁屏过渡动画样式；取值范围见 [ScreenOffAnimationStyles]。 */
    suspend fun setScreenOffAnimationStyle(style: Int) = editor.edit {
        it[SettingsPreferenceKeys.SCREEN_OFF_ANIMATION_STYLE] =
            ScreenOffAnimationStyles.coercePersisted(style)
    }

    /** 锁屏过渡动画时长（1–3 秒）。 */
    suspend fun setScreenOffAnimationDurationMs(durationMs: Int) = editor.edit {
        it[SettingsPreferenceKeys.SCREEN_OFF_ANIMATION_DURATION_MS] = durationMs.coerceIn(1000, 3000)
    }

    /** 「N 分钟后闹钟提醒」的自定义预设（分钟）。 */
    suspend fun setRemindPresetMinutes(minutes: List<Int>) = editor.edit {
        it[SettingsPreferenceKeys.REMIND_PRESET_MINUTES] = RemindPresets.encode(minutes)
    }

    /** 「N 分钟后闹钟提醒」：是否改为拉起系统自带倒计时。 */
    suspend fun setRemindUseSystemTimer(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.REMIND_USE_SYSTEM_TIMER] = enabled
    }

    /** 触钮长按判定时长（毫秒）。 */
    suspend fun setEdgeLongPressMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.EDGE_LONG_PRESS_MS] = value.coerceIn(200, 1200)
    }

    /** 悬浮球距边缘距离（dp，负值 = 往屏幕外挪）。真实上下限由读取时按屏幕宽度夹取。 */
    suspend fun setFloatBallEdgeInsetDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_EDGE_INSET_DP] =
            value.coerceIn(
                FloatBallPositionFractions.MIN_EDGE_INSET_DP,
                FloatBallPositionFractions.MAX_EDGE_INSET_DP,
            )
    }
    suspend fun setHapticEnabled(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.HAPTIC_ENABLED] = enabled }
    suspend fun setHideFromRecents(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.HIDE_FROM_RECENTS] = enabled }
    suspend fun setPredictiveBackEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.PREDICTIVE_BACK_ENABLED] = enabled }

    suspend fun setAppUiLanguage(language: AppUiLanguage) =
        editor.edit { it[SettingsPreferenceKeys.APP_UI_LANGUAGE_TAG] = language.toStorageTag() }

    suspend fun setSwipeDismissEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.SWIPE_DISMISS_ENABLED] = enabled }

    suspend fun setPageTransitionStyle(style: PageTransitionStyle) =
        editor.edit { it[SettingsPreferenceKeys.PAGE_TRANSITION_STYLE] = style.id }

    suspend fun setAccessibilityKeepAliveEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.ACCESSIBILITY_KEEP_ALIVE] = enabled }

    suspend fun setHapticStrengthLevel(level: Int) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_STRENGTH] = level.coerceIn(
            HapticStrength.LIGHT.level,
            HapticStrength.STRONG.level,
        )
    }

    suspend fun setHapticGestureTriggerEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_GESTURE_TRIGGER_ENABLED] = enabled
    }

    suspend fun setHapticLongThresholdEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_LONG_THRESHOLD_ENABLED] = enabled
    }

    suspend fun setHapticShortThresholdEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_SHORT_THRESHOLD_ENABLED] = enabled
    }

    suspend fun setHapticCompoundTurnEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_COMPOUND_TURN_ENABLED] = enabled
    }

    suspend fun setHapticReturnSwipeEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_RETURN_SWIPE_ENABLED] = enabled
    }

    suspend fun setHapticHoverEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_HOVER_ENABLED] = enabled
    }

    suspend fun setHapticLongPressEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_LONG_PRESS_ENABLED] = enabled
    }

    suspend fun setHapticSlotLetterEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_SLOT_LETTER_ENABLED] = enabled
    }

    suspend fun setHapticSlotAppEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_SLOT_APP_ENABLED] = enabled
    }

    suspend fun setHapticActionConfirmEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_ACTION_CONFIRM_ENABLED] = enabled
    }

    suspend fun setHapticSlotSelectionEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_SLOT_SELECTION_ENABLED] = enabled
    }

    suspend fun setHapticConfirmLaunchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.HAPTIC_CONFIRM_LAUNCH_ENABLED] = enabled
    }

    suspend fun addHiddenApp(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.HIDDEN_APP_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        current.add(packageName)
        it[SettingsPreferenceKeys.HIDDEN_APP_PACKAGES] = current
    }

    suspend fun removeHiddenApp(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.HIDDEN_APP_PACKAGES]?.toMutableSet() ?: return@edit
        current.remove(packageName)
        it[SettingsPreferenceKeys.HIDDEN_APP_PACKAGES] = current
    }

    suspend fun setFreezerAppPackages(packages: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.FREEZER_APP_PACKAGES] = packages
    }

    suspend fun addFreezerApp(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.FREEZER_APP_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        current.add(packageName)
        it[SettingsPreferenceKeys.FREEZER_APP_PACKAGES] = current
        val excluded = it[SettingsPreferenceKeys.FREEZER_BOOTSTRAP_EXCLUDED_PACKAGES]?.toMutableSet()
            ?: mutableSetOf()
        excluded.remove(packageName)
        it[SettingsPreferenceKeys.FREEZER_BOOTSTRAP_EXCLUDED_PACKAGES] = excluded
    }

    suspend fun removeFreezerApp(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.FREEZER_APP_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        current.remove(packageName)
        it[SettingsPreferenceKeys.FREEZER_APP_PACKAGES] = current
        val excluded = it[SettingsPreferenceKeys.FREEZER_BOOTSTRAP_EXCLUDED_PACKAGES]?.toMutableSet()
            ?: mutableSetOf()
        excluded.add(packageName)
        it[SettingsPreferenceKeys.FREEZER_BOOTSTRAP_EXCLUDED_PACKAGES] = excluded
        // 不在列表里就不该留意图，否则重新加入时会带着上一次的旧档位。
        writeFreezerAppIntents(it, readFreezerAppIntents(it) - packageName)
    }

    /** 记下某个成员这次被设成冻结还是暂停；[intent] 为 null 表示清掉它的意图。 */
    suspend fun setFreezerAppIntent(packageName: String, intent: FreezerAppIntent?) = editor.edit {
        val current = readFreezerAppIntents(it).toMutableMap()
        if (intent == null) {
            current.remove(packageName)
        } else {
            current[packageName] = intent
        }
        writeFreezerAppIntents(it, current)
    }

    suspend fun clearFreezerAppIntents(packageNames: Set<String>) = editor.edit {
        if (packageNames.isEmpty()) return@edit
        writeFreezerAppIntents(it, readFreezerAppIntents(it) - packageNames)
    }

    private fun readFreezerAppIntents(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
    ): Map<String, FreezerAppIntent> =
        FreezerAppIntentCodec.decode(prefs[SettingsPreferenceKeys.FREEZER_APP_INTENTS])

    private fun writeFreezerAppIntents(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        intents: Map<String, FreezerAppIntent>,
    ) {
        if (intents.isEmpty()) {
            prefs.remove(SettingsPreferenceKeys.FREEZER_APP_INTENTS)
        } else {
            prefs[SettingsPreferenceKeys.FREEZER_APP_INTENTS] = FreezerAppIntentCodec.encode(intents)
        }
    }

    suspend fun setFreezerShowInLauncher(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FREEZER_SHOW_IN_LAUNCHER] = enabled
    }

    suspend fun setFreezerWorkMode(modeId: Int) = editor.edit {
        it[SettingsPreferenceKeys.FREEZER_WORK_MODE] = modeId
    }

    suspend fun setFreezerShowSystemApps(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FREEZER_SHOW_SYSTEM_APPS] = enabled
    }

    suspend fun setExpandPanelSlotAction(index: Int, action: com.slideindex.app.gesture.GestureAction?) = editor.edit {
        val current = readExpandPanelSlotActions(it).toMutableList()
        // index == size：追加新槽位（放开 8 个上限）；越界仍拒绝。
        if (index < 0 || index > current.size) return@edit
        if (index == current.size) current.add(null)
        current[index] = action?.takeUnless { it is com.slideindex.app.gesture.GestureAction.None }
        it[SettingsPreferenceKeys.EXPAND_PANEL_SHORTCUTS] =
            com.slideindex.app.launcher.ExpandPanelSlotCodec.encode(current)
    }

    /** 退出编辑态时收掉末尾空槽（中间空槽保留作占位）；至少留 [minKeep] 格，面板不会塌没。 */
    suspend fun trimExpandPanelTrailingEmptySlots(minKeep: Int = 4) = editor.edit {
        val current = readExpandPanelSlotActions(it).toMutableList()
        while (current.size > minKeep && current.last() == null) {
            current.removeAt(current.size - 1)
        }
        it[SettingsPreferenceKeys.EXPAND_PANEL_SHORTCUTS] =
            com.slideindex.app.launcher.ExpandPanelSlotCodec.encode(current)
    }

    private fun readExpandPanelSlotActions(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
    ): List<com.slideindex.app.gesture.GestureAction?> =
        com.slideindex.app.launcher.ExpandPanelSlotCodec.decode(
            prefs[SettingsPreferenceKeys.EXPAND_PANEL_SHORTCUTS],
        )

    suspend fun addPreviousAppExcludedPackage(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.PREVIOUS_APP_EXCLUDED_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        current.add(packageName)
        it[SettingsPreferenceKeys.PREVIOUS_APP_EXCLUDED_PACKAGES] = current
    }

    suspend fun removePreviousAppExcludedPackage(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.PREVIOUS_APP_EXCLUDED_PACKAGES]?.toMutableSet() ?: return@edit
        current.remove(packageName)
        it[SettingsPreferenceKeys.PREVIOUS_APP_EXCLUDED_PACKAGES] = current
    }

    suspend fun addAutoFillExcludedPackage(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.AUTO_FILL_EXCLUDED_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        current.add(packageName)
        it[SettingsPreferenceKeys.AUTO_FILL_EXCLUDED_PACKAGES] = current
    }

    suspend fun removeAutoFillExcludedPackage(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.AUTO_FILL_EXCLUDED_PACKAGES]?.toMutableSet() ?: return@edit
        current.remove(packageName)
        it[SettingsPreferenceKeys.AUTO_FILL_EXCLUDED_PACKAGES] = current
    }

    suspend fun addExcludedTriggerApp(packageName: String) = editor.edit { prefs ->
        val defaults = readExcludedAppDefaultScopes(prefs)
        val current = ExcludedAppScopesCodec.decode(prefs[SettingsPreferenceKeys.EXCLUDED_APP_SCOPES]).toMutableMap()
        current[packageName] = defaults
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_SCOPES] = ExcludedAppScopesCodec.encode(current)
        prefs[SettingsPreferenceKeys.EXCLUDED_TRIGGER_APP_PACKAGES] = current.keys
    }

    suspend fun removeExcludedTriggerApp(packageName: String) = editor.edit { prefs ->
        val current = ExcludedAppScopesCodec.decode(prefs[SettingsPreferenceKeys.EXCLUDED_APP_SCOPES]).toMutableMap()
        if (current.remove(packageName) == null) return@edit
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_SCOPES] = ExcludedAppScopesCodec.encode(current)
        prefs[SettingsPreferenceKeys.EXCLUDED_TRIGGER_APP_PACKAGES] = current.keys
    }

    suspend fun setExcludedAppScopes(packageName: String, scopes: ExcludedAppScopes) = editor.edit { prefs ->
        val current = ExcludedAppScopesCodec.decode(prefs[SettingsPreferenceKeys.EXCLUDED_APP_SCOPES]).toMutableMap()
        if (!scopes.hasAny()) {
            current.remove(packageName)
        } else {
            current[packageName] = scopes
        }
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_SCOPES] = ExcludedAppScopesCodec.encode(current)
        prefs[SettingsPreferenceKeys.EXCLUDED_TRIGGER_APP_PACKAGES] = current.keys
    }

    suspend fun setExcludedAppDefaultScopes(scopes: ExcludedAppScopes) = editor.edit {
        it[SettingsPreferenceKeys.EXCLUDED_APP_DEFAULT_SCOPES] = encodeDefaultScopesFlagString(scopes)
    }

    suspend fun setExcludedAppDefaultSuppressTriggers(enabled: Boolean) = editor.edit { prefs ->
        val current = readExcludedAppDefaultScopes(prefs).copy(suppressTriggers = enabled)
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_DEFAULT_SCOPES] = encodeDefaultScopesFlagString(current)
    }

    suspend fun setExcludedAppDefaultSuppressCornerWheel(enabled: Boolean) = editor.edit { prefs ->
        val current = readExcludedAppDefaultScopes(prefs).copy(suppressCornerWheel = enabled)
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_DEFAULT_SCOPES] = encodeDefaultScopesFlagString(current)
    }

    suspend fun setExcludedAppDefaultSuppressFloatBall(enabled: Boolean) = editor.edit { prefs ->
        val current = readExcludedAppDefaultScopes(prefs).copy(suppressFloatBall = enabled)
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_DEFAULT_SCOPES] = encodeDefaultScopesFlagString(current)
    }

    private fun readExcludedAppDefaultScopes(prefs: androidx.datastore.preferences.core.MutablePreferences): ExcludedAppScopes {
        prefs[SettingsPreferenceKeys.EXCLUDED_APP_DEFAULT_SCOPES]?.let { value ->
            val flags = value.split(',')
            if (flags.size >= 3) {
                return ExcludedAppScopes(
                    suppressTriggers = flags[0] == "1",
                    suppressCornerWheel = flags[1] == "1",
                    suppressFloatBall = flags[2] == "1",
                    suppressMultiTouch = flags.getOrNull(3)?.let { it == "1" } ?: true,
                    suppressPhysicalKey = flags.getOrNull(4)?.let { it == "1" } ?: true,
                    suppressDock = flags.getOrNull(5)?.let { it == "1" } ?: false,
                )
            }
        }
        return ExcludedAppScopes.ALL
    }

    private fun encodeDefaultScopesFlagString(scopes: ExcludedAppScopes): String =
        listOf(
            if (scopes.suppressTriggers) "1" else "0",
            if (scopes.suppressCornerWheel) "1" else "0",
            if (scopes.suppressFloatBall) "1" else "0",
            if (scopes.suppressMultiTouch) "1" else "0",
            if (scopes.suppressPhysicalKey) "1" else "0",
            if (scopes.suppressDock) "1" else "0",
        ).joinToString(",")

    suspend fun setKeyboardTriggerBehaviorPortrait(behavior: KeyboardTriggerBehavior) = editor.edit {
        it[SettingsPreferenceKeys.KEYBOARD_TRIGGER_BEHAVIOR_PORTRAIT] = behavior.storageKey
    }

    suspend fun setKeyboardTriggerBehaviorLandscape(behavior: KeyboardTriggerBehavior) = editor.edit {
        it[SettingsPreferenceKeys.KEYBOARD_TRIGGER_BEHAVIOR_LANDSCAPE] = behavior.storageKey
    }

    suspend fun setKeyboardTriggerNarrowPercentPortrait(percent: Int) = editor.edit {
        it[SettingsPreferenceKeys.KEYBOARD_TRIGGER_NARROW_PERCENT_PORTRAIT] =
            KeyboardTriggerNarrowPercents.coerce(percent)
    }

    suspend fun setKeyboardTriggerNarrowPercentLandscape(percent: Int) = editor.edit {
        it[SettingsPreferenceKeys.KEYBOARD_TRIGGER_NARROW_PERCENT_LANDSCAPE] =
            KeyboardTriggerNarrowPercents.coerce(percent)
    }

    suspend fun setHideTriggerInLandscape(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.HIDE_TRIGGER_LANDSCAPE] = enabled }

    suspend fun setHideTriggerOnLockScreen(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.HIDE_TRIGGER_LOCK_SCREEN] = enabled }

    suspend fun setHideTriggerOnLauncher(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.HIDE_TRIGGER_LAUNCHER] = enabled }

    suspend fun upsertGestureRule(rule: GestureRule) = editor.edit { prefs ->
        val current = GestureRuleCodec.decodeAll(prefs[SettingsPreferenceKeys.GESTURE_RULES] ?: emptySet())
            .filterNot { it.id == rule.id }
        prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(current + rule)
    }

    suspend fun removeGestureRule(id: String) = editor.edit { prefs ->
        val current = GestureRuleCodec.decodeAll(prefs[SettingsPreferenceKeys.GESTURE_RULES] ?: emptySet())
            .filterNot { it.id == id }
        prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(current)
    }

    /**
     * 整体替换竖屏手势规则表。
     *
     * 存在的理由：槽位写入（[setSlotConfig] 等）只回写"它当次读到的规则"，而
     * `SettingsSnapshotReader.readGestureRules` 一旦发现该键非空就**不再合并出厂默认**。
     * 所以第一次落盘槽位之前，必须先把这张表补成"出厂默认 + 用户已有"的完整集合，
     * 否则那一笔写入会把还没落盘过的出厂手势（短滑返回、下滑索引…）一并抹掉。
     */
    suspend fun setGestureRules(rules: List<GestureRule>) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(rules)
    }

    suspend fun setSlotAction(
        side: PanelSide,
        trigger: GestureTriggerType,
        action: GestureAction,
        landscape: Boolean = false,
    ) = if (landscape) {
        editLandscapeProfile { it.withSlotActionSynced(side, trigger, action) }
    } else {
        editor.edit { prefs ->
            val current = SettingsTriggerStore.readTriggerSettings(prefs)
            val updated = current.withSlotActionSynced(side, trigger, action)
            prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(updated.gestureRules)
        }
    }

    suspend fun setSlotTriggerMode(
        side: PanelSide,
        trigger: GestureTriggerType,
        triggerMode: GestureTriggerMode,
        landscape: Boolean = false,
    ) = if (landscape) {
        editLandscapeProfile { it.withSlotTriggerModeSynced(side, trigger, triggerMode) }
    } else {
        editor.edit { prefs ->
            val current = SettingsTriggerStore.readTriggerSettings(prefs)
            val updated = current.withSlotTriggerModeSynced(side, trigger, triggerMode)
            prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(updated.gestureRules)
        }
    }

    suspend fun setSlotConfig(
        side: PanelSide,
        trigger: GestureTriggerType,
        action: GestureAction,
        triggerMode: GestureTriggerMode,
        handleId: String = TriggerHandle.DEFAULT_ID,
        landscape: Boolean = false,
    ) = if (landscape) {
        editLandscapeProfile {
            it.withSlotConfigSynced(side, trigger, action, triggerMode, handleId)
        }
    } else {
        editor.edit { prefs ->
            val current = SettingsTriggerStore.readTriggerSettings(prefs)
            val updated = current.withSlotConfigSynced(side, trigger, action, triggerMode, handleId)
            prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(updated.gestureRules)
        }
    }

    private suspend fun editLandscapeProfile(
        block: (AppSettings) -> AppSettings,
    ): Result<Unit> = editor.edit { prefs ->
        val snapshot = SettingsSnapshotReader.read(prefs, context)
        val working = snapshot.forLandscapeEditing()
        val updated = block(working)
        SettingsTriggerStore.writeLandscapeSettings(prefs, snapshot.mergeLandscapeEdits(updated))
    }

    /**
     * 编辑触钮布局。[writeGestureRules] 用于"同时改了手势规则"的入口（新增触钮会顺便给新触钮
     * 落一份出厂动作、补齐对侧时会镜像手势）：这些入口必须把 GESTURE_RULES 一并写回，
     * 否则规则只进内存、落盘丢失（横屏走 [editLandscapeProfile]，规则由
     * [SettingsTriggerStore.writeLandscapeSettings] 一并写入）。
     */
    private suspend fun editTriggerHandleProfile(
        landscape: Boolean,
        writeGestureRules: Boolean = false,
        block: (AppSettings) -> AppSettings,
    ): Result<Unit> = editor.edit { prefs ->
        val snapshot = SettingsSnapshotReader.read(prefs, context)
        val working = if (landscape) snapshot.forLandscapeHandleEditing() else snapshot
        val updated = block(working)
        if (landscape) {
            SettingsTriggerStore.writeLandscapeTriggerHandles(
                prefs,
                SettingsTriggerStore.mergeLandscapeFromEditing(snapshot, updated),
            )
        } else {
            SettingsTriggerStore.writeTriggerHandles(prefs, updated)
            if (writeGestureRules) {
                prefs[SettingsPreferenceKeys.GESTURE_RULES] = GestureRuleCodec.encodeAll(updated.gestureRules)
            }
            updated.leftTriggerHandles.firstOrNull()?.let {
                prefs[SettingsPreferenceKeys.LEFT_TRIGGER_TOP] = it.topFraction
                prefs[SettingsPreferenceKeys.LEFT_TRIGGER_HEIGHT] = it.heightFraction
            }
            updated.rightTriggerHandles.firstOrNull()?.let {
                prefs[SettingsPreferenceKeys.RIGHT_TRIGGER_TOP] = it.topFraction
                prefs[SettingsPreferenceKeys.RIGHT_TRIGGER_HEIGHT] = it.heightFraction
            }
        }
    }
}
