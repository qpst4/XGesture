package com.slideindex.app.duallauncher

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import com.slideindex.app.MainActivity
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.overlay.GlobalOverlayDismissHelper
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.WindowAttachment
import com.slideindex.app.overlay.overlayHostContext
import com.slideindex.app.overlay.panels.PanelFloatBallHooks
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.navigation.AppNavKey
import com.slideindex.app.ui.navigation.AppNavRouteCodec
import com.slideindex.app.util.PermissionHelper
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 双环齿轮启动器悬浮窗（受 Cockpit Hangar 启发的 Clean-Room 实现）。
 *
 * - 双同心圆环（外环 + 内环）独立极角拖动旋转 + 惯性 Fling + 最近槽位吸附回弹；
 * - 每跨过一格触发一次干脆的触感反馈；
 * - 严格复用单窗口（常规关闭切 `View.GONE`），遵守 Z-order 规范（AGENTS.md §九）。
 */
object DualRingOverlayWindow {
    private const val TAG = "DualRingOverlay"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val attachment = WindowAttachment(TAG)

    private var ringView: DualRingOverlayView? = null
    private var windowManager: WindowManager? = null
    private var windowLayoutParams: WindowManager.LayoutParams? = null
    private var screenOffUnregister: (() -> Unit)? = null
    private var externalTrackingActive = false

    val isShowing: Boolean get() = ringView?.visibility == View.VISIBLE

    fun show(
        context: Context,
        settings: AppSettings,
        anchorFromLeft: Boolean = false,
        externalTracking: Boolean = false,
        initialRawX: Float = Float.NaN,
        initialRawY: Float = Float.NaN,
        inwardDirX: Float = if (anchorFromLeft) 1f else -1f,
        inwardDirY: Float = 0f,
        rotationByVertical: Boolean = true,
        executeAction: (GestureAction) -> Unit,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            var ok = false
            val latch = java.util.concurrent.CountDownLatch(1)
            mainHandler.post {
                ok = show(
                    context = context,
                    settings = settings,
                    anchorFromLeft = anchorFromLeft,
                    externalTracking = externalTracking,
                    initialRawX = initialRawX,
                    initialRawY = initialRawY,
                    inwardDirX = inwardDirX,
                    inwardDirY = inwardDirY,
                    rotationByVertical = rotationByVertical,
                    executeAction = executeAction,
                )
                latch.countDown()
            }
            runCatching { latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
            return ok
        }
        if (!PermissionHelper.isAccessibilityServiceEnabledForOverlays(context)) {
            Log.w(TAG, "show: accessibility service not enabled")
            return false
        }
        val host = overlayHostContext() ?: return false
        val config = DualRingLauncherStore.read(host)
        val view = ensureView(host) ?: return false
        applyWindowFlags(view, externalTracking)
        externalTrackingActive = externalTracking
        view.configure(
            config = config,
            anchorFromLeft = anchorFromLeft,
            hapticEnabled = settings.hapticEnabled,
            externalTracking = externalTracking,
            initialRawX = initialRawX,
            initialRawY = initialRawY,
            inwardDirX = inwardDirX,
            inwardDirY = inwardDirY,
            rotationByVertical = rotationByVertical,
            onActionSelected = { slot ->
                dismiss()
                val action = GestureAction.from(
                    GestureActionType.fromId(slot.actionTypeId),
                    slot.actionPayload,
                )
                executeAction(action)
            },
            onOpenSettings = {
                dismiss()
                openSettings(host)
            },
            onDismiss = { dismiss() },
        )
        view.visibility = View.VISIBLE
        screenOffUnregister?.invoke()
        screenOffUnregister = PanelRuntimeHooks.registerScreenOffDismiss?.invoke(host) { dismiss() }
        PanelRuntimeHooks.onContentPanelShown?.invoke()
        PanelFloatBallHooks.scheduleChromeAbovePanels?.invoke(200L)
        if (externalTracking) {
            view.updateExternalPointer(initialRawX, initialRawY)
        } else {
            view.requestFocus()
        }
        return true
    }

