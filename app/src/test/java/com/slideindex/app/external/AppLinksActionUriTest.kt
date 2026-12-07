package com.slideindex.app.external

import android.app.Application
import com.slideindex.app.gesture.GestureActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
