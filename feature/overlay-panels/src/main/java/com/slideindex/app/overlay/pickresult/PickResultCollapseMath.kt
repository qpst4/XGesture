package com.slideindex.app.overlay.pickresult

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

/**
 * 取词面板的折叠高度分配：图片区 / 搜索区 / 文字区如何分同一块高度。
 *
 * 参数是**调用方已经条件化过的**：无图时 `textImageDividerBaseHeight` 传 0、无搜索区时
 * `searchGridSectionPrefixHeight` / `expandedSearchGridContentHeight` 传 0（见
 * `FloatBallPickResultContent`）。函数本身不按 hasImageContent / hasSearchGrid 归零，
 * 否则会和调用方的条件化双重生效。
 *
 * 单独成文件的理由：这段是纯 Dp 算术，和 Compose 组合无关，单测可以直接调；
 * 留在 1600 行的布局文件里时，没人会想到它能被测。
 */

data class PickResultCollapseHeights(
    val imageSectionHeight: Dp,
    val textImageDividerHeight: Dp,
    val searchDividerHeight: Dp,
    val searchGridHeight: Dp,
    val textBodyHeight: Dp,
    val fillTextSpace: Boolean
)

fun computePickResultCollapseHeights(
    panelInnerHeight: Dp,
    normalLayoutFactor: Float,
    hasImageContent: Boolean,
    minImageSectionHeight: Dp,
    maxImageSectionHeight: Dp,
    textImageDividerBaseHeight: Dp,
    searchDividerBaseHeight: Dp,
    expandedSearchGridContentHeight: Dp,
    idealTextBodyHeight: Dp,
    minTextBodyHeight: Dp,
    actionBarBottomPadding: Dp = 0.dp,
    imageExpansionFraction: Float,
    searchExpansionFraction: Float,
    landscapeDualColumn: Boolean = false,
    showTabBar: Boolean = false,
): PickResultCollapseHeights {
    val layoutFactor = normalLayoutFactor.coerceIn(0f, 1f)
    val imageExpansion = imageExpansionFraction.coerceIn(0f, 1f)
    val searchExpansion = searchExpansionFraction.coerceIn(0f, 1f)

    val imageSectionHeight = if (hasImageContent) {
        lerp(minImageSectionHeight, maxImageSectionHeight, imageExpansion) * layoutFactor
    } else {
        0.dp
    }
    val textImageDividerHeight = if (landscapeDualColumn) {
        0.dp
    } else {
        textImageDividerBaseHeight * imageExpansion * layoutFactor
    }
    val searchDividerHeight = searchDividerBaseHeight * searchExpansion * layoutFactor
    val searchGridHeight = expandedSearchGridContentHeight * searchExpansion * layoutFactor

    val textToolbarReserved =
        PickResultTextSectionToolbarReservedHeight + PickResultTextToolbarBodySpacing
    val actionBarReserved =
        PickResultTextActionBarReservedHeight +
            PickResultTextActionBarTopPadding +
            actionBarBottomPadding
    val tabHeaderReserved = if (showTabBar) PickResultTabHeaderReservedHeight else 0.dp

    val rawTextBodyHeight = if (landscapeDualColumn) {
        (panelInnerHeight - textToolbarReserved - actionBarReserved)
            .coerceAtLeast(minTextBodyHeight)
    } else if (showTabBar) {
        (
            panelInnerHeight -
                tabHeaderReserved -
                searchDividerHeight -
                searchGridHeight -
                textToolbarReserved -
                actionBarReserved
        ).coerceAtLeast(minTextBodyHeight)
    } else {
        (
            panelInnerHeight -
                tabHeaderReserved -
                imageSectionHeight -
                textImageDividerHeight -
                searchDividerHeight -
                searchGridHeight -
                textToolbarReserved -
                actionBarReserved
        ).coerceAtLeast(minTextBodyHeight)
    }

    // 文字区最大高度按屏幕剩余空间自适应展开，当图片区收起时动态借调释放的空间
    val compactTextBodyHeight = rawTextBodyHeight.coerceAtLeast(0.dp)
    val fillTextSpace = false
    val textBodyHeight = compactTextBodyHeight

    return PickResultCollapseHeights(
        imageSectionHeight = imageSectionHeight.coerceAtLeast(0.dp),
        textImageDividerHeight = textImageDividerHeight.coerceAtLeast(0.dp),
        searchDividerHeight = searchDividerHeight.coerceAtLeast(0.dp),
        searchGridHeight = searchGridHeight.coerceAtLeast(0.dp),
        textBodyHeight = textBodyHeight,
        fillTextSpace = fillTextSpace
    )
}

