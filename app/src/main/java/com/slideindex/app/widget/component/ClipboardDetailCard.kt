package com.slideindex.app.widget.component

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardBlockKind
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardImageLabel
import com.slideindex.app.clipboard.ClipboardImageStore
import com.slideindex.app.clipboard.ClipboardSourceKind
import com.slideindex.app.clipboard.ClipboardThumbnailCache
import com.slideindex.app.clipboard.hasImageContent
import com.slideindex.app.clipboard.resolvedContentBlocks
import com.slideindex.app.clipboard.resolvedImageFileNames
import com.slideindex.app.clipboard.shouldOfferExpand
import com.slideindex.app.iconpack.IconThemeStore
import com.slideindex.app.ui.AppIconOverride
import com.slideindex.app.ui.GlobalIconStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val ClipboardDetailLoadMoreKey = "clipboard_detail_load_more"
private const val ClipboardDetailSourceIconSize = 13
/** 按 px 向 [AppIconOverride] 要图（13dp 展示尺寸在 3x 屏约 39px，64px 留余量且与全局图标包缓存对齐）。 */
private const val ClipboardDetailSourceIconPx = 64

/** 折叠态主图最大高度：整图等比缩进「可用宽 × 本高度」内，不裁切、不放大。 */
private val ClipboardDetailImageHeight = 64.dp

/** 相册条缩略图边长与间距。 */
private val ClipboardDetailThumbSize = 36.dp
private val ClipboardDetailThumbGap = 6.dp

/** 折叠态文字块最多显示行数。 */
private const val ClipboardDetailCollapsedBodyLines = 3

/** 展开态大图的解码上限（最长边 px）。 */
private const val ClipboardDetailExpandedImageMaxSidePx = 1024

