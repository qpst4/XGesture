package com.slideindex.app.ui.searchlibrary

import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.navigation.AppNavKey
import com.slideindex.app.ui.search.SettingsSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLibraryActionConfigTest {

    @Test
    fun onlyActionsWithRealConfigSurfacesOfferOpenConfig() {
        assertEquals(
            SearchLibraryActionConfigTarget.None,
            searchLibraryActionConfigTarget(GestureActionType.MOVE_CURSOR),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.None,
            searchLibraryActionConfigTarget(GestureActionType.XIAOMI_MINI_WINDOW),
        )
    }

    @Test
    fun actionsRouteToTheirRealConfigurationPages() {
        assertEquals(
            SearchLibraryActionConfigTarget.SettingsPage(AppNavKey.ExtensionFreezer),
            searchLibraryActionConfigTarget(GestureActionType.FREEZER_PANEL),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.SettingsPage(AppNavKey.StashPanelSettings),
            searchLibraryActionConfigTarget(GestureActionType.OPEN_STASH_PANEL),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.SettingsPage(AppNavKey.HoneycombLauncher),
            searchLibraryActionConfigTarget(GestureActionType.HONEYCOMB_LAUNCHER),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.ActionDetail,
            searchLibraryActionConfigTarget(GestureActionType.MAGNIFIER),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.ActionDetail,
            searchLibraryActionConfigTarget(GestureActionType.FLOAT_NAV),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.Params,
            searchLibraryActionConfigTarget(GestureActionType.QUICK_WHEEL),
        )
        assertEquals(
            SearchLibraryActionConfigTarget.Params,
            searchLibraryActionConfigTarget(GestureActionType.QUICK_LAUNCHER),
        )
    }

    @Test
    fun everySettingsPageTargetIsIndexedForDeepLinkNavigation() {
        GestureActionType.entries.forEach { type ->
            val target = searchLibraryActionConfigTarget(type)
            if (target is SearchLibraryActionConfigTarget.SettingsPage) {
                assertTrue(
                    "动作 $type 的配置页 ${target.route} 不在设置搜索索引中，深链无法落地",
                    target.route in SettingsSearchIndex.byKey,
                )
            }
        }
    }
}
