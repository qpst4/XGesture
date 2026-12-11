package com.slideindex.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.settings.TopAppBarBlurStyle
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.LocalTopAppBarBlurStyle
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import com.slideindex.app.ui.miuix.MiuixNavigationBackHandler
import com.slideindex.app.ui.miuix.TopLayer
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.horizontalCutoutPadding
import com.slideindex.app.ui.miuix.rememberMiuixBlurBackdrop
import com.slideindex.app.widget.component.HotItem
import com.slideindex.app.widget.component.HotNewsDetailActivity
import com.slideindex.app.widget.component.HotNewsPrefs
import com.slideindex.app.widget.component.HotNewsRepository
import com.slideindex.app.widget.component.HotNewsSourceIcon
import com.slideindex.app.widget.component.HotRankBadge
import com.slideindex.app.widget.component.rememberHotSourceAccentColor
import com.slideindex.app.widget.component.HotNewsSources
import com.slideindex.app.widget.component.HotSource
import com.slideindex.app.widget.component.HotSourceKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.FloatingToolbar
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「热点资讯」App 内榜单页（对齐参考应用「一墨」的资讯页）。
 *
 * 页面区域 → 组件 → 理由（AGENTS 5.3）：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 顶栏 | `Scaffold` + miuix `GlassTopAppBar`（大标题 + 玻璃材质） | 列表内容经 `innerPadding` 滚到栏下；大标题随当前列表收起，栏材质随 `canScrollBackward` 浮起 |
 * | 榜单分页 | `HorizontalPager` + 每页一个 `LazyColumn` | 左右滑动切源；每页保留列表虚拟化 |
 * | 当前源的一张卡 | `groupedCardItems` / `CardSegment` | 卡头 + 每行拆成独立 lazy item，视觉上仍是一张连续卡片（AGENTS 5.1） |
 * | 卡头 | 源 favicon + 名称 + 类型徽标 + 「刚刚更新 / N 分钟前更新」+ 刷新 / 排序 | 排序菜单只改当前页展示，不改数据层 |
 * | 排序 | `MiuixGlassDropdownMenu`（默认原序 / 热度降序 / 时间降序） | 玻璃浮层，替换 material3 `DropdownMenu` |
 * | 行 | `Row`（序号 / 两行标题 / 来源·热度 / 收藏心） | 行样式沿用改造前；长按弹四动作玻璃菜单 |
 * | 底部一条 | `Box(BottomCenter)` + `Row`：`FloatingToolbar`（源 chip + 收藏）+ 48dp 圆形玻璃搜索按钮 | 两者同一行、等高；搜索入口独立于工具栏 |
 * | 搜索态 | 底栏换成「输入框 + 取消」，列表区显示跨源分组结果 | 复用原搜索逻辑（300ms 防抖、并发 4、内存缓存优先） |
 *
 * 数据：`HotNewsRepository`（磁盘缓存兜底）+ 页内 `mutableStateMapOf` 内存缓存；进入页面时
 * 预取「当前页 ± 1」，切页直接命中内存缓存，不闪「加载中」。
 */
