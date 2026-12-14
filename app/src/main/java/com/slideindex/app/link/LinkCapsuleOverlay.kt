package com.slideindex.app.link

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.ScreenOffDismissReceiver
import com.slideindex.app.overlay.WindowAttachment
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 剪贴板命中「链接分发规则」后贴在屏幕边缘的胶囊消息。
 *
 * 一条胶囊 = 一个命中的规则（图标 + 规则名）。同一次复制命中多条规则时，全部按队列依次弹出
 * （纵向排列、错开入场），点哪条就执行哪条规则。
 *
 * 与 [AppMessageReturnChip][com.slideindex.app.message.AppMessageReturnChip] 同一套位置模型：
 * - 只在左右两侧贴边（拖动松手后吸附到更近的一侧）；
 * - 纵向位置存成"可用高度的百分比"，换分辨率/横竖屏都不会跑出屏幕；
 * - **长按整体拖动**才开始移动，单击仍然是"执行规则"，两者不会打架：
 *   长按计时不放在受限制的指针作用域里等超时，而是用主线程 postDelayed；
 *   长按成立先震一下，随后吞掉剩余事件，松手不会再触发点击。
 */
/** 每条胶囊错开的入场间隔（内部常量，未开放设置）。 */
/**
 * 滑入方向 → 起始位移（dp）。`innerSign` = 贴右边时 +1、贴左边时 -1。
 *
 * 负值表示"从内侧出发"（需要窗口对应侧留白）；正值表示"从边外滑进来"
 * （超出窗口的部分会被裁掉，视觉上就是"从屏幕边缘后面出来"）。
 */
private fun slideOffsetDp(
    direction: LinkCapsuleAnimationDirection,
    innerSign: Float,
): Pair<Float, Float> = when (direction) {
    LinkCapsuleAnimationDirection.AUTO,
    LinkCapsuleAnimationDirection.INNER_TO_OUTER -> -24f * innerSign to 0f
    LinkCapsuleAnimationDirection.OUTER_TO_INNER -> 24f * innerSign to 0f
    LinkCapsuleAnimationDirection.LEFT_TO_RIGHT -> -24f to 0f
    LinkCapsuleAnimationDirection.RIGHT_TO_LEFT -> 24f to 0f
    LinkCapsuleAnimationDirection.TOP_TO_BOTTOM -> 0f to -24f
    LinkCapsuleAnimationDirection.BOTTOM_TO_TOP -> 0f to 24f
}

/**
 * 单条退场时长（毫秒）。比入场短：退场要"干净利落"，等太久会挡住下一次命中。
 */
private const val EXIT_DURATION_MS = 190L

object LinkCapsuleOverlay {

    private const val TAG = "LinkCapsule"


    private val mainHandler = Handler(Looper.getMainLooper())
    private val positionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val offersState = mutableStateOf<List<LinkRuleCapsuleOffer>>(emptyList())
    private val onRightEdge = mutableStateOf(true)
    private val draggingState = mutableStateOf(false)

    /** 胶囊外观（尺寸 / 队列间距 / 显示内容）；进页面时异步读一次。 */
    private val capsuleSettings = mutableStateOf(LinkCapsuleSettings())

    private var windowManager: WindowManager? = null
    private val attachment = WindowAttachment("link-rule-capsule")
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var screenOffReceiver: ScreenOffDismissReceiver? = null

    private var screenWidthPx = 0
    private var screenHeightPx = 0
    private var storedOnRight = true
    private var storedYFraction = 0.5f

    private var dragX = 0f
    private var dragY = 0f
    private var isDragging = false
    private var isSettling = false
    private var dismissRunnable: Runnable? = null

    /** 正在播退出动画（窗口还没摘掉）。 */
    private val exitingState = mutableStateOf(false)
    private var exitRemovalRunnable: Runnable? = null

