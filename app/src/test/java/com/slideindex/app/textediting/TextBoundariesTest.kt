package com.slideindex.app.textediting

import com.slideindex.app.gesture.CursorMovement
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class TextBoundariesTest {
    @Test fun paragraphsUseExplicitBreaksRatherThanVisualWrapping() {
        val text = "first paragraph\n第二段文字\nlast"
        assertEquals(16, TextBoundaries.endpoint(text, 18, CursorMovement.PARAGRAPH_START))
        assertEquals(21, TextBoundaries.endpoint(text, 18, CursorMovement.PARAGRAPH_END))
        assertEquals(0, TextBoundaries.endpoint(text, 10, CursorMovement.PARAGRAPH_START))
        assertEquals(15, TextBoundaries.endpoint(text, 10, CursorMovement.PARAGRAPH_END))
        assertEquals(0, TextBoundaries.endpoint(text, text.length, CursorMovement.TEXT_START))
        assertEquals(text.length, TextBoundaries.endpoint(text, 0, CursorMovement.TEXT_END))
    }

    @Test fun emptyTextCrLfAndInvalidSelectionsAreHandled() {
        assertEquals(0, TextBoundaries.endpoint("", 0, CursorMovement.TEXT_END))
        assertEquals(3, TextBoundaries.endpoint("a\r\nb", 4, CursorMovement.PARAGRAPH_START))
        assertEquals(1, TextBoundaries.endpoint("a\r\nb", 0, CursorMovement.PARAGRAPH_END))
        assertEquals(2, TextBoundaries.endpoint("a\u2029b", 3, CursorMovement.PARAGRAPH_START))
        assertNull(TextBoundaries.endpoint("a", -1, CursorMovement.TEXT_START))
        assertNull(TextBoundaries.word("a", -1))
        assertNull(TextBoundaries.word("", 0))
        assertNull(TextBoundaries.word("  ", 1))
    }

    @Test fun wordSelectionExcludesPunctuationAndSupportsEndOfText() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            assertEquals(0..4, TextBoundaries.word("hello, world", 2))
            assertEquals(7..11, TextBoundaries.word("hello, world", 12))
            assertNull(TextBoundaries.word("hello, world", 5))
            assertNull(TextBoundaries.word("hello, world", 6))
            assertNull(TextBoundaries.word("😀", 0))
        } finally { Locale.setDefault(before) }
    }
}
