package com.slideindex.app.widget.component

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardSourceKind
import com.slideindex.app.clipboard.hasImageContent
import com.slideindex.app.iconpack.IconThemeStore
import com.slideindex.app.ui.AppIconOverride
import com.slideindex.app.ui.GlobalIconStore
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val ClipboardDetailLoadMoreKey = "clipboard_detail_load_more"
private const val ClipboardDetailSourceIconSize = 13
/** 按 px 向 [AppIconOverride] 要图（13dp 展示尺寸在 3x 屏约 39px，64px 留余量且与全局图标包缓存对齐）。 */
private const val ClipboardDetailSourceIconPx = 64

/** 详细卡片头部要展示的来源信息；[icon] 为空时（包名缺失 / 图标取不到）只显示文字。 */
private data class ClipboardDetailSourceUi(
    val label: String,
    val icon: ImageBitmap?,
)

/**
 * 解析条目的来源应用（应用名 + 图标，取词 / 截图追加方式后缀）。
 *
 * - [ClipboardSourceKind.SELF] 没记包名时用本应用包名补出应用名（"本应用自己的界面写入"）；
 * - 来源未知且没有方式后缀 → 返回 null（头部退回只显示日期）；
 * - 图标走 [AppIconOverride]：与全局图标包 / 单独应用图标覆盖同步，未覆盖时回退系统图标；
 *   同时观察 [GlobalIconStore.revision] / [IconThemeStore.revision]，切换图标包后立即刷新。
 */
@Composable
private fun rememberClipboardDetailSource(
    packageName: String?,
    kind: ClipboardSourceKind,
): ClipboardDetailSourceUi? {
    if (packageName.isNullOrBlank() && kind == ClipboardSourceKind.UNKNOWN) return null
    val context = LocalContext.current
    val pickedSuffix = stringResource(R.string.clipboard_detail_source_picked)
    val screenshotSuffix = stringResource(R.string.clipboard_detail_source_screenshot)
    val suffix = when (kind) {
        ClipboardSourceKind.PICKED -> pickedSuffix
        ClipboardSourceKind.SCREENSHOT -> screenshotSuffix
        else -> ""
    }
    val effectivePackage = packageName?.takeIf { it.isNotBlank() }
        ?: context.packageName.takeIf { kind == ClipboardSourceKind.SELF }
    val globalIconRevision = GlobalIconStore.revision
    val themeRevision = IconThemeStore.revision
    val source by produceState<ClipboardDetailSourceUi?>(
        initialValue = null,
        effectivePackage,
        suffix,
        globalIconRevision,
        themeRevision,
    ) {
        value = if (effectivePackage.isNullOrBlank()) {
            suffix.takeIf { it.isNotEmpty() }?.let { ClipboardDetailSourceUi(it, null) }
        } else {
            val info = loadClipboardSourceAppInfo(context, effectivePackage)
            val label = if (suffix.isEmpty()) info.first else "${info.first} · $suffix"
            ClipboardDetailSourceUi(label = label, icon = info.second)
        }
    }
    return source
}

private suspend fun loadClipboardSourceAppInfo(
    context: Context,
    packageName: String,
): Pair<String, ImageBitmap?> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val pm = context.packageManager
    val label = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)
    val icon = runCatching {
        // 优先走全局图标包 / 应用图标覆盖；约定只允许在 IO 线程调用（内部按 revision 缓存）。
        AppIconOverride.bitmap(context, packageName, ClipboardDetailSourceIconPx)?.asImageBitmap()
            ?: pm.getApplicationIcon(packageName).toBitmap(48, 48).asImageBitmap()
    }.getOrNull()
    label to icon
}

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
    val source = rememberClipboardDetailSource(entry.sourcePackage, entry.sourceKind)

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
                // 有来源时头部左侧显示「图标 + 应用名（· 取词 / 截图）」；右侧状态区与单行样式对齐：
                // 置顶 ↑ → 收藏 ★ → 预览 / 多选 → 日期（紧挨三点）→ 三点按钮。
                val sourceIcon = source?.icon
                if (sourceIcon != null) {
                    Image(
                        bitmap = sourceIcon,
                        contentDescription = null,
                        modifier = Modifier.width(ClipboardDetailSourceIconSize.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (source != null) {
                    Text(
                        text = source.label,
                        style = MiuixTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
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
                Spacer(Modifier.width(6.dp))
                Text(
                    text = dateLabel,
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
                if (!selectionMode) {
                    Spacer(Modifier.width(2.dp))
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
