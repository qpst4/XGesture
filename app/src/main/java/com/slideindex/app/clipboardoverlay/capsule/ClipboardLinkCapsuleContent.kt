package com.slideindex.app.clipboardoverlay.capsule

import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.settings.ClipboardLinkCapsuleLimits
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * 胶囊的 Compose 外观与手势层。
 *
 * 视觉参数照抄 LinkGo-X `ClipboardCapsuleOverlay.buildCapsule`：
 * 高 ~40dp 的药丸、左右 14dp / 上下 10dp 内边距、20dp 目标应用图标、14sp 加粗单行文字（最多 200dp）、
 * 多链接角标 11sp；浅色 `#F8FFFFFF` / 深色 `#F2202124` 底，深色多一层 1.5dp 微轮廓。
 */

private const val LONG_PRESS_DRAG_MS = 320L
private const val SWIPE_DISTANCE_DP = 24f
private const val SWIPE_VELOCITY_PX = 600f
private const val ENTER_ANIM_MS = 260
private const val EXIT_ANIM_MS = 200
private const val STAGGER_DELAY_MS = 45

private val LIGHT_BG = Color(0xF8FFFFFF)
private val DARK_BG = Color(0xF2202124)
private val LIGHT_TEXT = Color(0xFF202124)
private val DARK_TEXT = Color(0xFFE8EAED)
private val LIGHT_BADGE_BG = Color(0xFFF1F3F4)
private val DARK_BADGE_BG = Color(0xFF35383B)
private val LIGHT_BADGE_TEXT = Color(0xFF1F1F1F)
private val DARK_BADGE_TEXT = Color(0xFFFFFFFF)
private val DARK_BORDER = Color(0x28FFFFFF)

@Composable
internal fun CapsuleColumn(
    state: ClipboardLinkCapsuleOverlay.CapsuleUiState,
    isNight: Boolean,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    onTap: (Int) -> Unit,
    onSwipeDown: (Int) -> Unit,
    onSwipeDismiss: () -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    /**
     * 最后一条的退场动画播完回调。
     *
     * 窗口什么时候摘由它决定（对齐 LinkGo-X 的 `withEndAction { safeRemove() }`）：
     * 之前 overlay 侧用 `postDelayed(EXIT_ANIM_MS + stagger + 80)` 估算摘窗，而这里
     * 位移和淡出是**两段各 200ms 的顺序动画**，定时器必然早于动画结束，表现就是
     * 淡出到一半整块消失。
     */
    onExitFinished: () -> Unit,
) {
    // 颜色统一跟随 app 主题色（规则名/应用名/手动选择都用它），不再走系统 dynamic accent。
    val accent = MiuixTheme.colorScheme.primary
    val edge = state.edge
    Column(
        modifier = Modifier.padding((state.sizeDp * 0.3f).dp),
        verticalArrangement = Arrangement.spacedBy(state.spacingDp.dp),
        horizontalAlignment = if (edge == ClipboardLinkCapsuleLimits.EDGE_LEFT) {
            Alignment.Start
        } else {
            Alignment.End
        },
    ) {
        state.chips.forEachIndexed { index, chip ->
            CapsuleChipRow(
                index = index,
                chip = chip,
                state = state,
                accent = accent,
                isNight = isNight,
                edge = edge,
                onPressStart = onPressStart,
                onPressEnd = onPressEnd,
                onTap = onTap,
                onSwipeDown = onSwipeDown,
                onSwipeDismiss = onSwipeDismiss,
                onDragStart = onDragStart,
                onDragBy = onDragBy,
                onDragEnd = onDragEnd,
                isLast = index == state.chips.lastIndex,
                onExitFinished = onExitFinished,
            )
        }
    }
}

