package com.slideindex.app.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.slideindex.app.settings.ScreenOffAnimationStyles
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * 锁屏前的过渡动画：先播自定义动画，播完再调系统锁屏。
 *
 * 系统熄屏动画在 SystemUI 进程里，第三方拿不到也控制不了；我们只能在锁屏**之前**
 * 铺一层自己的全屏窗。屏幕那时还亮着，浮层天然可见。
 *
 * ⚠️ 这层窗是**透明遮罩**，拿不到屏幕下面的内容 —— 所以这里的特效都是"自绘的抽象画面"
 * （碎裂的是一层黑玻璃、火烧的是黑底），不是对当前画面做图像处理。
 *
 * 十种样式（索引与设置项一致，0–5 是历史值，不能再动）：
 * 0 四周收暗、1 自上而下扫描、2 上下合拢、3 百叶窗、4 圆窗收缩、5 电源键收拢、
 * 6 马赛克、7 火焰燃烧、8 玻璃碎裂；9 是"随机"哨兵值，播出前才抽成 0–8 里的一个。
 */
object LockScreenTransitionOverlay {

    // 索引的**唯一**来源是 :feature:settings 的 ScreenOffAnimationStyles：
    // 写入/读取设置时也按它夹范围，两边不会再脱节（曾经两处都写死上限 5，
    // 导致新增的 6–9 被静默夹回 5，表现为"选了新动画却播旧动画"）。
    const val STYLE_RADIAL = ScreenOffAnimationStyles.RADIAL
    const val STYLE_SCAN_DOWN = ScreenOffAnimationStyles.SCAN_DOWN
    const val STYLE_CURTAIN = ScreenOffAnimationStyles.CURTAIN
    const val STYLE_BLINDS = ScreenOffAnimationStyles.BLINDS
    const val STYLE_CIRCLE_SHRINK = ScreenOffAnimationStyles.CIRCLE_SHRINK

    /** 对齐 AOSP SystemUI 的 `PowerButtonReveal`：透明窗口从屏幕外侧收拢到电源键位置。 */
    const val STYLE_POWER_BUTTON_REVEAL = ScreenOffAnimationStyles.POWER_BUTTON_REVEAL

    /** 屏幕碎成方块、块状变黑（由中心向外扩散）。 */
    const val STYLE_MOSAIC = ScreenOffAnimationStyles.MOSAIC

    /** 火线从屏幕中心向外烧开，环外仍是当前画面。 */
    const val STYLE_FIRE = ScreenOffAnimationStyles.FIRE

    /** 从中心放射的裂缝 + 碎片逐块变黑。 */
    const val STYLE_GLASS = ScreenOffAnimationStyles.GLASS

    /**
     * 「随机」：每次锁屏从 0–8 里抽一个，并**避开上一次**播过的那个。
     *
     * 存这个值不需要新增设置键（样式本来就是同一个 preference），
     * 所以备份清单 / 键数快照都不受影响。
     */
    const val STYLE_RANDOM = ScreenOffAnimationStyles.RANDOM

    /** 具体样式的个数（0..8）；[STYLE_RANDOM] 只是哨兵值，不参与抽取。 */
    const val CONCRETE_STYLE_COUNT = ScreenOffAnimationStyles.STYLE_COUNT

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 上次真正播过的样式；只用于"随机别连着播同一个"，不落盘。 */
    private var lastPlayedStyle: Int = -1

