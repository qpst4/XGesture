package com.slideindex.app.overlay.animation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import com.slideindex.app.gesture.GestureAnimationProgress
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SwipeDirection
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Center
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Center2
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Click
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Down
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Down2
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Up
import com.slideindex.app.overlay.animation.GestureAnimationTriggerDirection.Up2
import com.slideindex.app.settings.AnimationStyle
import com.slideindex.app.settings.BubbleStyle
import com.slideindex.app.settings.CapsuleStyle
import com.slideindex.app.settings.WaveStyle
import com.slideindex.app.settings.animationIconInitialRotation
import com.slideindex.app.settings.waveStyleIconVector
import com.slideindex.app.ui.ThinActionIcons
import com.slideindex.app.ui.gestureTriggerIconImageVector
import com.slideindex.app.ui.gestureTriggerIconRotationZ
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

private const val NATIVE_MIN_VISIBLE_PROGRESS_PX = 16f

/**
 * 原生 [View] 版触钮手势动画绘制层（水波纹 / 胶囊 / 气泡）。
 *
 * 替代原全屏 `ComposeView`：
 * - 零 Compose 组合冷启动（即使在 ColorOS 15+ 按需挂载下，按下首帧即可同步绘制）；
 * - 拖动阶段由 [GestureAnimationState] 同步更新浮点坐标并直接 `invalidate()`，零协程/锁排队；
 * - 预分配 `Paint` / `Path` / `RectF`，矢量图标从 [ImageVector] 一次性编译为原生 `android.graphics.Path`
 *   缓存，`onDraw` 零堆分配。
 */
