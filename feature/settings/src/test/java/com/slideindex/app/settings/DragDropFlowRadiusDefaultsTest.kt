package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** 环形罗盘半径的默认值不能因为「圈距」改名而跟着漂。 */
class DragDropFlowRadiusDefaultsTest {

    @Test
    fun radiusDefaultKeepsLegacy132Dp() {
        assertEquals(132f, DragDropFlowRingLimits.DEFAULT_RADIUS_DP, 0f)
        assertEquals(
            DragDropFlowRingLimits.DEFAULT_RADIUS_DP,
            DragDropFlowSettings().dragDropFlowRingRadiusDp,
            0f,
        )
    }

    @Test
    fun radiusUsesItsOwnStorageKey() {
        // 旧键存的是「圈距」，两者不是同一种量；复用旧键会让老用户的圈距被当成半径读。
        assertEquals(
            "drag_drop_flow_ring_radius_dp",
            SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_RADIUS_DP.name,
        )
    }
}
