package com.slideindex.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * 覆盖层提示条：用独立悬浮窗显示一句提示。
 *
 * 窗口挂在无障碍服务那层（`TYPE_ACCESSIBILITY_OVERLAY`），避免被应用层全屏浮窗遮挡。
 *
 * 动画约定（进退对称，避免“斜着跑”）：
 * - 窗口为 `WRAP_CONTENT` 且**生命周期内尺寸恒定**：胶囊始终在组合里，进退场只改
 *   `graphicsLayer` 的 translationY / scale / alpha，不再用 AnimatedVisibility 去撑大/收缩窗口
 *   （窗口尺寸变化会让 WindowManager 重新居中，叠加竖向滑动就变成斜向）。
 * - 窗口内部预留透明的上下/左右缓冲区，保证竖向上浮与横向划出不被窗口边界裁掉。
 */
object OverlayToastWindow {
    private const val TAG = "OverlayToastWindow"
    private const val AUTO_HIDE_MS = 2_000L
    private const val EXIT_DETACH_DELAY_MS = 200L
    private const val BOTTOM_MARGIN_DP = 96

    /** 窗口内部透明缓冲：底部给上浮留位，左右给划出留位。 */
    internal const val BUFFER_BOTTOM_DP = 24
    internal const val BUFFER_HORIZONTAL_DP = 32

    private val mainHandler = Handler(Looper.getMainLooper())
    private val messageState: MutableState<String?> = mutableStateOf(null)
    private val iconState: MutableState<ImageVector?> = mutableStateOf(Icons.Default.Check)
    private val iconTintState: MutableState<Color?> = mutableStateOf(null)
    private val visibleState: MutableState<Boolean> = mutableStateOf(false)
    private val showIdState: MutableState<Int> = mutableStateOf(0)

    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var hideToken = 0

    fun show(
        context: Context,
        message: String,
        icon: ImageVector? = Icons.Default.Check,
        iconTint: Color? = null,
    ) {
        if (message.isBlank()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, message, icon, iconTint) }
            return
        }
        Log.i(TAG, "show: $message")
        if (!attach(context)) {
            runCatching { Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
            return
        }
        messageState.value = message
        iconState.value = icon
        iconTintState.value = iconTint
        showIdState.value = showIdState.value + 1
        // 新窗口内进度从 0 起步，LaunchedEffect 首次组合后才驱动进场，不会丢首帧。
        visibleState.value = true
        val token = ++hideToken
        mainHandler.postDelayed({
            if (token == hideToken) hide()
        }, AUTO_HIDE_MS)
    }

    fun hide(immediateDetach: Boolean = false) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hide(immediateDetach) }
            return
        }
        ++hideToken
        visibleState.value = false
        if (immediateDetach) {
            detach()
            return
        }
        mainHandler.postDelayed({
            if (visibleState.value) return@postDelayed
            detach()
        }, EXIT_DETACH_DELAY_MS)
    }

    private fun attach(context: Context): Boolean {
        if (composeView != null) return true
        val appContext = context.applicationContext
        val a11yHost = OverlayHostRuntime.accessibilityHostContext?.invoke()
        val host = a11yHost ?: appContext
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: run {
            Log.w(TAG, "attach: no WindowManager")
            return false
        }
        val overlayContext = OverlayCompose.themedContext(host)
        val dialogOwner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(overlayContext, dialogOwner).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setContent {
                val content: @Composable () -> Unit = {
                    OverlayToastContent(
                        visibleState = visibleState,
                        messageState = messageState,
                        iconState = iconState,
                        iconTintState = iconTintState,
                        showIdState = showIdState,
                        onSwipeDismiss = { hide(immediateDetach = true) },
                    )
                }
                val wrapper = OverlayHostRuntime.themeWrapper
                if (wrapper != null) wrapper.wrap(content) else content()
            }
        }
        val density = appContext.resources.displayMetrics.density
        val windowType = if (a11yHost != null) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // 窗口内部已预留底部缓冲，整体下移同等距离，胶囊视觉位置保持不变。
            y = ((BOTTOM_MARGIN_DP - BUFFER_BOTTOM_DP) * density).toInt()
            alpha = 1.0f
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        val added = runCatching {
            wm.addView(view, params)
            true
        }.getOrElse { error ->
            Log.w(TAG, "attach: addView failed (${error.javaClass.simpleName}: ${error.message})")
            OverlayCompose.disposeComposeView(view)
            dialogOwner.destroy()
            false
        }
        if (!added) return false
        Log.i(TAG, "attach: toast window added, type=$windowType host=${a11yHost != null}")
        windowManager = wm
        composeView = view
        owner = dialogOwner
        return true
    }

    private fun detach() {
        val view = composeView ?: return
        val wm = windowManager
        val dialogOwner = owner
        composeView = null
        owner = null
        windowManager = null
        if (wm != null) {
            runCatching { wm.removeView(view) }
        }
        OverlayCompose.teardownOverlayCompose(view, dialogOwner)
    }
}