@Composable
fun HotNewsScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val repository = remember(context) {
        HotNewsRepository(context, HotNewsPrefs.aggregateBases(context))
    }
    val scope = rememberCoroutineScope()

    var tabs by remember { mutableStateOf(buildHotTabs(context)) }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    // sourceId → 已加载结果，即 SWR 的 stale 副本：切页 / 切源都不清空。
    // 这里有数据就立即渲染旧数据再后台刷新；查不到才代表「从未加载过」，此时才显示骨架。
    val results = remember { mutableStateMapOf<String, HotNewsRepository.LoadResult>() }
    var favorites by remember { mutableStateOf(HotNewsPrefs.favorites(context)) }
    val favoriteIds = remember(favorites) { favorites.map { it.id }.toSet() }

    // 卡片副标题的「最近一次成功加载」基准：sourceId → load() 成功完成的时刻。
    // 不用 LoadResult.fetchedAt（那是磁盘缓存的写入时间），否则会退回「缓存内容」口径。
    val fetchedAtBySource = remember { mutableStateMapOf<String, Long>() }

    // 长按条目菜单：target 保留到退场动画结束，expanded 单独控制开关与关闭。
    var menuTarget by remember { mutableStateOf<HotItem?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    // 只有用户点刷新时才 force：预取邻页仍然走 TTL，避免滑动把全部源都刷一遍。
    var forcedSourceId by remember { mutableStateOf<String?>(null) }

    // 搜索态：跨启用源的分组结果 / 加载 / 失败，以及搜索自己的强制刷新信号。
    var searchGroups by remember { mutableStateOf<List<HotNewsSearchGroup>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchRefreshTick by remember { mutableIntStateOf(0) }
    var searchForce by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val trimmedQuery = query.trim()

    // 顶栏玻璃材质要采样页面内容：内容层挂 backdrop，顶栏据此浮起。
    val backdrop = rememberMiuixBlurBackdrop()
    // 每个源保留自己的列表状态（翻页 / 左右切换后位置不互相串），顶栏按当前页判断是否滚到栏下。
    val pageListStates = remember { mutableMapOf<String, LazyListState>() }
    // 每个源另保留一份顶栏折叠状态：大标题跟着自己的列表展开 / 收起，切页时不串状态。
    val pageBarStates = remember { mutableMapOf<String, TopAppBarState>() }
    val searchBarState = remember { TopAppBarState(-Float.MAX_VALUE, 0f, 0f) }
    val searchListState = rememberLazyListState()
    val currentTabId = tabs.getOrNull(pagerState.currentPage)?.id
    val visibleListState = if (searchOpen) {
        searchListState
    } else {
        currentTabId?.let { id -> pageListStates.getOrPut(id) { LazyListState() } }
    }
    val contentUnderBar by remember(visibleListState) {
        derivedStateOf { visibleListState?.canScrollBackward == true }
    }
    // 顶栏大标题的折叠状态跟随当前列表：搜索态用搜索列表的，榜单态用当前 tab 的。
    val topBarState = if (searchOpen) {
        searchBarState
    } else {
        currentTabId?.let { id ->
            pageBarStates.getOrPut(id) { TopAppBarState(-Float.MAX_VALUE, 0f, 0f) }
        } ?: searchBarState
    }
    val topBarScrollBehavior = MiuixScrollBehavior(state = topBarState)

    // 从设置页改完源开关 / 收藏后回来：重建 tab，收藏页立即刷新。
    LifecycleResumeEffect(Unit) {
        tabs = buildHotTabs(context)
        favorites = HotNewsPrefs.favorites(context)
        onPauseOrDispose { }
    }

    // tab 数量可能因设置页关源而变少；把翻页位置收回到合法区间。
    LaunchedEffect(tabs.size) {
        if (tabs.isNotEmpty() && pagerState.currentPage > tabs.lastIndex) {
            pagerState.scrollToPage(tabs.lastIndex)
        }
    }

    val currentPage = pagerState.currentPage
    // 当前页 ± 1 预取，全部按 stale-while-revalidate 走：
    // - 已有旧结果：切到该源立即渲染旧数据（results 不清空），同时后台 load(force = false) 刷新，
    //   拿到新结果后再覆盖；刷新期间不显示加载态。
    // - 没有旧结果：才算「从未加载过」，页面显示骨架，等这次请求回来。
    // 请求跑在页面级 scope 而不是 LaunchedEffect 里：快速切页取消 effect 不会丢掉在途结果，
    // 切回来不会又退回骨架；同一个源同时只跑一个请求，避免来回滑页把同一源打成并发。
    val inFlightSources = remember { mutableSetOf<String>() }
    LaunchedEffect(currentPage, tabs, refreshTick) {
        val forceId = forcedSourceId
        forcedSourceId = null
        val ttlMs = HotNewsPrefs.refreshMinutes(context) * 60_000L
        val indices = listOf(currentPage - 1, currentPage, currentPage + 1)
            .filter { it in tabs.indices }
        indices.forEach { index ->
            val source = tabs[index].source ?: return@forEach
            if (!inFlightSources.add(source.id)) return@forEach
            val force = source.id == forceId
            scope.launch {
                try {
                    val previous = results[source.id]
                    val loaded = runCatching { repository.load(source, ttlMs, force) }.getOrNull()
                        ?: return@launch
                    // 刷新失败且一条都没拿到时保留旧数据：一次网络抖动不该把已有列表清空。
                    val keepStale = previous != null && loaded.items.isEmpty() && loaded.error != null
                    if (!keepStale) {
                        results[source.id] = loaded
                        // 每次 load() 成功完成都刷新副标题的时间基准；失败时保留上一次成功时间。
                        if (loaded.error == null) {
                            fetchedAtBySource[source.id] = System.currentTimeMillis()
                        }
                    }
                } finally {
                    inFlightSources.remove(source.id)
                }
            }
        }
        if (forceId != null) {
            // 刷新收藏页时没有 source，这里统一从 prefs 重新读一次，保证心形状态不滞后。
            favorites = HotNewsPrefs.favorites(context)
        }
    }

    // 搜索：300ms 防抖后跨全部启用源并行拉取（每批 4 个），内存缓存优先，逐批刷新分组。
    // tabs 也作为 key：从设置页改完源开关回来，搜索分组要跟着重建。
    LaunchedEffect(searchOpen, trimmedQuery, searchRefreshTick, tabs) {
        if (!searchOpen || trimmedQuery.isEmpty()) {
            searchGroups = emptyList()
            searchLoading = false
            searchError = null
            searchForce = false
            return@LaunchedEffect
        }
        searchLoading = true
        searchError = null
        searchGroups = emptyList()
        delay(SEARCH_DEBOUNCE_MS)
        val force = searchForce
        searchForce = false
        val ttlMs = HotNewsPrefs.refreshMinutes(context) * 60_000L
        val now = System.currentTimeMillis()
        val sources = tabs.mapNotNull { it.source }
        val matched = LinkedHashMap<String, List<HotItem>>()
        var failure: String? = null
        for (chunk in sources.chunked(SEARCH_CONCURRENCY)) {
            val batch = coroutineScope {
                chunk.map { source ->
                    async {
                        val cached = results[source.id]
                        val loaded = if (!force && cached != null && now - cached.fetchedAt <= ttlMs) {
                            cached
                        } else {
                            repository.load(source, ttlMs, force).also { loadedResult ->
                                results[source.id] = loadedResult
                                // 搜索触发的 load() 也会刷新卡片副标题的时间基准。
                                if (loadedResult.error == null) {
                                    fetchedAtBySource[source.id] = System.currentTimeMillis()
                                }
                            }
                        }
                        if (failure == null && loaded.items.isEmpty() && loaded.error != null) {
                            failure = resources.getString(
                                R.string.hot_news_source_error,
                                source.name,
                                loaded.error.orEmpty(),
                            )
                        }
                        source.id to loaded.items.filter { item ->
                            item.title.contains(trimmedQuery, ignoreCase = true) ||
                                item.sourceName.contains(trimmedQuery, ignoreCase = true)
                        }
                    }
                }.awaitAll()
            }
            batch.forEach { (sourceId, hits) ->
                if (hits.isNotEmpty()) matched[sourceId] = hits
            }
            searchGroups = searchGroupsInTabOrder(tabs, matched)
        }
        searchError = failure
        searchLoading = false
    }

    val onToggleFavorite: (HotItem) -> Unit = { item ->
        HotNewsPrefs.toggleFavorite(context, item)
        favorites = HotNewsPrefs.favorites(context)
    }

    val onOpenItem: (HotItem) -> Unit = { item ->
        runCatching {
            val intent = if (HotNewsPrefs.openInApp(context)) {
                HotNewsDetailActivity.intent(context, item)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(item.url))
            }
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    // 长按条目的四动作菜单：收藏（已收藏则取消）/ 浏览器打开 / 复制链接 / 分享。
    // 锚点用长按点的窗口坐标（不是整行矩形），菜单会跟随手指位置，不再固定贴右边缘。
    val onItemLongPress: (HotItem, Offset) -> Unit = { item, position ->
        menuTarget = item
        val gapPx = with(density) { 8.dp.toPx() }
        menuAnchor = Rect(
            left = position.x,
            top = position.y + gapPx,
            right = position.x + 1f,
            bottom = position.y + gapPx + 1f,
        )
        menuExpanded = true
    }
    val onOpenInBrowser: (HotItem) -> Unit = { item -> openHotNewsInBrowser(context, item) }
    val onCopyLink: (HotItem) -> Unit = { item -> copyHotNewsLink(context, item) }
    val onShareLink: (HotItem) -> Unit = { item -> shareHotNewsLink(context, item) }

    val onRefresh: () -> Unit = {
        if (searchOpen && query.isNotBlank()) {
            searchForce = true
            searchRefreshTick += 1
        } else {
            val source = tabs.getOrNull(pagerState.currentPage)?.source
            forcedSourceId = source?.id
            refreshTick += 1
            if (source == null) favorites = HotNewsPrefs.favorites(context)
        }
    }

    val closeSearch: () -> Unit = {
        searchOpen = false
        query = ""
        searchGroups = emptyList()
        searchLoading = false
        searchError = null
        keyboard?.hide()
        focusManager.clearFocus()
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            val barTitle = stringResource(
                if (searchOpen) R.string.hot_news_search_title else R.string.hot_news_title,
            )
            GlassTopAppBar(
                title = barTitle,
                isContentScrolled = contentUnderBar,
                largeTitle = barTitle,
                modifier = Modifier.fillMaxWidth(),
                // 玻璃顶栏内部已处理 systemBars.top（statusBarsPadding），这里再补 4dp；
                // 宽屏侧栏的起始缩进也补上，标题与内容卡左缘对齐。
                contentModifier = Modifier
                    .mainNavStartInset(LocalMainNavContentStartInset.current)
                    .padding(top = 4.dp),
                // 大标题随当前列表滚动展开 / 收起；宽屏保持紧凑标题（与全 App 顶栏一致）。
                expandable = !mainAppPrefersWideContentLayout(),
                scrollBehavior = topBarScrollBehavior,
                // 与统一顶栏封装同口径：只在开启渐进模糊且背板可用时启用。
                progressiveBlur = LocalTopAppBarBlurStyle.current == TopAppBarBlurStyle.PROGRESSIVE &&
                    backdrop != null,
                backdrop = backdrop,
                bandOverhang = 0.dp,
                navigationIcon = {
                    GlassIconButton(
                        onClick = { if (searchOpen) closeSearch() else onBack() },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                actions = {
                    // 搜索态右侧不显示设置：设置与搜索无关。刷新入口下放到每张卡片的卡头。
                    if (!searchOpen) {
                        GlassIconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.hot_news_settings_action),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                // layerBackdrop 必须在 cutout padding 之前，否则录制的图层会被缩窄。
                .then(backdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                .horizontalCutoutPadding(),
        ) {
            Crossfade(
                targetState = searchOpen,
                animationSpec = tween(200),
                label = "HotNewsContentMode",
                modifier = Modifier.fillMaxSize(),
            ) { isSearching ->
                if (isSearching) {
                    HotNewsSearchResults(
                        query = query,
                        groups = searchGroups,
                        loading = searchLoading,
                        error = searchError,
                        favoriteIds = favoriteIds,
                        listState = searchListState,
                        barState = searchBarState,
                        topPadding = innerPadding.calculateTopPadding(),
                        bottomPadding = innerPadding.calculateBottomPadding() + HotNewsSearchBottomInset,
                        onOpenItem = onOpenItem,
                        onItemLongPress = onItemLongPress,
                        onToggleFavorite = onToggleFavorite,
                        onRetry = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                        pageNestedScrollConnection = PagerDefaults.pageNestedScrollConnection(
                            pagerState,
                            Orientation.Horizontal,
                        ),
                    ) { page ->
                        val tab = tabs.getOrNull(page) ?: return@HorizontalPager
                        val pageBarState = pageBarStates.getOrPut(tab.id) {
                            TopAppBarState(-Float.MAX_VALUE, 0f, 0f)
                        }
                        HotNewsPage(
                            tab = tab,
                            result = tab.source?.let { results[it.id] },
                            fetchedAt = tab.source?.let { fetchedAtBySource[it.id] },
                            barState = pageBarState,
                            favorites = favorites,
                            favoriteIds = favoriteIds,
                            listState = pageListStates.getOrPut(tab.id) { LazyListState() },
                            contentPadding = PaddingValues(
                                top = innerPadding.calculateTopPadding(),
                                bottom = innerPadding.calculateBottomPadding() + HotNewsPageBottomInset,
                            ),
                            onOpenItem = onOpenItem,
                            onItemLongPress = onItemLongPress,
                            onToggleFavorite = onToggleFavorite,
                            onRetry = onRefresh,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                AnimatedVisibility(
                    visible = !searchOpen,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    HotNewsBottomBar(
                        tabs = tabs,
                        selectedIndex = pagerState.currentPage,
                        onSelect = { index ->
                            if (index in tabs.indices && index != pagerState.currentPage) {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                        },
                        onSearch = { searchOpen = true },
                    )
                }
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 2 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 3 },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    HotNewsSearchBar(
                        query = query,
                        focusRequester = focusRequester,
                        onQueryChange = { query = it },
                        onClearQuery = { query = "" },
                        onCancel = closeSearch,
                    )
                }
            }
        }
    }

    // 长按菜单：玻璃浮层挂到 TopLayer，能盖住顶栏 / 底栏；target 保留到退场动画结束。
    // 锚点取长按点（见 onItemLongPress），按手指所在半屏决定向左 / 右展开，不再固定贴右边缘。
    val menuItem = menuTarget
    if (menuItem != null) {
        val favorited = menuItem.id in favoriteIds
        val menuBackdrop = LocalMiuixPageBackdrop.current ?: LocalMiuixScreenBackdrop.current
        val windowWidthPx = LocalWindowInfo.current.containerSize.width
        TopLayer {
            GlassPopup(
                show = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                anchorBounds = menuAnchor,
                backdrop = menuBackdrop,
                horizontalAlignment = if (menuAnchor.center.x <= windowWidthPx / 2f) {
                    Alignment.Start
                } else {
                    Alignment.End
                },
            ) {
                GlassPopupItem(
                    text = stringResource(
                        if (favorited) R.string.hot_news_unfavorite else R.string.hot_news_favorite,
                    ),
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite(menuItem)
                    },
                )
                GlassPopupItem(
                    text = stringResource(R.string.hot_news_open_mode_browser),
                    onClick = {
                        menuExpanded = false
                        onOpenInBrowser(menuItem)
                    },
                )
                GlassPopupItem(
                    text = stringResource(R.string.hot_news_copy_link),
                    onClick = {
                        menuExpanded = false
                        onCopyLink(menuItem)
                    },
                )
                GlassPopupItem(
                    text = stringResource(R.string.hot_news_detail_share),
                    onClick = {
                        menuExpanded = false
                        onShareLink(menuItem)
                    },
                )
            }
        }
    }

    // 搜索态按系统返回只收起搜索，不退页面；走 miuix 的导航返回分发链，避免吞掉预测性返回。
    MiuixNavigationBackHandler(enabled = searchOpen, onBack = closeSearch)
}

/**
 * 底部一条：`Box(BottomCenter)` 里放一行——[FloatingToolbar]（源 chip + 收藏）与 48dp 圆形玻璃搜索按钮
 * 同一行、垂直居中、等高；左右外距 16dp，距手势条 12dp。
 */
@Composable
private fun HotNewsBottomBar(
    tabs: List<HotTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HotToolbarHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HotNewsToolbar(
                tabs = tabs,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                modifier = Modifier.weight(1f),
            )
            HotNewsSearchButton(onClick = onSearch)
        }
    }
}

/** 底部 Miuix [FloatingToolbar]：只放「源 chip + 收藏」，与搜索按钮同一行等高。 */
@Composable
private fun HotNewsToolbar(
    tabs: List<HotTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chipListState = rememberLazyListState()
    LaunchedEffect(selectedIndex, tabs.size) {
        if (selectedIndex in tabs.indices) {
            chipListState.animateScrollToItem(selectedIndex)
        }
    }
    FloatingToolbar(
        modifier = modifier,
        color = MiuixTheme.colorScheme.surfaceContainer,
        // 内容区高 48dp，24dp 圆角正好是正胶囊，与右侧 48dp 圆形搜索按钮对齐。
        cornerRadius = 24.dp,
        outSidePadding = PaddingValues(0.dp),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HotToolbarHeight)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                state = chipListState,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
                    HotTabChip(
                        tab = tab,
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
                    )
                }
            }
        }
    }
}

/** 独立于工具栏的圆形玻璃搜索按钮：48dp，与工具栏等高。 */
@Composable
private fun HotNewsSearchButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassIconButton(
        onClick = onClick,
        modifier = modifier.size(HotToolbarHeight),
        size = HotToolbarHeight,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = stringResource(R.string.hot_news_search_toggle),
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp),
        )
    }
}

