package com.slideindex.app.inject

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyRowState

/**
 * 「注入文本」面板内容：分组标签 + 条目网格。
 *
 * 抽出来是为了让**设置页的预览**和**真面板**共用同一份 UI：
 * 预览如果自己另画一套，调完参数看到的效果和真弹出来的永远对不上。
 *
 * [interactive] 只影响交互与网格实现：
 * - 真面板里用 `LazyVerticalGrid`（条目可能很多）；
 * - 预览放在设置页的 LazyColumn item 里，嵌套可滚动组件会被测量成无限高度（直接崩），
 *   所以预览走"按行铺开"的非懒加载版本，但每个格子仍是同一套 [InjectTextEntryTile]。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun InjectTextPanelContent(
    groups: List<InjectTextGroup>,
    selectedGroupId: String?,
    entries: List<InjectTextEntry>,
    panel: InjectTextPanelSettings,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    /** 面板右上角“编辑”模式：条目按钮右上角显示编辑标识。 */
    editing: Boolean = false,
    onSelectGroup: (String) -> Unit = {},
    onAddGroup: () -> Unit = {},
    onEditGroup: (InjectTextGroup) -> Unit = {},
    /** 分组拖动排序：拖动中先改本地顺序，松手落盘。 */
    onReorderGroups: (List<String>) -> Unit = {},
    onReorderGroupsDone: (List<String>) -> Unit = {},
    /** 当前分组的全部标签（两层都在这一个列表里，用 parentId 区分）。 */
    tags: List<InjectTextTag> = emptyList(),
    /** 第一层选中的标签 id；null = 「全部」。 */
    selectedTag1Id: String? = null,
    /** 第二层选中的标签 id；null = 「全部」。 */
    selectedTag2Id: String? = null,
    onSelectTag1: (String?) -> Unit = {},
    onSelectTag2: (String?) -> Unit = {},
    onAddTag1: () -> Unit = {},
    onAddTag2: () -> Unit = {},
    onEditTag: (InjectTextTag) -> Unit = {},
    /** 标签拖动过程中：先只改本地顺序（不落盘）。 */
    onReorderTags: (parentId: String?, orderedIds: List<String>) -> Unit = { _, _ -> },
    /** 松手：落盘当前顺序。 */
    onReorderTagsDone: (parentId: String?, orderedIds: List<String>) -> Unit = { _, _ -> },
    onAddEntry: () -> Unit = {},
    onEditEntry: (InjectTextEntry) -> Unit = {},
    onRunEntry: (InjectTextEntry) -> Unit = {},
    /** 附件条目右滑：打开多选悬浮窗（centerY 为条目中心屏幕坐标）。 */
    onSwipeRightAttachment: ((InjectTextEntry, Float?) -> Unit)? = null,
    /** 命中区登记：把每个分组标签 / 条目的窗口内矩形报给宿主，供持续触发的指针命中用。 */
    onRegisterHit: (key: String, rect: androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
    /** 持续触发时手指悬停的条目 id（高亮用）。 */
    hoveredEntryId: String? = null,
    /** 持续触发时手指悬停的分组 id（划过去就高亮，切组成功后会变成选中态）。 */
    hoveredGroupId: String? = null,
    /** 手指当前是否落在面板范围内：给整块面板加一圈描边，明确"手势已经进面板了"。 */
    pointerOnPanel: Boolean = false,
    /** 仅悬浮窗区域模糊时的屏幕截图；设置页预览传 null。 */
    blurBackdrop: ImageBitmap? = null,
    headerActions: @Composable RowScope.() -> Unit = {},
) {
    // 自适应：底色跟随系统亮/暗主题（也可手动指定色），
    // 正文字色再按底色亮度挑深/浅，不再写死主题色——换了浅色底也不会白字糊成一片。
    val attachmentDragView = androidx.compose.ui.platform.LocalView.current
    val attachmentContext = androidx.compose.ui.platform.LocalContext.current
    val tintColor = Color(panel.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
    val luminance = 0.299f * tintColor.red + 0.587f * tintColor.green + 0.114f * tintColor.blue
    val contentColor = if (luminance > 0.55f) Color(0xFF141414) else Color.White
    val mutedColor = contentColor.copy(alpha = 0.72f)
    val shape = RoundedCornerShape(22.dp)
    // 截图模糊模式下给底色留出透光率，否则 100% 底色会把模糊完全盖住。
    val effectiveOpacity = if (blurBackdrop != null) {
        panel.opacity.coerceAtMost(0.55f)
    } else {
        panel.opacity
    }
    val panelOrigin = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxWidth(panel.widthPercent)
            // 高度由「面板 → 面板高度」按**屏幕高度百分比**换算；条目多时条目区在面板内部滚动。
            .then(
                if (interactive) {
                    val screenHeightDp =
                        androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
                    Modifier.heightIn(
                        max = (screenHeightDp * panel.maxHeightPercent).dp,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .then(
                if (pointerOnPanel) {
                    Modifier.border(
                        width = 2.dp,
                        color = contentColor.copy(alpha = 0.75f),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .onGloballyPositioned { panelOrigin.value = it.positionInWindow() },
    ) {
        if (blurBackdrop != null && panel.blurRadiusDp > 0f) {
            Box(modifier = Modifier.matchParentSize()) {
                Image(
                    bitmap = blurBackdrop,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .requiredSize(
                            width = with(density) { blurBackdrop.width.toDp() },
                            height = with(density) { blurBackdrop.height.toDp() },
                        )
                        .offset(
                            x = with(density) { (-panelOrigin.value.x).toDp() },
                            y = with(density) { (-panelOrigin.value.y).toDp() },
                        )
                        .blur(panel.blurRadiusDp.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(tintColor.copy(alpha = effectiveOpacity))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.inject_text_title),
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            headerActions()
        }
        // 一句话说明当前面板的用法，让"上面是分组、下面是条目"一眼分得清。
        Text(
            text = stringResource(R.string.inject_text_panel_hint),
            style = MaterialTheme.typography.labelSmall,
            color = mutedColor,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        // 分组标签：先把第一行排满再换行（FlowRow 自然流式），最多显示「分组行数」行；
        // 超出宽度的部分仍可横向滑动。
        InjectTextGroupChipsRow(
            groups = groups,
            selectedGroupId = selectedGroupId,
            groupRows = panel.groupRows.coerceIn(
                InjectTextPanelLimits.MIN_GROUP_ROWS,
                InjectTextPanelLimits.MAX_GROUP_ROWS,
            ),
            hoveredGroupId = hoveredGroupId,
            contentColor = contentColor,
            mutedColor = mutedColor,
            interactive = interactive,
            editLabel = stringResource(R.string.inject_text_tag_edit_action),
            onSelectGroup = onSelectGroup,
            onAddGroup = onAddGroup,
            onEditGroup = onEditGroup,
            onReorderGroups = onReorderGroups,
            onReorderGroupsDone = onReorderGroupsDone,
            onRegisterHit = onRegisterHit,
        )
        Spacer(modifier = Modifier.height(8.dp))
        // ---- 分组内的两层标签：上区 = 第一层，下区 = 第二层（当前第一层标签的子标签）----
        val level1Tags = injectTextTopLevelTags(tags, selectedGroupId)
        val activeLevel1 = level1Tags.firstOrNull { it.id == selectedTag1Id }
        val level2Tags = injectTextChildTags(tags, activeLevel1?.id)
        val activeLevel2 = level2Tags.firstOrNull { it.id == selectedTag2Id }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            InjectTextTagRow(
                tags = level1Tags,
                selectedTag = activeLevel1,
                allLabel = stringResource(R.string.inject_text_tag_all),
                editLabel = stringResource(R.string.inject_text_tag_edit_action),
                contentColor = contentColor,
                mutedColor = mutedColor,
                interactive = interactive,
                canAdd = true,
                onSelect = onSelectTag1,
                onAdd = onAddTag1,
                onEdit = onEditTag,
                onReorder = { ids -> onReorderTags(null, ids) },
                onReorderDone = { ids -> onReorderTagsDone(null, ids) },
            )
            InjectTextTagRow(
                tags = level2Tags,
                selectedTag = activeLevel2,
                allLabel = stringResource(R.string.inject_text_tag_all),
                editLabel = stringResource(R.string.inject_text_tag_edit_action),
                contentColor = contentColor,
                mutedColor = mutedColor,
                interactive = interactive,
                // 第二层必须有选中的第一层标签才能新增（「全部」时不能新建子标签）。
                canAdd = activeLevel1 != null,
                onSelect = onSelectTag2,
                onAdd = onAddTag2,
                onEdit = onEditTag,
                onReorder = { ids -> onReorderTags(activeLevel1?.id, ids) },
                onReorderDone = { ids -> onReorderTagsDone(activeLevel1?.id, ids) },
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        // 分组区 / 条目区分隔：只有交互面板才画，预览态保持紧凑。
        if (interactive) {
            HorizontalDivider(
                modifier = Modifier.padding(bottom = 8.dp),
                thickness = 0.7.dp,
                color = contentColor.copy(alpha = 0.16f),
            )
        }
        if (interactive) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(panel.gridColumns),
                // 占满面板剩余高度并在内部滚动：条目再多也不会把面板顶出屏幕。
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    Box(
                        modifier = Modifier.onGloballyPositioned { coords ->
                            onRegisterHit("e:${entry.id}", coords.boundsInWindow())
                        },
                    ) {
                        InjectTextEntryTile(
                            entry = entry,
                            contentColor = contentColor,
                            mutedColor = mutedColor,
                            heightDp = panel.entryHeightDp,
                            uniformHeight = panel.entryHeightUniform,
                            nameSizeSp = panel.entryNameSizeSp,
                            previewSizeDp = panel.panelPreviewSizeDp,
                            hovered = entry.id == hoveredEntryId,
                            editing = editing,
                            onClick = { onRunEntry(entry) },
                            onLongClick = { onEditEntry(entry) },
                            onSwipeRightAttachment = onSwipeRightAttachment?.let { cb ->
                                { centerY -> cb(entry, centerY) }
                            },
                            onDragStart = {
                                val started = InjectTextAttachments.startDrag(attachmentDragView, entry)
                                if (!started && entry.type.isAttachment &&
                                    !InjectTextAttachments.share(attachmentContext, entry)
                                ) {
                                    android.widget.Toast.makeText(
                                        attachmentContext,
                                        R.string.inject_text_attachment_drag_failed,
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                    }
                }
                item(key = "__add_entry__") {
                    InjectTextAddTile(
                        contentColor = contentColor,
                        heightDp = panel.entryHeightDp,
                        onClick = onAddEntry,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.chunked(panel.gridColumns).forEach { rowEntries ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowEntries.forEach { entry ->
                            Box(modifier = Modifier.weight(1f)) {
                                InjectTextEntryTile(
                                    entry = entry,
                                    contentColor = contentColor,
                                    mutedColor = mutedColor,
                                    heightDp = panel.entryHeightDp,
                                    uniformHeight = panel.entryHeightUniform,
                                    nameSizeSp = panel.entryNameSizeSp,
                                    previewSizeDp = panel.panelPreviewSizeDp,
                                    hovered = entry.id == hoveredEntryId,
                                    onClick = {},
                                    onLongClick = {},
                                )
                            }
                        }
                        // 补齐这一行剩下的列，避免最后一行被拉宽
                        repeat(panel.gridColumns - rowEntries.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        InjectTextAddTile(
                            contentColor = contentColor,
                            heightDp = panel.entryHeightDp,
                            onClick = {},
                        )
                    }
                    repeat(panel.gridColumns - 1) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
        if (entries.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.inject_text_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor,
            )
        }
    }
        }
}

@Composable
internal fun InjectTextGroupChipsRow(
    groups: List<InjectTextGroup>,
    selectedGroupId: String?,
    contentColor: Color,
    mutedColor: Color,
    interactive: Boolean,
    groupRows: Int = 2,
    editLabel: String = "",
    hoveredGroupId: String? = null,
    onSelectGroup: (String) -> Unit = {},
    onAddGroup: (() -> Unit)? = null,
    onEditGroup: ((InjectTextGroup) -> Unit)? = null,
    onReorderGroups: (List<String>) -> Unit = {},
    onReorderGroupsDone: (List<String>) -> Unit = {},
    /** 设置页：分组名前显示可点击的眼睛（悬浮窗不显示）。 */
    showVisibilityToggle: Boolean = false,
    onVisibilityChange: ((InjectTextGroup, Boolean) -> Unit)? = null,
    onRegisterHit: ((String, androidx.compose.ui.geometry.Rect) -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyGridState()
    val dragOrder = remember { mutableStateListOf<String>() }
    LaunchedEffect(groups) {
        dragOrder.clear()
        dragOrder.addAll(groups.map { it.id })
    }
    val reorderState = rememberReorderableLazyGridState(listState) { from, to ->
        if (!interactive) return@rememberReorderableLazyGridState
        val fromIndex = dragOrder.indexOf(from.key as? String)
        val toIndex = dragOrder.indexOf(to.key as? String)
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            dragOrder.add(toIndex, dragOrder.removeAt(fromIndex))
            onReorderGroups(dragOrder.toList())
        }
    }
    val rows = groupRows.coerceIn(
        InjectTextPanelLimits.MIN_GROUP_ROWS,
        InjectTextPanelLimits.MAX_GROUP_ROWS,
    )
    // LazyHorizontalGrid 需要确定高度；按实际字体度量算一行标签精确高度（随系统字号缩放）。
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val chipHeightDp = with(density) {
        textMeasurer.measure(
            text = AnnotatedString("字国Ag"), // i18n-ignore
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        ).size.height.toDp()
    } + 12.dp
    val gridHeight = chipHeightDp * rows + 6.dp * (rows - 1)
    val selectedGroup = groups.firstOrNull { it.id == selectedGroupId }
    LazyHorizontalGrid(
        rows = GridCells.Fixed(rows),
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .height(gridHeight),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(groups, key = { it.id }) { group ->
            ReorderableItem(state = reorderState, key = group.id) {
                val dragModifier = if (interactive) {
                    Modifier.longPressDraggableHandle(
                        onDragStarted = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragStopped = { onReorderGroupsDone(dragOrder.toList()) },
                    )
                } else {
                    Modifier
                }
                val chipContent: @Composable () -> Unit = {
                    InjectTextGroupChip(
                        name = group.name,
                        selected = group.id == selectedGroupId,
                        hovered = group.id == hoveredGroupId,
                        contentColor = contentColor,
                        mutedColor = mutedColor,
                        onClick = { if (interactive) onSelectGroup(group.id) },
                        onLongClick = null,
                        modifier = dragModifier,
                        visibleIcon = if (showVisibilityToggle) group.visible else null,
                        onToggleVisible = if (
                            showVisibilityToggle && interactive && onVisibilityChange != null
                        ) {
                            { onVisibilityChange(group, !group.visible) }
                        } else {
                            null
                        },
                        dimmed = showVisibilityToggle && !group.visible,
                    )
                }
                if (onRegisterHit != null) {
                    Box(
                        modifier = Modifier.onGloballyPositioned { coords ->
                            onRegisterHit("g:${group.id}", coords.boundsInWindow())
                        },
                    ) { chipContent() }
                } else {
                    chipContent()
                }
            }
        }
        if (interactive && selectedGroup != null && onEditGroup != null && editLabel.isNotEmpty()) {
            item(key = "group_edit") {
                InjectTextGroupChip(
                    name = editLabel,
                    selected = false,
                    hovered = false,
                    contentColor = contentColor,
                    mutedColor = mutedColor,
                    onClick = { onEditGroup(selectedGroup) },
                    onLongClick = null,
                )
            }
        }
        if (onAddGroup != null) {
            item(key = "group_add") {
                InjectTextGroupChip(
                    name = "+",
                    selected = false,
                    hovered = false,
                    contentColor = contentColor,
                    mutedColor = mutedColor,
                    onClick = { if (interactive) onAddGroup() },
                    onLongClick = null,
                )
            }
        }
    }
}

@Composable
internal fun InjectTextGroupChip(
    name: String,
    selected: Boolean,
    hovered: Boolean = false,
    contentColor: Color,
    mutedColor: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** null = 不显示眼睛；true/false = 当前是否在悬浮窗可见（设置页）。 */
    visibleIcon: Boolean? = null,
    onToggleVisible: (() -> Unit)? = null,
    dimmed: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .then(modifier)
            .clip(shape)
            .background(
                when {
                    !enabled -> contentColor.copy(alpha = 0.04f)
                    selected -> contentColor.copy(alpha = if (dimmed) 0.10f else 0.24f)
                    hovered -> contentColor.copy(alpha = if (dimmed) 0.08f else 0.18f)
                    else -> contentColor.copy(alpha = if (dimmed) 0.04f else 0.10f)
                },
            )
            .then(
                if (hovered && !selected && enabled) {
                    Modifier.border(
                        width = 1.dp,
                        color = contentColor.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(50),
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (visibleIcon != null) {
                Icon(
                    imageVector = if (visibleIcon) {
                        Icons.Outlined.Visibility
                    } else {
                        Icons.Outlined.VisibilityOff
                    },
                    contentDescription = stringResource(R.string.inject_text_group_visible),
                    tint = if (visibleIcon && !dimmed) contentColor else mutedColor.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(enabled = enabled && onToggleVisible != null) {
                            onToggleVisible?.invoke()
                        },
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    !enabled -> mutedColor.copy(alpha = 0.45f)
                    dimmed -> mutedColor.copy(alpha = 0.55f)
                    selected || hovered -> contentColor
                    else -> mutedColor
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 一行标签：固定「全部」在左，标签可横向滚动，长按拖动只在同一层内排序（同 parentId），
 * 最后是当前选中标签的「编辑」入口（重命名 / 删除）与「+」新增按钮。
 */
@Composable
internal fun InjectTextTagRow(
    tags: List<InjectTextTag>,
    selectedTag: InjectTextTag?,
    allLabel: String,
    editLabel: String,
    contentColor: Color,
    mutedColor: Color,
    interactive: Boolean,
    canAdd: Boolean,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onEdit: (InjectTextTag) -> Unit,
    onReorder: (List<String>) -> Unit,
    onReorderDone: (List<String>) -> Unit,
    /** 编辑条目的选择器里隐藏「编辑」「+」按钮（只用来选标签）。 */
    showAdd: Boolean = true,
    showEdit: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    // 拖动过程中的本地顺序：onMove 连续触发时以它为准，松手也按它落盘
    // （不用外部 tags 的最新闭包，避免最后一帧顺序丢步）。
    val dragOrder = remember { mutableStateListOf<String>() }
    LaunchedEffect(tags) {
        dragOrder.clear()
        dragOrder.addAll(tags.map { it.id })
    }
    val reorderState = rememberReorderableLazyRowState(listState) { from, to ->
        if (!interactive) return@rememberReorderableLazyRowState
        val fromIndex = dragOrder.indexOf(from.key as? String)
        val toIndex = dragOrder.indexOf(to.key as? String)
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            dragOrder.add(toIndex, dragOrder.removeAt(fromIndex))
            onReorder(dragOrder.toList())
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        InjectTextGroupChip(
            name = allLabel,
            selected = selectedTag == null,
            hovered = false,
            contentColor = contentColor,
            mutedColor = mutedColor,
            onClick = { if (interactive) onSelect(null) },
            onLongClick = null,
        )
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(tags, key = { it.id }) { tag ->
                ReorderableItem(state = reorderState, key = tag.id) {
                    val dragModifier = if (interactive) {
                        Modifier.longPressDraggableHandle(
                            onDragStarted = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragStopped = { onReorderDone(dragOrder.toList()) },
                        )
                    } else {
                        Modifier
                    }
                    InjectTextGroupChip(
                        name = tag.name,
                        selected = tag.id == selectedTag?.id,
                        hovered = false,
                        contentColor = contentColor,
                        mutedColor = mutedColor,
                        onClick = { if (interactive) onSelect(tag.id) },
                        onLongClick = null,
                        modifier = dragModifier,
                    )
                }
            }
        }
        if (showEdit && interactive && selectedTag != null) {
            InjectTextGroupChip(
                name = editLabel,
                selected = false,
                hovered = false,
                contentColor = contentColor,
                mutedColor = mutedColor,
                onClick = { onEdit(selectedTag) },
                onLongClick = null,
            )
        }
        if (showAdd) {
            InjectTextGroupChip(
                name = "+",
                selected = false,
                hovered = false,
                contentColor = contentColor,
                mutedColor = mutedColor,
                onClick = { if (interactive && canAdd) onAdd() },
                onLongClick = null,
                enabled = interactive && canAdd,
            )
            }
        }
    }

@Composable
internal fun InjectTextEntryTile(
    entry: InjectTextEntry,
    contentColor: Color,
    mutedColor: Color,
    heightDp: Float,
    /** true：固定高度，不随文字/预览内容撑高。 */
    uniformHeight: Boolean = false,
    nameSizeSp: Float,
    previewSizeDp: Float = 44f,
    hovered: Boolean = false,
    /** 编辑模式下在右上角显示铅笔标识。 */
    editing: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDragStart: (() -> Unit)? = null,
    /** 附件条目右滑回调（参数为条目中心屏幕 y）；null 时不启用右滑。 */
    onSwipeRightAttachment: ((Float?) -> Unit)? = null,
    /** 设置页条目网格由外层统一处理单击/长按拖动时关闭自身手势。 */
    longClickEnabled: Boolean = true,
    /** false 时只负责外观，点击和拖动由外层包装器分发。 */
    gestureEnabled: Boolean = true,
) {
    // 名称也支持占位符：面板上显示**展开后的实际结果**，而不是 `${date}` 字面量。
    // remember 一次即可，格子每帧重组时不必反复读剪贴板/格式化日期。
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val expandedNameState = produceState(
        initialValue = entry.name,
        entry.name,
        entry.regexText,
        entry.regexPattern,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            InjectTextPlaceholders.expand(
                context.applicationContext,
                entry.name,
                regexText = entry.regexText,
                regexPattern = entry.regexPattern,
            ).replace(InjectTextPlaceholders.CURSOR_MARKER, "")
        }
    }
    val expandedName = expandedNameState.value
    val displayName = remember(entry.name, entry.content, expandedName) {
        InjectTextAttachments.displayName(entry, expandedName)
    }
    val shape = RoundedCornerShape(14.dp)
    val tileCenterY = remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    Box(
        modifier = Modifier
            .then(
                if (uniformHeight) Modifier.height(heightDp.dp)
                else Modifier.heightIn(min = heightDp.dp),
            )
            .onGloballyPositioned { coords ->
                tileCenterY.value = coords.positionInWindow().y + coords.size.height / 2f
            }
            .pointerInput(entry.id, entry.content, entry.subItems) {
                if ((entry.type.isAttachment || entry.subItems.isNotEmpty()) &&
                    onSwipeRightAttachment != null
                ) {
                    var dragged = 0f
                    var fired = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragged = 0f
                            fired = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            dragged += dragAmount
                            if (!fired && dragged > 48.dp.toPx()) {
                                change.consume()
                                fired = true
                                onSwipeRightAttachment(tileCenterY.value)
                            }
                        },
                    )
                }
            }
            .fillMaxWidth()
            .clip(shape)
            .background(contentColor.copy(alpha = 0.10f))
            .border(
                width = if (hovered) 2.dp else 1.dp,
                color = if (hovered) contentColor.copy(alpha = 0.85f) else contentColor.copy(alpha = 0.18f),
                shape = shape,
            )
            .then(
                when {
                    !gestureEnabled -> Modifier
                    longClickEnabled -> Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = {
                            if (onDragStart != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDragStart()
                            } else {
                                onLongClick()
                            }
                        },
                    )
                    else -> Modifier.clickable(onClick = onClick)
                },
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        if (entry.type.isAttachment) {
            InjectTextAttachmentEntryContent(
                entry = entry,
                displayName = displayName,
                nameSizeSp = nameSizeSp,
                previewSizeDp = previewSizeDp,
                contentColor = contentColor,
            )
        } else {
            Text(
                text = displayName.ifBlank { entry.content.take(12) },
                color = contentColor,
                fontSize = nameSizeSp.sp,
                lineHeight = (nameSizeSp * 1.2f).sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(),
            )
        }
        if (editing) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(contentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun InjectTextAddTile(contentColor: Color, heightDp: Float, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .height(heightDp.dp)
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, contentColor.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+",
            style = MaterialTheme.typography.headlineSmall,
            color = contentColor,
        )
    }
}
