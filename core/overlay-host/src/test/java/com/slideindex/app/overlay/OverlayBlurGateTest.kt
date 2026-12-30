package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模糊闸门的纯决策：用户总开关 × 系统能力。
 *
 * 覆盖范围是「面板内 backdrop」与「窗口级跨窗模糊」两条路；关掉或系统不支持时各入口
 * 必须降级成实色底，不允许塌成半透明 tint。决策本身是纯函数，单独钉住。
 */
class OverlayBlurGateTest {

    @Test
    fun blurRequiresBothTheUserSwitchAndTheSystemCapability() {
        assertTrue(OverlayBlurGate.isBlurAllowed(userEnabled = true, systemBlurEnabled = true))
        assertFalse(OverlayBlurGate.isBlurAllowed(userEnabled = false, systemBlurEnabled = true))
        assertFalse(OverlayBlurGate.isBlurAllowed(userEnabled = true, systemBlurEnabled = false))
        assertFalse(OverlayBlurGate.isBlurAllowed(userEnabled = false, systemBlurEnabled = false))
    }

    @Test
    fun radiusCollapsesToZeroWhenTheUserSwitchIsOff() {
        assertEquals(28, OverlayBlurGate.effectiveBlurRadiusDp(userEnabled = true, radiusDp = 28))
        assertEquals(0, OverlayBlurGate.effectiveBlurRadiusDp(userEnabled = false, radiusDp = 28))
        assertEquals(0, OverlayBlurGate.effectiveBlurRadiusDp(userEnabled = false, radiusDp = 0))
    }

    @Test
    fun noWindowManagerMeansNoSystemBlur() {
        // 宿主还没挂上、或取不到 WindowManager：按不支持处理（降级实色）。
        assertFalse(OverlayBlurGate.isSystemBlurEnabled(null))
    }

    @Test
    fun highFrequencyOverlayAllowsSystemBlurDrawableNowThatSigabrtIsFixed() {
        // SIGABRT 已由窗口层「延迟退休」根治，不再按 SDK 禁用系统模糊。
        assertTrue(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(35))
        assertTrue(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(36))
        assertTrue(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(37))
        assertTrue(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(38))
    }

    @Test
    fun deferredBlurRetireOnlyNeededWhenBlurEnabledOnAndroid16AndAbove() {
        // API 36+ 且启用了系统模糊的窗口必须活过首帧 RT 回调再 detach，
        // 否则 positionLost(0) 会命中 Aggregator.mLastFrameBlurRegions == null。
        assertFalse(OverlayBlurGate.needsDeferredBlurRetire(blurEnabled = false, sdkInt = 36))
        assertFalse(OverlayBlurGate.needsDeferredBlurRetire(blurEnabled = true, sdkInt = 35))
        assertTrue(OverlayBlurGate.needsDeferredBlurRetire(blurEnabled = true, sdkInt = 36))
        assertTrue(OverlayBlurGate.needsDeferredBlurRetire(blurEnabled = true, sdkInt = 37))
        assertTrue(OverlayBlurGate.needsDeferredBlurRetire(blurEnabled = true, sdkInt = 38))
    }
}
