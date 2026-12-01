package com.slideindex.app.longshot

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.longshot.port.capture.CaptureSession
import com.slideindex.app.longshot.port.capture.Command
import com.slideindex.app.longshot.port.image.StoredPage
import com.slideindex.app.longshot.port.storage.CaptureFiles
import com.slideindex.app.longshot.port.ui.EditActivity
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.FloatBallPickResultPanel
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.overlay.GlobalOverlayDismissHelper
import com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Glue between the existing accessibility service and the ported Dachshund capture core.
 * The capture state machine, page storage, row matching and edit screen are Dachshund's.
 */
object LongScreenshotController {
    private const val TAG = "LongScreenshot"
    private const val FRAME_SETTLE_MS = 550L
    private const val START_SETTLE_MS = 450L
    private const val TOOLBAR_SETTLE_MS = 120L
    private const val MAX_HEIGHT_NOTE = 16_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var running = false
    @Volatile private var scrolledSinceSwipe = false
    private var currentJob: Job? = null

    /** Called by the accessibility service for TYPE_VIEW_SCROLLED. */
    fun onViewScrolled() {
        if (running) scrolledSinceSwipe = true
    }

    fun start(service: AccessibilityService): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (running) return false
        running = true
        currentJob = scope.launch {
            try {
                captureLoop(service)
            } catch (cancelled: CancellationException) {
                Log.i(TAG, "cancelled")
            } catch (error: Throwable) {
                Log.e(TAG, "long screenshot failed", error)
                toast(service, R.string.capture_failed)
            } finally {
                LongScreenshotOverlay.dismissToolbar()
                running = false
                currentJob = null
                restoreChrome()
            }
        }
        return true
    }

    private suspend fun captureLoop(service: AccessibilityService) {
        hideChrome()
        val files = CaptureFiles.create(service, keep = EditActivity.foldersBeingEdited())
        recordInsets(service, files)

        LongScreenshotOverlay.suspendForCapture()
        delay(TOOLBAR_SETTLE_MS)
        var first: Bitmap? = null
        for (attempt in 0 until 3) {
            first = captureFrame()
            if (first != null) break
            if (attempt < 2) delay(600L)
        }
        LongScreenshotOverlay.restoreAfterCapture()
        if (first == null) {
            Log.e(TAG, "first capture failed after 3 attempts")
            files.delete()
            toast(service, R.string.capture_failed)
            return
        }
        Log.d(TAG, "first capture ${first.width}x${first.height}")
        val firstPage = withContext(Dispatchers.Default) {
            StoredPage.store(first, files.pageFile(0)).also { first.recycle() }
        }
        val session = CaptureSession()
        session.start()
        var command: Command = session.onScreenshot(firstPage)

        val signal = CompletableDeferred<Unit>()
        LongScreenshotOverlay.showToolbar(
            context = service,
            onCancel = { currentJob?.cancel() },
            onStart = { signal.complete(Unit) },
        )
        try {
            signal.await()
        } finally {
            // nothing else owns the signal
        }
        if (LongScreenshotOverlay.isCancelRequested) {
            files.delete()
            return
        }
        delay(START_SETTLE_MS)
        LongScreenshotOverlay.updateFrameCount(1)

        while (true) {
            if (LongScreenshotOverlay.isCancelRequested) {
                files.delete()
                return
            }
            if (LongScreenshotOverlay.isFinishRequested) {
                session.onStopRequested()
                break
            }
            while (LongScreenshotOverlay.isPaused &&
                !LongScreenshotOverlay.isCancelRequested &&
                !LongScreenshotOverlay.isFinishRequested
            ) {
                delay(80)
            }
            if (LongScreenshotOverlay.isCancelRequested || LongScreenshotOverlay.isFinishRequested) break

            // 手动翻页：在自动流程下一次滑动前插入一屏，截完这一帧再恢复自动。
            if (command is Command.Swipe) {
                val manual = LongScreenshotOverlay.consumeManualScroll()
                if (manual != 0) {
                    scrolledSinceSwipe = false
                    val moved = scrollContent(service, up = manual > 0)
                    delay(FRAME_SETTLE_MS)
                    if (moved) {
                        val afterManual = session.onSwipeFinished(scrolled = true)
                        command = if (afterManual is Command.TakeScreenshot) {
                            takePage(service, files, session)
                        } else {
                            afterManual
                        }
                    }
                    continue
                }
            }

            when (val cmd = command) {
                is Command.Finish -> break
                Command.Swipe -> {
                    scrolledSinceSwipe = false
                    val moved = scrollContent(service, up = true)
                    delay(FRAME_SETTLE_MS)
                    val afterSwipe = session.onSwipeFinished(
                        scrolled = moved || scrolledSinceSwipe,
                    )
                    command = if (afterSwipe is Command.TakeScreenshot) {
                        takePage(service, files, session)
                    } else {
                        afterSwipe
                    }
                }
                Command.TakeScreenshot -> {
                    command = takePage(service, files, session)
                }
            }
        }

        if (LongScreenshotOverlay.isCancelRequested) {
            files.delete()
            return
        }
        val pages = session.pages
        if (pages.isEmpty()) {
            files.delete()
            toast(service, R.string.capture_nothing)
            return
        }
        // A duplicate/extra page can still be on disk after CaptureSession dropped it.
        val kept = pages.mapNotNull { (it as? StoredPage)?.file }.toSet()
        files.pageFiles().filter { it !in kept }.forEach { it.delete() }
        restoreChrome()
        service.startActivity(
            EditActivity.intent(service, files).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private suspend fun takePage(
        service: AccessibilityService,
        files: CaptureFiles,
        session: CaptureSession,
    ): Command {
        LongScreenshotOverlay.suspendForCapture()
        delay(TOOLBAR_SETTLE_MS)
        val frame = captureFrame()
        LongScreenshotOverlay.restoreAfterCapture()
        if (frame == null) return session.onScreenshotFailed()
        val page = withContext(Dispatchers.Default) {
            StoredPage.store(frame, files.pageFile(session.pages.size)).also { frame.recycle() }
        }
        return session.onScreenshot(page).also {
            LongScreenshotOverlay.updateFrameCount(session.pages.size)
        }
    }

    private fun recordInsets(service: AccessibilityService, files: CaptureFiles) {
        runCatching {
            val wm = service.getSystemService(WindowManager::class.java)
            val insets = wm.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            files.writeInsets(insets.top, insets.bottom)
        }.onFailure { Log.w(TAG, "insets not recorded", it) }
    }

    private suspend fun captureFrame(): Bitmap? {
        repeat(3) { attempt ->
            val outcome = suspendCancellableCoroutine { continuation ->
                val started = runCatching {
                    SlideIndexAccessibilityService.captureDisplayBitmap { result ->
                        if (continuation.isActive) continuation.resume(result)
                    }
                }.getOrDefault(false)
                if (!started && continuation.isActive) {
                    continuation.resume(ScreenshotCaptureOutcome.ServiceUnavailable)
                }
            }
            when (outcome) {
                is ScreenshotCaptureOutcome.Success -> return outcome.bitmap
                ScreenshotCaptureOutcome.Throttled -> {
                    Log.w(TAG, "capture throttled, retry ${attempt + 1}")
                    delay(600L)
                }
                else -> {
                    Log.e(TAG, "capture failed: $outcome")
                    return null
                }
            }
        }
        return null
    }

    private suspend fun scrollContent(service: AccessibilityService, up: Boolean): Boolean =
        suspendCancellableCoroutine { continuation ->
            val metrics = service.resources.displayMetrics
            val widthPx = metrics.widthPixels
            val heightPx = metrics.heightPixels
            val startY = if (up) heightPx * 0.76f else heightPx * 0.28f
            val endY = if (up) heightPx * 0.28f else heightPx * 0.76f
            val launched = runCatching {
                SlideIndexAccessibilityService.dispatchPointerDragNoFling(
                    startX = widthPx / 2f,
                    startY = startY,
                    endX = widthPx / 2f,
                    endY = endY,
                    dragDurationMs = 360L,
                    holdDurationMs = 90L,
                ) { ok -> if (continuation.isActive) continuation.resume(ok) }
                true
            }.getOrElse { false }
            if (!launched && continuation.isActive) continuation.resume(false)
        }

    private fun hideChrome() {
        runCatching { GlobalOverlayDismissHelper.dismissAllPanels() }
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

    private fun toast(context: Context, messageRes: Int) {
        runCatching { Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show() }
    }
}
