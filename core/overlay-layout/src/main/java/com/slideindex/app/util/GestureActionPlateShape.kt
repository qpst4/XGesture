package com.slideindex.app.util

/**
 * 面板动作图标的底板形状。
 *
 * 与 `:app` 侧 `GestureActionIconBitmap` 共用；下沉到 `:core:overlay-layout` 后，
 * 其它模块（快捷轮盘等）也能按同一条轮廓绘制底板。
 */
enum class GestureActionPlateShape(val cornerRadiusRatio: Float) {
    /** 经典圆角矩形（22% 圆角）。 */
    ROUNDED_RECT(0.22f),

    /** 圆形（底板直接画圆）。 */
    CIRCLE(0.50f),

    /** 平滑方圆（35% 圆角）。 */
    SQUIRCLE(0.35f),

    /** 微圆角方形（8% 圆角）。 */
    SQUARE(0.08f),
}
