package com.slideindex.app.overlay.pickresult

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 取词面板「当前文本」三态（WORD_TAP / SELECT / EDIT）的纯函数单测。
 *
 * 这些用例只覆盖**合法输入**：本文件落地时行为与线上一致（单边夹取原样保留），
 * 越界夹取的修复与用例在下一次提交里单独进来（重构提交不改行为）。
 */
class PickResultActiveTextTest {

    private fun active(
        mode: PickResultTextMode,
        text: String = "hello world",
        wordTokens: List<String> = listOf("hello", " ", "world"),
        selectedWordIndices: Set<Int> = emptySet(),
        selectionStart: Int = 0,
        selectionEnd: Int = 0,
        fieldText: String = text,
        fieldSelectionStart: Int = 0,
        fieldSelectionEnd: Int = 0,
        fieldSelectionCollapsed: Boolean = true,
    ): String = pickResultActiveText(
        mode = mode,
        text = text,
        wordTokens = wordTokens,
        selectedWordIndices = selectedWordIndices,
        selectionStart = selectionStart,
        selectionEnd = selectionEnd,
        fieldText = fieldText,
        fieldSelectionStart = fieldSelectionStart,
        fieldSelectionEnd = fieldSelectionEnd,
        fieldSelectionCollapsed = fieldSelectionCollapsed,
    )

    @Test
    fun wordTap_withoutSelection_returnsWholeText() {
        assertEquals("hello world", active(PickResultTextMode.WORD_TAP))
    }

    @Test
    fun wordTap_withEveryTokenSelected_returnsWholeText() {
        val tokens = listOf("hello", " ", "world")
        assertEquals(
            "hello world",
            active(PickResultTextMode.WORD_TAP, wordTokens = tokens, selectedWordIndices = setOf(0, 1, 2)),
        )
    }

    @Test
    fun wordTap_withSubset_joinsSelectedTokensAndKeepsSelectedWhitespace() {
        val tokens = listOf("hello", " ", "big", " ", "world")
        assertEquals(
            "hello big",
            active(
                PickResultTextMode.WORD_TAP,
                text = "hello big world",
                wordTokens = tokens,
                selectedWordIndices = setOf(2, 0, 1),
            ),
        )
    }

    @Test
    fun wordTap_withOutOfRangeIndex_fallsBackToWholeText() {
        // 索引取不到 token → 拼出来是空串 → 退回全文，而不是返回空。
        assertEquals(
            "hello world",
            active(PickResultTextMode.WORD_TAP, wordTokens = listOf("hello"), selectedWordIndices = setOf(7)),
        )
    }

    @Test
    fun wordTap_withOutOfRangeIndexAmongValidOnes_skipsMissingToken() {
        assertEquals(
            "hello",
            active(
                PickResultTextMode.WORD_TAP,
                wordTokens = listOf("hello", " ", "world"),
                selectedWordIndices = setOf(0),
            ),
        )
    }

    @Test
    fun select_forwardRange_returnsSubstring() {
        assertEquals(
            "hello",
            active(PickResultTextMode.SELECT, selectionStart = 0, selectionEnd = 5),
        )
    }

    @Test
    fun select_rangeAtTextEnd_returnsTail() {
        assertEquals(
            "world",
            active(PickResultTextMode.SELECT, selectionStart = 6, selectionEnd = 11),
        )
    }

    @Test
    fun select_reversedRange_returnsWholeText() {
        assertEquals(
            "hello world",
            active(PickResultTextMode.SELECT, selectionStart = 5, selectionEnd = 2),
        )
    }

    @Test
    fun select_zeroWidth_returnsWholeText() {
        assertEquals(
            "hello world",
            active(PickResultTextMode.SELECT, selectionStart = 4, selectionEnd = 4),
        )
    }

    @Test
    fun edit_withNonCollapsedSelection_returnsFieldSubstring() {
        assertEquals(
            "big",
            active(
                PickResultTextMode.EDIT,
                fieldText = "hello big world",
                fieldSelectionStart = 6,
                fieldSelectionEnd = 9,
                fieldSelectionCollapsed = false,
            ),
        )
    }

    @Test
    fun edit_withCollapsedSelection_returnsFieldText() {
        assertEquals(
            "edited",
            active(PickResultTextMode.EDIT, fieldText = "edited", fieldSelectionCollapsed = true),
        )
    }

    @Test
    fun edit_withBlankFieldText_fallsBackToOriginalText() {
        assertEquals(
            "hello world",
            active(PickResultTextMode.EDIT, fieldText = "   ", fieldSelectionCollapsed = true),
        )
    }
}
