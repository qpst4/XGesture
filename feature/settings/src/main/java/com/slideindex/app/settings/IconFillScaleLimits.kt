package com.slideindex.app.settings

/**
 * 全局图标"放大量"的取值范围。
 *
 * 语义：图标可见内容相对遮罩的比例。1.0 = 正好铺满遮罩（方形底图的直边会与圆相切），
 * 大于 1 = 外扩（直边/四角退到遮罩外，屏幕上只剩掩膜轮廓），小于 1 = 缩小留白。
 */
object IconFillScaleLimits {
    const val MIN_SCALE = 0.75f
    const val MAX_SCALE = 1.25f

    /** 默认 1.10：外扩 10%，方形底图不再出现"四边被切平"。 */
    const val DEFAULT_SCALE = 1.10f

    /** 滑条步进（0.05 → 从 0.75 到 1.25 共 11 档）。 */
    const val STEP = 0.05f

    fun normalize(value: Float): Float =
        if (value.isNaN()) DEFAULT_SCALE else value.coerceIn(MIN_SCALE, MAX_SCALE)
}
