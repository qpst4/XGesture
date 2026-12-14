package com.slideindex.app.widget.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.hasImageContent
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val ClipboardDetailLoadMoreKey = "clipboard_detail_load_more"

/**
 * 「多行列表」样式（`ClipboardFloatListStyle.DETAIL_CARD`）的列表。
 *
 * 交互与上游单行 / 多行卡片完全复用同一套实现（[clipboardEntrySurfaceGestures]、
 * [ClipboardGroupStateIcon]、[ClipboardSelectionCheck]、[ClipboardGroupHeaderIcon]、
 * [ClipboardMoreMenuButton]）：单击弹条目菜单、长按跨应用拖拽、多选勾选、收藏 / 置顶状态图标、
 * 图片预览与三点工具条。列表本身单栏铺满、正文最多 3 行 + 日期。
 *
 * 与上游样式的关系：`CARD` / `SINGLE_LINE` 完全走上游原实现，本文件只在 [DETAIL_CARD] 时被调用。
 */
@Composable
internal fun ClipboardDetailCardList(
    entries: List<ClipboardEntry>,
    listState: LazyListState,
    /** 「最新记录放在底部」：true 时倒序渲染（index 0 落在视觉底部）。 */
    reverseLayout: Boolean = false,
    dateLabel: (ClipboardEntry) -> String,
    actionBar: ClipboardActionBarState,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelected: (ClipboardEntry) -> Unit,
    onOpen: (ClipboardEntry, Rect) -> Unit,
    onPreview: (ClipboardEntry) -> Unit,
    onShowToolbar: (ClipboardEntry, Float) -> Unit,
    onBeginToolbarDrag: (ClipboardEntry, Float) -> Unit,
    onToolbarAction: (ClipboardEntry, ClipboardAction) -> Unit,
    onDragStart: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit,
    hasMore: Boolean,
    loadingMore: Boolean,
    loadedLimit: Int,
    onLoadMore: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        reverseLayout = reverseLayout,
    ) {
        items(items = entries, key = { entry -> entry.id }) { entry ->
            ClipboardDetailCardItem(
                entry = entry,
                dateLabel = dateLabel(entry),
                favorited = entry.starred,
                actionBar = actionBar,
                selectionMode = selectionMode,
                selected = entry.id in selectedIds,
                onToggleSelected = { onToggleSelected(entry) },
                onOpen = onOpen,
                onPreview = onPreview,
                onShowToolbar = onShowToolbar,
                onBeginToolbarDrag = onBeginToolbarDrag,
                onToolbarAction = onToolbarAction,
                onDragStart = onDragStart,
            )
        }
        // 「加载更多」哨兵：进入组合时再补一页，和上游两种样式一致
        //（内容不足一屏时用户没法「滚到底」）。
        if (hasMore) {
            item(key = ClipboardDetailLoadMoreKey) {
                LaunchedEffect(loadedLimit, loadingMore) {
                    if (!loadingMore) onLoadMore()
                }
                Text(
                    text = stringResource(R.string.clipboard_detail_card_skeleton),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * 多行列表的单条卡片：头部（日期 + 置顶 / 收藏状态 + 预览 / 多选 / 三点）+ 正文 3 行。
 *
 * 手势与上游两种形态共用 [clipboardEntrySurfaceGestures]：单击弹菜单（多选时切换选中）、
 * 长按起拖（多选时切换选中）。
 */
@Composable
private fun ClipboardDetailCardItem(
    entry: ClipboardEntry,
    dateLabel: String,
    favorited: Boolean,
    actionBar: ClipboardActionBarState,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelected: () -> Unit,
    onOpen: (ClipboardEntry, Rect) -> Unit,
    onPreview: (ClipboardEntry) -> Unit,
    onShowToolbar: (ClipboardEntry, Float) -> Unit,
    onBeginToolbarDrag: (ClipboardEntry, Float) -> Unit,
    onToolbarAction: (ClipboardEntry, ClipboardAction) -> Unit,
    onDragStart: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val currentPreview by rememberUpdatedState(onPreview)
    val hasImage = entry.hasImageContent()
    val body = remember(entry) { entry.text.trim().take(400) }
    val moreDescription = stringResource(R.string.clipboard_card_more)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clipboardEntrySurfaceGestures(
                entry = entry,
                selectionMode = selectionMode,
                onToggleSelected = onToggleSelected,
                onOpen = onOpen,
                onDragStart = onDragStart,
            ),
        shape = ClipboardGroupShape,
        color = scheme.surfaceContainer.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, scheme.onSurface.copy(alpha = 0.06f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateLabel,
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (entry.pinned) {
                    ClipboardGroupStateIcon(
                        iconRes = R.drawable.ic_iconoir_arrow_up,
                        description = stringResource(R.string.clipboard_card_action_pin_top),
                        tint = scheme.primary,
                    )
                }
                if (favorited) {
                    ClipboardGroupStateIcon(
                        iconRes = R.drawable.ic_star_filled,
                        description = stringResource(R.string.clipboard_card_action_favorite),
                        tint = ClipboardFavoriteWarmColor,
                    )
                }
                if (selectionMode) {
                    ClipboardSelectionCheck(selected = selected, onClick = onToggleSelected)
                } else if (hasImage) {
                    ClipboardGroupHeaderIcon(
                        iconRes = R.drawable.ic_iconoir_eye,
                        description = stringResource(R.string.clipboard_card_preview_image),
                        onClick = { currentPreview(entry) },
                    )
                }
                if (!selectionMode) {
                    ClipboardMoreMenuButton(
                        entry = entry,
                        actionBar = actionBar,
                        moreDescription = moreDescription,
                        vertical = true,
                        buttonSize = 22.dp,
                        onShowToolbar = onShowToolbar,
                        onBeginToolbarDrag = onBeginToolbarDrag,
                        onToolbarAction = onToolbarAction,
                    )
                }
            }
            Text(
                text = body.ifEmpty { stringResource(R.string.clipboard_card_type_image) },
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
