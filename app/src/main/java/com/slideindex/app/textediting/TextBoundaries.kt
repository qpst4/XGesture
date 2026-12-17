package com.slideindex.app.textediting

import com.slideindex.app.gesture.CursorMovement
import java.text.BreakIterator
import java.util.Locale

/** Offsets use the editor's UTF-16 coordinates. Never rebuild the editor's text. */
internal object TextBoundaries {
    fun word(text: String, cursor: Int): IntRange? {
        if (cursor !in 0..text.length || text.isEmpty()) return null
        val iterator = BreakIterator.getWordInstance(Locale.getDefault()).apply { setText(text) }
        val probe = if (cursor == text.length) cursor - 1 else cursor
        val start = if (iterator.isBoundary(probe)) probe else iterator.preceding(probe)
        val end = iterator.following(probe)
        if (start < 0 || end <= start || text.substring(start, end).none { it.isLetterOrDigit() }) return null
        return start until end
    }

    fun endpoint(text: String, cursor: Int, movement: CursorMovement): Int? {
        if (cursor !in 0..text.length) return null
        fun separator(c: Char) = c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029'
        return when (movement) {
            CursorMovement.TEXT_START -> 0
            CursorMovement.TEXT_END -> text.length
            CursorMovement.PARAGRAPH_START -> {
                var start = cursor
                while (start > 0 && !separator(text[start - 1])) start--
                start
            }
            CursorMovement.PARAGRAPH_END -> {
                var end = cursor
                while (end < text.length && !separator(text[end])) end++
                end
            }
            else -> null
        }
    }
}
