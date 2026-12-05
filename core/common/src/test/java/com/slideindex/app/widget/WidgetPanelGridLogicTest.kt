package com.slideindex.app.widget

import org.junit.Assert.assertEquals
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
}
