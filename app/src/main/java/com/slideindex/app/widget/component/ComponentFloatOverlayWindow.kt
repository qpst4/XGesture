package com.slideindex.app.widget.component

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.overlay.setupBackgroundBlur
import kotlin.math.roundToInt

/**
 * 组件浮窗外壳是否拿到系统级跨窗毛玻璃：内容据此决定用半透明配色还是实色底。
 *
 * 外壳负责开窗与 [setupBackgroundBlur]，内容读不到窗口本身，只能通过这个局部值判断。
 */
val LocalComponentFloatWindowBlur = staticCompositionLocalOf { false }

/**
 * 组件浮窗的共享外壳（热点资讯、通知聚合等复用）。
 *
 * 外壳负责窗口本身，内容只提供卡片：
 * - 顶部 24dp 透明拖动热区：不占布局高度、叠在内容上，拖动移动悬浮窗位置（不消费点击）；
 * - 底部常显小横条：上滑超过 [SwipeUpDismissThreshold] 松手关闭；
 * - 右下角贴边圆弧手柄：拖拽实时缩放，松手按 `componentType` 落盘尺寸；
 * - 尺寸记忆：独立 prefs `component_float_prefs`，键 `w_<componentType>` / `h_<componentType>`；
 * - 材质实时跟随全局设置：圆角 / 描边 / 模糊半径 / 染色都取自 [rememberOverlayMaterialSpec]，
 *   已打开的浮窗在设置页调整后立即重铺背景；模糊条件不成立时铺带 `opacityPercent` alpha
 *   的纯色底，不透明度设置仍然生效。
 *
 * 同一时间只承载一个组件：换 [show] 的 `componentType` 会先关掉上一个，
 * 同类型重复 [show] 视为已显示直接返回 true。外壳不再为顶部 chrome 预留高度，
 * 内容从窗口顶部开始画（自己留 6–8dp 内边距即可），[CHROME_TOP_HEIGHT] 恒为 0。
 */
object ComponentFloatOverlayWindow {

    /**
     * 兼容常量：外壳已不预留顶部 chrome 高度，内容直接贴窗口顶（自己给 6–8dp 内边距）。
     *
     * 两处浮窗宿主仍把它加进 `topExtraPadding`，所以这里必须保持 0dp；新代码不要引用。
     */
    val CHROME_TOP_HEIGHT: Dp = 0.dp

    private val SwipeUpDismissThreshold: Dp = 40.dp

    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootFrame: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null
    private var currentComponentType: String? = null

    val isShowing: Boolean get() = rootFrame != null

    /** 指定组件是否正显示（共用宿主同一时间只承载一个组件）。 */
    fun isComponentShowing(componentType: String): Boolean =
        rootFrame != null && currentComponentType == componentType

    /**
     * 以独立悬浮窗显示 [componentType] 的 [content]。
     *
     * 必须在主线程调用；没有悬浮窗权限时返回 false。内容铺满整个窗口（顶部不再留 chrome 高度）。
     *
     * @param windowBlur 是否给整扇窗铺系统级跨窗毛玻璃（[setupBackgroundBlur]）。
     *   false 时一次都不调用它，改铺带 `opacityPercent` alpha 的纯色底，不透明度设置仍生效；
     *   需要卡间缝隙透出后景的分体式浮窗，玻璃由内容自己按卡画，不能依赖整窗底色。
     *   窗口始终按透明窗口处理——`PixelFormat.TRANSLUCENT`，不加 `FLAG_BLUR_BEHIND`、不设 dim。
     */
    fun show(
        context: Context,
        componentType: String,
        windowBlur: Boolean = true,
        content: @Composable () -> Unit,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            error("ComponentFloatOverlayWindow.show must be called on the main thread")
        }
        require(componentType.isNotBlank()) { "componentType must not be blank" }
        if (isShowing) {
            if (currentComponentType == componentType) return true
            dismiss()
        }
        if (!Settings.canDrawOverlays(context)) return false
        val hostContext = context.applicationContext
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false

        val (widthDp, heightDp) = ComponentFloatPrefs.size(hostContext, componentType)
        val dm = hostContext.resources.displayMetrics
        val density = dm.density
        val widthPx = (widthDp * density).roundToInt()
        val heightPx = (heightDp * density).roundToInt()
        val dismissThresholdPx = SwipeUpDismissThreshold.value * density

