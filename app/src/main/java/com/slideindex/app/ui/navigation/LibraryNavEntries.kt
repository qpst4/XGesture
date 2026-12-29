package com.slideindex.app.ui.navigation

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcutFileSupport
import com.slideindex.app.activity.ActivityShortcutImageSupport
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.toMinimalAppSettings
import com.slideindex.app.ui.ActionCenterScreen
import com.slideindex.app.ui.ActivityShortcutScreen
import com.slideindex.app.ui.BuiltinComponentGalleryTabScreen
import com.slideindex.app.ui.LibraryScreen
import com.slideindex.app.ui.ShortcutPortScreen
import com.slideindex.app.ui.viewmodel.ActivityShortcutPickerViewModel
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel

/**
 * 库 tab 的五个页面：根 hub + 四个栏目。
 *
 * 四个栏目以前是库根页里的分段（`when (selectedTab)`），没有自己的路由：返回栈里没有它们，
 * 搜索也只能落到库根、停在上次停留的那一段。现在每个栏目都是正常页面，各自带返回箭头，
 * 返回 hub；「应用内直达」的子流程（新增 / 编辑 / 预设）返回这一页而不是库根。
 */
fun NavEntryBuilder.libraryNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.LibraryHub> {
        LibraryScreen(
            bottomContentPadding = ctx.rootBottomContentPadding,
            bottomNavReselectCount = ctx.bottomNavReselectCount,
            onOpenActions = { ctx.navigate(AppNavKey.ActionCenter) },
            onOpenBuiltinComponents = { ctx.navigate(AppNavKey.LibraryBuiltinComponents) },
            onOpenCompositePresets = { ctx.navigate(AppNavKey.ExtensionCompositePresets) },
            onOpenMacro = { ctx.navigate(AppNavKey.MacroList) },
            onOpenShortcuts = { ctx.navigate(AppNavKey.LibraryShortcuts) },
            onOpenDirectLinks = { ctx.navigate(AppNavKey.LibraryDirectLinks) },
            onOpenQuickLauncher = { ctx.navigate(AppNavKey.QuickLauncher) },
            onOpenQuickWheel = { ctx.navigate(AppNavKey.QuickWheelList) },
            onOpenHoneycombLauncher = { ctx.navigate(AppNavKey.HoneycombLauncher) },
            onOpenRingLauncher = { ctx.navigate(AppNavKey.RingLauncherSettings) },
            onOpenHolographicLauncher = { ctx.navigate(AppNavKey.HolographicLauncherSettings) },
            onOpenDualRingLauncher = { ctx.navigate(AppNavKey.DualRingLauncherSettings) },
            onOpenWidgetPanel = { ctx.navigate(AppNavKey.WidgetPanel) },
            onOpenShellCommands = { ctx.navigate(AppNavKey.ShellCommands) },
        )
    }

    hiltEntry<AppNavKey.ActionCenter> {
        ActionCenterScreen(
            bottomContentPadding = ctx.rootBottomContentPadding,
            bottomNavReselectCount = ctx.bottomNavReselectCount,
            onBack = { ctx.navigateBackTo(AppNavKey.LibraryHub) },
            onOpenActionDetail = { action ->
                ctx.navigate(
                    AppNavKey.ActionDetail(
                        actionType = action.type.name,
                        componentType = (action as? GestureAction.FloatComponent)?.componentType,
                    ),
                )
            },
        )
    }

    hiltEntry<AppNavKey.LibraryBuiltinComponents> {
        val viewModel: com.slideindex.app.ui.viewmodel.HomeDetailSettingsViewModel = hiltViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val customWidgets = remember(settings.customWidgetsJson) {
            com.slideindex.app.settings.CustomWidgetCodec.decode(settings.customWidgetsJson)
        }
        BuiltinComponentGalleryTabScreen(
            title = stringResource(R.string.builtin_component_gallery_title),
            bottomContentPadding = ctx.rootBottomContentPadding,
            customWidgets = customWidgets,
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.LibraryHub) },
            onSelectComponent = { componentType ->
                ctx.navigate(AppNavKey.BuiltinComponentDetail(componentType))
            },
            onSelectCustomWidget = { config ->
                ctx.navigate(AppNavKey.CustomWidgetEditor(config.id))
            },
            onCreateCustomWidget = { name, columns, rows ->
                val newConfig = com.slideindex.app.settings.CustomWidgetConfig(
                    id = java.util.UUID.randomUUID().toString(),
                    name = name,
                    columns = columns,
                    rows = rows,
                )
                viewModel.updateCustomWidgets { current -> current + newConfig }
                ctx.navigate(AppNavKey.CustomWidgetEditor(newConfig.id))
            },
        )
    }

    hiltEntry<AppNavKey.LibraryShortcuts> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        ShortcutPortScreen(
            savedShortcuts = settings.activityShortcuts,
            onSaveShortcuts = viewModel::setActivityShortcuts,
            onBack = { ctx.navigateBackTo(AppNavKey.LibraryHub) },
            title = stringResource(R.string.library_tab_shortcuts),
            bottomContentPadding = ctx.rootBottomContentPadding,
        )
    }

    hiltEntry<AppNavKey.LibraryDirectLinks> {
        val viewModel: ExtensionSettingsViewModel = hiltViewModel()
        val pickerViewModel: ActivityShortcutPickerViewModel = hiltViewModel(ctx.activity)
        val gestureSettings by viewModel.gestureSettings.collectAsStateWithLifecycle()
        val settings = gestureSettings.toMinimalAppSettings()
        // FAB 由宿主 Scaffold 渲染（miuix 要求 FAB 与底栏同层）：本页只负责「给按钮 + 打开添加弹窗」。
        var showAddSheet by rememberSaveable { mutableStateOf(false) }
        val addDescription = stringResource(R.string.activity_shortcut_add)
        LaunchedEffect(addDescription) {
            ctx.mainTabFab.value = MainTabFabSpec(
                contentDescription = addDescription,
                onClick = { showAddSheet = true },
            )
        }
        DisposableEffect(Unit) {
            onDispose { ctx.mainTabFab.value = null }
        }
        ActivityShortcutScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.LibraryHub) },
            onSaveShortcuts = viewModel::setActivityShortcuts,
            onAdd = { ctx.navigate(AppNavKey.ActivityShortcutPickApp) },
            onAddAppShortcut = { ctx.navigate(AppNavKey.ActivityShortcutPickAppShortcut) },
            onAddShellCommand = { ctx.navigate(AppNavKey.ActivityShortcutPickShell) },
            onAddImage = { ctx.navigate(AppNavKey.ActivityShortcutAddImage) },
            onAddFile = { ctx.navigate(AppNavKey.ActivityShortcutAddFile) },
            onOpenPresets = { ctx.navigate(AppNavKey.ActivityShortcutPresets) },
            onEdit = { shortcut ->
                pickerViewModel.consume()
                if (ActivityShortcutImageSupport.isImageShortcut(shortcut)) {
                    ctx.navigate(AppNavKey.ActivityShortcutEditImage(shortcut.id))
                } else if (ActivityShortcutFileSupport.isFileShortcut(shortcut)) {
                    ctx.navigate(AppNavKey.ActivityShortcutEditFile(shortcut.id))
                } else {
                    ctx.navigate(AppNavKey.ActivityShortcutEdit(shortcut.id))
                }
            },
            bottomContentPadding = ctx.rootBottomContentPadding,
            showAddSheet = showAddSheet,
            onShowAddSheetChange = { showAddSheet = it },
        )
    }
}
