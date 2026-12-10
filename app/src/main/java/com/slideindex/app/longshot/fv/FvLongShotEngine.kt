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
 * Layout of this file follows FV's `MultiCapturePanel`:
 * - [FvRegionOverlay] is FV's adjust state; for a shape it shows the shape's bounding box,
 *   because that is what FV captures (`rectF.round(N)` after `computeBounds`);
 * - the capture loop is FV's `m.b`/`b`: capture, analyze, trim, join, scroll, next page;
 * - scroll geometry and timing are FV's `FooAccessibilityService.e1`: a path at three
 *   quarters of the region width from `center + h/5` to `center - h/5`, 150 ms, dispatched
 *   50 ms later;
 * - the distance the page actually moved comes from `TYPE_VIEW_SCROLLED.scrollDeltaY` and is
 *   handed to the stitcher as a known offset, which is FV's `T0` (`V0.a()`), instead of
 *   guessing the overlap from pixels;
 * - semi-automatic mode drops the top quarter of every page after the first, as FV does.
 */
object FvLongShotEngine {

    private const val TAG = "FvLongShot"

    /** FV's `U` (gesture duration for `e1`), 150 ms. */
    private const val SCROLL_DURATION_MS = 150L

    /** FV dispatches the gesture 50 ms after building it. */
    private const val SCROLL_HOLD_MS = 50L

    /** Time for the fling and the app's own toolbar animation to finish. */
    private const val SCROLL_SETTLE_MS = 700L

    /** The gesture callback can be dropped; never block the loop on it. */
    private const val SCROLL_TIMEOUT_MS = 1200L

    /** Delay before the first capture, and the gap of the stability probe. */
    private const val FIRST_FRAME_SETTLE_MS = 200L
    private const val FIRST_FRAME_PROBE_GAP_MS = 160L

    /** Time for the capture bar's alpha change to take effect. */
    private const val BAR_HIDE_SETTLE_MS = 80L

    private const val FRAME_RETRIES = 3
    private const val SAME_PAGE_RETRIES = 2
    private const val REGION_TIMEOUT_MS = 5 * 60_000L
    private const val USER_TIMEOUT_MS = 10 * 60_000L
    private const val TOP_BAR_MIN_ROWS = 40
    private const val TOP_BAR_MAX_ROWS = 320
    private const val TOP_BAR_MATCH_WINDOW = 200
    private const val STABILITY_PROBE_ROWS = 200

    /** Rows compared at a seam to drop a separator line that both pages kept. */
    private const val SEAM_DEDUP_ROWS = 12

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var job: Job? = null
    private var addPage: CompletableDeferred<Unit>? = null
    private var addRequested = false
    private var finishRequested = false
    private var cancelRequested = false
    private var previewRequested = false

    /** Same as tapping 完成 on the bar; used by the debug receiver and by tests. */
    fun requestFinish(): Boolean {
        if (job?.isActive != true) return false
        finishRequested = true
        addPage?.complete(Unit)
        return true
    }

    /** Saves the preview on screen; used by the debug receiver and by tests. */
    fun requestSave(): Boolean = FvResultOverlay.saveCurrent()

