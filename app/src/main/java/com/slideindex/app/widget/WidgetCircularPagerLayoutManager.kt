package com.slideindex.app.widget

import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 环形横向单页 LayoutManager：
 * - 总页数 >= 2 时支持首尾无缝循环滑动；
 * - 每个真实页码始终只有唯一一个 ViewHolder 实例（不复制视图、不用截图占位）；
 * - 位置以归一化浮点页码 `pagePosition ∈ [0, count)` 存储，免疫不同面板宽高切换导致的
 *   像素偏移错位或卡在半中间；
 * - 松手与甩动吸附统一走 RecyclerView 原生 `smoothScrollBy`（`ViewFlinger`）。
 */
class WidgetCircularPagerLayoutManager : RecyclerView.LayoutManager() {

    /** 归一化页码位置：0f = 第 0 页居中，1f = 第 1 页居中，1.3f = 第 1 页向左滑 30%。 */
    private var pagePosition: Float = 0f
    private var pendingPosition: Int? = null
    private var attachedRecyclerView: RecyclerView? = null
    private var dragStartPosition: Float? = null
    private var lastWidthPx: Int = 0

    var onPageSettled: ((Int) -> Unit)? = null

    val currentPagePosition: Int
        get() {
            val count = itemCount
            if (count <= 1) return 0
            return wrapIndex(pagePosition.roundToInt(), count)
        }

    override fun onAttachedToWindow(view: RecyclerView) {
        super.onAttachedToWindow(view)
        attachedRecyclerView = view
    }

    override fun onDetachedFromWindow(view: RecyclerView, recycler: RecyclerView.Recycler) {
        attachedRecyclerView = null
        super.onDetachedFromWindow(view, recycler)
    }

