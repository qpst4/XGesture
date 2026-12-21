package com.slideindex.app.overlay

import android.graphics.RectF

internal class QuickLauncherScrollHandler(
    private val touch: QuickLauncherTouchHandler
) {
    private val ctrl get() = touch.ctrl
    private val host get() = touch.host
    private val pickResolver get() = touch.pickResolver
    private val pageSnapMotion get() = ctrl.quickLauncherPageSnapMotion

    fun applyEditDragAutoPage(touchX: Float, panelRect: RectF): Boolean {
        if (!ctrl.quickLauncherPanelController.isDragging()) return false
        if (!ctrl.quickLauncherPanelController.editMode) return false
        if (ctrl.quickLauncherPageCount <= 1) return false
        if (pageSnapMotion.isRunning) return false
        if (panelRect.isEmpty) return false
        return applyEdgeAutoPageInternal(touchX, panelRect)
    }

    fun consumePageRelease(): Boolean {
        if (ctrl.quickLauncherPanelController.isDragging() || ctrl.quickLauncherPageCount <= 1) return false
        if (ctrl.quickLauncherPageSwipeLocked ||
            kotlin.math.abs(ctrl.quickLauncherPageDragOffset) > host.dp(6f)
        ) {
            finishPageDrag()
            ctrl.quickLauncherPageSwipeLocked = false
            ctrl.quickLauncherPageSwipeTracking = false
            host.invalidate()
            return true
        }
        if (pageSnapMotion.isRunning) {
            host.invalidate()
            return true
        }
        return false
    }

    fun consumePageSwipeMove(touchX: Float, localY: Float): Boolean {
        if (host.gestureSession().isMoveTimeActionLocked()) return false
        if (host.gestureSession().quickLauncherContinuousPickActive()) return false
        // 起点必须在面板内容里（DOWN 时算好的 quickLauncherPageSwipeTracking）。
        // 少了这条门禁，面板外的横滑也会翻页 —— 编辑态下 DOWN 在面板外是"被吞"而不是"关面板"，
        // 那时整块屏幕都会变成翻页区（真机现象：进编辑态后整屏左右滑都在翻面板）。
        if (!ctrl.quickLauncherPageSwipeTracking) return false
        if (ctrl.quickLauncherPanelController.isDragging() || ctrl.quickLauncherPageCount <= 1) return false
        val deltaX = touchX - ctrl.quickLauncherPageSwipeStartX
        val deltaY = localY - ctrl.quickLauncherPageSwipeStartY
        val absX = kotlin.math.abs(deltaX)
        val absY = kotlin.math.abs(deltaY)
        val directionLock = host.dp(PAGE_SWIPE_DIRECTION_LOCK_DP)
        if (!ctrl.quickLauncherPageSwipeLocked) {
            if (absX > directionLock && absX > absY * 1.25f) {
                ctrl.quickLauncherPageSwipeLocked = true
                ctrl.quickLauncherPageSwipeTracking = true
                ctrl.quickLauncherPanelController.cancelPendingDrag()
                pickResolver.clearHighlight()
            } else {
                return false
            }
        }
        updatePageDragOffset(deltaX)
        return true
    }

    fun applyEdgeAutoPage(touchX: Float): Boolean {
        if (!host.gestureSession().quickLauncherContinuousPickActive()) return false
        if (!pickResolver.continuousPickReady()) return false
        if (ctrl.quickLauncherPageCount <= 1) return false
        if (ctrl.quickLauncherPanelController.editMode) return false
        if (pageInteractionActive()) return false
        if (pageSnapMotion.isRunning) return false
        val panelRect = ctrl.quickLauncherPanelRect()
        if (panelRect.isEmpty) return false
        return applyEdgeAutoPageInternal(touchX, panelRect)
    }

    fun pageInteractionActive(): Boolean =
        ctrl.quickLauncherPageSwipeLocked || pageSnapMotion.isRunning

    fun finishPageDrag() {
        val panelWidth = ctrl.quickLauncherPanelWidthForPaging()
        val delta = computePageCommitDelta(
            offset = ctrl.quickLauncherPageDragOffset,
            panelWidth = panelWidth,
            pageIndex = ctrl.quickLauncherPageIndex,
            pageCount = ctrl.quickLauncherPageCount,
            side = ctrl.quickLauncherLayoutSide()
        )
        if (delta != 0) {
            ctrl.quickLauncherPageIndex = wrapPageIndex(
                ctrl.quickLauncherPageIndex + delta,
                ctrl.quickLauncherPageCount
            )
            ctrl.quickLauncherPageChangedThisGesture = true
            ctrl.quickLauncherPageDragOffset += pageCommitOffsetCompensation(
                delta = delta,
                pageWidth = panelWidth,
                side = ctrl.quickLauncherLayoutSide()
            )
            syncPageOffsetForDrag()
        }
        animatePageSnapTo(0f)
    }

    fun cancelPageSnapAnimation() {
        pageSnapMotion.cancel()
    }

    private fun updatePageDragOffset(deltaX: Float) {
        cancelPageSnapAnimation()
        val panelWidth = ctrl.quickLauncherPanelWidthForPaging()
        // 环形分页：任何一页都有相邻页可露出来，不再有边缘阻尼，拖动偏移原样生效。
        ctrl.quickLauncherPageDragOffset = deltaX.coerceIn(-panelWidth, panelWidth)
        ctrl.invalidateQuickLauncherPanel()
    }

    private fun animatePageSnapTo(targetOffset: Float) {
        pageSnapMotion.cancel()
        val start = ctrl.quickLauncherPageDragOffset
        pageSnapMotion.animateTo(
            start = start,
            target = targetOffset,
            epsilon = host.dp(0.5f),
            onValue = { value ->
                ctrl.quickLauncherPageDragOffset = value
                ctrl.invalidateQuickLauncherPanel()
            },
            onComplete = {
                ctrl.quickLauncherPageDragOffset = targetOffset
                ctrl.invalidateQuickLauncherPanel()
            }
        )
    }

    private fun applyEdgeAutoPageInternal(touchX: Float, panelRect: RectF): Boolean {
        val zone = edgePageZoneFor(touchX, panelRect)
        if (!ctrl.quickLauncherEdgeAutoPageSeeded) {
            ctrl.quickLauncherEdgeAutoPageSeeded = true
            ctrl.quickLauncherEdgePageZone = zone
            return false
        }
        val prevZone = ctrl.quickLauncherEdgePageZone
        ctrl.quickLauncherEdgePageZone = zone
        if (zone == 0 || zone == prevZone) return false

        // 环形分页：首尾相接，边缘不设防，任何一侧都能继续翻。
        val delta = when (zone) {
            -1 -> -1
            1 -> 1
            else -> 0
        }
        if (delta == 0) return false

        animatePageTurn(delta)
        return true
    }

    private fun animatePageTurn(delta: Int) {
        if (delta == 0) return
        if (pageSnapMotion.isRunning) return
        cancelPageSnapAnimation()
        val panelWidth = ctrl.quickLauncherPanelWidthForPaging()
        ctrl.quickLauncherPageIndex = wrapPageIndex(
            ctrl.quickLauncherPageIndex + delta,
            ctrl.quickLauncherPageCount
        )
        syncPageOffsetForDrag()
        ctrl.quickLauncherPageChangedThisGesture = true
        ctrl.quickLauncherPageDragOffset += pageCommitOffsetCompensation(
            delta = delta,
            pageWidth = panelWidth,
            side = ctrl.quickLauncherLayoutSide()
        )
        pickResolver.clearHighlight()
        host.hapticTick()
        animatePageSnapTo(0f)
    }

    private fun syncPageOffsetForDrag() {
        val pageStart = ctrl.quickLauncherPageIndex * ctrl.quickLauncherPageSize()
        ctrl.quickLauncherPanelController.setItemPageOffset(pageStart)
        if (ctrl.quickLauncherPanelController.isDragging()) {
            ctrl.quickLauncherPanelController.syncPageLocalDragTarget()
        }
    }

    private fun edgePageZoneFor(touchX: Float, panelRect: RectF): Int =
        computeEdgePageZone(
            touchX = touchX,
            panelRect = panelRect,
            side = ctrl.quickLauncherLayoutSide(),
            edgePx = host.dp(EDGE_AUTO_PAGE_THRESHOLD_DP)
        )

    companion object {
        private const val PAGE_SWIPE_DIRECTION_LOCK_DP = 8f
        private const val PAGE_COMMIT_FRACTION = 0.22f
        internal const val EDGE_AUTO_PAGE_THRESHOLD_DP = 14f

        internal data class AdjacentPageLayer(
            val pageIndex: Int,
            val translateX: Float
        )

        /** 分页命中结果：逻辑页号 + 该页坐标系下的 x（与 [panelRect].left 同一参考系）。 */
        internal data class PagedHit(
            val pageIndex: Int,
            val xInPage: Float
        )

        internal fun pageCommitOffsetCompensation(
            delta: Int,
            pageWidth: Float,
            side: PanelSide = PanelSide.LEFT
        ): Float {
            if (delta == 0) return 0f
            return when (side) {
                PanelSide.RIGHT -> if (delta > 0) -pageWidth else pageWidth
                else -> if (delta > 0) pageWidth else -pageWidth
            }
        }

        /** 环形页码：越界时绕回另一端（首尾相接循环翻页）。 */
        internal fun wrapPageIndex(index: Int, pageCount: Int): Int {
            if (pageCount <= 0) return 0
            return ((index % pageCount) + pageCount) % pageCount
        }

        internal fun computePageCommitDelta(
            offset: Float,
            panelWidth: Float,
            pageIndex: Int,
            pageCount: Int,
            side: PanelSide = PanelSide.LEFT
        ): Int {
            // 环形分页：首尾相接后不存在"到头了"的边界，超过阈值就翻页并绕回另一端。
            if (pageCount <= 1) return 0
            val threshold = panelWidth * PAGE_COMMIT_FRACTION
            return when (side) {
                PanelSide.RIGHT -> when {
                    offset >= threshold -> 1
                    offset <= -threshold -> -1
                    else -> 0
                }
                else -> when {
                    offset <= -threshold -> 1
                    offset >= threshold -> -1
                    else -> 0
                }
            }
        }

        /**
         * 分页进行中的命中解析：把屏幕 x 映射成 (逻辑页号, 页内 x)。
         *
         * 绘制时当前页平移 [dragOffset]，相邻页再相对当前页偏移 ±[panelWidth]，
         * 所以触摸点相对当前页的层号 raw = floor((touchX - panelLeft - dragOffset) / panelWidth)，
         * 层号 0 是当前页、-1 是左侧层、+1 是右侧层。
         *
         * 页号换算必须同时考虑环形取模和排版侧别（与 [adjacentPagesForDrag] 的绘制方向保持一致）：
         * - LEFT 排版：层号 +1（右侧）是下一页，-1（左侧）是上一页 → 页号 = current + raw；
         * - RIGHT 排版（镜像）：层号 +1（右侧）是上一页，-1（左侧）是下一页 → 页号 = current - raw。
         * 最后再按 pageCount 取模绕回。
         */
        internal fun resolvePagedHit(
            touchX: Float,
            panelLeft: Float,
            panelWidth: Float,
            dragOffset: Float,
            currentPageIndex: Int,
            pageCount: Int,
            side: PanelSide = PanelSide.LEFT
        ): PagedHit {
            val safeWidth = panelWidth.coerceAtLeast(1f)
            val relativeX = touchX - panelLeft - dragOffset
            val rawPageIdx = kotlin.math.floor((relativeX / safeWidth).toDouble()).toInt()
            val pageDelta = when (side) {
                PanelSide.RIGHT -> -rawPageIdx
                else -> rawPageIdx
            }
            return PagedHit(
                pageIndex = wrapPageIndex(currentPageIndex + pageDelta, pageCount),
                xInPage = panelLeft + relativeX - rawPageIdx * safeWidth
            )
        }

        /**
         * 后台取图顺序：当前页 → 下一页 → 上一页 → 其余。
         * 相邻页按环形取模：最后一页的下一页是第一页，第一页的上一页是最后一页。
         */
        internal fun prewarmPageOrder(currentPageIndex: Int, pageCount: Int): List<Int> {
            if (pageCount <= 0) return emptyList()
            val current = wrapPageIndex(currentPageIndex, pageCount)
            if (pageCount == 1) return listOf(current)
            val next = wrapPageIndex(current + 1, pageCount)
            val prev = wrapPageIndex(current - 1, pageCount)
            val ordered = buildList {
                add(current)
                add(next)
                if (prev != next) add(prev)
                for (i in 0 until pageCount) {
                    if (i != current && i != next && i != prev) add(i)
                }
            }
            return ordered
        }

        internal fun adjacentPagesForDrag(
            dragOffset: Float,
            currentPageIndex: Int,
            pageCount: Int,
            pageWidth: Float,
            side: PanelSide
        ): List<AdjacentPageLayer> {
            if (pageCount <= 1) return emptyList()
            // 环形分页：相邻页按首尾相接取模，最后一页的下一页是第一页，第一页的上一页是最后一页。
            val nextPage = wrapPageIndex(currentPageIndex + 1, pageCount)
            val prevPage = wrapPageIndex(currentPageIndex - 1, pageCount)
            return when (side) {
                PanelSide.RIGHT -> buildList {
                    if (dragOffset > 0f) {
                        add(AdjacentPageLayer(nextPage, dragOffset - pageWidth))
                    }
                    if (dragOffset < 0f) {
                        add(AdjacentPageLayer(prevPage, dragOffset + pageWidth))
                    }
                }
                else -> buildList {
                    if (dragOffset < 0f) {
                        add(AdjacentPageLayer(nextPage, dragOffset + pageWidth))
                    }
                    if (dragOffset > 0f) {
                        add(AdjacentPageLayer(prevPage, dragOffset - pageWidth))
                    }
                }
            }
        }

        internal fun computeEdgePageZone(
            touchX: Float,
            panelRect: RectF,
            side: PanelSide,
            edgePx: Float
        ): Int {
            val leftThreshold = panelRect.left + edgePx
            val rightThreshold = panelRect.right - edgePx
            val atLeft = touchX <= leftThreshold
            val atRight = touchX >= rightThreshold
            return when (side) {
                PanelSide.RIGHT -> when {
                    atLeft -> 1
                    atRight -> -1
                    else -> 0
                }
                else -> when {
                    atLeft -> -1
                    atRight -> 1
                    else -> 0
                }
            }
        }
    }
}
