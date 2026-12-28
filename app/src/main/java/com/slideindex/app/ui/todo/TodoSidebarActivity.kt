package com.slideindex.app.ui.todo

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.slideindex.app.MainActivity
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.todo.TodoPreferences
import com.slideindex.app.todo.TodoSidebarBlurScope
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.resolveSidebarBackgroundArgb
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * 待办侧边栏：复用完整待办页，在一个透明窗口中绘制遮罩和右侧面板。
 * 通过独立 Activity 承载，图片选择、AI 识别配置、日历权限、新建/编辑弹窗全部沿用待办页实现；
 * TodoScreen(sidebarMode = true) 会隐藏顶栏的全局设置入口，并把四象限改成纵向排列。
 */
class TodoSidebarActivity : ComponentActivity() {
    private val dismissRequest = mutableIntStateOf(0)
    private val imeBottomPx = mutableIntStateOf(0)
    private val sessionId = mutableIntStateOf(1)
    private val currentPrefs = mutableStateOf(TodoPreferences())
    private val currentCapture = mutableStateOf<SidebarCapture?>(null)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val idleFinishRunnable = Runnable {
        if (!isFinishing && !isDestroyed) finish()
    }
    private var panelTopPx = 0
    private var panelLeftPx = 0
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    private var swipeEligible = false
    private var swipeTriggered = false
    private var swipeThreshold = 0f
    private var swipeEdgeZonePx = 0f
    private var swipeHeaderZonePx = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableWindowTransition(Activity.OVERRIDE_TRANSITION_OPEN)
        val density = resources.displayMetrics.density
        swipeThreshold = (ViewConfiguration.get(this).scaledTouchSlop * 4f)
            .coerceAtLeast(72f * density)
        swipeEdgeZonePx = 32f * density
        swipeHeaderZonePx = 56f * density
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        window.attributes = window.attributes.apply {
            gravity = Gravity.TOP or Gravity.END
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            dimAmount = 0f
        }
        applyLaunchIntent(intent)
        setContent {
            TodoSidebarHost(
                sessionId = sessionId.intValue,
                prefs = currentPrefs.value,
                capture = currentCapture.value,
                dismissRequest = dismissRequest.intValue,
                imeBottomPx = imeBottomPx.intValue,
                onDismissed = { hideToBackground() },
                onOpenTodoPage = { openTodoPage() },
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            imeBottomPx.intValue = imeInsets.bottom
            insets
        }
        ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        disableWindowTransition(Activity.OVERRIDE_TRANSITION_OPEN)
        mainHandler.removeCallbacks(idleFinishRunnable)
        dismissRequest.intValue = 0
        swipeTriggered = false
        swipeEligible = false
        applyLaunchIntent(intent)
        sessionId.intValue += 1
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(idleFinishRunnable)
        currentCapture.value?.recycleIfCompleted()
        currentCapture.value = null
        super.onDestroy()
    }

    private fun applyLaunchIntent(intent: Intent) {
        val storedPrefs = TodoStore.loadPreferences(this)
        val systemDark = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val background = storedPrefs.resolveSidebarBackgroundArgb(systemDark)
        val prefs = storedPrefs.copy(
            sidebarBackgroundArgb = if (storedPrefs.sidebarBlurEnabled && storedPrefs.sidebarBackgroundFollowSystem) {
                // 默认玻璃提高遮盖度，保留用户指定的更高不透明度。
                val alpha = maxOf(background ushr 24, 0x94)
                (background and 0x00FFFFFF) or (alpha shl 24)
            } else background,
        )
        currentPrefs.value = prefs
        currentCapture.value?.recycleIfCompleted()
        currentCapture.value = intent.extras?.getBinder(EXTRA_CAPTURE) as? SidebarCapture
        val dm = resources.displayMetrics
        val endMarginPx = (PANEL_END_MARGIN_DP * dm.density).roundToInt()
        val panelWidthPx = (dm.widthPixels * prefs.sidebarWidthPercent / 100f).roundToInt()
        panelTopPx = (prefs.sidebarTopInsetDp * dm.density).roundToInt()
        panelLeftPx = (dm.widthPixels - endMarginPx - panelWidthPx).coerceAtLeast(0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val enableScreenBlur = prefs.sidebarBlurEnabled &&
                prefs.sidebarBlurScope == TodoSidebarBlurScope.SCREEN
            configureBlurBehind(if (enableScreenBlur) prefs.sidebarBlurRadiusDp else 0f)
        }
    }

    private fun hideToBackground() {
        currentCapture.value?.recycleIfCompleted()
        currentCapture.value = null
        disableWindowTransition(Activity.OVERRIDE_TRANSITION_CLOSE)
        mainHandler.removeCallbacks(idleFinishRunnable)
        mainHandler.postDelayed(idleFinishRunnable, IDLE_FINISH_MS)
        if (!moveTaskToBack(true)) {
            finish()
        }
    }

