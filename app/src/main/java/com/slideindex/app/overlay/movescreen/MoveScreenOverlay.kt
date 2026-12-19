package com.slideindex.app.overlay.movescreen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.FloatBallOverlay
import com.slideindex.app.overlay.FloatBallPickResultPanel
import com.slideindex.app.overlay.FloatBallScreenMetrics
import com.slideindex.app.overlay.FloatingPointerOverlayWindow
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.PanelSide
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.overlay.animation.GestureAnimationOverlayRegistry
import com.slideindex.app.overlay.backpanel.BackPanelOverlayRegistry
import com.slideindex.app.overlay.history.HistoryHandleCaptureVisibility
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityGestureInjector
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import com.slideindex.app.util.HapticHelper
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * 「移动屏幕」浮层：抓一帧整屏截图，画面跟手平移，顶部取景圈显示准星落点，
 * 松手在落点注入单击/双击/长按。
 *
 * 渲染与状态机逐行移植自 SideGesture 的旧截屏版（`MoveScreen`）：
 * - 整屏画面 1:1 平移，位移 = 手指位移 × rate；
 * - 顶部 80dp 圆窗把准星落点附近再画一遍（旧代码也是 1:1 取景，不做缩放）；
 * - 悬停弹窗打开时底图拉回未平移位置并压暗（旧代码行为）；
 * - 松手无选择回退单击。
 *
 * 截图前只隐藏边缘绘制（`suppressEdgeChromeForCapture`），不碰触摸捕获窗；
 * 截图完成后立即恢复，浮层本身是不可触摸的全屏窗，不会打断当前手势。
 */
@SuppressLint("StaticFieldLeak")
object MoveScreenOverlay {
    private const val TAG = "MoveScreenOverlay"

    /** 隐藏边缘绘制后等两帧再抓屏，给窗口绘制层让路。 */
    private const val CAPTURE_FRAMES = 2

    /** 截图回调一直不回来时的兜底，避免边缘绘制一直压着。 */
    private const val CAPTURE_TIMEOUT_MS = 1_500L

    /** 截图位图是硬件缓冲转软件位图，拆窗后稍等再 recycle，避免最后一帧仍在画。 */
    private const val BITMAP_RECYCLE_DELAY_MS = 64L

    private val mainHandler = Handler(Looper.getMainLooper())

    private val attachment = com.slideindex.app.overlay.WindowAttachment("move-screen")
    private var windowManager: WindowManager? = null
    private var hostContext: Context? = null
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var state: MoveScreenState? = null
    private var scope: CoroutineScope? = null
    private var screenshot: Bitmap? = null

    private var appSettings: AppSettings? = null
    private var settings: MoveScreenSettings = MoveScreenSettings()
    private var screenWidth = 0
    private var screenHeight = 0
    private var anchor = Offset.Unspecified
    private var lastRaw = Offset.Unspecified
    private var latestRaw = Offset.Unspecified

    private var generation = 0L
    private var capturing = false
    private var shown = false
    private var chromeSuppressed = false
    private var captureTimeout: Runnable? = null

    val isActive: Boolean get() = capturing || shown

