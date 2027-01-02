package com.slideindex.app.service



import android.accessibilityservice.AccessibilityService

import android.content.Context

import android.graphics.Bitmap

import android.graphics.Rect

import android.hardware.HardwareBuffer


import android.os.SystemClock

import android.util.Log

import com.slideindex.app.R
import com.slideindex.app.ocr.OcrDependencyAccess
import com.slideindex.app.ocr.OcrRecognizeResult

import com.slideindex.app.overlay.FloatBallOcrRegions
import com.slideindex.app.overlay.RegionalScreenshotCrop
import com.slideindex.app.overlay.ScreenshotLayoutMeta

import com.slideindex.app.perf.PickPerf

import java.util.concurrent.Executors

import kotlin.coroutines.resume

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull



/**

 * API 30+ regional screenshot via [AccessibilityService.takeScreenshot], then on-device OCR.

 */

object RegionalScreenshotOcr {

    private const val TAG = "RegionalScreenshotOcr"

    private val screenshotExecutor = Executors.newSingleThreadExecutor { runnable ->

        Thread(runnable, "A11yScreenshot").apply { isDaemon = true }

    }



    suspend fun captureRectBitmap(
        service: AccessibilityService,
        screenRect: Rect,
        expandFraction: Float = 0f,
        edgePaddingPx: Int = FloatBallOcrRegions.CROP_EDGE_PADDING_PX,
        onRawCaptured: (() -> Unit)? = null
    ): RegionalScreenshotCrop? {
        val (screenWidth, screenHeight) = logicalScreenSizePx(service)
        val fullBitmap = captureDisplayBitmap(service, onRawCaptured = onRawCaptured) ?: return null
        var cropped: Bitmap? = null
        return try {
            val layoutMeta = ScreenshotLayoutMeta(
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                captureWidth = fullBitmap.width,
                captureHeight = fullBitmap.height
            )
            cropped = cropBitmap(
                fullBitmap = fullBitmap,
                screenRect = screenRect,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                expandFraction = expandFraction,
                edgePaddingPx = edgePaddingPx
            ) ?: return null
            RegionalScreenshotCrop(cropped, layoutMeta)
        } finally {
            // Full-screen crop can return the same Bitmap instance; recycling it here would
            // invalidate the crop handed to callers (ManagedBitmap / buildPickResult copy).
            if (cropped !== fullBitmap) {
                fullBitmap.recycle()
            }
        }
    }



    suspend fun recognizeInRect(

        service: AccessibilityService,

        context: Context,

        screenRect: Rect,

        modelId: String

    ): String? {

        if (modelId.isBlank()) return null

        val cropped = captureRectBitmap(service, screenRect)?.bitmap ?: return null

        return try {

            recognizeBitmapPublic(context, modelId, cropped).textOrNull()

        } finally {

            cropped.recycle()

        }

    }



    suspend fun recognizeBitmapPublic(

        context: Context,

        modelId: String,

        bitmap: Bitmap

    ): OcrRecognizeResult {

        if (modelId.isBlank()) {
            return OcrRecognizeResult.Failure(context.getString(R.string.ocr_error_no_model_selected))
        }
        val service = OcrDependencyAccess.inferenceService(context)
            ?: return OcrRecognizeResult.Failure(context.getString(R.string.ocr_error_service_unavailable))

        return try {

            service.recognizeBitmap(modelId, bitmap)

        } catch (error: Throwable) {

            Log.w(TAG, "ocr failed", error)

            OcrRecognizeResult.Failure(
                context.getString(
                    R.string.ocr_error_recognition_failed,
                    error.localizedMessage ?: error.message ?: context.getString(R.string.ocr_error_unknown)
                )
            )

        }

    }



    suspend fun captureDisplayBitmapPublic(service: AccessibilityService): Bitmap? =

        captureDisplayBitmap(service)

