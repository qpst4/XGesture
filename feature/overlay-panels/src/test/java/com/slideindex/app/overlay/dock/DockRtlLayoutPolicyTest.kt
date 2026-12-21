package com.slideindex.app.overlay.dock

import android.view.Gravity
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Dock 的窗口偏移全部是物理像素，不受系统语言布局方向影响。
 * 这里钉住窗口 gravity：在阿拉伯语等 RTL 环境下也必须按物理左边缘定位，
 * 不能再退回会随布局方向翻转的 Gravity.START。
 */
class DockRtlLayoutPolicyTest {

    @Test
    fun windowGravityUsesAbsoluteLeftInsteadOfStart() {
        listOf(DockWindowGravity.TOP_LEFT, DockWindowGravity.BOTTOM_LEFT).forEach { gravity ->
            assertEquals(0, gravity and Gravity.RELATIVE_LAYOUT_DIRECTION)
            assertEquals(Gravity.LEFT, gravity and Gravity.HORIZONTAL_GRAVITY_MASK)
        }
    }

    @Test
    fun windowGravityKeepsRequestedVerticalAnchor() {
        assertEquals(Gravity.TOP, DockWindowGravity.TOP_LEFT and Gravity.VERTICAL_GRAVITY_MASK)
        assertEquals(Gravity.BOTTOM, DockWindowGravity.BOTTOM_LEFT and Gravity.VERTICAL_GRAVITY_MASK)
    }
}
