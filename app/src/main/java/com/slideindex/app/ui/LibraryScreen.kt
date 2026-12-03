package com.slideindex.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.AppSettings
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 库 tab 的容器：顶栏分段切换「动作 / 快捷方式 / 应用内直达」。
 *
 * 三格各自是一个完整页面（各自带同一套顶栏），分段条通过各页的 `bottomContent`
 * 注入，所以切换时标题、返回键、搜索的行为完全一致；当前格用 `rememberSaveable`
 * 保存，从子页面返回时还停在原来那一格。
 */
@Composable
fun LibraryScreen(
    gestureActive: Boolean,
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    // 动作
    onOpenLayoutSettings: () -> Unit,
    onOpenQuickLauncher: () -> Unit,
    onOpenHoneycombLauncher: () -> Unit,
    onOpenRingLauncher: () -> Unit,
    onOpenHolographicLauncher: () -> Unit,
    onOpenWidgetPanel: () -> Unit,
    onOpenQuickWheel: () -> Unit,
    onOpenShellCommands: () -> Unit,
    onOpenActionDetail: (GestureAction) -> Unit,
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
    val title = stringResource(R.string.main_nav_library)
    val tabs = listOf(
        stringResource(R.string.extension_section_actions),
        stringResource(R.string.library_tab_shortcuts),
        stringResource(R.string.activity_shortcut_title),
    )
    // 与「选择操作类型」页同一套轮廓 tab：透明底 + 实色选中块，让顶栏的玻璃模糊透出来；
    // 三格等分铺满（min 56dp），不用封装里的 62–84dp 内容宽上限。
    val segmentedRow: @Composable () -> Unit = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            TabRowWithContour(
                tabs = tabs,
                selectedTabIndex = selectedTab.coerceIn(tabs.indices),
                onTabSelected = { selectedTab = it },
                minWidth = 56.dp,
                maxWidth = maxWidth.coerceAtLeast(56.dp),
                colors = TabRowDefaults.tabRowColors(
                    backgroundColor = Color.Transparent,
                    selectedBackgroundColor = MiuixTheme.colorScheme.surfaceContainer,
                    contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    selectedContentColor = MiuixTheme.colorScheme.onSurface,
                ),
            )
        }
    }

    when (selectedTab) {
        0 -> ActionCenterScreen(
            gestureActive = gestureActive,
            bottomContentPadding = bottomContentPadding,
            bottomNavReselectCount = bottomNavReselectCount,
            onOpenLayoutSettings = onOpenLayoutSettings,
            onOpenQuickLauncher = onOpenQuickLauncher,
            onOpenHoneycombLauncher = onOpenHoneycombLauncher,
            onOpenRingLauncher = onOpenRingLauncher,
            onOpenHolographicLauncher = onOpenHolographicLauncher,
            onOpenWidgetPanel = onOpenWidgetPanel,
            onOpenQuickWheel = onOpenQuickWheel,
            onOpenShellCommands = onOpenShellCommands,
            onOpenActionDetail = onOpenActionDetail,
            bottomContent = segmentedRow,
        )
        1 -> ShortcutPortPage(
            savedShortcuts = savedShortcuts,
            onSaveShortcuts = onSaveShortcuts,
            onBack = null,
            title = title,
            extraBottomContent = segmentedRow,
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
            bottomContent = segmentedRow,
        )
    }
}
