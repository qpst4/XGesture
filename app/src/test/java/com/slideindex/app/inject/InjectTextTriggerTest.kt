package com.slideindex.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InjectTextTriggerTest {

    private fun entry(trigger: String) = InjectTextEntry(
        id = "e1",
        groupId = "g1",
        name = "e1",
        content = "x",
        triggerWords = trigger,
    )

    @Test
    fun matchesLiteralAndRegexTriggers() {
        assertTrue(InjectTextTrigger.matches(entry("abc"), "xxabcxx"))
        assertFalse(InjectTextTrigger.matches(entry("abc"), "xxabxx"))
        assertTrue(InjectTextTrigger.matches(entry("\\d+"), "abc123"))
        assertTrue(InjectTextTrigger.matches(entry("("), "x(y")) // 非法正则按普通子串匹配
    }

    @Test
    fun matchingEntriesSkipsBlankTriggersAndEmptyInput() {
        val entries = listOf(
            entry("ab").copy(id = "a"),
            entry("").copy(id = "b"),
            entry("cd").copy(id = "c"),
        )
        assertEquals(listOf("a", "c"), InjectTextTrigger.matchingEntries(entries, "abcd").map { it.id })
        assertTrue(InjectTextTrigger.matchingEntries(entries, "").isEmpty())
    }

    @Test
    fun replacesOnlyNearestMatchLeftOfCursor() {
        val e = entry("ab")
        val r = InjectTextTrigger.replaceNearestTriggerBeforeCursor(e, "ab11ab", 6, "X")
        assertEquals("ab11X", r?.text)
        assertEquals(5, r?.cursor)
    }

    @Test
    fun doesNotReplaceMatchToRightOfCursor() {
        val e = entry("ab")
        assertNull(InjectTextTrigger.replaceNearestTriggerBeforeCursor(e, "xxab", 1, "X"))
    }

    @Test
    fun replacementWithDollarSignIsLiteral() {
        val e = entry("hi")
        val r = InjectTextTrigger.replaceNearestTriggerBeforeCursor(e, "hi there", 2, "$1")
        assertEquals("$1 there", r?.text)
        assertEquals(2, r?.cursor)
    }
}
