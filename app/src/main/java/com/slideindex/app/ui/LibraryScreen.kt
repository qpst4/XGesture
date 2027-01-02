package com.slideindex.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.MiuixHubScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

/**
 * 库 tab 的根页：三组入口（动作与组件 / 快捷与直达 / 面板与启动）。
 *
 * 2026-12-13 从「顶栏分段切换」改回「hub + 正常页面」：
 * - 各栏目语义不同（目录 / 画廊 / 工具 / 用户数据），不是同一份列表的四种筛选；
 * - 分段不进返回栈：在「快捷方式」里返回会直接离开库，也不会回到「动作」；
 * - 搜索结果只能指向库根，落到的是「上次停留的那一段」，搜「应用内直达」可能落在动作网格上。
 *
 * 「快捷与直达」固定排在中间：它是库的最高频入口（绑定手势/启动器最常用）。
 *
 * 页面区域 → 组件 → 理由：
 * | 区域 | 组件 | 理由 |
 * | 顶栏「库」 | [MiuixHubScaffold] | 与首页 / 晃动 / 扩展三个根同构，无返回箭头 |
 * | 三组入口 | `settingsLazySmallTitle` + `groupedCardItems` + [SettingNavigationRow] | 跳转型行必须带副标题与标准箭头；一行一卡保持虚拟化 |
 *
 * 各栏目页面见 `libraryNavEntries`。
 */
@Composable
fun LibraryScreen(
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    onOpenActions: () -> Unit,
    onOpenBuiltinComponents: () -> Unit,
    onOpenCompositePresets: () -> Unit,
    onOpenMacro: () -> Unit,
    onOpenShortcuts: () -> Unit,
    onOpenDirectLinks: () -> Unit,
    onOpenAppIndex: () -> Unit,
    onOpenQuickLauncher: () -> Unit,
    onOpenQuickWheel: () -> Unit,
    onOpenHoneycombLauncher: () -> Unit,
    onOpenRingLauncher: () -> Unit,
    onOpenHolographicLauncher: () -> Unit,
    onOpenWidgetPanel: () -> Unit,
    onOpenShellCommands: () -> Unit,
) {
    val listState = rememberLazyListState()
    BottomNavReselectScrollEffect(
        reselectCount = bottomNavReselectCount,
        listState = listState,
    )
    // 段标题在非 composable 的 LazyListScope 里使用，必须提前取好。
    val actionsTitle = stringResource(R.string.library_section_actions)
    val shortcutsTitle = stringResource(R.string.library_section_shortcuts)
    val panelsTitle = stringResource(R.string.action_category_panel)

    MiuixHubScaffold(
        title = stringResource(R.string.main_nav_library),
        modifier = Modifier.fillMaxSize(),
        listState = listState,
        bottomContentPadding = bottomContentPadding,
        // 首项是段标题（SmallTitle 自带 8dp），顶栏下不再补 12dp，否则会叠成 20dp。
        contentTopPadding = 0.dp,
    ) {
        settingsLazySmallTitle(
            key = "library-actions-title",
            title = actionsTitle,
        )
        groupedCardItems(
            keyPrefix = "library_actions",
            items = buildList {
                add(
                    settingsCardScopeItem("library-actions") {
                        SettingNavigationRow(
                            icon = { label -> Icon(LibraryHubIcons.BuiltinActions, contentDescription = label) },
                            title = stringResource(R.string.extension_action_center_title),
                            subtitle = stringResource(R.string.extension_action_center_subtitle),
                            onClick = onOpenActions,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-builtin-components") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Widgets, contentDescription = label) },
                            title = stringResource(R.string.builtin_component_gallery_title),
                            subtitle = stringResource(R.string.gesture_action_float_component_desc),
                            onClick = onOpenBuiltinComponents,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-composite-presets") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Composite, contentDescription = label) },
                            title = stringResource(R.string.composite_library_title),
                            subtitle = stringResource(R.string.composite_library_hub_subtitle),
                            onClick = onOpenCompositePresets,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-macro") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.PlayCircle, contentDescription = label) },
                            title = stringResource(R.string.macro_entry_title),
                            subtitle = stringResource(R.string.macro_entry_desc),
                            onClick = onOpenMacro,
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(
            key = "library-shortcuts-title",
            title = shortcutsTitle,
        )
        groupedCardItems(
            keyPrefix = "library_shortcuts",
            items = buildList {
                add(
                    settingsCardScopeItem("library-shortcuts") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Shortcut, contentDescription = label) },
                            title = stringResource(R.string.library_tab_shortcuts),
                            subtitle = stringResource(R.string.extension_shortcut_test_subtitle),
                            onClick = onOpenShortcuts,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-direct-links") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.OpenInNew, contentDescription = label) },
                            title = stringResource(R.string.activity_shortcut_title),
                            subtitle = stringResource(R.string.activity_shortcut_entry_desc),
                            onClick = onOpenDirectLinks,
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(
            key = "library-panels-title",
            title = panelsTitle,
        )
        groupedCardItems(
            keyPrefix = "library_launchers",
            items = buildList {
                add(
                    settingsCardScopeItem("library-app-index") {
                        SettingNavigationRow(
                            icon = { label ->
                                Icon(
                                    HubLeadingIcons.layoutSettings(outlined = false),
                                    contentDescription = label,
                                )
                            },
                            title = stringResource(R.string.layout_settings_entry_title),
                            subtitle = stringResource(R.string.layout_settings_entry_desc),
                            onClick = onOpenAppIndex,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-quick-launcher") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.QuickLauncher, contentDescription = label) },
                            title = stringResource(R.string.quick_launcher_editor_title),
                            subtitle = stringResource(R.string.gesture_action_quick_launcher_desc),
                            onClick = onOpenQuickLauncher,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-ring-launcher") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.RingLauncher, contentDescription = label) },
                            title = stringResource(R.string.fv_ring_launcher_entry_title),
                            subtitle = stringResource(R.string.fv_ring_launcher_entry_desc),
                            onClick = onOpenRingLauncher,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-honeycomb-launcher") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Hive, contentDescription = label) },
                            title = stringResource(R.string.honeycomb_launcher_editor_title),
                            subtitle = stringResource(R.string.honeycomb_launcher_entry_desc),
                            onClick = onOpenHoneycombLauncher,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-holographic-launcher") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Globe, contentDescription = label) },
                            title = stringResource(R.string.holographic_launcher_entry_title),
                            subtitle = stringResource(R.string.holographic_launcher_entry_desc),
                            onClick = onOpenHolographicLauncher,
                        )
                    },
                )
            },
        )
        groupedCardItems(
            keyPrefix = "library_panels",
            items = buildList {
                add(
                    settingsCardScopeItem("library-widget-panel") {
                        SettingNavigationRow(
                            icon = { label -> Icon(MiuixWidgetIcon, contentDescription = label) },
                            title = stringResource(R.string.widget_panel_settings_title),
                            subtitle = stringResource(R.string.widget_panel_hub_subtitle),
                            onClick = onOpenWidgetPanel,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-quick-wheel") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.QuickWheel, contentDescription = label) },
                            title = stringResource(R.string.quick_wheel_title),
                            subtitle = stringResource(R.string.quick_wheel_library_desc),
                            onClick = onOpenQuickWheel,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("library-shell-commands") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Code, contentDescription = label) },
                            title = stringResource(R.string.shell_panel_title),
                            subtitle = stringResource(R.string.shell_panel_entry_desc),
                            onClick = onOpenShellCommands,
                        )
                    },
                )
            },
        )
    }
}
