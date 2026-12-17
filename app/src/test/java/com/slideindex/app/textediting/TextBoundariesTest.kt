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
    @Test fun explicitLinesKeepCodePointColumnAndFallBackToTextEdges() {
        val text = "a😀b\n12😀45\nxy"
        assertEquals(0, TextBoundaries.explicitLineTarget("single line", 5, -1))
        assertEquals(11, TextBoundaries.explicitLineTarget("single line", 5, 1))
        assertEquals(7, TextBoundaries.explicitLineTarget(text, 3, 1))
        assertEquals(3, TextBoundaries.explicitLineTarget(text, 7, -1))
        assertEquals(5, TextBoundaries.explicitLineTarget("ab\r\ncd", 1, 1))
        assertEquals(1, TextBoundaries.explicitLineTarget("ab\r\ncd", 5, -1))
        assertEquals(text.length, TextBoundaries.explicitLineTarget(text, text.length, 1))
        assertEquals(0, TextBoundaries.explicitLineTarget(text, 0, -1))
    }

    @Test fun shorterTargetLineClampsColumnAndNextStepContinuesFromNewLine() {
        val text = "abcdef\nxy\n123456"
        val atEndOfShortLine = TextBoundaries.explicitLineTarget(text, 3, 1)
        assertEquals(9, atEndOfShortLine)
        assertEquals(12, TextBoundaries.explicitLineTarget(text, atEndOfShortLine, 1))
    }
}
