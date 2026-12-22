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

    @Test
    fun `overlap ratio requires center inside 14 percent inset and 55 percent overlap`() {
        val target = WidgetPanelStackLogic.RectF(0f, 0f, 100f, 100f)
        val centeredOverlap = WidgetPanelStackLogic.RectF(10f, 10f, 110f, 110f)
        val ratio = WidgetPanelStackLogic.computeStackOverlapRatio(centeredOverlap, target)
        assertNotNull(ratio)
        assertTrue(ratio!! >= 0.8f)

        val smallOverlap = WidgetPanelStackLogic.RectF(55f, 0f, 155f, 100f)
        assertNull(WidgetPanelStackLogic.computeStackOverlapRatio(smallOverlap, target))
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
}
