package com.slideindex.app.link

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleJsonRoundTripTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Test
    fun clipboardFieldsSurviveRoundTrip() {
        val rule = LinkDispatchRule(
            pattern = "abc",
            writeClipboardOnLongPress = true,
            clipboardTemplate = "pre-{url}-post",
        )
        val raw = json.encodeToString(listOf(rule))
        val back = json.decodeFromString<List<LinkDispatchRule>>(raw).single()
        assertEquals(true, back.writeClipboardOnLongPress)
        assertEquals("pre-{url}-post", back.clipboardTemplate)
    }
}
