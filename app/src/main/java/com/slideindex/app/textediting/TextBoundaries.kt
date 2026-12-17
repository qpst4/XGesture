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
            CursorMovement.PREVIOUS_LINE -> explicitLineTarget(text, cursor, -1)
            CursorMovement.NEXT_LINE -> explicitLineTarget(text, cursor, 1)
            else -> null
        }
    }

    /**
     * 按显式换行分段移动时保持码点列。没有 Layout 时的兜底：自动软换行仍需要编辑器自己的 Layout。
     * 第一行再向上到全文开头，最后一行再向下到全文结尾（单行因此是 0 / length）。
     */
    fun explicitLineTarget(text: String, cursor: Int, direction: Int): Int {
        if (cursor !in 0..text.length) return cursor
        if (direction == 0) return cursor
        val lines = mutableListOf<Pair<Int, Int>>()
        var start = 0
        var index = 0
        while (index < text.length) {
            val c = text[index]
            if (c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029') {
                lines.add(start to index)
                if (c == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                index++
                start = index
            } else {
                index++
            }
        }
        lines.add(start to text.length)
        val current = lines.indexOfLast { it.first <= cursor }.coerceAtLeast(0)
        val column = text.codePointCount(lines[current].first, cursor.coerceAtMost(lines[current].second))
        val target = current + if (direction < 0) -1 else 1
        if (target < 0) return 0
        if (target >= lines.size) return text.length
        val range = lines[target]
        val targetColumn = column.coerceAtMost(text.codePointCount(range.first, range.second))
        return text.offsetByCodePoints(range.first, targetColumn)
    }
}
