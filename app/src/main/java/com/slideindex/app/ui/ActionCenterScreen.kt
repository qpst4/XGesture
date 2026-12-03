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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixExpandableSearchBottomContent
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixListScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.picker.GestureActionCategory
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 库页「动作」格：筛选行（默认「面板与启动」）+ 六段动作卡片。
 *
 * 它是 **tab 根页**，所以用 [MiuixListScaffold] 而不是带返回箭头的设置页骨架：
 * 无返回按钮、预留底栏留白、重按 tab 回顶。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionCenterScreen(
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    onOpenActionDetail: (GestureAction) -> Unit,
    /** 顶栏 bottomContent 追加内容（库 tab 的分段条）。 */
    bottomContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf(ActionCenterFilter.PANELS) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    BottomNavReselectScrollEffect(
        reselectCount = bottomNavReselectCount,
        listState = listState,
    )

    val entries = ActionCenterCatalog.entries
    val searching = searchQuery.isNotBlank()
    val filtered = remember(entries, filter, searchQuery, context) {
        val byFilter = entries.filter { ActionCenterCatalog.matches(it, filter) }
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            byFilter
        } else {
            // 与触钮 / 启动器 / 槽位的动作选择器共用同一条命中规则，避免两个入口结果不一致。
            byFilter.filter { entry -> gestureActionMatchesSearchQuery(context, entry.sample, q) }
        }
    }
    val sections = remember(filtered) {
        ActionCenterCategoryOrder.mapNotNull { category ->
            val items = filtered.filter { it.category == category }
            if (items.isEmpty()) null else category to items
        }
    }
    // content 是 LazyListScope（非组合作用域），标题必须提前取好。
    val sectionTitles = ActionCenterCategoryOrder.associateWith { stringResource(it.titleRes) }
    val emptyText = stringResource(R.string.search_no_actions)
    val showAllText = stringResource(R.string.library_show_all_actions, entries.size)
    val filterLabels = ActionCenterFilter.entries.map { item ->
        "${stringResource(item.labelRes)} ${entries.count { ActionCenterCatalog.matches(it, item) }}"
    }
    // 面板视图只有一段，段标题和筛选文案重复，省掉。
    val showSectionHeader = !(filter == ActionCenterFilter.PANELS && sections.size == 1)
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
        title = stringResource(R.string.main_nav_library),
        modifier = Modifier.fillMaxSize(),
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
            // 顶部两行：分段（+展开的搜索框）→ 筛选条。
            // 筛选必须在顶栏里，不能放列表内：玻璃 tab 采样的是页面背板，放进被录制的列表
            // 等于采样自己，HWUI 的 RenderNode.prepareTree 会无限递归直接闪退。
            Column {
                MiuixExpandableSearchBottomContent(
                    searchExpanded = searchExpanded,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    focusRequester = searchFocusRequester,
                    extraContent = bottomContent,
                )
                if (!searching) {
                    ActionCenterFilterRow(
                        labels = filterLabels,
                        selectedIndex = filter.ordinal,
                        onSelect = { filter = ActionCenterFilter.entries[it] },
                    )
                }
            }
        },
        listState = listState,
        bottomContentPadding = 8.dp + bottomContentPadding,
    ) {
        sections.forEach { (category, items) ->
            if (showSectionHeader) {
                item(key = "action-center-section-${category.name}") {
                    SmallTitle(
                        text = sectionTitles.getValue(category),
                        modifier = Modifier.fillMaxWidth(),
                        textColor = MiuixTheme.colorScheme.primary,
                    )
                }
            }
            actionCenterCard(
                key = "action-center-card-${category.name}",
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
        // 尾部出口：默认只看面板时，必须让人知道库里有 122 个动作。
        if (!searching && filter != ActionCenterFilter.ALL) {
            groupedCardItems(
                keyPrefix = "library_show_all",
                items = listOf(
                    settingsCardScopeItem("library-show-all") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.ActionCenter, contentDescription = label) },
                            title = showAllText,
                            subtitle = stringResource(R.string.library_show_all_actions_desc),
                            onClick = { filter = ActionCenterFilter.ALL },
                        )
                    },
                ),
            )
        }
    }
}

/**
 * 筛选行：普通 pill 行。
 *
 * 只在顶栏里使用：玻璃采样的是栏级背板（录制范围不含列表），放进列表会自采样爆栈。
 */
@Composable
private fun ActionCenterFilterRow(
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            ActionCenterFilterPill(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun ActionCenterFilterPill(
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
                        ActionGridCell(
                            modifier = Modifier.weight(1f),
                            entry = entry,
                            onClick = { onOpen(entry.sample) },
                        )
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

@get:StringRes
private val ActionCenterFilter.labelRes: Int
    get() = when (this) {
        ActionCenterFilter.PANELS -> R.string.action_center_filter_panel
        ActionCenterFilter.ALL -> R.string.action_center_filter_all
        ActionCenterFilter.CONFIGURABLE -> R.string.action_center_filter_configurable
    }
