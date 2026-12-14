package com.slideindex.app.ui

import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.SymbolsIcon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.FloatingPointerDesignPreview
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FloatingPointerDesign
import com.slideindex.app.settings.FloatingPointerTrailType
import com.slideindex.app.ui.animationstyle.AnimationStyleColorPickerDialog
import com.slideindex.app.ui.animationstyle.AnimationStyleColorRow
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingExpandableSwitchRow
import com.slideindex.app.ui.settings.components.SettingSpinnerRow
import com.slideindex.app.ui.settings.components.SettingsCardRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsGroupedRowBackground
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.DropdownItem
import kotlin.math.roundToInt

/** 文本态边框风格（id 与 SettingsPreferenceKeys 里存的整数一致）。 */
private enum class TextBorderStyleUi(val id: Int) {
    SOLID(0),
    DASH(1),
    LONG_DASH(2),
    DOT(3),
    ;

    companion object {
        fun fromId(id: Int): TextBorderStyleUi = entries.firstOrNull { it.id == id } ?: SOLID
    }
}

private enum class PointerColorTarget {
    Ring,
    Fill,
    Dot,
    Trail,
    Ripple,

    /** 文本识别态：指针颜色。 */
    TextPointer,

    /** 文本识别态：文本标识图标颜色。 */
    TextIcon,

    /** 文本识别态：控件边框颜色。 */
    TextBorder,

    /** 文本识别态：文本标识图标的背景色。 */
    TextIconBg,

    /** 文本识别态：控件填充色。 */
    TextFill,

    /** 普通控件高亮：边框色。 */
    HoverBorder,

    /** 普通控件高亮：填充色。 */
    HoverFill,

    /** 截图态：框选边框色。 */
    CaptureBorder,

