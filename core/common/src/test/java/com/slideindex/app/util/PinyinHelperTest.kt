package com.slideindex.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拼音检索键的行为。
 *
 * 这三个函数被应用抽屉、克隆应用、冻结列表、设置搜索、系统设置匹配共用：改了任何一个，
 * 排序与搜索会在多个界面同时变，但没有编译错误。多音字现在有常见词组读音表与单字默认读音
 * 修正；这里钉住“重复调用结果稳定”，防止缓存把它变成随机值。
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
        // 多音字（重 / 行 / 长）按词组/默认读音解析：缓存前后必须一致，不能随调用次数变化。
        val labels = listOf("重庆", "银行", "长大")
        val first = labels.map(PinyinHelper::sortKey)
        repeat(5) {
            assertEquals(first, labels.map(PinyinHelper::sortKey))
            assertEquals(labels.map(PinyinHelper::initialKey), labels.map(PinyinHelper::initialKey))
        }
        assertTrue("多音字不应退化成空串", first.all { it.isNotEmpty() && it.first().isLetter() })
    }

    @Test
    fun phraseReadingsResolveCommonPolyphonicWords() {
        assertEquals("tiaojie", PinyinHelper.sortKey("调节"))
        assertEquals("hdtjld", PinyinHelper.initialKey("滑动调节亮度"))
        assertEquals("hdtjyl", PinyinHelper.initialKey("滑动调节音量"))
        assertEquals("chongqing", PinyinHelper.sortKey("重庆"))
        assertEquals("cq", PinyinHelper.initialKey("重庆"))
        assertEquals("yinhang", PinyinHelper.sortKey("银行"))
        assertEquals("yh", PinyinHelper.initialKey("银行"))
        assertEquals("changdu", PinyinHelper.sortKey("长度"))
        assertEquals("cd", PinyinHelper.initialKey("长度"))
        assertEquals("yinyue", PinyinHelper.sortKey("音乐"))
        assertEquals("yy", PinyinHelper.initialKey("音乐"))
        assertEquals("yincang", PinyinHelper.sortKey("隐藏"))
        assertEquals("yc", PinyinHelper.initialKey("隐藏"))
        assertEquals("tanchuang", PinyinHelper.sortKey("弹窗"))
        assertEquals("tc", PinyinHelper.initialKey("弹窗"))
        assertEquals("pianyi", PinyinHelper.sortKey("便宜"))
        assertEquals("py", PinyinHelper.initialKey("便宜"))
        assertEquals("zhuanji", PinyinHelper.sortKey("传记"))
        assertEquals("zj", PinyinHelper.initialKey("传记"))
        assertEquals("kuaiji", PinyinHelper.sortKey("会计"))
        assertEquals("kj", PinyinHelper.initialKey("会计"))
        assertEquals("juejiang", PinyinHelper.sortKey("倔强"))
        assertEquals("jj", PinyinHelper.initialKey("倔强"))
        assertEquals("xiamen", PinyinHelper.sortKey("厦门"))
        assertEquals("xm", PinyinHelper.initialKey("厦门"))
        assertEquals("gama", PinyinHelper.sortKey("伽马"))
        assertEquals("gm", PinyinHelper.initialKey("伽马"))
        assertEquals("shuailing", PinyinHelper.sortKey("率领"))
        assertEquals("sl", PinyinHelper.initialKey("率领"))
        assertEquals("geili", PinyinHelper.sortKey("给力"))
        assertEquals("gl", PinyinHelper.initialKey("给力"))
        assertEquals("jiyu", PinyinHelper.sortKey("给予"))
        assertEquals("jy", PinyinHelper.initialKey("给予"))
        assertEquals("ke", PinyinHelper.sortKey("壳"))
        assertEquals("k", PinyinHelper.initialKey("壳"))
        assertEquals("xr", PinyinHelper.initialKey("吓人"))
        assertEquals("kh", PinyinHelper.initialKey("恐吓"))
        assertEquals("sc", PinyinHelper.initialKey("刹车"))
        assertEquals("cn", PinyinHelper.initialKey("刹那"))
        assertEquals("bg", PinyinHelper.initialKey("曝光"))
        assertEquals("ps", PinyinHelper.initialKey("曝晒"))
    }
}
