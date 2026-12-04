package com.slideindex.app.ui.miuix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.design.R
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏搜索图标：未展开时点击展开；已展开且无内容时收起；有内容时清空。
 */
@Composable
fun MiuixExpandableSearchIconAction(
    expanded: Boolean,
    query: String,
    onExpandedChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
) {
    val searchLabel = stringResource(R.string.search_hint)
    MiuixTopBarIconButton(
        onClick = {
            if (expanded) {
                if (query.isNotBlank()) {
                    onQueryChange("")
                } else {
                    onExpandedChange(false)
                }
            } else {
                onExpandedChange(true)
            }
        },
    ) {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.Search.at(305f),
            modifier = Modifier.size(28.dp),
            contentDescription = searchLabel,
            tint = MiuixTheme.colorScheme.onBackground,
        )
    }
}

/** 返回键优先收起搜索：有内容先清空，无内容则收起。已处理时返回 true。 */
fun consumeExpandableSearchBack(
    expanded: Boolean,
    query: String,
    onExpandedChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
): Boolean {
    if (!expanded) return false
    if (query.isNotBlank()) {
        onQueryChange("")
        return true
    }
    onExpandedChange(false)
    return true
}

/**
 * [TopAppBar.bottomContent]：带动画展开的 Miuix 搜索框。
 *
 * 顶栏的 bottomContent 是**单槽**：调用方直接写两个兄弟节点会叠在同一位置
 * （典型症状是搜索框展开后被下方 tab 行压住）。需要搜索条下方再加内容时，
 * 必须走 [extraContent]，由本组件统一包一层 Column。
 */
@Composable
fun MiuixExpandableSearchBottomContent(
    searchExpanded: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    hintResId: Int = R.string.search_hint,
    /** 搜索条下方的附加内容（筛选 tab、过滤器等）；与搜索框同处一个 Column，不会互相遮挡。 */
    extraContent: (@Composable () -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            delay(ExpandableSearchFocusDelayMs)
            focusRequester.requestFocus()
        } else {
            focusManager.clearFocus()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                // 有附加内容时交给它自己撑开间距，否则搜索条贴着附加内容会显得挤。
                .padding(start = 12.dp, end = 12.dp, bottom = if (extraContent == null) 8.dp else 0.dp),
            visible = searchExpanded,
            enter = expandVertically(
                animationSpec = tween(ExpandableSearchEnterMs),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(ExpandableSearchEnterMs)),
            exit = shrinkVertically(
                animationSpec = tween(ExpandableSearchExitMs),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = tween(ExpandableSearchExitMs)),
        ) {
            MiuixSearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                hintResId = hintResId,
                focusRequester = focusRequester,
            )
        }
        extraContent?.invoke()
    }
}

/** Overlay / 自定义顶栏内：与 scaffold bottomContent 搜索条相同的展开动画。 */
@Composable
fun MiuixExpandableSearchFieldStrip(
    expanded: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    hintResId: Int = R.string.search_hint,
) {
    val focusManager = LocalFocusManager.current

    LaunchedEffect(expanded) {
        if (expanded) {
            delay(ExpandableSearchFocusDelayMs)
            focusRequester.requestFocus()
        } else {
            focusManager.clearFocus()
        }
    }

    AnimatedVisibility(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        visible = expanded,
        enter = expandVertically(
            animationSpec = tween(ExpandableSearchEnterMs),
            expandFrom = Alignment.Top,
        ) + fadeIn(animationSpec = tween(ExpandableSearchEnterMs)),
        exit = shrinkVertically(
            animationSpec = tween(ExpandableSearchExitMs),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(animationSpec = tween(ExpandableSearchExitMs)),
    ) {
        MiuixSearchField(
            query = query,
            onQueryChange = onQueryChange,
            hintResId = hintResId,
            focusRequester = focusRequester,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

/**
 * [TopAppBar.bottomContent]：带动画展开 Miuix 搜索框 + Tab 行（搜索在 Tab 上方）。
 */
@Composable
fun MiuixScaffoldSearchTabBottomContent(
    searchExpanded: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    tabContent: @Composable () -> Unit,
    hintResId: Int = R.string.search_hint,
) {
    val focusManager = LocalFocusManager.current

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            delay(ExpandableSearchFocusDelayMs)
            focusRequester.requestFocus()
        } else {
            focusManager.clearFocus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = MiuixTopBarContentDefaults.RowTopPadding,
                bottom = MiuixTopBarContentDefaults.RowBottomPadding,
            ),
    ) {
        AnimatedVisibility(
            modifier = Modifier.clipToBounds(),
            visible = searchExpanded,
            enter = expandVertically(
                animationSpec = tween(ExpandableSearchEnterMs),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(ExpandableSearchEnterMs)),
            exit = shrinkVertically(
                animationSpec = tween(ExpandableSearchExitMs),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = tween(ExpandableSearchExitMs)),
        ) {
            MiuixSearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                hintResId = hintResId,
                focusRequester = focusRequester,
                modifier = Modifier.padding(bottom = ExpandableSearchTabSpacing),
            )
        }
        tabContent()
    }
}

private val ExpandableSearchTabSpacing = 8.dp
private const val ExpandableSearchEnterMs = 220
private const val ExpandableSearchExitMs = 200
private const val ExpandableSearchFocusDelayMs = 180L
