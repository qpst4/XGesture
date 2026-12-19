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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.message.MessageStyle
import com.slideindex.app.message.MessageThemeCatalog
import com.slideindex.app.message.effectiveSideBackgroundResId
import com.slideindex.app.message.messageThemeBackground
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.MessageGlassMaterial
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.ScreenOffDismissReceiver
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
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
 * 粒子聚合：「粒子从哪里来」的单位向量（相对胶囊中心）。
 *
 * 方向语义与滑入一致——粒子从**将要滑出去的反侧**聚过来，
 * 这样"从左边滑进来"的胶囊，粉末也是从左边收拢的。
 */
private fun particleApproachVector(
    direction: LinkCapsuleAnimationDirection,
    onRightEdge: Boolean,
): Pair<Float, Float> {
    val innerSign = if (onRightEdge) 1f else -1f
    return when (direction) {
        LinkCapsuleAnimationDirection.AUTO,
        LinkCapsuleAnimationDirection.INNER_TO_OUTER -> -innerSign to 0f
        LinkCapsuleAnimationDirection.OUTER_TO_INNER -> innerSign to 0f
        LinkCapsuleAnimationDirection.LEFT_TO_RIGHT -> -1f to 0f
        LinkCapsuleAnimationDirection.RIGHT_TO_LEFT -> 1f to 0f
        LinkCapsuleAnimationDirection.TOP_TO_BOTTOM -> 0f to -1f
        LinkCapsuleAnimationDirection.BOTTOM_TO_TOP -> 0f to 1f
    }
}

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

/** 收起后窗口保活时长：这段时间内再次命中直接复用（省掉创建 + 首次组合 + 栅格化）。 */
private const val KEEP_ALIVE_MS = 60_000L

/** 「句子」显示样式最多显示多少字符（超出截断，胶囊不能变成长条）。 */
private const val CAPSULE_SENTENCE_MAX_CHARS = 42

/** 粒子聚合：粉末化粒子（数量多、颗粒细、带轻微随机感）。 */
private const val PARTICLE_COUNT = 40
private const val PARTICLE_START_RADIUS_RATIO = 0.72f

object LinkCapsuleOverlay {

    private const val TAG = "LinkCapsule"


    private val mainHandler = Handler(Looper.getMainLooper())
    private val positionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val offersState = mutableStateOf<List<LinkRuleCapsuleOffer>>(emptyList())
    private val onRightEdge = mutableStateOf(true)
    private val draggingState = mutableStateOf(false)

    /** 胶囊外观（尺寸 / 队列间距 / 显示内容）；进页面时异步读一次。 */
    private val capsuleSettings = mutableStateOf(LinkCapsuleSettings())

    /**
     * 侧边气泡的消息设置（主题 id / 毛玻璃 / 不透明度）。
     *
     * 悬浮胶囊的主题、形状、样式、色调全部继承「扩展 → 消息提醒 → 侧边气泡」，
     * 所以这里直接收集同一份 MessageSettings，而不是再维护一套外观配置。
     */
    private val messageSettingsState = mutableStateOf(MessageSettings())
    private var messageSettingsCollectorStarted = false