    fun show(
        context: Context,
        style: Int = STYLE_RADIAL,
        durationMs: Long = 2600L,
        onFinished: () -> Unit,
    ) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showInternal(context, style, durationMs, onFinished)
        } else {
            mainHandler.post { showInternal(context, style, durationMs, onFinished) }
        }
    }

    /**
     * 抽一个真正要播的样式：非随机的照原样播（越界值夹回 0–8），随机的抽一个并记住。
     *
     * 只在主线程调用（见 [show]），所以 [lastPlayedStyle] 不需要同步。
     */
    private fun resolvePlaybackStyle(requested: Int): Int {
        if (requested != STYLE_RANDOM) return requested.coerceIn(0, CONCRETE_STYLE_COUNT - 1)
        val picked = pickRandomTransitionStyle(CONCRETE_STYLE_COUNT, lastPlayedStyle)
        lastPlayedStyle = picked
        return picked
    }

    private fun showInternal(
        context: Context,
        requestedStyle: Int,
        requestedDurationMs: Long,
        onFinished: () -> Unit,
    ) {
        val style = resolvePlaybackStyle(requestedStyle)
        val durationMs = requestedDurationMs.coerceIn(1000L, 3000L)
        val hostContext = runCatching { MessageOverlayHost.resolveHostContext(context) }
            .getOrNull() ?: context.applicationContext
        val windowManager = hostContext.getSystemService(WindowManager::class.java)
        if (windowManager == null) {
            onFinished()
            return
        }

        var finished = false
        var animator: ValueAnimator? = null
        val attachment = com.slideindex.app.overlay.WindowAttachment("lock-screen-transition")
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
                { attachment.detach() },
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

        val attached = attachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(windowManager),
            view,
            params,
        )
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

        /** 火焰火线的噪点（单位圆的半径扰动），造一次用整场动画。 */
        private val flameNoise = FloatArray(FIRE_SEGMENTS) { index ->
            (Random(index * 7919 + 13).nextFloat() - 0.5f) * FIRE_EDGE_NOISE
        }

        /** 火焰中心的光晕：建一次，靠 canvas 缩放跟着火线走，避免每帧 new Shader。 */
        private val flameGlow = RadialGradient(
            0f,
            0f,
            1f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                Color.argb(120, 255, 96, 10),
                Color.argb(205, 255, 140, 24),
                Color.argb(240, 255, 206, 96),
                Color.argb(90, 255, 70, 8),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.52f, 0.68f, 0.76f, 0.82f, 0.92f, 1f),
            Shader.TileMode.CLAMP,
        )

        /** 玻璃的裂缝与碎片（只在玻璃样式用到，按需构建）。 */
        private val glassField: GlassField by lazy { buildGlassField() }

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
                STYLE_MOSAIC -> drawMosaic(canvas, w, h)
                STYLE_FIRE -> drawFire(canvas, w, h)
                STYLE_GLASS -> drawGlass(canvas, w, h)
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
            paint.style = Paint.Style.FILL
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

        /**
         * 马赛克：屏幕碎成方块，块从中心向外逐块变黑。
         *
         * 每块的"出场顺序"由**到中心的距离 + 一个稳定的整数 hash** 决定，所以
         * 同一块每一帧的顺序都一样（不会闪），又有一层无序感。
         */
        private fun drawMosaic(canvas: Canvas, w: Float, h: Float) {
            val cell = w / MOSAIC_COLUMNS
            val rows = ceil(h / cell).toInt().coerceAtLeast(1)
            paint.shader = null
            paint.style = Paint.Style.FILL
            for (row in 0 until rows) {
                val top = row * cell
                val bottom = ((row + 1) * cell).coerceAtMost(h)
                for (col in 0 until MOSAIC_COLUMNS) {
                    val order = mosaicOrder(col, row, rows)
                    val local = ((progress - order * MOSAIC_DELAY_SPAN) / MOSAIC_FADE_WINDOW)
                        .coerceIn(0f, 1f)
                    if (local <= 0f) continue
                    paint.color = Color.BLACK
                    paint.alpha = (255f * local).toInt().coerceIn(0, 255)
                    canvas.drawRect(col * cell, top, (col + 1) * cell, bottom, paint)
                }
            }
            paint.alpha = 255
        }

        /** 0 = 最先变黑，1 = 最后；中心先碎、四周后碎，再叠一点稳定噪声。 */
        private fun mosaicOrder(col: Int, row: Int, rows: Int): Float {
            val nx = (col + 0.5f) / MOSAIC_COLUMNS - 0.5f
            val ny = (row + 0.5f) / rows - 0.5f
            val radial = (hypot(nx, ny) / 0.7071068f).coerceIn(0f, 1f)
            var hash = (col * 73856093) xor (row * 19349663)
            hash = hash xor (hash ushr 13)
            hash *= 1274126177
            hash = hash xor (hash ushr 16)
            val noise = (hash and 0xFF) / 255f
            return (radial * 0.55f + noise * 0.30f).coerceIn(0f, 1f)
        }

        /**
         * 火焰：火线从屏幕中心向外烧，环内全黑、环外仍是当前画面，火线上有一圈暖色光晕。
         *
         * 画面是自绘的抽象火焰（拿不到屏幕内容，见类注释），靠"黑盘 + 噪点边缘 + 光晕"表现。
         */
        private fun drawFire(canvas: Canvas, w: Float, h: Float) {
            val cx = w / 2f
            val cy = h / 2f
            val maxRadius = hypot(w, h) / 2f
            val front = maxRadius * FIRE_REACH * progress
            if (front <= 0.5f) return
            // 1) 火线外的光晕：先画，黑盘随后盖掉内侧，只剩贴着火线的一圈。
            val flicker = 0.72f + 0.28f * sin(progress * FIRE_FLICKER_TURNS * TWO_PI)
            paint.shader = flameGlow
            paint.style = Paint.Style.FILL
            paint.alpha = (255f * flicker).toInt().coerceIn(0, 255)
            val glowRadius = front * 1.55f
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(glowRadius, glowRadius)
            canvas.drawCircle(0f, 0f, 1f, paint)
            canvas.restore()
            paint.shader = null
            paint.alpha = 255
            // 2) 火线以内：带噪点的黑盘（"已经被烧掉"的那片）。
            paint.color = Color.BLACK
            canvas.drawPath(flameDiskPath(cx, cy, front), paint)
        }

        private fun flameDiskPath(cx: Float, cy: Float, radius: Float): Path {
            // 噪点图案跟着进度缓慢旋转，火线看起来在"爬"。
            val rotation = progress * 0.9f
            val path = Path()
            for (i in 0 until FIRE_SEGMENTS) {
                val angle = i * (TWO_PI / FIRE_SEGMENTS) + rotation
                val r = radius * (1f + flameNoise[i])
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return path
        }

        /**
         * 玻璃碎裂：先炸出放射状裂缝，再让裂缝围出的碎片逐块变黑并向外微移。
         *
         * 碎片是"环带 × 扇区"切出来的四边形（不是真 Voronoi），成本可控且裂缝走向自然。
         */
        private fun drawGlass(canvas: Canvas, w: Float, h: Float) {
            val cx = w / 2f
            val cy = h / 2f
            val maxRadius = hypot(w, h) / 2f
            val crackT = (progress / 0.40f).coerceIn(0f, 1f)
            val shardT = ((progress - 0.16f) / 0.84f).coerceIn(0f, 1f)
            val field = glassField
            // 1) 底光：整体压暗，保证最后一帧本来就是全黑（封口之外的第二道保险）。
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            paint.alpha = (255f * (0.35f * shardT + 0.65f * shardT * shardT)).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, paint)
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(maxRadius, maxRadius)
            // 2) 裂缝：放射线 + 同心环，先长到满，再随碎片变黑淡出。
            if (crackT > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.004f
                paint.color = Color.argb(
                    (170 * (1f - shardT * 0.85f)).toInt().coerceIn(0, 255),
                    255,
                    255,
                    255,
                )
                val reach = field.radii.last() * crackT
                for (angle in field.angles) {
                    canvas.drawLine(
                        cos(angle) * 0.02f,
                        sin(angle) * 0.02f,
                        cos(angle) * reach,
                        sin(angle) * reach,
                        paint,
                    )
                }
                for (index in 1 until field.radii.size - 1) {
                    canvas.drawCircle(0f, 0f, field.radii[index] * crackT, paint)
                }
            }
            // 3) 碎片：逐块变黑 + 向外微移，缝里透出底光。
            for (shard in field.shards) {
                val local = ((shardT - shard.delay) / (1f - shard.delay)).coerceIn(0f, 1f)
                if (local <= 0f) continue
                val push = 0.05f * local
                canvas.save()
                canvas.translate(cos(shard.angle) * push, sin(shard.angle) * push)
                paint.style = Paint.Style.FILL
                paint.color = Color.BLACK
                paint.alpha = (255f * local).toInt().coerceIn(0, 255)
                canvas.drawPath(shard.path, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.006f
                paint.color = Color.argb(
                    (120 * (1f - local)).toInt().coerceIn(0, 255),
                    255,
                    246,
                    230,
                )
                canvas.drawPath(shard.path, paint)
                canvas.restore()
            }
            canvas.restore()
            paint.style = Paint.Style.FILL
            paint.alpha = 255
            paint.strokeWidth = 0f
        }

        private fun buildGlassField(): GlassField {
            val random = Random(20261206)
            val angles = FloatArray(GLASS_SEGMENTS + 1)
            for (i in 0..GLASS_SEGMENTS) {
                val base = i * (TWO_PI / GLASS_SEGMENTS)
                angles[i] = base + if (i == 0) 0f else (random.nextFloat() - 0.5f) * 0.22f
            }
            // 首尾必须闭合：最后一条边就是第一条边。
            angles[GLASS_SEGMENTS] = angles[0] + TWO_PI
            val radii = FloatArray(GLASS_RINGS + 1)
            radii[0] = 0.16f
            for (ring in 1 until GLASS_RINGS) {
                val t = ring / GLASS_RINGS.toFloat()
                radii[ring] = 0.16f + (GLASS_OUTER_RADIUS - 0.16f) * t *
                    (0.88f + random.nextFloat() * 0.24f)
            }
            radii[GLASS_RINGS] = GLASS_OUTER_RADIUS
            val shards = ArrayList<GlassShard>(GLASS_SEGMENTS * GLASS_RINGS)
            for (ring in 0 until GLASS_RINGS) {
                val inner = radii[ring]
                val outer = radii[ring + 1]
                for (segment in 0 until GLASS_SEGMENTS) {
                    val a0 = angles[segment]
                    val a1 = angles[segment + 1]
                    val path = Path().apply {
                        moveTo(cos(a0) * inner, sin(a0) * inner)
                        lineTo(cos(a1) * inner, sin(a1) * inner)
                        lineTo(cos(a1) * outer, sin(a1) * outer)
                        lineTo(cos(a0) * outer, sin(a0) * outer)
                        close()
                    }
                    val delay = (0.10f + 0.62f * (inner / GLASS_OUTER_RADIUS) +
                        random.nextFloat() * 0.12f).coerceIn(0f, 0.86f)
                    shards += GlassShard(path = path, delay = delay, angle = (a0 + a1) / 2f)
                }
            }
            return GlassField(shards = shards, angles = angles, radii = radii)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                onTap?.invoke()
            }
            return true
        }
    }

    private class GlassShard(val path: Path, val delay: Float, val angle: Float)

    private class GlassField(
        val shards: List<GlassShard>,
        val angles: FloatArray,
        val radii: FloatArray,
    )
}

