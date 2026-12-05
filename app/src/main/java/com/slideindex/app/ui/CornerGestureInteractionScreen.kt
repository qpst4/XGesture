package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.SelectedHintMetrics
import com.slideindex.app.overlay.corner.CornerWheelLayout
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CornerGestureSettings
import com.slideindex.app.settings.CornerRadialMenuCodec
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingExpandableSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CornerGestureInteractionScreen(
    settings: AppSettings,
    serviceEnabled: Boolean,
    onBack: () -> Unit,
    onVerticalEdgeWidthChange: (Float) -> Unit,
    onVerticalEdgeHeightChange: (Float) -> Unit,
    onHorizontalEdgeWidthChange: (Float) -> Unit,
    onHorizontalEdgeHeightChange: (Float) -> Unit,
    onZonePreviewStart: () -> Unit = {},
    onZonePreviewStop: () -> Unit = {},
    onZonePreviewDimensionsChange: (
        verticalEdgeWidthDp: Float,
        verticalEdgeHeightDp: Float,
        horizontalEdgeWidthDp: Float,
        horizontalEdgeHeightDp: Float
    ) -> Unit = { _, _, _, _ -> },
    onTriggerSlopChange: (Float) -> Unit,
    onHideInLandscapeChange: (Boolean) -> Unit,
    onLandscapePreventFalseTouchChange: (Boolean) -> Unit,
    onOverrideSystemNavChange: (Boolean) -> Unit,
    onInnerDiameterChange: (Float) -> Unit,
    onCornerOffsetXChange: (Float) -> Unit,
    onCornerOffsetYChange: (Float) -> Unit,
    onRingSpacingChange: (Float) -> Unit,
    onBubbleSizeChange: (Float) -> Unit,
    onSlotIconShapeChange: (PanelIconShape) -> Unit,
    onCancelOutsideWheelChange: (Boolean) -> Unit,
    onProgressiveLayersChange: (Boolean) -> Unit,
    onSlotHapticChange: (Boolean) -> Unit = {},
    onShowSelectedNameChange: (Boolean) -> Unit,
    onShowEditButtonChange: (Boolean) -> Unit = {},
    onSelectedHintIconSizeChange: (Int) -> Unit,
    onBackgroundStyleChange: (Int) -> Unit = {},
    onBlurDpChange: (Int) -> Unit = {},
    onDimPercentChange: (Int) -> Unit = {},
    onFollowGlobalMaterialChange: (Boolean) -> Unit = {},
    onBlurWheelOnlyChange: (Boolean) -> Unit = {},
) {
    val corner = settings.cornerGestureSettings

    val zoneControlsEnabled = serviceEnabled && corner.enabled

    var previewVerticalWidthDp by remember { mutableFloatStateOf(corner.verticalEdgeWidthDp) }
    var previewVerticalHeightDp by remember { mutableFloatStateOf(corner.verticalEdgeHeightDp) }
    var previewHorizontalWidthDp by remember { mutableFloatStateOf(corner.horizontalEdgeWidthDp) }
    var previewHorizontalHeightDp by remember { mutableFloatStateOf(corner.horizontalEdgeHeightDp) }

    LaunchedEffect(
        corner.verticalEdgeWidthDp,
        corner.verticalEdgeHeightDp,
        corner.horizontalEdgeWidthDp,
        corner.horizontalEdgeHeightDp
    ) {
        previewVerticalWidthDp = corner.verticalEdgeWidthDp
        previewVerticalHeightDp = corner.verticalEdgeHeightDp
        previewHorizontalWidthDp = corner.horizontalEdgeWidthDp
        previewHorizontalHeightDp = corner.horizontalEdgeHeightDp
    }

    fun pushZonePreview() {
        onZonePreviewDimensionsChange(
            previewVerticalWidthDp,
            previewVerticalHeightDp,
            previewHorizontalWidthDp,
            previewHorizontalHeightDp
        )
    }

    DisposableEffect(Unit) {
        onDispose { onZonePreviewStop() }
    }

    val triggerSectionTitle = stringResource(R.string.corner_gesture_trigger_section)
    val zonePreviewHint = stringResource(R.string.corner_gesture_zone_preview_hint)
    val behaviorSectionTitle = stringResource(R.string.corner_gesture_behavior_section)
    val appearanceSectionTitle = stringResource(R.string.corner_gesture_appearance_section)
    val wheelSectionTitle = stringResource(R.string.corner_gesture_wheel_section)

    // 「分发与雷达行为」那种折叠控制台：默认折叠，标题行给当前状态摘要。
    // rememberSaveable：转屏/进程重建后保留用户展开过的状态。
    var triggerExpanded by rememberSaveable { mutableStateOf(false) }
    var wheelExpanded by rememberSaveable { mutableStateOf(false) }
    val triggerSummary = stringResource(
        R.string.corner_gesture_trigger_summary,
        if (corner.leftEnabled) 1 else 0,
        if (corner.rightEnabled) 1 else 0,
        corner.triggerSlopDp.roundToInt(),
    )
    val wheelSummary = stringResource(
        R.string.corner_gesture_wheel_summary,
        corner.innerDiameterDp.roundToInt(),
        corner.ringSpacingDp.roundToInt(),
        corner.bubbleSizeDp.roundToInt(),
    )

    SettingsScreenScaffold(
        title = stringResource(R.string.corner_gesture_interaction_appearance_title),
        subtitle = stringResource(R.string.corner_gesture_interaction_appearance_desc),
        onBack = onBack
    ) {
        settingsLazyTipCard(key = "corner-zone-preview-hint",
            text = zonePreviewHint
        )
        item(key = "corner-trigger-header") {
            CardSegment(isFirst = true, isLast = !triggerExpanded, modifier = Modifier.animateItem(), outerHorizontalPadding = 12.dp) {
                BasicComponent(
                    title = triggerSectionTitle,
                    summary = triggerSummary,
                    onClick = { triggerExpanded = !triggerExpanded },
                    endActions = {
                        Icon(
                            imageVector = if (triggerExpanded) {
                                Icons.Filled.ExpandLess
                            } else {
                                Icons.Filled.ExpandMore
                            },
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    },
                )
            }
        }
        if (triggerExpanded) {
        groupedCardItems(
            keyPrefix = "corner-trigger",
            animateItems = true,
            firstSegmentAttached = true,
            items = buildList {
                add(
                    settingsCardScopeItem("vertical-edge-height") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_vertical_edge_height),
                            value = corner.verticalEdgeHeightDp,
                            valueRange = 0f..200f,
                            steps = 31,
                            enabled = zoneControlsEnabled,
                            label = "",
                            formatLabel = { "${it.roundToInt()} dp" },
                            triggersLayoutPreview = true,
                            onLayoutPreviewStart = onZonePreviewStart,
                            onLayoutPreviewStop = onZonePreviewStop,
                            onLayoutPreviewValueChange = { value ->
                                previewVerticalHeightDp = value
                                pushZonePreview()
                            },
                            onValueChange = onVerticalEdgeHeightChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("vertical-edge-width") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_vertical_edge_width),
                            value = corner.verticalEdgeWidthDp,
                            valueRange = 0f..120f,
                            steps = 21,
                            enabled = zoneControlsEnabled,
                            label = "",
                            formatLabel = { "${it.roundToInt()} dp" },
                            triggersLayoutPreview = true,
                            onLayoutPreviewStart = onZonePreviewStart,
                            onLayoutPreviewStop = onZonePreviewStop,
                            onLayoutPreviewValueChange = { value ->
                                previewVerticalWidthDp = value
                                pushZonePreview()
                            },
                            onValueChange = onVerticalEdgeWidthChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("horizontal-edge-height") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_horizontal_edge_height),
                            value = corner.horizontalEdgeHeightDp,
                            valueRange = 0f..160f,
                            steps = 23,
                            enabled = zoneControlsEnabled,
                            label = "",
                            formatLabel = { "${it.roundToInt()} dp" },
                            triggersLayoutPreview = true,
                            onLayoutPreviewStart = onZonePreviewStart,
                            onLayoutPreviewStop = onZonePreviewStop,
                            onLayoutPreviewValueChange = { value ->
                                previewHorizontalHeightDp = value
                                pushZonePreview()
                            },
                            onValueChange = onHorizontalEdgeHeightChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("horizontal-edge-width") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_horizontal_edge_width),
                            value = corner.horizontalEdgeWidthDp,
                            valueRange = 0f..160f,
                            steps = 31,
                            enabled = zoneControlsEnabled,
                            label = "",
                            formatLabel = { "${it.roundToInt()} dp" },
                            triggersLayoutPreview = true,
                            onLayoutPreviewStart = onZonePreviewStart,
                            onLayoutPreviewStop = onZonePreviewStop,
                            onLayoutPreviewValueChange = { value ->
                                previewHorizontalWidthDp = value
                                pushZonePreview()
                            },
                            onValueChange = onHorizontalEdgeWidthChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("trigger-slop") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_trigger_slop),
                            value = corner.triggerSlopDp,
                            valueRange = 24f..96f,
                            steps = 17,
                            enabled = serviceEnabled && corner.enabled,
                            label = stringResource(
                                R.string.corner_gesture_zone_dp_value,
                                corner.triggerSlopDp.roundToInt()
                            ),
                            onValueChange = onTriggerSlopChange
                        )
                    }
                )
            }
        )
        }
        item(key = "corner-wheel-header") {
            CardSegment(isFirst = true, isLast = !wheelExpanded, modifier = Modifier.animateItem(), outerHorizontalPadding = 12.dp) {
                BasicComponent(
                    title = wheelSectionTitle,
                    summary = wheelSummary,
                    onClick = { wheelExpanded = !wheelExpanded },
                    endActions = {
                        Icon(
                            imageVector = if (wheelExpanded) {
                                Icons.Filled.ExpandLess
                            } else {
                                Icons.Filled.ExpandMore
                            },
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    },
                )
            }
        }
        if (wheelExpanded) {
        groupedCardItems(
            keyPrefix = "corner-wheel",
            animateItems = true,
            firstSegmentAttached = true,
            items = buildList {
                add(
                    settingsCardScopeItem("inner-diameter") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_inner_diameter),
                            value = corner.innerDiameterDp,
                            valueRange = CornerGestureSettings.INNER_DIAMETER_RANGE_DP,
                            // 固定 5dp 一档；量程不再跟着别的设置变。
                            steps = (
                                (CornerGestureSettings.INNER_DIAMETER_RANGE_DP.endInclusive -
                                    CornerGestureSettings.INNER_DIAMETER_RANGE_DP.start) / 5f
                                ).roundToInt() - 1,
                            enabled = serviceEnabled && corner.enabled,
                            label = stringResource(
                                R.string.corner_gesture_zone_dp_value,
                                corner.innerDiameterDp.roundToInt()
                            ),
                            onValueChange = onInnerDiameterChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("corner-offset-x") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_offset_x),
                            value = corner.cornerOffsetXDp,
                            valueRange = -120f..120f,
                            steps = 23,
                            enabled = serviceEnabled && corner.enabled,
                            label = stringResource(
                                R.string.corner_gesture_zone_dp_value,
                                corner.cornerOffsetXDp.roundToInt(),
                            ),
                            onValueChange = onCornerOffsetXChange,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("corner-offset-y") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_offset_y),
                            value = corner.cornerOffsetYDp,
                            valueRange = -120f..120f,
                            steps = 23,
                            enabled = serviceEnabled && corner.enabled,
                            label = stringResource(
                                R.string.corner_gesture_zone_dp_value,
                                corner.cornerOffsetYDp.roundToInt(),
                            ),
                            onValueChange = onCornerOffsetYChange,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("ring-spacing") {
                        // 下限 = 气泡直径：小于它相邻两环必然重叠。
                        val spacingMinDp = (corner.bubbleSizeDp * 2f)
                            .coerceAtMost(CornerGestureSettings.MAX_RING_SPACING_DP)
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_ring_spacing),
                            value = corner.ringSpacingDp.coerceIn(
                                spacingMinDp,
                                CornerGestureSettings.MAX_RING_SPACING_DP,
                            ),
                            valueRange = spacingMinDp..CornerGestureSettings.MAX_RING_SPACING_DP,
                            // 1dp 一档：层间距是精调项，5dp 档对不齐 58dp 这类值。
                            steps = (CornerGestureSettings.MAX_RING_SPACING_DP - spacingMinDp).roundToInt().coerceAtLeast(1) - 1,
                            enabled = serviceEnabled && corner.enabled,
                            // 顺带把推导出来的轮盘外沿显示出来，尺寸不再靠猜。
                            label = stringResource(
                                R.string.corner_gesture_ring_spacing_value,
                                corner.ringSpacingDp.roundToInt(),
                                CornerWheelLayout.wheelOuterEdgeDp(corner).roundToInt(),
                            ),
                            onValueChange = onRingSpacingChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("bubble-size") {
                        SettingsSliderRow(
                            title = stringResource(R.string.corner_gesture_bubble_size),
                            value = corner.bubbleSizeDp,
                            valueRange = 12f..28f,
                            steps = 15,
                            enabled = serviceEnabled && corner.enabled,
                            label = stringResource(
                                R.string.corner_gesture_zone_dp_value,
                                corner.bubbleSizeDp.roundToInt()
                            ),
                            onValueChange = onBubbleSizeChange
                        )
                    }
                )
            }
        )
        }
        settingsLazySmallTitle(
            key = "corner-behavior-section",
            title = behaviorSectionTitle
        )
        groupedCardItems(
            keyPrefix = "corner-behavior",
            animateItems = true,
            items = buildList {
                add(
                    settingsCardScopeItem("hide-landscape") {
                        SettingSwitchRow(
                            title = stringResource(R.string.corner_gesture_hide_landscape),
                            subtitle = stringResource(R.string.corner_gesture_hide_landscape_desc),
                            checked = corner.hideInLandscape,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onHideInLandscapeChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("landscape-prevent-false-touch") {
                        SettingSwitchRow(
                            title = stringResource(R.string.corner_gesture_landscape_prevent_false_touch),
                            subtitle = stringResource(R.string.corner_gesture_landscape_prevent_false_touch_desc),
                            checked = corner.landscapePreventFalseTouch,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onLandscapePreventFalseTouchChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("override-system-nav") {
                        SettingSwitchRow(
                            title = stringResource(R.string.corner_gesture_override_system_nav),
                            subtitle = stringResource(R.string.corner_gesture_override_system_nav_desc),
                            checked = corner.overrideSystemNav,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onOverrideSystemNavChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("cancel-outside-wheel") {
                        SettingSwitchRow(
                            title = stringResource(R.string.corner_gesture_cancel_outside_wheel),
                            subtitle = stringResource(R.string.corner_gesture_cancel_outside_wheel_desc),
                            checked = corner.cancelOutsideWheel,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onCancelOutsideWheelChange
                        )
                    }
                )
            }
        )
        settingsLazySmallTitle(
            key = "corner-appearance-section",
            title = appearanceSectionTitle
        )
        groupedCardItems(
            keyPrefix = "corner-appearance",
            animateItems = true,
            items = buildList {
                add(
                    settingsCardScopeItem("corner-follow-global") {
                        // 开关关掉时才需要自定义：用 expandWhenChecked = false 让四行跟着展开/收起。
                        SettingExpandableSwitchRow(
                            title = stringResource(R.string.corner_gesture_follow_global_title),
                            subtitle = stringResource(R.string.corner_gesture_follow_global_desc),
                            checked = corner.followGlobalMaterial,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onFollowGlobalMaterialChange,
                            expandWhenChecked = false,
                            expandedContent = {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    SettingDropdownRow(
                                        title = stringResource(R.string.corner_gesture_background_style),
                                        items = listOf(
                                            stringResource(R.string.corner_gesture_background_none),
                                            stringResource(R.string.corner_gesture_background_blur),
                                            stringResource(R.string.corner_gesture_background_black),
                                        ),
                                        selectedIndex = listOf(
                                            CornerGestureSettings.BACKGROUND_NONE,
                                            CornerGestureSettings.BACKGROUND_BLUR,
                                            CornerGestureSettings.BACKGROUND_BLACK,
                                        ).indexOf(corner.backgroundStyle).coerceAtLeast(0),
                                        enabled = serviceEnabled && corner.enabled,
                                        onSelectedIndexChange = { index ->
                                            listOf(
                                                CornerGestureSettings.BACKGROUND_NONE,
                                                CornerGestureSettings.BACKGROUND_BLUR,
                                                CornerGestureSettings.BACKGROUND_BLACK,
                                            ).getOrNull(index)?.let(onBackgroundStyleChange)
                                        },
                                    )
                                    SettingsSliderRow(
                                        title = stringResource(R.string.corner_gesture_blur_strength),
                                        value = corner.blurDp.toFloat(),
                                        valueRange = CornerGestureSettings.MIN_BLUR_DP.toFloat()..
                                            CornerGestureSettings.MAX_BLUR_DP.toFloat(),
                                        steps = CornerGestureSettings.MAX_BLUR_DP -
                                            CornerGestureSettings.MIN_BLUR_DP - 1,
                                        enabled = serviceEnabled && corner.enabled &&
                                            corner.backgroundStyle == CornerGestureSettings.BACKGROUND_BLUR,
                                        label = stringResource(
                                            R.string.corner_gesture_zone_dp_value,
                                            corner.blurDp,
                                        ),
                                        onValueChange = { onBlurDpChange(it.roundToInt()) },
                                    )
                                    SettingsSliderRow(
                                        title = stringResource(R.string.corner_gesture_dim_percent),
                                        value = corner.dimPercent.toFloat(),
                                        valueRange = CornerGestureSettings.MIN_DIM_PERCENT.toFloat()..
                                            CornerGestureSettings.MAX_DIM_PERCENT.toFloat(),
                                        steps = CornerGestureSettings.MAX_DIM_PERCENT -
                                            CornerGestureSettings.MIN_DIM_PERCENT - 1,
                                        enabled = serviceEnabled && corner.enabled,
                                        label = stringResource(
                                            R.string.corner_gesture_percent_value,
                                            corner.dimPercent,
                                        ),
                                        onValueChange = { onDimPercentChange(it.roundToInt()) },
                                    )
                                    SettingSwitchRow(
                                        title = stringResource(R.string.corner_gesture_blur_wheel_only),
                                        subtitle = stringResource(R.string.corner_gesture_blur_wheel_only_desc),
                                        checked = corner.blurWheelOnly,
                                        enabled = serviceEnabled && corner.enabled &&
                                            corner.backgroundStyle == CornerGestureSettings.BACKGROUND_BLUR,
                                        onCheckedChange = onBlurWheelOnlyChange,
                                    )
                                }
                            },
                        )
                    }
                )
                add(
                    settingsCardScopeItem("slot-icon-shape") {
                        val shapes = remember {
                            listOf(
                                PanelIconShape.FOLLOW_GLOBAL to R.string.icon_shape_follow_global,
                                PanelIconShape.SQUIRCLE to R.string.fv_icon_shape_squircle,
                                PanelIconShape.CIRCLE to R.string.fv_icon_shape_circle,
                                PanelIconShape.ROUNDED_RECT to R.string.fv_icon_shape_rounded_rect,
                                PanelIconShape.ORIGINAL to R.string.fv_icon_shape_original,
                            )
                        }
                        SettingDropdownRow(
                            title = stringResource(R.string.corner_gesture_slot_icon_shape),
                            subtitle = stringResource(
                                shapes.firstOrNull { it.first == corner.slotIconShape }?.second
                                    ?: R.string.icon_shape_follow_global,
                            ),
                            items = shapes.map { stringResource(it.second) },
                            selectedIndex = shapes.indexOfFirst { it.first == corner.slotIconShape }
                                .coerceAtLeast(0),
                            enabled = serviceEnabled && corner.enabled,
                            onSelectedIndexChange = { index ->
                                shapes.getOrNull(index)?.first?.let(onSlotIconShapeChange)
                            },
                        )
                    }
                )
                add(
                    settingsCardScopeItem("progressive-layers") {
                        SettingSwitchRow(
                            title = stringResource(R.string.corner_gesture_progressive_layers),
                            subtitle = stringResource(R.string.corner_gesture_progressive_layers_desc),
                            checked = corner.progressiveLayers,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onProgressiveLayersChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("show-selected-name") {
                        SettingExpandableSwitchRow(
                            title = stringResource(R.string.corner_gesture_show_selected_name),
                            subtitle = stringResource(R.string.corner_gesture_show_selected_name_desc),
                            checked = corner.showSelectedName,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onShowSelectedNameChange,
                            expandedContent = {
                                SettingsSliderRow(
                                    title = stringResource(R.string.corner_gesture_selected_hint_icon_size),
                                    value = corner.selectedHintIconSizeDp.toFloat(),
                                    valueRange = SelectedHintMetrics.MIN_ICON_SIZE_DP.toFloat()..
                                        SelectedHintMetrics.MAX_ICON_SIZE_DP.toFloat(),
                                    steps = SelectedHintMetrics.MAX_ICON_SIZE_DP - SelectedHintMetrics.MIN_ICON_SIZE_DP - 1,
                                    enabled = serviceEnabled && corner.enabled && corner.showSelectedName,
                                    label = stringResource(
                                        R.string.selected_hint_icon_size_value,
                                        corner.selectedHintIconSizeDp
                                    ),
                                    onValueChange = { onSelectedHintIconSizeChange(it.roundToInt()) }
                                )
                            }
                        )
                    }
                )
                add(
                    settingsCardScopeItem("show-edit-button") {
                        SettingSwitchRow(
                            title = stringResource(R.string.corner_gesture_show_edit_button),
                            subtitle = stringResource(R.string.corner_gesture_show_edit_button_desc),
                            checked = corner.showEditButton,
                            enabled = serviceEnabled && corner.enabled,
                            onCheckedChange = onShowEditButtonChange,
                        )
                    }
                )
            },
        )
    }
}
