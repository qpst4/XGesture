@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.PanelIconShape
import com.slideindex.app.overlay.pickresult.SearchEngineIcon
import com.slideindex.app.overlay.pickresult.searchIconSizeForColumns
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineIconShape
import com.slideindex.app.settings.SearchEngineStore
import com.slideindex.app.settings.SearchPanelAppDisplayStyle
import com.slideindex.app.settings.SearchPanelBackgroundStyle
import com.slideindex.app.settings.SearchPanelBarPosition
import com.slideindex.app.settings.SearchPanelEnterAction
import com.slideindex.app.settings.SearchPanelInputBehavior
import com.slideindex.app.settings.SearchPanelListOrder
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingExpandableDropdownRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.roundToInt

@Composable
fun SearchPanelPresentationLayoutSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onSetSearchPanelBarPosition: (SearchPanelBarPosition) -> Unit,
    onSetSearchPanelFollowTriggerSide: (Boolean) -> Unit = {},
    onSetSearchPanelListOrder: (SearchPanelListOrder) -> Unit,
    onSetSearchPanelAppDisplayStyle: (SearchPanelAppDisplayStyle) -> Unit,
    onSetSearchPanelLibraryDisplayStyle: (SearchPanelAppDisplayStyle) -> Unit = {},
    onSetSearchPanelIconShape: (PanelIconShape) -> Unit = {},
    onSetSearchEngineGridColumns: (Int) -> Unit,
    onSetSearchEngineGridRows: (Int) -> Unit,
    onSetSearchEngineShowLabels: (Boolean) -> Unit,
    onSetSearchEngineIconShape: (SearchEngineIconShape) -> Unit,
    onSetSearchPanelBackgroundStyle: (Int) -> Unit = {},
    onSetSearchPanelBlurRadiusDp: (Int) -> Unit = {},
    onSetSearchPanelDimPercent: (Int) -> Unit = {},
    onSetSearchPanelInputBehavior: (SearchPanelInputBehavior) -> Unit,
    onSetSearchPanelEnterAction: (SearchPanelEnterAction) -> Unit,
    onSetSearchPanelSelectAllToolbar: (Boolean) -> Unit = {},
    onSetSearchPanelPinnedAppsEnabled: (Boolean) -> Unit = {},
    onOpenSearchPanelPinnedApps: () -> Unit = {},
) {
    val context = LocalContext.current
    val barPositions = SearchPanelBarPosition.entries
    val listOrders = SearchPanelListOrder.entries
    val appDisplayStyles = SearchPanelAppDisplayStyle.entries
    val iconShapes = listOf(
        SearchEngineIconShape.FOLLOW_GLOBAL,
        SearchEngineIconShape.SQUIRCLE,
        SearchEngineIconShape.CIRCLE,
        SearchEngineIconShape.ROUNDED_RECT,
        SearchEngineIconShape.ORIGINAL,
    )
    val enginePreview = remember(settings.searchEngines) {
        SearchEngineStore.textPickPanelEngines(settings.searchEngines)
    }
    val inputBehaviorEntries = SearchPanelInputBehavior.entries
    val enterActionEntries = SearchPanelEnterAction.entries
    val engineSectionTitle = stringResource(R.string.search_panel_settings_section_engines)
    val pinnedAppsSectionTitle = stringResource(R.string.search_panel_pinned_apps_section)
    val behaviorSectionTitle = stringResource(R.string.search_panel_settings_section_behavior)

    // 默认引擎已挪到「搜索面板 → 搜索引擎」区，这里只在回车键动作会用到引擎时提示当前引擎。
    val enterActionEngineName = if (settings.searchPanelEnterAction == SearchPanelEnterAction.SEARCH_ENGINE) {
        val resolved = SearchEngineStore.findTextEngineById(
            settings.searchEngines,
            settings.searchPanelDefaultEngineId,
        ) ?: SearchEngineStore.textPickPanelEngines(settings.searchEngines).firstOrNull()
        resolved?.name
    } else {
        null
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.search_panel_settings_section_layout),
        pageHint = stringResource(R.string.search_panel_presentation_layout_entry_desc),
        onBack = onBack,
    ) {
        groupedCardItems(
            keyPrefix = "search_panel_layout",
            items = buildList {
                add(
                    settingsCardScopeItem("bar-position") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_bar_position_title),
                            items = barPositions.map { searchPanelBarPositionLabel(it) },
                            selectedIndex = barPositions.indexOf(settings.searchPanelBarPosition).coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchPanelBarPosition(barPositions[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("follow-trigger-side") {
                        SettingSwitchRow(
                            title = stringResource(R.string.search_panel_follow_trigger_side),
                            subtitle = stringResource(R.string.search_panel_follow_trigger_side_desc),
                            checked = settings.searchPanelFollowTriggerSide,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelFollowTriggerSide,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("list-order") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_list_order_title),
                            items = listOrders.map { searchPanelListOrderLabel(it) },
                            selectedIndex = listOrders.indexOf(settings.searchPanelListOrder).coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchPanelListOrder(listOrders[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("app-display-style") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_app_display_style_title),
                            items = appDisplayStyles.map { searchPanelAppDisplayStyleLabel(it) },
                            selectedIndex = appDisplayStyles.indexOf(settings.searchPanelAppDisplayStyle).coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchPanelAppDisplayStyle(appDisplayStyles[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-display-style") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_library_display_style_title),
                            items = appDisplayStyles.map { searchPanelAppDisplayStyleLabel(it) },
                            selectedIndex = appDisplayStyles.indexOf(settings.searchPanelLibraryDisplayStyle).coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchPanelLibraryDisplayStyle(appDisplayStyles[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("app-icon-shape") {
                        val shapes = listOf(
                            PanelIconShape.FOLLOW_GLOBAL to R.string.icon_shape_follow_global,
                            PanelIconShape.SQUIRCLE to R.string.fv_icon_shape_squircle,
                            PanelIconShape.CIRCLE to R.string.fv_icon_shape_circle,
                            PanelIconShape.ROUNDED_RECT to R.string.fv_icon_shape_rounded_rect,
                            PanelIconShape.ORIGINAL to R.string.fv_icon_shape_original,
                        )
                        val selectedIndex = shapes.indexOfFirst { it.first == settings.searchPanel.iconShape }
                            .coerceAtLeast(0)
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_app_icon_shape_title),
                            items = shapes.map { stringResource(it.second) },
                            selectedIndex = selectedIndex,
                            onSelectedIndexChange = { onSetSearchPanelIconShape(shapes[it].first) },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(
            key = "engine_section",
            title = engineSectionTitle,
        )
        if (enginePreview.isNotEmpty()) {
            item(key = "search_panel_engine_preview") {
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 4.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    SearchEngineDockPreview(
                        engines = enginePreview,
                        columns = settings.searchEngineGridColumns,
                        rows = settings.searchEngineGridRows,
                        showLabels = settings.searchEngineShowLabels,
                        iconShape = settings.searchEngineIconShape,
                        globalIconShape = settings.globalIconShape,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
        groupedCardItems(
            keyPrefix = "search_panel_engine",
            items = buildList {
                add(
                    settingsCardScopeItem("icon-shape") {
                        SettingDropdownRow(
                            title = stringResource(R.string.fv_ring_launcher_icon_shape_title),
                            subtitle = stringResource(R.string.search_panel_engine_layout_shared_hint),
                            items = iconShapes.map { searchEngineIconShapeLabel(it) },
                            selectedIndex = iconShapes.indexOf(settings.searchEngineIconShape).coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchEngineIconShape(iconShapes[it]) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("grid-rows") {
                        SettingsSliderRow(
                            title = stringResource(R.string.search_engine_grid_rows),
                            value = settings.searchEngineGridRows.toFloat(),
                            valueRange = 1f..4f,
                            steps = 2,
                            enabled = true,
                            label = stringResource(
                                R.string.quick_launcher_grid_rows_label,
                                settings.searchEngineGridRows,
                            ),
                            onValueChange = { onSetSearchEngineGridRows(it.roundToInt()) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("grid-columns") {
                        SettingsSliderRow(
                            title = stringResource(R.string.search_engine_grid_columns),
                            value = settings.searchEngineGridColumns.toFloat(),
                            valueRange = 3f..8f,
                            steps = 4,
                            enabled = true,
                            label = stringResource(
                                R.string.quick_launcher_grid_columns_label,
                                settings.searchEngineGridColumns,
                            ),
                            onValueChange = { onSetSearchEngineGridColumns(it.roundToInt()) },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("show-labels") {
                        SettingSwitchRow(
                            title = stringResource(R.string.search_engine_show_labels),
                            subtitle = stringResource(R.string.search_engine_show_labels_desc),
                            checked = settings.searchEngineShowLabels,
                            enabled = true,
                            onCheckedChange = onSetSearchEngineShowLabels,
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(
            key = "behavior_section",
            title = behaviorSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "search_panel_behavior",
            items = buildList {
                add(
                    settingsCardScopeItem("input-behavior") {
                        SettingExpandableDropdownRow(
                            title = stringResource(R.string.search_panel_input_behavior_title),
                            items = inputBehaviorEntries.map { searchPanelInputBehaviorLabel(it) },
                            selectedIndex = inputBehaviorEntries.indexOf(settings.searchPanelInputBehavior)
                                .coerceAtLeast(0),
                            expanded = settings.searchPanelInputBehavior == SearchPanelInputBehavior.SELECT_ALL,
                            onSelectedIndexChange = { onSetSearchPanelInputBehavior(inputBehaviorEntries[it]) },
                        ) {
                            SettingSwitchRow(
                                title = stringResource(R.string.search_panel_select_all_toolbar_title),
                                subtitle = stringResource(R.string.search_panel_select_all_toolbar_desc),
                                checked = settings.searchPanelSelectAllToolbar,
                                enabled = true,
                                onCheckedChange = onSetSearchPanelSelectAllToolbar,
                            )
                        }
                    },
                )
                add(
                    settingsCardScopeItem("enter-action") {
                        SettingDropdownRow(
                            title = stringResource(R.string.search_panel_enter_action_title),
                            subtitle = enterActionEngineName?.let {
                                stringResource(R.string.search_panel_enter_action_engine_subtitle, it)
                            },
                            items = enterActionEntries.map { searchPanelEnterActionLabel(it) },
                            selectedIndex = enterActionEntries.indexOf(settings.searchPanelEnterAction)
                                .coerceAtLeast(0),
                            onSelectedIndexChange = { onSetSearchPanelEnterAction(enterActionEntries[it]) },
                        )
                    },
                )
            },
        )

        // 放页面最底部：这是可选的呈现方式，不抢「布局」「引擎」「行为」三组的注意力。
        settingsLazySmallTitle(
            key = "pinned_apps_section",
            title = pinnedAppsSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "search_panel_pinned_apps",
            items = buildList {
                add(
                    settingsCardScopeItem("pinned-apps-switch") {
                        SettingSwitchRow(
                            title = stringResource(R.string.search_panel_pinned_apps_title),
                            subtitle = stringResource(R.string.search_panel_pinned_apps_switch_desc),
                            checked = settings.searchPanelPinnedAppsEnabled,
                            enabled = true,
                            onCheckedChange = onSetSearchPanelPinnedAppsEnabled,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("pinned-apps-pick") {
                        val count = settings.searchPanelPinnedApps.size
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Apps", contentDescription = label) },
                            title = stringResource(R.string.search_panel_pinned_apps_pick_entry),
                            subtitle = if (count > 0) {
                                stringResource(R.string.search_panel_pinned_apps_summary_count, count)
                            } else {
                                stringResource(R.string.search_panel_pinned_apps_summary_empty)
                            },
                            onClick = onOpenSearchPanelPinnedApps,
                        )
                    },
                )
            },
        )
    }
}

@Composable
private fun searchEngineIconShapeLabel(shape: SearchEngineIconShape): String = when (shape) {
    SearchEngineIconShape.FOLLOW_GLOBAL -> stringResource(R.string.icon_shape_follow_global)
    SearchEngineIconShape.SQUIRCLE -> stringResource(R.string.fv_icon_shape_squircle)
    SearchEngineIconShape.CIRCLE -> stringResource(R.string.fv_icon_shape_circle)
    SearchEngineIconShape.ROUNDED_RECT -> stringResource(R.string.fv_icon_shape_rounded_rect)
    SearchEngineIconShape.ORIGINAL -> stringResource(R.string.fv_icon_shape_original)
    SearchEngineIconShape.DEFAULT -> stringResource(R.string.icon_shape_follow_global)
    SearchEngineIconShape.SQUARE -> stringResource(R.string.fv_icon_shape_squircle)
}

/**
 * 引擎区只读预览：直接按 dock 的图标尺寸/标签/形状口径画一页，
 * 让"行数/列数/显示名称/图标形状"改完立刻有反馈。
 */
@Composable
private fun SearchEngineDockPreview(
    engines: List<SearchEngineConfig>,
    columns: Int,
    rows: Int,
    showLabels: Boolean,
    iconShape: SearchEngineIconShape,
    globalIconShape: FvIconShape = FvIconShape.SQUIRCLE,
    modifier: Modifier = Modifier,
) {
    if (engines.isEmpty()) return
    val columnCount = columns.coerceIn(3, 8)
    val rowCount = rows.coerceIn(1, 4)
    val iconSize = searchIconSizeForColumns(columnCount)
    val page = engines.take(columnCount * rowCount)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        page.chunked(columnCount).forEach { rowEngines ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                rowEngines.forEach { engine ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SearchEngineIcon(
                            engine = engine,
                            modifier = Modifier.size(iconSize),
                            iconShape = iconShape,
                            globalIconShape = globalIconShape,
                        )
                        if (showLabels) {
                            Text(
                                text = engine.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
                repeat(columnCount - rowEngines.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
