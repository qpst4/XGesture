package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.settings.SearchPanelPinnedAppsCodec
import com.slideindex.app.ui.compose.appChecklistItems
import com.slideindex.app.ui.compose.collectPickerAppsAsState
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

private sealed interface PinnedPreviewEntry {
    val key: String
    val label: String

    data class App(
        override val key: String,
        override val label: String,
    ) : PinnedPreviewEntry

    data class Action(
        override val key: String,
        val action: GestureAction,
        override val label: String,
    ) : PinnedPreviewEntry
}

/**
 * 搜索面板「固定项目」选择页（应用 + 动作 + 快捷方式）。
 *
 * - 下方复用 [appChecklistItems] 支持快速批量勾选应用；
 * - 顶部操作栏提供「添加动作 / 快捷方式」入口，复用 [GestureActionPickerScreen]；
 * - 顶部「显示顺序」预览卡支持混合长按拖拽排序，动作/快捷方式条目带右上角移除角标。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchPanelPinnedAppsScreen(
    selectedTargets: List<String>,
    onBack: () -> Unit,
    onSetSelection: (List<String>) -> Unit,
    onAddAction: () -> Unit = {},
    /** 与搜索面板引擎区同口径的列数（预览网格用它，保证所见即所得）。 */
    columns: Int = 4,
) {
    val context = LocalContext.current
    val allApps by collectPickerAppsAsState(includeClones = true)
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(allApps) {
        if (allApps.isNotEmpty()) isLoading = false
    }

    val selectedKeys = remember(selectedTargets) { selectedTargets.toSet() }
    val selectedAppCount = remember(selectedTargets) {
        selectedTargets.count { !SearchPanelPinnedAppsCodec.isActionTarget(it) }
    }
    val visibleApps = remember(allApps, searchQuery) {
        val query = searchQuery.trim().lowercase()
        allApps
            .filter { app ->
                if (query.isEmpty()) return@filter true
                app.label.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query) ||
                    app.pinyinKey.contains(query)
            }
            .sortedBy { it.pinyinKey }
    }
    val visibleKeys = remember(visibleApps) {
        visibleApps.map { AppTarget.encode(it.packageName, it.cloneUserId) }
    }
    val limitText = stringResource(R.string.search_panel_pinned_apps_limit, SearchPanelPinnedAppsCodec.MAX_ENTRIES)
    val sectionTitle = stringResource(
        R.string.search_panel_pinned_apps_section_count,
        selectedAppCount,
        allApps.size,
    )
    // `LazyListScope` 里的 lambda 不是 composable，文案必须在组合期先取好。
    val loadingText = stringResource(R.string.loading)
    val emptyAppsText = stringResource(R.string.no_apps)
    val orderTitle = stringResource(R.string.search_panel_pinned_order_title)

    // 已固定项按"显示顺序"列出：同时包含应用、动作、快捷方式。
    val orderedSelected = remember(selectedTargets, allApps, context) {
        val byKey = allApps.associateBy { AppTarget.encode(it.packageName, it.cloneUserId) }
        selectedTargets.mapNotNull { key ->
            if (SearchPanelPinnedAppsCodec.isActionTarget(key)) {
                val action = SearchPanelPinnedAppsCodec.decodeAction(key) ?: return@mapNotNull null
                val label = runCatching { gestureActionLabelText(context, action) }
                    .getOrDefault(action.type.name)
                PinnedPreviewEntry.Action(key = key, action = action, label = label)
            } else {
                byKey[key]?.let { PinnedPreviewEntry.App(key = key, label = it.label) }
            }
        }
    }

    // 存储里可能留着已卸载应用的键：应用列表加载完成后只清掉失效的**应用**键，
    // 动作 / 快捷方式条目必须原样保留（它们不在 allApps 里）。
    LaunchedEffect(allApps, isLoading) {
        if (!isLoading && allApps.isNotEmpty()) {
            val resolved = orderedSelected.map { it.key }
            if (resolved != selectedTargets) {
                onSetSelection(resolved)
            }
        }
    }

    fun toggle(target: String, selected: Boolean) {
        if (selected) {
            onSetSelection(selectedTargets.filterNot { it == target })
            return
        }
        if (selectedTargets.size >= SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
            Toast.makeText(context, limitText, Toast.LENGTH_SHORT).show()
            return
        }
        onSetSelection(SearchPanelPinnedAppsCodec.normalize(selectedTargets + target))
    }

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.search_panel_pinned_apps_pick_title),
        pageHint = stringResource(R.string.search_panel_pinned_apps_pick_hint),
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onBack = onBack,
        extraActions = {
            if (selectedKeys.size < SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                MiuixTopBarIconButton(onClick = onAddAction) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.search_panel_pinned_add_action),
                    )
                }
            }
            if (visibleApps.isNotEmpty() && selectedKeys.size < SearchPanelPinnedAppsCodec.MAX_ENTRIES) {
                MiuixTopBarIconButton(
                    onClick = {
                        onSetSelection(
                            SearchPanelPinnedAppsCodec.normalize(selectedTargets + visibleKeys),
                        )
                    },
                ) {
                    Icon(
                        Icons.Default.SelectAll,
                        contentDescription = stringResource(R.string.holographic_apps_select_all),
                    )
                }
            }
        },
    ) {
        if (orderedSelected.isNotEmpty()) {
            item(key = "pinned-order-card") {
                // 照搬「搜索引擎预览卡」的形态：一张卡、顶部标题+计数+拖动提示，下面一行图标。
                CardSegment(isFirst = true, isLast = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = orderTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MiuixTheme.colorScheme.onSurfaceContainer,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.search_panel_pinned_drag_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${orderedSelected.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                            )
                        }
                        val haptic = LocalHapticFeedback.current
                        var dragOrder by remember { mutableStateOf<List<String>?>(null) }
                        // 松手后父级写盘是异步的：这段窗口里必须继续用拖完的顺序显示，
                        // 否则会先闪回旧顺序、等 DataStore 回来再跳一次（用户实测的“回原位置”）。
                        LaunchedEffect(selectedTargets) {
                            if (dragOrder != null && dragOrder == selectedTargets) {
                                dragOrder = null
                            }
                        }
                        val entryByKey = remember(orderedSelected) {
                            orderedSelected.associateBy { it.key }
                        }
                        val displayKeys = (dragOrder ?: selectedTargets).filter { it in entryByKey }
                        val columnCount = columns.coerceIn(3, 8)
                        val rowCount = ((displayKeys.size + columnCount - 1) / columnCount)
                            .coerceAtLeast(1)
                        val iconSize = com.slideindex.app.overlay.pickresult
                            .searchIconSizeForColumns(columnCount)
                        val cellHeight = iconSize + 24.dp
                        val gridState = rememberLazyGridState()
                        val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
                            val fromId = from.key as? String ?: return@rememberReorderableLazyGridState
                            val toId = to.key as? String ?: return@rememberReorderableLazyGridState
                            val current = dragOrder ?: selectedTargets
                            val fromIndex = current.indexOf(fromId)
                            val toIndex = current.indexOf(toId)
                            if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
                                dragOrder = current.toMutableList().apply {
                                    add(toIndex, removeAt(fromIndex))
                                }
                            }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            state = gridState,
                            userScrollEnabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cellHeight * rowCount),
                        ) {
                            items(displayKeys, key = { it }) { key ->
                                val entry = entryByKey[key] ?: return@items
                                ReorderableItem(state = reorderState, key = key) { _ ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        // 拖动手柄只挂在图标上（和搜索引擎预览卡一致）。
                                        Box {
                                            Box(
                                                modifier = Modifier.longPressDraggableHandle(
                                                    onDragStarted = {
                                                        dragOrder = selectedTargets
                                                        haptic.performHapticFeedback(
                                                            HapticFeedbackType.LongPress,
                                                        )
                                                    },
                                                    onDragStopped = {
                                                        val order = dragOrder
                                                        if (order != null && order != selectedTargets) {
                                                            onSetSelection(order)
                                                        }
                                                        haptic.performHapticFeedback(
                                                            HapticFeedbackType.GestureEnd,
                                                        )
                                                    },
                                                ),
                                            ) {
                                                when (entry) {
                                                    is PinnedPreviewEntry.App ->
                                                        PinnedPreviewIcon(entry.key, iconSize)
                                                    is PinnedPreviewEntry.Action ->
                                                        PinnedPreviewActionIcon(entry.action, iconSize)
                                                }
                                            }
                                            if (entry is PinnedPreviewEntry.Action) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 4.dp, y = (-4).dp)
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                        .clickable {
                                                            onSetSelection(selectedTargets.filterNot { it == entry.key })
                                                        },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = stringResource(R.string.search_panel_pinned_remove),
                                                        tint = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.size(10.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = entry.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MiuixTheme.colorScheme.onSurfaceContainer,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        settingsLazySmallTitle(
            key = "section-pinned-apps",
            title = sectionTitle,
        )
        appChecklistItems(
            apps = visibleApps,
            selectedKeys = selectedKeys,
            isLoading = isLoading,
            loadingText = loadingText,
            emptyText = emptyAppsText,
            keyOf = { AppTarget.encode(it.packageName, it.cloneUserId) },
            onToggle = { _, target -> toggle(target, target in selectedKeys) },
        )
    }
}

/** 预览卡里的一枚动作 / 快捷方式图标。 */
@Composable
private fun PinnedPreviewActionIcon(
    action: GestureAction,
    size: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = gestureActionIcon(action),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}

/** 预览卡里的一枚应用图标；取不到图标就退回一个占位块。 */
@Composable
private fun PinnedPreviewIcon(key: String, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val packageName = key.substringBefore('\u0002')
    val sizePx = with(androidx.compose.ui.platform.LocalDensity.current) {
        size.toPx().toInt().coerceAtLeast(1)
    }
    var bitmap by remember(packageName, sizePx) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(packageName, sizePx) {
        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // AppIconOverride 只在“有覆盖/被主题收录”时返回值，普通应用必须回退到系统图标。
            runCatching {
                com.slideindex.app.ui.AppIconOverride.bitmap(context, packageName, sizePx)
            }.getOrNull() ?: runCatching {
                context.packageManager.getApplicationIcon(packageName)
                    .toBitmap(sizePx, sizePx)
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(12.dp)
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}
