package com.slideindex.app.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.gesturepicker.ACTION_GRID_COLUMNS
import com.slideindex.app.ui.gesturepicker.gestureActionMatchesSearchQuery
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.LocalMiuixContentUnderBar
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.miuixPagerListScroll
import com.slideindex.app.ui.miuix.withListContentPadding
import com.slideindex.app.ui.miuix.MiuixExpandableSearchBottomContent
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixGlassBackNavigationIcon
import com.slideindex.app.ui.miuix.MiuixCardSpacing
import com.slideindex.app.ui.miuix.MiuixListScaffold
import com.slideindex.app.ui.miuix.MiuixSectionSpacing
import com.slideindex.app.ui.miuix.MiuixSectionTitle
import com.slideindex.app.ui.picker.GestureActionCategory
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import kotlinx.coroutines.launch

/**
 * 库 → 内置动作页：筛选行（默认「面板与启动」）+ 六段动作卡片。
 *
 * 2026-12-13 起它是库 hub 下的正常子页（不再是 tab 根页）：顶栏带返回箭头，返回库 hub。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionCenterScreen(
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    onOpenActionDetail: (GestureAction) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    // 用名字保存选中项：空 tab 会被隐藏，索引会漂移。
    var selectedTabName by rememberSaveable { mutableStateOf(ActionCenterTab.PANEL.name) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    BottomNavReselectScrollEffect(
        reselectCount = bottomNavReselectCount,
        listState = listState,
    )

    // 内置动作列表保留「微件组件」：目录会按内置组件展开成多条，分组见 ActionCenterCatalog.subGroups。
    val entries = ActionCenterCatalog.entries
    val searching = searchQuery.isNotBlank()
    // 空分类不显示（例如「其他」现在没有条目），避免点进去是一片空白。
    val tabs = remember(entries) { ActionCenterTab.entries.filter { tab -> entries.any(tab::contains) } }
    val selectedTab = tabs.firstOrNull { it.name == selectedTabName } ?: tabs.first()
    val selectedTabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = selectedTabIndex,
        pageCount = { tabs.size },
    )
    val pageListStates = remember(tabs) {
        tabs.map { androidx.compose.foundation.lazy.LazyListState() }
    }
    val activeListState = if (searching) listState else (pageListStates.getOrNull(pagerState.currentPage) ?: listState)
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(pagerState.settledPage, tabs) {
        tabs.getOrNull(pagerState.settledPage)?.let { tab ->
            selectedTabName = tab.name
        }
    }
    val filtered = remember(entries, selectedTab, searchQuery, context) {
        // 搜索跨所有分类；不搜索时只看当前 tab。
        val byTab = if (searchQuery.isNotBlank()) {
            entries
        } else {
            entries.filter { selectedTab.contains(it) }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            byTab
        } else {
            // 与触钮 / 启动器 / 槽位的动作选择器共用同一条命中规则，避免两个入口结果不一致。
            byTab.filter { entry -> gestureActionMatchesSearchQuery(context, entry.sample, q) }
        }
    }
    // content 是 LazyListScope（非组合作用域），标题必须提前取好（0 = 不加标题）。
    val sections: List<Pair<Int, List<BuiltInActionEntry>>> = if (searching) {
        // 搜索：跨全部分类，按分类出小标题。
        remember(filtered, searching) {
            GestureActionCategory.entries.mapNotNull { category ->
                filtered.filter { it.category == category }
                    .takeIf { it.isNotEmpty() }
                    ?.let { category.titleRes to it }
            }
        }
    } else {
        remember(filtered, searching, selectedTab) {
            ActionCenterCatalog.subGroups(selectedTab, filtered)
        }
    }
    val emptyText = stringResource(R.string.search_no_actions)
    val tabLabels = tabs.map { tab ->
        stringResource(tab.labelRes)
    }
    // 列数：手机 4 列；宽屏自适应（与 miuix 示例的 80dp 单格同口径），不改共享的 ACTION_GRID_COLUMNS。
    val gridColumns = with(LocalConfiguration.current) {
        ((screenWidthDp - 24) / 80).coerceIn(ACTION_GRID_COLUMNS, 8)
    }

    val searchBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = searchBackState,
        isBackEnabled = searchExpanded,
        onBackCompleted = {
            if (searchQuery.isNotBlank()) searchQuery = "" else searchExpanded = false
        },
    )

    MiuixListScaffold(
        title = stringResource(R.string.extension_action_center_title),
        modifier = Modifier.fillMaxSize(),
        navigationIcon = onBack?.let { back -> { MiuixGlassBackNavigationIcon(back) } },
        actions = {
            MiuixExpandableSearchIconAction(
                expanded = searchExpanded,
                query = searchQuery,
                onExpandedChange = {
                    searchExpanded = it
                    if (!it) searchQuery = ""
                },
                onQueryChange = { searchQuery = it },
            )
        },
        bottomContent = {
            // 两行放进同一个 Column：行间用 spacedBy(12) —— 与 miuix 示例 GlassPageTabRows 一致。
            // 两层 wrapper 各自加 bottom 会把间距叠成 20+，这里只保留整块的上 6 / 下 12。
            Column(
                // 顶部这个 6dp 已经由 MiuixExpandableSearchBottomContent 提供，不再叠加，
                // 否则动作页会比快捷方式 / 应用内直达多 6dp。
                modifier = Modifier.padding(bottom = 12.dp),
                // 可滚动玻璃行自身预留了 20dp 的阴影出血（GlassTabRow.ScrollableGlassTabShadowPadding），
                // 结构上 12dp 的间距视觉上会变成 19dp；这里按视觉 12dp 反推成 4dp。
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MiuixExpandableSearchBottomContent(
                    searchExpanded = searchExpanded,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    focusRequester = searchFocusRequester,
                )
                if (!searching) {
                    ActionCenterTabRow(
                        labels = tabLabels,
                        selectedIndex = pagerState.targetPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
                        onSelect = { index ->
                            pagerScope.launch {
                                pagerState.springAnimateToPage(index)
                            }
                        },
                    )
                }
            }
        },
        listState = activeListState,
        bottomContentPadding = 8.dp + bottomContentPadding,
        body = { innerPadding ->
            val layoutDirection = LocalLayoutDirection.current
            val pageContentPadding = innerPadding.withListContentPadding(layoutDirection)
            val bottomInset = 8.dp + bottomContentPadding
            if (searching) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .miuixPagerListScroll(),
                    contentPadding = pageContentPadding,
                    overscrollEffect = null,
                ) {
                    sections.forEachIndexed { index, (titleRes, items) ->
                        if (titleRes != 0) {
                            item(key = "action-center-section-$index") {
                                MiuixSectionTitle(
                                    text = stringResource(titleRes),
                                    textColor = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                        actionCenterCard(
                            key = "action-center-card-$index",
                            entries = items,
                            columns = gridColumns,
                            onOpen = onOpenActionDetail,
                        )
                    }
                    if (sections.isEmpty()) {
                        item(key = "action-center-empty") {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp),
                            )
                        }
                    }
                    if (bottomInset > 0.dp) {
                        item(key = "action-center-search-bottom-inset") {
                            Spacer(Modifier.height(bottomInset))
                        }
                    }
                }
            } else {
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
                    key = { tabs.getOrNull(it)?.name ?: it },
                ) { page ->
                    val pageTab = tabs[page]
                    val pageListState = pageListStates[page]
                    val pageSections = remember(entries, pageTab) {
                        val pageEntries = entries.filter { pageTab.contains(it) }
                        ActionCenterCatalog.subGroups(pageTab, pageEntries)
                    }
                    LazyColumn(
                        state = pageListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .miuixPagerListScroll(),
                        contentPadding = pageContentPadding,
                        overscrollEffect = null,
                    ) {
                        pageSections.forEachIndexed { index, (titleRes, items) ->
                            if (titleRes != 0) {
                                item(key = "action-center-${pageTab.name}-section-$index") {
                                    MiuixSectionTitle(
                                        text = stringResource(titleRes),
                                        textColor = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            }
                            actionCenterCard(
                                key = "action-center-${pageTab.name}-card-$index",
                                entries = items,
                                columns = gridColumns,
                                onOpen = onOpenActionDetail,
                            )
                        }
                        if (pageSections.isEmpty()) {
                            item(key = "action-center-${pageTab.name}-empty") {
                                Text(
                                    text = emptyText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp),
                                )
                            }
                        }
                        if (bottomInset > 0.dp) {
                            item(key = "action-center-${pageTab.name}-bottom-inset") {
                                Spacer(Modifier.height(bottomInset))
                            }
                        }
                    }
                }
            }
        },
    )
}

/**
 * 筛选行：普通 pill 行。
 *
 * 只在顶栏里使用：玻璃采样的是栏级背板（录制范围不含列表），放进列表会自采样爆栈。
 */
