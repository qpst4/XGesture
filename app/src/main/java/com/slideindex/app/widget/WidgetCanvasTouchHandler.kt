package com.slideindex.app.widget

import android.view.MotionEvent
import androidx.core.view.ViewCompat
import kotlin.math.abs

/**
 * 画布的触摸状态机（只讨论编辑态拖动）。
 *
 * 被按住的卡片（app / shortcut / action 格子、组件卡片、小组件卡）上的正常路径：
 * 1. `ACTION_DOWN`：`dispatchTouchEvent` → [handleEditModePanelTouch]，记 `panelScrollDownX/Y`
 *    与 `panelScrollTouchTarget`，并 [scheduleWidgetDragLongPress] 挂 500ms 计时器
 *    （`pendingDragChild` / `pendingDragLongPress`）。
 * 2. `ACTION_MOVE`：只要 `panelScrollTouchTarget != null`，`shouldDelegateWidgetBodyTouch`
 *    就返回 true → 走 `layout.superDispatchTouchEvent`，真正的 MOVE 处理落在
 *    [onInterceptTouchEvent] 的编辑态分支（[handleEditModePanelTouch] 的 MOVE 分支不可达）。
 * 3. 位移超过 slop、或父容器（横向翻页 RecyclerView / 纵向 NestedScrollView）拦截 →
 *    手势被接管，画布收到 `ACTION_CANCEL`。
 * 4. 计时器若还在 → 500ms 后 [startDrag]：置 `draggingChild`，用「按下点」算出
 *    `dragTouchOffsetX/Y`，`requestDisallowInterceptAllParents(true)`。
 * 5. 拖动中每帧 `translation = event - dragTouchOffset`；`ACTION_UP/CANCEL` → [endDrag]
 *    提交并清空 `draggingChild` / `dragTouchOffsetX/Y` / `dragStartPage` / hoverCell。
 *
 * 防「拖动状态泄漏」的四道约束（同源）：
 * - UP/CANCEL 在 `dispatchTouchEvent` 里先无条件 [cancelPendingDrag]，不再被 chrome / 委托
 *   分支提前 `return` 跳过；
 * - 长按 FIRE 时校验 `gestureFinished`、按压目标仍是同一张卡片、`downTime` 与 arm 时一致，
 *   任一不满足就丢弃并清理；
 * - DOWN 进 [onTouchEvent] / [handleEditModePanelTouch] 时先清 `draggingChild` 与
 *   `dragTouchOffsetX/Y`，兜住「上一段手势丢事件」留下的残留；
 * - [endDrag]（含空提交）收尾时把 `dragTouchOffsetX/Y` 归零并确保 `draggingChild = null`。
 * 否则残留的 `draggingChild` + 旧锚点会让下一次 MOVE 用旧 offset 反算 translation —— 即
 * 「图标瞬移到手指位置」。
 */
