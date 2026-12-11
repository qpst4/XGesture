package com.slideindex.app.ui.widgetpanel

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixNavigationBackHandler
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.widget.WidgetPanelPage
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 小组件面板列表：和快速启动器 / 快捷轮盘一样，先列表、再进编辑。
 *
 * 以前 `WidgetPanel` 这条导航直接进编辑器，多面板只能在编辑器里用页签切；
 * 排序也只能靠"新建顺序"。这里补上列表 + 拖动排序 + 新建。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetPanelListScreen(
    pages: List<WidgetPanelPage>,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (Long) -> Unit,
    onReorder: (List<WidgetPanelPage>) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var dragOrder by remember { mutableStateOf<List<WidgetPanelPage>?>(null) }
    var pendingOrder by remember { mutableStateOf<List<WidgetPanelPage>?>(null) }
    val displayPages = dragOrder ?: pendingOrder ?: pages

    LaunchedEffect(pages) {
        val pending = pendingOrder ?: return@LaunchedEffect
        if (pages.map { it.id } == pending.map { it.id }) pendingOrder = null
    }

    MiuixNavigationBackHandler(enabled = editing) { editing = false }

    fun commitDragOrder() {
        val order = dragOrder ?: return
        dragOrder = null
        if (order.map { it.id } == pages.map { it.id }) return
        pendingOrder = order
        onReorder(order)
    }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val fromId = (from.key as? String)?.removePrefix("widget-panel-")?.toLongOrNull()
        val toId = (to.key as? String)?.removePrefix("widget-panel-")?.toLongOrNull()
        val current = dragOrder ?: return@rememberReorderableLazyListState
        if (fromId != null && toId != null) {
            val fromIndex = current.indexOfFirst { it.id == fromId }
            val toIndex = current.indexOfFirst { it.id == toId }
            if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
                dragOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            }
        }
    }

    val showFab = !editing

    SettingsScreenScaffold(
        title = stringResource(R.string.widget_panel_settings_title),
        subtitle = stringResource(R.string.widget_panel_list_subtitle),
        onBack = onBack,
        listState = listState,
        actions = {
            MiuixTopBarIconButton(
                onClick = { editing = !editing },
                enabled = editing || displayPages.size > 1,
            ) {
                MiuixSymbolIcon(
                    icon = if (editing) MiuixIcons.Symbol.Ok.at(430f) else MiuixIcons.Symbol.Sort1.at(430f),
                    contentDescription = stringResource(
                        if (editing) R.string.quick_launcher_panel_done else R.string.quick_launcher_panel_sort,
                    ),
                    tint = if (editing) MiuixTheme.colorScheme.primary else LocalContentColor.current,
                )
            }
        },
        floatingActionButton = {
            if (showFab) {
                GlassFloatingActionButton(
                    onClick = onCreate,
                    backdrop = LocalMiuixScreenBackdrop.current,
                    shape = remember { GlassShape(16.dp) },
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.widget_panel_add_page),
                        tint = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
        fabInset = if (showFab) MiuixSettingsFabInset else 0.dp,
    ) {
        displayPages.forEachIndexed { index, page ->
            val itemKey = "widget-panel-${page.id}"
            item(key = itemKey) {
                ReorderableItem(state = reorderState, key = itemKey) { _ ->
                    val haptic = LocalHapticFeedback.current
                    CardSegment(
                        isFirst = index == 0,
                        isLast = index == displayPages.lastIndex,
                        modifier = if (editing) {
                            Modifier.draggableHandle(
                                onDragStarted = {
                                    dragOrder = displayPages.toList()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    commitDragOrder()
                                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                },
                            )
                        } else {
                            Modifier
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !editing) { onOpen(page.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SymbolsIcon(
                                "Widgets",
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp),
                            ) {
                                Text(
                                    text = page.name.ifBlank {
                                        stringResource(R.string.quick_launcher_panel_default_name, index + 1)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.widget_panel_list_item_count,
                                        page.items.size,
                                        page.items.size,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
