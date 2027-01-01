package com.slideindex.app.inspire

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Choreographer
import com.slideindex.app.barcode.ZxingBarcodeScanner
import com.slideindex.app.ocr.OcrDependencyAccess
import com.slideindex.app.ocr.OcrEngines
import com.slideindex.app.nativeengine.NativeEnginePackIds
import com.slideindex.app.nativeengine.NativeEngineRuntime
import com.slideindex.app.overlay.FloatBallOcrRegions
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.FloatBallPickResult
import com.slideindex.app.overlay.FloatBallPickResultPanel
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.overlay.RegionalScreenshotCrop
import com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility
import com.slideindex.app.perf.PickPerf
import com.slideindex.app.service.RegionalScreenshotOcr
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.service.AccessibilityTextExtractor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * GestureEVO Inspire pick pipeline: parallel accessibility + screenshot, then result UI.
 */
object InspireCoordinator {
    private const val CAPTURE_HIDE_DELAY_MS = 0L
    /** [awaitCaptureFrame] 的兜底上限：Choreographer 回调丢了也不能把取词卡住。 */
    private const val CAPTURE_FRAME_TIMEOUT_MS = 150L
    private const val SCREENSHOT_TIMEOUT_MS = 2_000L
    /** Regional / preview a11y: abandon waiting after this (work may continue in background). */
    private const val A11Y_TIMEOUT_MS = 500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** Dedicated pick thread; avoids [Dispatchers.Default] starvation from a11y/OCR/app work. */
    private val pickDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PickPipeline").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    /** Dedicated deferred-screenshot thread so it never queues behind or blocks subsequent picks. */
    private val deferredScreenshotDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PickDeferredShot").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val ocrDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PickOcr").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val barcodeDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PickBarcode").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    /** Isolated from [Dispatchers.Default] so abandoned a11y work cannot starve picks. */
    private val a11yScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pickInFlight = AtomicBoolean(false)

    /**
     * 取词会话号：每接受一次取词自增。
     *
     * [scheduleDeferredPreviewScreenshot] 是独立协程，可能比发起它的那次取词活得久：
     * 它落地前必须确认"这张图还是这一轮要的"，否则迟到的图会被塞进下一轮的面板
     * （图里还带着上一轮的面板 —— 面板那边也会有 `panel_screenshot_dropped` 兜底）。
     */
    private val pickSessionSeq = AtomicInteger(0)

    fun pickInRect(
        service: AccessibilityService,
        context: Context,
        rect: Rect,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String,
        previewBoundsPick: Boolean = false,
        onResult: (FloatBallPickResult) -> Unit
    ) {
        if (!pickInFlight.compareAndSet(false, true)) {
            PickPerf.mark("pick_rejected", "inFlight=true")
            return
        }
        val pickSession = pickSessionSeq.incrementAndGet()
        PickPerf.mark("pick_enqueued", "preview=$previewBoundsPick session=$pickSession")
        scope.launch(deferredScreenshotDispatcher) {
            try {
                PickPerf.mark("pick_dispatch_start", "preview=$previewBoundsPick")
                val screenSizeStart = SystemClock.elapsedRealtime()
                val (screenWidth, screenHeight) = FloatBallOcrRegions.accessibilityScreenSizePx(context)
                PickPerf.markStepDuration("pick_screen_size", screenSizeStart)
                val safeRect = FloatBallOcrRegions.clampToScreen(rect, screenWidth, screenHeight)
                val ocrReadyStart = SystemClock.elapsedRealtime()
                val ocrReady = isOcrReady(context, ocrFallbackEnabled, ocrModelId)
                PickPerf.markStepDuration("ocr_ready_check", ocrReadyStart, "ready=$ocrReady")
                val deferOcr = ocrReady
                PickPerf.mark("pick_rect_ready", "preview=$previewBoundsPick deferOcr=$deferOcr")
                val result = processScreenContent(
                    service = service,
                    context = context,
                    dragSelectRect = safeRect,
                    rawDragSelectRect = rect,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId,
                    previewBoundsPick = previewBoundsPick,
                    presentPickPanel = true,
                    deferOcr = deferOcr,
                    ocrReady = ocrReady,
                    pickSession = pickSession
                )
                PickPerf.mark("pick_onResult_post")
                // 取词面板一显示就记下这次展示的令牌：识码是异步的，回来时要确认面板还是这一次。
                val panelToken = withContext(Dispatchers.Main.immediate) {
                    onResult(result)
                    FloatBallPickResultPanel.showToken
                }
                PickPerf.mark("pick_onResult_done")
                launchDeferredBarcodeScan(result, panelToken)
                if (deferOcr) {
                    launchDeferredOcr(
                        context = context,
                        ocrModelId = ocrModelId,
                        result = result,
                        switchToOcrOnComplete = result.ocrPreferSwitchOnComplete
                    )
                }
            } finally {
                pickInFlight.set(false)
            }
        }
    }

    fun pickOnRelease(
        service: AccessibilityService,
        context: Context,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        regionalRect: Boolean,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String,
        preferDeferredOcr: Boolean = false,
        preferWholeTextBlock: Boolean = false,
        onResult: (FloatBallPickResult) -> Unit
    ) {
        if (!pickInFlight.compareAndSet(false, true)) {
            PickPerf.mark("pick_rejected", "inFlight=true")
            return
        }
        val pickSession = pickSessionSeq.incrementAndGet()
        PickPerf.mark("pick_enqueued", "regional=$regionalRect session=$pickSession")
        scope.launch(deferredScreenshotDispatcher) {
            try {
                PickPerf.mark("pick_dispatch_start", "regional=$regionalRect")
                PickPerf.mark("pickOnRelease_start", "regionalRect=$regionalRect ocr=$ocrFallbackEnabled")
                val metrics = context.resources.displayMetrics
                val screenSizeStart = SystemClock.elapsedRealtime()
                val (screenWidth, screenHeight) = FloatBallOcrRegions.accessibilityScreenSizePx(context)
                PickPerf.markStepDuration("pick_screen_size", screenSizeStart)
                var smartBlockRect: Rect? = null
                val (rect, resolvedPreviewPick) = if (regionalRect) {
                    rectBetween(startX, startY, endX, endY).let {
                        FloatBallOcrRegions.clampToScreen(it, screenWidth, screenHeight)
                    } to false
                } else {
                    val controlBounds = runCatching {
                        AccessibilityTextExtractor.findControlPreviewAt(service, startX, startY)?.rect
                    }.getOrNull()
                    if (controlBounds != null) {
                        FloatBallOcrRegions.clampToScreen(controlBounds, screenWidth, screenHeight) to true
                    } else {
                        // 未命中控件预览框：默认取按压点周边小方块。若这是松手取词且按压处无障碍
                        // 取不到有效文字（Compose/自绘页面，如 X 的推文正文），小方块 OCR 只能识到
                        // 按压点附近被截断的几个字，改用所在内容块区域，让 OCR 拿到整段内容。
                        val blockRect = if (preferWholeTextBlock) {
                            resolveNoTextContentBlockRect(
                                service, metrics, startX, startY, screenWidth, screenHeight
                            )
                        } else {
                            null
                        }
                        smartBlockRect = blockRect
                        (blockRect
                            ?: FloatBallOcrRegions.expandPoint(metrics, startX, startY, screenWidth, screenHeight)) to false
                    }
                }
                // 智能取词：先按内容块 OCR；延迟 OCR 回来若文字太少，
                // 再由 [launchDeferredOcr] 把同一按压点的整屏区域重拍重识别一次，避免只取到零碎几个字。
                val autoExpandRect = if (smartBlockRect != null) {
                    val screenRect = FloatBallOcrRegions.clampToScreen(
                        FloatBallOcrRegions.expandPointToScreen(metrics, startX, startY, screenWidth, screenHeight),
                        screenWidth,
                        screenHeight
                    )
                    screenRect.takeIf {
                        it.width() * it.height() > smartBlockRect.width() * smartBlockRect.height()
                    }
                } else {
                    null
                }
                val ocrReadyStart = SystemClock.elapsedRealtime()
                val ocrReady = isOcrReady(context, ocrFallbackEnabled, ocrModelId)
                PickPerf.markStepDuration("ocr_ready_check", ocrReadyStart, "ready=$ocrReady")
                // 点选取词也允许延后 OCR：先把面板（带截图/无障碍文本）弹出来，OCR 回来再填入，
                // 否则空白区域/图片上的松手取词要等完整 OCR 推理结束才出面板（体感 1~3 秒）。
                val deferOcr = (regionalRect || preferDeferredOcr) && ocrReady
                PickPerf.mark(
                    "pick_rect_ready",
                    "regional=$regionalRect preview=$resolvedPreviewPick deferOcr=$deferOcr"
                )
                val result = processScreenContent(
                    service = service,
                    context = context,
                    dragSelectRect = rect,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId,
                    previewBoundsPick = resolvedPreviewPick,
                    presentPickPanel = true,
                    regionalRectPick = regionalRect,
                    deferOcr = deferOcr,
                    ocrReady = ocrReady,
                    pickSession = pickSession,
                    blockPointX = if (preferWholeTextBlock && !regionalRect) startX else null,
                    blockPointY = if (preferWholeTextBlock && !regionalRect) startY else null
                )
                PickPerf.mark("pick_onResult_post")
                // 取词面板一显示就记下这次展示的令牌：识码是异步的，回来时要确认面板还是这一次。
                val panelToken = withContext(Dispatchers.Main.immediate) {
                    onResult(result)
                    FloatBallPickResultPanel.showToken
                }
                PickPerf.mark("pick_onResult_done")
                launchDeferredBarcodeScan(result, panelToken)
                if (deferOcr) {
                    launchDeferredOcr(
                        context = context,
                        ocrModelId = ocrModelId,
                        result = result,
                        switchToOcrOnComplete = result.ocrPreferSwitchOnComplete,
                        panelToken = panelToken,
                        pickSession = pickSession,
                        autoExpandRect = autoExpandRect,
                        service = service
                    )
                }
            } finally {
                pickInFlight.set(false)
            }
        }
    }

    suspend fun processScreenContent(
        service: AccessibilityService,
        context: Context,
        dragSelectRect: Rect,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String,
        previewBoundsPick: Boolean = false,
        presentPickPanel: Boolean = false,
        regionalRectPick: Boolean = false,
        deferOcr: Boolean = false,
        ocrReady: Boolean? = null,
        // 发起本次取词的会话号；0 表示不追踪（无延后截图的入口）。
        pickSession: Int = 0,
        rawDragSelectRect: Rect? = null,
        // 点选整块文本坐标：非空时无障碍文本不足会用 collectTextBlockAt 做整块聚合兜底。
        blockPointX: Float? = null,
        blockPointY: Float? = null,
    ): FloatBallPickResult {
        PickPerf.mark(
            "processScreenContent_start",
            "rect=$dragSelectRect preview=$previewBoundsPick regional=$regionalRectPick deferOcr=$deferOcr ocr=$ocrFallbackEnabled"
        )
        InspireDataHolder.clear()
        InspireDataHolder.setDragRect(Rect(dragSelectRect))

        val startUptimeMs = SystemClock.uptimeMillis()
        var a11yTimedOut = false
        var a11yPrefetchHit = false
        var a11yPrefetchTimedOut = false
        val a11yDeferred: Deferred<List<String>>? = if (previewBoundsPick) {
            when (val consume = PickPrefetchCache.consumePreviewA11y(dragSelectRect, rawDragSelectRect)) {
                is PickPrefetchCache.ConsumeResult.Hit -> {
                    a11yPrefetchHit = true
                    a11yScope.async { consume.words }
                }
                PickPrefetchCache.ConsumeResult.TimedOut -> {
                    // 预取已经等满 500ms 超时，不再二次发起相同的无障碍遍历再等 500ms。
                    a11yPrefetchTimedOut = true
                    a11yTimedOut = true
                    null
                }
                PickPrefetchCache.ConsumeResult.Miss -> {
                    PickPrefetchCache.invalidate()
                    launchA11yCollect(
                        service = service,
                        dragSelectRect = dragSelectRect,
                        previewBoundsPick = true,
                        regionalRectPick = regionalRectPick
                    )
                }
            }
        } else {
            PickPrefetchCache.invalidate()
            launchA11yCollect(
                service = service,
                dragSelectRect = dragSelectRect,
                previewBoundsPick = previewBoundsPick,
                regionalRectPick = regionalRectPick
            )
        }

        var prefetchedA11y: List<String>? = null
        if (previewBoundsPick && a11yPrefetchHit && a11yDeferred != null) {
            val a11yWaitStart = SystemClock.elapsedRealtime()
            prefetchedA11y = withTimeoutOrNull(A11Y_TIMEOUT_MS) { a11yDeferred.await() }.orEmpty()
            if (prefetchedA11y.isNotEmpty()) {
                PickPerf.markStepDuration(
                    "a11y_wait_done",
                    a11yWaitStart,
                    "words=${prefetchedA11y.size}"
                )
                InspireDataHolder.setAccessibilityContent(
                    expandPointA11yWithTextBlock(service, prefetchedA11y, blockPointX, blockPointY)
                )
                val elapsedFast = SystemClock.uptimeMillis() - startUptimeMs
                PickPerf.mark(
                    "preview_fast_path",
                    "screenshot=deferred elapsed=${elapsedFast}ms"
                )
                PickPerf.mark(
                    "transition_delay_skipped",
                    "reason=prefetch_hit_fast_path elapsed=${elapsedFast}ms"
                )
                PickPerf.mark("buildPickResult_start")
                val fastResult = buildPickResult(
                    context = context,
                    dragSelectRect = dragSelectRect,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId,
                    ocrOnly = false,
                    deferOcr = deferOcr,
                    previewBoundsPick = previewBoundsPick,
                    regionalRectPick = regionalRectPick,
                    ocrReady = ocrReady,
                    deferredScreenshot = true,
                    preferDeferredPointA11y = blockPointX != null && blockPointY != null,
                )
                PickPerf.mark("buildPickResult_end", "source=${fastResult.activeSource}")
                scheduleDeferredPreviewScreenshot(
                    service = service,
                    context = context,
                    dragSelectRect = dragSelectRect,
                    ocrFallbackEnabled = ocrFallbackEnabled,
                    ocrModelId = ocrModelId,
                    deferOcr = deferOcr,
                    ocrReady = ocrReady,
                    pickSession = pickSession
                )
                return fastResult
            }
        }

        captureScreenshotIntoHolder(service, dragSelectRect, deferred = false)

        val collected = if (a11yPrefetchTimedOut || a11yDeferred == null) {
            emptyList()
        } else {
            val a11yWaitStart = SystemClock.elapsedRealtime()
            val words = prefetchedA11y
                ?: withTimeoutOrNull(A11Y_TIMEOUT_MS) { a11yDeferred.await() }.orEmpty()
            if (words.isEmpty()) {
                a11yTimedOut = true
                PickPerf.markStepDuration(
                    "a11y_wait_timeout",
                    a11yWaitStart,
                    "limit=${A11Y_TIMEOUT_MS}ms"
                )
            } else if (prefetchedA11y == null) {
                PickPerf.markStepDuration("a11y_wait_done", a11yWaitStart, "words=${words.size}")
            }
            words
        }
        InspireDataHolder.setAccessibilityContent(
            expandPointA11yWithTextBlock(service, collected, blockPointX, blockPointY)
        )

        val elapsed = SystemClock.uptimeMillis() - startUptimeMs
        PickPerf.mark("transition_delay_skipped", "reason=no_artificial_delay elapsed=${elapsed}ms")

        PickPerf.mark("buildPickResult_start")
        val result = buildPickResult(
            context = context,
            dragSelectRect = dragSelectRect,
            ocrFallbackEnabled = ocrFallbackEnabled,
            ocrModelId = ocrModelId,
            ocrOnly = a11yTimedOut,
            deferOcr = deferOcr,
            previewBoundsPick = previewBoundsPick,
            regionalRectPick = regionalRectPick,
            ocrReady = ocrReady,
            preferDeferredPointA11y = blockPointX != null && blockPointY != null,
        )
        PickPerf.mark("buildPickResult_end", "source=${result.activeSource}")
        return result
    }

    /**
     * 点选未命中控件预览框、且按压处无障碍取不到有效文字（Compose/自绘页面，如 X 的推文正文）时，
     * 返回用于 OCR 的内容块区域；无障碍能取到文字、或按压处是图片节点时返回 null（保持按压点周边小方块）。
     */
    private fun resolveNoTextContentBlockRect(
        service: AccessibilityService,
        metrics: DisplayMetrics,
        x: Float,
        y: Float,
        screenWidth: Int,
        screenHeight: Int
    ): Rect? {
        val blockText = runCatching {
            AccessibilityTextExtractor.collectTextBlockAt(service, x, y)
        }.getOrNull()
        val hasUsableA11y = !blockText.isNullOrBlank() &&
            !AccessibilityTextExtractor.isWeakA11yPickResult(blockText)
        if (hasUsableA11y) return null
        if (runCatching { AccessibilityTextExtractor.isImageNodeAt(service, x, y) }.getOrDefault(false)) {
            return null
        }
        val containerBounds = runCatching {
            AccessibilityTextExtractor.findContentBlockBoundsAt(service, x, y, screenWidth, screenHeight)
        }.getOrNull()
        val block = containerBounds
            ?: FloatBallOcrRegions.expandPointToContentBlock(metrics, x, y, screenWidth, screenHeight)
        return FloatBallOcrRegions.clampToScreen(block, screenWidth, screenHeight)
    }

    /**
     * 点选整块文本兜底：控件预览矩形只命中手指下那一小段时（正文被拆成多行/多片段的 App），
     * 用 [AccessibilityTextExtractor.collectTextBlockAt] 聚合出整块文本，仅当它更完整且包含原文本时替换。
     */
    private fun expandPointA11yWithTextBlock(
        service: AccessibilityService,
        words: List<String>,
        pointX: Float?,
        pointY: Float?
    ): List<String> {
        if (pointX == null || pointY == null) return words
        // 与 buildPickResult 的口径一致：无障碍内容是按列表逐条拼接后再展示的。
        val current = words.joinToString("").trim()
        val block = runCatching {
            AccessibilityTextExtractor.collectTextBlockAt(service, pointX, pointY)
        }.getOrNull()
        val chosen = AccessibilityTextExtractor.preferWholeBlockText(current, block)
        if (chosen.isNullOrBlank()) return words
        if (chosen == current && current.isNotEmpty()) return words
        return listOf(chosen)
    }

    private fun launchA11yCollect(
        service: AccessibilityService,
        dragSelectRect: Rect,
        previewBoundsPick: Boolean,
        regionalRectPick: Boolean
    ): Deferred<List<String>> = a11yScope.async {
        val a11yStart = SystemClock.elapsedRealtime()
        val path = when {
            previewBoundsPick -> "collectTextForPreviewRect"
            regionalRectPick -> "collectTextInRect"
            else -> "collectTextForPreviewRect"
        }
        PickPerf.mark("a11y_start", "path=$path")
        val words = when {
            previewBoundsPick -> {
                runInterruptible {
                    AccessibilityTextExtractor.collectTextForPreviewRect(service, dragSelectRect)
                }.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { listOf(it) }
                    .orEmpty()
            }
            regionalRectPick -> {
                runInterruptible {
                    AccessibilityTextExtractor.collectTextInRect(service, dragSelectRect)
                }.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { listOf(it) }
                    .orEmpty()
            }
            else -> emptyList()
        }
        PickPerf.markStepDuration("a11y_end", a11yStart, "words=${words.size}")
        words
    }

    private fun isOcrReady(
        context: Context,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String
    ): Boolean {
        if (!ocrFallbackEnabled || ocrModelId.isBlank()) return false
        val repository = OcrDependencyAccess.modelRepository(context) ?: return false
        if (!repository.isInstalled(ocrModelId)) return false
        val engine = OcrDependencyAccess.catalogProvider(context)
            ?.findModel(ocrModelId)
            ?.engine
        if (engine == OcrEngines.PPOCR) {
            val coordinator = NativeEngineRuntime.coordinator
            if (coordinator?.isPackInstalled(NativeEnginePackIds.OCR) != true) return false
        }
        return true
    }

    fun scheduleDeferredBarcodeScan(result: FloatBallPickResult) {
        launchDeferredBarcodeScan(result, FloatBallPickResultPanel.showToken)
    }

    private fun launchDeferredBarcodeScan(result: FloatBallPickResult, panelToken: Int) {
        val bitmap = result.screenshot
        if (bitmap == null || bitmap.isRecycled) return
        val scanCopy = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) ?: return
        scope.launch(barcodeDispatcher) {
            try {
                val scanStart = SystemClock.elapsedRealtime()
                PickPerf.mark("barcode_async_start")
                // 预算 + 取消：面板关了就停，低端机上也不至于把 CPU 拖几秒。
                val barcodeResults = ZxingBarcodeScanner.scanBitmap(
                    scanCopy,
                    pickFastPath = true,
                    budgetMs = ZxingBarcodeScanner.PANEL_SCAN_BUDGET_MS,
                    shouldCancel = { !FloatBallPickResultPanel.isStillShowing(panelToken) },
                )
                PickPerf.markStepDuration(
                    "barcode_async_end",
                    scanStart,
                    "count=${barcodeResults.size}"
                )
                if (barcodeResults.isEmpty()) return@launch
                withContext(Dispatchers.Main.immediate) {
                    FloatBallPickResultPanel.updateBarcodeResults(barcodeResults, panelToken)
                }
            } finally {
                if (!scanCopy.isRecycled) {
                    scanCopy.recycle()
                }
            }
        }
    }

    private fun launchDeferredOcr(
        context: Context,
        ocrModelId: String,
        result: FloatBallPickResult,
        switchToOcrOnComplete: Boolean,
        panelToken: Int? = null,
        pickSession: Int = 0,
        autoExpandRect: Rect? = null,
        service: AccessibilityService? = null
    ) {
        val bitmap = result.screenshot
        if (bitmap == null || bitmap.isRecycled) return
        val ocrCopy = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) ?: return
        scope.launch(ocrDispatcher) {
            try {
                val ocrStart = SystemClock.elapsedRealtime()
                PickPerf.mark("ocr_async_start", "model=$ocrModelId")
                val ocrResult = RegionalScreenshotOcr.recognizeBitmapPublic(
                    context,
                    ocrModelId,
                    ocrCopy
                )
                PickPerf.markStepDuration("ocr_async_end", ocrStart, "len=${ocrResult.textOrNull()?.length ?: 0}")

                // 旧入口（所有增强参数都保持默认）：完全保持 PR 之前的延迟 OCR 收尾行为。
                val enhancedPickPath =
                    panelToken != null || pickSession != 0 || autoExpandRect != null || service != null
                if (!enhancedPickPath) {
                    withContext(Dispatchers.Main.immediate) {
                        when (ocrResult) {
                            is com.slideindex.app.ocr.OcrRecognizeResult.Success -> {
                                FloatBallPickResultPanel.updateOcrText(ocrResult.text, switchToOcrOnComplete)
                            }
                            is com.slideindex.app.ocr.OcrRecognizeResult.Failure -> {
                                FloatBallPickResultPanel.finishOcrPending()
                                FloatBallPickResultPanel.showOcrError(context, ocrResult.reason)
                            }
                        }
                    }
                    return@launch
                }

                // 智能取词：内容块只识别到很少的字（或没识别出文字）时，扩大到整屏再识别一次。
                // 零碎的首次结果先不推给面板，等扩区结果回来再一次性展示更完整的那份。
                val initialText = ocrResult.textOrNull()
                var finalText: String? = initialText
                var failureReason: String? =
                    (ocrResult as? com.slideindex.app.ocr.OcrRecognizeResult.Failure)?.reason
                val panelAlive = panelToken == null || FloatBallPickResultPanel.isStillShowing(panelToken)
                if (
                    service != null && autoExpandRect != null && panelAlive &&
                    (initialText == null || FloatBallOcrRegions.shouldAutoExpandPickText(initialText))
                ) {
                    val expandedText = runCatching {
                        recognizeExpandedPickRegion(context, ocrModelId, service, autoExpandRect, pickSession)
                    }.getOrNull()
                    if (!expandedText.isNullOrBlank()) {
                        val chosen = FloatBallOcrRegions.chooseExpandedPickText(initialText, expandedText)
                        if (!chosen.isNullOrBlank() && chosen != initialText) {
                            finalText = chosen
                            failureReason = null
                        }
                    }
                }
                withContext(Dispatchers.Main.immediate) {
                    // 只在开启后的松手取词路径里拿得到 panelToken/pickSession：旧结果不能写进新面板。
                    if (isStalePickSession(pickSession)) return@withContext
                    if (panelToken != null && !FloatBallPickResultPanel.isStillShowing(panelToken)) {
                        return@withContext
                    }
                    val text = finalText
                    when {
                        text != null -> {
                            FloatBallPickResultPanel.updateOcrText(text, switchToOcrOnComplete)
                        }
                        failureReason != null -> {
                            FloatBallPickResultPanel.finishOcrPending()
                            FloatBallPickResultPanel.showOcrError(context, failureReason)
                        }
                        else -> {
                            // OCR Success 但文本为空：也结束等待态，不能把面板永远留在 loading。
                            FloatBallPickResultPanel.finishOcrPending()
                        }
                    }
                }
            } finally {
                if (!ocrCopy.isRecycled) {
                    ocrCopy.recycle()
                }
            }
        }
    }

    /**
     * 智能取词的扩区重识别：把整屏区域重拍一张并 OCR。
     *
     * 此时取词面板已经在屏上，拍照前必须把面板一并藏掉，否则会把面板自己拍进截图里。
     */
    private suspend fun recognizeExpandedPickRegion(
        context: Context,
        ocrModelId: String,
        service: AccessibilityService,
        expandRect: Rect,
        pickSession: Int
    ): String? {
        if (isStalePickSession(pickSession)) return null
        val captureStart = SystemClock.elapsedRealtime()
        PickPerf.mark("auto_expand_capture_start")
        val crop = captureCroppedScreenshotCopy(
            service = service,
            dragSelectRect = expandRect,
            deferred = false,
            pickSession = pickSession,
            hidePickPanel = true
        )
        PickPerf.markStepDuration("auto_expand_capture_end", captureStart, "cropped=${crop != null}")
        if (crop == null) return null
        if (isStalePickSession(pickSession)) {
            crop.bitmap.recycle()
            return null
        }
        return try {
            val ocrStart = SystemClock.elapsedRealtime()
            PickPerf.mark("auto_expand_ocr_start")
            val text = RegionalScreenshotOcr.recognizeBitmapPublic(context, ocrModelId, crop.bitmap).textOrNull()
            PickPerf.markStepDuration("auto_expand_ocr_end", ocrStart, "len=${text?.length ?: 0}")
            text.takeIf { !isStalePickSession(pickSession) }
        } finally {
            if (!crop.bitmap.isRecycled) {
                crop.bitmap.recycle()
            }
        }
    }

    private suspend fun buildPickResult(
        context: Context,
        dragSelectRect: Rect,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String,
        ocrOnly: Boolean = false,
        deferOcr: Boolean = false,
        previewBoundsPick: Boolean = false,
        regionalRectPick: Boolean = false,
        ocrReady: Boolean? = null,
        /** 快路径：图还没拍，延后截图在路上（见 [scheduleDeferredPreviewScreenshot]）。 */
        deferredScreenshot: Boolean = false,
        /** 开启后的松手取词整块文本路径：延后 OCR 时优先展示整块无障碍文本。 */
        preferDeferredPointA11y: Boolean = false,
    ): FloatBallPickResult {
        val rawAccessibility = InspireDataHolder.accessibilityContent.orEmpty()
        val a11yText = rawAccessibility.joinToString(separator = "").trim().takeIf { it.isNotEmpty() }

        val resolvedOcrReady = ocrReady ?: run {
            val ocrReadyStart = SystemClock.elapsedRealtime()
            val ready = isOcrReady(context, ocrFallbackEnabled, ocrModelId)
            PickPerf.markStepDuration("buildPickResult_ocrReady", ocrReadyStart, "ready=$ready")
            ready
        }

        val screenshotStart = SystemClock.elapsedRealtime()
        val screenshotHandle = InspireDataHolder.acquireScreenshotBitmap()
        PickPerf.markStepDuration(
            "buildPickResult_screenshot_acquire",
            screenshotStart,
            "has=${screenshotHandle != null}"
        )
        val ocrText = if (resolvedOcrReady && !deferOcr) {
            val ocrStart = SystemClock.elapsedRealtime()
            PickPerf.mark("ocr_start", "model=$ocrModelId")
            val recognized = screenshotHandle?.requireBitmap()?.let { bitmap ->
                withContext(ocrDispatcher) {
                    RegionalScreenshotOcr.recognizeBitmapPublic(context, ocrModelId, bitmap).textOrNull()
                }
            }
            PickPerf.markStepDuration("ocr_end", ocrStart, "len=${recognized?.length ?: 0}")
            recognized
        } else {
            PickPerf.mark(
                "ocr_skipped",
                "ocrFallback=$ocrFallbackEnabled model=$ocrModelId ocrOnly=$ocrOnly deferOcr=$deferOcr"
            )
            null
        }

        val screenshotCopy = screenshotHandle?.let { handle ->
            try {
                val bitmap = handle.requireBitmap()
                bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
            } finally {
                handle.close()
            }
        }

        val sourcePreference = runCatching {
            com.slideindex.app.di.OverlayDependencyAccess.overlayDependencies(context)
                ?.settingsRepository
                ?.readSnapshot()
                ?.floatBallPickTextSourcePreference
        }.getOrNull() ?: com.slideindex.app.settings.PickResultTextSourcePreference.AUTO
        val hasA11yText = !a11yText.isNullOrBlank()
        val hasOcrText = !ocrText.isNullOrBlank()
        val activeSource = resolveInspireActiveTextSource(
            sourcePreference = sourcePreference,
            a11yText = a11yText,
            ocrText = ocrText,
            deferOcr = deferOcr,
            previewBoundsPick = previewBoundsPick,
            regionalRectPick = regionalRectPick,
            ocrOnly = ocrOnly,
            preferDeferredPointA11y = preferDeferredPointA11y,
        )

        val preferOcrOnDeferredComplete = deferOcr && when (sourcePreference) {
            com.slideindex.app.settings.PickResultTextSourcePreference.ACCESSIBILITY_FIRST -> !hasA11yText
            com.slideindex.app.settings.PickResultTextSourcePreference.OCR_FIRST -> true
            com.slideindex.app.settings.PickResultTextSourcePreference.AUTO -> regionalRectPick
        }

        return FloatBallPickResult(
            a11yText = a11yText,
            ocrText = ocrText,
            screenshot = screenshotCopy,
            screenRect = Rect(dragSelectRect),
            layoutMeta = InspireDataHolder.screenshotLayoutMeta,
            activeSource = activeSource,
            ocrAvailable = resolvedOcrReady,
            ocrPending = deferOcr && resolvedOcrReady,
            ocrPreferSwitchOnComplete = preferOcrOnDeferredComplete,
            barcodeResults = emptyList(),
            awaitingDeferredScreenshot = deferredScreenshot
        )
    }

    /**
     * 预览框命中的「先开面板、延后截图」分支：快门在这里才按。
     *
     * ⚠️ 两点约束（都靠面板侧配合，见 `FloatBallPickResultPanel`）：
     * 1. 面板此时已经在屏幕上，所以它按「延后截图」分支把 reveal 挂起，等这张图落地才滑上来；
     *    这里不能反过来假设面板是不可见的。
     * 2. 本协程可能比发起它的那次取词活得久，落地前要用 [pickSession] 确认还是同一轮，
     *    否则迟到的图会落到下一轮面板上（图里带着上一轮的面板）。
     */
    private fun scheduleDeferredPreviewScreenshot(
        service: AccessibilityService,
        context: Context,
        dragSelectRect: Rect,
        ocrFallbackEnabled: Boolean,
        ocrModelId: String,
        deferOcr: Boolean,
        ocrReady: Boolean? = null,
        pickSession: Int = 0
    ) {
        scope.launch(deferredScreenshotDispatcher) {
            // 排到队尾时可能已经开了新一轮取词：这一枪打下去只会白耗一次系统截图配额
            // （takeScreenshot 有最小间隔，白打一次会把新一轮那张图限流掉）。
            if (isStalePickSession(pickSession)) {
                PickPerf.mark("screenshot_deferred_dropped", "reason=stale_before_capture session=$pickSession")
                return@launch
            }
            val resolvedOcrReady = ocrReady ?: isOcrReady(context, ocrFallbackEnabled, ocrModelId)
            val crop = captureCroppedScreenshotCopy(
                service = service,
                dragSelectRect = dragSelectRect,
                deferred = true,
                pickSession = pickSession
            )
            if (isStalePickSession(pickSession)) {
                PickPerf.mark("screenshot_deferred_dropped", "reason=stale_after_capture session=$pickSession")
                crop?.bitmap?.recycle()
                return@launch
            }
            if (crop == null) {
                PickPerf.mark("screenshot_deferred_end", "bitmap=false")
                withContext(Dispatchers.Main.immediate) {
                    if (deferOcr && resolvedOcrReady) {
                        FloatBallPickResultPanel.finishOcrPending()
                    }
                    // 图没回来也得把面板放上来：它正按「延后截图」等着这张图，不能停在屏幕外。
                    FloatBallPickResultPanel.finishDeferredScreenshot()
                    FloatBallOverlay.onPickPanelDeferredScreenshotSkipped()
                }
                return@launch
            }
            val screenshot = crop.bitmap
            val layoutMeta = crop.layoutMeta
            val panelToken = withContext(Dispatchers.Main.immediate) {
                FloatBallPickResultPanel.updatePickScreenshot(
                    screenshot,
                    Rect(dragSelectRect),
                    layoutMeta
                )
                FloatBallPickResultPanel.showToken
            }
            PickPerf.mark("screenshot_deferred_delivered", "bitmap=true")
            val enriched = FloatBallPickResult(
                a11yText = null,
                ocrText = null,
                screenshot = screenshot,
                screenRect = Rect(dragSelectRect),
                layoutMeta = layoutMeta,
                ocrAvailable = resolvedOcrReady,
                ocrPending = deferOcr && resolvedOcrReady,
                ownsImages = false
            )
            launchDeferredBarcodeScan(enriched, panelToken)
            if (deferOcr) {
                launchDeferredOcr(
                    context = context,
                    ocrModelId = ocrModelId,
                    result = enriched,
                    switchToOcrOnComplete = FloatBallPickResultPanel.ocrSwitchOnComplete
                )
            }
        }
    }

    /** [pickSession] 为 0 表示该入口不追踪会话（没有延后截图，如 [InspireFloating]）。 */
    private fun isStalePickSession(pickSession: Int): Boolean =
        pickSession != 0 && pickSession != pickSessionSeq.get()

    private suspend fun captureScreenshotIntoHolder(
        service: AccessibilityService,
        dragSelectRect: Rect,
        deferred: Boolean
    ) {
        PickPerf.mark("overlays_hide_start")
        withOverlaysHiddenForCapture {
            PickPerf.mark("overlays_hide_end")
            val shotStart = SystemClock.elapsedRealtime()
            val stepPrefix = if (deferred) "screenshot_deferred" else "screenshot"
            PickPerf.mark("${stepPrefix}_start")
            val cropStart = SystemClock.elapsedRealtime()
            val crop = RegionalScreenshotOcr.captureRectBitmap(
                service = service,
                screenRect = dragSelectRect,
                edgePaddingPx = 0
            )
            PickPerf.markStepDuration(
                "${stepPrefix}_crop_done",
                cropStart,
                "cropped=${crop != null}"
            )
            if (crop != null) {
                InspireDataHolder.replaceScreenshotBitmap(
                    ManagedBitmap.from(crop.bitmap),
                    crop.layoutMeta
                )
                PickPerf.markStepDuration("${stepPrefix}_end", shotStart)
            } else {
                PickPerf.markStepDuration("${stepPrefix}_end", shotStart, "no_bitmap")
            }
        }
    }

    private suspend fun captureCroppedScreenshotCopy(
        service: AccessibilityService,
        dragSelectRect: Rect,
        deferred: Boolean,
        pickSession: Int = 0,
        hidePickPanel: Boolean = false
    ): RegionalScreenshotCrop? {
        var crop: RegionalScreenshotCrop? = null
        PickPerf.mark("overlays_hide_start")
        withOverlaysHiddenForCapture(deferOverlayRestore = deferred, hidePickPanel = hidePickPanel) {
            PickPerf.mark("overlays_hide_end")
            val shotStart = SystemClock.elapsedRealtime()
            val stepPrefix = if (deferred) "screenshot_deferred" else "screenshot"
            PickPerf.mark("${stepPrefix}_start")
            val cropStart = SystemClock.elapsedRealtime()
            val captured = RegionalScreenshotOcr.captureRectBitmap(
                service = service,
                screenRect = dragSelectRect,
                edgePaddingPx = 0,
                onRawCaptured = if (deferred) {
                    {
                        if (!isStalePickSession(pickSession)) {
                            PickPerf.mark("${stepPrefix}_raw_captured")
                            FloatBallPickResultPanel.onDeferredScreenshotCaptured()
                        }
                    }
                } else {
                    null
                }
            )
            PickPerf.markStepDuration(
                "${stepPrefix}_crop_done",
                cropStart,
                "cropped=${captured != null}"
            )
            if (captured != null) {
                // captureRectBitmap 返回的已是独占位图（非原图或未回收），无需再全图 copy 一次。
                crop = captured
                PickPerf.markStepDuration("${stepPrefix}_end", shotStart)
            } else {
                PickPerf.markStepDuration("${stepPrefix}_end", shotStart, "no_bitmap")
            }
        }
        return crop
    }

    private suspend fun <T> withOverlaysHiddenForCapture(
        deferOverlayRestore: Boolean = false,
        hidePickPanel: Boolean = false,
        block: suspend () -> T
    ): T {
        withContext(Dispatchers.Main.immediate) {
            FloatingPointerOverlayWindow.suppressForScreenshotCapture()
            FloatBallOverlay.suppressForScreenshotCapture()
            InspireFloating.hide()
            // 边缘触钮画在触钮窗上，不隐藏同样会被 takeScreenshot 拍进全屏截图。
            SlideIndexAccessibilityService.suppressEdgeChromeForCapture()
            // 贴边收纳把手是另一个常驻窗（HistoryFloatService），也会被拍进去。
            HistoryHandleCaptureVisibility.suppress()
            // 智能取词扩区重拍时取词面板已在屏上，不藏掉会把自己拍进截图。
            if (hidePickPanel) FloatBallPickResultPanel.suppressForScreenshotCapture()
        }
        // 上面全是 View/窗口操作：要等它们真的合成过一帧再按快门。
        // 只 delay 一个固定值时，主线程一卡顿就会拍在"浮层还没撤下去"的那一帧上（偶发遮挡）。
        awaitCaptureFrame()
        if (CAPTURE_HIDE_DELAY_MS > 0L) {
            delay(CAPTURE_HIDE_DELAY_MS)
        }
        return try {
            block()
        } finally {
            if (deferOverlayRestore) {
                scope.launch(Dispatchers.Main.immediate) {
                    FloatingPointerOverlayWindow.restoreAfterScreenshotCapture()
                    FloatBallOverlay.restoreAfterScreenshotCapture()
                    SlideIndexAccessibilityService.restoreEdgeChromeAfterCapture()
                    HistoryHandleCaptureVisibility.restore()
                    if (hidePickPanel) FloatBallPickResultPanel.restoreAfterScreenshotCapture()
                }
            } else {
                withContext(Dispatchers.Main.immediate) {
                    FloatingPointerOverlayWindow.restoreAfterScreenshotCapture()
                    FloatBallOverlay.restoreAfterScreenshotCapture()
                    SlideIndexAccessibilityService.restoreEdgeChromeAfterCapture()
                    HistoryHandleCaptureVisibility.restore()
                    if (hidePickPanel) FloatBallPickResultPanel.restoreAfterScreenshotCapture()
                }
            }
        }
    }

    /** 等一次合成帧（对齐 [SlideIndexAccessibilityService.performSmartScreenshot] 的写法）；回调丢失时最多等 150ms。 */
    private suspend fun awaitCaptureFrame() {
        withContext(Dispatchers.Main.immediate) {
            withTimeoutOrNull(CAPTURE_FRAME_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    Choreographer.getInstance().postFrameCallback {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }
            }
        }
    }

    private fun rectBetween(startX: Float, startY: Float, endX: Float, endY: Float): Rect {
        val left = minOf(startX, endX).toInt()
        val top = minOf(startY, endY).toInt()
        val right = maxOf(startX, endX).toInt()
        val bottom = maxOf(startY, endY).toInt()
        return Rect(left, top, right, bottom)
    }
}
