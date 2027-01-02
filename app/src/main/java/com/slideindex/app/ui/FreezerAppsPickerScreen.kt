package com.slideindex.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.data.AppInfo
import com.slideindex.app.freezer.FreezerListOperations
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.overlay.CloneAppsIndex
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixGlassSegmentedTabRow
import com.slideindex.app.ui.miuix.MiuixScaffoldTabRowBottomContent
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.util.TaskManagerUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「管理应用」的默认视图：**冰箱内**。
 *
 * 原先默认是「全部」（174 个应用里 173 个和冰箱无关），用户进来是为了挑成员，
 * 第一屏却全是无关应用。四个 Tab 也砍成两个：「已冻结 / 已暂停 / 使用中」的分法
 * 在「冰箱内」这个视图里已经由每行的状态文案回答了，不需要再占一整行宽度。
 */
private enum class FreezerPickerFilter {
    IN_LIST,
    ALL,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FreezerAppsPickerScreen(
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    /**
     * 资源必须走 LocalResources：`LocalContext.current.getString()` 不会随 Configuration
     * （语言 / 深色 / 字体缩放）失效，Compose lint 会直接判 ERROR（LocalContextGetResourceValueCall）。
     * context 仍然保留给状态查询与对话框使用。
     */
    val resources = LocalResources.current
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = settingsRepository.readSnapshot()
    )
    val appRepository = rememberAppRepository()
    var allApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var listFilter by remember { mutableStateOf(FreezerPickerFilter.IN_LIST) }
    var privilegedAccessGranted by remember { mutableStateOf<Boolean?>(null) }
    // 冻结 / 暂停中的成员不能直接移出（会在系统里留一个没人管的停用应用），
    // 所以点「×」先弹确认，问一句要不要恢复后再移出。
    var pendingRemove by remember { mutableStateOf<AppInfo?>(null) }
    val scope = rememberCoroutineScope()
    val frozenLabel = stringResource(R.string.freezer_status_frozen)
    val pausedLabel = stringResource(R.string.freezer_status_paused)
    val activeLabel = stringResource(R.string.freezer_status_active)

    /**
     * 候选列表 = 启动器应用 + 分身条目。
     *
     * 分身与主实例同包名、同图标，只差 cloneUserId 与标签后缀；不把分身列出来，
     * 就等于「分身永远进不了冰箱」，那是我们要消掉的特例。
     */
    suspend fun loadPickerApps(): List<AppInfo> {
        val base = appRepository.loadFreezerApps(force = true)
        val clones = CloneAppsIndex.enrich(base) { label, kind ->
            resources.getString(CloneAppsIndex.labelRes(kind), label)
        }.filter { it.isClone }
        android.util.Log.i("FreezerPicker", "apps base=${base.size} clones=${clones.size}")
        return base + clones
    }

