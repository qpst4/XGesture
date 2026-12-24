package com.slideindex.app.external

import android.app.Application
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.actionDeeplinkPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class AppLinksActionUriTest {

    @Test
    fun typeAndPayloadRoundTrip() {
        val uri = AppLinks.actionUri("OPEN_LINK", "https://example.com/a?b=1&c=2")
        assertEquals("OPEN_LINK", uri.getQueryParameter(AppLinks.TYPE_PARAM))
        assertEquals(
            "https://example.com/a?b=1&c=2",
            uri.getQueryParameter(AppLinks.PAYLOAD_PARAM),
        )
    }

    /** Shell 命令里的换行与分隔符不能被 URI 编码吃掉。 */
    @Test
    fun shellPayloadKeepsControlChars() {
        val raw = "echo a\nb|"
        val uri = AppLinks.actionUri("EXECUTE_SHELL_COMMAND", raw)
        assertEquals(raw, uri.getQueryParameter(AppLinks.PAYLOAD_PARAM))
    }

    @Test
    fun blankPayloadIsOmitted() {
        val uri = AppLinks.actionUri("BACK")
        assertEquals("BACK", uri.getQueryParameter(AppLinks.TYPE_PARAM))
        assertNull(uri.getQueryParameter(AppLinks.PAYLOAD_PARAM))
    }

    @Test
    fun typeStaysAParseableEnumName() {
        val uri = AppLinks.actionUri("BACK", "")
        val type = GestureActionType.valueOf(uri.getQueryParameter(AppLinks.TYPE_PARAM)!!)
        assertEquals(GestureActionType.BACK, type)
    }

    /** 内置动作详情里的微件组件深链必须带具体组件，不能只剩 type 回退到默认组件。 */
    @Test
    fun widgetDeepLinkKeepsItsComponentType() {
        val entries = ActionCenterCatalog.entries.filter {
            it.type == GestureActionType.FLOAT_COMPONENT
        }
        assertTrue(entries.size > 1)
        for (entry in entries) {
            val payload = actionDeeplinkPayload(entry, entry.sample)
            assertEquals(entry.componentType, payload)
            val uri = AppLinks.actionUri(entry.type.name, payload)
            val fromLink = uri.getQueryParameter(AppLinks.PAYLOAD_PARAM)
            assertEquals(payload, fromLink)
            assertEquals(
                entry.sample,
                GestureAction.from(GestureActionType.FLOAT_COMPONENT, fromLink.orEmpty()),
            )
        }
    }
}
