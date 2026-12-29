package com.slideindex.app.display

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.slideindex.app.service.SlideIndexAccessibilityService
import kotlin.math.roundToInt

/**
 * OLED Smart Pixels 省电网格悬浮层（Clean-Room 实现）。
 *
 * - 使用 1:1 物理像素 8×8 Bayer 有序抖动 BitmapShader（无双线性插值），关闭 5%–85% 像素；
 * - 每 60 秒轮换一次空间相位（64 个 2D 相位），避免固定子像素烧屏不均；
 * - 自动检测安装器/权限弹窗、截屏与投屏/虚拟显示并瞬时隐身。
 */
object SmartPixelsOverlay {
    private const val TAG = "SmartPixelsOverlay"
    private const val PHASE_SHIFT_INTERVAL_MS = 60_000L

    private val BAYER_8X8 = arrayOf(
        intArrayOf(0, 32, 8, 40, 2, 34, 10, 42),
        intArrayOf(48, 16, 56, 24, 50, 18, 58, 26),
        intArrayOf(12, 44, 4, 36, 14, 46, 6, 38),
        intArrayOf(60, 28, 52, 20, 62, 30, 54, 22),
        intArrayOf(3, 35, 11, 43, 1, 33, 9, 41),
        intArrayOf(51, 19, 59, 27, 49, 17, 57, 25),
        intArrayOf(15, 47, 7, 39, 13, 45, 5, 37),
        intArrayOf(63, 31, 55, 23, 61, 29, 53, 21),
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var meshView: SmartPixelMeshView? = null
    private var currentPct: Int = 25
    private var currentBlockSize: Int = 1
    private var currentPhase: Int = 0
    private var castSuppressed: Boolean = false
    private var transientSuppressed: Boolean = false
    private var displayListenerRegistered: Boolean = false

    private val phaseShiftRunnable = object : Runnable {
        override fun run() {
            if (meshView == null) return
            currentPhase = (currentPhase + 1) and 63
            meshView?.updatePattern(currentPct, currentBlockSize, currentPhase)
            mainHandler.postDelayed(this, PHASE_SHIFT_INTERVAL_MS)
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshCastSuppression()
        override fun onDisplayRemoved(displayId: Int) = refreshCastSuppression()
        override fun onDisplayChanged(displayId: Int) = refreshCastSuppression()
    }

    fun isShowing(): Boolean = meshView != null

    fun setEnabled(context: Context, enabled: Boolean, pct: Int = DisplayOpticsStore.read(context).smartPixelsPct) {
        val appCtx = context.applicationContext
        val clamped = pct.coerceIn(5, 85)
        val config = DisplayOpticsStore.update(appCtx) {
            it.copy(smartPixelsEnabled = enabled, smartPixelsPct = clamped)
        }
        currentPct = config.smartPixelsPct
        currentBlockSize = config.smartPixelsBlockSize
        if (enabled) {
            mainHandler.post { showInternal(appCtx) }
        } else {
            mainHandler.post { hideInternal(appCtx) }
        }
    }

    fun setBlockSize(context: Context, blockSize: Int) {
        val config = DisplayOpticsStore.update(context.applicationContext) {
            it.copy(smartPixelsBlockSize = blockSize)
        }
        currentBlockSize = config.smartPixelsBlockSize
        mainHandler.post {
            meshView?.updatePattern(currentPct, currentBlockSize, currentPhase)
        }
    }

    fun setTransientSuppressed(suppressed: Boolean) {
        if (transientSuppressed == suppressed) return
        transientSuppressed = suppressed
        mainHandler.post { applyVisibility() }
    }

    fun refreshCastSuppression(context: Context? = SlideIndexAccessibilityService.overlayHostContext()) {
        val ctx = context ?: meshView?.context ?: return
        val disableOnCast = DisplayOpticsStore.read(ctx).smartPixelsDisableOnCast
        if (!disableOnCast) {
            castSuppressed = false
            mainHandler.post { applyVisibility() }
            return
        }
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val hasExternalOrVirtual = dm?.displays?.any { display ->
            display.displayId != Display.DEFAULT_DISPLAY && display.state != Display.STATE_OFF
        } == true
        castSuppressed = hasExternalOrVirtual
        mainHandler.post { applyVisibility() }
    }

    private fun applyVisibility() {
        meshView?.visibility = if (castSuppressed || transientSuppressed) View.GONE else View.VISIBLE
    }

    private fun showInternal(context: Context) {
        val service = SlideIndexAccessibilityService.overlayHostContext() ?: return
        if (!displayListenerRegistered) {
            val dm = service.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            runCatching {
                dm?.registerDisplayListener(displayListener, mainHandler)
                displayListenerRegistered = true
            }
        }
        val existing = meshView
        if (existing != null) {
            if (existing.context === service) {
                existing.updatePattern(currentPct, currentBlockSize, currentPhase)
                refreshCastSuppression(service)
                return
            }
            hideInternal(context)
        }
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val view = SmartPixelMeshView(service).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            updatePattern(currentPct, currentBlockSize, currentPhase)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "XGesture:SmartPixels"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            wm.addView(view, lp)
            meshView = view
            refreshCastSuppression(service)
            mainHandler.removeCallbacks(phaseShiftRunnable)
            mainHandler.postDelayed(phaseShiftRunnable, PHASE_SHIFT_INTERVAL_MS)
        }.onFailure {
            Log.w(TAG, "addView smart pixels failed: ${it.message}")
        }
    }

    private fun hideInternal(context: Context) {
        mainHandler.removeCallbacks(phaseShiftRunnable)
        val view = meshView
        meshView = null
        if (view != null) {
            val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            runCatching { wm?.removeViewImmediate(view) }
            view.release()
        }
        if (displayListenerRegistered) {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            runCatching { dm?.unregisterDisplayListener(displayListener) }
            displayListenerRegistered = false
        }
    }

    internal fun shouldTurnOffPixel(x: Int, y: Int, offCount: Int, phase: Int): Boolean {
        val sx = (x + (phase and 7)) and 7
        val sy = (y + ((phase ushr 3) and 7)) and 7
        return BAYER_8X8[sy][sx] < offCount
    }

    private class SmartPixelMeshView(context: Context) : View(context) {
        private val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
            isDither = false
        }
        private var tileBitmap: Bitmap? = null

        fun updatePattern(pct: Int, blockSize: Int, phase: Int) {
            val cell = blockSize.coerceIn(1, 4)
            val dim = 8 * cell
            val offCount = ((pct.coerceIn(5, 85) / 100f) * 64f).roundToInt().coerceIn(1, 60)
            val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
            for (gy in 0 until 8) {
                for (gx in 0 until 8) {
                    val color = if (shouldTurnOffPixel(gx, gy, offCount, phase)) Color.BLACK else Color.TRANSPARENT
                    val x0 = gx * cell
                    val y0 = gy * cell
                    for (dy in 0 until cell) {
                        for (dx in 0 until cell) {
                            bmp.setPixel(x0 + dx, y0 + dy, color)
                        }
                    }
                }
            }
            tileBitmap?.recycle()
            tileBitmap = bmp
            paint.shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (paint.shader == null) return
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }

        fun release() {
            paint.shader = null
            tileBitmap?.recycle()
            tileBitmap = null
        }
    }
}
