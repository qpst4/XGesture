package com.slideindex.app.longshot.fv

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.FloatBallPickResultPanel
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * FV-style long screenshot, end to end: select a region, capture pages while the app
 * scrolls, stitch them with FV's row-signature stitcher, then preview/save/share.
 *
 * This is the counterpart of FV's `MultiCapturePanel`:
 * - the selection overlay ([FvRegionOverlay]) is FV's adjust state (region, shape,
 *   direction, mode);
 * - the loop below is FV's capture loop (`t1` -> `m.b` -> `b`): capture, analyze, trim,
 *   join, scroll, next page, with FV's length limits;
 * - the bar ([FvCaptureBar]) stands in for FV's separate add-page and done buttons;
 * - the preview ([FvResultOverlay]) is FV's result view without the page grid.
 *
 * Manual and semi-automatic modes wait for the user between pages (semi also scrolls by
 * itself); fully automatic mode scrolls and captures until the page stops moving or the
 * user stops it.
 */
object FvLongShotEngine {

    private const val TAG = "FvLongShot"
    private const val SCROLL_SETTLE_MS = 900L
    private const val FIRST_FRAME_SETTLE_MS = 500L
    private const val OVERLAY_SETTLE_MS = 140L
    private const val FRAME_RETRIES = 3
    private const val SAME_PAGE_RETRIES = 2
    private const val REGION_TIMEOUT_MS = 5 * 60_000L
    private const val USER_TIMEOUT_MS = 10 * 60_000L
    private const val TOP_BAR_MIN_ROWS = 40
    private const val TOP_BAR_MAX_ROWS = 320
    private const val TOP_BAR_MATCH_WINDOW = 200

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var job: Job? = null
    private var addPage: CompletableDeferred<Unit>? = null
    private var addRequested = false
    private var finishRequested = false
    private var cancelRequested = false

    /** Entry point, called from the accessibility service when the gesture action fires. */
    fun start(service: AccessibilityService): Boolean {
        if (job?.isActive == true) {
            Log.i(TAG, "a capture is already running")
            return false
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val context: Context = service
        val bounds = screenBounds(context)
        val inset = topInset(context)
        val initial = FvRegion.default(bounds.width, bounds.height, inset)
        job = scope.launch {
            val config = awaitRegion(context, initial, bounds)
            if (config == null) {
                Log.i(TAG, "region selection cancelled")
                return@launch
            }
            try {
                captureLoop(context, config, bounds)
            } catch (error: Throwable) {
                Log.e(TAG, "long screenshot failed", error)
                toast(context, R.string.fv_longshot_failed)
            } finally {
                FvCaptureBar.dismiss()
                restoreChrome()
            }
        }
        return true
    }

    /**
     * Collects the region/options the user picked, or null when cancelled.
     *
     * The timeout matters: if the overlay window is torn down by the system (a call comes
     * in, another overlay takes over) no callback ever arrives and the engine would stay
     * "running" forever, silently refusing every later capture.
     */
    private suspend fun awaitRegion(
        context: Context,
        initial: FvRegion,
        bounds: FvRegion,
    ): FvCaptureConfig? {
        val config = withTimeoutOrNull(REGION_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                FvRegionOverlay.show(context, initial, bounds) { picked ->
                    if (cont.isActive) cont.resume(picked)
                }
            }
        }
        if (config == null) FvRegionOverlay.dismiss()
        return config
    }