@Composable
private fun OverlayToastContent(
    visibleState: MutableState<Boolean>,
    messageState: MutableState<String?>,
    iconState: MutableState<ImageVector?>,
    iconTintState: MutableState<Color?>,
    showIdState: MutableState<Int>,
    onSwipeDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 48.dp.toPx() }
    val flyOutPx = with(density) { (OverlayToastWindow.BUFFER_HORIZONTAL_DP * 3).dp.toPx() }
    val riseDistancePx = with(density) { 20.dp.toPx() }

    // 进退场共用同一个进度（0 = 隐藏，1 = 显示），同一轴、同一距离，曲线对称：
    // 进场弹簧上浮（带一点点回弹），退场短促收回（比进场略快）。
    val progress = remember { Animatable(0f) }
    val visible = visibleState.value
    LaunchedEffect(visible) {
        if (visible) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.8f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        } else {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing),
            )
        }
    }

    var dragOffsetX by remember(showIdState.value) { mutableFloatStateOf(0f) }
    var swipingOut by remember(showIdState.value) { mutableStateOf(false) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = tween(
            durationMillis = if (swipingOut) 160 else 90,
            easing = FastOutLinearInEasing,
        ),
        label = "toastDragX",
    )
    val dragAlpha = (1f - abs(animatedOffsetX) / (flyOutPx * 0.75f)).coerceIn(0f, 1f)

    LaunchedEffect(swipingOut) {
        if (swipingOut) {
            kotlinx.coroutines.delay(160L)
            onSwipeDismiss()
        }
    }

    Box(
        modifier = Modifier.padding(
            PaddingValues(
                start = OverlayToastWindow.BUFFER_HORIZONTAL_DP.dp,
                end = OverlayToastWindow.BUFFER_HORIZONTAL_DP.dp,
                bottom = OverlayToastWindow.BUFFER_BOTTOM_DP.dp,
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            tonalElevation = 6.dp,
            shadowElevation = if (rememberOverlayShadowEnabled()) 8.dp else 0.dp,
            modifier = Modifier
                .graphicsLayer {
                    val p = progress.value
                    translationX = animatedOffsetX
                    translationY = (1f - p) * riseDistancePx
                    val s = 0.92f + 0.08f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f) * dragAlpha
                }
                .pointerInput(showIdState.value) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(dragOffsetX) >= dismissThresholdPx) {
                                // 沿手指滑动方向继续飞出并淡出。
                                swipingOut = true
                                dragOffsetX = if (dragOffsetX >= 0f) flyOutPx else -flyOutPx
                            } else {
                                dragOffsetX = 0f
                            }
                        },
                        onDragCancel = {
                            if (!swipingOut) dragOffsetX = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (swipingOut) return@detectHorizontalDragGestures
                            change.consume()
                            dragOffsetX += dragAmount
                        },
                    )
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val icon = iconState.value
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = iconTintState.value ?: MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = messageState.value.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 280.dp),
                )
            }
        }
    }
}
