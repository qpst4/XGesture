package com.slideindex.app.overlay

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FloatingPointerBounds] 的纯数学部分（不构造成 [com.slideindex.app.settings.AppSettings]，
 * 因此不需要 Robolectric）。
 *
 * 这些函数决定取词红十字的手感：起步加速、贴底过渡、边缘吸附。
 * 历史上每次调参（20dp→12dp 起点、0% 速度下限、贴底过渡带）都没有测试兜底，
 * 回归只能靠人肉对比手感 —— 这一组用例把"可断言的形状"钉住：
 * 单调性、交界连续、边界钳位、退化输入。
 */
class FloatingPointerBoundsMathTest {

    // ---------------------------------------------------------------- 贴底过渡

    @Test
    fun pickCursorFloorY_zeroHeightIsZero() {
        assertEquals(0f, FloatingPointerBounds.pickCursorFloorY(500f, 0f, 0.2f, 40f), 0.001f)
        assertEquals(0f, FloatingPointerBounds.pickCursorFloorY(500f, -10f, 0.2f, 40f), 0.001f)
    }

    @Test
    fun pickCursorFloorY_aboveBandKeepsCursorAboveFinger() {
        // 屏幕 2400，过渡带 20% = 480，带顶 1920；手指在 1000 处，远在带子上方。
        val floor = FloatingPointerBounds.pickCursorFloorY(
            fingerY = 1000f,
            screenHeight = 2400f,
            bandFraction = 0.2f,
            marginPx = 40f,
        )
        assertEquals(960f, floor, 0.001f)
    }

    @Test
    fun pickCursorFloorY_atScreenBottomReleasesFully() {
        val floor = FloatingPointerBounds.pickCursorFloorY(
            fingerY = 2400f,
            screenHeight = 2400f,
            bandFraction = 0.2f,
            marginPx = 40f,
        )
        assertEquals(2400f, floor, 0.001f)
    }

    @Test
    fun pickCursorFloorY_isMonotonicInFingerY() {
        var previous = Float.NEGATIVE_INFINITY
        var y = 0f
        while (y <= 2400f) {
            val floor = FloatingPointerBounds.pickCursorFloorY(y, 2400f, 0.3f, 40f)
            assertTrue("floor 必须随手指下移不减小：y=$y floor=$floor", floor >= previous - 0.001f)
            previous = floor
            y += 25f
        }
    }

    @Test
    fun pickCursorFloorY_zeroBandDegradesToFingerMinusMargin() {
        // bandFraction=0 时带子被钳到 1px，带顶=2399，中段手指仍在带外 → 纯 finger-margin。
        val floor = FloatingPointerBounds.pickCursorFloorY(1200f, 2400f, 0f, 40f)
        assertEquals(1160f, floor, 0.001f)
    }

    @Test
    fun pickCursorFloorY_bandFractionAboveMaxIsClamped() {
        // 上限 40%；传 1.0 与传 0.4 必须完全一致，否则设置越界会改变手感。
        val capped = FloatingPointerBounds.pickCursorFloorY(2300f, 2400f, 0.4f, 40f)
        val overflow = FloatingPointerBounds.pickCursorFloorY(2300f, 2400f, 1f, 40f)
        assertEquals(capped, overflow, 0.001f)
    }

    // ---------------------------------------------------------------- 起步加速区

    @Test
    fun pickCursorTravelPx_degenerateInputsAreZero() {
        assertEquals(0f, FloatingPointerBounds.pickCursorTravelPx(10f, 0f, 1000f, 100f), 0.001f)
        assertEquals(0f, FloatingPointerBounds.pickCursorTravelPx(10f, 100f, 0f, 100f), 0.001f)
        assertEquals(0f, FloatingPointerBounds.pickCursorTravelPx(0f, 100f, 1000f, 100f), 0.001f)
    }

    @Test
    fun pickCursorTravelPx_insideZoneUsesAtLeastDoubleGain() {
        // gain = 1000/900 ≈ 1.11 < 2，区内应走 2×。
        val moved = FloatingPointerBounds.pickCursorTravelPx(
            delta = 50f,
            travelPx = 900f,
            screenPx = 1000f,
            zonePx = 100f,
        )
        assertEquals(100f, moved, 0.001f)
    }

    @Test
    fun pickCursorTravelPx_continuousAtZoneBoundary() {
        val travel = 900f
        val screen = 1000f
        val zone = 100f
        val gain = screen / travel
        val atBoundary = FloatingPointerBounds.pickCursorTravelPx(zone, travel, screen, zone)
        val justOutside = FloatingPointerBounds.pickCursorTravelPx(zone + 10f, travel, screen, zone)
        assertEquals(2f * zone, atBoundary, 0.001f)
        assertEquals(2f * zone + gain * 10f, justOutside, 0.001f)
    }

