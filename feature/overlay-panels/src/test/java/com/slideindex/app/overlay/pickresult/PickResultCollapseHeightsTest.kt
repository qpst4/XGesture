package com.slideindex.app.overlay.pickresult

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 取词面板的折叠高度分配。
 *
 * 这是"图片区 / 搜索区 / 文字区"三者抢同一块高度的算术：给错只会让正文被截断或面板留白，
 * 不会编译失败，也没有任何真机断言能自动覆盖。这里按分支逐条钉住：
 * 无图、有图（展开 0/1/半）、横屏双栏（文字区不再被图片挤）、分 Tab（图片不进文字页）、
 * 最小正文高度兜底、以及"外层高度 = 内容高度"这个不变量。
 */
class PickResultCollapseHeightsTest {

    // 来自 PickResultPanelChrome.kt 的固定预留：工具栏行 40 + 间距 4；操作栏 48 + 间距 4。
    private val textReserved = 44.dp
    private val actionReserved = 52.dp

    private fun heights(
        panelInnerHeight: androidx.compose.ui.unit.Dp = 400.dp,
        normalLayoutFactor: Float = 1f,
        hasImageContent: Boolean = false,
        minImageSectionHeight: androidx.compose.ui.unit.Dp = 120.dp,
        maxImageSectionHeight: androidx.compose.ui.unit.Dp = 300.dp,
        textImageDividerBaseHeight: androidx.compose.ui.unit.Dp = 0.dp,
        searchDividerBaseHeight: androidx.compose.ui.unit.Dp = 0.dp,
        expandedSearchGridContentHeight: androidx.compose.ui.unit.Dp = 0.dp,
        minTextBodyHeight: androidx.compose.ui.unit.Dp = 0.dp,
        actionBarBottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
        imageExpansionFraction: Float = 1f,
        searchExpansionFraction: Float = 0f,
        landscapeDualColumn: Boolean = false,
        showTabBar: Boolean = false,
    ) = computePickResultCollapseHeights(
        panelInnerHeight = panelInnerHeight,
        normalLayoutFactor = normalLayoutFactor,
        hasImageContent = hasImageContent,
        minImageSectionHeight = minImageSectionHeight,
        maxImageSectionHeight = maxImageSectionHeight,
        textImageDividerBaseHeight = textImageDividerBaseHeight,
        searchDividerBaseHeight = searchDividerBaseHeight,
        expandedSearchGridContentHeight = expandedSearchGridContentHeight,
        idealTextBodyHeight = 999.dp,
        minTextBodyHeight = minTextBodyHeight,
        actionBarBottomPadding = actionBarBottomPadding,
        imageExpansionFraction = imageExpansionFraction,
        searchExpansionFraction = searchExpansionFraction,
        landscapeDualColumn = landscapeDualColumn,
        showTabBar = showTabBar,
    )

    private fun assertDp(expected: Float, actual: androidx.compose.ui.unit.Dp, message: String = "") {
        assertEquals(message, expected, actual.value, 0.01f)
    }

    @Test
    fun textOnlyPanelGivesAllSpaceToTheBody() {
        val result = heights()
        assertDp(0f, result.imageSectionHeight)
        assertDp(0f, result.textImageDividerHeight)
        assertDp(0f, result.searchDividerHeight)
        assertDp(0f, result.searchGridHeight)
        assertDp((400f - 44f - 52f), result.textBodyHeight)
    }

    @Test
    fun imageCollapsedUsesTheMinimumSectionHeight() {
        val result = heights(
            hasImageContent = true,
            imageExpansionFraction = 0f,
            textImageDividerBaseHeight = 10.dp,
        )
        assertDp(120f, result.imageSectionHeight)
        assertDp(0f, result.textImageDividerHeight)
        assertDp(400f - 120f - 44f - 52f, result.textBodyHeight)
    }

    @Test
    fun imageExpandedUsesTheMaximumSectionHeightAndDivider() {
        val result = heights(
            hasImageContent = true,
            imageExpansionFraction = 1f,
            textImageDividerBaseHeight = 10.dp,
        )
        assertDp(300f, result.imageSectionHeight)
        assertDp(10f, result.textImageDividerHeight)
        // 300 + 10 已经吃掉剩余空间：正文被最小高度兜住（这里传 0，退化为 0）。
        assertDp(0f, result.textBodyHeight)
    }

    @Test
    fun dividerHeightIsNotDerivedFromHasImageContent() {
        // 契约：无图时由调用方把 base 传 0（FloatBallPickResultContent 就是这么算的），
        // 函数本身不按 hasImageContent 归零。把这个分工钉住，避免有人改成"自动归零"后
        // 和调用方双重归零，或反过来忘了传 0。
        val result = heights(textImageDividerBaseHeight = 10.dp)
        assertDp(10f, result.textImageDividerHeight)
    }

    @Test
    fun tooLittleSpaceFallsBackToTheMinimumBodyHeight() {
        val result = heights(
            panelInnerHeight = 200.dp,
            hasImageContent = true,
            imageExpansionFraction = 1f,
            textImageDividerBaseHeight = 10.dp,
            minTextBodyHeight = 80.dp,
        )
        assertDp(80f, result.textBodyHeight)
    }

