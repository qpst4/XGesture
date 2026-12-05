package com.slideindex.app.overlay

import androidx.compose.ui.unit.dp
import com.slideindex.app.settings.PickResultPanelPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 取词面板宽度上限。
 *
 * 目标：手机竖屏维持铺满；平板 / 折叠屏内屏（竖用，宽仍小于高）收窄到 480dp 后居中。
 * 横屏的双栏画布沿用旧规则，不受这次改动影响。
 */
class PickPanelWidthCapTest {

    private fun cap(
        widthDp: Float,
        placement: PickResultPanelPlacement,
        landscape: Boolean = false,
    ): Float = pickPanelMaxWidthCap(widthDp.dp, placement, landscape).value

    @Test
    fun phonePortraitKeepsFullWidth() {
        assertEquals(400f, cap(400f, PickResultPanelPlacement.BOTTOM_DOCKED), 0.01f)
        assertEquals(400f, cap(400f, PickResultPanelPlacement.CUSTOM), 0.01f)
        // 比 480dp 还窄的机型同样铺满，不会被上限反向撑宽。
        assertEquals(320f, cap(320f, PickResultPanelPlacement.BOTTOM_DOCKED), 0.01f)
    }

    @Test
    fun tabletPortraitIsCappedToPortraitMax() {
        assertEquals(480f, cap(800f, PickResultPanelPlacement.BOTTOM_DOCKED), 0.01f)
        // 折叠屏内屏展开后按竖屏使用：宽仍小于高，走同一条规则。
        assertEquals(480f, cap(890f, PickResultPanelPlacement.CUSTOM), 0.01f)
    }

    @Test
    fun portraitCenterKeepsSideMargin() {
        assertEquals(368f, cap(400f, PickResultPanelPlacement.CENTER), 0.01f)
        assertEquals(480f, cap(890f, PickResultPanelPlacement.CENTER), 0.01f)
    }

    @Test
    fun landscapeKeepsLegacyRules() {
        assertEquals(576f, cap(800f, PickResultPanelPlacement.BOTTOM_DOCKED, landscape = true), 0.01f)
        assertEquals(660f, cap(1280f, PickResultPanelPlacement.BOTTOM_DOCKED, landscape = true), 0.01f)
        assertEquals(660f, cap(800f, PickResultPanelPlacement.CENTER, landscape = true), 0.01f)
    }
}
