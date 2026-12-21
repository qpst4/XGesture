package com.slideindex.app.widget

import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 小组件面板的横向分页容器（环形循环、单实例页面视图）。
 *
 * 为什么不用 [androidx.recyclerview.widget.RecyclerView]：系统小组件的宿主视图
 * （[android.appwidget.AppWidgetHostView]）每个 appWidgetId 在进程里只有一份实例，
 * 用 RecyclerView 复制整页来模拟循环，会让同页的多个副本争抢同一个宿主视图，
 * 或在 detach/重挂时破坏集合型小组件（日程/邮件）的行点击。
 *
 * 这里每个逻辑页只有一份页面视图（[WidgetPanelNestedScrollView] + [WidgetCanvasLayout]），
 * 宿主视图创建后全程留在自己的画布里不搬家；环形循环只通过移动视图位置实现：
 * - 每个页有一个基准偏移（页宽单位，见 [WidgetPanelPagerMath]），渲染 x = 基准 × 页宽 + 全局偏移 g；
 * - 拖动时 g 跟随手指（±页宽）；
 * - 提交翻页时不搬基准，只把 g 从拖动位置动画到 -delta × 页宽：新当前页（基准为 delta）
 *   恰好从视口边缘滑入、旧当前页滑出；动画结束后把基准整体归一化（基准按环序重排、g 归 0），
 *   视觉不变，基准回到「当前页在 0、相邻页在 ±1」的规范形态；
 * - 两页特例：另一页同时是下一页和上一页，只可能在 +1 或 -1 一侧，拖动开始时按方向修正
 *   （该视图此刻在屏幕外，跳变不可见）；拖动中反向时先归零再修正。
 *
 * 触摸：纵向滚动由页面内的 NestedScrollView 处理；横向翻页由本容器在 onTouchEvent 里接管
 * （先让画布按自己的横向 slop 逻辑取消被按压的小组件内容，与原来的 RecyclerView 行为一致）。
 */
class WidgetPanelPager(context: Context) : ViewGroup(context) {

    private val pageViews = mutableListOf<WidgetPanelNestedScrollView>()
    /** 每个页的基准偏移（页宽单位），规范形态：当前页 0、下一页 +1、上一页 -1。 */
    private var bases = mutableListOf(0)
    private var currentPageIndex = 0
    /** 全局拖动/动画偏移（px）。 */
    private var dragOffset = 0f
    private var pageWidthPx = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var downX = 0f
    private var downY = 0f
    private var downSign = 0f
    private var targetPage: WidgetPanelNestedScrollView? = null
    private var targetCard: WidgetCardContainer? = null
    private var dragging = false
    /** 两页时另一页当前在 +1 还是 -1（按拖动方向修正）。 */
    private var otherPageSide = 1
    private var otherSideApplied = false
    private val velocityTracker = android.view.VelocityTracker.obtain()

    private var animator: ValueAnimator? = null
    private var committedThisAnimation = false

    /** 当前页变化（提交翻页动画结束后或程序化定位时）回调。 */
    var onPageChanged: ((Int) -> Unit)? = null

    val pageCount: Int get() = pageViews.size

    /** 追加一页视图（结构变化时由 [WidgetPopupCardLayout] 调用）。批量添加时传 [rebuild] = false，最后统一重建基准。 */
    fun addPageView(view: WidgetPanelNestedScrollView, rebuild: Boolean = true) {
        pageViews.add(view)
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (rebuild) {
            rebuildBases()
            requestLayout()
        }
    }

    /** 移除指定页的视图（页被删除时调用）。 */
    fun removePageViewAt(index: Int) {
        if (index !in pageViews.indices) return
        val view = pageViews.removeAt(index)
        removeView(view)
        if (currentPageIndex >= pageCount) {
            currentPageIndex = (pageCount - 1).coerceAtLeast(0)
        }
        rebuildBases()
        requestLayout()
    }

    /** 清空全部页面视图（结构变化整体重建时用）。 */
    fun clearPageViews() {
        cancelAnimation()
        pageViews.forEach { removeView(it) }
        pageViews.clear()
        bases = mutableListOf(0)
        currentPageIndex = 0
    }

    /** 按新顺序重排页面视图（页顺序被拖动改变时调用；视图原样保留，宿主视图不搬家）。 */
    fun reorderPageViews(order: List<WidgetPanelNestedScrollView>) {
        if (order.size != pageCount) return
        pageViews.clear()
        pageViews.addAll(order)
        rebuildBases()
        requestLayout()
    }