    @Test
    fun pickCursorTravelPx_highGainIsNotReducedInsideZone() {
        // gain = 10 > 2：区内仍是自己的 10×，没有被"加速区"降速。
        val moved = FloatingPointerBounds.pickCursorTravelPx(
            delta = 5f,
            travelPx = 100f,
            screenPx = 1000f,
            zonePx = 20f,
        )
        assertEquals(50f, moved, 0.001f)
    }

    @Test
    fun pickCursorTravelPx_negativeDeltaMirrors() {
        val positive = FloatingPointerBounds.pickCursorTravelPx(37f, 900f, 1000f, 60f)
        val negative = FloatingPointerBounds.pickCursorTravelPx(-37f, 900f, 1000f, 60f)
        assertEquals(positive, -negative, 0.001f)
    }

    @Test
    fun pickCursorTravelPx_zeroZoneDegradesToLinear() {
        val moved = FloatingPointerBounds.pickCursorTravelPx(
            delta = 90f,
            travelPx = 900f,
            screenPx = 1000f,
            zonePx = 0f,
        )
        assertEquals(100f, moved, 0.001f)
    }

    @Test
    fun pickCursorTravelPx_zoneWiderThanScreenIsClampedToScreen() {
        // zone 超过屏幕（极端配置）时被钳到屏幕宽度：整段屏幕内都按快档走，
        // 超出的手指位移回到用户倍率（gain = 屏宽 / 行程），不会无限放大。
        val moved = FloatingPointerBounds.pickCursorTravelPx(
            delta = 2000f,
            travelPx = 900f,
            screenPx = 1000f,
            zonePx = 5000f,
        )
        val expected = 2f * 1000f + (1000f / 900f) * 1000f
        assertEquals(expected, moved, 0.01f)
    }

    @Test
    fun pickAccelZonePx_scalesWithFingerTravel() {
        assertEquals(0f, FloatingPointerBounds.pickAccelZonePx(0.5f, 0f), 0.001f)
        assertEquals(500f, FloatingPointerBounds.pickAccelZonePx(0.5f, 1000f), 0.001f)
        // 越界比例被钳到 0..1，不会产出负宽度或超行程宽度。
        assertEquals(0f, FloatingPointerBounds.pickAccelZonePx(-1f, 1000f), 0.001f)
        assertEquals(1000f, FloatingPointerBounds.pickAccelZonePx(3f, 1000f), 0.001f)
    }

    // ---------------------------------------------------------------- 边缘吸附

    @Test
    fun pointerStartForEdgeTrigger_degenerateScreenUsesCenter() {
        assertEquals(
            Offset(0f, 0f),
            FloatingPointerBounds.pointerStartForEdgeTrigger(10f, 10f, 0f, 0f, 48f),
        )
    }

    @Test
    fun pointerStartForEdgeTrigger_cornerWinsOverSingleEdge() {
        val topLeft = FloatingPointerBounds.pointerStartForEdgeTrigger(5f, 5f, 1080f, 2400f, 48f)
        assertEquals(Offset(0f, 0f), topLeft)
        val bottomRight = FloatingPointerBounds.pointerStartForEdgeTrigger(1075f, 2395f, 1080f, 2400f, 48f)
        assertEquals(Offset(1080f, 2400f), bottomRight)
    }

    @Test
    fun pointerStartForEdgeTrigger_singleEdgeSnapsOnlyThatAxis() {
        val left = FloatingPointerBounds.pointerStartForEdgeTrigger(10f, 1200f, 1080f, 2400f, 48f)
        assertEquals(Offset(0f, 1200f), left)
        val top = FloatingPointerBounds.pointerStartForEdgeTrigger(540f, 10f, 1080f, 2400f, 48f)
        assertEquals(Offset(540f, 0f), top)
    }

    @Test
    fun pointerStartForEdgeTrigger_centerIsUnchanged() {
        val center = FloatingPointerBounds.pointerStartForEdgeTrigger(540f, 1200f, 1080f, 2400f, 48f)
        assertEquals(Offset(540f, 1200f), center)
    }

    @Test
    fun pointerStartForEdgeTrigger_clampsRawOutsideScreen() {
        val out = FloatingPointerBounds.pointerStartForEdgeTrigger(2000f, -50f, 1080f, 2400f, 48f)
        assertEquals(Offset(1080f, 0f), out)
    }