/** 单个源 chip：小图标 + 名称；选中 = 浅色填色胶囊，未选中透明。 */
@Composable
private fun HotTabChip(
    tab: HotTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val foreground = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Row(
        modifier = Modifier
            .height(HotTabChipHeight)
            .clip(CircleShape)
            .background(
                if (selected) {
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    Color.Transparent
                },
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tab.favorite) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(16.dp),
            )
        } else {
            HotNewsSourceIcon(sourceId = tab.id, label = tab.label, size = 18.dp)
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = tab.label,
            color = foreground,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * 一页榜单：上半部是「一张卡」的卡头，下面每行拆成独立 lazy item（[groupedCardItems]），
 * 视觉上仍是一张连续卡片。收藏页复用同一套结构（[tab].favorite 时数据源换成收藏列表）。
 */
@Composable
private fun HotNewsPage(
    tab: HotTab,
    result: HotNewsRepository.LoadResult?,
    fetchedAt: Long?,
    barState: TopAppBarState,
    favorites: List<HotItem>,
    favoriteIds: Set<String>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpenItem: (HotItem) -> Unit,
    onItemLongPress: (HotItem, Offset) -> Unit,
    onToggleFavorite: (HotItem) -> Unit,
    onRetry: () -> Unit,
) {
    val allItems = if (tab.favorite) favorites else result?.items.orEmpty()
    var sortIndex by rememberSaveable(tab.id) { mutableStateOf(0) }
    val sort = HotNewsSort.entries[sortIndex.coerceIn(0, HotNewsSort.entries.lastIndex)]
    val publishedAt = if (tab.favorite) emptyMap() else result?.publishedAt.orEmpty()
    // 副标题时间基准：优先 load() 成功时刻；首次加载失败但有磁盘缓存时退回缓存写入时间。
    val lastLoadedAt = fetchedAt ?: result?.fetchedAt ?: 0L
    val items = remember(allItems, sort, publishedAt) {
        sortHotItems(allItems, sort, publishedAt)
    }
    // 大标题的折叠由这个列表的 nestedScroll 驱动；状态按 tab 存在页面级 map 里，切页不串。
    val barScrollBehavior = MiuixScrollBehavior(state = barState)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(barScrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
    ) {
        val cardItems = buildList {
            add(
                CardItem(key = "header") {
                    // 相对时间每半分钟自增一次：只有卡头随 clock 重组，列表行不受影响。
                    val now by produceState(System.currentTimeMillis()) {
                        while (true) {
                            delay(HOT_NEWS_SUBTITLE_TICK_MS)
                            value = System.currentTimeMillis()
                        }
                    }
                    HotNewsCardHeader(
                        sourceId = tab.id,
                        label = tab.label,
                        badge = if (tab.favorite) {
                            stringResource(R.string.hot_news_favorite_badge)
                        } else {
                            tab.source?.kind?.label.orEmpty()
                        },
                        subtitle = hotNewsCardSubtitle(
                            tab = tab,
                            result = result,
                            count = items.size,
                            lastLoadedAt = lastLoadedAt,
                            now = now,
                        ),
                        favorite = tab.favorite,
                        trailing = {
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.hot_news_refresh_current),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            HotNewsSortButton(
                                sort = sort,
                                onSortChange = { sortIndex = it.ordinal },
                            )
                        },
                    )
                },
            )
            if (items.isEmpty()) {
                add(
                    CardItem(key = "state") {
                        HotNewsStateContent(
                            // result 只在「该源从未加载过」时为 null：已加载结果常驻 results，
                            // 切源命中旧数据不进入加载态。
                            loading = !tab.favorite && result == null,
                            error = if (tab.favorite) null else result?.error,
                            message = if (tab.favorite) {
                                stringResource(R.string.hot_news_empty_favorites)
                            } else {
                                stringResource(R.string.hot_news_empty_items)
                            },
                            onRetry = onRetry,
                        )
                    },
                )
            } else {
                items.forEachIndexed { index, item ->
                    add(
                        CardItem(key = item.id) {
                            val accentColor = if (tab.favorite) {
                                null
                            } else {
                                rememberHotSourceAccentColor(tab.source?.id)
                            }
                            HotNewsRow(
                                item = item,
                                accentColor = accentColor,
                                favorite = item.id in favoriteIds,
                                showDivider = index != items.lastIndex,
                                onClick = { onOpenItem(item) },
                                onLongClick = { position -> onItemLongPress(item, position) },
                                onToggleFavorite = { onToggleFavorite(item) },
                            )
                        },
                    )
                }
            }
        }
        groupedCardItems(
            keyPrefix = "hot-page-${tab.id}",
            items = cardItems,
            outerTopPadding = 8.dp,
        )
    }
}

