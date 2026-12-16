package com.slideindex.app.overlay

import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import com.slideindex.app.launcher.QuickLauncherGridLogic
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemType

internal class QuickLauncherPanelManagementHandler(
    private val controller: QuickLauncherPanelController,
    private val host: QuickLauncherPanelController.Host,
    private val toolbar: QuickLauncherPanelToolbar
) {
    private var dragFromIndex = -1
    private var dragTargetIndex = -1
    private var dragFromGlobal = -1
    private var dragToGlobal = -1
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragCurrentX = 0f
    private var dragCurrentY = 0f
    private var managementTouchActive = false

    private var pendingDragCellIndex = -1
    private var pendingDragGlobal = -1
    private var pendingDragStartX = 0f
    private var pendingDragStartY = 0f
    private var dragLongPressRunnable: Runnable? = null

    private var hoverCandidateGlobal = -1
    private var hoverAnchorX = 0f
    private var hoverAnchorY = 0f
    private var mergeTargetGlobal = -1
    private var mergeDwellStartMs = 0L
    private var mergeDwellDurationMs = FOLDER_CREATE_DWELL_MS
    private var hoverDwellRunnable: Runnable? = null

    private var pendingReorderSlot = -1
    private var reorderDelayRunnable: Runnable? = null
    private var lastDragPageOffset = -1

    internal fun cancelPendingDrag() {
        dragLongPressRunnable?.let { host.removeCallbacks(it) }
        dragLongPressRunnable = null
        pendingDragCellIndex = -1
        pendingDragGlobal = -1
    }

    private fun cancelPendingReorder() {
        reorderDelayRunnable?.let { host.removeCallbacks(it) }
        reorderDelayRunnable = null
        pendingReorderSlot = -1
    }

    private fun cancelHoverDwell() {
        hoverDwellRunnable?.let { host.removeCallbacks(it) }
        hoverDwellRunnable = null
        val hadVisual = hoverCandidateGlobal >= 0 || mergeTargetGlobal >= 0
        hoverCandidateGlobal = -1
        mergeDwellStartMs = 0L
        if (mergeTargetGlobal >= 0) {
            mergeTargetGlobal = -1
        }
        if (hadVisual) {
            host.invalidate()
        }
    }

    fun reset() {
        cancelPendingDrag()
        cancelPendingReorder()
        cancelHoverDwell()
        dragFromIndex = -1
        dragTargetIndex = -1
        dragFromGlobal = -1
        dragToGlobal = -1
        lastDragPageOffset = -1
        managementTouchActive = false
    }

    fun onEditModeDisabled() {
        cancelPendingDrag()
        cancelPendingReorder()
        cancelHoverDwell()
        dragFromIndex = -1
        dragTargetIndex = -1
        dragFromGlobal = -1
        dragToGlobal = -1
        lastDragPageOffset = -1
    }

    fun handleManagementTouch(
        event: MotionEvent,
        localX: Float,
        localY: Float,
        panelRect: RectF,
        cellBounds: List<Pair<Any, RectF>>,
        tapGesture: Boolean = false,
        toolbarCommitAllowed: Boolean = true
    ): Boolean {
        if (toolbar.panelMenuShowing) {
            if (toolbar.handleMenuTouch(localX, localY, event.actionMasked)) {
                return true
            }
        }
        if (!toolbar.shouldShowToolbar()) return false

        toolbar.layoutToolbar(panelRect)
        val quickCells = cellBounds.mapNotNull { (item, rect) ->
            (item as? QuickLauncherItem)?.let { it to rect }
        }
        toolbar.layoutDeleteBadges(quickCells.map { it.second }, dragFromIndex)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                controller.dragAnimator.cancelSettle()
                val toolbarAction = toolbar.resolveToolbarAction(localX, localY, panelRect)
                toolbar.setArmedToolbarAction(toolbarAction)
                managementTouchActive = toolbar.toolbarContains(localX, localY) ||
                    toolbarAction != null ||
                    (controller.editMode && toolbar.deleteBadgeIndexAt(localX, localY) >= 0) ||
                    (controller.editMode && indexAt(localX, localY, quickCells) >= 0)

                if (toolbarAction == QuickLauncherPanelToolbar.ToolbarAction.SWITCH) {
                    toolbar.onCapsuleDown(localX, localY)
                    cancelPendingDrag()
                    cancelHoverDwell()
                    return true
                }

                if (toolbarAction != null) {
                    cancelPendingDrag()
                    cancelHoverDwell()
                    return true
                }

                if (controller.editMode) {
                    val badgeIndex = toolbar.deleteBadgeIndexAt(localX, localY)
                    if (badgeIndex >= 0) {
                        cancelPendingDrag()
                        cancelHoverDwell()
                        return true
                    }

                    val cellIndex = indexAt(localX, localY, quickCells)
                    if (cellIndex >= 0) {
                        cancelPendingDrag()
                        cancelHoverDwell()
                        val globalIdx = controller.itemPageOffset + cellIndex
                        pendingDragCellIndex = cellIndex
                        pendingDragGlobal = globalIdx
                        pendingDragStartX = localX
                        pendingDragStartY = localY
                        val runnable = Runnable {
                            if (pendingDragCellIndex == cellIndex) {
                                dragFromGlobal = pendingDragGlobal
                                dragToGlobal = dragFromGlobal
                                dragFromIndex = pendingDragCellIndex
                                dragTargetIndex = pendingDragCellIndex
                                dragStartX = pendingDragStartX
                                dragStartY = pendingDragStartY
                                dragCurrentX = pendingDragStartX
                                dragCurrentY = pendingDragStartY
                                hoverAnchorX = pendingDragStartX
                                hoverAnchorY = pendingDragStartY
                                hoverCandidateGlobal = -1
                                mergeTargetGlobal = -1
                                mergeDwellStartMs = 0L
                                lastDragPageOffset = controller.itemPageOffset
                                controller.dragAnimator.onDragStarted()
                                host.hapticTick()
                                host.onEditDragBegan()
                                host.invalidate()
                            }
                        }
                        dragLongPressRunnable = runnable
                        host.postDelayed(runnable, 180L)
                        return true
                    }
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragFromGlobal >= 0) {
                    dragCurrentX = localX
                    dragCurrentY = localY
                    host.onEditDragMove(localX, localY, panelRect)
                    handleActiveDragMove(localX, localY, panelRect, quickCells)
                    host.invalidate()
                    return true
                }
                if (pendingDragCellIndex >= 0) {
                    val dx = localX - pendingDragStartX
                    val dy = localY - pendingDragStartY
                    val slop = host.dp(10f)
                    if (dx * dx + dy * dy > slop * slop) {
                        cancelPendingDrag()
                        cancelHoverDwell()
                        managementTouchActive = false
                    }
                }
                if (toolbar.armedToolbarAction == QuickLauncherPanelToolbar.ToolbarAction.SWITCH) {
                    if (toolbar.onCapsuleMove(localX, localY)) {
                        host.invalidate()
                        return true
                    }
                }
                if (toolbar.toolbarContains(localX, localY) || toolbar.armedToolbarAction != null) {
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPendingDrag()
                if (toolbar.armedToolbarAction == QuickLauncherPanelToolbar.ToolbarAction.SWITCH) {
                    toolbar.onCapsuleUp()
                    toolbar.setArmedToolbarAction(null)
                    managementTouchActive = false
                    host.invalidate()
                    return true
                }
                var handled = false
                if (toolbar.commitToolbarAtRelease(
                        localX = localX,
                        localY = localY,
                        panelRect = panelRect,
                        tapGesture = tapGesture,
                        toolbarCommitAllowed = toolbarCommitAllowed,
                        allowSlideRelease = false
                    )
                ) {
                    handled = true
                    managementTouchActive = false
                    host.invalidate()
                }

                if (controller.editMode) {
                    val badgeIndex = toolbar.deleteBadgeIndexAt(localX, localY)
                    if (badgeIndex >= 0) {
                        controller.removeItemAt(badgeIndex)
                        handled = true
                    } else if (dragFromGlobal >= 0) {
                        if (mergeTargetGlobal >= 0 && mergeTargetGlobal != dragFromGlobal) {
                            controller.dragAnimator.reset()
                            controller.mergeItemsGlobal(dragFromGlobal, mergeTargetGlobal)
                            handled = true
                        } else {
                            val itemsBefore = controller.workingItems()
                            val itemCount = itemsBefore.size
                            val draggedItem = itemsBefore.getOrNull(dragFromGlobal)
                            val insertIndex = QuickLauncherGridLogic.dragInsertIndex(
                                dragSlotGlobal = dragToGlobal,
                                itemCount = itemCount
                            )
                            val finalGlobal = if (insertIndex in 0 until itemCount) insertIndex else dragFromGlobal
                            if (insertIndex in 0..itemCount && dragFromGlobal != insertIndex) {
                                controller.dragAnimator.onItemsMoved(dragFromGlobal, insertIndex)
                                controller.moveItemGlobal(dragFromGlobal, insertIndex)
                                handled = true
                            }
                            if (draggedItem != null &&
                                kotlin.math.abs(host.currentPageDragOffset()) <= host.dp(1f)
                            ) {
                                val pageSize = host.quickLauncherPageSize().coerceAtLeast(1)
                                controller.dragAnimator.startSettle(
                                    item = draggedItem,
                                    fromX = dragCurrentX,
                                    fromY = dragCurrentY,
                                    targetGlobalIndex = finalGlobal,
                                    targetPageIndex = finalGlobal / pageSize
                                )
                            }
                        }
                    } else if (tapGesture) {
                        val cellIndex = indexAt(localX, localY, quickCells)
                        if (cellIndex >= 0) {
                            val globalIdx = controller.itemPageOffset + cellIndex
                            val item = controller.workingItems().getOrNull(globalIdx)
                            if (item?.type == QuickLauncherItemType.FOLDER) {
                                host.onFolderOpen(globalIdx)
                                handled = true
                            }
                        }
                    }
                }
                cancelPendingReorder()
                cancelHoverDwell()
                dragFromIndex = -1
                dragTargetIndex = -1
                dragFromGlobal = -1
                dragToGlobal = -1
                lastDragPageOffset = -1
                managementTouchActive = false
                if (handled) host.invalidate()
                return handled
            }
        }
        return false
    }

    private fun handleActiveDragMove(
        localX: Float,
        localY: Float,
        panelRect: RectF,
        quickCells: List<Pair<QuickLauncherItem, RectF>>
    ) {
        if (dragFromGlobal < 0) return
        if (controller.itemPageOffset != lastDragPageOffset || host.isInEditAutoPageZone(localX, panelRect)) {
            lastDragPageOffset = controller.itemPageOffset
            cancelPendingReorder()
            cancelHoverDwell()
            return
        }

        val slotGlobal = resolveSlotGlobal(localX, localY, panelRect, quickCells)
        if (slotGlobal < 0) {
            cancelPendingReorder()
            cancelHoverDwell()
            return
        }

        val items = controller.workingItems()
        val draggedItem = items.getOrNull(dragFromGlobal)
        if (draggedItem == null || draggedItem.type == QuickLauncherItemType.FOLDER) {
            cancelPendingReorder()
            cancelHoverDwell()
            commitReorderTarget(slotGlobal)
            return
        }

        val displayedOrig = displayedOrigAt(slotGlobal, items.size)
        val targetItem = if (displayedOrig >= 0 && displayedOrig != dragFromGlobal) {
            items.getOrNull(displayedOrig)
        } else {
            null
        }

        if (targetItem == null) {
            cancelPendingReorder()
            cancelHoverDwell()
            commitReorderTarget(slotGlobal)
            return
        }

        val metrics = host.editDragSlotMetrics(slotGlobal, panelRect)
        val inMergeCore = if (metrics != null) {
            val radius = (metrics.iconSize * MERGE_CORE_RADIUS_RATIO).coerceAtLeast(host.dp(18f))
            val dx = localX - metrics.iconCenterX
            val dy = localY - metrics.iconCenterY
            dx * dx + dy * dy <= radius * radius
        } else {
            false
        }

        if (inMergeCore) {
            cancelPendingReorder()
            startOrContinueMergeDwell(
                candidateOrig = displayedOrig,
                isExistingFolder = targetItem.type == QuickLauncherItemType.FOLDER,
                localX = localX,
                localY = localY
            )
            return
        }

        // 在格子外缘/缝隙：若刚从该目标中心区滑出，立刻取消合并并让位；否则短延迟后让位，避免入口边缘误让位。
        if (hoverCandidateGlobal == displayedOrig || mergeTargetGlobal == displayedOrig) {
            cancelPendingReorder()
            cancelHoverDwell()
            commitReorderTarget(slotGlobal)
            return
        }

        if (slotGlobal != dragToGlobal && pendingReorderSlot != slotGlobal) {
            cancelHoverDwell()
            cancelPendingReorder()
            pendingReorderSlot = slotGlobal
            val scheduledSlot = slotGlobal
            val runnable = Runnable {
                if (dragFromGlobal >= 0 && pendingReorderSlot == scheduledSlot) {
                    pendingReorderSlot = -1
                    commitReorderTarget(scheduledSlot)
                    host.invalidate()
                }
            }
            reorderDelayRunnable = runnable
            host.postDelayed(runnable, EDGE_REORDER_DEFER_MS)
        }
    }

    private fun startOrContinueMergeDwell(
        candidateOrig: Int,
        isExistingFolder: Boolean,
        localX: Float,
        localY: Float
    ) {
        if (mergeTargetGlobal == candidateOrig) return
        val deadzone = host.dp(14f)
        val dx = localX - hoverAnchorX
        val dy = localY - hoverAnchorY
        val movedOutOfDeadzone = (dx * dx + dy * dy) > (deadzone * deadzone)

        if (candidateOrig != hoverCandidateGlobal || movedOutOfDeadzone) {
            hoverDwellRunnable?.let { host.removeCallbacks(it) }
            hoverDwellRunnable = null
            hoverCandidateGlobal = candidateOrig
            hoverAnchorX = localX
            hoverAnchorY = localY
            mergeTargetGlobal = -1
            mergeDwellDurationMs = if (isExistingFolder) FOLDER_INTO_DWELL_MS else FOLDER_CREATE_DWELL_MS
            mergeDwellStartMs = SystemClock.uptimeMillis()

            val candidate = candidateOrig
            val runnable = Runnable {
                if (dragFromGlobal >= 0 && hoverCandidateGlobal == candidate) {
                    mergeTargetGlobal = candidate
                    host.hapticTick()
                    host.invalidate()
                }
            }
            hoverDwellRunnable = runnable
            host.postDelayed(runnable, mergeDwellDurationMs)
        }
    }

    private fun displayedOrigAt(slotGlobal: Int, itemCount: Int): Int {
        if (slotGlobal < 0 || itemCount <= 0) return -1
        val mapping = QuickLauncherGridLogic.displayMapping(
            itemCount = itemCount,
            dragFrom = dragFromGlobal,
            dragSlotGlobal = dragToGlobal,
            mappingSize = slotGlobal + 1,
            mergeTargetGlobal = mergeTargetGlobal
        )
        return mapping.getOrNull(slotGlobal) ?: -1
    }

    private fun commitReorderTarget(slotGlobal: Int) {
        if (dragToGlobal != slotGlobal) {
            dragToGlobal = slotGlobal
            syncPageLocalDragTarget()
        }
    }

    private fun resolveSlotGlobal(
        localX: Float,
        localY: Float,
        panelRect: RectF,
        quickCells: List<Pair<QuickLauncherItem, RectF>>
    ): Int {
        val globalTarget = host.resolveEditDragTargetGlobal(localX, localY, panelRect)
        if (globalTarget >= 0) return globalTarget
        val localIdx = targetIndexForDrag(localX, localY, quickCells)
        return if (localIdx >= 0) controller.itemPageOffset + localIdx else -1
    }

    fun isDragging(): Boolean = dragFromGlobal >= 0
    fun dragSourceIndex(): Int = dragFromIndex
    fun dragDestinationIndex(): Int = dragTargetIndex
    fun dragSourceGlobal(): Int = dragFromGlobal
    fun dragDestinationGlobal(): Int = dragToGlobal
    fun dragMergeTargetGlobal(): Int = mergeTargetGlobal
    fun dragMergeCandidateGlobal(): Int = hoverCandidateGlobal
    fun dragMergeProgress(): Float {
        if (mergeTargetGlobal >= 0) return 1f
        if (hoverCandidateGlobal < 0 || mergeDwellStartMs <= 0L || mergeDwellDurationMs <= 0L) return 0f
        val elapsed = (SystemClock.uptimeMillis() - mergeDwellStartMs).coerceAtLeast(0L)
        return (elapsed / mergeDwellDurationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun dragSourceOnPage(pageStart: Int, pageSize: Int): Boolean {
        if (dragFromGlobal < 0) return false
        return dragFromGlobal in pageStart until pageStart + pageSize
    }

    fun dragSourceOnCurrentPage(): Boolean {
        val pageSize = host.quickLauncherPageSize().coerceAtLeast(1)
        return dragSourceOnPage(controller.itemPageOffset, pageSize)
    }

    fun dragPointerX(): Float = dragCurrentX
    fun dragPointerY(): Float = dragCurrentY

    fun dragVisualOffsetForPage(pageStart: Int, pageSize: Int): Pair<Float, Float> {
        if (!dragSourceOnPage(pageStart, pageSize)) return 0f to 0f
        return (dragCurrentX - dragStartX) to (dragCurrentY - dragStartY)
    }

    fun dragVisualOffset(index: Int): Pair<Float, Float> {
        if (index != dragFromIndex || dragFromIndex < 0 || !dragSourceOnCurrentPage()) {
            return 0f to 0f
        }
        return (dragCurrentX - dragStartX) to (dragCurrentY - dragStartY)
    }

    fun syncPageLocalDragTarget() {
        val pageSize = host.quickLauncherPageSize().coerceAtLeast(1)
        dragTargetIndex = if (dragToGlobal in controller.itemPageOffset until controller.itemPageOffset + pageSize) {
            dragToGlobal - controller.itemPageOffset
        } else {
            -1
        }
        dragFromIndex = if (dragFromGlobal in controller.itemPageOffset until controller.itemPageOffset + pageSize) {
            dragFromGlobal - controller.itemPageOffset
        } else {
            -1
        }
    }

    private fun updateEditDragTarget(
        localX: Float,
        localY: Float,
        panelRect: RectF,
        quickCells: List<Pair<QuickLauncherItem, RectF>>
    ) {
        if (dragFromGlobal < 0) return
        val globalTarget = host.resolveEditDragTargetGlobal(localX, localY, panelRect)
        if (globalTarget >= 0) {
            dragToGlobal = globalTarget
            syncPageLocalDragTarget()
            return
        }
        dragTargetIndex = targetIndexForDrag(localX, localY, quickCells)
        if (dragTargetIndex >= 0) {
            dragToGlobal = controller.itemPageOffset + dragTargetIndex
            syncPageLocalDragTarget()
        }
    }

    private fun indexAt(
        localX: Float,
        localY: Float,
        cellBounds: List<Pair<QuickLauncherItem, RectF>>
    ): Int {
        cellBounds.forEachIndexed { index, (_, rect) ->
            if (rect.contains(localX, localY)) return index
        }
        return -1
    }

    private fun targetIndexForDrag(
        localX: Float,
        localY: Float,
        cellBounds: List<Pair<QuickLauncherItem, RectF>>
    ): Int {
        if (cellBounds.isEmpty()) return dragFromIndex
        cellBounds.forEachIndexed { index, (_, rect) ->
            if (rect.contains(localX, localY)) return index
        }
        var best = dragFromIndex
        var bestDist = Float.MAX_VALUE
        cellBounds.forEachIndexed { index, (_, rect) ->
            val dx = localX - rect.centerX()
            val dy = localY - rect.centerY()
            val dist = dx * dx + dy * dy
            if (dist < bestDist) {
                bestDist = dist
                best = index
            }
        }
        return best
    }

    companion object {
        private const val MERGE_CORE_RADIUS_RATIO = 0.62f
        private const val FOLDER_CREATE_DWELL_MS = 400L
        private const val FOLDER_INTO_DWELL_MS = 240L
        private const val EDGE_REORDER_DEFER_MS = 85L
    }
}
