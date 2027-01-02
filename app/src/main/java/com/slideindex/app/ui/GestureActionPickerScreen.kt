package com.slideindex.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.composite.CompositeActionPickDialog
import com.slideindex.app.ui.composite.CompositeActionPreset
import com.slideindex.app.ui.composite.OpenLinkActionDialog
import com.slideindex.app.ui.actionconfig.rememberActionConfigController
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.navigation.AppNavKey
import com.slideindex.app.ui.navigation.LocalMainNavContext
import com.slideindex.app.ui.miuix.MiuixGlassSurfaceScope
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.window.WindowDialog
import com.slideindex.app.R
import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.LaunchWindowMode
import com.slideindex.app.gesture.QuickWheelAnchorMode
import com.slideindex.app.gesture.QuickWheelLaunchShape
import com.slideindex.app.gesture.launchShortcutFromCreated
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.gesturepicker.ActionPickerTab
import com.slideindex.app.ui.gesturepicker.actionPickerActionItems
import com.slideindex.app.ui.gesturepicker.actionPickerAppItems
import com.slideindex.app.ui.gesturepicker.actionPickerIndexOfCurrent
import com.slideindex.app.ui.gesturepicker.actionPickerShortcutIndexOfCurrent
import com.slideindex.app.ui.gesturepicker.calculateActionGridColumns
import com.slideindex.app.ui.gesturepicker.pickerTab
import com.slideindex.app.ui.gesturepicker.ActionPickerShortcutRow
import com.slideindex.app.ui.gesturepicker.actionPickerShortcutItems
import com.slideindex.app.ui.gesturepicker.GestureLaunchWindowModeDialog
import com.slideindex.app.ui.gesturepicker.MacroPickDialog
import com.slideindex.app.ui.gesturepicker.ShakeMenuPickDialog
import com.slideindex.app.ui.gesturepicker.XiaomiMiniWindowConfigDialog
import com.slideindex.app.ui.gesturepicker.rememberActionPickerFilteredActions
import com.slideindex.app.ui.gesturepicker.rememberActionPickerFilteredApps
import com.slideindex.app.ui.picker.GestureActionCatalog
import com.slideindex.app.ui.picker.AppPickerPageTabRow
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixTabRowBottomContent
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixGlassCapsuleTabRow
import com.slideindex.app.ui.miuix.MiuixGlassGroupTabRow
import com.slideindex.app.ui.miuix.MiuixScaffoldSearchTabBottomContent
import com.slideindex.app.ui.miuix.consumeExpandableSearchBack
import com.slideindex.app.ui.miuix.miuixPagerListScroll
import com.slideindex.app.ui.miuix.withListContentPadding
import com.slideindex.app.ui.miuix.syncCollapseAfterProgrammaticScroll
import com.slideindex.app.ui.picker.filterShortcutCatalog
import com.slideindex.app.ui.picker.rememberLoadedShortcutCatalog
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.viewmodel.ExtensionSettingsViewModel
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.widget.WidgetPanelDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** 定位到位后目标行"亮"一下的时长（毫秒）。 */
private const val HighlightPulseOnMs = 130