/** 卡头：源 favicon + 名称 + 类型徽标 + 副标题；右侧刷新 / 排序。 */
@Composable
private fun HotNewsCardHeader(
    sourceId: String,
    label: String,
    badge: String,
    subtitle: String,
    favorite: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (favorite) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            } else {
                HotNewsSourceIcon(sourceId = sourceId, label = label, size = 24.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(2.dp))
                trailing()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp)
                .height(0.5.dp)
                .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f)),
        )
    }
}

/** 排序按钮：点开玻璃三选一（默认原序 / 热度降序 / 时间降序），只影响当前页展示顺序。 */
@Composable
private fun HotNewsSortButton(
    sort: HotNewsSort,
    onSortChange: (HotNewsSort) -> Unit,
) {
    val labels = HotNewsSort.entries.map { stringResource(it.labelRes) }
    val entry = remember(sort, labels) {
        DropdownEntry(
            items = HotNewsSort.entries.mapIndexed { index, mode ->
                DropdownItem(
                    text = labels[index],
                    selected = mode == sort,
                    onClick = { onSortChange(mode) },
                )
            },
        )
    }
    MiuixGlassDropdownMenu(entry = entry) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(R.string.hot_news_sort_menu),
                tint = if (sort == HotNewsSort.DEFAULT) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    MiuixTheme.colorScheme.primary
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 单条榜单行：序号（前三高亮）+ 两行标题 + 来源·热度 + 收藏心。行样式与改造前一致。 */
@Composable
private fun HotNewsRow(
    item: HotItem,
    accentColor: Color?,
    favorite: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onLongClick: (Offset) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    // 长按菜单的锚点：整行在窗口中的矩形 + 手势按下点（行内坐标）。
    // 只在点击回调里读，不参与重组。
    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    var pressPosition by remember { mutableStateOf(Offset.Zero) }
    val subtitle = listOfNotNull(
        item.sourceName.takeIf { it.isNotBlank() },
        item.hotText?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { rowBounds = it.boundsInWindow() }
                // 记录按下点但不消费事件：点击 / 长按仍由 combinedClickable 负责。
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressPosition = down.position
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { onLongClick(rowBounds.topLeft + pressPosition) },
                )
                .padding(start = 16.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HotRankBadge(
                rank = item.rank,
                accentColor = accentColor,
                isDark = isSystemInDarkTheme(),
                fallbackAccent = MiuixTheme.colorScheme.primary,
                normalBackground = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                normalContent = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                size = 20.dp,
                fontSize = 11.sp,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = subtitle,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(
                        if (favorite) R.string.hot_news_unfavorite else R.string.hot_news_favorite,
                    ),
                    tint = if (favorite) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                )
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp)
                    .height(0.5.dp)
                    .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f)),
            )
        }
    }
}

