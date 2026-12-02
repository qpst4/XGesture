package com.slideindex.app.overlay.searchpanel

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.data.AppInfo
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.pickresult.searchIconSizeForColumns
import com.slideindex.app.settings.AppSettings

/**
 * 搜索面板引擎坞里的「固定应用」网格。
 *
 * - 列数跟随搜索引擎列数；行数由应用数量自适应（`ceil(数量 / 列数)`），不横向滚动；
 * - 图标尺寸、标签字号、行内均分口径与引擎格一致，最后一行用空位补齐列宽，
 *   保证每一行的小图标都落在与引擎相同的列位上；
 * - 高度随行数变化（不再锁引擎网格高度）：有输入切回引擎时坞会变矮。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchPanelPinnedAppsDock(
    apps: List<AppInfo>,
    settings: AppSettings,
    columns: Int,
    onLaunchApp: (AppInfo, isLongPress: Boolean) -> Unit,
    onAppQuickAction: (AppInfo, SearchPanelAppQuickAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (apps.isEmpty()) return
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
        apps.chunked(columnCount).forEach { rowApps ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowApps.forEach { app ->
                    PinnedAppCell(
                        app = app,
                        settings = settings,
                        iconSize = iconSize,
                        corner = corner,
                        isOriginal = isOriginal,
                        showLabel = showLabels,
                        onLaunchApp = onLaunchApp,
                        onAppQuickAction = onAppQuickAction,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columnCount - rowApps.size) {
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
