package com.slideindex.app.settings

import com.slideindex.app.widget.ITEM_TYPE_ACTION
import com.slideindex.app.widget.ITEM_TYPE_APP
import com.slideindex.app.widget.WidgetPanelItem
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomWidgetConfigTest {

    @Test
    fun `codec roundtrip and malformed fallback`() {
        val base = CustomWidgetConfig(
            id = "w1",
            name = "常用工具",
            columns = 4,
            rows = 2,
        )
        val page = base.toWidgetPanelPage().copy(
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = -1,
                    x = 0,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "设置",
                    itemType = ITEM_TYPE_APP,
                    packageName = "com.android.settings",
                ),
                WidgetPanelItem(
                    appWidgetId = -2,
                    x = 1,
                    y = 0,
                    spanX = 2,
                    spanY = 1,
                    label = "返回",
                    itemType = ITEM_TYPE_ACTION,
                    intentUri = "BACK",
                ),
            ),
        )
        val source = listOf(base.withWidgetPanelPage(page))
        val encoded = CustomWidgetCodec.encode(source)
        val decoded = CustomWidgetCodec.decode(encoded)
        assertEquals(source, decoded)
        assertEquals(2, decoded.first().toWidgetPanelPage().items.size)
        assertEquals(emptyList<CustomWidgetConfig>(), CustomWidgetCodec.decode("not json"))
        assertEquals("", CustomWidgetCodec.encode(emptyList()))
    }

    @Test
    fun `outOfBoundsCount and resize crop items and clamp spans`() {
        val base = CustomWidgetConfig(
            id = "w1",
            name = "Test",
            columns = 4,
            rows = 3,
        )
        val page = base.toWidgetPanelPage().copy(
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = -1,
                    x = 0,
                    y = 0,
                    spanX = 3,
                    spanY = 1,
                    label = "Wide",
                    itemType = ITEM_TYPE_APP,
                ),
                WidgetPanelItem(
                    appWidgetId = -2,
                    x = 3,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "OutCol",
                    itemType = ITEM_TYPE_APP,
                ),
                WidgetPanelItem(
                    appWidgetId = -3,
                    x = 0,
                    y = 2,
                    spanX = 1,
                    spanY = 1,
                    label = "OutRow",
                    itemType = ITEM_TYPE_APP,
                ),
            ),
        )
        val config = base.withWidgetPanelPage(page)
        assertEquals(2, CustomWidgetCodec.outOfBoundsCount(config, newColumns = 2, newRows = 2))
        val resized = CustomWidgetCodec.resize(config, newColumns = 2, newRows = 2)
        assertEquals(2, resized.columns)
        assertEquals(2, resized.rows)
        val kept = resized.toWidgetPanelPage().items
        assertEquals(listOf(-1), kept.map { it.appWidgetId })
        assertEquals(2, kept.first().spanX)
    }

    @Test
    fun `roundtrip keeps action payload separators in custom widget page`() {
        // 回归：动作负载里的 \u001C 不能被 WidgetPanelCodec 的 sanitizeField 吃掉。
        val payload = "1\u001Ccom.example.app\u001D5"
        val base = CustomWidgetConfig(id = "w2", name = "动作测试", columns = 4, rows = 2)
        val page = base.toWidgetPanelPage().copy(
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = -1,
                    x = 0,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "启动应用",
                    itemType = ITEM_TYPE_ACTION,
                    intentUri = payload,
                ),
            ),
        )

        val decoded = CustomWidgetCodec.decode(
            CustomWidgetCodec.encode(listOf(base.withWidgetPanelPage(page))),
        )
        val item = decoded.first().toWidgetPanelPage().items.single()

        assertEquals(payload, item.intentUri)
        assertEquals(ITEM_TYPE_ACTION, item.itemType)
    }
}