/** 空 / 加载 / 错误三态共用内容；外层由卡片段（卡内或独立整卡）负责背景。 */
@Composable
private fun HotNewsStateContent(
    loading: Boolean,
    error: String?,
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            loading -> CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MiuixTheme.colorScheme.primary,
            )

            error != null -> {
                Text(
                    text = stringResource(R.string.hot_news_load_failed, error),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                MiuixTextButton(
                    text = stringResource(R.string.hot_news_retry),
                    onClick = onRetry,
                )
            }

            else -> Text(
                text = message,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 搜索态底栏：输入框 + 取消；只占底栏区域，列表结果在它上方滚动。 */
@Composable
private fun HotNewsSearchBar(
    query: String,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.surface)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HotNewsSearchField(
                query = query,
                focusRequester = focusRequester,
                onQueryChange = onQueryChange,
                onClear = onClearQuery,
                modifier = Modifier.weight(1f),
            )
            MiuixTextButton(
                text = stringResource(R.string.hot_news_search_cancel),
                onClick = onCancel,
            )
        }
    }
}

/** 搜索输入框：进入搜索即聚焦并拉起键盘。 */
@Composable
private fun HotNewsSearchField(
    query: String,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            singleLine = true,
            textStyle = MiuixTheme.textStyles.body1.copy(color = MiuixTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hot_news_search_hint),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.hot_news_search_clear),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** 搜索态结果：每个命中源一张卡（卡头 + 行），按 tab 顺序渐进刷新。 */
