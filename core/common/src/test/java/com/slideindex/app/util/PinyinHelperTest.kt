package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拼音检索键的行为。
 *
 * 这三个函数被应用抽屉、克隆应用、冻结列表、设置搜索、系统设置匹配共用：改了任何一个，
 * 排序与搜索会在多个界面同时变，但没有编译错误。多音字只取第一个读音是刻意的取舍
 * （与 pinyin4j 的默认行为一致），这里钉住"重复调用结果稳定"，防止缓存把它变成随机值。
 */
class PinyinHelperTest {

    @Test
    fun firstLetter_mapsHanAsciiAndDigits() {
        assertEquals('X', PinyinHelper.firstLetter("悬浮球"))
        assertEquals('W', PinyinHelper.firstLetter("微信"))
        assertEquals('A', PinyinHelper.firstLetter("activity"))
        assertEquals('#', PinyinHelper.firstLetter("123"))
        assertEquals('#', PinyinHelper.firstLetter(""))
        assertEquals('#', PinyinHelper.firstLetter("   "))
    }

    @Test
    fun sortKey_buildsFullPinyin() {
        assertEquals("xuanfuqiu", PinyinHelper.sortKey("悬浮球"))
        assertEquals("shezhi", PinyinHelper.sortKey("设置"))
        assertEquals("xuanfuqiu20", PinyinHelper.sortKey("悬浮球 2.0"))
        // 英文按小写参与排序，标点与空格被丢弃。
        assertEquals("wifi", PinyinHelper.sortKey("Wi-Fi"))
    }

    @Test
    fun initialKey_takesFirstLetterOfEachSyllable() {
        assertEquals("xfq", PinyinHelper.initialKey("悬浮球"))
        assertEquals("pmcl", PinyinHelper.initialKey("屏幕常亮"))
        assertEquals("xfq20", PinyinHelper.initialKey("悬浮球 2.0"))
        assertEquals("xfqfloat", PinyinHelper.initialKey("悬浮球 Float"))
    }

    @Test
    fun emptyLabelsFallBackToHash() {
        assertEquals("#", PinyinHelper.sortKey(""))
        assertEquals("#", PinyinHelper.initialKey(""))
        assertEquals("#", PinyinHelper.sortKey("   "))
        assertEquals("#", PinyinHelper.initialKey("   "))
    }

    @Test
    fun nonHanPunctuationIsDroppedNotMangled() {
        assertEquals("xuanfuqiu", PinyinHelper.sortKey("悬浮球！"))
        assertEquals("xfq", PinyinHelper.initialKey("悬浮球！"))
    }

    @Test
    fun repeatedCallsAreStableForPolyphonicCharacters() {
        // 多音字（重 / 行 / 长）取第一个读音：缓存前后必须一致，不能随调用次数变化。
        val labels = listOf("重庆", "银行", "长大")
        val first = labels.map(PinyinHelper::sortKey)
        repeat(5) {
            assertEquals(first, labels.map(PinyinHelper::sortKey))
            assertEquals(labels.map(PinyinHelper::initialKey), labels.map(PinyinHelper::initialKey))
        }
        assertTrue("多音字不应退化成空串", first.all { it.isNotEmpty() && it.first().isLetter() })
    }
}