@SuppressLint("ViewConstructor")
internal class GestureAnimationView(
    context: Context,
    side: PanelSide,
) : View(context) {

    val animationState = GestureAnimationState(side = side, onInvalidate = ::invalidate)

    private var enabled: Boolean = false
    private var animationStyle: AnimationStyle? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val bezierPath = Path()
    private val bezierBounds = RectF()
    private val capsuleRect = RectF()

    init {
        setWillNotDraw(false)
        setLayerType(LAYER_TYPE_NONE, null)
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun hasOverlappingRendering(): Boolean = false

    fun updateStyle(enabled: Boolean, style: AnimationStyle?) {
        val changed = this.enabled != enabled || this.animationStyle != style
        this.enabled = enabled
        this.animationStyle = style
        if (changed) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!enabled) return
        val style = animationStyle ?: return
        val button = animationState.button ?: return

        val originXAnimVal = animationState.originXAnimVal
        val originYAnimVal = animationState.originYAnimVal
        val fingerXAnimVal = animationState.fingerXAnimVal
        val fingerYAnimVal = animationState.fingerYAnimVal
        if (originXAnimVal.isNaN() ||
            originYAnimVal.isNaN() ||
            fingerXAnimVal.isNaN() ||
            fingerYAnimVal.isNaN()
        ) {
            return
        }

        val viewW = width.toFloat()
        val viewH = height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        when (style) {
            is WaveStyle -> drawWave(
                canvas = canvas,
                style = style,
                button = button,
                viewW = viewW,
                viewH = viewH,
                originXAnimVal = originXAnimVal,
                originYAnimVal = originYAnimVal,
                fingerXAnimVal = fingerXAnimVal,
                fingerYAnimVal = fingerYAnimVal,
            )
            is CapsuleStyle -> drawCapsule(
                canvas = canvas,
                style = style,
                button = button,
                viewW = viewW,
                viewH = viewH,
                originXAnimVal = originXAnimVal,
                originYAnimVal = originYAnimVal,
                fingerXAnimVal = fingerXAnimVal,
                fingerYAnimVal = fingerYAnimVal,
            )
            is BubbleStyle -> drawBubble(
                canvas = canvas,
                style = style,
                button = button,
                viewW = viewW,
                viewH = viewH,
                originXAnimVal = originXAnimVal,
                originYAnimVal = originYAnimVal,
                fingerXAnimVal = fingerXAnimVal,
                fingerYAnimVal = fingerYAnimVal,
            )
        }
    }

    private fun drawCapsule(
        canvas: Canvas,
        style: CapsuleStyle,
        button: GestureAnimationButton,
        viewW: Float,
        viewH: Float,
        originXAnimVal: Float,
        originYAnimVal: Float,
        fingerXAnimVal: Float,
        fingerYAnimVal: Float,
    ) {
        val progress = GestureAnimationProgress.progress(
            position = button.position,
            originX = originXAnimVal,
            originY = originYAnimVal,
            fingerX = fingerXAnimVal,
            fingerY = fingerYAnimVal,
            swipeDirection = animationState.swipeDirection,
        ).coerceAtLeast(NATIVE_MIN_VISIBLE_PROGRESS_PX) * animationState.entryRamp
        if (progress <= 1f) return

        val yShift = animationState.displayYOffset(button.position)
        val horizontalAlongEdge = GestureAnimationProgress.isHorizontalAlongEdge(
            button.position,
            animationState.swipeDirection,
        )

        val thickness = style.thickness.toFloat().coerceAtLeast(1f)
        val strokeWidth = style.strokeWidth.toFloat()
        val maxLength = style.maxLength.toFloat().coerceAtLeast(thickness)
        val length = progress.coerceAtMost(maxLength).coerceAtLeast(thickness)
        val entryDistance = (thickness + strokeWidth * 2f).coerceAtLeast(1f)
        val entryProgress = (progress / entryDistance).coerceIn(0f, 1f)
        val centerShiftRatio = (progress / maxLength).coerceIn(0f, 1f) * 0.2f

        val left: Float
        val top: Float
        val rectW: Float
        val rectH: Float
        if (horizontalAlongEdge) {
            val centerY = when (button.position) {
                GestureAnimationPosition.Bottom -> viewH + yShift
                GestureAnimationPosition.Top -> yShift
                else -> 0f
            }
            val slideRight = animationState.swipeDirection == SwipeDirection.DOWN ||
                animationState.swipeDirection == SwipeDirection.DOWN_RIGHT
            val animatedLength = lerpFloat(0f, length, entryProgress)
            val anchorX = originXAnimVal + (fingerXAnimVal - originXAnimVal) * centerShiftRatio
            left = if (slideRight) anchorX else anchorX - animatedLength
            top = centerY - thickness / 2f
            rectW = animatedLength
            rectH = thickness
        } else {
            val centerX = when (button.position) {
                GestureAnimationPosition.Left, GestureAnimationPosition.Right -> 0f
                GestureAnimationPosition.Bottom, GestureAnimationPosition.Top ->
                    (originXAnimVal + (fingerXAnimVal - originXAnimVal) * centerShiftRatio)
                        .safeCoerceIn(thickness / 2f, viewW - thickness / 2f)
            }
            val centerY = when (button.position) {
                GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                    (originYAnimVal + (fingerYAnimVal - originYAnimVal) * centerShiftRatio + yShift)
                        .safeCoerceIn(thickness / 2f, viewH - thickness / 2f)
                GestureAnimationPosition.Bottom -> yShift
                GestureAnimationPosition.Top -> viewH + yShift
            }
            val leftStart = lerpFloat(-length - strokeWidth, 0f, entryProgress)
            val rightStart = lerpFloat(viewW + strokeWidth, viewW - length, entryProgress)
            val bottomStart = lerpFloat(viewH + strokeWidth, viewH - length, entryProgress) + yShift
            val topStart = lerpFloat(-length - strokeWidth, 0f, entryProgress) + yShift
            when (button.position) {
                GestureAnimationPosition.Left -> {
                    left = leftStart
                    top = centerY - thickness / 2f
                    rectW = length
                    rectH = thickness
                }
                GestureAnimationPosition.Right -> {
                    left = rightStart
                    top = centerY - thickness / 2f
                    rectW = length
                    rectH = thickness
                }
                GestureAnimationPosition.Bottom -> {
                    left = centerX - thickness / 2f
                    top = bottomStart
                    rectW = thickness
                    rectH = length
                }
                GestureAnimationPosition.Top -> {
                    left = centerX - thickness / 2f
                    top = topStart
                    rectW = thickness
                    rectH = length
                }
            }
        }

        val radiusCap = minOf(rectW, rectH) / 2f
        val cornerRadius = style.cornerRadius.toFloat().safeCoerceIn(0f, radiusCap)
        val canTriggered = animationState.canDistanceTriggered(button, isLongSlide = false)
        val isLongSlide = animationState.canDistanceTriggered(button, isLongSlide = true) ||
            animationState.triggerDirection.isLong ||
            animationState.currentTrigger?.isLongDistance == true
        val activeAlpha = if (canTriggered) 1f else 0.35f

        capsuleRect.set(left, top, left + rectW, top + rectH)
        fillPaint.color = style.backgroundColor
        canvas.drawRoundRect(capsuleRect, cornerRadius, cornerRadius, fillPaint)
        if (style.strokeWidth > 0) {
            strokePaint.color = style.strokeColor
            strokePaint.strokeWidth = strokeWidth
            canvas.drawRoundRect(capsuleRect, cornerRadius, cornerRadius, strokePaint)
        }

        val iconSize = minOf(rectW, rectH) * style.iconScale
        drawGestureIcon(
            canvas = canvas,
            button = button,
            iconType = style.iconType,
            iconColor = style.iconColor,
            activeAlpha = activeAlpha,
            isLongSlide = isLongSlide,
            centerX = left + rectW / 2f,
            centerY = top + rectH / 2f,
            iconSize = iconSize,
        )
    }

    private fun drawBubble(
        canvas: Canvas,
        style: BubbleStyle,
        button: GestureAnimationButton,
        viewW: Float,
        viewH: Float,
        originXAnimVal: Float,
        originYAnimVal: Float,
        fingerXAnimVal: Float,
        fingerYAnimVal: Float,
    ) {
        val progress = GestureAnimationProgress.progress(
            position = button.position,
            originX = originXAnimVal,
            originY = originYAnimVal,
            fingerX = fingerXAnimVal,
            fingerY = fingerYAnimVal,
            swipeDirection = animationState.swipeDirection,
        ).coerceAtLeast(NATIVE_MIN_VISIBLE_PROGRESS_PX) * animationState.entryRamp
        if (progress <= 1f) return

        val yShift = animationState.displayYOffset(button.position)
        val horizontalAlongEdge = GestureAnimationProgress.isHorizontalAlongEdge(
            button.position,
            animationState.swipeDirection,
        )

        val diameter = style.diameter.toFloat().coerceAtLeast(1f)
        val radius = diameter / 2f
        val strokeWidth = style.strokeWidth.toFloat()
        val offset = progress.coerceAtMost(style.maxOffset.toFloat().coerceAtLeast(radius))
        val centerShiftRatio = (progress / style.maxOffset.toFloat().coerceAtLeast(1f))
            .coerceIn(0f, 1f) * 0.18f

        val centerX = when (button.position) {
            GestureAnimationPosition.Left -> -radius + offset
            GestureAnimationPosition.Right -> viewW + radius - offset
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top ->
                if (horizontalAlongEdge) {
                    val slideRight = animationState.swipeDirection == SwipeDirection.DOWN ||
                        animationState.swipeDirection == SwipeDirection.DOWN_RIGHT
                    val anchorX = originXAnimVal + (fingerXAnimVal - originXAnimVal) * centerShiftRatio
                    if (slideRight) {
                        (anchorX + offset).safeCoerceIn(radius, viewW - radius)
                    } else {
                        (anchorX - offset).safeCoerceIn(radius, viewW - radius)
                    }
                } else {
                    (originXAnimVal + (fingerXAnimVal - originXAnimVal) * centerShiftRatio)
                        .safeCoerceIn(radius, viewW - radius)
                }
        }
        val centerY = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                (originYAnimVal + (fingerYAnimVal - originYAnimVal) * centerShiftRatio + yShift)
                    .safeCoerceIn(radius, viewH - radius)
            GestureAnimationPosition.Bottom ->
                if (horizontalAlongEdge) viewH + yShift else viewH + radius - offset + yShift
            GestureAnimationPosition.Top ->
                if (horizontalAlongEdge) yShift else -radius + offset + yShift
        }

        val canTriggered = animationState.canDistanceTriggered(button, isLongSlide = false)
        val isLongSlide = animationState.canDistanceTriggered(button, isLongSlide = true) ||
            animationState.triggerDirection.isLong ||
            animationState.currentTrigger?.isLongDistance == true
        val activeAlpha = if (canTriggered) 1f else 0.35f

        fillPaint.color = style.backgroundColor
        canvas.drawCircle(centerX, centerY, radius, fillPaint)
        if (style.strokeWidth > 0) {
            strokePaint.color = style.strokeColor
            strokePaint.strokeWidth = strokeWidth
            canvas.drawCircle(centerX, centerY, radius - strokeWidth / 2f, strokePaint)
        }

        val iconSize = diameter * style.iconScale
        drawGestureIcon(
            canvas = canvas,
            button = button,
            iconType = style.iconType,
            iconColor = style.iconColor,
            activeAlpha = activeAlpha,
            isLongSlide = isLongSlide,
            centerX = centerX,
            centerY = centerY,
            iconSize = iconSize,
        )
    }

    private fun drawWave(
        canvas: Canvas,
        style: WaveStyle,
        button: GestureAnimationButton,
        viewW: Float,
        viewH: Float,
        originXAnimVal: Float,
        originYAnimVal: Float,
        fingerXAnimVal: Float,
        fingerYAnimVal: Float,
    ) {
        val alongEdgeOffset = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> fingerYAnimVal - originYAnimVal
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> fingerXAnimVal - originXAnimVal
        }
        val inwardOffset = when (button.position) {
            GestureAnimationPosition.Left -> fingerXAnimVal
            GestureAnimationPosition.Right -> -fingerXAnimVal
            GestureAnimationPosition.Top -> fingerYAnimVal
            GestureAnimationPosition.Bottom -> -fingerYAnimVal
        }
        when (button.position) {
            GestureAnimationPosition.Left -> if (fingerXAnimVal < 0f) return
            GestureAnimationPosition.Right -> if (fingerXAnimVal > 0f) return
            GestureAnimationPosition.Top, GestureAnimationPosition.Bottom ->
                if (inwardOffset <= 1f && abs(alongEdgeOffset) <= 1f) return
        }

        val density = resources.displayMetrics.density
        val bezierOffset = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                if (style.safeBounds) 70f * density else 0f
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> 0f
        }
        val bezierSpacing = if (style.safeBounds) 40f * density else 0f
        val bezierMaxWidth = style.width.toFloat()
        val bezierLengthHalf = bezierMaxWidth * style.bezierLengthHalfRatio
        val bezierTransformOffsetCoerce = if (style.transformEnabled) bezierLengthHalf / 2f else 0f

        val yShift = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                animationState.displayYOffset(button.position)
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> 0f
        }
        val originYDisplay = originYAnimVal + yShift

        val transformOffset = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> originYAnimVal - fingerYAnimVal
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> originXAnimVal - fingerXAnimVal
        }.safeCoerceIn(-bezierTransformOffsetCoerce, bezierTransformOffsetCoerce)

        val safeOrigin = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> originYDisplay - bezierOffset
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> originXAnimVal - bezierOffset
        }.safeCoerceIn(
            minimumValue = if (style.safeBounds) bezierLengthHalf + bezierSpacing else 0f,
            maximumValue = when (button.position) {
                GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                    if (style.safeBounds) viewH - bezierLengthHalf - bezierSpacing else viewH
                GestureAnimationPosition.Bottom, GestureAnimationPosition.Top ->
                    if (style.safeBounds) viewW - bezierLengthHalf - bezierSpacing else viewW
            },
        )

        val path = bezierPath
        path.reset()
        val moveToX = when (button.position) {
            GestureAnimationPosition.Left -> 0f
            GestureAnimationPosition.Right -> viewW
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> safeOrigin - bezierLengthHalf
        }
        val moveToY = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> safeOrigin - bezierLengthHalf
            GestureAnimationPosition.Bottom -> viewH
            GestureAnimationPosition.Top -> 0f
        }
        path.moveTo(moveToX, moveToY)

        val factor = density
        when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> {
                val isLeft = button.position == GestureAnimationPosition.Left
                val safeFingerX = if (isLeft) {
                    fingerXAnimVal.coerceAtMost(bezierMaxWidth)
                } else {
                    (viewW + fingerXAnimVal).coerceAtLeast(viewW - bezierMaxWidth)
                }
                val outerX = if (isLeft) -factor else viewW + factor
                val edgeX = if (isLeft) 0f else viewW
                var safeFingerY = safeOrigin - bezierLengthHalf / 2.5f - transformOffset
                path.cubicTo(
                    outerX, safeFingerY,
                    safeFingerX, safeFingerY,
                    safeFingerX, safeOrigin - transformOffset,
                )
                safeFingerY = safeOrigin + bezierLengthHalf / 2.5f - transformOffset
                path.cubicTo(
                    safeFingerX, safeFingerY,
                    edgeX, safeFingerY,
                    outerX, safeOrigin + bezierLengthHalf,
                )
            }
            GestureAnimationPosition.Top, GestureAnimationPosition.Bottom -> {
                val isTop = button.position == GestureAnimationPosition.Top
                val depth = inwardOffset.coerceIn(0f, bezierMaxWidth)
                val edgeY = if (isTop) 0f else viewH
                val outerY = if (isTop) -factor else viewH + factor
                val bulgeY = if (isTop) depth else viewH - depth
                val firstControlX = safeOrigin - bezierLengthHalf / 2.5f - transformOffset
                val secondControlX = safeOrigin + bezierLengthHalf / 2.5f - transformOffset
                path.cubicTo(
                    firstControlX, outerY,
                    firstControlX, bulgeY,
                    safeOrigin - transformOffset, bulgeY,
                )
                path.cubicTo(
                    secondControlX, bulgeY,
                    secondControlX, edgeY,
                    safeOrigin + bezierLengthHalf, outerY,
                )
            }
        }

        if (style.strokeWidth > 0) {
            val sw = style.strokeWidth.toFloat()
            when (button.position) {
                GestureAnimationPosition.Left -> path.offset(-sw, 0f)
                GestureAnimationPosition.Right -> path.offset(sw, 0f)
                GestureAnimationPosition.Bottom -> path.offset(0f, sw)
                GestureAnimationPosition.Top -> path.offset(0f, -sw)
            }
        }

        fillPaint.color = style.backgroundColor
        canvas.drawPath(path, fillPaint)
        if (style.strokeWidth > 0) {
            strokePaint.color = style.strokeColor
            strokePaint.strokeWidth = style.strokeWidth.toFloat()
            canvas.drawPath(path, strokePaint)
        }

        @Suppress("DEPRECATION")
        path.computeBounds(bezierBounds, true)
        when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                bezierBounds.offset(0f, -transformOffset)
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top ->
                bezierBounds.offset(-transformOffset, 0f)
        }

        val canTriggered = animationState.canDistanceTriggered(button, isLongSlide = false)
        val isLongSlide = animationState.canDistanceTriggered(button, isLongSlide = true) ||
            animationState.triggerDirection.isLong ||
            animationState.currentTrigger?.isLongDistance == true
        val iconSize = when (button.position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
                bezierBounds.width() * style.iconScale
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top ->
                bezierBounds.height() * style.iconScale
        }
        drawGestureIcon(
            canvas = canvas,
            button = button,
            iconType = style.iconType,
            iconColor = style.iconColor,
            activeAlpha = if (canTriggered) 1f else 0.35f,
            isLongSlide = isLongSlide,
            centerX = bezierBounds.centerX(),
            centerY = bezierBounds.centerY(),
            iconSize = iconSize,
        )
    }

    private fun drawGestureIcon(
        canvas: Canvas,
        button: GestureAnimationButton,
        iconType: Int,
        iconColor: Int,
        activeAlpha: Float,
        isLongSlide: Boolean,
        centerX: Float,
        centerY: Float,
        iconSize: Float,
    ) {
        if (iconSize <= 0.5f) return
        val side = button.position.toPanelSide()
        val trigger = animationState.currentTrigger
        val isCorner = trigger?.isCornerSwipe == true
        val isReturn = trigger?.isReturnSwipe == true
        val baseVector = waveStyleIconVector(iconType, isLong = isLongSlide)
        val iconVector = when {
            trigger != null && isCorner -> resolveCornerVector(side, trigger, baseVector)
            isReturn -> ThinActionIcons.SwipeReturn
            else -> baseVector
        }
        val compiled = CompiledVectorIconCache.get(iconVector)
        if (compiled.layers.isEmpty() || compiled.viewportWidth <= 0f || compiled.viewportHeight <= 0f) {
            return
        }

        val degree = nativeIconRotationDegrees(
            position = button.position,
            trigger = trigger,
            triggerDirection = animationState.triggerDirection,
            swipeDirection = animationState.swipeDirection,
        )
        val tintedColor = applyAlphaToColor(iconColor, activeAlpha)

        canvas.save()
        if (degree != 0f) {
            canvas.rotate(degree, centerX, centerY)
        }
        canvas.translate(centerX - iconSize / 2f, centerY - iconSize / 2f)
        canvas.scale(iconSize / compiled.viewportWidth, iconSize / compiled.viewportHeight)
        for (i in compiled.layers.indices) {
            val layer = compiled.layers[i]
            if (layer.hasFill) {
                iconFillPaint.color = applyAlphaToColor(tintedColor, layer.fillAlpha)
                canvas.drawPath(layer.path, iconFillPaint)
            }
            if (layer.hasStroke && layer.strokeWidth > 0f) {
                iconStrokePaint.color = applyAlphaToColor(tintedColor, layer.strokeAlpha)
                iconStrokePaint.strokeWidth = layer.strokeWidth
                iconStrokePaint.strokeCap = layer.strokeCap
                iconStrokePaint.strokeJoin = layer.strokeJoin
                iconStrokePaint.strokeMiter = layer.strokeMiter
                canvas.drawPath(layer.path, iconStrokePaint)
            }
        }
        canvas.restore()
    }

    private fun resolveCornerVector(
        side: PanelSide,
        trigger: GestureTriggerType,
        fallback: ImageVector,
    ): ImageVector {
        val vector = gestureTriggerIconImageVector(side, trigger)
        return when (vector) {
            ThinActionIcons.CornerArrowUpRight,
            ThinActionIcons.CornerArrowDownRight,
            ThinActionIcons.DoubleCornerArrowUpRight,
            ThinActionIcons.DoubleCornerArrowDownRight,
            -> vector
            else -> fallback
        }
    }
}