/** 两次闪烁之间的间隔时长（毫秒）。 */
private const val HighlightPulseOffMs = 110

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GestureActionPickerScreen(
    trigger: GestureTriggerType,
    current: GestureAction,
    onDismiss: () -> Unit,
    onSelect: (GestureAction) -> Unit,
    onOpenMyShortcuts: () -> Unit,
    onOpenPresetShortcuts: () -> Unit,
    onOpenPickApp: () -> Unit,
    onOpenExecuteShellCommand: (String) -> Unit,
    /**
     * 传了就由宿主自己的路由/状态机打开配置页；不传则走共享的 [AppNavKey.SimulateKeyEventActionConfig]
     * 路由（没有 MainNav 的独立宿主走 `openFallbackActionConfig`），不再静默吞掉点击。
     */
    onOpenSimulateKeyEvent: ((GestureAction.SimulateKeyEvent) -> Unit)? = null,
    includePointerGestureActions: Boolean = false,
    includeCornerInnerZoneActions: Boolean = false,
    pinNoneAtTop: Boolean = true,
    catalogPolicy: ActionPickerCatalogPolicy,
    /** 不进候选列表的动作类型；「晃动菜单」编辑页用它挡掉再套一层菜单造成的递归。 */
    excludeActionTypes: Set<GestureActionType> = emptySet(),
    /** 宿主可提升列表状态，避免从子页返回时滚动位置丢失。 */
    listState: LazyListState = rememberLazyListState(),
    /** 从子页返回时传 false，避免再次定位到当前动作而跳动。 */
    revealCurrent: Boolean = true,
    /**
     * 选择「打开应用」时**不弹**「启动方式」弹窗，直接用「跟随全局」落盘。
     *
     * 只给宿主自己有"打开方式"设置的入口用（快捷轮盘容器编辑页）：那里的启动方式由容器字段
     * 统一控制，再弹一次就是重复设置。其它入口保持默认 false（弹窗预选 / 选择行为不变）。
     */
    skipLaunchWindowModeDialog: Boolean = false,
) {
    // 打开时先落在「当前已绑定动作」所属的那一页，而不是永远从第 0 页开始。
    var selectedTab by remember { mutableIntStateOf(current.pickerTab().ordinal) }
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val extensionViewModel: ExtensionSettingsViewModel = hiltViewModel()
    val appSettings by extensionViewModel.settings.collectAsStateWithLifecycle()
    val activityShortcuts = appSettings.activityShortcuts
    val appRepository = rememberAppRepository()
    val context = LocalContext.current
    // 「声音模式 · 切换」的图标要跟着手机实际铃声状态走。
    val liveRingerMode = rememberSystemRingerMode()
    var allApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }

    val handleBack: () -> Unit = {
        if (
            !consumeExpandableSearchBack(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = { searchExpanded = it },
                onQueryChange = { searchQuery = it }
            )
        ) {
            onDismiss()
        }
    }

    val shellConfigInitialCommand = remember(current) {
        (current as? GestureAction.ExecuteShellCommand)?.command.orEmpty()
    }
    val openLinkInitial = remember(current) {
        val link = current as? GestureAction.OpenLink
        link?.url.orEmpty() to link?.label.orEmpty()
    }
    var openLinkConfigVisible by remember { mutableStateOf(false) }
    // 退场动画结束后再选中动作，否则换页会把弹窗一起卸载。
    var pendingOpenLink by remember { mutableStateOf<GestureAction.OpenLink?>(null) }
    val quickWheelInitial = remember(current) {
        val wheelAction = current as? GestureAction.QuickWheel
        Triple(
            wheelAction?.wheelId.orEmpty(),
            wheelAction?.shape ?: QuickWheelLaunchShape.DEFAULT,
            wheelAction?.manualSectorMask,
        )
    }

    var xiaomiMiniWindowConfigVisible by remember { mutableStateOf(false) }
    // 「组合动作」编辑弹窗：按顺序勾选要执行的动作。
    var compositePickVisible by remember { mutableStateOf(false) }
    var injectPickVisible by remember { mutableStateOf(false) }
    var pendingComposite by remember { mutableStateOf<CompositeActionPreset?>(null) }
    val quickLauncherInitial = remember(current) {
        val ql = current as? GestureAction.QuickLauncher
        Triple(ql?.panelId.orEmpty(), ql?.pinned == true, ql?.pinCurrentApp == true)
    }

    // 「小组件面板」动作可以指定打开哪一页（有多个页时先弹选择）。
    val widgetPanelPages = remember(appSettings.widgetPanelPages) {
        WidgetPanelDefaults.effectivePages(appSettings.widgetPanelPages)
    }
    var widgetPanelPickVisible by remember { mutableStateOf(false) }
    val quickWheelInitialAnchorMode = remember(current) {
        (current as? GestureAction.QuickWheel)?.anchorMode ?: QuickWheelAnchorMode.TOUCH_DOWN
    }
    var pendingLaunchApp by remember { mutableStateOf<AppInfo?>(null) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        allApps = withContext(Dispatchers.IO) {
            val loaded = com.slideindex.app.overlay.CloneAppsIndex.enrich(appRepository.loadApps(force = true))
            FreezerOperations.applyFreezerStates(context, loaded, appSettings.freezerAppPackages)
        }
    }

    val filteredActions = rememberActionPickerFilteredActions(
        trigger = trigger,
        searchQuery = searchQuery,
        includePointerGestureActions = includePointerGestureActions,
        includeCornerInnerZoneActions = includeCornerInnerZoneActions,
        pinNoneAtTop = pinNoneAtTop,
        catalogPolicy = catalogPolicy,
        excludeActionTypes = excludeActionTypes,
    )
    val filteredApps = rememberActionPickerFilteredApps(allApps, searchQuery)
    val loadedCatalog = rememberLoadedShortcutCatalog(
        apps = allApps,
        enabled = selectedTab == ActionPickerTab.SHORTCUTS.ordinal,
    )
    val filteredShortcuts = remember(loadedCatalog.catalog, searchQuery) {
        filterShortcutCatalog(loadedCatalog.catalog, searchQuery)
    }
    // 分身与主实例同包名：动作/图标解析按包名查表时保留主实例，避免主应用显示成「· 分身」。
    val appsByPackage = remember(allApps) {
        allApps.groupBy { it.packageName }.mapValues { (_, apps) ->
            apps.firstOrNull { it.cloneUserId == 0 } ?: apps.first()
        }
    }

    // —— 动作页的分类 tab（仅整页选择器；浮层入口不走这里） ——
    // 和库共用一套 tab 分类：动态只保留当前上下文里真的可选的 tab。
    val groupTabs = remember(filteredActions) {
        ActionCenterTab.entries.filter { tab ->
            filteredActions.any { ActionCenterCatalog.tabFor(it.type) == tab }
        }
        .sortedBy { if (it == ActionCenterTab.ENTRY_ONLY) 0 else 1 }
    }
    var selectedGroupKey by rememberSaveable { mutableStateOf("") }
    val groupKeys = remember(groupTabs) { groupTabs.map { it.name } }
    val defaultGroupKey = remember(current) {
        ActionCenterCatalog.tabFor(current.type)?.name
    }
    val resolvedGroupKey = selectedGroupKey
        .takeIf { it.isNotEmpty() && it in groupKeys }
        ?: defaultGroupKey.takeIf { it != null && it in groupKeys }
        ?: groupKeys.firstOrNull()
    val resolvedGroupTab = groupTabs.firstOrNull { it.name == resolvedGroupKey }
    val hasGroupTabs = searchQuery.isBlank() && groupKeys.size > 1
    val actionsLibraryTab = if (hasGroupTabs) resolvedGroupTab else null
    val groupLabels = groupTabs.map { tab ->
        stringResource(tab.labelRes)
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val gridColumns = remember(configuration.screenWidthDp) {
        calculateActionGridColumns(configuration.screenWidthDp.dp)
    }

    // 「重新点进来选动作」时直接停在已绑定的那一项上，省掉从顶部一路滑。
    //
    // ⚠️ 本页没有 pageHint / subtitle，`MiuixListScaffold` 不会往列表前面插任何行
    // （见 `settingsPageHeaderItems`），所以下标可以直接用；将来若给本页加了 pageHint，
    // 这里的下标要跟着加上那几行。
    val rawTargetItemIndex = remember(
        current,
        filteredActions,
        filteredApps,
        filteredShortcuts,
        loadedCatalog.loading,
        activityShortcuts,
        searchQuery,
        gridColumns,
    ) {
        when (current.pickerTab()) {
            ActionPickerTab.ACTIONS -> actionPickerIndexOfCurrent(filteredActions, current, gridColumns)
            ActionPickerTab.APPS -> (current as? GestureAction.LaunchApp)
                ?.let { app ->
                    val indexInList = filteredApps.indexOfFirst { it.packageName == app.packageName }
                    if (indexInList >= 0) indexInList / gridColumns else null
                }
            ActionPickerTab.SHORTCUTS -> actionPickerShortcutIndexOfCurrent(
                filtered = filteredShortcuts,
                activityShortcuts = activityShortcuts,
                searchQuery = searchQuery,
                loading = loadedCatalog.loading,
                current = current,
            )
        }
    }
    val pickerListState = listState
    // 顶栏折叠态（`TopAppBarState.heightOffset`）只由 nestedScroll 写；本页是程序化定位，
    // 所以要把 behavior 注入脚手架，定位完成后再同步一次折叠态（见下面的 LaunchedEffect）。
    val pickerScrollBehavior = MiuixScrollBehavior()
    // 应用 / 快捷方式目录是**异步到货**的：首帧 `filteredApps` / `filteredShortcuts` 还是空的，
    // 上面那个初值只能是 0，等列表到货后 `rememberLazyListState` 也不会再读初值 ——
    // 所以下标第一次变得可用时补一次定位。只在用户还没拖过列表时补，且只补一次。
    var pickerRevealApplied by remember { mutableStateOf(false) }
    var pickerUserScrolled by remember { mutableStateOf(false) }
    // ⚠️ 判"用户滚过"必须看**拖拽交互**，不能看 `firstVisibleItemIndex != 0`：
    // 动作页的目录是同步的，首帧 `initialFirstVisibleItemIndex` 就把它定位好了，
    // 用下标判断会把这种情况误当成"用户滚过了"，于是那一页永远不会闪。
    // 程序化的 `scrollToItem` 不会发 DragInteraction，所以这里也不会误判自己。
    LaunchedEffect(pickerListState) {
        pickerListState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) pickerUserScrolled = true
        }
    }
    // 定位到位后让目标那一行的卡片闪几下，帮眼睛找到它（只闪 3 下，不循环）。
    val pickerHighlightPulse = remember { Animatable(0f) }
    LaunchedEffect(rawTargetItemIndex, revealCurrent) {
        if (!revealCurrent) {
            pickerRevealApplied = true
            return@LaunchedEffect
        }
        val target = rawTargetItemIndex ?: return@LaunchedEffect
        if (pickerRevealApplied || pickerUserScrolled) return@LaunchedEffect
        pickerRevealApplied = true
        // 同步就绪的 tab 首帧已经在这个位置了，再滚一次是幂等的（不会抖）。
        val targetIndex = (target - 1).coerceAtLeast(0)
        pickerListState.scrollToItem(targetIndex)
        // 程序化滚动不经过 nestedScroll：`TopAppBarState.heightOffset` 仍是 0，而玻璃顶栏
        // 材质带（band + 渐进模糊 + scrim）的整层 alpha = collapsedFraction = heightOffset / limit，
        // 于是顶栏会停在「展开 + 没有底色」——看起来透明，要等用户真的滑一下才恢复。
        // 所以定位完成后在这里把折叠态同步一次（miuix 示例跳到搜索结果后也是手动同步的）。
        //
        // 两个坑：
        // ① `heightOffsetLimit` 由首帧 layout 从大标题高度写回，初值是 `-Float.MAX_VALUE` 哨兵，
        //    必须等它离开哨兵再写；否则 heightOffset 会落在荒谬值上，之后「滚到顶就展开」都回不来。
        // ② 宽屏（`expandable = false`）时 limit 恒为 0，这里直接跳过，宽屏行为零变化。
        launch {
            if (targetIndex <= 0) return@launch
            pickerScrollBehavior.syncCollapseAfterProgrammaticScroll(
                canCollapse = { !pickerUserScrolled },
            )
        }
        // 先滚到位再闪（瞬时滚 + 闪），时序确定：不会出现"还在滚动时已经闪完了"。
        // 动画时长遵循系统的"动画时长缩放"，关掉动画时自动跳过；闪 2 次节奏干脆，不拖沓。
        repeat(2) {
            pickerHighlightPulse.animateTo(1f, tween(HighlightPulseOnMs))
            pickerHighlightPulse.animateTo(0f, tween(HighlightPulseOffMs))
        }
        pickerHighlightPulse.snapTo(0f)
    }
    var pendingCreateHost by remember { mutableStateOf<AppShortcutLoader.CreateShortcutHost?>(null) }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val host = pendingCreateHost
        pendingCreateHost = null
        if (result.resultCode != Activity.RESULT_OK || host == null) return@rememberLauncherForActivityResult
        val created = AppShortcutLoader.parseCreateShortcutResult(host.packageName, result.data, context)
            ?: return@rememberLauncherForActivityResult
        val iconPath = com.slideindex.app.activity.ShortcutIconCapture.captureFromIntent(
            context,
            created.iconProviderIntent ?: created.shortcutIntent,
        )
        val createdAction = launchShortcutFromCreated(created)
        // 图标跟着这条快捷方式走：按 payloadKey 存覆盖表（不写应用内直达目录）。
        com.slideindex.app.activity.ShortcutIconOverrideStore.put(
            context,
            createdAction.payloadKey,
            iconPath,
        )
        onSelect(createdAction)
    }

    var hasSelected by remember { mutableStateOf(false) }
    // 「运行宏」要先挑一条宏：这里只为它开一个二级选择弹窗，选中后再真正回调出去。
    var macroPickVisible by remember { mutableStateOf(false) }
    // 「晃动菜单」同理：先选一个已建好的菜单，再回填成带 menuId 的动作。
    var shakeMenuPickVisible by remember { mutableStateOf(false) }
    val safeSelect: (GestureAction) -> Unit = { action ->
        if (action is GestureAction.RunMacro && action.macroId.isBlank()) {
            macroPickVisible = true
        } else if (action is GestureAction.OpenShakeMenu && action.menuId.isBlank()) {
            // 只在「还没选菜单」时开弹窗；选完回填的这份 action 必须落到下面的 onSelect，
            // 否则会弹窗重开、永远绑不上。
            shakeMenuPickVisible = true
        } else if (!hasSelected) {
            hasSelected = true
            onSelect(action)
        }
    }

    val mainNav = LocalMainNavContext.current
    val pendingActionConfig = mainNav?.pendingActionConfig?.value
    LaunchedEffect(pendingActionConfig) {
        if (pendingActionConfig != null && mainNav != null) {
            mainNav.pendingActionConfig.value = null
            safeSelect(pendingActionConfig)
        }
    }

    val openFallbackActionConfig = rememberActionConfigController { action ->
        safeSelect(action)
    }

    val searchHintResId = when (ActionPickerTab.entries[selectedTab]) {
        ActionPickerTab.ACTIONS -> R.string.search_actions_hint
        ActionPickerTab.APPS, ActionPickerTab.SHORTCUTS -> R.string.search_hint
    }

    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
        val pagerState = rememberPagerState(
            initialPage = selectedTab,
            pageCount = { ActionPickerTab.entries.size },
        )
        val pagerScope = rememberCoroutineScope()
        val appsListState = rememberLazyListState()
        val shortcutsListState = rememberLazyListState()
        val activeListState = when (ActionPickerTab.entries.getOrNull(pagerState.currentPage)) {
            ActionPickerTab.APPS -> appsListState
            ActionPickerTab.SHORTCUTS -> shortcutsListState
            else -> pickerListState
        }
        LaunchedEffect(pagerState.settledPage) {
            selectedTab = pagerState.settledPage
        }
        SettingsLazyScreenScaffold(
            title = stringResource(R.string.slot_pick_action),
            onBack = handleBack,
            modifier = Modifier.fillMaxSize(),
            listState = activeListState,
            scrollBehavior = pickerScrollBehavior,
            actions = {
                MiuixExpandableSearchIconAction(
                    expanded = searchExpanded,
                    query = searchQuery,
                    onExpandedChange = { searchExpanded = it },
                    onQueryChange = { searchQuery = it }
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
                                tabs = listOf(
                                    stringResource(R.string.action_picker_tab_actions),
                                    stringResource(R.string.action_picker_tab_apps),
                                    stringResource(R.string.action_picker_tab_shortcuts)
                                ),
                                selectedTabIndex = pagerState.targetPage,
                                onTabSelected = { index ->
                                    pagerScope.launch {
                                        pagerState.springAnimateToPage(index)
                                    }
                                }
                            )
                            if (ActionPickerTab.entries[pagerState.targetPage] == ActionPickerTab.ACTIONS && hasGroupTabs) {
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
                    }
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
                    when (ActionPickerTab.entries[page]) {
                        ActionPickerTab.ACTIONS -> {
                            LazyColumn(
                                state = pickerListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .miuixPagerListScroll(),
                                contentPadding = pageContentPadding,
                                overscrollEffect = null,
                            ) {
                                actionPickerActionItems(
                                    filtered = filteredActions,
                                    current = current,
                                    libraryTab = actionsLibraryTab,
                                    onSelect = { picked ->
                                        if (picked is GestureAction.Composite) {
                                            compositePickVisible = true
                                        } else if (picked is GestureAction.InjectText) {
                                            injectPickVisible = true
                                        } else if (picked is GestureAction.XiaomiMiniWindow) {
                                            xiaomiMiniWindowConfigVisible = true
                                        } else {
                                            safeSelect(picked)
                                        }
                                    },
                                    onOpenExecuteShellCommand = {
                                        onOpenExecuteShellCommand(shellConfigInitialCommand)
                                    },
                                    onOpenOpenLink = { openLinkConfigVisible = true },
                                    onOpenSimulateKeyEvent = {
                                        val initial = current as? GestureAction.SimulateKeyEvent
                                            ?: GestureAction.SimulateKeyEvent()
                                        val hostHandler = onOpenSimulateKeyEvent
                                        val nav = mainNav
                                        when {
                                            hostHandler != null -> hostHandler(initial)
                                            nav != null -> nav.navigate(
                                                AppNavKey.SimulateKeyEventActionConfig(
                                                    keyCode = initial.keyCode,
                                                    keyName = initial.keyName,
                                                    isLongPress = initial.isLongPress,
                                                ),
                                            )
                                            else -> openFallbackActionConfig(initial)
                                        }
                                    },
                                    onOpenQuickWheel = {
                                        val nav = mainNav
                                        if (nav != null) {
                                            nav.navigate(
                                                AppNavKey.QuickWheelActionConfig(
                                                    wheelId = quickWheelInitial.first,
                                                    shape = quickWheelInitial.second.name,
                                                    sectorMask = quickWheelInitial.third ?: 0,
                                                    anchorMode = quickWheelInitialAnchorMode.name,
                                                ),
                                            )
                                        } else {
                                            openFallbackActionConfig(
                                                current as? GestureAction.QuickWheel ?: GestureAction.QuickWheel(),
                                            )
                                        }
                                    },
                                    onOpenQuickLauncher = {
                                        val nav = mainNav
                                        if (nav != null) {
                                            nav.navigate(
                                                AppNavKey.QuickLauncherActionConfig(
                                                    panelId = quickLauncherInitial.first,
                                                    pinned = quickLauncherInitial.second,
                                                    pinCurrentApp = quickLauncherInitial.third,
                                                ),
                                            )
                                        } else {
                                            openFallbackActionConfig(
                                                current as? GestureAction.QuickLauncher
                                                    ?: GestureAction.QuickLauncher(),
                                            )
                                        }
                                    },
                                    onOpenWidgetPanel = {
                                        val only = widgetPanelPages.singleOrNull()
                                        if (only != null) {
                                            safeSelect(GestureAction.WidgetPopupOverlay(only.id.toString()))
                                        } else {
                                            widgetPanelPickVisible = true
                                        }
                                    },
                                    highlightPulse = pickerHighlightPulse.value,
                                    liveRingerMode = liveRingerMode,
                                    columns = gridColumns,
                                )
                            }
                        }
                        ActionPickerTab.APPS -> {
                            LazyColumn(
                                state = appsListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .miuixPagerListScroll(),
                                contentPadding = pageContentPadding,
                                overscrollEffect = null,
                            ) {
                                actionPickerAppItems(
                                    filtered = filteredApps,
                                    current = current,
                                    onSelect = { app ->
                                        if (skipLaunchWindowModeDialog) {
                                            safeSelect(
                                                GestureAction.LaunchApp(
                                                    app.packageName,
                                                    cloneUserId = app.cloneUserId,
                                                ),
                                            )
                                        } else {
                                            pendingLaunchApp = app
                                        }
                                    },
                                    highlightPulse = pickerHighlightPulse.value,
                                    columns = gridColumns,
                                )
                            }
                        }
                        ActionPickerTab.SHORTCUTS -> {
                            LazyColumn(
                                state = shortcutsListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .miuixPagerListScroll(),
                                contentPadding = pageContentPadding,
                                overscrollEffect = null,
                            ) {
                                actionPickerShortcutItems(
                                    appsByPackage = appsByPackage,
                                    searchQuery = searchQuery,
                                    current = current,
                                    onSelect = safeSelect,
                                    activityShortcuts = activityShortcuts,
                                    onOpenMyShortcuts = onOpenMyShortcuts,
                                    onOpenPresetShortcuts = onOpenPresetShortcuts,
                                    onBrowseActivityShortcut = onOpenPickApp,
                                    filtered = filteredShortcuts,
                                    loading = loadedCatalog.loading,
                                    scanProgress = loadedCatalog.scanProgress,
                                    onCreateHostClick = { host ->
                                        pendingCreateHost = host
                                        runCatching { createLauncher.launch(host.createIntent()) }
                                            .onFailure { pendingCreateHost = null }
                                    },
                                    shortcutRowContent = { group, shortcut, segmentIndex, segmentCount ->
                                        ActionPickerShortcutRow(
                                            shortcut = shortcut,
                                            packageName = group.app.packageName,
                                            segmentIndex = segmentIndex,
                                            segmentCount = segmentCount,
                                            current = current,
                                            onSelect = safeSelect,
                                            highlightPulse = pickerHighlightPulse.value,
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            },
        )

        OpenLinkActionDialog(
            show = openLinkConfigVisible,
            initialUrl = openLinkInitial.first,
            initialLabel = openLinkInitial.second,
            onDismissRequest = { openLinkConfigVisible = false },
            onConfirm = { url, label ->
                pendingOpenLink = GestureAction.OpenLink(url = url, label = label)
                openLinkConfigVisible = false
            },
            onDismissFinished = {
                pendingOpenLink?.let { safeSelect(it) }
                pendingOpenLink = null
            },
        )

        com.slideindex.app.inject.InjectTextPickDialog(
            show = injectPickVisible,
            onDismissRequest = { injectPickVisible = false },
            onPickPanel = {
                injectPickVisible = false
                safeSelect(GestureAction.InjectText())
            },
            onPickEntry = { entry ->
                injectPickVisible = false
                safeSelect(GestureAction.InjectText(entry.id))
            },
        )

        CompositeActionPickDialog(
            show = compositePickVisible,
            onDismissRequest = { compositePickVisible = false },
            onPick = { preset ->
                pendingComposite = preset
                compositePickVisible = false
            },
            onDismissFinished = {
                pendingComposite?.let { safeSelect(GestureAction.CompositeRef(it.id)) }
                pendingComposite = null
            },
        )

        // 对话框常驻组合，只由 show 驱动，关闭时才有退出动画。
        com.slideindex.app.ui.gesturepicker.WidgetPanelPagePickDialog(
            show = widgetPanelPickVisible,
            pages = widgetPanelPages,
            selectedPageId = (current as? GestureAction.WidgetPopupOverlay)?.panelId,
            onDismissRequest = { widgetPanelPickVisible = false },
            onPick = { page ->
                widgetPanelPickVisible = false
                safeSelect(GestureAction.WidgetPopupOverlay(page.id.toString()))
            },
        )

        pendingLaunchApp?.let { app ->
            val currentLaunchApp = current as? GestureAction.LaunchApp
            GestureLaunchWindowModeDialog(
                app = app,
                initialMode = currentLaunchApp
                    ?.takeIf { it.packageName == app.packageName && it.cloneUserId == app.cloneUserId }
                    ?.windowMode
                    ?: LaunchWindowMode.FOLLOW_GLOBAL,
                onDismiss = { pendingLaunchApp = null },
                onConfirm = { mode ->
                    pendingLaunchApp = null
                    safeSelect(GestureAction.LaunchApp(app.packageName, mode, app.cloneUserId))
                },
            )
        }

        MacroPickDialog(
            show = macroPickVisible,
            onDismissRequest = { macroPickVisible = false },
            onPick = { macro ->
                macroPickVisible = false
                safeSelect(GestureAction.RunMacro(macro.id))
            },
            // 已经绑着某条宏时，把它标出来（换宏时不用自己在列表里找）。
            selectedMacroId = (current as? GestureAction.RunMacro)?.macroId,
        )

        // 「晃动菜单」：先选一个已建好的菜单，再回填成带 menuId 的动作。
        // 常驻组合，只由 show 驱动；点「晃动菜单」本身不直接选中，必须经过这里，
        // 否则菜单 id 一直是空的，晃动时 ShakeMenuRuntime 会以「没有菜单」直接退出。
        ShakeMenuPickDialog(
            show = shakeMenuPickVisible,
            menus = appSettings.shakeGestureSettings.menus,
            selectedMenuId = (current as? GestureAction.OpenShakeMenu)?.menuId,
            onDismissRequest = { shakeMenuPickVisible = false },
            onPick = { menu ->
                shakeMenuPickVisible = false
                // 回填的是带 id 的动作，safeSelect 会走 else 分支落盘，不会再把弹窗弹回来。
                safeSelect(GestureAction.OpenShakeMenu(menu.id))
            },
        )

        // 对话框常驻组合，只由 show 驱动，关闭时才有退出动画。
        XiaomiMiniWindowConfigDialog(
            show = xiaomiMiniWindowConfigVisible,
            initialPosition = (current as? GestureAction.XiaomiMiniWindow)?.position
                ?: com.slideindex.app.gesture.XiaomiMiniWindowPosition.RIGHT_TOP,
            onDismissRequest = { xiaomiMiniWindowConfigVisible = false },
            onConfirm = { position ->
                xiaomiMiniWindowConfigVisible = false
                safeSelect(GestureAction.XiaomiMiniWindow(position))
            },
        )

    }
}
