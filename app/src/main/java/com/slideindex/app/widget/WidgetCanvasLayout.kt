package com.slideindex.app.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import androidx.core.view.NestedScrollingChildHelper
import androidx.core.view.ViewCompat
import com.slideindex.app.R
import kotlin.math.min
import kotlin.math.roundToInt

class WidgetCanvasLayout(context: Context) : ViewGroup(context) {

  var editMode: Boolean = false
    set(value) {
      if (field == value) return
      field = value
      touchHandler.cancelPendingLongPress()
      touchHandler.cancelPendingDrag()
      touchHandler.cancelBrowseLongPress()
      if (!value) {
        touchHandler.resetTouchInteractionState()
      }
      setWillNotDraw(!value || suppressGridDots)
      refreshEditChrome()
      syncDynamicRowCount()
      invalidate()
    }

  /** 调整布局态下由全屏 [WidgetLayoutGuideView] 负责整屏挖空点阵，画布自身停画旧点阵。 */
  var suppressGridDots: Boolean = false
    set(value) {
      if (field == value) return
      field = value
      setWillNotDraw(!editMode || value)
      invalidate()
    }

  /** 双指缩放过程中的无级预览单元宽度（dp）；null 表示使用页面持久化的几何。 */
  var previewCellWidthDpOverride: Float? = null
    set(value) {
      if (field == value) return
      field = value
      requestLayout()
      invalidate()
    }

  var onLongPressBlank: (() -> Unit)? = null
  var onTapBlank: (() -> Unit)? = null
  var onItemChanged: ((WidgetPanelItem) -> Unit)? = null
  var onPageCommitted: ((WidgetPanelPage) -> Unit)? = null
  var onItemRemoved: ((Int) -> Unit)? = null
  var onConfigureWidget: ((Int) -> Unit)? = null
  var onItemEditRequested: ((WidgetPanelItem) -> Unit)? = null
  var onStackManageRequested: ((stackId: String) -> Unit)? = null
  var onStackRemoveRequested: ((stackId: String, item: WidgetPanelItem, count: Int) -> Unit)? = null
  var onStackHintChanged: ((String?) -> Unit)? = null
  var onAddWidgetRequested: (() -> Unit)? = null
  var onInteractionActiveChange: ((Boolean) -> Unit)? = null
  private val activeStackIndexMap = mutableMapOf<String, Int>()
  private val animatingStackViews = mutableSetOf<Int>()
  private val lastLiveTargetTranslations = mutableMapOf<Int, Pair<Float, Float>>()
  internal var dragStackTargetId: Int? = null

  var pageColumnCount: Int = 4
  var pageRowCount: Int = 26
  var currentGridStepPx: Int = 0
    internal set
  val gridStepPx: Int get() = currentGridStepPx

  /**
   * 应用/快捷方式/动作格子是否显示名称。
   *
   * 卡片是正方形：44dp 图标 + 4dp 间距 + 一行 11sp 名称要 63~64dp，格子更小时名称会被
   * 下一行图标裁掉。关闭后只画图标（名称仍由 [WidgetCardContainer] 提供给无障碍朗读）。
   */
  var appLabelsVisible: Boolean = true
    set(value) {
      if (field == value) return
      field = value
      for (i in 0 until childCount) {
        (getChildAt(i) as? WidgetCardContainer)?.setAppLabelsVisible(value)
      }
    }

  internal var canvasPage: WidgetPanelPage? = null
  internal var dragStartPage: WidgetPanelPage? = null
  internal var canvasHostContext: Context? = null
  val currentPage: WidgetPanelPage? get() = canvasPage