    private suspend fun captureLoop(context: Context, config: FvCaptureConfig, bounds: FvRegion) {
        hideChrome()
        delay(OVERLAY_SETTLE_MS)

        val density = context.resources.displayMetrics.density
        val stitcher = FvImageStitcher(headerTailGuardPx = (20 * density).roundToInt())
        val vertical = config.vertical
        val portrait = bounds.height >= bounds.width
        val pageEdge = FvLimits.pageEdgeLimit(
            portrait = portrait,
            vertical = vertical,
            highRes = config.highRes,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
        )
        val totalLimit = FvLimits.totalLimit(
            vertical = vertical,
            highRes = config.highRes,
            screenWidth = bounds.width,
            screenHeight = bounds.height,
        )
        // A joined long image is wide * rows * 4 bytes and is rebuilt on every merge, so two
        // of them are alive at once. Keep the result inside 40% of the heap: a shape crop
        // needs alpha (ARGB_8888), a plain rectangle can use RGB_565 and half the memory.
        val accConfig = if (config.shape == FvShape.RECT) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }
        val bytesPerRow = config.region.width * if (accConfig == Bitmap.Config.RGB_565) 2 else 4
        val memoryRows = if (bytesPerRow > 0) {
            ((Runtime.getRuntime().maxMemory() * 0.40) / bytesPerRow).toInt().coerceAtLeast(1)
        } else {
            Int.MAX_VALUE
        }
        val effectiveLimit = minOf(totalLimit, memoryRows)

        resetInteraction()
        FvCaptureBar.show(
            context = context,
            mode = config.mode,
            onAddPage = {
                addRequested = true
                addPage?.complete(Unit)
            },
            onFinish = {
                finishRequested = true
                addPage?.complete(Unit)
            },
            onCancel = {
                cancelRequested = true
                addPage?.complete(Unit)
            },
        )

        var pageCount = 0
        var accumulated: Bitmap? = null
        var identicalPages = 0
        var previousRaw: IntArray? = null