    /**
     * 开始一次「移动屏幕」会话。返回 true 表示已经开始抓屏（或正在显示），
     * 调用方（手势会话）可以开始把 MOVE 坐标喂给 [onPointerMove]。
     */
    fun start(context: Context, settings: AppSettings, rawX: Float, rawY: Float): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) return false
        val host = SlideIndexAccessibilityService.overlayHostContext() ?: context
        if (SlideIndexAccessibilityService.accessibilityInstance() == null) return false
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val (width, height) = FloatBallScreenMetrics.sizePx(host, wm)
        if (width <= 0 || height <= 0) return false

        cancel()

        this.hostContext = host
        this.windowManager = wm
        this.appSettings = settings
        this.settings = MoveScreenPrefs.read(host)
        this.screenWidth = width
        this.screenHeight = height
        this.anchor = Offset(rawX, rawY)
        this.lastRaw = anchor
        this.latestRaw = anchor
        this.generation++
        val token = generation
        this.capturing = true
        this.shown = false

        suppressEdgeDrawing()
        scheduleCapture(token)
        scheduleCaptureTimeout(token)
        return true
    }

    /** 手势会话每次 MOVE 调用；抓屏阶段只记最新坐标，显示后按 delta 驱动状态机。 */
    fun onPointerMove(rawX: Float, rawY: Float) {
        if (capturing) {
            latestRaw = Offset(rawX, rawY)
            return
        }
        if (!shown) return
        applyPointer(rawX, rawY)
    }

    /**
     * 松手确认：算出落点并拆掉浮层。抓屏还没回来就松手（或浮层已不在）时返回 null，不点击。
     */
    fun confirm(rawX: Float, rawY: Float): MoveScreenTarget? {
        if (capturing || !shown) {
            cancel()
            return null
        }
        val current = state ?: run {
            cancel()
            return null
        }
        applyPointer(rawX, rawY)
        val target = current.done()
        val inBounds = target.x in 0..screenWidth && target.y in 0..screenHeight
        generation++
        removeCaptureTimeout()
        dismissInternal()
        return target.takeIf { inBounds }
    }

    /** 取消本次会话（CANCEL、配置变化、全局收浮层、会话复位），不点击。 */
    fun cancel() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { cancel() }
            return
        }
        generation++
        removeCaptureTimeout()
        dismissInternal()
    }

    /** 在 [confirm] 之后由调用方执行；此时窗口已经拆掉。 */
    fun dispatch(target: MoveScreenTarget) {
        val service = SlideIndexAccessibilityService.accessibilityInstance() ?: return
        SlideIndexAccessibilityGestureInjector.dispatchMoveScreenGesture(
            service = service,
            rawX = target.x.toFloat(),
            rawY = target.y.toFloat(),
            action = target.action,
        )
    }

    fun onConfigurationChanged() = cancel()

    private fun applyPointer(rawX: Float, rawY: Float) {
        val current = state ?: return
        val position = Offset(rawX, rawY)
        if (!isFiniteOffset(position)) return
        val delta = if (isFiniteOffset(lastRaw)) position - lastRaw else Offset.Zero
        lastRaw = position
        // 零位移也要喂：旧版悬停计时由 MOVE 事件驱动，不能因为 delta=0 就跳过。
        current.onDrag(delta)
    }

    private fun scheduleCapture(token: Long) {
        fun postFrame(remaining: Int) {
            Choreographer.getInstance().postFrameCallback {
                if (token != generation) return@postFrameCallback
                if (remaining <= 1) {
                    beginCapture(token)
                } else {
                    postFrame(remaining - 1)
                }
            }
        }
        postFrame(CAPTURE_FRAMES)
    }

    private fun scheduleCaptureTimeout(token: Long) {
        removeCaptureTimeout()
        val timeout = Runnable { abortIfCurrent(token) }
        captureTimeout = timeout
        mainHandler.postDelayed(timeout, CAPTURE_TIMEOUT_MS)
    }

    private fun removeCaptureTimeout() {
        captureTimeout?.let { mainHandler.removeCallbacks(it) }
        captureTimeout = null
    }

    private fun beginCapture(token: Long) {
        if (token != generation) return
        val initiated = SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
            if (Looper.myLooper() == Looper.getMainLooper()) {
                onCaptureResult(token, outcome)
            } else {
                mainHandler.post { onCaptureResult(token, outcome) }
            }
        }
        if (!initiated) abortIfCurrent(token)
    }

    private fun onCaptureResult(token: Long, outcome: ScreenshotCaptureOutcome) {
        if (token != generation) {
            (outcome as? ScreenshotCaptureOutcome.Success)?.bitmap?.let(::recycleQuietly)
            return
        }
        removeCaptureTimeout()
        when (outcome) {
            is ScreenshotCaptureOutcome.Success -> {
                val bitmap = normalizeScreenshot(outcome.bitmap)
                if (bitmap == null) {
                    abortIfCurrent(token)
                    return
                }
                val shown = runCatching { showOverlay(token, bitmap) }
                    .onFailure { Log.e(TAG, "showOverlay failed", it) }
                    .getOrDefault(false)
                if (!shown) {
                    recycleQuietly(bitmap)
                    abortIfCurrent(token)
                }
            }
            ScreenshotCaptureOutcome.Throttled -> {
                Log.w(TAG, "capture throttled")
                abortIfCurrent(token)
            }
            ScreenshotCaptureOutcome.ServiceUnavailable -> {
                Log.w(TAG, "capture service unavailable")
                abortIfCurrent(token)
            }
            is ScreenshotCaptureOutcome.Failed -> {
                Log.w(TAG, "capture failed: ${outcome.errorCode}")
                abortIfCurrent(token)
            }
        }
    }

    private fun showOverlay(token: Long, bitmap: Bitmap): Boolean {
        if (token != generation) return false
        val host = hostContext ?: return false
        val wm = windowManager ?: return false
        val themeSettings = appSettings ?: AppSettings()
        val density = host.resources.displayMetrics.density
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val hoverRadiusPx = (MoveScreenPrefs.HOVER_RADIUS_DP * density).roundToInt()
        val newState = MoveScreenState(
            settings = settings,
            coroutineScope = newScope,
            hoverRadiusPx = hoverRadiusPx,
            screenSizeProvider = { IntSize(screenWidth, screenHeight) },
            onActionSelected = {
                composeView?.let { view -> HapticHelper.letterTick(view, themeSettings) }
            },
        )
        newState.onDragStart(anchor)

        val overlayContext = OverlayCompose.themedContext(host)
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(overlayContext, owner).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setContent {
                OverlayAwareModuleTheme(settings = themeSettings) {
                    MoveScreenContent(screenshot = bitmap, state = newState)
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.overlayWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        // 先把边缘绘制恢复（会重新挂回触钮视觉窗），再把截图窗加在它上面；
        // 反过来做会把恢复后的触钮窗顶到截图窗之上。
        restoreEdgeDrawing()
        val added = attachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
            view,
            params,
        )
        if (!added) {
            OverlayCompose.teardownOverlayCompose(view, owner)
            newState.onDragCancel()
            newScope.cancel()
            return false
        }

        state = newState
        scope = newScope
        composeView = view
        composeOwner = owner
        screenshot = bitmap
        this.capturing = false
        this.shown = true

        // 抓屏期间手指可能已经移动：先补一次位移，避免浮层出现时第一帧还停在原点。
        val catchUp = latestRaw - anchor
        if (isFiniteOffset(catchUp) && catchUp != Offset.Zero) {
            newState.onDrag(catchUp)
        }
        lastRaw = if (isFiniteOffset(latestRaw)) latestRaw else anchor

        return true
    }

    private fun dismissInternal() {
        capturing = false
        shown = false
        removeCaptureTimeout()

        val currentState = state
        state = null
        currentState?.onDragCancel()

        val currentScope = scope
        scope = null
        currentScope?.cancel()

        val view = composeView
        val owner = composeOwner
        composeView = null
        composeOwner = null
        windowManager = null
        attachment.detach(immediate = true)
        if (view != null) {
            OverlayCompose.teardownOverlayCompose(view, owner)
        } else {
            owner?.destroy()
        }

        val bitmap = screenshot
        screenshot = null
        if (bitmap != null) {
            mainHandler.postDelayed({ recycleQuietly(bitmap) }, BITMAP_RECYCLE_DELAY_MS)
        }

        anchor = Offset.Unspecified
        lastRaw = Offset.Unspecified
        latestRaw = Offset.Unspecified
        restoreEdgeDrawing()
    }

    private fun abortIfCurrent(token: Long) {
        if (token != generation) return
        generation++
        removeCaptureTimeout()
        dismissInternal()
    }

    private fun suppressEdgeDrawing() {
        if (chromeSuppressed) return
        chromeSuppressed = true
        runCatching { SlideIndexAccessibilityService.suppressEdgeChromeForCapture() }
            .onFailure { Log.w(TAG, "suppressEdgeChromeForCapture failed", it) }
        runCatching {
            PanelSide.entries.forEach { side ->
                GestureAnimationOverlayRegistry.controller(side).hide()
                BackPanelOverlayRegistry.controller(side).hide()
            }
        }.onFailure { Log.w(TAG, "hide gesture animation failed", it) }
        runCatching { FloatingPointerOverlayWindow.suppressForScreenshotCapture() }
        runCatching { FloatBallOverlay.suppressForScreenshotCapture() }
        runCatching { FloatBallPickResultPanel.suppressForScreenshotCapture() }
        runCatching { HistoryHandleCaptureVisibility.suppress() }
    }

    private fun restoreEdgeDrawing() {
        if (!chromeSuppressed) return
        chromeSuppressed = false
        runCatching { SlideIndexAccessibilityService.restoreEdgeChromeAfterCapture() }
            .onFailure { Log.w(TAG, "restoreEdgeChromeAfterCapture failed", it) }
        runCatching { FloatingPointerOverlayWindow.restoreAfterScreenshotCapture() }
        runCatching { FloatBallOverlay.restoreAfterScreenshotCapture() }
        runCatching { FloatBallPickResultPanel.restoreAfterScreenshotCapture() }
        runCatching { HistoryHandleCaptureVisibility.restore() }
    }

    /** 截图缓冲区的尺寸必须与屏幕坐标一致；不一致就缩放到屏幕尺寸，否则平移/取景会偏。 */
    private fun normalizeScreenshot(source: Bitmap): Bitmap? {
        if (source.isRecycled) return null
        if (source.width == screenWidth && source.height == screenHeight) return source
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(source, screenWidth, screenHeight, true)
            if (scaled !== source) recycleQuietly(source)
            scaled
        }.getOrElse { error ->
            Log.w(TAG, "normalizeScreenshot failed ${source.width}x${source.height}", error)
            recycleQuietly(source)
            null
        }
    }

    private fun recycleQuietly(bitmap: Bitmap) {
        runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
    }
}

