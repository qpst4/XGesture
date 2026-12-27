package com.slideindex.app.ui.todo

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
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
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 待办侧边栏：复用完整待办页，只把窗口收窄并贴在屏幕右侧。
 * 通过独立 Activity 承载，图片选择、AI 识别配置、日历权限、新建/编辑弹窗全部沿用待办页实现；
 * TodoScreen(sidebarMode = true) 会隐藏顶栏的全局设置入口，并把四象限改成纵向排列。
 */
class TodoSidebarActivity : ComponentActivity() {
    private val dismissRequest = mutableIntStateOf(0)
    private val imeBottomPx = mutableIntStateOf(0)
    private var panelOnlyWindow = false
    private var panelTopPx = 0
    private var panelBottomPx = 0
    private var panelLeftPx = 0
    private var screenHeightPx = 0
    private var blurBackdrop: ImageBitmap? = null
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    private var swipeEligible = false
    private var swipeTriggered = false
    private var swipeThreshold = 0f
    private var swipeEdgeZonePx = 0f
    private var swipeHeaderZonePx = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        swipeThreshold = (ViewConfiguration.get(this).scaledTouchSlop * 4f)
            .coerceAtLeast(72f * density)
        swipeEdgeZonePx = 32f * density
        swipeHeaderZonePx = 56f * density
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        val storedPrefs = TodoStore.loadPreferences(this)
        val systemDark = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val prefs = storedPrefs.copy(
            sidebarBackgroundArgb = storedPrefs.resolveSidebarBackgroundArgb(systemDark),
        )
        panelOnlyWindow = intent.getBooleanExtra(EXTRA_PANEL_ONLY, false)
        if (panelOnlyWindow) {
            blurBackdrop = loadPanelBackdrop(intent.getStringExtra(EXTRA_BLUR_IMAGE_PATH), prefs)
        }
        if (panelOnlyWindow) {
            configurePanelWindow(prefs)
        } else {
            val dm = resources.displayMetrics
            val endMarginPx = (PANEL_END_MARGIN_DP * dm.density).roundToInt()
            val panelWidthPx = (dm.widthPixels * prefs.sidebarWidthPercent / 100f).roundToInt()
            panelTopPx = (prefs.sidebarTopInsetDp * dm.density).roundToInt()
            panelLeftPx = (dm.widthPixels - endMarginPx - panelWidthPx).coerceAtLeast(0)
            window.attributes = window.attributes.apply {
                gravity = Gravity.TOP or Gravity.END
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                configureBlurBehind(
                    prefs.sidebarBlurEnabled,
                    prefs.sidebarBlurRadiusDp,
                )
            }
        }
        setContent {
            OverlayAwareModuleTheme {
                TodoSidebarHost(
                    prefs = prefs,
                    panelOnlyWindow = panelOnlyWindow,
                    blurBackdrop = blurBackdrop,
                    dismissRequest = dismissRequest.intValue,
                    imeBottomPx = imeBottomPx.intValue,
                    onFinish = { finish() },
                    onOpenTodoPage = { openTodoPage() },
                )
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            imeBottomPx.intValue = imeInsets.bottom
            if (panelOnlyWindow) {
                updatePanelHeightForIme(insets.isVisible(WindowInsetsCompat.Type.ime()))
            }
            insets
        }
        ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_DISMISS) {
            dismissRequest.intValue += 1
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

    private fun configurePanelWindow(prefs: TodoPreferences) {
        val dm = resources.displayMetrics
        screenHeightPx = dm.heightPixels
        val endMarginPx = (PANEL_END_MARGIN_DP * dm.density).roundToInt()
        panelTopPx = (prefs.sidebarTopInsetDp * dm.density).roundToInt()
        panelBottomPx = (prefs.sidebarBottomInsetDp * dm.density).roundToInt()
        val width = (dm.widthPixels * prefs.sidebarWidthPercent / 100f).roundToInt().coerceAtLeast(1)
        val height = (screenHeightPx - panelTopPx - panelBottomPx).coerceAtLeast(1)
        panelLeftPx = (dm.widthPixels - endMarginPx - width).coerceAtLeast(0)
        window.attributes = window.attributes.apply {
            gravity = Gravity.TOP or Gravity.END
            this.width = width
            this.height = height
            x = endMarginPx
            y = panelTopPx
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            dimAmount = 0f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
    }

    /** 仅侧边栏窗口模式：输入法弹出时临时去掉底部距离，收起后恢复。 */
    private fun updatePanelHeightForIme(imeVisible: Boolean) {
        if (!panelOnlyWindow) return
        val targetHeight = (screenHeightPx - panelTopPx -
            if (imeVisible) 0 else panelBottomPx).coerceAtLeast(1)
        if (window.attributes.height != targetHeight) {
            window.attributes = window.attributes.apply { height = targetHeight }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun configureBlurBehind(enabled: Boolean, radiusDp: Float) {
        val radius = (radiusDp * resources.displayMetrics.density).roundToInt()
        window.attributes = window.attributes.apply {
            if (enabled) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = radius
            } else {
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                blurBehindRadius = 0
            }
        }
        // DecorView 在 onCreate 早期可能尚未创建；post 到首帧后再安全设置背景模糊半径。
        window.decorView.post {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    window.setBackgroundBlurRadius(if (enabled) radius else 0)
                }
            }
        }
    }

    private fun loadPanelBackdrop(path: String?, prefs: TodoPreferences): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        val source = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return null
        return runCatching {
            val dm = resources.displayMetrics
            val screenW = dm.widthPixels
            val screenH = dm.heightPixels
            val panelW = (screenW * prefs.sidebarWidthPercent / 100f).roundToInt()
            val top = (prefs.sidebarTopInsetDp * dm.density).roundToInt()
            val bottom = (prefs.sidebarBottomInsetDp * dm.density).roundToInt()
            val panelH = (screenH - top - bottom).coerceAtLeast(1)
            val sx = source.width / screenW.toFloat()
            val sy = source.height / screenH.toFloat()
            val endMarginPx = (PANEL_END_MARGIN_DP * dm.density).roundToInt()
            val left = ((screenW - panelW - endMarginPx) * sx).roundToInt().coerceIn(0, source.width - 1)
            val topPx = (top * sy).roundToInt().coerceIn(0, source.height - 1)
            val w = (panelW * sx).roundToInt().coerceAtLeast(1).coerceAtMost(source.width - left)
            val h = (panelH * sy).roundToInt().coerceAtLeast(1).coerceAtMost(source.height - topPx)
            Bitmap.createBitmap(source, left, topPx, w, h).asImageBitmap()
        }.getOrNull()
    }