  private val gridDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x55FFFFFF
    style = Paint.Style.FILL
  }
  private val gridDotEditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x99FFFFFF.toInt()
    style = Paint.Style.FILL
  }
  private val dragPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x664CAF50
    style = Paint.Style.FILL
  }
  private val resizePreviewFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x33FFFFFF
    style = Paint.Style.FILL
  }
  private val resizePreviewStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xCCFFFFFF.toInt()
    style = Paint.Style.STROKE
    strokeWidth = 2f * resources.displayMetrics.density
    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
  }
  private val previewRect = RectF()
  private val dragPreviewRect = RectF()
  private val stackBoundsFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x1AFFFFFF
    style = Paint.Style.FILL
  }
  private val stackBoundsStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x66FFFFFF
    style = Paint.Style.STROKE
    strokeWidth = 1.2f * resources.displayMetrics.density
    pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
  }
  private val stackBoundsRect = RectF()

  internal var draggingChild: WidgetCardContainer? = null
  internal var draggingItem: WidgetPanelItem? = null
  internal var dragTouchOffsetX = 0f
  internal var dragTouchOffsetY = 0f
  internal var hoverCellX = -1
  internal var hoverCellY = -1
  internal var canvasInteractionActive = false
  internal var chromeTouchTarget: WidgetCardContainer? = null

  internal val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
  internal val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
  internal var blankTouchTracking = false
  internal var blankTouchDownX = 0f
  internal var blankTouchDownY = 0f
  internal var pendingLongPress: Runnable? = null

  internal var pendingDragChild: WidgetCardContainer? = null
  internal var pendingDragDownX = 0f
  internal var pendingDragDownY = 0f
  /** 排长按时那次按下的 `MotionEvent.downTime`；FIRE 时与当前手势比对，防止跨手势误触发。 */
  internal var pendingDragDownTime = 0L
  internal var pendingDragLongPress: Runnable? = null
  internal var browseTouchChild: WidgetCardContainer? = null
  internal var browseTouchDownX = 0f
  internal var browseTouchDownY = 0f
  internal var browseTouchTracking = false
  internal var browseLongPressConsumed = false
  internal var pendingBrowseLongPress: Runnable? = null

  internal val nestedScrollChildHelper = NestedScrollingChildHelper(this)
  internal var panelScrollLastY = 0f
  internal var panelScrollDownX = 0f
  internal var panelScrollDownY = 0f
  internal var panelScrollActive = false
  internal var panelScrollTouchTarget: WidgetCardContainer? = null

  internal var lastBindKey: BindKey? = null
  private var lastGridStepPx = 0

  private val touchHandler = WidgetCanvasTouchHandler(this)

  init {
    clipChildren = false
    clipToPadding = false
    setWillNotDraw(true)
    isNestedScrollingEnabled = true
    nestedScrollChildHelper.isNestedScrollingEnabled = true
  }

  internal fun superDispatchTouchEvent(event: MotionEvent): Boolean =
    super.dispatchTouchEvent(event)

  fun syncDynamicRowCount() {
    val page = canvasPage ?: return
    val targetRows = maxOf(page.rowCount, page.visibleRowCount).coerceAtLeast(1)
    if (pageRowCount != targetRows) {
      pageRowCount = targetRows
      requestLayout()
      invalidate()
    }
  }

  fun ensureBufferRowsBelow(requiredMaxY: Int) {
    if (!editMode) return
    val minNeededRows = requiredMaxY + EDIT_MODE_BUFFER_ROWS
    if (minNeededRows > pageRowCount) {
      pageRowCount = minNeededRows
      requestLayout()
      invalidate()
    }
  }

  fun bind(page: WidgetPanelPage, hostContext: Context) {
    WidgetPanelProbe.canvasRebind(page.id, page.items.size)
    canvasHostContext = hostContext
    canvasPage = page
    pageColumnCount = page.columnCount
    syncDynamicRowCount()
    lastBindKey = WidgetCanvasLayoutGeometry.bindKeyFor(page)

    removeAllViews()
    for (item in page.items) {
      addWidgetCard(hostContext, item)
    }
    postRefreshAllWidgetLayouts()
    requestLayout()
    invalidate()
  }

  fun bindIfNeeded(page: WidgetPanelPage, hostContext: Context) {
    WidgetCanvasLayoutGeometry.bindIfNeeded(this, page, hostContext)
  }

  fun removeWidgetCard(appWidgetId: Int) {
    val page = canvasPage ?: return
    if (page.items.none { it.appWidgetId == appWidgetId }) return
    canvasPage = WidgetPanelGridLogic.removeItem(page, appWidgetId)
    for (i in childCount - 1 downTo 0) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child.item.appWidgetId == appWidgetId) {
        removeViewAt(i)
        break
      }
    }
    canvasPage?.let { lastBindKey = WidgetCanvasLayoutGeometry.bindKeyFor(it) }
    syncDynamicRowCount()
    requestLayout()
    invalidate()
  }

  fun activeStackIndex(stackId: String): Int {
    val page = canvasPage ?: return 0
    val group = WidgetPanelStackLogic.stackItems(page, stackId)
    if (group.size <= 1) return 0
    return (activeStackIndexMap[stackId] ?: 0).coerceIn(0, group.lastIndex)
  }

  fun setActiveStackIndex(stackId: String, targetIndex: Int): Boolean {
    val page = canvasPage ?: return false
    val group = WidgetPanelStackLogic.stackItems(page, stackId)
    if (group.size <= 1) return false
    val current = (activeStackIndexMap[stackId] ?: 0).coerceIn(0, group.lastIndex)
    val clamped = targetIndex.coerceIn(0, group.lastIndex)
    if (clamped == current) return false
    return switchStackWithAnimation(stackId, group, current, clamped, if (clamped > current) 1 else -1)
  }

  fun cycleStack(stackId: String, delta: Int): Boolean {
    val page = canvasPage ?: return false
    val group = WidgetPanelStackLogic.stackItems(page, stackId)
    if (group.size <= 1) return false
    val current = (activeStackIndexMap[stackId] ?: 0).coerceIn(0, group.lastIndex)
    val next = WidgetPanelStackLogic.nextIndex(
      currentIndex = current,
      delta = delta,
      count = group.size,
      loopDisabled = group.first().stackLoopDisabled,
    )
    if (next == current) return false
    return switchStackWithAnimation(stackId, group, current, next, if (delta >= 0) 1 else -1)
  }

  private fun switchStackWithAnimation(
    stackId: String,
    group: List<WidgetPanelItem>,
    currentIndex: Int,
    nextIndex: Int,
    direction: Int,
  ): Boolean {
    val outgoingView = findChildByWidgetId(group[currentIndex].appWidgetId)
    val incomingView = findChildByWidgetId(group[nextIndex].appWidgetId)
    activeStackIndexMap[stackId] = nextIndex

    if (outgoingView == null || incomingView == null || outgoingView == incomingView) {
      requestLayout()
      invalidate()
      return true
    }

    val slideDist = (outgoingView.width.takeIf { it > 0 } ?: currentGridStepPx.coerceAtLeast(100)) * 0.35f
    val interp = android.view.animation.DecelerateInterpolator()
    val durationMs = 200L

    animatingStackViews.add(outgoingView.item.appWidgetId)
    animatingStackViews.add(incomingView.item.appWidgetId)

    outgoingView.animate().cancel()
    incomingView.animate().cancel()

    incomingView.visibility = View.VISIBLE
    incomingView.setStackIndicator(nextIndex, group.size)
    if (currentGridStepPx > 0) {
      val incomingItem = incomingView.item
      val childW = incomingView.previewLayoutWidthPx(currentGridStepPx)
      val childH = incomingView.previewLayoutHeightPx(currentGridStepPx)
      incomingView.measure(
        MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(childH, MeasureSpec.EXACTLY),
      )
      val left = paddingLeft + incomingItem.x * currentGridStepPx
      val top = paddingTop + incomingItem.y * currentGridStepPx
      incomingView.layout(left, top, left + childW, top + childH)
    }
    incomingView.translationX = direction * slideDist
    incomingView.alpha = 0f
    incomingView.bringToFront()
    incomingView.animate()
      .translationX(0f)
      .alpha(1f)
      .setDuration(durationMs)
      .setInterpolator(interp)
      .withEndAction {
        animatingStackViews.remove(incomingView.item.appWidgetId)
        incomingView.translationX = 0f
        incomingView.alpha = 1f
      }
      .start()

    outgoingView.animate()
      .translationX(-direction * slideDist)
      .alpha(0f)
      .setDuration(durationMs)
      .setInterpolator(interp)
      .withEndAction {
        animatingStackViews.remove(outgoingView.item.appWidgetId)
        outgoingView.translationX = 0f
        outgoingView.alpha = 1f
        val nowActive = activeStackIndexMap[stackId]
        if (nowActive != currentIndex) {
          outgoingView.visibility = View.GONE
          outgoingView.setStackIndicator(0, 1)
        }
      }
      .start()

    invalidate()
    return true
  }

  fun updateDragStackTargetHighlight(targetId: Int?) {
    if (dragStackTargetId == targetId) return
    dragStackTargetId = targetId
    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      child.setStackTargetHighlighted(targetId != null && child.item.appWidgetId == targetId)
    }
    val hint = if (targetId != null) {
      val page = canvasPage
      val target = page?.items?.firstOrNull { it.appWidgetId == targetId }
      if (target != null && page != null) {
        val existingCount = if (target.isStacked) WidgetPanelStackLogic.stackItems(page, target.stackId).size else 0
        if (existingCount > 1) {
          context.getString(R.string.widget_drag_stack_add, existingCount, existingCount + 1)
        } else {
          val targetName = target.label.ifBlank {
            target.componentType.ifBlank { context.getString(R.string.widget_type_component) }
          }
          context.getString(R.string.widget_drag_stack_into, targetName)
        }
      } else null
    } else null
    onStackHintChanged?.invoke(hint)
  }

  internal fun findBestStackTargetId(dragging: WidgetCardContainer): Int? {
    val moving = dragUnitRect(
      item = dragging.item,
      left = dragging.left + dragging.translationX,
      top = dragging.top + dragging.translationY,
    )
    var bestId: Int? = null
    var bestRatio = 0f
    for (i in 0 until childCount) {
      val candidate = getChildAt(i) as? WidgetCardContainer ?: continue
      if (candidate == dragging || candidate.visibility != View.VISIBLE) continue
      if (dragging.item.isStacked && candidate.item.stackId == dragging.item.stackId) continue
      val targetRect = dragUnitRect(
        item = candidate.item,
        left = candidate.left + candidate.translationX,
        top = candidate.top + candidate.translationY,
      )
      val ratio = WidgetPanelStackLogic.computeStackOverlapRatio(moving, targetRect) ?: continue
      if (ratio > bestRatio) {
        bestRatio = ratio
        bestId = candidate.item.appWidgetId
      }
    }
    return bestId
  }

  /**
   * 叠放命中判定用的矩形：堆叠按整组并集包围框，单卡就是自己的格子范围。
   * 不能只拿堆叠当前显示的那张小卡去判定，否则大堆叠很容易被判断成没有叠到。
   */
  private fun dragUnitRect(
    item: WidgetPanelItem,
    left: Float,
    top: Float,
  ): WidgetPanelStackLogic.RectF {
    val step = currentGridStepPx
    val bounds = if (item.isStacked) {
      canvasPage?.let { WidgetPanelStackLogic.stackBounds(it, item.stackId) }
    } else {
      null
    }
    if (bounds == null || step <= 0) {
      return WidgetPanelStackLogic.RectF(
        left = left,
        top = top,
        right = left + item.spanX * step,
        bottom = top + item.spanY * step,
      )
    }
    val unionLeft = left + (bounds.left - item.x) * step
    val unionTop = top + (bounds.top - item.y) * step
    return WidgetPanelStackLogic.RectF(
      left = unionLeft,
      top = unionTop,
      right = unionLeft + bounds.spanX * step,
      bottom = unionTop + bounds.spanY * step,
    )
  }

  fun dissolveStackAndCommit(stackId: String) {
    val page = canvasPage ?: return
    val updated = WidgetPanelStackLogic.dissolveStack(page, stackId)
    if (updated != page) {
      activeStackIndexMap.remove(stackId)
      commitPageChange(updated)
    }
  }

  fun deleteStackAndCommit(stackId: String) {
    val page = canvasPage ?: return
    val updated = WidgetPanelStackLogic.deleteStack(page, stackId)
    if (updated != page) {
      activeStackIndexMap.remove(stackId)
      commitPageChange(updated)
    }
  }

  fun toggleStackLoopAndCommit(stackId: String) {
    val page = canvasPage ?: return
    val group = WidgetPanelStackLogic.stackItems(page, stackId)
    if (group.isEmpty()) return
    val nextDisabled = !group.first().stackLoopDisabled
    val updated = WidgetPanelStackLogic.setStackLoopDisabled(page, stackId, nextDisabled)
    commitPageChange(updated)
  }

  fun ejectStackItemAndCommit(stackId: String, appWidgetId: Int) {
    val page = canvasPage ?: return
    val updated = WidgetPanelStackLogic.ejectFromStack(page, stackId, appWidgetId)
    if (updated != page) {
      val remaining = WidgetPanelStackLogic.stackItems(updated, stackId)
      if (remaining.size <= 1) activeStackIndexMap.remove(stackId)
      else activeStackIndexMap[stackId] = (activeStackIndexMap[stackId] ?: 0).coerceIn(0, remaining.lastIndex)
      commitPageChange(updated)
    }
  }

  fun reorderStackAndCommit(stackId: String, orderedIds: List<Int>) {
    val page = canvasPage ?: return
    val updated = WidgetPanelStackLogic.reorderStack(page, stackId, orderedIds)
    if (updated != page) {
      commitPageChange(updated)
    }
  }

  fun removeStackSingleItemAndCommit(stackId: String, appWidgetId: Int) {
    val page = canvasPage ?: return
    val removedPage = WidgetPanelStackLogic.normalizeSingleItemStacks(
      page.copy(items = page.items.filterNot { it.appWidgetId == appWidgetId }),
    )
    removeWidgetCard(appWidgetId)
    val remaining = WidgetPanelStackLogic.stackItems(removedPage, stackId)
    if (remaining.size <= 1) activeStackIndexMap.remove(stackId)
    else activeStackIndexMap[stackId] = (activeStackIndexMap[stackId] ?: 0).coerceIn(0, remaining.lastIndex)
    commitPageChange(removedPage)
  }

  /** 为 true 时每次创建独立的 AppWidgetHostView，避免画廊预览/编辑器/浮窗互相抢占同一缓存视图。 */
  var isolateHostViews: Boolean = false

  /** 为 true 时彻底跳过 View 树触摸分发（用于画廊/添加页缩略预览，避免阻断父列表上下/左右滚动）。 */
  var previewNoTouch: Boolean = false

  /** 为 true 时作为内嵌只读画布：只放行子图标/小组件点击，不接管滑动、不阻止外层面板滚动/切页。 */
  var embeddedInteractive: Boolean = false

  fun addWidgetCard(hostContext: Context, item: WidgetPanelItem): WidgetCardContainer {
    val hostView = if (item.itemType == ITEM_TYPE_WIDGET) {
      WidgetPopupHost.obtainHostView(hostContext, item.appWidgetId, useCache = !isolateHostViews)
    } else null
    val container = WidgetCardContainer(context, item, hostView).apply {
      onDelete = {
        val current = this.item
        val page = canvasPage
        val stackCount = if (current.isStacked && page != null) {
          WidgetPanelStackLogic.stackItems(page, current.stackId).size
        } else 0
        if (stackCount > 1 && onStackRemoveRequested != null) {
          onStackRemoveRequested?.invoke(current.stackId, current, stackCount)
        } else {
          val widgetId = current.appWidgetId
          removeWidgetCard(widgetId)
          onItemRemoved?.invoke(widgetId)
        }
      }
      onConfigure = { onConfigureWidget?.invoke(item.appWidgetId) }
      onRestoreWidget = { brokenItem ->
        val pkg = brokenItem.packageName
        val cls = brokenItem.className
        if (pkg.isNotBlank() && cls.isNotBlank()) {
          val provider = android.content.ComponentName(pkg, cls)
          com.slideindex.app.service.WidgetPickerTrampoline.startRebindFlow(
            context = hostContext,
            provider = provider,
            onRebound = { newWidgetId ->
              post {
                val page = canvasPage ?: return@post
                val replacedItems = page.items.map { existing ->
                  if (existing.appWidgetId == brokenItem.appWidgetId) {
                    existing.copy(appWidgetId = newWidgetId)
                  } else {
                    existing
                  }
                }
                val updatedPage = page.copy(items = replacedItems)
                WidgetCanvasLayoutGeometry.applyPageItems(this@WidgetCanvasLayout, updatedPage, hostContext)
                commitPageChange(updatedPage)
              }
            },
          )
        }
      }
      onEditItem = { onItemEditRequested?.invoke(this.item) }
      onStackManage = { stackId -> onStackManageRequested?.invoke(stackId) }
      onCycleStack = { if (this.item.isStacked) cycleStack(this.item.stackId, 1) }
      onResize = { spanX, spanY ->
        commitItemChange(this.item.copy(spanX = spanX, spanY = spanY))
      }
      onInteractionActiveChange = { active -> updateInteractionActive(active) }
      setEditMode(editMode)
      layoutParams = LayoutParams(0, 0)
    }
    container.setAppLabelsVisible(appLabelsVisible)
    addView(container)
    container.post { container.updateScalableTargetFromContainer() }
    return container
  }

  fun refreshAllWidgetLayouts() {
    for (i in 0 until childCount) {
      (getChildAt(i) as? WidgetCardContainer)?.refreshWidgetLayout(force = true)
    }
  }

  fun notifyResizePreviewChanged() {
    invalidate()
  }

  fun commitItemChange(item: WidgetPanelItem) {
    val page = canvasPage ?: return
    if (!WidgetPanelGridLogic.isAreaFree(
        page = page,
        x = item.x,
        y = item.y,
        spanX = item.spanX,
        spanY = item.spanY,
        ignoreWidgetId = item.appWidgetId,
        ignoreStackId = item.stackId.takeIf { it.isNotBlank() },
      )
    ) {
      requestLayout()
      return
    }
    val updatedPage = WidgetPanelGridLogic.upsertItem(page, item)
    canvasPage = updatedPage
    lastBindKey = WidgetCanvasLayoutGeometry.bindKeyFor(updatedPage)
    findChildByWidgetId(item.appWidgetId)?.let { child ->
      child.syncItem(item)
      child.refreshWidgetLayout(force = true)
    }
    syncDynamicRowCount()
    requestLayout()
    onPageCommitted?.invoke(updatedPage)
    onItemChanged?.invoke(item)
  }

  fun commitPageChange(updatedPage: WidgetPanelPage) {
    val neededRowCount = updatedPage.items.maxOfOrNull { it.y + it.spanY } ?: updatedPage.rowCount
    val normalizedPage = if (neededRowCount > updatedPage.rowCount) {
      updatedPage.copy(rowCount = neededRowCount)
    } else {
      updatedPage
    }
    canvasPage = normalizedPage
    lastBindKey = WidgetCanvasLayoutGeometry.bindKeyFor(normalizedPage)
    WidgetCanvasLayoutGeometry.syncItemsFromPage(this, normalizedPage)
    syncDynamicRowCount()
    requestLayout()
    invalidate()
    onPageCommitted?.invoke(normalizedPage)
  }

  fun applyDragLiveReorderPreview() {
    val initialPage = dragStartPage ?: return
    val dragging = draggingChild ?: return
    val item = draggingItem ?: return
    val hoverX = hoverCellX
    val hoverY = hoverCellY
    if (hoverX < 0 || hoverY < 0) return

    val previewPage = WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(initialPage, item, hoverX, hoverY)
    val step = currentGridStepPx
    if (step <= 0) return

    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child == dragging) continue
      val targetItem = previewPage.items.find { it.appWidgetId == child.item.appWidgetId } ?: child.item
      val targetLeft = paddingLeft + targetItem.x * step
      val targetTop = paddingTop + targetItem.y * step
      val targetTransX = (targetLeft - child.left).toFloat()
      val targetTransY = (targetTop - child.top).toFloat()
      val prev = lastLiveTargetTranslations[child.item.appWidgetId]
      if (prev != null && kotlin.math.abs(prev.first - targetTransX) < 0.5f && kotlin.math.abs(prev.second - targetTransY) < 0.5f) {
        continue
      }
      lastLiveTargetTranslations[child.item.appWidgetId] = targetTransX to targetTransY

      val distPx = kotlin.math.hypot(
        (targetTransX - child.translationX).toDouble(),
        (targetTransY - child.translationY).toDouble(),
      )
      val adaptiveDuration = (distPx / 2.2).toLong().coerceIn(280L, 480L)
      child.animate().cancel()
      child.animate()
        .translationX(targetTransX)
        .translationY(targetTransY)
        .setDuration(adaptiveDuration)
        .setInterpolator(android.view.animation.PathInterpolator(0.35f, 0f, 0.25f, 1f))
        .start()
    }
  }

  /** 松手时把其余卡片平滑过渡到最终目标页的格位，避免先硬切归零再跳位。 */
  fun animateAllChildrenToPage(
    targetPage: WidgetPanelPage,
    excluded: WidgetCardContainer,
    durationMs: Long,
  ) {
    val step = currentGridStepPx
    if (step <= 0) return
    val interp = android.view.animation.PathInterpolator(0.35f, 0f, 0.25f, 1f)
    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child == excluded) continue
      val targetItem = targetPage.items.find { it.appWidgetId == child.item.appWidgetId } ?: child.item
      val targetTransX = (paddingLeft + targetItem.x * step - child.left).toFloat()
      val targetTransY = (paddingTop + targetItem.y * step - child.top).toFloat()
      child.animate().cancel()
      child.animate()
        .translationX(targetTransX)
        .translationY(targetTransY)
        .setDuration(durationMs)
        .setInterpolator(interp)
        .start()
    }
  }

  fun resetAllChildrenLiveTranslations() {
    lastLiveTargetTranslations.clear()
    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child != draggingChild) {
        child.animate().cancel()
        child.translationX = 0f
        child.translationY = 0f
      }
    }
  }

  internal fun findChildByWidgetId(appWidgetId: Int): WidgetCardContainer? {
    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child.item.appWidgetId == appWidgetId) return child
    }
    return null
  }

  internal fun findTouchTarget(x: Float, y: Float): WidgetCardContainer? {
    for (i in childCount - 1 downTo 0) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child.visibility != View.VISIBLE) continue
      val localX = x - child.left - child.translationX
      val localY = y - child.top - child.translationY
      if (child.isTouchOnChrome(localX, localY)) return child
      val left = child.left + child.translationX
      val top = child.top + child.translationY
      if (x >= left && x <= left + child.width && y >= top && y <= top + child.height) {
        return child
      }
    }
    return null
  }

  internal fun deliverTouchToChild(child: WidgetCardContainer, event: MotionEvent): Boolean {
    val transformed = MotionEvent.obtain(event)
    transformed.offsetLocation(
      -child.left - child.translationX,
      -child.top - child.translationY,
    )
    val handled = child.dispatchTouchEvent(transformed)
    transformed.recycle()
    return handled
  }

  internal fun updateInteractionActive(active: Boolean) {
    if (canvasInteractionActive == active) return
    canvasInteractionActive = active
    onInteractionActiveChange?.invoke(active)
    if (!active && !anyChildPreviewingResize()) {
      postRefreshAllWidgetLayouts()
    }
  }

  /**
   * 排队刷新所有卡片布局。
   *
   * 排出去的 runnable 可能在页面被 RecyclerView 回收/重绑之后才执行；那时卡片都已 detach，
   * 刷新会落到 detached 的宿主视图上（`View.getHandler()` 为 null → NPE）。
   * 真机现象：滑到第 2 页长按（进编辑态会重绑所有页）闪退。
   */
  private fun postRefreshAllWidgetLayouts() {
    post {
      if (!isAttachedToWindow) return@post
      refreshAllWidgetLayouts()
    }
  }

  internal fun anyChildPreviewingResize(): Boolean {
    for (i in 0 until childCount) {
      if ((getChildAt(i) as? WidgetCardContainer)?.isPreviewingResize() == true) return true
    }
    return false
  }

  internal fun requestDisallowInterceptAllParents(disallow: Boolean) {
    if (embeddedInteractive && disallow) return
    var current: android.view.ViewParent? = parent
    while (current != null) {
      current.requestDisallowInterceptTouchEvent(disallow)
      current = current.parent
    }
  }

  private fun refreshEditChrome() {
    for (i in 0 until childCount) {
      (getChildAt(i) as? WidgetCardContainer)?.setEditMode(editMode)
    }
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val widthMode = MeasureSpec.getMode(widthMeasureSpec)
    val widthSize = MeasureSpec.getSize(widthMeasureSpec)
    val heightMode = MeasureSpec.getMode(heightMeasureSpec)
    val heightSize = MeasureSpec.getSize(heightMeasureSpec)

    val innerWidthAvailable = if (widthMode != MeasureSpec.UNSPECIFIED && widthSize > 0) {
      widthSize - paddingLeft - paddingRight
    } else {
      0
    }

    val desiredCellPx = if (embeddedInteractive) {
      // 内嵌到外层面板卡片时填满分配到的卡片宽度，避免旧 cellWidthDp 导致右侧留白/与外层点阵错位。
      0
    } else {
      previewCellWidthDpOverride?.let { smoothDp ->
        (smoothDp * resources.displayMetrics.density).roundToInt()
      } ?: canvasPage?.let { page ->
        val dm = resources.displayMetrics
        val isPortrait = resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
        if (page.hasLayoutPercentOverrides && dm.heightPixels > 0) {
          val resolved = WidgetPanelLayoutMath.resolveMetrics(
            page = page,
            screenWidthDp = dm.widthPixels / dm.density,
            screenHeightDp = dm.heightPixels / dm.density,
            isPortrait = isPortrait,
          )
          (resolved.cellWidthDp * dm.density).roundToInt()
        } else if (page.cellWidthDp > 0) {
          (page.cellWidthDp * dm.density).roundToInt()
        } else 0
      } ?: 0
    }

    // 固定单元宽度只在放不下时按可用宽度收缩，避免最右一列被容器裁掉。
    currentGridStepPx = WidgetGridMetrics.resolveGridStepPx(
      innerWidthPx = innerWidthAvailable,
      columnCount = pageColumnCount,
      desiredCellPx = desiredCellPx,
    )

    val contentW = pageColumnCount * currentGridStepPx
    val contentH = pageRowCount * currentGridStepPx
    val desiredW = paddingLeft + paddingRight + contentW
    val desiredH = paddingTop + paddingBottom + contentH

    val measuredW = when (widthMode) {
      MeasureSpec.EXACTLY -> widthSize
      MeasureSpec.AT_MOST -> min(widthSize, desiredW)
      else -> desiredW
    }
    val measuredH = when (heightMode) {
      MeasureSpec.EXACTLY -> heightSize
      MeasureSpec.AT_MOST -> min(heightSize, desiredH)
      else -> desiredH
    }
    setMeasuredDimension(measuredW, measuredH)

    val visibleRowLimit = maxOf(canvasPage?.rowCount ?: pageRowCount, canvasPage?.visibleRowCount ?: 1)
    val page = canvasPage
    // 对齐 12.7：同一 stackId 只渲染当前激活那一张并下发指示点计数，其余同槽项设为 GONE。
    val stackGroups = page?.items
      ?.filter { it.isStacked }
      ?.groupBy { it.stackId }
      ?.mapValues { (_, list) ->
        list.sortedWith(compareBy<WidgetPanelItem> { it.stackOrder }.thenBy { it.appWidgetId })
      }
      .orEmpty()
    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      val inGrid = WidgetPanelLayoutMath.isItemVisibleInGrid(
        item = child.item,
        columnCount = pageColumnCount,
        rowCount = visibleRowLimit,
      )
      val stackGroup = if (child.item.isStacked) stackGroups[child.item.stackId] else null
      val visible = if (!inGrid) {
        false
      } else if (stackGroup != null && stackGroup.size > 1) {
        val activeIdx = (activeStackIndexMap[child.item.stackId] ?: 0).coerceIn(0, stackGroup.lastIndex)
        activeStackIndexMap[child.item.stackId] = activeIdx
        val isActive = stackGroup[activeIdx].appWidgetId == child.item.appWidgetId
        if (isActive) {
          child.setStackIndicator(activeIdx, stackGroup.size)
        } else {
          child.setStackIndicator(0, 1)
        }
        isActive
      } else {
        child.setStackIndicator(0, 1)
        true
      }
      child.visibility = if (visible || child.item.appWidgetId in animatingStackViews) View.VISIBLE else View.GONE
      if (!visible && child.item.appWidgetId !in animatingStackViews) continue
      val childW = child.previewLayoutWidthPx(currentGridStepPx)
      val childH = child.previewLayoutHeightPx(currentGridStepPx)
      child.measure(
        MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(childH, MeasureSpec.EXACTLY),
      )
    }
  }

  override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (child == draggingChild || child.visibility == View.GONE) continue
      val item = child.item
      val left = paddingLeft + item.x * currentGridStepPx
      val top = paddingTop + item.y * currentGridStepPx
      child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
    }
    if (currentGridStepPx != lastGridStepPx) {
      lastGridStepPx = currentGridStepPx
      if (!canvasInteractionActive && !browseTouchTracking) {
        postRefreshAllWidgetLayouts()
      }
    }
  }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean = when {
    previewNoTouch -> false
    embeddedInteractive -> superDispatchTouchEvent(event)
    else -> touchHandler.dispatchTouchEvent(event)
  }

  override fun onDetachedFromWindow() {
    // 页被重建/摘除时，长按计时器还挂在主线程上：不撤销的话，它会把重建后的新画布直接带进编辑态。
    touchHandler.cancelPendingTimers()
    super.onDetachedFromWindow()
  }

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
    if (embeddedInteractive) false else touchHandler.onInterceptTouchEvent(event)

  @SuppressLint("ClickableViewAccessibility") // Canvas drag/resize surface; not a clickable control
  override fun onTouchEvent(event: MotionEvent): Boolean =
    if (embeddedInteractive) false else touchHandler.onTouchEvent(event)

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    if (suppressGridDots) return
    if (currentGridStepPx <= 0) return
    val step = currentGridStepPx.toFloat()
    val radiusPx = (if (editMode) 2.5f else 2f) * resources.displayMetrics.density
    val dotPaint = if (editMode) gridDotEditPaint else gridDotPaint
    val cornerRadius = 16f * resources.displayMetrics.density
    val cols = pageColumnCount
    val rows = pageRowCount

    for (y in 0..rows) {
      for (x in 0..cols) {
        val cx = paddingLeft + x * step
        val cy = paddingTop + y * step
        canvas.drawCircle(cx, cy, radiusPx, dotPaint)
      }
    }

    if (!editMode) return

    // 编辑态绘制多成员堆叠的并集包围框：当前显示的成员小于堆叠最大范围时，仍按最大占位显示外框。
    canvasPage?.let { page ->
      val stackedIds = page.items
        .asSequence()
        .filter { it.isStacked }
        .groupBy { it.stackId }
        .filterValues { it.size > 1 }
        .keys
      for (stackId in stackedIds) {
        val bounds = WidgetPanelStackLogic.stackBounds(page, stackId) ?: continue
        val group = WidgetPanelStackLogic.stackItems(page, stackId)
        val activeIdx = (activeStackIndexMap[stackId] ?: 0).coerceIn(0, group.lastIndex)
        val activeItem = group[activeIdx]
        val matchesActive =
          bounds.left == activeItem.x &&
            bounds.top == activeItem.y &&
            bounds.right == activeItem.x + activeItem.spanX &&
            bounds.bottom == activeItem.y + activeItem.spanY
        if (matchesActive) continue
        val activeChild = findChildByWidgetId(activeItem.appWidgetId)
        val offsetX = if (activeChild == draggingChild && activeChild != null) activeChild.translationX else 0f
        val offsetY = if (activeChild == draggingChild && activeChild != null) activeChild.translationY else 0f
        val left = paddingLeft + bounds.left * step + offsetX
        val top = paddingTop + bounds.top * step + offsetY
        val right = paddingLeft + bounds.right * step + offsetX
        val bottom = paddingTop + bounds.bottom * step + offsetY
        stackBoundsRect.set(left, top, right, bottom)
        canvas.drawRoundRect(stackBoundsRect, cornerRadius, cornerRadius, stackBoundsFillPaint)
        canvas.drawRoundRect(stackBoundsRect, cornerRadius, cornerRadius, stackBoundsStrokePaint)
      }
    }

    for (i in 0 until childCount) {
      val child = getChildAt(i) as? WidgetCardContainer ?: continue
      if (!child.isPreviewingResize()) continue
      val item = child.item
      val spanX = child.layoutSpanX()
      val spanY = child.layoutSpanY()
      val page = canvasPage
      val isFree = page == null ||
        WidgetPanelGridLogic.isAreaFree(
          page = page,
          x = item.x,
          y = item.y,
          spanX = spanX,
          spanY = spanY,
          ignoreWidgetId = item.appWidgetId,
          ignoreStackId = item.stackId.takeIf { it.isNotBlank() },
        )
      val left = paddingLeft + item.x * step
      val top = paddingTop + item.y * step
      val right = left + spanX * step
      val bottom = top + spanY * step
      previewRect.set(left, top, right, bottom)
      resizePreviewFillPaint.color = if (isFree) 0x33FFFFFF else 0x33F44336
      resizePreviewStrokePaint.color = if (isFree) 0xCCFFFFFF.toInt() else 0xCCF44336.toInt()
      canvas.drawRoundRect(previewRect, cornerRadius, cornerRadius, resizePreviewFillPaint)
      canvas.drawRoundRect(previewRect, cornerRadius, cornerRadius, resizePreviewStrokePaint)
    }

    if (draggingChild != null && hoverCellX >= 0 && hoverCellY >= 0) {
      val item = draggingItem!!
      val page = canvasPage ?: return
      val unionBounds = if (item.isStacked) {
        WidgetPanelStackLogic.stackBounds(page, item.stackId)
      } else {
        null
      }
      val previewSpanX = unionBounds?.spanX ?: item.spanX
      val previewSpanY = unionBounds?.spanY ?: item.spanY
      val previewLeftCell = if (unionBounds != null) {
        (hoverCellX - (item.x - unionBounds.left)).coerceIn(0, (page.columnCount - previewSpanX).coerceAtLeast(0))
      } else {
        hoverCellX
      }
      val rowLimit = maxOf(page.rowCount, page.visibleRowCount).coerceAtLeast(1)
      val previewTopCell = if (unionBounds != null) {
        (hoverCellY - (item.y - unionBounds.top)).coerceIn(0, (rowLimit - previewSpanY).coerceAtLeast(0))
      } else {
        hoverCellY.coerceIn(0, (rowLimit - previewSpanY).coerceAtLeast(0))
      }
      val directlyFree = WidgetPanelGridLogic.isAreaFree(
        page = page,
        x = previewLeftCell,
        y = previewTopCell,
        spanX = previewSpanX,
        spanY = previewSpanY,
        ignoreWidgetId = item.appWidgetId,
        maxRowLimit = rowLimit,
        ignoreStackId = item.stackId.takeIf { it.isNotBlank() },
      )
      val samePlace = previewLeftCell == (unionBounds?.left ?: item.x) &&
        previewTopCell == (unionBounds?.top ?: item.y)
      val resolvedPage = if (directlyFree || samePlace) {
        null
      } else {
        WidgetPanelGridLogic.moveItemWithAutoSwapOrShift(page, item, hoverCellX, hoverCellY)
      }
      val canDrop = directlyFree || samePlace || resolvedPage != page
      var drawLeftCell = previewLeftCell
      var drawTopCell = previewTopCell
      var drawSpanX = previewSpanX
      var drawSpanY = previewSpanY
      if (resolvedPage != null && resolvedPage != page) {
        // 无解兜底按插入重排时，拖动项最终可能不在悬停那一格；
        // 预览框要画在真正会落下的位置，保证“看到哪就落到哪”。
        val movedBounds = if (item.isStacked) {
          WidgetPanelStackLogic.stackBounds(resolvedPage, item.stackId)
        } else {
          resolvedPage.items.firstOrNull { it.appWidgetId == item.appWidgetId }?.let { moved ->
            WidgetPanelStackLogic.GridRect(moved.x, moved.y, moved.x + moved.spanX, moved.y + moved.spanY)
          }
        }
        if (movedBounds != null) {
          drawLeftCell = movedBounds.left
          drawTopCell = movedBounds.top
          drawSpanX = movedBounds.spanX
          drawSpanY = movedBounds.spanY
        }
      }
      dragPreviewPaint.color = if (canDrop) 0x664CAF50 else 0x66F44336
      val left = paddingLeft + drawLeftCell * step
      val top = paddingTop + drawTopCell * step
      val right = left + drawSpanX * step
      val bottom = top + drawSpanY * step
      dragPreviewRect.set(left, top, right, bottom)
      canvas.drawRoundRect(dragPreviewRect, cornerRadius, cornerRadius, dragPreviewPaint)
    }
  }

  internal data class BindKey(
    val pageId: Long,
    val itemsSignature: String,
    val columnCount: Int,
    val rowCount: Int,
  )

  companion object {
    const val CELL_GAP_DP = 0f
    const val EDIT_MODE_BUFFER_ROWS = 5
  }
}