@Composable
private fun HotNewsSearchResults(
    query: String,
    groups: List<HotNewsSearchGroup>,
    loading: Boolean,
    error: String?,
    favoriteIds: Set<String>,
    listState: LazyListState,
    barState: TopAppBarState,
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenItem: (HotItem) -> Unit,
    onItemLongPress: (HotItem, Offset) -> Unit,
    onToggleFavorite: (HotItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trimmedQuery = query.trim()
    // 搜索态的大标题也随结果列表滚动收起；状态由页面级 [searchBarState] 持有。
    val barScrollBehavior = MiuixScrollBehavior(state = barState)
    when {
        trimmedQuery.isEmpty() -> HotNewsSearchStateCard(
            loading = false,
            error = null,
            message = stringResource(R.string.hot_news_search_prompt),
            onRetry = onRetry,
            topPadding = topPadding,
            modifier = modifier,
        )

        groups.isNotEmpty() -> LazyColumn(
            state = listState,
            modifier = modifier.nestedScroll(barScrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = topPadding + 8.dp, bottom = bottomPadding),
        ) {
            groups.forEachIndexed { groupIndex, group ->
                val groupItems = buildList {
                    add(
                        CardItem(key = "header") {
                            HotNewsCardHeader(
                                sourceId = group.sourceId,
                                label = group.name,
                                badge = group.kindLabel,
                                subtitle = pluralStringResource(
                                    R.plurals.hot_news_search_count,
                                    group.items.size,
                                    group.items.size,
                                ),
                            )
                        },
                    )
                    group.items.forEachIndexed { index, item ->
                        add(
                            CardItem(key = item.id) {
                                val groupAccent = rememberHotSourceAccentColor(group.sourceId)
                                HotNewsRow(
                                    item = item,
                                    accentColor = groupAccent,
                                    favorite = item.id in favoriteIds,
                                    showDivider = index != group.items.lastIndex,
                                    onClick = { onOpenItem(item) },
                                    onLongClick = { position -> onItemLongPress(item, position) },
                                    onToggleFavorite = { onToggleFavorite(item) },
                                )
                            },
                        )
                    }
                }
                groupedCardItems(
                    keyPrefix = "hot-search-${group.sourceId}",
                    items = groupItems,
                    outerTopPadding = if (groupIndex == 0) 8.dp else 0.dp,
                )
            }
            if (loading) {
                item(key = "search-loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        loading -> HotNewsSearchStateCard(
            loading = true,
            error = null,
            message = "",
            onRetry = onRetry,
            topPadding = topPadding,
            modifier = modifier,
        )

        error != null -> HotNewsSearchStateCard(
            loading = false,
            error = error,
            message = "",
            onRetry = onRetry,
            topPadding = topPadding,
            modifier = modifier,
        )

        else -> HotNewsSearchStateCard(
            loading = false,
            error = null,
            message = stringResource(R.string.hot_news_search_empty),
            onRetry = onRetry,
            topPadding = topPadding,
            modifier = modifier,
        )
    }
}

/** 搜索态的空 / 加载 / 错误：独立一张整宽卡片（AGENTS 5.3 空状态不裸 Text 贴边）。 */
@Composable
private fun HotNewsSearchStateCard(
    loading: Boolean,
    error: String?,
    message: String,
    onRetry: () -> Unit,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = topPadding),
    ) {
        CardSegment(
            isFirst = true,
            isLast = true,
            modifier = Modifier.align(Alignment.TopCenter),
            outerTopPadding = 8.dp,
        ) {
            HotNewsStateContent(
                loading = loading,
                error = error,
                message = message,
                onRetry = onRetry,
            )
        }
    }
}

/**
 * 卡头副标题：收藏页「N 条收藏」；未加载 / 失败沿用状态文案；其余显示相对时间
 * 「刚刚更新 / N 分钟前更新 / N 小时前更新 / N 天前更新」。
 *
 * [lastLoadedAt] 是最近一次 `load()` 成功完成的时刻（不是磁盘缓存写入时间），
 * 所以「缓存内容」这类会误导的文案不再出现；[now] 由卡头自己的时钟提供，保证分钟数会走。
 */
@Composable
private fun hotNewsCardSubtitle(
    tab: HotTab,
    result: HotNewsRepository.LoadResult?,
    count: Int,
    lastLoadedAt: Long,
    now: Long,
): String = when {
    tab.favorite -> pluralStringResource(R.plurals.hot_news_card_favorites, count, count)
    result == null -> stringResource(R.string.hot_news_card_loading)
    result.error != null && count == 0 -> stringResource(R.string.hot_news_card_failed)
    else -> {
        val elapsedMs = (now - lastLoadedAt).coerceAtLeast(0L)
        val timeText = when {
            elapsedMs < HOT_NEWS_MINUTE_MS -> stringResource(R.string.hot_news_update_just_now)
            elapsedMs < HOT_NEWS_HOUR_MS -> {
                val minutes = (elapsedMs / HOT_NEWS_MINUTE_MS).toInt()
                pluralStringResource(R.plurals.hot_news_update_minutes, minutes, minutes)
            }
            elapsedMs < HOT_NEWS_DAY_MS -> {
                val hours = (elapsedMs / HOT_NEWS_HOUR_MS).toInt()
                pluralStringResource(R.plurals.hot_news_update_hours, hours, hours)
            }
            else -> {
                val days = (elapsedMs / HOT_NEWS_DAY_MS).toInt()
                pluralStringResource(R.plurals.hot_news_update_days, days, days)
            }
        }
        if (count > 0) {
            pluralStringResource(
                R.plurals.hot_news_card_subtitle_with_count, count, timeText, count,
            )
        } else {
            timeText
        }
    }
}

/** 默认排序 = 原榜序；热度 / 时间排序把缺值的条目稳定排在最后（再按原序）。 */
private fun sortHotItems(
    items: List<HotItem>,
    sort: HotNewsSort,
    publishedAt: Map<String, Long>,
): List<HotItem> = when (sort) {
    HotNewsSort.DEFAULT -> items
    HotNewsSort.HOT -> items.withIndex().sortedWith(
        compareByDescending<IndexedValue<HotItem>> { parseHotValue(it.value.hotText) != null }
            .thenByDescending { parseHotValue(it.value.hotText) ?: 0L }
            .thenBy { it.index },
    ).map { it.value }

    HotNewsSort.TIME -> items.withIndex().sortedWith(
        compareByDescending<IndexedValue<HotItem>> { publishedAt[it.value.id] != null }
            .thenByDescending { publishedAt[it.value.id] ?: 0L }
            .thenBy { it.index },
    ).map { it.value }
}

/** 热度文本里的数字：兼容 `12.3万` / `1.2w` / `10k` / 纯数字；没有数字返回 null。 */
private val HotValueRegex = Regex("""(\d+(?:\.\d+)?)\s*([万亿wWkK]?)""") // i18n-ignore

private fun parseHotValue(raw: String?): Long? {
    val text = raw?.trim()?.replace(",", "").orEmpty()
    if (text.isEmpty()) return null
    val match = HotValueRegex.find(text) ?: return null
    val base = match.groupValues[1].toDoubleOrNull() ?: return null
    return when (match.groupValues[2]) {
        "万", "w", "W" -> (base * 10_000L).toLong() // i18n-ignore
        "亿" -> (base * 100_000_000L).toLong() // i18n-ignore
        "k", "K" -> (base * 1_000L).toLong()
        else -> base.toLong()
    }
}

/** 长按菜单「浏览器打开」：与单击的外部打开同一路径；非 Activity 上下文补 NEW_TASK。 */
private fun openHotNewsInBrowser(context: Context, item: HotItem) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.url))
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

