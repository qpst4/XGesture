package com.slideindex.app.overlay.searchpanel

import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.SearchPanelPinnedAppsCodec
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

    @Test
    fun codecRoundTripsAppsActionsAndShortcuts() {
        val primaryApp = GestureAction.LaunchApp("com.example.primary")
        val cloneApp = GestureAction.LaunchApp("com.example.clone", cloneUserId = 10)
        val openLink = GestureAction.OpenLink("https://example.com?a=1&b=2", "Example")
        val shortcut = GestureAction.LaunchShortcut.component("com.example/.Main", "Main")
        val back = GestureAction.Back

        assertEquals("com.example.primary", SearchPanelPinnedAppsCodec.encodeAction(primaryApp))
        assertEquals("com.example.clone\u000210", SearchPanelPinnedAppsCodec.encodeAction(cloneApp))

        val encoded = listOf(primaryApp, cloneApp, openLink, shortcut, back)
            .map(SearchPanelPinnedAppsCodec::encodeAction)
        val stored = SearchPanelPinnedAppsCodec.encode(encoded)
        val decoded = SearchPanelPinnedAppsCodec.decode(stored)
        assertEquals(encoded, decoded)
        assertEquals(primaryApp, SearchPanelPinnedAppsCodec.decodeAction(decoded[0]))
        assertEquals(cloneApp, SearchPanelPinnedAppsCodec.decodeAction(decoded[1]))
        assertEquals(openLink, SearchPanelPinnedAppsCodec.decodeAction(decoded[2]))
        assertEquals(shortcut, SearchPanelPinnedAppsCodec.decodeAction(decoded[3]))
        assertEquals(back, SearchPanelPinnedAppsCodec.decodeAction(decoded[4]))
    }

    @Test
    fun resolvePinnedItemsPreservesMixedOrderAndDropsInvalidEntries() {
        val apps = listOf(app("a"), app("b"))
        val actionKey = SearchPanelPinnedAppsCodec.encodeAction(GestureAction.Back)
        val shortcutKey = SearchPanelPinnedAppsCodec.encodeAction(
            GestureAction.LaunchShortcut.component("com.example/.Main", "Main"),
        )
        val targets = listOf(actionKey, "missing", "b", "!act:bad", shortcutKey, "a")
        val resolved = resolvePinnedItems(apps, targets) { action ->
            when (action) {
                GestureAction.Back -> "返回"
                is GestureAction.LaunchShortcut -> action.label
                else -> action.type.name
            }
        }
        assertEquals(4, resolved.size)
        assertEquals(actionKey, resolved[0].key)
        assertEquals("返回", (resolved[0] as SearchPanelPinnedItem.Action).label)
        assertEquals("b", (resolved[1] as SearchPanelPinnedItem.App).app.packageName)
        assertEquals(shortcutKey, resolved[2].key)
        assertEquals("Main", (resolved[2] as SearchPanelPinnedItem.Action).label)
        assertEquals("a", (resolved[3] as SearchPanelPinnedItem.App).app.packageName)

        assertTrue(shouldShowPinnedItemsDock(SearchMode.TEXT, "", enabled = true, pinnedItems = resolved))
        assertFalse(shouldShowPinnedItemsDock(SearchMode.TEXT, "q", enabled = true, pinnedItems = resolved))
        assertFalse(shouldShowPinnedItemsDock(SearchMode.IMAGE, "", enabled = true, pinnedItems = resolved))
        assertFalse(shouldShowPinnedItemsDock(SearchMode.TEXT, "", enabled = false, pinnedItems = resolved))
        assertFalse(shouldShowPinnedItemsDock(SearchMode.TEXT, "", enabled = true, pinnedItems = emptyList()))
    }
}
