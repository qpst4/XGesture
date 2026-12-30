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
    fun highFrequencyOverlaySkipsSystemBlurDrawableOnAndroid16AndAbove() {
        // Android 16 (API 36) 的 BackgroundBlurDrawable$Aggregator 在窗口销毁时
        // 对 null BlurRegion[] 取长度抛 NPE → CheckJNI SIGABRT；高频浮层必须禁用系统模糊。
        assertTrue(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(35))
        assertFalse(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(36))
        assertFalse(OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe(37))
    }
}
