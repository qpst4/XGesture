package com.slideindex.app.overlay



import android.os.SystemClock

import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.gesture.GestureAction

import com.slideindex.app.gesture.GestureSession

import com.slideindex.app.gesture.GestureTriggerType

import com.slideindex.app.gesture.SwipePathRecognizer

import com.slideindex.app.overlay.animation.GestureAnimationOverlayRegistry
import com.slideindex.app.overlay.backpanel.BackPanelOverlayRegistry
import com.slideindex.app.overlay.compositor.OverlaySceneController

import com.slideindex.app.overlay.animation.GestureAnimationState

import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.GestureHintStyle
import com.slideindex.app.settings.gestureHintStyle
import com.slideindex.app.settings.actionFor

import kotlin.math.abs

class GestureAnimationCoordinator(
    private val side: PanelSide,

    private val gestureSessionProvider: () -> GestureSession,

    private val pathRecognizerProvider: () -> SwipePathRecognizer,

    private val settingsProvider: () -> AppSettings,

    private val post: (() -> Unit) -> Unit

) {

    private val overlay get() = GestureAnimationOverlayRegistry.controller(side)
    private val androidBack get() = BackPanelOverlayRegistry.controller(side)



    private var pendingDownRawX = 0f

    private var pendingDownRawY = 0f

    private var animationStarted = false

    /**
     * 「等组合就绪」的重试令牌。
     *
     * 以前 `post { startAnimationIfReady() }` 没有上限也没有取消：窗口被系统摘掉但
     * `isAttached` 仍为 true 时，它会以每帧一次的速度永远重试，把主线程拖住（卡顿），
     * 同时动画永远出不来。这里改成有令牌、有次数/时长上限，并记录放弃次数供诊断。
     */
    private var retryToken = 0
    private var retryAttempts = 0
    private var retryStartedAtMs = 0L
    private var retryGaveUp = false




    fun applySettings(settings: AppSettings) {
        overlay.applySettings(settings)
        androidBack.applySettings(settings)
    }



    fun hide() {
        animationStarted = false
        clearRetry()
        overlay.hide()
        androidBack.hide()
    }



    fun onTouchDown(rawX: Float, rawY: Float) {
        if (!settingsProvider().gestureHintEnabled) return
        OverlaySceneController.onEdgeGestureStarted()
        pendingDownRawX = rawX
        pendingDownRawY = rawY
        animationStarted = false
        clearRetry()
        val settings = settingsProvider()
        val handleId = gestureSessionProvider().activeHandleId()
        overlay.applySettings(settings, handleId)
        androidBack.applySettings(settings, handleId)
        if (useAndroidBackPanel()) {
            overlay.hide()
            val recognizer = pathRecognizerProvider()
            androidBack.onDown(
                rawX,
                rawY,
                translationOriginX = recognizer.stripOriginX(),
                activationThresholdPx = recognizer.shortThresholdPx(),
            )
            animationStarted = true
            return
        }
        androidBack.hide()
        // 按下路径不再做「提层 + 预热」两件事（对齐 SideGesture 的按下路径）：
        // - 这里的 bringToFront() 已去掉。剩下那一次由 attachHintOverlays() → attach() 负责，
        //   而 attach() 现在只在"不是最后一个子 View"时才提层（bringToFront() 内部是
        //   remove+add+requestLayout，已经在最后也会整窗重排）；正常按下不会再触发重排。
        // - prepareForGesture() 只是强制首次 composition，而动画组合现在随窗口常驻
        //   （见 GestureAnimationState.clearAnimValues()：手势结束不再把 button 置空）。
        // A：按下就尝试起动画（不再等"位移超过阈值"）。
        // 组合还没就绪时 startAnimationIfReady() 会自己 post 重试，行为与之前一致；
        // 就绪时就变成"按下即出现"，消除"滑一段才冒出"。
        startAnimationIfReady()
    }

    fun onTouchMove(rawX: Float, rawY: Float) {
        if (!settingsProvider().gestureHintEnabled) return
        if (useAndroidBackPanel()) {
            if (shouldDismissDuringSession()) {
                androidBack.hide()
                return
            }
            androidBack.onMove(rawX, rawY)
            return
        }
        if (!animationStarted && shouldShowGestureAnimation()) {
            startAnimationIfReady()
        }
        val state = overlay.animationState
        if (state == null) {
            if (overlay.isAttached && shouldShowGestureAnimation()) {
                // 组合还没就绪：交给有上限的重试，避免每帧无限 post。
                scheduleRetry { onTouchMove(rawX, rawY) }
            }
            return
        }
        handleDrag(state, rawX, rawY)
    }

    fun onTouchUp(rawX: Float, rawY: Float) {
        if (useAndroidBackPanel()) {
            val stillTap = pathRecognizerProvider().movementPxFromStart() <
                pathRecognizerProvider().tapDisqualifyMovementPx(classifyOptions())
            if (shouldDismissDuringSession() || stillTap) {
                androidBack.hide()
            } else {
                androidBack.onUp(rawX, rawY)
            }
            animationStarted = false
            OverlaySceneController.onEdgeGestureEnded()
            return
        }
        val recognizer = pathRecognizerProvider()
        val stillTap = recognizer.movementPxFromStart() <
            recognizer.tapDisqualifyMovementPx(classifyOptions())
        if (!animationStarted || stillTap || !shouldShowGestureAnimation()) {
            animationStarted = false
            clearRetry()
            overlay.hide()
            OverlaySceneController.onEdgeGestureEnded()
            return
        }
        overlay.animationState?.let { finishIfNeeded(it) }
        animationStarted = false
        clearRetry()
        OverlaySceneController.onEdgeGestureEnded()
    }

    fun onTouchCanceled() {
        animationStarted = false
        clearRetry()
        overlay.hide()
        androidBack.onCancel()
        OverlaySceneController.onEdgeGestureEnded()
    }



    private fun startAnimationIfReady() {

        val state = overlay.animationState

        if (state == null) {

            if (overlay.isAttached) {

                scheduleRetry { startAnimationIfReady() }

            }

            return

        }

        if (animationStarted) return

        animationStarted = true

        state.onDragStart(pendingDownRawX, pendingDownRawY)


    }

    /**
     * 有上限的重试：同一代令牌最多 [MAX_ANIMATION_RETRY_ATTEMPTS] 次、[MAX_ANIMATION_WAIT_MS] 毫秒。
     *
     * 放弃时只记一次诊断，不抛异常、不再 post。手指抬起/取消/隐藏会 [clearRetry] 让已排队的
     * 回调变成空操作（本类只拿到 post，没有 removeCallbacks）。
     */
    private fun scheduleRetry(action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (retryAttempts == 0) retryStartedAtMs = now
        if (retryAttempts >= MAX_ANIMATION_RETRY_ATTEMPTS ||
            now - retryStartedAtMs > MAX_ANIMATION_WAIT_MS
        ) {
            if (!retryGaveUp) {
                retryGaveUp = true
                retryGiveUpCount++
                EdgeDiag.log(
                    "animation",
                    "give up waiting for composition side=$side attempts=$retryAttempts " +
                        "waited=${now - retryStartedAtMs}ms attached=${overlay.isAttached}",
                )
            }
            return
        }
        retryAttempts++
        val token = ++retryToken
        post {
            if (token != retryToken) return@post
            action()
        }
    }

    private fun clearRetry() {
        retryToken++
        retryAttempts = 0
        retryStartedAtMs = 0L
        retryGaveUp = false
    }



    /**

     * 用内滑 / 沿边分量判断真实滑动，避免顶部单击时斜向抖动（总位移略大但分量很小）

     * 被误判为 DOWN_RIGHT 并闪出右下动画。

     */

    private fun shouldShowGestureAnimation(): Boolean {

        val recognizer = pathRecognizerProvider()

        val threshold = animationStartThresholdPx()

        if (recognizer.movementPxFromStart() < threshold) return false

        if (recognizer.currentInwardPx() >= threshold) return true

        if (abs(recognizer.currentEdgeOffsetPx()) >= threshold) return true

        return recognizer.currentSwipeDistancePx() >= threshold

    }



    private fun animationStartThresholdPx(): Float =
        pathRecognizerProvider().gestureHintStartThresholdPx()



    private fun classifyOptions(): SwipePathRecognizer.ClassifyOptions {
        val settings = settingsProvider()
        val handleId = gestureSessionProvider().activeHandleId()
        val preferLenientTap = settings.actionFor(
            side,
            GestureTriggerType.SHORT_SINGLE_TAP,
            handleId
        ) is GestureAction.ClickPassthrough
        val base = if (preferLenientTap) {
            SwipePathRecognizer.ClassifyOptions.LENIENT_SINGLE_TAP
        } else {
            SwipePathRecognizer.ClassifyOptions.DEFAULT
        }
        return base.copy(
            isTriggerConfigured = { trigger ->
                settings.actionFor(side, trigger, handleId) !is GestureAction.None
            }
        )
    }



    private fun handleDrag(state: GestureAnimationState, rawX: Float, rawY: Float) {

        if (!settingsProvider().gestureHintEnabled) return

        if (shouldDismissDuringSession()) {
            if (state.isActive) {
                overlay.hide()
            }
            androidBack.hide()
            return
        }

        if (!state.isActive) return

        val recognizer = pathRecognizerProvider()
        val classification = gestureSessionProvider().latestClassification()
        val direction = if (shouldShowGestureAnimation()) {
            recognizer.currentSwipeDirection()
        } else {
            null
        }

        state.onDrag(
            rawX = rawX,
            rawY = rawY,
            swipeDirection = direction,
            inwardPx = recognizer.currentInwardPx(),
            currentTrigger = classification?.trigger,
            currentDistancePx = recognizer.currentSwipeDistancePx()
        )

    }



    fun onSessionStartDismissIfNeeded() {

        overlay.animationState?.let { finishIfNeeded(it) }
        androidBack.hide()
        animationStarted = false
        clearRetry()

    }



    fun dismissForFloatingPointerHandoff() = dismissForContinuedOverlayHandoff()



    fun dismissForContinuedOverlayHandoff() {
        if (!EdgeContinuedOverlayHandoff.shouldDismissGestureHint()) return
        EdgeContinuedOverlayHandoff.markGestureHintDismissed()
        overlay.hide()
        androidBack.hide()
        animationStarted = false
        clearRetry()
    }



    private fun shouldDismissDuringSession(): Boolean {

        val gestureSession = gestureSessionProvider()

        if (!gestureSession.isActive()) return false

        return gestureSession.isMoveTimeActionLocked() ||

            gestureSession.isAdjustMode() ||

            gestureSession.isContinuousPickActive() ||

            gestureSession.panelMode() != OverlayPanelMode.NONE

    }



    private fun finishIfNeeded(state: GestureAnimationState) {

        if (!settingsProvider().gestureHintEnabled) return

        state.onDragEnd()
    }

    private fun useAndroidBackPanel(): Boolean {
        val settings = settingsProvider()
        // 顶/底边也走系统箭头（BackPanel 旋转 90° 复用），四个方向观感统一。
        return settings.gestureHintEnabled &&
            settings.gestureHintStyle() == GestureHintStyle.ANDROID
    }

    internal companion object {
        /** 等组合就绪的最大重试次数（≈ 20 帧 / 300ms 量级）。 */
        private const val MAX_ANIMATION_RETRY_ATTEMPTS = 20

        /** 等组合就绪的最大时长：超过就放弃，避免窗口半死时无限重试。 */
        private const val MAX_ANIMATION_WAIT_MS = 350L

        /** 诊断用：进程内累计「等组合就绪最终放弃」的次数。 */
        @Volatile
        var retryGiveUpCount: Int = 0
    }
}