@Composable
private fun ActionCenterTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val backdrop = LocalMiuixScreenBackdrop.current
    if (backdrop != null) {
        GlassScrollableTabRow(
            tabs = labels,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            backdrop = backdrop,
            surfaceAlpha = if (LocalMiuixContentUnderBar.current.value) 1f else 0f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            ActionCenterTabPill(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun ActionCenterTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        label = "action-center-filter-press",
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = if (selected) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurfaceContainer
            },
            maxLines = 1,
        )
    }
}

private fun LazyListScope.actionCenterCard(
    key: String,
    entries: List<BuiltInActionEntry>,
    columns: Int,
    onOpen: (GestureAction) -> Unit,
) {
    // 一段一张卡（与「选择操作类型」页同构）：整段在单个 item 内组合，行数十几到二十几，规模可控。
    item(key = key) {
        CardSegment(
            isFirst = true,
            isLast = true,
            outerHorizontalPadding = 12.dp,
            outerBottomPadding = MiuixCardSpacing.BetweenCards,
            insidePadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        ) {
            entries.chunked(columns).forEachIndexed { rowIndex, rowEntries ->
                if (rowIndex > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowEntries.forEach { entry ->
                        // 同一 type 可能展开成多条（「微件组件 · 热点资讯 / 通知聚合」），
                        // key 必须带上 componentType，否则两格会共用同一身份。
                        key(entry.key) {
                            ActionGridCell(
                                modifier = Modifier.weight(1f),
                                entry = entry,
                                onClick = { onOpen(entry.sample) },
                            )
                        }
                    }
                    repeat(columns - rowEntries.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionGridCell(
    modifier: Modifier,
    entry: BuiltInActionEntry,
    onClick: () -> Unit,
) {
    // 「微件组件」的 sample 带着自己的 componentType，标签会渲染成「微件组件 · 通知聚合」，
    // 与选择器里的展开行同一套文案。
    val label = gestureActionLabel(entry.sample)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                ActionIconSlot(action = entry.sample, sizeDp = 27)
            }
            entry.special?.let { mark ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(mark.badgeRes),
                        color = MiuixTheme.colorScheme.onPrimary,
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        maxLines = 1,
                    )
                }
            }
            if (entry.needsParams) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MiuixTheme.colorScheme.onSurfaceContainer,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(top = 5.dp, start = 2.dp, end = 2.dp),
        )
    }
}
