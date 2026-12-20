package com.slideindex.app.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NameSearchMatcherTest {

    @Test
    fun singleCharacterOnlyMatchesPrefix() {
        assertNotNull(NameSearchMatcher.score("截", listOf("截屏")))
        assertNull(NameSearchMatcher.score("屏", listOf("截屏")))
        assertNull(NameSearchMatcher.score("x", listOf("wx")))
    }

    @Test
    fun subsequenceMatchesAndStartAndGapsAreRanked() {
        val contiguous = NameSearchMatcher.score("abc", listOf("abcxx"))!!
        val gapped = NameSearchMatcher.score("abc", listOf("axbc"))!!
        assertTrue(contiguous < gapped)
        assertEquals(1, gapped.gaps)

        val prefix = NameSearchMatcher.score("screen", listOf("screen record"))!!
        val contains = NameSearchMatcher.score("screen", listOf("my screen"))!!
        assertTrue(prefix < contains)
    }

    @Test
    fun betterMatchKindBeatsEarlierField() {
        // 字段 1 的完整命中，应该排在字段 0 的连续包含前面。
        val exact = NameSearchMatcher.score("abc", listOf("xxabc", "abc"))!!
        assertEquals(NameMatchTier.EXACT, exact.tier)
        assertEquals(1, exact.field)

        // 对于「bd」，「百度地图」的首字母前缀应压过英文名里拆出来的跳字子序列。
        val initialsPrefix = NameSearchMatcher.score(
            "bd",
            NameSearchMatcher.targets(title = "百度地图", alias = null),
        )!!
        val nameSubsequence = NameSearchMatcher.score(
            "bd",
            NameSearchMatcher.targets(title = "WorkBuddy", alias = null),
        )!!
        assertTrue(initialsPrefix < nameSubsequence)
        assertEquals(NameMatchTier.PREFIX, initialsPrefix.tier)
        assertEquals(NameMatchTier.SUBSEQUENCE, nameSubsequence.tier)
    }

    @Test
    fun sameMatchKindStillUsesFieldPriority() {
        // 同一命中方式下仍按字段优先级排列。
        val firstField = NameSearchMatcher.score("abc", listOf("xabc", "yabc"))!!
        assertEquals(0, firstField.field)
    }

    @Test
    fun chineseTitlesMatchByCharacterInitialsNotFullPinyin() {
        // 床前明月光 → CQMYG：首字母串命中，全拼片段不再命中。
        assertNotNull(NameSearchMatcher.scoreTitle("cqmyg", "床前明月光"))
        assertNotNull(NameSearchMatcher.scoreTitle("cg", "床前明月光"))
        assertNull(NameSearchMatcher.scoreTitle("chuangqian", "床前明月光"))
        assertNull(NameSearchMatcher.scoreTitle("mingyue", "床前明月光"))

        // 截图里的这类误命中来自全拼子序列，改成首字母后不再出现。
        assertNull(NameSearchMatcher.scoreTitle("cg", "小窗化当前应用"))
        assertNull(NameSearchMatcher.scoreTitle("cg", "屏幕常亮"))
        assertNull(NameSearchMatcher.scoreTitle("cg", "向日葵远程控制"))
        assertNull(NameSearchMatcher.scoreTitle("cg", "小米迷你小窗"))

        // 多音字按词组正确读音：节=调节的 tiao，不是 diao。
        assertNotNull(NameSearchMatcher.scoreTitle("hdtj", "滑动调节亮度"))
        assertNull(NameSearchMatcher.scoreTitle("hddj", "滑动调节亮度"))

        // 截屏只按自身首字母 JP；同义词「截图」的 JT 不再参与首字母命中。
        assertNotNull(NameSearchMatcher.scoreTitle("jp", "截屏"))
        assertNull(NameSearchMatcher.scoreTitle("jt", "截屏", null, listOf("截图", "截屏", "屏幕截图")))
    }

    @Test
    fun aliasReplacesOriginalNameAndSupportsInitials() {
        val targets = NameSearchMatcher.targets(title = "微信", alias = "聊天")
        // 别名目标只有别名本身及其首字母，不包含原名/原首字母/全拼。
        assertTrue(targets.contains("聊天"))
        assertTrue(targets.contains("lt"))
        assertTrue(targets.none { it == "liaotian" })
        assertTrue(targets.none { it.contains("微") || it == "weixin" || it == "wx" })

        // 设了别名后原名首字母不再命中。
        assertNull(NameSearchMatcher.scoreTitle("wx", "微信", "聊天"))
        // 别名原字、首字母能命中；全拼不再命中。
        assertNotNull(NameSearchMatcher.scoreTitle("聊天", "微信", "聊天"))
        assertNotNull(NameSearchMatcher.scoreTitle("lt", "微信", "聊天"))
        assertNull(NameSearchMatcher.scoreTitle("liao", "微信", "聊天"))
    }

    @Test
    fun withoutAliasSynonymsAreOptionalFallbackFields() {
        val targets = NameSearchMatcher.targets(
            title = "屏幕录制",
            alias = null,
            synonyms = listOf("录屏"),
        )
        assertEquals("屏幕录制", targets.first())
        assertNotNull(NameSearchMatcher.scoreTitle("录屏", "屏幕录制", null, listOf("录屏")))
        // 同义词只参与同文本检索（中文），不生成首字母，避免「截屏」被 JT 搜出来。
        assertNull(NameSearchMatcher.scoreTitle("lp", "屏幕录制", null, listOf("录屏")))
        assertNull(NameSearchMatcher.scoreTitle("luping", "屏幕录制", null, listOf("录屏")))
    }

    @Test
    fun synonymInitialsDoNotMakeScreenshotMatchJt() {
        assertNull(NameSearchMatcher.scoreTitle("jt", "截屏", null, listOf("截图", "截屏", "屏幕截图")))
        assertNotNull(NameSearchMatcher.scoreTitle("截图", "截屏", null, listOf("截图")))
    }
}
