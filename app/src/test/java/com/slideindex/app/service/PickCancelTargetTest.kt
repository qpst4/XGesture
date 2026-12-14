package com.slideindex.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 多指取消取词的决策表。
 *
 * 回归目标（2026-12 真机复现）：豁免最初只覆盖"区域取词"，悬浮球黄框与悬浮指针根本不在
 * 判定里 → 多指被当成"结束会话" → 指针侧 active 卡住、全屏挡层常驻、整屏点不动。
 * 这里把三条通道的存在性、优先级与"都没有就放行结束"钉住。
 */
class PickCancelTargetTest {

    @Test
    fun noPickSelection_returnsNone_soSessionEndsNormally() {
        assertEquals(
            PickCancelTarget.NONE,
            resolvePickCancelTarget(
                regionalPickConsuming = false,
                ballPickCancelable = false,
                pointerPickCancelable = false,
            ),
        )
    }

    @Test
    fun regionalPick_winsWhenMultipleChannelsLookActive() {
        assertEquals(
            PickCancelTarget.REGIONAL,
            resolvePickCancelTarget(
                regionalPickConsuming = true,
                ballPickCancelable = true,
                pointerPickCancelable = true,
            ),
        )
    }

    @Test
    fun floatingBallYellowBox_isCovered() {
        assertEquals(
            PickCancelTarget.FLOAT_BALL,
            resolvePickCancelTarget(
                regionalPickConsuming = false,
                ballPickCancelable = true,
                pointerPickCancelable = false,
            ),
        )
    }

    @Test
    fun floatingPointerPause_isCovered() {
        assertEquals(
            PickCancelTarget.POINTER,
            resolvePickCancelTarget(
                regionalPickConsuming = false,
                ballPickCancelable = false,
                pointerPickCancelable = true,
            ),
        )
    }

    @Test
    fun ballBeforePointer_whenBothReportActive() {
        assertEquals(
            PickCancelTarget.FLOAT_BALL,
            resolvePickCancelTarget(
                regionalPickConsuming = false,
                ballPickCancelable = true,
                pointerPickCancelable = true,
            ),
        )
    }
}
