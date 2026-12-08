package com.slideindex.app.widget.component

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.net.Uri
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.overlay.OverlayCompose
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.setupBackgroundBlur
import kotlin.math.roundToInt

/**
 * 热点资讯的独立悬浮窗宿主（一墨同款一体化外壳 + 系统级跨窗毛玻璃）：
 * - 底层由 `setupBackgroundBlur` 驱动真实跨窗毛玻璃；
 * - 顶部居中三点手柄：拖动移动悬浮窗位置；
 * - 底部内嵌 60dp 小横条：实时跟手上浮/收缩/渐隐，超阈值松手关闭；
 * - 右下角贴边圆弧手柄：拖拽实时缩放尺寸（松手落盘）。
 */
object HotNewsFloatOverlayWindow {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootFrame: FrameLayout? = null
    private var cardHostView: android.view.View? = null
    private var owner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null
    private var params: WindowManager.LayoutParams? = null
    private var appContext: Context? = null
    private var startWidthDp = 310
    private var startHeightDp = 420

    val isShowing: Boolean get() = rootFrame != null

    fun show(context: Context): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            error("HotNewsFloatOverlayWindow.show must be called on the main thread")
        }
        if (isShowing) return true
        if (!Settings.canDrawOverlays(context)) return false
        val hostContext = context.applicationContext
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val (wDp, hDp) = HotNewsPrefs.floatSize(hostContext)
        startWidthDp = wDp
        startHeightDp = hDp
        val dm = hostContext.resources.displayMetrics
        val density = dm.density
        val widthPx = (wDp * density).roundToInt()
        val heightPx = (hDp * density).roundToInt()
        val dismissThresholdPx = 56f * density

        val isDark = (hostContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val spec = OverlayMaterialSpec.fromContext(hostContext)
        val blurActive = spec.isWidgetPanelCardBlurEnabled &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
        val cornerRadiusPx = 20f * density
        val blurRadiusPx = if (blurActive) spec.blurRadiusPx(density).coerceAtLeast((24f * density).roundToInt()) else 0

        val container = FrameLayout(hostContext).apply {
            clipChildren = false
            clipToPadding = false
        }
        val composeOwner = OverlayComposeOwner()
        container.setViewTreeLifecycleOwner(composeOwner)
        container.setViewTreeViewModelStoreOwner(composeOwner)
        container.setViewTreeSavedStateRegistryOwner(composeOwner)
        val composeView = OverlayCompose.createComposeView(hostContext, composeOwner)
        container.addView(
            composeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        composeView.setContent {
            HotNewsFloatContent(
                hasWindowBlur = blurActive,
                dismissThresholdPx = dismissThresholdPx,
                onSwipeProgress = { offsetY ->
                    composeView.animate().cancel()
                    val clampedY = offsetY.coerceAtMost(0f)
                    val progress = (-clampedY / dismissThresholdPx).coerceIn(0f, 1f)
                    val scale = 1f - progress * 0.12f
                    composeView.translationY = clampedY * 0.55f
                    composeView.scaleX = scale
                    composeView.scaleY = scale
                    composeView.alpha = 1f - progress * 0.72f
                },
                onSwipeRelease = { shouldDismiss ->
                    composeView.animate().cancel()
                    if (shouldDismiss) {
                        composeView.animate()
                            .translationY(-dismissThresholdPx * 1.4f)
                            .scaleX(0.84f)
                            .scaleY(0.84f)
                            .alpha(0f)
                            .setDuration(150L)
                            .setInterpolator(DecelerateInterpolator())
                            .withEndAction { dismiss() }
                            .start()
                    } else {
                        composeView.animate()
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
                    val lp = params ?: return@HotNewsFloatContent
                    val maxX = (dm.widthPixels - lp.width / 3).coerceAtLeast(0)
                    val maxY = (dm.heightPixels - lp.height / 3).coerceAtLeast(0)
                    lp.x = (lp.x + dx).coerceIn(-lp.width * 2 / 3, maxX)
                    lp.y = (lp.y + dy).coerceIn(0, maxY)
                    runCatching { wm.updateViewLayout(container, lp) }
                },
                onResize = { dw, dh ->
                    val lp = params ?: return@HotNewsFloatContent
                    lp.width = (lp.width + dw).coerceIn(minWidthPx(density), maxWidthPx(density))
                    lp.height = (lp.height + dh).coerceIn(minHeightPx(density), maxHeightPx(density))
                    runCatching { wm.updateViewLayout(container, lp) }
                },
                onResizeFinished = {
                    val lp = params ?: return@HotNewsFloatContent
                    HotNewsPrefs.setFloatSize(
                        hostContext,
                        (lp.width / density).roundToInt(),
                        (lp.height / density).roundToInt(),
                    )
                },
            )
        }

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
        }

        return runCatching {
            wm.addView(container, lp)
            if (blurActive) {
                composeView.post {
                    setupBackgroundBlur(
                        view = composeView,
                        cornerRadiusPx = cornerRadiusPx,
                        blurRadiusPx = blurRadiusPx,
                        tintColor = android.graphics.Color.TRANSPARENT,
                    )
                }
            }
            rootFrame = container
            cardHostView = composeView
            owner = composeOwner
            windowManager = wm
            params = lp
            appContext = hostContext
            true
        }.getOrElse {
            runCatching { composeOwner.destroy() }
            false
        }
    }

    fun dismiss() {
        val v = rootFrame ?: return
        rootFrame = null
        cardHostView?.animate()?.cancel()
        cardHostView = null
        runCatching { windowManager?.removeView(v) }
        owner?.destroy()
        owner = null
        params = null
        appContext = null
    }

    private fun minWidthPx(density: Float) = (220 * density).roundToInt()
    private fun maxWidthPx(density: Float) = (900 * density).roundToInt()
    private fun minHeightPx(density: Float) = (180 * density).roundToInt()
    private fun maxHeightPx(density: Float) = (1200 * density).roundToInt()
}

private val FloatCardCornerRadius = 20.dp

@Composable
private fun HotNewsFloatContent(
    hasWindowBlur: Boolean,
    dismissThresholdPx: Float,
    onSwipeProgress: (Float) -> Unit,
    onSwipeRelease: (Boolean) -> Unit,
    onMove: (Int, Int) -> Unit,
    onResize: (Int, Int) -> Unit,
    onResizeFinished: () -> Unit,
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val chromeColor = if (isDark) Color(0x78FFFFFF) else Color(0x661A1C20)
    var dragUp by remember { mutableFloatStateOf(0f) }

    Box(modifier = Modifier.fillMaxSize()) {
        HotNewsCard(
            componentType = BuiltinComponentCatalog.TYPE_HOT_NEWS,
            topExtraPadding = 6.dp,
            bottomExtraPadding = 6.dp,
            hasWindowBlur = hasWindowBlur,
            onOpen = { url ->
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        )

        // 顶部居中三点手柄：拖动移动悬浮窗位置
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(88.dp)
                .height(22.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onMove(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                    }
                },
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

        // 底部内嵌 60dp 小横条：实时跟手上滑收缩渐隐，超过阈值松手关闭
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(108.dp)
                .height(20.dp)
                .pointerInput(Unit) {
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
        HotNewsFloatResizeArcHandle(
            cornerRadius = FloatCardCornerRadius,
            color = chromeColor,
            onResize = onResize,
            onResizeFinished = onResizeFinished,
        )
    }
}

@Composable
private fun BoxScope.HotNewsFloatResizeArcHandle(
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
