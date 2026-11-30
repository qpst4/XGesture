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
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.miuix.MiuixExpandableSearchBottomContent
import com.slideindex.app.ui.miuix.MiuixExpandableSearchIconAction
import com.slideindex.app.ui.miuix.MiuixListScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.gesturepicker.ACTION_GRID_COLUMNS
import com.slideindex.app.ui.gesturepicker.gestureActionMatchesSearchQuery
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.picker.GestureActionCategory
import com.slideindex.app.ui.settings.components.SettingGrid2Row
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 库页（底栏第三格）：启动与面板 8 项置顶 + 内置动作目录。
 *
 * 它是 **tab 根页**，所以用 [MiuixListScaffold] 而不是带返回箭头的设置页骨架：
 * 无返回按钮、预留底栏留白、重按 tab 回顶。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionCenterScreen(
    gestureActive: Boolean,
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    onOpenLayoutSettings: () -> Unit,
    onOpenQuickLauncher: () -> Unit,
    onOpenHoneycombLauncher: () -> Unit,
    onOpenRingLauncher: () -> Unit,
    onOpenHolographicLauncher: () -> Unit,
    onOpenWidgetPanel: () -> Unit,
    onOpenQuickWheel: () -> Unit,
    onOpenShellCommands: () -> Unit,
    onOpenActionDetail: (GestureAction) -> Unit,
    /** 顶栏 bottomContent 追加内容（库 tab 的分段条）。 */
    bottomContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf(ActionCenterFilter.ALL) }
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
    val launchPanelTitle = stringResource(R.string.extension_section_launch_panel)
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
            MiuixExpandableSearchBottomContent(
                searchExpanded = searchExpanded,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                focusRequester = searchFocusRequester,
                extraContent = bottomContent,
            )
        },
        listState = listState,
        bottomContentPadding = 8.dp + bottomContentPadding,
    ) {
        if (!searching) {
            // 第一段：启动与面板（保留双列卡，先给个段标题让它和下面的动作段平级）
            settingsLazySmallTitle(
                key = "library_panels_section",
                title = launchPanelTitle,
            )
            groupedCardItems(
                keyPrefix = "library_panels",
                items = buildList {
                    add(
                        settingsCardScopeItem("library-grid-index-quick") {
                            SettingGrid2Row(
                                leftIcon = { label -> Icon(HubLeadingIcons.layoutSettings(true), contentDescription = label) },
                                leftTitle = stringResource(R.string.layout_settings_entry_title),
                                leftEnabled = gestureActive,
                                onLeftClick = onOpenLayoutSettings,
                                rightIcon = { label -> Icon(HubLeadingIcons.quickLauncher(true), contentDescription = label) },
                                rightTitle = stringResource(R.string.quick_launcher_editor_title),
                                rightEnabled = gestureActive,
                                onRightClick = onOpenQuickLauncher,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("library-grid-honeycomb-ring") {
                            SettingGrid2Row(
                                leftIcon = { label -> Icon(HubLeadingIcons.honeycombLauncher(true), contentDescription = label) },
                                leftTitle = stringResource(R.string.honeycomb_launcher_editor_title),
                                leftEnabled = gestureActive,
                                onLeftClick = onOpenHoneycombLauncher,
                                rightIcon = { label -> Icon(HubLeadingIcons.ringLauncher(true), contentDescription = label) },
                                rightTitle = stringResource(R.string.fv_ring_launcher_entry_title),
                                rightEnabled = gestureActive,
                                onRightClick = onOpenRingLauncher,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("library-grid-holo-widget") {
                            SettingGrid2Row(
                                leftIcon = { label -> Icon(HubLeadingIcons.holographicLauncher(true), contentDescription = label) },
                                leftTitle = stringResource(R.string.holographic_launcher_entry_title),
                                leftEnabled = gestureActive,
                                onLeftClick = onOpenHolographicLauncher,
                                rightIcon = { label -> Icon(HubLeadingIcons.widgetPanel(true), contentDescription = label) },
                                rightTitle = stringResource(R.string.widget_panel_settings_title),
                                rightEnabled = gestureActive,
                                onRightClick = onOpenWidgetPanel,
                            )
                        }
                    )
                    add(
                        settingsCardScopeItem("library-grid-wheel-shell") {
                            SettingGrid2Row(
                                leftIcon = { label ->
                                    Icon(
                                        gestureActionTypeOutlinedIcon(GestureActionType.QUICK_WHEEL),
                                        contentDescription = label,
                                    )
                                },
                                leftTitle = stringResource(R.string.extension_quick_wheel_entry_title),
                                onLeftClick = onOpenQuickWheel,
                                rightIcon = { label -> Icon(HubLeadingIcons.shellCommand(true), contentDescription = label) },
                                rightTitle = stringResource(R.string.shell_panel_entry_title),
                                onRightClick = onOpenShellCommands,
                            )
                        }
                    )
                },
            )

            // 动作段各自带标题，这里只保留筛选条（全局作用于下面的所有动作段）。
            item(key = "library-action-filter") {
                ActionCenterFilterRow(
                    selected = filter,
                    onSelect = { filter = it },
                )
            }
        }
        sections.forEach { (category, items) ->
            item(key = "action-center-section-${category.name}") {
                SmallTitle(
                    text = sectionTitles.getValue(category),
                    modifier = Modifier.fillMaxWidth(),
                    textColor = MiuixTheme.colorScheme.primary,
                )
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
    }
}

@Composable
private fun ActionCenterFilterRow(
    selected: ActionCenterFilter,
    onSelect: (ActionCenterFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ActionCenterFilter.entries.forEach { filter ->
            ActionCenterFilterPill(
                label = stringResource(filter.labelRes),
                selected = filter == selected,
                onClick = { onSelect(filter) },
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
        ActionCenterFilter.ALL -> R.string.action_center_filter_all
        ActionCenterFilter.PANEL -> R.string.action_center_filter_panel
        ActionCenterFilter.CONFIGURABLE -> R.string.action_center_filter_configurable
    }
