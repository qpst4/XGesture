package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.animationstyle.AnimationStyleColorPickerDialog
import com.slideindex.app.ui.animationstyle.AnimationStyleColorRow
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsCardRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsGroupedRowBackground
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/** 取词提示三态里要改颜色的目标。 */
private enum class HintColorTarget {
    TextPointer, TextIcon, TextIconBg, TextBorder, TextFill,
    HoverBorder, HoverFill,
    CaptureBorder, CaptureFill,
}

/** 边框风格（id 与存档里的整数一致）。 */
private enum class HintBorderStyleUi(val id: Int) {
    SOLID(0), DASH(1), LONG_DASH(2), DOT(3);

    companion object {
        fun fromId(id: Int): HintBorderStyleUi = entries.firstOrNull { it.id == id } ?: SOLID
    }
}

/**
 * 「取词提示样式」。
 *
 * 这里放的是会被**指针 / 悬浮球 / 区域取词**三处共同消费的样式参数：三态颜色、边框风格、
 * 圆角、虚线流动。总开关关闭时三处一律回到旧版写死的默认（见 `applyOriginHintChrome`），
 * 页面上的行也随之收起——关掉不是"只藏界面"，取值点也会忽略这些值。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatBallPickHintStyleScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onCustomEnabledChange: (Boolean) -> Unit,
    onTextPointerColorChange: (Int) -> Unit,
    onTextIconColorChange: (Int) -> Unit,
    onTextIconBgColorChange: (Int) -> Unit,
    onTextBorderColorChange: (Int) -> Unit,
    onTextFillColorChange: (Int) -> Unit,
    onTextBorderStyleChange: (Int) -> Unit,
    onTextBorderCornerChange: (Int) -> Unit,
    onTextBorderFlowChange: (Boolean) -> Unit,
    onTextBorderFlowSpeedChange: (Int) -> Unit,
    onTextIconTextChange: (String) -> Unit,
    onTextIconBackgroundEnabledChange: (Boolean) -> Unit,
    onHoverBorderColorChange: (Int) -> Unit,
    onHoverFillColorChange: (Int) -> Unit,
    onHoverBorderStyleChange: (Int) -> Unit,
    onHoverBorderCornerChange: (Int) -> Unit,
    onHoverBorderFlowChange: (Boolean) -> Unit,
    onHoverBorderFlowSpeedChange: (Int) -> Unit,
    onCaptureBorderColorChange: (Int) -> Unit,
    onCaptureFillColorChange: (Int) -> Unit,
    onCaptureBorderStyleChange: (Int) -> Unit,
    onCaptureBorderCornerChange: (Int) -> Unit,
    onCaptureBorderFlowChange: (Boolean) -> Unit,
    onCaptureBorderFlowSpeedChange: (Int) -> Unit,
) {
    var colorTarget by remember { mutableStateOf<HintColorTarget?>(null) }
    var pickerInitialColor by remember { mutableIntStateOf(0) }
    var iconTextDraft by remember { mutableStateOf<String?>(null) }

    AnimationStyleColorPickerDialog(
        show = colorTarget != null,
        initialColor = pickerInitialColor,
        onDismissRequest = { colorTarget = null },
        onColorPicked = { color ->
            when (colorTarget) {
                HintColorTarget.TextPointer -> onTextPointerColorChange(color)
                HintColorTarget.TextIcon -> onTextIconColorChange(color)
                HintColorTarget.TextIconBg -> onTextIconBgColorChange(color)
                HintColorTarget.TextBorder -> onTextBorderColorChange(color)
                HintColorTarget.TextFill -> onTextFillColorChange(color)
                HintColorTarget.HoverBorder -> onHoverBorderColorChange(color)
                HintColorTarget.HoverFill -> onHoverFillColorChange(color)
                HintColorTarget.CaptureBorder -> onCaptureBorderColorChange(color)
                HintColorTarget.CaptureFill -> onCaptureFillColorChange(color)
                null -> Unit
            }
        },
    )

    // LazyListScope 里不是 Composable 上下文，标题必须先在组合期取好。
    val switchSectionTitle = stringResource(R.string.floating_pointer_hint_style_title)
    val textSectionTitle = stringResource(R.string.floating_pointer_text_mode_section)
    val hoverSectionTitle = stringResource(R.string.floating_pointer_hover_section)
    val captureSectionTitle = stringResource(R.string.floating_pointer_capture_section)

    SettingsScreenScaffold(
        title = stringResource(R.string.floating_pointer_hint_style_title),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "hint-style-switch",
            title = switchSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "hint-style-switch",
            items = listOf(
                settingsCardScopeItem("hint-style-custom") {
                    SettingSwitchRow(
                        title = stringResource(R.string.floating_pointer_hint_style_custom),
                        subtitle = stringResource(R.string.floating_pointer_hint_style_custom_desc),
                        checked = settings.floatingPointerHintStyleCustom,
                        enabled = true,
                        onCheckedChange = onCustomEnabledChange,
                    )
                },
            ),
        )

        if (settings.floatingPointerHintStyleCustom) {
            // ── 文本识别态 ────────────────────────────────────────
            settingsLazySmallTitle(
                key = "hint-style-text",
                title = textSectionTitle,
            )
            groupedCardItems(
                keyPrefix = "hint-style-text-colors",
                items = listOf(
                    settingsCardScopeItem("hint-text-colors") {
                        HintColorRow(
                            title = R.string.floating_pointer_text_pointer_color,
                            subtitle = R.string.floating_pointer_text_pointer_color_desc,
                            color = settings.floatingPointerTextPointerColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerTextPointerColorArgb
                            colorTarget = HintColorTarget.TextPointer
                        }
                        HintColorRow(
                            title = R.string.floating_pointer_text_icon_color,
                            subtitle = R.string.floating_pointer_text_icon_color_desc,
                            color = settings.floatingPointerTextIconColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerTextIconColorArgb
                            colorTarget = HintColorTarget.TextIcon
                        }
                        HintColorRow(
                            title = R.string.floating_pointer_text_icon_bg_color,
                            subtitle = R.string.floating_pointer_text_icon_bg_color_desc,
                            color = settings.floatingPointerTextIconBgColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerTextIconBgColorArgb
                            colorTarget = HintColorTarget.TextIconBg
                        }
                        HintColorRow(
                            title = R.string.floating_pointer_text_border_color,
                            subtitle = R.string.floating_pointer_text_border_color_desc,
                            color = settings.floatingPointerTextBorderColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerTextBorderColorArgb
                            colorTarget = HintColorTarget.TextBorder
                        }
                        HintColorRow(
                            title = R.string.floating_pointer_text_fill_color,
                            subtitle = R.string.floating_pointer_text_fill_color_desc,
                            color = settings.floatingPointerTextFillColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerTextFillColorArgb
                            colorTarget = HintColorTarget.TextFill
                        }
                    },
                ),
            )
            groupedCardItems(
                keyPrefix = "hint-style-text-geometry",
                items = listOf(
                    settingsCardScopeItem("hint-text-geometry") {
                        StyleGeometryCard(
                            rowKey = "hint-text-geometry-row",
                            styleId = settings.floatingPointerTextBorderStyleId,
                            cornerDp = settings.floatingPointerTextBorderCornerDp,
                            flowEnabled = settings.floatingPointerTextBorderFlowEnabled,
                            flowSpeed = settings.floatingPointerTextBorderFlowSpeed,
                            onStyleChange = onTextBorderStyleChange,
                            onCornerChange = onTextBorderCornerChange,
                            onFlowChange = onTextBorderFlowChange,
                            onFlowSpeedChange = onTextBorderFlowSpeedChange,
                        )
                    },
                    settingsCardScopeItem("hint-text-icon-content") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("TextFields", contentDescription = label) },
                            title = stringResource(R.string.floating_pointer_text_icon_content),
                            subtitle = settings.floatingPointerTextIconText.ifBlank { "A" },
                            onClick = { iconTextDraft = settings.floatingPointerTextIconText },
                        )
                    },
                    settingsCardScopeItem("hint-text-icon-bg") {
                        SettingSwitchRow(
                            title = stringResource(R.string.floating_pointer_text_icon_bg_enabled),
                            subtitle = stringResource(R.string.floating_pointer_text_icon_bg_enabled_desc),
                            checked = settings.floatingPointerTextIconBackgroundEnabled,
                            enabled = true,
                            onCheckedChange = onTextIconBackgroundEnabledChange,
                        )
                    },
                ),
            )

            // ── 控件高亮 ──────────────────────────────────────────
            settingsLazySmallTitle(
                key = "hint-style-hover",
                title = hoverSectionTitle,
            )
            groupedCardItems(
                keyPrefix = "hint-style-hover",
                items = listOf(
                    settingsCardScopeItem("hint-hover-colors") {
                        HintColorRow(
                            title = R.string.floating_pointer_hover_border_color,
                            subtitle = R.string.floating_pointer_hover_border_color_desc,
                            color = settings.floatingPointerHoverBorderColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerHoverBorderColorArgb
                            colorTarget = HintColorTarget.HoverBorder
                        }
                        HintColorRow(
                            title = R.string.floating_pointer_hover_fill_color,
                            subtitle = R.string.floating_pointer_hover_fill_color_desc,
                            color = settings.floatingPointerHoverFillColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerHoverFillColorArgb
                            colorTarget = HintColorTarget.HoverFill
                        }
                    },
                    settingsCardScopeItem("hint-hover-geometry") {
                        StyleGeometryCard(
                            rowKey = "hint-hover-geometry-row",
                            styleId = settings.floatingPointerHoverBorderStyleId,
                            cornerDp = settings.floatingPointerHoverBorderCornerDp,
                            flowEnabled = settings.floatingPointerHoverBorderFlowEnabled,
                            flowSpeed = settings.floatingPointerHoverBorderFlowSpeed,
                            onStyleChange = onHoverBorderStyleChange,
                            onCornerChange = onHoverBorderCornerChange,
                            onFlowChange = onHoverBorderFlowChange,
                            onFlowSpeedChange = onHoverBorderFlowSpeedChange,
                        )
                    },
                ),
            )

            // ── 截图框选 ──────────────────────────────────────────
            settingsLazySmallTitle(
                key = "hint-style-capture",
                title = captureSectionTitle,
            )
            groupedCardItems(
                keyPrefix = "hint-style-capture",
                items = listOf(
                    settingsCardScopeItem("hint-capture-colors") {
                        HintColorRow(
                            title = R.string.floating_pointer_capture_border_color,
                            subtitle = R.string.floating_pointer_capture_border_color_desc,
                            color = settings.floatingPointerCaptureBorderColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerCaptureBorderColorArgb
                            colorTarget = HintColorTarget.CaptureBorder
                        }
                        HintColorRow(
                            title = R.string.floating_pointer_capture_fill_color,
                            subtitle = R.string.floating_pointer_capture_fill_color_desc,
                            color = settings.floatingPointerCaptureFillColorArgb,
                        ) {
                            pickerInitialColor = settings.floatingPointerCaptureFillColorArgb
                            colorTarget = HintColorTarget.CaptureFill
                        }
                    },
                    settingsCardScopeItem("hint-capture-geometry") {
                        StyleGeometryCard(
                            rowKey = "hint-capture-geometry-row",
                            styleId = settings.floatingPointerCaptureBorderStyleId,
                            cornerDp = settings.floatingPointerCaptureBorderCornerDp,
                            flowEnabled = settings.floatingPointerCaptureBorderFlowEnabled,
                            flowSpeed = settings.floatingPointerCaptureBorderFlowSpeed,
                            onStyleChange = onCaptureBorderStyleChange,
                            onCornerChange = onCaptureBorderCornerChange,
                            onFlowChange = onCaptureBorderFlowChange,
                            onFlowSpeedChange = onCaptureBorderFlowSpeedChange,
                        )
                    },
                ),
            )
        }
    }

    // 图标内容（文本 / emoji）编辑弹窗：show 驱动，关闭后清数据。
    var iconTextField by remember(iconTextDraft) { mutableStateOf(iconTextDraft.orEmpty()) }
    MiuixAdaptiveDialog(
        onDismissRequest = { iconTextDraft = null },
        show = iconTextDraft != null,
        onDismissFinished = { iconTextDraft = null },
        title = stringResource(R.string.floating_pointer_text_icon_content),
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = iconTextField,
                    onValueChange = { iconTextField = searchTextIconGraphemes(it).joinToString("") },
                    label = { Text(stringResource(R.string.floating_pointer_text_icon_content)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.floating_pointer_text_icon_content_desc),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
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

/** 颜色行：减少 picker 初值样板。 */
@Composable
private fun SettingsCardScope.HintColorRow(
    title: Int,
    subtitle: Int,
    color: Int,
    onClick: () -> Unit,
) {
    AnimationStyleColorRow(
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        color = color,
        enabled = true,
        onClick = onClick,
    )
}