private fun isFiniteOffset(offset: Offset): Boolean =
    offset.x.isFinite() && offset.y.isFinite()

/** 与旧版 `MoveScreen` 一致：悬停弹窗打开时底图压暗 50%。 */
private const val MOVE_SCREEN_DIM_ALPHA = 0.5f

@Composable
private fun MoveScreenContent(
    screenshot: Bitmap,
    state: MoveScreenState,
    backgroundColor: Color = Color.Black,
) {
    val image = remember(screenshot) { screenshot.asImageBitmap() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(color = backgroundColor)
                .drawBehind {
                    val left = if (state.showMoveScreenActionPopup) 0f else -state.offset.x
                    val top = if (state.showMoveScreenActionPopup) 0f else -state.offset.y
                    translate(
                        left = left,
                        top = top,
                    ) {
                        drawImage(image)
                    }

                    if (state.showMoveScreenActionPopup) {
                        drawRect(color = Color.Black.copy(alpha = MOVE_SCREEN_DIM_ALPHA))
                    }
                }
                .displayCutoutPadding()
                .drawBehind {
                    val offset = state.displayFingerOnScreen
                    val magnifierSize = 80.dp
                    val path = Path().also {
                        it.addOval(
                            Rect(
                                offset = Offset.Zero,
                                size = Size(magnifierSize.toPx(), magnifierSize.toPx()),
                            ),
                        )
                    }
                    translate(
                        left = size.width / 2f - magnifierSize.toPx() / 2f,
                    ) {
                        clipPath(path) {
                            val srcOffset = IntOffset(
                                x = offset.x.roundToInt() - magnifierSize.roundToPx() / 2,
                                y = offset.y.roundToInt() - magnifierSize.roundToPx() / 2,
                            )
                            drawImage(
                                image = image,
                                srcOffset = srcOffset,
                            )
                        }
                    }

                    //region 瞄准（描边光晕：先深色粗描边垫底，再纯白细芯）
                    val magnifierCenter = Offset(
                        x = center.x,
                        y = magnifierSize.toPx() / 2f,
                    )
                    val lineLength = 16.dp.toPx()
                    val ringRadius = magnifierSize.toPx() / 2f
                    val coreStroke = 2.dp.toPx()
                    val haloStroke = coreStroke + 3.5.dp.toPx()
                    val coreColor = Color.White
                    val haloColor = Color.Black.copy(alpha = 0.6f)

                    fun DrawScope.drawAim(color: Color, stroke: Float) {
                        drawLine(
                            color = color,
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                            start = Offset(
                                x = magnifierCenter.x - lineLength / 2,
                                y = magnifierCenter.y,
                            ),
                            end = Offset(
                                x = magnifierCenter.x + lineLength / 2,
                                y = magnifierCenter.y,
                            ),
                        )
                        drawLine(
                            color = color,
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                            start = Offset(
                                x = magnifierCenter.x,
                                y = magnifierCenter.y - lineLength / 2,
                            ),
                            end = Offset(
                                x = magnifierCenter.x,
                                y = magnifierCenter.y + lineLength / 2,
                            ),
                        )
                        drawCircle(
                            color = color,
                            radius = ringRadius,
                            center = magnifierCenter,
                            style = Stroke(stroke),
                        )
                    }
                    drawAim(haloColor, haloStroke)
                    drawAim(coreColor, coreStroke)
                    //endregion
                },
        )

        MoveScreenActionPopup(state = state, screenshot = image)
    }
}

