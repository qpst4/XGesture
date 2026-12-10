package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.LibraryFloatingTabRow
import com.slideindex.app.ui.miuix.MiuixTabRowBottomContent
import com.slideindex.app.ui.navigation.MainTabFabSpec

/**
 * 库 tab 的容器：顶栏分段切换「动作 / 微件组件 / 快捷方式 / 应用内直达」。
 *
 * 四格各自是一个完整页面（各自带同一套顶栏），分段条通过各页的 `bottomContent`
 * 注入，所以切换时标题、返回键、搜索的行为完全一致；当前格用 `rememberSaveable`
 * 保存，从子页面返回时还停在原来那一格。
 */
@Composable
fun LibraryScreen(
    mainTabFab: MutableState<MainTabFabSpec?>,
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    // 动作
    onOpenActionDetail: (GestureAction) -> Unit,
    // 微件组件
    onOpenBuiltinComponent: (String) -> Unit,
    // 快捷方式
    savedShortcuts: List<ActivityShortcut>,
    onSaveShortcuts: (List<ActivityShortcut>) -> Unit,
    // 应用内直达
    activityShortcutSettings: AppSettings,
    onAddDirectShortcut: () -> Unit,
    onAddDirectAppShortcut: () -> Unit,
    onAddDirectShellCommand: () -> Unit,
    onAddDirectImage: () -> Unit,
    onAddDirectFile: () -> Unit,
    onOpenDirectPresets: () -> Unit,
    onEditDirectShortcut: (ActivityShortcut) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var previousTab by rememberSaveable { mutableIntStateOf(0) }
    // FAB 由宿主 Scaffold 渲染（miuix 要求 FAB 与 bottomBar 同层）；这里只负责「是否显示 +
    // 点击后打开应用内直达页的添加入口」。离开本页或切到动作/微件/快捷方式格时清空。
    var showActivityShortcutAddSheet by rememberSaveable { mutableStateOf(false) }
    val activityShortcutAddDescription = stringResource(R.string.activity_shortcut_add)
    LaunchedEffect(selectedTab, activityShortcutAddDescription) {
        if (selectedTab != 3) showActivityShortcutAddSheet = false
        mainTabFab.value = if (selectedTab == 3) {
            MainTabFabSpec(
                contentDescription = activityShortcutAddDescription,
                onClick = { showActivityShortcutAddSheet = true },
            )
        } else {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose { mainTabFab.value = null }
    }
    val title = stringResource(R.string.main_nav_library)
    val tabs = listOf(
        stringResource(R.string.extension_section_actions),
        stringResource(R.string.builtin_component_gallery_title),
        stringResource(R.string.library_tab_shortcuts),
        stringResource(R.string.activity_shortcut_title),
    )
    val segmentedRow: @Composable () -> Unit = {
        LibraryFloatingTabRow(
            tabs = tabs,
            selectedTabIndex = selectedTab,
            previousSelectedIndex = previousTab,
            onTabSelected = { next ->
                if (next != selectedTab) {
                    previousTab = selectedTab
                    selectedTab = next
                }
            },
            contentHorizontalPadding = 12.dp,
            verticalPadding = 0.dp,
        )
    }
    val paddedSegmentedRow: @Composable () -> Unit = {
        MiuixTabRowBottomContent(horizontalPadding = 0.dp) { segmentedRow() }
    }

    when (selectedTab) {
        0 -> ActionCenterScreen(
            bottomContentPadding = bottomContentPadding,
            bottomNavReselectCount = bottomNavReselectCount,
            onOpenActionDetail = onOpenActionDetail,
            bottomContent = paddedSegmentedRow,
        )
        1 -> BuiltinComponentGalleryTabScreen(
            title = title,
            bottomContentPadding = bottomContentPadding,
            bottomContent = paddedSegmentedRow,
            onSelectComponent = onOpenBuiltinComponent,
        )
        2 -> ShortcutPortPage(
            savedShortcuts = savedShortcuts,
            onSaveShortcuts = onSaveShortcuts,
            onBack = null,
            title = title,
            extraBottomContent = paddedSegmentedRow,
            bottomContentPadding = bottomContentPadding,
        )
        else -> ActivityShortcutScreen(
            settings = activityShortcutSettings,
            onBack = null,
            onSaveShortcuts = onSaveShortcuts,
            onAdd = onAddDirectShortcut,
            onAddAppShortcut = onAddDirectAppShortcut,
            onAddShellCommand = onAddDirectShellCommand,
            onAddImage = onAddDirectImage,
            onAddFile = onAddDirectFile,
            onOpenPresets = onOpenDirectPresets,
            onEdit = onEditDirectShortcut,
            title = title,
            bottomContent = paddedSegmentedRow,
            bottomContentPadding = bottomContentPadding,
            showAddSheet = showActivityShortcutAddSheet,
            onShowAddSheetChange = { showActivityShortcutAddSheet = it },
        )
    }
}