/** 长按菜单「分享」：只分享标题与链接，不附带正文。 */
private fun shareHotNewsLink(context: Context, item: HotItem) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, item.url)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.hot_news_detail_share))
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}

/** 长按菜单「复制链接」：写系统剪贴板并给一次短提示。 */
private fun copyHotNewsLink(context: Context, item: HotItem) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("hot_news", item.url))
    Toast.makeText(context, R.string.hot_news_detail_copied, Toast.LENGTH_SHORT).show()
}

/** 底部一条的内容区高度：工具栏与圆形搜索按钮共用，保证两者等高。 */
private val HotToolbarHeight = 48.dp

/** 源 chip 胶囊高度：底栏 48dp 去掉上下各 6dp 呼吸位，选中填色正好填满可用行高。 */
private val HotTabChipHeight = 36.dp

/** 列表尾部留白：悬浮底栏（48dp + 距底 12dp）+ 12dp 余量，最后一卡不会被压住。 */
private val HotNewsPageBottomInset = 72.dp

/** 搜索态结果尾部留白：搜索底栏（44dp 输入框 + 上下内边距）+ 12dp 余量。 */
private val HotNewsSearchBottomInset = 88.dp

/** 卡头相对时间的刷新间隔：半分钟足够让「刚刚更新」及时变成「N 分钟前」。 */
private const val HOT_NEWS_SUBTITLE_TICK_MS = 30_000L