/** 计算完全展开态高度（供面板外层 wrapContent 动画与滑动入场使用）。*/
fun computePickResultExpandedPanelOuterHeight(
    panelContentHeight: Dp,
    hasSearchGrid: Boolean,
    hasImageContent: Boolean,
    minImageSectionHeight: Dp,
    maxImageSectionHeight: Dp,
    textImageDividerBaseHeight: Dp,
    searchGridSectionPrefixHeight: Dp,
    expandedSearchGridContentHeight: Dp,
    idealTextBodyHeight: Dp,
    minTextBodyHeight: Dp,
    actionBarBottomPadding: Dp = 0.dp,
    landscapeDualColumn: Boolean = false,
    showTabBar: Boolean = false,
): Dp {
    val expandedBottomPadding = if (hasSearchGrid) 0.dp else PANEL_ACTION_BAR_BOTTOM_GAP
    val panelInnerHeight = panelContentHeight - PANEL_VERTICAL_PADDING - expandedBottomPadding
    val heights = computePickResultCollapseHeights(
        panelInnerHeight = panelInnerHeight,
        normalLayoutFactor = 1f,
        hasImageContent = hasImageContent,
        minImageSectionHeight = minImageSectionHeight,
        maxImageSectionHeight = maxImageSectionHeight,
        textImageDividerBaseHeight = textImageDividerBaseHeight,
        searchDividerBaseHeight = searchGridSectionPrefixHeight,
        expandedSearchGridContentHeight = expandedSearchGridContentHeight,
        idealTextBodyHeight = idealTextBodyHeight,
        minTextBodyHeight = minTextBodyHeight,
        actionBarBottomPadding = actionBarBottomPadding,
        imageExpansionFraction = 1f,
        searchExpansionFraction = 1f,
        landscapeDualColumn = landscapeDualColumn,
        showTabBar = showTabBar,
    )
    val textToolbarReserved =
        PickResultTextSectionToolbarReservedHeight + PickResultTextToolbarBodySpacing
    val actionBarReserved =
        PickResultTextActionBarReservedHeight +
            PickResultTextActionBarTopPadding +
            actionBarBottomPadding
    val tabHeaderReserved = if (showTabBar) PickResultTabHeaderReservedHeight else 0.dp

    if (landscapeDualColumn) {
        val textColumnHeight = textToolbarReserved + heights.textBodyHeight + actionBarReserved
        val rightColumnHeight = heights.imageSectionHeight +
            heights.searchDividerHeight +
            heights.searchGridHeight
        return PANEL_VERTICAL_PADDING + expandedBottomPadding +
            maxOf(textColumnHeight, rightColumnHeight)
    }

    if (showTabBar) {
        val textPageHeight = textToolbarReserved +
            heights.textBodyHeight +
            actionBarReserved +
            heights.searchDividerHeight +
            heights.searchGridHeight
        val imagePageHeight = maxOf(heights.imageSectionHeight, 200.dp)
        return PANEL_VERTICAL_PADDING + expandedBottomPadding +
            tabHeaderReserved +
            maxOf(textPageHeight, imagePageHeight)
    }

    return PANEL_VERTICAL_PADDING + expandedBottomPadding +
        tabHeaderReserved +
        heights.imageSectionHeight +
        heights.textImageDividerHeight +
        heights.searchDividerHeight +
        heights.searchGridHeight +
        textToolbarReserved +
        heights.textBodyHeight +
        actionBarReserved
}