@Composable
private fun MoveScreenActionPopup(
    state: MoveScreenState,
    screenshot: ImageBitmap,
) {
    val colorScheme = MaterialTheme.colorScheme
    val showLocation = state.popupAnchor
    val animationSpec = spring<Float>(stiffness = Spring.StiffnessHigh)
    val parentWidth = 70.dp
    val parentHeight = 150.dp

    // 真毛玻璃：在菜单尺寸的层里重画冻结截图的对应区域，糊完再裁圆角；
    // 不用 LocalFrostedGlassBackdrop（它糊的是窗口后面的真实屏幕，不是本窗口里的截图）。
    val popupBlurRadius = 20.dp
    val popupBlurPad = 24.dp

    val materialSpec = rememberOverlayMaterialSpec()
    val isDark = LocalAppDarkTheme.current
    val density = LocalDensity.current
    val shape = RoundedCornerShape(
        with(density) { materialSpec.cornerRadiusPx(density.density).toDp() },
    )
    val baseTint = Color(materialSpec.tintColor(isDark))
    // 糊完 tint 要更透，否则看不清下面的模糊截图。
    val glassTint = baseTint.copy(
        alpha = (baseTint.alpha * 0.7f).coerceIn(0.32f, 0.46f),
    )
    val glassBorderColor = Color(materialSpec.innerBorderColor(isDark))
    val glassBorderWidth = with(density) {
        materialSpec.innerBorderWidthPx(density.density).toDp()
    }
    val radialGlossAlpha = materialSpec.radialGlossAlpha(isDark)
    val verticalGlossAlpha = materialSpec.verticalGlossAlpha(isDark)
    val dividerColor = colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.10f)

    val popupWidthPx = with(density) { parentWidth.toPx() }
    val popupHeightPx = with(density) { parentHeight.toPx() }
    val blurPadPx = with(density) { popupBlurPad.toPx() }
    val popupLeftPx = showLocation.x - popupWidthPx / 2f
    val popupTopPx = showLocation.y - popupHeightPx / 2f
    val hasPopupLocation = showLocation.x.isFinite() && showLocation.y.isFinite()

    AnimatedVisibility(
        modifier = Modifier
            .graphicsLayer {
                val offsetX = parentWidth.toPx() / 2f
                val offsetY = parentHeight.toPx() / 2f
                translationX = showLocation.x - offsetX
                translationY = showLocation.y - offsetY
            },
        visible = state.showMoveScreenActionPopup,
        enter = fadeIn(animationSpec) + scaleIn(animationSpec, 0.9f),
        exit = fadeOut(animationSpec) + scaleOut(animationSpec, 0.9f),
    ) {
        // 旧版用 SystemFontScaleHandler(false) 锁死字号；这里同样固定 fontScale=1，
        // 避免大字体把 70x150dp 的三行菜单撑破。
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale = 1f),
        ) {
            Box(
                modifier = Modifier
                    .width(parentWidth)
                    .height(parentHeight)
                    .onGloballyPositioned {
                        state.updateActionPopupBounds(it.boundsInRoot())
                    }
                    .shadow(elevation = 4.dp, shape = shape)
                    .clip(shape),
            ) {
                if (hasPopupLocation) {
                    // 外扩一圈再糊，菜单四条边不会因为层边缘被裁出黑边。
                    Box(
                        modifier = Modifier
                            .offset(x = -popupBlurPad, y = -popupBlurPad)
                            .requiredSize(
                                parentWidth + popupBlurPad * 2f,
                                parentHeight + popupBlurPad * 2f,
                            )
                            .blur(
                                radius = popupBlurRadius,
                                edgeTreatment = BlurredEdgeTreatment.Unbounded,
                            )
                            .drawBehind {
                                translate(
                                    left = -(popupLeftPx - blurPadPx),
                                    top = -(popupTopPx - blurPadPx),
                                ) {
                                    drawImage(screenshot)
                                }
                            },
                    )
                }

                // tint 必须盖在模糊层上面；外层的 background/border 会画在子内容下面，不能用。
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(glassTint),
                )

                if (radialGlossAlpha > 0.001f || verticalGlossAlpha > 0.001f) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                if (radialGlossAlpha > 0.001f) {
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0f to Color.White.copy(alpha = radialGlossAlpha),
                                                0.56f to Color.Transparent,
                                            ),
                                            center = Offset(
                                                x = size.width * 0.16f,
                                                y = -size.height * 0.22f,
                                            ),
                                            radius = size.width * 1.30f,
                                        ),
                                    )
                                }
                                if (verticalGlossAlpha > 0.001f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0f to Color.White.copy(alpha = verticalGlossAlpha),
                                                0.38f to Color.Transparent,
                                            ),
                                        ),
                                    )
                                }
                            },
                    )
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    MoveScreenAction.entries.forEachIndexed { index, action ->
                        key(action) {
                            // 命中 bounds 挂在整行 Box 上（不是 Text），分隔线不会变成选不中的死区。
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .onGloballyPositioned {
                                        state.updateActionBounds(action, it.boundsInRoot())
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = when (action) {
                                        MoveScreenAction.TAP -> stringResource(R.string.gesture_short_single_tap)
                                        MoveScreenAction.DOUBLE_TAP -> stringResource(R.string.gesture_short_double_tap)
                                        MoveScreenAction.LONG_PRESS -> stringResource(R.string.gesture_short_long_press)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colorScheme.onSurface,
                                )
                                if (index < MoveScreenAction.entries.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 10.dp)
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(dividerColor),
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(glassBorderWidth, glassBorderColor, shape),
                )
            }
        }
    }
}
