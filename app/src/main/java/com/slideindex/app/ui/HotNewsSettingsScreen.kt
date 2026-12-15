package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSettingsFab
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSegmentedRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.StatusPill
import com.slideindex.app.ui.settings.components.StatusTone
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.widget.component.HotNewsFavicon
import com.slideindex.app.widget.component.HotNewsPrefs
import com.slideindex.app.widget.component.HotNewsRepository
import com.slideindex.app.widget.component.HotNewsSources
import com.slideindex.app.widget.component.HotSource
import com.slideindex.app.widget.component.HotSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 数据源行的 lazy key 前缀；拖拽回调里靠它把 item key 还原成 sourceId。 */
private const val SourceItemKeyPrefix = "hot-news-source-"

/**
 * 「热点资讯 · 数据源」设置页（Miuix 风格，对齐参考应用的同名页面）。
 *
 * 页面区域 → 组件映射（AGENTS 5.3）：
 * | 区域 | 组件 | 理由 |
 * | --- | --- | --- |
 * | 页面滚动区 | `SettingsScreenScaffold(body = …)` | 页面主体本身就是 LazyColumn，只保留一层滚动（miuix 示例 / Mishka 同款）；body 自己吃 `innerPadding` 与 FAB inset |
 * | 数据源列表（可拖拽排序） | 每源一张 `CardSegment` + `ReorderableItem` / `longPressDraggableHandle` | 行内要同时放「28dp 源图标 + 名称 + 两枚徽标 + 开关 + 三横线手柄」，`BasicComponent` 的字符串槽位放不下徽标；独立卡让拖动整卡跟手，卡间距 12dp；行内两行（标题+徽标 / meta），上下内边距 12dp |
 * | 自定义源 | 同上（独立 `CardSegment`，右侧删除按钮） | 紧跟在内置源后，不再单独起「自定义源」段标题 |
 * | 页面与更新 | `groupedCardItems` + `SettingSegmentedRow` / `MiuixNavigationRow` | 行内控制型行（分段控件）与跳转型行（标准箭头 + 非空 summary） |
 * | 添加自定义 RSS / 聚合实例地址 | `MiuixFormDialog` | 弹窗表单自带内边距，内部不再叠 12dp（AGENTS 5.2 / 5.7） |
 *
 * 数据全部读写 [HotNewsPrefs]（`hot_news_prefs`，已登记进设置备份表）；拖拽顺序松手才落盘。
 */
@Composable
fun HotNewsSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var enabledCount by remember { mutableIntStateOf(HotNewsPrefs.enabledSources(context).size) }
    var addCustomTrigger by remember { mutableIntStateOf(0) }
    val addCustomTitle = stringResource(R.string.hot_news_add_custom_title)
    val subtitle = stringResource(
        R.string.hot_news_sources_subtitle,
        enabledCount,
        HotNewsSources.ALL.size,
    )
    // body 自己就是唯一滚动区：顶栏折叠要跟同一条列表状态，底部要让开 FAB。
    val listState = rememberLazyListState()

    SettingsScreenScaffold(
        title = stringResource(R.string.hot_news_sources_title),
        onBack = onBack,
        listState = listState,
        floatingActionButton = {
            MiuixSettingsFab(
                onClick = { addCustomTrigger++ },
                icon = Icons.Default.Add,
                contentDescription = addCustomTitle,
            )
        },
        body = { innerPadding ->
            HotNewsSettingsBody(
                modifier = Modifier.fillMaxSize(),
                listState = listState,
                subtitle = subtitle,
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp + MiuixSettingsFabInset,
                ),
                addCustomTrigger = addCustomTrigger,
                // 「组件样式」属于组件详情页（那里有实时预览），数据源页不再重复。
                showWidgetStyle = false,
                onSettingChanged = {
                    enabledCount = HotNewsPrefs.enabledSources(context).size
                },
            )
        },
    )
}

