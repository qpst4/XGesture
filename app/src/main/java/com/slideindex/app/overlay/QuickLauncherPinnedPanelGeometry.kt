package com.slideindex.app.overlay

import com.slideindex.app.util.coerceSafe

/** 钉住态切换面板后，冻结矩形的纯几何结果（供 [QuickLauncherOverlayController] 与单测共用）。 */
internal data class PinnedPanelBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/**
 * 钉住空闲时切换面板：沿用冻结位置，只替换成新面板的宽高。
 *
 * - 横向保留当前所贴的边：右侧面板保留右边界，其余保留左边界；
 * - 高度没变时保持 top 不动；高度变化时围绕旧矩形中心重算并夹进屏幕边距。
 */
internal fun resizePinnedPanelBounds(
    frozenLeft: Float,
    frozenTop: Float,
    frozenRight: Float,
    frozenBottom: Float,
    targetWidth: Float,
    targetHeight: Float,
    keepRightEdge: Boolean,
    viewWidth: Float,
    viewHeight: Float,
    horizontalMargin: Float,
    verticalMargin: Float,
): PinnedPanelBounds {
    val left = (if (keepRightEdge) frozenRight - targetWidth else frozenLeft)
        .coerceSafe(horizontalMargin, viewWidth - targetWidth - horizontalMargin)
    val top = if (targetHeight == frozenBottom - frozenTop) {
        frozenTop
    } else {
        ((frozenTop + frozenBottom) / 2f - targetHeight / 2f)
            .coerceSafe(verticalMargin, viewHeight - targetHeight - verticalMargin)
    }
    return PinnedPanelBounds(left, top, targetWidth, targetHeight)
}