        while (true) {
            FvCaptureBar.suspendForCapture()
            // The first frame lands right after the selector disappears (and, in a
            // collapsing-toolbar app, right before the toolbar animates): wait for the
            // screen to stop changing before trusting it, or page 1 gets a different tint
            // and its rows never line up with page 2.
            val settleDelay = if (pageCount == 0) FIRST_FRAME_SETTLE_MS else OVERLAY_SETTLE_MS
            delay(settleDelay)
            var frame = captureFrameWithRetry()
            if (frame == null) {
                toast(context, R.string.fv_longshot_failed)
                break
            }
            if (pageCount == 0) {
                val firstPixels = withContext(Dispatchers.Default) {
                    val cropped = FvFrame.cropRegion(frame!!, config.region)
                    if (cropped == null) {
                        null
                    } else {
                        val signature = FvFrame.signature(cropped)
                        cropped.recycle()
                        signature
                    }
                }
                delay(FIRST_FRAME_SETTLE_MS)
                val second = captureFrameWithRetry()
                if (second != null && firstPixels != null) {
                    val secondPixels = withContext(Dispatchers.Default) {
                        val cropped = FvFrame.cropRegion(second, config.region)
                        if (cropped == null) {
                            null
                        } else {
                            val signature = FvFrame.signature(cropped)
                            cropped.recycle()
                            signature
                        }
                    }
                    if (secondPixels != null &&
                        commonPrefixRows(firstPixels, secondPixels) < firstPixels.size - 4
                    ) {
                        // The screen was still moving/settling: keep the later frame.
                        Log.i(TAG, "first frame was not stable yet, using the next one")
                        frame.recycle()
                        frame = second
                    } else {
                        second.recycle()
                    }
                }
            }
            val page = withContext(Dispatchers.Default) {
                val cropped = FvFrame.cropRegion(frame, config.region)
                frame.recycle()
                if (cropped != null &&
                    FvLimits.exceedsPageLimit(
                        cropped.width,
                        cropped.height,
                        vertical,
                        portrait,
                        config.highRes,
                        bounds.width,
                        bounds.height,
                    )
                ) {
                    // Normalise every page to the same edge *before* stitching: scaling the
                    // accumulated image afterwards would shrink the pages already joined.
                    val fitted = FvFrame.fitEdge(cropped, vertical, pageEdge)
                    if (fitted !== cropped) cropped.recycle()
                    fitted
                } else {
                    cropped
                }
            }
            if (page == null) {
                toast(context, R.string.fv_longshot_failed)
                break
            }
            val shapedPage = withContext(Dispatchers.Default) {
                val shaped = config.shape.crop(page)
                if (shaped !== page) page.recycle()
                shaped
            }
            // Many apps put their own app bar inside the captured region, and a collapsing
            // toolbar changes its height between pages, so FV's fixed-header detection cannot
            // see it. Compare the top of this page with the top of the previous raw page and
            // cut whatever they share: that is the bar, not content.
            var stitchedPage = shapedPage
            var signature = withContext(Dispatchers.Default) { FvFrame.signature(shapedPage) }
            val rawSignature = signature
            if (pageCount > 0) {
                val accumulatedRows = stitcher.accumulatedRows
                val shared = if (previousRaw != null) {
                    withContext(Dispatchers.Default) {
                        commonPrefixRows(previousRaw!!, rawSignature)
                    }
                } else {
                    0
                }
                val skip = if (shared >= TOP_BAR_MIN_ROWS) {
                    shared
                } else if (accumulatedRows != null) {
                    // Page 1 shows an expanded toolbar and page 2 a collapsed one, so the two
                    // tops share nothing; find the bar by asking where the page's content
                    // starts matching the end of what has been captured so far.
                    withContext(Dispatchers.Default) {
                        findTopSkip(accumulatedRows, rawSignature, TOP_BAR_MAX_ROWS)
                    }
                } else {
                    0
                }
                val limit = (shapedPage.height * 0.25f).toInt()
                if (skip >= TOP_BAR_MIN_ROWS && skip <= limit) {
                    stitchedPage = withContext(Dispatchers.Default) { FvFrame.cropFromTop(shapedPage, skip) }
                    signature = withContext(Dispatchers.Default) { FvFrame.signature(stitchedPage) }
                    if (stitchedPage !== shapedPage) shapedPage.recycle()
                    Log.i(TAG, "page=$pageCount cut top bar rows=$skip (prefix=$shared)")
                }
            }
            previousRaw = rawSignature
            val analysis = stitcher.analyze(signature, pageCount, 0)
            if (pageCount == 0) {
                stitcher.rememberFirstPage(signature)
            }

            val samePage = pageCount > 0 && (
                analysis.coversWholePage() ||
                    (vertical && analysis.overlapRows >=
                        stitchedPage.height - analysis.headerRows - analysis.tailRows)
                )
            if (samePage) {
                identicalPages++
                stitchedPage.recycle()
                if (identicalPages > SAME_PAGE_RETRIES || config.mode != FvLongShotMode.FULL_AUTO) {
                    break
                }
                scroll(config)
                delay(SCROLL_SETTLE_MS)
                continue
            }
            identicalPages = 0

            accumulated = withContext(Dispatchers.Default) {
                val previous = accumulated
                val merged = merge(previous, stitchedPage, analysis, pageCount, vertical, accConfig)
                if (previous != null && previous !== merged) previous.recycle()
                if (stitchedPage !== merged) stitchedPage.recycle()
                merged
            }
            pageCount++
            stitcher.commit(analysis)
            Log.i(
                TAG,
                "page=$pageCount header=${analysis.headerRows} overlap=${analysis.overlapRows} " +
                    "tail=${analysis.tailRows} length=${accumulated?.let { if (vertical) it.height else it.width }}",
            )
            FvCaptureBar.updatePages(pageCount)
            FvCaptureBar.restoreAfterCapture()

            val length = accumulated?.let { if (vertical) it.height else it.width } ?: 0
            if (length >= effectiveLimit) {
                toast(context, R.string.fv_longshot_limit)
                break
            }

            when (config.mode) {
                FvLongShotMode.FULL_AUTO -> {
                    if (finishRequested || cancelRequested) break
                    scroll(config)
                    delay(SCROLL_SETTLE_MS)
                }

                FvLongShotMode.SEMI_AUTO -> {
                    scroll(config)
                    delay(SCROLL_SETTLE_MS)
                    if (!awaitUser()) break
                }

                FvLongShotMode.MANUAL -> {
                    if (!awaitUser()) break
                }
            }
        }

