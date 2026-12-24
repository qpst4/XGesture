package com.slideindex.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列数收敛回归测试。
 *
 * 事故现象：小组件面板列数从 5 改成 2 后，原来第 3~5 列的条目「被自动删除」。
 * 实际是 `fitPageToGrid` 只把 x 夹进新范围，于是 x = 2、3、4 全部落到 x = 1，
 * 与第 2 列已有条目完全重叠（画布绝对定位 + 触摸只命中最上层），坐标还被写回设置。
 */
class WidgetPanelGridLogicTest {

    private fun item(
        id: Int,
        x: Int,
        y: Int,
        spanX: Int = 1,
        spanY: Int = 1,
    ) = WidgetPanelItem(
        appWidgetId = id,
        x = x,
        y = y,
        spanX = spanX,
        spanY = spanY,
        itemType = ITEM_TYPE_APP,
        packageName = "pkg.$id",
        className = "pkg.$id.Main",
    )

    private fun page(
        columnCount: Int,
        items: List<WidgetPanelItem>,
        visibleRows: Int = 6,
    ) = WidgetPanelPage(
        id = 1L,
        columnCount = columnCount,
        visibleRowCount = visibleRows,
        items = items,
    )

    private fun assertNoOverlap(items: List<WidgetPanelItem>) {
        for (i in items.indices) {
            for (j in 0 until i) {
                val a = items[i]
                val b = items[j]
                val overlap = a.x < b.x + b.spanX && a.x + a.spanX > b.x &&
                    a.y < b.y + b.spanY && a.y + a.spanY > b.y
                assertTrue(
                    "条目 ${a.appWidgetId}(x=${a.x},y=${a.y},${a.spanX}x${a.spanY}) " +
                        "与 ${b.appWidgetId}(x=${b.x},y=${b.y},${b.spanX}x${b.spanY}) 重叠",
                    !overlap,
                )
            }
        }
    }

    private fun assertInsideGrid(items: List<WidgetPanelItem>, columns: Int) {
        items.forEach { item ->
            assertTrue("x 不能为负：$item", item.x >= 0)
            assertTrue("y 不能为负：$item", item.y >= 0)
            assertTrue("条目 ${item.appWidgetId} 超出 $columns 列：x=${item.x} spanX=${item.spanX}", item.x + item.spanX <= columns)
        }
    }