    // ---------------------------------------------------------------- 摇杆钳位

    @Test
    fun clampJoystickCenter_pushesCenterInsideInsets() {
        val center = FloatingPointerBounds.clampJoystickCenter(
            rawX = 0f,
            rawY = 0f,
            joystickRadiusPx = 60f,
            travelWidth = 400f,
            travelHeight = 800f,
            screenWidth = 1080f,
            screenHeight = 2400f,
            density = 2f,
        )
        // insetX = max(60, 200) + 32 = 232；insetY = max(60, 400) + 32 = 432。
        assertEquals(232f, center.x, 0.001f)
        assertEquals(432f, center.y, 0.001f)
    }

    @Test
    fun clampJoystickCenter_tooSmallScreenCentersAxis() {
        val center = FloatingPointerBounds.clampJoystickCenter(
            rawX = 10f,
            rawY = 10f,
            joystickRadiusPx = 60f,
            travelWidth = 900f,
            travelHeight = 900f,
            screenWidth = 800f,
            screenHeight = 700f,
            density = 2f,
        )
        assertEquals(400f, center.x, 0.001f)
        assertEquals(350f, center.y, 0.001f)
    }

    // ---------------------------------------------------------------- 位移映射

    @Test
    fun pointerForFingerDeltaInArea_fullTravelMovesOneScreen() {
        val pointer = FloatingPointerBounds.pointerForFingerDeltaInArea(
            deltaX = 300f,
            deltaY = 600f,
            travelWidth = 300f,
            travelHeight = 600f,
            screenWidth = 1080f,
            screenHeight = 2400f,
            pointerAnchorX = 0f,
            pointerAnchorY = 0f,
        )
        assertEquals(Offset(1080f, 2400f), pointer)
    }

    @Test
    fun pointerForFingerDeltaInArea_zeroTravelKeepsAnchorAndClamps() {
        val pointer = FloatingPointerBounds.pointerForFingerDeltaInArea(
            deltaX = 500f,
            deltaY = 500f,
            travelWidth = 0f,
            travelHeight = 0f,
            screenWidth = 1080f,
            screenHeight = 2400f,
            pointerAnchorX = -40f,
            pointerAnchorY = 5000f,
        )
        assertEquals(Offset(0f, 2400f), pointer)
    }

    @Test
    fun mapTravel_appliesCurveAndClamps() {
        assertEquals(10f, FloatingPointerBounds.mapTravel(10f, 0f, 0f, 100f, 1f), 0.001f)
        assertEquals(100f, FloatingPointerBounds.mapTravel(10f, 1f, 0f, 100f, 1f), 0.001f)
        assertEquals(0f, FloatingPointerBounds.mapTravel(10f, -1f, 0f, 100f, 1f), 0.001f)
        // curvePower=2 时半程只走 1/4 行程。
        assertEquals(32.5f, FloatingPointerBounds.mapTravel(10f, 0.5f, 0f, 100f, 2f), 0.001f)
    }

    // ---------------------------------------------------------------- 速度映射

    @Test
    fun travelFractionFromSpeed_isContinuousAtSeventyFivePercent() {
        val atBoundary = FloatingPointerBounds.travelFractionFromSpeed(0.75f)
        val justAbove = FloatingPointerBounds.travelFractionFromSpeed(0.7501f)
        assertEquals(0.2f, atBoundary, 0.001f)
        assertEquals(0.2f, justAbove, 0.002f)
    }

    @Test
    fun travelFractionFromSpeed_clampsInputToValidRange() {
        assertEquals(0.95f, FloatingPointerBounds.travelFractionFromSpeed(-5f), 0.001f)
        assertEquals(0.1f, FloatingPointerBounds.travelFractionFromSpeed(5f), 0.001f)
    }

    @Test
    fun effectivePointerTravelForSpeed_scalesBothAxes() {
        val (width, height) = FloatingPointerBounds.effectivePointerTravelForSpeed(0.5f, 1000f, 2000f)
        assertEquals(450f, width, 0.001f)
        assertEquals(900f, height, 0.001f)
    }

    @Test
    fun clamp_keepsPositionInsideScreen() {
        assertEquals(
            Offset(0f, 0f),
            FloatingPointerBounds.clamp(Offset(-10f, -10f), 1080f, 2400f),
        )
        assertEquals(
            Offset(1080f, 2400f),
            FloatingPointerBounds.clamp(Offset(5000f, 5000f), 1080f, 2400f),
        )
        assertEquals(
            Offset(540f, 1200f),
            FloatingPointerBounds.clamp(Offset(540f, 1200f), 1080f, 2400f),
        )
    }
}
