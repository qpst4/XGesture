package com.slideindex.app.overlay.searchpanel

import com.slideindex.app.data.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPanelPinnedAppsTest {

    private fun app(pkg: String, cloneUserId: Int = 0): AppInfo = AppInfo(
        packageName = pkg,
        label = pkg,
        letter = 'A',
        pinyinKey = pkg,
        cloneUserId = cloneUserId,
    )

    @Test
    fun resolveKeepsConfiguredOrderAndDropsMissingTargets() {
        val apps = listOf(app("a"), app("b"), app("c"))
        val resolved = resolvePinnedApps(apps, listOf("c", "gone", "a"))
        assertEquals(listOf("c", "a"), resolved.map { it.packageName })
    }

    @Test
    fun resolveDistinguishesCloneFromPrimary() {
        val apps = listOf(app("a"), app("a", cloneUserId = 10))
        val cloneOnly = resolvePinnedApps(apps, listOf("a\u000210"))
        assertEquals(1, cloneOnly.size)
        assertEquals(10, cloneOnly.single().cloneUserId)

        val primaryOnly = resolvePinnedApps(apps, listOf("a"))
        assertEquals(1, primaryOnly.size)
        assertEquals(0, primaryOnly.single().cloneUserId)
    }

    @Test
    fun resolveIsEmptyWhenNothingIsPinnedOrNoAppsLoaded() {
        assertTrue(resolvePinnedApps(listOf(app("a")), emptyList()).isEmpty())
        assertTrue(resolvePinnedApps(emptyList(), listOf("a")).isEmpty())
    }

    @Test
    fun dockOnlyShowsForBlankTextQueryWithPinnedApps() {
        val pinned = listOf(app("a"))
        assertTrue(shouldShowPinnedAppsDock(SearchMode.TEXT, "", enabled = true, pinnedApps = pinned))
        assertTrue(shouldShowPinnedAppsDock(SearchMode.TEXT, "  ", enabled = true, pinnedApps = pinned))
        // 有输入 → 回到引擎坞
        assertFalse(shouldShowPinnedAppsDock(SearchMode.TEXT, "x", enabled = true, pinnedApps = pinned))
        // 图片模式的引擎坞是搜图引擎，不能换
        assertFalse(shouldShowPinnedAppsDock(SearchMode.IMAGE, "", enabled = true, pinnedApps = pinned))
        // 开关关 / 没配应用 → 保持现状
        assertFalse(shouldShowPinnedAppsDock(SearchMode.TEXT, "", enabled = false, pinnedApps = pinned))
        assertFalse(shouldShowPinnedAppsDock(SearchMode.TEXT, "", enabled = true, pinnedApps = emptyList()))
    }
}
