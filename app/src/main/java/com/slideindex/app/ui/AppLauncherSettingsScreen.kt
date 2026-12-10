package com.slideindex.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.LazySettingsItem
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

    SettingsScreenScaffold(
        title = title,
        subtitle = "内置九键/双拼搜索与快捷操作",
        onBack = onBack,
        scrollContent = false,
    ) {
        LazySettingsItem(key = "app-launcher-settings-body", fillParentMaxSize = true) {
            AppLauncherSettingsBody(
                onOpenFavoriteApps = onOpenFavoriteApps,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun AppLauncherSettingsBody(
    onOpenFavoriteApps: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 24.dp),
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

    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        settingsLazySmallTitle(
            key = "app-launcher-display-section",
            title = "展示与手势",
        )
        groupedCardItems(
            keyPrefix = "app-launcher-display",
            items = listOf(
                settingsCardScopeItem("show-labels") {
                    SettingSwitchRow(
                        title = "显示应用名称",
                        subtitle = "在图标下方显示文本标签",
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
                        title = "横滑切换",
                        subtitle = "左右滑动切换 应用/快捷/其他 分类",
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
                        title = "展示区布局",
                        subtitle = "选择应用展示区的主排版样式",
                        items = listOf(
                            AppLauncherPrefs.DISPLAY_LAYOUT_GRID,
                            AppLauncherPrefs.DISPLAY_LAYOUT_LIST,
                        ),
                        selected = config.displayLayout,
                        labels = listOf("网格", "列表"),
                        onSelect = {
                            AppLauncherPrefs.setDisplayLayout(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("mirror-layout") {
                    SettingSegmentedRow(
                        title = "镜像布局",
                        subtitle = "选择应用展示区的对齐方向",
                        items = listOf(false, true),
                        selected = config.mirrorLayout,
                        labels = listOf("左侧", "右侧"),
                        onSelect = {
                            AppLauncherPrefs.setMirrorLayout(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("default-tab") {
                    SettingSegmentedRow(
                        title = "默认展示页面",
                        subtitle = "每次新打开启动器时优先展示的默认分类标签",
                        items = listOf(
                            AppLauncherPrefs.TAB_APPS,
                            AppLauncherPrefs.TAB_SHORTCUTS,
                            AppLauncherPrefs.TAB_OTHER_SHORTCUTS,
                        ),
                        selected = config.defaultTab,
                        labels = listOf("应用", "快捷", "其他"),
                        onSelect = {
                            AppLauncherPrefs.setDefaultTab(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("click-freeform") {
                    SettingSwitchRow(
                        title = "点击小窗打开",
                        subtitle = "点击小窗，长按全屏",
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
            title = "键盘与搜索",
        )
        groupedCardItems(
            keyPrefix = "app-launcher-keyboard",
            items = listOf(
                settingsCardScopeItem("keyboard-mode") {
                    SettingSegmentedRow(
                        title = "搜索键盘模式",
                        subtitle = "选择搜索应用时的键盘布局",
                        items = listOf(
                            AppLauncherPrefs.KEYBOARD_MODE_T9,
                            AppLauncherPrefs.KEYBOARD_MODE_DOUBLE_PINYIN,
                        ),
                        selected = config.keyboardMode,
                        labels = listOf("九键", "双拼"),
                        onSelect = {
                            AppLauncherPrefs.setKeyboardMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keyboard-state") {
                    SettingSegmentedRow(
                        title = "键盘初始状态",
                        subtitle = "启动组件时键盘的默认展示方式",
                        items = listOf(
                            AppLauncherPrefs.KEYBOARD_STATE_EXPANDED,
                            AppLauncherPrefs.KEYBOARD_STATE_COLLAPSED,
                            AppLauncherPrefs.KEYBOARD_STATE_MEMORY,
                        ),
                        selected = config.keyboardStateMode,
                        labels = listOf("展开", "折叠", "记忆"),
                        onSelect = {
                            AppLauncherPrefs.setKeyboardStateMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("keyboard-auto-hide") {
                    SettingSwitchRow(
                        title = "启动后折叠键盘",
                        subtitle = "点击图标启动后自动收起键盘",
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
                        title = "键盘防误触锁定",
                        subtitle = "拦截底部滑动，防断触",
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
                        title = "键盘与导航震动",
                        subtitle = "搜索栏与分类切换的震动",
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
                        title = "记忆搜索结果",
                        subtitle = "重开面板保留搜索状态",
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
            title = "最近应用与长按操作",
        )
        groupedCardItems(
            keyPrefix = "app-launcher-interaction",
            items = listOf(
                settingsCardScopeItem("recent-drawer-mode") {
                    SettingSegmentedRow(
                        title = "最近应用展示",
                        subtitle = "在应用列表顶部下拉展开最近 8 个应用",
                        items = listOf(
                            AppLauncherPrefs.RECENT_DRAWER_OFF,
                            AppLauncherPrefs.RECENT_DRAWER_PULL_DOWN,
                            AppLauncherPrefs.RECENT_DRAWER_DEFAULT_EXPANDED,
                        ),
                        selected = config.recentDrawerMode,
                        labels = listOf("关闭", "下拉展开", "默认展开"),
                        onSelect = {
                            AppLauncherPrefs.setRecentDrawerMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("recent-sort-mode") {
                    SettingSegmentedRow(
                        title = "最近应用排序方式",
                        subtitle = "按打开时间或使用频率排序",
                        items = listOf(
                            AppLauncherPrefs.RECENT_SORT_BY_TIME,
                            AppLauncherPrefs.RECENT_SORT_BY_COUNT,
                        ),
                        selected = config.recentSortMode,
                        labels = listOf("按打开时间", "按打开次数"),
                        onSelect = {
                            AppLauncherPrefs.setRecentSortMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("launch-haptic") {
                    SettingSwitchRow(
                        title = "启动操作震动",
                        subtitle = "启动应用与快捷方式的震动",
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
                        title = "长按应用操作",
                        subtitle = "长按触发快捷胶囊或底部 2×2 菜单",
                        items = listOf(
                            AppLauncherPrefs.LONG_PRESS_MODE_CAPSULE,
                            AppLauncherPrefs.LONG_PRESS_MODE_BOTTOM_DRAG,
                        ),
                        selected = config.longPressMode,
                        labels = listOf("快捷胶囊", "底部拖拽"),
                        onSelect = {
                            AppLauncherPrefs.setLongPressMode(context, it)
                            reload()
                        },
                    )
                },
                settingsCardScopeItem("static-bottom-menu") {
                    SettingSwitchRow(
                        title = "长按松手自动保留菜单",
                        subtitle = "底部拖拽模式下长按松手不消失，改为点击执行",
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
                        title = "冻结确认弹窗",
                        subtitle = "选择长按冻结应用时弹出二次确认的频率",
                        items = listOf(
                            AppLauncherPrefs.FREEZE_CONFIRM_ALWAYS,
                            AppLauncherPrefs.FREEZE_CONFIRM_NEVER,
                            AppLauncherPrefs.FREEZE_CONFIRM_SYSTEM_ONLY,
                        ),
                        selected = config.freezeDialogMode,
                        labels = listOf("一直", "从不", "仅系统"),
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
            title = "常用应用",
        )
        groupedCardItems(
            keyPrefix = "app-launcher-favorites",
            items = listOf(
                settingsCardScopeItem("favorites-enabled") {
                    SettingSwitchRow(
                        title = "常用应用展示区",
                        subtitle = "在应用列表顶部置顶展示手动添加的常用应用",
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
                        title = "已添加应用",
                        subtitle = if (config.favoriteApps.isEmpty()) {
                            "暂无常用应用，点击添加"
                        } else {
                            "已选择 ${config.favoriteApps.size} 个常用应用"
                        },
                        onClick = onOpenFavoriteApps,
                    )
                },
            ),
        )
    }
}
