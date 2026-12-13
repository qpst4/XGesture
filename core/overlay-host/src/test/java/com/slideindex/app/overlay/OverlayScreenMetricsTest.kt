package com.slideindex.app.overlay

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏判定的两个入口（`:core:overlay-host` 与 `:app` 共用）。
 *
 * 判定只看旋转角，不看宽高比；`ScreenMetricsSnapshot.isLandscape` 额外补了宽高比兜底
 * （折叠屏 / 分屏下 currentWindowMetrics 可能已经换了方向但 rotation 还没刷新）。
 * 两处写反会让整套浮层按错误方向布局——编译期看不出来。
 */
class OverlayScreenMetricsTest {

    @Test
    fun landscapeRotationsAre90And270() {
        assertFalse(isDisplayLandscapeRotation(Surface.ROTATION_0))
        assertTrue(isDisplayLandscapeRotation(Surface.ROTATION_90))
        assertFalse(isDisplayLandscapeRotation(Surface.ROTATION_180))
        assertTrue(isDisplayLandscapeRotation(Surface.ROTATION_270))
    }

    @Test
    fun snapshotUsesRotationFirst() {
        assertTrue(ScreenMetricsSnapshot(1080, 2400, Surface.ROTATION_90).isLandscape)
        assertTrue(ScreenMetricsSnapshot(1080, 2400, Surface.ROTATION_270).isLandscape)
        assertFalse(ScreenMetricsSnapshot(1080, 2400, Surface.ROTATION_0).isLandscape)
    }

    @Test
    fun snapshotFallsBackToTheAspectRatio() {
        // 旋转角还没刷新，但窗口尺寸已经横过来了：仍按横屏布局。
        assertTrue(ScreenMetricsSnapshot(2400, 1080, Surface.ROTATION_0).isLandscape)
        // 反过来：尺寸是竖的但旋转角已是 90，也按横屏布局（只看旋转角优先）。
        assertTrue(ScreenMetricsSnapshot(1080, 2400, Surface.ROTATION_90).isLandscape)
    }

    @Test
    fun defaultRotationIsPortrait() {
        val snapshot = ScreenMetricsSnapshot(1080, 2400)
        assertEquals(Surface.ROTATION_0, snapshot.rotation)
        assertFalse(snapshot.isLandscape)
    }
}
