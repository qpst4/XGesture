package com.slideindex.app.overlay

import kotlin.math.roundToInt

/**
 * 钉图的边缘停靠几何：贴边判定、吸附目标、解除吸附后的夹取。
 *
 * 这套算术的坑都在整数边界上，且不会让编译失败：
 * - 阈值是面板尺寸的 **三分之一**，Int 除法向零截断（`-100 / 3 == -33`），换成浮点就会差一像素；
 * - 「基本在屏内」用**严格大于**半个出屏量判定，贴边恢复的边界正好在一半上；
 * - 吸附方向按 左 → 右 → 上 → 下 的固定优先级，一次只吸一条边。
 *
 * 抽成纯函数后可以直接单测；[ScreenPinManager] 只负责把结果写回 `PinInstance` 的状态与动画。
 */

/** 吸附方向：水平/竖直 + 吸到起始边还是结束边。 */
internal data class EdgeSnap(val horizontal: Boolean, val toStart: Boolean)

/** 吸附后的窗口目标：位置 + 显示区域尺寸（把手露出的那条边只有 [EdgeDockSizeDp] 那么厚）。 */
internal class DockedPinLayout(
    val targetX: Int,
    val targetY: Int,
    val displayWidth: Int,
    val displayHeight: Int,
)

/** 露出的把手厚度（dp）。停靠后面板在这条方向上只剩这么宽。 */
internal const val EdgeDockSizeDp = 50f

/** 把手厚度换算成像素；至少 1px，避免 0 / 负数让窗口尺寸非法。 */
internal fun edgeDockSizePx(density: Float): Int =
    (EdgeDockSizeDp * density).roundToInt().coerceAtLeast(1)

/**
 * 已贴边时是否仍"基本在屏内"（判定是否该恢复成普通面板）。
 *
 * 允许最多一半出屏：`x` 必须严格大于 `-width/2`，`x+width` 必须严格小于 `screenW+width/2`；
 * 竖直方向同理。取严格不等号是历史行为，正好贴在一半上仍算贴边。
 */
internal fun isSubstantiallyOnScreen(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    screenW: Int,
    screenH: Int,
): Boolean =
    x > -width / 2 &&
        x + width < screenW + width / 2 &&
        y > -height / 2 &&
        y + height < screenH + height / 2

/**
 * 往哪条边吸附；都不满足返回 null。
 *
 * 阈值 `-width/3`：面板有三分之一以上出到屏幕外侧就吸。左右优先于上下，
 * 一次拖动只吸一条边。
 */
internal fun edgeSnapFor(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    screenW: Int,
    screenH: Int,
): EdgeSnap? {
    val threshold = -width / 3
    val rightGap = screenW - (x + width)
    val bottomGap = screenH - (y + height)
    return when {
        x < threshold -> EdgeSnap(horizontal = true, toStart = true)
        rightGap < threshold -> EdgeSnap(horizontal = true, toStart = false)
        y < threshold -> EdgeSnap(horizontal = false, toStart = true)
        bottomGap < threshold -> EdgeSnap(horizontal = false, toStart = false)
        else -> null
    }
}

/**
 * 吸附后的窗口目标。
 *
 * @param expandedWidth / [expandedHeight] 调用方已按 `max(展开尺寸, 内容尺寸)` 解析好；
 * @param dockSizePx 露出的把手厚度（见 [edgeDockSizePx]）。
 *
 * 吸到起始边时坐标是负的（`-(docked - halfDock)`），即让面板的 [dockSizePx] 里只留一半在屏内；
 * 吸到结束边时相反。另一条轴保持当前位置，并夹进屏幕内。
 */
internal fun dockedPinLayout(
    horizontal: Boolean,
    toStart: Boolean,
    currentX: Int,
    currentY: Int,
    expandedWidth: Int,
    expandedHeight: Int,
    screenW: Int,
    screenH: Int,
    dockSizePx: Int,
): DockedPinLayout {
    val halfDock = dockSizePx / 2
    return if (horizontal) {
        val dockedPanelH = expandedHeight
        DockedPinLayout(
            targetX = if (toStart) -(dockSizePx - halfDock) else screenW - halfDock,
            targetY = currentY.coerceIn(0, (screenH - dockedPanelH).coerceAtLeast(0)),
            displayWidth = dockSizePx,
            displayHeight = expandedHeight,
        )
    } else {
        val dockedPanelW = expandedWidth
        DockedPinLayout(
            targetX = currentX.coerceIn(0, (screenW - dockedPanelW).coerceAtLeast(0)),
            targetY = if (toStart) -(dockSizePx - halfDock) else screenH - halfDock,
            displayWidth = expandedWidth,
            displayHeight = dockSizePx,
        )
    }
}

/** 解除贴边后把面板夹回屏内：左/上溢出了归 0，右/下溢出了贴近屏幕右/下边。 */
internal fun restoredPinPosition(
    x: Int,
    y: Int,
    panelW: Int,
    panelH: Int,
    screenW: Int,
    screenH: Int,
): Pair<Int, Int> {
    val targetX = when {
        x < 0 -> 0
        x + panelW > screenW -> (screenW - panelW).coerceAtLeast(0)
        else -> x
    }
    val targetY = when {
        y < 0 -> 0
        y + panelH > screenH -> (screenH - panelH).coerceAtLeast(0)
        else -> y
    }
    return targetX to targetY
}