internal class WidgetCanvasTouchHandler(
    private val layout: WidgetCanvasLayout,
) {
    /**
     * 本次手势是否已经给「被按下的卡片」补过 `ACTION_CANCEL`。
     * 横向越过 slop 是每个手势只发生一次的接管点，补过就不再重复发。
     */
    private var horizontalPressCancelled = false

    /** 本次手势的 `MotionEvent.downTime`（DOWN 时记录）；长按 FIRE 时与 arm 时记录的值比对。 */
    private var gestureDownTime = 0L
    /** 画布是否已经收到过本次手势的 UP/CANCEL（长按 FIRE 守卫用）。 */
    private var gestureFinished = false
    private var stackSwipeTarget: WidgetCardContainer? = null
    private var stackSwipeDownX = 0f
    private var stackSwipeDownY = 0f
    private var stackSwipeConsumed = false
    private var pendingReorderRunnable: Runnable? = null
    private var autoScrollRunnable: Runnable? = null
    private var lastDragPointerX = 0f
    private var lastDragPointerY = 0f
    private var pendingPencilChild: WidgetCardContainer? = null
    private var pendingPencilDownX = 0f
    private var pendingPencilDownY = 0f
    private var pendingPencilMoved = false

    fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            gestureFinished = false
            gestureDownTime = event.downTime
            pendingPencilChild = null
            pendingPencilMoved = false
            if (layout.editMode && layout.draggingChild == null) {
                val child = layout.findTouchTarget(event.x, event.y)
                if (child != null) {
                    val localX = event.x - child.left - child.translationX
                    val localY = event.y - child.top - child.translationY
                    if (child.isTouchOnEditPencil(localX, localY)) {
                        pendingPencilChild = child
                        pendingPencilDownX = event.x
                        pendingPencilDownY = event.y
                    }
                }
            }
        } else if (action == MotionEvent.ACTION_MOVE && pendingPencilChild != null) {
            val dx = event.x - pendingPencilDownX
            val dy = event.y - pendingPencilDownY
            if (dx * dx + dy * dy > layout.touchSlop * layout.touchSlop) {
                pendingPencilMoved = true
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            gestureFinished = true
            val isShortTap = (event.eventTime - gestureDownTime) < EDIT_TAP_MAX_MS
            val shouldOpenPencil = action == MotionEvent.ACTION_UP &&
                layout.editMode &&
                layout.draggingChild == null &&
                !pendingPencilMoved &&
                pendingPencilChild != null &&
                isShortTap
            val pencilTarget = pendingPencilChild
            pendingPencilChild = null
            pendingPencilMoved = false
            // 无论下面是 chrome / 委托 / 画布哪条分支（它们都可能提前 return），UP/CANCEL 都必须
            // 先撤销长按计时器；否则 500ms 后它会在手势结束后 FIRE，用死手势的按下点写
            // dragTouchOffsetX/Y，下一次 MOVE 就会把卡片瞬移到手指下。
            cancelPendingDrag()
            if (shouldOpenPencil && pencilTarget != null) {
                pencilTarget.performEditPencilClick()
                return true
            }
        }
        val chromeTarget = layout.chromeTouchTarget
        if (chromeTarget != null) {
            val handled = layout.deliverTouchToChild(chromeTarget, event)
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                layout.chromeTouchTarget = null
            }
            return handled
        }

        if (layout.editMode && layout.draggingChild == null && action == MotionEvent.ACTION_DOWN) {
            val child = layout.findTouchTarget(event.x, event.y)
            if (child != null) {
                val localX = event.x - child.left - child.translationX
                val localY = event.y - child.top - child.translationY
                if (child.isTouchOnChrome(localX, localY)) {
                    layout.chromeTouchTarget = child
                    return layout.deliverTouchToChild(child, event)
                }
            }
        }
        if (layout.editMode && layout.draggingChild == null) {
            if (layout.panelScrollActive) {
                return onTouchEvent(event)
            }
            if (shouldDelegateWidgetBodyTouch(event)) {
                return layout.superDispatchTouchEvent(event)
            }
            return handleEditModePanelTouch(event)
        }
        if (layout.draggingChild != null) {
            return onTouchEvent(event)
        }
        if (!layout.editMode) {
            if (handleBrowseModeTouch(event)) return true
        }
        val handled = layout.superDispatchTouchEvent(event)
        if (action == MotionEvent.ACTION_DOWN) {
            WidgetPanelProbe.gestureDown(
                editMode = layout.editMode,
                foundCard = layout.findTouchTarget(event.x, event.y) != null,
                handled = handled,
            )
        }
        if (!handled) {
            // 画布没接住这次手势 → 它不在触摸目标链里，后续 MOVE/UP/CANCEL 都不会送达，
            // 长按计时器再没有机会被取消；必须在这里立刻撤销，否则 500ms 后会误进编辑态。
            cancelBrowseLongPress()
        }
        return handled
    }

    fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (layout.draggingChild != null) return true

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                layout.panelScrollDownX = event.x
                layout.panelScrollDownY = event.y
                layout.panelScrollLastY = event.y
                layout.panelScrollActive = false
                layout.panelScrollTouchTarget = layout.findTouchTarget(event.x, event.y)
                horizontalPressCancelled = false
                if (!layout.editMode) {
                    return false
                }
                val child = layout.panelScrollTouchTarget
                if (child != null) {
                    val localX = event.x - child.left - child.translationX
                    val localY = event.y - child.top - child.translationY
                    if (!child.isTouchOnChrome(localX, localY)) {
                        scheduleWidgetDragLongPress(child, event.x, event.y, event.downTime)
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (layout.editMode) {
                    if (layout.pendingDragChild != null && layout.draggingChild == null) {
                        val dx = event.x - layout.pendingDragDownX
                        val dy = event.y - layout.pendingDragDownY
                        if (dx * dx + dy * dy > layout.touchSlop * layout.touchSlop) {
                            cancelPendingDrag()
                        }
                    }
                    if (maybeStartPanelScroll(event)) {
                        return true
                    }
                    return layout.draggingChild != null
                }
                // 横向越过 slop：这次按压已经变成横向翻页/横向滚动，先给按下的卡片补一次取消，
                // 再让纵向判定照常走（两者方向互斥，不会同时成立）。
                maybeCancelPressedContentForHorizontalSwipe(event)
                if (maybeStartPanelScroll(event)) {
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPendingDrag()
                layout.panelScrollTouchTarget = null
                horizontalPressCancelled = false
                if (layout.panelScrollActive) {
                    stopPanelScroll()
                    return true
                }
            }
        }
        return layout.draggingChild != null || layout.panelScrollActive
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // 上一段手势若丢了 UP/CANCEL，draggingChild / dragTouchOffsetX/Y 会残留；
            // 不先清，下面的 MOVE 会用旧锚点反算 translation（卡片瞬移到手指下）。
            clearStaleDragStateOnDown()
        }
        if (layout.panelScrollActive && layout.draggingChild == null) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> return dispatchPanelNestedScroll(event)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopPanelScroll()
                    return true
                }
            }
        }

        if (layout.draggingChild != null) {
            val child = layout.draggingChild!!
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    lastDragPointerX = event.x
                    lastDragPointerY = event.y
                    val left = event.x - layout.dragTouchOffsetX
                    val top = event.y - layout.dragTouchOffsetY
                    child.translationX = left - child.left
                    child.translationY = top - child.top
                    val oldStackTarget = layout.dragStackTargetId
                    val stackTargetId = layout.findBestStackTargetId(child)
                    layout.updateDragStackTargetHighlight(stackTargetId)
                    if (stackTargetId != null && stackTargetId != oldStackTarget) {
                        child.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    val oldHoverX = layout.hoverCellX
                    val oldHoverY = layout.hoverCellY
                    WidgetCanvasLayoutGeometry.updateHoverCell(layout, event.x, event.y)
                    val hoverChanged =
                        oldHoverX != layout.hoverCellX || oldHoverY != layout.hoverCellY
                    if (stackTargetId != null) {
                        cancelPendingReorder()
                    } else if (hoverChanged || oldStackTarget != null) {
                        // 命中叠放时预览被取消；从叠放目标滑出来时即使 hoverCell 没变，
                        // 也要立刻重新调度一次普通换位预览，不能等下一次跨格。
                        if (hoverChanged && oldHoverX >= 0 && oldHoverY >= 0) {
                            child.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        }
                        scheduleDragLiveReorderPreview()
                    }
                    updateEdgeAutoScroll(event.y)
                    layout.invalidate()
                }
                MotionEvent.ACTION_UP -> endDrag(child)
                MotionEvent.ACTION_CANCEL -> cancelDrag(child)
            }
            return true
        }

        if (!layout.editMode) {
            if (handleBlankAreaTouch(event)) return true
        }
        return false
    }

    /** 撤销尚未触发的拖动长按计时器。 */
    fun cancelPendingDrag() {
        cancelPendingReorder()
        stopEdgeAutoScroll()
        layout.pendingDragLongPress?.let { layout.removeCallbacks(it) }
        layout.pendingDragLongPress = null
        layout.pendingDragChild = null
    }

    /** 只取消待触发的换位预览；边缘自动滚动由拖动生命周期单独停止。 */
    private fun cancelPendingReorder() {
        pendingReorderRunnable?.let { layout.removeCallbacks(it) }
        pendingReorderRunnable = null
    }

    private fun stopEdgeAutoScroll() {
        autoScrollRunnable?.let { layout.removeCallbacks(it) }
        autoScrollRunnable = null
    }

    private fun updateEdgeAutoScroll(canvasPointerY: Float) {
        val scrollView = layout.parent as? WidgetPanelNestedScrollView ?: return
        val viewportH = scrollView.height
        if (viewportH <= 0) return
        val density = layout.resources.displayMetrics.density
        val hotZonePx = 48f * density
        val viewportY = canvasPointerY - scrollView.scrollY
        val shouldScrollUp = viewportY < hotZonePx && scrollView.canScrollVertically(-1)
        val shouldScrollDown = viewportY > viewportH - hotZonePx && scrollView.canScrollVertically(1)
        if (!shouldScrollUp && !shouldScrollDown) {
            stopEdgeAutoScroll()
            return
        }
        if (autoScrollRunnable != null) return
        val runnable = object : Runnable {
            override fun run() {
                val dragging = layout.draggingChild ?: run {
                    autoScrollRunnable = null
                    return
                }
                val sv = layout.parent as? WidgetPanelNestedScrollView ?: run {
                    autoScrollRunnable = null
                    return
                }
                val vh = sv.height
                val vpY = lastDragPointerY - sv.scrollY
                val maxStep = (14f * density).toInt().coerceAtLeast(4)
                val dy = when {
                    vpY < hotZonePx && sv.canScrollVertically(-1) -> {
                        val ratio = ((hotZonePx - vpY) / hotZonePx).coerceIn(0.15f, 1f)
                        -(maxStep * ratio).toInt().coerceAtLeast(2)
                    }
                    vpY > vh - hotZonePx && sv.canScrollVertically(1) -> {
                        val ratio = ((vpY - (vh - hotZonePx)) / hotZonePx).coerceIn(0.15f, 1f)
                        (maxStep * ratio).toInt().coerceAtLeast(2)
                    }
                    else -> 0
                }
                if (dy == 0) {
                    autoScrollRunnable = null
                    return
                }
                val prevScrollY = sv.scrollY
                sv.scrollBy(0, dy)
                val actualDelta = sv.scrollY - prevScrollY
                if (actualDelta != 0) {
                    lastDragPointerY += actualDelta
                    val top = lastDragPointerY - layout.dragTouchOffsetY
                    dragging.translationY = top - dragging.top
                    val stackTargetId = layout.findBestStackTargetId(dragging)
                    layout.updateDragStackTargetHighlight(stackTargetId)
                    WidgetCanvasLayoutGeometry.updateHoverCell(layout, lastDragPointerX, lastDragPointerY)
                    if (stackTargetId != null) {
                        cancelPendingReorder()
                    } else {
                        scheduleDragLiveReorderPreview()
                    }
                    layout.invalidate()
                    layout.postDelayed(this, EDGE_AUTO_SCROLL_INTERVAL_MS)
                } else {
                    autoScrollRunnable = null
                }
            }
        }
        autoScrollRunnable = runnable
        layout.postDelayed(runnable, EDGE_AUTO_SCROLL_INTERVAL_MS)
    }

    private fun scheduleDragLiveReorderPreview() {
        cancelPendingReorder()
        val runnable = Runnable {
            pendingReorderRunnable = null
            if (layout.draggingChild != null && layout.dragStackTargetId == null) {
                layout.applyDragLiveReorderPreview()
                layout.invalidate()
            }
        }
        pendingReorderRunnable = runnable
        layout.postDelayed(runnable, LIVE_REORDER_DWELL_MS)
    }

    fun cancelBrowseLongPress() {
        layout.pendingBrowseLongPress?.let { layout.removeCallbacks(it) }
        layout.pendingBrowseLongPress = null
        layout.browseTouchChild = null
        layout.browseTouchTracking = false
        layout.browseLongPressConsumed = false
    }

    fun cancelPendingLongPress() {
        layout.pendingLongPress?.let { layout.removeCallbacks(it) }
        layout.pendingLongPress = null
    }

    /** 撤销尚未触发的全部计时器（页面被摘除、或手势已确认丢失时调用）。 */
    fun cancelPendingTimers() {
        cancelPendingLongPress()
        cancelPendingDrag()
        cancelBrowseLongPress()
        horizontalPressCancelled = false
        layout.panelScrollActive = false
        layout.blankTouchTracking = false
        layout.chromeTouchTarget = null
    }

    fun resetTouchInteractionState() {
        cancelPendingLongPress()
        cancelPendingDrag()
        cancelBrowseLongPress()
        horizontalPressCancelled = false
        layout.blankTouchTracking = false
        layout.chromeTouchTarget = null
        layout.panelScrollActive = false
        layout.panelScrollTouchTarget = null
        stopPanelScroll()
        layout.requestDisallowInterceptAllParents(false)
        layout.resetAllChildrenLiveTranslations()
        layout.dragStartPage = null
        cancelPendingReorder()
        if (layout.draggingChild != null) {
            val child = layout.draggingChild!!
            child.animate().cancel()
            child.scaleX = 1f
            child.scaleY = 1f
            child.alpha = 1f
            child.translationZ = 0f
            child.translationX = 0f
            child.translationY = 0f
            layout.draggingChild = null
            layout.draggingItem = null
            layout.hoverCellX = -1
            layout.hoverCellY = -1
        }
        if (layout.canvasInteractionActive) {
            layout.updateInteractionActive(false)
            layout.post { layout.refreshAllWidgetLayouts() }
        }
        layout.dragTouchOffsetX = 0f
        layout.dragTouchOffsetY = 0f
    }

    private fun scheduleBrowseLongPress(child: WidgetCardContainer, x: Float, y: Float) {
        cancelBrowseLongPress()
        // 点在小组件自己的可交互内容上时，不抢长按：那会把这次点击取消掉
        // （真机表现为「按住稍久一点就点了没反应」）。空白/边框仍保留长按进编辑。
        if (child.shouldReceiveTouchAtPoint(x - child.left - child.translationX, y - child.top - child.translationY)) {
            return
        }
        layout.browseTouchChild = child
        layout.browseTouchDownX = x
        layout.browseTouchDownY = y
        layout.browseTouchTracking = true
        layout.pendingBrowseLongPress = Runnable {
            if (!layout.browseTouchTracking || layout.editMode) return@Runnable
            val target = layout.browseTouchChild ?: return@Runnable
            if (layout.findTouchTarget(layout.browseTouchDownX, layout.browseTouchDownY) !== target) return@Runnable
            val localX = layout.browseTouchDownX - target.left - target.translationX
            val localY = layout.browseTouchDownY - target.top - target.translationY
            if (target.shouldReceiveTouchAtPoint(localX, localY)) {
                cancelBrowseLongPress()
                return@Runnable
            }
            layout.browseLongPressConsumed = true
            layout.browseTouchTracking = false
            val cancel = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            layout.deliverTouchToChild(target, cancel)
            cancel.recycle()
            layout.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            if (!target.performLongPressAction()) {
                layout.onLongPressBlank?.invoke()
            }
        }
        layout.postDelayed(layout.pendingBrowseLongPress!!, layout.longPressTimeout)
    }

    private fun handleBrowseModeTouch(event: MotionEvent): Boolean {
        if (layout.editMode) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 上一次手势若在别的容器里结束，这个标记可能残留；新手势开始先清账。
                layout.browseLongPressConsumed = false
                stackSwipeConsumed = false
                val child = layout.findTouchTarget(event.x, event.y)
                stackSwipeTarget = if (child != null && child.item.isStacked) {
                    val page = layout.canvasPage
                    val count = page?.let { WidgetPanelStackLogic.stackItems(it, child.item.stackId).size } ?: 0
                    if (count > 1) child else null
                } else null
                stackSwipeDownX = event.x
                stackSwipeDownY = event.y
                if (stackSwipeTarget != null) {
                    layout.requestDisallowInterceptAllParents(true)
                }
                if (child != null) {
                    scheduleBrowseLongPress(child, event.x, event.y)
                } else {
                    cancelBrowseLongPress()
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val target = stackSwipeTarget
                if (target != null && !stackSwipeConsumed) {
                    val dx = event.x - stackSwipeDownX
                    val dy = event.y - stackSwipeDownY
                    val density = layout.resources.displayMetrics.density
                    val thresholdPx = 18f * density
                    if (abs(dx) >= thresholdPx && abs(dx) > abs(dy) * 1.25f) {
                        val localX = stackSwipeDownX - target.left - target.translationX
                        val localY = stackSwipeDownY - target.top - target.translationY
                        if (target.canContentScrollAtPoint(localX, localY, HORIZONTAL_AXIS, dx)) {
                            stackSwipeTarget = null
                            // 保持禁止父级拦截，直到本次手势 UP/CANCEL；否则外层 RecyclerView 会在下一帧抢走滑条拖动。
                            return false
                        }
                        cancelBrowseLongPress()
                        stackSwipeConsumed = true
                        layout.cycleStack(target.item.stackId, if (dx < 0f) 1 else -1)
                        val cancel = MotionEvent.obtain(event)
                        cancel.action = MotionEvent.ACTION_CANCEL
                        layout.superDispatchTouchEvent(cancel)
                        cancel.recycle()
                        return true
                    }
                    if (abs(dy) >= 12f * density && abs(dy) > abs(dx)) {
                        stackSwipeTarget = null
                        layout.requestDisallowInterceptAllParents(false)
                    }
                }
                if (!layout.browseTouchTracking) return false
                val dx = event.x - layout.browseTouchDownX
                val dy = event.y - layout.browseTouchDownY
                if (dx * dx + dy * dy > layout.touchSlop * layout.touchSlop) {
                    cancelBrowseLongPress()
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (stackSwipeTarget != null) {
                    stackSwipeTarget = null
                    layout.requestDisallowInterceptAllParents(false)
                }
                if (stackSwipeConsumed) {
                    stackSwipeConsumed = false
                    cancelBrowseLongPress()
                    return true
                }
                if (layout.browseLongPressConsumed) {
                    layout.browseLongPressConsumed = false
                    cancelBrowseLongPress()
                    return true
                }
                cancelBrowseLongPress()
                return false
            }
        }
        return false
    }

    private fun stopPanelScroll() {
        if (layout.panelScrollActive || layout.nestedScrollChildHelper.hasNestedScrollingParent(ViewCompat.TYPE_TOUCH)) {
            layout.nestedScrollChildHelper.stopNestedScroll(ViewCompat.TYPE_TOUCH)
        }
        layout.panelScrollActive = false
    }

    private fun dispatchPanelNestedScroll(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dy = (layout.panelScrollLastY - event.y).toInt()
                layout.panelScrollLastY = event.y
                if (dy == 0) return layout.panelScrollActive
                val consumed = IntArray(2)
                layout.nestedScrollChildHelper.dispatchNestedPreScroll(
                    0,
                    dy,
                    consumed,
                    null,
                    ViewCompat.TYPE_TOUCH,
                )
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                stopPanelScroll()
                return layout.panelScrollActive
            }
        }
        return false
    }

    private fun maybeStartPanelScroll(event: MotionEvent): Boolean {
        val dx = event.x - layout.panelScrollDownX
        val dy = event.y - layout.panelScrollDownY
        val isOverWidget = layout.panelScrollTouchTarget != null
        val slop = if (isOverWidget) layout.touchSlop * 2.2f else layout.touchSlop.toFloat()
        if (dx * dx + dy * dy <= slop * slop) return false
        if (abs(dy) <= abs(dx)) return false
        if (shouldDeferPanelScrollToWidget(dy)) return false
        cancelPendingDrag()
        cancelPendingLongPress()
        cancelBrowseLongPress()
        layout.blankTouchTracking = false
        if (!layout.panelScrollActive) {
            val started = layout.nestedScrollChildHelper.startNestedScroll(
                ViewCompat.SCROLL_AXIS_VERTICAL,
                ViewCompat.TYPE_TOUCH,
            )
            layout.panelScrollActive = started
        }
        return layout.panelScrollActive
    }

    /**
     * 横向越过 slop 的那一刻，取消掉「被按下的卡片」内部正在进行的按压。
     *
     * 横向手势一旦越过 slop，这次按压就已经变成拖动/翻页。外层翻页容器拦截时会顺手给子级发
     * cancel，但画布作为子级的父容器在 `onInterceptTouchEvent` 里更早看到同一批 MOVE；
     * 而外层让位（`WidgetPopupView` 里的 `yieldedToWidget`）或翻页容器没接手的路径上，
     * 整段手势根本没有 cancel —— 卡片里 `detectTapGestures` 的长按计时器会一路跑到超时，
     * 表现为「横向滑一下却误触长按」（热点资讯卡片会直接弹出浮窗）。
     *
     * 判定条件与翻页容器一致（横向位移超 slop 且大于纵向位移）；按压点上的内容自己还能
     * 横向滚时让位给它，不发 cancel（否则会把内层分页/横向列表的拖动一起打断）；
     * 每个手势只补一次，不会每次 MOVE 都发。
     */
    private fun maybeCancelPressedContentForHorizontalSwipe(event: MotionEvent) {
        if (horizontalPressCancelled) return
        val dx = event.x - layout.panelScrollDownX
        val dy = event.y - layout.panelScrollDownY
        if (abs(dx) <= layout.touchSlop) return
        if (abs(dx) <= abs(dy)) return
        horizontalPressCancelled = true
        cancelBrowseLongPress()
        val target = layout.panelScrollTouchTarget
        if (target == null) {
            return
        }
        val localX = layout.panelScrollDownX - target.left - target.translationX
        val localY = layout.panelScrollDownY - target.top - target.translationY
        if (target.isTouchOnChrome(localX, localY)) {
            return
        }
        // 按压点上的内容自己还能横向滚（组件内分页 / 小组件横向列表）时，这次手势归它，
        // 面板不发取消——否则会把内层正在进行的横向拖动一起打断。
        if (target.canContentScrollAtPoint(localX, localY, HORIZONTAL_AXIS, dx)) {
            return
        }
        target.cancelPressedContent()
    }

    private fun handleEditModePanelTouch(event: MotionEvent): Boolean {
        if (layout.draggingChild != null) {
            return onTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 新手势起点：先清上一段手势可能留下的拖动锚点，再挂本次的长按。
                clearStaleDragStateOnDown()
                layout.panelScrollDownX = event.x
                layout.panelScrollDownY = event.y
                layout.panelScrollLastY = event.y
                layout.panelScrollActive = false
                layout.panelScrollTouchTarget = layout.findTouchTarget(event.x, event.y)
                val child = layout.panelScrollTouchTarget
                if (child != null) {
                    val localX = event.x - child.left - child.translationX
                    val localY = event.y - child.top - child.translationY
                    if (!child.isTouchOnChrome(localX, localY)) {
                        scheduleWidgetDragLongPress(child, event.x, event.y, event.downTime)
                    }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (maybeStartPanelScroll(event)) {
                    return dispatchPanelNestedScroll(event)
                }
                if (layout.pendingDragChild != null) {
                    val dx = event.x - layout.pendingDragDownX
                    val dy = event.y - layout.pendingDragDownY
                    if (dx * dx + dy * dy > layout.touchSlop * layout.touchSlop) {
                        cancelPendingDrag()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPendingDrag()
                layout.panelScrollTouchTarget = null
                stopPanelScroll()
                return true
            }
        }
        return true
    }

    private fun scheduleWidgetDragLongPress(child: WidgetCardContainer, x: Float, y: Float, downTime: Long) {
        cancelPendingDrag()
        layout.pendingDragChild = child
        layout.pendingDragDownX = x
        layout.pendingDragDownY = y
        layout.pendingDragDownTime = downTime
        layout.pendingDragLongPress = Runnable {
            val target = layout.pendingDragChild
            // 计时器可能在手势结束之后才排到：必须确认这还是「arm 时那一次按下」，
            // 且手指仍按着（UP/CANCEL 没到、按压目标没被清），否则一律丢弃。
            val gestureStillAlive = !gestureFinished &&
                layout.panelScrollTouchTarget === child &&
                layout.pendingDragDownTime == gestureDownTime
            if (target !== child || layout.draggingChild != null || !layout.editMode || !gestureStillAlive) {
                cancelPendingDrag()
                return@Runnable
            }
            layout.pendingDragChild = null
            layout.pendingDragLongPress = null
            startDrag(child, x, y)
        }
        layout.postDelayed(layout.pendingDragLongPress!!, EDIT_DRAG_HOLD_MS)
    }

    private fun scheduleBlankLongPress() {
        cancelPendingLongPress()
        layout.pendingLongPress = Runnable {
            if (!layout.blankTouchTracking || layout.editMode) return@Runnable
            if (layout.findTouchTarget(layout.blankTouchDownX, layout.blankTouchDownY) == null) {
                layout.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                layout.onLongPressBlank?.invoke()
            }
            layout.blankTouchTracking = false
        }
        layout.postDelayed(layout.pendingLongPress!!, layout.longPressTimeout)
    }

    private fun handleBlankAreaTouch(event: MotionEvent): Boolean {
        if (layout.editMode) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (layout.findTouchTarget(event.x, event.y) != null) return false
                layout.blankTouchTracking = true
                layout.blankTouchDownX = event.x
                layout.blankTouchDownY = event.y
                scheduleBlankLongPress()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!layout.blankTouchTracking) return false
                val dx = event.x - layout.blankTouchDownX
                val dy = event.y - layout.blankTouchDownY
                if (dx * dx + dy * dy > layout.touchSlop * layout.touchSlop) {
                    cancelPendingLongPress()
                    layout.blankTouchTracking = false
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!layout.blankTouchTracking) return false
                cancelPendingLongPress()
                val tappedBlank = event.actionMasked == MotionEvent.ACTION_UP &&
                    layout.findTouchTarget(event.x, event.y) == null
                layout.blankTouchTracking = false
                if (tappedBlank) {
                    layout.onTapBlank?.invoke()
                }
                return true
            }
        }
        return false
    }

    private fun startDrag(child: WidgetCardContainer, x: Float, y: Float) {
        layout.dragStartPage = layout.canvasPage
        child.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        layout.draggingChild = child
        layout.draggingItem = child.item
        layout.dragTouchOffsetX = x - (child.left + child.translationX)
        layout.dragTouchOffsetY = y - (child.top + child.translationY)
        child.bringToFront()
        child.translationZ = 8f * layout.resources.displayMetrics.density
        child.animate().cancel()
        child.scaleX = 1.05f
        child.scaleY = 1.05f
        child.alpha = 0.88f
        layout.updateInteractionActive(true)
        layout.requestDisallowInterceptAllParents(true)
        WidgetCanvasLayoutGeometry.updateHoverCell(layout, x, y)
        layout.applyDragLiveReorderPreview()
        layout.invalidate()
    }

    private fun endDrag(child: WidgetCardContainer) {
        cancelPendingReorder()
        stopEdgeAutoScroll()
        val initialPage = layout.dragStartPage ?: layout.canvasPage
        val item = layout.draggingItem ?: run {
            child.animate().cancel()
            child.scaleX = 1f
            child.scaleY = 1f
            child.alpha = 1f
            child.translationZ = 0f
            child.translationX = 0f
            child.translationY = 0f
            finishDragCleanup()
            layout.resetAllChildrenLiveTranslations()
            layout.updateInteractionActive(false)
            layout.requestLayout()
            return
        }
        child.animate().cancel()
        layout.updateInteractionActive(false)
        layout.requestDisallowInterceptAllParents(false)

        val stackTargetId = layout.dragStackTargetId
        val hoverX = layout.hoverCellX
        val hoverY = layout.hoverCellY
        layout.updateDragStackTargetHighlight(null)

        val committedPage = when {
            stackTargetId != null && initialPage != null -> {
                val stacked = WidgetPanelStackLogic.stackOnto(
                    page = initialPage,
                    sourceId = item.appWidgetId,
                    targetId = stackTargetId,
                    wholeSourceStack = true,
                )
                if (stacked != initialPage) stacked else null
            }
            initialPage != null && (hoverX != item.x || hoverY != item.y) && hoverX >= 0 && hoverY >= 0 -> {
                val moved = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(initialPage, item, hoverX, hoverY)
                if (moved != initialPage) moved else null
            }
            else -> null
        }

        val finalPage = committedPage ?: initialPage
        val dropDurationMs = 260L
        if (finalPage != null) {
            layout.animateAllChildrenToPage(finalPage, child, dropDurationMs)
        } else {
            layout.resetAllChildrenLiveTranslations()
        }

        val targetItemAfter = committedPage?.items?.firstOrNull { it.appWidgetId == item.appWidgetId } ?: item
        val step = layout.currentGridStepPx
        val targetTransX = if (step > 0) (layout.paddingLeft + targetItemAfter.x * step - child.left).toFloat() else 0f
        val targetTransY = if (step > 0) (layout.paddingTop + targetItemAfter.y * step - child.top).toFloat() else 0f

        layout.dragStartPage = null
        layout.draggingChild = null
        layout.draggingItem = null
        layout.dragTouchOffsetX = 0f
        layout.dragTouchOffsetY = 0f
        layout.hoverCellX = -1
        layout.hoverCellY = -1

        child.animate()
            .translationX(targetTransX)
            .translationY(targetTransY)
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(dropDurationMs)
            .setInterpolator(android.view.animation.PathInterpolator(0.35f, 0f, 0.25f, 1f))
            .withEndAction {
                layout.resetAllChildrenLiveTranslations()
                child.translationZ = 0f
                child.translationX = 0f
                child.translationY = 0f
                if (committedPage != null) {
                    layout.commitPageChange(committedPage)
                } else {
                    layout.requestLayout()
                }
                layout.invalidate()
            }
            .start()
        layout.invalidate()
    }

    /**
     * 手势被取消（ACTION_CANCEL）时回原位：不提交、不保留最后悬停格的预览位置。
     */
    private fun cancelDrag(child: WidgetCardContainer) {
        cancelPendingReorder()
        stopEdgeAutoScroll()
        child.animate().cancel()
        layout.updateInteractionActive(false)
        layout.requestDisallowInterceptAllParents(false)
        layout.updateDragStackTargetHighlight(null)

        val initialPage = layout.dragStartPage
        if (initialPage != null) {
            layout.animateAllChildrenToPage(initialPage, child, 260L)
        } else {
            layout.resetAllChildrenLiveTranslations()
        }

        val step = layout.currentGridStepPx
        val targetTransX = if (step > 0) {
            (layout.paddingLeft + child.item.x * step - child.left).toFloat()
        } else {
            0f
        }
        val targetTransY = if (step > 0) {
            (layout.paddingTop + child.item.y * step - child.top).toFloat()
        } else {
            0f
        }

        layout.dragStartPage = null
        layout.draggingChild = null
        layout.draggingItem = null
        layout.dragTouchOffsetX = 0f
        layout.dragTouchOffsetY = 0f
        layout.hoverCellX = -1
        layout.hoverCellY = -1

        child.animate()
            .translationX(targetTransX)
            .translationY(targetTransY)
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(android.view.animation.PathInterpolator(0.35f, 0f, 0.25f, 1f))
            .withEndAction {
                layout.resetAllChildrenLiveTranslations()
                child.translationZ = 0f
                child.translationX = 0f
                child.translationY = 0f
                layout.requestLayout()
                layout.invalidate()
            }
            .start()
        layout.invalidate()
    }

    /**
     * 拖动收尾：无论正常提交还是空提交，都把拖动目标与拖动锚点清干净。
     *
     * `dragTouchOffsetX/Y` 是「按下点 - 卡片左上角」的旧锚点；只要因为任何路径残留了
     * `draggingChild`，下一次 MOVE 就会用它反算 translation（卡片瞬移到手指下）。
     */
    private fun finishDragCleanup() {
        layout.dragStartPage = null
        cancelPendingReorder()
        stopEdgeAutoScroll()
        layout.draggingChild = null
        layout.draggingItem = null
        layout.dragTouchOffsetX = 0f
        layout.dragTouchOffsetY = 0f
        layout.hoverCellX = -1
        layout.hoverCellY = -1
        layout.requestDisallowInterceptAllParents(false)
        layout.invalidate()
    }

    /**
     * 新一段手势的 DOWN 到达画布时，先清掉上一段手势可能残留的拖动状态。
     *
     * 正常路径由 [endDrag] / [cancelPendingDrag] 收尾；这里兜底「UP/CANCEL 根本没送达」的情况：
     * 残留的 `draggingChild` 会让这次 DOWN 直接进 [onTouchEvent]，MOVE 再用旧
     * [WidgetCanvasLayout.dragTouchOffsetX] 反算 translation —— 卡片瞬移到手指下。
     */
    private fun clearStaleDragStateOnDown() {
        val staleChild = layout.draggingChild
        if (staleChild != null) {
            staleChild.animate().cancel()
            staleChild.scaleX = 1f
            staleChild.scaleY = 1f
            staleChild.alpha = 1f
            staleChild.translationZ = 0f
            staleChild.translationX = 0f
            staleChild.translationY = 0f
        }
        layout.draggingChild = null
        layout.draggingItem = null
        layout.dragTouchOffsetX = 0f
        layout.dragTouchOffsetY = 0f
        layout.dragStartPage = null
        cancelPendingReorder()
        stopEdgeAutoScroll()
        layout.hoverCellX = -1
        layout.hoverCellY = -1
        if (staleChild != null) {
            layout.requestDisallowInterceptAllParents(false)
            layout.updateInteractionActive(false)
            layout.resetAllChildrenLiveTranslations()
            layout.requestLayout()
        }
    }

    private fun shouldDelegateWidgetBodyTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val child = layout.findTouchTarget(event.x, event.y) ?: return false
                val localX = event.x - child.left - child.translationX
                val localY = event.y - child.top - child.translationY
                if (child.isTouchOnChrome(localX, localY)) return false
                if (!child.shouldReceiveTouchAtPoint(localX, localY)) return false
                layout.panelScrollTouchTarget = child
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val delegated = layout.panelScrollTouchTarget != null
                layout.panelScrollTouchTarget = null
                return delegated
            }
            else -> return layout.panelScrollTouchTarget != null
        }
    }

    private fun shouldDeferPanelScrollToWidget(dy: Float): Boolean {
        val target = layout.panelScrollTouchTarget ?: return false
        val localX = layout.panelScrollDownX - target.left - target.translationX
        val localY = layout.panelScrollDownY - target.top - target.translationY
        if (target.isTouchOnChrome(localX, localY)) return false
        // 只要小组件里这一方向还能滚，就一直让位；不再用「拖过 N 倍 slop 就收回」的
        // 距离窗口（那会导致滑两下就变成面板滚动）。
        return target.canContentScrollAtPoint(localX, localY, 0, dy)
    }

    private companion object {
        /** [WidgetCardContainer.canContentScrollAtPoint] 的轴参数：0 = 纵向，非 0 = 横向。 */
        const val HORIZONTAL_AXIS = 1
        /** 拖动停留超过该时长才触发普通让位预览，避免拖向目标卡片准备叠放时对方瞬间逃跑。 */
        const val LIVE_REORDER_DWELL_MS = 80L
        const val EDGE_AUTO_SCROLL_INTERVAL_MS = 16L
        /** 编辑态下铅笔按钮短按判定上限，避免长按接近阈值松手时误开配置页。 */
        const val EDIT_TAP_MAX_MS = 280L
        /** 编辑态下长按拖动触发时长（略快于系统默认 400~500ms，手感更跟手）。 */
        const val EDIT_DRAG_HOLD_MS = 300L
    }
}