    @Test
    fun `shrinking five columns to two reflows every item into its own cell`() {
        val original = page(5, (1..5).map { index -> item(index, index - 1, 0) }, visibleRows = 1)

        val fitted = WidgetPanelGridLogic.fitPageToGrid(original.copy(columnCount = 2))

        assertEquals("条目一个都不能少", 5, fitted.items.size)
        assertEquals("z 序/列表顺序不能变", listOf(1, 2, 3, 4, 5), fitted.items.map { it.appWidgetId })
        assertInsideGrid(fitted.items, 2)
        assertNoOverlap(fitted.items)
        assertEquals(
            "放不下的条目应该往下加行，而不是叠在同一格",
            listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2),
            fitted.items.map { it.x to it.y },
        )
        assertEquals(3, fitted.rowCount)
    }

    @Test
    fun `items that already fit keep their exact slots`() {
        val items = listOf(item(1, 0, 0), item(2, 2, 1), item(3, 1, 3))
        val original = page(3, items, visibleRows = 1)

        val fitted = WidgetPanelGridLogic.fitPageToGrid(original)

        assertEquals(items, fitted.items)
        assertEquals(4, fitted.rowCount)
    }

    @Test
    fun `overlaps already written by the old bug are spread out on read`() {
        // 旧版本 5 → 2 之后落到设置里的样子：4 个条目全在 x = 1。
        val original = page(2, (1..4).map { id -> item(id, 1, 0) })

        val fitted = WidgetPanelGridLogic.fitPageToGrid(original)

        assertEquals(4, fitted.items.size)
        assertInsideGrid(fitted.items, 2)
        assertNoOverlap(fitted.items)
        assertEquals(
            listOf(1 to 0, 0 to 0, 0 to 1, 1 to 1),
            fitted.items.map { it.x to it.y },
        )
    }

    @Test
    fun `full width widgets keep their rows when the grid narrows`() {
        val original = page(5, listOf(item(1, 0, 0, spanX = 5), item(2, 0, 2, spanX = 5)))

        val fitted = WidgetPanelGridLogic.fitPageToGrid(original.copy(columnCount = 2))

        assertEquals(2, fitted.items.size)
        assertTrue("跨度不能超过列数", fitted.items.all { it.spanX == 2 })
        assertInsideGrid(fitted.items, 2)
        assertNoOverlap(fitted.items)
        assertEquals(listOf(0 to 0, 0 to 2), fitted.items.map { it.x to it.y })
    }

    @Test
    fun `out of range and negative coordinates are repaired without dropping items`() {
        val original = page(2, listOf(item(1, 9, 0), item(2, -3, 0), item(3, 0, 0)))

        val fitted = WidgetPanelGridLogic.fitPageToGrid(original)

        assertEquals(3, fitted.items.size)
        assertInsideGrid(fitted.items, 2)
        assertNoOverlap(fitted.items)
    }

    @Test
    fun `fitting is idempotent`() {
        val original = page(5, (1..5).map { index -> item(index, index - 1, 0) })
        val once = WidgetPanelGridLogic.fitPageToGrid(original.copy(columnCount = 2))

        val twice = WidgetPanelGridLogic.fitPageToGrid(once)

        assertEquals(once, twice)
    }

    @Test
    fun `empty page keeps the visible row count`() {
        val fitted = WidgetPanelGridLogic.fitPageToGrid(page(4, emptyList(), visibleRows = 6))

        assertEquals(6, fitted.rowCount)
        assertTrue(fitted.items.isEmpty())
    }

    @Test
    fun `tidying pulls items up and removes the holes`() {
        // 删掉第 2 行那个之后剩下的样子：第 0 行一个、第 3 行一个、第 5 行一个。
        val original = page(4, listOf(item(1, 0, 0), item(2, 2, 3), item(3, 1, 5)), visibleRows = 1)

        val tidied = WidgetPanelGridLogic.compactPage(original)

        assertEquals(
            "按阅读顺序逐个塞进第一个空位",
            listOf(0 to 0, 1 to 0, 2 to 0),
            tidied.items.map { it.x to it.y },
        )
        assertEquals("条目顺序不能变", listOf(1, 2, 3), tidied.items.map { it.appWidgetId })
        assertEquals("内容聚拢后行数跟着收", 1, tidied.rowCount)
    }

    @Test
    fun `tidying keeps spanning items whole and never overlaps`() {
        val original = page(4, listOf(item(1, 2, 2, spanX = 2, spanY = 2), item(2, 0, 0), item(3, 3, 4)))

        val tidied = WidgetPanelGridLogic.compactPage(original)

        assertEquals(3, tidied.items.size)
        assertInsideGrid(tidied.items, 4)
        assertNoOverlap(tidied.items)
        assertEquals("跨度一个都不许改", listOf(2, 1, 1), tidied.items.map { it.spanX })
        assertEquals("左上角先落位", 0 to 0, tidied.items[1].let { it.x to it.y })
    }

    @Test
    fun `tidying an already compact page returns the very same instance`() {
        val compact = page(3, listOf(item(1, 0, 0), item(2, 1, 0), item(3, 2, 0)))

        val tidied = WidgetPanelGridLogic.compactPage(compact)

        assertSame("没有移动就不该产生新页（调用方据此跳过落盘）", compact, tidied)
    }

    @Test
    fun `tidying is idempotent`() {
        val original = page(4, listOf(item(1, 3, 4), item(2, 0, 2), item(3, 1, 7)))

        val once = WidgetPanelGridLogic.compactPage(original)
        val twice = WidgetPanelGridLogic.compactPage(once)

        assertEquals(once, twice)
        assertSame(once, twice)
    }

    @Test
    fun `empty and single item pages are returned untouched`() {
        val empty = page(4, emptyList())
        val single = page(4, listOf(item(1, 2, 3)))

        assertSame(empty, WidgetPanelGridLogic.compactPage(empty))
        assertSame(single, WidgetPanelGridLogic.compactPage(single))
    }

    @Test
    fun `dense page falls back to insertion reflow instead of silently staying unchanged`() {
        val original = WidgetPanelPage(
            columnCount = 6,
            rowCount = 12,
            visibleRowCount = 12,
            items = listOf(
                item(1, 0, 1, spanX = 5, spanY = 3),
                item(2, 0, 4, spanX = 5, spanY = 3),
                item(3, 0, 7, spanX = 4, spanY = 4),
            ),
        )

        val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(
            original,
            original.items.first { it.appWidgetId == 1 },
            targetX = 0,
            targetY = 6,
        )

        assertTrue("级联推不开时也不能返回原页", moved !== original)
        val byId = moved.items.associateBy { it.appWidgetId }
        assertEquals(3, byId.getValue(1).y)
        assertEquals(0, byId.getValue(2).y)
        assertEquals(6, byId.getValue(3).y)
        assertEquals(listOf(1, 2, 3), moved.items.map { it.appWidgetId })
        assertNoOverlap(moved.items)
        assertTrue(moved.items.all { it.y >= 0 && it.y + it.spanY <= 12 })
    }

    @Test
    fun `dragging icon left over a nonadjacent icon shifts intervening icons in reading order`() {
        val original = WidgetPanelPage(
            columnCount = 6,
            rowCount = 6,
            visibleRowCount = 6,
            items = listOf(
                item(1, 0, 0),
                item(2, 1, 0),
                item(3, 2, 0),
                item(4, 3, 0),
                item(5, 4, 0),
                // 第 1 行到末行都被整行占住，级联上下都推不开，会走到兜底分支。
                item(6, 0, 1, spanX = 6, spanY = 5),
            ),
        )
        val dragged = original.items.first { it.appWidgetId == 5 }

        fun topRowIds(page: WidgetPanelPage): List<Int> = page.items
            .filter { it.y == 0 }
            .sortedBy { it.x }
            .map { it.appWidgetId }

        val overD = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(original, dragged, targetX = 3, targetY = 0)
        assertEquals("e -> d", listOf(1, 2, 3, 5, 4), topRowIds(overD))

        val overC = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(original, dragged, targetX = 2, targetY = 0)
        assertEquals("e -> c 时 c/d 不能被最近空位拆开", listOf(1, 2, 5, 3, 4), topRowIds(overC))
        assertNoOverlap(overC.items)
    }
}