/** 右侧「展开 / 收起」箭头列宽。 */
private val ClipboardDetailExpandArrowWidth = 24.dp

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
    onPreview: (ClipboardEntry, Int) -> Unit,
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
    onPreview: (ClipboardEntry, Int) -> Unit,
    onShowToolbar: (ClipboardEntry, Float) -> Unit,
    onBeginToolbarDrag: (ClipboardEntry, Float) -> Unit,
    onToolbarAction: (ClipboardEntry, ClipboardAction) -> Unit,
    onDragStart: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val currentPreview by rememberUpdatedState(onPreview)
    val hasImage = entry.hasImageContent()
    val body = remember(entry) { entry.text.trim() }
    val detailItems = remember(entry) { entry.collapsedDetailItems() }
    val resolvedFileNames = remember(entry) { entry.resolvedImageFileNames() }
    val moreDescription = stringResource(R.string.clipboard_card_more)
    val source = rememberClipboardDetailSource(entry.sourcePackage, entry.sourceKind)
    // 当前选中的主图来源（本地文件名或 URI）：眼睛图标 / 点主图都按它定位预览下标。
    var selectedImageKey by remember(entry.id) { mutableStateOf<String?>(null) }
    val selectedPreviewIndex = selectedImageKey
        ?.let { key -> resolvedFileNames.indexOf(key) }
        ?.takeIf { it >= 0 }
        ?: 0
    val previewAt: (ClipboardDetailImageSource) -> Unit = { imageSource ->
        val index = when (imageSource) {
            is ClipboardDetailImageSource.File ->
                resolvedFileNames.indexOf(imageSource.fileName).takeIf { it >= 0 } ?: 0
            is ClipboardDetailImageSource.Uri -> 0
        }
        currentPreview(entry, index)
    }
    // 每张卡自己的展开状态：不联动、不落盘，滑出被 Lazy 回收后再回来是折叠的。
    var expanded by remember(entry.id) { mutableStateOf(false) }
    var textOverflow by remember(entry.id) { mutableStateOf(false) }
    // 箭头整列热区跟内容高度走：只测内容列，不测外层 Row（否则收起后行高只增不减）。
    var bodyHeightPx by remember(entry.id) { mutableIntStateOf(0) }
    val expandable = entry.shouldOfferExpand() || textOverflow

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
                        onClick = { currentPreview(entry, selectedPreviewIndex) },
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
            Row(verticalAlignment = Alignment.Top) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { bodyHeightPx = it.size.height },
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (expanded) {
                        ClipboardDetailExpandedContent(
                            entry = entry,
                            items = detailItems,
                            fallbackText = body,
                            onPreviewSource = previewAt,
                        )
                    } else {
                        ClipboardDetailCollapsedContent(
                            entry = entry,
                            items = detailItems,
                            fallbackText = body,
                            selectedImageKey = selectedImageKey,
                            onSelectImage = { selectedImageKey = it.key },
                            onTextOverflow = { textOverflow = true },
                            onPreviewSource = previewAt,
                        )
                    }
                }
                // 展开 / 收起箭头：只在「真的有溢出 / 多图 / 富文本块」时出现，折叠与展开两种状态都能点。
                if (expandable) {
                    Box(
                        modifier = Modifier
                            .width(ClipboardDetailExpandArrowWidth)
                            .then(
                                if (bodyHeightPx > 0) {
                                    Modifier.height(
                                        maxOf(with(density) { bodyHeightPx.toDp() }, 24.dp),
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { expanded = !expanded },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (expanded) {
                                Icons.Default.KeyboardArrowUp
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = stringResource(
                                if (expanded) {
                                    R.string.cd_collapse_section
                                } else {
                                    R.string.cd_expand_section
                                }
                            ),
                            tint = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 折叠态内容：严格按内容块顺序渲染（文字块最多 3 行；连续图片块合成图集）。
 *
 * 纯图片条目不再追加原始文件名或「图片」占位文字；仅在没有任何可展示内容时用原文兜底。
 */
@Composable
private fun ClipboardDetailCollapsedContent(
    entry: ClipboardEntry,
    items: List<ClipboardDetailCollapsedItem>,
    fallbackText: String,
    selectedImageKey: String?,
    onSelectImage: (ClipboardDetailImageSource) -> Unit,
    onTextOverflow: () -> Unit,
    onPreviewSource: (ClipboardDetailImageSource) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    items.forEach { item ->
        when (item) {
            is ClipboardDetailCollapsedItem.Text -> Text(
                text = item.text,
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurface,
                maxLines = ClipboardDetailCollapsedBodyLines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout -> if (layout.hasVisualOverflow) onTextOverflow() },
            )
            is ClipboardDetailCollapsedItem.Images -> ClipboardDetailImageArea(
                entry = entry,
                sources = item.sources,
                selectedImageKey = selectedImageKey,
                onSelectImage = onSelectImage,
                onPreviewSource = onPreviewSource,
            )
        }
    }
    if (items.isEmpty() && fallbackText.isNotEmpty()) {
        Text(
            text = fallbackText,
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurface,
            maxLines = ClipboardDetailCollapsedBodyLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout -> if (layout.hasVisualOverflow) onTextOverflow() },
        )
    }
}

/**
 * 展开态内容：按内容块顺序渲染全文与每一张图片。
 *
 * 图片按最长边 [ClipboardDetailExpandedImageMaxSidePx] 解码、`Fit` 显示、不裁切，
 * 高度上限跟随屏幕（屏高 55%，夹 220–420dp）。
 */
@Composable
private fun ClipboardDetailExpandedContent(
    entry: ClipboardEntry,
    items: List<ClipboardDetailCollapsedItem>,
    fallbackText: String,
    onPreviewSource: (ClipboardDetailImageSource) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val configuration = LocalConfiguration.current
    val maxImageHeight = (configuration.screenHeightDp * 0.55f)
        .coerceIn(220f, 420f)
        .dp
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (items.isEmpty()) {
            if (fallbackText.isNotEmpty()) {
                Text(
                    text = fallbackText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurface,
                )
            }
            return@Column
        }
        items.forEach { item ->
            when (item) {
                is ClipboardDetailCollapsedItem.Text -> Text(
                    text = item.text,
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurface,
                )
                is ClipboardDetailCollapsedItem.Images -> item.sources.forEach { source ->
                    ClipboardDetailExpandedImage(
                        source = source,
                        entry = entry,
                        maxHeight = maxImageHeight,
                        onClick = { onPreviewSource(source) },
                    )
                }
            }
        }
    }
}

/** 展开态的单张大图：完整显示、不裁切、不超过原尺寸（`Fit`），高度上限跟随屏幕。 */
@Composable
private fun ClipboardDetailExpandedImage(
    source: ClipboardDetailImageSource,
    entry: ClipboardEntry,
    maxHeight: Dp,
    onClick: () -> Unit,
) {
    val bitmap = rememberDetailFullImage(source, entry)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
        )
    }
}

/** 展开态大图：按最长边解码（不裁高度），文件走缩略图缓存、URI 走条目预览缓存。 */
@Composable
private fun rememberDetailFullImage(
    source: ClipboardDetailImageSource,
    entry: ClipboardEntry,
): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(
        initialValue = null,
        source,
        entry.id,
    ) {
        value = withContext(Dispatchers.IO) {
            val bitmap = when (source) {
                is ClipboardDetailImageSource.File -> ClipboardThumbnailCache.loadBlockThumbnail(
                    context = context,
                    fileName = source.fileName,
                    maxSidePx = ClipboardDetailExpandedImageMaxSidePx,
                )
                is ClipboardDetailImageSource.Uri ->
                    ClipboardThumbnailCache.loadEntryThumbnailsForPreview(
                        context = context,
                        entry = entry,
                        maxSidePx = ClipboardDetailExpandedImageMaxSidePx,
                    ).firstOrNull()
            }
            bitmap?.asImageBitmap()
        }
    }.value
}

