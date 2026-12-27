package com.slideindex.app.gesture

import android.graphics.Rect
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.settings.KeyboardTriggerBehavior
import kotlin.math.abs
import kotlin.math.roundToInt

object KeyboardTriggerBoundsAdjuster {
    const val DEFAULT_NARROW_SCALE = 0.5f
    private const val MOVE_UP_MARGIN_DP = 8f
    private const val MIN_NARROW_WIDTH_PX = 1
    private const val IME_TOP_DEBOUNCE_PX = 8

    fun shouldRelayout(previousTop: Int?, visible: Boolean, top: Int?): Boolean {
        if (previousTop == null && !visible) return false
        if (visible != (previousTop != null)) return true
        if (!visible || top == null) return false
        return previousTop == null || abs(top - previousTop) > IME_TOP_DEBOUNCE_PX
    }

    fun overlapsKeyboard(bottomPx: Int, imeTop: Int): Boolean = bottomPx > imeTop

    /**
     * 这一侧的触钮视觉是否应当因「禁止触发器」而隐藏。
     *
     * 左右触钮的「禁止」目前靠把捕获窗宽度算成 0；宽度为 0 的窗口在部分 ROM 上会残留上一帧，
     * 所以绘制侧还要按这个判据显式把视觉关掉。底部触钮会盖住键盘最下面一排，「禁止」对它同样生效；
     * 顶部触钮碰不到键盘，不参与。
     */
    fun isHiddenByKeyboard(
        side: PanelSide,
        behavior: KeyboardTriggerBehavior,
        imeTop: Int?,
    ): Boolean = imeTop != null && side != PanelSide.TOP && behavior == KeyboardTriggerBehavior.DISABLE

    fun adjustCollapsedBounds(
        bounds: List<CollapsedWindowBounds>,
        side: PanelSide,
        behavior: KeyboardTriggerBehavior,
        imeTop: Int?,
        density: Float,
        narrowScale: Float = DEFAULT_NARROW_SCALE,
    ): List<CollapsedWindowBounds> {
        if (isHiddenByKeyboard(side, behavior, imeTop)) {
            return bounds.map { bound -> bound.copy(widthPx = 0) }
        }
        if (imeTop == null || behavior == KeyboardTriggerBehavior.OVERLAY || side.isVerticalEdge) {
            return bounds
        }
        if (behavior == KeyboardTriggerBehavior.MOVE_UP) {
            val shiftUpPx = uniformMoveUpPx(bounds, imeTop, density)
            if (shiftUpPx <= 0) return bounds
            // 同一侧的所有触钮统一上移同一偏移量，保持相对位置；允许顶部超出屏幕（窗口带 FLAG_LAYOUT_NO_LIMITS）。
            return bounds.map { bound -> bound.copy(yPx = bound.yPx - shiftUpPx) }
        }
        return bounds.map { bound ->
            adjustCollapsedBound(bound, behavior, imeTop, density, narrowScale)
        }
    }

    /** 计算“整体上移”模式的统一上移像素量：取所有触钮底边超出键盘顶边的最大溢出 + 安全间距。 */
    fun uniformMoveUpPx(
        bounds: List<CollapsedWindowBounds>,
        imeTop: Int,
        density: Float,
    ): Int {
        val maxBottom = bounds.maxOfOrNull { it.yPx + it.heightPx } ?: return 0
        if (!overlapsKeyboard(maxBottom, imeTop)) return 0
        val marginPx = (MOVE_UP_MARGIN_DP * density).roundToInt()
        return (maxBottom - imeTop + marginPx).coerceAtLeast(0)
    }

    fun adjustRect(
        rect: Rect,
        behavior: KeyboardTriggerBehavior,
        imeTop: Int?,
        density: Float,
        narrowScale: Float = DEFAULT_NARROW_SCALE,
        narrowFromRightEdge: Boolean = false,
    ): Rect {
        if (imeTop == null || behavior == KeyboardTriggerBehavior.OVERLAY) {
            return rect.copyBounds()
        }
        val copy = rect.copyBounds()
        when (behavior) {
            KeyboardTriggerBehavior.DISABLE -> {
                copy.right = copy.left
            }
            KeyboardTriggerBehavior.MOVE_UP -> {
                if (!overlapsKeyboard(copy.bottom, imeTop)) {
                    return copy
                }
                val marginPx = (MOVE_UP_MARGIN_DP * density).roundToInt()
                val overflow = copy.bottom - imeTop + marginPx
                copy.top -= overflow
                copy.bottom -= overflow
                // 产品语义是「整体上移」：顶部允许超出屏幕，绝不能因为 top < 0
                // 又把它推回键盘上方。窗口带 FLAG_LAYOUT_NO_LIMITS，负 top 可直接交给系统裁。
            }
            KeyboardTriggerBehavior.NARROW -> {
                val currentWidth = copy.right - copy.left
                val newWidth = (currentWidth * narrowScale)
                    .roundToInt()
                    .coerceIn(MIN_NARROW_WIDTH_PX, currentWidth)
                if (narrowFromRightEdge) {
                    // 贴右边缘的触发条：收窄时保持贴右、向左收缩，避免整条被推离屏幕边缘。
                    copy.left = copy.right - newWidth
                } else {
                    copy.right = copy.left + newWidth
                }
            }
            KeyboardTriggerBehavior.OVERLAY -> Unit
        }
        return copy
    }

    private fun adjustCollapsedBound(
        bound: CollapsedWindowBounds,
        behavior: KeyboardTriggerBehavior,
        imeTop: Int,
        density: Float,
        narrowScale: Float,
    ): CollapsedWindowBounds {
        val rect = Rect(
            bound.xPx,
            bound.yPx,
            bound.xPx + bound.widthPx,
            bound.yPx + bound.heightPx,
        )
        val adjusted = adjustRect(
            rect = rect,
            behavior = behavior,
            imeTop = imeTop,
            density = density,
            narrowScale = narrowScale,
        )
        return CollapsedWindowBounds(
            widthPx = adjusted.width().coerceAtLeast(0),
            heightPx = adjusted.height().coerceAtLeast(0),
            yPx = adjusted.top,
            xPx = adjusted.left,
        )
    }

    private fun Rect.copyBounds(): Rect = Rect().also { copy ->
        copy.left = left
        copy.top = top
        copy.right = right
        copy.bottom = bottom
    }
}
