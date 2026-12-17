package com.slideindex.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.widget.component.NotificationCenterPrefs

/**
 * 「通知聚合」设置页（Miuix 卡片风格，与仓库其它设置页一致）。
 *
 * 页面区域 → 组件映射（AGENTS 5.3）：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 窗口模式说明 | `settingsLazyTipCard` | 纯说明卡片，不承载交互 |
 * | 排序方式 | `groupedCardItems` + `SettingSegmentedRow` | 行内控制型行：平铺事件 / 按应用分类两选一 |
 * | 单击打开方式 | `groupedCardItems` + `SettingSegmentedRow` | 行内控制型行：全屏 / 窗口两选一 |
 *
 * 两项都直接落盘 [NotificationCenterPrefs]（`notification_center_prefs`，已登记进设置备份表）；
 * 卡片本身每次点击都现读 prefs，因此设置页改完返回无需重建卡片。
 */
@Composable
fun NotificationCenterSettingsScreen(onBack: () -> Unit) {
    val pageTitle = stringResource(R.string.notification_center_settings_title)
    val pageSubtitle = stringResource(R.string.notification_center_settings_subtitle)
    // body 自己就是唯一滚动区：顶栏折叠需要跟同一条列表状态（见 MiuixSettingsScreenScaffold.body）。
    val listState = rememberLazyListState()
    SettingsScreenScaffold(
        title = pageTitle,
        onBack = onBack,
        listState = listState,
        body = { innerPadding ->
            NotificationCenterSettingsBody(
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
fun NotificationCenterSettingsBody(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 24.dp),
    listState: LazyListState = rememberLazyListState(),
    /** 页面级说明（配置页的 subtitle）；作为列表首项滚动，不传则不显示。 */
    subtitle: String? = null,
    onSettingChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    var layoutMode by remember { mutableIntStateOf(NotificationCenterPrefs.layoutMode(context)) }
    var clickOpenMode by remember { mutableIntStateOf(NotificationCenterPrefs.clickOpenMode(context)) }

    // prefs 不是 Compose 状态：回到本页时按磁盘重读一遍（AGENTS 5.5）。
    LifecycleResumeEffect(Unit) {
        layoutMode = NotificationCenterPrefs.layoutMode(context)
        clickOpenMode = NotificationCenterPrefs.clickOpenMode(context)
        onPauseOrDispose { }
    }

    val sectionTitle = stringResource(R.string.notification_center_settings_section)
    val windowHint = stringResource(R.string.notification_center_settings_window_hint)
    val sortTitle = stringResource(R.string.notification_center_menu_sort_mode)
    val sortSubtitle = stringResource(R.string.notification_center_setting_sort_subtitle)
    val flatLabel = stringResource(R.string.notification_center_layout_flat)
    val byAppLabel = stringResource(R.string.notification_center_layout_by_app)
    val clickOpenTitle = stringResource(R.string.notification_center_setting_click_open_title)
    val clickOpenSubtitle = stringResource(R.string.notification_center_setting_click_open_subtitle)
    val fullscreenLabel = stringResource(R.string.notification_center_click_open_fullscreen)
    val windowLabel = stringResource(R.string.notification_center_click_open_window)

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = contentPadding,
    ) {
        if (subtitle != null) {
            item(key = "notification-center-page-hint") {
                SettingsPageHintCard(subtitle)
            }
        }
        settingsLazyTipCard(
            key = "notification-center-settings-tip",
            text = windowHint,
        )
        settingsLazySmallTitle(
            key = "notification-center-settings-section",
            title = sectionTitle,
        )
        groupedCardItems(
            keyPrefix = "notification-center-settings",
            items = listOf(
                settingsCardScopeItem("notification-center-sort-mode") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.notification_center_menu_sort_mode),
                        subtitle = sortSubtitle,
                        items = listOf(
                            NotificationCenterPrefs.LAYOUT_MODE_FLAT,
                            NotificationCenterPrefs.LAYOUT_MODE_BY_APP,
                        ),
                        selected = layoutMode,
                        labels = listOf(flatLabel, byAppLabel),
                        onSelect = { mode ->
                            layoutMode = mode
                            NotificationCenterPrefs.setLayoutMode(context, mode)
                            onSettingChanged()
                        },
                    )
                },
                settingsCardScopeItem("notification-center-click-open") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.notification_center_setting_click_open_title),
                        subtitle = clickOpenSubtitle,
                        items = listOf(
                            NotificationCenterPrefs.CLICK_OPEN_FULLSCREEN,
                            NotificationCenterPrefs.CLICK_OPEN_WINDOW,
                        ),
                        selected = clickOpenMode,
                        labels = listOf(fullscreenLabel, windowLabel),
                        onSelect = { mode ->
                            clickOpenMode = mode
                            NotificationCenterPrefs.setClickOpenMode(context, mode)
                            onSettingChanged()
                        },
                    )
                },
            ),
        )
    }
}
