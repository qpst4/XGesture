package com.slideindex.app.overlay.corner

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.slideindex.app.data.AppRepository
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.isCornerInnerZoneOnly
import com.slideindex.app.gesture.isEffective
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.CornerGestureSettings
import com.slideindex.app.settings.CornerRadialMenuCodec
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.OverlayPanelTheme
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.effectiveLongPressDurationMs
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.settings.launchPolicyLongPressEligible
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.util.HapticHelper
import com.slideindex.app.util.PermissionHelper
import kotlin.math.hypot

@SuppressLint("ViewConstructor")

/** 长按多久进入「拖动换位」（反馈 #9）。 */
private const val SLOT_DRAG_LONG_PRESS_MS = 300L

/** 拖动换位时其它槽位让位的动画时长。 */
private const val DISPLACE_ANIM_MS = 140L

/** 松手后等新顺序回流的最长时间；超时就直接收掉让位画面，避免卡住。 */
private const val COMMIT_TIMEOUT_MS = 400L

/** 松手后被拖图标滑到目标槽位中心的时长。 */
private const val SETTLE_ANIM_MS = 130L

class CornerGestureOverlayView(
    context: Context,
    private val appRepository: AppRepository,
    private val onSessionEnd: () -> Unit,
    private val onReleaseCapture: () -> Unit = {},
    private val onOpenSlotPicker: (CornerAnchor, Int) -> Unit = { _, _ -> },
    /** 编辑模式下长按拖动换位后回写（反馈 #9）。 */
    private val onMoveSlots: (CornerAnchor, Int, Int) -> Unit = { _, _, _ -> },
    private val onShellCommandsPersist: (List<ShellCommand>) -> Unit,
    private val gestureRunner: com.slideindex.app.overlay.panels.GestureActionRunner,
    private val onMenuVisualActiveChange: (Boolean) -> Unit = {},
) : View(context) {

    private enum class SessionMode { NORMAL, EDIT }

    private var settings = AppSettings()
    private var cornerSettings = CornerGestureSettings()
    private var density = 1f

    private var activeAnchor: CornerAnchor? = null
    private var wheelPinned = false
    private var sessionMode = SessionMode.NORMAL
    /**
     * 本次会话的自动填充候选（最近使用降序）；`null` = 还没解析。
     *
     * 必须按会话缓存：解析一次要连查 UsageEvents + UsageStats，而 [effectiveSlots] 在
     * `onDraw` 和每次 ACTION_MOVE 上都会被调用——不缓存就是每帧两次跨进程查询（真机表现：轮盘卡死）。
     */
    private var autoFillCandidates: List<String>? = null
    private var menuActive = false
    private var activated = false
    private var startRawX = 0f
    private var startRawY = 0f
    private var highlightedSlot = -1
    private var lastHapticHighlightedSlot = -1
    private var highlightedEditButton = false
    private var activeLayerCount = 1
    private var menuActivationRadDist = 0f
    private var maxInwardSlop = 0f
    private var menuRevealProgress = 0f
    private var revealSpring: SpringAnimation? = null
    private var dismissAnimator: ValueAnimator? = null
    private var dismissing = false
    private var velocityTracker: VelocityTracker? = null
    private val layerFromProgress = FloatArray(CornerRadialMenuCodec.layerCount()) { 1f }
    private val layerTargetProgress = FloatArray(CornerRadialMenuCodec.layerCount()) { 1f }
    private val layerAnimStartMs = LongArray(CornerRadialMenuCodec.layerCount())
    private var editModeEntered = false
    private var slotPressIndex = -1
    private var slotPressDownTime = 0L
    /** 提示卡片进度线自己记的"当前槽位 / 进入时间"（与 slotPress* 解耦）。 */
    private var hintRingSlot = -1
    private var hintRingEnteredAt = 0L
    private var slotLongPressArmed = false
    private var slotLongPressTrackingIndex = -1
    private var slotLongPressRunnable: Runnable? = null
    private var shortcutSubMenuVisible = false
    private var shortcutSubMenuSlot = -1
    private var shortcutSubMenuLayout: CornerShortcutSubMenuLayout? = null
    private var highlightedShortcutIndex = -1
    /** 子菜单项按下起点：长按判定用（与父槽位按下时间无关）。 */
    private var shortcutPressIndex = -1
    /** 二级菜单里“按住到点”是否成立；松手时用它决定本次是否按长按语义执行。 */
    private var shortcutHoldArmed = false
    private var shortcutHoldRunnable: Runnable? = null
    private var shortcutPressDownTime = 0L
    private var lastHapticHighlightedShortcutIndex = -1
    private var shortcutSubMenuRevealProgress = 0f
    private var subMenuRevealAnimator: ValueAnimator? = null
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val frostedGlassDrawable = LocalFrostedGlassDrawable { this }
    private val fullScreenBounds = RectF()
    /** 「仅轮盘区域模糊」的裁剪圆。 */
    private val maskPath = android.graphics.Path()
    private var menuVisualActive = false

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        isFocusable = true
        defaultFocusHighlightEnabled = false
    }

    /** 系统铃声状态变化：轮盘上的「声音模式 · 切换」图标要跟着变，Canvas 需要主动重绘。 */
    private var ringerModeReceiver: BroadcastReceiver? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) invalidate()
            }
        }
        ringerModeReceiver = receiver
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    override fun onDetachedFromWindow() {
        cancelRevealAnimation()
        cancelDismissAnimation()
        releaseVelocityTracker()
        ringerModeReceiver?.let { receiver ->
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
        }
        ringerModeReceiver = null
        super.onDetachedFromWindow()
    }

    fun applySettings(settings: AppSettings, density: Float) {
        this.settings = settings
        this.cornerSettings = settings.cornerGestureSettings
        this.density = density
        // 设置变了：候选（依赖已安装应用与偏好）重新解析一次。
        autoFillCandidates = null
        val override = overrideSlots
        val overrideFor = overrideAnchor
        if (override != null && overrideFor != null) {
            // 真实顺序已经追上乐观顺序 → 不再需要 override。
            if (cornerSettings.slotsFor(overrideFor) == override) clearOverride()
        }
        if (menuVisualActive) {
            onMenuVisualActiveChange(true)
        }
        invalidate()
    }

    fun isSessionActive(): Boolean = activeAnchor != null && !wheelPinned && !dismissing

    fun isWheelPinned(): Boolean = wheelPinned && activeAnchor != null && !dismissing

    fun isDismissing(): Boolean = dismissing

    fun shouldPassthroughTap(): Boolean =
        activeAnchor != null && !wheelPinned && !menuActive && !activated && !dismissing

    fun isOverlayVisible(): Boolean = activeAnchor != null

    fun dismissPinnedWheel() = dismissWheel(immediate = true)

    fun beginSession(anchor: CornerAnchor, event: MotionEvent) {
        cancelDismissAnimation()
        if (wheelPinned) dismissWheel(immediate = true)
        clearOverride()
        activeAnchor = anchor
        wheelPinned = false
        sessionMode = SessionMode.NORMAL
        // 新会话重新取一次最近使用（上一次会话的候选可能已过期），顺序始终按最近使用降序。
        autoFillCandidates = null
        menuActive = false
        activated = false
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        highlightedEditButton = false
        activeLayerCount = 1
        menuActivationRadDist = 0f
        maxInwardSlop = 0f
        menuRevealProgress = 0f
        resetAllLayerStates(1f)
        editModeEntered = false
        cancelSlotLongPress()
        cancelRevealAnimation()
        releaseVelocityTracker()
        velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
        startRawX = event.rawX
        startRawY = event.rawY
    }

    fun handleTouch(event: MotionEvent): Boolean {
        if (dismissing) return false
        val anchor = activeAnchor ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 编辑模式：按住槽位到阈值即进入拖动换位（反馈 #9）。
                if (sessionMode == SessionMode.EDIT && wheelPinned) {
                    scheduleSlotDrag(anchor, event.rawX, event.rawY)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragSlot >= 0 || dragging) {
                    updateSlotDrag(anchor, event.rawX, event.rawY)
                    return true
                }
                velocityTracker?.addMovement(event)
                val slopPx = cornerSettings.triggerSlopDp * density * landscapeSlopScale()
                val inward = CornerRadialMenuGeometry.inwardSlopDistance(
                    anchor = anchor,
                    startX = startRawX,
                    startY = startRawY,
                    currentX = event.rawX,
                    currentY = event.rawY,
                )
                maxInwardSlop = maxOf(maxInwardSlop, inward)
                if (!menuActive && maxInwardSlop >= slopPx) {
                    menuActive = true
                    activated = true
                    if (!isProgressiveReveal()) {
                        activeLayerCount = cornerSettings.enabledLayerCount
                        resetAllLayerStates(1f)
                    } else {
                        val (anchorX, anchorY) = anchorCenter(anchor)
                        menuActivationRadDist = hypot(event.rawX - anchorX, event.rawY - anchorY)
                        resetLayerState(0, 1f)
                        for (layer in 1 until layerTargetProgress.size) {
                            resetLayerState(layer, 0f)
                        }
                    }
                    setMenuVisualActive(true)
                    HapticHelper.gestureStart(this, settings)
                    animateMenuReveal(anchor, event)
                }
                if (menuActive) {
                    updateInteraction(anchor, event.rawX, event.rawY, event.eventTime)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragSlot >= 0 || dragging) {
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        cancelSlotDrag(clearHighlight = true)
                    } else {
                        finishSlotDrag(anchor)
                    }
                    return true
                }
                if (!menuActive) {
                    dismissWheel()
                    return activated
                }
                return handleRelease(anchor, event, fromPinned = false)
            }
        }
        return false
    }

    fun cancelSession() {
        cancelRevealAnimation()
        cancelDismissAnimation()
        cancelSlotDrag(clearHighlight = true)
        clearSessionState()
    }

    // ---- 编辑模式：长按槽位拖动换位（反馈 #9 / #4） ---------------------------
    //
    // 参考快捷轮盘：拖动中实时算「插入位置」，区间内的槽位动画让位；
    // 松手按插入语义落库（不是交换）。让位动画 = 140ms 插值，逐帧改
    // slotOffsets 后 invalidate，所以拖动时能一直看到其它槽位在挪。

    private var dragSlot = -1
    private var dragging = false
    private var liveTargetSlot = -1
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragX = 0f
    private var dragY = 0f
    private var dragLongPress: Runnable? = null
    /** 松手后乐观采用的新顺序：立刻按它绘制，等真实设置回流再清掉。 */
    private var overrideSlots: List<GestureAction>? = null
    private var overrideAnchor: CornerAnchor? = null
    private var overrideClearTimeout: Runnable? = null
    private var settleAnimator: ValueAnimator? = null
    private var settleFrom = Offset.Zero
    private var settleTo = Offset.Zero
    private var settleAction: GestureAction = GestureAction.None
    private var settleToSlot = -1
    private var settleProgress = 1f
    private val slotOffsets = HashMap<Int, Offset>()
    private var displaceAnimator: ValueAnimator? = null

    private fun scheduleSlotDrag(anchor: CornerAnchor, rawX: Float, rawY: Float) {
        cancelSlotDrag(clearHighlight = false)
        val slot = resolveSlotAtFinger(
            anchor = anchor,
            rawX = rawX,
            rawY = rawY,
            editMode = true,
            slots = cornerSettings.slotsFor(anchor),
        ) ?: return
        dragSlot = slot
        dragStartX = rawX
        dragStartY = rawY
        dragX = rawX
        dragY = rawY
        val runnable = Runnable {
            if (dragSlot < 0) return@Runnable
            dragging = true
            liveTargetSlot = dragSlot
            highlightedSlot = dragSlot
            HapticHelper.longThreshold(this, settings)
            invalidate()
        }
        dragLongPress = runnable
        postDelayed(runnable, SLOT_DRAG_LONG_PRESS_MS)
    }

    private fun updateSlotDrag(anchor: CornerAnchor, rawX: Float, rawY: Float) {
        if (!dragging) {
            // 还没到长按阈值就滑远了：当成普通手势，不再进入拖动。
            if (hypot(rawX - dragStartX, rawY - dragStartY) > 20f * density) {
                cancelSlotDrag(clearHighlight = true)
            }
            return
        }
        dragX = rawX
        dragY = rawY
        val target = nearestSlot(anchor, rawX, rawY) ?: liveTargetSlot
        if (target >= 0 && target != liveTargetSlot) {
            liveTargetSlot = target
            highlightedSlot = target
            animateSlotOffsets(offsetsForInsert(dragSlot, target))
            HapticHelper.appTick(this, settings)
        }
        invalidate()
    }

    private fun finishSlotDrag(anchor: CornerAnchor) {
        val from = dragSlot
        val to = liveTargetSlot
        val wasDragging = dragging
        if (!wasDragging || from < 0 || to < 0) {
            cancelSlotDrag(clearHighlight = true)
            return
        }
        dragging = false
        dragLongPress?.let { removeCallbacks(it) }
        dragLongPress = null
        if (from == to) {
            clearDragVisuals()
            return
        }
        // 松手瞬间就按"插入后的最终顺序"绘制（override），不等 DataStore 往返；
        // 同时让被拖图标从手指位置滑到目标槽位中心，避免"顿一下再跳过去"。
        val reordered = cornerSettings.slotsFor(anchor).toMutableList().apply {
            val moved = removeAt(from)
            add(to, moved)
        }
        overrideSlots = reordered
        overrideAnchor = anchor
        clearDragVisuals()
        settleAction = reordered.getOrElse(to) { GestureAction.None }
        settleToSlot = to
        val (anchorX, anchorY) = anchorCenter(anchor)
        settleFrom = Offset(dragX, dragY)
        settleTo = CornerRadialMenuGeometry.bubbleCenterForSlot(
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            slotIndex = to,
            settings = cornerSettings,
            density = density,
        )
        playSettleAnimation()
        onMoveSlots(anchor, from, to)
        overrideClearTimeout?.let { removeCallbacks(it) }
        val timeout = Runnable { clearOverride() }
        overrideClearTimeout = timeout
        postDelayed(timeout, COMMIT_TIMEOUT_MS)
        invalidate()
    }

    /** 结束拖动/提交，把临时让位与跟手图标一并收掉。 */
    private fun clearDragVisuals() {
        dragLongPress?.let { removeCallbacks(it) }
        dragLongPress = null
        displaceAnimator?.cancel()
        displaceAnimator = null
        slotOffsets.clear()
        dragSlot = -1
        liveTargetSlot = -1
        dragging = false
        highlightedSlot = -1
        invalidate()
    }

    private fun cancelSlotDrag(@Suppress("UNUSED_PARAMETER") clearHighlight: Boolean) {
        clearDragVisuals()
    }

    private fun playSettleAnimation() {
        settleAnimator?.cancel()
        settleProgress = 0f
        settleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SETTLE_ANIM_MS
            addUpdateListener { animator ->
                settleProgress = animator.animatedValue as Float
                if (settleProgress >= 1f) settleToSlot = -1
                invalidate()
            }
        }.also { it.start() }
    }

    /** 离手指最近的槽位（拖动时用它算插入位置，比精确命中宽容）。 */
    /**
     * 当前"应该显示/执行"的槽位顺序。
     *
     * 松手后先按乐观顺序（override）绘制与命中，等真实设置回流（或超时）再清掉，
     * 这样不用等一次 DataStore 往返，视觉上松手即定位。
     */
    private fun effectiveSlots(anchor: CornerAnchor): List<GestureAction> {
        val raw = overrideSlots?.takeIf { overrideAnchor == anchor }
            ?: cornerSettings.slotsFor(anchor)
        if (sessionMode == SessionMode.EDIT ||
            cornerSettings.emptySlotBehavior !=
            com.slideindex.app.settings.CornerEmptySlotBehavior.AUTO_FILL
        ) {
            return raw
        }
        // 自动填充只使用最近使用/最近任务候选，避免把用户几乎不打开的 app 塞进空槽。
        // 顺序就是「最近使用降序」：从第一个空槽往后依次填，不做任何轮换——
        // 轮换会让位置每次打开都变，用户记不住，而且会把最近的那几个挤出可见槽位。
        val packages = autoFillCandidates
            ?: recentAutoFillPackages().also { autoFillCandidates = it }
        if (packages.isEmpty()) return raw
        var next = 0
        return raw.map { action ->
            if (action == GestureAction.None && next < packages.size) {
                val pkg = packages[next]
                next++
                GestureAction.LaunchApp(pkg)
            } else {
                action
            }
        }
    }

    private fun recentAutoFillPackages(): List<String> {
        val cached = appRepository.getCachedApps()
            .asSequence()
            .filter { it.packageName.isNotBlank() && it.packageName != context.packageName }
            .associateBy { it.packageName }
        if (cached.isEmpty()) return emptyList()
        val result = LinkedHashSet<String>()

        if (PermissionHelper.hasUsageAccess(context)) {
            val manager = context.getSystemService(UsageStatsManager::class.java)
            if (manager != null) {
                val end = System.currentTimeMillis()
                // 刚切换过去的 app，UsageStats 的 lastTimeUsed 往往还没更新；
                // 先读 UsageEvents 的最近前台事件，保证它就是候选第一位。
                runCatching {
                    val events = manager.queryEvents(end - 10L * 60 * 1000, end)
                    val event = UsageEvents.Event()
                    var latestPackage: String? = null
                    var latestTime = 0L
                    while (events.hasNextEvent()) {
                        events.getNextEvent(event)
                        if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND &&
                            event.timeStamp >= latestTime &&
                            event.packageName in cached
                        ) {
                            latestTime = event.timeStamp
                            latestPackage = event.packageName
                        }
                    }
                    latestPackage?.let { result.add(it) }
                }
                val stats = runCatching {
                    manager.queryUsageStats(
                        UsageStatsManager.INTERVAL_BEST,
                        end - 7L * 24 * 60 * 60 * 1000,
                        end,
                    )
                }.getOrNull().orEmpty()
                stats.asSequence()
                    .filter { it.lastTimeUsed > 0 }
                    .sortedByDescending { it.lastTimeUsed }
                    .map { it.packageName }
                    .filter { it in cached }
                    .forEach { result.add(it) }
            }
        }
        com.slideindex.app.overlay.panels.PanelRuntimeHooks.cachedRecentTasks
            ?.invoke()
            .orEmpty()
            .map { it.app.packageName }
            .filter { it in cached }
            .forEach { result.add(it) }
        // 黑名单 / 隐藏应用 / 自身：只在「候选」这一层排除，显式绑定到槽位的不受影响。
        return result.filterNot { pkg ->
            com.slideindex.app.overlay.panels.isAutoFillExcluded(
                packageName = pkg,
                selfPackageName = context.packageName,
                excludedPackages = settings.autoFillExcludedPackages,
                hiddenPackages = settings.hiddenAppPackages,
            )
        }
    }

    private fun clearOverride() {
        overrideClearTimeout?.let { removeCallbacks(it) }
        overrideClearTimeout = null
        if (overrideSlots == null) return
        overrideSlots = null
        overrideAnchor = null
        // 真实顺序已到：落位动画直接收尾，避免和目标槽位的图标重影。
        settleAnimator?.cancel()
        settleProgress = 1f
        settleToSlot = -1
        invalidate()
    }

    private fun nearestSlot(anchor: CornerAnchor, rawX: Float, rawY: Float): Int? {
        val (anchorX, anchorY) = anchorCenter(anchor)
        val last = CornerRadialMenuGeometry.lastVisibleSlotIndex(
            cornerSettings.enabledLayerCount,
            cornerSettings.normalizedLayerSlotCounts,
        )
        val bubbleRadius = CornerRadialMenuGeometry.bubbleRadiusPx(cornerSettings, density, 0)
        var best = -1
        var bestDistance = Float.MAX_VALUE
        for (slot in 0..last) {
            val center = CornerRadialMenuGeometry.bubbleCenterForSlot(
                anchor = anchor,
                anchorX = anchorX,
                anchorY = anchorY,
                slotIndex = slot,
                settings = cornerSettings,
                density = density,
            )
            val distance = hypot(rawX - center.x, rawY - center.y)
            if (distance < bestDistance) {
                bestDistance = distance
                best = slot
            }
        }
        return if (best >= 0 && bestDistance <= bubbleRadius * 2.4f) best else null
    }

    /**
     * 插入语义的让位偏移：从 [from] 拖到 [to] 时，
     * 中间经过的每个槽位朝"空出来的那个位置"挪一格。
     */
    private fun offsetsForInsert(from: Int, to: Int): Map<Int, Offset> {
        if (from < 0 || to < 0 || from == to) return emptyMap()
        val anchor = activeAnchor ?: return emptyMap()
        val (anchorX, anchorY) = anchorCenter(anchor)
        val last = CornerRadialMenuGeometry.lastVisibleSlotIndex(
            cornerSettings.enabledLayerCount,
            cornerSettings.normalizedLayerSlotCounts,
        )
        val centers = (0..last).map { slot ->
            CornerRadialMenuGeometry.bubbleCenterForSlot(
                anchor = anchor,
                anchorX = anchorX,
                anchorY = anchorY,
                slotIndex = slot,
                settings = cornerSettings,
                density = density,
            )
        }
        val result = HashMap<Int, Offset>()
        if (from < to) {
            for (slot in (from + 1)..to) {
                result[slot] = centers[slot - 1] - centers[slot]
            }
        } else {
            for (slot in to until from) {
                result[slot] = centers[slot + 1] - centers[slot]
            }
        }
        return result
    }

    private fun animateSlotOffsets(target: Map<Int, Offset>) {
        displaceAnimator?.cancel()
        val start = HashMap(slotOffsets)
        val keys = start.keys + target.keys
        displaceAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DISPLACE_ANIM_MS
            addUpdateListener { animator ->
                val t = animator.animatedValue as Float
                keys.forEach { key ->
                    val from = start[key] ?: Offset.Zero
                    val to = target[key] ?: Offset.Zero
                    slotOffsets[key] = from + (to - from) * t
                }
                invalidate()
            }
        }.also { it.start() }
    }


    private fun handleRelease(anchor: CornerAnchor, event: MotionEvent, fromPinned: Boolean): Boolean {
        val rawX = event.rawX
        val rawY = event.rawY
        val mode = sessionMode
        val (anchorX, anchorY) = anchorCenter(anchor)
        val onEditButton = CornerRadialMenuGeometry.isEditButtonHit(
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            settings = cornerSettings,
            fingerX = rawX,
            fingerY = rawY,
            density = density,
        )
        val resolvedSlot = resolveSlotAt(anchor, rawX, rawY)
        val slot = when {
            shortcutSubMenuVisible && shortcutSubMenuSlot >= 0 && resolvedSlot < 0 -> shortcutSubMenuSlot
            else -> resolvedSlot
        }
        val innerRelease = isFingerInInnerZone(anchor, rawX, rawY)
        val outsideRelease = isFingerOutsideWheel(anchor, rawX, rawY)
        val innerAction = cornerSettings.innerZoneAction

        when {
            onEditButton -> {
                pinWheelForEdit(anchor)
                return true
            }
            mode == SessionMode.EDIT && slot >= 0 -> {
                onOpenSlotPicker(anchor, slot)
                return true
            }
            innerRelease && innerAction is GestureAction.CornerInnerPinWheel -> {
                pinWheel(anchor)
                return true
            }
            innerRelease && innerAction is GestureAction.CornerInnerCancel -> {
                dismissWheel()
                return activated || fromPinned
            }
            innerRelease && innerAction.isCornerInnerZoneOnly() -> {
                dismissWheel()
                return activated || fromPinned
            }
            innerRelease && innerAction.isEffective() -> {
                executeAction(innerAction, anchor, rawX, rawY)
                dismissWheel()
                return true
            }
            fromPinned && outsideRelease -> {
                dismissWheel()
                return true
            }
            fromPinned && innerRelease -> {
                dismissWheel()
                return true
            }
            mode == SessionMode.NORMAL && isFingerOnShortcutSubMenu(rawX, rawY) -> {
                resolveShortcutSubMenuRelease(anchor, rawX, rawY)?.let { (shortcut, index) ->
                    // 长按语义由"按住期间到点"决定（shortcutHoldArmed），不再用松手时的时间差反推。
                    val longPress = settings.launchPolicyLongPressEligible() &&
                        shortcut.usesLaunchPolicy() &&
                        shortcutHoldArmed &&
                        shortcutPressIndex == index
                    if (longPress) {
                        HapticHelper.confirmLaunch(this, settings)
                    }
                    executeAction(shortcut, anchor, rawX, rawY, longPressArmed = longPress)
                }
                cancelSlotLongPress()
                hideShortcutSubMenu()
                dismissWheel()
                return activated || fromPinned
            }
            mode == SessionMode.NORMAL && slot >= 0 -> {
                val action = effectiveSlots(anchor).getOrElse(slot) { GestureAction.None }
                if (action.isEffective()) {
                    val longPress = slotLongPressTriggered(event, slot, action)
                    if (longPress) {
                        HapticHelper.confirmLaunch(this, settings)
                    }
                    executeAction(action, anchor, rawX, rawY, longPressArmed = longPress)
                }
                cancelSlotLongPress()
                dismissWheel()
                return activated || fromPinned
            }
            fromPinned -> {
                dismissWheel()
                return true
            }
            outsideRelease && cornerSettings.cancelOutsideWheel -> {
                dismissWheel()
                return activated
            }
            else -> {
                dismissWheel()
                return activated
            }
        }
    }

    private fun pinWheel(anchor: CornerAnchor) {
        cancelDismissAnimation()
        revealRemainingLayersOnPin()
        cancelRevealAnimation()
        releaseVelocityTracker()
        wheelPinned = true
        activeAnchor = anchor
        sessionMode = SessionMode.NORMAL
        menuActive = true
        setMenuVisualActive(true)
        activated = false
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        highlightedEditButton = false
        activeLayerCount = cornerSettings.enabledLayerCount
        menuRevealProgress = 1f
        editModeEntered = false
        maxInwardSlop = 0f
        cancelSlotLongPress()
        hideShortcutSubMenu()
        invalidate()
    }

    private fun pinWheelForEdit(anchor: CornerAnchor) {
        cancelDismissAnimation()
        revealRemainingLayersOnPin()
        cancelRevealAnimation()
        releaseVelocityTracker()
        wheelPinned = true
        activeAnchor = anchor
        sessionMode = SessionMode.EDIT
        menuActive = true
        setMenuVisualActive(true)
        activated = true
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        highlightedEditButton = false
        activeLayerCount = cornerSettings.enabledLayerCount
        menuRevealProgress = 1f
        editModeEntered = true
        maxInwardSlop = 0f
        cancelSlotLongPress()
        hideShortcutSubMenu()
        invalidate()
    }

    private fun hideShortcutSubMenu() {
        cancelShortcutHold(disarm = true)
        subMenuRevealAnimator?.cancel()
        subMenuRevealAnimator = null
        shortcutSubMenuVisible = false
        shortcutSubMenuSlot = -1
        shortcutSubMenuLayout = null
        shortcutSubMenuRevealProgress = 0f
        highlightedShortcutIndex = -1
        lastHapticHighlightedShortcutIndex = -1
        shortcutPressIndex = -1
        shortcutPressDownTime = 0L
    }

    /**
     * 二级菜单内“按住不放”的判定：命中项不变、停满 [AppLaunchPolicy.effectiveLongPressDurationMs]
     * 就置位并震一下。以前没有这个计时——只有松手时用按下时长反推，按住过程中毫无反馈。
     */
    private fun scheduleShortcutHold(index: Int) {
        cancelShortcutHold(disarm = true)
        if (index < 0) return
        val runnable = Runnable {
            if (shortcutSubMenuVisible && shortcutPressIndex == index) {
                shortcutHoldArmed = true
                HapticHelper.longPress(this, settings)
                invalidate()
            }
        }
        shortcutHoldRunnable = runnable
        postDelayed(runnable, settings.effectiveLongPressDurationMs().toLong())
    }

    private fun cancelShortcutHold(disarm: Boolean) {
        shortcutHoldRunnable?.let { removeCallbacks(it) }
        shortcutHoldRunnable = null
        if (disarm) shortcutHoldArmed = false
    }

    private fun showShortcutSubMenu(anchor: CornerAnchor, slot: Int) {        shortcutSubMenuVisible = true
        shortcutSubMenuSlot = slot
        rebuildShortcutSubMenuLayout(anchor, slot)
        shortcutSubMenuRevealProgress = 0f
        subMenuRevealAnimator?.cancel()
        subMenuRevealAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                shortcutSubMenuRevealProgress = animator.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun fingerSubMenuSlopPx(): Float = 10f * density

    private fun isFingerOnShortcutSubMenu(rawX: Float, rawY: Float): Boolean =
        shortcutSubMenuVisible &&
            shortcutSubMenuLayout?.containsFinger(rawX, rawY, fingerSubMenuSlopPx()) == true

    private fun resolveShortcutSubMenuRelease(
        anchor: CornerAnchor,
        rawX: Float,
        rawY: Float,
    ): Pair<GestureAction, Int>? {
        if (!shortcutSubMenuVisible || shortcutSubMenuSlot < 0) return null
        val layout = shortcutSubMenuLayout ?: return null
        val index = layout.indexAt(rawX, rawY, fingerSubMenuSlopPx())
        if (index < 0) return null
        val action = cornerSettings.slotSubMenuFor(anchor, shortcutSubMenuSlot)
            .items.getOrNull(index) ?: return null
        return action to index
    }

    private fun resolveSlotAtFinger(
        anchor: CornerAnchor,
        rawX: Float,
        rawY: Float,
        editMode: Boolean,
        slots: List<GestureAction>,
    ): Int? = CornerRadialMenuGeometry.slotIndexAt(
        anchor = anchor,
        anchorX = anchorCenter(anchor).first,
        anchorY = anchorCenter(anchor).second,
        fingerX = rawX,
        fingerY = rawY,
        settings = cornerSettings,
        density = density,
        slots = slots,
        editMode = editMode,
        activeLayerCount = menuActiveLayerCount(),
        revealProgress = menuRevealProgress,
    )

    private fun dismissWheel(immediate: Boolean = false) {
        cancelRevealAnimation()
        if (immediate || !menuActive || menuRevealProgress <= 0.01f || activeAnchor == null) {
            cancelDismissAnimation()
            clearSessionState()
            onSessionEnd()
            return
        }
        startDismissAnimation()
    }

    private fun startDismissAnimation() {
        cancelDismissAnimation()
        releaseVelocityTracker()
        dismissing = true
        wheelPinned = false
        setMenuVisualActive(false)
        cancelSlotLongPress()
        hideShortcutSubMenu()
        onReleaseCapture()
        val startProgress = menuRevealProgress.coerceIn(0f, 1f)
        dismissAnimator = ValueAnimator.ofFloat(startProgress, 0f).apply {
            duration = (110L * startProgress).toLong().coerceAtLeast(45L)
            interpolator = AccelerateInterpolator(1.3f)
            addUpdateListener { animator ->
                menuRevealProgress = animator.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var wasCanceled = false

                override fun onAnimationCancel(animation: Animator) {
                    wasCanceled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    dismissAnimator = null
                    dismissing = false
                    if (!wasCanceled) {
                        clearSessionState()
                        onSessionEnd()
                    }
                }
            })
            start()
        }
    }

    private fun cancelDismissAnimation() {
        dismissing = false
        dismissAnimator?.cancel()
        dismissAnimator = null
    }

    private fun clearSessionState() {
        dismissing = false
        releaseVelocityTracker()
        activeAnchor = null
        wheelPinned = false
        sessionMode = SessionMode.NORMAL
        menuActive = false
        setMenuVisualActive(false)
        activated = false
        highlightedSlot = -1
        lastHapticHighlightedSlot = -1
        highlightedEditButton = false
        activeLayerCount = 1
        menuActivationRadDist = 0f
        menuRevealProgress = 0f
        resetAllLayerStates(1f)
        editModeEntered = false
        autoFillCandidates = null
        cancelSlotLongPress()
        hideShortcutSubMenu()
        invalidate()
    }

    private fun setMenuVisualActive(active: Boolean) {
        if (menuVisualActive == active) return
        menuVisualActive = active
        onMenuVisualActiveChange(active)
    }

    private fun cancelRevealAnimation() {
        revealSpring?.cancel()
        revealSpring = null
    }

    private fun releaseVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun computeRevealStartVelocity(anchor: CornerAnchor, rawX: Float, rawY: Float): Float {
        val tracker = velocityTracker ?: return 2.2f
        tracker.computeCurrentVelocity(1000)
        val (anchorX, anchorY) = anchorCenter(anchor)
        val dx = rawX - anchorX
        val dy = rawY - anchorY
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val radialSpeedPx = ((tracker.xVelocity * dx + tracker.yVelocity * dy) / dist)
            .coerceAtLeast(0f)
        val wheelRadiusPx = (CornerWheelLayout.wheelOuterEdgeDp(cornerSettings) * density)
            .coerceAtLeast(80f)
        return (radialSpeedPx / wheelRadiusPx).coerceIn(1.8f, 8.5f)
    }

    private fun animateMenuReveal(anchor: CornerAnchor, triggerEvent: MotionEvent) {
        cancelRevealAnimation()
        val startVelocity = computeRevealStartVelocity(anchor, triggerEvent.rawX, triggerEvent.rawY)
        releaseVelocityTracker()
        menuRevealProgress = 0f
        revealSpring = SpringAnimation(FloatValueHolder(0f)).apply {
            spring = SpringForce(1f).apply {
                stiffness = 620f
                dampingRatio = 0.84f
            }
            minimumVisibleChange = 0.002f
            setStartVelocity(startVelocity)
            addUpdateListener { _, value, _ ->
                menuRevealProgress = value.coerceAtLeast(0f)
                invalidate()
            }
            addEndListener { _, canceled, _, _ ->
                revealSpring = null
                if (!canceled) {
                    menuRevealProgress = 1f
                    lastHapticHighlightedSlot = -1
                    // 揭示动画期间 scheduleSlotLongPress 会直接返回（见 isMenuRevealing 判断）。
                    // 手指按住不动时 ACTION_MOVE 不来，若不在这里补排，长按就一直不会成立
                    // ——表现为"按住不放进不去二级菜单 / 长按小窗"。
                    val pressingSlot = slotPressIndex
                    if (menuActive && sessionMode == SessionMode.NORMAL &&
                        pressingSlot >= 0 && slotLongPressRunnable == null
                    ) {
                        scheduleSlotLongPress(pressingSlot)
                    }
                    invalidate()
                }
            }
            start()
        }
    }

    private fun resetAllLayerStates(value: Float) {
        for (layer in layerTargetProgress.indices) {
            resetLayerState(layer, value)
        }
    }

    private fun resetLayerState(layer: Int, value: Float) {
        if (layer !in layerTargetProgress.indices) return
        layerFromProgress[layer] = value
        layerTargetProgress[layer] = value
        layerAnimStartMs[layer] = 0L
    }

    private fun setLayerTarget(layer: Int, target: Float, nowMs: Long) {
        if (layer !in layerTargetProgress.indices) return
        if (layerTargetProgress[layer] == target) return
        val current = layerProgress(layer, nowMs)
        layerFromProgress[layer] = current
        layerTargetProgress[layer] = target
        layerAnimStartMs[layer] = nowMs
    }

    private fun revealRemainingLayersOnPin() {
        val nowMs = SystemClock.uptimeMillis()
        val previouslyVisible = if (menuActive) menuActiveLayerCount() else 0
        for (layer in 0 until cornerSettings.enabledLayerCount) {
            if (layer >= previouslyVisible && layerProgress(layer, nowMs) < 1f) {
                if (layerAnimStartMs[layer] <= 0L) {
                    resetLayerState(layer, 0f)
                }
                setLayerTarget(layer, 1f, nowMs)
            } else if (layerProgress(layer, nowMs) < 1f) {
                setLayerTarget(layer, 1f, nowMs)
            }
        }
    }

    private fun layerProgress(layer: Int, nowMs: Long): Float {
        if (layer !in layerTargetProgress.indices) return 1f
        val startMs = layerAnimStartMs[layer]
        val target = layerTargetProgress[layer]
        if (startMs <= 0L) return target
        val durationMs = if (target > layerFromProgress[layer]) 130f else 110f
        val raw = ((nowMs - startMs) / durationMs).coerceIn(0f, 1f)
        if (raw >= 1f) {
            layerFromProgress[layer] = target
            layerAnimStartMs[layer] = 0L
            return target
        }
        val inv = 1f - raw
        val eased = 1f - inv * inv * inv
        return layerFromProgress[layer] + (target - layerFromProgress[layer]) * eased
    }

    private fun isMenuRevealing(): Boolean = menuRevealProgress < 0.99f

    private fun isProgressiveReveal(): Boolean =
        cornerSettings.progressiveLayers &&
            sessionMode == SessionMode.NORMAL &&
            !wheelPinned

    private fun menuActiveLayerCount(): Int = when {
        wheelPinned || sessionMode == SessionMode.EDIT -> cornerSettings.enabledLayerCount
        !isProgressiveReveal() -> cornerSettings.enabledLayerCount
        else -> activeLayerCount
    }

    private fun updateActiveLayerCount(anchor: CornerAnchor, anchorX: Float, anchorY: Float, rawX: Float, rawY: Float) {
        if (!isProgressiveReveal()) {
            activeLayerCount = cornerSettings.enabledLayerCount
            return
        }
        val next = if (isFingerInInnerZone(anchor, rawX, rawY)) {
            1
        } else {
            CornerWheelLayout.activeLayerCount(
                anchor = anchor,
                anchorX = anchorX,
                anchorY = anchorY,
                fingerX = rawX,
                fingerY = rawY,
                settings = cornerSettings,
                density = density,
                progressive = true,
                activationRadDist = menuActivationRadDist,
            )
        }
        val nowMs = SystemClock.uptimeMillis()
        for (layer in 0 until cornerSettings.enabledLayerCount) {
            setLayerTarget(layer, if (layer < next) 1f else 0f, nowMs)
        }
        activeLayerCount = next
    }

    private fun updateInteraction(anchor: CornerAnchor, rawX: Float, rawY: Float, eventTime: Long) {
        val (anchorX, anchorY) = anchorCenter(anchor)
        val screenW = width.toFloat()
        val screenH = height.toFloat()
        val editMode = sessionMode == SessionMode.EDIT
        val slots = effectiveSlots(anchor)

        updateActiveLayerCount(anchor, anchorX, anchorY, rawX, rawY)

        val onEditButton = CornerRadialMenuGeometry.isEditButtonHit(
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            settings = cornerSettings,
            fingerX = rawX,
            fingerY = rawY,
            density = density,
        )
        highlightedEditButton = onEditButton
        if (onEditButton) {
            highlightedSlot = -1
            lastHapticHighlightedSlot = -1
            highlightedShortcutIndex = -1
            lastHapticHighlightedShortcutIndex = -1
            hideShortcutSubMenu()
            syncSlotPressTracking(-1, eventTime)
            if (!editModeEntered) {
                sessionMode = SessionMode.EDIT
                editModeEntered = true
                activeLayerCount = cornerSettings.enabledLayerCount
                HapticHelper.gestureStart(this, settings)
            }
            return
        }

        if (shortcutSubMenuVisible && shortcutSubMenuSlot >= 0) {
            val layout = shortcutSubMenuLayout
            val slop = fingerSubMenuSlopPx()
            val slotAtFinger = resolveSlotAtFinger(anchor, rawX, rawY, editMode, slots)
            val onSubMenu = layout?.containsFinger(rawX, rawY, slop) == true
            val onSlot = slotAtFinger == shortcutSubMenuSlot
            if (onSubMenu || onSlot) {
                highlightedSlot = shortcutSubMenuSlot
                val subIndex = if (onSubMenu) layout.indexAt(rawX, rawY, slop) else -1
                highlightedShortcutIndex = subIndex
                if (subIndex >= 0) {
                    if (subIndex != shortcutPressIndex) {
                        shortcutPressIndex = subIndex
                        shortcutPressDownTime = eventTime
                        scheduleShortcutHold(subIndex)
                    }
                } else {
                    shortcutPressIndex = -1
                    shortcutPressDownTime = 0L
                    cancelShortcutHold(disarm = true)
                }
                if (highlightedShortcutIndex >= 0) {
                    maybeHapticForShortcutChange(highlightedShortcutIndex)
                }
                syncSlotPressTracking(shortcutSubMenuSlot, eventTime)
                return
            }
            hideShortcutSubMenu()
        }

        val slot = resolveSlotAtFinger(
            anchor = anchor,
            rawX = rawX,
            rawY = rawY,
            editMode = editMode,
            slots = slots,
        )
        if (slot != null) {
            if (shortcutSubMenuVisible && slot != shortcutSubMenuSlot) {
                hideShortcutSubMenu()
            }
            highlightedSlot = slot
            if (slot != hintRingSlot) {
                hintRingSlot = slot
                hintRingEnteredAt = SystemClock.uptimeMillis()
            }
            highlightedShortcutIndex = -1
            lastHapticHighlightedShortcutIndex = -1
            maybeHapticForSlotChange(slot)
            syncSlotPressTracking(slot, eventTime)
            return
        }

        highlightedSlot = if (shortcutSubMenuVisible && shortcutSubMenuSlot >= 0) {
            shortcutSubMenuSlot
        } else {
            -1
        }
        lastHapticHighlightedSlot = -1
        highlightedShortcutIndex = -1
        lastHapticHighlightedShortcutIndex = -1
        if (!shortcutSubMenuVisible) {
            syncSlotPressTracking(-1, eventTime)
        }
        val inSubMenu = shortcutSubMenuVisible &&
            shortcutSubMenuLayout?.containsFinger(rawX, rawY, fingerSubMenuSlopPx()) == true
        if (cornerSettings.cancelOutsideWheel &&
            !editMode &&
            !inSubMenu &&
            CornerWheelLayout.isOutsideWheel(
                anchor = anchor,
                anchorX = anchorX,
                anchorY = anchorY,
                fingerX = rawX,
                fingerY = rawY,
                screenWidth = screenW,
                screenHeight = screenH,
                settings = cornerSettings,
                density = density,
            )
        ) {
            highlightedEditButton = false
            return
        }

        if (isFingerInInnerZone(anchor, rawX, rawY)) {
            return
        }
    }

    private fun releaseLayerCount(): Int {
        var count = menuActiveLayerCount()
        if (isProgressiveReveal() && highlightedSlot >= 0) {
            count = maxOf(
                count,
                CornerRadialMenuCodec.layerOf(
                    highlightedSlot,
                    cornerSettings.normalizedLayerSlotCounts,
                ) + 1,
            )
        }
        return count
    }

    private fun maybeHapticForSlotChange(slot: Int) {
        if (isMenuRevealing()) return
        if (slot == lastHapticHighlightedSlot) return
        lastHapticHighlightedSlot = slot
        if (slot < 0) return
        HapticHelper.appTick(this, settings)
    }

    private fun maybeHapticForShortcutChange(index: Int) {
        if (isMenuRevealing()) return
        if (index == lastHapticHighlightedShortcutIndex) return
        lastHapticHighlightedShortcutIndex = index
        if (index < 0) return
        HapticHelper.appTick(this, settings)
    }

    private fun rebuildShortcutSubMenuLayout(anchor: CornerAnchor, slot: Int) {
        val items = cornerSettings.slotSubMenuFor(anchor, slot).items
        if (items.isEmpty()) {
            shortcutSubMenuLayout = null
            return
        }
        val (anchorX, anchorY) = anchorCenter(anchor)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f * density }
        val textWidths = items.map { action ->
            val label = com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionLabel
                ?.invoke(context, action).orEmpty()
            textPaint.measureText(label)
        }
        shortcutSubMenuLayout = CornerShortcutSubMenuLayoutCalculator.build(
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            slotIndex = slot,
            settings = cornerSettings,
            density = density,
            revealProgress = menuRevealProgress,
            items = items,
            textWidthsPx = textWidths,
            screenWidth = width.toFloat(),
        )
    }

    private fun resolveSlotAt(anchor: CornerAnchor, rawX: Float, rawY: Float): Int {
        val (anchorX, anchorY) = anchorCenter(anchor)
        return CornerRadialMenuGeometry.slotIndexAt(
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            fingerX = rawX,
            fingerY = rawY,
            settings = cornerSettings,
            density = density,
            // 必须和绘制 / 移动高亮用同一份槽位表：自动填充出来的格子不是 None，
            // 用原始槽位会让这些格子被 slotIndexAt 跳过，松手就解析成 -1（表现为"点了没反应"）。
            slots = effectiveSlots(anchor),
            editMode = sessionMode == SessionMode.EDIT,
            activeLayerCount = releaseLayerCount(),
            revealProgress = menuRevealProgress,
        ) ?: -1
    }

    private fun isFingerInInnerZone(anchor: CornerAnchor, rawX: Float, rawY: Float): Boolean {
        val (anchorX, anchorY) = anchorCenter(anchor)
        return CornerWheelLayout.isInInnerZone(anchorX, anchorY, rawX, rawY, cornerSettings, density)
    }

    private fun isFingerOutsideWheel(anchor: CornerAnchor, rawX: Float, rawY: Float): Boolean {
        if (shortcutSubMenuVisible &&
            shortcutSubMenuLayout?.containsFinger(rawX, rawY, fingerSubMenuSlopPx()) == true
        ) {
            return false
        }
        val (anchorX, anchorY) = anchorCenter(anchor)
        return CornerWheelLayout.isOutsideWheel(
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            fingerX = rawX,
            fingerY = rawY,
            screenWidth = width.toFloat(),
            screenHeight = height.toFloat(),
            settings = cornerSettings,
            density = density,
        )
    }

    private fun executeAction(
        action: GestureAction,
        anchor: CornerAnchor,
        rawX: Float,
        rawY: Float,
        longPressArmed: Boolean = false,
    ) {
        gestureRunner.run(action, settings, longPressArmed, rawX, rawY, anchor.toPanelSide())
    }

    private fun syncSlotPressTracking(slot: Int, eventTime: Long) {
        if (isMenuRevealing()) {
            if (slot < 0) {
                cancelSlotLongPress()
                slotPressIndex = -1
                slotPressDownTime = 0L
            }
            return
        }
        if (slot >= 0) {
            if (slot != slotPressIndex) {
                slotPressIndex = slot
                slotPressDownTime = eventTime
                scheduleSlotLongPress(slot)
            }
        } else {
            cancelSlotLongPress()
            if (!shortcutSubMenuVisible) {
                slotPressIndex = -1
                slotPressDownTime = 0L
            }
        }
    }

    private fun scheduleSlotLongPress(slot: Int) {
        cancelSlotLongPress()
        if (isMenuRevealing()) return
        if (sessionMode == SessionMode.EDIT) return
        val anchor = activeAnchor ?: return
        val subMenu = cornerSettings.slotSubMenuFor(anchor, slot)
        val hasSubMenu = subMenu.isActive()
        // 自动填充出来的格子也要有长按（小窗 / 二级菜单），所以读填充后的表。
        val action = effectiveSlots(anchor).getOrElse(slot) { GestureAction.None }
        val launchPolicyTrack = settings.launchPolicyLongPressEligible() && action.usesLaunchPolicy()
        if (!hasSubMenu && !launchPolicyTrack) return
        slotLongPressTrackingIndex = slot
        val runnable = Runnable {
            val tracking = slotLongPressTrackingIndex
            if (tracking < 0) return@Runnable
            if (hasSubMenu) {
                showShortcutSubMenu(anchor, tracking)
            }
            if (launchPolicyTrack) {
                slotLongPressArmed = true
            }
            // 这是"按住到点"的提示，归「长按振动」；以前挂在 longThreshold 上，
            // 结果是用户打开「长按振动」没反应、关掉「长滑距离振动」反而把它一起关了。
            HapticHelper.longPress(this, settings)
            invalidate()
        }
        slotLongPressRunnable = runnable
        postDelayed(runnable, settings.effectiveLongPressDurationMs().toLong())
    }

    private fun cancelSlotLongPress() {
        slotLongPressRunnable?.let { removeCallbacks(it) }
        slotLongPressRunnable = null
        slotLongPressTrackingIndex = -1
        slotLongPressArmed = false
    }

    private fun slotLongPressTriggered(event: MotionEvent, slot: Int, action: GestureAction): Boolean {
        if (slotLongPressArmed) return true
        if (!settings.launchPolicyLongPressEligible() || !action.usesLaunchPolicy()) return false
        if (slotPressIndex < 0 || slotPressIndex != slot) return false
        return event.eventTime - slotPressDownTime >= settings.effectiveLongPressDurationMs()
    }

    private fun GestureAction.usesLaunchPolicy(): Boolean = when (this) {
        is GestureAction.LaunchApp -> windowMode.followsGlobalPolicy
        is GestureAction.LaunchShortcut -> true
        else -> false
    }

    private fun anchorCenter(anchor: CornerAnchor): Pair<Float, Float> {
        val offsetX = cornerSettings.cornerOffsetXDp * density
        val offsetY = cornerSettings.cornerOffsetYDp * density
        return when (anchor) {
            CornerAnchor.LEFT -> offsetX to (height.toFloat() - offsetY)
            CornerAnchor.RIGHT -> (width.toFloat() - offsetX) to (height.toFloat() - offsetY)
        }
    }

    fun handlePinnedTouchEvent(event: MotionEvent): Boolean = handlePinnedTouch(event)

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = when {
            wheelPinned -> handlePinnedTouch(event)
            !isSessionActive() -> false
            else -> handleTouch(event)
        }
        if (handled && event.actionMasked == MotionEvent.ACTION_UP) {
            performClick()
        }
        return handled
    }

    private fun handlePinnedTouch(event: MotionEvent): Boolean {
        if (dismissing) return false
        val anchor = activeAnchor ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 反馈：编辑模式是"钉住的轮盘"，触点走的是这里而不是 handleTouch，
                // 所以拖动换位必须也在这一条链路上调度。
                if (sessionMode == SessionMode.EDIT) {
                    scheduleSlotDrag(anchor, event.rawX, event.rawY)
                }
                updateInteraction(anchor, event.rawX, event.rawY, event.eventTime)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragSlot >= 0 || dragging) {
                    updateSlotDrag(anchor, event.rawX, event.rawY)
                    invalidate()
                    return true
                }
                updateInteraction(anchor, event.rawX, event.rawY, event.eventTime)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // 只有长按成立（dragging）才当拖动收尾；短按必须回到 handleRelease，
                // 否则编辑模式下点槽位永远进不去选择页（反馈回归）。
                if (dragging) {
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        cancelSlotDrag(clearHighlight = true)
                    } else {
                        finishSlotDrag(anchor)
                    }
                    return true
                }
                if (dragSlot >= 0) cancelSlotDrag(clearHighlight = true)
                return handleRelease(anchor, event, fromPinned = true)
            }
        }
        return false
    }

    private fun landscapeSlopScale(): Float {
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        return if (landscape && cornerSettings.landscapePreventFalseTouch) 1.35f else 1f
    }

    private fun drawBackgroundMask(canvas: Canvas, progress: Float) {
        if (progress <= 0.01f) return
        val spec = OverlayMaterialSpec.fromContext(context)
        val isDark = OverlayPanelTheme.isDarkTheme(context)
        fullScreenBounds.set(0f, 0f, width.toFloat(), height.toFloat())
        val followGlobal = cornerSettings.followGlobalMaterial
        // 关掉「跟随全局」后，模糊与遮罩只认角落自己的设置：全屏虚化那层不能再漏进来。
        val blurEnabled = if (followGlobal) {
            spec.backdropBlurEnabled
        } else {
            cornerSettings.backgroundStyle == CornerGestureSettings.BACKGROUND_BLUR
        }
        // 「仅轮盘区域模糊」的边界 = 交给系统的模糊矩形，而不是画布裁剪：
        // 系统只按 drawable 的 bounds 合成模糊，canvas.clipPath 裁不到它。
        val wheelAnchor = activeAnchor
        val wheelOnly = cornerSettings.blurWheelOnly && wheelAnchor != null
        var wheelCenterX = 0f
        var wheelCenterY = 0f
        var wheelRadius = 0f
        if (wheelOnly && wheelAnchor != null) {
            val (cx, cy) = anchorCenter(wheelAnchor)
            wheelCenterX = cx
            wheelCenterY = cy
            wheelRadius = CornerWheelLayout.wheelOuterEdgeDp(cornerSettings) * density +
                12f * density
        }
        val blurRadiusPx = if (followGlobal) {
            spec.backdropBlurRadiusPx(density)
        } else {
            (cornerSettings.blurDp * density).toInt().coerceAtLeast(1)
        }
        val tintColor = if (followGlobal) {
            spec.backdropDimColor(alphaScale = 1f)
        } else {
            Color.argb(
                (255f * cornerSettings.dimPercent / 100f).toInt().coerceIn(0, 255),
                0, 0, 0,
            )
        }
        val blurDrawn = if (blurEnabled) {
            val blurBounds = if (wheelOnly) {
                RectF(
                    wheelCenterX - wheelRadius,
                    wheelCenterY - wheelRadius,
                    wheelCenterX + wheelRadius,
                    wheelCenterY + wheelRadius,
                )
            } else {
                fullScreenBounds
            }
            // 轮盘是圆的，用外接框 + 半径做圆角，近似成圆；这样系统只糊这一块。
            frostedGlassDrawable.draw(
                canvas = canvas,
                bounds = blurBounds,
                cornerRadiusPx = if (wheelOnly) wheelRadius else 0f,
                blurRadiusPx = blurRadiusPx,
                tintColor = tintColor,
                alpha = progress,
                enabled = true,
            )
        } else {
            false
        }
        if (!blurDrawn) {
            val dimPercent = if (followGlobal) spec.backdropDimPercent else cornerSettings.dimPercent
            val alpha = (255f * dimPercent / 100f * progress).toInt().coerceIn(0, 255)
            if (alpha > 0) {
                // 遮罩是我们自己画的，画布裁剪对它有效；仅轮盘时把暗色也收进圆里。
                val clipSave = if (wheelOnly) {
                    canvas.save()
                    maskPath.reset()
                    maskPath.addCircle(
                        wheelCenterX,
                        wheelCenterY,
                        wheelRadius,
                        android.graphics.Path.Direction.CW,
                    )
                    canvas.clipPath(maskPath)
                    canvas.save()
                } else {
                    -1
                }
                dimPaint.color = Color.BLACK
                dimPaint.alpha = alpha
                canvas.drawRect(fullScreenBounds, dimPaint)
                if (clipSave >= 0) canvas.restoreToCount(clipSave)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!menuActive) return
        val anchor = activeAnchor ?: return
        val (anchorX, anchorY) = anchorCenter(anchor)
        val hintRing = hintRingProgress()
        val (modeSuffix, modePip) = hintLongPressMode()
        val nowMs = SystemClock.uptimeMillis()
        var progressiveAnimating = false
        var highestVisibleLayerCount = 0
        for (layer in 0 until cornerSettings.enabledLayerCount) {
            val lp = layerProgress(layer, nowMs)
            if (layerAnimStartMs[layer] > 0L) {
                progressiveAnimating = true
            }
            if (lp > 0.01f) {
                highestVisibleLayerCount = layer + 1
            }
        }
        // 按住期间逐帧刷新（进度线按"按住时长"实时推进）
        if (hintRing in 0f..0.999f || progressiveAnimating) postInvalidateOnAnimation()
        drawBackgroundMask(canvas, (menuRevealProgress / 0.55f).coerceIn(0f, 1f))
        val subMenuItems = if (shortcutSubMenuVisible && shortcutSubMenuSlot >= 0) {
            cornerSettings.slotSubMenuFor(anchor, shortcutSubMenuSlot).items
        } else {
            emptyList()
        }
        val baseDisplayLayers = CornerRadialMenuGeometry.displayLayerCount(
            activeLayerCount = menuActiveLayerCount(),
            highlightedSlot = highlightedSlot,
            maxLayerCount = cornerSettings.enabledLayerCount,
            slotCounts = cornerSettings.normalizedLayerSlotCounts,
        )
        CornerRadialMenuRenderer.draw(
            context = context,
            canvas = canvas,
            anchor = anchor,
            anchorX = anchorX,
            anchorY = anchorY,
            settings = cornerSettings,
            slots = effectiveSlots(anchor),
            highlightedSlot = highlightedSlot,
            highlightedEditButton = highlightedEditButton,
            editMode = sessionMode == SessionMode.EDIT,
            activeLayerCount = maxOf(baseDisplayLayers, highestVisibleLayerCount),
            density = density,
            revealProgress = menuRevealProgress,
            layerRevealProgress = { layer -> layerProgress(layer, nowMs) },
            globalIconShape = settings.globalIconShape,
            hintIconSizeDp = cornerSettings.selectedHintIconSizeDp,
            activityShortcuts = settings.activityShortcuts,
            shellCommands = settings.shellCommands,
            appRepository = appRepository,
            shortcutSubMenuItems = subMenuItems,
            shortcutSubMenuLayout = if (shortcutSubMenuVisible) shortcutSubMenuLayout else null,
            highlightedShortcutIndex = highlightedShortcutIndex,
            shortcutSubMenuRevealProgress = shortcutSubMenuRevealProgress,
            longPressRingProgress = hintRing,
            hintLabelSuffix = modeSuffix,
            hintPipArmed = modePip,
            slotOffsetPx = { slot -> slotOffsets[slot] ?: Offset.Zero },
            hiddenSlot = when {
                dragging -> dragSlot
                settleProgress < 1f -> settleToSlot
                else -> -1
            },
            // 反馈 #9：命中提示卡片按日夜换配色（日间浅底深字）。
            isDark = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES,
        )
        drawSlotDragOverlay(canvas, anchor, anchorX, anchorY)
    }

    /** 拖动中的"跟手图标"（反馈 #9 / #4）：位置偏移由渲染器负责。 */
    private fun drawSlotDragOverlay(
        canvas: Canvas,
        anchor: CornerAnchor,
        anchorX: Float,
        anchorY: Float,
    ) {
        if (dragging && dragSlot >= 0) {
            val action = effectiveSlots(anchor).getOrElse(dragSlot) { GestureAction.None }
            drawFloatingSlotIcon(
                canvas = canvas,
                action = action,
                centerX = dragX,
                centerY = dragY,
                alpha = 255,
                scale = 1.12f,
            )
            return
        }
        if (settleProgress >= 1f || settleAction is GestureAction.None) return
        val t = settleProgress.coerceIn(0f, 1f)
        drawFloatingSlotIcon(
            canvas = canvas,
            action = settleAction,
            centerX = settleFrom.x + (settleTo.x - settleFrom.x) * t,
            centerY = settleFrom.y + (settleTo.y - settleFrom.y) * t,
            alpha = (255 * (1f - t * 0.15f)).toInt().coerceIn(0, 255),
            scale = 1.12f - 0.12f * t,
        )
    }
    private fun drawFloatingSlotIcon(
        canvas: Canvas,
        action: GestureAction,
        centerX: Float,
        centerY: Float,
        alpha: Int,
        scale: Float,
    ) {
        if (action is GestureAction.None) return
        val radius = CornerRadialMenuGeometry.bubbleRadiusPx(cornerSettings, density, 0)
        val sizePx = (radius * 1.5f * scale).toInt().coerceAtLeast(12)
        val bitmap = CornerSlotIconBitmap.get(
            context = context,
            action = action,
            sizePx = sizePx,
            tintArgb = 0xFFFFFFFF.toInt(),
            activityShortcuts = settings.activityShortcuts,
            shellCommands = settings.shellCommands,
            appRepository = appRepository,
        )
        val half = sizePx / 2f
        floatingIconPaint.isFilterBitmap = true
        floatingIconPaint.alpha = alpha
        canvas.drawBitmap(bitmap, centerX - half, centerY - half, floatingIconPaint)
    }

    private val floatingIconPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 长按到时间后名字后缀与"小窗"角标：目标形态由启动策略决定。
     * 全屏 → "-全屏"、不画角标；小窗 → "-小窗" + 图标右下角画中画角标。
     */
    private fun hintLongPressMode(): Pair<String, Boolean> {
        // 不再要求"小窗功能已开"：到时间就把目标形态写出来（小窗没开时就是 -全屏），
        // 这样用户能立刻看到长按到底会发生什么。PiP 角标只在目标是小窗时才画。
        return if (settings.shouldLaunchFullscreen(longPressTriggered = true)) {
            context.getString(R.string.fv_hint_suffix_fullscreen) to false
        } else {
            context.getString(R.string.fv_hint_suffix_free_window) to true
        }
    }

    /**
     * 提示卡片里图标外圈的进度（0..1）；**-1 = 不画**。
     *
     * 就是"按住这个槽位多久了"的长按倒计时：按下开始走、走满停住、抬手消失。
     * 与快捷轮盘提示条里那条线同源同时长（`effectiveLongPressDurationMs()`）。
     */
    private fun hintRingProgress(): Float {
        if (sessionMode == SessionMode.EDIT) return -1f
        val slot = hintRingSlot
        if (slot < 0 || slot != highlightedSlot) return -1f
        val anchor = activeAnchor ?: return -1f
        // 与绘制 / 命中共用同一份表，自动填充的格子同样有长按进度环。
        val action = effectiveSlots(anchor).getOrElse(slot) { GestureAction.None }
        if (action is GestureAction.None) return -1f
        val hasSubMenu = cornerSettings.slotSubMenuFor(anchor, slot).isActive()
        // 有二级菜单时，长按本身就是有效操作（展开子盘），无论动作类型都画蓝环；
        // 没有子菜单时仍只给「长按会改变启动方式」的槽位画。
        if (!hasSubMenu && !settings.launchPolicyLongPressEligible()) return -1f
        if (!hasSubMenu && !action.usesLaunchPolicy()) return -1f
        val elapsed = SystemClock.uptimeMillis() - hintRingEnteredAt
        if (elapsed < 0) return -1f
        val duration = settings.effectiveLongPressDurationMs().coerceAtLeast(1)
        return (elapsed.toFloat() / duration).coerceIn(0f, 1f)
    }
}
