package com.slideindex.app.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.slideindex.app.diagnostic.EdgeDiag
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.ScreenOffAnimationStyles
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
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
 * 样式取值（与设置存储值一一对应，0–5 是历史值，不能再动）：
 * 0 四周收暗、1 自上而下扫描、2 上下合拢、3 百叶窗、4 圆窗收缩、5 电源键收拢、
 * 6 马赛克、7 火焰燃烧、8 玻璃碎裂、9 是"随机"哨兵值、10 烟花（新值接在随机后面，
 * 不改变旧的随机值 9）；设置页展示顺序见 `ScreenOffAnimationStyles.pickerOrder`。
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

    /** 烟花：底部中心升空 → 屏幕三分之二高度爆炸 → 火星与黑幕慢慢铺满全屏。 */
    const val STYLE_FIREWORKS = ScreenOffAnimationStyles.FIREWORKS

    /**
     * 「随机」：每次锁屏从具体样式里抽一个，并**避开上一次**播过的那个。
     *
     * 存这个值不需要新增设置键（样式本来就是同一个 preference），
     * 所以备份清单 / 键数快照都不受影响。
     * 值保持旧版本的 9；烟花新样式用 10，不占用这个哨兵值。
     */
    const val STYLE_RANDOM = ScreenOffAnimationStyles.RANDOM

    /** 具体样式的个数（不含 [STYLE_RANDOM]）；随机只从具体样式里抽。 */
    const val CONCRETE_STYLE_COUNT = ScreenOffAnimationStyles.STYLE_COUNT

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 上次真正播过的样式；只用于"随机别连着播同一个"，不落盘。 */
    private var lastPlayedStyle: Int = -1

    /** 埋点序号：每次 show 自增，跨事件关联同一次遮罩的 start/finish/cancel。 */
    private val diagSeq = java.util.concurrent.atomic.AtomicLong(0)

    /** 最近一次 show 的时间/时长：穿透注入靠它判断"别往锁屏动画里打点击"。 */
    @Volatile private var lastShowUptimeMs = 0L
    @Volatile private var lastShowDurationMs = 0L

    /**
     * 锁屏动画是否还在播（含收尾后 800ms 的保险余量）。
     *
     * 用"时间窗"而不是计数器：遮罩被系统摘掉/异常退出时不需要配对减一，不会永久卡住穿透。
     */
    fun isShowing(): Boolean {
        val last = lastShowUptimeMs
        if (last == 0L) return false
        return SystemClock.uptimeMillis() - last < lastShowDurationMs + 800L
    }

    fun show(
        context: Context,
        style: Int = STYLE_RADIAL,
        durationMs: Long = 2600L,
        source: String = "unknown",
        onFinished: () -> Unit,
    ) {
        // 谁触发的锁屏：栈帧直接回答"哪个动作、哪条路径"，不再靠时序猜。
        com.slideindex.app.diagnostic.EdgeDiag.logStack("lockAnim", "show src=$source")
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showInternal(context, style, durationMs, source, onFinished)
        } else {
            mainHandler.post { showInternal(context, style, durationMs, source, onFinished) }
        }
    }

    /**
     * 抽一个真正要播的样式：非随机的照原样播（越界值夹回可持久化范围），随机的抽一个并记住。
     *
     * 只在主线程调用（见 [show]），所以 [lastPlayedStyle] 不需要同步。
     */
    private fun resolvePlaybackStyle(requested: Int): Int {
        if (requested != STYLE_RANDOM) {
            return requested.coerceIn(0, ScreenOffAnimationStyles.MAX_PERSISTED)
        }
        val picked = pickRandomTransitionStyle(
            concreteStyles = ScreenOffAnimationStyles.concreteStyles,
            lastPlayed = lastPlayedStyle,
        )
        lastPlayedStyle = picked
        return picked
    }

    private fun showInternal(
        context: Context,
        requestedStyle: Int,
        requestedDurationMs: Long,
        source: String,
        onFinished: () -> Unit,
    ) {
        val style = resolvePlaybackStyle(requestedStyle)
        val durationMs = requestedDurationMs.coerceIn(1000L, 3000L)
        lastShowDurationMs = durationMs
        lastShowUptimeMs = SystemClock.uptimeMillis()
        val seq = diagSeq.incrementAndGet()
        val showStartMs = SystemClock.elapsedRealtime()
        // 双击触钮的第二下/多余一下会落在刚挂上的遮罩上：开头 300ms 内的 DOWN 不算"点按跳过"。
        val tapIgnoreUntilMs = SystemClock.uptimeMillis() + 300L
        val hostContext = runCatching { MessageOverlayHost.resolveHostContext(context) }
            .getOrNull() ?: context.applicationContext
        // scale 在请求时刻快照：中途改开发者选项不影响本次判读；直读全局设置，
        // 不依赖 ValueAnimator 进程内静态值的刷新时机（ROM 间不一致）。
        val animatorScale = runCatching {
            Settings.Global.getFloat(
                hostContext.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        fun diag(trigger: String, phase: String, touch: MotionEvent? = null) {
            // 触摸上下文：tap 是"遮罩收到 ACTION_DOWN"，没有坐标就分不清真点按和幽灵触摸。
            val touchInfo = touch?.let {
                " touch=x=${it.x.toInt()} y=${it.y.toInt()} " +
                    "raw=${it.rawX.toInt()},${it.rawY.toInt()} " +
                    "pc=${it.pointerCount} dev=${it.deviceId} src=${it.source} " +
                    "et=${it.eventTime} dt=${it.downTime}"
            } ?: ""
            EdgeDiag.log(
                "lockAnim",
                "seq=$seq trigger=$trigger phase=$phase " +
                    "elapsed=${SystemClock.elapsedRealtime() - showStartMs} " +
                    "requested=$requestedDurationMs resolved=$durationMs " +
                    "scale=$animatorScale style=$style src=$source$touchInfo",
            )
        }
        val windowManager = hostContext.getSystemService(WindowManager::class.java)
        if (windowManager == null) {
            diag("no-window-manager", "none")
            onFinished()
            return
        }

        var finished = false
        var started = false
        var animator: ValueAnimator? = null
        /** 抓屏那一帧：火焰/玻璃拿它"处理真实画面"，抓不到就回退到纯合成版。 */
        var screenBitmap: Bitmap? = null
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

        fun releaseContent() {
            val bitmap = screenBitmap ?: return
            screenBitmap = null
            if (!bitmap.isRecycled) bitmap.recycle()
        }

        fun finish(trigger: String, touch: MotionEvent? = null) {
            if (finished) return
            finished = true
            // 首到达者为准：finish 幂等；tap 引发的 cancel→end 二次进来会被上面挡掉，
            // 所以 trigger 不会被误记成 animator-end。
            diag(trigger, if (view.isPriming()) "priming" else "running", touch)
            animator?.cancel()
            view.endPriming()
            // 顺序不能反：先摘遮罩再锁屏，中间会露出亮着的界面（用户看到的"亮一下"）。
            // 先把锁屏发下去，遮罩留 500ms 再摘——那时屏幕已经灭了，摘掉也看不见。
            onFinished()
            mainHandler.postDelayed(
                {
                    attachment.detach()
                    releaseContent()
                },
                500L,
            )
        }

        fun start() {
            // 早退（含 priming 期 tap 之后 420ms 迟到的那次）不记样本，
            // 避免日志里出现 finish→start 的倒序假象。
            if (started || finished) return
            started = true
            diag("start", "running")
            view.endPriming()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                // 收尾要“稳稳落到全黑”，不能最后一帧还是半暗就被系统锁屏切走。
                // 加速曲线中段仍然快，但尾段减速；最后 15% 另有一层纯黑封口（见 onDraw）。
                interpolator = android.view.animation.AccelerateDecelerateInterpolator()
                addUpdateListener { view.setProgress(it.animatedValue as Float) }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        // 等最后一帧（progress=1，全黑）真的画出来，再发锁屏，避免"亮一下"。
                        view.postOnAnimation { finish("animator-end") }
                    }

                    override fun onAnimationCancel(animation: android.animation.Animator) {
                        // finish() 自己 cancel 也会走到这里；按 seq 与 finish 日志关联，不单独定性。
                        diag("animator-cancel", if (view.isPriming()) "priming" else "running")
                    }
                })
            }
            view.setProgress(0f)
            animator?.start()
        }

        view.onTap = { event ->
            val phase = if (view.isPriming()) "priming" else "running"
            when {
                // finish 之后再来的 DOWN：动画早就结束了，触摸还在往遮罩上打 —— 幽灵触摸的直接证据。
                finished -> diag("touch-after-finish", phase, event)
                // 双击触钮后 100~200ms 的那一下会落在刚挂上的遮罩上：开头 300ms 不算点按跳过。
                SystemClock.uptimeMillis() < tapIgnoreUntilMs -> diag("tap-ignored-early", phase, event)
                else -> finish("tap", event)
            }
        }

        val attached = attachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(windowManager),
            view,
            params,
        )
        if (!attached) {
            diag("attach-fail", "attach")
            onFinished()
            releaseContent()
            return
        }
        view.setProgress(0f)
        if (style == STYLE_FIRE || style == STYLE_GLASS) {
            // 动画要等"当前画面"到手再开播（开头的冲击闪光/火苗都在前 10%，不能白跑）。
            // 等帧期间窗口保持透明、什么都不画，最多等 [PRIME_WAIT_MS]；抓不到就回退纯合成版。
            view.beginPriming()
            mainHandler.postDelayed({ start() }, PRIME_WAIT_MS)
            val requested = SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                val bitmap = (outcome as? ScreenshotCaptureOutcome.Success)?.bitmap
                if (bitmap != null) {
                    if (!finished && view.isPriming()) {
                        screenBitmap = bitmap
                        view.setContentBitmap(bitmap)
                    } else if (!bitmap.isRecycled) {
                        // 已经超时/已经收尾：这一帧用不上，别留着占十几 MB。
                        bitmap.recycle()
                    }
                }
                start()
            }
            if (!requested) start()
        } else {
            start()
        }
    }

    /** 各种收暗样式的绘制。progress 从 0 到 1。 */
    private class LockScreenScrimView(context: Context, private val style: Int) : View(context) {

        var onTap: ((MotionEvent) -> Unit)? = null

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

        /** 烟花火星：只随进度走、按需构建，整场动画复用。 */
        private val fireworkSparks: List<FireworkSpark> by lazy { buildFireworkSparks() }

        /** 烟花爆炸后的黑幕：中心全黑、边缘透明，靠 canvas 缩放成当前爆炸半径。 */
        private val fireworkVeil: RadialGradient by lazy {
            RadialGradient(
                0f,
                0f,
                1f,
                intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, 0.9f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        /** 玻璃的裂缝与碎片（只在玻璃样式用到，按需构建）。 */
        private val glassField: GlassField by lazy { buildGlassField() }

        /** 抓屏那一帧；非 null 时火焰/玻璃处理的是**真实画面**，而不是纯色遮罩。 */
        private var contentBitmap: Bitmap? = null
        private val contentPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val contentDst = RectF()

        /**
         * 抓屏等帧期间的"空白期"：这几十到两百毫秒里什么都**不画**，屏幕保持原样。
         *
         * 为什么不铺压暗：截图会把我们自己这层窗一起拍进去，铺了压暗，抓到的画面就是暗的，
         * 动画一开播会明显"跳暗一下"。所以宁可让画面静默一小会儿。
         */
        private var priming = false

        /** 抓屏版玻璃的碎片（随尺寸重建）。 */
        private var contentShardWidth = 0
        private var contentShardHeight = 0
        private var contentShards: List<GlassPiece> = emptyList()

        fun setContentBitmap(bitmap: Bitmap?) {
            contentBitmap = bitmap
            invalidate()
        }

        fun beginPriming() {
            priming = true
            invalidate()
        }

        fun endPriming() {
            if (!priming) return
            priming = false
            invalidate()
        }

        fun isPriming(): Boolean = priming

        fun setProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            if (priming) {
                // 抓屏还没回来：这一帧什么都不画（窗口透明 = 画面保持原样），
                // 动画时间轴照常走，画面一到就直接从当前进度开始画。
                postInvalidateOnAnimation()
                return
            }
            when (style) {
                STYLE_SCAN_DOWN -> drawScanDown(canvas, w, h)
                STYLE_CURTAIN -> drawCurtain(canvas, w, h)
                STYLE_BLINDS -> drawBlinds(canvas, w, h)
                STYLE_CIRCLE_SHRINK -> drawCircleShrink(canvas, w, h)
                STYLE_POWER_BUTTON_REVEAL -> drawPowerButtonReveal(canvas, w, h)
                STYLE_MOSAIC -> drawMosaic(canvas, w, h)
                // 有抓屏帧就把"当前画面"烧掉/碎掉；没有（或没连无障碍）退回纯合成版。
                STYLE_FIRE -> if (contentBitmap != null) {
                    drawFireOnContent(canvas, w, h)
                } else {
                    drawFire(canvas, w, h)
                }
                STYLE_GLASS -> if (contentBitmap != null) {
                    drawGlassOnContent(canvas, w, h)
                } else {
                    drawGlass(canvas, w, h)
                }
                STYLE_FIREWORKS -> drawFireworks(canvas, w, h)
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
         * 火焰（有真实画面）：把**当前屏幕内容**从中心烧掉。
         *
         * 与纯合成版的区别：被烧掉的是你看到的界面本身。火线用多倍频噪声 + 向上偏置做出舌状，
         * 闪烁在 10 Hz 量级，火线外有烤焦带、贴着火线有上升的火星。
         */
        private fun drawFireOnContent(canvas: Canvas, w: Float, h: Float) {
            val bitmap = contentBitmap ?: return drawFire(canvas, w, h)
            contentDst.set(0f, 0f, w, h)
            canvas.drawBitmap(bitmap, null, contentDst, contentPaint)

            val cx = w / 2f
            val cy = h * 0.54f
            val maxRadius = hypot(w, h) / 2f
            val burn = (progress / 0.88f).coerceIn(0f, 1f)
            val eased = burn * burn * (3f - 2f * burn)
            val front = maxRadius * FIRE_REACH * eased
            if (front <= 2f) return
            val flicker = 0.76f + 0.24f * fireFlicker()

            // 1) 烤焦带：火线外一圈暗橙，别让"黑边"和画面硬碰硬。
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.blendMode = BlendMode.SRC_OVER
            paint.strokeWidth = w * 0.05f
            paint.color = Color.argb(
                (130f * (0.35f + 0.65f * flicker)).toInt().coerceIn(0, 255),
                26,
                10,
                2,
            )
            canvas.drawPath(flameBoundary(cx, cy, front * 1.03f, burn), paint)

            // 2) 烧毁区：这一片画面已经没了。
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            canvas.drawPath(flameBoundary(cx, cy, front, burn), paint)

            // 3) 火线：三层叠加，PLUS 混合出过曝的暖色芯。
            paint.style = Paint.Style.STROKE
            paint.blendMode = BlendMode.PLUS
            for (layer in FIRE_RIM_LAYERS) {
                paint.strokeWidth = w * layer.widthFraction
                paint.color = Color.argb(
                    (255f * layer.alpha * flicker).toInt().coerceIn(0, 255),
                    layer.red,
                    layer.green,
                    layer.blue,
                )
                canvas.drawPath(
                    flameBoundary(cx, cy, front * layer.radiusScale, burn),
                    paint,
                )
            }
            paint.blendMode = BlendMode.SRC_OVER
            paint.strokeCap = Paint.Cap.BUTT
            paint.strokeWidth = 0f

            // 4) 火星：贴着火线往上飘。
            drawFireEmbers(canvas, cx, cy, front, w, h)
            paint.style = Paint.Style.FILL
            paint.alpha = 255
        }

        /**
         * 10 Hz 量级的火焰闪烁：单正弦看起来像"呼吸"，三条不同频率叠起来才像"在烧"。
         */
        private fun fireFlicker(): Float =
            sin(progress * FIRE_FLICKER_A) * 0.58f +
                sin(progress * FIRE_FLICKER_B + 1.7f) * 0.30f +
                sin(progress * FIRE_FLICKER_C + 0.4f) * 0.12f

        /**
         * 火线边界：低频固定噪点 + 随进度滚动的高频波 + 向上偏置（上半圈扩得更快 → 火舌）。
         */
        private fun flameBoundary(cx: Float, cy: Float, radius: Float, burn: Float): Path {
            val time = progress * 42f
            val tongueBoost = 0.10f + 0.07f * burn
            val path = Path()
            for (i in 0 until FIRE_SEGMENTS) {
                val angle = i * (TWO_PI / FIRE_SEGMENTS)
                val low = flameNoise[i]
                val high = sin(angle * 5f + time) * 0.055f +
                    sin(angle * 11f - time * 1.6f) * 0.03f
                val up = (-sin(angle)).coerceAtLeast(0f)
                val tongue = 1f + up * tongueBoost +
                    up * up * sin(angle * 3f + time * 0.7f) * 0.06f
                val r = radius * tongue * (1f + low * 1.4f + high)
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return path
        }

        /** 火星：沿当前火线生成，生命周期内一边上升一边变暗。 */
        private fun drawFireEmbers(canvas: Canvas, cx: Float, cy: Float, front: Float, w: Float, h: Float) {
            paint.style = Paint.Style.FILL
            paint.blendMode = BlendMode.PLUS
            for (index in 0 until FIRE_EMBER_COUNT) {
                val seed = index * 131 + 17
                val spawnAt = 0.10f + (seed % 73) / 100f * 0.75f
                if (progress < spawnAt) continue
                val life = ((progress - spawnAt) / 0.38f).coerceIn(0f, 1f)
                if (life >= 1f) continue
                val angle = (seed % 628) / 100f
                val radius = front * (0.96f + (seed % 13) * 0.012f)
                val x = cx + cos(angle) * radius
                val y = cy + sin(angle) * radius - life * h * 0.09f
                val size = w * 0.0045f * (1f - life * 0.5f)
                paint.color = Color.argb(
                    (200f * (1f - life)).toInt().coerceIn(0, 255),
                    255,
                    150 + seed % 90,
                    60,
                )
                canvas.drawCircle(x, y, size, paint)
            }
            paint.blendMode = BlendMode.SRC_OVER
        }

        /**
         * 烟花：火箭从屏幕底部中心升空，到达自底部起 2/3 屏高（距顶部 1/3）时炸开。
         * 爆炸后的火星向外铺开，同时由爆点向外扩一层黑色夜幕，慢慢盖满全屏；
         * 最后 [drawSeal] 封口，保证任意样式最后一帧都是全黑。
         */
        private fun drawFireworks(canvas: Canvas, w: Float, h: Float) {
            val cx = w / 2f
            val burstY = h * FIREWORK_BURST_Y_FROM_TOP
            if (progress < FIREWORK_LAUNCH_END) {
                drawFireworkRocket(canvas, w, h, cx, burstY)
                return
            }
            val burstT = ((progress - FIREWORK_LAUNCH_END) /
                (FIREWORK_SPARK_END - FIREWORK_LAUNCH_END)).coerceIn(0f, 1f)
            drawFireworkVeil(canvas, w, h, cx, burstY)
            drawFireworkFlash(canvas, w, h, cx, burstY, burstT)
            drawFireworkSparks(canvas, w, h, cx, burstY, burstT)
        }

        /** 升空阶段：底部中心的一束亮头 + 尾焰，向上加速到爆炸点。 */
        private fun drawFireworkRocket(canvas: Canvas, w: Float, h: Float, cx: Float, burstY: Float) {
            val launch = (progress / FIREWORK_LAUNCH_END).coerceIn(0f, 1f)
            // 越接近爆炸越快，像真的火箭；ValueAnimator 本身还会再做一次缓动。
            val rise = launch * launch
            val headY = h - (h - burstY) * rise
            val sway = sin(launch * 13f) * w * 0.006f * (1f - launch)
            val headX = cx + sway
            val tailY = (headY + h * FIREWORK_ROCKET_TRAIL_FRACTION).coerceAtMost(h)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.blendMode = BlendMode.PLUS
            paint.strokeWidth = w * 0.013f
            paint.color = Color.argb(64, 255, 136, 42)
            canvas.drawLine(headX, headY, headX, tailY, paint)
            paint.strokeWidth = w * 0.0045f
            paint.color = Color.argb(214, 255, 210, 122)
            canvas.drawLine(headX, headY, headX, tailY, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(150, 255, 232, 160)
            canvas.drawCircle(headX, headY, w * 0.011f, paint)
            paint.color = Color.rgb(255, 248, 226)
            canvas.drawCircle(headX, headY, w * 0.0055f, paint)
            // 尾焰碎火：沿着尾焰周期性地往下掉。
            for (index in 0 until FIREWORK_ROCKET_SPARK_COUNT) {
                val seed = index * 131 + 7
                val fall = (launch * 2.8f + (seed % 97) / 97f) % 1f
                val sx = headX + (seed % 31 - 15) / 15f * w * 0.007f
                val sy = (headY + (tailY - headY) * fall).coerceAtMost(h)
                val alpha = (170f * (1f - fall) * (0.25f + 0.75f * launch))
                    .toInt().coerceIn(0, 255)
                paint.color = Color.argb(alpha, 255, 184, 86)
                canvas.drawCircle(sx, sy, w * 0.0016f, paint)
            }
            paint.blendMode = BlendMode.SRC_OVER
            paint.strokeCap = Paint.Cap.BUTT
            paint.style = Paint.Style.FILL
            paint.alpha = 255
        }

        /** 爆炸后自爆点向外铺开的黑色夜幕（"慢慢铺满全屏"）。 */
        private fun drawFireworkVeil(canvas: Canvas, w: Float, h: Float, cx: Float, cy: Float) {
            val veilT = ((progress - FIREWORK_LAUNCH_END) /
                (FIREWORK_VEIL_END - FIREWORK_LAUNCH_END)).coerceIn(0f, 1f)
            if (veilT <= 0f) return
            val eased = veilT * veilT * (3f - 2f * veilT)
            val reach = hypot(cx, h - cy) * FIREWORK_REACH
            val radius = reach * eased
            if (radius <= 0.5f) return
            paint.shader = fireworkVeil
            paint.style = Paint.Style.FILL
            paint.alpha = 255
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(radius, radius)
            canvas.drawCircle(0f, 0f, 1f, paint)
            canvas.restore()
            paint.shader = null
            // 黑幕外沿的一圈暖色冲击波：让"铺满"的方向更明确。
            if (veilT < 1f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w * 0.0035f
                paint.blendMode = BlendMode.PLUS
                paint.color = Color.argb(
                    (86f * (1f - veilT)).toInt().coerceIn(0, 255),
                    255,
                    180,
                    96,
                )
                canvas.drawCircle(cx, cy, radius, paint)
                paint.blendMode = BlendMode.SRC_OVER
                paint.style = Paint.Style.FILL
            }
            paint.alpha = 255
        }

        /** 爆炸瞬间的中心闪光。 */
        private fun drawFireworkFlash(
            canvas: Canvas,
            w: Float,
            h: Float,
            cx: Float,
            cy: Float,
            burstT: Float,
        ) {
            val flashT = (burstT / FIREWORK_FLASH_FRACTION).coerceIn(0f, 1f)
            if (flashT >= 1f) return
            val fade = 1f - flashT
            val scale = w * (0.04f + 0.13f * flashT)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.blendMode = BlendMode.PLUS
            paint.color = Color.argb((70f * fade).toInt().coerceIn(0, 255), 255, 110, 36)
            canvas.drawCircle(cx, cy, scale * 2.4f, paint)
            paint.color = Color.argb((170f * fade).toInt().coerceIn(0, 255), 255, 190, 92)
            canvas.drawCircle(cx, cy, scale, paint)
            paint.color = Color.argb((255f * fade).toInt().coerceIn(0, 255), 255, 248, 225)
            canvas.drawCircle(cx, cy, w * (0.011f + 0.010f * flashT), paint)
            paint.blendMode = BlendMode.SRC_OVER
            paint.alpha = 255
        }

        /** 烟花花瓣/内圈/余烬：加法混合，拖尾向爆点方向回看一小段，逐渐变暗。 */
        private fun drawFireworkSparks(
            canvas: Canvas,
            w: Float,
            h: Float,
            cx: Float,
            cy: Float,
            burstT: Float,
        ) {
            if (burstT <= 0f) return
            val reach = hypot(cx, h - cy) * FIREWORK_REACH
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.blendMode = BlendMode.PLUS
            paint.strokeCap = Paint.Cap.ROUND
            for (spark in fireworkSparks) {
                val local = ((burstT - spark.delay) / (1f - spark.delay)).coerceIn(0f, 1f)
                if (local <= 0f || local >= 1f) continue
                val spread = local * (2f - local)
                val previousLocal = (local - 0.06f).coerceAtLeast(0f)
                val previousSpread = previousLocal * (2f - previousLocal)
                val twinkle = 0.78f + 0.22f * sin(local * spark.twinkleSpeed + spark.twinklePhase)
                val alpha = ((1f - local) * twinkle * 255f).toInt().coerceIn(0, 255)
                if (alpha <= 0) continue
                val radius = reach * spark.reachFraction * spread
                val previousRadius = reach * spark.reachFraction * previousSpread
                val gravity = spark.gravity * h * local * local
                val previousGravity = spark.gravity * h * previousLocal * previousLocal
                val x = cx + spark.dx * radius
                val y = cy + spark.dy * radius + gravity
                val previousX = cx + spark.dx * previousRadius
                val previousY = cy + spark.dy * previousRadius + previousGravity
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w * spark.widthFactor * (0.55f + 0.45f * (1f - local))
                paint.color = Color.argb(
                    (alpha * 0.68f).toInt().coerceIn(0, 255),
                    spark.red,
                    spark.green,
                    spark.blue,
                )
                canvas.drawLine(previousX, previousY, x, y, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(alpha, spark.red, spark.green, spark.blue)
                canvas.drawCircle(x, y, w * spark.sizeFactor * (1f - local * 0.5f), paint)
            }
            paint.blendMode = BlendMode.SRC_OVER
            paint.strokeCap = Paint.Cap.BUTT
            paint.style = Paint.Style.FILL
            paint.alpha = 255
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

        /**
         * 玻璃（有真实画面）：把**当前屏幕内容**切成一堆不规则碎片，裂开后飞散。
         *
         * 碎片带的是真实画面（`clipPath` + `drawBitmap`），所以"碎掉的是你的屏幕"；
         * 缝隙里的黑随碎片飞散加深，最后整屏变黑。
         */
        private fun drawGlassOnContent(canvas: Canvas, w: Float, h: Float) {
            val bitmap = contentBitmap ?: return drawGlass(canvas, w, h)
            ensureContentShards(w, h)
            val impactX = w * GLASS_IMPACT_X_FRACTION
            val impactY = h * GLASS_IMPACT_Y_FRACTION
            val crackT = (progress / 0.12f).coerceIn(0f, 1f)
            val shardT = ((progress - 0.12f) / 0.88f).coerceIn(0f, 1f)

            // 0) 冲击闪光放在最后画：碎片会整块盖住底下的东西，画早了就看不见。
            val flash = (1f - progress / 0.09f).coerceIn(0f, 1f)

            // 1) 底：碎片飞走后露出的黑；同时保证最后一帧本来就是黑的。
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            paint.alpha = (255f * (shardT / 0.62f).coerceAtMost(1f)).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.alpha = 255

            // 2) 裂缝：先亮线炸开，碎片一动就淡出。
            if (crackT > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w * 0.0018f
                paint.color = Color.argb(
                    (190f * crackT * (1f - shardT * 1.15f)).toInt().coerceIn(0, 255),
                    255,
                    255,
                    255,
                )
                for (piece in contentShards) {
                    canvas.drawPath(piece.path, paint)
                }
            }

            // 3) 碎片：各自平移/旋转，带真画面；越往后越暗，最后融进黑里。
            contentDst.set(0f, 0f, w, h)
            for (piece in contentShards) {
                val local = ((shardT - piece.delay) / (1f - piece.delay)).coerceIn(0f, 1f)
                val motion = local * local * (3f - 2f * local)
                val dx = piece.driftX * motion
                val dy = piece.driftY * motion + h * 0.05f * motion * motion
                val rotation = piece.rotation * motion
                canvas.save()
                canvas.translate(dx, dy)
                canvas.rotate(rotation, piece.centerX, piece.centerY)
                canvas.clipPath(piece.path)
                contentPaint.alpha = (255f * (1f - local)).toInt().coerceIn(0, 255)
                canvas.drawBitmap(bitmap, null, contentDst, contentPaint)
                canvas.restore()
                contentPaint.alpha = 255
                if (local > 0f) {
                    // 玻璃厚边：亮线，越飞越淡。
                    canvas.save()
                    canvas.translate(dx, dy)
                    canvas.rotate(rotation, piece.centerX, piece.centerY)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = w * 0.0022f
                    paint.color = Color.argb(
                        (150f * (1f - local)).toInt().coerceIn(0, 255),
                        255,
                        252,
                        245,
                    )
                    canvas.drawPath(piece.path, paint)
                    canvas.restore()
                }
            }
            // 4) 冲击闪光（前 9% ≈ 0.2 秒）：画在碎片之上，才不会被整块画面盖掉。
            if (flash > 0f) {
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(
                    impactX,
                    impactY,
                    w * 0.55f,
                    intArrayOf(
                        Color.argb((210f * flash).toInt().coerceIn(0, 255), 255, 255, 255),
                        Color.argb((70f * flash).toInt().coerceIn(0, 255), 200, 225, 255),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(impactX, impactY, w * 0.55f, paint)
                paint.shader = null
            }
            paint.style = Paint.Style.FILL
            paint.strokeWidth = 0f
        }

        private fun ensureContentShards(w: Float, h: Float) {
            val width = w.toInt()
            val height = h.toInt()
            if (contentShards.isNotEmpty() &&
                width == contentShardWidth &&
                height == contentShardHeight
            ) {
                return
            }
            contentShardWidth = width
            contentShardHeight = height
            contentShards = buildContentShards(w, h)
        }

        /**
         * 不规则碎片：扇区角度带抖动，每条环带的半径**按角度各自抖动**，
         * 所以缝隙不会连成规整的同心圆 / 放射线（那正是"饼图感"的来源）。
         */
        private fun buildContentShards(w: Float, h: Float): List<GlassPiece> {
            val random = Random(0x5EED + w.toInt() + h.toInt() * 31)
            val impactX = w * GLASS_IMPACT_X_FRACTION
            val impactY = h * GLASS_IMPACT_Y_FRACTION
            val maxRadius = max(hypot(impactX, impactY), hypot(w - impactX, h - impactY)) * 1.12f
            val sectors = GLASS_CONTENT_SECTORS
            val ringRatios = GLASS_CONTENT_RING_RATIOS
            val rings = ringRatios.size
            val angles = FloatArray(sectors + 1)
            for (index in 0..sectors) {
                angles[index] = index * (TWO_PI / sectors) +
                    if (index == 0 || index == sectors) 0f else (random.nextFloat() - 0.5f) * 0.42f
            }
            angles[sectors] = angles[0] + TWO_PI
            val radii = Array(rings) { ring ->
                FloatArray(sectors + 1) { index ->
                    maxRadius * ringRatios[ring] * (0.86f + random.nextFloat() * 0.26f)
                }
            }
            for (ring in 0 until rings) {
                radii[ring][sectors] = radii[ring][0]
            }

            fun vertexX(ring: Int, index: Int): Float =
                impactX + cos(angles[index]) * radii[ring][index]

            fun vertexY(ring: Int, index: Int): Float =
                impactY + sin(angles[index]) * radii[ring][index]

            val pieces = ArrayList<GlassPiece>(sectors * rings + 1)

            // 冲击点：中心一小块（多边形，不是外圈那种环带）
            run {
                val path = Path()
                for (index in 0..sectors) {
                    val x = vertexX(0, index)
                    val y = vertexY(0, index)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                pieces += GlassPiece(
                    path = path,
                    centerX = impactX,
                    centerY = impactY,
                    delay = 0.04f,
                    driftX = (random.nextFloat() - 0.5f) * w * 0.02f,
                    driftY = (random.nextFloat() - 0.5f) * h * 0.02f,
                    rotation = (random.nextFloat() - 0.5f) * 10f,
                )
            }

            for (ring in 0 until rings - 1) {
                for (sector in 0 until sectors) {
                    val ax = vertexX(ring, sector)
                    val ay = vertexY(ring, sector)
                    val bx = vertexX(ring, sector + 1)
                    val by = vertexY(ring, sector + 1)
                    val cx = vertexX(ring + 1, sector + 1)
                    val cy = vertexY(ring + 1, sector + 1)
                    val dx = vertexX(ring + 1, sector)
                    val dy = vertexY(ring + 1, sector)
                    val path = Path().apply {
                        moveTo(ax, ay)
                        lineTo(bx, by)
                        lineTo(cx, cy)
                        lineTo(dx, dy)
                        close()
                    }
                    val midAngle = (angles[sector] + angles[sector + 1]) / 2f
                    val push = maxRadius * (0.03f + random.nextFloat() * 0.06f)
                    pieces += GlassPiece(
                        path = path,
                        centerX = (ax + bx + cx + dx) / 4f,
                        centerY = (ay + by + cy + dy) / 4f,
                        delay = (0.06f + 0.42f * ringRatios[ring] + random.nextFloat() * 0.16f)
                            .coerceAtMost(0.9f),
                        driftX = cos(midAngle) * push,
                        driftY = sin(midAngle) * push,
                        rotation = (random.nextFloat() - 0.5f) * 16f,
                    )
                }
            }
            return pieces
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                onTap?.invoke(event)
            }
            return true
        }
    }

    private class GlassShard(val path: Path, val delay: Float, val angle: Float)

    /** 抓屏版玻璃的一块碎片：带真实画面，到 [delay] 之后开始平移/旋转。 */
    private class GlassPiece(
        val path: Path,
        val centerX: Float,
        val centerY: Float,
        val delay: Float,
        val driftX: Float,
        val driftY: Float,
        val rotation: Float,
    )

    private class GlassField(
        val shards: List<GlassShard>,
        val angles: FloatArray,
        val radii: FloatArray,
    )
}

/**
 * 随机样式抽取：排除 [lastPlayed] 后，从 [concreteStyles] 中均匀抽取。
 *
 * 特意放在 object 外面（顶层纯函数）：好处是能注入种子做单测；而且单测里只要碰
 * [LockScreenTransitionOverlay] 这个 object 就会触发静态初始化（主线程 Handler / Looper），
 * 在纯 JVM 测试里直接抛 `ExceptionInInitializerError`。
 *
 * 不能按 0..count-1 连续编号抽：随机哨兵 9 不是具体样式，烟花是 10，具体样式集合不连续。
 */
internal fun pickRandomTransitionStyle(
    concreteStyles: List<Int>,
    lastPlayed: Int,
    random: Random = Random.Default,
): Int {
    if (concreteStyles.isEmpty()) return 0
    if (concreteStyles.size == 1) return concreteStyles[0]
    val previousIndex = concreteStyles.indexOf(lastPlayed)
    if (previousIndex < 0) return concreteStyles[random.nextInt(concreteStyles.size)]
    val index = random.nextInt(concreteStyles.size - 1)
    return concreteStyles[if (index < previousIndex) index else index + 1]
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

/** 抓屏最多等这么久；超时就用纯合成版，别让锁屏卡住。 */
private const val PRIME_WAIT_MS = 420L

/** 火焰闪烁的三个频率（弧度/整场动画）；折算约 10–17 Hz，肉眼才像"在烧"。 */
private const val FIRE_FLICKER_A = 163f
private const val FIRE_FLICKER_B = 271f
private const val FIRE_FLICKER_C = 97f

/** 火星数量。 */
private const val FIRE_EMBER_COUNT = 34

/** 抓屏版玻璃的扇区数。 */
private const val GLASS_CONTENT_SECTORS = 11

/** 玻璃冲击点位置（相对屏幕宽高）：略偏上，像被边框/手指砸中。 */
private const val GLASS_IMPACT_X_FRACTION = 0.52f
private const val GLASS_IMPACT_Y_FRACTION = 0.40f

/** 抓屏版玻璃的环带半径比例（第一项是冲击点中心那块的内边界）。 */
private val GLASS_CONTENT_RING_RATIOS = floatArrayOf(0.16f, 0.42f, 0.72f, 1f)

/** 火线的一层：外圈暗红 → 中圈橙 → 内圈黄白，PLUS 叠出过曝的芯。 */
private class FireRimLayer(
    val radiusScale: Float,
    val widthFraction: Float,
    val alpha: Float,
    val red: Int,
    val green: Int,
    val blue: Int,
)

private val FIRE_RIM_LAYERS = arrayOf(
    FireRimLayer(1.055f, 0.030f, 0.42f, 255, 70, 10),
    FireRimLayer(1.020f, 0.018f, 0.72f, 255, 130, 30),
    FireRimLayer(0.996f, 0.010f, 0.95f, 255, 225, 150),
)

/** 烟花爆炸点：屏幕自底部起 2/3 高，即距顶部 1/3。 */
private const val FIREWORK_BURST_Y_FROM_TOP = 1f / 3f

/** 升空阶段占整场动画进度的比例。 */
private const val FIREWORK_LAUNCH_END = 0.30f

/** 火星完全结束的进度（之后只剩黑幕与封口）。 */
private const val FIREWORK_SPARK_END = 0.92f

/** 黑幕铺满全屏的进度（之后由 drawSeal 完成最终全黑）。 */
private const val FIREWORK_VEIL_END = 0.90f

/** 爆炸闪光占绽放段的时长比例。 */
private const val FIREWORK_FLASH_FRACTION = 0.18f

/** 爆炸点到最远屏幕角的距离再放大一点，保证火星与黑幕越过四角。 */
private const val FIREWORK_REACH = 1.15f

/** 火箭尾焰长度（屏幕高度的比例）。 */
private const val FIREWORK_ROCKET_TRAIL_FRACTION = 0.16f

/** 火箭尾焰上的碎火数量。 */
private const val FIREWORK_ROCKET_SPARK_COUNT = 6

/** 主爆炸花瓣数 / 内圈火星数 / 余烬数。 */
private const val FIREWORK_MAIN_RAYS = 40
private const val FIREWORK_INNER_RAYS = 26
private const val FIREWORK_EMBERS = 26

/** 一束烟花火星：归一化的方向/速度/颜色，只随进度变形。 */
private class FireworkSpark(
    val dx: Float,
    val dy: Float,
    val reachFraction: Float,
    val delay: Float,
    val widthFactor: Float,
    val sizeFactor: Float,
    val gravity: Float,
    val red: Int,
    val green: Int,
    val blue: Int,
    val twinklePhase: Float,
    val twinkleSpeed: Float,
)

private fun buildFireworkSparks(): List<FireworkSpark> {
    val random = Random(0x5F1E2)
    val sparks = ArrayList<FireworkSpark>(
        FIREWORK_MAIN_RAYS + FIREWORK_INNER_RAYS + FIREWORK_EMBERS,
    )
    val outerColors = intArrayOf(
        Color.rgb(255, 244, 214),
        Color.rgb(255, 214, 112),
        Color.rgb(255, 181, 78),
        Color.rgb(255, 232, 170),
    )
    val innerColors = intArrayOf(
        Color.rgb(112, 224, 255),
        Color.rgb(164, 136, 255),
        Color.rgb(255, 130, 190),
        Color.rgb(120, 255, 214),
        Color.rgb(255, 225, 120),
    )
    val emberColors = intArrayOf(
        Color.rgb(255, 250, 236),
        Color.rgb(255, 196, 102),
        Color.rgb(255, 144, 118),
    )
    fun addRay(
        angle: Float,
        reachFraction: Float,
        delay: Float,
        widthFactor: Float,
        sizeFactor: Float,
        gravity: Float,
        colors: IntArray,
        twinkleSpeed: Float,
    ) {
        val color = colors[random.nextInt(colors.size)]
        sparks += FireworkSpark(
            dx = cos(angle),
            dy = sin(angle),
            reachFraction = reachFraction,
            delay = delay,
            widthFactor = widthFactor,
            sizeFactor = sizeFactor,
            gravity = gravity,
            red = Color.red(color),
            green = Color.green(color),
            blue = Color.blue(color),
            twinklePhase = random.nextFloat() * TWO_PI,
            twinkleSpeed = twinkleSpeed,
        )
    }
    for (index in 0 until FIREWORK_MAIN_RAYS) {
        val angle = index * (TWO_PI / FIREWORK_MAIN_RAYS) +
            (random.nextFloat() - 0.5f) * 0.08f
        val longRay = index % 2 == 0
        addRay(
            angle = angle,
            reachFraction = if (longRay) {
                0.88f + random.nextFloat() * 0.16f
            } else {
                0.66f + random.nextFloat() * 0.12f
            },
            delay = random.nextFloat() * 0.04f,
            widthFactor = 0.0046f + random.nextFloat() * 0.0012f,
            sizeFactor = 0.0052f + random.nextFloat() * 0.0016f,
            gravity = 0.06f + random.nextFloat() * 0.14f,
            colors = outerColors,
            twinkleSpeed = 28f + random.nextFloat() * 14f,
        )
    }
    for (index in 0 until FIREWORK_INNER_RAYS) {
        val angle = (index + 0.5f) * (TWO_PI / FIREWORK_INNER_RAYS) +
            (random.nextFloat() - 0.5f) * 0.14f
        addRay(
            angle = angle,
            reachFraction = 0.34f + random.nextFloat() * 0.28f,
            delay = 0.03f + random.nextFloat() * 0.08f,
            widthFactor = 0.0032f + random.nextFloat() * 0.0010f,
            sizeFactor = 0.0040f + random.nextFloat() * 0.0014f,
            gravity = 0.05f + random.nextFloat() * 0.12f,
            colors = innerColors,
            twinkleSpeed = 32f + random.nextFloat() * 16f,
        )
    }
    for (index in 0 until FIREWORK_EMBERS) {
        addRay(
            angle = random.nextFloat() * TWO_PI,
            reachFraction = 0.46f + random.nextFloat() * 0.60f,
            delay = 0.08f + random.nextFloat() * 0.18f,
            widthFactor = 0.0022f + random.nextFloat() * 0.0012f,
            sizeFactor = 0.0028f + random.nextFloat() * 0.0012f,
            gravity = 0.20f + random.nextFloat() * 0.24f,
            colors = emberColors,
            twinkleSpeed = 42f + random.nextFloat() * 22f,
        )
    }
    return sparks
}
