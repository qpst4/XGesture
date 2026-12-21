package com.slideindex.app.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import com.slideindex.app.R
import com.slideindex.app.di.OverlayDependencies
import com.slideindex.app.service.WidgetConfigureTrampolineActivity
import com.slideindex.app.service.WidgetPickerTrampoline
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.overlay.OverlayGlassForegroundDrawable
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.OverlayPanelTheme
import com.slideindex.app.overlay.isBackgroundBlurDrawable
import com.slideindex.app.overlay.setupBackgroundBlur
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor")
class WidgetPopupRootLayout(
    context: Context,
    private val onDismissOutside: () -> Unit,
) : FrameLayout(context) {

    internal var cardView: WidgetPopupCardLayout? = null

    init {
        setBackgroundColor(Color.TRANSPARENT)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val card = cardView ?: return super.onTouchEvent(event)
        val x = event.x
        val y = event.y
        if (x < card.left || x > card.right || y < card.top || y > card.bottom) {
            if (event.action == MotionEvent.ACTION_UP) {
                onDismissOutside()
                performClick()
            }
            return true
        }
        return super.onTouchEvent(event)
    }
}

@SuppressLint("ViewConstructor")
class WidgetPopupCardLayout(
    context: Context,
    private val hostContext: Context,
    private val deps: OverlayDependencies,
    private var settings: AppSettings,
    /** 打开时停在哪一页（动作里指定的页 index）；越界按第 0 页处理。 */
    initialPageIndex: Int = 0,
    private val onDismiss: () -> Unit,
    private val onSavePages: (List<WidgetPanelPage>) -> Unit,
) : FrameLayout(context) {

    private var pages: MutableList<WidgetPanelPage> =
        WidgetPanelDefaults.effectivePages(settings.widgetPanelPages)
            .map { WidgetPanelGridLogic.fitPageToGrid(it) }
            .toMutableList()

    private var editMode = false
    private var currentPageIndex = initialPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    /**
     * 当前页 id：设置回流（[updatePages]）时按 id 重新定位。
     * 只按 index 的话，前面删掉一页就会把用户正在看的页顶到别的页上。
     */
    private var currentPageId: String? = pages.getOrNull(currentPageIndex)?.id?.toString()
    /** 应用/快捷方式/动作格子是否显示名称（全局设置，见 WidgetPanelSettings.widgetPanelShowLabels）。 */
    private var showLabels = settings.widgetPanelShowLabels

    private val headerTextView: TextView
    private val pagerContainer: FrameLayout
    /**
     * 单实例分页容器：每个逻辑页只有一份页面视图，环形循环只移动视图位置，
     * 系统小组件的宿主视图创建后不搬家（见 [WidgetPanelPager]）。
     */
    private val pager = WidgetPanelPager(context)
    /** 页 id → 页面视图，结构变化时按 id 复用，避免重建画布导致宿主视图搬家。 */
    private val pageViews = mutableMapOf<String, WidgetPanelNestedScrollView>()
    private val dotsLayout: LinearLayout
    private val fabContainer: LinearLayout
    private val tidyFab: ImageView
    private val addFab: ImageView
    private val closeFab: ImageView
    private val undoBar: TextView
    private var tidyUndoPage: WidgetPanelPage? = null
    private val hideUndoRunnable = Runnable { hideUndoBar() }

    private val density = resources.displayMetrics.density
    private var cornerRadiusPx = OverlayMaterialSpec.DEFAULT.cornerRadiusPx(density)

    /**
     * 当前页几何变化（切页、列数/单元宽度/可见行数改动）时回调，
     * 让浮窗按新页面重算整卡尺寸，避免内容宽于旧卡宽而被裁掉一列。
     */
    var onPageMetricsChanged: ((WidgetPanelPage) -> Unit)? = null

    init {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, cornerRadiusPx)
            }
        }
        clipToOutline = true

        applyCardBackground()

        val contentContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = (PANEL_PADDING_DP * density).roundToInt()
            setPadding(pad, pad, pad, pad)
        }
        addView(
            contentContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        headerTextView = TextView(context).apply {
            textSize = 12f
            setTextColor(0x8CFFFFFF.toInt())
            gravity = Gravity.CENTER
            visibility = View.GONE
            val bottomPad = (4f * density).roundToInt()
            setPadding(0, 0, 0, bottomPad)
        }
        contentContainer.addView(headerTextView)

        val layoutMetrics = WidgetPanelLayoutMetrics.compute(
            screenWidthPx = resources.displayMetrics.widthPixels,
            page = pages.getOrElse(0) { WidgetPanelPage() },
            density = density,
        )

        pagerContainer = FrameLayout(context).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, 12f * density)
                }
            }
            clipToOutline = true
        }
        contentContainer.addView(
            pagerContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                layoutMetrics.viewportHeightPx,
            ),
        )

        pagerContainer.addView(
            pager,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        pager.onPageChanged = { onPagerPageChanged(it) }
        // 先按页创建页面视图并绑定画布，再定位到指定页（第一帧就落在正确页上）。
        attachPageViews()
        pager.setCurrentPageIndex(currentPageIndex, notify = false)

        dotsLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val topPad = (8f * density).roundToInt()
            setPadding(0, topPad, 0, 0)
        }
        contentContainer.addView(dotsLayout)

        fabContainer = LinearLayout(context).apply {
            // 横排而不是竖排：竖着叠三个 44dp 的圆会挡住约 2.5 行格子，
            // 还会压住最下面那张卡片的缩放把手；横排只占一行高度。
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        val fabSize = (44f * density).roundToInt()
        val fabMargin = (8f * density).roundToInt()
        val fabSpacing = (10f * density).roundToInt()

        tidyFab = createFabButton(
            iconRes = R.drawable.ic_widget_tidy,
            bgColor = 0xFF10B981.toInt(),
            contentDescription = context.getString(R.string.widget_panel_tidy),
        ) { tidyCurrentPage() }
        fabContainer.addView(
            tidyFab,
            LinearLayout.LayoutParams(fabSize, fabSize).apply { marginEnd = fabSpacing },
        )

        addFab = createFabButton(
            iconRes = R.drawable.ic_widget_add,
            bgColor = 0xFF3B82F6.toInt(),
            contentDescription = context.getString(R.string.widget_panel_add_widget),
        ) { launchWidgetPicker(currentPageIndex) }
        fabContainer.addView(
            addFab,
            LinearLayout.LayoutParams(fabSize, fabSize).apply { marginEnd = fabSpacing },
        )

        closeFab = createFabButton(
            iconRes = R.drawable.ic_widget_close,
            bgColor = 0xFF374151.toInt(),
            contentDescription = context.getString(R.string.widget_panel_exit_edit),
        ) { setEditMode(false) }
        fabContainer.addView(closeFab, LinearLayout.LayoutParams(fabSize, fabSize))

        val fabContainerLp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            marginEnd = fabMargin
            bottomMargin = fabMargin
        }
        addView(fabContainer, fabContainerLp)

        undoBar = TextView(context).apply {
            text = context.getString(R.string.widget_panel_tidy_undo)
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            val hPad = (10f * density).roundToInt()
            val vPad = (5f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                cornerRadius = 12f * density
                setColor(0xCC111827.toInt())
            }
            visibility = View.GONE
            isClickable = true
            setOnClickListener { undoLastTidy() }
        }
        addView(
            undoBar,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                marginStart = fabMargin
                bottomMargin = fabMargin
            },
        )

        updateHeader()
        updateDots()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
    }

    /** 同步当前页的滚动区高度，并通知浮窗按该页重算整卡尺寸。 */
    fun applyPageMetrics(page: WidgetPanelPage) {
        val metrics = WidgetPanelLayoutMetrics.compute(
            screenWidthPx = resources.displayMetrics.widthPixels,
            page = page,
            density = density,
        )
        val lp = pagerContainer.layoutParams as? LinearLayout.LayoutParams
        if (lp != null && lp.height != metrics.viewportHeightPx) {
            lp.height = metrics.viewportHeightPx
            pagerContainer.layoutParams = lp
        }
        onPageMetricsChanged?.invoke(page)
    }

    fun applyCardBackground() {
        val spec = OverlayMaterialSpec.fromContext(context)
        val isDark = OverlayPanelTheme.isDarkTheme(context)
        val followGlobal = settings.widgetPanelFollowGlobalMaterial
        // 关掉「跟随全局」后，模糊与半径只认面板自己的设置：全局材质那层不能漏进来。
        val cardBlurEnabled = if (followGlobal) {
            spec.isWidgetPanelCardBlurEnabled
        } else {
            settings.widgetPanelBlurEnabled
        }
        val blurRadiusPx = if (followGlobal) {
            spec.blurRadiusPx(density)
        } else {
            (settings.widgetPanelBlurRadiusDp * density).toInt().coerceAtLeast(1)
        }
        val blurActive = cardBlurEnabled && isHardwareAccelerated
        val finalCornerRadius = spec.cornerRadiusPx(density)
        cornerRadiusPx = finalCornerRadius
        invalidateOutline()

        val strokeColor = spec.innerBorderColor(isDark)
        val strokeWidth = spec.innerBorderWidthPx(density).roundToInt().coerceAtLeast(1)

        val surfaceColor = if (editMode) {
            Color.argb(
                (spec.opacityPercent.coerceIn(20, 100) * 255 / 100 * 0.9f).toInt(),
                if (isDark) 20 else 235,
                if (isDark) 20 else 235,
                if (isDark) 22 else 237
            )
        } else if (!followGlobal) {
            // 关掉「跟随全局」后，面板自己的暗色遮罩说了算：不再借 spec 的 tint。
            Color.argb(
                (255f * settings.widgetPanelDimPercent / 100f).toInt().coerceIn(0, 255),
                0, 0, 0,
            )
        } else {
            spec.tintColor(isDark)
        }

        if (blurActive) {
            setupBackgroundBlur(
                view = this,
                cornerRadiusPx = finalCornerRadius,
                blurRadiusPx = blurRadiusPx,
                tintColor = surfaceColor,
            )
            foreground = OverlayGlassForegroundDrawable(
                spec = spec,
                isDark = isDark,
                cornerRadiusPx = finalCornerRadius,
                density = density,
            )
            post {
                val bg = background
                if (!isBackgroundBlurDrawable(bg)) {
                    background = GradientDrawable().apply {
                        setColor(spec.solidFallbackColor(isDark))
                        cornerRadius = finalCornerRadius
                    }
                }
            }
        } else {
            val cardDrawable = GradientDrawable().apply {
                setColor(spec.solidFallbackColor(isDark))
                cornerRadius = finalCornerRadius
            }
            background = cardDrawable
            foreground = OverlayGlassForegroundDrawable(
                spec = spec,
                isDark = isDark,
                cornerRadiusPx = finalCornerRadius,
                density = density,
            )
        }
    }

    fun ensureBackgroundBlurAttached() {
        applyCardBackground()
    }

    fun updateSettings(newSettings: AppSettings) {
        settings = newSettings
        val nextShowLabels = newSettings.widgetPanelShowLabels
        if (showLabels != nextShowLabels) {
            showLabels = nextShowLabels
            applyShowLabelsToCanvases()
        }
        applyCardBackground()
    }

    /** 全局开关切换后同步已绑定的页。 */
    private fun applyShowLabelsToCanvases() {
        pager.setAppLabelsVisibleToAll(showLabels)
    }

    private fun createFabButton(
        iconRes: Int,
        bgColor: Int,
        contentDescription: CharSequence?,
        onClick: () -> Unit,
    ): ImageView {
        val fab = ImageView(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = (10f * density).roundToInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgColor)
            }
            elevation = 6f * density
            this.contentDescription = contentDescription
            setOnClickListener { onClick() }
        }
        return fab
    }

    fun setEditMode(enabled: Boolean) {
        if (editMode == enabled) return
        editMode = enabled
        if (enabled) {
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        } else {
            hideUndoBar()
        }
        updateHeader()
        fabContainer.visibility = if (enabled) View.VISIBLE else View.GONE
        // 就地切编辑 chrome，**不要**重建页面视图：重建会让 AppWidgetHostView 搬家，
        // 集合型小组件（日程/邮件）的行点击会失效。
        applyEditModeToCanvases()
        // 编辑态 header 会把内容整体顶下去，卡片高度得补上这段占位（否则底部页码点会被裁掉）。
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
    }

    /** 把当前编辑态同步到所有页面视图。 */
    private fun applyEditModeToCanvases() {
        pager.setEditModeToAll(editMode)
    }

    /**
     * 创建/复用页面视图并绑定画布。
     *
     * 按页 id 复用：结构变化（增删页）时已绑定的画布原地保留，系统小组件的宿主视图
     * 一直留在自己的画布里，不搬家、不重建。
     */
    private fun attachPageViews() {
        for (page in pages) {
            val id = page.id.toString()
            val existing = pageViews[id]
            if (existing != null) continue
            val scrollView = WidgetPanelNestedScrollView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                isFillViewport = true
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            val canvasLayout = WidgetCanvasLayout(context).apply {
                val pad = (PANEL_INNER_PADDING_DP * density).roundToInt()
                setPadding(pad, pad, pad, pad)
                setPageCallbacks(page.id.toString())
                // 创建即绑定：原 RecyclerView 版本在 onBindViewHolder 里完成绑定，
                // 换自定义容器后没有这个时机，必须在这里显式 bind，否则页面空白。
                bind(page, hostContext)
            }
            scrollView.addView(
                canvasLayout,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            pageViews[id] = scrollView
            pager.addPageView(scrollView, rebuild = false)
        }
        // 全部补建完再统一重建基准并重排，避免逐页添加时反复重建。
        pager.rebuildBases()
    }

    /** 当前页已布局的画布；没有则返回 null（切页动画中/尚未布局）。 */
    private fun currentCanvas(): WidgetCanvasLayout? {
        val scroll = pager.currentPageView() ?: return null
        return scroll.getChildAt(0) as? WidgetCanvasLayout
    }

    /** 分页容器提交翻页后的回调：同步页号与指示器。 */
    private fun onPagerPageChanged(newIndex: Int) {
        if (newIndex == currentPageIndex) return
        // 撤销气泡只对「刚整理的那一页」有效：翻了页它指向的页就不是当前页了。
        hideUndoBar()
        currentPageIndex = newIndex
        currentPageId = pages.getOrNull(newIndex)?.id?.toString()
        updateDots()
        updateHeader()
        applyPageMetrics(pages.getOrElse(newIndex) { WidgetPanelPage() })
    }

    /** 给指定页的画布下发回调（绑定时调用，闭包里用页的固定位置或由调用方传入）。 */
    private fun WidgetCanvasLayout.setPageCallbacks(pageId: String) {
        onLongPressBlank = { setEditMode(true) }
        onTapBlank = { if (!editMode) onDismiss() }
        onPageCommitted = { committedPage ->
            // 提交的是画布当前页：按 pageId 找到它在 pages 中的位置再落盘。
            val pageIndex = pages.indexOfFirst { it.id.toString() == pageId }
            if (pageIndex >= 0) {
                persist(WidgetPanelMutator.replacePage(pages, pageIndex, committedPage))
            }
        }
        onItemRemoved = { widgetId ->
            // 画布自己已经把被删的那张卡摘掉了，这里只需要持久化。
            val pageIndex = pages.indexOfFirst { it.id.toString() == pageId }
            if (pageIndex >= 0) {
                persist(WidgetPanelMutator.removeWidgetFromPage(hostContext, pages, pageIndex, widgetId))
            }
        }
        onConfigureWidget = { widgetId ->
            val intent = WidgetConfigureTrampolineActivity.createIntent(hostContext, widgetId)
            runCatching { hostContext.startActivity(intent) }
            onDismiss()
        }
        onAddWidgetRequested = {
            val pageIndex = pages.indexOfFirst { it.id.toString() == pageId }
            if (pageIndex >= 0) launchWidgetPicker(pageIndex)
        }
        appLabelsVisible = showLabels
        editMode = editMode
    }

    /**
     * 编辑态顶部 header（「编辑模式」）额外占用的高度；浮窗外层据此把卡片高度补上。
     *
     * `WidgetPanelLayoutMetrics.computePanelBox` 只按 viewport + 页码点算高度，编辑态把
     * header 由 GONE 变 VISIBLE 之后，内容会比卡片高出一行文字 —— 不补就会把页码点挤出卡片被裁掉。
     */
    fun editHeaderExtraHeightPx(): Int {
        if (!editMode) return 0
        if (headerTextView.text.isNullOrEmpty()) return 0
        // header 永远是单行：用 UNSPECIFIED 量出来的高度与 LinearLayout 里 wrap_content 一致。
        headerTextView.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        return headerTextView.measuredHeight
    }

    /**
     * 「整理」：把当前页按阅读顺序往上聚拢，消掉删删拖拖留下的空洞。
     *
     * 只改条目的 x / y，不动跨度；没有条目需要移动时什么也不写（[WidgetPanelGridLogic.compactPage]
     * 返回同一个实例）。提交走 `commitPageChange`，不重建页面视图（重建会让宿主视图搬家）。
     */
    private fun tidyCurrentPage() {
        val canvas = currentCanvas() ?: return
        // 拖动中 / 缩放预览中提交几何会和手势状态打架，直接忽略这一次点击。
        if (canvas.draggingChild != null ||
            canvas.canvasInteractionActive ||
            canvas.anyChildPreviewingResize()
        ) {
            return
        }
        val page = canvas.canvasPage ?: pages.getOrNull(currentPageIndex) ?: return
        val compacted = WidgetPanelGridLogic.compactPage(page)
        if (compacted === page) {
            // 本来就已经聚拢：给一次轻反馈，别让按钮看起来是坏的，也不产生一次落盘。
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            return
        }
        tidyUndoPage = page
        canvas.commitPageChange(compacted)
        (canvas.parent as? NestedScrollView)?.smoothScrollTo(0, 0)
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        showUndoBar()
    }

    private fun showUndoBar() {
        undoBar.visibility = View.VISIBLE
        undoBar.removeCallbacks(hideUndoRunnable)
        undoBar.postDelayed(hideUndoRunnable, UNDO_TIMEOUT_MS)
    }

    private fun hideUndoBar() {
        undoBar.removeCallbacks(hideUndoRunnable)
        undoBar.visibility = View.GONE
        tidyUndoPage = null
    }

    /** 撤销上一次「整理」：把整理前的页面原样提交回去（同样走 commit，不重绑）。 */
    private fun undoLastTidy() {
        val page = tidyUndoPage ?: return
        val canvas = currentCanvas() ?: return
        // 快照和当前画布必须是同一页：`commitPageChange` 会整页覆盖，跨页提交会写坏别的页。
        if (page.id != canvas.canvasPage?.id) {
            hideUndoBar()
            return
        }
        hideUndoBar()
        canvas.commitPageChange(page)
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }

    /**
     * 内容变化时按页增量同步：只对指定页的画布重绑，其余页原样保留。
     *
     * 与旧的 `adapter.notifyItemChanged` 不同，这里的重绑不会重建页面视图，
     * 系统小组件的宿主视图始终留在原画布里，不搬家。
     */
    private fun rebindPageCanvas(pageIndex: Int) {
        val page = pages.getOrNull(pageIndex) ?: return
        val scroll = pageViews[page.id.toString()] ?: return
        val canvas = scroll.getChildAt(0) as? WidgetCanvasLayout ?: return
        canvas.bind(page, hostContext)
    }

    private fun notifyAllPagesChanged() {
        for (page in pages) {
            rebindPageCanvas(pages.indexOf(page))
        }
    }

    private fun notifyPageStructureChanged(previousPages: List<WidgetPanelPage>) {
        val previousSize = previousPages.size
        val newSize = pages.size
        if (newSize == previousSize) {
            // 页数没变：只重绑内容确实变了的页（按 id 匹配，页面视图原样保留）。
            for (page in pages) {
                val prev = previousPages.find { it.id == page.id } ?: continue
                if (prev != page) rebindPageCanvas(pages.indexOf(page))
            }
            return
        }
        if (newSize > previousSize) {
            // 新增页：先同步已有页内容，再创建新页的页面视图。
            for (page in pages) {
                val prev = previousPages.find { it.id == page.id } ?: continue
                if (prev != page) rebindPageCanvas(pages.indexOf(page))
            }
        }
        // 同步页视图集合：移除已删页的视图，补建新增页的视图。
        syncPageViewsWithPages()
    }

    /** 按当前 [pages] 增删页面视图：已存在视图按 id 保留（宿主视图不搬家），缺失的补建，多余的移除。 */
    private fun syncPageViewsWithPages() {
        // 移除：pages 里已不存在但视图还在的页。
        val keptIds = pages.map { it.id.toString() }
        for ((id, view) in pageViews.toList()) {
            if (id in keptIds) continue
            val position = pager.indexOfPageView(view)
            if (position >= 0) pager.removePageViewAt(position)
            pageViews.remove(id)
        }
        // 补建：pages 里有但视图还缺的页。
        attachPageViews()
        // 对齐顺序：页面视图的下标必须与 pages 的逻辑下标一致（基准偏移按下标分配）。
        val ordered = pages.map { it.id.toString() }.mapNotNull { pageViews[it] }
        if (ordered.isNotEmpty()) {
            pager.reorderPageViews(ordered)
            pager.setCurrentPageIndex(currentPageIndex, notify = false)
        }
    }

    private fun updateHeader() {
        val page = pages.getOrElse(currentPageIndex) { WidgetPanelPage() }
        when {
            editMode -> {
                headerTextView.text = context.getString(R.string.widget_panel_edit_mode)
                headerTextView.visibility = View.VISIBLE
            }
            page.items.isEmpty() -> {
                headerTextView.text = context.getString(R.string.widget_panel_edit_hint)
                headerTextView.visibility = View.VISIBLE
            }
            else -> {
                headerTextView.visibility = View.GONE
            }
        }
    }

    private fun updateDots() {
        dotsLayout.removeAllViews()
        if (pages.size <= 1) {
            dotsLayout.visibility = View.GONE
            return
        }
        dotsLayout.visibility = View.VISIBLE
        for (i in 0 until pages.size) {
            val dot = View(context).apply {
                val isSelected = i == currentPageIndex
                val w = (if (isSelected) 12f else 6f) * density
                val h = 6f * density
                val dotColor = if (isSelected) 0xB3FFFFFF.toInt() else 0x40FFFFFF
                background = GradientDrawable().apply {
                    cornerRadius = 3f * density
                    setColor(dotColor)
                }
                val lp = LinearLayout.LayoutParams(w.roundToInt(), h.roundToInt()).apply {
                    marginStart = (3f * density).roundToInt()
                    marginEnd = (3f * density).roundToInt()
                }
                layoutParams = lp
            }
            dotsLayout.addView(dot)
        }
    }

    fun updatePages(updated: List<WidgetPanelPage>) {
        val next = WidgetPanelDefaults.effectivePages(updated)
            .map { WidgetPanelGridLogic.fitPageToGrid(it) }
        if (next == pages) {
            // 内容未变（典型是 show 之后 settings 流的首次回灌）：只刷新指示器与背景，
            // 否则刚绑好的卡片会立刻把所有系统小组件/应用图标重做一遍，首帧白等几百毫秒。
            updateDots()
            updateHeader()
            applyCardBackground()
            return
        }
        val previousPages = pages
        val previousIndex = currentPageIndex
        // 外部（设置页/别的入口）改了这一页的内容：之前那份整理快照已经过期，撤销必须作废。
        hideUndoBar()
        pages = next.toMutableList()
        // 按页 id 重新定位：前面删了一页时，index 会指到别的页上。
        val relocated = currentPageId
            ?.let { id -> next.indexOfFirst { it.id.toString() == id } }
            ?: -1
        currentPageIndex = if (relocated >= 0) {
            relocated
        } else {
            previousIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        }
        currentPageId = pages.getOrNull(currentPageIndex)?.id?.toString()
        notifyPageStructureChanged(previousPages)
        if (currentPageIndex != previousIndex) {
            pager.setCurrentPageIndex(currentPageIndex)
        }
        updateDots()
        updateHeader()
        applyCardBackground()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
    }

    private fun persist(updated: List<WidgetPanelPage>) {
        // 与 updatePages 用同一套归一化：设置回流时 updatePages 才能判定"内容没变"而跳过整页重建。
        pages = WidgetPanelDefaults.effectivePages(updated)
            .map { WidgetPanelGridLogic.fitPageToGrid(it) }
            .toMutableList()
        onSavePages(updated)
        updateDots()
        updateHeader()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
    }

    private fun launchWidgetPicker(pageIndex: Int) {
        WidgetPickerTrampoline.launch(
            context = hostContext,
            pageIndex = pageIndex,
            pagesProvider = { pages },
            onAdded = { appWidgetId ->
                val updated = WidgetPanelMutator.addWidgetToPage(
                    hostContext,
                    pages,
                    pageIndex,
                    appWidgetId,
                )
                if (updated != null) {
                    persist(updated)
                    rebindPageCanvas(pageIndex)
                }
            },
            onAppAdded = { packageName, className, label, cloneUserId ->
                val updated = WidgetPanelMutator.addAppToPage(
                    hostContext,
                    pages,
                    pageIndex,
                    packageName,
                    className,
                    label,
                    cloneUserId,
                )
                if (updated != null) {
                    persist(updated)
                    rebindPageCanvas(pageIndex)
                }
            },
            onShortcutAdded = { packageName, shortcutId, label, intentUri ->
                val updated = WidgetPanelMutator.addShortcutToPage(
                    hostContext,
                    pages,
                    pageIndex,
                    packageName,
                    shortcutId,
                    label,
                    intentUri,
                )
                if (updated != null) {
                    persist(updated)
                    rebindPageCanvas(pageIndex)
                }
            },
            onActionAdded = { actionPayload, label ->
                val updated = WidgetPanelMutator.addActionToPage(
                    hostContext,
                    pages,
                    pageIndex,
                    actionPayload,
                    label,
                )
                if (updated != null) {
                    persist(updated)
                    rebindPageCanvas(pageIndex)
                }
            },
            onPagesChanged = { updatedPages ->
                val previousPages = pages
                this.pages = updatedPages.toMutableList()
                persist(updatedPages)
                notifyPageStructureChanged(previousPages)
            },
        )
    }

    companion object {
        private const val PANEL_PADDING_DP = 12f
        private const val PANEL_INNER_PADDING_DP = 4f
        /** 「已整理 · 撤销」气泡停留时长。 */
        private const val UNDO_TIMEOUT_MS = 3000L
        private const val TAG = "WidgetPopupCard"
    }
}
