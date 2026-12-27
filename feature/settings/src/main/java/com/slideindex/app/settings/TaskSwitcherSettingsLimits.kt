package com.slideindex.app.settings

import kotlin.math.roundToInt

/** 任务切换器「位置 / 触控光标」参数的取值范围与默认值（读盘与写入共用一把尺）。 */
object TaskSwitcherSettingsLimits {
    const val MIN_OFFSET_DP = -100
    const val MAX_OFFSET_DP = 100
    const val DEFAULT_OFFSET_DP = 0

    const val MIN_CURSOR_SCALE = 1f
    const val MAX_CURSOR_SCALE = 5f
    const val DEFAULT_CURSOR_SCALE = 2f

    const val MIN_CURSOR_TIMEOUT_SEC = 0f
    const val MAX_CURSOR_TIMEOUT_SEC = 1.5f
    const val DEFAULT_CURSOR_TIMEOUT_SEC = 0.5f

    /** 水平 / 垂直偏移（dp）：0 为默认位置，正数向右 / 向下。 */
    fun coerceOffsetDp(value: Int): Int = value.coerceIn(MIN_OFFSET_DP, MAX_OFFSET_DP)

    /** 光标放大比例：1.0–5.0，保留 1 位小数（步长 0.1）。 */
    fun coerceCursorScale(value: Float): Float {
        val clamped = value.coerceIn(MIN_CURSOR_SCALE, MAX_CURSOR_SCALE)
        return (clamped * 10f).roundToInt() / 10f
    }

    /** 光标超时时间：0–1.5 秒，保留 1 位小数（步长 0.1）。 */
    fun coerceCursorTimeoutSec(value: Float): Float {
        val clamped = value.coerceIn(MIN_CURSOR_TIMEOUT_SEC, MAX_CURSOR_TIMEOUT_SEC)
        return (clamped * 10f).roundToInt() / 10f
    }
}
