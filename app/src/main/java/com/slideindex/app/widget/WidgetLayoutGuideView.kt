package com.slideindex.app.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 调整布局态全屏参考引导层（放在卡片之下）：
 * 1. 整屏挖空点阵（对齐一墨 `lf5.smali`：生成整屏格点，只跳过落在面板内部的点）；
 * 2. 面板蓝色圆角描边、四边短拖条、四角圆角折线手柄（命中高亮/加粗）；
 * 3. ±8dp 吸附命中时的水平/垂直贯通虚线。
 */
class WidgetLayoutGuideView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val accentColor = 0xFF3B82F6.toInt()
    private val accentHighlightColor = 0xFF60A5FA.toInt()

    private var panelLeft = 0f
    private var panelTop = 0f
    private var panelRight = 0f
    private var panelBottom = 0f
    private var gridOriginX = 0f
    private var gridOriginY = 0f
    private var cellStepPx = 0f
    private var cornerRadiusPx = 28f * density

    private var activeMode: LayoutAdjustMode = LayoutAdjustMode.NONE
    private var snapLineXRatio: Float? = null
    private var snapLineYRatio: Float? = null

    private var dotAlpha = DOT_ALPHA_IDLE
    private var dotAlphaAnimator: ValueAnimator? = null

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val edgeHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 4f * density
    }

    private val cornerHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 3.5f * density
    }

    private val snapLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE63B82F6.toInt() // 主题色 90%
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 5f * density), 0f)
    }

    private val borderRect = RectF()
    private val cornerPath = Path()

    init {
        isClickable = false
        isFocusable = false
        visibility = GONE
    }

    fun updateGeometry(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cellStepPx: Float,
        cornerRadiusPx: Float = 28f * density,
        gridOriginX: Float = left,
        gridOriginY: Float = top,
    ) {
        panelLeft = left
        panelTop = top
        panelRight = right
        panelBottom = bottom
        this.gridOriginX = gridOriginX
        this.gridOriginY = gridOriginY
        this.cellStepPx = cellStepPx
        this.cornerRadiusPx = cornerRadiusPx
        invalidate()
    }

    fun updateInteractionState(
        mode: LayoutAdjustMode,
        snapXRatio: Float?,
        snapYRatio: Float?,
    ) {
        val wasIdle = activeMode == LayoutAdjustMode.NONE
        val isIdle = mode == LayoutAdjustMode.NONE
        activeMode = mode
        snapLineXRatio = snapXRatio
        snapLineYRatio = snapYRatio
        if (wasIdle != isIdle) {
            animateDotAlpha(if (isIdle) DOT_ALPHA_IDLE else DOT_ALPHA_ACTIVE)
        }
        invalidate()
    }

    private fun animateDotAlpha(target: Float) {
        dotAlphaAnimator?.cancel()
        dotAlphaAnimator = ValueAnimator.ofFloat(dotAlpha, target).apply {
            duration = DOT_ALPHA_ANIM_MS
            addUpdateListener { anim ->
                dotAlpha = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        dotAlphaAnimator?.cancel()
        dotAlphaAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        drawFullScreenGridDots(canvas)
        drawSnapLines(canvas)
        drawPanelFrameAndHandles(canvas)
    }

    /**
     * 对齐一墨 `lf5.smali`：
     * 以内部图标网格的真实左上角（[gridOriginX]/[gridOriginY]）和格子步长向全屏铺点，
     * 挖空区域仍按面板外框矩形（内缩 2dp）跳过，保证点阵既不盖住卡片、又与图标格严格对齐。
     */
    private fun drawFullScreenGridDots(canvas: Canvas) {
        val step = cellStepPx
        if (step < 8f) return
        val inset = 2f * density
        val holeLeft = panelLeft + inset
        val holeTop = panelTop + inset
        val holeRight = panelRight - inset
        val holeBottom = panelBottom - inset

        val minCol = floor(-gridOriginX / step).toInt()
        val maxCol = ceil((width - gridOriginX) / step).toInt()
        val minRow = floor(-gridOriginY / step).toInt()
        val maxRow = ceil((height - gridOriginY) / step).toInt()

        dotPaint.alpha = (dotAlpha * 255f).toInt().coerceIn(0, 255)
        val dotRadius = 2f * density

        for (r in minRow..maxRow) {
            val y = gridOriginY + r * step
            if (y < -dotRadius || y > height + dotRadius) continue
            for (c in minCol..maxCol) {
                val x = gridOriginX + c * step
                if (x < -dotRadius || x > width + dotRadius) continue
                if (x > holeLeft && x < holeRight && y > holeTop && y < holeBottom) {
                    continue
                }
                canvas.drawCircle(x, y, dotRadius, dotPaint)
            }
        }
    }

    private fun drawSnapLines(canvas: Canvas) {
        snapLineXRatio?.let { ratio ->
            val x = ratio * width
            canvas.drawLine(x, 0f, x, height.toFloat(), snapLinePaint)
        }
        snapLineYRatio?.let { ratio ->
            val y = ratio * height
            canvas.drawLine(0f, y, width.toFloat(), y, snapLinePaint)
        }
    }

    private fun drawPanelFrameAndHandles(canvas: Canvas) {
        if (panelRight <= panelLeft || panelBottom <= panelTop) return
        val rectW = panelRight - panelLeft
        val rectH = panelBottom - panelTop

        // 外圈蓝色圆角描边
        borderRect.set(panelLeft, panelTop, panelRight, panelBottom)
        borderPaint.color = if (activeMode != LayoutAdjustMode.NONE) accentHighlightColor else accentColor
        canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)

        // 四边短拖条（4dp 厚、5dp 内缩、长约 26dp 且不超过边长的 28%）
        val barInset = 5f * density
        val maxBarLen = 26f * density
        val horzBarHalf = min(maxBarLen, rectW * 0.28f) / 2f
        val vertBarHalf = min(maxBarLen, rectH * 0.28f) / 2f
        val centerX = (panelLeft + panelRight) / 2f
        val centerY = (panelTop + panelBottom) / 2f

        fun drawEdgeBar(highlighted: Boolean, x1: Float, y1: Float, x2: Float, y2: Float) {
            edgeHandlePaint.color = if (highlighted) accentHighlightColor else accentColor
            edgeHandlePaint.strokeWidth = (if (highlighted) 5f else 4f) * density
            canvas.drawLine(x1, y1, x2, y2, edgeHandlePaint)
        }

        drawEdgeBar(
            activeMode == LayoutAdjustMode.RESIZE_TOP,
            centerX - horzBarHalf,
            panelTop + barInset,
            centerX + horzBarHalf,
            panelTop + barInset,
        )
        drawEdgeBar(
            activeMode == LayoutAdjustMode.RESIZE_BOTTOM,
            centerX - horzBarHalf,
            panelBottom - barInset,
            centerX + horzBarHalf,
            panelBottom - barInset,
        )
        drawEdgeBar(
            activeMode == LayoutAdjustMode.RESIZE_LEFT,
            panelLeft + barInset,
            centerY - vertBarHalf,
            panelLeft + barInset,
            centerY + vertBarHalf,
        )
        drawEdgeBar(
            activeMode == LayoutAdjustMode.RESIZE_RIGHT,
            panelRight - barInset,
            centerY - vertBarHalf,
            panelRight - barInset,
            centerY + vertBarHalf,
        )

        // 四角圆角折线手柄（略微外扩 2dp，与一墨 adjusted.png 一致）
        val cornerOut = 2f * density
        val arm = min(18f * density, min(rectW, rectH) * 0.22f)
        val l = panelLeft - cornerOut
        val t = panelTop - cornerOut
        val r = panelRight + cornerOut
        val b = panelBottom + cornerOut

        fun drawCorner(highlighted: Boolean, x1: Float, y1: Float, cx: Float, cy: Float, x2: Float, y2: Float) {
            cornerHandlePaint.color = if (highlighted) accentHighlightColor else accentColor
            cornerHandlePaint.strokeWidth = (if (highlighted) 4.8f else 3.5f) * density
            cornerPath.reset()
            cornerPath.moveTo(x1, y1)
            cornerPath.lineTo(cx, cy)
            cornerPath.lineTo(x2, y2)
            canvas.drawPath(cornerPath, cornerHandlePaint)
        }

        drawCorner(activeMode == LayoutAdjustMode.RESIZE_TOP_LEFT, l, t + arm, l, t, l + arm, t)
        drawCorner(activeMode == LayoutAdjustMode.RESIZE_TOP_RIGHT, r - arm, t, r, t, r, t + arm)
        drawCorner(activeMode == LayoutAdjustMode.RESIZE_BOTTOM_LEFT, l, b - arm, l, b, l + arm, b)
        drawCorner(activeMode == LayoutAdjustMode.RESIZE_BOTTOM_RIGHT, r - arm, b, r, b, r, b - arm)
    }

    companion object {
        private const val DOT_ALPHA_IDLE = 0.22f
        private const val DOT_ALPHA_ACTIVE = 0.42f
        private const val DOT_ALPHA_ANIM_MS = 150L
    }
}
