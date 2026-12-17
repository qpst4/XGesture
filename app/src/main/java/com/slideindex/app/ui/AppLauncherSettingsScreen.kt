package com.slideindex.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.SettingsPageHintCard
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSegmentedRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.widget.component.launcher.AppLauncherPrefs

/**
 * 「应用启动器」微件配置页（Miuix 卡片风格）。
 *
 * 页面区域 → 组件映射（AGENTS 5.3）：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 展示与交互 | `groupedCardItems` + `SettingSwitchRow` / `SettingSegmentedRow` | 行内控制型设置项 |
 * | 键盘设置 | `groupedCardItems` + `SettingSegmentedRow` / `SettingSwitchRow` | T9/双拼、初始态、防误触等 |
 * | 最近应用与长按 | `groupedCardItems` + `SettingSegmentedRow` / `SettingSwitchRow` | 最近应用、胶囊/底部拖拽、冻结确认 |
 * | 常用应用管理 | `groupedCardItems` + `SettingSwitchRow` / `SettingNavigationRow` | 常用开关与多选应用弹窗 |
 */
@Composable
fun AppLauncherSettingsScreen(
    onBack: () -> Unit,
    onOpenFavoriteApps: () -> Unit,
) {
    val title = stringResource(R.string.app_launcher_title)
    val subtitle = stringResource(R.string.app_launcher_subtitle)
    // body 自己就是唯一滚动区：顶栏折叠需要跟同一条列表状态（见 MiuixSettingsScreenScaffold.body）。
    val listState = rememberLazyListState()

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        listState = listState,
        body = { innerPadding ->
            AppLauncherSettingsBody(
                onOpenFavoriteApps = onOpenFavoriteApps,
                modifier = Modifier.fillMaxSize(),
                listState = listState,
                subtitle = subtitle,
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                ),
            )
        },
    )
}