/** 折叠态内容项：严格按 [resolvedContentBlocks] 的文档顺序排列。 */
private sealed interface ClipboardDetailCollapsedItem {
    data class Text(val text: String) : ClipboardDetailCollapsedItem
    data class Images(val sources: List<ClipboardDetailImageSource>) : ClipboardDetailCollapsedItem
}

/**
 * 把条目内容块转换成折叠态展示项。
 *
 * - TEXT 块 → 文字项（最多 3 行）；图片条目里的截图文件名 / URI 等标签文字直接丢弃；
 * - 连续 IMAGE 块 → 合成为一组图集（主图 + 相册条），保持其在文档中的位置；
 * - 其余块类型（语音 / 未知）折叠态不展示；
 * - 没有任何图片块时（纯 URI 图片条目），把 URI 图片作为图集追加在末尾。
 */
private fun ClipboardEntry.collapsedDetailItems(): List<ClipboardDetailCollapsedItem> {
    val items = mutableListOf<ClipboardDetailCollapsedItem>()
    val pendingImages = mutableListOf<ClipboardDetailImageSource>()
    fun flushImages() {
        if (pendingImages.isNotEmpty()) {
            items += ClipboardDetailCollapsedItem.Images(pendingImages.toList())
            pendingImages.clear()
        }
    }
    val hasImage = hasImageContent()
    val imageSources = if (hasImage) ClipboardImageStore.collectImageSourcesForEntry(this) else emptyList()
    resolvedContentBlocks().forEach { block ->
        when (block.kind) {
            ClipboardBlockKind.TEXT -> if (
                block.text.isNotBlank() &&
                !(hasImage && ClipboardImageLabel.isMetadataText(block.text, imageSources, uri))
            ) {
                flushImages()
                items += ClipboardDetailCollapsedItem.Text(block.text)
            }
            ClipboardBlockKind.IMAGE -> if (block.fileName.isNotBlank()) {
                pendingImages += ClipboardDetailImageSource.File(block.fileName)
            }
            else -> Unit
        }
    }
    flushImages()
    if (items.none { it is ClipboardDetailCollapsedItem.Images }) {
        val fallbackImages = detailImageSources()
        if (fallbackImages.isNotEmpty()) {
            items += ClipboardDetailCollapsedItem.Images(fallbackImages)
        }
    }
    return items
}

/**
 * 详细卡片图片来源：本地持久化文件或纯 URI。
 *
 * 与上游截图加载口径一致：优先本地 `imageFileNames`，没有本地文件时用 `content://` 的 [ClipboardEntry.uri] 兜底。
 */
private sealed interface ClipboardDetailImageSource {
    data class File(val fileName: String) : ClipboardDetailImageSource
    data class Uri(val uri: String) : ClipboardDetailImageSource
}

/** 图片来源的唯一 key：卡片层用它记住当前选中的是哪一张（本地文件名或 URI）。 */
private val ClipboardDetailImageSource.key: String
    get() = when (this) {
        is ClipboardDetailImageSource.File -> fileName
        is ClipboardDetailImageSource.Uri -> uri
    }

private fun ClipboardEntry.detailImageSources(): List<ClipboardDetailImageSource> {
    val files = resolvedImageFileNames()
    if (files.isNotEmpty()) return files.map { ClipboardDetailImageSource.File(it) }
    val raw = uri?.trim().orEmpty()
    if (hasImageContent() && raw.startsWith("content://", ignoreCase = true)) {
        return listOf(ClipboardDetailImageSource.Uri(raw))
    }
    return emptyList()
}

/**
 * 图集区：折叠态主图 + 多图相册条。
 *
 * 图片全部按 `fitWhole` 解码并 `ContentScale.Fit` 展示，整图显示、不裁切；
 * 主图按原图比例缩进「卡片宽 × [ClipboardDetailImageHeight]」，只缩小、不放大。
 * 点击主图复用上游的图片预览回调，点击相册条切换主图。
 */
