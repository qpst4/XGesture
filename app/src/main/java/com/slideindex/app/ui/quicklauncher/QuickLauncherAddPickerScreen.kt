package com.slideindex.app.ui.quicklauncher

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.launcher.QuickLauncherPanelDefaults
import com.slideindex.app.launcher.resolveFolderItems
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.actionconfig.rememberActionConfigController
import com.slideindex.app.ui.compose.collectLaunchableAppsWithClonesAsState
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.gesturepicker.MacroPickDialog
import com.slideindex.app.ui.gesturepicker.calculateActionGridColumns
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.miuix.MiuixTabRowBottomContent
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixGlassCapsuleTabRow
import com.slideindex.app.ui.miuix.MiuixGlassGroupTabRow
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixScaffoldSearchTabBottomContent
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.consumeExpandableSearchBack
import com.slideindex.app.ui.miuix.miuixPagerListScroll
import com.slideindex.app.ui.miuix.withListContentPadding
import com.slideindex.app.ui.picker.AppPickerPageTabRow
import com.slideindex.app.ui.picker.filterShortcutCatalog
import com.slideindex.app.ui.picker.rememberLoadedShortcutCatalog
import com.slideindex.app.ui.rememberSystemRingerMode
import com.slideindex.app.ui.requestPermissionForAdjustAction
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.util.AppShortcutLoader.toQuickLauncherItem
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AddFolder
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickLauncherAddPickerScreen(
    panelId: String,
    settings: AppSettings,
    onBack: () -> Unit,
    onToggleItem: (QuickLauncherItem, Boolean) -> Unit,
    onAddItem: (QuickLauncherItem) -> Unit,
    onPickApp: () -> Unit,
    onMyShortcuts: () -> Unit,
    onPresetShortcuts: () -> Unit,
    onOpenExecuteShellCommand: (String) -> Unit,
    onOpenCreateFolder: () -> Unit,
    onOpenOpenLink: () -> Unit = {},
    onOpenSimulateKeyEvent: () -> Unit = {},
    folderIndex: Int = -1,
) {
    val context = LocalContext.current
    // 「声音模式 · 切换」的图标要跟着手机实际铃声状态走。
    val liveRingerMode = rememberSystemRingerMode()
    val appRepository = rememberAppRepository()
    val allApps by collectLaunchableAppsWithClonesAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val tabs = remember { QuickLauncherEditorAddTab.entries }
    val pagerState = rememberPagerState(
        initialPage = selectedTab,
        pageCount = { tabs.size },
    )
    val pageListStates = remember { List(tabs.size) { LazyListState() } }
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(pagerState.settledPage) {
        selectedTab = pagerState.settledPage
    }
    // 「手势宏」要先挑一条宏再落库：这里挂待处理回调，弹选择框。
    var pendingMacroPick by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
    val requestComposite = com.slideindex.app.ui.composite.rememberCompositePickRequester()
    val requestOpenLink = com.slideindex.app.ui.composite.rememberOpenLinkRequester()
    val requestWidgetPanel =
        com.slideindex.app.ui.gesturepicker.rememberWidgetPanelPickRequester(settings.widgetPanelPages)
    val requestInjectText = com.slideindex.app.inject.rememberInjectTextPickRequester()
    val requestXiaomiMiniWindow =
        com.slideindex.app.ui.gesturepicker.rememberXiaomiMiniWindowPickRequester()
    val openActionConfig = rememberActionConfigController { action ->
        onToggleItem(
            QuickLauncherItem.action(action, gestureActionLabelText(context, action)),
            false,
        )
    }

    val appsByPackage = remember(allApps) {
        allApps.groupBy { it.packageName }.mapValues { (_, apps) ->
            apps.firstOrNull { it.cloneUserId == 0 } ?: apps.first()
        }
    }

    val panel = remember(settings.quickLauncherPanels, panelId) {
        QuickLauncherPanelDefaults.effectivePanels(settings.quickLauncherPanels).find { it.id == panelId }
            ?: QuickLauncherPanelDefaults.defaultPanel()
    }
    val isInsideFolder = folderIndex >= 0
    val items = panel.items.resolveFolderItems(folderIndex)

    val configuredAppPackages = remember(items) {
        items.filter { it.type == QuickLauncherItemType.APP }.map { it.payload }.toSet()
    }
    val configuredShortcutKeys = remember(items) {
        items.filter { it.type == QuickLauncherItemType.SHORTCUT }.mapNotNull { item ->
            QuickLauncherItemCodec.shortcutItemKey(item)
        }.toSet()
    }
    val configuredActionKeys = remember(items) {
        items.filter { it.type == QuickLauncherItemType.ACTION }.mapNotNull { item ->
            QuickLauncherItemCodec.parseActionPayload(item.payload)?.let(QuickLauncherItemCodec::actionKey)
        }.toSet()
    }

    var pendingCreateHost by remember { mutableStateOf<AppShortcutLoader.CreateShortcutHost?>(null) }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val host = pendingCreateHost
        pendingCreateHost = null
        if (result.resultCode != android.app.Activity.RESULT_OK || host == null) return@rememberLauncherForActivityResult
        val created = AppShortcutLoader.parseCreateShortcutResult(host.packageName, result.data, context)
            ?: return@rememberLauncherForActivityResult
        onAddItem(created.toQuickLauncherItem())
    }

    val isAppsTabActive = tabs[selectedTab] == QuickLauncherEditorAddTab.APPS
    val isShortcutsTabActive = tabs[selectedTab] == QuickLauncherEditorAddTab.SHORTCUTS
    val filteredActions = rememberQuickLauncherFilteredActions(searchQuery)
    val filteredApps = rememberQuickLauncherFilteredApps(
        apps = allApps,
        searchQuery = searchQuery,
        enabled = isAppsTabActive || searchQuery.isNotBlank(),
    )
    val loadedCatalog = rememberLoadedShortcutCatalog(
        apps = allApps,
        enabled = isShortcutsTabActive || searchQuery.isNotBlank(),
    )
    val filteredShortcuts = remember(loadedCatalog.catalog, searchQuery) {
        filterShortcutCatalog(loadedCatalog.catalog, searchQuery)
    }
    val searchHintResId = when (tabs[selectedTab]) {
        QuickLauncherEditorAddTab.ACTIONS -> R.string.search_actions_hint
        QuickLauncherEditorAddTab.APPS, QuickLauncherEditorAddTab.SHORTCUTS -> R.string.search_hint
    }
    // 动作页的分类 tab（与手势选择器同款）；浮层入口不走这里。
    val groupTabs = remember(filteredActions) {
        com.slideindex.app.ui.ActionCenterTab.entries.filter { tab ->
            filteredActions.any { com.slideindex.app.ui.ActionCenterCatalog.tabFor(it.type) == tab }
        }
        .sortedBy { if (it == com.slideindex.app.ui.ActionCenterTab.ENTRY_ONLY) 0 else 1 }
    }
    var selectedGroupKey by rememberSaveable { mutableStateOf("") }
    val groupKeys = remember(groupTabs) { groupTabs.map { it.name } }
    val resolvedGroupKey = selectedGroupKey.takeIf { it in groupKeys } ?: groupKeys.firstOrNull()
    val resolvedGroupTab = groupTabs.firstOrNull { it.name == resolvedGroupKey }
    val hasGroupTabs = searchQuery.isBlank() && groupKeys.size > 1
    val actionsLibraryTab = if (hasGroupTabs) resolvedGroupTab else null
    val showGroupTabs = tabs[pagerState.targetPage] == QuickLauncherEditorAddTab.ACTIONS && hasGroupTabs
    val groupLabels = groupTabs.map { tab ->
        stringResource(tab.labelRes)
    }

    val addPickerBack: () -> Unit = {
        if (
            !consumeExpandableSearchBack(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = { searchExpanded = it },
                onQueryChange = { searchQuery = it },
            )
        ) {
            onBack()
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val gridColumns = remember(configuration.screenWidthDp) {
        calculateActionGridColumns(configuration.screenWidthDp.dp)
    }

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.quick_launcher_add),
        onBack = addPickerBack,
        listState = pageListStates.getOrNull(pagerState.currentPage),
        modifier = Modifier.fillMaxSize(),
        actions = {
            // 文件夹只有一层，已经在文件夹内时不再提供新建文件夹。
            if (!isInsideFolder) {
                MiuixTopBarIconButton(onClick = onOpenCreateFolder) {
                    MiuixSymbolIcon(
                        MiuixIcons.Symbol.AddFolder.at(330f),
                        contentDescription = stringResource(R.string.quick_launcher_new_folder),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            MiuixExpandableSearchIconAction(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = { searchExpanded = it },
                onQueryChange = { searchQuery = it },
            )
        },
        bottomContent = {
            MiuixScaffoldSearchTabBottomContent(
                searchExpanded = searchExpanded,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                focusRequester = searchFocusRequester,
                hintResId = searchHintResId,
                tabContent = {
                    Column {
                        AppPickerPageTabRow(
                            tabs = tabs.map { tab ->
                                stringResource(
                                    when (tab) {
                                        QuickLauncherEditorAddTab.ACTIONS -> R.string.action_picker_tab_actions
                                        QuickLauncherEditorAddTab.APPS -> R.string.action_picker_tab_apps
                                        QuickLauncherEditorAddTab.SHORTCUTS -> R.string.action_picker_tab_shortcuts
                                    },
                                )
                            },
                            selectedTabIndex = pagerState.targetPage,
                            onTabSelected = { index ->
                                pagerScope.launch {
                                    pagerState.springAnimateToPage(index)
                                }
                            },
                        )
                        if (showGroupTabs) {
                            MiuixTabRowBottomContent(
                                horizontalPadding = 0.dp,
                                topPadding = 12.dp,
                                bottomPadding = 0.dp,
                            ) {
                                val barBackdrop = LocalMiuixScreenBackdrop.current
                                if (barBackdrop != null) {
                                    MiuixGlassCapsuleTabRow(
                                        tabs = groupLabels,
                                        selectedIndex = groupKeys.indexOf(resolvedGroupKey),
                                        onSelect = { index -> selectedGroupKey = groupKeys[index] },
                                        backdrop = barBackdrop,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    MiuixGlassGroupTabRow(
                                        labels = groupLabels,
                                        selectedIndex = groupKeys.indexOf(resolvedGroupKey),
                                        onSelect = { index -> selectedGroupKey = groupKeys[index] },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        body = { innerPadding ->
            val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
            val pageContentPadding = innerPadding.withListContentPadding(layoutDirection)
            val flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = PagerNavigationSpringSpec,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = true,
                verticalAlignment = Alignment.Top,
                pageSpacing = 12.dp,
                flingBehavior = flingBehavior,
                key = { it },
            ) { page ->
                LazyColumn(
                    state = pageListStates[page],
                    modifier = Modifier
                        .fillMaxSize()
                        .miuixPagerListScroll(),
                    contentPadding = pageContentPadding,
                    overscrollEffect = null,
                ) {
                    when (tabs[page]) {
                        QuickLauncherEditorAddTab.ACTIONS -> {
                            quickLauncherAddPickerActionItems(
                                filtered = filteredActions,
                                libraryTab = actionsLibraryTab,
                                configuredActionKeys = configuredActionKeys,
                                onToggleItem = { item, added ->
                                    if (!added) {
                                        QuickLauncherItemCodec.parseActionPayload(item.payload)?.let { action ->
                                            requestPermissionForAdjustAction(context, action)
                                        }
                                    }
                                    onToggleItem(item, added)
                                },
                                onOpenExecuteShellCommand = { openActionConfig(GestureAction.ExecuteShellCommand("")) },
                                onOpenOpenLink = onOpenOpenLink,
                                onOpenQuickWheel = { openActionConfig(GestureAction.QuickWheel()) },
                                onOpenQuickLauncher = { openActionConfig(GestureAction.QuickLauncher()) },
                                onOpenSimulateKeyEvent = { openActionConfig(GestureAction.SimulateKeyEvent()) },
                                onRequestRunMacro = { onPicked -> pendingMacroPick = onPicked },
                                onRequestComposite = requestComposite,
                                onRequestInjectText = requestInjectText,
                                onRequestXiaomiMiniWindow = requestXiaomiMiniWindow,
                                onRequestOpenLink = requestOpenLink,
                                onRequestWidgetPanel = requestWidgetPanel,
                                liveRingerMode = liveRingerMode,
                                columns = gridColumns,
                            )
                        }
                        QuickLauncherEditorAddTab.APPS -> {
                            quickLauncherAddPickerAppItems(
                                filtered = filteredApps,
                                configuredAppPackages = configuredAppPackages,
                                onToggle = { app, added ->
                                    onToggleItem(QuickLauncherItem.app(app.packageName, app.label, app.cloneUserId), added)
                                },
                                columns = gridColumns,
                            )
                        }
                        QuickLauncherEditorAddTab.SHORTCUTS -> {
                            quickLauncherAddPickerShortcutItems(
                                searchQuery = searchQuery,
                                activityShortcuts = settings.activityShortcuts,
                                configuredShortcutKeys = configuredShortcutKeys,
                                filtered = filteredShortcuts,
                                appsByPackage = appsByPackage,
                                loading = loadedCatalog.loading,
                                scanProgress = loadedCatalog.scanProgress,
                                onCreateHostClick = { host ->
                                    pendingCreateHost = host
                                    runCatching { createLauncher.launch(host.createIntent()) }
                                        .onFailure { pendingCreateHost = null }
                                },
                                onToggle = { app, shortcut, added ->
                                    onToggleItem(shortcut.toQuickLauncherItem(app.packageName), added)
                                },
                                onToggleActivityShortcut = { item, added -> onToggleItem(item, added) },
                                onBrowseActivityShortcut = onPickApp,
                                onOpenMyShortcuts = onMyShortcuts,
                                onOpenPresetShortcuts = onPresetShortcuts,
                            )
                        }
                    }
                }
            }
        },
    )

    val macroPick = pendingMacroPick
    MacroPickDialog(
        show = macroPick != null,
        onDismissRequest = { pendingMacroPick = null },
        onPick = { macro ->
            pendingMacroPick = null
            macroPick?.invoke(GestureAction.RunMacro(macro.id))
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickLauncherCreateFolderScreen(
    settings: AppSettings,
    draft: com.slideindex.app.ui.viewmodel.QuickLauncherFolderDraft?,
    onBack: () -> Unit,
    onConfirmCreateFolder: (String, List<QuickLauncherItem>) -> Unit,
    onOpenExecuteShellCommand: (String) -> Unit,
    onOpenOpenLink: () -> Unit = {},
    onOpenSimulateKeyEvent: () -> Unit = {},
    onPickApp: () -> Unit,
    onMyShortcuts: () -> Unit,
    onPresetShortcuts: () -> Unit,
    onFolderNameChange: (String) -> Unit,
    onToggleItem: (QuickLauncherItem, Boolean) -> Unit,
    onAddItem: (QuickLauncherItem) -> Unit,
) {
    val context = LocalContext.current
    // 「声音模式 · 切换」的图标要跟着手机实际铃声状态走。
    val liveRingerMode = rememberSystemRingerMode()
    val defaultFolderName = stringResource(R.string.quick_launcher_default_folder_name)
    val appRepository = rememberAppRepository()
    val allApps by collectLaunchableAppsWithClonesAsState()
    val folderName = draft?.name.orEmpty()
    val folderItems = draft?.items.orEmpty()
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val tabs = remember { QuickLauncherEditorAddTab.entries }
    // 「手势宏」要先挑一条宏再落库：这里挂待处理回调，弹选择框。
    var pendingMacroPick by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
    val requestComposite = com.slideindex.app.ui.composite.rememberCompositePickRequester()
    val requestOpenLink = com.slideindex.app.ui.composite.rememberOpenLinkRequester()
    val requestWidgetPanel =
        com.slideindex.app.ui.gesturepicker.rememberWidgetPanelPickRequester(settings.widgetPanelPages)
    val requestInjectText = com.slideindex.app.inject.rememberInjectTextPickRequester()
    val requestXiaomiMiniWindow =
        com.slideindex.app.ui.gesturepicker.rememberXiaomiMiniWindowPickRequester()
    val openActionConfig = rememberActionConfigController { action ->
        onToggleItem(
            QuickLauncherItem.action(action, gestureActionLabelText(context, action)),
            false,
        )
    }
    var folderSelectedTab by remember { mutableIntStateOf(0) }
    val folderPagerState = rememberPagerState(
        initialPage = folderSelectedTab,
        pageCount = { tabs.size },
    )
    val folderPageListStates = remember { List(tabs.size) { LazyListState() } }
    val folderPagerScope = rememberCoroutineScope()
    LaunchedEffect(folderPagerState.settledPage) {
        folderSelectedTab = folderPagerState.settledPage
    }

    val appsByPackage = remember(allApps) {
        allApps.groupBy { it.packageName }.mapValues { (_, apps) ->
            apps.firstOrNull { it.cloneUserId == 0 } ?: apps.first()
        }
    }

    var pendingCreateHost by remember { mutableStateOf<AppShortcutLoader.CreateShortcutHost?>(null) }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val host = pendingCreateHost
        pendingCreateHost = null
        if (result.resultCode != android.app.Activity.RESULT_OK || host == null) return@rememberLauncherForActivityResult
        val created = AppShortcutLoader.parseCreateShortcutResult(host.packageName, result.data, context)
            ?: return@rememberLauncherForActivityResult
        onAddItem(created.toQuickLauncherItem())
    }

    val configuredFolderActionKeys = remember(folderItems) {
        folderItems.filter { it.type == QuickLauncherItemType.ACTION }
            .mapNotNull { QuickLauncherItemCodec.parseActionPayload(it.payload)?.let(QuickLauncherItemCodec::actionKey) }
            .toSet()
    }
    val configuredFolderAppPackages = remember(folderItems) {
        folderItems.filter { it.type == QuickLauncherItemType.APP }
            .map { it.payload }
            .toSet()
    }
    val configuredFolderShortcutKeys = remember(folderItems) {
        folderItems.filter { it.type == QuickLauncherItemType.SHORTCUT }
            .mapNotNull { QuickLauncherItemCodec.shortcutItemKey(it) }
            .toSet()
    }

    val isAppsTabActive = tabs[folderSelectedTab] == QuickLauncherEditorAddTab.APPS
    val isShortcutsTabActive = tabs[folderSelectedTab] == QuickLauncherEditorAddTab.SHORTCUTS
    val filteredActions = rememberQuickLauncherFilteredActions(searchQuery)
    val filteredApps = rememberQuickLauncherFilteredApps(
        apps = allApps,
        searchQuery = searchQuery,
        enabled = isAppsTabActive || searchQuery.isNotBlank(),
    )
    val loadedCatalog = rememberLoadedShortcutCatalog(
        apps = allApps,
        enabled = isShortcutsTabActive || searchQuery.isNotBlank(),
    )
    val filteredShortcuts = remember(loadedCatalog.catalog, searchQuery) {
        filterShortcutCatalog(loadedCatalog.catalog, searchQuery)
    }
    val searchHintResId = when (tabs[folderSelectedTab]) {
        QuickLauncherEditorAddTab.ACTIONS -> R.string.search_actions_hint
        QuickLauncherEditorAddTab.APPS, QuickLauncherEditorAddTab.SHORTCUTS -> R.string.search_hint
    }
    val folderGroupTabs = remember(filteredActions) {
        com.slideindex.app.ui.ActionCenterTab.entries.filter { tab ->
            filteredActions.any { com.slideindex.app.ui.ActionCenterCatalog.tabFor(it.type) == tab }
        }
        .sortedBy { if (it == com.slideindex.app.ui.ActionCenterTab.ENTRY_ONLY) 0 else 1 }
    }
    var folderSelectedGroupKey by rememberSaveable { mutableStateOf("") }
    val folderGroupKeys = remember(folderGroupTabs) { folderGroupTabs.map { it.name } }
    val folderResolvedGroupKey = folderSelectedGroupKey.takeIf { it in folderGroupKeys } ?: folderGroupKeys.firstOrNull()
    val folderResolvedGroupTab = folderGroupTabs.firstOrNull { it.name == folderResolvedGroupKey }
    val hasFolderGroupTabs = searchQuery.isBlank() && folderGroupKeys.size > 1
    val folderActionsLibraryTab = if (hasFolderGroupTabs) folderResolvedGroupTab else null
    val showFolderGroupTabs = tabs[folderPagerState.targetPage] == QuickLauncherEditorAddTab.ACTIONS && hasFolderGroupTabs
    val folderGroupLabels = folderGroupTabs.map { tab ->
        stringResource(tab.labelRes)
    }

    val createFolderBack: () -> Unit = {
        if (
            !consumeExpandableSearchBack(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = { searchExpanded = it },
                onQueryChange = { searchQuery = it },
            )
        ) {
            onBack()
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val gridColumns = remember(configuration.screenWidthDp) {
        calculateActionGridColumns(configuration.screenWidthDp.dp)
    }

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.quick_launcher_create_folder),
        onBack = createFolderBack,
        listState = folderPageListStates.getOrNull(folderPagerState.currentPage),
        modifier = Modifier.fillMaxSize(),
        actions = {
            MiuixExpandableSearchIconAction(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = { searchExpanded = it },
                onQueryChange = { searchQuery = it },
            )
            TextButton(
                text = stringResource(R.string.confirm),
                onClick = {
                    val finalName = folderName.trim().ifBlank { defaultFolderName }
                    onConfirmCreateFolder(finalName, folderItems)
                },
            )
        },
        bottomContent = {
            MiuixScaffoldSearchTabBottomContent(
                searchExpanded = searchExpanded,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                focusRequester = searchFocusRequester,
                hintResId = searchHintResId,
                tabContent = {
                    Column {
                        AppPickerPageTabRow(
                            tabs = tabs.map { tab ->
                                stringResource(
                                    when (tab) {
                                        QuickLauncherEditorAddTab.ACTIONS -> R.string.action_picker_tab_actions
                                        QuickLauncherEditorAddTab.APPS -> R.string.action_picker_tab_apps
                                        QuickLauncherEditorAddTab.SHORTCUTS -> R.string.action_picker_tab_shortcuts
                                    },
                                )
                            },
                            selectedTabIndex = folderPagerState.targetPage,
                            onTabSelected = { index ->
                                folderPagerScope.launch {
                                    folderPagerState.springAnimateToPage(index)
                                }
                            },
                        )
                        if (showFolderGroupTabs) {
                            MiuixTabRowBottomContent(
                                horizontalPadding = 0.dp,
                                topPadding = 12.dp,
                                bottomPadding = 0.dp,
                            ) {
                                val barBackdrop = LocalMiuixScreenBackdrop.current
                                if (barBackdrop != null) {
                                    MiuixGlassCapsuleTabRow(
                                        tabs = folderGroupLabels,
                                        selectedIndex = folderGroupKeys.indexOf(folderResolvedGroupKey),
                                        onSelect = { index -> folderSelectedGroupKey = folderGroupKeys[index] },
                                        backdrop = barBackdrop,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    MiuixGlassGroupTabRow(
                                        labels = folderGroupLabels,
                                        selectedIndex = folderGroupKeys.indexOf(folderResolvedGroupKey),
                                        onSelect = { index -> folderSelectedGroupKey = folderGroupKeys[index] },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        body = { innerPadding ->
            val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
            val pageContentPadding = innerPadding.withListContentPadding(layoutDirection)
            val flingBehavior = PagerDefaults.flingBehavior(
                state = folderPagerState,
                snapAnimationSpec = PagerNavigationSpringSpec,
            )
            HorizontalPager(
                state = folderPagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = true,
                verticalAlignment = Alignment.Top,
                pageSpacing = 12.dp,
                flingBehavior = flingBehavior,
                key = { it },
            ) { page ->
                LazyColumn(
                    state = folderPageListStates[page],
                    modifier = Modifier
                        .fillMaxSize()
                        .miuixPagerListScroll(),
                    contentPadding = pageContentPadding,
                    overscrollEffect = null,
                ) {
                    if (page == 0) {
                        item(key = "folder_name_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                MiuixLabeledTextField(
                                    value = folderName,
                                    onValueChange = onFolderNameChange,
                                    label = stringResource(R.string.quick_launcher_folder_name),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (folderItems.isNotEmpty()) {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.quick_launcher_folder_items_count,
                                            folderItems.size,
                                            folderItems.size,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                    when (tabs[page]) {
                        QuickLauncherEditorAddTab.ACTIONS -> {
                            quickLauncherAddPickerActionItems(
                                filtered = filteredActions,
                                libraryTab = folderActionsLibraryTab,
                                configuredActionKeys = configuredFolderActionKeys,
                                onToggleItem = { item, added ->
                                    if (!added) {
                                        QuickLauncherItemCodec.parseActionPayload(item.payload)?.let { action ->
                                            requestPermissionForAdjustAction(context, action)
                                        }
                                    }
                                    onToggleItem(item, added)
                                },
                                onOpenExecuteShellCommand = { openActionConfig(GestureAction.ExecuteShellCommand("")) },
                                onOpenOpenLink = onOpenOpenLink,
                                onOpenQuickWheel = { openActionConfig(GestureAction.QuickWheel()) },
                                onOpenQuickLauncher = { openActionConfig(GestureAction.QuickLauncher()) },
                                onOpenSimulateKeyEvent = { openActionConfig(GestureAction.SimulateKeyEvent()) },
                                onRequestRunMacro = { onPicked -> pendingMacroPick = onPicked },
                                onRequestComposite = requestComposite,
                                onRequestInjectText = requestInjectText,
                                onRequestXiaomiMiniWindow = requestXiaomiMiniWindow,
                                onRequestOpenLink = requestOpenLink,
                                onRequestWidgetPanel = requestWidgetPanel,
                                liveRingerMode = liveRingerMode,
                                columns = gridColumns,
                            )
                        }
                        QuickLauncherEditorAddTab.APPS -> {
                            quickLauncherAddPickerAppItems(
                                filtered = filteredApps,
                                configuredAppPackages = configuredFolderAppPackages,
                                onToggle = { app, added ->
                                    onToggleItem(QuickLauncherItem.app(app.packageName, app.label, app.cloneUserId), added)
                                },
                                columns = gridColumns,
                            )
                        }
                        QuickLauncherEditorAddTab.SHORTCUTS -> {
                            quickLauncherAddPickerShortcutItems(
                                searchQuery = searchQuery,
                                activityShortcuts = settings.activityShortcuts,
                                configuredShortcutKeys = configuredFolderShortcutKeys,
                                filtered = filteredShortcuts,
                                appsByPackage = appsByPackage,
                                loading = loadedCatalog.loading,
                                scanProgress = loadedCatalog.scanProgress,
                                onCreateHostClick = { host ->
                                    pendingCreateHost = host
                                    runCatching { createLauncher.launch(host.createIntent()) }
                                        .onFailure { pendingCreateHost = null }
                                },
                                onToggle = { app, shortcut, added ->
                                    onToggleItem(shortcut.toQuickLauncherItem(app.packageName), added)
                                },
                                onToggleActivityShortcut = { item, added -> onToggleItem(item, added) },
                                onBrowseActivityShortcut = onPickApp,
                                onOpenMyShortcuts = onMyShortcuts,
                                onOpenPresetShortcuts = onPresetShortcuts,
                            )
                        }
                    }
                }
            }
        },
    )

    val macroPick = pendingMacroPick
    MacroPickDialog(
        show = macroPick != null,
        onDismissRequest = { pendingMacroPick = null },
        onPick = { macro ->
            pendingMacroPick = null
            macroPick?.invoke(GestureAction.RunMacro(macro.id))
        },
    )
}
