package com.slideindex.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** 全 App 文字图标排版规范：grapheme 截断与 1/2 字单行、3–4 字两行。 */
class TextIconLayoutTest {

    @Test
    fun singleAndDoubleGraphemeStayOnOneLine() {
        assertEquals(TextIconLayout.Spec(listOf("A"), 0.62f), TextIconLayout.spec("A"))
        assertEquals(TextIconLayout.Spec(listOf("你好"), 0.46f), TextIconLayout.spec("你好"))
    }

    @Test
    fun threeAndFourGraphemesWrapIntoTwoLines() {
        assertEquals(TextIconLayout.Spec(listOf("一二", "三"), 0.34f), TextIconLayout.spec("一二三"))
        assertEquals(TextIconLayout.Spec(listOf("一二", "三四"), 0.34f), TextIconLayout.spec("一二三四"))
    }

    @Test
    fun moreThanFourGraphemesAreTruncated() {
        assertEquals(TextIconLayout.Spec(listOf("一二", "三四"), 0.34f), TextIconLayout.spec("一二三四五"))
    }

    @Test
    fun emojiGraphemesAreNotSplitByUtf16Units() {
        val spec = TextIconLayout.spec("😀😀😀😀😀")
        assertEquals(listOf("😀😀", "😀😀"), spec?.lines)
    }
}
