package com.slideindex.app.overlay.searchpanel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPanelSelectionToolbarTest {

    @Test
    fun autoSelectedAllOnOpenIsHiddenOnlyWhenSwitchIsOff() {
        assertFalse(
            shouldShowSearchSelectionToolbar(
                selectionCollapsed = false,
                autoSelectedAllOnOpen = true,
                keepAutoSelectAllToolbar = false,
            ),
        )
        assertTrue(
            shouldShowSearchSelectionToolbar(
                selectionCollapsed = false,
                autoSelectedAllOnOpen = true,
                keepAutoSelectAllToolbar = true,
            ),
        )
    }

    @Test
    fun manualFullSelectionStillShowsToolbarWhenSwitchIsOff() {
        assertTrue(
            shouldShowSearchSelectionToolbar(
                selectionCollapsed = false,
                autoSelectedAllOnOpen = false,
                keepAutoSelectAllToolbar = false,
            ),
        )
    }

    @Test
    fun collapsedSelectionNeverShowsToolbar() {
        assertFalse(
            shouldShowSearchSelectionToolbar(
                selectionCollapsed = true,
                autoSelectedAllOnOpen = false,
                keepAutoSelectAllToolbar = false,
            ),
        )
        assertFalse(
            shouldShowSearchSelectionToolbar(
                selectionCollapsed = true,
                autoSelectedAllOnOpen = true,
                keepAutoSelectAllToolbar = true,
            ),
        )
    }
}
