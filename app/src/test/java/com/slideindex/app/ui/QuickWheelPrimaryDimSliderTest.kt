package com.slideindex.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

/** 「一级压暗」滑条 k=2 行程映射：端点不变、高段行程被拉伸、位置与百分比可往返。 */
class QuickWheelPrimaryDimSliderTest {

    @Test
    fun endpointsAreFixed() {
        assertEquals(0f, primaryDimPercentFromPos(0f), 0.001f)
        assertEquals(100f, primaryDimPercentFromPos(1000f), 0.001f)
        assertEquals(0f, primaryDimPosFromPercent(0f), 0.001f)
        assertEquals(1000f, primaryDimPosFromPercent(100f), 0.001f)
    }

    @Test
    fun stretchesHighPercentRange() {
        // 80% 从「占 20% 行程」拉到约 55.3% 位置：80–100 占约 44.7% 行程。
        assertEquals(75f, primaryDimPercentFromPos(500f), 0.001f)
        assertEquals(552.79f, primaryDimPosFromPercent(80f), 0.02f)
        assertEquals(96f, primaryDimPercentFromPos(800f), 0.001f)
        // 默认值 45 的滑块位置（前半段被压缩，不会拖半天没反应）。
        assertEquals(258.38f, primaryDimPosFromPercent(45f), 0.02f)
    }

    @Test
    fun posAndPercentRoundTrip() {
        for (percent in listOf(0f, 10f, 45f, 79f, 80f, 95f, 100f)) {
            val pos = primaryDimPosFromPercent(percent)
            assertEquals(percent, primaryDimPercentFromPos(pos), 0.001f)
        }
        // 越界输入夹紧，不产生 NaN / 负百分比。
        assertEquals(0f, primaryDimPercentFromPos(-10f), 0.001f)
        assertEquals(1000f, primaryDimPosFromPercent(2000f), 0.001f)
    }

    @Test
    fun everyIntegerPercentIsReachableAtIntegerSliderPositions() {
        // MiuixSliderRow 会把连续滑条的位置取整后回调；0..1000 的轴必须覆盖 0..100 每个整数百分比，
        // 否则会出现某些值永远拖不到、松手后拇指跳位。
        val reachable = (0..1000)
            .map { primaryDimPercentFromPos(it.toFloat()).roundToInt() }
            .toSet()
        assertEquals((0..100).toList(), reachable.sorted())
        for (percent in 0..100) {
            val sliderPosition = primaryDimPosFromPercent(percent.toFloat()).roundToInt()
            assertEquals(
                "percent=$percent",
                percent,
                primaryDimPercentFromPos(sliderPosition.toFloat()).roundToInt(),
            )
        }
    }
}
