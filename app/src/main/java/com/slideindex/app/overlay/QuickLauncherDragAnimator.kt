package com.slideindex.app.overlay

import android.graphics.PointF
import android.os.SystemClock
import com.slideindex.app.launcher.QuickLauncherItem
import kotlin.math.abs
import kotlin.math.exp

/**
 * 悬浮窗快速启动器编辑态的纯 Canvas 补间动画器。
 *
 * 负责三类轻量动画，全部在 [hasActiveAnimations] 为 true 时由渲染器请求下一帧，静止后零开销：
 * 1. 网格内被让位图标的平滑位移（按当前页 `origIndex` 指数阻尼逼近目标槽位）；
 * 2. 浮起图标的起手放大 / 合并缩入过渡；
 * 3. 松手后的归位飞行动画（可被下一次按下立即打断）。
 */
internal class QuickLauncherDragAnimator {

    private var activePageIndex: Int = -1
    private var lastFrameUptimeMs: Long = 0L
    private var currentDtSec: Float = 0.016f
    private var frameHasPendingMotion: Boolean = false

    private val cellVisualPos = HashMap<Int, PointF>()

    var floaterScale: Float = 1.0f
        private set
    var floaterLiftProgress: Float = 0f
        private set

    // 松手归位动画状态
    var settlingItem: QuickLauncherItem? = null
        private set
    var settleTargetGlobal: Int = -1
        private set
    var settleTargetPage: Int = -1
        private set
    private var settleStartX: Float = 0f
    private var settleStartY: Float = 0f
    private var settleStartScale: Float = 1.1f
    private var settleStartUptimeMs: Long = 0L
    var settleProgress: Float = 1f
        private set

    fun reset() {
        activePageIndex = -1
        lastFrameUptimeMs = 0L
        frameHasPendingMotion = false
        cellVisualPos.clear()
        floaterScale = 1.0f
        floaterLiftProgress = 0f
        cancelSettle()
    }

    fun onDragStarted() {
        cancelSettle()
        floaterScale = 1.0f
        floaterLiftProgress = 0f
        lastFrameUptimeMs = SystemClock.uptimeMillis()
    }

    fun onPageChanged(newPageIndex: Int) {
        if (activePageIndex != newPageIndex) {
            activePageIndex = newPageIndex
            cellVisualPos.clear()
        }
    }

    fun onItemsMoved(from: Int, insertIndex: Int) {
        if (from < 0 || insertIndex < 0 || from == insertIndex || cellVisualPos.isEmpty()) return
        val updated = HashMap<Int, PointF>(cellVisualPos.size)
        for ((oldIdx, pos) in cellVisualPos) {
            val newIdx = when {
                oldIdx == from -> insertIndex
                from < insertIndex && oldIdx in (from + 1)..insertIndex -> oldIdx - 1
                from > insertIndex && oldIdx in insertIndex until from -> oldIdx + 1
                else -> oldIdx
            }
            updated[newIdx] = pos
        }
        cellVisualPos.clear()
        cellVisualPos.putAll(updated)
    }

    fun startSettle(
        item: QuickLauncherItem,
        fromX: Float,
        fromY: Float,
        targetGlobalIndex: Int,
        targetPageIndex: Int
    ) {
        settlingItem = item
        settleStartX = fromX
        settleStartY = fromY
        settleStartScale = floaterScale
        settleTargetGlobal = targetGlobalIndex
        settleTargetPage = targetPageIndex
        settleStartUptimeMs = SystemClock.uptimeMillis()
        settleProgress = 0f
        floaterScale = 1.0f
        floaterLiftProgress = 0f
    }

    fun cancelSettle() {
        settlingItem = null
        settleTargetGlobal = -1
        settleTargetPage = -1
        settleProgress = 1f
    }

    fun beginFrame(pageIndex: Int, isDragging: Boolean, isMerging: Boolean) {
        val now = SystemClock.uptimeMillis()
        currentDtSec = if (lastFrameUptimeMs > 0L) {
            ((now - lastFrameUptimeMs).coerceIn(1L, 50L)) / 1000f
        } else {
            0.016f
        }
        lastFrameUptimeMs = now
        frameHasPendingMotion = false

        onPageChanged(pageIndex)

        if (isDragging) {
            val factor = dampFactor(FLOATER_SCALE_SPEED)
            val targetScale = if (isMerging) 0.78f else 1.10f
            floaterScale = approach(floaterScale, targetScale, factor, 0.002f)
            floaterLiftProgress = approach(floaterLiftProgress, 1f, factor, 0.01f)
            if (abs(floaterScale - targetScale) > 0.002f || floaterLiftProgress < 1f) {
                frameHasPendingMotion = true
            }
        }

        if (settlingItem != null) {
            val elapsed = (now - settleStartUptimeMs).coerceAtLeast(0L)
            val rawT = (elapsed / SETTLE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            // EaseOutCubic
            val inv = 1f - rawT
            settleProgress = 1f - inv * inv * inv
            if (rawT >= 1f) {
                cancelSettle()
            } else {
                frameHasPendingMotion = true
            }
        }
    }

    /**
     * 计算当前帧该 item 相对于目标槽位 `(targetLeft, targetTop)` 的偏移 `(offsetX, offsetY)`。
     * 仅对当前可见主页面调用，避免相邻页预览污染坐标缓存。
     */
    fun resolveCellOffset(
        pageIndex: Int,
        origIndex: Int,
        targetLeft: Float,
        targetTop: Float
    ): Pair<Float, Float> {
        if (pageIndex != activePageIndex) {
            return 0f to 0f
        }
        val existing = cellVisualPos[origIndex]
        if (existing == null) {
            cellVisualPos[origIndex] = PointF(targetLeft, targetTop)
            return 0f to 0f
        }
        val factor = dampFactor(CELL_MOVE_SPEED)
        val nextX = approach(existing.x, targetLeft, factor, SNAP_THRESHOLD_PX)
        val nextY = approach(existing.y, targetTop, factor, SNAP_THRESHOLD_PX)
        existing.set(nextX, nextY)

        val dx = nextX - targetLeft
        val dy = nextY - targetTop
        if (abs(dx) > SNAP_THRESHOLD_PX || abs(dy) > SNAP_THRESHOLD_PX) {
            frameHasPendingMotion = true
            return dx to dy
        }
        return 0f to 0f
    }

    fun pruneMissingIndices(validIndices: Set<Int>) {
        if (cellVisualPos.isEmpty()) return
        val it = cellVisualPos.keys.iterator()
        while (it.hasNext()) {
            if (it.next() !in validIndices) {
                it.remove()
            }
        }
    }

    fun settleCurrentPosition(targetCenterX: Float, targetCenterY: Float): Triple<Float, Float, Float> {
        val t = settleProgress
        val x = settleStartX + (targetCenterX - settleStartX) * t
        val y = settleStartY + (targetCenterY - settleStartY) * t
        val scale = settleStartScale + (1.0f - settleStartScale) * t
        return Triple(x, y, scale)
    }

    fun hasActiveAnimations(): Boolean = frameHasPendingMotion || settlingItem != null

    private fun dampFactor(speed: Float): Float = 1f - exp(-speed * currentDtSec)

    private fun approach(current: Float, target: Float, factor: Float, threshold: Float): Float {
        val diff = target - current
        return if (abs(diff) <= threshold) target else current + diff * factor
    }

    companion object {
        private const val CELL_MOVE_SPEED = 13f
        private const val FLOATER_SCALE_SPEED = 18f
        private const val SNAP_THRESHOLD_PX = 0.5f
        private const val SETTLE_DURATION_MS = 160L
    }
}