    private fun disableWindowTransition(overrideType: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(overrideType, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /**
     * 在 Activity 分发层仅对“顶栏或面板左缘窄带”起手的右滑触发关闭；
     * 内容区（如日历翻月、横向标签栏）的左右滑动完全交给 Compose 处理。
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (swipeTriggered) {
            if (ev.actionMasked == MotionEvent.ACTION_UP ||
                ev.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                swipeTriggered = false
                swipeEligible = false
            }
            return true
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeDownX = ev.rawX
                swipeDownY = ev.rawY
                val localX = ev.rawX - panelLeftPx
                val localY = ev.rawY - panelTopPx
                val inLeftEdge = localX in 0f..swipeEdgeZonePx
                val inTopHeader = localX >= 0f && localY in 0f..swipeHeaderZonePx
                swipeEligible = inLeftEdge || inTopHeader
            }
            MotionEvent.ACTION_MOVE -> {
                if (swipeEligible && ev.pointerCount == 1) {
                    val dx = ev.rawX - swipeDownX
                    val dy = ev.rawY - swipeDownY
                    if (dx > swipeThreshold && dx > kotlin.math.abs(dy) * 1.3f) {
                        swipeTriggered = true
                        dismissRequest.intValue += 1
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swipeEligible = false
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun configureBlurBehind(radiusDp: Float) {
        val radius = (radiusDp * resources.displayMetrics.density).roundToInt().coerceAtLeast(0)
        window.attributes = window.attributes.apply {
            if (radius > 0) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            } else {
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            }
            blurBehindRadius = radius
        }
        // DecorView 在 onCreate 早期可能尚未创建；post 到首帧后再安全设置背景模糊半径。
        window.decorView.post {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    window.setBackgroundBlurRadius(radius)
                }
            }
        }
    }

    private fun openTodoPage() {
        mainHandler.removeCallbacks(idleFinishRunnable)
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_NAV_ROUTE, MainActivity.NAV_ROUTE_TODO)
        }
        startActivity(intent)
        finish()
    }

    companion object {
        internal const val PANEL_END_MARGIN_DP = 10
        private const val IDLE_FINISH_MS = 10L * 60 * 1000L
        private const val EXTRA_CAPTURE = "todo_sidebar_capture"

        fun launch(context: Context) {
            val prefs = TodoStore.loadPreferences(context)
            val intent = Intent(context, TodoSidebarActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            if (prefs.sidebarBlurEnabled && prefs.sidebarBlurScope == TodoSidebarBlurScope.SIDEBAR) {
                // 先请求底层画面，再立即启动窗口。每次启动只持有自己的截图。
                val capture = SidebarCapture()
                val started = runCatching {
                    SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                        val bitmap = (outcome as? ScreenshotCaptureOutcome.Success)?.bitmap
                        capture.result.complete(bitmap)
                    }
                }.getOrDefault(false)
                if (started) intent.putExtras(Bundle().apply { putBinder(EXTRA_CAPTURE, capture) })
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

// 仅在同进程内传递本次启动的截图，避免 JPEG 编解码和大位图跨 Binder 复制。
private const val BACKDROP_SCALE = 4

private class SidebarCapture : Binder() {
    val result = CompletableDeferred<Bitmap?>()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun recycleIfCompleted() {
        if (result.isCompleted) {
            runCatching {
                val bmp = result.getCompleted()
                if (bmp != null && !bmp.isRecycled) bmp.recycle()
            }
        } else {
            result.invokeOnCompletion {
                runCatching {
                    val bmp = result.getCompleted()
                    if (bmp != null && !bmp.isRecycled) bmp.recycle()
                }
            }
        }
    }
}

@Composable
private fun TodoSidebarHost(
    sessionId: Int,
    prefs: TodoPreferences,
    capture: SidebarCapture?,
    dismissRequest: Int,
    imeBottomPx: Int,
    onDismissed: () -> Unit,
    onOpenTodoPage: () -> Unit,
) {
    val density = LocalDensity.current
    var closed by remember(sessionId) { mutableStateOf(false) }

    val statusTopDp = with(density) {
        WindowInsets.statusBars.getTop(density).toDp()
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val margin = TodoSidebarActivity.PANEL_END_MARGIN_DP.dp
        val panelWidth = maxWidth * (prefs.sidebarWidthPercent / 100f)
        val imeVisible = WindowInsets.ime.getBottom(density) > 0
        val bottomInset = if (imeVisible) 0.dp else prefs.sidebarBottomInsetDp.dp
        val topInset = maxOf(prefs.sidebarTopInsetDp.dp, statusTopDp)
        val panelHeight = (maxHeight - topInset - bottomInset).coerceAtLeast(0.dp)
        val travel = with(density) { (panelWidth + margin).toPx() }
        val screenSize = with(density) {
            IntSize((maxWidth / BACKDROP_SCALE).roundToPx(), (maxHeight / BACKDROP_SCALE).roundToPx())
        }
        val screenOffset = with(density) {
            IntOffset((travel / BACKDROP_SCALE - screenSize.width).roundToInt(), -(topInset / BACKDROP_SCALE).roundToPx())
        }
        val progressAnim = remember { Animatable(0f) }
        val progress = progressAnim.value
        var contentLaidOut by remember { mutableStateOf(false) }
        var blurBackdrop by remember(sessionId) { mutableStateOf<ImageBitmap?>(null) }
        val backdropAlpha by animateFloatAsState(
            targetValue = if (blurBackdrop != null && !closed) 1f else 0f,
            animationSpec = tween(120),
            label = "sidebarBackdropAlpha",
        )
        LaunchedEffect(sessionId, capture) {
            blurBackdrop = null
            val bitmap = capture?.result?.await() ?: return@LaunchedEffect
            val backdrop = withContext(Dispatchers.Default) {
                try {
                    if (bitmap.isRecycled) return@withContext null
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width / BACKDROP_SCALE).coerceAtLeast(1),
                        (bitmap.height / BACKDROP_SCALE).coerceAtLeast(1),
                        true,
                    ).asImageBitmap()
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            if (!closed && backdrop != null) blurBackdrop = backdrop
        }
        LaunchedEffect(sessionId, closed) {
            if (!closed) {
                progressAnim.snapTo(0f)
                snapshotFlow { contentLaidOut }.first { it }
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            } else {
                progressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(180, easing = FastOutLinearInEasing),
                )
                blurBackdrop = null
                onDismissed()
            }
        }
        val dismiss: () -> Unit = { closed = true }
        LaunchedEffect(dismissRequest) {
            if (dismissRequest > 0 && !closed) dismiss()
        }
        BackHandler(enabled = !closed) { dismiss() }

        // 手势留给内容区自己的列表滚动；侧边栏关闭仍由点击遮罩/返回/顶部区域处理。
        val content: @Composable () -> Unit = {
            TodoScreen(
                onBack = dismiss,
                onOpenNotificationSettings = onOpenTodoPage,
                onOpenTodoPreferences = onOpenTodoPage,
                sidebarMode = true,
                sidebarBackgroundArgb = prefs.sidebarBackgroundArgb,
                sidebarTagsSearchAtBottom = prefs.sidebarTagsSearchAtBottom,
                sidebarWidthPercent = prefs.sidebarWidthPercent,
                sidebarBlurActive = prefs.sidebarBlurEnabled,
                sidebarImeInset = with(density) { imeBottomPx.toDp() },
                sidebarBottomBackgroundAlpha = prefs.sidebarBottomBackgroundAlpha,
                sidebarBottomBlurRadiusDp = prefs.sidebarBottomBlurRadiusDp,
            )
        }

        val panelShape = RoundedCornerShape(24.dp)
        val panelBorderColor = ComposeColor.White.copy(alpha = 0.25f)
        // 遮罩严格跟随滑入/滑出进度渐变，避免面板未就绪时先黑屏干等。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = progress.coerceIn(0f, 1f)
                }
                .background(ComposeColor.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { dismiss() },
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topInset, end = margin)
                .width(panelWidth)
                .height(panelHeight)
                .graphicsLayer { translationX = (1f - progress) * travel }
                .clip(panelShape)
                .border(1.dp, panelBorderColor, panelShape),
        ) {
            blurBackdrop?.let { backdrop ->
                // 在面板边界内绘制屏幕对应区域，保持原画面的空间位置；截图稍晚到达时柔和淡入。
                Box(
                    Modifier.size(panelWidth / BACKDROP_SCALE, panelHeight / BACKDROP_SCALE)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = BACKDROP_SCALE.toFloat()
                            scaleY = BACKDROP_SCALE.toFloat()
                            alpha = backdropAlpha
                        }
                        .blur((prefs.sidebarBlurRadiusDp / BACKDROP_SCALE).dp)
                        .drawWithCache {
                            onDrawBehind { drawImage(backdrop, dstOffset = screenOffset, dstSize = screenSize) }
                        },
                )
            }
            Box(
                modifier = Modifier.fillMaxSize()
                    .onGloballyPositioned { contentLaidOut = true }
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val reveal = (progress / 0.65f).coerceIn(0f, 1f)
                        alpha = LinearOutSlowInEasing.transform(reveal)
                        translationX = (1f - reveal) * 12.dp.toPx()
                    },
            ) {
                OverlayAwareModuleTheme { MiuixTopLayerRoot { content() } }
            }
        }
    }
}