    fun captureDisplayBitmapAsync(
        service: AccessibilityService,
        onResult: (Bitmap?) -> Unit
    ) {
        service.takeScreenshot(
            android.view.Display.DEFAULT_DISPLAY,
            screenshotExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    try {
                        val hardware = result.hardwareBuffer
                        val colorSpace = result.colorSpace
                        val wrapped = Bitmap.wrapHardwareBuffer(hardware, colorSpace)
                        val software = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        wrapped?.recycle()
                        onResult(software)
                    } catch (error: Throwable) {
                        Log.w(TAG, "decode screenshot failed", error)
                        onResult(null)
                    } finally {
                        closeHardwareBuffer(result.hardwareBuffer)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    Log.w(TAG, "takeScreenshot failed: $errorCode")
                    onResult(null)
                }
            }
        )
    }

    private fun logicalScreenSizePx(service: AccessibilityService): Pair<Int, Int> {

        return FloatBallOcrRegions.accessibilityScreenSizePx(service)

    }



    private fun cropBitmap(
        fullBitmap: Bitmap,
        screenRect: Rect,
        screenWidth: Int,
        screenHeight: Int,
        expandFraction: Float = 0f,
        edgePaddingPx: Int = FloatBallOcrRegions.CROP_EDGE_PADDING_PX
    ): Bitmap? {
        val expanded = if (expandFraction > 0f) {
            FloatBallOcrRegions.expandScreenRect(
                screenRect,
                expandFraction,
                screenWidth,
                screenHeight
            )
        } else {
            Rect(screenRect)
        }
        val paddedRect = FloatBallOcrRegions.padScreenRect(expanded, paddingPx = edgePaddingPx)

        val mapped = FloatBallOcrRegions.mapScreenRectToBitmap(

            screenRect = paddedRect,

            screenWidth = screenWidth,

            screenHeight = screenHeight,

            bitmapWidth = fullBitmap.width,

            bitmapHeight = fullBitmap.height

        )

        val cropRect = FloatBallOcrRegions.clampToScreen(

            mapped,

            fullBitmap.width,

            fullBitmap.height

        )

        if (cropRect.width() <= 0 || cropRect.height() <= 0) return null

        return Bitmap.createBitmap(

            fullBitmap,

            cropRect.left,

            cropRect.top,

            cropRect.width(),

            cropRect.height()

        )

    }



    private suspend fun captureDisplayBitmap(
        service: AccessibilityService,
        onRawCaptured: (() -> Unit)? = null
    ): Bitmap? {

        val start = SystemClock.elapsedRealtime()

        PickPerf.mark("a11y_screenshot_start")

        // takeScreenshot 的回调不保证一定回来（服务断开、请求被丢弃时静默消失）。
        // 没超时的话这个协程会永远挂着，并把一整张全屏截图（1080p 约 10 MB）一起钉在堆里
        // ——堆快照里就抓到过一份 9.6 MB 的 `captureRectBitmap` 挂起残留。
        val bitmap = withTimeoutOrNull(SCREENSHOT_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->

            service.takeScreenshot(

                android.view.Display.DEFAULT_DISPLAY,

                screenshotExecutor,

                object : AccessibilityService.TakeScreenshotCallback {

                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {

                        if (!continuation.isActive) {

                            closeHardwareBuffer(result.hardwareBuffer)

                            return

                        }

                        // 快门已经落地，浮层面板此刻不可能再被截进画面：立刻通知上层开始揭示面板，
                        // 不必再等待全屏 HardwareBuffer→软件位图拷贝和后续裁剪。
                        onRawCaptured?.invoke()

                        try {

                            val hardware = result.hardwareBuffer

                            val colorSpace = result.colorSpace

                            val wrapped = Bitmap.wrapHardwareBuffer(hardware, colorSpace)

                            val software = wrapped?.copy(Bitmap.Config.ARGB_8888, false)

                            wrapped?.recycle()

                            continuation.resume(software)

                        } catch (error: Throwable) {

                            Log.w(TAG, "decode screenshot failed", error)

                            continuation.resume(null)

                        } finally {

                            closeHardwareBuffer(result.hardwareBuffer)

                        }

                    }



                    override fun onFailure(errorCode: Int) {

                        Log.w(TAG, "takeScreenshot failed: $errorCode")

                        if (continuation.isActive) continuation.resume(null)

                    }

                }

            )
            }
        }

        PickPerf.markStepDuration("a11y_screenshot_end", start, "bitmap=${bitmap != null}")

        return bitmap

    }



    /** takeScreenshot 回调丢失时的兜底：避免协程永远挂着并钉住一整张全屏截图。 */
    private const val SCREENSHOT_TIMEOUT_MS = 5_000L

    private fun closeHardwareBuffer(buffer: HardwareBuffer?) {
        runCatching { buffer?.close() }
    }

}