@Composable
private fun CapsuleChipRow(
    index: Int,
    chip: CapsuleChip,
    state: ClipboardLinkCapsuleOverlay.CapsuleUiState,
    accent: Color,
    isNight: Boolean,
    edge: String,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    onTap: (Int) -> Unit,
    onSwipeDown: (Int) -> Unit,
    onSwipeDismiss: () -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    /** 这一条是不是最后一条：只有它负责在退场动画结束时通知摘窗。 */
    isLast: Boolean,
    onExitFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val direction = if (edge == ClipboardLinkCapsuleLimits.EDGE_LEFT) -1f else 1f
    val hapticFeedback = LocalHapticFeedback.current
    val hapticView = LocalView.current
    var chipWidthPx by remember { mutableIntStateOf(0) }
    var pressed by remember { mutableStateOf(false) }
    val alpha = remember { Animatable(0f) }
    val translationX = remember { Animatable(0f) }
    val launching = state.launchingIndex == index
    val fadingForLaunch = state.launchingIndex >= 0 && !launching

    val targetScale = when {
        launching && state.launchingReverse -> 1.10f
        launching -> 0.92f
        pressed -> 0.96f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(if (launching) 130 else 100),
        label = "capsuleScale",
    )
    val translationY by animateDpAsState(
        targetValue = if (launching && state.launchingReverse) 22.dp else 0.dp,
        animationSpec = tween(if (launching) 140 else 100),
        label = "capsuleSlideDown",
    )

    LaunchedEffect(state.enterNonce, state.exiting, state.launchingIndex) {
        val delayMs = index * STAGGER_DELAY_MS
        when {
            state.exiting -> {
                translationX.animateTo(
                    targetValue = direction * (chipWidthPx + with(density) { 24.dp.toPx() }),
                    animationSpec = tween(EXIT_ANIM_MS, delayMillis = delayMs, easing = FastOutLinearInEasing),
                )
                alpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(EXIT_ANIM_MS, delayMillis = delayMs, easing = FastOutLinearInEasing),
                )
                // 位移与淡出是两段顺序动画；最后一条播完才通知 overlay 摘窗。
                if (isLast) onExitFinished()
            }

            fadingForLaunch -> {
                alpha.animateTo(0f, animationSpec = tween(80))
            }

            launching -> {
                alpha.animateTo(0f, animationSpec = tween(if (state.launchingReverse) 140 else 100))
            }

            state.enterNonce > 0 -> {
                translationX.snapTo(direction * (chipWidthPx + with(density) { 24.dp.toPx() }))
                alpha.snapTo(0f)
                launch {
                    translationX.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(ENTER_ANIM_MS, delayMillis = delayMs, easing = FastOutSlowInEasing),
                    )
                }
                launch {
                    alpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(ENTER_ANIM_MS, delayMillis = delayMs, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    // 尺寸按“基准 40dp”等比派生：40dp 时图标 20 / 内边距 14×10 / 文字 14sp，与改造前一致。
    val sizeDp = state.sizeDp
    val iconSize = (sizeDp * 0.5f).dp
    val horizontalPadding = (sizeDp * 0.35f).dp
    val verticalPadding = (sizeDp * 0.25f).dp
    val textSize = (sizeDp * 0.35f).sp
    val badgeTextSize = (sizeDp * 0.275f).sp
    val maxTextWidth = (sizeDp * 5f).dp
    val shadowRadiusPx = with(density) { (sizeDp * 0.2f).dp.toPx() }
    val shadowDyPx = with(density) { (sizeDp * 0.0625f).dp.toPx() }
    val spacerWidth = (sizeDp * 0.2f).dp
    val spinnerStroke = (sizeDp * 0.05f).dp
    val style = state.displayStyle
    val showIcon = style != ClipboardLinkCapsuleLimits.DISPLAY_NAME
    val showText = style != ClipboardLinkCapsuleLimits.DISPLAY_ICON
    val sentenceStyle = style == ClipboardLinkCapsuleLimits.DISPLAY_SENTENCE
    val shadowsEnabled = com.slideindex.app.overlay.rememberOverlayShadowEnabled()
    Box(
        modifier = Modifier
            .graphicsLayer {
                this.alpha = alpha.value
                this.translationX = translationX.value
                this.translationY = with(density) { translationY.toPx() }
                scaleX = scale
                scaleY = scale
            }
            .onSizeChanged { chipWidthPx = it.width }
            .drawBehind {
                if (shadowsEnabled) {
                    drawCapsuleShadow(
                        cornerRadiusPx = size.height / 2f,
                        radiusPx = shadowRadiusPx,
                        dyPx = shadowDyPx,
                        alpha = if (isNight) 120 else 35,
                    )
                }
            }
            .animateContentSize(animationSpec = tween(120))
            .capsuleGestures(
                index = index,
                edgeDirection = direction,
                onLongPressHaptic = {
                    hapticFeedback.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                    )
                },
                onConfirmHaptic = {
                    runCatching { hapticView.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
                },
                onPressStart = {
                    pressed = true
                    onPressStart()
                },
                onPressEnd = {
                    pressed = false
                    onPressEnd()
                },
                onTap = onTap,
                onSwipeDown = onSwipeDown,
                onSwipeDismiss = onSwipeDismiss,
                onDragStart = onDragStart,
                onDragBy = onDragBy,
                onDragEnd = onDragEnd,
            ),
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isNight) DARK_BG else LIGHT_BG,
            contentColor = if (isNight) DARK_TEXT else LIGHT_TEXT,
            border = if (isNight) BorderStroke(1.5.dp, DARK_BORDER) else null,
        ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showIcon) {
                if (chip.resolving) {
                    // 深解析进行中：图标位换成 miuix 的灰色轨道加载点，宽度与图标位一致，避免胶囊跳动。
                    InfiniteProgressIndicator(
                        modifier = Modifier.size(iconSize),
                        color = if (isNight) Color(0xFFBDBDBD) else Color(0xFF6F6F6F),
                        size = iconSize,
                        strokeWidth = spinnerStroke,
                        orbitingDotSize = spinnerStroke,
                    )
                    Spacer(Modifier.width(spacerWidth))
                } else {
                    val icon = chip.icon
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = null,
                            modifier = Modifier.size(iconSize),
                            colorFilter = if (chip.kind == CapsuleChipKind.APP) {
                                null
                            } else {
                                ColorFilter.tint(if (isNight) DARK_TEXT else LIGHT_TEXT)
                            },
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_clipboard_overlay_open),
                            contentDescription = null,
                            tint = if (isNight) DARK_TEXT else LIGHT_TEXT,
                            modifier = Modifier.size(iconSize),
                        )
                    }
                    Spacer(Modifier.width(spacerWidth))
                }
            }
            if (showText) {
                Text(
                    text = if (sentenceStyle) {
                        chipAnnotatedString(chip = chip, accent = accent)
                    } else {
                        AnnotatedString(
                            text = chip.label,
                            spanStyle = SpanStyle(color = accent, fontWeight = FontWeight.Bold),
                        )
                    },
                    color = if (isNight) DARK_TEXT else LIGHT_TEXT,
                    fontSize = textSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = maxTextWidth),
                )
            }
            chip.badge?.let { badge ->
                Spacer(Modifier.width((sizeDp * 0.15f).dp))
                Box(
                    modifier = Modifier
                        .padding(vertical = 1.dp)
                        .background(
                            color = if (isNight) DARK_BADGE_BG else LIGHT_BADGE_BG,
                            shape = RoundedCornerShape(9.dp),
                        )
                        .padding(horizontal = (sizeDp * 0.15f).dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badge,
                        color = if (isNight) DARK_BADGE_TEXT else LIGHT_BADGE_TEXT,
                        fontSize = badgeTextSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
}

/**
 * 单颗胶囊的手势：
 * - 轻点 → 直达；
 * - 水平甩出（左右均可）→ 关闭；
 * - 下滑 → 「反转」打开（本项目的等价物是小窗模式，见协调器）；
 * - 长按 320ms 后拖动 → 改窗口位置（跟随由宿主改 `WindowManager.LayoutParams`）。
 */
private fun Modifier.capsuleGestures(
    index: Int,
    edgeDirection: Float,
    onLongPressHaptic: () -> Unit,
    onConfirmHaptic: () -> Unit,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    onTap: (Int) -> Unit,
    onSwipeDown: (Int) -> Unit,
    onSwipeDismiss: () -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier = pointerInput(index, edgeDirection) {
    val handler = Handler(Looper.getMainLooper())
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onPressStart()
        val touchSlop = viewConfiguration.touchSlop
        val threshold = SWIPE_DISTANCE_DP * density
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var dragging = false
        var dx = 0f
        var dy = 0f
        val longPress = Runnable {
            if (!dragging) {
                dragging = true
                onLongPressHaptic()
                onDragStart()
            }
        }
        handler.postDelayed(longPress, LONG_PRESS_DRAG_MS)
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    handler.removeCallbacks(longPress)
                    onPressEnd()
                    if (dragging) {
                        onDragEnd()
                    } else {
                        val velocity = tracker.calculateVelocity()
                        val horizontal = abs(dx) > abs(dy) &&
                            (abs(dx) > threshold || abs(velocity.x) > SWIPE_VELOCITY_PX)
                        val swipeDown = dy > abs(dx) &&
                            (dy > threshold || velocity.y > SWIPE_VELOCITY_PX)
                        when {
                            horizontal -> onSwipeDismiss()
                            swipeDown -> {
                                onConfirmHaptic()
                                onSwipeDown(index)
                            }
                            else -> onTap(index)
                        }
                    }
                    break
                }
                val delta = change.position - change.previousPosition
                dx += delta.x
                dy += delta.y
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    handler.removeCallbacks(longPress)
                }
                if (dragging) {
                    change.consume()
                    if (delta != Offset.Zero) onDragBy(delta.x, delta.y)
                }
            }
        } finally {
            handler.removeCallbacks(longPress)
            onPressEnd()
        }
    }
}