    fun reloadApps() {
        scope.launch {
            isLoading = true
            allApps = withContext(Dispatchers.IO) {
                loadPickerApps()
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        privilegedAccessGranted = withContext(Dispatchers.IO) {
            TaskManagerUtil.hasPrivilegedAccess()
        }
        allApps = withContext(Dispatchers.IO) {
            loadPickerApps()
        }
        isLoading = false
    }

    val memberPackages = settings.freezerAppPackages

    // 「显示系统应用」只管**候选**，不该把已经是成员的系统应用藏起来：
    // 关掉它以后「冰箱内」会少算这些人，用户看着 1 个、实际冻着 3 个，而且在这个页面里再也找不到它们。
    val searchFilteredApps = remember(allApps, searchQuery, settings.freezerShowSystemApps, memberPackages) {
        val query = searchQuery.trim().lowercase()
        allApps
            .filter {
                settings.freezerShowSystemApps || !it.isSystem || FreezerOperations.keyOf(it) in memberPackages
            }
            .filter { app ->
                query.isBlank() ||
                    app.label.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true) ||
                    app.pinyinKey.contains(query)
            }
    }

    // 两个 Tab 的计数都取**搜索过滤之后**的数字：与列表同源，不会出现「Tab 显示 5、列表只有 1 个」的错位。
    val inListCount = remember(searchFilteredApps, memberPackages) {
        searchFilteredApps.count { FreezerOperations.keyOf(it) in memberPackages }
    }
    val allCount = searchFilteredApps.size

    val displayedApps = remember(searchFilteredApps, memberPackages, listFilter) {
        searchFilteredApps
            .filter { app -> listFilter == FreezerPickerFilter.ALL || FreezerOperations.keyOf(app) in memberPackages }
            .sortedWith(
                compareByDescending<AppInfo> { FreezerOperations.keyOf(it) in memberPackages }
                    .thenBy { it.pinyinKey }
            )
    }

    val filterTabs = listOf(
        stringResource(R.string.freezer_tab_in_list_count, inListCount),
        stringResource(R.string.freezer_tab_all_count, allCount),
    )
    val permissionBannerText = stringResource(R.string.freezer_permission_banner)
    val selectedFilterTabIndex = when (listFilter) {
        FreezerPickerFilter.IN_LIST -> 0
        FreezerPickerFilter.ALL -> 1
    }
    val pagerState = rememberPagerState(initialPage = selectedFilterTabIndex, pageCount = { 2 })
    LaunchedEffect(pagerState.settledPage) {
        listFilter = if (pagerState.settledPage == 0) FreezerPickerFilter.IN_LIST else FreezerPickerFilter.ALL
    }
    val loadingText = stringResource(R.string.loading)
    val noAppsText = stringResource(R.string.no_apps)
    val emptyInListText = stringResource(R.string.freezer_list_empty_in_list)
    val addToListDesc = stringResource(R.string.freezer_add_to_list)
    val unfreezeAndRemoveDesc = stringResource(R.string.freezer_unfreeze_and_remove)
    val unpauseAndRemoveDesc = stringResource(R.string.freezer_unpause_and_remove)
    val removeFromListDesc = stringResource(R.string.freezer_remove_from_list)

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.freezer_manage_apps),
        pageHint = stringResource(R.string.freezer_picker_hint),
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onBack = onBack,
        extraActions = {
            IconButton(onClick = onOpenSettings) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Settings.at(430f),
                    contentDescription = stringResource(R.string.freezer_settings_title),
                    tint = MiuixTheme.colorScheme.onBackground,
                )
            }
        },
        extraBottomContent = {
            MiuixScaffoldTabRowBottomContent {
                MiuixGlassSegmentedTabRow(
                    tabs = filterTabs,
                    selectedTabIndex = pagerState.targetPage,
                    onTabSelected = { index ->
                        scope.launch {
                            pagerState.springAnimateToPage(index)
                        }
                    },
                )
            }
        },
    ) {
        if (privilegedAccessGranted == false) {
            settingsLazyTipCard(
                key = "freezer-picker-permission",
                text = permissionBannerText,
            )
        }
        item(key = "freezer-picker-pager") {
            val flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = PagerNavigationSpringSpec,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillParentMaxSize(),
                userScrollEnabled = true,
                verticalAlignment = Alignment.Top,
                pageSpacing = 12.dp,
                flingBehavior = flingBehavior,
                key = { it },
            ) { page ->
                val pageFilter = if (page == 0) FreezerPickerFilter.IN_LIST else FreezerPickerFilter.ALL
                val pageApps = remember(searchFilteredApps, memberPackages, pageFilter) {
                    searchFilteredApps
                        .filter { app -> pageFilter == FreezerPickerFilter.ALL || FreezerOperations.keyOf(app) in memberPackages }
                        .sortedWith(
                            compareByDescending<AppInfo> { FreezerOperations.keyOf(it) in memberPackages }
                                .thenBy { it.pinyinKey }
                        )
                }
                LazyColumn(modifier = Modifier.fillParentMaxSize()) {
                    when {
                        isLoading -> {
                            item(key = "freezer-picker-loading-$page") {
                                LoadingContent(
                                    message = loadingText,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        pageApps.isEmpty() -> {
                            item(key = "freezer-picker-empty-$page") {
                                val emptyText = when {
                                    searchQuery.isNotBlank() -> noAppsText
                                    pageFilter == FreezerPickerFilter.IN_LIST -> emptyInListText
                                    else -> noAppsText
                                }
                                Text(
                                    text = emptyText,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp)
                                )
                            }
                        }
                        else -> {
                            items(pageApps.size, key = { "$page-${FreezerOperations.keyOf(pageApps[it])}" }) { index ->
                                val app = pageApps[index]
                                val inList = FreezerOperations.keyOf(app) in memberPackages
                                val state = FreezerOperations.stateOf(context, app)
                                val subtitle = when {
                                    !inList -> app.packageName
                                    state.isFrozen -> frozenLabel
                                    state.isPaused -> pausedLabel
                                    else -> activeLabel
                                }
                                AppPackageListRow(
                                    entry = AppPackageEntry.Installed(app),
                                    segmentIndex = index,
                                    segmentCount = pageApps.size,
                                    actionIcon = if (inList) Icons.Default.Close else Icons.Default.Add,
                                    actionDescription = when {
                                        !inList -> addToListDesc
                                        state.isFrozen -> unfreezeAndRemoveDesc
                                        state.isPaused -> unpauseAndRemoveDesc
                                        else -> removeFromListDesc
                                    },
                                    missingIcon = Icons.Default.TouchApp,
                                    subtitle = subtitle,
                                    onAction = {
                                        if (!inList) {
                                            scope.launch { settingsRepository.addFreezerApp(FreezerOperations.keyOf(app)) }
                                        } else if (state.isActive) {
                                            scope.launch {
                                                FreezerListOperations.removeFromList(
                                                    context = context,
                                                    settingsRepository = settingsRepository,
                                                    target = FreezerOperations.targetOf(app),
                                                    appRepository = appRepository
                                                )
                                            }
                                        } else {
                                            pendingRemove = app
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 常驻组合 + show 驱动（以前包在 `pendingRemove?.let {}` 里，关闭时直接离开组合）。
    val removeTarget = pendingRemove
    val removeFrozen = removeTarget?.let { FreezerOperations.stateOf(context, it).isFrozen } == true
    MiuixConfirmDialog(
        show = removeTarget != null,
        onDismissRequest = { pendingRemove = null },
        title = removeTarget?.label.orEmpty(),
        message = stringResource(
            if (removeFrozen) R.string.freezer_remove_frozen_confirm
            else R.string.freezer_remove_paused_confirm
        ),
        confirmText = stringResource(
            if (removeFrozen) R.string.freezer_unfreeze_and_remove
            else R.string.freezer_unpause_and_remove
        ),
        onConfirm = {
            removeTarget?.let { app ->
                scope.launch {
                    if (FreezerListOperations.restoreAndRemoveFromList(
                            context = context,
                            settingsRepository = settingsRepository,
                            target = FreezerOperations.targetOf(app),
                            appRepository = appRepository
                        )
                    ) {
                        reloadApps()
                    }
                }
            }
        },
    )
}
