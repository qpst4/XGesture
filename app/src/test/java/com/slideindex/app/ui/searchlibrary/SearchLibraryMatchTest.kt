package com.slideindex.app.ui.searchlibrary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLibraryMatchTest {

    @Test
    fun emptyQueryNeverMatches() {
        assertNull(SearchLibraryMatch.score("", listOf("截屏")))
    }

    @Test
    fun singleCharacterOnlyMatchesPrefix() {
        assertNotNull(SearchLibraryMatch.score("截", listOf("截屏")))
        assertNull(SearchLibraryMatch.score("屏", listOf("截屏")))
        assertNull(SearchLibraryMatch.score("x", listOf("wx")))
    }

    @Test
    fun prefixBeatsContainsAtLaterPosition() {
        val prefix = SearchLibraryMatch.score("screen", listOf("screen record"))
        val contains = SearchLibraryMatch.score("screen", listOf("my screen"))
        assertNotNull(prefix)
        assertNotNull(contains)
        assertTrue(prefix!! < contains!!)
    }

    @Test
    fun sameStartFewerGapsWins() {
        val contiguous = SearchLibraryMatch.score("abc", listOf("abcxx"))
        val gapped = SearchLibraryMatch.score("abc", listOf("axbc"))
        assertNotNull(contiguous)
        assertNotNull(gapped)
        assertTrue(contiguous!! < gapped!!)
        assertEquals(1, gapped.gaps)
    }

    @Test
    fun betterMatchKindWinsBeforeFieldPriority() {
        // 全拼/首字母完整命中优先于原名里的连续包含；同一种命中方式下才看字段与起点。
        val exact = SearchLibraryMatch.score("abc", listOf("xxabc", "abc"))
        assertNotNull(exact)
        assertEquals(1, exact!!.field)
        assertEquals(0, exact.start)
    }
}
