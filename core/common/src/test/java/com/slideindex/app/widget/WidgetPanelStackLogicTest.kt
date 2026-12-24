package com.slideindex.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPanelStackLogicTest {

    private fun item(id: Int, x: Int, y: Int, spanX: Int = 1, spanY: Int = 1, stackId: String = "", order: Int = 0) =
        WidgetPanelItem(
            appWidgetId = id,
            x = x,
            y = y,
            spanX = spanX,
            spanY = spanY,
            label = "item$id",
            itemType = ITEM_TYPE_APP,
            stackId = stackId,
            stackOrder = order,
        )

    private fun assertNoOverlap(items: List<WidgetPanelItem>) {
        for (i in items.indices) {
            for (j in 0 until i) {
                val a = items[i]
                val b = items[j]
                val overlap = a.x < b.x + b.spanX && a.x + a.spanX > b.x &&
                    a.y < b.y + b.spanY && a.y + a.spanY > b.y
                assertTrue("组件 ${a.appWidgetId} 与 ${b.appWidgetId} 重叠", !overlap)
            }
        }
    }

    @Test
    fun `overlap ratio requires center inside 28 percent inset and 70 percent overlap`() {
        val target = WidgetPanelStackLogic.RectF(0f, 0f, 100f, 100f)
        val centeredOverlap = WidgetPanelStackLogic.RectF(10f, 10f, 110f, 110f)
        val ratio = WidgetPanelStackLogic.computeStackOverlapRatio(centeredOverlap, target)
        assertNotNull(ratio)
        assertTrue(ratio!! >= 0.8f)

        val smallOverlap = WidgetPanelStackLogic.RectF(55f, 0f, 155f, 100f)
        assertNull(WidgetPanelStackLogic.computeStackOverlapRatio(smallOverlap, target))

        // 中心点落在 14% 内缩区、但已滑出 28% 内缩区，不能再抢普通换位。
        val justOutsideCenterInset = WidgetPanelStackLogic.RectF(24f, 24f, 124f, 124f)
        assertNull(WidgetPanelStackLogic.computeStackOverlapRatio(justOutsideCenterInset, target))

        // 中心在目标内缩区正中，但重叠占比只有 0.6，不够 0.70。
        val wideOverlap = WidgetPanelStackLogic.RectF(-40f, 20f, 140f, 80f)
        assertNull(WidgetPanelStackLogic.computeStackOverlapRatio(wideOverlap, target))
    }

    @Test
    fun `stackOnto creates stack and dissolveStack separates items`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            items = listOf(item(1, 0, 0), item(2, 1, 0)),
        )
        val stacked = WidgetPanelStackLogic.stackOnto(page, sourceId = 2, targetId = 1) { "stk_test" }
        val group = WidgetPanelStackLogic.stackItems(stacked, "stk_test")
        assertEquals(listOf(1, 2), group.map { it.appWidgetId })
        assertEquals(0, group[1].x)
        assertEquals(0, group[1].y)

        val dissolved = WidgetPanelStackLogic.dissolveStack(stacked, "stk_test")
        assertTrue(dissolved.items.none { it.isStacked })
        val a = dissolved.items.first { it.appWidgetId == 1 }
        val b = dissolved.items.first { it.appWidgetId == 2 }
        assertTrue(a.x != b.x || a.y != b.y)
    }

    @Test
    fun `nextIndex honors loopDisabled`() {
        assertEquals(0, WidgetPanelStackLogic.nextIndex(2, 1, 3, loopDisabled = false))
        assertEquals(2, WidgetPanelStackLogic.nextIndex(0, -1, 3, loopDisabled = false))
        assertEquals(2, WidgetPanelStackLogic.nextIndex(2, 1, 3, loopDisabled = true))
        assertEquals(0, WidgetPanelStackLogic.nextIndex(0, -1, 3, loopDisabled = true))
    }

    @Test
    fun `codec round-trips stack and dual-slot fields`() {
        val page = WidgetPanelPage(
            id = 7,
            columnCount = 4,
            rowCount = 8,
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = 10,
                    x = 1,
                    y = 2,
                    spanX = 2,
                    spanY = 2,
                    label = "Demo",
                    itemType = ITEM_TYPE_APP,
                    stackId = "stk_abc",
                    stackOrder = 2,
                    stackLoopDisabled = true,
                    clickActionPayload = "1\u001Ccom.example.app\u001D5",
                    longPressActionPayload = "46\u001C",
                    clickLaunchMode = WidgetPanelItem.LAUNCH_MODE_FULLSCREEN,
                    longPressLaunchMode = WidgetPanelItem.LAUNCH_MODE_FREEFORM,
                ),
            ),
        )
        val decoded = WidgetPanelCodec.decodePage(WidgetPanelCodec.encodePage(page))
        assertNotNull(decoded)
        val item = decoded!!.items.single()
        assertEquals("stk_abc", item.stackId)
        assertEquals(2, item.stackOrder)
        assertEquals(true, item.stackLoopDisabled)
        assertEquals("1\u001Ccom.example.app\u001D5", item.clickActionPayload)
        assertEquals("46\u001C", item.longPressActionPayload)
        assertEquals(WidgetPanelItem.LAUNCH_MODE_FULLSCREEN, item.clickLaunchMode)
        assertEquals(WidgetPanelItem.LAUNCH_MODE_FREEFORM, item.longPressLaunchMode)
    }

    @Test
    fun `ejectFromStack moves item out and normalizes remaining single item`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            items = listOf(item(1, 0, 0), item(2, 1, 0)),
        )
        val stacked = WidgetPanelStackLogic.stackOnto(page, sourceId = 2, targetId = 1) { "stk_eject" }
        val ejected = WidgetPanelStackLogic.ejectFromStack(stacked, "stk_eject", appWidgetId = 2)
        assertTrue(ejected.items.none { it.isStacked })
        val first = ejected.items.first { it.appWidgetId == 1 }
        val second = ejected.items.first { it.appWidgetId == 2 }
        assertTrue(first.x != second.x || first.y != second.y)
    }

    @Test
    fun `reorderStack updates stackOrder`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            items = listOf(item(1, 0, 0), item(2, 1, 0), item(3, 2, 0)),
        )
        val s1 = WidgetPanelStackLogic.stackOnto(page, sourceId = 2, targetId = 1) { "stk_ord" }
        val s2 = WidgetPanelStackLogic.stackOnto(s1, sourceId = 3, targetId = 1) { "stk_ord" }
        val reordered = WidgetPanelStackLogic.reorderStack(s2, "stk_ord", listOf(3, 1, 2))
        assertEquals(listOf(3, 1, 2), WidgetPanelStackLogic.stackItems(reordered, "stk_ord").map { it.appWidgetId })
    }

    @Test
    fun `stackOnto preserves own span and stackBounds computes union box`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            items = listOf(item(1, 0, 0, spanX = 2, spanY = 2), item(2, 2, 0, spanX = 1, spanY = 1)),
        )
        val stacked = WidgetPanelStackLogic.stackOnto(page, sourceId = 2, targetId = 1) { "stk_size" }
        val group = WidgetPanelStackLogic.stackItems(stacked, "stk_size")
        assertEquals(2, group.first { it.appWidgetId == 1 }.spanX)
        assertEquals(1, group.first { it.appWidgetId == 2 }.spanX)
        assertEquals(WidgetPanelStackLogic.GridRect(0, 0, 2, 2), WidgetPanelStackLogic.stackBounds(stacked, "stk_size"))
    }

    @Test
    fun `moveItemWithAutoSwapOrShift translates whole stack by uniform delta`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            items = listOf(
                item(1, 0, 0, spanX = 2, spanY = 2, stackId = "stk_mv", order = 0),
                item(2, 0, 0, spanX = 1, spanY = 1, stackId = "stk_mv", order = 1),
            ),
        )
        val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(page, page.items[0], targetX = 1, targetY = 2)
        val group = WidgetPanelStackLogic.stackItems(moved, "stk_mv")
        assertTrue(group.all { it.x == 1 && it.y == 2 })
        assertEquals(2, group.first { it.appWidgetId == 1 }.spanX)
        assertEquals(1, group.first { it.appWidgetId == 2 }.spanX)
    }

    @Test
    fun `dragging to occupied bottom row pushes bottom widget up inside rowCount`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            items = listOf(
                item(1, 0, 0, spanX = 4, spanY = 2),
                item(2, 0, 2, spanX = 4, spanY = 2),
                item(3, 0, 4, spanX = 4, spanY = 2),
            ),
        )
        val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(page, page.items[0], targetX = 0, targetY = 4)
        val a = moved.items.first { it.appWidgetId == 1 }
        val b = moved.items.first { it.appWidgetId == 2 }
        val c = moved.items.first { it.appWidgetId == 3 }
        assertEquals(4, a.y)
        assertTrue(moved.items.all { it.y >= 0 && it.y + it.spanY <= 6 })
        assertTrue(b.y + b.spanY <= c.y || c.y + c.spanY <= b.y)
    }

    @Test
    fun `dragging between two vertical widgets cascades cleanly`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 8,
            items = listOf(
                item(1, 0, 0, spanX = 4, spanY = 2),
                item(2, 0, 2, spanX = 4, spanY = 2),
                item(3, 0, 4, spanX = 4, spanY = 2),
            ),
        )
        val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(page, page.items[2], targetX = 0, targetY = 1)
        val a = moved.items.first { it.appWidgetId == 1 }
        val b = moved.items.first { it.appWidgetId == 2 }
        val c = moved.items.first { it.appWidgetId == 3 }
        assertEquals(1, c.y)
        assertTrue(moved.items.all { it.y >= 0 && it.y + it.spanY <= 8 })
        assertTrue(a.y != c.y && b.y != c.y)
    }

    @Test
    fun `partial overlap of same sized widgets pushes instead of swapping into an overlap`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 6,
            visibleRowCount = 6,
            items = listOf(
                item(1, 0, 0, spanX = 2, spanY = 2),
                item(2, 0, 2, spanX = 2, spanY = 2),
            ),
        )

        val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(
            page,
            page.items.first { it.appWidgetId == 1 },
            targetX = 0,
            targetY = 1,
        )
        val a = moved.items.first { it.appWidgetId == 1 }
        val b = moved.items.first { it.appWidgetId == 2 }
        assertEquals(1, a.y)
        assertEquals(3, b.y)
        assertNoOverlap(moved.items)
    }

    @Test
    fun `dragging sideways does not compact unrelated widgets or leave gaps moved`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 20,
            visibleRowCount = 8,
            items = listOf(
                item(1, 0, 0, spanX = 2, spanY = 2),
                item(2, 2, 0),
                item(3, 0, 10),
            ),
        )

        val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(
            page,
            page.items.first { it.appWidgetId == 1 },
            targetX = 1,
            targetY = 0,
        )
        val a = moved.items.first { it.appWidgetId == 1 }
        val b = moved.items.first { it.appWidgetId == 2 }
        val unrelated = moved.items.first { it.appWidgetId == 3 }
        assertEquals(1, a.x)
        assertEquals(0, a.y)
        assertEquals(2, b.y)
        assertEquals("无关组件不能被拖动自动上浮", 10, unrelated.y)
        assertNoOverlap(moved.items)
    }

    @Test
    fun `stackOnto wholeSourceStack merges every member in source order`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            rowCount = 8,
            items = listOf(
                // 列表顺序故意和 stackOrder 相反，验证按 stackOrder 追加。
                item(2, 0, 0, spanX = 2, spanY = 2, stackId = "src", order = 1),
                item(1, 0, 0, stackId = "src", order = 0),
                item(3, 2, 3),
            ),
        )

        val merged = WidgetPanelStackLogic.stackOnto(
            page = page,
            sourceId = 2,
            targetId = 3,
            wholeSourceStack = true,
        ) { "stk_merged" }
        val group = WidgetPanelStackLogic.stackItems(merged, "stk_merged")
        assertEquals(listOf(3, 1, 2), group.map { it.appWidgetId })
        assertEquals(listOf(0, 1, 2), group.map { it.stackOrder })
        assertTrue(merged.items.none { it.stackId == "src" })
        assertTrue(group.all { it.x == 2 && it.y == 3 })
        assertEquals(2, group.first { it.appWidgetId == 2 }.spanX)
        assertEquals(2, group.first { it.appWidgetId == 2 }.spanY)
        assertEquals(1, group.first { it.appWidgetId == 1 }.spanX)
    }
}
