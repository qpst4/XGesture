package com.slideindex.app.ui.quicklauncher

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.ActionCenterTab
import com.slideindex.app.ui.actionconfig.rememberActionConfigController
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.overlay.honeycombRuntimeItems
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.gesturepicker.MacroPickDialog
import com.slideindex.app.ui.compose.collectLaunchableAppsWithClonesAsState
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.picker.AppPickerPageTabRow
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixGlassCapsuleTabRow
import com.slideindex.app.ui.miuix.MiuixGlassGroupTabRow
import com.slideindex.app.ui.miuix.MiuixScaffoldSearchTabBottomContent
import com.slideindex.app.ui.miuix.MiuixTabRowBottomContent
import com.slideindex.app.ui.miuix.consumeExpandableSearchBack
import com.slideindex.app.ui.miuix.miuixPagerListScroll
import com.slideindex.app.ui.miuix.withListContentPadding
import com.slideindex.app.ui.picker.filterShortcutCatalog
import com.slideindex.app.ui.picker.rememberLoadedShortcutCatalog
import com.slideindex.app.ui.requestPermissionForAdjustAction
import com.slideindex.app.ui.rememberSystemRingerMode
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.util.AppShortcutLoader.toQuickLauncherItem
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage

private val HoneycombAddPickerTabs = listOf(
    QuickLauncherEditorAddTab.ACTIONS,
    QuickLauncherEditorAddTab.APPS,
    QuickLauncherEditorAddTab.SHORTCUTS,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HoneycombLauncherAddPickerScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onToggleItem: (QuickLauncherItem, Boolean) -> Unit,
    onAddItem: (QuickLauncherItem) -> Unit,
    onPickApp: () -> Unit,
    onMyShortcuts: () -> Unit,
    onPresetShortcuts: () -> Unit,
    onOpenExecuteShellCommand: (String) -> Unit,
    onOpenOpenLink: () -> Unit = {},
    onOpenSimulateKeyEvent: () -> Unit = {},
) {
    val context = LocalContext.current
    val openActionConfig = rememberActionConfigController { action ->
        onToggleItem(
            QuickLauncherItem.action(action, gestureActionLabelText(context, action)),
            false,
        )
    }
    // 与快启/圆环/小组件入口共用同一批二次配置弹窗：组合动作、打开链接、小组件选页。
    val requestComposite = com.slideindex.app.ui.composite.rememberCompositePickRequester()
    val requestOpenLink = com.slideindex.app.ui.composite.rememberOpenLinkRequester()
    val requestWidgetPanel =
        com.slideindex.app.ui.gesturepicker.rememberWidgetPanelPickRequester(settings.widgetPanelPages)
    val requestInjectText = com.slideindex.app.inject.rememberInjectTextPickRequester()
    val requestXiaomiMiniWindow =
        com.slideindex.app.ui.gesturepicker.rememberXiaomiMiniWindowPickRequester()
    // 「声音模式 · 切换」的图标要跟着手机实际铃声状态走。
    val liveRingerMode = rememberSystemRingerMode()
    val appRepository = rememberAppRepository()
    val allApps by collectLaunchableAppsWithClonesAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(
        initialPage = selectedTab,
        pageCount = { HoneycombAddPickerTabs.size },
    )
    val pageListStates = remember { List(HoneycombAddPickerTabs.size) { LazyListState() } }
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(pagerState.settledPage) {
        selectedTab = pagerState.settledPage
    }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    val appsByPackage = remember(allApps) {
        allApps.groupBy { it.packageName }.mapValues { (_, apps) ->
            apps.firstOrNull { it.cloneUserId == 0 } ?: apps.first()
        }
    }
    val items = remember(settings.honeycombLauncher) {
        settings.honeycombLauncher.honeycombRuntimeItems()
    }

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
    // 「手势宏」要先挑一条宏再落库：这里挂待处理回调，弹选择框。
    var pendingMacroPick by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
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

    val isAppsTabActive = HoneycombAddPickerTabs.getOrNull(selectedTab) == QuickLauncherEditorAddTab.APPS
    val isShortcutsTabActive = HoneycombAddPickerTabs.getOrNull(selectedTab) == QuickLauncherEditorAddTab.SHORTCUTS
    val filteredActions = rememberQuickLauncherFilteredActions(searchQuery)
    // 动作页第二行分类 tab：与「选择操作类型」/圆环槽位页同一套（仅整页选择器有）。
    val groupTabs = remember(filteredActions) {
        ActionCenterTab.entries.filter { tab ->
            filteredActions.any { ActionCenterCatalog.tabFor(it.type) == tab }
        }.sortedBy { if (it == ActionCenterTab.ENTRY_ONLY) 0 else 1 }
    }
    var selectedGroupKey by rememberSaveable { mutableStateOf("") }
    val groupKeys = remember(groupTabs) { groupTabs.map { it.name } }
    val resolvedGroupKey = selectedGroupKey
        .takeIf { it.isNotEmpty() && it in groupKeys }
        ?: groupKeys.firstOrNull()
    val resolvedGroupTab = groupTabs.firstOrNull { it.name == resolvedGroupKey }
    val hasGroupTabs = searchQuery.isBlank() && groupKeys.size > 1
    val showGroupTabs = HoneycombAddPickerTabs.getOrNull(pagerState.targetPage) == QuickLauncherEditorAddTab.ACTIONS &&
        hasGroupTabs
    val groupLabels = groupTabs.map { tab ->
        stringResource(tab.labelRes)
    }
    // 动作页始终按当前分类过滤（避免切页动画期间先出全量再跳变）；搜词时才展示全量匹配。
    val activeLibraryTab = if (hasGroupTabs) resolvedGroupTab else null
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

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.honeycomb_launcher_add),
        onBack = addPickerBack,
        listState = pageListStates.getOrNull(pagerState.currentPage),
        modifier = Modifier.fillMaxSize(),
        actions = {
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
                tabContent = {
                    Column {
                        AppPickerPageTabRow(
                            tabs = HoneycombAddPickerTabs.map { tab ->
                                stringResource(
                                    when (tab) {
                                        QuickLauncherEditorAddTab.APPS -> R.string.action_picker_tab_apps
                                        QuickLauncherEditorAddTab.SHORTCUTS -> R.string.action_picker_tab_shortcuts
                                        QuickLauncherEditorAddTab.ACTIONS -> R.string.action_picker_tab_actions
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
                            // 两行之间 12dp；这一行下面再补 4dp，加上组件的 8dp = 列表前 12dp。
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
            val layoutDirection = LocalLayoutDirection.current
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
                    when (HoneycombAddPickerTabs[page]) {
                        QuickLauncherEditorAddTab.ACTIONS -> {
                            quickLauncherAddPickerActionItems(
                                filtered = filteredActions,
                                libraryTab = activeLibraryTab,
                                configuredActionKeys = configuredActionKeys,
                                onToggleItem = { item, added ->
                                    if (!added) {
                                        QuickLauncherItemCodec.parseActionPayload(item.payload)?.let { action ->
                                            requestPermissionForAdjustAction(context, action)
                                        }
                                    }
                                    onToggleItem(item, added)
                                },
                                onOpenExecuteShellCommand = { onOpenExecuteShellCommand("") },
                                onOpenOpenLink = onOpenOpenLink,
                                onRequestOpenLink = requestOpenLink,
                                onOpenQuickWheel = { openActionConfig(GestureAction.QuickWheel()) },
                                onOpenQuickLauncher = { openActionConfig(GestureAction.QuickLauncher()) },
                                onOpenSimulateKeyEvent = onOpenSimulateKeyEvent,
                                onRequestRunMacro = { onPicked -> pendingMacroPick = onPicked },
                                onRequestComposite = requestComposite,
                                onRequestInjectText = requestInjectText,
                                onRequestXiaomiMiniWindow = requestXiaomiMiniWindow,
                                onRequestWidgetPanel = requestWidgetPanel,
                                liveRingerMode = liveRingerMode,
                            )
                        }
                        QuickLauncherEditorAddTab.APPS -> {
                            quickLauncherAddPickerAppItems(
                                filtered = filteredApps,
                                configuredAppPackages = configuredAppPackages,
                                onToggle = { app, added ->
                                    onToggleItem(QuickLauncherItem.app(app.packageName, app.label, app.cloneUserId), added)
                                },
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
