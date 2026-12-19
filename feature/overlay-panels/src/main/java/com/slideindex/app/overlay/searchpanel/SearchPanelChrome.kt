package com.slideindex.app.overlay.searchpanel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.overlay.pickresult.PickResultPanelCardCorner
import com.slideindex.app.overlay.pickresult.PickResultPanelCardElevation
import com.slideindex.app.overlay.pickresult.PickResultPanelCardShape
import com.slideindex.app.ui.theme.LocalAppDarkTheme

val SearchPanelCardCorner = PickResultPanelCardCorner
val SearchPanelCardShape = PickResultPanelCardShape
val SearchPanelCardHorizontalPadding = 12.dp
val SearchPanelCardVerticalSpacing = 10.dp

val SearchPanelEngineDockTopPadding = 10.dp
val SearchPanelEngineDockBottomPadding = 2.dp
val SearchPanelPageIndicatorTopPadding = 3.dp
val SearchPanelPageIndicatorBottomPadding = 3.dp

/**
 * 搜索面板内容层的实时显隐透明度（底栏文本模式下在键盘冒头前为 0）。
 *
 * 用于同步关闭 [LocalFrostedGlassBackdrop] 等原生 `AndroidView` 模糊层——
 * Compose 外层的 `graphicsLayer { alpha = 0f }` 无法隐藏 SurfaceFlinger 级模糊框。
 */
internal val LocalSearchPanelContentRevealAlpha = compositionLocalOf { 1f }

@Composable
fun SearchPanelEngineDockCard(
    modifier: Modifier = Modifier,
    /**
     * 卡片内容区的上下内边距。
     *
     * 引擎网格底部有页码条，默认 10/2 是给它让位的；「固定应用」坞没有页码条，
     * 必须传对称值，否则关掉「显示图标名称」后会露出 10:2 的上下不对称。
     */
    topPadding: Dp = SearchPanelEngineDockTopPadding,
    bottomPadding: Dp = SearchPanelEngineDockBottomPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    SearchPanelFrostedCard(
        modifier = modifier,
        contentVerticalPadding = 0.dp,
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topPadding, bottom = bottomPadding),
                content = content,
            )
        },
    )
}

@Composable
fun SearchPanelFrostedCard(
    modifier: Modifier = Modifier,
    contentVerticalPadding: Dp = 4.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = rememberOverlayMaterialSpec()
    val isDark = LocalAppDarkTheme.current
    val density = LocalDensity.current
    val cornerPx = with(density) { SearchPanelCardCorner.toPx() }
    val revealAlpha = LocalSearchPanelContentRevealAlpha.current
    val cardBlurActive = spec.isSearchPanelCardBlurEnabled
    val renderNativeCardBlur = cardBlurActive && revealAlpha > 0.01f
    val fallbackColor = if (cardBlurActive) {
        Color(spec.tintColor(isDark))
    } else {
        if (isDark) Color(0xFF1C1C1E) else Color(0xFFF5F5F7)
    }
    val borderColor = if (cardBlurActive) Color(spec.innerBorderColor(isDark)) else Color.Transparent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (revealAlpha > 0.01f) {
                    Modifier.shadow(
                        elevation = PickResultPanelCardElevation,
                        shape = SearchPanelCardShape,
                        clip = false,
                    )
                } else {
                    Modifier
                },
            )
            .clip(SearchPanelCardShape)
            .border(width = 0.5.dp, color = borderColor, shape = SearchPanelCardShape)
            // 卡片自己吃掉点击：面板空白处点击退出，但点卡片（非按钮区域）不该退出。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Box(modifier = Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(fallbackColor),
            )
            if (renderNativeCardBlur) {
                LocalFrostedGlassBackdrop(
                    modifier = Modifier.matchParentSize(),
                    cornerRadiusPx = cornerPx,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = contentVerticalPadding),
            content = content,
        )
    }
}

@Composable
fun SearchPanelSectionCardHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    showExpandControl: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (count > 0) "$title $count" else title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (showExpandControl) {
            Row(
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleExpand,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (expanded) {
                        stringResource(R.string.search_panel_collapse)
                    } else {
                        stringResource(R.string.search_panel_card_expand)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(20.dp),
                )
            }
        }
    }
}