    fun updatePointer(rawX: Float, rawY: Float) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updatePointer(rawX, rawY) }
            return
        }
        if (!externalTrackingActive) return
        ringView?.updateExternalPointer(rawX, rawY)
    }

    fun confirmSelection(rawX: Float, rawY: Float, cancelled: Boolean = false) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { confirmSelection(rawX, rawY, cancelled) }
            return
        }
        if (!externalTrackingActive) return
        val view = ringView ?: return
        if (view.visibility != View.VISIBLE) return
        externalTrackingActive = false
        if (cancelled) {
            view.releaseExternalPointer(rawX, rawY, cancelled = true)
        } else {
            view.updateExternalPointer(rawX, rawY)
            view.releaseExternalPointer(rawX, rawY, cancelled = false)
        }
    }

    fun onGestureSessionEnd() {
        if (externalTrackingActive) dismiss()
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        externalTrackingActive = false
        val view = ringView ?: return
        if (view.visibility != View.VISIBLE) return
        view.cancelAnimations()
        view.visibility = View.GONE
        screenOffUnregister?.invoke()
        screenOffUnregister = null
        PanelRuntimeHooks.onContentPanelHidden?.invoke()
    }

    fun destroy() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { destroy() }
            return
        }
        screenOffUnregister?.invoke()
        screenOffUnregister = null
        ringView?.cancelAnimations()
        externalTrackingActive = false
        ringView = null
        windowManager = null
        windowLayoutParams = null
        attachment.detach(immediate = true)
    }

    private fun ensureView(host: Context): DualRingOverlayView? {
        val existing = ringView
        if (existing != null) {
            if (existing.context === host) return existing
            destroy()
        }
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return null
        val view = DualRingOverlayView(host).apply {
            visibility = View.GONE
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.contentPanelWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = TAG
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (!attachment.attach(WindowAttachment.fromWindowManager(wm), view, lp)) {
            return null
        }
        windowManager = wm
        windowLayoutParams = lp
        ringView = view
        return view
    }

    private fun applyWindowFlags(view: View, externalTracking: Boolean) {
        val wm = windowManager ?: return
        val lp = windowLayoutParams ?: return
        val externalFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val flags = if (externalTracking) {
            // 持续触发期间由无障碍侧持续派发移动/抬起事件；窗口若仍可触摸会抢走手势，
            // 而且会走普通面板的 onTouchEvent，导致松手误判。
            lp.flags or externalFlags
        } else {
            lp.flags and externalFlags.inv()
        }
        if (flags != lp.flags) {
            lp.flags = flags
            runCatching { wm.updateViewLayout(view, lp) }
        }
    }

    private fun openSettings(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(
                MainActivity.EXTRA_NAV_ROUTE,
                MainActivity.NAV_ROUTE_APP_NAV_KEY_PREFIX +
                    AppNavRouteCodec.encode(AppNavKey.DualRingLauncherSettings),
            )
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w(TAG, "openSettings failed", it) }
    }
}

@SuppressLint("ViewConstructor")
private class DualRingOverlayView(context: Context) : View(context) {
    private var config: DualRingConfig = DualRingConfig()
    private var anchorFromLeft: Boolean = false
    private var hapticEnabled: Boolean = true
    private var externalTracking: Boolean = false
    private var inwardDirX: Float = 1f
    private var inwardDirY: Float = 0f
    private var rotationByVertical: Boolean = true
    private var externalStartX: Float = 0f
    private var externalStartY: Float = 0f
    private var lastExternalCross: Float = Float.NaN
    private var onActionSelected: ((DualRingSlot) -> Unit)? = null
    private var onOpenSettings: (() -> Unit)? = null
    private var onDismiss: (() -> Unit)? = null

    private var outerRotDeg = 0f
    private var innerRotDeg = 0f
    private var activeRing = 0 // 0=none, 1=outer, 2=inner
    private var lastOuterFocus = -1
    private var lastInnerFocus = -1
    private var prevTouchAngleDeg = 0f
    private var downX = 0f
    private var downY = 0f
    private var movedBeyondSlop = false
    private var velocityTracker: VelocityTracker? = null
    private var snapAnimator: ValueAnimator? = null