private class CompiledPathLayer(
    val path: Path,
    val hasFill: Boolean,
    val fillAlpha: Float,
    val hasStroke: Boolean,
    val strokeAlpha: Float,
    val strokeWidth: Float,
    val strokeCap: Paint.Cap,
    val strokeJoin: Paint.Join,
    val strokeMiter: Float,
)

private class CompiledVectorIcon(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val layers: List<CompiledPathLayer>,
)

/**
 * 将 Compose [ImageVector] 一次性编译为原生 [Path] 图层并永久缓存，
 * 让原生 [GestureAnimationView] 在零 Compose / 零堆分配下 100% 还原原矢量图标。
 */
private object CompiledVectorIconCache {
    private val cache = ConcurrentHashMap<ImageVector, CompiledVectorIcon>()

    fun get(vector: ImageVector): CompiledVectorIcon =
        cache.getOrPut(vector) { compile(vector) }

    private fun compile(vector: ImageVector): CompiledVectorIcon {
        val layers = ArrayList<CompiledPathLayer>(4)
        collectGroup(vector.root, Matrix(), layers)
        return CompiledVectorIcon(
            viewportWidth = vector.viewportWidth,
            viewportHeight = vector.viewportHeight,
            layers = layers,
        )
    }

    private fun collectGroup(
        group: VectorGroup,
        parentMatrix: Matrix,
        out: MutableList<CompiledPathLayer>,
    ) {
        val local = Matrix(parentMatrix)
        if (group.translationX != 0f || group.translationY != 0f) {
            local.preTranslate(group.translationX, group.translationY)
        }
        if (group.pivotX != 0f || group.pivotY != 0f) {
            local.preTranslate(group.pivotX, group.pivotY)
        }
        if (group.rotation != 0f) {
            local.preRotate(group.rotation)
        }
        if (group.scaleX != 1f || group.scaleY != 1f) {
            local.preScale(group.scaleX, group.scaleY)
        }
        if (group.pivotX != 0f || group.pivotY != 0f) {
            local.preTranslate(-group.pivotX, -group.pivotY)
        }

        for (i in 0 until group.size) {
            when (val node = group[i]) {
                is VectorGroup -> collectGroup(node, local, out)
                is VectorPath -> {
                    val path = Path(node.pathData.toPath().asAndroidPath())
                    path.fillType = when (node.pathFillType) {
                        PathFillType.EvenOdd -> Path.FillType.EVEN_ODD
                        else -> Path.FillType.WINDING
                    }
                    if (!local.isIdentity) {
                        path.transform(local)
                    }
                    out += CompiledPathLayer(
                        path = path,
                        hasFill = node.fill != null,
                        fillAlpha = node.fillAlpha,
                        hasStroke = node.stroke != null,
                        strokeAlpha = node.strokeAlpha,
                        strokeWidth = node.strokeLineWidth,
                        strokeCap = when (node.strokeLineCap) {
                            StrokeCap.Round -> Paint.Cap.ROUND
                            StrokeCap.Square -> Paint.Cap.SQUARE
                            else -> Paint.Cap.BUTT
                        },
                        strokeJoin = when (node.strokeLineJoin) {
                            StrokeJoin.Round -> Paint.Join.ROUND
                            StrokeJoin.Bevel -> Paint.Join.BEVEL
                            else -> Paint.Join.MITER
                        },
                        strokeMiter = node.strokeLineMiter,
                    )
                }
            }
        }
    }
}