        FvCaptureBar.dismiss()
        val joined = accumulated
        if (cancelRequested) {
            joined?.recycle()
            return
        }
        if (joined == null) {
            toast(context, R.string.capture_nothing)
            return
        }
        FvResultOverlay.show(context, joined, pageCount)
    }

    /**
     * How many leading rows of [rows] to drop because they are an app bar.
     *
     * The bar is found by asking at which offset the page starts matching the last rows of
     * what is already captured: before that offset sits the bar, which is not content and
     * must not be appended. A short window keeps this cheap; the overlap itself is still
     * measured by the stitcher afterwards.
     */
    private fun findTopSkip(base: IntArray, rows: IntArray, maxSkip: Int): Int {
        val window = TOP_BAR_MATCH_WINDOW
        if (base.size < window || rows.size < window + maxSkip) return 0
        for (skip in 0..maxSkip) {
            var matches = true
            for (i in 0 until window) {
                if (!FvRowSignature.sameRow(base[base.size - window + i], rows[skip + i])) {
                    matches = false
                    break
                }
            }
            if (matches) return skip
        }
        return 0
    }

    /** How many leading rows two consecutive pages share; that prefix is an app bar. */
    private fun commonPrefixRows(first: IntArray, second: IntArray): Int {
        val limit = minOf(first.size, second.size)
        var rows = 0
        while (rows < limit && FvRowSignature.sameRow(first[rows], second[rows])) {
            rows++
        }
        return rows
    }

    /** Waits for the "add page" tap; false when the user finished, cancelled or timed out. */    private suspend fun awaitUser(): Boolean {
        if (finishRequested || cancelRequested) return false
        if (addRequested) {
            addRequested = false
            return true
        }
        val deferred = CompletableDeferred<Unit>()
        addPage = deferred
        val tapped = withTimeoutOrNull(USER_TIMEOUT_MS) {
            deferred.await()
            true
        }
        addPage = null
        addRequested = false
        if (tapped == null) {
            cancelRequested = true
            return false
        }
        return !(finishRequested || cancelRequested)
    }

    private fun resetInteraction() {
        finishRequested = false
        cancelRequested = false
        addRequested = false
        addPage = null
    }

    /** FV's page merge: cut the page's header/overlap, cut the accumulated tail, join. */
    private fun merge(
        accumulated: Bitmap?,
        page: Bitmap,
        analysis: FvImageStitcher.Analysis,
        pageCount: Int,
        vertical: Boolean,
        config: Bitmap.Config,
    ): Bitmap {
        if (accumulated == null) return page
        if (!vertical) {
            // FV disables stitching for a horizontal stitch, so pages just follow each other.
            return FvFrame.join(accumulated, page, vertical = false, config = config)
        }
        val pageCut = analysis.headerRows + if (pageCount >= 2) 0 else analysis.overlapRows
        val trimmedPage = FvFrame.cropFromTop(page, pageCut)
        if (analysis.tailRatio <= 0f && analysis.overlapRatio <= 0f) {
            return FvFrame.join(accumulated, trimmedPage, vertical = true, config = config)
        }
        var tailFraction = analysis.tailRatio
        if (pageCount >= 2) tailFraction += analysis.overlapRatio
        val keepRows = (accumulated.height * (1f - tailFraction)).toInt().coerceAtLeast(1)
        val trimmedAccumulated = FvFrame.cropTop(accumulated, keepRows)
        return FvFrame.join(trimmedAccumulated, trimmedPage, vertical = true, config = config)
    }

    private suspend fun captureFrameWithRetry(): Bitmap? {
        repeat(FRAME_RETRIES) { attempt ->
            val bitmap = captureFrame()
            if (bitmap != null) return bitmap
            if (attempt < FRAME_RETRIES - 1) delay(400L)
        }
        return null
    }

    private suspend fun captureFrame(): Bitmap? = suspendCancellableCoroutine { cont ->
        val onOutcome: (ScreenshotCaptureOutcome) -> Unit = { outcome ->
            if (cont.isActive) {
                cont.resume((outcome as? ScreenshotCaptureOutcome.Success)?.bitmap)
            }
        }
        val accepted = SlideIndexAccessibilityService.captureDisplayBitmap(onOutcome)
        if (!accepted && cont.isActive) cont.resume(null)
    }

    /** Scrolls the page once by a drag covering half of the selected region. */
    private suspend fun scroll(config: FvCaptureConfig) {
        val region = config.region
        val swipe = if (config.vertical) {
            val x = (region.left + region.right) / 2f
            floatArrayOf(
                x, region.top + region.height * 0.75f,
                x, region.top + region.height * 0.25f,
            )
        } else {
            val y = (region.top + region.bottom) / 2f
            floatArrayOf(
                region.left + region.width * 0.75f, y,
                region.left + region.width * 0.25f, y,
            )
        }
        suspendCancellableCoroutine { cont ->
            val accepted = runCatching {
                SlideIndexAccessibilityService.dispatchPointerDragNoFling(
                    startX = swipe[0],
                    startY = swipe[1],
                    endX = swipe[2],
                    endY = swipe[3],
                    onFinished = { if (cont.isActive) cont.resume(Unit) },
                )
                true
            }.getOrDefault(false)
            if (!accepted && cont.isActive) cont.resume(Unit)
        }
    }

    private fun hideChrome() {
        runCatching { FloatBallOverlay.suppressForScreenshotCapture() }
        runCatching { FloatBallPickResultPanel.suppressForScreenshotCapture() }
        runCatching { FloatingPointerOverlayWindow.suppressForScreenshotCapture() }
        runCatching { SlideIndexAccessibilityService.suppressEdgeChromeForCapture() }
        runCatching { HistoryHandleCaptureVisibility.suppress() }
    }

    private fun restoreChrome() {
        runCatching { FloatBallOverlay.restoreAfterScreenshotCapture() }
        runCatching { FloatBallPickResultPanel.restoreAfterScreenshotCapture() }
        runCatching { FloatingPointerOverlayWindow.restoreAfterScreenshotCapture() }
        runCatching { SlideIndexAccessibilityService.restoreEdgeChromeAfterCapture() }
        runCatching { HistoryHandleCaptureVisibility.restore() }
    }

    /**
     * The real screen rectangle.
     *
     * An accessibility service has no window of its own, so `currentWindowMetrics` can come
     * back as an empty rectangle (seen on Flyme while the app was in the background): the
     * region then collapses to 1x1 and the dim covers everything. Fall back to the real
     * display size, then to the resource metrics.
     */
    private fun screenBounds(context: Context): FvRegion {
        val windowManager = context.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            val bounds = windowManager.currentWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) {
                Log.i(TAG, "screen bounds from window metrics: $bounds")
                return FvRegion(bounds.left, bounds.top, bounds.right, bounds.bottom)
            }
        }
        @Suppress("DEPRECATION")
        val display = windowManager?.defaultDisplay
        val point = android.graphics.Point()
        @Suppress("DEPRECATION")
        display?.getRealSize(point)
        if (point.x > 0 && point.y > 0) {
            Log.i(TAG, "screen bounds from real size: ${point.x}x${point.y}")
            return FvRegion(0, 0, point.x, point.y)
        }
        val metrics = context.resources.displayMetrics
        Log.i(TAG, "screen bounds from display metrics: ${metrics.widthPixels}x${metrics.heightPixels}")
        return FvRegion(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    /** The status bar height; the window-metrics insets are empty for a background service. */
    private fun topInset(context: Context): Int {
        val windowManager = context.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            val insets = windowManager.currentWindowMetrics.windowInsets
            val status = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val cutout = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout()).top
            val measured = max(status, cutout)
            if (measured > 0) return measured
        }
        val resourceId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) context.resources.getDimensionPixelSize(resourceId) else 0
    }

    private fun toast(context: Context, messageRes: Int) {
        runCatching { Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show() }
    }
}