    /** 依次弹出的一批：以最后一次 show 为准，旧的那批直接替换（避免刷屏叠几十条）。 */
    fun show(
        context: Context,
        offers: List<LinkRuleCapsuleOffer>,
    ) {
        if (offers.isEmpty()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, offers) }
            return
        }
        offersState.value = offers
        // 位置是异步读的：先按上一次缓存的位置摆放，读到最新值后再校正一次。
        val appContext = context.applicationContext
        positionScope.launch {
            val (right, fraction) = runCatching {
                LinkRuleRepository.readCapsulePosition(appContext)
            }.getOrElse { true to 0.5f }
            val appearance = runCatching {
                LinkRuleRepository.readCapsuleSettings(appContext)
            }.getOrElse { LinkCapsuleSettings() }
            withContext(Dispatchers.Main) {
                storedOnRight = right
                storedYFraction = fraction.coerceIn(0f, 1f)
                onRightEdge.value = right
                capsuleSettings.value = appearance
                applyPosition(immediate = true)
            }
        }
        // 新一批胶囊到达时若正在播退场 → 取消退场，回到展示态。
        exitRemovalRunnable?.let(mainHandler::removeCallbacks)
        exitRemovalRunnable = null
        exitingState.value = false
        if (!ensureWindow(context)) {
            offersState.value = emptyList()
            return
        }
        // 先按"上次记住的位置"立刻显形：异步读设置可能要几十毫秒，等它回来再显形的话，
        // 条目入场动画已经跑掉一截，用户看到的是"从半路开始"（这也正是"退出比进入顺"的一半原因）。
        applyPosition(immediate = true)
        // WRAP_CONTENT 的首帧尺寸要等布局完成，量出来之后才能按真实宽高夹取位置。
        composeView?.post { applyPosition(immediate = true) }
        scheduleAutoDismiss()
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        dismissRunnable?.let(mainHandler::removeCallbacks)
        dismissRunnable = null
        // 有内容就先播退出动画（一起退 / 依次退），播完再摘窗口。
        val items = offersState.value
        if (composeView != null && items.isNotEmpty() && !exitingState.value) {
            exitingState.value = true
            val snapshot = capsuleSettings.value
            val stagger = if (snapshot.exitMode == LinkCapsuleExitMode.SEQUENTIAL) {
                snapshot.staggerMs.toLong()
            } else {
                0L
            }
            // 总时长 = 单条退出 + 依次退出的错开总量（留 40ms 余量）。
            val total = EXIT_DURATION_MS + stagger * (items.size - 1).coerceAtLeast(0) + 40L
            val runnable = Runnable { detachWindow() }
            exitRemovalRunnable = runnable
            mainHandler.postDelayed(runnable, total)
            return
        }
        detachWindow()
    }

    /** 真正摘掉窗口（退出动画播完 / 本来就没内容时调用）。 */
    private fun detachWindow() {
        exitRemovalRunnable?.let(mainHandler::removeCallbacks)
        exitRemovalRunnable = null
        exitingState.value = false
        offersState.value = emptyList()
        val view = composeView ?: return
        val owner = composeOwner
        composeView = null
        composeOwner = null
        layoutParams = null
        windowManager = null
        screenOffReceiver?.unregister()
        screenOffReceiver = null
        runCatching { attachment.detach() }
        runCatching { OverlayCompose.disposeComposeView(view) }
        owner?.destroy()
        isDragging = false
        isSettling = false
        draggingState.value = false
    }

    val isShowing: Boolean get() = composeView != null && offersState.value.isNotEmpty()

    private fun ensureWindow(context: Context): Boolean {
        if (composeView != null) return true
        val host = MessageOverlayHost.resolveHostContext(context) ?: run {
            Log.w(TAG, "no overlay host")
            return false
        }
        val wm = host.getSystemService(WindowManager::class.java) ?: return false
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(host, owner).apply {
            isClickable = true
            isFocusable = false
            setContent {
                OverlayAwareModuleTheme {
                    val offers = offersState.value
                    if (offers.isNotEmpty()) {
                        CapsuleStack(
                            offers = offers,
                            onRightEdge = onRightEdge.value,
                            settings = capsuleSettings.value,
                            exiting = exitingState.value,
                            onSelect = { offer ->
                                mainHandler.post {
                                    LinkCapsuleNotifier.execute(
                                        context = context.applicationContext,
                                        ruleId = offer.ruleId,
                                        text = offer.text,
                                        sourcePackage = offer.sourcePackage,
                                    )
                                    dismiss()
                                }
                            },
                            onDragStart = ::onDragStart,
                            onDragBy = ::onDragBy,
                            onDragEnd = ::onDragEnd,
                        )
                    }
                }
            }
        }
        val params = buildLayoutParams(host)
        layoutParams = params
        val added = attachment.attach(
            WindowAttachment.fromWindowManager(wm),
            view,
            params,
        )
        if (!added) {
            Log.w(TAG, "attach failed")
            layoutParams = null
            OverlayCompose.disposeComposeView(view)
            owner.destroy()
            return false
        }
        windowManager = wm
        composeView = view
        composeOwner = owner
        screenOffReceiver = ScreenOffDismissReceiver { dismiss() }.also { it.register(host) }
        return true
    }

    private fun buildLayoutParams(host: Context): WindowManager.LayoutParams {
        val (widthPx, heightPx) = OverlayScreenMetrics.sizePx(host)
        screenWidthPx = widthPx
        screenHeightPx = heightPx
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            OverlayWindowTypes.overlayWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // 贴右边时首帧先放到屏幕外，等 WRAP_CONTENT 量出宽度再落到 maxX。
            // 这段时间窗口必须**不可见**：否则会先渲染一帧"在屏幕外/错位"的内容，
            // 再瞬移到正确位置，看起来就是"弹出来时闪一下"。
            x = if (storedOnRight) screenWidthPx else 0
            y = (screenHeightPx * storedYFraction).roundToInt()
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
            alpha = 0f
        }
    }

    private fun applyPosition(immediate: Boolean = false) {
        if (!immediate && (isDragging || isSettling)) return
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val maxX = (screenWidthPx - view.width).coerceAtLeast(0)
        val maxY = (screenHeightPx - view.height).coerceAtLeast(0)
        params.x = if (storedOnRight) maxX else 0
        params.y = (maxY * storedYFraction).roundToInt().coerceIn(0, maxY)
        // 位置算好之后才显形（首帧 alpha = 0），避免"错位一帧再瞬移"。
        // 只有拿到真实宽度（>0）时才算"位置算好"：attach 后立刻调用的那次 width 还是 0，
        // 此时 maxX = 屏宽，显形会正好露出"在屏幕外"的那一帧。
        if (params.alpha < 1f && view.width > 0) params.alpha = 1f
        runCatching { wm.updateViewLayout(view, params) }
        onRightEdge.value = storedOnRight
    }

    private fun scheduleAutoDismiss() {
        dismissRunnable?.let(mainHandler::removeCallbacks)
        val runnable = Runnable {
            // 拖动/吸附期间不消失：用户正在摆位置。
            if (isDragging || isSettling) {
                scheduleAutoDismiss()
            } else {
                dismiss()
            }
        }
        dismissRunnable = runnable
        val delayMs = (capsuleSettings.value.dismissSeconds * 1000L)
            .toLong()
            .coerceAtLeast(500L)
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun onDragStart() {
        if (isSettling) return
        isDragging = true
        draggingState.value = true
        dragX = layoutParams?.x?.toFloat() ?: 0f
        dragY = layoutParams?.y?.toFloat() ?: 0f
        dismissRunnable?.let(mainHandler::removeCallbacks)
        dismissRunnable = null
    }

    private fun onDragBy(dx: Float, dy: Float) {
        if (!isDragging || isSettling) return
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val maxX = (screenWidthPx - view.width).coerceAtLeast(0)
        val maxY = (screenHeightPx - view.height).coerceAtLeast(0)
        // 浮点累加：慢速拖动时每帧不足 1px 的位移不会被逐个四舍五入吃掉。
        dragX = (dragX + dx).coerceIn(0f, maxX.toFloat())
        dragY = (dragY + dy).coerceIn(0f, maxY.toFloat())
        params.x = dragX.roundToInt()
        params.y = dragY.roundToInt()
        runCatching { wm.updateViewLayout(view, params) }
        onRightEdge.value = params.x + view.width / 2f >= screenWidthPx / 2f
    }

    private fun onDragEnd() {
        if (!isDragging) return
        isDragging = false
        isSettling = true
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        val maxX = (screenWidthPx - view.width).coerceAtLeast(0)
        val maxY = (screenHeightPx - view.height).coerceAtLeast(0)
        val right = params.x + view.width / 2f >= screenWidthPx / 2f
        val targetX = if (right) maxX else 0
        val targetY = params.y.coerceIn(0, maxY)
        params.x = targetX
        params.y = targetY
        runCatching { wm.updateViewLayout(view, params) }
        storedOnRight = right
        storedYFraction = if (maxY > 0) targetY.toFloat() / maxY else 0f
        onRightEdge.value = right
        isSettling = false
        draggingState.value = false
        // 记到链接分发那条 DataStore 里（同一份存储，不新增持久化容器，因此无需再登记备份）。
        val savedFraction = storedYFraction
        LinkCapsuleNotifier.persistPosition(view.context.applicationContext, right, savedFraction)
        scheduleAutoDismiss()
    }
}

