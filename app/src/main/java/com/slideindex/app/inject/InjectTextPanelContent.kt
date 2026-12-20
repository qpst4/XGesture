package com.slideindex.app.inject

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R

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
@Composable
fun InjectTextPanelContent(
    groups: List<InjectTextGroup>,
    selectedGroupId: String?,
    entries: List<InjectTextEntry>,
    panel: InjectTextPanelSettings,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onSelectGroup: (String) -> Unit = {},
    onAddGroup: () -> Unit = {},
    onEditGroup: (InjectTextGroup) -> Unit = {},
    onAddEntry: () -> Unit = {},
    onEditEntry: (InjectTextEntry) -> Unit = {},
    onRunEntry: (InjectTextEntry) -> Unit = {},
    /** 命中区登记：把每个分组标签 / 条目的窗口内矩形报给宿主，供持续触发的指针命中用。 */
    onRegisterHit: (key: String, rect: androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
    /** 持续触发时手指悬停的条目 id（高亮用）。 */
    hoveredEntryId: String? = null,
    /** 持续触发时手指悬停的分组 id（划过去就高亮，切组成功后会变成选中态）。 */
    hoveredGroupId: String? = null,
    /** 手指当前是否落在面板范围内：给整块面板加一圈描边，明确"手势已经进面板了"。 */
    pointerOnPanel: Boolean = false,
    headerActions: @Composable RowScope.() -> Unit = {},
) {
    // 自适应：底色跟随系统亮/暗主题（也可手动指定色），
    // 正文字色再按底色亮度挑深/浅，不再写死主题色——换了浅色底也不会白字糊成一片。
    val tintColor = Color(panel.effectiveTintArgb(androidx.compose.foundation.isSystemInDarkTheme()))
    val luminance = 0.299f * tintColor.red + 0.587f * tintColor.green + 0.114f * tintColor.blue
    val contentColor = if (luminance > 0.55f) Color(0xFF141414) else Color.White
    val mutedColor = contentColor.copy(alpha = 0.72f)
    Column(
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
            .clip(RoundedCornerShape(22.dp))
            .then(
                if (pointerOnPanel) {
                    Modifier.border(
                        width = 2.dp,
                        color = contentColor.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(22.dp),
                    )
                } else {
                    Modifier
                },
            )
            .background(tintColor.copy(alpha = panel.opacity))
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
        // 分组标签：固定最多显示「分组行数」行，其余列可横向滑动，任何分组都不会被裁掉不可达。
        val groupRows = panel.groupRows.coerceIn(
            InjectTextPanelLimits.MIN_GROUP_ROWS,
            InjectTextPanelLimits.MAX_GROUP_ROWS,
        )
        // LazyHorizontalGrid 需要确定高度；按实际字体度量算出一行标签的精确高度（随系统字号缩放）。
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        val chipHeightDp = with(density) {
            textMeasurer.measure(
                text = AnnotatedString("字国Ag"), // i18n-ignore
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            ).size.height.toDp()
        } + 12.dp
        val groupGridHeight = chipHeightDp * groupRows + 6.dp * (groupRows - 1)
        LazyHorizontalGrid(
            rows = GridCells.Fixed(groupRows),
            modifier = Modifier
                .fillMaxWidth()
                .height(groupGridHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(groups, key = { "group_${it.id}" }) { group ->
                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        onRegisterHit(
                            "g:${group.id}",
                            coords.boundsInWindow(),
                        )
                    },
                ) {
                    InjectTextGroupChip(
                        name = group.name,
                        selected = group.id == selectedGroupId,
                        hovered = group.id == hoveredGroupId,
                        contentColor = contentColor,
                        mutedColor = mutedColor,
                        onClick = { if (interactive) onSelectGroup(group.id) },
                        onLongClick = if (interactive) ({ onEditGroup(group) }) else null,
                    )
                }
            }
            // 新建分组：只有一个「+」，不再占一整条文字的宽度。
            item(key = "group_add") {
                InjectTextGroupChip(
                    name = "+",
                    selected = false,
                    contentColor = contentColor,
                    mutedColor = mutedColor,
                    onClick = { if (interactive) onAddGroup() },
                    onLongClick = null,
                )
            }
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
                            nameSizeSp = panel.entryNameSizeSp,
                            hovered = entry.id == hoveredEntryId,
                            onClick = { onRunEntry(entry) },
                            onLongClick = { onEditEntry(entry) },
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
                                    nameSizeSp = panel.entryNameSizeSp,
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

@Composable
private fun InjectTextGroupChip(
    name: String,
    selected: Boolean,
    hovered: Boolean = false,
    contentColor: Color,
    mutedColor: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                when {
                    selected -> contentColor.copy(alpha = 0.24f)
                    hovered -> contentColor.copy(alpha = 0.18f)
                    else -> contentColor.copy(alpha = 0.10f)
                },
            )
            .then(
                if (hovered && !selected) {
                    Modifier.border(
                        width = 1.dp,
                        color = contentColor.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(50),
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected || hovered) contentColor else mutedColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun InjectTextEntryTile(
    entry: InjectTextEntry,
    contentColor: Color,
    mutedColor: Color,
    heightDp: Float,
    nameSizeSp: Float,
    hovered: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // 名称也支持占位符：面板上显示**展开后的实际结果**，而不是 `${date}` 字面量。
    // remember 一次即可，格子每帧重组时不必反复读剪贴板/格式化日期。
    val context = androidx.compose.ui.platform.LocalContext.current
    val displayName = remember(entry.name) {
        InjectTextPlaceholders.expand(context, entry.name)
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .height(heightDp.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(contentColor.copy(alpha = 0.10f))
            .border(
                width = if (hovered) 2.dp else 1.dp,
                color = if (hovered) contentColor.copy(alpha = 0.85f) else contentColor.copy(alpha = 0.18f),
                shape = shape,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = displayName.ifBlank { entry.content.take(12) },
            color = contentColor,
            fontSize = nameSizeSp.sp,
            lineHeight = (nameSizeSp * 1.2f).sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                // 给右下角角标留位置：名字最多铺到角标左边
                .fillMaxWidth(),
        )
        // 类型角标固定在**右下角**，用单字母（网格窄，写"纯文本 / Shell 命令"会挤成两行）。
        Text(
            text = if (entry.type == InjectTextEntryType.SHELL) {
                stringResource(R.string.inject_text_type_shell_badge)
            } else {
                stringResource(R.string.inject_text_type_text_badge)
            },
            style = MaterialTheme.typography.labelSmall,
            color = mutedColor,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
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