        // 材质不在 show() 里捕获：圆角 / 描边 / 模糊 / 染色全部在 setContent 内跟随
        // rememberOverlayMaterialSpec() 的实时值，否则设置改了已打开的浮窗不会更新。
        val container = FrameLayout(hostContext).apply {
            clipChildren = false
            clipToPadding = false
        }
        val composeOwner = OverlayComposeOwner()
        container.setViewTreeLifecycleOwner(composeOwner)
        container.setViewTreeViewModelStoreOwner(composeOwner)
        container.setViewTreeSavedStateRegistryOwner(composeOwner)
        val view = OverlayCompose.createComposeView(hostContext, composeOwner)
        container.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        // 透明窗口：TRANSLUCENT + 不设 FLAG_BLUR_BEHIND / dimAmount，窗口自身不铺任何底色；
        // 背景（模糊或纯色底）由 setContent 里跟随实时材质规范的 LaunchedEffect 挂到 ComposeView 上。
        val lp = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((dm.widthPixels - widthPx) / 2f).roundToInt().coerceAtLeast(0)
            y = (dm.heightPixels * 0.22f).roundToInt()
            dimAmount = 0f
        }

        // 手势回调只碰本窗口的局部变量，不读字段：show 重入时不会串到上一扇窗。
        fun applyLayout() {
            runCatching { wm.updateViewLayout(container, lp) }
        }

        view.setContent {
            // 材质实时跟随全局设置：圆角 / 描边 / 模糊半径 / 染色都从这份 live spec 派生，
            // 不再使用 show() 时捕获的常量，已打开的浮窗在设置页调整后立即刷新。
            val spec = rememberOverlayMaterialSpec()
            val isDark = isSystemInDarkTheme()
            val density = LocalDensity.current.density
            // 模糊半径完全跟随全局材质规范：0 就是关闭，不再设人为下限，
            // 否则用户在设置里调 0/4dp 都会被打回同一个值，看起来“调了没用”。
            val blurRadiusPx = spec.blurRadiusPx(density)
            // 与设置页/其它浮层共用同一套判断：窗口允许模糊 × 该面板卡片模糊模式开启 ×
            // 半径 > 0 × 系统支持跨窗模糊（S+）。任何一项不成立都退回纯色底。
            val blurActive = windowBlur &&
                spec.isWidgetPanelCardBlurEnabled &&
                blurRadiusPx > 0 &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val cornerRadiusPx = spec.cornerRadiusPx(density)
            val tintColor = spec.tintColor(isDark)
            val borderColor = spec.innerBorderColor(isDark)

            // 材质一变就重铺窗口背景：setupBackgroundBlur 内部会按 ViewRootImpl 复用/重建自己的
            // BackgroundBlurDrawable，所以纯色底（或其它旧背景）先摘掉再由它接管，避免旧底色
            // 与模糊叠层；模糊条件不成立时改铺纯色底，保证 opacityPercent 仍然可见。
            LaunchedEffect(blurActive, cornerRadiusPx, blurRadiusPx, tintColor) {
                if (blurActive) {
                    val previousBackground = view.background
                    if (previousBackground != null &&
                        !previousBackground.javaClass.name.contains("BackgroundBlurDrawable")
                    ) {
                        view.background = null
                    }
                    setupBackgroundBlur(
                        view = view,
                        cornerRadiusPx = cornerRadiusPx,
                        blurRadiusPx = blurRadiusPx,
                        tintColor = tintColor,
                    )
                } else {
                    view.background = ColorDrawable(tintColor)
                }
            }

            CompositionLocalProvider(LocalComponentFloatWindowBlur provides blurActive) {
                ComponentFloatShell(
                    cornerRadiusDp = (cornerRadiusPx / density).dp,
                    borderColorArgb = borderColor,
                    dismissThresholdPx = dismissThresholdPx,
                    onSwipeProgress = { offsetY ->
                        view.animate().cancel()
                        val clampedY = offsetY.coerceAtMost(0f)
                        val progress = (-clampedY / dismissThresholdPx).coerceIn(0f, 1f)
                        val scale = 1f - progress * 0.12f
                        view.translationY = clampedY * 0.55f
                        view.scaleX = scale
                        view.scaleY = scale
                        view.alpha = 1f - progress * 0.72f
                    },
                    onSwipeRelease = { shouldDismiss ->
                        view.animate().cancel()
                        if (shouldDismiss) {
                            view.animate()
                                .translationY(-dismissThresholdPx * 1.4f)
                                .scaleX(0.84f)
                                .scaleY(0.84f)
                                .alpha(0f)
                                .setDuration(150L)
                                .setInterpolator(DecelerateInterpolator())
                                .withEndAction { dismiss() }
                                .start()
                        } else {
                            view.animate()
                                .translationY(0f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(200L)
                                .setInterpolator(DecelerateInterpolator())
                                .start()
                        }
                    },
                    onMove = { dx, dy ->
                        val maxX = (dm.widthPixels - lp.width / 3).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - lp.height / 3).coerceAtLeast(0)
                        lp.x = (lp.x + dx).coerceIn(-lp.width * 2 / 3, maxX)
                        lp.y = (lp.y + dy).coerceIn(0, maxY)
                        applyLayout()
                    },
                    onResize = { dw, dh ->
                        lp.width = (lp.width + dw).coerceIn(
                            (MIN_WIDTH_DP * density).roundToInt(),
                            (MAX_WIDTH_DP * density).roundToInt(),
                        )
                        lp.height = (lp.height + dh).coerceIn(
                            (MIN_HEIGHT_DP * density).roundToInt(),
                            (MAX_HEIGHT_DP * density).roundToInt(),
                        )
                        applyLayout()
                    },
                    onResizeFinished = {
                        ComponentFloatPrefs.setSize(
                            hostContext,
                            componentType,
                            (lp.width / density).roundToInt(),
                            (lp.height / density).roundToInt(),
                        )
                    },
                    content = content,
                )
            }
        }

        rootFrame = container
        composeView = view
        owner = composeOwner
        windowManager = wm
        currentComponentType = componentType

        return runCatching {
            wm.addView(container, lp)
            true
        }.getOrElse {
            dismiss()
            false
        }
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        val frame = rootFrame ?: return
        rootFrame = null
        currentComponentType = null
        composeView?.animate()?.cancel()
        composeView = null
        runCatching { windowManager?.removeView(frame) }
        owner?.destroy()
        owner = null
        windowManager = null
    }
}

