package com.slideindex.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.core.content.res.ResourcesCompat
import com.slideindex.app.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * FV p1.o1-style fullscreen pick layer: preview bounds, cross marker, and mode hint.
 * All chrome moves via [pickAnchor] + [invalidate] — no separate WM windows on MOVE.
 */
internal class FloatBallCursorPreviewView(context: Context) : View(context) {

    enum class HintMode {
        HIDDEN,
        TEXT,
        PASTE,
        SCREENSHOT,
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val hintFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = COLOR_HINT_BADGE
    }

    /**
     * 文本识别态的三处颜色（滑到输入框上时）：
     * 指针本身、文本标识图标底色、输入框边框。默认沿用原来的黄 `0xFFFFC107`。
     */
    var textModePointerColor: Int = COLOR_PAUSED
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var textModeIconColor: Int = COLOR_HINT_GLYPH
        set(value) {
            if (field == value) return
            field = value
                // 色值作用在**图标本身**（tint），徽标底色保持原黄，否则图标与底色同色看不见。
                hintIconTint = value
            invalidate()
        }

    /** 徽标里那个字母的颜色：**白色**（沿用旧版白色矢量图标），不能和徽标底色相同。 */
    private var hintIconTint: Int = COLOR_HINT_GLYPH

    /** 已经应用到 drawable 上的 tint，避免每帧重复 setTint。 */
    private var appliedIconTint: Int = Int.MIN_VALUE

    /** 文本标识图标的**背景**（徽标圆底）颜色；与图标 tint 分开配。 */
    var textModeIconBackgroundColor: Int = COLOR_HINT_BADGE
        set(value) {
            if (field == value) return
            field = value
                hintFillPaint.color = value
            invalidate()
        }
    var textModeBorderColor: Int = COLOR_PAUSED
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 虚线边框是否流动（蚂蚁线）：三套各一份。 */
    var textModeBorderFlow: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var hoverBorderFlow: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var captureBorderFlow: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 框选圆角（dp，0 = 直角）。三套各一份。 */
    var textModeBorderCornerDp: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var hoverBorderCornerDp: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var captureBorderCornerDp: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 虚线流动速度（1–10，3 为基准）。 */
    var textModeBorderFlowSpeed: Int = 3
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var hoverBorderFlowSpeed: Int = 3
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var captureBorderFlowSpeed: Int = 3
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 蚂蚁线相位（每帧推进，形成"流动"）。 */
    private var flowPhasePx = 0f
    private var flowLastTickMs = 0L
    /** 本帧是否有需要流动的虚线边框（决定要不要继续请求下一帧）。 */
    private var flowThisFrame = false
    /** 本帧速度倍率（由实际画出的那套边框决定；3 档 = 1.0x）。 */
    private var flowSpeedFactor = 1f

