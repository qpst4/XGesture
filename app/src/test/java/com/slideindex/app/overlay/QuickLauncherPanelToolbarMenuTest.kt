package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLauncherPanelToolbarMenuTest {

    private val density = 3.5f
    private val dp: (Float) -> Float = { it * density }

    @Test
    fun panelMenu_narrowPanel_staysInsidePanel() {
        // 2 列面板（#216 崩溃日志里的尺寸）
        val panelLeft = 727.493f
        val panelRight = 1165f
        val width = QuickLauncherPanelToolbar.panelMenuWidth(dp(9f), panelRight - panelLeft, dp)
        val left = QuickLauncherPanelToolbar.panelMenuLeft(
            anchorCenterX = (panelLeft + panelRight) / 2f,
            menuWidth = width,
            panelLeft = panelLeft,
            panelRight = panelRight,
            dp = dp,
        )
        assertEquals(panelLeft + dp(10f), left, 0.01f)
        assertEquals(panelRight - dp(10f), left + width, 0.01f)
    }

    @Test
    fun panelMenu_longName_threeColumns_staysInsidePanel() {
        val panelWidth = dp(184f)
        val width = QuickLauncherPanelToolbar.panelMenuWidth(dp(400f), panelWidth, dp)
        val left = QuickLauncherPanelToolbar.panelMenuLeft(panelWidth / 2f, width, 0f, panelWidth, dp)
        assertTrue(left >= dp(10f) - 0.01f)
        assertTrue(left + width <= panelWidth - dp(10f) + 0.01f)
    }

    @Test
    fun panelMenu_widePanel_keepsSizeAndCentersOnCapsule() {
        val panelWidth = dp(240f)
        assertEquals(dp(120f), QuickLauncherPanelToolbar.panelMenuWidth(dp(9f), panelWidth, dp), 0.01f)
        assertEquals(dp(200f), QuickLauncherPanelToolbar.panelMenuWidth(dp(400f), panelWidth, dp), 0.01f)
        assertEquals(
            dp(60f),
            QuickLauncherPanelToolbar.panelMenuLeft(panelWidth / 2f, dp(120f), 0f, panelWidth, dp),
            0.01f,
        )
    }
}
