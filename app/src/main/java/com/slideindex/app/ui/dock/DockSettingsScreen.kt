package com.slideindex.app.ui.dock

import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.dock.drawDockProceduralTexture
import com.slideindex.app.settings.DockBarAlignment
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockEdge
import com.slideindex.app.settings.DockSettingsStore
import com.slideindex.app.settings.DockThemeMode
import com.slideindex.app.ui.SegmentedControl
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixSettingsScreenScaffold
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Dock 栏设置页。
 *
 * 页面区域 → 组件 → 理由：
 * | 区域 | 组件 | 理由 |
 * | 顶栏 | [MiuixSettingsScreenScaffold] | 统一 Miuix 折叠顶栏与真实返回栈 |
 * | 卡片 1（开关/位置/胶囊） | `groupedCardItems` + [SettingSwitchRow] + [SegmentedControl] + [SettingNavigationRow] | 12dp 基线、分段圆角与标准箭头 |
 * | 卡片 2（固定功能/最近应用） | `groupedCardItems` + [SettingSwitchRow] + [SettingNavigationRow] + [MiuixSliderRow] | 展开数量滑块与功能列表入口 |
 * | 卡片 3（外观主题/色板/图案/尺寸） | `groupedCardItems` + [SegmentedControl] + 色块/图案行 + [MiuixSliderRow] | 预设色、自定义色、7 种图案与滑块 |
 * | 卡片 4（自动最小化） | `groupedCardItems` + [SettingSwitchRow] | 点外部自动收起开关 |
 * | 卡片 5（自动隐藏与重置） | `groupedCardItems` + [SettingSwitchRow] + [SettingNavigationRow] | 横屏/IME 隐藏与确认重置 |
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockSettingsScreen(
    onBack: () -> Unit,
    onOpenPinnedActions: () -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        DockSettingsStore.read(context)
    }
    val config by DockSettingsStore.config.collectAsStateWithLifecycle()

    var showCapsuleDialog by remember { mutableStateOf(false) }
    var showCustomColorDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    val requireAtLeastOneSection = stringResource(R.string.dock_require_at_least_one_section)

    val validPinnedCount = remember(config.pinnedItems) {
        config.pinnedItems.count { it.enabled && it.actionType != GestureActionType.NONE }
    }

    MiuixSettingsScreenScaffold(
        title = stringResource(R.string.dock_title),
        onBack = onBack,
        bottomContentPadding = bottomContentPadding,
        contentTopPadding = MiuixTopBarContentDefaults.ContentTopPadding,
    ) {
        // 卡片 1：主开关、贴靠位置、胶囊样式
        groupedCardItems(
            keyPrefix = "dock_main",
            items = listOf(
                settingsCardScopeItem("dock-enabled") {
                    SettingSwitchRow(
                        title = if (config.enabled) {
                            stringResource(R.string.dock_enabled_title)
                        } else {
                            stringResource(R.string.dock_disabled_title)
                        },
                        subtitle = stringResource(R.string.dock_subtitle),
                        checked = config.enabled,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(enabled = checked) }
                        },
                    )
                },
                settingsCardScopeItem("dock-position") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(BasicComponentDefaults.InsideMargin),
                    ) {
                        Text(
                            text = stringResource(R.string.dock_position_title),
                            style = MiuixTheme.textStyles.headline1,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.dock_position_summary),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(10.dp))
                        val edges = listOf(DockEdge.BOTTOM, DockEdge.TOP, DockEdge.LEFT, DockEdge.RIGHT)
                        val labels = listOf(
                            stringResource(R.string.dock_edge_bottom),
                            stringResource(R.string.dock_edge_top),
                            stringResource(R.string.dock_edge_left),
                            stringResource(R.string.dock_edge_right),
                        )
                        SegmentedControl(
                            items = edges,
                            selected = config.edge,
                            labels = labels,
                            onSelect = { edge ->
                                DockSettingsStore.update(context) { it.copy(edge = edge) }
                            },
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.dock_bar_alignment_title),
                            style = MiuixTheme.textStyles.headline1,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.dock_bar_alignment_summary),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(10.dp))
                        val alignments = listOf(
                            DockBarAlignment.START,
                            DockBarAlignment.CENTER,
                            DockBarAlignment.END,
                        )
                        val alignmentLabels = if (config.edge.isVertical) {
                            listOf(
                                stringResource(R.string.dock_align_top),
                                stringResource(R.string.dock_align_center),
                                stringResource(R.string.dock_align_bottom),
                            )
                        } else {
                            listOf(
                                stringResource(R.string.dock_align_left),
                                stringResource(R.string.dock_align_center),
                                stringResource(R.string.dock_align_right),
                            )
                        }
                        SegmentedControl(
                            items = alignments,
                            selected = config.barAlignment,
                            labels = alignmentLabels,
                            onSelect = { align ->
                                DockSettingsStore.update(context) { it.copy(barAlignment = align) }
                            },
                        )
                    }
                },
                settingsCardScopeItem("dock-capsule-style") {
                    SettingNavigationRow(
                        icon = { label -> Icon(Icons.Rounded.Tune, contentDescription = label) },
                        title = stringResource(R.string.dock_capsule_style_title),
                        subtitle = stringResource(R.string.dock_capsule_style_summary),
                        onClick = { showCapsuleDialog = true },
                    )
                },
            ),
        )

        item(key = "dock-gap-1") { Spacer(Modifier.height(12.dp)) }

        // 卡片 2：固定功能与最近应用
        groupedCardItems(
            keyPrefix = "dock_sections",
            items = buildList {
                add(
                    settingsCardScopeItem("dock-pinned-switch") {
                        SettingSwitchRow(
                            title = stringResource(R.string.dock_pinned_actions_title),
                            subtitle = stringResource(R.string.dock_pinned_actions_summary),
                            checked = config.showPinnedActions,
                            enabled = true,
                            onCheckedChange = { checked ->
                                if (!checked && !config.showRecentApps) {
                                    Toast.makeText(
                                        context,
                                        requireAtLeastOneSection,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    DockSettingsStore.update(context) { it.copy(showPinnedActions = checked) }
                                }
                            },
                        )
                    },
                )
                if (config.showPinnedActions) {
                    add(
                        settingsCardScopeItem("dock-pinned-list") {
                            SettingNavigationRow(
                                icon = { label -> Icon(Icons.AutoMirrored.Rounded.List, contentDescription = label) },
                                title = stringResource(R.string.dock_manage_pinned_actions_title),
                                subtitle = stringResource(R.string.dock_manage_pinned_actions_summary),
                                onClick = onOpenPinnedActions,
                                trailingContent = {
                                    Text(
                                        text = validPinnedCount.toString(),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    )
                                },
                            )
                        },
                    )
                    add(
                        settingsCardScopeItem("dock-max-pinned") {
                            MiuixSliderRow(
                                title = stringResource(R.string.dock_max_count_title),
                                summary = stringResource(R.string.dock_max_count_pinned_summary),
                                value = config.maxPinnedItems.toFloat(),
                                valueRange = DockConfig.MIN_MAX_COUNT.toFloat()..DockConfig.MAX_MAX_COUNT.toFloat(),
                                steps = DockConfig.MAX_MAX_COUNT - DockConfig.MIN_MAX_COUNT - 1,
                                formatLabel = { it.roundToInt().toString() },
                                onValueChange = { v ->
                                    DockSettingsStore.update(context) { it.copy(maxPinnedItems = v.roundToInt()) }
                                },
                            )
                        },
                    )
                }
                add(
                    settingsCardScopeItem("dock-recent-switch") {
                        SettingSwitchRow(
                            title = stringResource(R.string.dock_recent_apps_title),
                            subtitle = stringResource(R.string.dock_recent_apps_summary),
                            checked = config.showRecentApps,
                            enabled = true,
                            onCheckedChange = { checked ->
                                if (!checked && !config.showPinnedActions) {
                                    Toast.makeText(
                                        context,
                                        requireAtLeastOneSection,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    DockSettingsStore.update(context) { it.copy(showRecentApps = checked) }
                                }
                            },
                        )
                    },
                )
                if (config.showRecentApps) {
                    add(
                        settingsCardScopeItem("dock-max-recent") {
                            MiuixSliderRow(
                                title = stringResource(R.string.dock_max_count_title),
                                summary = stringResource(R.string.dock_max_count_recent_summary),
                                value = config.maxRecentApps.toFloat(),
                                valueRange = DockConfig.MIN_MAX_COUNT.toFloat()..DockConfig.MAX_MAX_COUNT.toFloat(),
                                steps = DockConfig.MAX_MAX_COUNT - DockConfig.MIN_MAX_COUNT - 1,
                                formatLabel = { it.roundToInt().toString() },
                                onValueChange = { v ->
                                    DockSettingsStore.update(context) { it.copy(maxRecentApps = v.roundToInt()) }
                                },
                            )
                        },
                    )
                }
            },
        )

        item(key = "dock-gap-2") { Spacer(Modifier.height(12.dp)) }

        // 卡片 3：外观（主题、色板/图案、图标大小、不透明度）
        groupedCardItems(
            keyPrefix = "dock_appearance",
            items = buildList {
                add(
                    settingsCardScopeItem("dock-theme-mode") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(BasicComponentDefaults.InsideMargin),
                        ) {
                            Text(
                                text = stringResource(R.string.dock_theme_title),
                                style = MiuixTheme.textStyles.headline1,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.dock_theme_summary),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(10.dp))
                            val modes = listOf(DockThemeMode.SOLID, DockThemeMode.PATTERN, DockThemeMode.AUTO)
                            val modeLabels = listOf(
                                stringResource(R.string.dock_theme_solid),
                                stringResource(R.string.dock_theme_pattern),
                                stringResource(R.string.dock_theme_auto),
                            )
                            SegmentedControl(
                                items = modes,
                                selected = config.themeMode,
                                labels = modeLabels,
                                onSelect = { mode ->
                                    when (mode) {
                                        DockThemeMode.SOLID -> {
                                            if (config.themeMode != DockThemeMode.SOLID) {
                                                DockSettingsStore.update(context) {
                                                    it.copy(backgroundColor = DockConfig.DEFAULT_SOLID_COLOR)
                                                }
                                            }
                                        }
                                        DockThemeMode.PATTERN -> {
                                            if (config.themeMode != DockThemeMode.PATTERN) {
                                                DockSettingsStore.update(context) {
                                                    it.copy(backgroundColor = DockConfig.PATTERN_PREFIX + DockConfig.PRESET_PATTERNS.first())
                                                }
                                            }
                                        }
                                        DockThemeMode.AUTO -> {
                                            DockSettingsStore.update(context) {
                                                it.copy(backgroundColor = DockConfig.AUTO_THEME_VALUE)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    },
                )
                if (config.themeMode == DockThemeMode.SOLID) {
                    add(
                        settingsCardScopeItem("dock-preset-colors") {
                            DockPresetColorsRow(
                                currentColor = config.backgroundColor,
                                onSelectColor = { hex ->
                                    DockSettingsStore.update(context) { it.copy(backgroundColor = hex) }
                                },
                                onOpenCustomColor = { showCustomColorDialog = true },
                            )
                        },
                    )
                }
                if (config.themeMode == DockThemeMode.PATTERN) {
                    add(
                        settingsCardScopeItem("dock-preset-patterns") {
                            DockPatternPickerRow(
                                currentValue = config.backgroundColor,
                                onSelectPattern = { patternName ->
                                    DockSettingsStore.update(context) {
                                        it.copy(backgroundColor = DockConfig.PATTERN_PREFIX + patternName)
                                    }
                                },
                            )
                        },
                    )
                }
                add(
                    settingsCardScopeItem("dock-icon-size") {
                        MiuixSliderRow(
                            title = stringResource(R.string.dock_icon_size_title),
                            summary = stringResource(R.string.dock_icon_size_summary),
                            value = config.iconSizeDp,
                            valueRange = DockConfig.MIN_ICON_SIZE_DP..DockConfig.MAX_ICON_SIZE_DP,
                            formatLabel = { "${it.roundToInt()} dp" },
                            onValueChange = { v ->
                                DockSettingsStore.update(context) { it.copy(iconSizeDp = v) }
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("dock-bg-opacity") {
                        MiuixSliderRow(
                            title = stringResource(R.string.dock_bg_opacity_title),
                            summary = stringResource(R.string.dock_bg_opacity_summary),
                            value = config.backgroundAlpha,
                            valueRange = DockConfig.MIN_BACKGROUND_ALPHA..DockConfig.MAX_BACKGROUND_ALPHA,
                            formatLabel = { "${(it * 100f).roundToInt()}%" },
                            onValueChange = { v ->
                                DockSettingsStore.update(context) { it.copy(backgroundAlpha = v) }
                            },
                        )
                    },
                )
            },
        )

        item(key = "dock-gap-3") { Spacer(Modifier.height(12.dp)) }

        // 卡片 4：自动最小化与长按/扩展增强（均默认关闭）
        groupedCardItems(
            keyPrefix = "dock_auto_minimize",
            items = listOfNotNull(
                settingsCardScopeItem("dock-collapse-outside") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_collapse_outside_title),
                        subtitle = stringResource(R.string.dock_collapse_outside_subtitle),
                        checked = config.collapseOnOutsideTouch,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(collapseOnOutsideTouch = checked) }
                        },
                    )
                },
                settingsCardScopeItem("dock-app-long-press-menu") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_app_long_press_menu_title),
                        subtitle = stringResource(R.string.dock_app_long_press_menu_subtitle),
                        checked = config.appLongPressMenuEnabled,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(appLongPressMenuEnabled = checked) }
                        },
                    )
                },
                if (config.appLongPressMenuEnabled) {
                    settingsCardScopeItem("dock-app-shortcuts-in-menu") {
                        SettingSwitchRow(
                            title = stringResource(R.string.dock_app_shortcuts_in_menu_title),
                            subtitle = stringResource(R.string.dock_app_shortcuts_in_menu_subtitle),
                            checked = config.showAppShortcutsInMenu,
                            enabled = true,
                            onCheckedChange = { checked ->
                                DockSettingsStore.update(context) { it.copy(showAppShortcutsInMenu = checked) }
                            },
                        )
                    }
                } else null,
                settingsCardScopeItem("dock-show-status-bar") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_show_status_bar_title),
                        subtitle = stringResource(R.string.dock_show_status_bar_subtitle),
                        checked = config.showStatusBar,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(showStatusBar = checked) }
                        },
                    )
                },
                settingsCardScopeItem("dock-show-toolbar") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_show_toolbar_title),
                        subtitle = stringResource(R.string.dock_show_toolbar_subtitle),
                        checked = config.showToolbar,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(showToolbar = checked) }
                        },
                    )
                },
            ),
        )

        item(key = "dock-gap-4") { Spacer(Modifier.height(12.dp)) }

        // 卡片 5：横屏自动隐藏、输入法隐藏、重置外观
        groupedCardItems(
            keyPrefix = "dock_visibility_reset",
            items = listOf(
                settingsCardScopeItem("dock-hide-landscape") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_hide_landscape_title),
                        subtitle = stringResource(R.string.dock_hide_landscape_subtitle),
                        checked = config.hideInLandscape,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(hideInLandscape = checked) }
                        },
                    )
                },
                settingsCardScopeItem("dock-hide-ime") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_hide_ime_title),
                        subtitle = stringResource(R.string.dock_hide_ime_subtitle),
                        checked = config.hideWhenImeVisible,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(hideWhenImeVisible = checked) }
                        },
                    )
                },
                settingsCardScopeItem("dock-hide-lock-screen") {
                    SettingSwitchRow(
                        title = stringResource(R.string.dock_hide_lock_screen_title),
                        subtitle = stringResource(R.string.dock_hide_lock_screen_subtitle),
                        checked = config.hideOnLockScreen,
                        enabled = true,
                        onCheckedChange = { checked ->
                            DockSettingsStore.update(context) { it.copy(hideOnLockScreen = checked) }
                        },
                    )
                },
                settingsCardScopeItem("dock-reset-appearance") {
                    SettingNavigationRow(
                        icon = { label -> Icon(Icons.Rounded.RestartAlt, contentDescription = label) },
                        title = stringResource(R.string.dock_reset_appearance),
                        subtitle = stringResource(R.string.dock_reset_appearance_summary),
                        onClick = { showResetDialog = true },
                    )
                },
            ),
        )

        item(key = "dock-bottom-spacer") { Spacer(Modifier.height(24.dp)) }
    }

    DockCapsuleStyleDialog(
        show = showCapsuleDialog,
        config = config,
        onDismiss = { showCapsuleDialog = false },
        onUpdate = { transform -> DockSettingsStore.update(context, transform) },
    )

    DockCustomColorDialog(
        show = showCustomColorDialog,
        initialHex = config.backgroundColor,
        onDismiss = { showCustomColorDialog = false },
        onConfirm = { hex ->
            DockSettingsStore.update(context) { it.copy(backgroundColor = hex) }
            showCustomColorDialog = false
        },
    )

    MiuixConfirmDialog(
        show = showResetDialog,
        onDismissRequest = { showResetDialog = false },
        title = stringResource(R.string.dock_reset_appearance),
        message = stringResource(R.string.dock_reset_appearance_confirm),
        confirmText = stringResource(R.string.dock_reset_appearance),
        onConfirm = {
            DockSettingsStore.resetAppearance(context)
            showResetDialog = false
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DockPresetColorsRow(
    currentColor: String,
    onSelectColor: (String) -> Unit,
    onOpenCustomColor: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val normalizedCurrent = currentColor.trim().uppercase()
    val isCustomSelected = DockConfig.PRESET_COLORS.none { it.equals(normalizedCurrent, ignoreCase = true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(BasicComponentDefaults.InsideMargin),
    ) {
        Text(
            text = stringResource(R.string.dock_preset_colors_title),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DockConfig.PRESET_COLORS.forEach { hex ->
                val colorInt = remember(hex) { AndroidColor.parseColor(hex) }
                val swatchColor = Color(colorInt)
                val luma = (0.299f * AndroidColor.red(colorInt) +
                    0.587f * AndroidColor.green(colorInt) +
                    0.114f * AndroidColor.blue(colorInt)) / 255f
                val selected = hex.equals(normalizedCurrent, ignoreCase = true)
                val borderModifier = when {
                    selected -> Modifier.border(3.dp, primary, CircleShape)
                    luma > 0.7f -> Modifier.border(1.dp, MiuixTheme.colorScheme.outline, CircleShape)
                    else -> Modifier
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .then(borderModifier)
                        .clickable { onSelectColor(hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (luma > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 自定义颜色入口（36dp 圆）
            val customParsed = remember(normalizedCurrent, isCustomSelected) {
                if (isCustomSelected) runCatching { AndroidColor.parseColor(normalizedCurrent) }.getOrNull() else null
            }
            val customBg = customParsed?.let { Color(it) } ?: MiuixTheme.colorScheme.surfaceVariant
            val customLuma = customParsed?.let {
                (0.299f * AndroidColor.red(it) + 0.587f * AndroidColor.green(it) + 0.114f * AndroidColor.blue(it)) / 255f
            } ?: 0.5f
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(customBg)
                    .then(
                        if (isCustomSelected) {
                            Modifier.border(3.dp, primary, CircleShape)
                        } else {
                            Modifier.border(1.dp, MiuixTheme.colorScheme.outline, CircleShape)
                        },
                    )
                    .clickable { onOpenCustomColor() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isCustomSelected) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.dock_custom_color_title),
                    tint = if (isCustomSelected) {
                        if (customLuma > 0.5f) Color.Black else Color.White
                    } else {
                        MiuixTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DockPatternPickerRow(
    currentValue: String,
    onSelectPattern: (String) -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val selectedName = currentValue.removePrefix(DockConfig.PATTERN_PREFIX)

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(DockConfig.PRESET_PATTERNS, key = { it }) { name ->
            val selected = name == selectedName
            val shape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(96.dp)
                    .clip(shape)
                    .then(
                        if (selected) Modifier.border(3.dp, primary, shape)
                        else Modifier.border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.4f), shape),
                    )
                    .clickable { onSelectPattern(name) },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawDockProceduralTexture(
                        textureId = name,
                        left = 0f,
                        top = 0f,
                        width = size.width,
                        height = size.height,
                        cornerRadiusPx = 12.dp.toPx(),
                        alpha = 1f,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockCapsuleStyleDialog(
    show: Boolean,
    config: DockConfig,
    onDismiss: () -> Unit,
    onUpdate: ((DockConfig) -> DockConfig) -> Unit,
) {
    var lengthDp by remember(config.capsuleLengthDp) { mutableFloatStateOf(config.capsuleLengthDp) }
    var thicknessDp by remember(config.capsuleThicknessDp) { mutableFloatStateOf(config.capsuleThicknessDp) }
    var marginDp by remember(config.capsuleEdgeMarginDp) { mutableFloatStateOf(config.capsuleEdgeMarginDp) }
    var alpha by remember(config.capsuleAlpha) { mutableFloatStateOf(config.capsuleAlpha) }

    MiuixAdaptiveDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.dock_capsule_style_title),
        actions = listOf(
            MiuixDialogAction(
                text = stringResource(R.string.dock_done),
                primary = true,
                onClick = onDismiss,
            ),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 实时预览卡（60dp 高、圆角 12dp、BottomCenter 对齐胶囊）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = marginDp.coerceIn(0f, 24f).dp)
                        .width(lengthDp.coerceIn(36f, 160f).dp)
                        .height(thicknessDp.coerceIn(4f, 14f).dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = alpha.coerceIn(0.05f, 0.95f))),
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.85f)),
            )
            Spacer(Modifier.height(4.dp))

            val dialogSliderMargin = PaddingValues(vertical = 8.dp)
            MiuixSliderRow(
                title = stringResource(R.string.dock_capsule_width_label),
                value = lengthDp,
                valueRange = DockConfig.MIN_CAPSULE_LENGTH_DP..DockConfig.MAX_CAPSULE_LENGTH_DP,
                insideMargin = dialogSliderMargin,
                formatLabel = { "${it.roundToInt()} dp" },
                onValueChange = { v ->
                    lengthDp = v
                    onUpdate { it.copy(capsuleLengthDp = v) }
                },
            )
            MiuixSliderRow(
                title = stringResource(R.string.dock_capsule_thickness_label),
                value = thicknessDp,
                valueRange = DockConfig.MIN_CAPSULE_THICKNESS_DP..DockConfig.MAX_CAPSULE_THICKNESS_DP,
                insideMargin = dialogSliderMargin,
                formatLabel = { "${it.roundToInt()} dp" },
                onValueChange = { v ->
                    thicknessDp = v
                    onUpdate { it.copy(capsuleThicknessDp = v) }
                },
            )
            MiuixSliderRow(
                title = stringResource(R.string.dock_capsule_edge_margin_label),
                value = marginDp,
                valueRange = DockConfig.MIN_CAPSULE_EDGE_MARGIN_DP..DockConfig.MAX_CAPSULE_EDGE_MARGIN_DP,
                insideMargin = dialogSliderMargin,
                formatLabel = { "${it.roundToInt()} dp" },
                onValueChange = { v ->
                    marginDp = v
                    onUpdate { it.copy(capsuleEdgeMarginDp = v) }
                },
            )
            MiuixSliderRow(
                title = stringResource(R.string.dock_bg_opacity_title),
                value = alpha,
                valueRange = DockConfig.MIN_CAPSULE_ALPHA..DockConfig.MAX_CAPSULE_ALPHA,
                insideMargin = dialogSliderMargin,
                formatLabel = { "${(it * 100f).roundToInt()}%" },
                onValueChange = { v ->
                    alpha = v
                    onUpdate { it.copy(capsuleAlpha = v) }
                },
            )
        }
    }
}

@Composable
private fun DockCustomColorDialog(
    show: Boolean,
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by remember(initialHex, show) {
        mutableStateOf(
            if (initialHex.startsWith("#")) initialHex else DockConfig.DEFAULT_SOLID_COLOR,
        )
    }
    val parsedColor = remember(input) {
        val trimmed = input.trim()
        if (trimmed.length == 7 || trimmed.length == 9) {
            runCatching { AndroidColor.parseColor(trimmed) }.getOrNull()
        } else {
            null
        }
    }

    MiuixAdaptiveDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.dock_custom_color_title),
        summary = stringResource(R.string.dock_custom_color_hint),
        actions = listOf(
            MiuixDialogAction(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
            ),
            MiuixDialogAction(
                text = stringResource(R.string.dock_done),
                primary = true,
                enabled = parsedColor != null,
                onClick = {
                    if (parsedColor != null) {
                        onConfirm(input.trim().uppercase())
                    }
                },
            ),
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(parsedColor?.let { Color(it) } ?: MiuixTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MiuixTheme.colorScheme.outline, CircleShape),
            )
            TextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        if (parsedColor == null && input.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.dock_invalid_color_format),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.error,
            )
        }
    }
}