@Composable
fun HotNewsSettingsBody(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 24.dp),
    /**
     * 列表滚动状态。数据源页把 body 当唯一滚动区时，需要把同一条状态交给 Scaffold，
     * 顶栏折叠 / 玻璃材质才跟得上（见 `MiuixSettingsScreenScaffold` 的 body 槽）。
     */
    listState: LazyListState = rememberLazyListState(),
    /** 页面级说明（数据源页的「全部数据源（已启用 N/M）· 拖动排序」）；作为列表首项滚动。 */
    subtitle: String? = null,
    addCustomTrigger: Int = 0,
    /** false = 不渲染源列表 / 自定义源（微件组件详情页只留组件级设置 + 一个入口行）。 */
    showSources: Boolean = true,
    /** false = 不渲染「组件样式」（数据源页不重复组件外观设置）。 */
    showWidgetStyle: Boolean = true,
    /** false = 不渲染「聚合实例」（属数据源配置，只在数据源页）。 */
    showAggregate: Boolean = true,
    /** 非空时在列表底部渲染「数据源管理」行，点击跳数据源页。 */
    onOpenDataSources: (() -> Unit)? = null,
    /** 非空时在列表底部渲染「打开热点资讯」行（组件详情页使用）。 */
    onOpenHotNews: (() -> Unit)? = null,
    onSettingChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val allIds = remember { HotNewsSources.ALL.map { it.id } }

    var enabledIds by remember { mutableStateOf(HotNewsPrefs.enabledSources(context).toSet()) }
    var sourceOrder by remember {
        val enabled = HotNewsPrefs.enabledSources(context)
        mutableStateOf(enabled + allIds.filterNot { id -> id in enabled })
    }
    var openInApp by remember { mutableStateOf(HotNewsPrefs.openInApp(context)) }
    var widgetStyle by remember { mutableStateOf(HotNewsPrefs.widgetStyle(context)) }
    var refreshMinutes by remember { mutableStateOf(HotNewsPrefs.refreshMinutes(context)) }
    var aggregateBases by remember { mutableStateOf(HotNewsPrefs.aggregateBases(context)) }
    var customSources by remember { mutableStateOf(HotNewsPrefs.customSources(context)) }

    // 每源缓存摘要（条数 + 保存时间）：只读磁盘缓存、不联网，用于行内 meta。
    var sourceSummaries by remember { mutableStateOf<Map<String, Pair<Int, Long>>>(emptyMap()) }
    var summariesRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(summariesRevision) {
        val repository = HotNewsRepository(context)
        sourceSummaries = withContext(Dispatchers.IO) {
            HotNewsSources.ALL.mapNotNull { source ->
                repository.cachedSummary(source.id)?.let { source.id to it }
            }.toMap()
        }
    }

    // 拖动期间只改本地副本，松手才写 prefs（AGENTS 7.4）。
    var dragOrder by remember { mutableStateOf<List<String>?>(null) }
    val displayOrder = dragOrder ?: sourceOrder

    fun persistSourceOrder(order: List<String>, enabled: Set<String>) {
        HotNewsPrefs.setEnabledSources(context, order.filter { id -> id in enabled })
        onSettingChanged()
    }

    fun setSourceEnabled(sourceId: String, enabled: Boolean) {
        val next = if (enabled) enabledIds + sourceId else enabledIds - sourceId
        if (next.isEmpty()) {
            // prefs 把「空列表」当作「全部启用」，留一个源才能表达"只剩一个"。
            Toast.makeText(
                context,
                resources.getString(R.string.hot_news_keep_one_source),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        enabledIds = next
        persistSourceOrder(sourceOrder, next)
    }

    // prefs 不是 Compose 状态：回到本页时按磁盘重读一遍（AGENTS 5.5）。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val enabled = HotNewsPrefs.enabledSources(context)
                enabledIds = enabled.toSet()
                sourceOrder = enabled + allIds.filterNot { id -> id in enabled }
                openInApp = HotNewsPrefs.openInApp(context)
                widgetStyle = HotNewsPrefs.widgetStyle(context)
                refreshMinutes = HotNewsPrefs.refreshMinutes(context)
                aggregateBases = HotNewsPrefs.aggregateBases(context)
                customSources = HotNewsPrefs.customSources(context)
                summariesRevision++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ------------------------------------------------ 弹窗状态

    var showAddCustomDialog by remember { mutableStateOf(false) }
    var feedUrl by remember { mutableStateOf("") }
    var feedName by remember { mutableStateOf("") }
    var feedChecking by remember { mutableStateOf(false) }
    var feedError by remember { mutableStateOf<String?>(null) }

    var showAggregateDialog by remember { mutableStateOf(false) }
    var aggregateDraft by remember { mutableStateOf("") }

    LaunchedEffect(addCustomTrigger) {
        if (addCustomTrigger > 0) {
            feedError = null
            showAddCustomDialog = true
        }
    }

    // ------------------------------------------------ 拖拽排序

    val reorderState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val fromId = (from.key as? String)?.removePrefix(SourceItemKeyPrefix)
        val toId = (to.key as? String)?.removePrefix(SourceItemKeyPrefix)
        val current = dragOrder ?: return@rememberReorderableLazyListState
        if (fromId != null && toId != null) {
            val fromIndex = current.indexOf(fromId)
            val toIndex = current.indexOf(toId)
            if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
                dragOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            }
        }
    }

    // ------------------------------------------------ 文案

    val pageSectionTitle = stringResource(R.string.hot_news_page_section)
    val openModeTitle = stringResource(R.string.hot_news_open_mode_title)
    val openModeSubtitle = stringResource(R.string.hot_news_open_mode_subtitle)
    val openInAppLabel = stringResource(R.string.hot_news_open_mode_in_app)
    val openInBrowserLabel = stringResource(R.string.hot_news_open_mode_browser)
    val widgetStyleTitle = stringResource(R.string.hot_news_widget_style_title)
    val widgetStyleSubtitle = stringResource(R.string.hot_news_widget_style_subtitle)
    val widgetStyleDiffuse = stringResource(R.string.hot_news_widget_style_diffuse)
    val widgetStyleMinimal = stringResource(R.string.hot_news_widget_style_minimal)
    val refreshTitle = stringResource(R.string.hot_news_refresh_title)
    val refreshSubtitle = stringResource(R.string.hot_news_refresh_subtitle)
    val aggregateTitle = stringResource(R.string.hot_news_aggregate_title)
    val aggregateDefaultLabel = stringResource(R.string.hot_news_aggregate_default)
    val addCustomTitle = stringResource(R.string.hot_news_add_custom_title)
    val feedUrlLabel = stringResource(R.string.hot_news_add_custom_feed_label)
    val feedNameLabel = stringResource(R.string.hot_news_add_custom_name_label)
    val addCustomHint = stringResource(R.string.hot_news_add_custom_hint)
    val feedCheckingLabel = stringResource(R.string.hot_news_add_custom_checking)
    val aggregateDialogHint = stringResource(R.string.hot_news_aggregate_dialog_hint)

    val refreshOptions = remember { listOf(5, 10, 15, 30) }
    val refreshLabels = listOf(
        stringResource(R.string.hot_news_refresh_minutes, 5),
        stringResource(R.string.hot_news_refresh_minutes, 10),
        stringResource(R.string.hot_news_refresh_minutes, 15),
        stringResource(R.string.hot_news_refresh_minutes, 30),
    )

    val aggregateSummary = if (aggregateBases.size == 1 &&
        aggregateBases.first() == HotNewsRepository.DEFAULT_AGGREGATE_BASE
    ) {
        aggregateDefaultLabel
    } else {
        val first = aggregateBases.firstOrNull().orEmpty()
        if (aggregateBases.size > 1) {
            stringResource(R.string.hot_news_aggregate_more, first, aggregateBases.size)
        } else {
            first
        }
    }

    // ------------------------------------------------ 页面

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        if (subtitle != null) {
            settingsLazyHint(key = "hot-news-subtitle", text = subtitle)
        }
        if (showSources) {
            // 数据源（可拖拽排序）：每源一张独立卡，12dp 卡间距。
            displayOrder.forEach { sourceId ->
                val source = HotNewsSources.byId(sourceId)
                val itemKey = SourceItemKeyPrefix + sourceId
                item(key = itemKey) {
                    ReorderableItem(state = reorderState, key = itemKey) { _ ->
                        val haptic = LocalHapticFeedback.current
                        HotNewsSourceRow(
                            source = source,
                            enabled = sourceId in enabledIds,
                            cached = sourceSummaries[sourceId],
                            onEnabledChange = { enabled -> setSourceEnabled(sourceId, enabled) },
                            dragHandleModifier = Modifier.longPressDraggableHandle(
                                onDragStarted = {
                                    dragOrder = displayOrder.toList()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                    val committed = dragOrder
                                    dragOrder = null
                                    if (committed != null && committed != sourceOrder) {
                                        sourceOrder = committed
                                        persistSourceOrder(committed, enabledIds)
                                    }
                                },
                            ),
                        )
                    }
                }
            }

            // 自定义源：紧跟在内置源后面，每源一张独立卡，不再单独起「自定义源」段（对齐参考应用）。
            customSources.forEach { custom ->
                item(key = "custom-${custom.id}") {
                    HotNewsCustomSourceRow(
                        custom = custom,
                        onDelete = {
                            HotNewsPrefs.removeCustomSource(context, custom.id)
                            customSources = HotNewsPrefs.customSources(context)
                        },
                    )
                }
            }
        }

        // 页面与更新
        settingsLazySmallTitle(key = "hot-news-page-title", title = pageSectionTitle)
        groupedCardItems(
            keyPrefix = "hot-news-page-settings",
            items = buildList {
                if (showWidgetStyle) {
                    add(
                        settingsCardScopeItem("hot-news-widget-style") {
                            SettingSegmentedRow(
                                title = stringResource(R.string.hot_news_widget_style_title),
                                subtitle = widgetStyleSubtitle,
                                items = listOf(HotNewsPrefs.WIDGET_STYLE_DIFFUSE, HotNewsPrefs.WIDGET_STYLE_MINIMAL),
                                selected = widgetStyle,
                                labels = listOf(widgetStyleDiffuse, widgetStyleMinimal),
                                onSelect = { style ->
                                    widgetStyle = style
                                    HotNewsPrefs.setWidgetStyle(context, style)
                                    onSettingChanged()
                                },
                            )
                        },
                    )
                }
                add(
                    settingsCardScopeItem("hot-news-open-mode") {
                        SettingSegmentedRow(
                            title = stringResource(R.string.hot_news_open_mode_title),
                            subtitle = openModeSubtitle,
                            items = listOf(true, false),
                            selected = openInApp,
                            labels = listOf(openInAppLabel, openInBrowserLabel),
                            onSelect = { inApp ->
                                openInApp = inApp
                                HotNewsPrefs.setOpenInApp(context, inApp)
                                onSettingChanged()
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("hot-news-refresh-interval") {
                        SettingSegmentedRow(
                            title = stringResource(R.string.hot_news_refresh_title),
                            subtitle = refreshSubtitle,
                            items = refreshOptions,
                            selected = refreshMinutes,
                            labels = refreshLabels,
                            onSelect = { minutes ->
                                refreshMinutes = minutes
                                HotNewsPrefs.setRefreshMinutes(context, minutes)
                                onSettingChanged()
                            },
                        )
                    },
                )
                if (showAggregate) {
                    add(
                        settingsCardScopeItem("hot-news-aggregate") {
                            MiuixNavigationRow(
                                title = stringResource(R.string.hot_news_aggregate_title),
                                summary = aggregateSummary,
                                onClick = {
                                    aggregateDraft = aggregateBases.joinToString("\n")
                                    showAggregateDialog = true
                                },
                            )
                        },
                    )
                }
            },
        )

        // 组件详情页的入口：打开完整资讯页。
        if (onOpenHotNews != null) {
            groupedCardItems(
                keyPrefix = "hot-news-open-full",
                items = listOf(
                    settingsCardScopeItem("hot-news-open-full") {
                        BuiltinComponentHotNewsOpenRow(onOpenHotNews)
                    },
                ),
            )
        }

        // 组件详情页的入口：只留一行，真正的源管理在数据源页（带 + 添加 / 拖拽排序）。
        if (onOpenDataSources != null) {
            groupedCardItems(
                keyPrefix = "hot-news-data-sources",
                items = listOf(
                    settingsCardScopeItem("hot-news-data-sources") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Article", contentDescription = label, mirrored = true) },
                            title = stringResource(R.string.hot_news_sources_title),
                            subtitle = stringResource(
                                R.string.hot_news_sources_enabled_count,
                                enabledIds.size,
                            ),
                            onClick = onOpenDataSources,
                        )
                    },
                ),
            )
        }
    }

    // ------------------------------------------------ 弹窗

    MiuixFormDialog(
        show = showAddCustomDialog,
        onDismissRequest = {
            showAddCustomDialog = false
            feedChecking = false
        },
        title = addCustomTitle,
        confirmEnabled = !feedChecking && feedUrl.isNotBlank(),
        // 校验通过才由回调自己关窗，失败时留在弹窗里显示原因。
        dismissOnConfirm = false,
        onConfirm = {
            val url = feedUrl.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                feedError = resources.getString(R.string.hot_news_add_custom_invalid_url)
            } else {
                feedChecking = true
                feedError = null
                scope.launch {
                    // 先按 RSS 源抓一次，确认能解析出条目再落盘。
                    val probe = HotSource(
                        id = "custom_probe",
                        name = feedName.ifBlank { url },
                        kind = HotSourceKind.RSS,
                        endpoint = url,
                    )
                    val result = runCatching {
                        HotNewsRepository(context).load(probe, ttlMs = 0L, force = true)
                    }.getOrElse { error ->
                        HotNewsRepository.LoadResult(
                            items = emptyList(),
                            fromCache = false,
                            fetchedAt = 0L,
                            error = error.message ?: error.javaClass.simpleName,
                        )
                    }
                    feedChecking = false
                    if (result.error != null || result.items.isEmpty()) {
                        val detail = result.error
                            ?: resources.getString(R.string.hot_news_add_custom_empty_feed)
                        feedError = resources.getString(R.string.hot_news_add_custom_failed, detail)
                    } else {
                        HotNewsPrefs.addCustomSource(context, url, feedName)
                        customSources = HotNewsPrefs.customSources(context)
                        feedUrl = ""
                        feedName = ""
                        showAddCustomDialog = false
                    }
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MiuixLabeledTextField(
                value = feedUrl,
                onValueChange = {
                    feedUrl = it
                    feedError = null
                },
                label = feedUrlLabel,
                singleLine = true,
            )
            MiuixLabeledTextField(
                value = feedName,
                onValueChange = { feedName = it },
                label = feedNameLabel,
                singleLine = true,
            )
            if (feedChecking) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    MiuixText(
                        text = feedCheckingLabel,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            val errorText = feedError
            MiuixText(
                text = errorText ?: addCustomHint,
                style = MiuixTheme.textStyles.footnote2,
                color = if (errorText != null) {
                    MiuixTheme.colorScheme.error
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
            )
        }
    }

    MiuixFormDialog(
        show = showAggregateDialog,
        onDismissRequest = { showAggregateDialog = false },
        title = aggregateTitle,
        onConfirm = {
            HotNewsPrefs.setAggregateBases(context, aggregateDraft)
            aggregateBases = HotNewsPrefs.aggregateBases(context)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MiuixLabeledTextField(
                value = aggregateDraft,
                onValueChange = { aggregateDraft = it },
                label = aggregateTitle,
                singleLine = false,
                minLines = 4,
                maxLines = 8,
            )
            MiuixText(
                text = aggregateDialogHint,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 数据源单行：最左 28dp 源图标（favicon，失败/未知源回退首字圆牌）、名称 + 两枚徽标、
 * 右侧开关、最右三横线拖拽手柄。
 *
 * 每个源一张独立卡（含 12dp 卡间距）；行内两行：标题 + 徽标（同行）、meta（条数 · 更新时间）。
 * 横向 16dp / 纵向 12dp 内边距 → 卡高约 66dp（对齐参考应用）。
 */
@Composable
private fun HotNewsSourceRow(
    source: HotSource,
    enabled: Boolean,
    cached: Pair<Int, Long>?,
    onEnabledChange: (Boolean) -> Unit,
    dragHandleModifier: Modifier,
) {
    CardSegment(
        // 每个源一张独立卡（对齐参考应用）：不再拼成一张长卡，卡间距 12dp。
        isFirst = true,
        isLast = true,
        outerBottomPadding = 12.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 横向沿用 InsideMargin 的 16dp，纵向压到 12dp（卡高 88dp → 66dp）。
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HotNewsSourceFavicon(sourceId = source.id, label = source.name)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiuixText(
                        text = source.name,
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(text = source.kind.label, tone = StatusTone.Neutral)
                    Spacer(Modifier.width(6.dp))
                    StatusPill(
                        text = stringResource(source.categoryLabelRes()),
                        tone = StatusTone.Neutral,
                    )
                }
                Spacer(Modifier.height(4.dp))
                MiuixText(
                    text = sourceRowMeta(enabled = enabled, cached = cached),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
            Box(
                modifier = dragHandleModifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                // 三横线（参考应用同款）；「Menu」只是形状，语义由 contentDescription 兜底。
                SymbolsIcon(
                    name = "Menu",
                    size = 22.dp,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    contentDescription = stringResource(R.string.hot_news_drag_handle),
                )
            }
        }
    }
}

/** 行内 meta：未启用 / 等待刷新 / `N 条 · X 分钟前更新`（全部来自磁盘缓存，不联网）。 */
@Composable
private fun sourceRowMeta(enabled: Boolean, cached: Pair<Int, Long>?): String {
    if (!enabled) return stringResource(R.string.hot_news_source_disabled)
    if (cached == null) return stringResource(R.string.hot_news_source_pending)
    val (count, savedAt) = cached
    val elapsedMs = (System.currentTimeMillis() - savedAt).coerceAtLeast(0L)
    val timeText = when {
        elapsedMs < 60_000L -> stringResource(R.string.hot_news_update_just_now)
        elapsedMs < 3_600_000L -> {
            val minutes = (elapsedMs / 60_000L).toInt()
            pluralStringResource(R.plurals.hot_news_update_minutes, minutes, minutes)
        }
        elapsedMs < 86_400_000L -> {
            val hours = (elapsedMs / 3_600_000L).toInt()
            pluralStringResource(R.plurals.hot_news_update_hours, hours, hours)
        }
        else -> {
            val days = (elapsedMs / 86_400_000L).toInt()
            pluralStringResource(R.plurals.hot_news_update_days, days, days)
        }
    }
    return pluralStringResource(R.plurals.hot_news_card_subtitle_with_count, count, timeText, count)
}

/**
 * 自定义源一行：与内置源同款独立卡，右侧换成删除按钮。
 */
@Composable
private fun HotNewsCustomSourceRow(
    custom: HotNewsPrefs.CustomSource,
    onDelete: () -> Unit,
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        outerBottomPadding = 12.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HotNewsSourceFavicon(sourceId = custom.id, label = custom.name)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                MiuixText(
                    text = custom.name,
                    style = MiuixTheme.textStyles.title4,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                MiuixText(
                    text = custom.url,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(
                        R.string.hot_news_custom_delete,
                        custom.name,
                    ),
                    tint = MiuixTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * 行首源图标：28dp 圆角方块，对齐参考应用的同名页面。
 *
 * 能拿到 favicon 就用 [HotNewsFavicon]（内存 LRU → `cacheDir` 磁盘缓存 → 站点 favicon，
 * 单次请求 5s 超时）；host 走它内部的 id → 域名映射，未知 id（自定义 RSS）得到 null，
 * 直接回退首字圆牌。圆牌底色按 [HotNewsFavicon.fallbackColor] 的 id 哈希取色，同一源
 * 任何时候都是同一个颜色；两处都固定 28dp，避免「图标 / 圆牌」切换时行高跳动。
 */
@Composable
private fun HotNewsSourceFavicon(sourceId: String, label: String) {
    val context = LocalContext.current
    val host = HotNewsFavicon.hostFor(sourceId)
    // 先读内存缓存：命中时首帧就出图，不会「先圆牌再闪成图标」。
    val icon by produceState<ImageBitmap?>(
        initialValue = HotNewsFavicon.peek(sourceId),
        key1 = sourceId,
    ) {
        if (value == null && host != null) {
            value = HotNewsFavicon.load(context, sourceId, host)
        }
    }
    val loaded = icon
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(HotNewsFavicon.fallbackColor(sourceId)),
            contentAlignment = Alignment.Center,
        ) {
            MiuixText(
                text = label.trim().take(1).ifBlank { "·" },
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

/** 第二枚徽标的简化分类：热榜 / 资讯 / 社区。 */
private fun HotSource.categoryLabelRes(): Int = when (id) {
    "github", "juejin", "v2ex", "xueqiu", "hupu", "tieba" -> R.string.hot_news_category_community
    "ithome", "sspai", "ifanr", "geekpark", "leiphone", "solidot" -> R.string.hot_news_category_news
    else -> R.string.hot_news_category_hot
}