/** 浮窗尺寸的独立存储：按组件类型分别记忆，键 `w_<type>` / `h_<type>`。 */
private object ComponentFloatPrefs {

    const val PREFS_NAME = "component_float_prefs"

    private const val KEY_WIDTH_PREFIX = "w_"
    private const val KEY_HEIGHT_PREFIX = "h_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun size(context: Context, componentType: String): Pair<Int, Int> = prefs(context).let {
        val width = it.getInt(KEY_WIDTH_PREFIX + componentType, DEFAULT_WIDTH_DP)
            .coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP)
        val height = it.getInt(KEY_HEIGHT_PREFIX + componentType, DEFAULT_HEIGHT_DP)
            .coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)
        width to height
    }

    fun setSize(context: Context, componentType: String, widthDp: Int, heightDp: Int) {
        prefs(context).edit()
            .putInt(KEY_WIDTH_PREFIX + componentType, widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP))
            .putInt(
                KEY_HEIGHT_PREFIX + componentType,
                heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
            )
            .apply()
    }
}

private const val DEFAULT_WIDTH_DP = 310
private const val DEFAULT_HEIGHT_DP = 420
/** 浮窗外壳圆角；顶层声明，供 object 与 [ComponentFloatShell] 共用。 */
private val ShellCornerRadius: Dp = 20.dp

/** 顶部透明拖动热区的高度：叠在内容上、不占布局高度，只用于拖动窗口。 */
private val TopDragZoneHeight: Dp = 24.dp

private const val MIN_WIDTH_DP = 220
private const val MAX_WIDTH_DP = 900
private const val MIN_HEIGHT_DP = 180
private const val MAX_HEIGHT_DP = 1200

