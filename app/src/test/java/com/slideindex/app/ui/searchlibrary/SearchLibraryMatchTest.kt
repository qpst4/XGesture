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
    fun earlierTargetFieldWinsEvenWithLaterStart() {
        // 字段优先级（原名 > 全拼 > 首字母）先于起点：数组前面的是原名字段。
        val title = SearchLibraryMatch.score("abc", listOf("xxabc", "abc"))
        assertNotNull(title)
        assertEquals(0, title!!.field)
        assertEquals(2, title.start)
    }
}