@Composable
fun AppLauncherSettingsBody(
    onOpenFavoriteApps: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 24.dp),
    listState: LazyListState = rememberLazyListState(),
    /** 页面级说明（配置页的 subtitle）；作为列表首项滚动，不传则不显示。 */
    subtitle: String? = null,
    onSettingChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(AppLauncherPrefs.readConfig(context)) }

    LifecycleResumeEffect(Unit) {
        config = AppLauncherPrefs.readConfig(context)
        onPauseOrDispose { }
    }

    fun reload() {
        config = AppLauncherPrefs.readConfig(context)
        onSettingChanged()
    }

    val sectionDisplayTitle = stringResource(R.string.app_launcher_section_display)
    val sectionKeyboardTitle = stringResource(R.string.app_launcher_section_keyboard)
    val sectionRecentTitle = stringResource(R.string.app_launcher_section_recent)
    val sectionFavoritesTitle = stringResource(R.string.app_launcher_favorite_apps_title)

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = contentPadding,
    ) {
        if (subtitle != null) {
            item(key = "app-launcher-page-hint") {
                SettingsPageHintCard(subtitle)
            }
        }
        settingsLazySmallTitle(
            key = "app-launcher-display-section",
            title = sectionDisplayTitle,
        )
        groupedCardItems(
            keyPrefix = "app-launcher-display",
            items = listOf(
                settingsCardScopeItem("show-labels") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_show_labels_title),
                        subtitle = stringResource(R.string.app_launcher_show_labels_subtitle),
                        checked = config.showLabels,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setShowLabels(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("horizontal-swipe") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_swipe_switch_title),
                        subtitle = stringResource(R.string.app_launcher_swipe_switch_subtitle),
                        checked = config.horizontalSwipe,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setHorizontalSwipe(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("display-layout") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_layout_title),
                        subtitle = stringResource(R.string.app_launcher_layout_subtitle),
                        items = listOf(
                            AppLauncherPrefs.DISPLAY_LAYOUT_GRID,
                            AppLauncherPrefs.DISPLAY_LAYOUT_LIST,
                        ),
                        selected = config.displayLayout,
                        labels = listOf(
                            stringResource(R.string.app_launcher_layout_grid),
                            stringResource(R.string.app_launcher_layout_list),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setDisplayLayout(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("mirror-layout") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_mirror_title),
                        subtitle = stringResource(R.string.app_launcher_mirror_subtitle),
                        items = listOf(false, true),
                        selected = config.mirrorLayout,
                        labels = listOf(
                            stringResource(R.string.app_launcher_mirror_left),
                            stringResource(R.string.app_launcher_mirror_right),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setMirrorLayout(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("default-tab") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_default_tab_title),
                        subtitle = stringResource(R.string.app_launcher_default_tab_subtitle),
                        items = listOf(
                            AppLauncherPrefs.TAB_APPS,
                            AppLauncherPrefs.TAB_SHORTCUTS,
                            AppLauncherPrefs.TAB_OTHER_SHORTCUTS,
                        ),
                        selected = config.defaultTab,
                        labels = listOf(
                            stringResource(R.string.app_launcher_tab_apps),
                            stringResource(R.string.app_launcher_tab_shortcuts),
                            stringResource(R.string.app_launcher_tab_other),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setDefaultTab(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("click-freeform") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_freeform_click_title),
                        subtitle = stringResource(R.string.app_launcher_freeform_click_subtitle),
                        checked = config.clickToOpenFreeform,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setClickToOpenFreeform(context, it)
                            reload()
                        },
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "app-launcher-keyboard-section",
            title = sectionKeyboardTitle,
        )
        groupedCardItems(
            keyPrefix = "app-launcher-keyboard",
            items = listOf(
                settingsCardScopeItem("keyboard-mode") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_kb_mode_title),
                        subtitle = stringResource(R.string.app_launcher_kb_mode_subtitle),
                        items = listOf(
                            AppLauncherPrefs.KEYBOARD_MODE_T9,
                            AppLauncherPrefs.KEYBOARD_MODE_DOUBLE_PINYIN,
                        ),
                        selected = config.keyboardMode,
                        labels = listOf(
                            stringResource(R.string.app_launcher_kb_mode_t9),
                            stringResource(R.string.app_launcher_kb_mode_shuangpin),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setKeyboardMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keyboard-state") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_kb_init_title),
                        subtitle = stringResource(R.string.app_launcher_kb_init_subtitle),
                        items = listOf(
                            AppLauncherPrefs.KEYBOARD_STATE_EXPANDED,
                            AppLauncherPrefs.KEYBOARD_STATE_COLLAPSED,
                            AppLauncherPrefs.KEYBOARD_STATE_MEMORY,
                        ),
                        selected = config.keyboardStateMode,
                        labels = listOf(
                            stringResource(R.string.app_launcher_kb_init_expanded),
                            stringResource(R.string.app_launcher_kb_init_collapsed),
                            stringResource(R.string.running_status_sort_remember),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setKeyboardStateMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keyboard-auto-hide") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_collapse_on_launch_title),
                        subtitle = stringResource(R.string.app_launcher_collapse_on_launch_subtitle),
                        checked = config.keyboardAutoHide,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setKeyboardAutoHide(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keyboard-swipe-lock") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_kb_lock_title),
                        subtitle = stringResource(R.string.app_launcher_kb_lock_subtitle),
                        checked = config.keyboardSwipeLock,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setKeyboardSwipeLock(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keyboard-haptic") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_kb_haptic_title),
                        subtitle = stringResource(R.string.app_launcher_kb_haptic_subtitle),
                        checked = config.enableKeyboardHaptic,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setEnableKeyboardHaptic(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keep-search") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_remember_search_title),
                        subtitle = stringResource(R.string.app_launcher_remember_search_subtitle),
                        checked = config.keepSearchState,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setKeepSearchState(context, it)
                            reload()
                        },
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "app-launcher-interaction-section",
            title = sectionRecentTitle,
        )
        groupedCardItems(
            keyPrefix = "app-launcher-interaction",
            items = listOf(
                settingsCardScopeItem("recent-drawer-mode") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_recent_mode_title),
                        subtitle = stringResource(R.string.app_launcher_recent_mode_subtitle),
                        items = listOf(
                            AppLauncherPrefs.RECENT_DRAWER_OFF,
                            AppLauncherPrefs.RECENT_DRAWER_PULL_DOWN,
                            AppLauncherPrefs.RECENT_DRAWER_DEFAULT_EXPANDED,
                        ),
                        selected = config.recentDrawerMode,
                        labels = listOf(
                            stringResource(R.string.app_launcher_recent_off),
                            stringResource(R.string.app_launcher_recent_pull),
                            stringResource(R.string.app_launcher_recent_always),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setRecentDrawerMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("recent-sort-mode") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_recent_sort_title),
                        subtitle = stringResource(R.string.app_launcher_recent_sort_subtitle),
                        items = listOf(
                            AppLauncherPrefs.RECENT_SORT_BY_TIME,
                            AppLauncherPrefs.RECENT_SORT_BY_COUNT,
                        ),
                        selected = config.recentSortMode,
                        labels = listOf(
                            stringResource(R.string.app_launcher_recent_sort_time),
                            stringResource(R.string.app_launcher_recent_sort_count),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setRecentSortMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("launch-haptic") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_launch_haptic_title),
                        subtitle = stringResource(R.string.app_launcher_launch_haptic_subtitle),
                        checked = config.enableHaptic,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setEnableHaptic(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("long-press-mode") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_long_press_title),
                        subtitle = stringResource(R.string.app_launcher_long_press_subtitle),
                        items = listOf(
                            AppLauncherPrefs.LONG_PRESS_MODE_CAPSULE,
                            AppLauncherPrefs.LONG_PRESS_MODE_BOTTOM_DRAG,
                        ),
                        selected = config.longPressMode,
                        labels = listOf(
                            stringResource(R.string.app_launcher_long_press_capsule),
                            stringResource(R.string.app_launcher_long_press_sheet),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setLongPressMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("static-bottom-menu") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_sticky_menu_title),
                        subtitle = stringResource(R.string.app_launcher_sticky_menu_subtitle),
                        checked = config.autoHideDragMenu,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setAutoHideDragMenu(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("freeze-confirm-mode") {
                    SettingSegmentedRow(
                        title = stringResource(R.string.app_launcher_freeze_confirm_title),
                        subtitle = stringResource(R.string.app_launcher_freeze_confirm_subtitle),
                        items = listOf(
                            AppLauncherPrefs.FREEZE_CONFIRM_ALWAYS,
                            AppLauncherPrefs.FREEZE_CONFIRM_NEVER,
                            AppLauncherPrefs.FREEZE_CONFIRM_SYSTEM_ONLY,
                        ),
                        selected = config.freezeDialogMode,
                        labels = listOf(
                            stringResource(R.string.app_launcher_freeze_always),
                            stringResource(R.string.app_launcher_freeze_never),
                            stringResource(R.string.app_launcher_freeze_system),
                        ),
                        onSelect = {
                            AppLauncherPrefs.setFreezeDialogMode(context, it)
                            reload()
                        },
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "app-launcher-favorites-section",
            title = sectionFavoritesTitle,
        )
        groupedCardItems(
            keyPrefix = "app-launcher-favorites",
            items = listOf(
                settingsCardScopeItem("favorites-enabled") {
                    SettingSwitchRow(
                        title = stringResource(R.string.app_launcher_fav_section_enable),
                        subtitle = stringResource(R.string.app_launcher_fav_section_subtitle),
                        checked = config.favoriteAppsEnabled,
                        enabled = true,
                        onCheckedChange = {
                            AppLauncherPrefs.setFavoriteAppsEnabled(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("favorites-pick") {
                    SettingNavigationRow(
                        icon = { label ->
                            androidx.compose.material3.Icon(
                                imageVector = androidx.compose.material.icons.Icons.Default.Apps,
                                contentDescription = label,
                            )
                        },
                        title = stringResource(R.string.app_launcher_fav_added_title),
                        subtitle = if (config.favoriteApps.isEmpty()) {
                            stringResource(R.string.app_launcher_fav_empty)
                        } else {
                            pluralStringResource(
                                R.plurals.app_launcher_fav_count,
                                config.favoriteApps.size,
                                config.favoriteApps.size,
                            )
                        },
                        onClick = onOpenFavoriteApps,
                    )
                },
            ),
        )
    }
}