/** 交给 [LinkCapsuleOverlay] 渲染的一条胶囊。 */
data class LinkRuleCapsuleOffer(
    val ruleId: String,
    val name: String,
    val icon: Bitmap?,
    val text: String,
    val sourcePackage: String,
)

@Composable
private fun CapsuleStack(
    offers: List<LinkRuleCapsuleOffer>,
    onRightEdge: Boolean,
    settings: LinkCapsuleSettings,
    exiting: Boolean,
    onSelect: (LinkRuleCapsuleOffer) -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val shape = if (onRightEdge) {
        RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)
    } else {
        RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp)
    }
    // 留白规则：只有位移会"移进窗口内部方向"时才需要留白，否则会被窗口边界裁掉
    // （表现成"凭空冒出来"）。
    // - 水平方向：胶囊贴哪边，内侧面就留 24dp（贴右留左、贴左留右，胶囊始终贴边）；
    // - 竖直方向：向上滑留顶部、向下滑留底部。
    val (offsetX, offsetY) = if (settings.animation == LinkCapsuleAnimation.SLIDE) {
        slideOffsetDp(settings.direction, if (onRightEdge) 1f else -1f)
    } else {
        0f to 0f
    }
    val verticalSlide = offsetY != 0f
    val padLeft = if (!verticalSlide && onRightEdge) 24.dp else 0.dp
    val padRight = if (!verticalSlide && !onRightEdge) 24.dp else 0.dp
    val padTop = if (verticalSlide && offsetY < 0f) 24.dp else 0.dp
    val padBottom = if (verticalSlide && offsetY > 0f) 24.dp else 0.dp
    Column(
        modifier = Modifier
            .padding(start = padLeft, end = padRight, top = padTop, bottom = padBottom)
            .clip(shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val touchSlop = viewConfiguration.touchSlop
                    var dragging = false
                    val longPressRunnable = Runnable {
                        if (!dragging) {
                            dragging = true
                            // 长按成立先震一下，明确进入"可拖动"状态。
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDragStart()
                        }
                    }
                    handler.postDelayed(longPressRunnable, viewConfiguration.longPressTimeoutMillis)
                    var totalDistance = 0f
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                handler.removeCallbacks(longPressRunnable)
                                if (dragging) onDragEnd()
                                break
                            }
                            val delta = change.position - change.previousPosition
                            totalDistance += delta.getDistance()
                            if (!dragging) {
                                // 长按成立前划走：当滚动/误触，取消计时但不动窗口。
                                if (totalDistance > touchSlop) {
                                    handler.removeCallbacks(longPressRunnable)
                                    break
                                }
                            } else {
                                change.consume()
                                if (delta != Offset.Zero) onDragBy(delta.x, delta.y)
                            }
                        }
                    } finally {
                        handler.removeCallbacks(longPressRunnable)
                        if (dragging) onDragEnd()
                    }
                }
            },
        verticalArrangement = Arrangement.spacedBy(settings.spacingDp.dp),
    ) {
        offers.forEachIndexed { index, offer ->
            CapsuleItem(
                offer = offer,
                index = index,
                onRightEdge = onRightEdge,
                settings = settings,
                exiting = exiting,
                onClick = { onSelect(offer) },
            )
        }
    }
}

