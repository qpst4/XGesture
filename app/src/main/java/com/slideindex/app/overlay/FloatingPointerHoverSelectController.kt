package com.slideindex.app.overlay

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import com.slideindex.app.inspire.PickPrefetchCache
import com.slideindex.app.perf.PickPerf
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.AppSettings
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * RegionalPick-style pause → element select / region screenshot for continued floating-pointer
 * handoff. Publishes chrome to [FloatingPointerSession.hoverSelectChrome].
 */
internal class FloatingPointerHoverSelectController(
    private val session: FloatingPointerSession,
    private val mainHandler: Handler = Handler(Looper.getMainLooper())
) : PickGuardSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var active = false
    private var paused = false
    private var regionalActive = false
    private var selectionStart: Offset? = null
    private var selectionPreviewBounds: Rect? = null
    private var pickAnchor = Offset.Zero
    private var lastPauseScheduleX = Float.NaN
    private var lastPauseScheduleY = Float.NaN
    private var pauseRunnable: Runnable? = null
    private var boundsLookupGeneration = 0
    private var pendingBoundsLookup: PendingBoundsLookup? = null
    private var initialCacheRunnable: Runnable? = null

    private data class PendingBoundsLookup(
        val generation: Int,
        val deferred: Deferred<Rect?>
    )

    val hasPickIntent: Boolean
        get() = paused || selectionStart != null || regionalActive

    /**
     * 输入层接管的多指豁免用：当前是否处于"可取消的选中态"（暂停黄框 / 区域选择）。
     *
     * 与 [cancelPickToActive] 是同一个判据的前半段，单独暴露是为了让模块侧先**同步**判断
     * "这一下第二指该不该只取消选中"，再回主线程执行取消。
     */
    fun canCancelPickToActive(): Boolean = active && hasPickIntent

    override fun isPickGuardNeeded(): Boolean = active

    fun begin() {
        reset()
        active = true
        pickAnchor = Offset(session.pointerX.floatValue, session.pointerY.floatValue)
        lastPauseScheduleX = pickAnchor.x
        lastPauseScheduleY = pickAnchor.y
        PickPrefetchCache.invalidate()
        FloatBallPreviewBoundsCache.invalidate()
        schedulePauseTimer()
        scheduleInitialPreviewBoundsCache()
        applyPreviewBoundsFromCache()
        publishChrome()
        // 主指在指针触摸层（一个小圆窗）里，第二根手指落到别处会命中下面的 App ——
        // 必须自己挡一层全屏窗，才可能收到"又有一根手指按下"。
        PickTouchGuard.arm(
            owner = this,
            context = SlideIndexAccessibilityService.accessibilityInstance(),
            onExtraFinger = { cancelPickToActive() }
        )
    }

    fun onPointerMoved(pointerX: Float, pointerY: Float, density: Float) {
        if (!active) return
        pickAnchor = Offset(pointerX, pointerY)
        val start = selectionStart
        if (start != null) {
            updateRegionalModeOnMove(start, density)
        } else if (paused) {
            paused = false
            selectionPreviewBounds = null
        }
        schedulePauseTimerIfMoved(density)
        applyPreviewBoundsFromCache()
        publishChrome()
    }

    fun cancel() {
        reset()
    }

    /**
     * @return true if a pick was submitted.
     */
    fun finishAndSubmit(host: Context, settings: AppSettings): Boolean {
        if (!active || !hasPickIntent) {
            reset()
            return false
        }
        // 先撤挡层：避免后续或异步取词期间挡层吃掉屏幕点击。
        PickTouchGuard.disarm(this)
        if (!regionalActive && selectionPreviewBounds == null) {
            val anchor = pickAnchor
            val cached = FloatBallPreviewBoundsCache.hitTestAt(anchor.x, anchor.y)
            if (cached != null) {
                selectionPreviewBounds = cached
            } else {
                val reusableDeferred = pendingBoundsLookup
                    ?.takeIf { it.generation == boundsLookupGeneration }
                    ?.deferred
                val ocrFallbackEnabled = settings.floatBallOcrFallbackEnabled
                val ocrModelId = settings.floatBallOcrModelId
                reset()
                submitPreviewBoundsAsync(
                    host = host,
                    anchor = anchor,
                    reusableDeferred = reusableDeferred,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId
                )
                return true
            }
        }
        val submitted = submitPick(host, settings)
        reset()
        return submitted
    }

    private fun updateRegionalModeOnMove(start: Offset, density: Float) {
        val movePx = session.regionalCancelSlopPx()
        val distFromStart = hypot(pickAnchor.x - start.x, pickAnchor.y - start.y)
        if (regionalActive) {
            if (distFromStart < movePx) {
                regionalActive = false
                paused = false
                selectionStart = null
                selectionPreviewBounds = null
                invalidateBoundsLookup()
                PickPrefetchCache.invalidate()
            }
            return
        }
        if (distFromStart >= movePx) {
            regionalActive = true
            invalidateBoundsLookup()
            PickPrefetchCache.invalidate()
            selectionPreviewBounds = null
        }
    }

    private fun onCursorPaused() {
        if (!active || paused) return
        cancelPauseTimer()
        regionalActive = false
        val anchor = pickAnchor
        selectionStart = anchor
        paused = true
        val bounds = FloatBallPreviewBoundsCache.hitTestAt(anchor.x, anchor.y)
        if (bounds != null) {
            selectionPreviewBounds = bounds
            maybeStartPickPrefetch()
        } else {
            launchPreviewBoundsLookupFallback(anchor)
        }
        publishChrome()
    }

    /**
     * 第二根手指按下：取消当前暂停态/区域选择，回到红色未暂停态。
     *
     * 不动就保持红（取消暂停计时、把计时基线设到当前锚点）；移动后重新走
     * 悬停 → 暂停 → 选区 的常规流程。取消后 [hasPickIntent] 为 false，抬手不会提交。
     *
     * @return true 表示确实取消了一次暂停/选区（此时事件应当被消费）。
     */
    fun cancelPickToActive(): Boolean {
        if (!active) return false
        if (!paused && selectionStart == null && !regionalActive) return false
        android.util.Log.i(
            "HoverSelect",
            "cancelPickToActive active=$active regional=$regionalActive paused=$paused"
        )
        regionalActive = false
        paused = false
        selectionStart = null
        selectionPreviewBounds = null
        cancelPauseTimer()
        invalidateBoundsLookup()
        PickPrefetchCache.invalidate()
        val anchor = pickAnchor
        lastPauseScheduleX = anchor.x
        lastPauseScheduleY = anchor.y
        publishChrome()
        return true
    }

    private fun invalidateBoundsLookup() {
        boundsLookupGeneration++
        pendingBoundsLookup?.deferred?.cancel()
        pendingBoundsLookup = null
    }

    private fun launchPreviewBoundsLookupFallback(anchor: Offset) {
        invalidateBoundsLookup()
        val generation = boundsLookupGeneration
        val deferred = scope.async(Dispatchers.Default) {
            SlideIndexAccessibilityService.findControlBoundsAt(
                rawX = anchor.x,
                rawY = anchor.y
            )
        }
        pendingBoundsLookup = PendingBoundsLookup(generation, deferred)
        scope.launch {
            val bounds = deferred.await()
            if (generation != boundsLookupGeneration) return@launch
            pendingBoundsLookup = null
            if (!active || !paused || regionalActive) return@launch
            if (bounds != null) {
                selectionPreviewBounds = bounds
                maybeStartPickPrefetch()
                publishChrome()
            }
        }
    }

    private fun submitPreviewBoundsAsync(
        host: Context,
        anchor: Offset,
        reusableDeferred: Deferred<Rect?>?,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String
    ) {
        scope.launch {
            val bounds = withTimeoutOrNull(FINISH_BOUNDS_LOOKUP_TIMEOUT_MS) {
                reusableDeferred?.await() ?: withContext(Dispatchers.Default) {
                    SlideIndexAccessibilityService.findControlBoundsAt(
                        rawX = anchor.x,
                        rawY = anchor.y
                    )
                }
            }
            if (bounds != null) {
                submitPreviewBoundsPick(
                    host = host,
                    bounds = bounds,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId
                )
            }
        }
    }

    private fun maybeStartPickPrefetch() {
        if (!paused) return
        val bounds = selectionPreviewBounds ?: return
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return
        PickPrefetchCache.startPreviewA11yPrefetch(
            service = service,
            rect = bounds,
            generation = boundsLookupGeneration
        )
    }

    private fun submitPick(host: Context, settings: AppSettings): Boolean {
        val end = pickAnchor
        val start = selectionStart ?: end
        val dragRect = rectBetween(start, end)
        val isRegionalDrag = regionalActive
        val previewBounds = selectionPreviewBounds
        if (!isRegionalDrag && previewBounds == null) return false

        val ocrFallbackEnabled = settings.floatBallOcrFallbackEnabled
        val ocrModelId = settings.floatBallOcrModelId

        return when {
            isRegionalDrag -> {
                val density = session.density
                val minSidePx = (REGIONAL_RECT_MIN_SIDE_DP * density).roundToInt()
                if (dragRect.width() < minSidePx || dragRect.height() < minSidePx) return false
                PickPerf.beginSession("fp_hover_regional")
                val panelAnchorX = dragRect.centerX().toFloat()
                val panelAnchorY = dragRect.bottom.toFloat()
                FloatBallPickResultPanel.showLoading(
                    host,
                    panelAnchorX,
                    panelAnchorY,
                    PickResultTextSource.OCR
                )
                SlideIndexAccessibilityService.pickFloatBallOnRelease(
                    context = host,
                    startX = start.x,
                    startY = start.y,
                    endX = end.x,
                    endY = end.y,
                    regionalRect = true,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId
                ) { result ->
                    FloatBallPickResultPanel.showResult(host, panelAnchorX, panelAnchorY, result)
                    PickPerf.endSession("END", "fp_hover_regional")
                }
                true
            }
            else -> {
                val bounds = previewBounds ?: return false
                submitPreviewBoundsPick(
                    host = host,
                    bounds = bounds,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId
                )
                true
            }
        }
    }

    private fun submitPreviewBoundsPick(
        host: Context,
        bounds: Rect,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String
    ) {
        val panelAnchorX = bounds.centerX().toFloat()
        val panelAnchorY = bounds.bottom.toFloat()
        PickPerf.beginSession("fp_hover_preview")
        FloatBallPickResultPanel.showLoading(
            host,
            panelAnchorX,
            panelAnchorY,
            PickResultTextSource.A11Y
        )
        SlideIndexAccessibilityService.pickFloatBallTextInRect(
            context = host,
            rect = bounds,
            ocrFallbackEnabled = ocrFallbackEnabled,
            ocrModelId = ocrModelId,
            previewBoundsPick = true
        ) { result ->
            FloatBallPickResultPanel.showResult(host, panelAnchorX, panelAnchorY, result)
            PickPerf.endSession("END", "fp_hover_preview")
        }
    }

    private fun schedulePauseTimerIfMoved(density: Float) {
        val movePx = session.regionalCancelSlopPx()
        if (!lastPauseScheduleX.isNaN() && !lastPauseScheduleY.isNaN()) {
            if (hypot(pickAnchor.x - lastPauseScheduleX, pickAnchor.y - lastPauseScheduleY) < movePx) {
                return
            }
        }
        lastPauseScheduleX = pickAnchor.x
        lastPauseScheduleY = pickAnchor.y
        schedulePauseTimer()
    }

    private fun schedulePauseTimer() {
        cancelPauseTimer()
        val runnable = Runnable { onCursorPaused() }
        pauseRunnable = runnable
        mainHandler.postDelayed(runnable, session.hoverPauseDelayMs())
    }

    private fun cancelPauseTimer() {
        pauseRunnable?.let { mainHandler.removeCallbacks(it) }
        pauseRunnable = null
    }

    private fun scheduleInitialPreviewBoundsCache() {
        cancelInitialCacheRefresh()
        val runnable = Runnable {
            initialCacheRunnable = null
            if (!active) return@Runnable
            val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return@Runnable
            FloatBallPreviewBoundsCache.refresh(
                service = service,
                onReady = {
                    if (!active) return@refresh
                    applyPreviewBoundsFromCache()
                    publishChrome()
                }
            )
        }
        initialCacheRunnable = runnable
        mainHandler.postDelayed(runnable, INITIAL_CACHE_DELAY_MS)
    }

    private fun cancelInitialCacheRefresh() {
        initialCacheRunnable?.let { mainHandler.removeCallbacks(it) }
        initialCacheRunnable = null
    }

    private fun applyPreviewBoundsFromCache() {
        if (!active || regionalActive) return
        if (paused && selectionStart != null) return
        val cached = FloatBallPreviewBoundsCache.hitTestAt(pickAnchor.x, pickAnchor.y)
        if (cached != null) {
            selectionPreviewBounds = cached
        }
    }

    private fun publishChrome() {
        val hintMode = when {
            regionalActive -> FloatBallCursorPreviewView.HintMode.SCREENSHOT
            paused -> FloatBallCursorPreviewView.HintMode.TEXT
            else -> FloatBallCursorPreviewView.HintMode.HIDDEN
        }
        val start = selectionStart
        session.hoverSelectChrome.value = FloatingPointerHoverSelectChrome(
            visible = active && (paused || regionalActive || selectionPreviewBounds != null),
            paused = paused,
            regionalActive = regionalActive,
            selectionStartX = start?.x ?: 0f,
            selectionStartY = start?.y ?: 0f,
            hasSelectionStart = start != null,
            previewLeft = selectionPreviewBounds?.left ?: 0,
            previewTop = selectionPreviewBounds?.top ?: 0,
            previewRight = selectionPreviewBounds?.right ?: 0,
            previewBottom = selectionPreviewBounds?.bottom ?: 0,
            hasPreviewBounds = selectionPreviewBounds != null,
            pickAnchorX = pickAnchor.x,
            pickAnchorY = pickAnchor.y,
            hintMode = hintMode
        )
    }

    private fun reset() {
        PickTouchGuard.disarm(this)
        cancelPauseTimer()
        cancelInitialCacheRefresh()
        invalidateBoundsLookup()
        active = false
        paused = false
        regionalActive = false
        selectionStart = null
        selectionPreviewBounds = null
        lastPauseScheduleX = Float.NaN
        lastPauseScheduleY = Float.NaN
        session.hoverSelectChrome.value = FloatingPointerHoverSelectChrome()
    }

    private fun rectBetween(start: Offset, end: Offset): Rect {
        val left = min(start.x, end.x).roundToInt()
        val top = min(start.y, end.y).roundToInt()
        val right = max(start.x, end.x).roundToInt()
        val bottom = max(start.y, end.y).roundToInt()
        return Rect(left, top, right, bottom)
    }

    private companion object {
        const val REGIONAL_RECT_MIN_SIDE_DP = 3f
        const val INITIAL_CACHE_DELAY_MS = 500L
        const val FINISH_BOUNDS_LOOKUP_TIMEOUT_MS = 1200L
    }
}

internal data class FloatingPointerHoverSelectChrome(
    val visible: Boolean = false,
    val paused: Boolean = false,
    val regionalActive: Boolean = false,
    val selectionStartX: Float = 0f,
    val selectionStartY: Float = 0f,
    val hasSelectionStart: Boolean = false,
    val previewLeft: Int = 0,
    val previewTop: Int = 0,
    val previewRight: Int = 0,
    val previewBottom: Int = 0,
    val hasPreviewBounds: Boolean = false,
    val pickAnchorX: Float = 0f,
    val pickAnchorY: Float = 0f,
    val hintMode: FloatBallCursorPreviewView.HintMode = FloatBallCursorPreviewView.HintMode.HIDDEN
) {
    fun previewBoundsOrNull(): Rect? =
        if (hasPreviewBounds) Rect(previewLeft, previewTop, previewRight, previewBottom) else null
}