/** 边框风格 + 圆角 + 虚线流动（三态共用同一套交互）。 */
@Composable
private fun SettingsCardScope.StyleGeometryCard(
    rowKey: String,
    styleId: Int,
    cornerDp: Int,
    flowEnabled: Boolean,
    flowSpeed: Int,
    onStyleChange: (Int) -> Unit,
    onCornerChange: (Int) -> Unit,
    onFlowChange: (Boolean) -> Unit,
    onFlowSpeedChange: (Int) -> Unit,
) {
    SettingsCardRow(key = rowKey) { position ->
        Column(
            modifier = Modifier
                .settingsGroupedRowBackground(position.index, position.count)
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.floating_pointer_text_border_style),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            SegmentedControl(
                items = HintBorderStyleUi.entries,
                selected = HintBorderStyleUi.fromId(styleId),
                labelRes = { style ->
                    when (style) {
                        HintBorderStyleUi.SOLID -> R.string.floating_pointer_text_border_solid
                        HintBorderStyleUi.DASH -> R.string.floating_pointer_text_border_dash
                        HintBorderStyleUi.LONG_DASH -> R.string.floating_pointer_text_border_long_dash
                        HintBorderStyleUi.DOT -> R.string.floating_pointer_text_border_dot
                    }
                },
                onSelect = { style -> onStyleChange(style.id) },
                containerColor = MiuixTheme.colorScheme.surface,
                indicatorColor = MiuixTheme.colorScheme.surfaceContainer,
            )
            SettingsSliderRow(
                title = stringResource(R.string.floating_pointer_border_corner),
                value = cornerDp.toFloat(),
                valueRange = 0f..48f,
                steps = 23,
                enabled = true,
                label = stringResource(R.string.floating_pointer_border_corner_value, cornerDp),
                onValueChange = { onCornerChange(it.roundToInt()) },
            )
            if (styleId != 0) {
                SettingSwitchRow(
                    title = stringResource(R.string.floating_pointer_border_flow),
                    subtitle = stringResource(R.string.floating_pointer_border_flow_desc),
                    checked = flowEnabled,
                    enabled = true,
                    onCheckedChange = onFlowChange,
                )
                if (flowEnabled) {
                    SettingsSliderRow(
                        title = stringResource(R.string.floating_pointer_border_flow_speed),
                        value = flowSpeed.toFloat(),
                        valueRange = 1f..10f,
                        steps = 8,
                        enabled = true,
                        label = stringResource(R.string.floating_pointer_border_flow_speed_value, flowSpeed),
                        onValueChange = { onFlowSpeedChange(it.roundToInt()) },
                    )
                }
            }
        }
    }
}