/**
 * 文案拼接（颜色只上在目标应用/规则名上，与 LinkGo-X 的 `coloredLabel` 一致）。
 *
 * 用 `%1$s` 整句格式化后再给 label 第一次出现的位置上色，避免为不同语序各写一套前缀后缀。
 */
@Composable
private fun chipAnnotatedString(chip: CapsuleChip, accent: Color): AnnotatedString {
    val label = chip.label
    return when (chip.kind) {
        CapsuleChipKind.SUMMARY, CapsuleChipKind.MANUAL -> {
            remember(label, accent) {
                buildAnnotatedString {
                    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) { append(label) }
                }
            }
        }
        CapsuleChipKind.APP -> {
            val full = stringResource(R.string.clipboard_link_capsule_open_in_app, label)
            remember(full, label, accent) {
                annotatedWithHighlightedLabel(full = full, label = label, accent = accent)
            }
        }
        CapsuleChipKind.RULE -> {
            val full = stringResource(R.string.clipboard_link_capsule_dispatch_by, label)
            remember(full, label, accent) {
                annotatedWithHighlightedLabel(full = full, label = label, accent = accent)
            }
        }
    }
}

private fun annotatedWithHighlightedLabel(full: String, label: String, accent: Color): AnnotatedString =
    buildAnnotatedString {
        append(full)
        val start = full.indexOf(label)
        if (start >= 0 && label.isNotEmpty()) {
            addStyle(
                style = SpanStyle(color = accent, fontWeight = FontWeight.Bold),
                start = start,
                end = start + label.length,
            )
        }
    }

/**
 * 胶囊阴影：照 LinkGo-X 的参数（半径 8dp、dy 2.5dp、黑 120α/35α）分层画在胶囊后面。
 *
 * 用多层扩边圆角矩形近似模糊，而不依赖 `setShadowLayer`（硬件加速下对形状不可靠）；
 * 外层由 [CapsuleColumn] 的 12dp 内边距给阴影留出空间，否则会被窗口裁掉。
 */
private fun DrawScope.drawCapsuleShadow(
    cornerRadiusPx: Float,
    radiusPx: Float,
    dyPx: Float,
    alpha: Int,
) {
    val layers = 6
    for (i in 0 until layers) {
        val t = (i + 1).toFloat() / layers
        val spread = radiusPx * t
        val layerAlpha = (alpha * (1f - t) * 0.35f).toInt().coerceAtLeast(1)
        drawRoundRect(
            color = Color.Black.copy(alpha = layerAlpha / 255f),
            topLeft = Offset(-spread, -spread + dyPx),
            size = Size(size.width + spread * 2f, size.height + spread * 2f),
            cornerRadius = CornerRadius(cornerRadiusPx + spread, cornerRadiusPx + spread),
        )
    }
}