private const val HOT_NEWS_MINUTE_MS = 60_000L
private const val HOT_NEWS_HOUR_MS = 60 * HOT_NEWS_MINUTE_MS
private const val HOT_NEWS_DAY_MS = 24 * HOT_NEWS_HOUR_MS

/** 搜索防抖窗口：连续输入只跑最后一次请求。 */
private const val SEARCH_DEBOUNCE_MS = 300L

/** 搜索并发上限：同一批最多同时拉 4 个源。 */
private const val SEARCH_CONCURRENCY = 4

/** 当前页展示排序：默认原序 / 热度优先 / 发布时间最新。 */
private enum class HotNewsSort(val labelRes: Int) {
    DEFAULT(R.string.hot_news_sort_default),
    HOT(R.string.hot_news_sort_hot),
    TIME(R.string.hot_news_sort_time),
}

/** 底部 tab 的一项：收藏位没有对应的远端源（[source] 为 null）。 */
private data class HotTab(
    val id: String,
    val label: String,
    val source: HotSource?,
    val favorite: Boolean = false,
)

/** 搜索态的一个源分组：组标题用 [name]，右侧显示 [items] 的「N 条」。 */
private data class HotNewsSearchGroup(
    val sourceId: String,
    val name: String,
    val kindLabel: String,
    val items: List<HotItem>,
)

private const val HOT_FAVORITES_TAB_ID = "hot_favorites"

/** 按 tab 顺序（而不是完成的先后）输出分组，保证每次渐进刷新时组的位置不跳。 */
private fun searchGroupsInTabOrder(
    tabs: List<HotTab>,
    matched: Map<String, List<HotItem>>,
): List<HotNewsSearchGroup> = tabs.mapNotNull { tab ->
    val hits = matched[tab.id]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
    HotNewsSearchGroup(
        sourceId = tab.id,
        name = tab.label,
        kindLabel = tab.source?.kind?.label.orEmpty(),
        items = hits,
    )
}

/**
 * 按用户启用顺序拼 tab：内置源（[HotNewsSources.ALL]）→ 自定义源（[HotNewsPrefs.customSources]）→
 * 「收藏」。自定义源一律按 RSS 处理：它只存了 feed 地址，没有直连解析器可用。
 */
private fun buildHotTabs(context: Context): List<HotTab> {
    val enabledIds = HotNewsPrefs.enabledSources(context)
    val builtins = enabledIds.mapNotNull { id ->
        HotNewsSources.ALL.firstOrNull { it.id == id }
    }.map { HotTab(id = it.id, label = it.name, source = it) }
    val customs = HotNewsPrefs.customSources(context).map { custom ->
        HotTab(
            id = custom.id,
            label = custom.name.ifBlank { custom.url },
            source = HotSource(custom.id, custom.name, HotSourceKind.RSS, custom.url),
        )
    }
    return builtins + customs + HotTab(
        id = HOT_FAVORITES_TAB_ID,
        label = context.getString(R.string.hot_news_favorite),
        source = null,
        favorite = true,
    )
}
