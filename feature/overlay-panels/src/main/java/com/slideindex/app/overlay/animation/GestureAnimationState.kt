package com.slideindex.app.overlay.animation

/*
 * Portions derived from SideGesture (https://github.com/aaronzzx/gulugulu)
 * Licensed under Apache-2.0. Modified for com.slideindex.app.
 */

import androidx.compose.ui.geometry.Offset
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.slideindex.app.gesture.GestureTriggerType
import com.slideindex.app.gesture.SwipeDirection
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.perf.PerfProbe
import com.slideindex.app.settings.WaveStyle
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 触钮手势拖动动画状态机（同步更新 + 原生 [SpringAnimation] 回弹）。
 *
 * 拖动阶段是硬实时路径：直接同步写入原始浮点坐标并回调 [onInvalidate]，
 * 彻底消除原先 Compose `scope.launch { Animatable.snapTo(...) }` 带来的跨帧协程调度、
 * `MutatorMutex` 挂起锁竞争与 Snapshot 通知开销。
 */
class GestureAnimationState(
    private val side: PanelSide,
    private val onInvalidate: () -> Unit = {},
) {
    /** 兼容旧签名（预览/测试如有调用可直接复用）。 */
    @Suppress("UNUSED_PARAMETER")
    constructor(scope: CoroutineScope, side: PanelSide) : this(side = side, onInvalidate = {})

    var button: GestureAnimationButton? = null
        private set
    var triggerDirection: GestureAnimationTriggerDirection = GestureAnimationTriggerDirection.Center2
        private set
    var swipeDirection: SwipeDirection? = null
        private set
    var currentTrigger: GestureTriggerType? = null
        private set
    var currentDistancePx: Float = 0f
        private set
    var isActive: Boolean = false
        private set

    /**
     * 绘制进度的时间入场系数。
     *
     * 恒为 1：按下瞬间画出来的进度就等于实际位移。
     */
    internal val entryRamp: Float get() = 1f

    private var origin = Offset.Unspecified
    private var finger = Offset.Unspecified

    var originXAnimVal: Float = Float.NaN
        private set
    var originYAnimVal: Float = Float.NaN
        private set
    var fingerXAnimVal: Float = Float.NaN
        private set
    var fingerYAnimVal: Float = Float.NaN
        private set

    private var settleXAnim: SpringAnimation? = null
    private var settleYAnim: SpringAnimation? = null
    private var settleGeneration: Int = 0
    private var pendingSettleCount: Int = 0

    val isSettling: Boolean
        get() = pendingSettleCount > 0

    var onSettled: (() -> Unit)? = null

    var shortTriggerDistancePx: Float = 0f
    var longTriggerDistancePx: Float = 0f
    var stickySlideEnabled: Boolean = false
    var stickySlidePx: Float = 0f

    var hintFingerOffsetPx: Float = 0f

    /** 仅用于绘制：相对手指的视觉偏移（屏幕 Y）；触发改动仍按真实手指位置。 */
    fun displayYOffset(position: GestureAnimationPosition): Float {
        if (hintFingerOffsetPx <= 0f) return 0f
        return when (position) {
            GestureAnimationPosition.Top -> hintFingerOffsetPx
            GestureAnimationPosition.Left,
            GestureAnimationPosition.Right,
            GestureAnimationPosition.Bottom,
            -> -hintFingerOffsetPx
        }
    }

    fun onDragStart(rawX: Float, rawY: Float) {
        cancelSettleAnimations()
        isActive = true
        val position = GestureAnimationPosition.fromPanelSide(side)
        button = GestureAnimationButton(position)
        origin = Offset(rawX, rawY)
        finger = Offset(rawX, rawY)
        triggerDirection = GestureAnimationTriggerDirection.Center2
        swipeDirection = null
        currentTrigger = null
        currentDistancePx = 0f

        originXAnimVal = rawX
        originYAnimVal = rawY
        when (position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> {
                fingerXAnimVal = stickySlideOffset(position, horizontal = true)
                fingerYAnimVal = rawY
            }
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> {
                fingerXAnimVal = rawX
                fingerYAnimVal = stickySlideOffset(position, horizontal = false)
            }
        }
        onInvalidate()
    }

    fun onDrag(
        rawX: Float,
        rawY: Float,
        swipeDirection: SwipeDirection?,
        inwardPx: Float,
        currentTrigger: GestureTriggerType? = null,
        currentDistancePx: Float = 0f,
    ) {
        if (!isActive) return
        PerfProbe.probe("Edge.animState.onDrag") {
            val dx = rawX - finger.x
            val dy = rawY - finger.y
            finger = Offset(rawX, rawY)

            val longDistance = inwardPx >= longTriggerDistancePx || currentDistancePx >= longTriggerDistancePx
            this.swipeDirection = swipeDirection
            this.currentTrigger = currentTrigger
            this.currentDistancePx = currentDistancePx
            triggerDirection = swipeDirection.toGestureTriggerDirection(longDistance)

            if (!fingerXAnimVal.isNaN()) fingerXAnimVal += dx
            if (!fingerYAnimVal.isNaN()) fingerYAnimVal += dy
            onInvalidate()
        }
    }

    fun onDragEnd() {
        reset(endInteraction = true)
    }

    fun onDragCancel() {
        reset(endInteraction = true)
    }

    /** 无收束动画地清除（单击等不应出现手势提示时）。 */
    fun cancelSilently() {
        cancelSettleAnimations()
        isActive = false
        origin = Offset.Unspecified
        finger = Offset.Unspecified
        triggerDirection = GestureAnimationTriggerDirection.Center2
        swipeDirection = null
        currentTrigger = null
        currentDistancePx = 0f
        clearAnimValues()
    }

    private fun reset(endInteraction: Boolean) {
        if (endInteraction) {
            isActive = false
        }
        origin = Offset.Unspecified
        finger = Offset.Unspecified

        val position = button?.position ?: run {
            triggerDirection = GestureAnimationTriggerDirection.Center2
            swipeDirection = null
            currentTrigger = null
            currentDistancePx = 0f
            clearAnimValues()
            return
        }
        if (fingerXAnimVal.isNaN() || fingerYAnimVal.isNaN() ||
            originXAnimVal.isNaN() || originYAnimVal.isNaN()
        ) {
            triggerDirection = GestureAnimationTriggerDirection.Center2
            swipeDirection = null
            currentTrigger = null
            currentDistancePx = 0f
            clearAnimValues()
            return
        }

        cancelSettleAnimations()
        val targetX: Float
        val targetY: Float
        when (position) {
            GestureAnimationPosition.Left, GestureAnimationPosition.Right -> {
                targetX = 0f
                targetY = originYAnimVal
            }
            GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> {
                targetX = originXAnimVal
                targetY = 0f
            }
        }
        startSettleSprings(targetX, targetY)
    }

    private fun startSettleSprings(targetX: Float, targetY: Float) {
        val generation = ++settleGeneration
        val startX = fingerXAnimVal
        val startY = fingerYAnimVal
        if (abs(startX - targetX) < MIN_SETTLE_DELTA_PX &&
            abs(startY - targetY) < MIN_SETTLE_DELTA_PX
        ) {
            finishSettle()
            return
        }
        pendingSettleCount = 2

        val endListener = DynamicAnimation.OnAnimationEndListener { _, canceled, _, _ ->
            if (canceled || generation != settleGeneration) return@OnAnimationEndListener
            pendingSettleCount--
            if (pendingSettleCount <= 0) {
                finishSettle()
            }
        }

        settleXAnim = SpringAnimation(FloatValueHolder(startX)).apply {
            spring = SpringForce(targetX).apply {
                stiffness = SETTLE_SPRING_STIFFNESS
                dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            }
            minimumVisibleChange = SpringAnimation.MIN_VISIBLE_CHANGE_PIXELS
            addUpdateListener { _, value, _ ->
                if (generation != settleGeneration) return@addUpdateListener
                fingerXAnimVal = value
                onInvalidate()
            }
            addEndListener(endListener)
            start()
        }

        settleYAnim = SpringAnimation(FloatValueHolder(startY)).apply {
            spring = SpringForce(targetY).apply {
                stiffness = SETTLE_SPRING_STIFFNESS
                dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            }
            minimumVisibleChange = SpringAnimation.MIN_VISIBLE_CHANGE_PIXELS
            addUpdateListener { _, value, _ ->
                if (generation != settleGeneration) return@addUpdateListener
                fingerYAnimVal = value
                onInvalidate()
            }
            addEndListener(endListener)
            start()
        }
    }

    private fun finishSettle() {
        settleXAnim = null
        settleYAnim = null
        pendingSettleCount = 0
        triggerDirection = GestureAnimationTriggerDirection.Center2
        swipeDirection = null
        currentTrigger = null
        currentDistancePx = 0f
        clearAnimValues()
        onSettled?.invoke()
    }

    private fun cancelSettleAnimations() {
        settleGeneration++
        pendingSettleCount = 0
        settleXAnim?.cancel()
        settleXAnim = null
        settleYAnim?.cancel()
        settleYAnim = null
    }

    private fun clearAnimValues() {
        val hadValues = !originXAnimVal.isNaN() ||
            !originYAnimVal.isNaN() ||
            !fingerXAnimVal.isNaN() ||
            !fingerYAnimVal.isNaN()
        originXAnimVal = Float.NaN
        originYAnimVal = Float.NaN
        fingerXAnimVal = Float.NaN
        fingerYAnimVal = Float.NaN
        if (hadValues) onInvalidate()
    }

    fun canDistanceTriggered(target: GestureAnimationButton, isLongSlide: Boolean): Boolean {
        if (!isActive) return false
        val threshold = if (isLongSlide) longTriggerDistancePx else shortTriggerDistancePx
        if (currentDistancePx >= threshold) return true
        if (currentTrigger?.isReturnSwipe == true) {
            return !isLongSlide
        }
        if (currentTrigger?.isCornerSwipe == true) {
            return if (isLongSlide) currentTrigger?.isLongDistance == true else true
        }
        val originX = origin.x
        val originY = origin.y
        val fingerX = finger.x + stickySlideOffset(target.position, horizontal = true)
        val fingerY = finger.y + stickySlideOffset(target.position, horizontal = false)
        val direction = triggerDirection

        if (direction == GestureAnimationTriggerDirection.Center2) {
            return false
        }

        val slideDistance = slideDistanceFor(
            position = target.position,
            direction = direction,
            originX = originX,
            originY = originY,
            fingerX = fingerX,
            fingerY = fingerY,
        )

        if (slideDistance < 0 &&
            !direction.isDiagonalAlongEdge(target.position)
        ) {
            return false
        }

        return when (direction) {
            GestureAnimationTriggerDirection.Center, GestureAnimationTriggerDirection.Center2 ->
                slideDistance >= threshold
            GestureAnimationTriggerDirection.Up, GestureAnimationTriggerDirection.Down,
            GestureAnimationTriggerDirection.Up2, GestureAnimationTriggerDirection.Down2,
            -> {
                val edge2 = secondarySlideDistanceFor(
                    position = target.position,
                    direction = direction,
                    originX = originX,
                    originY = originY,
                    fingerX = fingerX,
                    fingerY = fingerY,
                )
                hypot(slideDistance.toDouble(), edge2.toDouble()) >= threshold
            }
            GestureAnimationTriggerDirection.Click -> false
        }
    }

    private fun slideDistanceFor(
        position: GestureAnimationPosition,
        direction: GestureAnimationTriggerDirection,
        originX: Float,
        originY: Float,
        fingerX: Float,
        fingerY: Float,
    ): Float = when (position) {
        GestureAnimationPosition.Top, GestureAnimationPosition.Bottom -> when (direction) {
            GestureAnimationTriggerDirection.Up, GestureAnimationTriggerDirection.Up2 ->
                originX - fingerX
            GestureAnimationTriggerDirection.Down, GestureAnimationTriggerDirection.Down2 ->
                fingerX - originX
            GestureAnimationTriggerDirection.Center, GestureAnimationTriggerDirection.Center2 ->
                if (position == GestureAnimationPosition.Top) {
                    fingerY - originY
                } else {
                    originY - fingerY
                }
            GestureAnimationTriggerDirection.Click -> 0f
        }
        GestureAnimationPosition.Left -> when (direction) {
            GestureAnimationTriggerDirection.Up, GestureAnimationTriggerDirection.Up2 ->
                originY - fingerY
            GestureAnimationTriggerDirection.Down, GestureAnimationTriggerDirection.Down2 ->
                fingerY - originY
            GestureAnimationTriggerDirection.Center, GestureAnimationTriggerDirection.Center2 ->
                fingerX - originX
            GestureAnimationTriggerDirection.Click -> 0f
        }
        GestureAnimationPosition.Right -> when (direction) {
            GestureAnimationTriggerDirection.Up, GestureAnimationTriggerDirection.Up2 ->
                originY - fingerY
            GestureAnimationTriggerDirection.Down, GestureAnimationTriggerDirection.Down2 ->
                fingerY - originY
            GestureAnimationTriggerDirection.Center, GestureAnimationTriggerDirection.Center2 ->
                originX - fingerX
            GestureAnimationTriggerDirection.Click -> 0f
        }
    }

    private fun secondarySlideDistanceFor(
        position: GestureAnimationPosition,
        direction: GestureAnimationTriggerDirection,
        originX: Float,
        originY: Float,
        fingerX: Float,
        fingerY: Float,
    ): Float = when (position) {
        GestureAnimationPosition.Left, GestureAnimationPosition.Right ->
            abs(fingerY - originY)
        GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> when (direction) {
            GestureAnimationTriggerDirection.Center, GestureAnimationTriggerDirection.Center2 ->
                abs(fingerX - originX)
            else -> abs(fingerY - originY)
        }
    }

    private fun GestureAnimationTriggerDirection.isDiagonalAlongEdge(
        position: GestureAnimationPosition,
    ): Boolean = when (position) {
        GestureAnimationPosition.Top, GestureAnimationPosition.Bottom,
        GestureAnimationPosition.Left, GestureAnimationPosition.Right,
        ->
            this == GestureAnimationTriggerDirection.Up2 ||
                this == GestureAnimationTriggerDirection.Down2
    }

    fun applyWaveStyle(waveStyle: WaveStyle) {
        stickySlideEnabled = waveStyle.stickySlideEnabled
        stickySlidePx = if (waveStyle.stickySlideEnabled) waveStyle.stickySlidePx.toFloat() else 0f
    }

    private fun stickySlideOffset(position: GestureAnimationPosition, horizontal: Boolean): Float {
        if (!stickySlideEnabled || stickySlidePx <= 0f) return 0f
        return if (horizontal) {
            when (position) {
                GestureAnimationPosition.Left -> -stickySlidePx
                GestureAnimationPosition.Right -> stickySlidePx
                GestureAnimationPosition.Bottom, GestureAnimationPosition.Top -> stickySlidePx
            }
        } else {
            when (position) {
                GestureAnimationPosition.Bottom -> stickySlidePx
                GestureAnimationPosition.Top -> -stickySlidePx
                GestureAnimationPosition.Left, GestureAnimationPosition.Right -> stickySlidePx
            }
        }
    }

    private companion object {
        const val SETTLE_SPRING_STIFFNESS = 3000f
        const val MIN_SETTLE_DELTA_PX = 0.5f
    }
}
