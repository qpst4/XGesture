package com.slideindex.app.link

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun oldRuleJsonWithoutClipboardFieldsUsesDefaults() {
        val back = json.decodeFromString<LinkDispatchRule>(
            """{"id":"old","pattern":"abc"}""",
        )
        assertFalse(back.writeClipboardOnLongPress)
        assertFalse(back.textMultiMatch)
        assertNull(back.clipboardTemplate)
    }

    @Test
    fun clipboardFieldsParticipateInSameBehavior() {
        val base = LinkDispatchRule(pattern = "abc")
        assertFalse(base.sameBehavior(base.copy(writeClipboardOnLongPress = true)))
        assertFalse(base.sameBehavior(base.copy(clipboardTemplate = "{text}")))
        assertFalse(base.sameBehavior(base.copy(textMultiMatch = true)))
        assertEquals(base, base.copy(writeClipboardOnLongPress = true).copy(writeClipboardOnLongPress = false))
    }

    @Test
    fun textMultiMatchSurvivesRoundTrip() {
        val rule = LinkDispatchRule(pattern = "abc", textMultiMatch = true)
        val raw = json.encodeToString(listOf(rule))
        val back = json.decodeFromString<List<LinkDispatchRule>>(raw).single()
        assertEquals(true, back.textMultiMatch)
    }
}