    private fun openTodoPage() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_NAV_ROUTE, MainActivity.NAV_ROUTE_TODO)
        }
        startActivity(intent)
        finish()
    }

    companion object {
        const val ACTION_DISMISS = "com.slideindex.app.action.TODO_SIDEBAR_DISMISS"
        const val EXTRA_PANEL_ONLY = "todo_sidebar_panel_only"
        private const val PANEL_END_MARGIN_DP = 10

        /** 根据毛玻璃作用范围选择单窗口或“全屏遮罩 + 侧边栏窗口”。 */
        const val EXTRA_BLUR_IMAGE_PATH = "todo_sidebar_blur_image_path"

        fun launch(context: Context) {
            val prefs = TodoStore.loadPreferences(context)
            val panelOnly = prefs.sidebarBlurEnabled &&
                prefs.sidebarBlurScope == TodoSidebarBlurScope.SIDEBAR
            val needsScreenshot = panelOnly
            val startPanel: (String?) -> Unit = { path ->
                val target = if (panelOnly) {
                    TodoSidebarScrimActivity::class.java
                } else {
                    TodoSidebarActivity::class.java
                }
                val intent = Intent(context, target).apply {
                    // 放进独立任务，避免复用主 App 的任务把 MainActivity 一并带到前台。
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                    if (path != null) putExtra(EXTRA_BLUR_IMAGE_PATH, path)
                }
                runCatching { context.startActivity(intent) }
            }
            if (!needsScreenshot) {
                startPanel(null)
                return
            }
            val started = runCatching {
                SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                    val bitmap = (outcome as? ScreenshotCaptureOutcome.Success)?.bitmap
                    val path = bitmap?.let { saveBlurBackdrop(context, it) }
                    runCatching { bitmap?.recycle() }
                    startPanel(path)
                }
            }.getOrDefault(false)
            // 无障碍截图不可用时仍然打开侧边栏，只是没有背景图模糊。
            if (!started) startPanel(null)
        }

        private fun saveBlurBackdrop(context: Context, bitmap: Bitmap): String? = runCatching {
            val file = File(context.cacheDir, "todo_sidebar_blur.jpg")
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) return null
            }
            file.absolutePath
        }.getOrNull()
    }
}