    private val ringPath = Path()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x7A000000 }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF2563EB.toInt()
    }
    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFE0F2FE.toInt()
    }

    private fun centerAndRadiiFor(
        viewWidth: Int,
        viewHeight: Int,
    ): Triple<Float, Float, Pair<Float, Float>> {
        val scale = DualRingGeometry.unitScaleForContext(context, config.dpiIndependent)
        val cx = viewWidth / 2f
        val cy = viewHeight / 2f
        val outerR = (132f * scale).coerceAtMost(minOf(viewWidth, viewHeight) * 0.42f)
        val innerR = outerR * 0.62f
        return Triple(cx, cy, outerR to innerR)
    }

    private fun centerAndRadii(): Triple<Float, Float, Pair<Float, Float>> =
        centerAndRadiiFor(width, height)

    private fun reticleAngleDeg(): Float = if (anchorFromLeft) 0f else 180f

    fun configure(
        config: DualRingConfig,
        anchorFromLeft: Boolean,
        hapticEnabled: Boolean,
        externalTracking: Boolean,
        initialRawX: Float,
        initialRawY: Float,
        inwardDirX: Float,
        inwardDirY: Float,
        rotationByVertical: Boolean,
        onActionSelected: (DualRingSlot) -> Unit,
        onOpenSettings: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        this.config = config
        this.anchorFromLeft = anchorFromLeft
        this.hapticEnabled = hapticEnabled
        this.externalTracking = externalTracking
        this.inwardDirX = inwardDirX
        this.inwardDirY = inwardDirY
        this.rotationByVertical = rotationByVertical
        this.externalStartX = initialRawX
        this.externalStartY = initialRawY
        this.onActionSelected = onActionSelected
        this.onOpenSettings = onOpenSettings
        this.onDismiss = onDismiss
        this.outerRotDeg = reticleAngleDeg()
        this.innerRotDeg = reticleAngleDeg()
        this.activeRing = -1
        this.lastExternalCross = Float.NaN
        this.lastOuterFocus = 0
        this.lastInnerFocus = 0
        invalidate()
    }

    fun cancelAnimations() {
        snapAnimator?.cancel()
        snapAnimator = null
    }

    private fun outerSlots(): List<DualRingSlot> =
        DualRingLauncherStore.effectiveSlots(config.activeSet(), DualRingRing.OUTER)

    private fun innerSlots(): List<DualRingSlot> =
        DualRingLauncherStore.effectiveSlots(config.activeSet(), DualRingRing.INNER)

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val (cx, cy, radii) = centerAndRadii()
        val (outerR, innerR) = radii
        val d = resources.displayMetrics.density
        val reticle = reticleAngleDeg()

        // Outer ring
        DualRingGeometry.buildRingPath(cx, cy, outerR + 18f * d, outerRotDeg, config.shape, ringPath)
        fillPaint.color = if (activeRing == 1) 0xCC1E293B.toInt() else 0xAA0F172A.toInt()
        canvas.drawPath(ringPath, fillPaint)
        strokePaint.strokeWidth = if (activeRing == 1) 2.2f * d else 1.3f * d
        strokePaint.color = if (activeRing == 1) 0xFF60A5FA.toInt() else 0x8838BDF8.toInt()
        canvas.drawPath(ringPath, strokePaint)

        // Inner ring
        DualRingGeometry.buildRingPath(cx, cy, innerR + 14f * d, innerRotDeg, config.shape, ringPath)
        fillPaint.color = if (activeRing == 2) 0xDD1E3A5F.toInt() else 0xC0111827.toInt()
        canvas.drawPath(ringPath, fillPaint)
        strokePaint.strokeWidth = if (activeRing == 2) 2.2f * d else 1.2f * d
        strokePaint.color = if (activeRing == 2) 0xFF93C5FD.toInt() else 0x667DD3FC.toInt()
        canvas.drawPath(ringPath, strokePaint)

        // Draw outer slots
        val outer = outerSlots()
        val outerFocus = DualRingGeometry.focusedSlotIndex(outer.size, outerRotDeg, reticle)
        drawSlotRing(canvas, cx, cy, outerR, outer, outerRotDeg, outerFocus, d)

        // Draw inner slots
        val inner = innerSlots()
        val innerFocus = DualRingGeometry.focusedSlotIndex(inner.size, innerRotDeg, reticle)
        drawSlotRing(canvas, cx, cy, innerR, inner, innerRotDeg, innerFocus, d)

        // Fixed reticle indicator
        val (rx, ry) = DualRingGeometry.slotCenter(cx, cy, outerR, 0, 1, reticle)
        reticlePaint.strokeWidth = 2.4f * d
        canvas.drawCircle(rx, ry, 24f * d, reticlePaint)

        // Center hub: tap/release opens slot configuration.
        fillPaint.color = if (activeRing == 0) 0xFF1D4ED8.toInt() else 0xE60B1120.toInt()
        canvas.drawCircle(cx, cy, 26f * d, fillPaint)
        strokePaint.strokeWidth = 1.4f * d
        strokePaint.color = if (activeRing == 0) 0xFF93C5FD.toInt() else 0xAAFFFFFF.toInt()
        canvas.drawCircle(cx, cy, 26f * d, strokePaint)
        textPaint.textSize = 15f * d
        canvas.drawText("⚙", cx, cy + 5f * d, textPaint)
    }

    private fun drawSlotRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        slots: List<DualRingSlot>,
        rotationDeg: Float,
        focusedIndex: Int,
        d: Float,
    ) {
        textPaint.textSize = 10.5f * d
        slots.forEachIndexed { idx, slot ->
            val (sx, sy) = DualRingGeometry.slotCenter(cx, cy, radius, idx, slots.size, rotationDeg)
            val focused = idx == focusedIndex
            badgePaint.color = if (focused) 0xFF3B82F6.toInt() else 0xAA1F2937.toInt()
            canvas.drawCircle(sx, sy, if (focused) 20f * d else 16f * d, badgePaint)
            val shortLabel = slot.label.take(4)
            canvas.drawText(shortLabel, sx, sy + 3.5f * d, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val (cx, cy, radii) = centerAndRadii()
        val (outerR, innerR) = radii
        val d = resources.displayMetrics.density
        val dist = hypot(event.x - cx, event.y - cy)
        val angle = Math.toDegrees(atan2((event.y - cy).toDouble(), (event.x - cx).toDouble())).toFloat()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelAnimations()
                downX = event.x
                downY = event.y
                movedBeyondSlop = false
                prevTouchAngleDeg = angle
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                activeRing = when {
                    dist <= 30f * d -> 0
                    dist <= (innerR + outerR) / 2f -> 2
                    dist <= outerR + 40f * d -> 1
                    else -> -1
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                if (!movedBeyondSlop && hypot(event.x - downX, event.y - downY) > 10f * d) {
                    movedBeyondSlop = true
                }
                if (activeRing == 1 || activeRing == 2) {
                    var delta = angle - prevTouchAngleDeg
                    while (delta > 180f) delta -= 360f
                    while (delta < -180f) delta += 360f
                    prevTouchAngleDeg = angle
                    rotateRing(activeRing, delta)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                if (!movedBeyondSlop) {
                    if (activeRing == 0) {
                        onOpenSettings?.invoke()
                    } else if (activeRing == -1) {
                        onDismiss?.invoke()
                    } else if (activeRing == 1) {
                        val slots = outerSlots()
                        val idx = DualRingGeometry.focusedSlotIndex(slots.size, outerRotDeg, reticleAngleDeg())
                        slots.getOrNull(idx)?.let { onActionSelected?.invoke(it) }
                    } else if (activeRing == 2) {
                        val slots = innerSlots()
                        val idx = DualRingGeometry.focusedSlotIndex(slots.size, innerRotDeg, reticleAngleDeg())
                        slots.getOrNull(idx)?.let { onActionSelected?.invoke(it) }
                    }
                } else if (activeRing == 1 || activeRing == 2) {
                    animateSnap(activeRing)
                }
                activeRing = 0
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun updateExternalPointer(rawX: Float, rawY: Float) {
        if (!externalTracking) return
        if (rawX.isNaN() || rawY.isNaN()) return
        val d = resources.displayMetrics.density
        val depthPx = (rawX - externalStartX) * inwardDirX +
            (rawY - externalStartY) * inwardDirY
        val nextRing = DualRingGeometry.externalRingForDepth(depthPx, d)
        // In continuous mode depth from the gesture origin selects the ring. Vertical
        // rotation must not move the finger in/out of the ring by radial distance, otherwise
        // spinning the ring would accidentally switch rings mid-gesture.
        val ringChanged = nextRing != activeRing
        if (ringChanged) {
            val previousRing = activeRing
            activeRing = nextRing
            lastExternalCross = Float.NaN
            if (previousRing != -1 && (nextRing == 1 || nextRing == 2)) tickHaptic()
            invalidate()
        }
        if (nextRing == 1 || nextRing == 2) {
            val cross = if (rotationByVertical) rawY else rawX
            val previous = lastExternalCross
            if (!previous.isNaN()) {
                val deltaDeg = DualRingGeometry.externalRotationDeltaDeg(cross - previous, d)
                if (deltaDeg != 0f) rotateRing(nextRing, deltaDeg)
            }
            lastExternalCross = cross
        } else {
            lastExternalCross = Float.NaN
        }
    }

    fun releaseExternalPointer(rawX: Float, rawY: Float, cancelled: Boolean) {
        if (!externalTracking) return
        if (!cancelled) updateExternalPointer(rawX, rawY)
        val ring = activeRing
        externalTracking = false
        activeRing = -1
        invalidate()
        if (cancelled) {
            onDismiss?.invoke()
            return
        }
        when (ring) {
            1 -> {
                val slots = outerSlots()
                val index = DualRingGeometry.focusedSlotIndex(slots.size, outerRotDeg, reticleAngleDeg())
                slots.getOrNull(index)?.let { onActionSelected?.invoke(it) } ?: onDismiss?.invoke()
            }
            2 -> {
                val slots = innerSlots()
                val index = DualRingGeometry.focusedSlotIndex(slots.size, innerRotDeg, reticleAngleDeg())
                slots.getOrNull(index)?.let { onActionSelected?.invoke(it) } ?: onDismiss?.invoke()
            }
            0 -> onOpenSettings?.invoke()
            else -> onDismiss?.invoke()
        }
    }

    private fun rotateRing(ring: Int, deltaDeg: Float) {
        if (deltaDeg == 0f) return
        if (ring == 1) {
            outerRotDeg += deltaDeg
            val nextFocus = DualRingGeometry.focusedSlotIndex(
                outerSlots().size,
                outerRotDeg,
                reticleAngleDeg(),
            )
            if (nextFocus != lastOuterFocus) {
                lastOuterFocus = nextFocus
                tickHaptic()
            }
        } else if (ring == 2) {
            innerRotDeg += deltaDeg
            val nextFocus = DualRingGeometry.focusedSlotIndex(
                innerSlots().size,
                innerRotDeg,
                reticleAngleDeg(),
            )
            if (nextFocus != lastInnerFocus) {
                lastInnerFocus = nextFocus
                tickHaptic()
            }
        } else {
            return
        }
        invalidate()
    }

    private fun animateSnap(ring: Int) {
        val count = if (ring == 1) outerSlots().size else innerSlots().size
        val start = if (ring == 1) outerRotDeg else innerRotDeg
        val target = DualRingGeometry.snapRotationDeg(count, start, reticleAngleDeg())
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = 160L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                if (ring == 1) outerRotDeg = v else innerRotDeg = v
                invalidate()
            }
            start()
        }
    }

    private fun tickHaptic() {
        if (!hapticEnabled) return
        performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            },
        )
    }
}