@Composable
private fun ClipboardDetailImageArea(
    entry: ClipboardEntry,
    sources: List<ClipboardDetailImageSource>,
    selectedImageKey: String?,
    onSelectImage: (ClipboardDetailImageSource) -> Unit,
    onPreviewSource: (ClipboardDetailImageSource) -> Unit,
) {
    if (sources.isEmpty()) return

    val scheme = MiuixTheme.colorScheme
    val selectedIndex = sources.indexOfFirst { it.key == selectedImageKey }.takeIf { it >= 0 } ?: 0
    val currentSource = sources[selectedIndex]

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val maxWidthDp = maxWidth
        val maxWidthPx = with(density) { maxWidthDp.roundToPx() }.coerceAtLeast(1)
        val maxHeightPx = with(density) { ClipboardDetailImageHeight.roundToPx() }.coerceAtLeast(1)
        val originalSize = rememberDetailImageSize(currentSource)
        val displaySize = remember(originalSize, maxWidthDp, density) {
            val original = originalSize
            if (original == null) {
                maxWidthDp to ClipboardDetailImageHeight
            } else {
                val widthDp = (original.first / density.density).coerceAtLeast(1f)
                val heightDp = (original.second / density.density).coerceAtLeast(1f)
                val scale = minOf(
                    1f,
                    maxWidthDp.value / widthDp,
                    ClipboardDetailImageHeight.value / heightDp,
                )
                (widthDp * scale).dp to (heightDp * scale).dp
            }
        }
        val main = rememberDetailImageBitmap(
            source = currentSource,
            entry = entry,
            targetWidthPx = maxWidthPx,
            targetHeightPx = maxHeightPx,
        )

        Column(verticalArrangement = Arrangement.spacedBy(ClipboardDetailThumbGap)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val shape = RoundedCornerShape(8.dp)
                    val imageModifier = Modifier
                        .size(displaySize.first, displaySize.second)
                        .clip(shape)
                        .clickable { onPreviewSource(currentSource) }
                    if (main != null) {
                        Image(
                            bitmap = main,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = imageModifier,
                        )
                    } else {
                        Box(
                            modifier = imageModifier.background(
                                scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            ),
                        )
                    }
                }
                // 多图时在右上角标一下当前张数，避免用户以为只有一张。
                if (sources.size > 1) {
                    Text(
                        text = "${selectedIndex + 1}/${sources.size}",
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            if (sources.size > 1) {
                val thumbSidePx = with(density) {
                    ClipboardDetailThumbSize.roundToPx()
                }.coerceAtLeast(1)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(ClipboardDetailThumbGap),
                ) {
                    itemsIndexed(sources) { index, source ->
                        val thumb = rememberDetailImageBitmap(
                            source = source,
                            entry = entry,
                            targetWidthPx = thumbSidePx,
                            targetHeightPx = thumbSidePx,
                        )
                        val selectedNow = index == selectedIndex
                        val shape = RoundedCornerShape(6.dp)
                        val base = Modifier
                            .size(ClipboardDetailThumbSize)
                            .clip(shape)
                            .then(
                                if (selectedNow) {
                                    Modifier.border(1.dp, scheme.primary, shape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectImage(source) }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = base,
                            )
                        } else {
                            Box(
                                modifier = base.background(
                                    scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 单张图的解码：走 [ClipboardThumbnailCache] 按目标宽高缓存，统一 `fitWhole = true` 不裁切。 */
@Composable
private fun rememberDetailImageBitmap(
    source: ClipboardDetailImageSource,
    entry: ClipboardEntry,
    targetWidthPx: Int,
    targetHeightPx: Int,
): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(
        initialValue = null,
        source,
        entry.id,
        targetWidthPx,
        targetHeightPx,
    ) {
        value = withContext(Dispatchers.IO) {
            val bitmap = when (source) {
                is ClipboardDetailImageSource.File -> ClipboardThumbnailCache.loadBlockThumbnailForCard(
                    context = context,
                    fileName = source.fileName,
                    targetWidthPx = targetWidthPx,
                    maxVisibleHeightPx = targetHeightPx,
                    fitWhole = true,
                )
                is ClipboardDetailImageSource.Uri -> ClipboardThumbnailCache.loadEntryThumbnailsForCard(
                    context = context,
                    entry = entry,
                    targetWidthPx = targetWidthPx,
                    maxVisibleHeightPx = targetHeightPx,
                    fitWhole = true,
                ).firstOrNull()
            }
            bitmap?.asImageBitmap()
        }
    }.value
}

/** 原图尺寸（只读 bounds），用于按比例计算主图的完整显示尺寸。 */
@Composable
private fun rememberDetailImageSize(source: ClipboardDetailImageSource): Pair<Int, Int>? {
    val context = LocalContext.current
    return produceState<Pair<Int, Int>?>(
        initialValue = null,
        source,
    ) {
        value = withContext(Dispatchers.IO) {
            when (source) {
                is ClipboardDetailImageSource.File ->
                    ClipboardImageStore.imageDimensions(context, source.fileName)
                is ClipboardDetailImageSource.Uri ->
                    ClipboardImageStore.uriImageDimensions(context, source.uri)
            }
        }
    }.value
}