@Composable
private fun TodoSidebarHost(
    prefs: TodoPreferences,
    panelOnlyWindow: Boolean,
    blurBackdrop: ImageBitmap?,
    dismissRequest: Int,
    imeBottomPx: Int,
    onFinish: () -> Unit,
    onOpenTodoPage: () -> Unit,
) {
    val density = LocalDensity.current
    var closed by remember { mutableStateOf(false) }

    val statusTopDp = with(density) {
        WindowInsets.statusBars.getTop(density).toDp()
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelWidth = if (panelOnlyWindow) {
            maxWidth
        } else {
            maxWidth * (prefs.sidebarWidthPercent / 100f)
        }
        val imeVisible = WindowInsets.ime.getBottom(density) > 0
        // 输入法弹出时搜索框已经随 IME 抬高，不再额外保留“距屏幕底部距离”。
        val bottomInset = if (imeVisible || panelOnlyWindow) 0.dp else prefs.sidebarBottomInsetDp.dp
        val topInset = if (panelOnlyWindow) {
            statusTopDp
        } else {
            prefs.sidebarTopInsetDp.dp + statusTopDp
        }
        val panelHeight = if (panelOnlyWindow) {
            (maxHeight - statusTopDp).coerceAtLeast(0.dp)
        } else {
            (maxHeight - topInset - bottomInset).coerceAtLeast(0.dp)
        }
        val panelWidthPx = with(density) { panelWidth.toPx() }
        var offsetPx by remember { mutableFloatStateOf(panelWidthPx) }
        var dragging by remember { mutableStateOf(false) }
        val animatedOffset by animateFloatAsState(
            targetValue = offsetPx,
            animationSpec = if (dragging) snap() else tween(220),
            label = "todoSidebarSlide",
        )
        LaunchedEffect(panelWidthPx) {
            if (!closed) offsetPx = 0f
        }
        LaunchedEffect(closed) {
            if (closed) {
                delay(230)
                onFinish()
            }
        }
        val dismiss: () -> Unit = {
            if (!closed) {
                closed = true
                dragging = false
                offsetPx = panelWidthPx
            }
        }
        LaunchedEffect(dismissRequest) {
            if (dismissRequest > 0 && !closed) dismiss()
        }
        BackHandler(enabled = !closed) { dismiss() }

        // 手势留给内容区自己的列表滚动；侧边栏关闭仍由点击遮罩/返回/顶部区域处理。
        val dragModifier = Modifier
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
        if (panelOnlyWindow) {
            // 这个 Activity 的窗口本身就是侧边栏区域，外层 Scrim 由 TodoSidebarScrimActivity 提供。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                    .clip(panelShape)
                    .border(1.dp, panelBorderColor, panelShape)
                    .then(dragModifier),
            ) {
                if (blurBackdrop != null) {
                    Image(
                        bitmap = blurBackdrop,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(prefs.sidebarBlurRadiusDp.dp),
                        contentScale = ContentScale.Crop,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusTopDp),
                ) {
                    content()
                }
            }
        } else {
            // 全屏透明窗口：点击侧边栏以外的空白区域关闭。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ComposeColor.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { dismiss() },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topInset, end = 10.dp)
                    .width(panelWidth)
                    .height(panelHeight)
                    .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                    .clip(panelShape)
                    .border(1.dp, panelBorderColor, panelShape)
                    .then(dragModifier),
            ) {
                content()
            }
        }
    }
}
