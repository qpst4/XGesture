package com.slideindex.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import com.slideindex.app.R
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.settings.SearchPanelPinnedAppsCodec
import com.slideindex.app.settings.toMinimalAppSettings
import com.slideindex.app.ui.GestureActionPickerScreen
import com.slideindex.app.ui.GestureExecuteShellCommandScreen
import com.slideindex.app.ui.GestureSimulateKeyEventScreen
import com.slideindex.app.ui.SearchPanelAppSearchSettingsScreen
import com.slideindex.app.ui.SearchPanelClipboardSearchSettingsScreen
import com.slideindex.app.ui.SearchPanelContactSearchSettingsScreen
import com.slideindex.app.ui.SearchPanelFileSearchSettingsScreen
import com.slideindex.app.ui.SearchPanelPresentationLayoutSettingsScreen
import com.slideindex.app.ui.SearchPanelPinnedAppsScreen
import com.slideindex.app.ui.SearchPanelSettingsScreen
import com.slideindex.app.ui.SearchPanelShortcutSearchSettingsScreen
import com.slideindex.app.ui.SearchPanelSystemSettingsSearchSettingsScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickActivityScreen
import com.slideindex.app.ui.picker.ActivityShortcutPickAppScreen
import com.slideindex.app.ui.picker.MyShortcutsFolderScreen
import com.slideindex.app.ui.picker.PresetShortcutsFolderScreen
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel
import com.slideindex.app.ui.viewmodel.SearchEngineSettingsViewModel
import android.widget.Toast

