package com.slideindex.app.ui.dock

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.dock.DockTogglePanelIcon
import com.slideindex.app.settings.DockPinnedItem
import com.slideindex.app.settings.DockSettingsStore
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.gestureActionTypeOutlinedIcon
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import com.slideindex.app.ui.miuix.MiuixSettingsScreenScaffold
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Dock 固定功能列表页：
 * - 每行独立圆角卡片（参考热点资讯数据源页）；
 * - 右侧为启停开关 + 三横线按住即拖把手；
 * - 长按左侧内容区弹出跟手玻璃菜单（替换动作 / 删除，其中「最小化 Dock 栏」与「应用抽屉」禁止删除）；
 * - 右下角使用 Miuix GlassFloatingActionButton 添加新功能。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockPinnedActionsScreen(
    onBack: () -> Unit,
    onAddAction: () -> Unit,
    onReplaceAction: (itemId: String) -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        DockSettingsStore.read(context)
    }
    val config by DockSettingsStore.config.collectAsStateWithLifecycle()
    val persistedItems = remember(config.pinnedItems) {
        config.pinnedItems.filter { it.actionType != GestureActionType.NONE }
    }

    var dragOrder by remember { mutableStateOf(persistedItems) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(persistedItems, isDragging) {
        if (!isDragging) {
            dragOrder = persistedItems
        }
    }

    var menuTarget by remember { mutableStateOf<DockPinnedItem?>(null) }
    var lastMenuTarget by remember { mutableStateOf<DockPinnedItem?>(null) }
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
        val toKey = to.key as? String ?: return@rememberReorderableLazyListState
        val fromIdx = dragOrder.indexOfFirst { it.id == fromKey }
        val toIdx = dragOrder.indexOfFirst { it.id == toKey }
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
            dragOrder = dragOrder.toMutableList().apply {
                add(toIdx, removeAt(fromIdx))
            }
        }
    }

    MiuixSettingsScreenScaffold(
        title = stringResource(R.string.dock_pinned_actions_title),
        onBack = onBack,
        listState = listState,
        bottomContentPadding = bottomContentPadding,
        contentTopPadding = MiuixTopBarContentDefaults.ContentTopPadding,
        fabInset = MiuixSettingsFabInset,
        floatingActionButton = {
            GlassFloatingActionButton(
                onClick = onAddAction,
                backdrop = LocalMiuixScreenBackdrop.current,
                shape = remember { GlassShape(18.dp) },
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.dock_manage_pinned_actions_title),
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
            }
        },
    ) {
        if (dragOrder.isEmpty()) {
            groupedCardItems(
                keyPrefix = "dock_pinned_empty",
                items = listOf(
                    settingsCardScopeItem("empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixText(
                                text = stringResource(R.string.dock_pinned_actions_empty),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    },
                ),
            )
        } else {
            items(dragOrder, key = { it.id }) { item ->
                ReorderableItem(reorderState, key = item.id) { _ ->
                    val action = remember(item.actionTypeId, item.actionPayload) { item.toGestureAction() }
                    val title = remember(item.label, item.actionTypeId, item.actionPayload) {
                        item.label.takeIf { it.isNotBlank() } ?: gestureActionLabelText(context, action)
                    }
                    var contentBounds by remember { mutableStateOf(Rect.Zero) }
                    var pressPosition by remember { mutableStateOf(Offset.Zero) }

                    CardSegment(
                        isFirst = true,
                        isLast = true,
                        outerHorizontalPadding = 12.dp,
                        outerBottomPadding = 12.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 仅左侧内容区响应长按菜单并记录跟手按下点，避免与右侧开关和拖拽把手冲突
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .onGloballyPositioned { coords -> contentBounds = coords.boundsInWindow() }
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                if (event.type == PointerEventType.Press) {
                                                    event.changes.firstOrNull()?.let { pressPosition = it.position }
                                                }
                                            }
                                        }
                                    }
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val point = contentBounds.topLeft + pressPosition
                                            menuAnchor = Rect(point.x, point.y, point.x, point.y)
                                            menuTarget = item
                                        },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (action.type == GestureActionType.TOGGLE_DOCK) {
                                    DockTogglePanelIcon(
                                        edge = config.edge,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        sizeDp = 24.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = gestureActionTypeOutlinedIcon(action.type),
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                ) {
                                    MiuixText(
                                        text = title,
                                        style = MiuixTheme.textStyles.title4,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    MiuixText(
                                        text = stringResource(
                                            if (item.enabled) R.string.dock_pinned_item_enabled
                                            else R.string.dock_pinned_item_disabled,
                                        ),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Switch(
                                checked = item.enabled,
                                onCheckedChange = { checked ->
                                    val next = dragOrder.map {
                                        if (it.id == item.id) it.copy(enabled = checked) else it
                                    }
                                    dragOrder = next
                                    DockSettingsStore.update(context) { it.copy(pinnedItems = next) }
                                },
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .draggableHandle(
                                        onDragStarted = {
                                            isDragging = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragStopped = {
                                            isDragging = false
                                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                            val committed = dragOrder
                                            DockSettingsStore.update(context) { it.copy(pinnedItems = committed) }
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                SymbolsIcon(
                                    name = "Menu",
                                    size = 22.dp,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    contentDescription = stringResource(R.string.dock_drag_handle),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val shownTarget = menuTarget ?: lastMenuTarget
    if (menuTarget != null) lastMenuTarget = menuTarget
    val shownAnchor = menuAnchor
    if (shownTarget != null && shownAnchor != null) {
        val target = shownTarget
        val isProtected = target.actionType == GestureActionType.TOGGLE_DOCK ||
            target.actionType == GestureActionType.DOCK_APP_DRAWER
        MiuixGlassDropdownMenu(
            expanded = menuTarget != null,
            onDismissRequest = { menuTarget = null },
            anchorBounds = shownAnchor,
            items = listOf(
                DropdownItem(
                    text = stringResource(R.string.dock_replace_action),
                    onClick = { onReplaceAction(target.id) },
                ),
                DropdownItem(
                    text = stringResource(R.string.dock_delete_action),
                    enabled = !isProtected,
                    onClick = {
                        if (!isProtected) {
                            val next = dragOrder.filterNot { it.id == target.id }
                            dragOrder = next
                            DockSettingsStore.update(context) { it.copy(pinnedItems = next) }
                        }
                    },
                ),
            ),
        )
    }
}
