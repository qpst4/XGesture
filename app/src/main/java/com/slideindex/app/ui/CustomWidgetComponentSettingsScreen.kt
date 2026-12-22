package com.slideindex.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard

/** 为「自定义组件」挑选作为内容的快捷启动器面板。 */
@Composable
fun CustomWidgetComponentSettingsScreen(
    settings: AppSettings,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
) {
    val panels = settings.quickLauncherPanels
    val selectedId = panels.firstOrNull { it.id == settings.customWidgetPanelId }?.id
        ?: panels.firstOrNull()?.id
    val emptyText = stringResource(R.string.custom_widget_component_empty)
    val panelsTitle = stringResource(R.string.custom_widget_component_panels_section)
    SettingsScreenScaffold(
        title = stringResource(R.string.custom_widget_component_settings_title),
        pageHint = stringResource(R.string.custom_widget_component_settings_desc),
        onBack = onBack,
    ) {
        if (panels.isEmpty()) {
            settingsLazyTipCard(
                key = "custom-widget-empty",
                text = emptyText,
            )
        }
        settingsLazySmallTitle(
            key = "custom-widget-panels-title",
            title = panelsTitle,
        )
        groupedCardItems(
            keyPrefix = "custom-widget-panels",
            items = panels.map { panel ->
                settingsCardScopeItem("panel-${panel.id}") {
                    val contentCount = panel.items.count {
                        it.type == QuickLauncherItemType.APP || it.type == QuickLauncherItemType.ACTION
                    }
                    SettingNavigationRow(
                        icon = { label -> Icon(Icons.Outlined.Settings, contentDescription = label) },
                        title = panel.name.ifBlank { stringResource(R.string.custom_widget_component_default_panel_name) },
                        subtitle = stringResource(
                            R.string.custom_widget_component_panel_summary,
                            contentCount,
                            panel.columnsPerPage,
                            panel.rowsPerPage,
                        ),
                        trailingContent = if (panel.id == selectedId) {
                            { Text(stringResource(R.string.custom_widget_component_selected)) }
                        } else {
                            null
                        },
                        onClick = { onSelect(panel.id) },
                    )
                }
            },
        )
    }
}
