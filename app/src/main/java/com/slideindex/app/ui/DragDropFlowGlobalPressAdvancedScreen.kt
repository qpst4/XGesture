package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

/**
 * 全局长按的进阶选项：预取文字与生效应用白名单。
 *
 * 从主设置页拆出来，避免全局长按区域把低频选项和常用触发参数混在一张长列表里。
 */
@Composable
fun DragDropFlowGlobalPressAdvancedScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onGlobalPressEarlyTextChange: (Boolean) -> Unit,
    onGlobalPressWhitelistChange: (String) -> Unit,
) {
    var showWhitelistSheet by remember { mutableStateOf(false) }
    val whitelistPackages = remember(settings.dragDropFlowGlobalPressWhitelist) {
        if (settings.dragDropFlowGlobalPressWhitelist.isBlank()) {
            emptySet()
        } else {
            settings.dragDropFlowGlobalPressWhitelist
                .split('|', ',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        }
    }
    val advancedSectionTitle = stringResource(R.string.drag_drop_flow_global_press_advanced_section)

    SettingsScreenScaffold(
        title = stringResource(R.string.drag_drop_flow_global_press_advanced_title),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "drag_drop_flow_global_press_advanced_section",
            title = advancedSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "drag_drop_flow_global_press_advanced",
            items = buildList {
                add(
                    settingsCardScopeItem("early_text") {
                        SettingSwitchRow(
                            title = stringResource(R.string.drag_drop_flow_global_press_early_text_title),
                            subtitle = stringResource(R.string.drag_drop_flow_global_press_early_text_summary),
                            checked = settings.dragDropFlowGlobalPressEarlyText,
                            enabled = settings.dragDropFlowEnabled,
                            onCheckedChange = onGlobalPressEarlyTextChange,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("whitelist") {
                        val whitelistSummary = if (whitelistPackages.isEmpty()) {
                            stringResource(R.string.drag_drop_flow_global_press_whitelist_all_hint)
                        } else {
                            stringResource(
                                R.string.drag_drop_flow_global_press_whitelist_limited,
                                whitelistPackages.size,
                            )
                        }
                        SettingNavigationRow(
                            title = stringResource(R.string.drag_drop_flow_whitelist_title),
                            subtitle = whitelistSummary,
                            enabled = settings.dragDropFlowEnabled,
                            onClick = { showWhitelistSheet = true },
                        )
                    }
                )
            }
        )
    }

    GlobalPressWhitelistBottomSheet(
        show = showWhitelistSheet,
        selectedPackages = whitelistPackages,
        onDismissRequest = { showWhitelistSheet = false },
        onSave = { selected ->
            onGlobalPressWhitelistChange(selected.joinToString("|"))
            showWhitelistSheet = false
        },
    )
}
