@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardPermissionHelper
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.ClipboardFloatEntryClickAction
import com.slideindex.app.settings.ClipboardFloatListStyle
import com.slideindex.app.settings.ClipboardHistoryCapacity
import com.slideindex.app.settings.ClipboardMonitoringMode
import com.slideindex.app.settings.ClipboardOverlayScale
import com.slideindex.app.settings.ExtensionHubSettings
import com.slideindex.app.settings.HistoryFloatHandleAppearance
import com.slideindex.app.settings.StashPanelHandleOpenTab
import com.slideindex.app.settings.StashPanelWidthMode
import com.slideindex.app.settings.toMinimalAppSettings
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.clipboard.ClipboardMonitoringUiState
import com.slideindex.app.ui.settings.clipboard.clipboardMonitorSummaryText
import com.slideindex.app.ui.settings.clipboard.rememberClipboardMonitoringUiState
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingSwitchNavigationRow
import com.slideindex.app.ui.settings.components.SettingExpandableSwitchRow
import com.slideindex.app.ui.settings.components.SettingLinkRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import kotlin.math.roundToInt

/** 「侧边栏·剪贴板」一级入口：外观与布局、浮动剪贴板入口 + 剪贴板监听 / 粘贴 / 历史设置。 */
@Composable
fun StashClipboardSettingsScreen(
    settings: AppSettings,
    clipboardEntryCount: Int,
    onBack: () -> Unit,
    onOpenStashPanel: () -> Unit,
    onOpenClipboardFloat: () -> Unit,
    onClipboardHistoryMaxEntriesChange: (Int) -> Unit,
    onClearClipboardHistory: () -> Unit,
    onClipboardScreenshotMonitoringChange: (Boolean) -> Unit,
    onClipboardMonitoringChange: (Boolean) -> Unit,
    onClipboardOverlayEnabledChange: (Boolean) -> Unit,
    onClipboardOverlayScalePercentChange: (Int) -> Unit,
    onClipboardOverlayGlassEnabledChange: (Boolean) -> Unit,
    onClipboardPasteFvStyleEnabledChange: (Boolean) -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenClipboardMonitoringSettings: () -> Unit,
) {
    val context = LocalContext.current
    val monitoringUi = rememberClipboardMonitoringUiState(settings)
    var showClearClipboardDialog by remember { mutableStateOf(false) }
    val capacityPresets = ClipboardHistoryCapacity.presets
    val capacityIndex = capacityPresets.indexOf(settings.clipboardHistoryMaxEntries).let {
        if (it >= 0) it else capacityPresets.indexOf(100).coerceAtLeast(0)
    }
    var mediaReadGranted by remember {
        mutableStateOf(ClipboardPermissionHelper.hasMediaReadPermission(context))
    }
    var pendingScreenshotEnable by remember { mutableStateOf(false) }
    val mediaReadPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        mediaReadGranted = ClipboardPermissionHelper.hasMediaReadPermission(context)
        if (mediaReadGranted) {
            if (pendingScreenshotEnable) {
                pendingScreenshotEnable = false
                onClipboardScreenshotMonitoringChange(true)
            } else if (settings.clipboardScreenshotMonitoring) {
                com.slideindex.app.overlay.OverlayStatePort.sendCommand(
                    context,
                    com.slideindex.app.overlay.OverlayStatePort.COMMAND_SYNC_SCREENSHOT_MONITORING,
                )
            }
        } else {
            pendingScreenshotEnable = false
        }
    }

    fun requestMediaReadPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mediaReadPermissionLauncher.launch(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            mediaReadGranted = true
            if (pendingScreenshotEnable) {
                pendingScreenshotEnable = false
                onClipboardScreenshotMonitoringChange(true)
            } else if (settings.clipboardScreenshotMonitoring) {
                com.slideindex.app.overlay.OverlayStatePort.sendCommand(
                    context,
                    com.slideindex.app.overlay.OverlayStatePort.COMMAND_SYNC_SCREENSHOT_MONITORING,
                )
            }
        }
    }

    LaunchedEffect(settings.clipboardScreenshotMonitoring) {
        mediaReadGranted = ClipboardPermissionHelper.hasMediaReadPermission(context)
    }

    val historySectionTitle = stringResource(R.string.stash_clipboard_section_history)
    val pasteBehaviorSectionTitle = stringResource(R.string.clipboard_paste_behavior_section)
    val pasteFvStyleScopeHint = stringResource(R.string.clipboard_paste_fv_style_scope_hint)
    val accessibilityGranted = com.slideindex.app.overlay.OverlayStatePort.isServiceConnected()
    val backgroundSectionTitle = stringResource(R.string.clipboard_background_monitoring_section)

    SettingsScreenScaffold(
        title = stringResource(R.string.stash_clipboard_settings_title),
        onBack = onBack,
        contentTopPadding = MiuixTopBarContentDefaults.ContentTopPadding,
    ) {
        // 两个内容量大的子页继续保留入口；原「剪贴板」子页的控件全部平铺到下面。
        groupedCardItems(
            keyPrefix = "sidebar-subpages",
            items = listOf(
                settingsCardScopeItem("sidebar-appearance") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Layers", contentDescription = label) },
                        title = stringResource(R.string.floating_panel_title),
                        subtitle = stringResource(R.string.stash_panel_settings_desc),
                        onClick = onOpenStashPanel,
                    )
                },
                settingsCardScopeItem("clipboard-float") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("ContentPaste", contentDescription = label) },
                        title = stringResource(R.string.clipboard_float_section),
                        subtitle = stringResource(R.string.stash_clipboard_index_clipboard_float_desc),
                        onClick = onOpenClipboardFloat,
                    )
                },
            ),
        )
        settingsLazySmallTitle(
            key = "clipboard-background-section",
            title = backgroundSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "clipboard-background",
            items = buildList {
                add(
                    settingsCardScopeItem("background-monitoring") {
                        // 与首页「手势动画」同款：一行同时带开关与跳转箭头。
                        SettingSwitchNavigationRow(
                            title = stringResource(R.string.clipboard_background_monitoring_title),
                            subtitle = clipboardMonitoringModeLabel(
                                settings.clipboardBackgroundMonitoringMode,
                            ),
                            checked = settings.clipboardBackgroundMonitoring,
                            enabled = true,
                            onCheckedChange = onClipboardMonitoringChange,
                            onNavigate = onOpenClipboardMonitoringSettings,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("clipboard-overlay") {
                        SettingExpandableSwitchRow(
                            title = stringResource(R.string.clipboard_overlay_enabled_title),
                            subtitle = stringResource(R.string.clipboard_overlay_enabled_desc),
                            checked = settings.clipboardOverlayEnabled,
                            enabled = settings.clipboardBackgroundMonitoring && monitoringUi.overlayGranted,
                            onCheckedChange = { enabled ->
                                if (enabled && !monitoringUi.overlayGranted) {
                                    onOpenOverlayPermission()
                                } else {
                                    onClipboardOverlayEnabledChange(enabled)
                                }
                            },
                        ) {
                            SettingsSliderRow(
                                title = stringResource(R.string.clipboard_overlay_preview_size_title),
                                value = settings.clipboardOverlayScalePercent.toFloat(),
                                valueRange = ClipboardOverlayScale.MIN_PERCENT.toFloat()..
                                    ClipboardOverlayScale.MAX_PERCENT.toFloat(),
                                enabled = true,
                                label = "${settings.clipboardOverlayScalePercent}%",
                                formatLabel = { "${it.roundToInt()}%" },
                                onValueChange = { onClipboardOverlayScalePercentChange(it.roundToInt()) },
                            )
                            SettingSwitchRow(
                                title = stringResource(R.string.clipboard_overlay_glass_title),
                                subtitle = stringResource(R.string.clipboard_overlay_glass_desc),
                                checked = settings.clipboardOverlayGlassEnabled,
                                enabled = true,
                                onCheckedChange = onClipboardOverlayGlassEnabledChange,
                            )
                        }
                    },
                )
            },
        )
        groupedCardItems(
            keyPrefix = "clipboard-screenshot",
            items = buildList {
                add(
                    settingsCardScopeItem("screenshot-monitoring") {
                        SettingSwitchRow(
                            title = stringResource(R.string.clipboard_screenshot_monitoring_title),
                            subtitle = stringResource(R.string.clipboard_screenshot_monitoring_desc),
                            checked = settings.clipboardScreenshotMonitoring,
                            enabled = true,
                            onCheckedChange = { enabled ->
                                if (!enabled) {
                                    pendingScreenshotEnable = false
                                    onClipboardScreenshotMonitoringChange(false)
                                    return@SettingSwitchRow
                                }
                                if (mediaReadGranted) {
                                    onClipboardScreenshotMonitoringChange(true)
                                } else {
                                    pendingScreenshotEnable = true
                                    requestMediaReadPermission()
                                }
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("screenshot-media-read-status") {
                        SettingLinkRow(
                            title = stringResource(R.string.clipboard_media_read_status_title),
                            subtitle = stringResource(
                                if (mediaReadGranted) {
                                    R.string.clipboard_media_read_status_granted
                                } else {
                                    R.string.clipboard_media_read_status_denied
                                },
                            ),
                            onClick = {
                                if (!mediaReadGranted) {
                                    requestMediaReadPermission()
                                }
                            },
                        )
                    },
                )
            },
        )
        settingsLazySmallTitle(
            key = "clipboard-paste-behavior-section",
            title = pasteBehaviorSectionTitle,
        )
        settingsLazyTipCard(
            key = "clipboard-paste-fv-scope-tip",
            text = pasteFvStyleScopeHint,
        )
        groupedCardItems(
            keyPrefix = "clipboard-paste-behavior",
            items = listOf(
                settingsCardScopeItem("paste-fv-style") {
                    SettingSwitchRow(
                        title = stringResource(R.string.clipboard_paste_fv_style_enabled),
                        subtitle = stringResource(R.string.clipboard_paste_fv_style_enabled_desc),
                        checked = settings.clipboardPasteFvStyleEnabled,
                        enabled = accessibilityGranted,
                        onCheckedChange = onClipboardPasteFvStyleEnabledChange,
                    )
                },
            ),
        )
        settingsLazySmallTitle(
            key = "clipboard-history-section",
            title = historySectionTitle,
        )
        groupedCardItems(
            keyPrefix = "clipboard-history",
            items = buildList {
                add(
                    settingsCardScopeItem("history-capacity") {
                        SettingDropdownRow(
                            title = stringResource(R.string.clipboard_history_capacity_title),
                            items = capacityPresets.map { clipboardCapacityLabel(it) },
                            selectedIndex = capacityIndex,
                            onSelectedIndexChange = { onClipboardHistoryMaxEntriesChange(capacityPresets[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("clear-history") {
                        SettingLinkRow(
                            title = stringResource(R.string.clipboard_clear_history),
                            subtitle = pluralStringResource(
                                R.plurals.clipboard_history_count,
                                clipboardEntryCount,
                                clipboardEntryCount,
                            ),
                            enabled = clipboardEntryCount > 0,
                            onClick = { showClearClipboardDialog = true },
                        )
                    },
                )
            },
        )
    }

    MiuixConfirmDialog(
        show = showClearClipboardDialog,
        onDismissRequest = { showClearClipboardDialog = false },
        title = stringResource(R.string.clipboard_clear_history_confirm_title),
        message = stringResource(R.string.clipboard_clear_history_confirm_message),
        onConfirm = onClearClipboardHistory,
    )
}

@Composable
private fun clipboardIndexHistorySubtitle(
    settings: AppSettings,
    monitoringUi: ClipboardMonitoringUiState,
    entryCount: Int,
): String {
    val count = pluralStringResource(R.plurals.clipboard_history_count, entryCount, entryCount)
    // 以真实运行状态为准（扩展 tab 的卡片共用同一个 helper，避免两处再走偏）。
    val monitor = clipboardMonitorSummaryText(settings.clipboardBackgroundMonitoring, monitoringUi)
    return stringResource(R.string.stash_clipboard_entry_summary, count, monitor)
}

/** 收纳面板子页：贴边收纳把手。 */
@Composable
fun StashPanelSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onClipboardHistoryFloatEnabledChange: (Boolean) -> Unit,
    onClipboardHistoryFloatEnabledLandscapeChange: (Boolean) -> Unit,
    onClipboardHistoryFloatLockPositionChange: (Boolean) -> Unit,
    onClipboardHistoryFloatHandleWidthChange: (Float) -> Unit,
    onClipboardHistoryFloatHandleHeightChange: (Float) -> Unit,
    onClipboardHistoryFloatHandleAlphaChange: (Float) -> Unit,
    onStashPanelHandleOpenTabChange: (StashPanelHandleOpenTab) -> Unit,
    onStashPanelWidthModeChange: (StashPanelWidthMode) -> Unit,
    onStashPanelHeightModeChange: (com.slideindex.app.settings.StashPanelHeightMode) -> Unit,
    onStashPanelCustomHeightChange: (Float) -> Unit,
    onOpenOverlayPermission: () -> Unit,
) {
    val context = LocalContext.current
    val overlayPermissionGranted = PermissionHelper.canDrawOverlays(context)
    val floatSectionTitle = stringResource(R.string.clipboard_history_float_section)
    val floatOverlayHint = stringResource(R.string.clipboard_history_float_overlay_permission_hint)
    // 「指示条打开面板先显示哪个页签」：三档固定顺序（记住上次 / 闪念 / 剪贴板），照枚举声明顺序渲染。
    val handleOpenTabEntries = StashPanelHandleOpenTab.entries
    val handleOpenTabLabels = handleOpenTabEntries.map { tab ->
        when (tab) {
            StashPanelHandleOpenTab.REMEMBER_LAST ->
                stringResource(R.string.stash_panel_handle_open_tab_remember)
            StashPanelHandleOpenTab.STASH -> stringResource(R.string.stash_panel_tab)
            StashPanelHandleOpenTab.CLIPBOARD -> stringResource(R.string.clipboard_panel_tab)
        }
    }
    // 「面板宽度」：两档，照枚举声明顺序渲染（标准 = 设计稿规格；紧凑 = 用户反馈"太宽"之后补的）。
    val widthModeEntries = StashPanelWidthMode.entries
    val widthModeLabels = widthModeEntries.map { mode ->
        when (mode) {
            StashPanelWidthMode.STANDARD -> stringResource(R.string.stash_panel_width_mode_standard)
            StashPanelWidthMode.COMPACT -> stringResource(R.string.stash_panel_width_mode_compact)
        }
    }
    val heightModeEntries = com.slideindex.app.settings.StashPanelHeightMode.entries
    val heightModeLabels = heightModeEntries.map { mode ->
        when (mode) {
            com.slideindex.app.settings.StashPanelHeightMode.FULL ->
                stringResource(R.string.stash_panel_height_mode_full)
            com.slideindex.app.settings.StashPanelHeightMode.COMPACT ->
                stringResource(R.string.stash_panel_height_mode_compact)
            com.slideindex.app.settings.StashPanelHeightMode.CUSTOM ->
                stringResource(R.string.stash_panel_height_mode_custom)
        }
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.floating_panel_title),
        subtitle = stringResource(R.string.stash_panel_settings_desc),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "clipboard-float-section",
            title = floatSectionTitle,
        )
        if (!overlayPermissionGranted) {
            settingsLazyHint(
                key = "clipboard-float-overlay-hint",
                text = floatOverlayHint,
            )
            groupedCardItems(
                keyPrefix = "clipboard-float-overlay",
                items = buildList {
                    add(
                        settingsCardScopeItem("overlay-permission") {
                            SettingLinkRow(
                                title = stringResource(R.string.clipboard_history_float_open_overlay_permission),
                                subtitle = null,
                                onClick = onOpenOverlayPermission,
                            )
                        },
                    )
                },
            )
        }
        groupedCardItems(
            keyPrefix = "clipboard-float",
            items = buildList {
                add(
                    settingsCardScopeItem("float-enabled") {
                        SettingExpandableSwitchRow(
                            title = stringResource(R.string.clipboard_history_float_enabled_title),
                            subtitle = stringResource(R.string.clipboard_history_float_enabled_desc),
                            checked = settings.clipboardHistoryFloatEnabled,
                            enabled = overlayPermissionGranted,
                            onCheckedChange = onClipboardHistoryFloatEnabledChange,
                        ) {
                            SettingSwitchRow(
                                title = stringResource(R.string.clipboard_history_float_enabled_landscape_title),
                                subtitle = stringResource(R.string.clipboard_history_float_enabled_landscape_desc),
                                checked = settings.clipboardHistoryFloatEnabledLandscape,
                                enabled = true,
                                onCheckedChange = onClipboardHistoryFloatEnabledLandscapeChange,
                            )
                            SettingSwitchRow(
                                title = stringResource(R.string.clipboard_history_float_lock_position_title),
                                subtitle = stringResource(R.string.clipboard_history_float_lock_position_desc),
                                checked = settings.clipboardHistoryFloatLockPosition,
                                enabled = true,
                                onCheckedChange = onClipboardHistoryFloatLockPositionChange,
                            )
                            SettingsSliderRow(
                                title = stringResource(R.string.clipboard_history_float_handle_width_title),
                                value = settings.clipboardHistoryFloatHandleWidthDp,
                                valueRange = HistoryFloatHandleAppearance.MIN_WIDTH_DP..
                                    HistoryFloatHandleAppearance.MAX_WIDTH_DP,
                                enabled = true,
                                label = "${settings.clipboardHistoryFloatHandleWidthDp.roundToInt()} dp",
                                onValueChange = onClipboardHistoryFloatHandleWidthChange,
                            )
                            SettingsSliderRow(
                                title = stringResource(R.string.clipboard_history_float_handle_height_title),
                                value = settings.clipboardHistoryFloatHandleHeightDp,
                                valueRange = HistoryFloatHandleAppearance.MIN_HEIGHT_DP..
                                    HistoryFloatHandleAppearance.MAX_HEIGHT_DP,
                                enabled = true,
                                label = "${settings.clipboardHistoryFloatHandleHeightDp.roundToInt()} dp",
                                onValueChange = onClipboardHistoryFloatHandleHeightChange,
                            )
                            SettingsSliderRow(
                                title = stringResource(R.string.clipboard_history_float_handle_alpha_title),
                                value = settings.clipboardHistoryFloatHandleAlpha,
                                valueRange = HistoryFloatHandleAppearance.MIN_ALPHA..
                                    HistoryFloatHandleAppearance.MAX_ALPHA,
                                enabled = true,
                                label = "${(settings.clipboardHistoryFloatHandleAlpha * 100).roundToInt()}%",
                                formatLabel = { "${(it * 100).roundToInt()}%" },
                                onValueChange = onClipboardHistoryFloatHandleAlphaChange,
                            )
                            // 面板宽度：标准档是设计稿的 78%，窄屏上会盖掉将近四分之三的屏幕。
                            SettingDropdownRow(
                                title = stringResource(R.string.stash_panel_width_mode_title),
                                items = widthModeLabels,
                                selectedIndex = widthModeEntries
                                    .indexOf(settings.stashPanelWidthMode)
                                    .coerceAtLeast(0),
                                onSelectedIndexChange = {
                                    onStashPanelWidthModeChange(widthModeEntries[it])
                                },
                            )
                            SettingDropdownRow(
                                title = stringResource(R.string.stash_panel_height_mode_title),
                                items = heightModeLabels,
                                selectedIndex = heightModeEntries
                                    .indexOf(settings.stashPanelHeightMode)
                                    .coerceAtLeast(0),
                                onSelectedIndexChange = {
                                    onStashPanelHeightModeChange(heightModeEntries[it])
                                },
                            )
                            if (settings.stashPanelHeightMode ==
                                com.slideindex.app.settings.StashPanelHeightMode.CUSTOM
                            ) {
                                SettingsSliderRow(
                                    title = stringResource(R.string.stash_panel_custom_height),
                                    value = settings.stashPanelCustomHeightFraction ?: 0.8f,
                                    valueRange = 0.4f..1.0f,
                                    steps = 11,
                                    enabled = true,
                                    label = "${(((settings.stashPanelCustomHeightFraction ?: 0.8f) * 100).toInt())}%",
                                    onValueChange = onStashPanelCustomHeightChange,
                                )
                            }
                        }
                    },
                )
                // 起始页签是侧边栏/把手的通用打开行为：不再藏在“启用贴边收纳把手”的展开
                // 子项里（反馈 #32：从动作打开侧边栏时也应按它选页签，且把手关闭也能改）。
                add(
                    settingsCardScopeItem("stash-panel-open-tab") {
                        SettingDropdownRow(
                            title = stringResource(R.string.stash_panel_handle_open_tab_title),
                            items = handleOpenTabLabels,
                            selectedIndex = handleOpenTabEntries
                                .indexOf(settings.stashPanelHandleOpenTab)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = {
                                onStashPanelHandleOpenTabChange(handleOpenTabEntries[it])
                            },
                        )
                    },
                )
            },
        )
    }
}

/**
 * 浮动剪贴板小窗子页，全部作用在新组件
 * （`ComponentFloatOverlayWindow` 外壳 + `ClipboardCard` 内容）上。
 *
 * 总开关已移除、功能强制开启；剩余的主要设置：
 * 1. 键盘弹出时显示（+ 先显示入口按钮）：IME 自动弹出，勾选则先出 chip 态；
 * 2. 列表样式：`ClipboardCard` 的单行 / 多行卡片两种布局；
 * 3. 自动关闭秒数：新浮窗无操作后自动 dismiss；
 * 4. 失焦自动半透明：浮窗失焦时内容 alpha 降低，回焦恢复；
 * 5. 应用黑名单：IME 弹出时不显示（前台包名命中即不弹）。
 */
@Composable
fun ClipboardFloatSettingsScreen(
    settings: AppSettings,
    accessibilityGranted: Boolean,
    onBack: () -> Unit,
    onClipboardFloatImeAutoShowChange: (Boolean) -> Unit,
    onClipboardFloatShowChipChange: (Boolean) -> Unit,
    onClipboardFloatListStyleChange: (ClipboardFloatListStyle) -> Unit,
    onClipboardFloatNewestAtBottomChange: (Boolean) -> Unit,
    onClipboardFloatTabsAtBottomChange: (Boolean) -> Unit,
    onClipboardFloatEntryClickActionChange: (ClipboardFloatEntryClickAction) -> Unit,
    onClipboardFloatAutoCloseSecondsChange: (Int) -> Unit,
    onClipboardFloatAutoDimWhenUnfocusedChange: (Boolean) -> Unit,
    onOpenClipboardFloatBlacklist: () -> Unit,
) {
    val clipboardFloatPageHint = stringResource(R.string.clipboard_float_settings_desc)
    val clipboardFloatA11yHint = stringResource(R.string.clipboard_float_a11y_hint)
    val clipboardFloatScopeHint = stringResource(R.string.clipboard_float_settings_scope_hint)
    val clipboardFloatImeSectionTitle = stringResource(R.string.clipboard_float_ime_section)
    val clipboardFloatAppearanceSectionTitle = stringResource(R.string.clipboard_float_appearance_section)
    val autoCloseOptions = listOf(0, 5, 10, 15, 30, 60)
    val autoCloseLabels = listOf(
        stringResource(R.string.clipboard_float_auto_close_never),
        stringResource(R.string.clipboard_float_auto_close_5s),
        stringResource(R.string.clipboard_float_auto_close_10s),
        stringResource(R.string.clipboard_float_auto_close_15s),
        stringResource(R.string.clipboard_float_auto_close_30s),
        stringResource(R.string.clipboard_float_auto_close_60s),
    )
    val selectedAutoCloseIndex = autoCloseOptions.indexOf(settings.clipboardFloatAutoCloseSeconds).let {
        if (it >= 0) it else 0
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.clipboard_float_section),
        pageHint = clipboardFloatPageHint,
        onBack = onBack,
    ) {
        if (!accessibilityGranted) {
            settingsLazyTipCard(
                key = "clipboard-float-a11y-tip",
                text = clipboardFloatA11yHint,
            )
        }
        settingsLazyTipCard(
            key = "clipboard-float-scope-tip",
            text = clipboardFloatScopeHint,
        )
        settingsLazySmallTitle(
            key = "clipboard-float-ime-section",
            title = clipboardFloatImeSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "clipboard-float-ime",
            items = listOf(
                // IME 自动弹出；子项「先显示入口按钮」决定弹出的形态（chip / 直接大窗）。
                settingsCardScopeItem("float-ime-enabled") {
                    SettingExpandableSwitchRow(
                        title = stringResource(R.string.clipboard_float_enabled_title),
                        subtitle = stringResource(R.string.clipboard_float_enabled_desc),
                        checked = settings.clipboardImeAutoShow,
                        enabled = true,
                        onCheckedChange = onClipboardFloatImeAutoShowChange,
                    ) {
                        SettingSwitchRow(
                            title = stringResource(R.string.clipboard_float_show_chip_title),
                            subtitle = stringResource(R.string.clipboard_float_show_chip_desc),
                            checked = settings.clipboardFloatShowChip,
                            enabled = true,
                            onCheckedChange = onClipboardFloatShowChipChange,
                        )
                    }
                },
            ),
        )
        settingsLazySmallTitle(
            key = "clipboard-float-appearance-section",
            title = clipboardFloatAppearanceSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "clipboard-float-appearance",
            items = listOf(
                // 3) 列表样式：上游的「单行 / 多行卡片」+ 本仓库个性化的「多行列表」。
                //    顺序与 ClipboardFloatListStyle 解耦，索引到枚举只在这里映射一次。
                settingsCardScopeItem("float-style") {
                    SettingDropdownRow(
                        title = stringResource(R.string.clipboard_float_style_title),
                        items = listOf(
                            stringResource(R.string.clipboard_float_style_single_line),
                            stringResource(R.string.clipboard_float_style_card),
                            stringResource(R.string.clipboard_float_style_detail_card),
                        ),
                        selectedIndex = when (settings.clipboardFloatListStyle) {
                            ClipboardFloatListStyle.SINGLE_LINE -> 0
                            ClipboardFloatListStyle.CARD -> 1
                            ClipboardFloatListStyle.DETAIL_CARD -> 2
                        },
                        onSelectedIndexChange = {
                            onClipboardFloatListStyleChange(
                                when (it) {
                                    0 -> ClipboardFloatListStyle.SINGLE_LINE
                                    1 -> ClipboardFloatListStyle.CARD
                                    else -> ClipboardFloatListStyle.DETAIL_CARD
                                },
                            )
                        },
                    )
                },
                // 3a) 最新记录放在底部：列表倒序渲染，滚离底部时出现「回到最新」气泡。
                settingsCardScopeItem("float-newest-at-bottom") {
                    SettingSwitchRow(
                        title = stringResource(R.string.clipboard_float_newest_at_bottom_title),
                        subtitle = stringResource(R.string.clipboard_float_newest_at_bottom_desc),
                        checked = settings.clipboardFloatNewestAtBottom,
                        enabled = true,
                        onCheckedChange = onClipboardFloatNewestAtBottomChange,
                    )
                },
                // 3b) 类型栏放在底部：分类 tab 行移到卡片最底部（给列表让出顶部空间）。
                settingsCardScopeItem("float-tabs-at-bottom") {
                    SettingSwitchRow(
                        title = stringResource(R.string.clipboard_float_tabs_at_bottom_title),
                        subtitle = stringResource(R.string.clipboard_float_tabs_at_bottom_desc),
                        checked = settings.clipboardFloatTabsAtBottom,
                        enabled = true,
                        onCheckedChange = onClipboardFloatTabsAtBottomChange,
                    )
                },
                // 3c) 单击动作：上游现状（弹条目菜单）/ 粘贴 / 复制并粘贴。
                //     选后两档时条目菜单没有入口（三点的工具条是另一套动作）。
                settingsCardScopeItem("float-click-action") {
                    SettingDropdownRow(
                        title = stringResource(R.string.clipboard_float_click_action_title),
                        items = listOf(
                            stringResource(R.string.clipboard_float_click_action_menu),
                            stringResource(R.string.clipboard_float_click_action_paste),
                            stringResource(R.string.clipboard_float_click_action_copy_and_paste),
                        ),
                        selectedIndex = when (settings.clipboardEntryClickAction) {
                            ClipboardFloatEntryClickAction.PASTE -> 1
                            ClipboardFloatEntryClickAction.COPY_AND_PASTE -> 2
                            // MENU（默认）与只为兼容旧存储保留的 COPY 都显示「打开菜单」。
                            else -> 0
                        },
                        onSelectedIndexChange = { index ->
                            onClipboardFloatEntryClickActionChange(
                                when (index) {
                                    1 -> ClipboardFloatEntryClickAction.PASTE
                                    2 -> ClipboardFloatEntryClickAction.COPY_AND_PASTE
                                    else -> ClipboardFloatEntryClickAction.MENU
                                },
                            )
                        },
                    )
                },
                // 4) 自动关闭：新浮窗无操作后自动 dismiss（0 = 从不）。
                settingsCardScopeItem("float-auto-close") {
                    SettingDropdownRow(
                        title = stringResource(R.string.clipboard_float_auto_close_title),
                        items = autoCloseLabels,
                        selectedIndex = selectedAutoCloseIndex,
                        onSelectedIndexChange = {
                            onClipboardFloatAutoCloseSecondsChange(autoCloseOptions[it])
                        },
                    )
                },
                // 5) 失焦自动半透明：外壳监听点击窗外，内容 alpha 降低 / 回焦恢复。
                settingsCardScopeItem("float-auto-dim") {
                    SettingSwitchRow(
                        title = stringResource(R.string.clipboard_float_auto_dim_title),
                        subtitle = stringResource(R.string.clipboard_float_auto_dim_desc),
                        checked = settings.clipboardFloatAutoDimWhenUnfocused,
                        enabled = true,
                        onCheckedChange = onClipboardFloatAutoDimWhenUnfocusedChange,
                    )
                },
                // 6) 应用黑名单：IME 弹出时前台包名命中就不显示。
                settingsCardScopeItem("float-blacklist") {
                    SettingLinkRow(
                        title = stringResource(R.string.clipboard_float_app_blacklist),
                        subtitle = pluralStringResource(
                            R.plurals.clipboard_float_app_blacklist_desc,
                            settings.clipboardFloatBlockedPackages.size,
                            settings.clipboardFloatBlockedPackages.size,
                            settings.clipboardFloatPasteSuccessCount,
                            settings.clipboardFloatPasteFailCount,
                        ),
                        onClick = onOpenClipboardFloatBlacklist,
                    )
                },
            ),
        )
    }
}

@Composable
fun SettingsCardScope.StashClipboardEntryCard(
    settings: ExtensionHubSettings,
    clipboardEntryCount: Int,
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit,
) {
    val monitoringUi = rememberClipboardMonitoringUiState(settings.toMinimalAppSettings())
    // 和剪贴板页共用同一个 helper：只看真实运行状态，LSPosed 不再被当成"要 Shizuku"。
    SettingNavigationRow(
        icon = { label ->
            Icon(HubLeadingIcons.stashClipboard(outlinedLeadingIcons), contentDescription = label)
        },
        title = stringResource(R.string.stash_clipboard_entry_title),
        subtitle = clipboardIndexHistorySubtitle(
            settings.toMinimalAppSettings(),
            monitoringUi,
            clipboardEntryCount,
        ),
        onClick = onClick,
    )
}

@Composable
internal fun clipboardMonitoringModeLabel(mode: ClipboardMonitoringMode): String = when (mode) {
    ClipboardMonitoringMode.FOLLOW_PRIVILEGE ->
        stringResource(R.string.clipboard_monitoring_mode_follow_privilege)
    ClipboardMonitoringMode.SHIZUKU_LOGS ->
        stringResource(R.string.clipboard_monitoring_mode_shizuku_logs)
    ClipboardMonitoringMode.SHIZUKU_HIDDEN_API ->
        stringResource(R.string.clipboard_monitoring_mode_shizuku_hidden_api)
    ClipboardMonitoringMode.ROOT_LOGS ->
        stringResource(R.string.clipboard_monitoring_mode_root_logs)
    ClipboardMonitoringMode.ROOT_HIDDEN_API ->
        stringResource(R.string.clipboard_monitoring_mode_root_hidden_api)
    ClipboardMonitoringMode.LSPOSED ->
        stringResource(R.string.clipboard_monitoring_mode_lsposed)
    ClipboardMonitoringMode.STANDARD ->
        stringResource(R.string.clipboard_monitoring_mode_standard)
}

@Composable
internal fun clipboardMonitoringModeDescription(
    mode: ClipboardMonitoringMode,
    settings: AppSettings,
): String = when (mode) {
    ClipboardMonitoringMode.FOLLOW_PRIVILEGE -> {
        val effective = mode.effective(settings.privilegeMode)
        val path = when {
            effective.usesRoot -> stringResource(R.string.privilege_mode_root)
            else -> stringResource(R.string.privilege_mode_shizuku)
        }
        stringResource(R.string.clipboard_monitoring_mode_follow_privilege_desc, path)
    }
    ClipboardMonitoringMode.SHIZUKU_LOGS ->
        stringResource(R.string.clipboard_monitoring_mode_shizuku_logs_desc)
    ClipboardMonitoringMode.SHIZUKU_HIDDEN_API ->
        stringResource(R.string.clipboard_monitoring_mode_shizuku_hidden_api_desc)
    ClipboardMonitoringMode.ROOT_LOGS ->
        stringResource(R.string.clipboard_monitoring_mode_root_logs_desc)
    ClipboardMonitoringMode.ROOT_HIDDEN_API ->
        stringResource(R.string.clipboard_monitoring_mode_root_hidden_api_desc)
    ClipboardMonitoringMode.LSPOSED ->
        stringResource(R.string.clipboard_monitoring_mode_lsposed_desc)
    ClipboardMonitoringMode.STANDARD ->
        stringResource(R.string.clipboard_monitoring_mode_standard_desc)
}

@Composable
private fun clipboardCapacityLabel(capacity: Int): String =
    if (capacity == ClipboardHistoryCapacity.UNLIMITED) {
        stringResource(R.string.clipboard_history_capacity_unlimited)
    } else {
        capacity.toString()
    }
