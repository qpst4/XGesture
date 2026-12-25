package com.slideindex.app.overlay

import android.graphics.RectF

/** 触控光标半径（dp）：绘制与命中区域共用一把尺。 */
internal const val TASK_SWITCHER_CURSOR_RADIUS_DP = 14f

/** 光标圆心最多可超出面板各边的距离（dp）。 */
internal const val TASK_SWITCHER_CURSOR_OUTSIDE_LIMIT_DP = 20f

/** 光标圆心相对面板的位置：面板内、收起面板区（靠触发侧）、隐藏光标区（其余外侧）。 */
internal enum class TaskSwitcherCursorOutsideZone {
    NONE,
    CLOSE_PANEL,
    HIDE_CURSOR,
}

/**
 * 判断光标圆心是否超出面板，并区分「收起面板区」与「隐藏光标区」。
 *
 * - 面板从左侧呼出：面板左边缘外 → 收起面板；上 / 下 / 右边缘外 → 隐藏光标。
 * - 面板从右侧呼出：完全镜像，面板右边缘外 → 收起面板；上 / 下 / 左 → 隐藏光标。
 * - 角落优先归入触发侧的收起面板区，避免两套计时打架。
 * - 上 / 下边缘呼出的面板不参与收起判定，超出统一走隐藏光标。
 */
internal fun classifyTaskSwitcherCursorOutside(
    x: Float,
    y: Float,
    panelRect: RectF,
    side: PanelSide
): TaskSwitcherCursorOutsideZone {
    val outsideLeft = x < panelRect.left
    val outsideRight = x > panelRect.right
    val outsideTop = y < panelRect.top
    val outsideBottom = y > panelRect.bottom
    if (!outsideLeft && !outsideRight && !outsideTop && !outsideBottom) {
        return TaskSwitcherCursorOutsideZone.NONE
    }
    return when (side) {
        PanelSide.LEFT -> if (outsideLeft) {
            TaskSwitcherCursorOutsideZone.CLOSE_PANEL
        } else {
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR
        }
        PanelSide.RIGHT -> if (outsideRight) {
            TaskSwitcherCursorOutsideZone.CLOSE_PANEL
        } else {
            TaskSwitcherCursorOutsideZone.HIDE_CURSOR
        }
        PanelSide.TOP, PanelSide.BOTTOM -> TaskSwitcherCursorOutsideZone.HIDE_CURSOR
    }
}

/** 初始光标位于面板外时不立即开始边缘计时，待首次进入面板内才启用（避免呼出瞬间被误收起 / 误隐藏）。 */
internal fun isTaskSwitcherCursorArmedAtStart(
    x: Float,
    y: Float,
    panelRect: RectF,
    side: PanelSide
): Boolean = classifyTaskSwitcherCursorOutside(x, y, panelRect, side) == TaskSwitcherCursorOutsideZone.NONE

/** 光标进入面板内后启用边缘计时；一旦启用，本次光标会话内保持启用。 */
internal fun advanceTaskSwitcherCursorArmed(
    armed: Boolean,
    zone: TaskSwitcherCursorOutsideZone
): Boolean = armed || zone == TaskSwitcherCursorOutsideZone.NONE

/**
 * 触控光标位置：
 * - [x] / [y] 是面板坐标系（已抵消进场动画的横向位移）的圆心；
 * - 位移从按下时的锚点算起，手指移动多少就乘上 [scale]（1.0–5.0），
 *   因而短距离滑动可跨越多行；
 * - 圆心最多可超出面板各边 20dp，手指滑得更远也不会丢，但始终停在允许范围内。
 */
internal data class TaskSwitcherCursorPoint(
    val x: Float,
    val y: Float
)

/** 交给命中测试的 raw local 坐标（与 MotionEvent 的局部坐标同一坐标系）。 */
internal data class TaskSwitcherPointer(
    val x: Float,
    val y: Float
)

/** 所有坐标、[inset] 和 [outsideAllowance] 都是 px，调用方负责把 dp 换算后传入。 */
internal fun resolveTaskSwitcherCursorPoint(
    anchorX: Float,
    anchorY: Float,
    fingerDeltaX: Float,
    fingerDeltaY: Float,
    scale: Float,
    panelRect: RectF,
    inset: Float = 0f,
    outsideAllowance: Float
): TaskSwitcherCursorPoint {
    val minX = panelRect.left - outsideAllowance + inset
    val maxX = panelRect.right + outsideAllowance - inset
    val minY = panelRect.top - outsideAllowance + inset
    val maxY = panelRect.bottom + outsideAllowance - inset
    val rawX = anchorX + fingerDeltaX * scale
    val rawY = anchorY + fingerDeltaY * scale
    val x = if (minX <= maxX) rawX.coerceIn(minX, maxX) else panelRect.centerX()
    val y = if (minY <= maxY) rawY.coerceIn(minY, maxY) else panelRect.centerY()
    return TaskSwitcherCursorPoint(x, y)
}

/** 把任意坐标夹进「面板向外扩 [outsideAllowance] px」的矩形，作为光标位置。 */
internal fun clampTaskSwitcherCursorPoint(
    x: Float,
    y: Float,
    panelRect: RectF,
    outsideAllowance: Float
): TaskSwitcherCursorPoint {
    val minX = panelRect.left - outsideAllowance
    val maxX = panelRect.right + outsideAllowance
    val minY = panelRect.top - outsideAllowance
    val maxY = panelRect.bottom + outsideAllowance
    val cx = if (minX <= maxX) x.coerceIn(minX, maxX) else panelRect.centerX()
    val cy = if (minY <= maxY) y.coerceIn(minY, maxY) else panelRect.centerY()
    return TaskSwitcherCursorPoint(cx, cy)
}

/**
 * 触发手势时手指所在位置（raw 屏幕坐标）换算成视图本地坐标，并夹进面板外扩 20dp 的范围，
 * 作为触控光标的初始出现位置（不用面板进场动画偏移换算，避免动画期间被甩到面板另一侧）。
 */
internal fun resolveTaskSwitcherCursorTriggerPoint(
    rawX: Float,
    rawY: Float,
    viewLocationX: Float,
    viewLocationY: Float,
    panelRect: RectF,
    outsideAllowance: Float
): TaskSwitcherCursorPoint =
    clampTaskSwitcherCursorPoint(rawX - viewLocationX, rawY - viewLocationY, panelRect, outsideAllowance)
