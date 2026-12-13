package com.slideindex.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.slideindex.app.R
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.ui.compose.appChecklistItems
import com.slideindex.app.ui.compose.collectPickerAppsAsState
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.widget.component.launcher.AppLauncherPrefs
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * 「应用启动器 → 常用应用」Miuix 选择与排序页。
 *
 * 复用 `SettingsLazyScreenScaffoldWithExpandableSearch` + `appChecklistItems` +
 * `ReorderableItem` 网格预览（与搜索面板固定应用页一致）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppLauncherFavoriteAppsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val allApps by collectPickerAppsAsState(includeClones = true)
    var selectedTargets by remember { mutableStateOf(AppLauncherPrefs.readConfig(context).favoriteApps) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(allApps) {
        if (allApps.isNotEmpty()) isLoading = false
    }

    fun saveSelection(next: List<String>) {
        val normalized = next.distinct()
        selectedTargets = normalized
        AppLauncherPrefs.setFavoriteApps(context, normalized)
    }

    val selectedKeys = remember(selectedTargets) { selectedTargets.toSet() }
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

    val orderedSelected = remember(selectedTargets, allApps) {
        val byKey = allApps.associateBy { AppTarget.encode(it.packageName, it.cloneUserId) }
        selectedTargets.mapNotNull { key -> byKey[key]?.let { key to it.label } }
    }

    val loadingText = stringResource(R.string.loading)
    val emptyAppsText = stringResource(R.string.no_apps)
    val orderTitle = stringResource(R.string.search_panel_pinned_order_title)
    val allAppsTitle = stringResource(R.string.app_launcher_fav_all_apps_count, selectedKeys.size, allApps.size)

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = stringResource(R.string.app_launcher_favorite_apps_title),
        pageHint = stringResource(R.string.app_launcher_favorite_apps_hint),
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onBack = onBack,
    ) {
        if (orderedSelected.isNotEmpty()) {
            item(key = "launcher-fav-order-card") {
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
                                // material3 Text 读的是 material3 的 LocalContentColor，
                                // 而外层 CardSegment 下发的是 miuix 的 —— 不传色就落到默认黑。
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
                        LaunchedEffect(selectedTargets) {
                            if (dragOrder != null && dragOrder == selectedTargets) {
                                dragOrder = null
                            }
                        }
                        val displayKeys = dragOrder ?: selectedTargets
                        val columnCount = 4
                        val rowCount = ((displayKeys.size + columnCount - 1) / columnCount).coerceAtLeast(1)
                        val iconSize = 44.dp
                        val cellHeight = iconSize + 22.dp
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
                        val appRepository = rememberAppRepository()
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            state = gridState,
                            userScrollEnabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cellHeight * rowCount),
                        ) {
                            items(displayKeys, key = { it }) { targetKey ->
                                val packageName = targetKey.substringBefore('\u0002')
                                val label = orderedSelected.firstOrNull { it.first == targetKey }?.second
                                    ?: packageName
                                val iconBitmap = remember(packageName) {
                                    appRepository.launchIconDrawable(packageName)?.toBitmap(96, 96)?.asImageBitmap()
                                }
                                ReorderableItem(state = reorderState, key = targetKey) { _ ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(cellHeight)
                                            .longPressDraggableHandle(
                                                onDragStarted = {
                                                    dragOrder = selectedTargets
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDragStopped = {
                                                    dragOrder?.let { saveSelection(it) }
                                                    dragOrder = null
                                                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                                },
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Box {
                                            if (iconBitmap != null) {
                                                Image(
                                                    bitmap = iconBitmap,
                                                    contentDescription = label,
                                                    modifier = Modifier
                                                        .size(iconSize)
                                                        .clip(RoundedCornerShape(11.dp)),
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 4.dp, y = (-4).dp)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                    .clickable {
                                                        saveSelection(selectedTargets.filterNot { it == targetKey })
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = stringResource(R.string.app_launcher_favorite_apps_remove),
                                                    modifier = Modifier.size(11.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp),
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
            key = "launcher-fav-all-title",
            title = allAppsTitle,
        )

        appChecklistItems(
            apps = visibleApps,
            selectedKeys = selectedKeys,
            isLoading = isLoading,
            loadingText = loadingText,
            emptyText = emptyAppsText,
            keyOf = { AppTarget.encode(it.packageName, it.cloneUserId) },
            onToggle = { _, targetKey ->
                if (targetKey in selectedKeys) {
                    saveSelection(selectedTargets.filterNot { it == targetKey })
                } else {
                    saveSelection(selectedTargets + targetKey)
                }
            },
        )
    }
}