@Composable
private fun CapsuleItem(
    offer: LinkRuleCapsuleOffer,
    index: Int,
    onRightEdge: Boolean,
    settings: LinkCapsuleSettings,
    exiting: Boolean,
    onClick: () -> Unit,
) {
    // 入场：Animatable 驱动，多条命中时按 index 错开（最多错 4 档，避免第九条等半秒）。
    // 用单个 0→1 进度统管 alpha/位移/缩放，三条曲线不会各跑各的（旧实现 alpha 与 scale
    // 是同一条 tween，但换上滑入/回弹后必须共用同一进度，否则位移与透明度会错拍）。
    val progress = remember(offer.ruleId) { Animatable(0f) }
    LaunchedEffect(offer.ruleId, settings.animation, exiting) {
        // 入场前先等两帧：窗口 attach + 首次组合 + 文本/图形的首帧栅格化都要时间，
        // 动画若在这之前启动，首个真正呈现的帧就已经在动画中段了（看起来像"跳一下"）。
        // 退场不需要等——那时窗口早就热了，这也是"退出更顺"的根因。
        if (!exiting) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
        }
        if (exiting) {
            // 退场：一起退 = 全部同时；依次退 = **先弹出的先退**（index 小的先走）。
            val stagger = if (settings.exitMode == LinkCapsuleExitMode.SEQUENTIAL) {
                settings.staggerMs.toLong()
            } else {
                0L
            }
            kotlinx.coroutines.delay(index * stagger)
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = EXIT_DURATION_MS.toInt(),
                    easing = CubicBezierEasing(0.4f, 0f, 1f, 1f),
                ),
            )
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        // 队列错开间隔可配（0 = 同时入场）；最多错 3 档，避免长间隔下末尾等太久。
        kotlinx.coroutines.delay(index.coerceAtMost(3) * settings.staggerMs.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = when (settings.animation) {
                // 滑入：位移走缓出曲线，末尾自然收住，不会"啪"地贴边。
                // 阻尼系数 = 1.0 时用"强减速"缓动（不回弹，和上一版观感一致）；
                // 调低后改用弹簧，产生可见回弹（越小弹得越明显）。
                LinkCapsuleAnimation.SLIDE ->
                    if (settings.damping >= 0.999f) {
                        tween(
                            durationMillis = 320,
                            easing = CubicBezierEasing(0.16f, 0.84f, 0.44f, 1f),
                        )
                    } else {
                        spring(
                            dampingRatio = settings.damping,
                            stiffness = Spring.StiffnessMedium,
                        )
                    }
                LinkCapsuleAnimation.FADE ->
                    if (settings.damping >= 0.999f) {
                        tween(
                            durationMillis = 260,
                            easing = CubicBezierEasing(0.2f, 0.8f, 0.3f, 1f),
                        )
                    } else {
                        spring(
                            dampingRatio = settings.damping,
                            stiffness = Spring.StiffnessMedium,
                        )
                    }
                // 缩放本来就走弹簧，直接吃阻尼设置。
                LinkCapsuleAnimation.SCALE ->
                    spring(
                        dampingRatio = settings.damping,
                        stiffness = Spring.StiffnessMediumLow,
                    )
            },
        )
    }
    // 方向解析：屏幕内侧为正、外侧为负（乘到 24dp 的位移上）。
    // AUTO / 自内向外 = 从内侧往边推（负偏移，需要窗口内侧留白）；
    // 自外向内 / 显式朝外 = 从边外滑进来（正偏移，超出窗口的部分被裁掉，正好是"从边缘后面出来"）。
    val horizontalInnerSign = if (onRightEdge) 1f else -1f
    val (slideOffsetX, slideOffsetY) = slideOffsetDp(settings.direction, horizontalInnerSign)
    val shape = if (onRightEdge) {
        RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 8.dp, bottomEnd = 8.dp)
    } else {
        RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp, topStart = 8.dp, bottomStart = 8.dp)
    }
    Row(
        modifier = Modifier
            .padding(end = if (onRightEdge) 0.dp else 6.dp, start = if (onRightEdge) 6.dp else 0.dp)
            .graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                alpha = p
                when (settings.animation) {
                    // 从屏幕内侧 24dp 处推到贴边位置（留白见 CapsuleStack 的 slideRoom），
                    // 同时 0.96→1 微缩放：位移 + 缩放一起收，比单纯位移"软"。
                    LinkCapsuleAnimation.SLIDE -> {
                        translationX = (1f - p) * slideOffsetX * density
                        translationY = (1f - p) * slideOffsetY * density
                        val s = 0.96f + 0.04f * p
                        scaleX = s
                        scaleY = s
                    }
                    // 淡入也补 0.98→1，避免"只剩透明度"的干硬感。
                    LinkCapsuleAnimation.FADE -> {
                        val s = 0.98f + 0.02f * p
                        scaleX = s
                        scaleY = s
                    }
                    LinkCapsuleAnimation.SCALE -> {
                        val s = 0.86f + 0.14f * p
                        scaleX = s
                        scaleY = s
                    }
                }
            }
            .clip(shape)
            .background(Color(0xF2252525))
            .semantics {
                contentDescription = offer.name
                onClick(label = offer.name) {
                    onClick()
                    true
                }
            }
            .clickable(onClick = onClick)
            .height(settings.sizeDp.dp)
            .padding(horizontal = settings.sizeDp.dp * 0.34f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(settings.sizeDp.dp * 0.22f),
    ) {
        val showIcon = settings.display != LinkCapsuleDisplay.NAME
        val showName = settings.display != LinkCapsuleDisplay.ICON
        if (showIcon) {
            CapsuleIcon(offer = offer, iconSizeDp = settings.sizeDp.dp * 0.5f)
        }
        if (showName) {
            Text(
                text = offer.name,
                color = Color.White,
                fontSize = (settings.sizeDp * 0.36f).sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CapsuleIcon(offer: LinkRuleCapsuleOffer, iconSizeDp: androidx.compose.ui.unit.Dp) {
    val bitmap: ImageBitmap? = offer.icon?.let { remember(it) { it.asImageBitmap() } }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .size(iconSizeDp)
                .clip(RoundedCornerShape(iconSizeDp * 0.28f)),
        )
    } else {
        Text(
            text = "🔗",
            fontSize = (iconSizeDp.value * 0.72f).sp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