    override fun generateDefaultLayoutParams(): RecyclerView.LayoutParams =
        RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )

    override fun canScrollHorizontally(): Boolean = itemCount > 1

    override fun canScrollVertically(): Boolean = false

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        val count = itemCount
        val pageW = width
        val pageH = height
        if (count == 0 || pageW <= 0 || pageH <= 0) {
            detachAndScrapAttachedViews(recycler)
            pagePosition = 0f
            return
        }

        pendingPosition?.let { target ->
            pendingPosition = null
            pagePosition = wrapPosition(target.coerceIn(0, count - 1).toFloat(), count)
        }
        if (lastWidthPx != 0 && lastWidthPx != pageW) {
            // 面板宽度随切页改变时，若接近整数页直接吸附归整，绝不残留旧像素偏移。
            val nearest = wrapIndex(pagePosition.roundToInt(), count)
            if (abs(shortestPageDelta(pagePosition, nearest.toFloat(), count)) < 0.08f) {
                pagePosition = nearest.toFloat()
            }
        }
        lastWidthPx = pageW
        pagePosition = if (count <= 1) 0f else wrapPosition(pagePosition, count)

        layoutVisiblePages(recycler, count, pageW, pageH)
    }

    override fun scrollHorizontallyBy(
        dx: Int,
        recycler: RecyclerView.Recycler,
        state: RecyclerView.State,
    ): Int {
        val count = itemCount
        val pageW = width
        if (count <= 1 || pageW <= 0 || dx == 0) return 0

        pagePosition = wrapPosition(pagePosition + dx.toFloat() / pageW, count)
        layoutVisiblePages(recycler, count, pageW, height)
        return dx
    }

    private fun layoutVisiblePages(
        recycler: RecyclerView.Recycler,
        count: Int,
        pageW: Int,
        pageH: Int,
    ) {
        detachAndScrapAttachedViews(recycler)
        for (pos in 0 until count) {
            val deltaPages = shortestPageDelta(pagePosition, pos.toFloat(), count)
            val left = (deltaPages * pageW).roundToInt()
            val right = left + pageW
            if (right <= 0 || left >= pageW) continue
            val child = recycler.getViewForPosition(pos)
            addView(child)
            measureChildExact(child, pageW, pageH)
            layoutDecorated(child, left, 0, right, pageH)
        }
    }

    override fun scrollToPosition(position: Int) {
        val count = itemCount
        if (count == 0) return
        val clamped = position.coerceIn(0, count - 1)
        if (width <= 0) {
            pendingPosition = clamped
            return
        }
        pagePosition = if (count <= 1) 0f else wrapPosition(clamped.toFloat(), count)
        requestLayout()
    }

    override fun onScrollStateChanged(state: Int) {
        super.onScrollStateChanged(state)
        when (state) {
            RecyclerView.SCROLL_STATE_DRAGGING -> {
                dragStartPosition = pagePosition
            }
            RecyclerView.SCROLL_STATE_IDLE -> {
                val count = itemCount
                val pageW = width
                if (count <= 1 || pageW <= 0) return
                val targetPage = wrapIndex(pagePosition.roundToInt(), count)
                val deltaPx = (shortestPageDelta(pagePosition, targetPage.toFloat(), count) * pageW).roundToInt()
                if (abs(deltaPx) > 1) {
                    val rv = attachedRecyclerView
                    if (rv != null) {
                        rv.smoothScrollBy(deltaPx, 0, SNAP_INTERPOLATOR, SNAP_DURATION_MS)
                        return
                    }
                }
                pagePosition = targetPage.toFloat()
                requestLayout()
                onPageSettled?.invoke(targetPage)
            }
        }
    }

    fun handleFling(velocityX: Int): Boolean {
        val rv = attachedRecyclerView ?: return false
        val count = itemCount
        val pageW = width
        if (count <= 1 || pageW <= 0) return false

        val startPos = dragStartPosition ?: pagePosition
        dragStartPosition = null
        val startPage = wrapIndex(startPos.roundToInt(), count)
        val targetPage = when {
            velocityX > FLING_VELOCITY_THRESHOLD -> wrapIndex(startPage + 1, count)
            velocityX < -FLING_VELOCITY_THRESHOLD -> wrapIndex(startPage - 1, count)
            else -> wrapIndex(pagePosition.roundToInt(), count)
        }
        var deltaPages = shortestPageDelta(pagePosition, targetPage.toFloat(), count)
        if (count == 2 && abs(deltaPages - 1f) < 0.001f && velocityX < -FLING_VELOCITY_THRESHOLD) {
            deltaPages = -1f
        }
        val deltaPx = (deltaPages * pageW).roundToInt()
        if (abs(deltaPx) <= 1) {
            pagePosition = targetPage.toFloat()
            requestLayout()
            onPageSettled?.invoke(targetPage)
            return true
        }
        rv.smoothScrollBy(deltaPx, 0, SNAP_INTERPOLATOR, SNAP_DURATION_MS)
        return true
    }

    private fun measureChildExact(child: View, widthPx: Int, heightPx: Int) {
        val lp = child.layoutParams as RecyclerView.LayoutParams
        val widthSpec = View.MeasureSpec.makeMeasureSpec(
            (widthPx - lp.leftMargin - lp.rightMargin).coerceAtLeast(0),
            View.MeasureSpec.EXACTLY,
        )
        val heightSpec = View.MeasureSpec.makeMeasureSpec(
            (heightPx - lp.topMargin - lp.bottomMargin).coerceAtLeast(0),
            View.MeasureSpec.EXACTLY,
        )
        child.measure(widthSpec, heightSpec)
    }

    private fun wrapPosition(value: Float, count: Int): Float {
        if (count <= 0) return 0f
        val mod = value % count
        return if (mod < 0f) mod + count else mod
    }

    private fun wrapIndex(value: Int, count: Int): Int {
        if (count <= 0) return 0
        val mod = value % count
        return if (mod < 0) mod + count else mod
    }

    /** 最短环形页码差（结果落在 `(-count/2, count/2]`）。 */
    private fun shortestPageDelta(fromPos: Float, toPos: Float, count: Int): Float {
        var delta = wrapPosition(toPos, count) - wrapPosition(fromPos, count)
        val half = count / 2f
        if (delta > half) delta -= count
        if (delta <= -half) delta += count
        return delta
    }

    companion object {
        private const val FLING_VELOCITY_THRESHOLD = 450
        private const val SNAP_DURATION_MS = 220
        private val SNAP_INTERPOLATOR = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
    }
}
