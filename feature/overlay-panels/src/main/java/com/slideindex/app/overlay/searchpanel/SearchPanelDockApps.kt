package com.slideindex.app.overlay.searchpanel

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.pickresult.searchIconSizeForColumns
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.gestureActionIcon

/**
 * 搜索面板引擎坞里的「固定项」网格（应用 + 动作 + 快捷方式）。
 *
 * - 列数跟随搜索引擎列数；行数由项目数量自适应（`ceil(数量 / 列数)`），不横向滚动；
 * - 图标尺寸、标签字号、行内均分口径与引擎格一致，最后一行用空位补齐列宽，
 *   保证每一行的小图标都落在与引擎相同的列位上；
 * - 高度随行数变化（不再锁引擎网格高度）：有输入切回引擎时坞会变矮。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchPanelPinnedAppsDock(
    items: List<SearchPanelPinnedItem>,
    settings: AppSettings,
    columns: Int,
    onLaunchApp: (AppInfo, isLongPress: Boolean) -> Unit,
    onAppQuickAction: (AppInfo, SearchPanelAppQuickAction) -> Unit,
    onRunAction: (SearchPanelPinnedItem.Action, longPressArmed: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val columnCount = columns.coerceIn(3, 8)
    val iconSize = searchIconSizeForColumns(columnCount)
    val showLabels = settings.searchEngineShowLabels
    val resolvedShape = settings.searchPanel.iconShape.resolve(settings.globalIconShape)
    val corner = searchPanelAppIconCorner(iconSize, resolvedShape)
    val isOriginal = resolvedShape == FvIconShape.ORIGINAL

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.chunked(columnCount).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowItems.forEach { item ->
                    when (item) {
                        is SearchPanelPinnedItem.App -> PinnedAppCell(
                            app = item.app,
                            settings = settings,
                            iconSize = iconSize,
                            corner = corner,
                            isOriginal = isOriginal,
                            showLabel = showLabels,
                            onLaunchApp = onLaunchApp,
                            onAppQuickAction = onAppQuickAction,
                            modifier = Modifier.weight(1f),
                        )
                        is SearchPanelPinnedItem.Action -> PinnedActionCell(
                            item = item,
                            iconSize = iconSize,
                            corner = corner,
                            showLabel = showLabels,
                            onClick = { longPressArmed -> onRunAction(item, longPressArmed) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                repeat(columnCount - rowItems.size) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedAppCell(
    app: AppInfo,
    settings: AppSettings,
    iconSize: Dp,
    corner: Shape,
    isOriginal: Boolean,
    showLabel: Boolean,
    onLaunchApp: (AppInfo, isLongPress: Boolean) -> Unit,
    onAppQuickAction: (AppInfo, SearchPanelAppQuickAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appState = SearchPanelHostAccess.host?.freezerState(context, app)
        ?: com.slideindex.app.freezer.FreezerAppState.ACTIVE
    SearchPanelAppQuickActionTarget(
        packageName = app.packageName,
        cloneUserId = app.cloneUserId,
        enabled = true,
        settings = settings,
        onAction = { onAppQuickAction(app, it) },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.combinedClickable(onClick = { onLaunchApp(app, false) }),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SearchPanelAppIcon(
                packageName = app.packageName,
                contentDescription = app.label,
                size = iconSize,
                corner = corner,
                isOriginal = isOriginal,
                dimmed = !appState.isActive,
                state = appState,
                isClone = app.isClone,
            )
            if (showLabel) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (appState.isActive) 0.85f else 0.45f,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedActionCell(
    item: SearchPanelPinnedItem.Action,
    iconSize: Dp,
    corner: Shape,
    showLabel: Boolean,
    onClick: (longPressArmed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val supportsLongPress = item.action is GestureAction.LaunchShortcut
    val interactionModifier = if (supportsLongPress) {
        modifier.combinedClickable(
            onClick = { onClick(false) },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick(true)
            },
        )
    } else {
        modifier.clickable(onClick = { onClick(false) })
    }
    Column(
        modifier = interactionModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .clip(corner)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = gestureActionIcon(item.action),
                contentDescription = item.label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(iconSize * 0.56f),
            )
        }
        if (showLabel) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