    fun pageViewAt(index: Int): WidgetPanelNestedScrollView? = pageViews.getOrNull(index)

    /** 视图在页面列表中的下标（不存在返回 -1），供结构同步时定位移除位置。 */
    fun indexOfPageView(view: WidgetPanelNestedScrollView): Int = pageViews.indexOf(view)

    fun currentPageView(): WidgetPanelNestedScrollView? = pageViewAt(currentPageIndex)

    /** 程序化定位到某页（结构变化 / 打开面板指定页），瞬时完成。 */
    fun setCurrentPageIndex(index: Int, notify: Boolean = true) {
        cancelAnimation()
        currentPageIndex = index.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        rebuildBases()
        if (notify) {
            onPageChanged?.invoke(currentPageIndex)
        }
    }

    /** 结构变化（增删页）后重建基准并重新排布。 */
    fun rebuildBases() {
        bases = WidgetPanelPagerMath.initialBases(pageCount, currentPageIndex).toMutableList()
        otherPageSide = 1
        otherSideApplied = false
        dragOffset = 0f
        requestLayout()
    }

    fun setEditModeToAll(enabled: Boolean) {
        for (i in 0 until pageCount) {
            (pageViewAt(i)?.getChildAt(0) as? WidgetCanvasLayout)?.editMode = enabled
        }
    }

    fun setAppLabelsVisibleToAll(visible: Boolean) {
        for (i in 0 until pageCount) {
            (pageViewAt(i)?.getChildAt(0) as? WidgetCanvasLayout)?.appLabelsVisible = visible
        }
    }

