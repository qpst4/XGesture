package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowColors
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** TabRowWithContour 所在容器的底色类型，用于自动选择可见的轮廓配色。 */
enum class MiuixTabRowContourHost {
    /** Miuix Scaffold 等 `surface` 底色页面（App 内默认）。 */
    AppScaffold,
    /** Overlay / 卡片等 `surfaceContainer` 底色容器。 */
    SurfaceContainer,
    /**
     * 玻璃顶栏（`GlassTopAppBar` / 实时模糊栏）：轨道用半透明 `surfaceContainer`，
     * 既画出包住 tab 的胶囊底，又能让栏的模糊透出一点。
     */
    GlassTopBar,
}

/** 玻璃顶栏上轮廓行的轨道透明度：0 = 全透出模糊，1 = 实底盖住。 */
private const val GlassTopBarTrackAlpha = 0.7f

@Composable
fun miuixTabRowContourColors(host: MiuixTabRowContourHost = MiuixTabRowContourHost.AppScaffold): TabRowColors {
    val scheme = MiuixTheme.colorScheme
    return TabRowDefaults.tabRowColors(
        // 必须用 container 色而不是 surface：深色主题的 surface 是纯黑（#000000），
        // 用它做半透明轨道会和页面同色、胶囊整个消失；surfaceContainer 才比页底高一档。
        backgroundColor = if (host == MiuixTabRowContourHost.GlassTopBar) {
            scheme.surfaceContainer.copy(alpha = GlassTopBarTrackAlpha)
        } else {
            scheme.surface
        },
        selectedBackgroundColor = scheme.surfaceContainer,
        contentColor = scheme.onSurfaceVariantSummary,
        selectedContentColor = scheme.primary,
    )
}

private fun Modifier.miuixTabRowPadding(
    contentHorizontalPadding: Dp,
    verticalPadding: Dp,
): Modifier = fillMaxWidth().padding(
    horizontal = contentHorizontalPadding,
    vertical = verticalPadding,
)

@Composable
fun MiuixTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    contentHorizontalPadding: Dp = 0.dp,
    verticalPadding: Dp = 4.dp,
) {
    TabRow(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        listState = listState,
        modifier = modifier.miuixTabRowPadding(contentHorizontalPadding, verticalPadding),
    )
}

/** 带轮廓动效的 Tab 行，适合 Tab + Pager 等场景。 */
@Composable
fun MiuixTabRowWithContour(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    contentHorizontalPadding: Dp = 0.dp,
    verticalPadding: Dp = 4.dp,
    contourHost: MiuixTabRowContourHost = MiuixTabRowContourHost.AppScaffold,
    colors: TabRowColors = miuixTabRowContourColors(contourHost),
    /**
     * 行高。胶囊形态要配合 [cornerRadius]：(height - 5dp×2) / 2 让内块和轨道都成半圆帽。
     */
    height: Dp = TabRowDefaults.TabRowWithContourHeight,
    /** 选中块半径；外层轨道半径 = 它 + 5dp（miuix 的 contourPadding）。 */
    cornerRadius: Dp = TabRowDefaults.TabRowWithContourCornerRadius,
    /** 单个 tab 最小宽度；可滚页签需要按最长文案调大，否则长标题会被省略。 */
    minWidth: Dp = TabRowDefaults.TabRowWithContourMinWidth,
    maxWidth: Dp = TabRowDefaults.TabRowWithContourMaxWidth,
) {
    TabRowWithContour(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        listState = listState,
        colors = colors,
        height = height,
        cornerRadius = cornerRadius,
        minWidth = minWidth,
        maxWidth = maxWidth,
        modifier = modifier.miuixTabRowPadding(contentHorizontalPadding, verticalPadding),
    )
}

/** Card 内 TabRow：依赖 Card `insideMargin = 16.dp` 提供四边留白，与官方 TabRowSection 一致。 */
@Composable
fun MiuixTabRowWithContourInCard(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    contourHost: MiuixTabRowContourHost = MiuixTabRowContourHost.SurfaceContainer,
    colors: TabRowColors = miuixTabRowContourColors(contourHost),
) {
    MiuixTabRowWithContour(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        modifier = modifier,
        listState = listState,
        contentHorizontalPadding = 0.dp,
        verticalPadding = 0.dp,
        contourHost = contourHost,
        colors = colors,
    )
}
