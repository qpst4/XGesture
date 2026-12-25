package com.slideindex.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 回归：动作格子（ITEM_TYPE_ACTION）把 encodeActionPayload 的负载存在 intentUri 里，
 * 负载形如 `<typeId>\u001C<正文>`。WidgetPanelCodec 曾经用 sanitizeField 直接删掉 \u001C，
 * 导致解码后 parseActionPayload 永远返回 null，点击动作格子无任何反应（长按覆盖不受影响）。
 */
class WidgetPanelCodecActionPayloadTest {

    @Test
    fun roundTrip_preservesActionItemIntentUriPayload() {
        val backPayload = "4\u001C"
        val launchPayload = "1\u001Ccom.example.app\u001D5"
        val page = WidgetPanelPage(
            id = 5L,
            columnCount = 4,
            rowCount = 4,
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = -11,
                    x = 0,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "返回",
                    itemType = ITEM_TYPE_ACTION,
                    intentUri = backPayload,
                ),
                WidgetPanelItem(
                    appWidgetId = -12,
                    x = 1,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "启动应用",
                    itemType = ITEM_TYPE_ACTION,
                    intentUri = launchPayload,
                ),
                WidgetPanelItem(
                    appWidgetId = -13,
                    x = 2,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "示例应用",
                    itemType = ITEM_TYPE_APP,
                    packageName = "com.example.app",
                ),
            ),
        )

        val decoded = WidgetPanelCodec.decodePage(WidgetPanelCodec.encodePage(page))

        assertEquals(3, decoded?.items?.size)
        assertEquals(backPayload, decoded?.items?.get(0)?.intentUri)
        assertEquals(launchPayload, decoded?.items?.get(1)?.intentUri)
        assertEquals(ITEM_TYPE_ACTION, decoded?.items?.get(1)?.itemType)
        assertEquals("com.example.app", decoded?.items?.get(2)?.packageName)
    }

    @Test
    fun roundTrip_preservesActionPayload_withLayoutPercentOverrides() {
        // 布局百分比会追加 EXT_SEP(\u001C) 段：动作负载里的 \u001C 必须先被转义，不能再和它相撞。
        val payload = "1\u001Ccom.example.app"
        val page = WidgetPanelPage(
            id = 6L,
            columnCount = 4,
            rowCount = 4,
            cellWidthPercent = 30,
            marginLeftPercent = 10,
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = -21,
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

        val decoded = WidgetPanelCodec.decodePage(WidgetPanelCodec.encodePage(page))

        assertEquals(payload, decoded?.items?.single()?.intentUri)
        assertEquals(30, decoded?.cellWidthPercent)
        assertEquals(10, decoded?.marginLeftPercent)
    }

    @Test
    fun roundTrip_preservesShortcutIntentUriWithPercentEncoding() {
        // 转义会顺带把 '%' 变成 '%25'：解码必须还原，普通快捷方式 URI 不能因此变形。
        val intentUri = "intent://example.com/a?q=x%20y#Intent;scheme=https;end"
        val page = WidgetPanelPage(
            id = 7L,
            items = listOf(
                WidgetPanelItem(
                    appWidgetId = -31,
                    x = 0,
                    y = 0,
                    spanX = 1,
                    spanY = 1,
                    label = "快捷方式",
                    itemType = ITEM_TYPE_SHORTCUT,
                    packageName = "com.example.app",
                    intentUri = intentUri,
                ),
            ),
        )

        val decoded = WidgetPanelCodec.decodePage(WidgetPanelCodec.encodePage(page))

        assertEquals(intentUri, decoded?.items?.single()?.intentUri)
    }
}
