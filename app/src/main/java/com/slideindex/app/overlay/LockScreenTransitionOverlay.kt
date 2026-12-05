package com.slideindex.app.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import kotlin.math.hypot

/**
 * 锁屏前的过渡动画：先播自定义动画，播完再调系统锁屏。
 *
 * 系统熄屏动画在 SystemUI 进程里，第三方拿不到也控制不了；我们只能在锁屏**之前**
 * 铺一层自己的全屏窗。屏幕那时还亮着，浮层天然可见。
 *
 * 五种样式（索引与设置项一致）：
 * 0 四周收暗、1 自上而下扫描、2 上下合拢、3 百叶窗、4 圆窗收缩。
 */
object LockScreenTransitionOverlay {

    const val STYLE_RADIAL = 0
    const val STYLE_SCAN_DOWN = 1
    const val STYLE_CURTAIN = 2
    const val STYLE_BLINDS = 3
    const val STYLE_CIRCLE_SHRINK = 4

    private val mainHandler = Handler(Looper.getMainLooper())

    fun show(
        context: Context,
        style: Int = STYLE_RADIAL,
        durationMs: Long = 2600L,
        onFinished: () -> Unit,
    ) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showInternal(context, style, durationMs.coerceIn(1000L, 3000L), onFinished)
        } else {
            mainHandler.post { showInternal(context, style, durationMs, onFinished) }
        }
    }

    private fun showInternal(context: Context, style: Int, durationMs: Long, onFinished: () -> Unit) {
        val hostContext = runCatching { MessageOverlayHost.resolveHostContext(context) }
            .getOrNull() ?: context.applicationContext
        val windowManager = hostContext.getSystemService(WindowManager::class.java)
        if (windowManager == null) {
            onFinished()
            return
        }

        var finished = false
        var animator: ValueAnimator? = null
        val view = LockScreenScrimView(hostContext, style)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.overlayWindowType(context),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
        }

        fun finish() {
            if (finished) return
            finished = true
            animator?.cancel()
            runCatching { windowManager.removeView(view) }
            onFinished()
        }

        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            // 越到后面越快：熄屏本来就是"啪一下"，拖太久反而假。
            interpolator = AccelerateInterpolator(1.4f)
            addUpdateListener { view.setProgress(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    finish()
                }
            })
        }
        view.onTap = { finish() }

        val attached = runCatching {
            windowManager.addView(view, params)
            true
        }.getOrDefault(false)
        if (!attached) {
            onFinished()
            return
        }
        view.setProgress(0f)
        animator?.start()
    }

    /** 各种收暗样式的绘制。progress 从 0 到 1。 */
    private class LockScreenScrimView(context: Context, private val style: Int) : View(context) {

        var onTap: (() -> Unit)? = null

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        private var progress = 0f

        fun setProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            when (style) {
                STYLE_SCAN_DOWN -> drawScanDown(canvas, w, h)
                STYLE_CURTAIN -> drawCurtain(canvas, w, h)
                STYLE_BLINDS -> drawBlinds(canvas, w, h)
                STYLE_CIRCLE_SHRINK -> drawCircleShrink(canvas, w, h)
                else -> drawRadial(canvas, w, h)
            }
        }

        private fun drawRadial(canvas: Canvas, w: Float, h: Float) {
            val maxRadius = hypot(w, h) / 2f
            val edgeAlpha = (255f * progress).toInt().coerceIn(0, 255)
            val centerAlpha = (255f * progress * 0.45f).toInt().coerceIn(0, 255)
            paint.shader = RadialGradient(
                w / 2f,
                h / 2f,
                maxRadius,
                intArrayOf(Color.argb(centerAlpha, 0, 0, 0), Color.argb(edgeAlpha, 0, 0, 0)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        private fun drawScanDown(canvas: Canvas, w: Float, h: Float) {
            val band = h * 0.18f
            val edge = h * progress
            val top = (edge - band).coerceAtLeast(0f)
            paint.shader = android.graphics.LinearGradient(
                0f, top, 0f, edge,
                intArrayOf(Color.TRANSPARENT, Color.BLACK),
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, top, w, edge, paint)
            paint.shader = null
            paint.color = Color.BLACK
            canvas.drawRect(0f, 0f, w, top, paint)
        }

        private fun drawCurtain(canvas: Canvas, w: Float, h: Float) {
            val half = h / 2f * progress
            paint.color = Color.BLACK
            canvas.drawRect(0f, 0f, w, half, paint)
            canvas.drawRect(0f, h - half, w, h, paint)
        }

        private fun drawBlinds(canvas: Canvas, w: Float, h: Float) {
            val count = 14
            val slot = h / count
            paint.color = Color.BLACK
            for (i in 0 until count) {
                val top = i * slot
                val height = slot * progress
                canvas.drawRect(0f, top, w, top + height, paint)
            }
        }

        private fun drawCircleShrink(canvas: Canvas, w: Float, h: Float) {
            val save = canvas.saveLayer(0f, 0f, w, h, null)
            paint.color = Color.BLACK
            paint.alpha = (255f * progress.coerceAtLeast(0.15f)).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.alpha = 255
            val maxRadius = hypot(w, h) / 2f
            val radius = maxRadius * (1f - progress)
            if (radius > 0f) {
                canvas.drawCircle(w / 2f, h / 2f, radius, clearPaint)
            }
            canvas.restoreToCount(save)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                onTap?.invoke()
            }
            return true
        }
    }
}
