package com.slideindex.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.SettingsPageHintCard
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingSegmentedRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.widget.component.RunningStatusPrefs

/**
 * 「运行情况」微件设置页（Miuix 卡片风格）。
 *
 * 页面区域 → 组件映射（AGENTS 5.3）：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 特权模式说明 | `settingsLazyTipCard` | 纯说明卡片，不承载交互 |
 * | 默认单击动作 | `groupedCardItems` + `SettingSegmentedRow` | 4 选 1：全屏/小窗/详情/停止 |
 * | 显示系统进程 | `groupedCardItems` + `SettingSwitchRow` | 行内开关控制 |
 * | 排序方式与方向 | `groupedCardItems` + `SettingSegmentedRow` | 排序列与升降序分段切换 |
 */
@Composable
fun RunningStatusSettingsScreen(onBack: () -> Unit) {
    val pageTitle = stringResource(R.string.running_status_settings_title)
    val pageSubtitle = stringResource(R.string.running_status_settings_subtitle)
    // body 自己就是唯一滚动区：顶栏折叠需要跟同一条列表状态（见 MiuixSettingsScreenScaffold.body）。
    val listState = rememberLazyListState()
    SettingsScreenScaffold(
        title = pageTitle,
        onBack = onBack,
        listState = listState,
        body = { innerPadding ->
            RunningStatusSettingsBody(
                modifier = Modifier.fillMaxSize(),
                listState = listState,
                subtitle = pageSubtitle,
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                ),
            )
        },
    )
}

@Composable
fun RunningStatusSettingsBody(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 24.dp),
    listState: LazyListState = rememberLazyListState(),
    /** 页面级说明（配置页的 subtitle）；作为列表首项滚动，不传则不显示。 */
    subtitle: String? = null,
    onSettingChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    var defaultClick by remember { mutableIntStateOf(RunningStatusPrefs.defaultClick(context)) }
    var showSystem by remember { mutableStateOf(RunningStatusPrefs.showSystem(context)) }
    var sortColumn by remember { mutableIntStateOf(RunningStatusPrefs.sortColumn(context)) }
    var sortAscending by remember { mutableStateOf(RunningStatusPrefs.sortAscending(context)) }

    LifecycleResumeEffect(Unit) {
        defaultClick = RunningStatusPrefs.defaultClick(context)
        showSystem = RunningStatusPrefs.showSystem(context)
        sortColumn = RunningStatusPrefs.sortColumn(context)
        sortAscending = RunningStatusPrefs.sortAscending(context)
        onPauseOrDispose { }
    }

    val sectionTitle = stringResource(R.string.running_status_settings_section)
    val tipText = stringResource(R.string.running_status_settings_tip)
    val defaultClickTitle = stringResource(R.string.running_status_setting_default_click_title)
    val defaultClickSubtitle = stringResource(R.string.running_status_setting_default_click_subtitle)
    val showSystemTitle = stringResource(R.string.running_status_setting_show_system_title)
    val showSystemSubtitle = stringResource(R.string.running_status_setting_show_system_subtitle)
    val sortColumnTitle = stringResource(R.string.running_status_setting_sort_column_title)
    val sortColumnSubtitle = stringResource(R.string.running_status_setting_sort_column_subtitle)
    val sortDirectionTitle = stringResource(R.string.running_status_setting_sort_direction_title)
    val sortDirectionSubtitle = stringResource(R.string.running_status_setting_sort_direction_subtitle)

    val settingItems = buildList {
        add(
            settingsCardScopeItem("running-status-default-click") {
                SettingSegmentedRow(
                    title = stringResource(R.string.running_status_setting_default_click_title),
                    subtitle = defaultClickSubtitle,
                    items = listOf(
                        RunningStatusPrefs.CLICK_FULLSCREEN,
                        RunningStatusPrefs.CLICK_FREE_WINDOW,
                        RunningStatusPrefs.CLICK_APP_DETAILS,
                        RunningStatusPrefs.CLICK_FORCE_STOP,
                    ),
                    selected = defaultClick,
                    labels = listOf(
                        stringResource(R.string.running_status_click_fullscreen),
                        stringResource(R.string.running_status_click_window),
                        stringResource(R.string.running_status_click_detail),
                        stringResource(R.string.running_status_click_stop),
                    ),
                    onSelect = { action ->
                        defaultClick = action
                        RunningStatusPrefs.setDefaultClick(context, action)
                        onSettingChanged()
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("running-status-show-system") {
                SettingSwitchRow(
                    title = stringResource(R.string.running_status_setting_show_system_title),
                    subtitle = showSystemSubtitle,
                    checked = showSystem,
                    enabled = true,
                    onCheckedChange = { checked ->
                        showSystem = checked
                        RunningStatusPrefs.setShowSystem(context, checked)
                        onSettingChanged()
                    },
                )
            },
        )
        add(
            settingsCardScopeItem("running-status-sort-column") {
                SettingSegmentedRow(
                    title = stringResource(R.string.running_status_setting_sort_column_title),
                    subtitle = sortColumnSubtitle,
                    items = listOf(
                        RunningStatusPrefs.SORT_COLUMN_NAME,
                        RunningStatusPrefs.SORT_COLUMN_CPU,
                        RunningStatusPrefs.SORT_COLUMN_RAM,
                        RunningStatusPrefs.SORT_COLUMN_MEMORY,
                    ),
                    selected = sortColumn,
                    labels = listOf(
                        stringResource(R.string.running_status_sort_name),
                        "CPU",
                        stringResource(R.string.running_status_sort_memory),
                        stringResource(R.string.running_status_sort_remember),
                    ),
                    onSelect = { col ->
                        sortColumn = col
                        RunningStatusPrefs.setSortColumn(context, col)
                        onSettingChanged()
                    },
                )
            },
        )
        if (sortColumn >= 0) {
            add(
                settingsCardScopeItem("running-status-sort-direction") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.running_status_setting_sort_direction_title),
                        subtitle = sortDirectionSubtitle,
                        items = listOf(true, false),
                        selected = sortAscending,
                        labels = listOf(
                            stringResource(R.string.running_status_sort_asc),
                            stringResource(R.string.running_status_sort_desc),
                        ),
                        onSelect = { asc ->
                            sortAscending = asc
                            RunningStatusPrefs.setSortAscending(context, asc)
                            onSettingChanged()
                        },
                    )
                },
            )
        }
    }

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = contentPadding,
    ) {
        if (subtitle != null) {
            item(key = "running-status-page-hint") {
                SettingsPageHintCard(subtitle)
            }
        }
        settingsLazyTipCard(
            key = "running-status-settings-tip",
            text = tipText,
        )
        settingsLazySmallTitle(
            key = "running-status-settings-section",
            title = sectionTitle,
        )
        groupedCardItems(
            keyPrefix = "running-status-settings",
            items = settingItems,
        )
    }
}
