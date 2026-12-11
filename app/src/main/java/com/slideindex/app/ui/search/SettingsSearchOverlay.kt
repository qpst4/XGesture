package com.slideindex.app.ui.search

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.materialSymbol
import com.slideindex.app.ui.miuix.MiuixHintText
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.horizontalCutoutPadding
import com.slideindex.app.ui.settings.components.settingsCardItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search

/** 结果列表顶部留白：状态栏 + 搜索胶囊本身（与 `GlassSearchOverlay` 内部 pill 的排版一致）。 */
private val SearchBarSpace = GlassSearchOverlayDefaults.BarHeight +
    GlassSearchOverlayDefaults.VerticalPadding * 2

/**
 * 胶囊从实心切到玻璃的滚动阈值，对齐 miuix 示例 `IconsPage`（`VerticalPadding + 4dp`）。
 *
 * 不传这个参数时组件会直接套玻璃材质 + 阴影；传了之后刚打开是实心 `surfaceContainerHigh`，
 * 结果列表滚过阈值才渐变成玻璃，和示例的节奏一致。
 */
private val SearchMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding + 4.dp

/**
 * 设置搜索层：全屏 `GlassSearchOverlay` + 结果列表。
 *
 * 选择全屏 overlay 而不是复用页面里的「顶栏底槽展开搜索条」：底槽那套的语义是
 * "过滤当前页"，而这里的结果来自全 App 的页面，两者不是一类交互。
 *
 * 结果点击只做「跳页」：行命中同样跳到所属页面。行内定位需要每页提供 key→index 与
 * 进页定位通道，是另一笔账，见 `SettingsSearch` 的注释。
 */
@Composable
internal fun SettingsSearchOverlay(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onOpenPage: (SettingsSearchPage) -> Unit,
    bottomPadding: Dp,
) {
    // 资源读取必须走 `LocalResources`：`LocalContext.current.getString()` 在 `remember` 里读的是
    // 与 Configuration 无关的快照，语言/字体缩放变化后不会失效（lint: LocalContextGetResourceValueCall）。
    val resources = LocalResources.current
    val items = remember(resources) { buildSettingsSearchItems(resources) }
    val resultListState = rememberLazyListState()
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val insetsPadding = insets.asPaddingValues()
    val safeTop = insetsPadding.calculateTopPadding()
    val safeBottom = insetsPadding.calculateBottomPadding()

    GlassSearchOverlay(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        scrollMaterialThreshold = SearchMaterialThreshold,
        label = stringResource(R.string.settings_search_hint),
        scrollOffset = {
            when {
                resultListState.layoutInfo.totalItemsCount == 0 -> 0f
                resultListState.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
                else -> resultListState.firstVisibleItemScrollOffset.toFloat()
            }
        },
        topInsets = insets.only(WindowInsetsSides.Top),
        searchIcon = materialSymbol("Search"),
        closeIcon = materialSymbol("Close"),
        horizontalInsetsModifier = Modifier.horizontalCutoutPadding(),
    ) { query ->
        // 段标题/空态文案必须在 composable 上下文里解析：settingsLazySmallTitle 是非
        // composable 的 LazyListScope 扩展，不能在它的参数位置调用 stringResource。
        val pagesSectionTitle = stringResource(R.string.settings_search_section_pages)
        val rowsSectionTitle = stringResource(R.string.settings_search_section_rows)
        val hintText = stringResource(R.string.settings_search_hint)
        val emptyText = stringResource(R.string.settings_search_empty)
        val results = remember(query, items) {
            buildSettingsSearchResults(rankSettingsSearch(items, query))
        }
        LaunchedEffect(query) {
            if (resultListState.firstVisibleItemIndex != 0 ||
                resultListState.firstVisibleItemScrollOffset != 0
            ) {
                resultListState.scrollToItem(0)
            }
        }
        LazyColumn(
            state = resultListState,
            modifier = Modifier.horizontalCutoutPadding(),
            contentPadding = PaddingValues(
                top = safeTop + SearchBarSpace + 8.dp,
                bottom = maxOf(bottomPadding, safeBottom) + 12.dp,
            ),
        ) {
            if (query.isBlank()) {
                item(key = "search-hint") {
                    MiuixHintText(hintText)
                }
                return@LazyColumn
            }
            if (results.isEmpty) {
                item(key = "search-empty") {
                    MiuixHintText(emptyText)
                }
                return@LazyColumn
            }
            if (results.pageHits.isNotEmpty()) {
                settingsLazySmallTitle(
                    key = "search-pages-title",
                    title = pagesSectionTitle,
                )
                groupedCardItems(
                    keyPrefix = "search-pages",
                    items = results.pageHits.map { hit ->
                        settingsCardItem(settingsSearchPageItemKey(hit)) {
                            SearchResultRow(
                                title = hit.title,
                                summary = hit.path,
                                onClick = { onOpenPage(hit.page) },
                            )
                        }
                    },
                )
            }
            if (results.rowHits.isNotEmpty()) {
                settingsLazySmallTitle(
                    key = "search-rows-title",
                    title = rowsSectionTitle,
                )
                groupedCardItems(
                    keyPrefix = "search-rows",
                    items = results.rowHits.map { hit ->
                        settingsCardItem("row:${hit.page.key}:${hit.title}") {
                            SearchResultRow(
                                title = hit.title,
                                summary = hit.path,
                                onClick = { onOpenPage(hit.page) },
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        onClick = onClick,
    )
}
