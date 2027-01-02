package com.slideindex.app.util

import kotlin.math.roundToInt

/**
 * 屏幕亮度 SDR / HBM 分界点（`TransitionPoint`）解析与有效上限换算（#163）。
 *
 * 现代带 HBM（阳光高亮 / HDR 峰值）的 OLED 设备上，`config_screenBrightnessSettingMaximum`
 * 覆盖的是含 HBM 峰值的硬件全量程（1.0），而系统常规手动亮度条的 100% 只走到 `TransitionPoint`
 * （如 OnePlus 15 实测 `TransitionPoint=0.858262`，`1..255` 中手动满格为 `219`）。
 * 抽成纯函数便于 JVM 单测直接覆盖解析与边界换算。
 */
internal object BrightnessScaleResolver {

    const val MIN_VALID_TRANSITION_POINT = 0.10f
    const val MAX_VALID_TRANSITION_POINT = 0.995f

    private val TRANSITION_POINT_REGEX = Regex(
        pattern = """\btransitionPoint\s*[:=]\s*([0-9]+(?:\.[0-9]+)?)""",
        option = RegexOption.IGNORE_CASE,
    )

    /**
     * 从 `dumpsys display` 输出里提取有效的 SDR→HBM 切换点。
     * 仅采信 `(0.10, 0.995)` 开区间内的值；`1.0`（无 HBM 预留）或异常值返回 `null`。
     */
    fun parseTransitionPoint(dumpsysOutput: String): Float? {
        if (dumpsysOutput.isBlank()) return null
        for (match in TRANSITION_POINT_REGEX.findAll(dumpsysOutput)) {
            val value = match.groupValues[1].toFloatOrNull() ?: continue
            if (!value.isFinite()) continue
            if (value > MIN_VALID_TRANSITION_POINT && value < MAX_VALID_TRANSITION_POINT) {
                return value
            }
        }
        return null
    }

    /**
     * 计算手动亮度条 100% 对应的有效 int 上限。
     * 无合法切换点时原样返回 [rawMax]。
     */
    fun effectiveMax(min: Int, rawMax: Int, transitionPoint: Float?): Int {
        if (rawMax <= min) return rawMax
        if (transitionPoint == null || !transitionPoint.isFinite()) return rawMax
        if (transitionPoint <= MIN_VALID_TRANSITION_POINT || transitionPoint >= MAX_VALID_TRANSITION_POINT) {
            return rawMax
        }
        return (min + (rawMax - min) * transitionPoint)
            .roundToInt()
            .coerceIn(min + 1, rawMax)
    }
}
