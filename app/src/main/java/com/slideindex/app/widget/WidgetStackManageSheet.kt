package com.slideindex.app.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.overlay.OverlayPanelTheme
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.IconShapeNormalizer
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.CloneBadge
import com.slideindex.app.util.GestureActionIconBitmap
import com.slideindex.app.util.GestureActionPlateShape
import kotlin.math.roundToInt

/**
 * 底部「组件堆叠 (N)」管理浮层，挂载在 [WidgetPopupRootLayout] 内，不新开 WindowManager 窗口。
 */
@SuppressLint("ViewConstructor")
class WidgetStackManageSheet(
    context: Context,
    private val hostContext: Context,
    private val stackId: String,
    private val itemsProvider: () -> List<WidgetPanelItem>,
    private val activeIndexProvider: () -> Int,
    private val onSelectIndex: (Int) -> Unit,
    private val onReorder: (List<Int>) -> Unit,
    private val onAddItem: () -> Unit,
    private val onEditItem: (WidgetPanelItem) -> Unit,
    private val onEjectItem: (Int) -> Unit,
    private val onDeleteItem: (Int) -> Unit,
    private val onToggleLoop: () -> Unit,
    private val onDissolve: () -> Unit,
    private val onDismiss: () -> Unit,
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val isDark = OverlayPanelTheme.isDarkTheme(context)

    private val primaryBlue = 0xFF2563EB.toInt()
    private val sheetBgColor = if (isDark) 0xFF1F2228.toInt() else Color.WHITE
    private val textPrimary = if (isDark) 0xFFF3F4F6.toInt() else 0xFF111827.toInt()
    private val textSecondary = if (isDark) 0xFF9CA3AF.toInt() else 0xFF6B7280.toInt()
    private val rowInactiveBg = if (isDark) 0xFF2B2F37.toInt() else 0xFFF2F3F5.toInt()
    private val rowActiveBg = if (isDark) 0xFF1E3252.toInt() else 0xFFDCEAFF.toInt()
    private val rowActiveStroke = if (isDark) 0xFF3B82F6.toInt() else 0xFF93C5FD.toInt()
    private val buttonSurface = if (isDark) 0xFF374151.toInt() else Color.WHITE
    private val outlineBorder = if (isDark) 0xFF4B5563.toInt() else 0xFFD1D5DB.toInt()
    private val deleteBg = if (isDark) 0xFF451A1A.toInt() else 0xFFFEE2E2.toInt()
    private val deleteFg = if (isDark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()

    private val sheetCard: LinearLayout
    private val titleView: TextView
    private val listContainer: LinearLayout
    private val scrollView: ScrollView
    private val loopSwitch: Switch
    private var suppressSwitchCallback = false
    private var dismissed = false

    private var currentItems: MutableList<WidgetPanelItem> = mutableListOf()

    init {
        setBackgroundColor(0x66000000)
        isClickable = true
        isFocusable = true
        setOnClickListener { dismiss() }

        sheetCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val hPad = dp(18)
            val vPad = dp(18)
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                setColor(sheetBgColor)
                cornerRadius = 24f * density
            }
            elevation = 16f * density
            isClickable = true
            isFocusable = true
        }

        val sheetLp = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply {
            marginStart = dp(10)
            marginEnd = dp(10)
            bottomMargin = dp(16)
        }
        addView(sheetCard, sheetLp)

        // Header
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleView = TextView(context).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
        }
        val subtitleView = TextView(context).apply {
            text = context.getString(R.string.widget_stack_reorder_subtitle)
            textSize = 12f
            setTextColor(textSecondary)
        }
        titleCol.addView(titleView)
        titleCol.addView(
            subtitleView,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            },
        )
        headerRow.addView(
            titleCol,
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
        )

        val addButton = TextView(context).apply {
            text = context.getString(R.string.widget_stack_add)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryBlue)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                setColor(buttonSurface)
                cornerRadius = 18f * density
                setStroke(dp(1), outlineBorder)
            }
            isClickable = true
            setOnClickListener {
                dismissImmediate()
                onAddItem()
            }
        }
        headerRow.addView(
            addButton,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            },
        )

        val doneButton = TextView(context).apply {
            text = context.getString(R.string.widget_capsule_done)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = GradientDrawable().apply {
                setColor(primaryBlue)
                cornerRadius = 18f * density
            }
            isClickable = true
            setOnClickListener { dismiss() }
        }
        headerRow.addView(
            doneButton,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT),
        )
        sheetCard.addView(
            headerRow,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )

        // List container
        listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView = ScrollView(context).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(
                listContainer,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
            )
        }
        sheetCard.addView(
            scrollView,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(14)
                bottomMargin = dp(14)
            },
        )

        // Footer
        val footerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val loopLabel = TextView(context).apply {
            text = context.getString(R.string.widget_stack_loop)
            textSize = 14f
            setTextColor(textPrimary)
        }
        footerRow.addView(loopLabel)

        loopSwitch = Switch(context).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                thumbTintList = ColorStateList.valueOf(Color.WHITE)
                trackTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(primaryBlue, if (isDark) 0xFF4B5563.toInt() else 0xFFD1D5DB.toInt()),
                )
            }
            setOnCheckedChangeListener { _, _ ->
                if (suppressSwitchCallback) return@setOnCheckedChangeListener
                onToggleLoop()
            }
        }
        footerRow.addView(
            loopSwitch,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(8)
            },
        )

        footerRow.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))

        val dissolveButton = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(buttonSurface)
                cornerRadius = 20f * density
                setStroke(dp(1), outlineBorder)
            }
            isClickable = true
            setOnClickListener {
                onDissolve()
                dismiss()
            }
            addView(
                DissolveIconView(context, textPrimary),
                LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                    marginEnd = dp(6)
                },
            )
            addView(
                TextView(context).apply {
                    text = context.getString(R.string.widget_stack_dissolve)
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(textPrimary)
                },
            )
        }
        footerRow.addView(dissolveButton)
        sheetCard.addView(
            footerRow,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )

        refresh()
    }

    fun applyBottomInset(bottomInsetPx: Int) {
        val lp = sheetCard.layoutParams as? LayoutParams ?: return
        val desired = bottomInsetPx + dp(10)
        if (lp.bottomMargin != desired) {
            lp.bottomMargin = desired
            sheetCard.layoutParams = lp
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalH = MeasureSpec.getSize(heightMeasureSpec)
        if (totalH > 0) {
            val maxListH = (totalH * 0.48f).roundToInt()
            listContainer.measure(
                MeasureSpec.makeMeasureSpec(
                    (MeasureSpec.getSize(widthMeasureSpec) - dp(56)).coerceAtLeast(100),
                    MeasureSpec.AT_MOST,
                ),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            val desiredH = listContainer.measuredHeight.coerceAtMost(maxListH)
            val lp = scrollView.layoutParams as? LinearLayout.LayoutParams
            if (lp != null && lp.height != desiredH) {
                lp.height = desiredH
                scrollView.layoutParams = lp
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun playEnterAnimation() {
        alpha = 0f
        sheetCard.translationY = 120f * density
        animate().alpha(1f).setDuration(180L).start()
        sheetCard.animate()
            .translationY(0f)
            .setDuration(220L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        animate().alpha(0f).setDuration(160L).start()
        sheetCard.animate()
            .translationY(120f * density)
            .setDuration(180L)
            .withEndAction { onDismiss() }
            .start()
    }

    private fun dismissImmediate() {
        if (dismissed) return
        dismissed = true
        onDismiss()
    }

    fun refresh() {
        val group = itemsProvider()
        if (group.size <= 1) {
            dismiss()
            return
        }
        currentItems = group.toMutableList()
        val activeIdx = activeIndexProvider().coerceIn(0, currentItems.lastIndex)

        titleView.text = context.getString(R.string.widget_stack_title, currentItems.size)
        suppressSwitchCallback = true
        loopSwitch.isChecked = !currentItems.first().stackLoopDisabled
        suppressSwitchCallback = false

        listContainer.removeAllViews()
        currentItems.forEachIndexed { index, item ->
            val isActive = index == activeIdx
            val row = buildRowView(item, index, isActive)
            listContainer.addView(
                row,
                LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (index > 0) topMargin = dp(8)
                },
            )
        }
    }

    private fun buildRowView(
        item: WidgetPanelItem,
        index: Int,
        isActive: Boolean,
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = item.appWidgetId
            setPadding(dp(8), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(if (isActive) rowActiveBg else rowInactiveBg)
                cornerRadius = 16f * density
                if (isActive) {
                    setStroke(dp(1), rowActiveStroke)
                }
            }
            isClickable = true
            setOnClickListener {
                val curIdx = currentItems.indexOfFirst { it.appWidgetId == item.appWidgetId }
                if (curIdx >= 0) {
                    onSelectIndex(curIdx)
                    post { if (!dismissed) refresh() }
                }
            }
        }

        // Drag handle
        val handle = DragHandleView(context, textSecondary).apply {
            contentDescription = context.getString(R.string.widget_stack_reorder_cd)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        attachDragReorder(handle, row, item.appWidgetId)
        row.addView(handle, LinearLayout.LayoutParams(dp(28), dp(36)))

        // Icon box
        val iconBox = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(if (isActive) (if (isDark) 0xFF254470.toInt() else 0xFFCEE2FF.toInt()) else buttonSurface)
                cornerRadius = 10f * density
            }
        }
        val iconImage = object : androidx.appcompat.widget.AppCompatImageView(context) {
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                if (item.cloneUserId > 0) {
                    CloneBadge.draw(
                        canvas,
                        width / 2f,
                        height / 2f,
                        minOf(width, height).toFloat(),
                        circular = false,
                    )
                }
            }
        }.apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            bindItemIcon(this, item, isActive)
        }
        iconBox.addView(
            iconImage,
            LayoutParams(dp(28), dp(28), Gravity.CENTER),
        )
        row.addView(
            iconBox,
            LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                marginStart = dp(4)
                marginEnd = dp(10)
            },
        )

        // Title + subtitle
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val title = TextView(context).apply {
            text = resolveItemTitle(item)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val subtitle = TextView(context).apply {
            val typeLabel = resolveItemTypeLabel(item)
            text = if (isActive) {
                context.getString(R.string.widget_stack_current_size, item.spanX, item.spanY)
            } else {
                "$typeLabel · ${item.spanX}×${item.spanY}"
            }
            textSize = 12f
            setTextColor(if (isActive) primaryBlue else textSecondary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(title)
        textCol.addView(
            subtitle,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            },
        )
        row.addView(
            textCol,
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            },
        )

        // Settings gear
        val gearBtn = GearIconButton(context, textPrimary).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(buttonSurface)
            }
            contentDescription = context.getString(R.string.widget_stack_edit_item)
            setOnClickListener {
                dismissImmediate()
                onEditItem(item)
            }
        }
        row.addView(
            gearBtn,
            LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                marginEnd = dp(6)
            },
        )

        // Eject pill
        val ejectBtn = TextView(context).apply {
            text = context.getString(R.string.widget_stack_eject)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(buttonSurface)
                cornerRadius = 15f * density
            }
            isClickable = true
            setOnClickListener {
                onEjectItem(item.appWidgetId)
                post { if (!dismissed) refresh() }
            }
        }
        row.addView(
            ejectBtn,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            },
        )

        // Delete button
        val deleteBtn = CloseCrossButton(context, deleteFg).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(deleteBg)
            }
            contentDescription = context.getString(R.string.widget_stack_delete_item)
            setOnClickListener {
                onDeleteItem(item.appWidgetId)
                post { if (!dismissed) refresh() }
            }
        }
        row.addView(
            deleteBtn,
            LinearLayout.LayoutParams(dp(28), dp(28)),
        )

        return row
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragReorder(handle: View, row: View, widgetId: Int) {
        var startRawY = 0f
        var fromIndex = -1
        var targetIndex = -1
        var slotStride = 0f

        handle.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val idx = listContainer.indexOfChild(row)
                    if (idx < 0 || listContainer.childCount <= 1) return@setOnTouchListener false
                    fromIndex = idx
                    targetIndex = idx
                    startRawY = event.rawY
                    slotStride = (row.height + dp(8)).toFloat()
                    scrollView.requestDisallowInterceptTouchEvent(true)
                    row.elevation = 8f * density
                    row.alpha = 0.96f
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (fromIndex < 0) return@setOnTouchListener false
                    val dy = event.rawY - startRawY
                    row.translationY = dy
                    val rowCenterY = row.top + row.height / 2f + dy
                    val nextTarget = findTargetRowIndex(rowCenterY, fromIndex)
                    if (nextTarget != targetIndex) {
                        targetIndex = nextTarget
                        for (i in 0 until listContainer.childCount) {
                            if (i == fromIndex) continue
                            val sibling = listContainer.getChildAt(i)
                            val shiftY = when {
                                targetIndex > fromIndex && i in (fromIndex + 1)..targetIndex -> -slotStride
                                targetIndex < fromIndex && i in targetIndex until fromIndex -> slotStride
                                else -> 0f
                            }
                            sibling.animate()
                                .translationY(shiftY)
                                .setDuration(120L)
                                .start()
                        }
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    scrollView.requestDisallowInterceptTouchEvent(false)
                    val shouldCommit = event.actionMasked == MotionEvent.ACTION_UP &&
                        fromIndex >= 0 &&
                        targetIndex >= 0 &&
                        targetIndex != fromIndex
                    val finalFrom = fromIndex
                    val finalTarget = targetIndex
                    for (i in 0 until listContainer.childCount) {
                        val child = listContainer.getChildAt(i)
                        child.animate().cancel()
                        child.translationY = 0f
                    }
                    row.elevation = 0f
                    row.alpha = 1f
                    fromIndex = -1
                    targetIndex = -1
                    if (shouldCommit && finalFrom in currentItems.indices && finalTarget in currentItems.indices) {
                        val reordered = currentItems.toMutableList()
                        val moved = reordered.removeAt(finalFrom)
                        reordered.add(finalTarget, moved)
                        currentItems = reordered
                        onReorder(currentItems.map { it.appWidgetId })
                        post { if (!dismissed) refresh() }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun findTargetRowIndex(centerY: Float, fromIndex: Int): Int {
        var result = fromIndex
        for (i in 0 until listContainer.childCount) {
            if (i == fromIndex) continue
            val child = listContainer.getChildAt(i)
            val mid = (child.top + child.bottom) / 2f
            if (i > fromIndex && centerY > mid) {
                result = i
            } else if (i < fromIndex && centerY < mid) {
                return i
            }
        }
        return result
    }

    private fun bindItemIcon(imageView: ImageView, item: WidgetPanelItem, isActive: Boolean) {
        val iconSizePx = dp(28)
        when (item.itemType) {
            ITEM_TYPE_ACTION -> {
                val action = QuickLauncherItemCodec.parseActionPayload(item.intentUri)
                    ?: item.intentUri.toIntOrNull()?.let { id ->
                        runCatching {
                            GestureAction.from(GestureActionType.fromId(id), "")
                        }.getOrNull()
                    }
                if (action != null) {
                    val appSettings = PanelRuntimeHooks.settingsSnapshot?.invoke(hostContext)
                        ?: AppSettings()
                    val shape = appSettings.widgetPanelIconShape.resolve(appSettings.globalIconShape)
                    val plateShape = when (shape) {
                        FvIconShape.CIRCLE -> GestureActionPlateShape.CIRCLE
                        else -> GestureActionPlateShape.ROUNDED_RECT
                    }
                    val raw = GestureActionIconBitmap.get(
                        action = action,
                        sizePx = iconSizePx,
                        tintArgb = Color.WHITE,
                        outlined = true,
                        withPlate = true,
                        plateShape = plateShape,
                        fvShape = shape,
                    )
                    imageView.setImageDrawable(
                        IconShapeNormalizer.normalizeBitmap(raw, shape).toDrawable(resources),
                    )
                    return
                }
            }
            ITEM_TYPE_APP -> {
                if (item.packageName.isNotBlank()) {
                    val d = runCatching {
                        hostContext.packageManager.getApplicationIcon(item.packageName)
                    }.getOrNull()
                    if (d != null) {
                        imageView.setImageDrawable(d.toBitmap(iconSizePx, iconSizePx).toDrawable(resources))
                        return
                    }
                }
            }
            else -> {
                if (item.packageName.isNotBlank()) {
                    val d = runCatching {
                        hostContext.packageManager.getApplicationIcon(item.packageName)
                    }.getOrNull()
                    if (d != null) {
                        imageView.setImageDrawable(d.toBitmap(iconSizePx, iconSizePx).toDrawable(resources))
                        return
                    }
                }
            }
        }
        imageView.setImageDrawable(
            GenericComponentIconDrawable(if (isActive) primaryBlue else textSecondary),
        )
    }

    private fun resolveItemTitle(item: WidgetPanelItem): String {
        if (item.label.isNotBlank()) return item.label
        return when (item.itemType) {
            ITEM_TYPE_COMPONENT -> context.getString(R.string.widget_type_builtin_component)
            ITEM_TYPE_WIDGET -> context.getString(R.string.widget_type_system_widget)
            ITEM_TYPE_ACTION -> context.getString(R.string.widget_type_action)
            ITEM_TYPE_SHORTCUT -> context.getString(R.string.widget_type_shortcut)
            else -> item.packageName.ifBlank { context.getString(R.string.widget_type_app) }
        }
    }

    private fun resolveItemTypeLabel(item: WidgetPanelItem): String = when (item.itemType) {
        ITEM_TYPE_COMPONENT -> context.getString(R.string.widget_type_builtin_component)
        ITEM_TYPE_WIDGET -> context.getString(R.string.widget_type_system_widget)
        ITEM_TYPE_ACTION -> context.getString(R.string.widget_type_action)
        ITEM_TYPE_SHORTCUT -> context.getString(R.string.widget_type_shortcut)
        else -> context.getString(R.string.widget_type_app)
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private class DragHandleView(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.6f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val leftX = cx - 7f * d
            val midX = cx - 1f * d
            for (i in -1..1) {
                val y = cy + i * 3.8f * d
                canvas.drawLine(leftX, y, midX, y, paint)
            }
            val arrowX = cx + 4.5f * d
            val topY = cy - 5.5f * d
            val botY = cy + 5.5f * d
            canvas.drawLine(arrowX, topY, arrowX, botY, paint)
            canvas.drawLine(arrowX - 2.3f * d, topY + 2.3f * d, arrowX, topY, paint)
            canvas.drawLine(arrowX + 2.3f * d, topY + 2.3f * d, arrowX, topY, paint)
            canvas.drawLine(arrowX - 2.3f * d, botY - 2.3f * d, arrowX, botY, paint)
            canvas.drawLine(arrowX + 2.3f * d, botY - 2.3f * d, arrowX, botY, paint)
        }
    }

    private class GearIconButton(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.5f * resources.displayMetrics.density
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        init {
            isClickable = true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, 3.2f * d, paint)
            canvas.drawCircle(cx, cy, 6.2f * d, paint)
            for (i in 0 until 8) {
                val angle = Math.toRadians(i * 45.0)
                val sx = cx + kotlin.math.cos(angle).toFloat() * 6.0f * d
                val sy = cy + kotlin.math.sin(angle).toFloat() * 6.0f * d
                val ex = cx + kotlin.math.cos(angle).toFloat() * 8.0f * d
                val ey = cy + kotlin.math.sin(angle).toFloat() * 8.0f * d
                canvas.drawLine(sx, sy, ex, ey, paint)
            }
        }
    }

    private class CloseCrossButton(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.8f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

        init {
            isClickable = true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val r = 4.2f * d
            canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
            canvas.drawLine(cx + r, cy - r, cx - r, cy + r, paint)
        }
    }

    private class DissolveIconView(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.5f * resources.displayMetrics.density
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val pad = 1.5f * d
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
            canvas.drawLine(width / 2f, pad, width / 2f, height - pad, paint)
        }
    }

    private class GenericComponentIconDrawable(color: Int) : android.graphics.drawable.Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 4f
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val path = Path()

        override fun draw(canvas: Canvas) {
            val b = bounds
            val inset = b.width() * 0.16f
            val r = b.width() * 0.14f
            path.reset()
            path.addRoundRect(
                b.left + inset,
                b.top + inset,
                b.right - inset,
                b.bottom - inset,
                r,
                r,
                Path.Direction.CW,
            )
            canvas.drawPath(path, paint)
            canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), b.width() * 0.12f, paint)
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }
}
