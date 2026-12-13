package com.slideindex.app.overlay

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 取词浮层文本工具条的剪切 / 粘贴 / 选区取文本。
 *
 * 这几条是纯 `TextFieldValue` 运算，出错不会编译失败，只会在真机上表现成
 * "剪切少一个字"、"光标跳错位置"或 IME 组合态下直接崩。越界 selection 是重点：
 * `selectedText` 早就夹取了，但剪切/粘贴过去直接用 `selection.min/max` 做 substring。
 */
class OverlaySelectionToolbarTextOpsTest {

    private val text = "hello world"

    private fun value(
        selection: TextRange,
        body: String = text,
    ) = TextFieldValue(body, selection)

    // ---- selectedText ----

    @Test
    fun selectedTextReturnsTheSubstring() {
        assertEquals("world", selectedText(text, TextRange(6, 11)))
        assertEquals("hello", selectedText(text, TextRange(0, 5)))
    }

    @Test
    fun selectedTextHandlesReversedRanges() {
        assertEquals("world", selectedText(text, TextRange(11, 6)))
    }

    @Test
    fun selectedTextReturnsNullForCollapsedSelection() {
        assertNull(selectedText(text, TextRange(5)))
    }

    @Test
    fun selectedTextClampsOutOfRangeSelections() {
        assertEquals(text, selectedText(text, TextRange(0, 999)))
        assertEquals("hello", selectedText(text, TextRange(0, 5)))
    }

    // ---- cut ----

    @Test
    fun cutRemovesTheSelectionAndMovesTheCursor() {
        val copied = mutableListOf<String>()
        val result = cutTextFieldValue(value(TextRange(6, 11))) { copied += it }
        assertEquals("hello ", result.text)
        assertEquals(TextRange(6), result.selection)
        assertEquals(listOf("world"), copied)
    }

    @Test
    fun cutHandlesReversedSelection() {
        val copied = mutableListOf<String>()
        val result = cutTextFieldValue(value(TextRange(11, 6))) { copied += it }
        assertEquals("hello ", result.text)
        assertEquals(TextRange(6), result.selection)
        assertEquals(listOf("world"), copied)
    }

    @Test
    fun cutWithCollapsedSelectionIsANoOp() {
        val copied = mutableListOf<String>()
        val original = value(TextRange(5))
        assertEquals(original, cutTextFieldValue(original) { copied += it })
        assertEquals(emptyList<String>(), copied)
    }

    @Test
    fun cutWithOutOfRangeSelectionDoesNotThrow() {
        // 回归：旧实现直接 substring(min..max)，越界会 IndexOutOfBounds。
        val copied = mutableListOf<String>()
        val result = cutTextFieldValue(value(TextRange(0, 999))) { copied += it }
        assertEquals("", result.text)
        assertEquals(TextRange(0), result.selection)
        assertEquals(listOf(text), copied)
    }

    // ---- insert（粘贴的纯文本部分） ----

    @Test
    fun insertReplacesTheSelectionAndMovesTheCursor() {
        val result = insertTextFieldValue(value(TextRange(6, 11)), "there")
        assertEquals("hello there", result.text)
        assertEquals(TextRange(11), result.selection)
    }

    @Test
    fun insertAtCollapsedCursor() {
        val result = insertTextFieldValue(value(TextRange(5)), "!")
        assertEquals("hello! world", result.text)
        assertEquals(TextRange(6), result.selection)
    }

    @Test
    fun insertEmptyTextIsANoOp() {
        val original = value(TextRange(6, 11))
        assertEquals(original, insertTextFieldValue(original, ""))
    }

    @Test
    fun insertWithOutOfRangeSelectionDoesNotThrow() {
        val result = insertTextFieldValue(value(TextRange(5, 999)), "X")
        assertEquals("helloX", result.text)
        assertEquals(TextRange(6), result.selection)
    }

    @Test
    fun insertIntoAnEmptyField() {
        val result = insertTextFieldValue(TextFieldValue("", TextRange(0)), "abc")
        assertEquals("abc", result.text)
        assertEquals(TextRange(3), result.selection)
    }
}