private fun applyAlphaToColor(argb: Int, factor: Float): Int {
    if (factor >= 0.999f) return argb
    val alpha = (Color.alpha(argb) * factor.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
    return (argb and 0x00FFFFFF) or (alpha shl 24)
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun Float.safeCoerceIn(minimumValue: Float, maximumValue: Float): Float = when {
    isNaN() -> 0f
    minimumValue <= maximumValue -> coerceIn(minimumValue, maximumValue)
    else -> (minimumValue + maximumValue) / 2f
}

private fun nativeIconRotationDegrees(
    position: GestureAnimationPosition,
    trigger: GestureTriggerType?,
    triggerDirection: GestureAnimationTriggerDirection,
    swipeDirection: SwipeDirection?,
): Float {
    if (trigger != null) {
        return gestureTriggerIconRotationZ(position.toPanelSide(), trigger)
    }
    return animationIconInitialRotation(position) +
        nativeTriggerRotationOffset(triggerDirection, position, swipeDirection)
}

private fun nativeTriggerRotationOffset(
    triggerDirection: GestureAnimationTriggerDirection,
    position: GestureAnimationPosition,
    swipeDirection: SwipeDirection?,
): Float {
    if (position == GestureAnimationPosition.Top || position == GestureAnimationPosition.Bottom) {
        val leftOffset = if (position == GestureAnimationPosition.Top) 90f else -90f
        val rightOffset = if (position == GestureAnimationPosition.Top) -90f else 90f
        val leftDiagOffset = if (position == GestureAnimationPosition.Top) 45f else -45f
        val rightDiagOffset = if (position == GestureAnimationPosition.Top) -45f else 45f
        return when (swipeDirection) {
            SwipeDirection.UP -> leftOffset
            SwipeDirection.DOWN -> rightOffset
            SwipeDirection.UP_RIGHT -> leftDiagOffset
            SwipeDirection.DOWN_RIGHT -> rightDiagOffset
            SwipeDirection.IN, null -> when (triggerDirection) {
                Up, Up2 -> leftOffset
                Down, Down2 -> rightOffset
                else -> 0f
            }
        }
    }
    return when (position) {
        GestureAnimationPosition.Left -> when (swipeDirection) {
            SwipeDirection.UP -> -90f
            SwipeDirection.DOWN -> 90f
            SwipeDirection.UP_RIGHT -> -45f
            SwipeDirection.DOWN_RIGHT -> 45f
            SwipeDirection.IN -> 0f
            null -> nativeLeftRightFallback(triggerDirection, position)
        }
        GestureAnimationPosition.Right -> when (swipeDirection) {
            SwipeDirection.UP -> 90f
            SwipeDirection.DOWN -> -90f
            SwipeDirection.UP_RIGHT -> 45f
            SwipeDirection.DOWN_RIGHT -> -45f
            SwipeDirection.IN -> 0f
            null -> nativeLeftRightFallback(triggerDirection, position)
        }
    }
}

private fun nativeLeftRightFallback(
    triggerDirection: GestureAnimationTriggerDirection,
    position: GestureAnimationPosition,
): Float = when (triggerDirection) {
    Up -> when (position) {
        GestureAnimationPosition.Left -> -45f
        GestureAnimationPosition.Right -> 45f
        else -> 0f
    }
    Center, Center2, Click -> 0f
    Down -> when (position) {
        GestureAnimationPosition.Left -> 45f
        GestureAnimationPosition.Right -> -45f
        else -> 0f
    }
    Up2 -> when (position) {
        GestureAnimationPosition.Left -> -90f
        GestureAnimationPosition.Right -> 90f
        else -> 0f
    }
    Down2 -> when (position) {
        GestureAnimationPosition.Left -> 90f
        GestureAnimationPosition.Right -> -90f
        else -> 0f
    }
}
