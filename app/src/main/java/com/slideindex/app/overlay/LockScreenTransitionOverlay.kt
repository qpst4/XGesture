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
 * 六种样式（索引与设置项一致）：
 * 0 四周收暗、1 自上而下扫描、2 上下合拢、3 百叶窗、4 圆窗收缩、5 电源键收拢。
 */
object LockScreenTransitionOverlay {

    const val STYLE_RADIAL = 0
    const val STYLE_SCAN_DOWN = 1
    const val STYLE_CURTAIN = 2
    const val STYLE_BLINDS = 3
    const val STYLE_CIRCLE_SHRINK = 4

    /** 对齐 AOSP SystemUI 的 `PowerButtonReveal`：透明窗口从屏幕外侧收拢到电源键位置。 */
    const val STYLE_POWER_BUTTON_REVEAL = 5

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
            // 不铺满到状态栏 = 顶部一直亮着，直到系统锁屏才变暗。
            // 必须显式关掉系统栏 inset 适配，并允许画进刘海区。
            @android.annotation.SuppressLint("NewApi")
            setFitInsetsTypes(0)
            @android.annotation.SuppressLint("NewApi")
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        fun finish() {
            if (finished) return
            finished = true
            animator?.cancel()
            // 顺序不能反：先摘遮罩再锁屏，中间会露出亮着的界面（用户看到的"亮一下"）。
            // 先把锁屏发下去，遮罩留 500ms 再摘——那时屏幕已经灭了，摘掉也看不见。
            onFinished()
            mainHandler.postDelayed(
                { runCatching { windowManager.removeView(view) } },
                500L,
            )
        }

        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            // 收尾要“稳稳落到全黑”，不能最后一帧还是半暗就被系统锁屏切走。
            // 加速曲线中段仍然快，但尾段减速；最后 15% 另有一层纯黑封口（见 onDraw）。
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            addUpdateListener { view.setProgress(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // 等最后一帧（progress=1，全黑）真的画出来，再发锁屏，避免"亮一下"。
                    view.postOnAnimation { finish() }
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
        /** AOSP `Interpolators.FAST_OUT_SLOW_IN_REVERSE` 的等价三次曲线。 */
        private val powerRevealInterpolator =
            android.view.animation.PathInterpolator(0.8f, 0f, 0.6f, 1f)

        /** 电源键在屏幕上的 Y 比例（拿不到真实位置，默认右侧竖直居中）。 */
        private val powerButtonYFraction = 0.5f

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
                STYLE_POWER_BUTTON_REVEAL -> drawPowerButtonReveal(canvas, w, h)
                else -> drawRadial(canvas, w, h)
            }
            drawSeal(canvas, w, h)
        }

        /**
         * AOSP `PowerButtonReveal` 的移植：
         *
         * 全屏先铺黑，再在“电源键 Y + 右侧”的位置挖一个椭圆透明窗口；窗口按
         * `amount = 1 - progress` 从屏幕外一路缩到电源键，于是画面从四周向电源键变黑。
         *
         * 几何与曲线沿用 AOSP 常量：
         * - `OFF_SCREEN_START_AMOUNT = 0.05`：初始窗口在屏幕右侧外；
         * - `INCREASE_MULTIPLIER = 1.25`；
         * - 插值器 `FAST_OUT_SLOW_IN_REVERSE`；
         * - `LIGHT_REVEAL_ANIMATION_DURATION = 750ms` 由调用方时长折算（这里只按 progress 走）。
         */
        private fun drawPowerButtonReveal(canvas: Canvas, w: Float, h: Float) {
            val amount = (1f - progress).coerceIn(0f, 1f)
            val interpolated = powerRevealInterpolator.getInterpolation(amount)
            if (interpolated <= 0.002f) {
                canvas.drawColor(Color.BLACK)
                return
            }
            // 电源键位置拿不到：默认取右侧边缘、竖直居中；后续可换成可配置偏移。
            val powerButtonY = h * powerButtonYFraction
            val offScreenStart = 0.05f
            val increaseMultiplier = 1.25f
            val left = w * (1f + offScreenStart) - w * increaseMultiplier * interpolated
            val top = powerButtonY - h * interpolated
            val right = w * (1f + offScreenStart) + w * increaseMultiplier * interpolated
            val bottom = powerButtonY + h * interpolated
            val centerX = (left + right) / 2f
            val centerY = (top + bottom) / 2f
            val radiusX = (right - left) / 2f
            val radiusY = (bottom - top) / 2f
            if (radiusX <= 0f || radiusY <= 0f) {
                canvas.drawColor(Color.BLACK)
                return
            }
            val save = canvas.saveLayer(0f, 0f, w, h, null)
            canvas.drawColor(Color.BLACK)
            // 用 CLEAR + 径向透明渐变挖出椭圆窗口；边缘留一段渐变，避免硬边。
            clearPaint.shader = RadialGradient(
                0f, 0f, 1f,
                intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, 0.82f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.save()
            canvas.translate(centerX, centerY)
            canvas.scale(radiusX, radiusY)
            canvas.drawCircle(0f, 0f, 1f, clearPaint)
            canvas.restore()
            clearPaint.shader = null
            canvas.restoreToCount(save)
        }

        /**
         * 收尾封口：最后 15% 叠一层纯黑，保证任何样式的最后一帧都是全黑。
         *
         * 径向/圆窗这两种样式本身不会把画面压到 100% 黑，直接交给系统锁屏就会出现
         * “动画没走完就黑屏”的割裂感。
         */
        private fun drawSeal(canvas: Canvas, w: Float, h: Float) {
            val seal = ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f)
            if (seal <= 0f) return
            paint.shader = null
            paint.color = Color.BLACK
            paint.alpha = (255f * seal).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.alpha = 255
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
