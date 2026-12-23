package com.slideindex.app.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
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

    private val density = resources.displayMetrics.density

    internal var cardView: WidgetPopupCardLayout? = null
    internal val guideView = WidgetLayoutGuideView(context)
    internal val topCapsuleView = WidgetEditTopCapsuleView(context)
    internal val rowStepperView = WidgetAdjustRowStepperView(context)

    private val floatingFabBar: LinearLayout
    private val tidyFab: ImageView
    private val addFab: ImageView
    private val undoBar: TextView
    private val statusToastView: TextView
    private val hideToastRunnable = Runnable { statusToastView.visibility = View.GONE }
    private var stackManageSheet: WidgetStackManageSheet? = null
    private var stackRemoveSheet: WidgetStackRemoveSheet? = null

    private val adjustController = WidgetLayoutAdjustController(this)
    private var topInsetPx = (32f * density).roundToInt()
    private var bottomInsetPx = (24f * density).roundToInt()
    private var touchDelegatedToChrome = false
    private val hitRect = Rect()

    val isAdjustLayoutMode: Boolean
        get() = cardView?.isAdjustLayoutMode == true

    val isEditMode: Boolean
        get() = cardView?.isEditMode == true

    init {
        setBackgroundColor(Color.TRANSPARENT)

        val fabSize = (50f * density).roundToInt()
        val tidySize = (44f * density).roundToInt()
        val fabSpacing = (12f * density).roundToInt()

        floatingFabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        tidyFab = createFloatingFab(
            iconRes = R.drawable.ic_widget_tidy,
            bgColor = 0xFF10B981.toInt(),
            cornerRadiusDp = 22f,
            contentDescription = context.getString(R.string.widget_panel_tidy),
        ) { cardView?.tidyCurrentPage() }
        floatingFabBar.addView(
            tidyFab,
            LinearLayout.LayoutParams(tidySize, tidySize).apply { marginEnd = fabSpacing },
        )

        addFab = createFloatingFab(
            iconRes = R.drawable.ic_widget_add,
            bgColor = 0xFF3B82F6.toInt(),
            cornerRadiusDp = 16f,
            contentDescription = context.getString(R.string.widget_panel_add_widget),
        ) { cardView?.launchAddWidgetForCurrentPage() }
        floatingFabBar.addView(addFab, LinearLayout.LayoutParams(fabSize, fabSize))

        undoBar = TextView(context).apply {
            text = context.getString(R.string.widget_panel_tidy_undo)
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            val hPad = (12f * density).roundToInt()
            val vPad = (7f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                cornerRadius = 16f * density
                setColor(0xD9111827.toInt())
            }
            elevation = 6f * density
            visibility = View.GONE
            isClickable = true
            setOnClickListener { cardView?.undoLastTidy() }
        }

        statusToastView = TextView(context).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            val hPad = (14f * density).roundToInt()
            val vPad = (7f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                cornerRadius = 16f * density
                setColor(0xD9111827.toInt())
            }
            elevation = 10f * density
            visibility = View.GONE
        }

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            topInsetPx = bars.top.coerceAtLeast((24f * density).roundToInt())
            bottomInsetPx = bars.bottom.coerceAtLeast((16f * density).roundToInt())
            applyChromeInsets()
            insets
        }
    }

    private fun createFloatingFab(
        iconRes: Int,
        bgColor: Int,
        cornerRadiusDp: Float,
        contentDescription: CharSequence?,
        onClick: () -> Unit,
    ): ImageView = ImageView(context).apply {
        setImageResource(iconRes)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = (11f * density).roundToInt()
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            cornerRadius = cornerRadiusDp * density
            setColor(bgColor)
        }
        elevation = 8f * density
        this.contentDescription = contentDescription
        setOnClickListener { onClick() }
    }

    /** 统一装配三层视图：guide（底）→ card（中）→ 顶栏胶囊 / 步进器 / 全局 FAB / Toast（顶）。 */
    fun attachCard(card: WidgetPopupCardLayout, cardLp: LayoutParams) {
        removeAllViews()
        cardView = card

        addView(guideView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(card, cardLp)

        val capsuleLp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = topInsetPx + (10f * density).roundToInt()
            marginStart = (16f * density).roundToInt()
            marginEnd = (16f * density).roundToInt()
        }
        addView(topCapsuleView, capsuleLp)

        addView(
            rowStepperView,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.START
            },
        )

        addView(
            floatingFabBar,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                marginEnd = (20f * density).roundToInt()
                bottomMargin = bottomInsetPx + (24f * density).roundToInt()
            },
        )

        addView(
            undoBar,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                marginStart = (20f * density).roundToInt()
                bottomMargin = bottomInsetPx + (28f * density).roundToInt()
            },
        )

        addView(
            statusToastView,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = topInsetPx + (64f * density).roundToInt()
            },
        )

        wireCallbacks(card)
    }

    private fun applyChromeInsets() {
        (topCapsuleView.layoutParams as? LayoutParams)?.let { lp ->
            lp.topMargin = topInsetPx + (10f * density).roundToInt()
            topCapsuleView.layoutParams = lp
        }
        (floatingFabBar.layoutParams as? LayoutParams)?.let { lp ->
            lp.bottomMargin = bottomInsetPx + (24f * density).roundToInt()
            floatingFabBar.layoutParams = lp
        }
        (undoBar.layoutParams as? LayoutParams)?.let { lp ->
            lp.bottomMargin = bottomInsetPx + (28f * density).roundToInt()
            undoBar.layoutParams = lp
        }
        (statusToastView.layoutParams as? LayoutParams)?.let { lp ->
            lp.topMargin = topInsetPx + (64f * density).roundToInt()
            statusToastView.layoutParams = lp
        }
        stackManageSheet?.applyBottomInset(bottomInsetPx)
        stackRemoveSheet?.applyBottomInset(bottomInsetPx)
        repositionRowStepper()
    }

    private fun wireCallbacks(card: WidgetPopupCardLayout) {
        topCapsuleView.onEnterAdjustLayout = { card.enterAdjustLayoutMode() }
        topCapsuleView.onResetLayout = {
            adjustController.triggerHeavyClick()
            card.resetAdjustDraft()
        }
        topCapsuleView.onDone = {
            if (card.isAdjustLayoutMode) {
                card.commitAdjustLayoutMode(exitEdit = true)
            } else {
                card.setEditMode(false)
            }
        }
        topCapsuleView.onOpenSettings = {
            card.openCurrentPageSettings()
        }
        topCapsuleView.onApplySync = { selection ->
            card.applySyncSelection(selection)
        }

        rowStepperView.onRowCountStep = { delta ->
            adjustController.triggerHeavyClick()
            card.stepAdjustRowCount(delta)
        }
        rowStepperView.onScrubStateChanged = { active ->
            topCapsuleView.setGestureActive(active)
            guideView.updateInteractionState(
                if (active) LayoutAdjustMode.SCRUB_ROWS else LayoutAdjustMode.NONE,
                null,
                null,
            )
        }
        rowStepperView.onScrubRowCount = { newRows ->
            adjustController.triggerHeavyClick()
            card.setAdjustRowCount(newRows)
        }

        card.onUndoBarVisibilityChanged = { visible ->
            undoBar.visibility = if (visible) View.VISIBLE else View.GONE
        }
        card.onShowStatusMessage = { msg ->
            showStatusToast(msg)
        }
        card.onStackManageRequested = { canvas, stackId, pageIndex ->
            showStackManageSheet(card, canvas, stackId, pageIndex)
        }
        card.onStackRemoveRequested = { canvas, stackId, item, count ->
            showStackRemoveSheet(canvas, stackId, item, count)
        }
        card.onEditStateChanged = { edit, adjust, allPages, currentPageId ->
            topCapsuleView.updateMode(edit, adjust, allPages, currentPageId)
            floatingFabBar.visibility = if (edit && !adjust) View.VISIBLE else View.GONE
            guideView.visibility = if (adjust) View.VISIBLE else View.GONE
            rowStepperView.visibility = if (adjust) View.VISIBLE else View.GONE
            if (!adjust) {
                adjustController.reset()
                guideView.updateInteractionState(LayoutAdjustMode.NONE, null, null)
                topCapsuleView.setGestureActive(false)
            } else {
                syncGuideAndStepperFromCard(null)
            }
        }
        card.onAdjustGeometryUpdated = { hudMessage ->
            syncGuideAndStepperFromCard(hudMessage)
        }

        adjustController.callback = object : WidgetLayoutAdjustController.Callback {
            override fun currentDraft(): WidgetPanelLayoutDraft = card.requireCurrentAdjustDraft()

            override fun currentPanelRectPx(): FloatArray = floatArrayOf(
                card.left.toFloat(),
                card.top.toFloat(),
                card.right.toFloat(),
                card.bottom.toFloat(),
            )

            override fun currentCellWidthDp(): Float = card.currentResolvedCellWidthDp()

            override fun topInsetDp(): Float = (topInsetPx / density) + 8f

            override fun bottomInsetDp(): Float = (bottomInsetPx / density) + 8f

            override fun currentHiddenCount(cols: Int, rows: Int): Int =
                card.currentPageHiddenCount(cols, rows)

            override fun onDraftPreview(
                draft: WidgetPanelLayoutDraft,
                mode: LayoutAdjustMode,
                snapXRatio: Float?,
                snapYRatio: Float?,
                hudMessage: String?,
                smoothCellWidthDp: Float?,
                smoothLeftDp: Float?,
                smoothTopDp: Float?,
            ) {
                card.previewAdjustDraft(
                    draft = draft,
                    hudMessage = hudMessage,
                    smoothCellWidthDp = smoothCellWidthDp,
                    smoothLeftDp = smoothLeftDp,
                    smoothTopDp = smoothTopDp,
                )
                guideView.updateInteractionState(mode, snapXRatio, snapYRatio)
            }

            override fun onGestureActiveChanged(active: Boolean) {
                topCapsuleView.setGestureActive(active)
            }
        }
    }

    fun showStatusToast(message: String) {
        statusToastView.text = message
        statusToastView.visibility = View.VISIBLE
        statusToastView.removeCallbacks(hideToastRunnable)
        statusToastView.postDelayed(hideToastRunnable, STATUS_TOAST_MS)
    }

    private fun showStackManageSheet(
        card: WidgetPopupCardLayout,
        canvas: WidgetCanvasLayout,
        stackId: String,
        pageIndex: Int,
    ) {
        dismissStackManageSheetImmediate()
        val sheet = WidgetStackManageSheet(
            context = context,
            hostContext = card.sheetHostContext(),
            stackId = stackId,
            itemsProvider = {
                val page = canvas.canvasPage
                page?.let { WidgetPanelStackLogic.stackItems(it, stackId) }.orEmpty()
            },
            activeIndexProvider = { canvas.activeStackIndex(stackId) },
            onSelectIndex = { index -> canvas.setActiveStackIndex(stackId, index) },
            onReorder = { orderedIds -> canvas.reorderStackAndCommit(stackId, orderedIds) },
            onAddItem = { card.launchAddWidgetForPage(pageIndex, stackId) },
            onEditItem = { editedItem ->
                if (editedItem.itemType == ITEM_TYPE_WIDGET) {
                    card.openWidgetConfigure(editedItem.appWidgetId)
                } else {
                    card.openItemEditor(pageIndex, editedItem)
                }
            },
            onEjectItem = { widgetId -> canvas.ejectStackItemAndCommit(stackId, widgetId) },
            onDeleteItem = { widgetId -> canvas.removeStackSingleItemAndCommit(stackId, widgetId) },
            onToggleLoop = { canvas.toggleStackLoopAndCommit(stackId) },
            onDissolve = { canvas.dissolveStackAndCommit(stackId) },
            onDismiss = { dismissStackManageSheetImmediate() },
        )
        sheet.applyBottomInset(bottomInsetPx)
        stackManageSheet = sheet
        addView(sheet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        sheet.playEnterAnimation()
    }

    private fun showStackRemoveSheet(
        canvas: WidgetCanvasLayout,
        stackId: String,
        item: WidgetPanelItem,
        count: Int,
    ) {
        dismissStackManageSheetImmediate()
        dismissStackRemoveSheetImmediate()
        val title = item.label.ifBlank {
            when (item.itemType) {
                ITEM_TYPE_COMPONENT -> context.getString(R.string.widget_type_builtin_component)
                ITEM_TYPE_WIDGET -> context.getString(R.string.widget_type_system_widget)
                ITEM_TYPE_ACTION -> context.getString(R.string.widget_type_action)
                ITEM_TYPE_SHORTCUT -> context.getString(R.string.widget_type_shortcut)
                else -> item.packageName.ifBlank { context.getString(R.string.widget_type_component) }
            }
        }
        val sheet = WidgetStackRemoveSheet(
            context = context,
            itemTitle = title,
            stackCount = count,
            onRemoveCurrent = { canvas.removeStackSingleItemAndCommit(stackId, item.appWidgetId) },
            onDissolveStack = { canvas.dissolveStackAndCommit(stackId) },
            onDeleteAll = { canvas.deleteStackAndCommit(stackId) },
            onDismiss = { dismissStackRemoveSheetImmediate() },
        )
        sheet.applyBottomInset(bottomInsetPx)
        stackRemoveSheet = sheet
        addView(sheet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        sheet.playEnterAnimation()
    }

    private fun dismissStackRemoveSheetImmediate() {
        val sheet = stackRemoveSheet ?: return
        stackRemoveSheet = null
        removeView(sheet)
    }

    private fun dismissStackManageSheetImmediate() {
        val sheet = stackManageSheet ?: return
        stackManageSheet = null
        removeView(sheet)
    }

    internal fun syncGuideAndStepperFromCard(hudMessage: String?) {
        val card = cardView ?: return
        if (!card.isAdjustLayoutMode) return
        val draft = card.requireCurrentAdjustDraft()
        val hidden = card.currentPageHiddenCount(draft.columnCount, draft.rowCount)
        val effectiveHud = hudMessage ?: if (hidden > 0) {
            context.getString(R.string.widget_popup_adjust_hud, hidden)
        } else {
            null
        }
        rowStepperView.updateState(draft.rowCount, effectiveHud)
        post {
            if (!isAttachedToWindow || !card.isAdjustLayoutMode) return@post
            syncGuideGeometry(card)
            repositionRowStepper()
        }
    }

    private fun syncGuideGeometry(card: WidgetPopupCardLayout) {
        val (originX, originY, stepPx) = card.resolveGridGuideMetrics(guideView)
        guideView.updateGeometry(
            left = card.left.toFloat(),
            top = card.top.toFloat(),
            right = card.right.toFloat(),
            bottom = card.bottom.toFloat(),
            cellStepPx = stepPx,
            cornerRadiusPx = card.cardCornerRadiusPx,
            gridOriginX = originX,
            gridOriginY = originY,
        )
    }

    private fun repositionRowStepper() {
        val card = cardView ?: return
        if (rowStepperView.visibility != View.VISIBLE || width <= 0 || height <= 0) return
        rowStepperView.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST),
        )
        val sw = rowStepperView.measuredWidth
        val sh = rowStepperView.measuredHeight
        val centerX = (card.left + card.right) / 2f
        val centerY = (card.top + card.bottom) / 2f
        val marginH = (12f * density).roundToInt()
        val minTop = topInsetPx + (64f * density).roundToInt()
        val maxTop = (height - bottomInsetPx - sh - marginH).coerceAtLeast(minTop)
        val targetLeft = (centerX - sw / 2f).roundToInt().coerceIn(marginH, (width - sw - marginH).coerceAtLeast(marginH))
        val targetTop = (centerY - sh / 2f).roundToInt().coerceIn(minTop, maxTop)

        val lp = rowStepperView.layoutParams as? LayoutParams ?: return
        if (lp.marginStart != targetLeft || lp.topMargin != targetTop) {
            lp.marginStart = targetLeft
            lp.topMargin = targetTop
            rowStepperView.layoutParams = lp
        }
    }

    private fun isPointInVisibleView(view: View, x: Float, y: Float): Boolean {
        if (view.visibility != View.VISIBLE) return false
        view.getHitRect(hitRect)
        return hitRect.contains(x.roundToInt(), y.roundToInt())
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (stackManageSheet != null || stackRemoveSheet != null) {
            return false
        }
        if (isAdjustLayoutMode) {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                touchDelegatedToChrome = isPointInVisibleView(topCapsuleView, ev.x, ev.y) ||
                    isPointInVisibleView(rowStepperView, ev.x, ev.y)
            }
            if (touchDelegatedToChrome) {
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                    touchDelegatedToChrome = false
                }
                return false
            }
            return true
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (stackManageSheet != null || stackRemoveSheet != null) {
            return super.onTouchEvent(event)
        }
        if (isAdjustLayoutMode) {
            return adjustController.onTouchEvent(event)
        }
        val card = cardView ?: return super.onTouchEvent(event)
        val x = event.x
        val y = event.y
        if (isPointInVisibleView(topCapsuleView, x, y) ||
            isPointInVisibleView(floatingFabBar, x, y) ||
            isPointInVisibleView(undoBar, x, y)
        ) {
            return super.onTouchEvent(event)
        }
        if (x < card.left || x > card.right || y < card.top || y > card.bottom) {
            if (event.action == MotionEvent.ACTION_UP) {
                if (!isEditMode) {
                    onDismissOutside()
                }
                performClick()
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val card = cardView ?: return
        if (card.isAdjustLayoutMode) {
            syncGuideGeometry(card)
            repositionRowStepper()
        }
    }

    override fun onDetachedFromWindow() {
        statusToastView.removeCallbacks(hideToastRunnable)
        super.onDetachedFromWindow()
    }

    companion object {
        private const val STATUS_TOAST_MS = 2200L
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
        WidgetPanelDefaults.effectivePages(settings.widgetPanelPages).toMutableList()

    private var editMode = false
    private var adjustLayoutMode = false
    private var adjustInitialDraft: WidgetPanelLayoutDraft? = null
    private var adjustCurrentDraft: WidgetPanelLayoutDraft? = null
    private var adjustSnapshotPage: WidgetPanelPage? = null

    /** 双指缩放过程中的无级预览几何（dp）；仅在 active pinch 时非空。 */
    var smoothPinchCellWidthDp: Float? = null
        private set
    var smoothPinchLeftDp: Float? = null
        private set
    var smoothPinchTopDp: Float? = null
        private set

    val isEditMode: Boolean get() = editMode
    val isAdjustLayoutMode: Boolean get() = adjustLayoutMode
    val cardCornerRadiusPx: Float get() = cornerRadiusPx

    private var currentPageIndex = initialPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    /**
     * 当前页 id：设置回流（[updatePages]）时按 id 重新定位。
     * 只按 index 的话，前面删掉一页就会把用户正在看的页顶到别的页上。
     */
    private var currentPageId: String? = pages.getOrNull(currentPageIndex)?.id?.toString()
    /** 应用/快捷方式/动作格子是否显示名称（全局设置，见 WidgetPanelSettings.widgetPanelShowLabels）。 */
    private var showLabels = settings.widgetPanelShowLabels

    private val headerTextView: TextView
    private val recyclerContainer: FrameLayout
    private val recyclerView: RecyclerView
    private val adapter: WidgetPageAdapter
    private val dotsLayout: LinearLayout
    private var tidyUndoPage: WidgetPanelPage? = null
    private val hideUndoRunnable = Runnable { hideUndoBar() }

    private val density = resources.displayMetrics.density
    private var cornerRadiusPx = OverlayMaterialSpec.DEFAULT.cornerRadiusPx(density)

    /**
     * 当前页几何变化（切页、列数/单元宽度/可见行数改动）时回调，
     * 让浮窗按新页面重算整卡尺寸，避免内容宽于旧卡宽而被裁掉一列。
     */
    var onPageMetricsChanged: ((WidgetPanelPage) -> Unit)? = null
    var onEditStateChanged: ((editMode: Boolean, adjustMode: Boolean, pages: List<WidgetPanelPage>, currentPageId: Long) -> Unit)? = null
    var onAdjustGeometryUpdated: ((hudMessage: String?) -> Unit)? = null
    var onUndoBarVisibilityChanged: ((Boolean) -> Unit)? = null
    var onShowStatusMessage: ((String) -> Unit)? = null
    var onOpenPageSettings: ((pageId: Long) -> Unit)? = null
    var onStackManageRequested: ((canvas: WidgetCanvasLayout, stackId: String, pageIndex: Int) -> Unit)? = null
    var onStackRemoveRequested: ((canvas: WidgetCanvasLayout, stackId: String, item: WidgetPanelItem, count: Int) -> Unit)? = null

    internal fun sheetHostContext(): Context = hostContext

    internal fun launchAddWidgetForPage(pageIndex: Int, targetStackId: String? = null) {
        launchWidgetPicker(pageIndex, targetStackId)
    }

    internal fun openItemEditor(pageIndex: Int, editedItem: WidgetPanelItem) {
        val page = pages.getOrNull(pageIndex) ?: return
        val intent = android.content.Intent(
            hostContext,
            com.slideindex.app.MainActivity::class.java,
        ).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(
                com.slideindex.app.MainActivity.EXTRA_NAV_ROUTE,
                "${com.slideindex.app.MainActivity.NAV_ROUTE_WIDGET_PANEL_ITEM_EDIT_PREFIX}${page.id}:${editedItem.appWidgetId}",
            )
        }
        runCatching { hostContext.startActivity(intent) }
        onDismiss()
    }

    internal fun openWidgetConfigure(widgetId: Int) {
        val intent = WidgetConfigureTrampolineActivity.createIntent(hostContext, widgetId)
        runCatching { hostContext.startActivity(intent) }
        onDismiss()
    }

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
        // 空页提示浮在卡片内居中显示，不撑高卡片高度，确保空页外框也严格贴合点阵线。
        addView(
            headerTextView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )

        val layoutMetrics = WidgetPanelLayoutMetrics.compute(
            screenWidthPx = resources.displayMetrics.widthPixels,
            page = pages.getOrElse(currentPageIndex) { WidgetPanelPage() },
            density = density,
            screenHeightPx = resources.displayMetrics.heightPixels,
            isPortrait = isPortraitOrientation(),
        )

        recyclerContainer = FrameLayout(context).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, 12f * density)
                }
            }
            clipToOutline = true
        }
        contentContainer.addView(
            recyclerContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                layoutMetrics.viewportHeightPx,
            ),
        )

        val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        recyclerView = object : RecyclerView(context) {
            private var downX = 0f
            private var downY = 0f
            private var targetPage: WidgetPanelNestedScrollView? = null
            private var targetCard: WidgetCardContainer? = null
            private var yieldedToWidget = false

            override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.x
                        downY = e.y
                        yieldedToWidget = false
                        val pageView = findChildViewUnder(e.x, e.y) as? WidgetPanelNestedScrollView
                        targetPage = pageView
                        targetCard = if (scrollState == SCROLL_STATE_IDLE && pageView != null) {
                            pageView.findCardAtPoint(e.x - pageView.left, e.y - pageView.top)
                        } else {
                            null
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (yieldedToWidget) return false
                        val card = targetCard
                        val page = targetPage
                        if (card != null && page != null) {
                            val dx = e.x - downX
                            val dy = e.y - downY
                            if (kotlin.math.abs(dx) > touchSlop &&
                                kotlin.math.abs(dx) > kotlin.math.abs(dy)
                            ) {
                                val canvas = page.getChildAt(0)
                                val canvasX = (downX - page.left) + page.scrollX - (canvas?.left ?: 0)
                                val canvasY = (downY - page.top) + page.scrollY - (canvas?.top ?: 0)
                                val cardX = canvasX - card.left - card.translationX
                                val cardY = canvasY - card.top - card.translationY
                                if (card.canContentScrollAtPoint(cardX, cardY, 1, dx)) {
                                    yieldedToWidget = true
                                    return false
                                }
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        targetPage = null
                        targetCard = null
                        yieldedToWidget = false
                    }
                }
                return super.onInterceptTouchEvent(e)
            }
        }.apply {
            val circularLm = WidgetCircularPagerLayoutManager().apply {
                onPageSettled = { pos ->
                    if (pos in pages.indices) {
                        if (pos != currentPageIndex) {
                            // 撤销气泡只对「刚整理的那一页」有效：翻了页它指向的页就不是当前页了。
                            hideUndoBar()
                        }
                        currentPageIndex = pos
                        currentPageId = pages[pos].id.toString()
                        updateDots()
                        updateHeader()
                        applyPageMetrics(pages[pos])
                        notifyEditStateChanged()
                    }
                }
            }
            layoutManager = circularLm
            onFlingListener = object : RecyclerView.OnFlingListener() {
                override fun onFling(velocityX: Int, velocityY: Int): Boolean =
                    circularLm.handleFling(velocityX)
            }
            overScrollMode = OVER_SCROLL_NEVER
            setHasFixedSize(true)
        }
        recyclerContainer.addView(
            recyclerView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        adapter = WidgetPageAdapter()
        recyclerView.adapter = adapter
        // 页从 RecyclerView 缓存里回来时不会重新 onBind：编辑态必须在这里补一次，
        // 否则「进编辑态 → 滑到别的页 → 再滑回来」那一页没有编辑 chrome，点空白还会把面板关掉。
        recyclerView.addOnChildAttachStateChangeListener(
            object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) {
                    val scroll = view as? WidgetPanelNestedScrollView ?: return
                    (scroll.getChildAt(0) as? WidgetCanvasLayout)?.let { canvas ->
                        canvas.suppressGridDots = adjustLayoutMode
                        canvas.editMode = editMode && !adjustLayoutMode
                    }
                }

                override fun onChildViewDetachedFromWindow(view: View) = Unit
            },
        )
        // 动作指定了「打开第 N 页」时，第一帧就定位过去（否则会先画第 0 页再跳）。
        if (currentPageIndex > 0) {
            recyclerView.scrollToPosition(currentPageIndex)
        }

        dotsLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        // 分页指示点浮在卡片底边内部，不撑高卡片高度，保证四条边严格贴合点阵线。
        addView(
            dotsLayout,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = (6f * density).roundToInt()
            },
        )

        updateHeader()
        updateDots()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
    }

    private fun isPortraitOrientation(): Boolean =
        resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE

    /** 同步当前页的滚动区高度，并通知浮窗按该页重算整卡尺寸。 */
    fun applyPageMetrics(page: WidgetPanelPage) {
        val smoothCellDp = smoothPinchCellWidthDp
        val viewportHeightPx = if (smoothCellDp != null) {
            val cellPx = (smoothCellDp * density).roundToInt()
            val gridPadPx = (PANEL_INNER_PADDING_DP * density).roundToInt()
            page.visibleRowCount.coerceAtLeast(1) * cellPx + gridPadPx * 2
        } else {
            WidgetPanelLayoutMetrics.compute(
                screenWidthPx = resources.displayMetrics.widthPixels,
                page = page,
                density = density,
                screenHeightPx = resources.displayMetrics.heightPixels,
                isPortrait = isPortraitOrientation(),
            ).viewportHeightPx
        }
        val lp = recyclerContainer.layoutParams as? LinearLayout.LayoutParams
        if (lp != null && lp.height != viewportHeightPx) {
            lp.height = viewportHeightPx
            recyclerContainer.layoutParams = lp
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

    /** 全局开关切换后同步已绑定的页（RecyclerView 只复用当前可见的几页）。 */
    private fun applyShowLabelsToCanvases() {
        for (i in 0 until recyclerView.childCount) {
            val scroll = recyclerView.getChildAt(i) as? WidgetPanelNestedScrollView ?: continue
            (scroll.getChildAt(0) as? WidgetCanvasLayout)?.appLabelsVisible = showLabels
        }
    }

    fun setEditMode(enabled: Boolean) {
        if (!enabled && adjustLayoutMode) {
            cancelAdjustLayoutMode(exitEdit = true)
            return
        }
        if (editMode == enabled) return
        editMode = enabled
        if (enabled) {
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        } else {
            hideUndoBar()
        }
        updateHeader()
        // 就地切编辑 chrome，**不要**整页重绑：`notifyItemRangeChanged` 会让 RecyclerView 重建
        // 每一页的 ViewHolder（新的 NestedScrollView ⇒ scrollY 归零，表现为「长按后回到顶部」），
        // 还会把缓存里的 AppWidgetHostView 从旧容器摘下来重挂（集合型小组件的行点击会失效）。
        applyEditModeToCanvases()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
        notifyEditStateChanged()
    }

    /** 进入「调整布局」模式：与组件编辑分离，切为整屏点阵 + 边框拖柄 + 草稿预览。 */
    fun enterAdjustLayoutMode() {
        if (adjustLayoutMode) return
        if (!editMode) {
            editMode = true
        }
        val page = pages.getOrNull(currentPageIndex) ?: return
        val dm = resources.displayMetrics
        val draft = WidgetPanelLayoutDraft.fromPage(
            page = page,
            screenWidthDp = dm.widthPixels / density,
            screenHeightDp = dm.heightPixels / density,
            isPortrait = isPortraitOrientation(),
        )
        adjustSnapshotPage = page
        adjustInitialDraft = draft
        adjustCurrentDraft = draft
        adjustLayoutMode = true
        hideUndoBar()
        updateHeader()
        applyEditModeToCanvases()
        applyDraftToCardAndCanvas(draft, hudMessage = null)
        notifyEditStateChanged()
    }

    fun requireCurrentAdjustDraft(): WidgetPanelLayoutDraft {
        adjustCurrentDraft?.let { return it }
        val page = pages.getOrElse(currentPageIndex) { WidgetPanelPage() }
        val dm = resources.displayMetrics
        return WidgetPanelLayoutDraft.fromPage(
            page = page,
            screenWidthDp = dm.widthPixels / density,
            screenHeightDp = dm.heightPixels / density,
            isPortrait = isPortraitOrientation(),
        ).also { adjustCurrentDraft = it }
    }

    fun currentResolvedCellWidthDp(): Float {
        smoothPinchCellWidthDp?.let { return it }
        val page = previewPageForCurrentDraft() ?: pages.getOrElse(currentPageIndex) { WidgetPanelPage() }
        val dm = resources.displayMetrics
        return WidgetPanelLayoutMath.resolveMetrics(
            page = page,
            screenWidthDp = dm.widthPixels / density,
            screenHeightDp = dm.heightPixels / density,
            isPortrait = isPortraitOrientation(),
        ).cellWidthDp
    }

    fun currentPageHiddenCount(cols: Int, rows: Int): Int {
        val page = adjustSnapshotPage ?: pages.getOrNull(currentPageIndex) ?: return 0
        return WidgetPanelLayoutMath.countHiddenItems(page.items, cols, rows)
    }

    fun previewAdjustDraft(
        draft: WidgetPanelLayoutDraft,
        hudMessage: String?,
        smoothCellWidthDp: Float? = null,
        smoothLeftDp: Float? = null,
        smoothTopDp: Float? = null,
    ) {
        if (!adjustLayoutMode) return
        adjustCurrentDraft = draft
        smoothPinchCellWidthDp = smoothCellWidthDp
        smoothPinchLeftDp = smoothLeftDp
        smoothPinchTopDp = smoothTopDp
        applyDraftToCardAndCanvas(draft, hudMessage)
    }

    private fun clearSmoothPinchOverrides() {
        smoothPinchCellWidthDp = null
        smoothPinchLeftDp = null
        smoothPinchTopDp = null
        currentCanvas()?.previewCellWidthDpOverride = null
    }

    fun stepAdjustRowCount(delta: Int) {
        if (!adjustLayoutMode) return
        val current = requireCurrentAdjustDraft()
        val nextRows = (current.rowCount + delta).coerceIn(
            WidgetPanelLayoutMath.MIN_ROWS,
            WidgetPanelLayoutMath.MAX_ROWS,
        )
        if (nextRows == current.rowCount) return
        setAdjustRowCount(nextRows)
    }

    fun setAdjustRowCount(newRowCount: Int) {
        if (!adjustLayoutMode) return
        val current = requireCurrentAdjustDraft()
        val clamped = newRowCount.coerceIn(WidgetPanelLayoutMath.MIN_ROWS, WidgetPanelLayoutMath.MAX_ROWS)
        val nextDisplay = current.displayRowCount.coerceAtMost(clamped).coerceAtLeast(WidgetPanelLayoutMath.MIN_DISPLAY_ROWS)
        val nextDraft = current.copy(rowCount = clamped, displayRowCount = nextDisplay)
        val hidden = currentPageHiddenCount(nextDraft.columnCount, nextDraft.rowCount)
        val hud = if (hidden > 0) {
            context.getString(R.string.widget_popup_rows_hidden, clamped, hidden)
        } else {
            context.getString(R.string.widget_popup_rows, clamped)
        }
        previewAdjustDraft(nextDraft, hud)
    }

    /** 重置当前草稿到进入调整态时的初始快照，并留在调整态（对齐报告 6.2）。 */
    fun resetAdjustDraft() {
        if (!adjustLayoutMode) return
        clearSmoothPinchOverrides()
        val initial = adjustInitialDraft ?: return
        adjustCurrentDraft = initial
        applyDraftToCardAndCanvas(initial, hudMessage = null)
        onShowStatusMessage?.invoke(context.getString(R.string.widget_popup_reset_done))
    }

    /** 取消调整态并还原快照（用于系统返回键）。 */
    fun cancelAdjustLayoutMode(exitEdit: Boolean = false) {
        if (!adjustLayoutMode) return
        clearSmoothPinchOverrides()
        val snapshot = adjustSnapshotPage
        adjustLayoutMode = false
        adjustInitialDraft = null
        adjustCurrentDraft = null
        adjustSnapshotPage = null
        if (exitEdit) {
            editMode = false
        }
        if (snapshot != null && currentPageIndex in pages.indices) {
            pages[currentPageIndex] = snapshot
            currentCanvas()?.let { WidgetCanvasLayoutGeometry.applyPageGeometry(it, snapshot) }
            applyPageMetrics(snapshot)
        }
        applyEditModeToCanvases()
        updateHeader()
        notifyEditStateChanged()
    }

    /** 提交调整态草稿（对齐报告 6.1）。 */
    fun commitAdjustLayoutMode(exitEdit: Boolean) {
        if (!adjustLayoutMode) {
            if (exitEdit) setEditMode(false)
            return
        }
        clearSmoothPinchOverrides()
        val original = adjustSnapshotPage ?: pages.getOrNull(currentPageIndex)
        val draft = adjustCurrentDraft
        adjustLayoutMode = false
        adjustInitialDraft = null
        adjustCurrentDraft = null
        adjustSnapshotPage = null

        if (original != null && draft != null && currentPageIndex in pages.indices) {
            val dm = resources.displayMetrics
            val isPortrait = isPortraitOrientation()
            val newPage = draft.applyTo(
                page = original,
                screenWidthDp = dm.widthPixels / density,
                screenHeightDp = dm.heightPixels / density,
                isPortrait = isPortrait,
            )
            val hiddenBefore = WidgetPanelLayoutMath.countHiddenItems(original.items, original.columnCount, original.rowCount)
            val hiddenAfter = WidgetPanelLayoutMath.countHiddenItems(newPage.items, newPage.columnCount, newPage.rowCount)

            if (newPage != original) {
                val updatedPages = pages.toMutableList().also { it[currentPageIndex] = newPage }
                persist(updatedPages)
                currentCanvas()?.let { WidgetCanvasLayoutGeometry.applyPageGeometry(it, newPage) }
            }
            val msg = when {
                hiddenAfter > 0 -> context.getString(R.string.widget_popup_saved_hidden, hiddenAfter)
                hiddenBefore > 0 && hiddenAfter == 0 ->
                    context.getString(R.string.widget_popup_saved_restored)
                else -> context.getString(R.string.widget_popup_saved)
            }
            onShowStatusMessage?.invoke(msg)
        }

        if (exitEdit) {
            editMode = false
        }
        applyEditModeToCanvases()
        updateHeader()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
        notifyEditStateChanged()
    }

    /** 同步当前布局草稿到选中的其他面板（对齐报告 6.3）。 */
    fun applySyncSelection(selection: WidgetEditTopCapsuleView.SyncSelection) {
        if (!adjustLayoutMode || selection.targetPageIds.isEmpty()) return
        if (!selection.syncPositionAndSize && !selection.syncRowsAndColumns) return
        val original = adjustSnapshotPage ?: pages.getOrNull(currentPageIndex) ?: return
        val draft = requireCurrentAdjustDraft()
        val dm = resources.displayMetrics
        val isPortrait = isPortraitOrientation()
        val savedSource = draft.applyTo(
            page = original,
            screenWidthDp = dm.widthPixels / density,
            screenHeightDp = dm.heightPixels / density,
            isPortrait = isPortrait,
        )

        var syncedCount = 0
        var totalHidden = 0
        val updatedPages = pages.mapIndexed { idx, page ->
            when {
                idx == currentPageIndex -> savedSource
                selection.targetPageIds.contains(page.id) -> {
                    val next = WidgetPanelLayoutMath.syncLayoutToTarget(
                        source = savedSource,
                        target = page,
                        syncPositionAndSize = selection.syncPositionAndSize,
                        syncRowsAndColumns = selection.syncRowsAndColumns,
                        isPortrait = isPortrait,
                    )
                    if (next != page) {
                        syncedCount++
                    }
                    totalHidden += WidgetPanelLayoutMath.countHiddenItems(next.items, next.columnCount, next.rowCount)
                    next
                }
                else -> page
            }
        }

        adjustSnapshotPage = savedSource
        adjustInitialDraft = draft
        persist(updatedPages)
        currentCanvas()?.let { WidgetCanvasLayoutGeometry.applyPageGeometry(it, savedSource) }

        val effectiveCount = syncedCount.coerceAtLeast(selection.targetPageIds.size)
        val msg = if (totalHidden > 0) {
            context.getString(R.string.widget_popup_synced_hidden, effectiveCount, totalHidden)
        } else {
            context.getString(R.string.widget_popup_synced, effectiveCount)
        }
        onShowStatusMessage?.invoke(msg)
    }

    /** 顶栏齿轮：若在调整态先保存并退出调整态，再打开当前面板设置页（对齐报告 4.1）。 */
    fun openCurrentPageSettings() {
        val pageId = pages.getOrNull(currentPageIndex)?.id ?: return
        if (adjustLayoutMode) {
            commitAdjustLayoutMode(exitEdit = false)
        }
        onOpenPageSettings?.invoke(pageId)
    }

    fun launchAddWidgetForCurrentPage() {
        launchWidgetPicker(currentPageIndex)
    }

    private fun previewPageForCurrentDraft(): WidgetPanelPage? {
        val base = adjustSnapshotPage ?: pages.getOrNull(currentPageIndex) ?: return null
        val draft = adjustCurrentDraft ?: return base
        val dm = resources.displayMetrics
        return draft.applyTo(
            page = base,
            screenWidthDp = dm.widthPixels / density,
            screenHeightDp = dm.heightPixels / density,
            isPortrait = isPortraitOrientation(),
        )
    }

    private fun applyDraftToCardAndCanvas(draft: WidgetPanelLayoutDraft, hudMessage: String?) {
        val base = adjustSnapshotPage ?: pages.getOrNull(currentPageIndex) ?: return
        val dm = resources.displayMetrics
        val previewPage = draft.applyTo(
            page = base,
            screenWidthDp = dm.widthPixels / density,
            screenHeightDp = dm.heightPixels / density,
            isPortrait = isPortraitOrientation(),
        )
        currentCanvas()?.let { canvas ->
            canvas.previewCellWidthDpOverride = smoothPinchCellWidthDp
            WidgetCanvasLayoutGeometry.applyPageGeometry(canvas, previewPage)
        }
        applyPageMetrics(previewPage)
        onAdjustGeometryUpdated?.invoke(hudMessage)
    }

    private fun notifyEditStateChanged() {
        val pageId = pages.getOrNull(currentPageIndex)?.id ?: 0L
        onEditStateChanged?.invoke(editMode, adjustLayoutMode, pages.toList(), pageId)
    }

    /** 把当前编辑态同步到 RecyclerView 里已经挂着的页。 */
    private fun applyEditModeToCanvases() {
        val canvasEdit = editMode && !adjustLayoutMode
        for (i in 0 until recyclerView.childCount) {
            val scroll = recyclerView.getChildAt(i) as? WidgetPanelNestedScrollView ?: continue
            (scroll.getChildAt(0) as? WidgetCanvasLayout)?.let { canvas ->
                canvas.suppressGridDots = adjustLayoutMode
                canvas.editMode = canvasEdit
            }
        }
    }

    /** 编辑态顶部 header 已移至全屏胶囊，空态提示也已改为居中浮层，不再撑高卡片。 */
    fun editHeaderExtraHeightPx(): Int = 0

    /**
     * 解析当前页内部图标网格相对于 [referenceView] 的真实原点 (originX, originY) 与实际步长 stepPx，
     * 供全屏参考点阵与图标格严格对齐（包含 12dp 面板内边距、4dp 画布内边距、标题高度及滚动偏移）。
     */
    internal fun resolveGridGuideMetrics(referenceView: View): Triple<Float, Float, Float> {
        val canvas = currentCanvas()
        if (canvas != null && canvas.isAttachedToWindow && canvas.width > 0 && canvas.gridStepPx > 0) {
            val canvasLoc = IntArray(2)
            val refLoc = IntArray(2)
            canvas.getLocationInWindow(canvasLoc)
            referenceView.getLocationInWindow(refLoc)
            val originX = (canvasLoc[0] - refLoc[0] + canvas.paddingLeft).toFloat()
            val originY = (canvasLoc[1] - refLoc[1] + canvas.paddingTop).toFloat()
            return Triple(originX, originY, canvas.gridStepPx.toFloat())
        }
        val insetPx = (PANEL_PADDING_DP + PANEL_INNER_PADDING_DP) * density
        val fallbackStepPx = currentResolvedCellWidthDp() * density
        return Triple(
            left + insetPx,
            top + insetPx + editHeaderExtraHeightPx(),
            fallbackStepPx,
        )
    }

    /** 当前页已布局的画布；没有则返回 null（切页动画中/尚未布局）。 */
    private fun currentCanvas(): WidgetCanvasLayout? {
        val itemView = recyclerView.findViewHolderForLayoutPosition(currentPageIndex)?.itemView
            ?: return null
        val scroll = itemView as? WidgetPanelNestedScrollView ?: return null
        return scroll.getChildAt(0) as? WidgetCanvasLayout
    }

    /**
     * 「整理」：把当前页按阅读顺序往上聚拢，消掉删删拖拖留下的空洞。
     */
    internal fun tidyCurrentPage() {
        val canvas = currentCanvas() ?: return
        if (canvas.draggingChild != null ||
            canvas.canvasInteractionActive ||
            canvas.anyChildPreviewingResize()
        ) {
            return
        }
        val page = canvas.canvasPage ?: pages.getOrNull(currentPageIndex) ?: return
        val compacted = WidgetPanelGridLogic.compactPage(page)
        if (compacted === page) {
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
        onUndoBarVisibilityChanged?.invoke(true)
        removeCallbacks(hideUndoRunnable)
        postDelayed(hideUndoRunnable, UNDO_TIMEOUT_MS)
    }

    private fun hideUndoBar() {
        removeCallbacks(hideUndoRunnable)
        onUndoBarVisibilityChanged?.invoke(false)
        tidyUndoPage = null
    }

    /** 撤销上一次「整理」：把整理前的页面原样提交回去（同样走 commit，不重绑）。 */
    internal fun undoLastTidy() {
        val page = tidyUndoPage ?: return
        val canvas = currentCanvas() ?: return
        if (page.id != canvas.canvasPage?.id) {
            hideUndoBar()
            return
        }
        hideUndoBar()
        canvas.commitPageChange(page)
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun notifyAllPagesChanged() {
        if (pages.isEmpty()) return
        adapter.notifyItemRangeChanged(0, pages.size)
    }

    private fun notifyPageStructureChanged(previousSize: Int) {
        val newSize = pages.size
        when {
            previousSize == newSize -> notifyAllPagesChanged()
            newSize > previousSize -> {
                if (previousSize > 0) {
                    adapter.notifyItemRangeChanged(0, previousSize)
                }
                adapter.notifyItemRangeInserted(previousSize, newSize - previousSize)
            }
            else -> {
                adapter.notifyItemRangeRemoved(newSize, previousSize - newSize)
                if (newSize > 0) {
                    adapter.notifyItemRangeChanged(0, newSize)
                }
            }
        }
    }

    private fun updateHeader() {
        val page = pages.getOrElse(currentPageIndex) { WidgetPanelPage() }
        when {
            !editMode && !adjustLayoutMode && page.items.isEmpty() -> {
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
        if (adjustLayoutMode) return
        val next = WidgetPanelDefaults.effectivePages(updated)
        if (next == pages) {
            updateDots()
            updateHeader()
            applyCardBackground()
            return
        }
        val previousSize = pages.size
        val previousIndex = currentPageIndex
        hideUndoBar()
        pages = next.toMutableList()
        val relocated = currentPageId
            ?.let { id -> next.indexOfFirst { it.id.toString() == id } }
            ?: -1
        currentPageIndex = if (relocated >= 0) {
            relocated
        } else {
            previousIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        }
        currentPageId = pages.getOrNull(currentPageIndex)?.id?.toString()
        notifyPageStructureChanged(previousSize)
        if (currentPageIndex != previousIndex) {
            recyclerView.scrollToPosition(currentPageIndex)
        }
        updateDots()
        updateHeader()
        applyCardBackground()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
        notifyEditStateChanged()
    }

    private fun persist(updated: List<WidgetPanelPage>) {
        pages = WidgetPanelDefaults.effectivePages(updated).toMutableList()
        onSavePages(pages.toList())
        updateDots()
        updateHeader()
        applyPageMetrics(pages.getOrElse(currentPageIndex) { WidgetPanelPage() })
        notifyEditStateChanged()
    }

    private fun mergeNewItemIntoStackIfNeeded(
        beforePages: List<WidgetPanelPage>,
        afterPages: List<WidgetPanelPage>,
        pageIndex: Int,
        targetStackId: String?,
    ): List<WidgetPanelPage> {
        if (targetStackId.isNullOrBlank()) return afterPages
        val afterPage = afterPages.getOrNull(pageIndex) ?: return afterPages
        val beforeIds = beforePages.getOrNull(pageIndex)?.items?.mapTo(mutableSetOf()) { it.appWidgetId }.orEmpty()
        val newItem = afterPage.items.lastOrNull { it.appWidgetId !in beforeIds } ?: return afterPages
        val existingTarget = WidgetPanelStackLogic.stackItems(afterPage, targetStackId).firstOrNull()
            ?: return afterPages
        val mergedPage = WidgetPanelStackLogic.stackOnto(
            page = afterPage,
            sourceId = newItem.appWidgetId,
            targetId = existingTarget.appWidgetId,
        )
        return WidgetPanelMutator.replacePage(afterPages, pageIndex, mergedPage)
    }

    private fun syncPageInPlace(pageIndex: Int) {
        val page = pages.getOrNull(pageIndex) ?: return
        val itemView = recyclerView.findViewHolderForLayoutPosition(pageIndex)?.itemView
        val scroll = itemView as? WidgetPanelNestedScrollView
        val canvas = scroll?.getChildAt(0) as? WidgetCanvasLayout
        if (canvas != null) {
            canvas.canvasPage = page
            canvas.lastBindKey = WidgetCanvasLayoutGeometry.bindKeyFor(page)
            WidgetCanvasLayoutGeometry.syncItemsFromPage(canvas, page)
            canvas.syncDynamicRowCount()
            canvas.requestLayout()
            canvas.invalidate()
        } else {
            adapter.notifyItemChanged(pageIndex)
        }
    }

    private fun launchWidgetPicker(pageIndex: Int, targetStackId: String? = null) {
        WidgetPickerTrampoline.launch(
            context = hostContext,
            pageIndex = pageIndex,
            pagesProvider = { pages },
            onAdded = { appWidgetId ->
                val before = pages
                val updated = WidgetPanelMutator.addWidgetToPage(
                    hostContext,
                    before,
                    pageIndex,
                    appWidgetId,
                )?.let { mergeNewItemIntoStackIfNeeded(before, it, pageIndex, targetStackId) }
                if (updated != null) {
                    persist(updated)
                    syncPageInPlace(pageIndex)
                }
            },
            onAppAdded = { packageName, className, label, cloneUserId ->
                val before = pages
                val updated = WidgetPanelMutator.addAppToPage(
                    hostContext,
                    before,
                    pageIndex,
                    packageName,
                    className,
                    label,
                    cloneUserId,
                )?.let { mergeNewItemIntoStackIfNeeded(before, it, pageIndex, targetStackId) }
                if (updated != null) {
                    persist(updated)
                    syncPageInPlace(pageIndex)
                }
            },
            onShortcutAdded = { packageName, shortcutId, label, intentUri ->
                val before = pages
                val updated = WidgetPanelMutator.addShortcutToPage(
                    hostContext,
                    before,
                    pageIndex,
                    packageName,
                    shortcutId,
                    label,
                    intentUri,
                )?.let { mergeNewItemIntoStackIfNeeded(before, it, pageIndex, targetStackId) }
                if (updated != null) {
                    persist(updated)
                    syncPageInPlace(pageIndex)
                }
            },
            onActionAdded = { actionPayload, label ->
                val before = pages
                val updated = WidgetPanelMutator.addActionToPage(
                    hostContext,
                    before,
                    pageIndex,
                    actionPayload,
                    label,
                )?.let { mergeNewItemIntoStackIfNeeded(before, it, pageIndex, targetStackId) }
                if (updated != null) {
                    persist(updated)
                    syncPageInPlace(pageIndex)
                }
            },
            onPagesChanged = { updatedPages ->
                val previousSize = pages.size
                this.pages = updatedPages.toMutableList()
                persist(updatedPages)
                notifyPageStructureChanged(previousSize)
            },
        )
    }

    private inner class WidgetPageAdapter : RecyclerView.Adapter<WidgetPageViewHolder>() {

        override fun getItemCount(): Int = pages.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WidgetPageViewHolder {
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
            }
            scrollView.addView(
                canvasLayout,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            return WidgetPageViewHolder(scrollView, canvasLayout)
        }

        override fun onBindViewHolder(holder: WidgetPageViewHolder, position: Int) {
            val page = pages[position]
            val canvas = holder.canvasLayout

            canvas.onLongPressBlank = { setEditMode(true) }
            canvas.onTapBlank = { if (!editMode) onDismiss() }
            canvas.onPageCommitted = { committedPage ->
                persist(WidgetPanelMutator.replacePage(pages, position, committedPage))
            }
            canvas.onItemRemoved = { widgetId ->
                // 画布自己已经把被删的那张卡摘掉了，这里只需要持久化；
                // 再 notifyItemChanged 会让整页重新 bind（removeAllViews + 重建所有卡），
                // 表现为"其他小组件先消失再浮现"。
                val updated = WidgetPanelMutator.removeWidgetFromPage(hostContext, pages, position, widgetId).let { list ->
                    val pageNow = list.getOrNull(position) ?: return@let list
                    WidgetPanelMutator.replacePage(
                        list,
                        position,
                        WidgetPanelStackLogic.normalizeSingleItemStacks(pageNow),
                    )
                }
                persist(updated)
            }
            canvas.onStackHintChanged = { hint ->
                if (hint != null) onShowStatusMessage?.invoke(hint)
            }
            canvas.onStackManageRequested = { stackId ->
                this@WidgetPopupCardLayout.onStackManageRequested?.invoke(canvas, stackId, position)
            }
            canvas.onStackRemoveRequested = { stackId, removedItem, count ->
                this@WidgetPopupCardLayout.onStackRemoveRequested?.invoke(canvas, stackId, removedItem, count)
            }
            canvas.onItemEditRequested = { editedItem ->
                openItemEditor(position, editedItem)
            }
            canvas.onConfigureWidget = { widgetId ->
                openWidgetConfigure(widgetId)
            }
            canvas.onAddWidgetRequested = { launchWidgetPicker(position) }
            canvas.appLabelsVisible = showLabels
            canvas.suppressGridDots = adjustLayoutMode
            canvas.editMode = editMode && !adjustLayoutMode
            canvas.bind(page, hostContext)
        }
    }

    private class WidgetPageViewHolder(
        val scrollView: NestedScrollView,
        val canvasLayout: WidgetCanvasLayout,
    ) : RecyclerView.ViewHolder(scrollView)

    companion object {
        private const val PANEL_PADDING_DP = 0f
        private const val PANEL_INNER_PADDING_DP = 0f
        /** 「已整理 · 撤销」气泡停留时长。 */
        private const val UNDO_TIMEOUT_MS = 3000L
        private const val TAG = "WidgetPopupCard"
    }
}