/**
 * 随机样式抽取：均匀取一个，但等于 [lastPlayed] 时只从**其余**样式里重抽。
 *
 * 特意放在 object 外面（顶层纯函数）：好处是能注入种子做单测；而且单测里只要碰
 * [LockScreenTransitionOverlay] 这个 object 就会触发静态初始化（主线程 Handler / Looper），
 * 在纯 JVM 测试里直接抛 `ExceptionInInitializerError`。
 */
internal fun pickRandomTransitionStyle(
    styleCount: Int,
    lastPlayed: Int,
    random: Random = Random.Default,
): Int {
    if (styleCount <= 1) return 0
    val picked = random.nextInt(styleCount)
    if (picked != lastPlayed) return picked
    // 命中了上一次：在剩下的 styleCount-1 个里均匀挑一个（+1 跳过自己）。
    return (picked + 1 + random.nextInt(styleCount - 1)) % styleCount
}

private const val TWO_PI = 6.2831855f

/** 火焰火线的顶点数（越多边缘越碎，但每帧建 Path 越贵）。 */
private const val FIRE_SEGMENTS = 96

/** 火线半径 = 屏幕对角线一半 × 这个值；>1 保证播到 1 时四角也被烧到。 */
private const val FIRE_REACH = 1.28f

/** 火焰闪烁的一个"来回"用多少弧度（越大闪得越快）。 */
private const val FIRE_FLICKER_TURNS = 7f

/** 火线边缘的半径扰动幅度（±6%）。 */
private const val FIRE_EDGE_NOISE = 0.12f

/** 马赛克横排格子数（竖排按格子宽度推算）。 */
private const val MOSAIC_COLUMNS = 12

/** 一块格子在总进度里占的"等待窗口"：order × 这个值 = 它开始变黑的进度。 */
private const val MOSAIC_DELAY_SPAN = 0.72f

/** 单块变黑用的进度窗口。 */
private const val MOSAIC_FADE_WINDOW = 0.28f

/** 玻璃的扇区数。 */
private const val GLASS_SEGMENTS = 14

/** 玻璃的环带数（扇区 × 环带 = 碎片数）。 */
private const val GLASS_RINGS = 5

/** 玻璃最外环半径（相对屏幕对角线一半）；>1 才能盖住四角。 */
private const val GLASS_OUTER_RADIUS = 1.45f
