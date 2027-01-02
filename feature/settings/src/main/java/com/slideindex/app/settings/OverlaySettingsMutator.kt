package com.slideindex.app.settings

import androidx.datastore.preferences.core.Preferences
import com.slideindex.app.floatball.FloatBallGestureCodec
import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerMode
import com.slideindex.app.gesture.SelectedHintMetrics
import com.slideindex.app.gesture.WidgetPanelActionRefs
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandCodec
import com.slideindex.app.activity.ActivityShortcutCodec
import com.slideindex.app.widget.WidgetPanelCodec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OverlaySettingsMutator @Inject constructor(
    private val editor: SettingsPreferencesEditor,
) {
    suspend fun setThemeColor(argb: Int) = editor.edit { it[SettingsPreferenceKeys.THEME_COLOR] = argb }

    suspend fun setCmfSeedArgb(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.THEME_CMF_SEED] = argb
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.DYNAMIC_COLOR_ENABLED] = enabled }

    suspend fun setThemePaletteStyle(style: ThemePaletteStyle) = editor.edit {
        it[SettingsPreferenceKeys.THEME_PALETTE_STYLE] = style.id
    }

    suspend fun setThemeMode(mode: AppThemeMode) = editor.edit {
        it[SettingsPreferenceKeys.THEME_MODE] = mode.id
    }

    suspend fun setCustomColorEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CUSTOM_COLOR_ENABLED] = enabled
    }

    suspend fun setDarkBackgroundStyle(style: DarkBackgroundStyle) = editor.edit {
        it[SettingsPreferenceKeys.DARK_BACKGROUND_STYLE] = style.id
    }

    suspend fun setIconPlateMode(mode: IconPlateMode) = editor.edit {
        it[SettingsPreferenceKeys.ICON_PLATE_MODE] = mode.id
    }

    suspend fun setGlobalIconShape(shape: FvIconShape) = editor.edit {
        it[SettingsPreferenceKeys.GLOBAL_ICON_SHAPE] = shape.name
    }

    suspend fun setGlobalIconFillScale(scale: Float) = editor.edit {
        it[SettingsPreferenceKeys.GLOBAL_ICON_FILL_SCALE] = IconFillScaleLimits.normalize(scale)
    }

    suspend fun setShowShortcutBadge(shown: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE] = shown
    }

    suspend fun setSearchPanelIconShape(shape: PanelIconShape) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_ICON_SHAPE] = shape.name
    }

    suspend fun setQuickLauncherIconShape(shape: PanelIconShape) = editor.edit {
        it[SettingsPreferenceKeys.QUICK_LAUNCHER_ICON_SHAPE_NAME] = shape.name
    }

    suspend fun setWidgetPanelIconShape(shape: PanelIconShape) = editor.edit {
        it[SettingsPreferenceKeys.WIDGET_PANEL_ICON_SHAPE] = shape.name
    }

    suspend fun setHoneycombIconShape(shape: PanelIconShape) = editor.edit {
        it[SettingsPreferenceKeys.HONEYCOMB_ICON_SHAPE] = shape.name
    }

    suspend fun setHolographicLauncherIconShape(shape: PanelIconShape) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_ICON_SHAPE] = shape.name
    }

    suspend fun setThemeColorSpec(spec: AppColorSpec) = editor.edit {
        it[SettingsPreferenceKeys.THEME_COLOR_SPEC] = spec.id
    }

    suspend fun setBottomNavBlurRadiusDp(value: Float) = editor.edit { prefs ->
        val coerced = value.coerceIn(BottomNavBlurDefaults.MIN_RADIUS_DP, BottomNavBlurDefaults.MAX_RADIUS_DP)
        when (
            BottomNavStyle.fromId(
                prefs[SettingsPreferenceKeys.BOTTOM_NAV_STYLE] ?: BottomNavStyle.FLOATING_NAV.id,
            )
        ) {
            BottomNavStyle.CLASSIC ->
                prefs[SettingsPreferenceKeys.BOTTOM_NAV_CLASSIC_BLUR_RADIUS_DP] = coerced
            BottomNavStyle.LIQUID_GLASS ->
                prefs[SettingsPreferenceKeys.BOTTOM_NAV_LIQUID_GLASS_BLUR_RADIUS_DP] = coerced
            BottomNavStyle.FLOATING_NAV ->
                prefs[SettingsPreferenceKeys.BOTTOM_NAV_FLOATING_NAV_BLUR_RADIUS_DP] = coerced
        }
    }

    suspend fun setBottomNavStyle(style: BottomNavStyle) = editor.edit {
        it[SettingsPreferenceKeys.BOTTOM_NAV_STYLE] = style.id
    }

    suspend fun setBottomNavRailExpanded(expanded: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.BOTTOM_NAV_RAIL_EXPANDED] = expanded
    }

    suspend fun setBottomNavMode(mode: BottomNavMode) = editor.edit {
        it[SettingsPreferenceKeys.BOTTOM_NAV_MODE] = mode.id
    }

    suspend fun setBottomNavGlassEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.BOTTOM_NAV_GLASS_ENABLED] = enabled
    }

    suspend fun setTopAppBarBlurStyle(style: TopAppBarBlurStyle) = editor.edit {
        it[SettingsPreferenceKeys.TOP_APP_BAR_BLUR_STYLE] = style.id
    }

    suspend fun setUiDensityScale(scale: Float) = editor.edit {
        it[SettingsPreferenceKeys.UI_DENSITY_SCALE] = UiDensityScaleLimits.normalize(scale)
    }

    suspend fun setFreeWindowEnabled(enabled: Boolean) = editor.edit { it[SettingsPreferenceKeys.FREE_WINDOW_ENABLED] = enabled }
    suspend fun setFreeWindowModeId(id: Int) = editor.edit {
        it[SettingsPreferenceKeys.FREE_WINDOW_MODE] = FreeWindowMode.fromId(id).id
    }
    suspend fun setFreeWindowFollowTriggerSide(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FREE_WINDOW_FOLLOW_TRIGGER] = enabled
    }

    suspend fun setFreeWindowSwapExisting(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FREE_WINDOW_SWAP_EXISTING] = enabled
    }
    suspend fun setFreeWindowLayout(
        portrait: FreeWindowLayoutFractions,
        landscape: FreeWindowLayoutFractions,
    ) = editor.edit {
        it[SettingsPreferenceKeys.FREE_WINDOW_WIDTH] = FreeWindowLayoutLimits.normalizeWidth(portrait.widthFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_HEIGHT] = FreeWindowLayoutLimits.normalizeHeight(portrait.heightFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_LEFT] = FreeWindowLayoutLimits.normalizeLeft(portrait.leftFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_TOP] = FreeWindowLayoutLimits.normalizeTop(portrait.topFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_WIDTH] =
            FreeWindowLayoutLimits.normalizeWidth(landscape.widthFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_HEIGHT] =
            FreeWindowLayoutLimits.normalizeHeight(landscape.heightFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_LEFT] =
            FreeWindowLayoutLimits.normalizeLeft(landscape.leftFraction)
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_TOP] =
            FreeWindowLayoutLimits.normalizeTop(landscape.topFraction)
    }

    suspend fun setFreeWindowLayoutDp(
        portrait: FreeWindowLayoutDp,
        landscape: FreeWindowLayoutDp,
    ) = editor.edit {
        it[SettingsPreferenceKeys.FREE_WINDOW_WIDTH_DP] = portrait.widthDp
        it[SettingsPreferenceKeys.FREE_WINDOW_HEIGHT_DP] = portrait.heightDp
        it[SettingsPreferenceKeys.FREE_WINDOW_LEFT_DP] = portrait.leftDp
        it[SettingsPreferenceKeys.FREE_WINDOW_TOP_DP] = portrait.topDp
        it[SettingsPreferenceKeys.FREE_WINDOW_EDGE_MARGIN_DP] = portrait.edgeMarginDp
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_WIDTH_DP] = landscape.widthDp
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_HEIGHT_DP] = landscape.heightDp
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_LEFT_DP] = landscape.leftDp
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_TOP_DP] = landscape.topDp
        it[SettingsPreferenceKeys.FREE_WINDOW_LAND_EDGE_MARGIN_DP] = landscape.edgeMarginDp
    }
    suspend fun setAppLaunchPolicyId(id: Int) = editor.edit {
        it[SettingsPreferenceKeys.APP_LAUNCH_POLICY] = AppLaunchPolicy.fromId(id).id
    }
    suspend fun setLongPressLaunchDurationMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.LONG_PRESS_LAUNCH_DURATION] = value.coerceIn(250, 900)
    }

    suspend fun setFloatingPointerSensitivityFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_SENSITIVITY] =
            value.coerceIn(0.2f, 1f)
    }

    suspend fun setFloatingPointerJoystickDiameterPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_SIZE] = value.coerceIn(180f, 360f)
    }

    suspend fun setFloatingPointerPointerDiameterPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_POINTER_SIZE] = value.coerceIn(48f, 120f)
    }

    suspend fun setFloatingPointerDesignId(designId: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_DESIGN_ID] = designId.ifBlank { FloatingPointerDesignIds.RING }
    }

    suspend fun setFloatingPointerRingThicknessPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RING_THICKNESS] = value.coerceIn(4f, 24f)
    }

    suspend fun setFloatingPointerDotDiameterPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_DOT_DIAMETER] = value.coerceIn(2f, 24f)
    }

    suspend fun setFloatingPointerRingColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RING_COLOR] = argb
    }

    suspend fun setFloatingPointerFillColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_FILL_COLOR] = argb
    }

    suspend fun setFloatingPointerDotColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_DOT_COLOR] = argb
    }

    suspend fun setFloatingPointerClickVisualFeedbackEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CLICK_VISUAL_FEEDBACK] = enabled
    }

    suspend fun setFloatingPointerClickHapticEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CLICK_HAPTIC] = enabled
    }

    suspend fun setFloatingPointerRippleColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RIPPLE_COLOR] = argb
    }

    suspend fun setFloatingPointerTextPointerColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_POINTER_COLOR] = argb
    }

    suspend fun setFloatingPointerTextIconColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_ICON_COLOR] = argb
    }

    suspend fun setFloatingPointerTextIconBgColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_ICON_BG_COLOR] = argb
    }

    suspend fun setFloatingPointerTextBorderColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_BORDER_COLOR] = argb
    }

    suspend fun setFloatingPointerTextFillColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_FILL_COLOR] = argb
    }

    suspend fun setFloatingPointerTextBorderStyle(styleId: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_BORDER_STYLE] = styleId.coerceIn(0, 3)
    }

    suspend fun setFloatingPointerTextIconText(text: String) = editor.edit {
        // 图标里放文本/emoji，长度给 2 个字符的余量（emoji 占两位 code point）。
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_ICON_TEXT] = text.take(8)
    }

    suspend fun setFloatingPointerTextIconBackgroundEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_ICON_BG_ENABLED] = enabled
    }

    suspend fun setFloatingPointerHintStyleCustom(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HINT_STYLE_CUSTOM] = enabled
    }

    suspend fun setFloatingPointerHoverBorderColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_BORDER_COLOR] = argb
    }

    suspend fun setFloatingPointerHoverBorderStyle(styleId: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_BORDER_STYLE] = styleId.coerceIn(0, 3)
    }

    suspend fun setFloatingPointerHoverFillColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_FILL_COLOR] = argb
    }

    suspend fun setFloatingPointerCaptureBorderColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CAPTURE_BORDER_COLOR] = argb
    }

    suspend fun setFloatingPointerCaptureBorderStyle(styleId: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CAPTURE_BORDER_STYLE] = styleId.coerceIn(0, 3)
    }

    suspend fun setFloatingPointerCaptureFillColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CAPTURE_FILL_COLOR] = argb
    }

    suspend fun setFloatingPointerTextBorderFlow(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_BORDER_FLOW] = enabled
    }

    suspend fun setFloatingPointerHoverBorderFlow(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_BORDER_FLOW] = enabled
    }

    suspend fun setFloatingPointerCaptureBorderFlow(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CAPTURE_BORDER_FLOW] = enabled
    }

    suspend fun setFloatingPointerTextBorderFlowSpeed(speed: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_BORDER_FLOW_SPEED] = speed.coerceIn(1, 10)
    }

    suspend fun setFloatingPointerHoverBorderFlowSpeed(speed: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_BORDER_FLOW_SPEED] = speed.coerceIn(1, 10)
    }

    suspend fun setFloatingPointerCaptureBorderFlowSpeed(speed: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CAPTURE_BORDER_FLOW_SPEED] = speed.coerceIn(1, 10)
    }

    suspend fun setFloatingPointerTextBorderCorner(dp: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TEXT_BORDER_CORNER] = dp.coerceIn(0, 48)
    }

    suspend fun setFloatingPointerHoverBorderCorner(dp: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_BORDER_CORNER] = dp.coerceIn(0, 48)
    }

    suspend fun setFloatingPointerCaptureBorderCorner(dp: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CAPTURE_BORDER_CORNER] = dp.coerceIn(0, 48)
    }

    suspend fun setFloatingPointerRippleSizeDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RIPPLE_SIZE_DP] = value.coerceIn(40f, 200f)
    }

    suspend fun setFloatingPointerRippleDurationMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RIPPLE_DURATION_MS] = value.coerceIn(100, 1500)
    }

    suspend fun setFloatingPointerTrailType(type: FloatingPointerTrailType) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TRAIL_TYPE] = type.id
    }

    suspend fun setFloatingPointerTrailDurationMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TRAIL_DURATION] = value.coerceIn(50, 500)
    }

    suspend fun setFloatingPointerTrailColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_TRAIL_COLOR] = argb
    }

    suspend fun setFloatingPointerHideWhenJoystickReleased(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_ON_RELEASE] = enabled
    }

    suspend fun setFloatingPointerClickDistanceThresholdDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_CLICK_DISTANCE_THRESHOLD_DP] = value.coerceIn(1f, 30f)
    }

    suspend fun setFloatingPointerJoystickInnerColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_INNER_COLOR] = argb
    }

    suspend fun setFloatingPointerJoystickOuterColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_OUTER_COLOR] = argb
    }

    suspend fun setFloatingPointerJoystickGradientRadiusFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_GRADIENT] = value.coerceIn(0.5f, 1f)
    }

    suspend fun setFloatingPointerHideOnOutsideClick(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_OUTSIDE_CLICK] = enabled
    }

    suspend fun setFloatingPointerHideOnQuickSwipe(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_QUICK_SWIPE] = enabled
    }

    suspend fun setFloatingPointerHideWhenIdle(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_IDLE] = enabled
    }

    suspend fun setFloatingPointerReleaseClickAndDismiss(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RELEASE_CLICK_AND_DISMISS] = enabled
    }

    suspend fun setFloatingPointerReleaseClickKeepJoystick(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RELEASE_CLICK_KEEP_JOYSTICK] = enabled
    }

    /** 三选一模式：同时回写两个旧布尔键，保证旧读取路径也一致。 */
    suspend fun setFloatingPointerReleaseClickMode(mode: FloatingPointerReleaseClickMode) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RELEASE_CLICK_MODE] = mode.id
        it[SettingsPreferenceKeys.FLOATING_POINTER_RELEASE_CLICK_AND_DISMISS] =
            mode == FloatingPointerReleaseClickMode.CLICK_AND_DISMISS
        it[SettingsPreferenceKeys.FLOATING_POINTER_RELEASE_CLICK_KEEP_JOYSTICK] =
            mode == FloatingPointerReleaseClickMode.CLICK_KEEP
    }

    suspend fun setFloatingPointerHoverEnterSelect(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_ENTER_SELECT] = enabled
    }

    suspend fun setFloatingPointerIdleHideDelayMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_IDLE_DELAY] = value.coerceIn(1000, 10000)
    }

    suspend fun setFloatingPointerJoystickLongPressAction(action: GestureAction) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_LONG_PRESS_ACTION] = QuickLauncherItemCodec.encodeActionPayload(action)
    }

    suspend fun setFloatingPointerRadialAlwaysVisible(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_ALWAYS_VISIBLE] = enabled
    }

    suspend fun setFloatingPointerRadialLongPressMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_LONG_PRESS_MS] = value.coerceIn(200, 2000)
    }

    suspend fun setFloatingPointerRadialOuterDiameterPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_OUTER_SIZE] = value.coerceIn(240f, 720f)
    }

    suspend fun setFloatingPointerRadialInnerDiameterPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_INNER_SIZE] = value.coerceIn(80f, 480f)
    }

    suspend fun setFloatingPointerRadialOuterColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_OUTER_COLOR] = argb
    }

    suspend fun setFloatingPointerRadialInnerColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_INNER_COLOR] = argb
    }

    suspend fun setFloatingPointerRadialDividerThicknessPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_DIVIDER_SIZE] = value.coerceIn(1f, 12f)
    }

    suspend fun setFloatingPointerRadialDividerColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_DIVIDER_COLOR] = argb
    }

    suspend fun setFloatingPointerRadialIconSizeFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_ICON_SIZE] = value.coerceIn(0.2f, 0.9f)
    }

    suspend fun setFloatingPointerRadialIconColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_ICON_COLOR] = argb
    }

    suspend fun setFloatingPointerRadialSlotAction(index: Int, action: GestureAction) = editor.edit { prefs ->
        val current = FloatingPointerRadialMenuCodec.decode(prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_SLOTS] ?: emptySet())
        val updated = current.toMutableList()
        if (index in 0 until FloatingPointerRadialMenuCodec.SLOT_COUNT) {
            updated[index] = action
            prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_SLOTS] = FloatingPointerRadialMenuCodec.encode(updated)
        }
    }

    suspend fun resetFloatingPointerRadialDesignDefaults() = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_OUTER_SIZE] = 440f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_INNER_SIZE] = 192f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_OUTER_COLOR] = 0xE62B3D4F.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_INNER_COLOR] = 0xE61A1A28.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_DIVIDER_SIZE] = 4f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_DIVIDER_COLOR] = 0x22FFFFFF
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_ICON_SIZE] = 0.85f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RADIAL_ICON_COLOR] = 0xFFFFFFFF.toInt()
    }

    suspend fun setFingertipRingSlotCount(count: Int) = editor.edit { prefs ->
        val nextCount = FingertipRingCodec.effectiveSlotCount(count)
        val current = FingertipRingCodec.decode(
            prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOTS] ?: emptySet(),
            prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOT_COUNT] ?: FingertipRingCodec.DEFAULT_SLOT_COUNT,
        )
        prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOT_COUNT] = nextCount
        prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOTS] = FingertipRingCodec.encode(current, nextCount)
    }

    suspend fun setFingertipRingSlotAction(index: Int, action: GestureAction) = editor.edit { prefs ->
        val slotCount = prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOT_COUNT] ?: FingertipRingCodec.DEFAULT_SLOT_COUNT
        val current = FingertipRingCodec.decode(prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOTS] ?: emptySet(), slotCount)
        val updated = current.toMutableList()
        if (index in 0 until FingertipRingCodec.effectiveSlotCount(slotCount)) {
            updated[index] = action
            prefs[SettingsPreferenceKeys.FINGERTIP_RING_SLOTS] = FingertipRingCodec.encode(updated, slotCount)
        }
    }

    suspend fun setFingertipRingOrbitRadiusPx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FINGERTIP_RING_ORBIT_RADIUS_PX] = FingertipRingCodec.effectiveOrbitRadiusPx(value)
    }

    suspend fun setFingertipRingIconSizePx(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FINGERTIP_RING_ICON_SIZE_PX] = FingertipRingCodec.effectiveIconSizePx(value)
    }

    suspend fun resetFloatingPointerVisualDefaults() = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_POINTER_SIZE] = 100f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RING_THICKNESS] = 12f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_DOT_DIAMETER] = 15f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RING_COLOR] = 0xFFFFFFFF.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_FILL_COLOR] = 0x19000000
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_DOT_COLOR] = 0xFFFFFFFF.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_CLICK_VISUAL_FEEDBACK] = true
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_CLICK_HAPTIC] = true
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RIPPLE_COLOR] = 0xFFFD746C.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RIPPLE_SIZE_DP] = 80f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RIPPLE_DURATION_MS] = 500
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_TRAIL_TYPE] = FloatingPointerTrailType.HIGH_DETAIL.id
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_TRAIL_DURATION] = 150
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_TRAIL_COLOR] = 0x66FF5252
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_ON_RELEASE] = false
    }

    suspend fun resetFloatingPointerJoystickVisualDefaults() = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_SIZE] = 275f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_INNER_COLOR] = 0x80FFFFFF.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_OUTER_COLOR] = 0x80C0C0C0.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_GRADIENT] = 1f
    }

    suspend fun resetFloatingPointerJoystickBehaviorDefaults() = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_OUTSIDE_CLICK] = true
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_QUICK_SWIPE] = true
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_HIDE_IDLE] = true
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_IDLE_DELAY] = 3000
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_CLICK_DISTANCE_THRESHOLD_DP] = 6f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_JOYSTICK_LONG_PRESS_ACTION] = QuickLauncherItemCodec.encodeActionPayload(GestureAction.OpenFloatingPointerRadialMenu)
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_RELEASE_CLICK_AND_DISMISS] = false
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_HOVER_ENTER_SELECT] = false
    }

    suspend fun setFloatingPointerEdgeThresholdDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_THRESHOLD_DP] = value.coerceIn(5f, 160f)
    }

    suspend fun setFloatingPointerEdgePreviewSensitivity(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_PREVIEW_SENSITIVITY] = value.coerceIn(0, 5)
    }

    suspend fun setFloatingPointerEdgePreviewGlowSize(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_PREVIEW_GLOW_SIZE] = value.coerceIn(0, 7)
    }

    suspend fun setFloatingPointerEdgePreviewShowIcon(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_PREVIEW_SHOW_ICON] = enabled
    }

    suspend fun setFloatingPointerEdgeVisualSizeDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_VISUAL_SIZE_DP] = value.coerceIn(0f, 80f)
    }

    suspend fun setFloatingPointerEdgeVisualOpacity(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_VISUAL_OPACITY] = value.coerceIn(0, 100)
    }

    suspend fun setFloatingPointerEdgeVisualColor(argb: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_VISUAL_COLOR] = argb
    }

    suspend fun setFloatingPointerEdgeBarEnabled(side: FloatingPointerEdgeSide, enabled: Boolean) = editor.edit { prefs ->
        val config = FloatingPointerEdgeActionsCodec.decode(
            prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] ?: emptySet(),
        )
        val updated = config.withBar(side, config.bar(side).copy(enabled = enabled))
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] = FloatingPointerEdgeActionsCodec.encode(updated)
    }

    suspend fun setFloatingPointerEdgeBarSlotAction(
        side: FloatingPointerEdgeSide,
        slotIndex: Int,
        action: GestureAction,
    ) = editor.edit { prefs ->
        val config = FloatingPointerEdgeActionsCodec.decode(
            prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] ?: emptySet(),
        )
        val bar = config.bar(side)
        val slots = bar.layoutSlots().toMutableList()
        if (slotIndex !in slots.indices) return@edit
        slots[slotIndex] = slots[slotIndex].copy(action = action)
        val updated = config.withBar(side, bar.copy(actions = slots))
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] = FloatingPointerEdgeActionsCodec.encode(updated)
    }

    suspend fun addFloatingPointerEdgeBarSlot(side: FloatingPointerEdgeSide) = editor.edit { prefs ->
        val config = FloatingPointerEdgeActionsCodec.decode(
            prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] ?: emptySet(),
        )
        val bar = config.bar(side)
        if (bar.layoutSlots().size >= FloatingPointerEdgeActionsCodec.MAX_SLOTS_PER_EDGE) return@edit
        val updated = config.withBar(
            side,
            bar.copy(actions = bar.layoutSlots() + FloatingPointerEdgeActionSlot(GestureAction.None)),
        )
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] = FloatingPointerEdgeActionsCodec.encode(updated)
    }

    suspend fun removeFloatingPointerEdgeBarSlot(side: FloatingPointerEdgeSide, slotIndex: Int) =
        editor.edit { prefs ->
            val config = FloatingPointerEdgeActionsCodec.decode(
                prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] ?: emptySet(),
            )
            val bar = config.bar(side)
            val slots = bar.layoutSlots().toMutableList()
            if (slots.size <= 1 || slotIndex !in slots.indices) return@edit
            slots.removeAt(slotIndex)
            val updated = config.withBar(side, bar.copy(actions = slots))
            prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] = FloatingPointerEdgeActionsCodec.encode(updated)
        }

    suspend fun resetFloatingPointerEdgeDefaults() = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_THRESHOLD_DP] = 30f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_PREVIEW_SENSITIVITY] = 3
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_PREVIEW_GLOW_SIZE] = 4
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_PREVIEW_SHOW_ICON] = true
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_VISUAL_SIZE_DP] = 0f
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_VISUAL_OPACITY] = 75
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_VISUAL_COLOR] = 0xFFFD746C.toInt()
        prefs[SettingsPreferenceKeys.FLOATING_POINTER_EDGE_ACTIONS] =
            FloatingPointerEdgeActionsCodec.encode(FloatingPointerEdgeActionsCodec.defaultConfig())
    }

    suspend fun setQuickLauncherPanels(
        panels: List<com.slideindex.app.launcher.QuickLauncherPanel>,
    ) = editor.edit { prefs ->
        val previousPanels = readQuickLauncherPanelsFromPrefs(prefs)
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS] =
            com.slideindex.app.launcher.QuickLauncherPanelCodec.encodeAll(panels)
        val remainingPanels = com.slideindex.app.launcher.QuickLauncherPanelDefaults.effectivePanels(panels)
        val remainingIds = remainingPanels.map { it.id }.toSet()
        val removedIds = previousPanels.map { it.id }.filterNot { it in remainingIds }
        if (removedIds.isEmpty()) return@edit
        // 面板被删除后，手势槽位/圆环槽位/其它面板里指向它的动作要钉到存活面板上，
        // 否则运行期会静默回落到「第一个面板」，用户改面板顺序时行为还会跟着漂移。
        remapQuickLauncherPanelReferences(
            prefs = prefs,
            removedPanelIds = removedIds,
            fallbackPanelId = remainingPanels.first().id,
        )
    }

    /**
     * 把 [removedPanelIds] 指向的快速启动器动作改写到 [fallbackPanelId]。
     *
     * 动作分散在多个键里（手势规则、圆环槽位、快速启动器面板、悬浮球手势、指尖圆环、角落轮盘…），
     * 但编码格式统一，所以按字符串遍历所有已存的 String / Set<String> 值做一次改写，
     * 新增的存储位置也能自动覆盖；其它类型（数值、布尔等）不参与。
     */
    private fun remapQuickLauncherPanelReferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        removedPanelIds: List<String>,
        fallbackPanelId: String,
    ) {
        val snapshot = prefs.asMap().toMap()
        snapshot.forEach { (key, value) ->
            when (value) {
                is String -> {
                    val updated = removedPanelIds.fold(value) { acc, removedId ->
                        QuickLauncherItemCodec.remapPanelReferences(acc, removedId, fallbackPanelId)
                    }
                    if (updated != value) {
                        @Suppress("UNCHECKED_CAST")
                        prefs[key as Preferences.Key<String>] = updated
                    }
                }
                is Set<*> -> {
                    val strings = value.filterIsInstance<String>().toSet()
                    if (strings.size != value.size) return@forEach
                    val updated = removedPanelIds.fold(strings) { acc, removedId ->
                        QuickLauncherItemCodec.remapPanelReferences(acc, removedId, fallbackPanelId)
                    }
                    if (updated != strings) {
                        @Suppress("UNCHECKED_CAST")
                        prefs[key as Preferences.Key<Set<String>>] = updated
                    }
                }
                else -> Unit
            }
        }
    }

    /**
     * 一次性修复历史数据：圆环槽位里「打开快速启动器」但没指定面板的旧条目，
     * 钉到当时的第一个面板，避免以后用户增删/调整面板顺序时槽位悄悄换目标。
     *
     * 新写入已经在 [setFvRingLauncherSlot] 归一化，这里只补齐存量。
     */
    suspend fun migrateFvRingLauncherQuickLauncherPanelsOnce() = editor.edit { prefs ->
        if (prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_PANEL_REFERENCE_MIGRATED] == true) return@edit
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_PANEL_REFERENCE_MIGRATED] = true
        val panels = readQuickLauncherPanelsFromPrefs(prefs)
        listOf(
            FvRingLauncherAxis.VERTICAL to SettingsPreferenceKeys.FV_RING_LAUNCHER_SLOTS,
            FvRingLauncherAxis.HORIZONTAL to SettingsPreferenceKeys.FV_RING_LAUNCHER_HORIZONTAL_SLOTS,
        ).forEach { (axis, slotsKey) ->
            if (prefs[slotsKey].isNullOrEmpty()) return@forEach
            val current = FvRingLauncherSettings.fromPreferences(prefs, axis)
            if (current.slots.isEmpty()) return@forEach
            val normalized = current.slots.mapValues { (_, item) ->
                com.slideindex.app.launcher.QuickLauncherPanelMutator.normalizeQuickLauncherItem(item, panels)
            }
            if (normalized != current.slots) {
                FvRingLauncherSettings.writeSlotsAxis(prefs, axis, current.copy(slots = normalized))
            }
        }
    }

    suspend fun updateQuickLauncherPanelItems(
        panelId: String,
        items: List<com.slideindex.app.launcher.QuickLauncherItem>,
    ) = editor.edit { prefs ->
        val current = readQuickLauncherPanelsFromPrefs(prefs)
        val updated = com.slideindex.app.launcher.QuickLauncherPanelMutator.updatePanelItems(
            current,
            panelId,
            items,
        )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS] =
            com.slideindex.app.launcher.QuickLauncherPanelCodec.encodeAll(updated)
    }

    suspend fun setQuickLauncherItems(
        items: List<com.slideindex.app.launcher.QuickLauncherItem>,
    ) = editor.edit { prefs ->
        val panels = com.slideindex.app.launcher.QuickLauncherPanelDefaults.effectivePanels(
            readQuickLauncherPanelsFromPrefs(prefs),
        )
        val defaultId = panels.first().id
        val updated = com.slideindex.app.launcher.QuickLauncherPanelMutator.updatePanelItems(
            panels,
            defaultId,
            items,
        )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS] =
            com.slideindex.app.launcher.QuickLauncherPanelCodec.encodeAll(updated)
    }

    private fun readQuickLauncherPanelsFromPrefs(
        prefs: androidx.datastore.preferences.core.Preferences,
    ): List<com.slideindex.app.launcher.QuickLauncherPanel> {
        val encoded = com.slideindex.app.launcher.QuickLauncherPanelCodec.decodeAll(
            prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS] ?: emptySet(),
        )
        if (encoded.isNotEmpty()) return encoded
        val legacyItems = QuickLauncherItemCodec.decodeAll(prefs[SettingsPreferenceKeys.QUICK_LAUNCHER] ?: emptySet())
            .ifEmpty {
                val left = QuickLauncherItemCodec.decodeAll(prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_LEFT] ?: emptySet())
                if (left.isNotEmpty()) left else {
                    QuickLauncherItemCodec.decodeAll(prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_RIGHT] ?: emptySet())
                }
            }
        val columns = prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_COLUMNS_PER_PAGE] ?: 3
        val rows = prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_ROWS_PER_PAGE] ?: 4
        return com.slideindex.app.launcher.QuickLauncherPanelDefaults.migrateFromLegacyItems(
            items = legacyItems,
            columnsPerPage = columns,
            rowsPerPage = rows,
        )
    }

    suspend fun setHoneycombLauncherItems(
        items: List<com.slideindex.app.launcher.QuickLauncherItem>,
    ) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.HONEYCOMB_LAUNCHER] =
            com.slideindex.app.launcher.HoneycombLauncherCodec.encodeAll(items)
    }

    suspend fun setQuickWheels(wheels: List<QuickWheel>) = editor.edit { prefs ->
        QuickWheelCodec.writeToPreferences(wheels, prefs)
    }

    suspend fun setFvRingLauncherSettings(
        axis: FvRingLauncherAxis,
        settings: FvRingLauncherSettings,
    ) = editor.edit { prefs ->
        val linkAppearance = prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_APPEARANCE_AXES]
            ?: FvRingLauncherSettings.linkFlagsFromPreferences(prefs).linkAppearanceAxes
        if (linkAppearance) {
            FvRingLauncherSettings.writeAppearanceAxis(prefs, FvRingLauncherAxis.VERTICAL, settings)
            FvRingLauncherSettings.writeAppearanceAxis(prefs, FvRingLauncherAxis.HORIZONTAL, settings)
        } else {
            FvRingLauncherSettings.writeAppearanceAxis(prefs, axis, settings)
        }
    }

    suspend fun swapFvRingLauncherSlots(
        axis: FvRingLauncherAxis,
        fromIndex: Int,
        toIndex: Int,
    ) = editor.edit { prefs ->
        if (fromIndex == toIndex) return@edit
        val linkSlots = prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_SLOT_AXES]
            ?: FvRingLauncherSettings.linkFlagsFromPreferences(prefs).linkSlotAxes
        val targetAxes = if (linkSlots) {
            listOf(FvRingLauncherAxis.VERTICAL, FvRingLauncherAxis.HORIZONTAL)
        } else {
            listOf(axis)
        }
        targetAxes.forEach { targetAxis ->
            val currentSettings = FvRingLauncherSettings.fromPreferences(prefs, targetAxis)
            val current = currentSettings.slots.toMutableMap()
            val overrides = currentSettings.slotIconOverrides.toMutableMap()
            if (!current.moveFvRingLauncherSlot(fromIndex, toIndex)) return@forEach
            overrides.moveFvRingLauncherSlotIconOverride(fromIndex, toIndex)
            FvRingLauncherSettings.writeSlotsAxis(
                prefs,
                targetAxis,
                currentSettings.copy(slots = current, slotIconOverrides = overrides),
            )
        }
    }

    suspend fun setFvRingLauncherSlot(
        axis: FvRingLauncherAxis,
        index: Int,
        item: com.slideindex.app.launcher.QuickLauncherItem,
    ) = editor.edit { prefs ->
        // 「打开快速启动器」但没挑面板时，把空引用钉到当前有效面板，避免以后面板顺序变化导致漂移。
        val resolvedItem = com.slideindex.app.launcher.QuickLauncherPanelMutator.normalizeQuickLauncherItem(
            item = item,
            panels = readQuickLauncherPanelsFromPrefs(prefs),
        )
        val linkSlots = prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_SLOT_AXES]
            ?: FvRingLauncherSettings.linkFlagsFromPreferences(prefs).linkSlotAxes
        val targetAxes = if (linkSlots) {
            listOf(FvRingLauncherAxis.VERTICAL, FvRingLauncherAxis.HORIZONTAL)
        } else {
            listOf(axis)
        }
        targetAxes.forEach { targetAxis ->
            val currentSettings = FvRingLauncherSettings.fromPreferences(prefs, targetAxis)
            val current = currentSettings.slots.toMutableMap()
            val overrides = currentSettings.slotIconOverrides.toMutableMap()
            current[index] = resolvedItem
            if (resolvedItem.payload.isBlank()) {
                overrides.remove(index)
            }
            FvRingLauncherSettings.writeSlotsAxis(
                prefs,
                targetAxis,
                currentSettings.copy(slots = current, slotIconOverrides = overrides),
            )
        }
    }

    /**
     * 删除槽位绑定（= 恢复「自动填充」）：key 不存在才是未配置，
     * 只写空条目（「透明」）无法让自动填充重新接管。
     */
    suspend fun removeFvRingLauncherSlot(
        axis: FvRingLauncherAxis,
        index: Int,
    ) = editor.edit { prefs ->
        val linkSlots = prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_SLOT_AXES]
            ?: FvRingLauncherSettings.linkFlagsFromPreferences(prefs).linkSlotAxes
        val targetAxes = if (linkSlots) {
            listOf(FvRingLauncherAxis.VERTICAL, FvRingLauncherAxis.HORIZONTAL)
        } else {
            listOf(axis)
        }
        targetAxes.forEach { targetAxis ->
            val currentSettings = FvRingLauncherSettings.fromPreferences(prefs, targetAxis)
            val current = currentSettings.slots.toMutableMap()
            val overrides = currentSettings.slotIconOverrides.toMutableMap()
            current.remove(index)
            overrides.remove(index)
            FvRingLauncherSettings.writeSlotsAxis(
                prefs,
                targetAxis,
                currentSettings.copy(slots = current, slotIconOverrides = overrides),
            )
        }
    }

    suspend fun setFvRingLauncherSlotIconOverride(
        axis: FvRingLauncherAxis,
        index: Int,
        override: FvRingLauncherSlotIconOverride?,
    ) = editor.edit { prefs ->
        val linkSlots = prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_SLOT_AXES]
            ?: FvRingLauncherSettings.linkFlagsFromPreferences(prefs).linkSlotAxes
        val targetAxes = if (linkSlots) {
            listOf(FvRingLauncherAxis.VERTICAL, FvRingLauncherAxis.HORIZONTAL)
        } else {
            listOf(axis)
        }
        targetAxes.forEach { targetAxis ->
            val currentSettings = FvRingLauncherSettings.fromPreferences(prefs, targetAxis)
            val overrides = currentSettings.slotIconOverrides.toMutableMap()
            if (override == null || !override.isConfigured()) {
                overrides.remove(index)
            } else {
                overrides[index] = override
            }
            FvRingLauncherSettings.writeSlotsAxis(
                prefs,
                targetAxis,
                currentSettings.copy(slotIconOverrides = overrides),
            )
        }
    }

    suspend fun setFvRingLauncherCircleCount(
        axis: FvRingLauncherAxis,
        circleCount: Int,
    ) = editor.edit { prefs ->
        val safeCount = circleCount.coerceIn(
            FvRingLauncherSettings.MIN_CIRCLE_COUNT,
            FvRingLauncherSettings.MAX_CIRCLE_COUNT,
        )
        val linkAppearance = prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_APPEARANCE_AXES]
            ?: FvRingLauncherSettings.linkFlagsFromPreferences(prefs).linkAppearanceAxes
        val targetAxes = if (linkAppearance) {
            listOf(FvRingLauncherAxis.VERTICAL, FvRingLauncherAxis.HORIZONTAL)
        } else {
            listOf(axis)
        }
        targetAxes.forEach { targetAxis ->
            val current = FvRingLauncherSettings.fromPreferences(prefs, targetAxis)
            FvRingLauncherSettings.writeAppearanceAxis(
                prefs,
                targetAxis,
                current.copy(circleCount = safeCount),
            )
        }
    }

    suspend fun setFvRingLauncherLinkAppearanceAxes(
        enabled: Boolean,
        activeAxis: FvRingLauncherAxis,
        mergeDirection: FvRingLauncherAxisMergeDirection?,
    ) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_APPEARANCE_AXES] = enabled
        if (!enabled || mergeDirection == null) return@edit
        val source = mergeSource(prefs, activeAxis, mergeDirection)
        FvRingLauncherSettings.writeAppearanceAxis(prefs, FvRingLauncherAxis.VERTICAL, source)
        FvRingLauncherSettings.writeAppearanceAxis(prefs, FvRingLauncherAxis.HORIZONTAL, source)
    }

    suspend fun setFvRingLauncherLinkSlotAxes(
        enabled: Boolean,
        activeAxis: FvRingLauncherAxis,
        mergeDirection: FvRingLauncherAxisMergeDirection?,
    ) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_LINK_SLOT_AXES] = enabled
        if (!enabled || mergeDirection == null) return@edit
        val source = mergeSource(prefs, activeAxis, mergeDirection)
        FvRingLauncherSettings.writeSlotsAxis(prefs, FvRingLauncherAxis.VERTICAL, source)
        FvRingLauncherSettings.writeSlotsAxis(prefs, FvRingLauncherAxis.HORIZONTAL, source)
    }

    private fun mergeSource(
        prefs: Preferences,
        activeAxis: FvRingLauncherAxis,
        mergeDirection: FvRingLauncherAxisMergeDirection,
    ): FvRingLauncherSettings {
        val current = FvRingLauncherSettings.fromPreferences(prefs, activeAxis)
        val other = FvRingLauncherSettings.fromPreferences(prefs, activeAxis.other())
        return when (mergeDirection) {
            FvRingLauncherAxisMergeDirection.USE_OTHER_AXIS -> other
            FvRingLauncherAxisMergeDirection.USE_CURRENT_AXIS -> current
        }
    }

    suspend fun setQuickLauncherDisplaySettings(
        settings: QuickLauncherDisplaySettings,
    ) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_BACKGROUND_OPACITY_PERCENT] =
            settings.backgroundOpacityPercent.coerceIn(
                QuickLauncherDisplaySettings.MIN_BACKGROUND_OPACITY_PERCENT,
                QuickLauncherDisplaySettings.MAX_BACKGROUND_OPACITY_PERCENT,
            )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_ICON_SIZE_DP] =
            settings.iconSizeDp.coerceIn(
                QuickLauncherDisplaySettings.MIN_ICON_SIZE_DP,
                QuickLauncherDisplaySettings.MAX_ICON_SIZE_DP,
            )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_ICON_SPACING_DP] =
            settings.iconSpacingDp.coerceIn(
                QuickLauncherDisplaySettings.MIN_SPACING_DP,
                QuickLauncherDisplaySettings.MAX_SPACING_DP,
            )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_ROW_SPACING_DP] =
            settings.rowSpacingDp.coerceIn(
                QuickLauncherDisplaySettings.MIN_SPACING_DP,
                QuickLauncherDisplaySettings.MAX_SPACING_DP,
            )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_ICON_SHAPE] =
            QuickLauncherDisplaySettings.coerceIconShape(settings.iconShape)
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_ICON_SHAPE_NAME] = settings.panelIconShape.name
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_BLUR_RADIUS_DP] =
            settings.blurRadiusDp.coerceIn(
                QuickLauncherDisplaySettings.MIN_BLUR_RADIUS_DP,
                QuickLauncherDisplaySettings.MAX_BLUR_RADIUS_DP,
            )
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_SHOW_TOOLBAR] = settings.showToolbar
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_SHOW_LABELS] = settings.showLabels
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_MIRROR_ON_RIGHT_SIDE] = settings.mirrorOnRightSide
        prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_CYCLIC_PAGING] = settings.cyclicPaging
    }

    suspend fun setAppCarouselSwitcherSettings(settings: AppCarouselSwitcherSettings) = editor.edit { prefs ->
        AppCarouselSwitcherSettings.writeToPreferences(settings, prefs)
    }

    suspend fun setCustomIndexJson(json: String) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.CUSTOM_INDEX_JSON] = json
    }

    suspend fun setCustomWidgetsJson(json: String) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.CUSTOM_WIDGETS_JSON] = json
    }

    suspend fun setHoneycombDisplaySettings(settings: HoneycombDisplaySettings) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.HONEYCOMB_ICON_SIZE_DP] =
            settings.iconSizeDp.coerceIn(HoneycombDisplaySettings.MIN_ICON_SIZE_DP, HoneycombDisplaySettings.MAX_ICON_SIZE_DP)
        prefs[SettingsPreferenceKeys.HONEYCOMB_ICON_SHAPE] = settings.iconShape.name
        prefs[SettingsPreferenceKeys.HONEYCOMB_SPACING_DP] =
            settings.spacingDp.coerceIn(HoneycombDisplaySettings.MIN_SPACING_DP, HoneycombDisplaySettings.MAX_SPACING_DP)
        prefs[SettingsPreferenceKeys.HONEYCOMB_ANIMATION_SPEED] =
            settings.animationSpeed.coerceIn(HoneycombDisplaySettings.MIN_ANIMATION_SPEED, HoneycombDisplaySettings.MAX_ANIMATION_SPEED)
        prefs[SettingsPreferenceKeys.HONEYCOMB_INERTIA] =
            settings.inertia.coerceIn(HoneycombDisplaySettings.MIN_INERTIA, HoneycombDisplaySettings.MAX_INERTIA)
        prefs[SettingsPreferenceKeys.HONEYCOMB_CENTER_SCALE] =
            settings.centerScale.coerceIn(HoneycombDisplaySettings.MIN_CENTER_SCALE, HoneycombDisplaySettings.MAX_CENTER_SCALE)
        prefs[SettingsPreferenceKeys.HONEYCOMB_EDGE_SCALE] =
            settings.edgeScale.coerceIn(HoneycombDisplaySettings.MIN_EDGE_SCALE, HoneycombDisplaySettings.MAX_EDGE_SCALE)
        prefs[SettingsPreferenceKeys.HONEYCOMB_SELECTION_SCALE] =
            settings.selectionScale.coerceIn(HoneycombDisplaySettings.MIN_SELECTION_SCALE, HoneycombDisplaySettings.MAX_SELECTION_SCALE)
        prefs[SettingsPreferenceKeys.HONEYCOMB_EMPTY_TAP_CLOSE] = settings.emptyTapClose
        prefs[SettingsPreferenceKeys.HONEYCOMB_SHOW_SELECTED_NAME] = settings.showSelectedName
        prefs[SettingsPreferenceKeys.HONEYCOMB_SELECTED_HINT_ICON_SIZE_DP] =
            SelectedHintMetrics.clampIconSizeDp(settings.selectedHintIconSizeDp)
        prefs[SettingsPreferenceKeys.HONEYCOMB_FOLLOW_FINGER] = settings.followFinger
        prefs[SettingsPreferenceKeys.HONEYCOMB_FIXED_X_PERCENT] = settings.fixedXPercent.coerceIn(0, 100)
        prefs[SettingsPreferenceKeys.HONEYCOMB_FIXED_Y_PERCENT] = settings.fixedYPercent.coerceIn(0, 100)
        prefs[SettingsPreferenceKeys.HONEYCOMB_BACKGROUND_STYLE] = when (settings.backgroundStyle) {
            HoneycombDisplaySettings.BACKGROUND_BLACK,
            HoneycombDisplaySettings.BACKGROUND_WALLPAPER_BLUR,
            -> settings.backgroundStyle
            else -> HoneycombDisplaySettings.BACKGROUND_BLUR
        }
        prefs[SettingsPreferenceKeys.HONEYCOMB_BLUR_DP] =
            settings.blurDp.coerceIn(HoneycombDisplaySettings.MIN_BLUR_DP, HoneycombDisplaySettings.MAX_BLUR_DP)
        prefs[SettingsPreferenceKeys.HONEYCOMB_DIM_PERCENT] =
            settings.dimPercent.coerceIn(HoneycombDisplaySettings.MIN_DIM_PERCENT, HoneycombDisplaySettings.MAX_DIM_PERCENT)
        prefs[SettingsPreferenceKeys.HONEYCOMB_DISC_SIZE_PERCENT] =
            settings.discSizePercent.coerceIn(HoneycombDisplaySettings.MIN_DISC_SIZE_PERCENT, HoneycombDisplaySettings.MAX_DISC_SIZE_PERCENT)
    }

    suspend fun setShellCommands(items: List<ShellCommand>) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.SHELL_COMMANDS] = ShellCommandCodec.encodeAll(items)
    }

    suspend fun setActivityShortcuts(items: List<com.slideindex.app.activity.ActivityShortcut>) =
        editor.edit { prefs ->
            val previous = ActivityShortcutCodec.decodeAll(
                prefs[SettingsPreferenceKeys.ACTIVITY_SHORTCUTS] ?: emptySet(),
            )
            prefs[SettingsPreferenceKeys.ACTIVITY_SHORTCUTS] = ActivityShortcutCodec.encodeAll(items)
            syncQuickLauncherImageUris(prefs, previous, items)
        }

    suspend fun setWidgetPanelPages(
        pages: List<com.slideindex.app.widget.WidgetPanelPage>,
    ) = editor.edit { prefs ->
        val previousPages = WidgetPanelCodec.decodeAll(
            prefs[SettingsPreferenceKeys.WIDGET_PANEL_PAGES] ?: emptySet(),
        )
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_PAGES] = WidgetPanelCodec.encodeAll(pages)
        val remaining = com.slideindex.app.widget.WidgetPanelDefaults.effectivePages(pages)
        val remainingIds = remaining.map { it.id.toString() }.toSet()
        val removedIds = previousPages
            .map { it.id.toString() }
            .filterNot { it in remainingIds }
        if (removedIds.isEmpty()) return@edit
        // 页被删后，指向它的「打开小组件面板」动作要钉到存活页上，否则运行期会静默
        // 回落到第一页（与快速启动器面板删除时同一条规则）。
        remapWidgetPanelPageReferences(
            prefs = prefs,
            removedPageIds = removedIds,
            fallbackPageId = remaining.first().id.toString(),
        )
    }

    /**
     * 把 [removedPageIds] 指向的「打开小组件面板」动作改写到 [fallbackPageId]。
     *
     * 动作散落在手势规则、圆环槽位、启动面板条目、悬浮球手势等键里，编码格式统一，
     * 所以按字符串遍历所有 `String` / `Set<String>` 值做一次精确改写，新增的存储位置也能自动覆盖。
     */
    private fun remapWidgetPanelPageReferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        removedPageIds: List<String>,
        fallbackPageId: String,
    ) {
        val snapshot = prefs.asMap().toMap()
        snapshot.forEach { (key, value) ->
            when (value) {
                is String -> {
                    val updated = removedPageIds.fold(value) { acc, removedId ->
                        WidgetPanelActionRefs.remap(acc, removedId, fallbackPageId)
                    }
                    if (updated != value) {
                        @Suppress("UNCHECKED_CAST")
                        prefs[key as Preferences.Key<String>] = updated
                    }
                }
                is Set<*> -> {
                    val strings = value.filterIsInstance<String>().toSet()
                    if (strings.size != value.size) return@forEach
                    val updated = removedPageIds.fold(strings) { acc, removedId ->
                        WidgetPanelActionRefs.remap(acc, removedId, fallbackPageId)
                    }
                    if (updated != strings) {
                        @Suppress("UNCHECKED_CAST")
                        prefs[key as Preferences.Key<Set<String>>] = updated
                    }
                }
                else -> Unit
            }
        }
    }

    suspend fun setWidgetPanelBlurEnabled(enabled: Boolean) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_BLUR] = enabled
    }

    /** 小组件面板是否跟随「悬浮窗材质」。 */
    suspend fun setWidgetPanelFollowGlobalMaterial(enabled: Boolean) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_FOLLOW_GLOBAL_MATERIAL] = enabled
    }

    suspend fun setWidgetPanelBlurRadiusDp(radiusDp: Int) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_BLUR_RADIUS_DP] =
            radiusDp.coerceIn(AppSettings.WIDGET_PANEL_BLUR_RADIUS_MIN_DP, AppSettings.WIDGET_PANEL_BLUR_RADIUS_MAX_DP)
    }

    /** 面板自己的暗色遮罩浓度。 */
    suspend fun setWidgetPanelDimPercent(percent: Int) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_DIM_PERCENT] = percent.coerceIn(
            AppSettings.WIDGET_PANEL_DIM_MIN_PERCENT,
            AppSettings.WIDGET_PANEL_DIM_MAX_PERCENT,
        )
    }

    suspend fun setWidgetPanelCloseOnClickMode(mode: Int) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_CLOSE_ON_CLICK] = mode.coerceIn(0, 2)
    }

    suspend fun setWidgetPanelShowLabels(show: Boolean) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_SHOW_LABELS] = show
    }

    suspend fun setWidgetPanelWidthFraction(fraction: Float) = editor.edit { prefs ->
        prefs[SettingsPreferenceKeys.WIDGET_PANEL_WIDTH] = fraction.coerceIn(0.5f, 0.95f)
    }

    suspend fun setDebugPerformanceMonitorEnabled(enabled: Boolean) =
        editor.edit { it[SettingsPreferenceKeys.DEBUG_PERFORMANCE_MONITOR] = enabled }

    suspend fun setFloatBallEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_ENABLED] = enabled
    }

    suspend fun setFloatBallSizeDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_SIZE_DP] = value.coerceIn(36f, 96f)
    }

    suspend fun setFloatBallPickCrossArmDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_CROSS_ARM_DP] = value.coerceIn(4f, 16f)
    }

    suspend fun setFloatBallOpacity(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_OPACITY] = value.coerceIn(0f, 1f)
    }

    suspend fun setFloatBallHideWhenIdle(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_HIDE_WHEN_IDLE] = enabled
    }

    suspend fun setFloatBallIdleFreezeGif(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_IDLE_FREEZE_GIF] = enabled
    }

    suspend fun setFloatBallIdleOpacity(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_IDLE_OPACITY] = value.coerceIn(0f, 1f)
    }

    suspend fun setFloatBallIdleDelayMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_IDLE_DELAY_MS] = value.coerceIn(0, 10_000)
    }

    suspend fun setFloatBallPosition(customCenterXFraction: Float, yFraction: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_X_FRACTION] =
            FloatBallPositionFractions.coerceCustomCenterX(customCenterXFraction)
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_Y_FRACTION] =
            FloatBallPositionFractions.coerceY(yFraction)
    }

    /**
     * 长按挪球的落点：自由位置模式 + 横竖比例**一次写入**。
     *
     * 分两次写（先位置再模式）会让设置流连续发两次中间态：第一次还是旧模式，球会先按旧侧
     * 吸附一帧再跳回落点。桌面上的"抬手后球闪一下边缘"就是这么来的。
     */
    suspend fun setFloatBallFreePosition(customCenterXFraction: Float, yFraction: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_MODE] =
            FloatBallPositionMode.CUSTOM.storageKey
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_X_FRACTION] =
            FloatBallPositionFractions.coerceCustomCenterX(customCenterXFraction)
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_Y_FRACTION] =
            FloatBallPositionFractions.coerceY(yFraction)
    }

    /** 自由位置（CUSTOM）只改横向：外观页的「水平位置」滑条用。 */
    suspend fun setFloatBallCustomCenterXFraction(fraction: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_X_FRACTION] =
            FloatBallPositionFractions.coerceCustomCenterX(fraction)
    }

    suspend fun setFloatBallPositionYFraction(yFraction: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_Y_FRACTION] =
            FloatBallPositionFractions.coerceY(yFraction)
    }

    suspend fun setFloatBallVisibleFraction(visibleFraction: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_VISIBLE_FRACTION] =
            FloatBallPositionFractions.coerceVisible(visibleFraction)
    }

    suspend fun setFloatBallOcrFallbackEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_OCR_FALLBACK_ENABLED] = enabled
    }

    suspend fun setFloatBallOcrModelId(modelId: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_OCR_MODEL_ID] = modelId
    }

    suspend fun setFloatBallOcrLocalModelId(modelId: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_OCR_LOCAL_MODEL_ID] = modelId
    }

    suspend fun setOcrDownloadWifiOnly(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.OCR_DOWNLOAD_WIFI_ONLY] = enabled
    }

    suspend fun setSttModelPackId(packId: String) = editor.edit {
        it[SettingsPreferenceKeys.STT_MODEL_PACK_ID] = packId
    }

    suspend fun setFloatBallPointerSpeedFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POINTER_SPEED_FRACTION] =
            value.coerceIn(0f, 0.75f)
    }

    suspend fun setFloatBallPointerSpeedVerticalFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POINTER_SPEED_VERTICAL_FRACTION] =
            value.coerceIn(0f, 0.75f)
    }

    suspend fun setFloatBallPickAccelZoneFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_ACCEL_ZONE_FRACTION] =
            value.coerceIn(0f, 1f)
    }

    suspend fun setFloatBallPositionMode(mode: FloatBallPositionMode) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POSITION_MODE] = mode.storageKey
        when (mode) {
            FloatBallPositionMode.LEFT -> {
                it[SettingsPreferenceKeys.FLOAT_BALL_ACTIVE_SIDE] = FloatBallSide.LEFT.storageKey
            }
            FloatBallPositionMode.RIGHT -> {
                it[SettingsPreferenceKeys.FLOAT_BALL_ACTIVE_SIDE] = FloatBallSide.RIGHT.storageKey
            }
            else -> Unit
        }
    }

    suspend fun setFloatBallActiveSide(side: FloatBallSide) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_ACTIVE_SIDE] = side.storageKey
    }

    suspend fun setFloatBallLineHeightFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_LINE_HEIGHT_FRACTION] = value.coerceIn(0.04f, 0.4f)
    }

    suspend fun setFloatBallLineWidthDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_LINE_WIDTH_DP] = value.coerceIn(
            FloatBallSettings.MIN_LINE_WIDTH_DP,
            FloatBallSettings.MAX_LINE_WIDTH_DP,
        )
    }

    suspend fun setFloatBallLineOpacity(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_LINE_OPACITY] = value.coerceIn(0f, 1f)
    }

    suspend fun setFloatBallGestureAction(type: FloatBallGestureType, action: GestureAction) = editor.edit { prefs ->
        val updated = SettingsSnapshotReader.readFloatBallGestureActions(prefs).toMutableMap().apply {
            put(type, action)
        }
        prefs[SettingsPreferenceKeys.FLOAT_BALL_GESTURE_ACTIONS] = FloatBallGestureCodec.encodeAll(updated)
    }

    /** 改某个 App 的独立球手势；该 App 还没有覆盖时先整份复制当前全局。 */
    suspend fun setFloatBallAppGestureAction(
        packageName: String,
        type: FloatBallGestureType,
        action: GestureAction,
    ) = editor.edit { prefs ->
        val overrides = FloatBallAppGestureOverridesCodec
            .decode(prefs[SettingsPreferenceKeys.FLOAT_BALL_APP_GESTURE_ACTIONS] ?: emptySet())
            .toMutableMap()
        val current = overrides[packageName]?.toMutableMap()
            ?: SettingsSnapshotReader.readFloatBallGestureActions(prefs).toMutableMap()
        current[type] = action
        overrides[packageName] = current
        prefs[SettingsPreferenceKeys.FLOAT_BALL_APP_GESTURE_ACTIONS] =
            FloatBallAppGestureOverridesCodec.encode(overrides)
    }

    /** 第一次给某个 App 配手势：整份复制当前全局，之后该 App 不跟随全局。 */
    suspend fun addFloatBallAppGestureOverride(packageName: String) = editor.edit { prefs ->
        val overrides = FloatBallAppGestureOverridesCodec
            .decode(prefs[SettingsPreferenceKeys.FLOAT_BALL_APP_GESTURE_ACTIONS] ?: emptySet())
            .toMutableMap()
        if (overrides.containsKey(packageName)) return@edit
        overrides[packageName] = SettingsSnapshotReader.readFloatBallGestureActions(prefs)
        prefs[SettingsPreferenceKeys.FLOAT_BALL_APP_GESTURE_ACTIONS] =
            FloatBallAppGestureOverridesCodec.encode(overrides)
    }

    /** 删除某个 App 的覆盖 = 该 App 恢复跟随全局。 */
    suspend fun removeFloatBallAppGestureOverride(packageName: String) = editor.edit { prefs ->
        val overrides = FloatBallAppGestureOverridesCodec
            .decode(prefs[SettingsPreferenceKeys.FLOAT_BALL_APP_GESTURE_ACTIONS] ?: emptySet())
            .toMutableMap()
        if (overrides.remove(packageName) != null) {
            prefs[SettingsPreferenceKeys.FLOAT_BALL_APP_GESTURE_ACTIONS] =
                FloatBallAppGestureOverridesCodec.encode(overrides)
        }
    }

    suspend fun setFloatBallStyleType(type: FloatBallStyleType) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_STYLE_TYPE] = type.storageKey
    }

    suspend fun setFloatBallCustomImageUri(uri: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_CUSTOM_IMAGE_URI] = uri
    }

    suspend fun setFloatBallCustomImageNoCrop(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_CUSTOM_IMAGE_NO_CROP] = enabled
    }

    /** 宽高比与 URI 成对写入；传 0（或非法值）表示未知，读取端会退化回正方形。 */
    suspend fun setFloatBallCustomImageAspect(aspect: Float) = editor.edit {
        val sanitized = if (aspect.isFinite() && aspect > 0f) {
            aspect.coerceIn(FloatBallSettings.IMAGE_ASPECT_MIN, FloatBallSettings.IMAGE_ASPECT_MAX)
        } else {
            0f
        }
        it[SettingsPreferenceKeys.FLOAT_BALL_CUSTOM_IMAGE_ASPECT] = sanitized
    }

    suspend fun setFloatBallSlideshowUris(uris: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_SLIDESHOW_URIS] = uris.filter { it.isNotBlank() }.toSet()
    }

    suspend fun setFloatBallSlideshowIntervalSeconds(seconds: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_SLIDESHOW_INTERVAL_SECONDS] =
            FloatBallSettings.normalizeSlideshowIntervalSeconds(seconds)
    }

    suspend fun setFloatBallGifUri(uri: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_GIF_URI] = uri
    }

    suspend fun setFloatBallPickOffsetDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_OFFSET_DP] = value.coerceIn(4f, 48f)
    }

    suspend fun setFloatBallPickTextSizeSp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_SIZE_SP] = value.coerceIn(12f, 22f)
    }

    suspend fun setFloatBallPickBottomTransitionFraction(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_BOTTOM_TRANSITION_FRACTION_V2] =
            value.coerceIn(0f, 0.4f)
    }

    suspend fun setFloatBallPickTextFirstPanel(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_FIRST_PANEL] = enabled
    }

    suspend fun setFloatBallPickPanelStyle(style: PickResultPanelStyle) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_PANEL_STYLE] = style.storageKey
    }

    suspend fun setFloatBallPickSourceChipStyle(style: PickResultSourceChipStyle) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_SOURCE_CHIP_STYLE] = style.storageKey
    }

    suspend fun setFloatBallPickTabHeaderPlain(plain: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TAB_HEADER_PLAIN] = plain
    }

    suspend fun setFloatBallPickTextSourcePreference(
        preference: PickResultTextSourcePreference,
    ) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_SOURCE_PREFERENCE] = preference.storageKey
    }

    suspend fun setFloatBallPickPanelPlacement(placement: PickResultPanelPlacement) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_PANEL_PLACEMENT] = placement.storageKey
    }

    /** 自定义落位：面板底边距屏幕底部的间距（dp）。 */
    suspend fun setFloatBallPickPanelCustomBottomInsetDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_PANEL_CUSTOM_BOTTOM_INSET_DP] =
            value.coerceIn(
                AppSettings.FLOAT_BALL_PICK_PANEL_CUSTOM_INSET_MIN_DP,
                AppSettings.FLOAT_BALL_PICK_PANEL_CUSTOM_INSET_MAX_DP,
            )
    }

    suspend fun setFloatBallPickSearchGridDefaultState(state: PickResultSearchGridDefaultState) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_SEARCH_GRID_DEFAULT_STATE] = state.storageKey
    }

    suspend fun setFloatBallPickSearchGridLastExpanded(expanded: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_SEARCH_GRID_LAST_EXPANDED] = expanded
    }

    suspend fun setFloatBallPickTextModeDefault(state: PickResultTextModeDefault) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_MODE_DEFAULT] = state.storageKey
    }

    suspend fun setFloatBallPickTextModeLastMode(storageKey: String) = editor.edit {
        if (storageKey.isBlank()) {
            it.remove(SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_MODE_LAST_MODE)
        } else {
            it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_MODE_LAST_MODE] = storageKey
        }
    }

    suspend fun setFloatBallPickWordTapGranularity(
        granularity: PickResultWordTapGranularity,
    ) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_WORD_TAP_GRANULARITY] = granularity.storageKey
    }

    suspend fun setFloatBallPickDefaultSearchEngineId(id: String?) = editor.edit {
        if (id.isNullOrBlank()) {
            it.remove(SettingsPreferenceKeys.FLOAT_BALL_PICK_DEFAULT_SEARCH_ENGINE_ID)
        } else {
            it[SettingsPreferenceKeys.FLOAT_BALL_PICK_DEFAULT_SEARCH_ENGINE_ID] = id
        }
    }

    suspend fun setFloatBallPickAutoSelectAll(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_AUTO_SELECT_ALL] = enabled
    }

    suspend fun setFloatBallPickCopyDismissPanel(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_COPY_DISMISS_PANEL] = enabled
    }

    suspend fun setFloatBallPickClearSelectionOnCopy(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_CLEAR_SELECTION_ON_COPY] = enabled
    }

    suspend fun setFloatBallPickBarcodeFirst(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_BARCODE_FIRST] = enabled
    }

    suspend fun setFloatBallPickCopyButtonPosition(position: PickResultCopyButtonPosition) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_COPY_BUTTON_POSITION] = position.storageKey
    }

    suspend fun setFloatBallPickImageToolbarPosition(position: PickResultImageToolbarPosition) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_IMAGE_TOOLBAR_POSITION] = position.storageKey
    }

    suspend fun setFloatBallPickIconBarEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_ICON_BAR_ENABLED] = enabled
    }

    /** 文本区底栏按钮顺序：落盘前过一遍归一化，避免 UI 层传进来未知 id。 */
    suspend fun setFloatBallPickTextBarOrder(order: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_BAR_ORDER] =
            PickResultBarButtons.encodeOrder(PickResultBarButtons.normalizeText(order).map { it.id })
    }

    suspend fun setFloatBallPickTextBarHidden(hidden: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_TEXT_BAR_HIDDEN] =
            PickResultBarButtons.sanitizeHiddenText(hidden)
    }

    suspend fun setFloatBallPickImageBarOrder(order: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_IMAGE_BAR_ORDER] =
            PickResultBarButtons.encodeOrder(PickResultBarButtons.normalizeImage(order).map { it.id })
    }

    suspend fun setFloatBallPickImageBarHidden(hidden: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_IMAGE_BAR_HIDDEN] =
            PickResultBarButtons.sanitizeHiddenImage(hidden)
    }

    suspend fun setFloatBallPickHapticEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_HAPTIC_ENABLED] = enabled
    }

    suspend fun setFloatBallPickMergeLinks(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_MERGE_LINKS] = enabled
    }

    suspend fun setFloatBallDragPickEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_DRAG_PICK_ENABLED] = enabled
    }

    suspend fun setFloatBallDragPasteEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_DRAG_PASTE_ENABLED] = enabled
    }

    suspend fun setFloatBallPickPanelEnterAnimationMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_PANEL_ENTER_ANIMATION_MS] =
            PickPanelSlideAnimationDefaults.coerceMs(value)
    }

    suspend fun setFloatBallPickPanelExitAnimationMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_PICK_PANEL_EXIT_ANIMATION_MS] =
            PickPanelSlideAnimationDefaults.coerceMs(value)
    }

    suspend fun setFloatBallPointerSlopDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_POINTER_SLOP_DP] = value.coerceIn(0f, 32f)
    }

    suspend fun setFloatBallHoverPauseDelayMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_HOVER_PAUSE_DELAY_MS] = value.coerceIn(200, 1000)
    }

    suspend fun setFloatBallLongPressMs(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_LONG_PRESS_MS] = value.coerceIn(200, 2000)
    }

    suspend fun setFloatBallRegionalCancelSlopDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_REGIONAL_CANCEL_SLOP_DP] = value.coerceIn(3f, 30f)
    }

    suspend fun setFloatBallDownSwipeShortPercent(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_DOWN_SWIPE_SHORT_PERCENT] = value.coerceIn(50f, 500f)
    }

    suspend fun setFloatBallSideSwipeShortPercent(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_SIDE_SWIPE_SHORT_PERCENT] = value.coerceIn(50f, 500f)
    }

    suspend fun setFloatBallUpSwipeShortPercent(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_UP_SWIPE_SHORT_PERCENT] = value.coerceIn(50f, 500f)
    }

    suspend fun setFloatBallOverlayAnchorAtTouchDown(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_OVERLAY_ANCHOR_AT_TOUCH_DOWN] = enabled
    }

    suspend fun setFloatBallGestureHapticEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_GESTURE_HAPTIC_ENABLED] = enabled
    }

    suspend fun setFloatBallBackGestureHapticEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_BACK_GESTURE_HAPTIC_ENABLED] = enabled
    }

    suspend fun setFloatBallLongPressAutoSelectRingSlot(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_LONG_PRESS_AUTO_SELECT_RING_SLOT] = enabled
    }

    suspend fun setFloatBallInstantTranslate(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_INSTANT_TRANSLATE] = enabled
    }

    /**
     * 一次性迁移：取词面板「即时翻译」默认值由关改为开。
     *
     * 存量用户如果从没碰过这个开关（键不存在），补写为新默认值 true；
     * 已经显式选过关（键为 false）的保持不变，避免把用户的主动选择改掉。
     */
    suspend fun migrateFloatBallInstantTranslateDefaultOnOnce() = editor.edit { prefs ->
        if (prefs[SettingsPreferenceKeys.FLOAT_BALL_INSTANT_TRANSLATE_DEFAULT_ON_MIGRATED] == true) {
            return@edit
        }
        prefs[SettingsPreferenceKeys.FLOAT_BALL_INSTANT_TRANSLATE_DEFAULT_ON_MIGRATED] = true
        if (prefs[SettingsPreferenceKeys.FLOAT_BALL_INSTANT_TRANSLATE] == null) {
            prefs[SettingsPreferenceKeys.FLOAT_BALL_INSTANT_TRANSLATE] = true
        }
    }

    /**
     * 迁移：圆环启动器的偏好键由 `fv_app_switcher_*` 改名为 `fv_ring_launcher_*`。
     *
     * 只搬「旧键有值、新键没值」的情况：新键已经有值说明用户在新版本里改过设置，
     * 不能被旧值覆盖。搬完删掉旧键。
     *
     * 刻意**不用标记早退**：设置备份导入会把旧键原样写回来（备份里可能还带着标记），
     * 早退就会把旧值永久搁浅。这里靠「只在旧键存在时才动手」自然幂等，
     * 标记只用于记录跑过搬运。
     */
    suspend fun migrateFvRingLauncherPreferenceKeysOnce() = editor.edit { prefs ->
        val pairs = SettingsPreferenceKeys.legacyFvRingLauncherRenamePairs()
        prefs[SettingsPreferenceKeys.FV_RING_LAUNCHER_KEYS_RENAMED] = true
        if (pairs.none { (legacy, _) -> prefs[legacy] != null }) return@edit
        for ((legacy, current) in pairs) {
            // 旧键 == 新键时绝不能动：那会变成「读新键、写新键、再删新键」，直接清空用户数据。
            // 真机上就出过这一次（搬运清单里的字面值被改名脚本连带改掉），这条守卫是兜底。
            if (legacy == current) continue
            @Suppress("UNCHECKED_CAST")
            val currentKey = current as Preferences.Key<Any>
            @Suppress("UNCHECKED_CAST")
            val legacyKey = legacy as Preferences.Key<Any>
            val value = prefs[legacyKey] ?: continue
            if (prefs[currentKey] == null) prefs[currentKey] = value
            prefs.remove(legacyKey)
        }
    }

    suspend fun setFloatBallTranslateEngine(engine: FloatBallTranslateEngine) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_TRANSLATE_ENGINE] = engine.storageKey
    }

    suspend fun setFloatBallTranslateTargetLang(languageCode: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_TRANSLATE_TARGET_LANG] = languageCode
    }

    suspend fun setFloatBallTranslateAppPackage(packageName: String) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_TRANSLATE_APP_PACKAGE] = packageName.trim()
    }

    suspend fun setFloatBallImageSearchPickPanelTransparency(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.FLOAT_BALL_IMAGE_SEARCH_PICK_PANEL_TRANSPARENCY] =
            value.coerceIn(0f, 1f)
    }

    suspend fun setShareImageOcrHistoryEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SHARE_IMAGE_OCR_HISTORY_ENABLED] = enabled
    }

    suspend fun setShareSheetEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SHARE_SHEET_ENABLED] = enabled
    }

    suspend fun setClipboardBackgroundMonitoring(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_BACKGROUND_MONITORING] = enabled
    }

    suspend fun setClipboardBackgroundMonitoringMode(mode: ClipboardMonitoringMode) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_BACKGROUND_MONITORING_PATH] = mode.storageValue
    }

    suspend fun setClipboardOverlayEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_OVERLAY_ENABLED] = enabled
    }

    suspend fun setClipboardOverlayScalePercent(percent: Int) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_OVERLAY_SCALE_PERCENT] =
            ClipboardOverlayScale.coerce(percent)
    }

    /**
     * 记住「已复制」浮窗的拖动锚点（**顶边 + 靠近的那条竖边**，横竖屏各一套）。
     *
     * x：0..1 = 左边缘锚定，-1..0 = 右边缘锚定；y：0..1 = 顶边占屏幕高度的比例。
     * 越界值直接夹回取值域：窗口是每次复制重建的，脏值会让它出现在屏幕外。
     */
    suspend fun setClipboardOverlayPosition(
        xFraction: Float,
        yFraction: Float,
        landscape: Boolean,
    ) = editor.edit {
        val xKey = if (landscape) {
            SettingsPreferenceKeys.CLIPBOARD_OVERLAY_LANDSCAPE_POS_X_FRAC
        } else {
            SettingsPreferenceKeys.CLIPBOARD_OVERLAY_POS_X_FRAC
        }
        val yKey = if (landscape) {
            SettingsPreferenceKeys.CLIPBOARD_OVERLAY_LANDSCAPE_POS_Y_FRAC
        } else {
            SettingsPreferenceKeys.CLIPBOARD_OVERLAY_POS_Y_FRAC
        }
        it[xKey] = if (xFraction.isNaN()) 0f else xFraction.coerceIn(-1f, 1f)
        it[yKey] = if (yFraction.isNaN()) 1f else yFraction.coerceIn(0f, 1f)
    }

    /** 「已复制」浮窗接入悬浮窗面板毛玻璃材质（跟随全局「面板毛玻璃」总开关）。 */
    suspend fun setClipboardOverlayGlassEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_OVERLAY_GLASS_ENABLED] = enabled
    }

    suspend fun setClipboardLinkCapsuleEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_ENABLED] = enabled
    }

    suspend fun setClipboardLinkCapsuleAutoDismissSeconds(seconds: Int) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_AUTO_DISMISS_SECONDS] =
            ClipboardLinkCapsuleLimits.coerceAutoDismissSeconds(seconds)
    }

    suspend fun setClipboardLinkCapsuleMaxItems(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_MAX_ITEMS] =
            ClipboardLinkCapsuleLimits.coerceMaxItems(count)
    }

    suspend fun setClipboardLinkCapsuleDismissOnTouchOutside(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_DISMISS_ON_TOUCH_OUTSIDE] = enabled
    }

    /**
     * 记住胶囊停靠位置：贴哪条竖边 + 纵向归一化比例（胶囊中心）。
     *
     * 脏值直接夹回取值域：窗口每次都是按这份配置重算坐标的，越界值会让胶囊落在屏幕外。
     */
    suspend fun setClipboardLinkCapsuleAnchor(edge: String, yRatio: Float) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_EDGE] =
            ClipboardLinkCapsuleLimits.normalizeEdge(edge)
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_Y_RATIO] =
            ClipboardLinkCapsuleLimits.coerceYRatio(yRatio)
    }

    suspend fun setClipboardLinkCapsuleNotifyEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_NOTIFY_ENABLED] = enabled
    }

    suspend fun setClipboardLinkCapsuleSizeDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_SIZE_DP] =
            ClipboardLinkCapsuleLimits.coerceSizeDp(value)
    }

    suspend fun setClipboardLinkCapsuleSpacingDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_SPACING_DP] =
            ClipboardLinkCapsuleLimits.coerceSpacingDp(value)
    }

    suspend fun setClipboardLinkCapsuleDisplayStyle(style: String) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_DISPLAY_STYLE] =
            ClipboardLinkCapsuleLimits.normalizeDisplayStyle(style)
    }

    suspend fun setClipboardLinkCapsuleHideWhenUnmatched(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_LINK_CAPSULE_HIDE_WHEN_UNMATCHED] = enabled
    }

    suspend fun setClipboardScreenshotMonitoring(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_SCREENSHOT_MONITORING] = enabled
    }

    suspend fun setClipboardHistoryMaxEntries(maxEntries: Int) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_MAX_ENTRIES] =
            ClipboardHistoryCapacity.coerce(maxEntries)
    }

    suspend fun setClipboardHistoryFloatEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_ENABLED] = enabled
    }

    suspend fun setClipboardHistoryFloatEnabledLandscape(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_ENABLED_LANDSCAPE] = enabled
    }

    suspend fun setClipboardHistoryFloatLockPosition(lock: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_LOCK_POSITION] = lock
    }

    suspend fun setClipboardHistoryFloatHandleSide(side: HistoryFloatHandleSide) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_HANDLE_SIDE] = side.storageKey
    }

    suspend fun setClipboardHistoryFloatHandleY(y: Int, landscape: Boolean) = editor.edit {
        val key = if (landscape) {
            SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_HANDLE_Y_LANDSCAPE
        } else {
            SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_HANDLE_Y_PORTRAIT
        }
        it[key] = y
    }

    suspend fun setClipboardHistoryFloatHandleWidthDp(widthDp: Float) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_HANDLE_WIDTH_DP] =
            HistoryFloatHandleAppearance.coerceWidthDp(widthDp)
    }

    suspend fun setClipboardHistoryFloatHandleHeightDp(heightDp: Float) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_HANDLE_HEIGHT_DP] =
            HistoryFloatHandleAppearance.coerceHeightDp(heightDp)
    }

    suspend fun setClipboardHistoryFloatHandleAlpha(alpha: Float) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_HISTORY_FLOAT_HANDLE_ALPHA] =
            HistoryFloatHandleAppearance.coerceAlpha(alpha)
    }

    suspend fun setClipboardFloatShowChip(showChip: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_SHOW_CHIP] = showChip
    }

    /**
     * 「键盘弹出时显示」：是否允许内置剪贴板组件浮窗跟随 IME 自动弹出。
     *
     * 浮动剪贴板功能已强制开启，这里是键盘自动弹出路径的唯一开关。
     */
    suspend fun setClipboardImeAutoShow(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_IME_AUTO_SHOW] = enabled
    }

    suspend fun setClipboardFloatListStyle(style: ClipboardFloatListStyle) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_LIST_STYLE] = style.id
    }

    /** 「最新记录放在底部」：倒序渲染开关。 */
    suspend fun setClipboardFloatNewestAtBottom(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_NEWEST_AT_BOTTOM] = enabled
    }

    /** 「类型栏放在底部」：分类 tab 行位置开关。 */
    suspend fun setClipboardFloatTabsAtBottom(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_TABS_AT_BOTTOM] = enabled
    }

    suspend fun setClipboardFloatEntryClickAction(action: ClipboardFloatEntryClickAction) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_ENTRY_CLICK_ACTION] = action.storageValue
    }

    suspend fun setClipboardFloatAutoDimWhenUnfocused(autoDim: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_AUTO_DIM_UNFOCUSED] = autoDim
    }

    suspend fun setClipboardFloatAutoCloseSeconds(seconds: Int) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_AUTO_CLOSE_SECONDS] = seconds.coerceAtLeast(0)
    }

    suspend fun setClipboardFloatGeometry(
        x: Int,
        y: Int,
        widthDp: Int,
        heightDp: Int,
        landscape: Boolean,
    ) = editor.edit {
        val current = ClipboardFloatGeometryPrefs.readOrientationGeometry(it, landscape)
        ClipboardFloatGeometryPrefs.writeOrientationGeometry(
            it,
            landscape,
            current.copy(
                panelX = x,
                panelY = y,
                panelWidthDp = ClipboardFloatWindowMetrics.coerceWidth(widthDp),
                panelHeightDp = ClipboardFloatWindowMetrics.coerceHeight(heightDp),
            ),
        )
        if (!landscape) {
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_X] = x
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_Y] = y
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_WIDTH_DP] =
                ClipboardFloatWindowMetrics.coerceWidth(widthDp)
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_HEIGHT_DP] =
                ClipboardFloatWindowMetrics.coerceHeight(heightDp)
        }
    }

    suspend fun setClipboardFloatChipGeometry(
        x: Int,
        y: Int,
        followIme: Boolean,
        landscape: Boolean,
    ) = editor.edit {
        val current = ClipboardFloatGeometryPrefs.readOrientationGeometry(it, landscape)
        ClipboardFloatGeometryPrefs.writeOrientationGeometry(
            it,
            landscape,
            current.copy(chipX = x, chipY = y),
        )
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_CHIP_FOLLOW_IME] = followIme
        if (!landscape) {
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_CHIP_X] = x
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_CHIP_Y] = y
        }
    }

    suspend fun setClipboardFloatOrientationGeometry(
        landscape: Boolean,
        geometry: ClipboardFloatOrientationGeometry,
        chipFollowIme: Boolean,
    ) = editor.edit {
        ClipboardFloatGeometryPrefs.writeOrientationGeometry(it, landscape, geometry)
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_CHIP_FOLLOW_IME] = chipFollowIme
        if (!landscape) {
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_X] = geometry.panelX
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_Y] = geometry.panelY
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_WIDTH_DP] = geometry.panelWidthDp
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_PANEL_HEIGHT_DP] = geometry.panelHeightDp
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_CHIP_X] = geometry.chipX
            it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_CHIP_Y] = geometry.chipY
        }
    }

    suspend fun addClipboardFloatBlockedPackage(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_BLOCKED_PACKAGES]?.toMutableSet()
            ?: mutableSetOf()
        current.add(packageName)
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_BLOCKED_PACKAGES] = current
    }

    suspend fun removeClipboardFloatBlockedPackage(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_BLOCKED_PACKAGES]?.toMutableSet()
            ?: return@edit
        current.remove(packageName)
        it[SettingsPreferenceKeys.CLIPBOARD_FLOAT_BLOCKED_PACKAGES] = current
    }

    /** 切换提权通道：同时把旧的单一模式键写成对应的具体模式（跟随特权时保持 follow）。 */
    suspend fun setClipboardMonitoringChannel(channel: ClipboardMonitoringChannel) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_MONITORING_CHANNEL] = channel.storageValue
        val capture = ClipboardMonitoringCapture.fromStorage(
            it[SettingsPreferenceKeys.CLIPBOARD_MONITORING_CAPTURE],
        )
        val privilege = PrivilegeMode.fromStorage(it[SettingsPreferenceKeys.PRIVILEGE_MODE])
        it[SettingsPreferenceKeys.CLIPBOARD_BACKGROUND_MONITORING_PATH] =
            (if (channel == ClipboardMonitoringChannel.FOLLOW_PRIVILEGE) {
                ClipboardMonitoringMode.FOLLOW_PRIVILEGE
            } else {
                resolveClipboardMonitoringMode(channel, capture, privilege)
            }).storageValue
    }

    /** 切换采集方式（隐藏 API / 系统日志）。 */
    suspend fun setClipboardMonitoringCapture(capture: ClipboardMonitoringCapture) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_MONITORING_CAPTURE] = capture.storageValue
        val channel = ClipboardMonitoringChannel.fromStorage(
            it[SettingsPreferenceKeys.CLIPBOARD_MONITORING_CHANNEL],
        )
        val privilege = PrivilegeMode.fromStorage(it[SettingsPreferenceKeys.PRIVILEGE_MODE])
        it[SettingsPreferenceKeys.CLIPBOARD_BACKGROUND_MONITORING_PATH] =
            (if (channel == ClipboardMonitoringChannel.FOLLOW_PRIVILEGE) {
                ClipboardMonitoringMode.FOLLOW_PRIVILEGE
            } else {
                resolveClipboardMonitoringMode(channel, capture, privilege)
            }).storageValue
    }

    suspend fun addClipboardLsposedWhitelistPackage(packageName: String) = editor.edit {
        // 首次落盘时从默认名单（本应用自身）起算，避免覆盖掉默认项。
        val current = (it[SettingsPreferenceKeys.CLIPBOARD_LSPOSED_WHITELIST]
            ?: setOf(CLIPBOARD_LSPOSED_SELF_PACKAGE)).toMutableSet()
        current.add(packageName)
        it[SettingsPreferenceKeys.CLIPBOARD_LSPOSED_WHITELIST] = current
    }

    suspend fun removeClipboardLsposedWhitelistPackage(packageName: String) = editor.edit {
        val current = (it[SettingsPreferenceKeys.CLIPBOARD_LSPOSED_WHITELIST]
            ?: setOf(CLIPBOARD_LSPOSED_SELF_PACKAGE)).toMutableSet()
        current.remove(packageName)
        it[SettingsPreferenceKeys.CLIPBOARD_LSPOSED_WHITELIST] = current
    }

    suspend fun setClipboardPasteFvStyleEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CLIPBOARD_PASTE_FV_STYLE_ENABLED] = enabled
    }

    suspend fun recordClipboardFloatPasteResult(success: Boolean) = editor.edit {
        val key = if (success) {
            SettingsPreferenceKeys.CLIPBOARD_FLOAT_PASTE_SUCCESS_COUNT
        } else {
            SettingsPreferenceKeys.CLIPBOARD_FLOAT_PASTE_FAIL_COUNT
        }
        it[key] = (it[key] ?: 0) + 1
    }

    suspend fun setOverlayBlurEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_BLUR_ENABLED] = enabled
    }

    suspend fun setOverlayShadowEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_SHADOW_ENABLED] = enabled
    }

    suspend fun setOverlayBlurRadiusDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_BLUR_RADIUS_DP] = value.coerceIn(0, 100)
    }

    suspend fun setOverlayOpacityPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_OPACITY_PERCENT] = value.coerceIn(0, 100)
    }

    suspend fun setOverlayCornerRadiusDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_CORNER_RADIUS_DP] = value.coerceIn(12, 28)
    }

    suspend fun setOverlayBorderShimmerPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_BORDER_SHIMMER_PERCENT] = value.coerceIn(0, 100)
    }

    suspend fun setOverlayAdvancedShimmerEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_ADVANCED_SHIMMER_ENABLED] = enabled
    }

    suspend fun setOverlayBorderHighlightPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_BORDER_HIGHLIGHT_PERCENT] = value.coerceIn(0, 100)
    }

    suspend fun setOverlayRadialGlossPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_RADIAL_GLOSS_PERCENT] = value.coerceIn(0, 100)
    }

    suspend fun setOverlayVerticalGlossPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.OVERLAY_VERTICAL_GLOSS_PERCENT] = value.coerceIn(0, 100)
    }

    suspend fun setBackdropBlurEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.BACKDROP_BLUR_ENABLED] = enabled
    }

    suspend fun setBackdropBlurRadiusDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.BACKDROP_BLUR_RADIUS_DP] = value.coerceIn(0, 100)
    }

    suspend fun setBackdropDimPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.BACKDROP_DIM_PERCENT] = value.coerceIn(0, 100)
    }

    suspend fun setSearchPanelBlurModeId(modeId: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_BLUR_MODE_ID] = modeId
    }

    suspend fun setExpandPanelBlurModeId(modeId: Int) = editor.edit {
        it[SettingsPreferenceKeys.EXPAND_PANEL_BLUR_MODE_ID] = modeId
    }

    suspend fun setExpandPanelCentered(centered: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.EXPAND_PANEL_CENTERED] = centered
    }

    suspend fun setExpandPanelBottomMarginDp(marginDp: Int) = editor.edit {
        it[SettingsPreferenceKeys.EXPAND_PANEL_BOTTOM_MARGIN_DP] = marginDp.coerceIn(0, 400)
    }

    suspend fun setShowToggleStateDots(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SHOW_TOGGLE_STATE_DOTS] = enabled
    }

    suspend fun setShowToggleStateToast(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SHOW_TOGGLE_STATE_TOAST] = enabled
    }

    suspend fun setStashPanelBlurModeId(modeId: Int) = editor.edit {
        it[SettingsPreferenceKeys.STASH_PANEL_BLUR_MODE_ID] = modeId
    }

    suspend fun setPickResultBlurModeId(modeId: Int) = editor.edit {
        it[SettingsPreferenceKeys.PICK_RESULT_BLUR_MODE_ID] = modeId
    }

    suspend fun setWidgetPanelBlurModeId(modeId: Int) = editor.edit {
        it[SettingsPreferenceKeys.WIDGET_PANEL_BLUR_MODE_ID] = modeId
    }

    /** 从贴边指示条打开收纳面板时先显示哪个页签，见 [StashPanelHandleOpenTab]。 */
    suspend fun setStashPanelHandleOpenTab(tab: StashPanelHandleOpenTab) = editor.edit {
        it[SettingsPreferenceKeys.STASH_PANEL_HANDLE_OPEN_TAB] = tab.name
    }

    /** 侧拉面板宽度档位，见 [StashPanelWidthMode]。切换预设档位时清除自定义拖拽比例。 */
    suspend fun setStashPanelWidthMode(mode: StashPanelWidthMode) = editor.edit {
        it[SettingsPreferenceKeys.STASH_PANEL_WIDTH_MODE] = mode.name
        it.remove(SettingsPreferenceKeys.STASH_PANEL_CUSTOM_WIDTH_FRACTION)
    }

    /** 侧拉面板用户直接拖拽的自定义宽度比例。 */
    suspend fun setStashPanelCustomWidthFraction(fraction: Float?) = editor.edit {
        if (fraction == null) {
            it.remove(SettingsPreferenceKeys.STASH_PANEL_CUSTOM_WIDTH_FRACTION)
        } else {
            it[SettingsPreferenceKeys.STASH_PANEL_CUSTOM_WIDTH_FRACTION] = fraction
        }
    }

    /** 收纳面板高度档位；切档时清掉自定义比例。 */
    suspend fun setStashPanelHeightMode(mode: StashPanelHeightMode) = editor.edit {
        it[SettingsPreferenceKeys.STASH_PANEL_HEIGHT_MODE] = mode.name
        it.remove(SettingsPreferenceKeys.STASH_PANEL_CUSTOM_HEIGHT_FRACTION)
    }

    /** 收纳面板自定义高度比例（0.4..1.0）。 */
    suspend fun setStashPanelCustomHeightFraction(fraction: Float?) = editor.edit {
        if (fraction == null) {
            it.remove(SettingsPreferenceKeys.STASH_PANEL_CUSTOM_HEIGHT_FRACTION)
        } else {
            it[SettingsPreferenceKeys.STASH_PANEL_CUSTOM_HEIGHT_FRACTION] =
                fraction.coerceIn(0.4f, 1.0f)
        }
    }

    suspend fun setDefaultImageViewerPackage(packageName: String?) = editor.edit {
        if (packageName == null) {
            it.remove(SettingsPreferenceKeys.DEFAULT_IMAGE_VIEWER_PACKAGE)
        } else {
            it[SettingsPreferenceKeys.DEFAULT_IMAGE_VIEWER_PACKAGE] = packageName
        }
    }

    suspend fun setPickImageTapAction(action: PickImageTapAction) = editor.edit {
        it[SettingsPreferenceKeys.PICK_IMAGE_TAP_ACTION] = action.id
    }

    suspend fun setImageEditorDelayDeleteEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.IMAGE_EDITOR_DELAY_DELETE_ENABLED] = enabled
    }

    suspend fun setImageEditorGradientBackgroundEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.IMAGE_EDITOR_GRADIENT_BACKGROUND_ENABLED] = enabled
    }

    suspend fun setLauncherShortcutMenuOrder(ids: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.LAUNCHER_SHORTCUT_MENU_ORDER] = LauncherShortcutMenuCodec.encode(ids)
    }

    suspend fun setLauncherShortcutMenuDisabled(ids: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.LAUNCHER_SHORTCUT_MENU_DISABLED] = ids
    }

    suspend fun setSearchEngines(engines: List<SearchEngineConfig>) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_ENGINES_JSON] = SearchEngineStore.encode(engines)
        it[SettingsPreferenceKeys.SEARCH_ENGINES_INITIALIZED] = true
    }

    suspend fun setSearchEngineGridColumns(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_ENGINE_GRID_COLUMNS] = value.coerceIn(3, 8)
    }

    /** 拖拽流转栏里的文字目标（独立副本列表）。 */
    suspend fun setDragFlowTextEngines(engines: List<SearchEngineConfig>) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_FLOW_TEXT_ENGINES_JSON] = SearchEngineStore.encode(engines)
    }

    suspend fun setSearchEngineGridRows(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_ENGINE_GRID_ROWS] = value.coerceIn(1, 4)
    }

    suspend fun setSearchEngineShowLabels(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_ENGINE_SHOW_LABELS] = enabled
    }

    suspend fun setSearchEngineIconShape(shape: SearchEngineIconShape) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_ENGINE_ICON_SHAPE] = shape.name
    }

    suspend fun setSearchPanelDefaultEngineId(id: String?) = editor.edit {
        if (id == null) {
            it.remove(SettingsPreferenceKeys.SEARCH_PANEL_DEFAULT_ENGINE_ID)
        } else {
            it[SettingsPreferenceKeys.SEARCH_PANEL_DEFAULT_ENGINE_ID] = id
        }
    }

    suspend fun setSearchPanelInputBehavior(behavior: SearchPanelInputBehavior) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_INPUT_BEHAVIOR] = behavior.name
    }

    suspend fun setSearchPanelEnterAction(action: SearchPanelEnterAction) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_ENTER_ACTION] = action.name
    }

    suspend fun setSearchPanelSelectAllToolbar(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_SELECT_ALL_TOOLBAR] = enabled
    }

    suspend fun setSearchPanelShowEngines(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_SHOW_ENGINES] = enabled
    }

    suspend fun setSearchPanelContactSearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_CONTACT_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelFileSearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelAppSearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_APP_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelSettingsSearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_SETTINGS_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelShortcutSearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_SHORTCUT_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelLibrarySearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_LIBRARY_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelLibraryDisplayStyle(style: SearchPanelAppDisplayStyle) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_LIBRARY_DISPLAY_STYLE] = style.name
    }

    suspend fun setSearchPanelClipboardSearchEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_CLIPBOARD_SEARCH_ENABLED] = enabled
    }

    suspend fun setSearchPanelFileTypesEnabled(types: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_TYPES_ENABLED] = types
    }

    suspend fun setSearchPanelFileShowFolders(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_SHOW_FOLDERS] = enabled
    }

    suspend fun setSearchPanelFileShowSystemFiles(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_SHOW_SYSTEM] = enabled
    }

    suspend fun setSearchPanelFilePreviewsEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_PREVIEWS_ENABLED] = enabled
    }

    suspend fun setSearchPanelFileFolderWhitelist(patterns: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_FOLDER_WHITELIST] = patterns
    }

    suspend fun setSearchPanelFileFolderBlacklist(patterns: Set<String>) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FILE_FOLDER_BLACKLIST] = patterns
    }

    suspend fun setSearchPanelBarPosition(position: SearchPanelBarPosition) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_BAR_POSITION] = position.name
    }

    suspend fun setSearchPanelFollowTriggerSide(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_FOLLOW_TRIGGER_SIDE] = enabled
    }

    suspend fun setSearchPanelListOrder(order: SearchPanelListOrder) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_LIST_ORDER] = order.name
    }

    suspend fun setSearchPanelAppDisplayStyle(style: SearchPanelAppDisplayStyle) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_APP_DISPLAY_STYLE] = style.name
    }

    suspend fun setSearchPanelCalculatorEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_CALCULATOR_ENABLED] = enabled
    }

    suspend fun setSearchPanelBackgroundStyle(style: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_BACKGROUND_STYLE] =
            style.coerceIn(SearchPanelBackgroundStyle.BLUR, SearchPanelBackgroundStyle.WALLPAPER_BLUR)
    }

    suspend fun setSearchPanelBlurRadiusDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_BLUR_RADIUS_DP] = value.coerceIn(
            AppSettings.SEARCH_PANEL_BLUR_RADIUS_MIN_DP,
            AppSettings.SEARCH_PANEL_BLUR_RADIUS_MAX_DP,
        )
    }

    suspend fun setSearchPanelDimPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_DIM_PERCENT] = value.coerceIn(
            AppSettings.SEARCH_PANEL_DIM_MIN_PERCENT,
            AppSettings.SEARCH_PANEL_DIM_MAX_PERCENT,
        )
    }

    suspend fun setSearchPanelWebSuggestionsEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_WEB_SUGGESTIONS_ENABLED] = enabled
    }

    suspend fun setSearchPanelWebSuggestionsCount(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_WEB_SUGGESTIONS_COUNT] = count.coerceIn(
            AppSettings.SEARCH_PANEL_WEB_SUGGESTIONS_COUNT_MIN,
            AppSettings.SEARCH_PANEL_WEB_SUGGESTIONS_COUNT_MAX,
        )
    }

    suspend fun setSearchPanelHistoryMaxEntries(maxEntries: Int) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_HISTORY_MAX_ENTRIES] =
            SearchPanelHistoryCapacity.coerce(maxEntries)
    }

    suspend fun setSearchMatchFeature(feature: SearchMatchFeature) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_MATCH_FEATURE] = feature.name
    }

    suspend fun setSearchPanelSectionAliases(aliases: SearchPanelSectionAliasSettings) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_SECTION_ALIASES_JSON] =
            SearchPanelSectionAliasSettings.toJson(aliases)
    }

    suspend fun setSearchPanelShowAggregatedImageEntry(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_SHOW_AGGREGATED_IMAGE_ENTRY] = enabled
    }

    suspend fun setSearchPanelPinnedAppsEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_PINNED_APPS_ENABLED] = enabled
    }

    suspend fun setSearchPanelPinnedApps(targets: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.SEARCH_PANEL_PINNED_APPS] = SearchPanelPinnedAppsCodec.encode(targets)
    }

    suspend fun setAggregatedImageSearchEngines(configs: List<AggregatedImageSearchEngineConfig>) = editor.edit {
        it[SettingsPreferenceKeys.AGGREGATED_IMAGE_SEARCH_ENGINES_JSON] =
            AggregatedImageSearchEnginePreferencesStore.encode(configs)
        it[SettingsPreferenceKeys.AGGREGATED_IMAGE_SEARCH_ENGINES_INITIALIZED] = true
    }

    suspend fun setCornerGestureEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_ENABLED] = enabled
    }

    suspend fun setCornerGestureLeftEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_ENABLED] = enabled
    }

    suspend fun setCornerGestureRightEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_ENABLED] = enabled
    }

    suspend fun setCornerGestureVerticalEdgeWidthDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_VERTICAL_EDGE_WIDTH_DP] =
            CornerGestureSettings.clampVerticalEdgeWidthDp(value)
    }

    suspend fun setCornerGestureVerticalEdgeHeightDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_VERTICAL_EDGE_HEIGHT_DP] =
            CornerGestureSettings.clampVerticalEdgeHeightDp(value)
    }

    suspend fun setCornerGestureHorizontalEdgeWidthDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_HORIZONTAL_EDGE_WIDTH_DP] =
            CornerGestureSettings.clampHorizontalEdgeWidthDp(value)
    }

    suspend fun setCornerGestureHorizontalEdgeHeightDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_HORIZONTAL_EDGE_HEIGHT_DP] =
            CornerGestureSettings.clampHorizontalEdgeHeightDp(value)
    }

    suspend fun setCornerGestureTriggerSlopDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_TRIGGER_SLOP_DP] = CornerGestureSettings.clampTriggerSlopDp(value)
    }

    suspend fun setCornerGestureHideInLandscape(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_HIDE_LANDSCAPE] = enabled
    }

    suspend fun setCornerGestureLandscapePreventFalseTouch(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_LANDSCAPE_PREVENT_FALSE_TOUCH] = enabled
    }

    suspend fun setCornerGestureOverrideSystemNav(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_OVERRIDE_SYSTEM_NAV] = enabled
    }

    suspend fun setCornerGestureInnerDiameterDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_INNER_DIAMETER_DP] =
            CornerGestureSettings.clampInnerDiameterDp(value)
    }

    suspend fun setCornerGestureRingSpacingDp(value: Float) = editor.edit { prefs ->
        val bubble = CornerGestureSettings.clampBubbleSizeDp(
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_BUBBLE_SIZE_DP] ?: 24f,
        )
        prefs[SettingsPreferenceKeys.CORNER_GESTURE_RING_SPACING_DP] =
            CornerGestureSettings.clampRingSpacingDp(value, bubble)
    }

    /** 气泡调大时环间距下限跟着抬，否则相邻两环会叠。 */
    suspend fun setCornerGestureBubbleSizeDp(value: Float) = editor.edit { prefs ->
        val bubble = CornerGestureSettings.clampBubbleSizeDp(value)
        prefs[SettingsPreferenceKeys.CORNER_GESTURE_BUBBLE_SIZE_DP] = bubble
        val spacing = prefs[SettingsPreferenceKeys.CORNER_GESTURE_RING_SPACING_DP]
            ?: CornerGestureSettings.DEFAULT_RING_SPACING_DP
        prefs[SettingsPreferenceKeys.CORNER_GESTURE_RING_SPACING_DP] =
            CornerGestureSettings.clampRingSpacingDp(spacing, bubble)
    }

    suspend fun setCornerGestureWheelLayerCount(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_WHEEL_LAYER_COUNT] =
            CornerGestureSettings.clampWheelLayerCount(value)
    }

    /** 每圈槽位数量（总和恒为 35，越界/坏值在这里收敛）。 */
    suspend fun setCornerLayerSlotCounts(counts: List<Int>) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_LAYER_SLOT_COUNTS] =
            CornerRadialMenuCodec.normalizeLayerSlotCounts(counts).joinToString(",")
    }

    suspend fun setCornerGestureSlotIconShape(shape: PanelIconShape) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_SLOT_ICON_SHAPE] = shape.name
    }

    suspend fun setCornerGestureLeftSlotAction(index: Int, action: GestureAction) = editor.edit { prefs ->
        val current = CornerRadialMenuCodec.decode(
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOTS] ?: emptySet(),
            CornerRadialMenuCodec.defaultLeftSlots(),
        )
        val updated = current.toMutableList()
        if (index in 0 until CornerRadialMenuCodec.MAX_SLOT_COUNT) {
            updated[index] = action
            val encoded = CornerRadialMenuCodec.encode(updated)
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOTS] = encoded
            if (prefs[SettingsPreferenceKeys.CORNER_GESTURE_UNIFIED_SLOTS] ?: true) {
                prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = encoded
            }
        }
    }

    suspend fun setCornerSlotSubMenu(
        isLeft: Boolean,
        index: Int,
        config: CornerSlotSubMenuConfig,
    ) = editor.edit { prefs ->
        if (index !in 0 until CornerRadialMenuCodec.MAX_SLOT_COUNT) return@edit
        val key = if (isLeft) {
            SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOT_SUB_MENUS
        } else {
            SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOT_SUB_MENUS
        }
        val current = CornerSlotSubMenuCodec.decode(
            prefs[key] ?: emptySet(),
            CornerSlotSubMenuCodec.defaultSlotSubMenus(),
        )
        val updated = current.toMutableList()
        updated[index] = config
        val encoded = CornerSlotSubMenuCodec.encode(updated)
        prefs[key] = encoded
        if (prefs[SettingsPreferenceKeys.CORNER_GESTURE_UNIFIED_SLOTS] ?: true) {
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOT_SUB_MENUS] = encoded
        }
    }

    suspend fun setCornerGestureCancelOutsideWheel(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_CANCEL_OUTSIDE_WHEEL] = enabled
    }

    suspend fun setCornerGestureProgressiveLayers(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_PROGRESSIVE_LAYERS] = enabled
    }

    suspend fun setCornerGestureSlotHaptic(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_SLOT_HAPTIC] = enabled
    }

    suspend fun setCornerGestureOffsetXDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_OFFSET_X_DP] =
            CornerGestureSettings.clampCornerOffsetDp(value)
    }

    suspend fun setCornerGestureOffsetYDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_OFFSET_Y_DP] =
            CornerGestureSettings.clampCornerOffsetDp(value)
    }

    suspend fun setCornerGestureShowSelectedName(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_SHOW_SELECTED_NAME] = enabled
    }

    suspend fun setCornerGestureShowEditButton(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_SHOW_EDIT_BUTTON] = enabled
    }

    suspend fun setCornerGestureSelectedHintIconSizeDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_SELECTED_HINT_ICON_SIZE_DP] =
            SelectedHintMetrics.clampIconSizeDp(value)
    }

    suspend fun setCornerGestureBackgroundStyle(style: Int) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_BACKGROUND_STYLE] =
            CornerGestureSettings.clampBackgroundStyle(style)
        // 清理旧壁纸模糊开关，避免读档回退到错误背景。
        it.remove(SettingsPreferenceKeys.CORNER_GESTURE_WALLPAPER_BLUR_ENABLED)
    }

    suspend fun setCornerGestureBlurDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_BLUR_DP] = CornerGestureSettings.clampBlurDp(value)
    }

    /** 轮盘背景模糊是否只覆盖轮盘区域。 */
    suspend fun setCornerGestureBlurWheelOnly(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_BLUR_WHEEL_ONLY] = enabled
    }

    /** 角轮盘背景是否跟随全局「全屏背景虚化」。 */
    suspend fun setCornerGestureFollowGlobalMaterial(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_FOLLOW_GLOBAL_MATERIAL] = enabled
    }

    suspend fun setCornerGestureDimPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.CORNER_GESTURE_DIM_PERCENT] = CornerGestureSettings.clampDimPercent(value)
    }

    suspend fun setCornerGestureUnifiedSlots(enabled: Boolean) = editor.edit { prefs ->
        if (enabled) {
            val left = CornerRadialMenuCodec.decode(
                prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOTS] ?: emptySet(),
                CornerRadialMenuCodec.defaultLeftSlots(),
            )
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = CornerRadialMenuCodec.encode(left)
            val leftSubMenus = CornerSlotSubMenuCodec.decode(
                prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOT_SUB_MENUS] ?: emptySet(),
                CornerSlotSubMenuCodec.defaultSlotSubMenus(),
            )
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOT_SUB_MENUS] =
                CornerSlotSubMenuCodec.encode(leftSubMenus)
        }
        prefs[SettingsPreferenceKeys.CORNER_GESTURE_UNIFIED_SLOTS] = enabled
    }

    suspend fun setCornerGestureEmptySlotBehavior(behavior: CornerEmptySlotBehavior) =
        editor.edit {
            it[SettingsPreferenceKeys.CORNER_GESTURE_EMPTY_SLOT_BEHAVIOR] = behavior.storageKey
        }

    suspend fun setCornerGestureInnerZoneAction(action: GestureAction) = editor.edit {
        val sanitized = CornerInnerZoneActionCodec.sanitize(action)
        it[SettingsPreferenceKeys.CORNER_GESTURE_INNER_ZONE_ACTION_PAYLOAD] =
            CornerInnerZoneActionCodec.encode(sanitized)
    }

    /**
     * 一次性写入整组槽位。
     *
     * 拖动换位如果逐槽位调 setCornerGesture*SlotAction，每次都是一次独立的
     * DataStore 事务 → 每次发一次设置 → 轮盘会把中间顺序画出来（图标一个一个挪）。
     * 这里用单个 edit 事务写完，只发一次设置。
     */
    suspend fun setCornerGestureSlots(isLeft: Boolean, actions: List<GestureAction>) = editor.edit { prefs ->
        if (actions.isEmpty() || actions.size > CornerRadialMenuCodec.MAX_SLOT_COUNT) return@edit
        val encoded = CornerRadialMenuCodec.encode(actions)
        if (isLeft) {
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOTS] = encoded
            if (prefs[SettingsPreferenceKeys.CORNER_GESTURE_UNIFIED_SLOTS] ?: true) {
                prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = encoded
            }
        } else {
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = encoded
        }
    }

    /**
     * 槽位换位时主槽位与二级菜单必须在同一个事务里写：
     * 分两次写会让轮盘先画出“槽位已换、菜单还留在原位”的中间态。
     */
    suspend fun setCornerGestureSlotsAndSubMenus(
        isLeft: Boolean,
        actions: List<GestureAction>,
        subMenus: List<CornerSlotSubMenuConfig>,
    ) = editor.edit { prefs ->
        if (actions.isEmpty() || actions.size > CornerRadialMenuCodec.MAX_SLOT_COUNT) return@edit
        val encodedSlots = CornerRadialMenuCodec.encode(actions)
        val encodedMenus = CornerSlotSubMenuCodec.encode(subMenus)
        if (isLeft) {
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOTS] = encodedSlots
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_LEFT_SLOT_SUB_MENUS] = encodedMenus
            if (prefs[SettingsPreferenceKeys.CORNER_GESTURE_UNIFIED_SLOTS] ?: true) {
                prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = encodedSlots
                prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOT_SUB_MENUS] = encodedMenus
            }
        } else {
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = encodedSlots
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOT_SUB_MENUS] = encodedMenus
        }
    }
    suspend fun setCornerGestureRightSlotAction(index: Int, action: GestureAction) = editor.edit { prefs ->
        val current = CornerRadialMenuCodec.decode(
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] ?: emptySet(),
            CornerRadialMenuCodec.defaultRightSlots(),
        )
        val updated = current.toMutableList()
        if (index in 0 until CornerRadialMenuCodec.MAX_SLOT_COUNT) {
            updated[index] = action
            prefs[SettingsPreferenceKeys.CORNER_GESTURE_RIGHT_SLOTS] = CornerRadialMenuCodec.encode(updated)
        }
    }

    suspend fun setHolographicLauncherTimeoutSeconds(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_TIMEOUT_SECONDS] = value.coerceIn(
            HolographicLauncherSettings.MIN_TIMEOUT_SECONDS,
            HolographicLauncherSettings.MAX_TIMEOUT_SECONDS,
        )
    }

    suspend fun setHolographicRotationSensitivity(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_ROTATION_SENSITIVITY] = value.coerceIn(
            HolographicLauncherSettings.MIN_ROTATION_SENSITIVITY,
            HolographicLauncherSettings.MAX_ROTATION_SENSITIVITY,
        )
    }

    suspend fun setHolographicHapticLevel(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_HAPTIC_LEVEL] = value.coerceIn(0, 3)
    }

    suspend fun setHolographicBackgroundStyle(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_BACKGROUND_STYLE] = value.coerceIn(
            HolographicLauncherSettings.BACKGROUND_BLUR,
            HolographicLauncherSettings.BACKGROUND_WALLPAPER_BLUR,
        )
    }

    suspend fun setHolographicBlurDp(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_BLUR_DP] = value.coerceIn(
            HolographicLauncherSettings.MIN_BLUR_DP,
            HolographicLauncherSettings.MAX_BLUR_DP,
        )
    }

    suspend fun setHolographicDimPercent(value: Int) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_DIM_PERCENT] = value.coerceIn(
            HolographicLauncherSettings.MIN_DIM_PERCENT,
            HolographicLauncherSettings.MAX_DIM_PERCENT,
        )
    }

    suspend fun addHolographicHiddenApp(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        current.add(packageName)
        it[SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES] = current
    }

    suspend fun removeHolographicHiddenApp(packageName: String) = editor.edit {
        val current = it[SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES]?.toMutableSet() ?: return@edit
        current.remove(packageName)
        it[SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES] = current
    }

    /** 全息启动器：切换「球面应用来源」模式（选中列表本身保留，切回来还在）。 */
    suspend fun setHolographicAppMode(mode: HolographicAppMode) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_APP_MODE] = mode.id
    }

    /**
     * 一次性迁移：把旧的「隐藏应用」黑名单并进选中列表，并把模式切到「排除选中应用」。
     *
     * 为什么必须有这一步：旧的隐藏列表过去只在 `HolographicAppMode.ALL` 下生效，而那个入口
     * 已经删掉了 —— 不搬的话老用户会卡在「应用仍然被隐藏、但再也改不了」的状态。
     *
     * 语义换算：旧可见集 = 全部应用 − hidden。新档位「排除选中应用」下
     * 可见集 = 全部应用 − selected，所以 `selected = hidden` 即行为完全不变。
     *
     * 只搬一次（并清掉旧键）：`selectedAppPackages` 已有内容时说明用户已经在新 UI 里挑过，
     * 此时以用户的新选择为准，不再用旧黑名单覆盖。
     */
    suspend fun migrateHolographicHiddenAppsOnce(
        installedPackages: Collection<String>,
    ): Boolean {
        var migrated = false
        editor.edit { prefs ->
            val legacyHidden = prefs[SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES]
            if (legacyHidden.isNullOrEmpty()) {
                // 没有旧数据也要清掉键，避免它被备份/恢复带回来又"幽灵生效"。
                prefs.remove(SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES)
                return@edit
            }
            val currentSelected = HolographicLauncherAppPackagesCodec.decode(
                prefs[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES]
            )
            prefs.remove(SettingsPreferenceKeys.HOLOGRAPHIC_HIDDEN_APP_PACKAGES)
            if (currentSelected.isNotEmpty()) {
                // 用户已在新 UI 挑过 → 旧黑名单作废，只清键。
                return@edit
            }
            // 只保留仍然装着、且确实在启动器列表里的包，避免把已卸载的包写进选中列表。
            val installed = installedPackages.toSet()
            val next = HolographicLauncherAppPackagesCodec.normalize(
                legacyHidden.filter { it in installed }
            )
            if (next.isEmpty()) return@edit
            prefs[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES] =
                HolographicLauncherAppPackagesCodec.encode(next)
            prefs[SettingsPreferenceKeys.HOLOGRAPHIC_APP_MODE] = HolographicAppMode.EXCLUDE_SELECTED.id
            migrated = true
        }
        return migrated
    }

    /** 全息启动器：把某个应用加入选中列表（追加到末尾，保持用户挑选顺序）。 */
    suspend fun addHolographicLauncherApp(packageName: String) = editor.edit {
        val current = HolographicLauncherAppPackagesCodec.decode(
            it[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES]
        )
        it[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES] =
            HolographicLauncherAppPackagesCodec.encode(current + packageName)
    }

    suspend fun removeHolographicLauncherApp(packageName: String) = editor.edit {
        val current = HolographicLauncherAppPackagesCodec.decode(
            it[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES]
        )
        if (packageName !in current) return@edit
        it[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES] =
            HolographicLauncherAppPackagesCodec.encode(current - packageName)
    }

    /** 全息启动器：整体替换选中列表（全选 / 取消全选）。 */
    suspend fun setHolographicLauncherApps(packageNames: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.HOLOGRAPHIC_LAUNCHER_APP_PACKAGES] =
            HolographicLauncherAppPackagesCodec.encode(packageNames)
    }

    suspend fun setDragDropFlowEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_ENABLED] = enabled
    }

    suspend fun setDragDropFlowPosition(position: DragDropFlowPosition) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_POSITION] = position.id
    }

    suspend fun setDragDropFlowRingPlateStyle(style: RingPlateStyle) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_PLATE_STYLE] = style.storageKey
    }

    suspend fun setDragDropFlowItemAnimation(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_ITEM_ANIMATION] = enabled
    }

    suspend fun setDragDropFlowTransitionZone(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_TRANSITION_ZONE] = enabled
    }

    suspend fun setDragDropFlowTransitionMs(ms: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_TRANSITION_MS] = ms.coerceIn(0, 1000)
    }

    suspend fun setDragDropFlowAutoTrack(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_AUTO_TRACK] = enabled
    }

    suspend fun setDragDropFlowExpandByDefault(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_EXPAND_BY_DEFAULT] = enabled
    }

    suspend fun setDragDropFlowMaxColumns(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_MAX_COLUMNS] = count.coerceIn(2, 8)
    }

    suspend fun setDragDropFlowGridColumns(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GRID_COLUMNS] = count.coerceIn(2, 15)
    }

    suspend fun setDragDropFlowHandleLengthDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_HANDLE_LENGTH_DP] =
            value.coerceIn(24f, 160f)
    }

    suspend fun setDragDropFlowHandleOffsetDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_HANDLE_OFFSET_DP] =
            value.coerceIn(-160f, 160f)
    }

    suspend fun setDragDropFlowActionTint(argb: Long) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_ACTION_TINT] = argb
    }

    suspend fun setDragDropFlowRing1Capacity(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING1_CAPACITY] = count.coerceIn(1, 12)
    }

    suspend fun setDragDropFlowRing2Capacity(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING2_CAPACITY] = count.coerceIn(1, 12)
    }

    suspend fun setDragDropFlowRing3Capacity(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING3_CAPACITY] = count.coerceIn(1, 12)
    }

    suspend fun setDragDropFlowRingCount(count: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_COUNT] = count.coerceIn(1, 3)
    }

    suspend fun setDragDropFlowShowLabels(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_SHOW_LABELS] = enabled
    }

    suspend fun setDragDropFlowRingAnchorMode(mode: RingAnchorMode) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_ANCHOR_MODE] = mode.storageKey
    }

    suspend fun setDragDropFlowRingOffsetYDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_OFFSET_Y_DP] = value.coerceIn(-200f, 200f)
    }

    suspend fun setDragDropFlowRingRadiusDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_RADIUS_DP] =
            value.coerceIn(DragDropFlowRingLimits.MIN_RADIUS_DP, DragDropFlowRingLimits.MAX_RADIUS_DP)
    }

    suspend fun setDragDropFlowRingIconSizeDp(value: Float) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_ICON_SIZE_DP] =
            value.coerceIn(DragDropFlowRingLimits.MIN_ICON_DP, DragDropFlowRingLimits.MAX_ICON_DP)
    }

    suspend fun setDragDropFlowHapticEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_HAPTIC] = enabled
    }

    suspend fun setDragDropFlowActionsInline(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_ACTIONS_INLINE] = enabled
    }

    /** 流转栏内置动作的展示顺序（action id 列表）。 */
    suspend fun setDragDropFlowActionOrder(order: List<String>) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_ACTION_ORDER] =
            order.filter { id -> id.isNotBlank() }.joinToString(",")
    }

    suspend fun setDragDropFlowGlobalPressEnabled(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_ENABLED] = enabled
    }

    suspend fun setDragDropFlowGlobalPressTimeout(timeoutMs: Int) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_TIMEOUT] = timeoutMs
    }

    suspend fun setDragDropFlowGlobalPressVibrate(vibrate: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_VIBRATE] = vibrate
    }

    suspend fun setDragDropFlowGlobalPressImmediate(immediate: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_IMMEDIATE] = immediate
        // 「长按松手取词」占用原地长按的松手判定，两者互斥：打开任一项就关掉另一项。
        if (immediate) {
            it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_RELEASE_PICK] = false
        }
    }

    suspend fun setDragDropFlowGlobalPressReleasePick(enabled: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_RELEASE_PICK] = enabled
        if (enabled) {
            it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_IMMEDIATE] = false
        }
    }

    suspend fun setDragDropFlowGlobalPressEarlyText(earlyText: Boolean) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_EARLY_TEXT] = earlyText
    }

    suspend fun setDragDropFlowGlobalPressWhitelist(whitelist: String) = editor.edit {
        it[SettingsPreferenceKeys.DRAG_DROP_FLOW_GLOBAL_PRESS_WHITELIST] = whitelist
    }
}
