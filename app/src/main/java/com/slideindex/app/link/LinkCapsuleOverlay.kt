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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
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
private const val STAGGER_MS = 55L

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
        if (!ensureWindow(context)) {
            offersState.value = emptyList()
            return
        }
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
            x = if (storedOnRight) screenWidthPx else 0
            y = (screenHeightPx * storedYFraction).roundToInt()
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
            alpha = 1f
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
    // 滑入是把整条从屏幕内侧推到贴边位置；没有这块留白时，位移会被窗口边界裁掉，
    // 看起来就变成"凭空冒出来"。所以只在滑入模式下、朝屏幕内侧留 24dp。
    val slideRoom = if (settings.animation == LinkCapsuleAnimation.SLIDE) 24.dp else 0.dp
    Column(
        modifier = Modifier
            .padding(
                start = if (onRightEdge) slideRoom else 0.dp,
                end = if (onRightEdge) 0.dp else slideRoom,
            )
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
    onClick: () -> Unit,
) {
    // 入场：Animatable 驱动，多条命中时按 index 错开（最多错 4 档，避免第九条等半秒）。
    // 用单个 0→1 进度统管 alpha/位移/缩放，三条曲线不会各跑各的（旧实现 alpha 与 scale
    // 是同一条 tween，但换上滑入/回弹后必须共用同一进度，否则位移与透明度会错拍）。
    val progress = remember(offer.ruleId) { Animatable(0f) }
    LaunchedEffect(offer.ruleId, settings.animation) {
        progress.snapTo(0f)
        kotlinx.coroutines.delay(index.coerceAtMost(4) * STAGGER_MS)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = when (settings.animation) {
                // 滑入：位移走缓出曲线，末尾自然收住，不会"啪"地贴边。
                LinkCapsuleAnimation.SLIDE ->
                    tween(durationMillis = 220, easing = FastOutSlowInEasing)
                LinkCapsuleAnimation.FADE ->
                    tween(durationMillis = 180, easing = LinearOutSlowInEasing)
                // 缩放：带一点回弹，但不能太弹（dampingRatio 0.66 是"有弹性、不晃眼"的位置）。
                LinkCapsuleAnimation.SCALE ->
                    spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMediumLow)
            },
        )
    }
    val slideDirection = if (onRightEdge) 1f else -1f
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
                    // 从屏幕内侧 24dp 处推到贴边位置（留白见 CapsuleStack 的 slideRoom）。
                    LinkCapsuleAnimation.SLIDE ->
                        translationX = -(1f - p) * 24.dp.toPx() * slideDirection
                    LinkCapsuleAnimation.FADE -> Unit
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