@Composable
private fun ComponentFloatShell(
    cornerRadiusDp: Dp,
    borderColorArgb: Int,
    dismissThresholdPx: Float,
    onSwipeProgress: (Float) -> Unit,
    onSwipeRelease: (Boolean) -> Unit,
    onMove: (Int, Int) -> Unit,
    onResize: (Int, Int) -> Unit,
    onResizeFinished: () -> Unit,
    content: @Composable () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val chromeColor = if (isDark) Color(0x78FFFFFF) else Color(0x661A1C20)
    var dragUp by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 顶部透明拖动热区：内容贴窗口顶之后，拖动入口不能再占一行高度。
            .componentFloatTopDragZone(height = TopDragZoneHeight, onMove = onMove)
            .then(
                if (borderColorArgb != 0) {
                    Modifier.border(
                        width = 0.75.dp,
                        color = Color(borderColorArgb),
                        shape = RoundedCornerShape(cornerRadiusDp),
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()

        // 顶部居中三点手柄（与原实现一致：88×22 的命中带，点 3.5dp、间距 4dp、距顶 2dp）。
        // 这里只画点、不挂手势，拖动统一由根节点的顶部透明热区处理，避免两层拖拽打架。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(88.dp)
                .height(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(chromeColor),
                    )
                }
            }
        }

        // 底部常显小横条：实时跟手上滑收缩渐隐，超过阈值松手关闭
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(108.dp)
                .height(20.dp)
                .pointerInput(dismissThresholdPx) {
                    detectVerticalDragGestures(
                        onDragStart = { dragUp = 0f },
                        onDragEnd = {
                            val shouldDismiss = -dragUp >= dismissThresholdPx
                            dragUp = 0f
                            onSwipeRelease(shouldDismiss)
                        },
                        onDragCancel = {
                            dragUp = 0f
                            onSwipeRelease(false)
                        },
                        onVerticalDrag = { change, delta ->
                            change.consume()
                            dragUp = (dragUp + delta).coerceAtMost(0f)
                            onSwipeProgress(dragUp)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .size(width = 60.dp, height = 3.5.dp)
                    .clip(CircleShape)
                    .background(chromeColor),
            )
        }

        // 右下角贴边圆弧手柄：拖拽缩放尺寸
        ComponentFloatResizeArcHandle(
            cornerRadius = cornerRadiusDp,
            color = chromeColor,
            onResize = onResize,
            onResizeFinished = onResizeFinished,
        )
    }
}

/**
 * 顶部透明拖动热区：只认窗口顶部 [height] 高的一条，叠在内容上、不占布局高度。
 *
 * 挂在根 Box 上而不是另起一层 24dp 的 Box：Compose 的命中测试里上面的兄弟节点会挡住下层，
 * 真放一层覆盖层会把下面卡片的点击/长按一起吃掉。这里等到超过 touch slop、确认是拖动之后
 * 才 consume；轻点、长按照旧落到内容上，所以只拦拖动、不消费点击。
 */
@Composable
private fun Modifier.componentFloatTopDragZone(
    height: Dp,
    onMove: (Int, Int) -> Unit,
): Modifier {
    val currentOnMove by rememberUpdatedState(onMove)
    val bandHeightPx = with(LocalDensity.current) { height.toPx() }
    return pointerInput(bandHeightPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.y > bandHeightPx) return@awaitEachGesture
            val dragStart = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
                change.consume()
                currentOnMove(overSlop.x.roundToInt(), overSlop.y.roundToInt())
            } ?: return@awaitEachGesture
            drag(dragStart.id) { change ->
                change.consume()
                val delta = change.position - change.previousPosition
                currentOnMove(delta.x.roundToInt(), delta.y.roundToInt())
            }
        }
    }
}

@Composable
private fun BoxScope.ComponentFloatResizeArcHandle(
    cornerRadius: Dp,
    color: Color,
    onResize: (Int, Int) -> Unit,
    onResizeFinished: () -> Unit,
) {
    val touchSize = (cornerRadius.value + 12f).coerceAtLeast(30f).dp
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(touchSize)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onResizeFinished() },
                    onDragCancel = { onResizeFinished() },
                ) { change, dragAmount ->
                    change.consume()
                    onResize(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Canvas(
            modifier = Modifier
                .padding(end = 2.dp, bottom = 2.dp)
                .size(cornerRadius),
        ) {
            val radius = size.minDimension
            val strokeWidth = 2.dp.toPx()
            val inset = strokeWidth / 2f
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(-radius + inset, -radius + inset),
                size = Size((radius - inset) * 2f, (radius - inset) * 2f),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
    }
}