    private fun startMessageSettingsCollector(context: Context) {
        if (messageSettingsCollectorStarted) return
        messageSettingsCollectorStarted = true
        runCatching {
            val repo = dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext,
                com.slideindex.app.di.AppGraphEntryPoint::class.java,
            ).dependencies().settingsRepository
            messageSettingsState.value = repo.readSnapshot().messageReminderSettings
            positionScope.launch {
                repo.messageReminderSettings.collect { messageSettingsState.value = it }
            }
        }
    }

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
    private var keepAliveRunnable: Runnable? = null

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

    /**
     * 收起窗口。
     *
     * 这里**不再销毁**，而是隐藏后保活 [KEEP_ALIVE_MS]：入场卡顿的大头是"新建 ComposeView +
     * 首次组合 + 首次栅格化"，而复用同一个窗口后，入场只剩动画本身，观感才和退场一致。
     */
    private fun detachWindow() {
        exitRemovalRunnable?.let(mainHandler::removeCallbacks)
        exitRemovalRunnable = null
        exitingState.value = false
        offersState.value = emptyList()
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        view.visibility = android.view.View.GONE
        runCatching { wm.updateViewLayout(view, params) }
        screenOffReceiver?.unregister()
        screenOffReceiver = null
        isDragging = false
        isSettling = false
        draggingState.value = false
        scheduleKeepAliveDispose()
    }

    private fun scheduleKeepAliveDispose() {
        keepAliveRunnable?.let(mainHandler::removeCallbacks)
        val runnable = Runnable { disposeWindow() }
        keepAliveRunnable = runnable
        mainHandler.postDelayed(runnable, KEEP_ALIVE_MS)
    }

    /** 真正销毁窗口（保活到期 / 屏幕关闭等）。 */
    private fun disposeWindow() {
        keepAliveRunnable?.let(mainHandler::removeCallbacks)
        keepAliveRunnable = null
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
        startMessageSettingsCollector(context)
        if (composeView != null) {
            // 保活中的窗口：取消销毁计时、恢复可触摸/可见、alpha 归 0（等 applyPosition 再显形），
            // 这样下一次命中只剩动画本身，没有"建窗 + 首次组合"的卡顿。
            keepAliveRunnable?.let(mainHandler::removeCallbacks)
            keepAliveRunnable = null
            val wm = windowManager
            val view = composeView
            val params = layoutParams
            if (wm != null && view != null && params != null) {
                params.flags = params.flags and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                params.alpha = 0f
                view.visibility = android.view.View.VISIBLE
                runCatching { wm.updateViewLayout(view, params) }
            }
            return true
        }
        val host = MessageOverlayHost.resolveHostContext(context) ?: run {
            Log.w(TAG, "no overlay host")
            return false
        }
        val wm = host.getSystemService(WindowManager::class.java) ?: return false
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(host, owner).apply {
            isClickable = true
            isFocusable = false
            // 「点外部关闭」：窗口带 FLAG_WATCH_OUTSIDE_TOUCH 时，窗外的 ACTION_OUTSIDE 会派发到这里。
            setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE &&
                    capsuleSettings.value.dismissOnTouchOutside
                ) {
                    dismiss()
                }
                false
            }
            setContent {
                OverlayAwareModuleTheme {
                    val offers = offersState.value
                    if (offers.isNotEmpty()) {
                        CapsuleStack(
                            offers = offers,
                            onRightEdge = onRightEdge.value,
                            settings = capsuleSettings.value,
                            messageSettings = messageSettingsState.value,
                            exiting = exitingState.value,
                            onSelect = { offer ->
                                mainHandler.post {
                                    val allUrls = offer.viewAllUrls
                                    if (allUrls != null) {
                                        // 「查看所有」：打开原有的底部链接选择面板。
                                        dismiss()
                                        com.slideindex.app.clipboardoverlay.ClipboardLinkPickerOverlay.show(
                                            context.applicationContext,
                                            allUrls,
                                        )
                                    } else {
                                        LinkCapsuleNotifier.execute(
                                            context = context.applicationContext,
                                            ruleId = offer.ruleId,
                                            text = offer.text,
                                            sourcePackage = offer.sourcePackage,
                                        )
                                        dismiss()
                                    }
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
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                // 注意：这里**不**申请 FLAG_BLUR_BEHIND —— 那会把屏幕背景糊掉。
                // 要的只是"胶囊自身像磨砂玻璃"，用半透明底 + 渐变 + 描边在内容层做。
                // 「点外部关闭」：不开这个标志时，窗外的触摸不会派发到本窗。
                (if (capsuleSettings.value.dismissOnTouchOutside) {
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                } else {
                    0
                }),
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
    /** 非 null = 「查看所有」汇总胶囊：点击后打开底部链接选择面板，展示这些链接。 */
    val viewAllUrls: List<String>? = null,
)

@Composable
private fun CapsuleStack(
    offers: List<LinkRuleCapsuleOffer>,
    onRightEdge: Boolean,
    settings: LinkCapsuleSettings,
    messageSettings: MessageSettings,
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
    val particlePad = if (settings.animation == LinkCapsuleAnimation.PARTICLE) 16.dp else 0.dp
    val padLeft = if (!verticalSlide && onRightEdge) 24.dp else 0.dp
    val padRight = if (!verticalSlide && !onRightEdge) 24.dp else 0.dp
    val padTop = maxOf(if (verticalSlide && offsetY < 0f) 24.dp else 0.dp, particlePad)
    val padBottom = maxOf(if (verticalSlide && offsetY > 0f) 24.dp else 0.dp, particlePad)
    Column(
        modifier = Modifier
            .padding(start = padLeft, end = padRight, top = padTop, bottom = padBottom)
            // 粒子模式不裁切：粒子需要飘到胶囊外面；其它动画仍需按胶囊形状裁切。
            .then(
                if (settings.animation == LinkCapsuleAnimation.PARTICLE) {
                    Modifier
                } else {
                    Modifier.clip(shape)
                },
            )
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
        // 贴哪边就靠哪边对齐：之前固定 Start，右侧贴边时多条胶囊却是"左对齐"，看着像没贴边。
        horizontalAlignment = if (onRightEdge) Alignment.End else Alignment.Start,
    ) {
        offers.forEachIndexed { index, offer ->
            CapsuleItem(
                offer = offer,
                index = index,
                onRightEdge = onRightEdge,
                settings = settings,
                messageSettings = messageSettings,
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
    messageSettings: MessageSettings,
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
                // 滑入：**一律**用 tween + 可配时长。
                // （之前阻尼 < 1 时改走 spring，那条路径的时长由弹簧决定，
                // 于是"入场时长"看起来完全没生效——用户反馈的就是这个。）
                LinkCapsuleAnimation.SLIDE ->
                    tween(
                        durationMillis = settings.animationDurationMs,
                        easing = if (settings.damping < 0.999f) {
                            // 想要一点回弹感：用带过冲的缓动近似，而不是换掉时长语义。
                            CubicBezierEasing(0.22f, 1.12f, 0.36f, 1f)
                        } else {
                            CubicBezierEasing(0.16f, 0.84f, 0.44f, 1f)
                        },
                    )
                LinkCapsuleAnimation.FADE ->
                    tween(
                        durationMillis = settings.animationDurationMs,
                        easing = CubicBezierEasing(0.2f, 0.8f, 0.3f, 1f),
                    )
                // 缩放本来就走弹簧，直接吃阻尼设置。
                LinkCapsuleAnimation.SCALE ->
                    spring(
                        dampingRatio = settings.damping,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                // 粒子聚合：位移由粒子承担，本体只做 0.92→1 的缩放 + 淡入，所以走减速 tween。
                LinkCapsuleAnimation.PARTICLE ->
                    tween(
                        durationMillis = settings.animationDurationMs,
                        easing = CubicBezierEasing(0.12f, 0.86f, 0.32f, 1f),
                    )
            },
        )
    }
    // 方向解析：屏幕内侧为正、外侧为负（乘到 24dp 的位移上）。
    // AUTO / 自内向外 = 从内侧往边推（负偏移，需要窗口内侧留白）；
    // 自外向内 / 显式朝外 = 从边外滑进来（正偏移，超出窗口的部分被裁掉，正好是"从边缘后面出来"）。
    val horizontalInnerSign = if (onRightEdge) 1f else -1f
    val (slideOffsetX, slideOffsetY) = slideOffsetDp(settings.direction, horizontalInnerSign)
    // 主题、形状、色调全部继承「消息提醒 → 侧边气泡」：直接取侧边气泡当前选中的主题，
    // 毛玻璃开关 / 不透明度也用同一份 MessageSettings，保证两处观感一致。
    val theme = remember(messageSettings.sideThemeId) {
        MessageThemeCatalog.themeFor(MessageStyle.SideBubble, messageSettings.sideThemeId)
    }
    val glassEnabled = messageSettings.sideBubbleGlassEnabled
    val materialSpec = rememberOverlayMaterialSpec()
    val glassIsDark = isSystemInDarkTheme()
    val localDensity = LocalDensity.current
    var bubbleHeightPx by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val glassCornerPx = if (!glassEnabled) {
        0f
    } else if (bubbleHeightPx > 0f) {
        MessageGlassMaterial.cornerRadiusPx(materialSpec, bubbleHeightPx.toInt(), localDensity.density)
    } else {
        materialSpec.cornerRadiusPx(localDensity.density)
    }
    val shape = if (glassEnabled) {
        RoundedCornerShape(with(localDensity) { glassCornerPx.toDp() })
    } else {
        RoundedCornerShape(theme.cornerRadiusDp.dp)
    }
    val themeBackground = remember(theme) {
        theme.copy(backgroundResId = theme.effectiveSideBackgroundResId())
    }
    val glassColors = if (glassEnabled) MessageGlassMaterial.textColors(glassIsDark) else null
    // 侧边气泡的标题色 = 经典主题的 contentColorArgb；玻璃态用不透明的 primary。
    val textColor = glassColors?.let { Color(it.primary) } ?: Color(theme.contentColorArgb)
    // 句子样式里的规则名高亮：用主题的 titleColorArgb（玻璃态用 secondary）。
    val accentColor = glassColors?.let { Color(it.secondary) } ?: Color(theme.titleColorArgb)
    // 粒子规格一次性算好（角度 / 半径系数 / 粒径系数 / 旋向 / 闪烁相位），每帧只做位置计算。
    val particleSpecs = remember {
        List(PARTICLE_COUNT) { i ->
            val jitterA = ((i * 37) % 100) / 100f - 0.5f
            val jitterR = 0.35f + ((i * 53) % 100) / 100f * 0.65f
            val jitterS = ((i * 71) % 100) / 100f
            val swirl = if (i % 2 == 0) 1f else -1f
            val phase = ((i * 29) % 100) / 100f * 6.28f
            floatArrayOf(
                (i * 2.0 * Math.PI / PARTICLE_COUNT).toFloat() + jitterA * 0.35f,
                jitterR,
                jitterS,
                swirl,
                phase,
            )
        }
    }
    // 粒子单独一层 Canvas，和「胶囊本体」分开：
    // 本体的 display list 只录一次（不读 progress），每帧只重录粒子那一层，
    // 否则整条胶囊每帧重录 + 重新分层，真机上就是掉帧。
    val particleMode = settings.animation == LinkCapsuleAnimation.PARTICLE
    // 条目外边距固定为 6/8dp：粒子模式不再给每个条目加竖向留白，
    // 否则胶囊之间的实际间距 = 队列间距 + 2×留白，和设置对不上。
    Box(
        modifier = Modifier
            // 贴边侧也留 8dp：胶囊外端不顶到屏幕边缘（视觉上更"悬"一点）。
            .padding(
                start = if (onRightEdge) 6.dp else 8.dp,
                end = if (onRightEdge) 8.dp else 6.dp,
            ),
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                when (settings.animation) {
                    LinkCapsuleAnimation.SLIDE -> {
                        alpha = p
                        translationX = (1f - p) * slideOffsetX * density
                        translationY = (1f - p) * slideOffsetY * density
                        val scale = 0.96f + 0.04f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    LinkCapsuleAnimation.FADE -> {
                        alpha = p
                        val scale = 0.98f + 0.02f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    LinkCapsuleAnimation.SCALE -> {
                        alpha = p
                        val scale = 0.86f + 0.14f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    LinkCapsuleAnimation.PARTICLE -> {
                        // 先让粒子飞一会儿，胶囊本体从 30% 处才淡入，粒子落到本体后面被盖住。
                        val c = ((p - 0.30f) / 0.70f).coerceIn(0f, 1f)
                        alpha = c
                        val e = c * c * (3f - 2f * c)
                        val scale = 0.90f + 0.10f * e
                        scaleX = scale
                        scaleY = scale
                    }
                }
            },
        ) {
        // 内容宽度上限：长名字/句子样式不能把窗口撑出屏幕（之前右侧会被裁掉）。
        val maxCapsuleWidthDp = LocalConfiguration.current
            .screenWidthDp.dp - 12.dp

        Box(
            modifier = Modifier
                .widthIn(max = maxCapsuleWidthDp)
                .onSizeChanged { bubbleHeightPx = it.height.toFloat() }
                .clip(shape)
                .then(
                    if (glassEnabled) {
                        Modifier
                    } else {
                        // 经典主题：与侧边气泡同一套 messageThemeBackground + 同一份不透明度。
                        Modifier.messageThemeBackground(
                            theme = themeBackground,
                            opacity = messageSettings.sideBubbleOpacity,
                        )
                    }
                )
                .semantics {
                    contentDescription = offer.name
                    onClick(label = offer.name) {
                        onClick()
                        true
                    }
                }
                .clickable(onClick = onClick),
        ) {
            // 毛玻璃：与侧边气泡同一份材质规范（圆角按胶囊高度夹取、底色按不透明度缩放）。
            if (glassEnabled) {
                LocalFrostedGlassBackdrop(
                    modifier = Modifier.matchParentSize(),
                    spec = materialSpec,
                    isDark = glassIsDark,
                    cornerRadiusPx = glassCornerPx,
                    tintColor = MessageGlassMaterial.tintColor(
                        spec = materialSpec,
                        isDark = glassIsDark,
                        opacityScale = messageSettings.sideBubbleOpacity,
                    ),
                    enabled = true,
                    // 模糊跟随胶囊本体一起淡入淡出（之前是独立图层，会在胶囊出现前/消失后还留着）。
                    alpha = progress.value.coerceIn(0f, 1f),
                )
            }
            Row(
                modifier = Modifier
                    .height(settings.sizeDp.dp)
                    .padding(
                        horizontal = theme.paddingHorizontalDp.dp,
                        vertical = theme.paddingVerticalDp.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(settings.sizeDp.dp * 0.22f),
            ) {
        val openPrefix = stringResource(R.string.link_capsule_open_prefix)
        val openSuffix = stringResource(R.string.link_capsule_open_suffix)
        val showIcon = settings.display != LinkCapsuleDisplay.NAME
        val showName = settings.display != LinkCapsuleDisplay.ICON
        if (showIcon) {
            CapsuleIcon(offer = offer, iconSizeDp = settings.sizeDp.dp * 0.5f)
        }
        if (showName) {
            // 「句子」样式：`在 <规则名> 中打开`，规则名用强调色高亮；
            // 其余样式仍只显示规则名。
            if (settings.display == LinkCapsuleDisplay.SENTENCE) {
                // 规则名用主色强调（比正文更亮/更艳）+ 加粗，一眼能看出是哪条规则。
                val highlight = MaterialTheme.colorScheme.primary
                val sentence = remember(offer.name, openPrefix, openSuffix, highlight, textColor) {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = textColor)) { append(openPrefix) }
                        withStyle(
                            SpanStyle(color = highlight, fontWeight = FontWeight.Bold),
                        ) {
                            append(offer.name)
                        }
                        withStyle(SpanStyle(color = textColor)) { append(openSuffix) }
                    }
                }
                Text(
                    text = sentence,
                    color = textColor,
                    fontSize = (settings.sizeDp * 0.36f).sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = offer.name,
                    color = textColor,
                    fontSize = (settings.sizeDp * 0.36f).sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            }
        }
        }
        }
        // 粒子层放在胶囊**之上**：整个动画过程都能看到星尘在胶囊上方/周围飘散、收拢，
        // 不再被胶囊本体盖住。Canvas 覆盖含 halo 留白的整个外框。
        if (particleMode) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawAggregationParticles(
                    progress = progress.value,
                    specs = particleSpecs,
                    coreColor = textColor,
                    glowColor = accentColor,
                    approach = particleApproachVector(settings.direction, onRightEdge),
                    bodyLeftPx = 0f,
                    bodyTopPx = 0f,
                    bodyRightPx = size.width,
                    bodyBottomPx = size.height,
                )
            }
        }
    }
}

/**
 * 粒子聚合：「星尘」从胶囊四周（含外扩的 halo）被吸向中心，边旋、边拖出短尾迹，边缩小淡出；
 * 部分粒子带十字星芒，亮度和大小错落，避免一眼看成一排排等大的圆点。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAggregationParticles(
    progress: Float,
    specs: List<FloatArray>,
    coreColor: Color,
    glowColor: Color,
    approach: Pair<Float, Float>,
    bodyLeftPx: Float,
    bodyTopPx: Float,
    bodyRightPx: Float,
    bodyBottomPx: Float,
) {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.001f || p >= 0.999f) return
    val cx = (bodyLeftPx + bodyRightPx) / 2f
    val cy = (bodyTopPx + bodyBottomPx) / 2f
    val bw = (bodyRightPx - bodyLeftPx) / 2f
    val bh = (bodyBottomPx - bodyTopPx) / 2f
    // 允许粒子飘到胶囊外面一圈（布局不再预留空间 → 不影响队列间距）。
    val halo = 14.dp.toPx()
    val (dx, dy) = approach
    val ramp = (p / 0.08f).coerceIn(0f, 1f)
    val strokeCap = androidx.compose.ui.graphics.StrokeCap.Round

    fun positionAt(angle: Float, rx: Float, ry: Float, t: Float, swirl: Float): Offset {
        val eased = t * t * (3f - 2f * t)
        val dist = 1f - eased
        val ang = angle + swirl * eased * 0.8f
        return Offset(
            cx + kotlin.math.cos(ang) * rx * dist,
            cy + kotlin.math.sin(ang) * ry * dist,
        )
    }

    specs.forEachIndexed { index, spec ->
        val angle = spec[0]
        val radial = spec[1]
        val sizeF = spec[2]
        val swirl = spec[3]
        val twinklePhase = spec[4]
        // 朝 approach 方向（来向）的粒子起始半径更大：像从那一侧被吸过来。
        val dot = kotlin.math.cos(angle) * dx + kotlin.math.sin(angle) * dy
        val dirBias = (0.65f + 0.35f * dot).coerceIn(0.3f, 1f)
        // 起始椭圆略大于胶囊本体，并带随机外扩 → 环绕胶囊的一圈星尘。
        val rx = (bw + halo * (0.35f + 0.65f * radial)) * dirBias + halo * 0.5f
        val ry = (bh + halo * (0.35f + 0.65f * radial)) * dirBias + halo * 0.5f
        val pos = positionAt(angle, rx, ry, p, swirl)
        val fade = (1f - p).coerceIn(0f, 1f)
        val twinkle = 0.72f + 0.28f * kotlin.math.sin(p * 16f + twinklePhase)
        val alpha = (ramp * Math.pow(fade.toDouble(), 0.7).toFloat() * twinkle).coerceIn(0f, 1f)
        if (alpha <= 0.01f) return@forEachIndexed
        val size = 1.6.dp.toPx() * (0.45f + 0.75f * sizeF) *
            (0.35f + 0.65f * (1f - p * 0.75f))

        // 尾迹：取 60ms 前的位置连一条渐隐短线，有"被吸进去"的运动感。
        val tailT = (p - 0.07f).coerceAtLeast(0f)
        if (tailT > 0f) {
            val prev = positionAt(angle, rx, ry, tailT, swirl)
            drawLine(
                color = glowColor,
                start = prev,
                end = pos,
                strokeWidth = size * 1.6f,
                alpha = alpha * 0.35f,
                cap = strokeCap,
            )
        }
        // 外层柔光 + 内核亮点
        drawCircle(
            color = glowColor,
            alpha = (alpha * 0.30f).coerceIn(0f, 1f),
            radius = size * 2.6f,
            center = pos,
        )
        drawCircle(
            color = coreColor,
            alpha = alpha,
            radius = size,
            center = pos,
        )
        // 每 3 颗做一颗十字星芒，增加星尘的层次。
        if (index % 3 == 0 && alpha > 0.35f) {
            val arm = size * 3.4f
            drawLine(
                color = coreColor,
                start = Offset(pos.x - arm, pos.y),
                end = Offset(pos.x + arm, pos.y),
                strokeWidth = size * 0.5f,
                alpha = alpha * 0.55f,
                cap = strokeCap,
            )
            drawLine(
                color = coreColor,
                start = Offset(pos.x, pos.y - arm),
                end = Offset(pos.x, pos.y + arm),
                strokeWidth = size * 0.5f,
                alpha = alpha * 0.55f,
                cap = strokeCap,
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
                .clip(androidx.compose.foundation.shape.CircleShape),
        )
    } else {
        Text(
            text = "🔗",
            fontSize = (iconSizeDp.value * 0.72f).sp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