    @Test
    fun layoutFactorScalesTheWholeImageSection() {
        val result = heights(
            normalLayoutFactor = 0.5f,
            hasImageContent = true,
            imageExpansionFraction = 1f,
            textImageDividerBaseHeight = 10.dp,
        )
        assertDp(150f, result.imageSectionHeight)
        assertDp(5f, result.textImageDividerHeight)
        assertDp(400f - 150f - 5f - 44f - 52f, result.textBodyHeight)
    }

    @Test
    fun expansionsAreClampedToZeroAndOne() {
        val negative = heights(
            hasImageContent = true,
            imageExpansionFraction = -1f,
            searchExpansionFraction = -1f,
            expandedSearchGridContentHeight = 100.dp,
        )
        assertDp(120f, negative.imageSectionHeight)
        assertDp(0f, negative.searchGridHeight)

        val oversized = heights(
            hasImageContent = true,
            imageExpansionFraction = 2f,
            searchExpansionFraction = 2f,
            expandedSearchGridContentHeight = 100.dp,
        )
        assertDp(300f, oversized.imageSectionHeight)
        assertDp(100f, oversized.searchGridHeight)
    }

    @Test
    fun landscapeDualColumnKeepsTheBodyFullHeight() {
        val result = heights(
            hasImageContent = true,
            imageExpansionFraction = 1f,
            textImageDividerBaseHeight = 10.dp,
            landscapeDualColumn = true,
        )
        // 双栏时文字区和图片区并排，图片不再吃文字区高度，分隔线也不画。
        assertDp(300f, result.imageSectionHeight)
        assertDp(0f, result.textImageDividerHeight)
        assertDp(400f - 44f - 52f, result.textBodyHeight)
    }

    @Test
    fun tabBarReservesHeaderAndKeepsImageOutOfTheTextPage() {
        val result = heights(
            hasImageContent = true,
            imageExpansionFraction = 1f,
            searchExpansionFraction = 1f,
            searchDividerBaseHeight = 8.dp,
            expandedSearchGridContentHeight = 100.dp,
            textImageDividerBaseHeight = 10.dp,
            showTabBar = true,
        )
        // 分 Tab：文字页只扣 Tab 头 + 搜索区 + 固定预留，不扣图片。
        assertDp(400f - 46f - 8f - 100f - 44f - 52f, result.textBodyHeight)
    }

    @Test
    fun actionBarBottomPaddingIsReserved() {
        val result = heights(actionBarBottomPadding = 20.dp)
        assertDp(400f - 44f - 72f, result.textBodyHeight)
    }

    // ---- 外层高度不变量 ----

    @Test
    fun expandedOuterHeightMatchesTheContentHeightForTheSimpleLayout() {
        val outer = computePickResultExpandedPanelOuterHeight(
            panelContentHeight = 500.dp,
            hasSearchGrid = false,
            hasImageContent = false,
            minImageSectionHeight = 120.dp,
            maxImageSectionHeight = 300.dp,
            textImageDividerBaseHeight = 10.dp,
            searchGridSectionPrefixHeight = 8.dp,
            expandedSearchGridContentHeight = 100.dp,
            idealTextBodyHeight = 999.dp,
            minTextBodyHeight = 0.dp,
        )
        assertEquals(500f, outer.value, 0.01f)
    }

    @Test
    fun expandedOuterHeightGrowsWhenTheImageNeedsMoreThanTheText() {
        val outer = computePickResultExpandedPanelOuterHeight(
            panelContentHeight = 400.dp,
            hasSearchGrid = false,
            hasImageContent = true,
            minImageSectionHeight = 500.dp,
            maxImageSectionHeight = 500.dp,
            textImageDividerBaseHeight = 10.dp,
            // 无搜索区时调用方把前缀/网格高度传 0（FloatBallPickResultContent 的既有算法）。
            searchGridSectionPrefixHeight = 0.dp,
            expandedSearchGridContentHeight = 0.dp,
            idealTextBodyHeight = 999.dp,
            minTextBodyHeight = 0.dp,
            landscapeDualColumn = true,
        )
        // 双栏：右列（图 500）比文字列（44 + 正文 + 52）高，外层按右列算。
        // panelInnerHeight = 400 - 12 - 20 = 368；正文 = 368 - 96 = 272；文字列 368。
        assertEquals(12f + 20f + 500f, outer.value, 0.01f)
    }

    @Test
    fun expandedOuterHeightAddsTheTabHeader() {
        val outer = computePickResultExpandedPanelOuterHeight(
            panelContentHeight = 500.dp,
            hasSearchGrid = false,
            hasImageContent = false,
            minImageSectionHeight = 0.dp,
            maxImageSectionHeight = 0.dp,
            textImageDividerBaseHeight = 0.dp,
            searchGridSectionPrefixHeight = 0.dp,
            expandedSearchGridContentHeight = 0.dp,
            idealTextBodyHeight = 0.dp,
            minTextBodyHeight = 0.dp,
            showTabBar = true,
        )
        // 无图无搜索 + 分 Tab：内高 468，正文 = 468 - 46 - 96 = 326，外层 = 32 + 46 + 44 + 326 + 52 = 500。
        assertEquals(500f, outer.value, 0.01f)
    }
}