    /** 截图态（文本态里拖出来的框选）：边框色 / 风格 / 填充色。 */
    var captureBorderColor: Int = COLOR_PAUSED
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var captureBorderStyleId: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var captureFillColor: Int = COLOR_REGIONAL_FILL
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 普通控件高亮（指针滑过任意控件，非文本态）：边框色 / 风格 / 填充色。 */
    var hoverBorderColor: Int = COLOR_ACTIVE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var hoverBorderStyleId: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var hoverFillColor: Int = 0x00000000
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 边框风格：0 实线 / 1 虚线 / 2 长虚线 / 3 点线。 */
    var textModeBorderStyleId: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 文本标识图标里显示的内容（文本 / emoji），默认「A」。 */
    var textModeIconText: String = "A"
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 文本标识图标的圆底是否绘制。 */
    var textModeIconBackgroundEnabled: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 画图标文本/emoji 的画笔。 */
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = COLOR_HINT_GLYPH
    }

    /** 文本控件填充色；默认全透明（alpha=0 时跳过绘制，不额外开销）。 */
    var textModeFillColor: Int = 0x00000000
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val textHintIcon: Drawable? =
        ResourcesCompat.getDrawable(context.resources, R.drawable.float_ball_hint_text, null)
    private val screenshotHintIcon: Drawable? =
        ResourcesCompat.getDrawable(context.resources, R.drawable.float_ball_hint_screenshot, null)
    private val pasteHintIcon: Drawable? =
        ResourcesCompat.getDrawable(context.resources, R.drawable.float_ball_hint_paste, null)

    private var layerVisible = false
    private var paused = false
    private var regionalDragActive = false
    private var hasSelectionStart = false
    private var selectionStartX = 0f
    private var selectionStartY = 0f
    private var previewBounds: Rect? = null
    private var pickAnchorX = 0f
    private var pickAnchorY = 0f
    private var crossVisible = false
    private var crossAlpha = 1f
    private var crossPaused = false
    private var crossArmDp = DEFAULT_CROSS_ARM_DP
    private var hintMode = HintMode.HIDDEN

    private val density: Float
        get() = resources.displayMetrics.density

    private val strokePx: Float
        get() = PREVIEW_STROKE_DP * density

    private val crossArmPx: Float
        get() = crossArmDp * density

    private val crossStrokePx: Float
        get() = CROSS_STROKE_DP * density

    fun setChromeState(
        visible: Boolean,
        paused: Boolean,
        selectionStart: Offset?,
        selectionPreviewBounds: Rect?,
        pickAnchor: Offset,
        regionalDragActive: Boolean,
        crossVisible: Boolean,
        crossAlpha: Float,
        crossPaused: Boolean,
        crossArmDp: Float,
        hintMode: HintMode
    ) {
        val start = selectionStart
        val nextHasStart = start != null
        val bounds = selectionPreviewBounds?.let { Rect(it) }
        val startX = start?.x ?: selectionStartX
        val startY = start?.y ?: selectionStartY
        val nextCrossAlpha = crossAlpha.coerceIn(0f, 1f)
        val nextCrossArmDp = crossArmDp.coerceIn(4f, 16f)
        if (layerVisible == visible &&
            this.paused == paused &&
            this.regionalDragActive == regionalDragActive &&
            hasSelectionStart == nextHasStart &&
            (!nextHasStart || (selectionStartX == startX && selectionStartY == startY)) &&
            rectsEqual(this.previewBounds, bounds) &&
            pickAnchorX == pickAnchor.x &&
            pickAnchorY == pickAnchor.y &&
            this.crossVisible == crossVisible &&
            this.crossAlpha == nextCrossAlpha &&
            this.crossPaused == crossPaused &&
            this.crossArmDp == nextCrossArmDp &&
            this.hintMode == hintMode
        ) {
            return
        }
        layerVisible = visible
        this.paused = paused
        this.regionalDragActive = regionalDragActive
        hasSelectionStart = nextHasStart
        if (start != null) {
            selectionStartX = start.x
            selectionStartY = start.y
        }
        previewBounds = bounds
        pickAnchorX = pickAnchor.x
        pickAnchorY = pickAnchor.y
        this.crossVisible = crossVisible
        this.crossAlpha = nextCrossAlpha
        this.crossPaused = crossPaused
        this.crossArmDp = nextCrossArmDp
        this.hintMode = hintMode
        if (visible || crossVisible) {
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        flowThisFrame = false
        if (layerVisible) {
            drawPreviewBounds(canvas)
        }
        if (crossVisible) {
            drawCross(canvas, pickAnchorX, pickAnchorY)
        }
        if (hintMode != HintMode.HIDDEN) {
            drawHint(canvas, pickAnchorX, pickAnchorY)
        }
        // 本帧画了"要流动"的虚线边框 → 推进相位并请求下一帧，形成蚂蚁线。
        //
        // ⚠️ 节流到 ~30fps：这是整屏 overlay 视图，120Hz 屏上每帧重绘会把指针本身的
        // 跟手渲染挤掉（表现为"指针发卡"）。蚂蚁线 30fps 已经足够顺，相位推进量按
        // 实际经过时间补偿，所以速度设置仍然准确。
        if (flowThisFrame && isShown && isAttachedToWindow) {
            val now = android.os.SystemClock.uptimeMillis()
            val elapsed = now - flowLastTickMs
            if (flowLastTickMs == 0L || elapsed >= FLOW_FRAME_INTERVAL_MS) {
                val step = if (flowLastTickMs == 0L) FLOW_FRAME_INTERVAL_MS else elapsed
                flowLastTickMs = now
                flowPhasePx += strokePx * 0.6f * flowSpeedFactor * (step / FLOW_FRAME_INTERVAL_MS)
                if (flowPhasePx > 1000f) flowPhasePx = 0f
                postInvalidateDelayed(FLOW_FRAME_INTERVAL_MS)
            } else {
                postInvalidateDelayed((FLOW_FRAME_INTERVAL_MS - elapsed).coerceAtLeast(1L))
            }
        } else {
            flowLastTickMs = 0L
        }
    }

    private fun drawPreviewBounds(canvas: Canvas) {
        val bounds = previewBounds
        val useControlBounds = !regionalDragActive &&
            bounds != null &&
            paused &&
            hasSelectionStart
        if (useControlBounds) {
            val previewLeft = bounds.left.toFloat()
            val previewTop = bounds.top.toFloat()
            val previewRight = bounds.right.toFloat()
            val previewBottom = bounds.bottom.toFloat()
            if (previewRight > previewLeft && previewBottom > previewTop) {
                // 先铺填充（默认透明，跳过），再描边：这条分支才是"识别到的控件边界"。
                if ((textModeFillColor ushr 24) != 0) {
                    fillPaint.color = textModeFillColor
                    drawSelectionRect(
                        canvas,
                        previewLeft,
                        previewTop,
                        previewRight,
                        previewBottom,
                        textModeBorderCornerDp,
                        fillPaint,
                    )
                }
                strokePaint.color = textModeBorderColor
                strokePaint.strokeWidth = strokePx
                strokePaint.pathEffect = borderPathEffect(
                    styleId = textModeBorderStyleId,
                    strokeWidthPx = strokePx,
                    flow = textModeBorderFlow,
                    speed = textModeBorderFlowSpeed,
                )
                drawSelectionRect(
                    canvas,
                    previewLeft,
                    previewTop,
                    previewRight,
                    previewBottom,
                    textModeBorderCornerDp,
                    strokePaint,
                )
                strokePaint.pathEffect = null
            }
            return
        }

        if (!regionalDragActive && bounds != null && !hasSelectionStart) {
            val previewLeft = bounds.left.toFloat()
            val previewTop = bounds.top.toFloat()
            val previewRight = bounds.right.toFloat()
            val previewBottom = bounds.bottom.toFloat()
            if (previewRight > previewLeft && previewBottom > previewTop) {
                // 文本态走 textMode*，其余控件走 hover*（两套参数互不影响）。
                val fill = if (paused) textModeFillColor else hoverFillColor
                if ((fill ushr 24) != 0) {
                    fillPaint.color = fill
                    drawSelectionRect(
                        canvas,
                        previewLeft,
                        previewTop,
                        previewRight,
                        previewBottom,
                        if (paused) textModeBorderCornerDp else hoverBorderCornerDp,
                        fillPaint,
                    )
                }
                strokePaint.color = if (paused) textModeBorderColor else hoverBorderColor
                strokePaint.strokeWidth = strokePx
                strokePaint.pathEffect = borderPathEffect(
                    styleId = if (paused) textModeBorderStyleId else hoverBorderStyleId,
                    strokeWidthPx = strokePx,
                    flow = if (paused) textModeBorderFlow else hoverBorderFlow,
                    speed = if (paused) textModeBorderFlowSpeed else hoverBorderFlowSpeed,
                )
                drawSelectionRect(
                    canvas,
                    previewLeft,
                    previewTop,
                    previewRight,
                    previewBottom,
                    if (paused) textModeBorderCornerDp else hoverBorderCornerDp,
                    strokePaint,
                )
                strokePaint.pathEffect = null
            }
            return
        }

        if (paused && hasSelectionStart && (regionalDragActive || bounds == null)) {
            val previewLeft = min(selectionStartX, pickAnchorX)
            val previewTop = min(selectionStartY, pickAnchorY)
            val previewRight = max(selectionStartX, pickAnchorX)
            val previewBottom = max(selectionStartY, pickAnchorY)
            if (previewRight > previewLeft && previewBottom > previewTop) {
                // 截图态的框选：填充 / 边框色 / 边框风格都可配（默认沿用原来的黄）。
                if ((captureFillColor ushr 24) != 0) {
                    fillPaint.color = captureFillColor
                    drawSelectionRect(
                        canvas,
                        previewLeft,
                        previewTop,
                        previewRight,
                        previewBottom,
                        captureBorderCornerDp,
                        fillPaint,
                    )
                }
                strokePaint.color = captureBorderColor
                strokePaint.strokeWidth = strokePx
                strokePaint.pathEffect = borderPathEffect(
                    styleId = captureBorderStyleId,
                    strokeWidthPx = strokePx,
                    flow = captureBorderFlow,
                    speed = captureBorderFlowSpeed,
                )
                drawSelectionRect(
                    canvas,
                    previewLeft,
                    previewTop,
                    previewRight,
                    previewBottom,
                    captureBorderCornerDp,
                    strokePaint,
                )
                strokePaint.pathEffect = null
            }
        }
    }

    private fun drawCross(canvas: Canvas, anchorX: Float, anchorY: Float) {
        val alphaByte = (crossAlpha * 255f).roundToInt().coerceIn(0, 255)
        crossPaint.alpha = alphaByte
        crossPaint.color = if (crossPaused) textModePointerColor else COLOR_ACTIVE
        crossPaint.strokeWidth = crossStrokePx
        canvas.drawLine(anchorX - crossArmPx, anchorY, anchorX + crossArmPx, anchorY, crossPaint)
        canvas.drawLine(anchorX, anchorY - crossArmPx, anchorX, anchorY + crossArmPx, crossPaint)
    }

    private fun drawHint(canvas: Canvas, anchorX: Float, anchorY: Float) {
        if (hintMode == HintMode.HIDDEN) return
        // 文本态显示用户自定义的文本/emoji（默认「A」）；其它态仍用矢量图标。
        val useCustomText = hintMode == HintMode.TEXT
        val icon = when (hintMode) {
            HintMode.TEXT -> textHintIcon
            HintMode.PASTE -> pasteHintIcon
            HintMode.SCREENSHOT -> screenshotHintIcon
            HintMode.HIDDEN -> return
        }
        if (!useCustomText && icon == null) return

        val crossHalf = crossArmPx
        val hintScale = crossArmDp / REFERENCE_CROSS_HALF_DP
        val hintSize = HINT_WINDOW_DP * density
        val hintHalf = hintSize / 2f
        val centerX = anchorX - crossHalf + HINT_OFFSET_X_DP * density * hintScale + hintHalf
        val centerY = anchorY - crossHalf - HINT_OFFSET_Y_DP * density * hintScale + hintHalf

        // 文本态可以关掉圆底（只留文字/emoji）；其它态始终画底。
        if (!useCustomText || textModeIconBackgroundEnabled) {
            canvas.drawCircle(centerX, centerY, hintHalf, hintFillPaint)
        }

        if (useCustomText) {
            // 与全 App 统一的文字图标规范：最多 4 字，1 字最大、2 字次之、3–4 字两行。
            val spec = com.slideindex.app.ui.TextIconLayout.spec(textModeIconText.ifBlank { "A" })
            hintTextPaint.color = hintIconTint
            if (spec != null) {
                val iconSize = hintHalf * 2f
                hintTextPaint.textSize = iconSize * spec.fontSizeFraction
                val lineHeight = hintTextPaint.textSize * com.slideindex.app.ui.TextIconLayout.LINE_HEIGHT_FRACTION
                val top = centerY - lineHeight * spec.lines.size / 2f
                spec.lines.forEachIndexed { index, line ->
                    val lineCenterY = top + lineHeight * (index + 0.5f)
                    val metrics = hintTextPaint.fontMetrics
                    val baseline = lineCenterY - (metrics.ascent + metrics.descent) / 2f
                    canvas.drawText(line, centerX, baseline, hintTextPaint)
                }
            }
            return
        }

        // 图标着色：只在颜色变化时调用（setTint 会让 drawable 自己再 invalidate 一次）。
        if (appliedIconTint != hintIconTint) {
            runCatching { icon?.setTint(hintIconTint) }
            appliedIconTint = hintIconTint
        }
        val iconSize = (hintHalf * 1.25f).roundToInt()
        val half = iconSize / 2
        icon?.setBounds(
            (centerX - half).roundToInt(),
            (centerY - half).roundToInt(),
            (centerX + half).roundToInt(),
            (centerY + half).roundToInt()
        )
        icon?.draw(canvas)
    }

    /** 文本态边框：按风格返回虚线效果（0 = 实线返回 null）。 */
    private fun borderPathEffect(
        styleId: Int,
        strokeWidthPx: Float,
        flow: Boolean = false,
        speed: Int = 3,
    ): android.graphics.PathEffect? {
        if (styleId == 0) return null
        val on = (strokeWidthPx * 3f).coerceAtLeast(6f)
        val off = (strokeWidthPx * 2f).coerceAtLeast(4f)
        val phase = if (flow) flowPhasePx else 0f
        if (flow) {
            flowThisFrame = true
            // 速度 1..10 → 0.33x..3.33x（3 档正好 1.0x，和改造前一致）。
            flowSpeedFactor = (speed / 3f).coerceIn(0.33f, 3.34f)
        }
        return when (styleId) {
             1 -> android.graphics.DashPathEffect(
                floatArrayOf(on, off),
                phase,
            )
            2 -> android.graphics.DashPathEffect(floatArrayOf(on * 2.4f, off * 1.6f), phase)
            3 -> android.graphics.DashPathEffect(floatArrayOf(strokeWidthPx, off * 1.5f), phase)
            else -> null
        }
    }

    /** 画框选矩形：圆角为 0 时仍是 `drawRect`（与改造前像素级一致）。 */
    private fun drawSelectionRect(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerDp: Int,
        paint: Paint,
    ) {
        if (cornerDp <= 0) {
            canvas.drawRect(left, top, right, bottom, paint)
        } else {
            val radius = cornerDp * density
            canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
        }
    }

    private fun rectsEqual(left: Rect?, right: Rect?): Boolean {
        if (left == null && right == null) return true
        if (left == null || right == null) return false
        return left == right
    }

    companion object {
        private const val PREVIEW_STROKE_DP = 2.5f
        private const val DEFAULT_CROSS_ARM_DP = 7.5f
        private const val REFERENCE_CROSS_HALF_DP = 7.5f
        private const val CROSS_STROKE_DP = 2.5f
        /** 蚂蚁线重绘间隔（毫秒）：~30fps。 */
        private const val FLOW_FRAME_INTERVAL_MS = 40L
        private const val HINT_WINDOW_DP = 20f
        private const val HINT_OFFSET_X_DP = 15f
        private const val HINT_OFFSET_Y_DP = 20f
        private const val COLOR_ACTIVE = 0xFFE53935.toInt()
        private const val COLOR_PAUSED = 0xFFFFC107.toInt()
        private const val COLOR_REGIONAL_FILL = 0x33FFC107
        private const val COLOR_HINT_BADGE = 0xFFFFC107.toInt()

        /** 徽标里的字母/emoji 颜色。旧版是白色矢量图标（`#FFFFFF`），默认必须保持一致。 */
        private const val COLOR_HINT_GLYPH = 0xFFFFFFFF.toInt()
    }
}
