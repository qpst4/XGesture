package com.slideindex.app.util

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 系统亮度条的 gamma 空间换算（AOSP `BrightnessUtils` 的 HLG 曲线）。
 *
 * - UI 滑条/`BrightnessController` 用的是 **gamma 空间**；
 * - `Settings.System.SCREEN_BRIGHTNESS` 的 int 量程对应 **linear 空间**。
 *
 * 我们以前直接把 int 比例当滑条比例，结果「滑条 20% ≈ 系统条 50–60%」。
 * 读写都套同一条曲线后，两边百分比才对齐。
 */
object BrightnessGamma {

    // AOSP frameworks/base/services/core/java/com/android/server/display/BrightnessUtils.java
    private const val R = 0.5f
    private const val A = 0.17883277f
    private const val B = 0.28466892f
    private const val C = 0.55991073f

    /** gamma 空间 [0,1] → linear 空间 [0,1]。 */
    fun gammaToLinear(value: Float): Float {
        val gamma = value.coerceIn(0f, 1f)
        val raw = if (gamma <= R) {
            val normalized = gamma / R
            normalized * normalized
        } else {
            exp(((gamma - C) / A).toDouble()).toFloat() + B
        }
        // AOSP 把 HLG 归一化到 [0,12] 再 /12；这里直接按同一口径夹紧。
        return (raw.coerceIn(0f, 12f)) / 12f
    }

    /** linear 空间 [0,1] → gamma 空间 [0,1]。 */
    fun linearToGamma(value: Float): Float {
        val linear = value.coerceIn(0f, 1f)
        val normalized = linear * 12f
        val raw = if (normalized <= 1f) {
            sqrt(normalized.toDouble()).toFloat() * R
        } else {
            A * ln((normalized - B).coerceAtLeast(1e-6f)) + C
        }
        return raw.coerceIn(0f, 1f)
    }
}