    /** 截图态：框选填充色。 */
    CaptureFill,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingPointerPointerSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onPointerDiameterChange: (Float) -> Unit,
    onRingThicknessChange: (Float) -> Unit,
    onDotDiameterChange: (Float) -> Unit,
    onRingColorChange: (Int) -> Unit,
    onFillColorChange: (Int) -> Unit,
    onDotColorChange: (Int) -> Unit,
    onClickVisualFeedbackChange: (Boolean) -> Unit,
    onClickHapticChange: (Boolean) -> Unit,
    onRippleColorChange: (Int) -> Unit,
    onTextPointerColorChange: (Int) -> Unit,
    onTextIconColorChange: (Int) -> Unit,
    onTextIconBgColorChange: (Int) -> Unit,
    onTextBorderColorChange: (Int) -> Unit,
    onTextFillColorChange: (Int) -> Unit,
    onHoverBorderColorChange: (Int) -> Unit,
    onHoverBorderStyleChange: (Int) -> Unit,
    onHoverFillColorChange: (Int) -> Unit,
    onCaptureBorderColorChange: (Int) -> Unit,
    onCaptureBorderStyleChange: (Int) -> Unit,
    onTextBorderFlowChange: (Boolean) -> Unit,
    onHoverBorderFlowChange: (Boolean) -> Unit,
    onCaptureBorderFlowChange: (Boolean) -> Unit,
    onTextBorderFlowSpeedChange: (Int) -> Unit,
    onHoverBorderFlowSpeedChange: (Int) -> Unit,
    onCaptureBorderFlowSpeedChange: (Int) -> Unit,
    onTextBorderCornerChange: (Int) -> Unit,
    onHoverBorderCornerChange: (Int) -> Unit,
    onCaptureBorderCornerChange: (Int) -> Unit,
    onCaptureFillColorChange: (Int) -> Unit,
    onTextBorderStyleChange: (Int) -> Unit,
    onTextIconTextChange: (String) -> Unit,
    onTextIconBackgroundEnabledChange: (Boolean) -> Unit,
    onRippleSizeChange: (Float) -> Unit,
    onRippleDurationChange: (Int) -> Unit,
    onTrailTypeChange: (FloatingPointerTrailType) -> Unit,
    onTrailDurationChange: (Int) -> Unit,
    onTrailColorChange: (Int) -> Unit,
    onHideWhenReleasedChange: (Boolean) -> Unit,
    onPointerDesignChange: (FloatingPointerDesign) -> Unit,
    onResetVisualDefaults: () -> Unit
) {
    var colorTarget by remember { mutableStateOf<PointerColorTarget?>(null) }
    var pickerInitialColor by remember { mutableIntStateOf(0) }
    var pointerSizeDragging by remember { mutableStateOf(false) }
    var previewPointerDiameterPx by remember {
        mutableFloatStateOf(settings.floatingPointerPointerDiameterPx)
    }
    var previewRingThicknessPx by remember {
        mutableFloatStateOf(settings.floatingPointerRingThicknessPx)
    }
    var previewDotDiameterPx by remember {
        mutableFloatStateOf(settings.floatingPointerDotDiameterPx)
    }
    val density = LocalDensity.current.density
    val resources = LocalResources.current
    val formatPxDpLabel = remember(density, resources) {
        { px: Float ->
            resources.getString(
                R.string.floating_pointer_size_px_dp_value,
                px.roundToInt(),
                px / density
            )
        }
    }
    val selectedDesign = FloatingPointerDesign.fromId(settings.floatingPointerDesignId)
    val trailType = FloatingPointerTrailType.fromId(settings.floatingPointerTrailTypeId)

    LaunchedEffect(
        settings.floatingPointerPointerDiameterPx,
        settings.floatingPointerRingThicknessPx,
        settings.floatingPointerDotDiameterPx
    ) {
        if (!pointerSizeDragging) {
            previewPointerDiameterPx = settings.floatingPointerPointerDiameterPx
            previewRingThicknessPx = settings.floatingPointerRingThicknessPx
            previewDotDiameterPx = settings.floatingPointerDotDiameterPx
        }
    }

    val previewSettings = settings.copy(
        floatingPointer = settings.floatingPointer.copy(
            floatingPointerPointerDiameterPx = previewPointerDiameterPx,
            floatingPointerRingThicknessPx = previewRingThicknessPx,
            floatingPointerDotDiameterPx = previewDotDiameterPx
        )
    )

    @Composable
    fun pxDpLabel(px: Float): String = formatPxDpLabel(px)

    AnimationStyleColorPickerDialog(
        show = colorTarget != null,
        initialColor = pickerInitialColor,
        onDismissRequest = { colorTarget = null },
        onColorPicked = { color ->
            when (colorTarget) {
                PointerColorTarget.Ring -> onRingColorChange(color)
                PointerColorTarget.Fill -> onFillColorChange(color)
                PointerColorTarget.Dot -> onDotColorChange(color)
                PointerColorTarget.Trail -> onTrailColorChange(color)
                PointerColorTarget.Ripple -> onRippleColorChange(color)
                PointerColorTarget.TextPointer -> onTextPointerColorChange(color)
                PointerColorTarget.TextIcon -> onTextIconColorChange(color)
                PointerColorTarget.TextIconBg -> onTextIconBgColorChange(color)
                PointerColorTarget.TextBorder -> onTextBorderColorChange(color)
                PointerColorTarget.TextFill -> onTextFillColorChange(color)
                PointerColorTarget.HoverBorder -> onHoverBorderColorChange(color)
                PointerColorTarget.HoverFill -> onHoverFillColorChange(color)
                PointerColorTarget.CaptureBorder -> onCaptureBorderColorChange(color)
                PointerColorTarget.CaptureFill -> onCaptureFillColorChange(color)
                null -> Unit
            }
            colorTarget = null
        }
    )

    val designEntries = FloatingPointerDesign.entries
    val selectedDesignIndex = designEntries.indexOf(selectedDesign).coerceAtLeast(0)

    val previewSectionTitle = stringResource(R.string.floating_pointer_preview_section)
    val designSectionTitle = stringResource(R.string.floating_pointer_design_section)
    val pointerSectionTitle = stringResource(R.string.floating_pointer_settings_section_pointer)
    val visualFeedbackSectionTitle = stringResource(R.string.floating_pointer_visual_feedback_section)
    val trailSectionTitle = stringResource(R.string.floating_pointer_trail_section)
    val textModeSectionTitle = stringResource(R.string.floating_pointer_text_mode_section)
    val captureSectionTitle = stringResource(R.string.floating_pointer_capture_section)
    // 「文本标识图标内容」编辑弹窗：文本 / emoji，默认 A。
    var iconTextDraft by remember { mutableStateOf<String?>(null) }
    val otherSectionTitle = stringResource(R.string.floating_pointer_settings_section_other)

    SettingsScreenScaffold(
        title = stringResource(R.string.floating_pointer_pointer_settings_title),
        onBack = onBack
    ) {
        settingsLazySmallTitle(key = "fp-preview-section", title = previewSectionTitle)
        item(key = "floating-pointer-preview") {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 4.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                FloatingPointerDesignPreview(settings = previewSettings)
            }
        }

        settingsLazySmallTitle(key = "fp-design-section", title = designSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-pointer-design",
            items = buildList {
                add(
                    settingsCardScopeItem("design-spinner") {
                        SettingSpinnerRow(
                            title = stringResource(R.string.floating_pointer_design_section),
                            subtitle = stringResource(selectedDesign.labelResId),
                            dialogButtonText = stringResource(R.string.cancel),
                            items = designEntries.map { design ->
                                DropdownItem(
                                    text = stringResource(design.labelResId),
                                    icon = { iconModifier ->
                                        PointerDesignThumbnail(
                                            design = design,
                                            settings = settings,
                                            selected = design == selectedDesign,
                                            modifier = iconModifier
                                        )
                                    }
                                )
                            },
                            selectedIndex = selectedDesignIndex,
                            onSelectedIndexChange = { index -> onPointerDesignChange(designEntries[index]) }
                        )
                    }
                )
            }
        )

        settingsLazySmallTitle(key = "fp-pointer-section", title = pointerSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-pointer-size",
            items = buildList {
                add(
                    settingsCardScopeItem("pointer-size") {
                        SettingsSliderRow(
                            title = stringResource(R.string.floating_pointer_pointer_size),
                            value = settings.floatingPointerPointerDiameterPx,
                            valueRange = 48f..120f,
                            steps = 17,
                            enabled = true,
                            label = stringResource(
                                R.string.floating_pointer_size_px_value,
                                settings.floatingPointerPointerDiameterPx.roundToInt()
                            ),
                            triggersLayoutPreview = true,
                            onLayoutPreviewStart = { pointerSizeDragging = true },
                            onLayoutPreviewStop = { pointerSizeDragging = false },
                            onLayoutPreviewValueChange = { previewPointerDiameterPx = it },
                            onValueChange = onPointerDiameterChange
                        )
                    }
                )
                if (selectedDesign.isRing) {
                    add(
                        settingsCardScopeItem("ring-thickness") {
                            SettingsSliderRow(
                                title = stringResource(R.string.floating_pointer_ring_thickness),
                                value = settings.floatingPointerRingThicknessPx,
                                valueRange = 4f..24f,
                                steps = 19,
                                enabled = true,
                                label = pxDpLabel(settings.floatingPointerRingThicknessPx),
                                formatLabel = formatPxDpLabel,
                                triggersLayoutPreview = true,
                                onLayoutPreviewStart = { pointerSizeDragging = true },
                                onLayoutPreviewStop = { pointerSizeDragging = false },
                                onLayoutPreviewValueChange = { previewRingThicknessPx = it },
                                onValueChange = onRingThicknessChange
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("dot-diameter") {
                            SettingsSliderRow(
                                title = stringResource(R.string.floating_pointer_dot_diameter),
                                value = settings.floatingPointerDotDiameterPx,
                                valueRange = 2f..24f,
                                steps = 21,
                                enabled = true,
                                label = pxDpLabel(settings.floatingPointerDotDiameterPx),
                                formatLabel = formatPxDpLabel,
                                triggersLayoutPreview = true,
                                onLayoutPreviewStart = { pointerSizeDragging = true },
                                onLayoutPreviewStop = { pointerSizeDragging = false },
                                onLayoutPreviewValueChange = { previewDotDiameterPx = it },
                                onValueChange = onDotDiameterChange
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("ring-color") {
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_ring_color),
                                color = settings.floatingPointerRingColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerRingColorArgb
                                    colorTarget = PointerColorTarget.Ring
                                }
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("fill-color") {
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_fill_color),
                                subtitle = stringResource(R.string.floating_pointer_fill_color_desc),
                                color = settings.floatingPointerFillColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerFillColorArgb
                                    colorTarget = PointerColorTarget.Fill
                                }
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("dot-color") {
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_dot_color),
                                color = settings.floatingPointerDotColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerDotColorArgb
                                    colorTarget = PointerColorTarget.Dot
                                }
                            )
                        }
                    )
                }
            }
        )

        settingsLazySmallTitle(key = "fp-visual-feedback-section", title = visualFeedbackSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-visual-feedback",
            items = buildList {
                add(
                    settingsCardScopeItem("click-haptic") {
                        SettingSwitchRow(
                            title = stringResource(R.string.floating_pointer_click_haptic),
                            subtitle = stringResource(R.string.floating_pointer_click_haptic_desc),
                            checked = settings.floatingPointerClickHapticEnabled,
                            enabled = true,
                            onCheckedChange = onClickHapticChange
                        )
                    }
                )
                add(
                    settingsCardScopeItem("click-visual-feedback") {
                        SettingExpandableSwitchRow(
                            title = stringResource(R.string.floating_pointer_click_visual_feedback),
                            subtitle = stringResource(R.string.floating_pointer_click_visual_feedback_desc),
                            checked = settings.floatingPointerClickVisualFeedbackEnabled,
                            enabled = true,
                            onCheckedChange = onClickVisualFeedbackChange
                        ) {
                            SettingsSliderRow(
                                title = stringResource(R.string.floating_pointer_ripple_size),
                                value = settings.floatingPointerRippleSizeDp,
                                valueRange = 40f..200f,
                                steps = 15,
                                enabled = true,
                                label = stringResource(
                                    R.string.floating_pointer_ripple_size_value,
                                    settings.floatingPointerRippleSizeDp
                                ),
                                onValueChange = onRippleSizeChange
                            )
                            SettingsSliderRow(
                                title = stringResource(R.string.floating_pointer_ripple_duration),
                                value = settings.floatingPointerRippleDurationMs.toFloat(),
                                valueRange = 100f..1500f,
                                steps = 55,
                                enabled = true,
                                label = stringResource(
                                    R.string.floating_pointer_ripple_duration_value,
                                    settings.floatingPointerRippleDurationMs
                                ),
                                onValueChange = { onRippleDurationChange(it.roundToInt()) }
                            )
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_ripple_color),
                                subtitle = stringResource(R.string.floating_pointer_ripple_color_desc),
                                color = settings.floatingPointerRippleColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerRippleColorArgb
                                    colorTarget = PointerColorTarget.Ripple
                                }
                            )
                            // 指针滑过任意控件时的框选：与「文本态」那套对称（颜色/风格/填充）。
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_hover_border_color),
                                subtitle = stringResource(R.string.floating_pointer_hover_border_color_desc),
                                color = settings.floatingPointerHoverBorderColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerHoverBorderColorArgb
                                    colorTarget = PointerColorTarget.HoverBorder
                                }
                            )
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_hover_fill_color),
                                subtitle = stringResource(R.string.floating_pointer_hover_fill_color_desc),
                                color = settings.floatingPointerHoverFillColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerHoverFillColorArgb
                                    colorTarget = PointerColorTarget.HoverFill
                                }
                            )
                            SettingsCardRow(key = "hover-border-style-row") { position ->
                                Column(
                                    modifier = Modifier
                                        .settingsGroupedRowBackground(position.index, position.count)
                                        .padding(16.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.floating_pointer_hover_border_style,
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                    SegmentedControl(
                                        items = TextBorderStyleUi.entries,
                                        selected = TextBorderStyleUi.fromId(
                                            settings.floatingPointerHoverBorderStyleId,
                                        ),
                                        labelRes = { style ->
                                            when (style) {
                                                TextBorderStyleUi.SOLID ->
                                                    R.string.floating_pointer_text_border_solid

                                                TextBorderStyleUi.DASH ->
                                                    R.string.floating_pointer_text_border_dash

                                                TextBorderStyleUi.LONG_DASH ->
                                                    R.string.floating_pointer_text_border_long_dash

                                                TextBorderStyleUi.DOT ->
                                                    R.string.floating_pointer_text_border_dot
                                            }
                                        },
                                        onSelect = { style -> onHoverBorderStyleChange(style.id) },
                                        containerColor = MiuixTheme.colorScheme.surface,
                                        indicatorColor = MiuixTheme.colorScheme.surfaceContainer,
                                    )
                                }
                            }
                            SettingsSliderRow(
                                title = stringResource(R.string.floating_pointer_border_corner),
                                value = settings.floatingPointerHoverBorderCornerDp.toFloat(),
                                valueRange = 0f..48f,
                                steps = 23,
                                enabled = true,
                                label = stringResource(
                                    R.string.floating_pointer_border_corner_value,
                                    settings.floatingPointerHoverBorderCornerDp,
                                ),
                                onValueChange = { onHoverBorderCornerChange(it.roundToInt()) },
                            )
                            // 选了虚线类风格才显示"流动"开关（实线没有可流动的虚线段）。
                            // 注意：这里在 SettingExpandableSwitchRow 的**内容 lambda** 里，
                            // 不是 buildList —— 不能 add()，必须直接渲染行（否则 list 已 build 完，
                            // add 会抛 UnsupportedOperationException，点进页面即闪退）。
                            if (settings.floatingPointerHoverBorderStyleId != 0) {
                                SettingSwitchRow(
                                    title = stringResource(R.string.floating_pointer_border_flow),
                                    subtitle = stringResource(
                                        R.string.floating_pointer_border_flow_desc,
                                    ),
                                    checked = settings.floatingPointerHoverBorderFlowEnabled,
                                    enabled = true,
                                    onCheckedChange = onHoverBorderFlowChange,
                                )
                                if (settings.floatingPointerHoverBorderFlowEnabled) {
                                    SettingsSliderRow(
                                        title = stringResource(
                                            R.string.floating_pointer_border_flow_speed,
                                        ),
                                        value = settings.floatingPointerHoverBorderFlowSpeed
                                            .toFloat(),
                                        valueRange = 1f..10f,
                                        steps = 8,
                                        enabled = true,
                                        label = stringResource(
                                            R.string.floating_pointer_border_flow_speed_value,
                                            settings.floatingPointerHoverBorderFlowSpeed,
                                        ),
                                        onValueChange = {
                                            onHoverBorderFlowSpeedChange(it.roundToInt())
                                        },
                                    )
                                }
                            }

                        }
                    }
                )
            }
        )

        settingsLazySmallTitle(key = "fp-trail-section", title = trailSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-trail-type",
            items = buildList {
                add(
                    settingsCardScopeItem("trail-type") {
                        SettingsCardRow(key = "trail-type-row") { position ->
                            Column(
                                modifier = Modifier
                                    .settingsGroupedRowBackground(position.index, position.count)
                                    .padding(16.dp),
                            ) {
                                SegmentedControl(
                                    items = FloatingPointerTrailType.entries,
                                    selected = trailType,
                                    labelRes = { type ->
                                        when (type) {
                                            FloatingPointerTrailType.OFF ->
                                                R.string.floating_pointer_trail_off

                                            FloatingPointerTrailType.SIMPLE ->
                                                R.string.floating_pointer_trail_simple

                                            FloatingPointerTrailType.HIGH_DETAIL ->
                                                R.string.floating_pointer_trail_high_detail
                                        }
                                    },
                                    onSelect = onTrailTypeChange,
                                    containerColor = MiuixTheme.colorScheme.surface,
                                    indicatorColor = MiuixTheme.colorScheme.surfaceContainer,
                                )
                            }
                        }
                    },
                )
                if (trailType != FloatingPointerTrailType.OFF) {
                    add(
                        settingsCardScopeItem("trail-duration") {
                            SettingsSliderRow(
                                title = stringResource(R.string.floating_pointer_trail_duration),
                                value = settings.floatingPointerTrailDurationMs.toFloat(),
                                valueRange = 50f..500f,
                                steps = 8,
                                enabled = true,
                                label = stringResource(
                                    R.string.floating_pointer_trail_duration_value,
                                    settings.floatingPointerTrailDurationMs
                                ),
                                onValueChange = { onTrailDurationChange(it.roundToInt()) }
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("trail-color") {
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_trail_color),
                                color = settings.floatingPointerTrailColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerTrailColorArgb
                                    colorTarget = PointerColorTarget.Trail
                                }
                            )
                        }
                    )
                }
            },
        )

        settingsLazySmallTitle(key = "fp-text-mode-section", title = textModeSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-text-mode-colors",
            items = buildList {
                add(
                    settingsCardScopeItem("text-mode-colors") {
                            // 文本识别态三色：指针 / 文本标识图标 / 控件边框（默认都是原来的黄）。
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_text_pointer_color),
                                subtitle = stringResource(R.string.floating_pointer_text_pointer_color_desc),
                                color = settings.floatingPointerTextPointerColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerTextPointerColorArgb
                                    colorTarget = PointerColorTarget.TextPointer
                                }
                            )
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_text_icon_color),
                                subtitle = stringResource(R.string.floating_pointer_text_icon_color_desc),
                                color = settings.floatingPointerTextIconColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerTextIconColorArgb
                                    colorTarget = PointerColorTarget.TextIcon
                                }
                            )
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_text_icon_bg_color),
                                subtitle = stringResource(R.string.floating_pointer_text_icon_bg_color_desc),
                                color = settings.floatingPointerTextIconBgColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerTextIconBgColorArgb
                                    colorTarget = PointerColorTarget.TextIconBg
                                }
                            )
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_text_border_color),
                                subtitle = stringResource(R.string.floating_pointer_text_border_color_desc),
                                color = settings.floatingPointerTextBorderColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerTextBorderColorArgb
                                    colorTarget = PointerColorTarget.TextBorder
                                }
                            )
                            AnimationStyleColorRow(
                                title = stringResource(R.string.floating_pointer_text_fill_color),
                                subtitle = stringResource(R.string.floating_pointer_text_fill_color_desc),
                                color = settings.floatingPointerTextFillColorArgb,
                                enabled = true,
                                onClick = {
                                    pickerInitialColor = settings.floatingPointerTextFillColorArgb
                                    colorTarget = PointerColorTarget.TextFill
                                }
                            )
                    }
                )
            },
        )

        groupedCardItems(
            keyPrefix = "fp-text-mode-style",
            items = buildList {
                add(
                    settingsCardScopeItem("text-mode-border-style") {
                        SettingsCardRow(key = "text-border-style-row") { position ->
                            Column(
                                modifier = Modifier
                                    .settingsGroupedRowBackground(position.index, position.count)
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.floating_pointer_text_border_style,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                                SegmentedControl(
                                    items = TextBorderStyleUi.entries,
                                    selected = TextBorderStyleUi.fromId(
                                        settings.floatingPointerTextBorderStyleId,
                                    ),
                                    labelRes = { style ->
                                        when (style) {
                                            TextBorderStyleUi.SOLID ->
                                                R.string.floating_pointer_text_border_solid

                                            TextBorderStyleUi.DASH ->
                                                R.string.floating_pointer_text_border_dash

                                            TextBorderStyleUi.LONG_DASH ->
                                                R.string.floating_pointer_text_border_long_dash

                                            TextBorderStyleUi.DOT ->
                                                R.string.floating_pointer_text_border_dot
                                        }
                                    },
                                    onSelect = { style -> onTextBorderStyleChange(style.id) },
                                    containerColor = MiuixTheme.colorScheme.surface,
                                    indicatorColor = MiuixTheme.colorScheme.surfaceContainer,
                                )
                                // 圆角：与边框风格同卡，任何风格都生效。
                                SettingsSliderRow(
                                    title = stringResource(R.string.floating_pointer_border_corner),
                                    value = settings.floatingPointerTextBorderCornerDp.toFloat(),
                                    valueRange = 0f..48f,
                                    steps = 23,
                                    enabled = true,
                                    label = stringResource(
                                        R.string.floating_pointer_border_corner_value,
                                        settings.floatingPointerTextBorderCornerDp,
                                    ),
                                    onValueChange = { onTextBorderCornerChange(it.roundToInt()) },
                                )
                                // 选了虚线类风格才显示"流动"开关（实线没有可流动的虚线段）。
                                if (settings.floatingPointerTextBorderStyleId != 0) {
                                    SettingSwitchRow(
                                        title = stringResource(R.string.floating_pointer_border_flow),
                                        subtitle = stringResource(
                                            R.string.floating_pointer_border_flow_desc,
                                        ),
                                        checked = settings.floatingPointerTextBorderFlowEnabled,
                                        enabled = true,
                                        onCheckedChange = onTextBorderFlowChange,
                                    )
                                    if (settings.floatingPointerTextBorderFlowEnabled) {
                                        SettingsSliderRow(
                                            title = stringResource(
                                                R.string.floating_pointer_border_flow_speed,
                                            ),
                                            value = settings.floatingPointerTextBorderFlowSpeed
                                                .toFloat(),
                                            valueRange = 1f..10f,
                                            steps = 8,
                                            enabled = true,
                                            label = stringResource(
                                                R.string.floating_pointer_border_flow_speed_value,
                                                settings.floatingPointerTextBorderFlowSpeed,
                                            ),
                                            onValueChange = {
                                                onTextBorderFlowSpeedChange(it.roundToInt())
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
                add(
                    settingsCardScopeItem("text-mode-icon-text") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("TextFields", contentDescription = label) },
                            title = stringResource(R.string.floating_pointer_text_icon_content),
                            subtitle = settings.floatingPointerTextIconText.ifBlank { "A" },
                            onClick = { iconTextDraft = settings.floatingPointerTextIconText },
                        )
                    }
                )
                add(
                    settingsCardScopeItem("text-mode-icon-bg") {
                        SettingSwitchRow(
                            title = stringResource(R.string.floating_pointer_text_icon_bg_enabled),
                            subtitle = stringResource(
                                R.string.floating_pointer_text_icon_bg_enabled_desc,
                            ),
                            checked = settings.floatingPointerTextIconBackgroundEnabled,
                            enabled = true,
                            onCheckedChange = onTextIconBackgroundEnabledChange,
                        )
                    }
                )
            },
        )

        settingsLazySmallTitle(key = "fp-capture-section", title = captureSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-capture",
            items = buildList {
                add(
                    settingsCardScopeItem("capture-border-color") {
                        AnimationStyleColorRow(
                            title = stringResource(R.string.floating_pointer_capture_border_color),
                            subtitle = stringResource(
                                R.string.floating_pointer_capture_border_color_desc,
                            ),
                            color = settings.floatingPointerCaptureBorderColorArgb,
                            enabled = true,
                            onClick = {
                                pickerInitialColor = settings.floatingPointerCaptureBorderColorArgb
                                colorTarget = PointerColorTarget.CaptureBorder
                            }
                        )
                    }
                )
                add(
                    settingsCardScopeItem("capture-fill-color") {
                        AnimationStyleColorRow(
                            title = stringResource(R.string.floating_pointer_capture_fill_color),
                            subtitle = stringResource(
                                R.string.floating_pointer_capture_fill_color_desc,
                            ),
                            color = settings.floatingPointerCaptureFillColorArgb,
                            enabled = true,
                            onClick = {
                                pickerInitialColor = settings.floatingPointerCaptureFillColorArgb
                                colorTarget = PointerColorTarget.CaptureFill
                            }
                        )
                    }
                )
                add(
                    settingsCardScopeItem("capture-border-style") {
                        SettingsCardRow(key = "capture-border-style-row") { position ->
                            Column(
                                modifier = Modifier
                                    .settingsGroupedRowBackground(position.index, position.count)
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.floating_pointer_capture_border_style,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                                SegmentedControl(
                                    items = TextBorderStyleUi.entries,
                                    selected = TextBorderStyleUi.fromId(
                                        settings.floatingPointerCaptureBorderStyleId,
                                    ),
                                    labelRes = { style ->
                                        when (style) {
                                            TextBorderStyleUi.SOLID ->
                                                R.string.floating_pointer_text_border_solid

                                            TextBorderStyleUi.DASH ->
                                                R.string.floating_pointer_text_border_dash

                                            TextBorderStyleUi.LONG_DASH ->
                                                R.string.floating_pointer_text_border_long_dash

                                            TextBorderStyleUi.DOT ->
                                                R.string.floating_pointer_text_border_dot
                                        }
                                    },
                                    onSelect = { style -> onCaptureBorderStyleChange(style.id) },
                                    containerColor = MiuixTheme.colorScheme.surface,
                                    indicatorColor = MiuixTheme.colorScheme.surfaceContainer,
                                )
                                SettingsSliderRow(
                                    title = stringResource(R.string.floating_pointer_border_corner),
                                    value = settings.floatingPointerCaptureBorderCornerDp.toFloat(),
                                    valueRange = 0f..48f,
                                    steps = 23,
                                    enabled = true,
                                    label = stringResource(
                                        R.string.floating_pointer_border_corner_value,
                                        settings.floatingPointerCaptureBorderCornerDp,
                                    ),
                                    onValueChange = { onCaptureBorderCornerChange(it.roundToInt()) },
                                )
                                // 选了虚线类风格才显示"流动"开关（实线没有可流动的虚线段）。
                                if (settings.floatingPointerCaptureBorderStyleId != 0) {
                                    SettingSwitchRow(
                                        title = stringResource(R.string.floating_pointer_border_flow),
                                        subtitle = stringResource(
                                            R.string.floating_pointer_border_flow_desc,
                                        ),
                                        checked = settings.floatingPointerCaptureBorderFlowEnabled,
                                        enabled = true,
                                        onCheckedChange = onCaptureBorderFlowChange,
                                    )
                                    if (settings.floatingPointerCaptureBorderFlowEnabled) {
                                        SettingsSliderRow(
                                            title = stringResource(
                                                R.string.floating_pointer_border_flow_speed,
                                            ),
                                            value = settings.floatingPointerCaptureBorderFlowSpeed
                                                .toFloat(),
                                            valueRange = 1f..10f,
                                            steps = 8,
                                            enabled = true,
                                            label = stringResource(
                                                R.string.floating_pointer_border_flow_speed_value,
                                                settings.floatingPointerCaptureBorderFlowSpeed,
                                            ),
                                            onValueChange = {
                                                onCaptureBorderFlowSpeedChange(it.roundToInt())
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            },
        )

        settingsLazySmallTitle(key = "fp-other-section", title = otherSectionTitle)
        groupedCardItems(
            keyPrefix = "fp-pointer-other",
            items = buildList {
                add(
                    settingsCardScopeItem("hide-on-release") {
                        SettingSwitchRow(
                            title = stringResource(R.string.floating_pointer_hide_on_release),
                            subtitle = stringResource(R.string.floating_pointer_hide_on_release_desc),
                            checked = settings.floatingPointerHideWhenJoystickReleased,
                            enabled = true,
                            onCheckedChange = onHideWhenReleasedChange
                        )
                    }
                )
            }
        )
        groupedCardItems(
            keyPrefix = "fp-pointer-reset",
            items = buildList {
                add(
                    settingsCardScopeItem("reset-visual") {
                        SettingLinkRow(
                            title = stringResource(R.string.floating_pointer_reset_visual),
                            onClick = onResetVisualDefaults
                        )
                    }
                )
            }
        )
    }

    // 「文本标识图标内容」编辑弹窗：常驻组合，show 驱动，关闭动画结束后清数据。
    var iconTextField by remember(iconTextDraft) {
        mutableStateOf(iconTextDraft.orEmpty())
    }
    MiuixAdaptiveDialog(
        onDismissRequest = { iconTextDraft = null },
        show = iconTextDraft != null,
        onDismissFinished = { iconTextDraft = null },
        title = stringResource(R.string.floating_pointer_text_icon_content),
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = iconTextField,
                    onValueChange = { iconTextField = it },
                    label = { Text(stringResource(R.string.floating_pointer_text_icon_content)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.floating_pointer_text_icon_content_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { iconTextDraft = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        onClick = {
                            onTextIconTextChange(iconTextField.ifBlank { "A" })
                            iconTextDraft = null
                        },
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            }
        },
    )
}