    /** Entry point, called from the accessibility service when the gesture action fires. */
    fun start(service: AccessibilityService): Boolean {
        if (job?.isActive == true) {
            Log.i(TAG, "a capture is already running")
            return false
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        // A previous session may have left its preview or thumbnail on screen.
        FvResultOverlay.dismiss()
        FvThumbnailOverlay.dismiss()
        FvCaptureBar.dismiss()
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
                captureLoop(context, service, config, bounds)
            } catch (error: Throwable) {
                Log.e(TAG, "long screenshot failed", error)
                toast(context, R.string.fv_longshot_failed)
            } finally {
                FvCaptureBar.dismiss()
                FvThumbnailOverlay.dismiss()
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

    private suspend fun captureLoop(
        context: Context,
        service: AccessibilityService,
        config: FvCaptureConfig,
        bounds: FvRegion,
    ) {
        hideChrome()
        val accessibility = service as? SlideIndexAccessibilityService
        val density = context.resources.displayMetrics.density
        val stitcher = FvImageStitcher(headerTailGuardPx = (20 * density).roundToInt())
        val vertical = config.vertical
        val portrait = bounds.height >= bounds.width
        val stitchEnabled = vertical && config.shape == FvShape.RECT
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
        var barShown = false
        var thumbnailShown = false
        fun ensureThumbnail() {
            if (thumbnailShown) return
            thumbnailShown = true
            FvThumbnailOverlay.show(context) {
                previewRequested = true
                // Wake a loop that is waiting for the user so it can show the preview now.
                addPage?.complete(Unit)
            }
        }
        fun showBar() {
            if (barShown) return
            barShown = true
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
        }

        var pageCount = 0
        var accumulated: Bitmap? = null
        var previousRaw: IntArray? = null
        var cachedBarRows = 0
        var identicalPages = 0
        var pendingScrollPx = 0

        while (true) {
            if (pageCount == 0) {
                delay(FIRST_FRAME_SETTLE_MS)
            } else {
                // Move the page forward (or let the user do it), then wait for it to settle.
                when (config.mode) {
                    FvLongShotMode.MANUAL -> {
                        if (!awaitUser(context, accumulated, pageCount)) break
                    }

                    FvLongShotMode.SEMI_AUTO -> {
                        scroll(config)
                        delay(SCROLL_SETTLE_MS)
                        pendingScrollPx = accessibility?.consumeScrollDeltaY() ?: 0
                        if (!awaitUser(context, accumulated, pageCount)) break
                    }

                    FvLongShotMode.FULL_AUTO -> {
                        if (finishRequested || cancelRequested) break
                        scroll(config)
                        delay(SCROLL_SETTLE_MS)
                        pendingScrollPx = accessibility?.consumeScrollDeltaY() ?: 0
                    }
                }
            }

            FvCaptureBar.hideForCapture()
            FvThumbnailOverlay.hideForCapture()
            delay(BAR_HIDE_SETTLE_MS)
            var frame = captureFrameWithRetry()
            if (frame == null) {
                toast(context, R.string.fv_longshot_failed)
                break
            }
            if (pageCount == 0) {
                frame = stabiliseFirstFrame(config, frame)
            }

            val page = withContext(Dispatchers.Default) {
                FvFrame.cropRegion(frame, config.region).also { frame.recycle() }
            }
            if (page == null) {
                toast(context, R.string.fv_longshot_failed)
                break
            }
            var shapedPage = withContext(Dispatchers.Default) {
                if (config.shape == FvShape.RECT) {
                    page
                } else {
                    // FV builds the shape inside the full-screen rectangle and translates it by
                    // the region origin; the region is the shape's bounding box, so it fills.
                    // This runs *before* the page is scaled: a shape path built for the screen
                    // would otherwise be clipped by the smaller page bitmap.
                    val shaped = config.shape.cropAt(
                        bitmap = page,
                        region = config.region,
                        screenWidth = bounds.width,
                        screenHeight = bounds.height,
                    )
                    if (shaped !== page) page.recycle()
                    shaped
                }
            }
            // Pages are stitched at the region's native resolution and scaled once at the end
            // (see the result step below). Scaling every page separately resampled the same
            // content differently on each capture, so the row signatures no longer lined up
            // and the overlap search either repeated or dropped rows at the seam.

            var signature = withContext(Dispatchers.Default) { FvFrame.signature(shapedPage) }
            val rawSignature = signature

            if (stitchEnabled && pageCount > 0) {
                val accumulatedRows = stitcher.accumulatedRows
                val shared = previousRaw?.let { previous ->
                    withContext(Dispatchers.Default) { commonPrefixRows(previous, rawSignature) }
                } ?: 0
                // Pin the strip height as soon as it is known: re-measuring it on every page
                // measured 286..313 rows on the same screen, and every page that cut a
                // different height shifted the seam by that difference.
                var skip = when {
                    pageCount >= 2 && cachedBarRows >= TOP_BAR_MIN_ROWS -> cachedBarRows
                    shared >= TOP_BAR_MIN_ROWS -> shared
                    accumulatedRows != null -> withContext(Dispatchers.Default) {
                        findTopSkip(accumulatedRows, rawSignature, TOP_BAR_MAX_ROWS)
                    }

                    else -> 0
                }
                val limit = (shapedPage.height * 0.30f).toInt()
                if (skip < TOP_BAR_MIN_ROWS || skip > limit) skip = 0
                if (skip > 0) {
                    val cut = withContext(Dispatchers.Default) { FvFrame.cropFromTop(shapedPage, skip) }
                    if (cut !== shapedPage) shapedPage.recycle()
                    shapedPage = cut
                    signature = withContext(Dispatchers.Default) { FvFrame.signature(cut) }
                    cachedBarRows = skip
                    Log.i(TAG, "page=$pageCount cut top bar rows=$skip (prefix=$shared)")
                }
            }

            // FV drops the top quarter of every semi-automatic page after the first.
            if (stitchEnabled && config.mode == FvLongShotMode.SEMI_AUTO && pageCount >= 1) {
                val quarter = shapedPage.height / 4
                if (quarter > 0) {
                    val cut = withContext(Dispatchers.Default) { FvFrame.cropFromTop(shapedPage, quarter) }
                    if (cut !== shapedPage) shapedPage.recycle()
                    shapedPage = cut
                    signature = withContext(Dispatchers.Default) { FvFrame.signature(cut) }
                }
            }

            previousRaw = rawSignature
            val scrollRows = if (pendingScrollPx > 0 && config.region.width > 0) {
                (pendingScrollPx.toLong() * shapedPage.width / config.region.width).toInt()
            } else {
                0
            }
            val analysis = if (stitchEnabled) {
                stitcher.analyze(signature, pageCount, scrollRows)
            } else {
                FvImageStitcher.Analysis(0, 0, 0, signature, 0f, 0f)
            }
            if (stitchEnabled && pageCount == 0) {
                stitcher.rememberFirstPage(signature)
            }

            val duplicate = stitchEnabled && pageCount > 0 && (
                analysis.coversWholePage() ||
                    analysis.overlapRows >=
                    shapedPage.height - analysis.headerRows - analysis.tailRows
                )
            if (duplicate) {
                shapedPage.recycle()
                identicalPages++
                if (config.mode == FvLongShotMode.FULL_AUTO) {
                    if (identicalPages > SAME_PAGE_RETRIES) break
                    continue
                }
                // Manual and semi-automatic: the page simply did not move. Tell the user and
                // wait for the next "add page" instead of ending the capture.
                toast(context, R.string.fv_longshot_page_not_scrolled)
                if (!awaitUser(context, accumulated, pageCount)) break
                continue
            }
            identicalPages = 0

            accumulated = withContext(Dispatchers.Default) {
                val previous = accumulated
                val merged = merge(previous, shapedPage, analysis, pageCount, vertical, stitchEnabled, accConfig)
                if (previous != null && previous !== merged) previous.recycle()
                if (shapedPage !== merged) shapedPage.recycle()
                merged
            }
            pageCount++
            stitcher.commit(analysis)
            Log.i(
                TAG,
                "page=$pageCount header=${analysis.headerRows} overlap=${analysis.overlapRows} " +
                    "tail=${analysis.tailRows} scroll=$scrollRows " +
                    "length=${accumulated?.let { if (vertical) it.height else it.width }}",
            )
            showBar()
            FvCaptureBar.updatePages(pageCount)
            FvCaptureBar.showAfterCapture()
            FvThumbnailOverlay.showAfterCapture()

            // FV's corner thumbnail: a 120dp preview of what has been joined so far; tapping
            // it opens the result view and the capture continues when that view is closed.
            ensureThumbnail()
            accumulated?.let { FvThumbnailOverlay.update(it) }
            if (previewRequested) {
                previewRequested = false
                val joined = accumulated
                if (joined != null) {
                    val resumed = CompletableDeferred<Unit>()
                    FvResultOverlay.show(context, joined, pageCount) {
                        if (!resumed.isCompleted) resumed.complete(Unit)
                    }
                    withTimeoutOrNull(USER_TIMEOUT_MS) { resumed.await() }
                }
            }

            val length = accumulated?.let { if (vertical) it.height else it.width } ?: 0
            if (length >= effectiveLimit) {
                toast(context, R.string.fv_longshot_limit)
                break
            }
            if (pageCount >= FvLimits.MAX_PAGES) {
                toast(context, R.string.fv_longshot_limit)
                break
            }
        }

        FvCaptureBar.dismiss()
        var joined = accumulated
        if (cancelRequested) {
            joined?.recycle()
            return
        }
        if (joined == null) {
            toast(context, R.string.capture_nothing)
            return
        }
        // The pages were joined at native resolution; normalise the finished image once.
        if (joined.width > pageEdge) {
            joined = withContext(Dispatchers.Default) {
                val scaled = FvFrame.fitEdge(joined!!, vertical, pageEdge)
                if (scaled !== joined) joined.recycle()
                scaled
            }
        }
        FvResultOverlay.show(context, joined, pageCount)
    }

    /**
     * Takes a second frame shortly after the first one and keeps the later frame when the top
     * of the screen is still moving. Without this, page 1 can be a frame caught in the middle
     * of the selector disappearing or of an app bar collapsing, and its rows never line up
     * with page 2 (which showed up as a repeated block right below the top of the result).
     */
    private suspend fun stabiliseFirstFrame(config: FvCaptureConfig, first: Bitmap): Bitmap {
        val firstTop = topRows(first, config.region)
        delay(FIRST_FRAME_PROBE_GAP_MS)
        val second = captureFrameWithRetry() ?: return first
        val secondTop = topRows(second, config.region)
        val stable = firstTop != null && secondTop != null &&
            commonPrefixRows(firstTop, secondTop) >= minOf(STABILITY_PROBE_ROWS, firstTop.size) - 4
        if (stable) {
            second.recycle()
            return first
        }
        Log.i(TAG, "first frame was not stable yet, using the next one")
        first.recycle()
        return second
    }

    private fun topRows(bitmap: Bitmap, region: FvRegion): IntArray? {
        val cropped = FvFrame.cropRegion(bitmap, region) ?: return null
        val rows = minOf(STABILITY_PROBE_ROWS, cropped.height)
        val signature = FvFrame.signature(FvFrame.cropTop(cropped, rows))
        cropped.recycle()
        return signature
    }

    /** FV's page merge: cut the page's header/overlap, cut the accumulated tail, join. */
    private fun merge(
        accumulated: Bitmap?,
        page: Bitmap,
        analysis: FvImageStitcher.Analysis,
        pageCount: Int,
        vertical: Boolean,
        stitch: Boolean,
        config: Bitmap.Config,
    ): Bitmap {
        if (accumulated == null) return page
        if (!stitch) {
            // FV disables stitching for a horizontal stitch and for shape crops, so pages
            // just follow each other.
            return FvFrame.join(accumulated, page, vertical = vertical, config = config)
        }
        val pageCut = analysis.headerRows + if (pageCount >= 2) 0 else analysis.overlapRows
        var trimmedPage = FvFrame.cropFromTop(page, pageCut)
        // Absolute rows, never a fraction of the accumulated height: a ratio computed from one
        // page multiplied by a growing image trims more on every page.
        var trim = analysis.tailRows
        if (pageCount >= 2) trim += analysis.overlapRows
        val trimmedAccumulated = if (trim > 0) {
            FvFrame.cropTop(accumulated, (accumulated.height - trim).coerceAtLeast(1))
        } else {
            accumulated
        }
        // Both sides can end/begin with the same separator line and gap; joined blindly that
        // leaves one thick line with a double gap at the seam.
        val dedup = boundaryRowsToDrop(trimmedAccumulated, trimmedPage)
        if (dedup > 0) {
            val shorter = FvFrame.cropFromTop(trimmedPage, dedup)
            if (shorter !== trimmedPage) trimmedPage.recycle()
            trimmedPage = shorter
        }
        val joined = FvFrame.join(trimmedAccumulated, trimmedPage, vertical = true, config = config)
        if (trimmedPage !== joined) trimmedPage.recycle()
        if (trimmedAccumulated !== accumulated) trimmedAccumulated.recycle()
        return joined
    }

    /**
     * How many leading rows of [page] repeat the trailing rows of [base]: a separator line and
     * its gap that both sides kept. Returns 0 when the edges differ.
     */
    private fun boundaryRowsToDrop(base: Bitmap, page: Bitmap): Int {
        val limit = minOf(SEAM_DEDUP_ROWS, base.height - 1, page.height - 1)
        if (limit <= 0) return 0
        val baseStrip = FvFrame.cropFromTop(base, base.height - limit)
        val baseRows = FvFrame.signature(baseStrip)
        if (baseStrip !== base) baseStrip.recycle()
        val pageStrip = FvFrame.cropTop(page, limit)
        val pageRows = FvFrame.signature(pageStrip)
        if (pageStrip !== page) pageStrip.recycle()
        // Longest k where the last k rows of base equal the first k rows of the page.
        for (k in limit downTo 1) {
            var same = true
            for (i in 0 until k) {
                if (!FvRowSignature.sameRow(baseRows[limit - k + i], pageRows[i])) {
                    same = false
                    break
                }
            }
            if (same) return k
        }
        return 0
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

    /**
     * Scrolls the page once by FV's path: at three quarters of the region width, from
     * `center + height/5` to `center - height/5` (a vertical stitch), or the horizontal
     * equivalent, with a 150 ms drag.
     */
    private suspend fun scroll(config: FvCaptureConfig) {
        val region = config.region
        val centerX = region.left + region.width / 2f
        val centerY = region.top + region.height / 2f
        val fifthW = region.width / 5f
        val fifthH = region.height / 5f
        val swipe = if (config.vertical) {
            floatArrayOf(
                region.left + region.width * 3f / 4f, centerY + fifthH,
                region.left + region.width * 3f / 4f, centerY - fifthH,
            )
        } else {
            floatArrayOf(centerX + fifthW, centerY, centerX - fifthW, centerY)
        }
        // The gesture callback can be dropped by the system; never block the capture loop on it.
        withTimeoutOrNull(SCROLL_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val accepted = runCatching {
                    SlideIndexAccessibilityService.dispatchPointerDragNoFling(
                        startX = swipe[0],
                        startY = swipe[1],
                        endX = swipe[2],
                        endY = swipe[3],
                        dragDurationMs = SCROLL_DURATION_MS,
                        holdDurationMs = SCROLL_HOLD_MS,
                        onFinished = { if (cont.isActive) cont.resume(Unit) },
                    )
                    true
                }.getOrDefault(false)
                if (!accepted && cont.isActive) cont.resume(Unit)
            }
        }
    }

    /**
     * How many leading rows of [rows] to drop because they are an app bar.
     *
     * Found by asking at which offset the page starts matching the last rows of what is
     * already captured: before that offset sits the bar. Cheap because only a short window
     * is compared; the overlap itself is still measured by the stitcher.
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

    /**
     * Waits for the "add page" tap; false when the user finished, cancelled or timed out.
     *
     * The corner thumbnail is also live while waiting — tapping it must open the preview and
     * then come back to this wait, so the flags are polled instead of blocking on one event.
     */
    private suspend fun awaitUser(
        context: Context,
        accumulated: Bitmap?,
        pageCount: Int,
    ): Boolean {
        val deadline = System.currentTimeMillis() + USER_TIMEOUT_MS
        while (true) {
            if (finishRequested || cancelRequested) return false
            if (addRequested) {
                addRequested = false
                return true
            }
            if (previewRequested) {
                previewRequested = false
                if (accumulated != null) {
                    val resumed = CompletableDeferred<Unit>()
                    FvResultOverlay.show(context, accumulated, pageCount) {
                        if (!resumed.isCompleted) resumed.complete(Unit)
                    }
                    withTimeoutOrNull(USER_TIMEOUT_MS) { resumed.await() }
                }
                continue
            }
            if (System.currentTimeMillis() >= deadline) {
                cancelRequested = true
                return false
            }
            val deferred = CompletableDeferred<Unit>()
            addPage = deferred
            withTimeoutOrNull(400L) { deferred.await() }
            addPage = null
        }
    }

    private fun resetInteraction() {
        previewRequested = false
        finishRequested = false
        cancelRequested = false
        addRequested = false
        addPage = null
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
