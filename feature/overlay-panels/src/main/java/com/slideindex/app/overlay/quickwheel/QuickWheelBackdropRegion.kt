package com.slideindex.app.overlay.quickwheel

import com.slideindex.app.overlay.layout.QuickWheelLayout
import com.slideindex.app.overlay.layout.QuickWheelPlacedSlot
import com.slideindex.app.overlay.layout.QuickWheelShape
import kotlin.math.hypot

/**
 * 背景（模糊 / 色调）作用区域的几何描述。
 *
 * 与具体绘制 API 解耦，所以真机浮层、配置页预览可以共用同一份计算 —— 两边不会
 * 出现"预览是一大块、真机是另一块"的偏差。单位一律是 px。
 */
sealed interface QuickWheelBackdropRegion {
    /** 圆形形态：以该层圆心为中心的一个圆（已含外扩）。 */
    data class Circle(
        val centerX: Float,
        val centerY: Float,
        val radiusPx: Float,
    ) : QuickWheelBackdropRegion

    /** 矩形形态：覆盖全部容器的包围盒（圆角取容器圆角）。 */
    data class RoundedBox(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val cornerPx: Float,
    ) : QuickWheelBackdropRegion

    /** 没有任何容器：不画。 */
    data object None : QuickWheelBackdropRegion
}

/**
 * 「仅轮盘区域」时区域向外扩的距离（dp）。
 *
 * 外扩一点，色调不会紧贴容器边缘，收边更自然；也避免圆角容器在圆里露出一圈直角。
 */
const val QUICK_WHEEL_BACKDROP_PADDING_DP = 12f

/**
 * 按布局算出背景该覆盖的区域：**一级与二级分开各算一个**。
 *
 * 展开二级时不再把两级槽位并成一个大圆（那样一级区域会被二级撑大），
 * 而是一级圆保持原样、二级圆以被展开的一级容器（二级锚点）为圆心单独计算。
 *
 * 每层的区域形态由**该层自己的轮盘形态**决定（一级 / 二级可不同）：
 * - 圆形：取该层容器到其圆心距离的最大值 + 容器半宽，再外扩 [paddingPx]；
 * - 矩形：取该层容器的包围盒再外扩。
 *
 * 返回顺序固定为 [一级, 二级]，二级未展开时不包含第二项。
 */
fun QuickWheelLayout.backdropRegion(
    primaryShape: QuickWheelShape,
    secondaryShape: QuickWheelShape,
    paddingPx: Float,
): List<QuickWheelBackdropRegion> {
    val pad = paddingPx.coerceAtLeast(0f)
    val primary = regionOf(
        shape = primaryShape,
        paddingPx = pad,
        slots = primarySlots,
        centerX = centerX,
        centerY = centerY,
        includeCenter = true,
    )
    if (secondarySlots.isEmpty()) return listOfNotNull(primary)
    // 二级锚点 = 被展开的一级容器中心（与 buildLayout 里 layoutRing 的 anchor 一致）。
    val anchor = primarySlots.getOrNull(expandedPrimaryIndex)
    val secondary = regionOf(
        shape = secondaryShape,
        paddingPx = pad,
        slots = secondarySlots,
        centerX = anchor?.centerX ?: centerX,
        centerY = anchor?.centerY ?: centerY,
        includeCenter = false,
    )
    return listOfNotNull(primary, secondary)
}

private fun QuickWheelLayout.regionOf(
    shape: QuickWheelShape,
    paddingPx: Float,
    slots: List<QuickWheelPlacedSlot>,
    centerX: Float,
    centerY: Float,
    includeCenter: Boolean,
): QuickWheelBackdropRegion? {
    if (slots.isEmpty() && (!includeCenter || centerSizePx <= 0f)) return null
    val pad = paddingPx.coerceAtLeast(0f)
    return if (shape == QuickWheelShape.RECT) {
        val left = slots.minOfOrNull { it.centerX - it.sizePx / 2f }
        val top = slots.minOfOrNull { it.centerY - it.sizePx / 2f }
        val right = slots.maxOfOrNull { it.centerX + it.sizePx / 2f }
        val bottom = slots.maxOfOrNull { it.centerY + it.sizePx / 2f }
        if (left == null || top == null || right == null || bottom == null) {
            null
        } else {
            QuickWheelBackdropRegion.RoundedBox(
                left = left - pad,
                top = top - pad,
                right = right + pad,
                bottom = bottom + pad,
                cornerPx = (slots.firstOrNull()?.cornerPx ?: 0f) + pad / 2f,
            )
        }
    } else {
        val farEdge = slots.maxOfOrNull {
            hypot(it.centerX - centerX, it.centerY - centerY) + it.sizePx / 2f
        } ?: 0f
        val radius = farEdge.coerceAtLeast(if (includeCenter) centerSizePx / 2f else 0f) + pad
        if (radius <= 0f) return null
        QuickWheelBackdropRegion.Circle(centerX = centerX, centerY = centerY, radiusPx = radius)
    }
}
