package com.slideindex.app.service

import com.slideindex.app.overlay.StashPanelInitialTab
import com.slideindex.app.overlay.history.HistoryPanelTab
import com.slideindex.app.overlay.history.StashPanelTabMemory
import com.slideindex.app.settings.StashPanelHandleOpenTab
import org.junit.Assert.assertEquals
import org.junit.Test

class StashPanelOpenTabResolverTest {

    @Test
    fun resolverFollowsHandleSetting() {
        assertEquals(
            StashPanelInitialTab.Stash,
            resolveStashPanelInitialTab(StashPanelHandleOpenTab.STASH),
        )
        assertEquals(
            StashPanelInitialTab.Clipboard,
            resolveStashPanelInitialTab(StashPanelHandleOpenTab.CLIPBOARD),
        )
    }

    @Test
    fun rememberLastUsesPanelMemory() {
        try {
            StashPanelTabMemory.remember(HistoryPanelTab.Clipboard)
            assertEquals(
                StashPanelInitialTab.Clipboard,
                resolveStashPanelInitialTab(StashPanelHandleOpenTab.REMEMBER_LAST),
            )
            StashPanelTabMemory.remember(HistoryPanelTab.Stash)
            assertEquals(
                StashPanelInitialTab.Stash,
                resolveStashPanelInitialTab(StashPanelHandleOpenTab.REMEMBER_LAST),
            )
        } finally {
            StashPanelTabMemory.remember(HistoryPanelTab.Stash)
        }
    }
}
