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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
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
import com.slideindex.app.ui.miuix.miuixGroupedRowInsets
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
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
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.BasicComponent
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
 * | 数据源列表（可拖拽排序） | `CardSegment` + `miuixGroupedRowInsets` + `ReorderableItem` / `longPressDraggableHandle` | 行内要同时放「28dp 源图标 + 名称 + 两枚徽标 + 开关 + 三横线手柄」，`BasicComponent` 的字符串槽位放不下徽标；按 AGENTS 7.2「必须保留分段信息」，首/末段圆角与 12dp 组间距交给 `CardSegment` |
 * | 自定义源 | `groupedCardItems` + `BasicComponent` | 常规设置列表项，`startAction` 放同款源图标，带删除 `endActions` |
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

    SettingsScreenScaffold(
        title = stringResource(R.string.hot_news_sources_title),
        subtitle = stringResource(
            R.string.hot_news_sources_subtitle,
            enabledCount,
            HotNewsSources.ALL.size,
        ),
        onBack = onBack,
        scrollContent = false,
        fabInset = MiuixSettingsFabInset,
        floatingActionButton = {
            MiuixSettingsFab(
                onClick = { addCustomTrigger++ },
                icon = Icons.Default.Add,
                contentDescription = addCustomTitle,
            )
        },
    ) {
        LazySettingsItem(key = "hot-news-settings-body", fillParentMaxSize = true) {
            HotNewsSettingsBody(
                modifier = Modifier.fillMaxSize(),
                addCustomTrigger = addCustomTrigger,
                onSettingChanged = {
                    enabledCount = HotNewsPrefs.enabledSources(context).size
                },
            )
        }
    }
}

@Composable
fun HotNewsSettingsBody(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 24.dp),
    addCustomTrigger: Int = 0,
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

    val listState = rememberLazyListState()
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
    val customSectionTitle = stringResource(R.string.hot_news_custom_section)
    val customEmptyHint = stringResource(R.string.hot_news_custom_empty)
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
        // 数据源（可拖拽排序）：每行一段 CardSegment，首/末段圆角 + 末段 12dp 组间距。
        displayOrder.forEachIndexed { index, sourceId ->
            val source = HotNewsSources.byId(sourceId)
            val itemKey = SourceItemKeyPrefix + sourceId
            item(key = itemKey) {
                ReorderableItem(state = reorderState, key = itemKey) { _ ->
                    val haptic = LocalHapticFeedback.current
                    HotNewsSourceRow(
                        source = source,
                        enabled = sourceId in enabledIds,
                        isFirst = index == 0,
                        isLast = index == displayOrder.lastIndex,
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

        // 自定义源（可删除）
        settingsLazySmallTitle(key = "hot-news-custom-title", title = customSectionTitle)
        if (customSources.isEmpty()) {
            settingsLazyHint(key = "hot-news-custom-empty", text = customEmptyHint)
        } else {
            groupedCardItems(
                keyPrefix = "hot-news-custom",
                items = customSources.map { custom ->
                    settingsCardScopeItem("custom-${custom.id}") {
                        BasicComponent(
                            title = custom.name,
                            summary = custom.url,
                            onClick = {},
                            startAction = {
                                HotNewsSourceFavicon(
                                    sourceId = custom.id,
                                    label = custom.name,
                                )
                            },
                            endActions = {
                                IconButton(
                                    onClick = {
                                        HotNewsPrefs.removeCustomSource(context, custom.id)
                                        customSources = HotNewsPrefs.customSources(context)
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = stringResource(
                                            R.string.hot_news_custom_delete,
                                            custom.name,
                                        ),
                                        tint = MiuixTheme.colorScheme.error,
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }

        // 页面与更新
        settingsLazySmallTitle(key = "hot-news-page-title", title = pageSectionTitle)
        groupedCardItems(
            keyPrefix = "hot-news-page-settings",
            items = listOf(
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
            ),
        )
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
 * 分段信息（首/末段圆角、12dp 组间距）由 [CardSegment] 提供；行内边距统一走
 * [miuixGroupedRowInsets]（= `BasicComponentDefaults.InsideMargin`），不手写横向 padding。
 */
@Composable
private fun HotNewsSourceRow(
    source: HotSource,
    enabled: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    dragHandleModifier: Modifier,
) {
    CardSegment(
        isFirst = isFirst,
        isLast = isLast,
        // 组间距 12dp 只由最后一段负责，避免与下一个段标题叠成 20dp+（AGENTS 7.3）。
        outerBottomPadding = if (isLast) 12.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .miuixGroupedRowInsets()
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HotNewsSourceFavicon(sourceId = source.id, label = source.name)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                MiuixText(
                    text = source.name,
                    style = MiuixTheme.textStyles.title4,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(text = source.kind.label, tone = StatusTone.Good)
                    StatusPill(
                        text = stringResource(source.categoryLabelRes()),
                        tone = StatusTone.Neutral,
                    )
                }
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
            Box(
                modifier = dragHandleModifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = stringResource(R.string.hot_news_drag_handle),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(22.dp),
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
