package com.slideindex.app.textediting

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.graphics.PathParser
import com.slideindex.app.R
import com.slideindex.app.gesture.CursorMovement
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.TextEditingIcons
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.MessageGlassMaterial
import com.slideindex.app.overlay.OverlayBlurGate
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.OverlayPanelTheme
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment
import kotlin.math.roundToInt

/**
 * 文本编辑工具栏是服务持有的不抢焦点浮窗。
 *
 * 常规隐藏只切 GONE / 清空子 View，保留窗口挂载顺序；彻底销毁才摘窗口。
 * 表面材质与其它悬浮窗共用 [OverlayMaterialSpec] / [OverlayBlurGate]，模糊不可用时回退实色。
 */
internal class TextEditingToolbar(
    private val context: Context,
    private val controller: TextEditingController,
) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private val attachment = WindowAttachment("text-editing-toolbar")
    private var view: ToolbarSurface? = null
    private var params: WindowManager.LayoutParams? = null
    private var shift = false
    private var ctrl = false
    private var target: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var repeatTarget: String? = null
    private val density get() = context.resources.displayMetrics.density
    private val night get() = (context.resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun dp(value: Int): Int = (value * density).roundToInt()

    fun toggle(): Boolean {
        val old = view
        if (old != null && old.visibility == View.VISIBLE) {
            hide()
            return true
        }
        if (old != null) {
            bindMaterial(old)
            target = controller.focusIdentity()
            old.visibility = View.VISIBLE
            buildControls(old)
            old.invalidate()
            return true
        }
        val root = ToolbarSurface(context)
        val width = minOf(dp(360), context.resources.displayMetrics.widthPixels - dp(16))
        val layout = OverlayWindowTypes.createCaptureParams(context, "TextEditingToolbar").apply {
            this.width = width
            height = WindowManager.LayoutParams.WRAP_CONTENT
            gravity = Gravity.TOP or Gravity.LEFT
            x = (context.resources.displayMetrics.widthPixels - width) / 2
            y = context.resources.displayMetrics.heightPixels / 3
            flags = flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv()
        }
        params = layout
        bindMaterial(root)
        target = controller.focusIdentity()
        buildControls(root)
        if (!attachment.attach(WindowAttachment.fromWindowManager(manager), root, layout)) {
            params = null
            return false
        }
        view = root
        return true
    }

    private fun bindMaterial(root: ToolbarSurface) {
        root.bind(OverlayMaterialSpec.fromContext(context), night, manager)
    }

    private fun hide() {
        stopArrowRepeat()
        shift = false
        ctrl = false
        target = null
        view?.apply {
            clearBlur()
            visibility = View.GONE
            removeAllViews()
        }
    }

    private fun buildControls(root: ToolbarSurface) {
        stopArrowRepeat()
        root.removeAllViews()
        val palette = OverlayPanelTheme.colors(night)
        val ink = MessageGlassMaterial.textColors(night)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        }
        val grip = GripView(context, ink.secondary).apply {
            contentDescription = context.getString(R.string.text_editing_toolbar_drag)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        header.addView(grip, LinearLayout.LayoutParams(dp(32), dp(32)))
        val title = TextView(context).apply {
            text = context.getString(R.string.text_editing_category)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.03f
            includeFontPadding = false
            isSingleLine = true
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(ink.secondary)
        }
        header.addView(
            title,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = dp(2) },
        )
        val close = iconButton(CLOSE, context.getString(R.string.message_overlay_menu_close), ink.secondary) {
            hide()
        }
        header.addView(close, LinearLayout.LayoutParams(dp(36), dp(36)))
        header.setOnTouchListener(dragListener(root))
        root.addView(header)

        val divider = View(context).apply { setBackgroundColor(palette.divider) }
        root.addView(
            divider,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
                topMargin = dp(2)
                bottomMargin = dp(2)
            },
        )

        val first = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46))
        }
        val actions = listOf(
            ToolbarAction(TextEditingIcons.UNDO, R.string.action_text_undo, GestureAction.TextUndo),
            ToolbarAction(TextEditingIcons.REDO, R.string.action_text_redo, GestureAction.TextRedo),
            ToolbarAction(TextEditingIcons.CUT, R.string.action_text_cut, GestureAction.TextCut),
            ToolbarAction(TextEditingIcons.COPY, R.string.action_text_copy, GestureAction.TextCopy),
            ToolbarAction(TextEditingIcons.PASTE, R.string.gesture_action_clipboard_paste, GestureAction.ClipboardPaste),
            ToolbarAction(TextEditingIcons.SELECT, R.string.action_text_select_all, GestureAction.TextSelectAll),
        )
        actions.forEach { item ->
            first.addView(
                iconButton(item.path, context.getString(item.label), ink.primary) {
                    syncTarget(root)
                    controller.perform(item.action)
                },
                cellParams(),
            )
        }
        root.addView(first)

        root.addView(Space(context), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)))

        val second = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46))
        }
        second.addView(
            modifierButton(
                label = "Shift",
                description = context.getString(R.string.text_editing_shift),
                selected = shift,
            ) {
                syncTarget(root)
                shift = !shift
                buildControls(root)
            },
            cellParams(),
        )
        val arrows = listOf(ARROW_LEFT, ARROW_UP, ARROW_DOWN, ARROW_RIGHT)
        arrows.forEachIndexed { index, path ->
            val currentMovement = movementAt(index)
            val arrow = iconButton(path, context.getString(cursorMovementLabelRes(currentMovement)), ink.primary) {
                syncTarget(root)
                controller.arrow(movementAt(index), shift)
            }
            arrow.setOnLongClickListener {
                startArrowRepeat(movementAt(index), shift)
                true
            }
            arrow.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> stopArrowRepeat()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> stopArrowRepeat()
                }
                false
            }
            second.addView(arrow, cellParams())
        }
        second.addView(
            modifierButton(
                label = "Ctrl",
                description = context.getString(R.string.text_editing_ctrl),
                selected = ctrl,
            ) {
                syncTarget(root)
                ctrl = !ctrl
                buildControls(root)
            },
            cellParams(),
        )
        root.addView(second)
    }

    private data class ToolbarAction(val path: String, val label: Int, val action: GestureAction)

    private fun movementAt(index: Int): CursorMovement = when (index) {
        0 -> if (ctrl) CursorMovement.PREVIOUS_WORD else CursorMovement.PREVIOUS_CHARACTER
        1 -> if (ctrl) CursorMovement.PARAGRAPH_START else CursorMovement.PREVIOUS_LINE
        2 -> if (ctrl) CursorMovement.PARAGRAPH_END else CursorMovement.NEXT_LINE
        else -> if (ctrl) CursorMovement.NEXT_WORD else CursorMovement.NEXT_CHARACTER
    }

    private fun cellParams() =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)

    private fun syncTarget(root: ToolbarSurface) {
        val current = controller.focusIdentity()
        if (current != target) {
            target = current
            shift = false
            ctrl = false
            buildControls(root)
        }
    }

    /**
     * 长按方向键：调用方已过了系统长按阈值，这里立刻走第一步，之后按固定间隔重复。
     * 到边界、编辑器不接、目标变化、抬手/取消、重绘或隐藏都会停；绝不靠继续发键碰边界。
     */
    private fun startArrowRepeat(movement: CursorMovement, extend: Boolean) {
        stopArrowRepeat()
        // 这一次长按跟的是按下时的真实目标；不用展示控件时缓存的 target 当闸门：
        // 输入框可能刚因键盘/文字/横竖屏改变了 bounds，而焦点其实没变。
        val identity = controller.focusIdentity() ?: return
        repeatTarget = identity
        val step = object : Runnable {
            override fun run() {
                repeatRunnable = null
                if (view?.visibility != View.VISIBLE || repeatTarget != identity ||
                    controller.focusIdentity() != identity
                ) {
                    stopArrowRepeat()
                    return
                }
                if (controller.arrow(movement, extend) != CursorMoveResult.MOVED) {
                    stopArrowRepeat()
                    return
                }
                repeatRunnable = this
                mainHandler.postDelayed(this, ARROW_REPEAT_INTERVAL_MS)
            }
        }
        repeatRunnable = step
        step.run()
    }

    private fun stopArrowRepeat() {
        repeatRunnable?.let(mainHandler::removeCallbacks)
        repeatRunnable = null
        repeatTarget = null
    }

    fun onInputFocusChanged() {
        view?.takeIf { it.visibility == View.VISIBLE }?.let { syncTarget(it) }
    }

    private fun dragListener(root: View) = View.OnTouchListener { v, event ->
        val layout = params ?: return@OnTouchListener false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                originalX = layout.x
                originalY = layout.y
            }
            MotionEvent.ACTION_MOVE -> {
                val metrics = context.resources.displayMetrics
                layout.x = (originalX + event.rawX - downX).toInt()
                    .coerceIn(0, (metrics.widthPixels - layout.width).coerceAtLeast(0))
                layout.y = (originalY + event.rawY - downY).toInt()
                    .coerceIn(0, (metrics.heightPixels - root.height).coerceAtLeast(0))
                if (root.isAttachedToWindow) manager.updateViewLayout(root, layout)
            }
            MotionEvent.ACTION_UP -> v.performClick()
        }
        true
    }
    private var downX = 0f
    private var downY = 0f
    private var originalX = 0
    private var originalY = 0

    private fun rippleColor(): Int = withAlpha(
        OverlayPanelTheme.colors(night).accent,
        if (night) 0x45 else 0x28,
    )

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    private fun iconButton(pathData: String, description: String, color: Int, action: () -> Unit) = ImageView(context).apply {
        contentDescription = description
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setImageDrawable(PathIconDrawable(PathParser.createPathFromPathData(pathData), color, dp(24)))
        background = roundedRipple(Color.TRANSPARENT, null)
        isClickable = true
        isFocusable = false
        setOnClickListener { action() }
    }

    private fun modifierButton(label: String, description: String, selected: Boolean, action: () -> Unit) =
        TextView(context).apply {
            val palette = OverlayPanelTheme.colors(night)
            val ink = MessageGlassMaterial.textColors(night)
            text = label
            contentDescription = description
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            setTextColor(if (selected) palette.accentOnSoft else ink.primary)
            background = roundedRipple(
                if (selected) palette.accentSoft else palette.rowHighlight,
                if (selected) null else palette.divider,
            )
            isSelected = selected
            isClickable = true
            isFocusable = false
            setOnClickListener { action() }
        }

    private fun roundedRipple(fillColor: Int, strokeColor: Int?): RippleDrawable {
        val radius = dp(14).toFloat()
        val content = GradientDrawable().apply {
            cornerRadius = radius
            setColor(fillColor)
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor()), content, mask)
    }

    /** 工具栏根容器：内容仍用普通 View 树，表面统一由悬浮窗材质层绘制。 */
    private inner class ToolbarSurface(context: Context) : LinearLayout(context) {
        private val glass = LocalFrostedGlassDrawable { this }
        private val boundsRect = RectF()
        private val borderRect = RectF()
        private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private var spec = OverlayMaterialSpec.DEFAULT
        private var dark = false
        private var blurAllowed = false
        private var cornerPx = 0f

        init {
            orientation = VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
            setWillNotDraw(false)
            clipToOutline = true
            elevation = 10f * density
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    if (view.width > 0 && view.height > 0) {
                        outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                    }
                }
            }
        }

        fun bind(spec: OverlayMaterialSpec, isDark: Boolean, windowManager: WindowManager?) {
            this.spec = spec
            dark = isDark
            blurAllowed = OverlayBlurGate.canBlur(windowManager, spec.blurEnabled)
            cornerPx = spec.cornerRadiusPx(density)
            invalidateOutline()
            invalidate()
        }

        fun clearBlur() {
            glass.clear()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            invalidateOutline()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            boundsRect.set(0f, 0f, width.toFloat(), height.toFloat())
            val drawn = glass.draw(
                canvas = canvas,
                bounds = boundsRect,
                spec = spec,
                density = density,
                isDark = dark,
                cornerRadiusPx = cornerPx,
                blurRadiusPx = spec.blurRadiusPx(density),
                tintColor = MessageGlassMaterial.tintColor(spec, dark),
                enabled = blurAllowed,
            )
            if (drawn) return
            solidPaint.color = spec.solidFallbackColor(dark)
            canvas.drawRoundRect(boundsRect, cornerPx, cornerPx, solidPaint)
            val strokeWidth = spec.innerBorderWidthPx(density)
            val borderColor = spec.innerBorderColor(dark)
            if ((borderColor ushr 24) == 0) return
            borderPaint.strokeWidth = strokeWidth
            borderPaint.color = borderColor
            val inset = strokeWidth / 2f
            borderRect.set(inset, inset, width.toFloat() - inset, height.toFloat() - inset)
            canvas.drawRoundRect(borderRect, cornerPx, cornerPx, borderPaint)
        }
    }

    /** 顶部拖动手柄：六个小圆点，替代原来的大号文字 "⋮⋮"。 */
    private class GripView(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val radius = 1.7f * d
            val gapX = 6f * d
            val gapY = 5f * d
            val cx = width / 2f
            val cy = height / 2f
            for (row in -1..1) {
                val y = cy + row * gapY
                canvas.drawCircle(cx - gapX / 2f, y, radius, paint)
                canvas.drawCircle(cx + gapX / 2f, y, radius, paint)
            }
        }
    }

    private class PathIconDrawable(
        private val path: Path,
        private val color: Int,
        private val sizePx: Int,
    ) : Drawable() {
        private var alphaValue = 255
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.65f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val scale = minOf(b.width(), b.height()) / 24f
            val save = canvas.save()
            canvas.translate(b.left + (b.width() - 24f * scale) / 2f, b.top + (b.height() - 24f * scale) / 2f)
            canvas.scale(scale, scale)
            paint.color = withAlphaValue(color, alphaValue)
            canvas.drawPath(path, paint)
            canvas.restoreToCount(save)
        }

        private fun withAlphaValue(color: Int, alpha: Int): Int =
            (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

        override fun setAlpha(alpha: Int) {
            val value = alpha.coerceIn(0, 255)
            if (alphaValue != value) {
                alphaValue = value
                invalidateSelf()
            }
        }

        override fun getAlpha(): Int = alphaValue

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        override fun getIntrinsicWidth(): Int = sizePx
        override fun getIntrinsicHeight(): Int = sizePx
    }

    fun destroy() {
        hide()
        attachment.detach(immediate = true)
        view = null
        params = null
    }

    private companion object {
        const val ARROW_REPEAT_INTERVAL_MS = 55L
        const val CLOSE = "M6,6 L18,18 M18,6 L6,18"
        const val ARROW_LEFT = "M19,12 L5,12 M11,6 L5,12 L11,18"
        const val ARROW_UP = "M12,19 L12,5 M6,11 L12,5 L18,11"
        const val ARROW_DOWN = "M12,5 L12,19 M6,13 L12,19 L18,13"
        const val ARROW_RIGHT = "M5,12 L19,12 M13,6 L19,12 L13,18"
    }
}
