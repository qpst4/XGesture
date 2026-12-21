package com.slideindex.app.widget

/**
 * 小组件面板环形分页的纯数学（不依赖 View，可直接单测）。
 *
 * 分页模型：每个逻辑页只有一份页面视图，视图的横向位置由「基准偏移（页宽单位）+ 全局拖动偏移（px）」
 * 决定。环形循环只移动视图位置：
 * - 规范形态下基准偏移为：当前页 0、下一页 +1、上一页 -1，更远的页按环距离落位；
 * - 拖动开始时把要露出的那一侧邻居的基准修正到 ±1（仅两页特例需要，且只发生在屏幕外）；
 * - 提交翻页时只动画全局偏移，结束后按新的当前页重新归一化基准（视觉等价，g 归 0）。
 * 这样永远不会出现两个副本争抢同一个 AppWidgetHostView，也不需要摘挂宿主视图。
 */
internal object WidgetPanelPagerMath {

    /** 环形页号：越界时绕回另一端。 */
    fun wrapIndex(index: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        return ((index % pageCount) + pageCount) % pageCount
    }

    /** 拖动偏移 → 提交翻页方向：超过半页就翻，否则回弹（正好半页不翻）。 */
    fun commitDelta(dragOffset: Float, pageWidth: Float): Int {
        val width = pageWidth.coerceAtLeast(1f)
        return when {
            dragOffset < -width / 2f -> 1
            dragOffset > width / 2f -> -1
            else -> 0
        }
    }

    /**
     * 当前页在方向 [direction]（1=向左滑露出下一页，-1=向右滑露出上一页）时，
     * 需要把哪个逻辑页的基准偏移修正到哪个位置。
     *
     * 两页时下一页与上一页是同一页：先判方向再取，返回 (页号, 基准偏移)。
     */
    fun neighborFix(currentPageIndex: Int, pageCount: Int, direction: Int): Pair<Int, Int> {
        val next = wrapIndex(currentPageIndex + 1, pageCount)
        val prev = wrapIndex(currentPageIndex - 1, pageCount)
        return if (direction > 0) next to 1 else prev to -1
    }

    /**
     * 初始基准（页宽单位）：当前页在 0，其余按环序排布——下一页在 +1、上一页在 -1，
     * 更远的页按环距离落位（页号绕回时取最近代表，保证相邻页始终紧贴）。
     *
     * 两页特例：另一页同时是下一页和上一页，这里统一放在 +1（右侧），
     * 反向拖动时由 [neighborFix] 在拖动开始把它修正到 -1。
     */
    fun initialBases(pageCount: Int, currentPageIndex: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        val current = wrapIndex(currentPageIndex, pageCount)
        return List(pageCount) { i ->
            val rel = wrapIndex(i - current, pageCount)
            if (rel > pageCount / 2) rel - pageCount else rel
        }
    }
}