    fun cancelAnimation() {
        animator?.cancel()
        animator = null
        dragOffset = 0f
        committedThisAnimation = false
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        pageWidthPx = width.toFloat().coerceAtLeast(1f)
        for (i in 0 until pageCount) {
            measureChild(
                pageViews[i],
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                heightMeasureSpec,
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        for (i in 0 until pageCount) {
            val view = pageViews[i]
            val x = (bases[i] * pageWidthPx + dragOffset).roundToInt()
            view.layout(x, t, x + width, b)
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downSign = 0f
                // 新手势开始必须复位拖动状态：上一段手势若以翻页拦截结束，UP 走的是
                // onTouchEvent，不会经过这里的 UP 分支；残留 dragging=true 会让下一次手势的
                // 第一个 MOVE 就被拦截，组件内的纵向滚动（日历切月、邮件列表）会被吞掉。
                dragging = false
                otherSideApplied = false
                velocityTracker.clear()
                targetPage = findPageAt(event.x, event.y)
                targetCard = targetPage?.findCardAtPoint(
                    event.x - (targetPage?.left ?: 0),
                    event.y - (targetPage?.top ?: 0),
                )
            }
            MotionEvent.ACTION_MOVE -> {
                // RecyclerView 内置拖动拦截，换自定义容器后必须自己实现：
                // 横向位移超过 slop 且方向占优、且卡片在该点不能横向滚动时拦截，
                // 否则 DOWN 被子视图消费后，翻页 MOVE 永远到不了 onTouchEvent。
                if (dragging) return true
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) <= touchSlop) return false
                if (abs(dx) <= abs(dy)) return false
                val page = targetPage ?: return false
                val canvas = page.getChildAt(0) as? WidgetCanvasLayout
                val card = targetCard
                if (card != null && canvas != null) {
                    val canvasX = (event.x - page.left) + page.scrollX - (canvas.left)
                    val canvasY = (event.y - page.top) + page.scrollY - (canvas.top)
                    val cardX = canvasX - card.left - card.translationX
                    val cardY = canvasY - card.top - card.translationY
                    if (card.canContentScrollAtPoint(cardX, cardY, 1, dx)) return false
                }
                // 编辑态下：画布正在准备/进行卡片拖动（长按计时中或已拖起）时让位；
                // 其余横向滑动仍走翻页（与原 RecyclerView 版本行为一致）。
                if (canvas?.editMode == true &&
                    (canvas.draggingChild != null ||
                        canvas.pendingDragChild != null ||
                        canvas.pendingDragLongPress != null)
                ) {
                    return false
                }
                // 拦截前先给被按压的卡片补一次取消，停掉其内部长按/按压状态。
                // 空白区域（card == null）没有可按压内容，直接拦截翻页。
                card?.cancelPressedContent()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                targetPage = null
                targetCard = null
                dragging = false
                otherSideApplied = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 只有子视图明确不消费 DOWN（空白区域）时容器才接到，记录并继续转交。
                downX = event.x
                downY = event.y
                downSign = 0f
                velocityTracker.clear()
                cancelAnimation()
                dragging = false
                otherSideApplied = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker.addMovement(event)
                val dx = event.x - downX
                val dy = event.y - downY
                if (!dragging) {
                    // 容器直接接到 DOWN（空白区域，子视图不消费）时，MOVE 也要过
                    // slop 与方向判断：横向占优才翻页，纵向滚动让位给页面内 NestedScrollView。
                    if (abs(dx) <= touchSlop) return false
                    if (abs(dx) <= abs(dy)) return false
                    dragging = true
                    downSign = sign(dx)
                    applyNeighborFix(if (dx < 0f) 1 else -1)
                } else {
                    // 两页特例：拖动中折返。另一页当前在已拖动一侧，折返时先归零
                    // （该视图此刻在屏幕外，回位不可见）再按新方向修正。
                    if (pageCount == 2 && otherSideApplied && sign(dx) != downSign) {
                        dragOffset = 0f
                        downSign = sign(dx)
                        applyNeighborFix(if (dx < 0f) 1 else -1)
                    }
                }
                dragOffset = dx.coerceIn(-pageWidthPx, pageWidthPx)
                requestLayout()
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    dragOffset = 0f
                    otherSideApplied = false
                    requestLayout()
                    return true
                }
                dragging = false
                otherSideApplied = false
                velocityTracker.computeCurrentVelocity(1000)
                val vx = velocityTracker.xVelocity
                val delta = if (abs(vx) > FLING_THRESHOLD_PX_PER_SEC) {
                    if (vx < 0f) 1 else -1
                } else {
                    WidgetPanelPagerMath.commitDelta(dragOffset, pageWidthPx)
                }
                startSnapAnimation(delta, dragOffset)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                // 手势被系统/上层取消：不按速度提交，回弹到当前页。
                dragging = false
                otherSideApplied = false
                if (dragOffset != 0f) {
                    startSnapAnimation(0, dragOffset)
                }
                return true
            }
        }
        return false
    }

    /** 按拖动方向修正邻居基准：两页时另一页只能落在拖动露出的一侧。 */
    private fun applyNeighborFix(direction: Int) {
        if (pageCount != 2) return
        val (neighbor, side) = WidgetPanelPagerMath.neighborFix(currentPageIndex, pageCount, direction)
        bases[neighbor] = side
        otherPageSide = side
        otherSideApplied = true
    }

    /** 按绘制顺序（后绘制的在上层）命中最上面的页面视图。 */
    private fun findPageAt(x: Float, y: Float): WidgetPanelNestedScrollView? {
        for (i in pageViews.size - 1 downTo 0) {
            val view = pageViews[i]
            if (x >= view.left && x <= view.right && y >= view.top && y <= view.bottom) {
                return view
            }
        }
        return null
    }

    override fun onDetachedFromWindow() {
        cancelAnimation()
        velocityTracker.recycle()
        super.onDetachedFromWindow()
    }

    private fun startSnapAnimation(delta: Int, fromOffset: Float) {
        committedThisAnimation = delta != 0
        if (delta != 0) {
            currentPageIndex = WidgetPanelPagerMath.wrapIndex(currentPageIndex + delta, pageCount)
        }
        val start = fromOffset
        val end = -delta * pageWidthPx
        animator?.cancel()
        animator = ValueAnimator.ofFloat(start, end).apply {
            duration = SNAP_DURATION_MS
            interpolator = android.view.animation.DecelerateInterpolator(1.2f)
            addUpdateListener { dragOffset = it.animatedValue as Float; requestLayout() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    animator = null
                    dragOffset = 0f
                    // 归一化基准：提交翻页后整体平移视觉等价；取消/回弹时把两页特例临时挪走的
                    // 另一页复位到规范位置（此刻在屏幕外，不可见），基准始终回到
                    // 「当前页 0、相邻页 ±1」的规范形态。
                    bases = WidgetPanelPagerMath.initialBases(pageCount, currentPageIndex)
                        .toMutableList()
                    otherSideApplied = false
                    requestLayout()
                    if (committedThisAnimation) {
                        onPageChanged?.invoke(currentPageIndex)
                    }
                }

                override fun onAnimationCancel(animation: android.animation.Animator) {
                    animator = null
                    dragOffset = 0f
                }
            })
            start()
        }
    }

    companion object {
        /** 甩动翻页的速度阈值（px/s）。 */
        private const val FLING_THRESHOLD_PX_PER_SEC = 600f
        /** 吸附动画时长。 */
        private const val SNAP_DURATION_MS = 160L
    }
}
