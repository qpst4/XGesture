package com.slideindex.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

class InjectTextPlaceholdersHistoryTest {
    @Test
    fun openEndedAndNegativeHistorySpecsFetchFullAvailableWindow() {
        assertEquals(
            InjectTextPlaceholders.MAX_CLIPBOARD_HISTORY_QUERY,
            InjectTextPlaceholders.requiredHistoryCount(listOf("0:")),
        )
        assertEquals(
            InjectTextPlaceholders.MAX_CLIPBOARD_HISTORY_QUERY,
            InjectTextPlaceholders.requiredHistoryCount(listOf("2:")),
        )
        assertEquals(
            InjectTextPlaceholders.MAX_CLIPBOARD_HISTORY_QUERY,
            InjectTextPlaceholders.requiredHistoryCount(listOf("-1")),
        )
        assertEquals(
            InjectTextPlaceholders.MAX_CLIPBOARD_HISTORY_QUERY,
            InjectTextPlaceholders.requiredHistoryCount(listOf("-2:-1")),
        )
    }

    @Test
    fun positiveHistorySpecsOnlyFetchWhatTheyNeed() {
        assertEquals(4, InjectTextPlaceholders.requiredHistoryCount(listOf("3")))
        assertEquals(4, InjectTextPlaceholders.requiredHistoryCount(listOf("1:4")))
        assertEquals(3, InjectTextPlaceholders.requiredHistoryCount(listOf(":3")))
        assertEquals(1, InjectTextPlaceholders.requiredHistoryCount(listOf("", "0")))
    }

    @Test
    fun negativeIndicesResolveAgainstCompleteHistory() {
        val history = listOf("newest", "second", "middle", "fourth", "oldest")
        assertEquals(4, InjectTextPlaceholders.normalizeIndex(-1, history.size))
        assertEquals("oldest", history[InjectTextPlaceholders.normalizeIndex(-1, history.size)!!])
        assertEquals(
            listOf("fourth", "oldest"),
            InjectTextPlaceholders.sliceHistory(history, -2, history.size),
        )
        assertEquals(
            listOf("fourth"),
            InjectTextPlaceholders.sliceHistory(history, -2, -1),
        )
    }
}