fun NavEntryBuilder.searchPanelNavEntries(ctx: MainNavContext) {
    hiltEntry<AppNavKey.SearchPanel> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        val searchHistoryEntryCount by viewModel.searchHistoryEntryCount.collectAsStateWithLifecycle()
        val clipboardEntryCount by viewModel.clipboardHistoryEntryCount.collectAsStateWithLifecycle()
        val importPreviewState by viewModel.importPreviewState.collectAsStateWithLifecycle()
        SearchPanelSettingsScreen(
            settings = settings,
            searchHistoryEntryCount = searchHistoryEntryCount,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSetSearchPanelContactSearchEnabled = viewModel::setSearchPanelContactSearchEnabled,
            onSetSearchPanelFileSearchEnabled = viewModel::setSearchPanelFileSearchEnabled,
            onSetSearchPanelAppSearchEnabled = viewModel::setSearchPanelAppSearchEnabled,
            onSetSearchPanelSettingsSearchEnabled = viewModel::setSearchPanelSettingsSearchEnabled,
            onSetSearchPanelShortcutSearchEnabled = viewModel::setSearchPanelShortcutSearchEnabled,
            onSetSearchPanelLibrarySearchEnabled = viewModel::setSearchPanelLibrarySearchEnabled,
            onOpenLibrarySettings = { ctx.navigate(AppNavKey.SearchPanelLibrarySettings) },
            onSetSearchPanelClipboardSearchEnabled = viewModel::setSearchPanelClipboardSearchEnabled,
            onSetSearchPanelSectionAliases = viewModel::setSearchPanelSectionAliases,
            onOpenAppSearchSettings = { ctx.navigate(AppNavKey.SearchPanelAppSearch) },
            onOpenShortcutSearchSettings = { ctx.navigate(AppNavKey.SearchPanelShortcutSearch) },
            onOpenClipboardSearchSettings = { ctx.navigate(AppNavKey.SearchPanelClipboardSearch) },
            onOpenContactSearchSettings = { ctx.navigate(AppNavKey.SearchPanelContactSearch) },
            onOpenFileSearchSettings = { ctx.navigate(AppNavKey.SearchPanelFileSearch) },
            onOpenSystemSettingsSearchSettings = { ctx.navigate(AppNavKey.SearchPanelSystemSettingsSearch) },
            onSetSearchPanelCalculatorEnabled = viewModel::setSearchPanelCalculatorEnabled,
            onSetSearchPanelWebSuggestionsEnabled = viewModel::setSearchPanelWebSuggestionsEnabled,
            onSetSearchPanelWebSuggestionsCount = viewModel::setSearchPanelWebSuggestionsCount,
            onSetSearchPanelHistoryMaxEntries = viewModel::setSearchPanelHistoryMaxEntries,
            onSetSearchMatchFeature = viewModel::setSearchMatchFeature,
            onClearSearchHistory = viewModel::clearSearchHistory,
            onOpenPresentationLayoutSettings = { ctx.navigate(AppNavKey.SearchPanelPresentationLayout) },
            onOpenTextSearchEngines = { ctx.navigate(AppNavKey.FloatBallSearchEngine) },
            onOpenImageSearchEngines = { ctx.navigate(AppNavKey.FloatBallImageSearchEngine) },
            importPreviewState = importPreviewState,
            onImportBackup = viewModel::previewImport,
            onDismissImportPreview = viewModel::dismissImportPreview,
            onConfirmImport = viewModel::confirmImport,
            onImportParsed = viewModel::importParsedJson,
            onSetDefaultEngineId = viewModel::setDefaultEngineId,
        )
    }

    hiltEntry<AppNavKey.SearchPanelPresentationLayout> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        SearchPanelPresentationLayoutSettingsScreen(
            settings = overlaySettings.toMinimalAppSettings(),
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
            onSetSearchPanelBarPosition = viewModel::setSearchPanelBarPosition,
            onSetSearchPanelFollowTriggerSide = viewModel::setSearchPanelFollowTriggerSide,
            onSetSearchPanelListOrder = viewModel::setSearchPanelListOrder,
            onSetSearchPanelAppDisplayStyle = viewModel::setSearchPanelAppDisplayStyle,
            onSetSearchPanelLibraryDisplayStyle = viewModel::setSearchPanelLibraryDisplayStyle,
            onSetSearchPanelIconShape = viewModel::setSearchPanelIconShape,
            onSetSearchEngineGridColumns = viewModel::setGridColumns,
            onSetSearchEngineGridRows = viewModel::setGridRows,
            onSetSearchEngineShowLabels = viewModel::setShowLabels,
            onSetSearchEngineIconShape = viewModel::setIconShape,
            onSetSearchPanelBackgroundStyle = viewModel::setSearchPanelBackgroundStyle,
            onSetSearchPanelBlurRadiusDp = viewModel::setSearchPanelBlurRadiusDp,
            onSetSearchPanelDimPercent = viewModel::setSearchPanelDimPercent,
            onSetSearchPanelInputBehavior = viewModel::setSearchPanelInputBehavior,
            onSetSearchPanelEnterAction = viewModel::setSearchPanelEnterAction,
            onSetSearchPanelSelectAllToolbar = viewModel::setSearchPanelSelectAllToolbar,
            onSetSearchPanelPinnedAppsEnabled = viewModel::setSearchPanelPinnedAppsEnabled,
            onOpenSearchPanelPinnedApps = { ctx.navigate(AppNavKey.SearchPanelPinnedApps) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedApps> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        SearchPanelPinnedAppsScreen(
            selectedTargets = overlaySettings.searchPanelPinnedApps,
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanelPresentationLayout) },
            onSetSelection = viewModel::setSearchPanelPinnedApps,
            onAddAction = { ctx.navigate(AppNavKey.SearchPanelPinnedActionPick) },
            columns = overlaySettings.searchEngineGridColumns,
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionPick> {
        val context = LocalContext.current
        val resources = LocalResources.current
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        fun appendAction(action: GestureAction) {
            if (action is GestureAction.None) {
                ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
                return
            }
            val current = overlaySettings.searchPanelPinnedApps
            val encoded = SearchPanelPinnedAppsCodec.encodeAction(action)
            if (encoded !in current && current.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                viewModel.setSearchPanelPinnedApps(
                    SearchPanelPinnedAppsCodec.normalize(current + encoded),
                )
            }
            ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
        }
        GestureActionPickerScreen(
            trigger = GestureTriggerType.SHORT_SINGLE_TAP,
            current = GestureAction.None,
            catalogPolicy = ActionPickerCatalogPolicy.Slot(SlotPickerKind.QuickLauncher),
            onDismiss = { ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps) },
            onSelect = ::appendAction,
            onOpenMyShortcuts = { ctx.navigate(AppNavKey.SearchPanelPinnedActionMyShortcuts) },
            onOpenPresetShortcuts = { ctx.navigate(AppNavKey.SearchPanelPinnedActionPresetShortcuts) },
            onOpenPickApp = { ctx.navigate(AppNavKey.SearchPanelPinnedActionPickApp) },
            onOpenExecuteShellCommand = { cmd ->
                ctx.navigate(AppNavKey.SearchPanelPinnedActionShellCommand(initialCommand = cmd))
            },
            onOpenSimulateKeyEvent = { keyEvent ->
                ctx.navigate(
                    AppNavKey.SearchPanelPinnedActionSimulateKeyEvent(
                        initialKeyCode = keyEvent.keyCode,
                        initialKeyName = keyEvent.keyName,
                        initialIsLongPress = keyEvent.isLongPress,
                    ),
                )
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionMyShortcuts> {
        val context = LocalContext.current
        val resources = LocalResources.current
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val extensionViewModel: ExtensionSettingsViewModel = hiltViewModel()
        val appSettings by extensionViewModel.settings.collectAsStateWithLifecycle()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        MyShortcutsFolderScreen(
            activityShortcuts = appSettings.activityShortcuts,
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanelPinnedActionPick) },
            onBrowseNewShortcut = { ctx.navigate(AppNavKey.SearchPanelPinnedActionPickApp) },
            currentAction = GestureAction.None,
            onSelectRadio = { action ->
                val current = overlaySettings.searchPanelPinnedApps
                val encoded = SearchPanelPinnedAppsCodec.encodeAction(action)
                if (encoded !in current && current.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    viewModel.setSearchPanelPinnedApps(SearchPanelPinnedAppsCodec.normalize(current + encoded))
                }
                ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionPresetShortcuts> {
        val context = LocalContext.current
        val resources = LocalResources.current
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        PresetShortcutsFolderScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanelPinnedActionPick) },
            currentAction = GestureAction.None,
            onSelectRadio = { action ->
                val current = overlaySettings.searchPanelPinnedApps
                val encoded = SearchPanelPinnedAppsCodec.encodeAction(action)
                if (encoded !in current && current.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    viewModel.setSearchPanelPinnedApps(SearchPanelPinnedAppsCodec.normalize(current + encoded))
                }
                ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionPickApp> {
        ActivityShortcutPickAppScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanelPinnedActionPick) },
            onSelectApp = { app ->
                ctx.navigate(AppNavKey.SearchPanelPinnedActionPickActivity(appPackageName = app.packageName))
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionPickActivity> { key ->
        val context = LocalContext.current
        val resources = LocalResources.current
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        ActivityShortcutPickActivityScreen(
            packageName = key.appPackageName,
            onBack = { ctx.backStack.removeLastOrNull() },
            onSelectActivity = { activity ->
                val action = GestureAction.LaunchShortcut.component(
                    componentFlat = "${activity.packageName}/${activity.className}",
                    label = activity.label,
                )
                val current = overlaySettings.searchPanelPinnedApps
                val encoded = SearchPanelPinnedAppsCodec.encodeAction(action)
                if (encoded !in current && current.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    viewModel.setSearchPanelPinnedApps(SearchPanelPinnedAppsCodec.normalize(current + encoded))
                }
                ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionShellCommand> { key ->
        val context = LocalContext.current
        val resources = LocalResources.current
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val extensionViewModel: ExtensionSettingsViewModel = hiltViewModel()
        val appSettings by extensionViewModel.settings.collectAsStateWithLifecycle()
        GestureExecuteShellCommandScreen(
            initialCommand = key.initialCommand,
            shellCommands = appSettings.shellCommands,
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanelPinnedActionPick) },
            onConfirm = { command ->
                val action = GestureAction.ExecuteShellCommand(command)
                val current = overlaySettings.searchPanelPinnedApps
                val encoded = SearchPanelPinnedAppsCodec.encodeAction(action)
                if (encoded !in current && current.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    viewModel.setSearchPanelPinnedApps(SearchPanelPinnedAppsCodec.normalize(current + encoded))
                }
                ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelPinnedActionSimulateKeyEvent> { key ->
        val context = LocalContext.current
        val resources = LocalResources.current
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        GestureSimulateKeyEventScreen(
            initialAction = GestureAction.SimulateKeyEvent(
                keyCode = key.initialKeyCode,
                keyName = key.initialKeyName,
                isLongPress = key.initialIsLongPress,
            ),
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanelPinnedActionPick) },
            onConfirm = { action ->
                val current = overlaySettings.searchPanelPinnedApps
                val encoded = SearchPanelPinnedAppsCodec.encodeAction(action)
                if (encoded !in current && current.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    viewModel.setSearchPanelPinnedApps(SearchPanelPinnedAppsCodec.normalize(current + encoded))
                }
                ctx.navigateBackTo(AppNavKey.SearchPanelPinnedApps)
            },
        )
    }

    hiltEntry<AppNavKey.SearchPanelAppSearch> {
        SearchPanelAppSearchSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelLibrarySettings> {
        com.slideindex.app.ui.SearchPanelLibrarySettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelShortcutSearch> {
        SearchPanelShortcutSearchSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelClipboardSearch> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val clipboardEntryCount by viewModel.clipboardHistoryEntryCount.collectAsStateWithLifecycle()
        SearchPanelClipboardSearchSettingsScreen(
            clipboardEntryCount = clipboardEntryCount,
            onClearClipboardHistory = viewModel::clearClipboardHistory,
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelContactSearch> {
        SearchPanelContactSearchSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelSystemSettingsSearch> {
        SearchPanelSystemSettingsSearchSettingsScreen(
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
        )
    }

    hiltEntry<AppNavKey.SearchPanelFileSearch> {
        val viewModel: SearchEngineSettingsViewModel = hiltViewModel()
        val overlaySettings by viewModel.overlaySettings.collectAsStateWithLifecycle()
        val settings = overlaySettings.toMinimalAppSettings()
        SearchPanelFileSearchSettingsScreen(
            settings = settings,
            onBack = { ctx.navigateBackTo(AppNavKey.SearchPanel) },
            onSetFileTypesEnabled = viewModel::setSearchPanelFileTypesEnabled,
            onSetShowFolders = viewModel::setSearchPanelFileShowFolders,
            onSetShowSystemFiles = viewModel::setSearchPanelFileShowSystemFiles,
            onSetFilePreviewsEnabled = viewModel::setSearchPanelFilePreviewsEnabled,
            onSetFolderWhitelist = viewModel::setSearchPanelFileFolderWhitelist,
            onSetFolderBlacklist = viewModel::setSearchPanelFileFolderBlacklist,
        )
    }
}
