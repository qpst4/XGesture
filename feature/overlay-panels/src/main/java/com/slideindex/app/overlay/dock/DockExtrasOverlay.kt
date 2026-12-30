package com.slideindex.app.overlay.dock

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Battery0Bar
import androidx.compose.material.icons.filled.Battery2Bar
import androidx.compose.material.icons.filled.Battery3Bar
import androidx.compose.material.icons.filled.Battery5Bar
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dangerous
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import com.slideindex.app.overlay.OverlayComposeOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.DockBarAlignment
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockEdge
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class DockAppMenuAction {
    FREE_WINDOW,
    CLOSE_APP,
    FORCE_STOP,
    APP_INFO,
}

/** 为额外悬浮表面统一绘制纯色底与程序化纹理。 */
private fun Modifier.dockSurfaceBackground(
    palette: DockPalette,
    cornerRadiusDp: Float,
    baseAlpha: Float = 1f,
): Modifier = this
    .background(palette.bubbleBgColor.copy(alpha = baseAlpha))
    .drawBehind {
        val tex = palette.textureId ?: return@drawBehind
        drawDockProceduralTexture(
            textureId = tex,
            left = 0f,
            top = 0f,
            width = size.width,
            height = size.height,
            cornerRadiusPx = cornerRadiusDp * density,
            alpha = (palette.textureBgAlpha * baseAlpha).coerceIn(0f, 1f),
        )
    }

/** 拖动固定功能重设贴边时的 4 边 × 3 档对齐插槽 + 高亮吸附框 + 跟手 Dock 幽灵体。 */
@Composable
internal fun DockEdgeDropPreviewOverlay(
    targetEdge: DockEdge,
    targetAlignment: DockBarAlignment,
    pointerStageX: Float,
    pointerStageY: Float,
    geom: DockBarGeometry,
    palette: DockPalette,
) {
    val stageW = geom.screenW.toFloat()
    val stageH = geom.screenH.toFloat()
    val density = geom.density

    val ghostX by animateFloatAsState(
        targetValue = pointerStageX,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.85f),
        label = "ghostX",
    )
    val ghostY by animateFloatAsState(
        targetValue = pointerStageY,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.85f),
        label = "ghostY",
    )

    val margin = DockGeometry.BAR_EDGE_MARGIN_DP * density
    val baseThick = (geom.fitIconPx + 17f * density).coerceIn(42f * density, 68f * density)
    val dash = remember(density) {
        PathEffect.dashPathEffect(floatArrayOf(8f * density, 6f * density))
    }

    // 预计算当前被选中的插槽动画值（1 个高亮，其余保持虚线占位）。
    val focusMap = mutableMapOf<Pair<DockEdge, DockBarAlignment>, Float>()
    for (edge in DockEdge.entries) {
        for (align in DockBarAlignment.entries) {
            val selected = targetEdge == edge && targetAlignment == align
            val focus by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                label = "slot_${edge.name}_${align.name}",
            )
            focusMap[edge to align] = focus
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        fun drawSlot(edge: DockEdge, align: DockBarAlignment, focus: Float) {
            val screenLong = if (edge.isVertical) stageH else stageW
            val slotIdleLen = DockGeometry.idleSlotLengthPx(screenLong, density)
            val targetBarLen = min(geom.barContentLenPx, if (edge.isVertical) stageH * 0.64f else stageW * 0.72f)
                .coerceAtLeast(slotIdleLen)
            val curLen = slotIdleLen + (targetBarLen - slotIdleLen) * focus
            val idleThick = 14f * density
            val curThick = idleThick + (baseThick - idleThick) * focus
            val corner = curThick * 0.42f

            val alongStart = DockGeometry.alignedStartPx(align, screenLong, curLen, density)

            val left: Float
            val top: Float
            val w: Float
            val h: Float
            when (edge) {
                DockEdge.LEFT -> {
                    left = margin
                    top = alongStart
                    w = curThick
                    h = curLen
                }
                DockEdge.RIGHT -> {
                    left = stageW - margin - curThick
                    top = alongStart
                    w = curThick
                    h = curLen
                }
                DockEdge.BOTTOM -> {
                    left = alongStart
                    top = stageH - margin - curThick
                    w = curLen
                    h = curThick
                }
                DockEdge.TOP -> {
                    left = alongStart
                    top = margin
                    w = curLen
                    h = curThick
                }
            }

            if (focus > 0.05f) {
                drawRoundRect(
                    color = palette.bubbleBgColor.copy(alpha = 0.72f * focus),
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(corner, corner),
                )
                palette.textureId?.let { tex ->
                    drawDockProceduralTexture(
                        textureId = tex,
                        left = left,
                        top = top,
                        width = w,
                        height = h,
                        cornerRadiusPx = corner,
                        alpha = palette.textureBgAlpha * 0.72f * focus,
                    )
                }
            }

            fun drawOutline(color: Color, widthDp: Float, effect: PathEffect?) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = widthDp * density, pathEffect = effect),
                )
            }

            // 两层共用虚线路径，白边和黑色内线分别在深浅背景上保持可见。
            val highlight = (focus / 0.35f).coerceIn(0f, 1f)
            val dashAlpha = 1f - highlight
            if (dashAlpha > 0f) {
                drawOutline(Color.White.copy(alpha = 0.65f * dashAlpha), 3f, dash)
                drawOutline(Color.Black.copy(alpha = 0.75f * dashAlpha), 1.5f, dash)
            }
            if (highlight > 0f) {
                val strokeAlpha = (0.22f + 0.64f * focus) * highlight
                drawOutline(palette.contentColor.copy(alpha = strokeAlpha), 1f + focus, null)
            }
        }

        // 先画未选中的虚线插槽，再画高亮插槽，确保选中框永远在最上层。
        for (edge in DockEdge.entries) {
            for (align in DockBarAlignment.entries) {
                val f = focusMap[edge to align] ?: 0f
                if (f <= 0.05f) drawSlot(edge, align, f)
            }
        }
        for (edge in DockEdge.entries) {
            for (align in DockBarAlignment.entries) {
                val f = focusMap[edge to align] ?: 0f
                if (f > 0.05f) drawSlot(edge, align, f)
            }
        }

        // 跟手幽灵 Dock 胶囊
        val isVerticalTarget = targetEdge.isVertical
        val gw = (if (isVerticalTarget) 34f else 112f) * density
        val gh = (if (isVerticalTarget) 112f else 34f) * density
        val gLeft = (ghostX - gw * 0.5f).coerceIn(6f * density, max(6f * density, stageW - gw - 6f * density))
        val gTop = (ghostY - gh * 0.5f).coerceIn(6f * density, max(6f * density, stageH - gh - 6f * density))
        val gCorner = 17f * density

        drawRoundRect(
            color = palette.bubbleBgColor.copy(alpha = 0.94f),
            topLeft = Offset(gLeft, gTop),
            size = Size(gw, gh),
            cornerRadius = CornerRadius(gCorner, gCorner),
        )
        palette.textureId?.let { tex ->
            drawDockProceduralTexture(
                textureId = tex,
                left = gLeft,
                top = gTop,
                width = gw,
                height = gh,
                cornerRadiusPx = gCorner,
                alpha = palette.textureBgAlpha * 0.94f,
            )
        }
        drawRoundRect(
            color = palette.contentColor.copy(alpha = 0.45f),
            topLeft = Offset(gLeft, gTop),
            size = Size(gw, gh),
            cornerRadius = CornerRadius(gCorner, gCorner),
            style = Stroke(width = 1.1f * density),
        )
        // 幽灵胶囊内部 4 颗迷你图标占位圆点
        val dotR = 4.2f * density
        val dotSpan = 72f * density
        for (i in 0 until 4) {
            val frac = (i / 3f) - 0.5f
            val cx = if (isVerticalTarget) gLeft + gw * 0.5f else gLeft + gw * 0.5f + frac * dotSpan
            val cy = if (isVerticalTarget) gTop + gh * 0.5f + frac * dotSpan else gTop + gh * 0.5f
            drawCircle(
                color = palette.contentColor.copy(alpha = 0.78f),
                radius = dotR,
                center = Offset(cx, cy),
            )
        }
    }
}

/** 长按 App 图标弹出的方向快捷菜单（支持点击与不松手滑选松手触发）。 */
@Composable
internal fun DockAppActionMenuOverlay(
    menu: DockAppMenuState,
    visible: Boolean,
    geom: DockBarGeometry,
    palette: DockPalette,
    onActionBoundsChanged: (Map<DockAppMenuAction, Rect>) -> Unit,
    onShortcutBoundsChanged: (Map<String, Rect>) -> Unit = {},
    onDismiss: () -> Unit,
    onExitComplete: () -> Unit,
    onAction: (DockAppMenuAction) -> Unit,
    onShortcutClick: (String) -> Unit = {},
) {
    val density = geom.density
    val stageW = geom.stageRect.width().toFloat()
    val stageH = geom.stageRect.height().toFloat()
    var measured by remember { mutableStateOf(IntSize.Zero) }
    val actionBounds = remember { mutableStateMapOf<DockAppMenuAction, Rect>() }
    val shortcutBounds = remember { mutableStateMapOf<String, Rect>() }

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 680f),
            )
        } else {
            animProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 600f),
            )
            onExitComplete()
        }
    }

    val mw = measured.width.toFloat()
    val mh = measured.height.toFloat()
    val safePad = 12f * density
    val tx: Float
    val ty: Float
    val origin: TransformOrigin
    when (geom.edge) {
        DockEdge.LEFT -> {
            tx = (menu.anchorNormalDp * density).coerceIn(safePad, max(safePad, stageW - safePad - mw))
            ty = (menu.anchorAlongStagePx - mh * 0.5f).coerceIn(safePad, max(safePad, stageH - safePad - mh))
            origin = TransformOrigin(0f, 0.5f)
        }
        DockEdge.RIGHT -> {
            tx = (stageW - menu.anchorNormalDp * density - mw).coerceIn(safePad, max(safePad, stageW - safePad - mw))
            ty = (menu.anchorAlongStagePx - mh * 0.5f).coerceIn(safePad, max(safePad, stageH - safePad - mh))
            origin = TransformOrigin(1f, 0.5f)
        }
        DockEdge.BOTTOM -> {
            tx = (menu.anchorAlongStagePx - mw * 0.5f).coerceIn(safePad, max(safePad, stageW - safePad - mw))
            ty = (stageH - menu.anchorNormalDp * density - mh).coerceIn(safePad, max(safePad, stageH - safePad - mh))
            origin = TransformOrigin(0.5f, 1f)
        }
        DockEdge.TOP -> {
            tx = (menu.anchorAlongStagePx - mw * 0.5f).coerceIn(safePad, max(safePad, stageW - safePad - mw))
            ty = (menu.anchorNormalDp * density).coerceIn(safePad, max(safePad, stageH - safePad - mh))
            origin = TransformOrigin(0.5f, 0f)
        }
    }

    val shape = RoundedCornerShape(16.dp)
    val p = animProgress.value
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (visible) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                } else {
                    Modifier
                }
            ),
    ) {
        Column(
            modifier = Modifier
                .onSizeChanged { measured = it }
                .graphicsLayer {
                    val s = (0.78f + 0.22f * p).coerceAtLeast(0.05f)
                    transformOrigin = origin
                    scaleX = s
                    scaleY = s
                    translationX = tx
                    translationY = ty
                    alpha = p.coerceIn(0f, 1f)
                }
                .widthIn(min = 160.dp, max = 210.dp)
                .clip(shape)
                .dockSurfaceBackground(palette = palette, cornerRadiusDp = 16f, baseAlpha = 1f)
                .border(0.85.dp, palette.bubbleBorderColor, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 6.dp),
        ) {
            Text(
                text = menu.label,
                color = palette.contentColor.copy(alpha = 0.65f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
            DockAppMenuRow(
                icon = Icons.Rounded.OpenInNew,
                label = stringResource(R.string.dock_menu_free_window),
                textColor = palette.contentColor,
                hovered = menu.hoveredAction == DockAppMenuAction.FREE_WINDOW,
                hoverBgColor = palette.contentColor.copy(alpha = 0.14f),
                onBoundsChanged = {
                    actionBounds[DockAppMenuAction.FREE_WINDOW] = it
                    onActionBoundsChanged(actionBounds.toMap())
                },
                onClick = { onAction(DockAppMenuAction.FREE_WINDOW) },
            )
            DockAppMenuRow(
                icon = Icons.Rounded.Close,
                label = stringResource(R.string.dock_menu_close_app),
                textColor = palette.contentColor,
                hovered = menu.hoveredAction == DockAppMenuAction.CLOSE_APP,
                hoverBgColor = palette.contentColor.copy(alpha = 0.14f),
                onBoundsChanged = {
                    actionBounds[DockAppMenuAction.CLOSE_APP] = it
                    onActionBoundsChanged(actionBounds.toMap())
                },
                onClick = { onAction(DockAppMenuAction.CLOSE_APP) },
            )
            DockAppMenuRow(
                icon = Icons.Rounded.Dangerous,
                label = stringResource(R.string.dock_menu_force_stop),
                textColor = Color(0xFFFF6B6B),
                hovered = menu.hoveredAction == DockAppMenuAction.FORCE_STOP,
                hoverBgColor = Color(0xFFFF6B6B).copy(alpha = 0.18f),
                onBoundsChanged = {
                    actionBounds[DockAppMenuAction.FORCE_STOP] = it
                    onActionBoundsChanged(actionBounds.toMap())
                },
                onClick = { onAction(DockAppMenuAction.FORCE_STOP) },
            )
            DockAppMenuRow(
                icon = Icons.Rounded.Info,
                label = stringResource(R.string.dock_menu_app_info),
                textColor = palette.contentColor,
                hovered = menu.hoveredAction == DockAppMenuAction.APP_INFO,
                hoverBgColor = palette.contentColor.copy(alpha = 0.14f),
                onBoundsChanged = {
                    actionBounds[DockAppMenuAction.APP_INFO] = it
                    onActionBoundsChanged(actionBounds.toMap())
                },
                onClick = { onAction(DockAppMenuAction.APP_INFO) },
            )
            if (menu.appShortcuts.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .height(0.8.dp)
                        .background(palette.contentColor.copy(alpha = 0.16f)),
                )
                menu.appShortcuts.forEach { shortcut ->
                    DockAppMenuRow(
                        icon = Icons.Rounded.Bolt,
                        label = shortcut.label,
                        textColor = palette.contentColor,
                        hovered = menu.hoveredShortcutId == shortcut.id,
                        hoverBgColor = palette.contentColor.copy(alpha = 0.14f),
                        onBoundsChanged = {
                            shortcutBounds[shortcut.id] = it
                            onShortcutBoundsChanged(shortcutBounds.toMap())
                        },
                        onClick = { onShortcutClick(shortcut.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DockAppMenuRow(
    icon: ImageVector,
    label: String,
    textColor: Color,
    hovered: Boolean,
    hoverBgColor: Color,
    onBoundsChanged: (Rect) -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
            .background(if (hovered) hoverBgColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 可选：内嵌于底部 Dock 栏底部的状态信息行（时间 · 周几 · 日期 · 电量%）。 */
@Composable
internal fun DockBottomStatusStrip(
    geom: DockBarGeometry,
    palette: DockPalette,
    alongCenterPx: Float,
    barLenPx: Float,
    curNormalTopPx: Float,
    s: Float,
    r: Float,
) {
    if (geom.statusStripHeightDp <= 0f) return
    val visibleAlpha = ((s - 0.35f) / 0.55f).coerceIn(0f, 1f) * r
    if (visibleAlpha <= 0.01f) return

    val context = LocalContext.current
    val stageW = geom.stageRect.width().toFloat()
    val stageH = geom.stageRect.height().toFloat()
    val density = geom.density
    val stripAreaPx = geom.statusStripHeightDp * density * s
    var stripHeightPx by remember { mutableIntStateOf(0) }
    var stripWidthPx by remember { mutableIntStateOf(0) }
    var timeTick by remember { mutableIntStateOf(0) }
    var batteryInfo by remember { mutableStateOf(readBatteryInfo(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            timeTick++
            batteryInfo = readBatteryInfo(context)
            delay(15_000L)
        }
    }

    val (timeStr, dateStr) = remember(timeTick) {
        val now = Date()
        val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        val d = SimpleDateFormat("MM/dd EEE", Locale.getDefault()).format(now)
        t to d
    }

    val (batteryPct, isCharging) = batteryInfo
    val batteryIcon = when {
        isCharging -> Icons.Filled.BatteryChargingFull
        batteryPct > 80 -> Icons.Filled.BatteryFull
        batteryPct > 60 -> Icons.Filled.Battery5Bar
        batteryPct > 40 -> Icons.Filled.Battery3Bar
        batteryPct > 20 -> Icons.Filled.Battery2Bar
        else -> Icons.Filled.Battery0Bar
    }

    val textColor = palette.contentColor.copy(alpha = 0.78f)
    if (geom.edge.isVertical) {
        // 竖边与横边完全对称：同一条 18dp 细行（时间 · 日期 + 电量%），按贴边方向旋转 ±90°。
        val stripLenPx = barLenPx.coerceAtLeast(64f * density)
        val stripLenDp = with(LocalDensity.current) { stripLenPx.toDp() }
        val stripThicknessDp = geom.statusStripHeightDp.dp
        val stripThicknessPx = geom.statusStripHeightDp * density
        val centerNormalPx = curNormalTopPx + stripAreaPx * 0.5f +
            if (geom.edge == DockEdge.LEFT) -1f * density * s else 1f * density * s
        val centerX = if (geom.edge == DockEdge.LEFT) centerNormalPx else stageW - centerNormalPx
        val centerY = alongCenterPx
        val rotZ = if (geom.edge == DockEdge.LEFT) 90f else -90f
        Box(
            modifier = Modifier
                // 旋转前按栏长测量，避免侧边窗口限宽造成旋转中心偏移。
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width(stripLenDp)
                .height(stripThicknessDp)
                .graphicsLayer {
                    translationX = centerX - stripLenPx * 0.5f
                    translationY = centerY - stripThicknessPx * 0.5f
                    rotationZ = rotZ
                    alpha = visibleAlpha
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = timeStr,
                        color = textColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text(
                        text = "·",
                        color = palette.contentColor.copy(alpha = 0.35f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                    Text(
                        text = dateStr,
                        color = textColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = batteryIcon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "$batteryPct%",
                        color = textColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }

    val barWidthDp = with(LocalDensity.current) { barLenPx.coerceAtLeast(48f * density).toDp() }
    val leftPx = alongCenterPx - barLenPx * 0.5f
    val centerNormalPx = curNormalTopPx + stripAreaPx * 0.5f + if (geom.edge == DockEdge.BOTTOM) 2f * density * s else -1f * density * s
    val topPx = if (geom.edge == DockEdge.BOTTOM) {
        stageH - centerNormalPx - stripHeightPx * 0.5f
    } else {
        centerNormalPx - stripHeightPx * 0.5f
    }

    Row(
        modifier = Modifier
            .width(barWidthDp)
            .onSizeChanged { stripHeightPx = it.height }
            .graphicsLayer {
                translationX = leftPx
                translationY = topPx
                alpha = visibleAlpha
            }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = timeStr,
                color = textColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = "·",
                color = palette.contentColor.copy(alpha = 0.35f),
                fontSize = 10.5.sp,
                maxLines = 1,
            )
            Text(
                text = dateStr,
                color = textColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = batteryIcon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "$batteryPct%",
                color = textColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

internal interface DockBrightnessBridge {
    fun hasAccess(): Boolean
    fun readFraction(): Float
    fun writeFraction(fraction: Float, duringGesture: Boolean, commitAutoAdj: Boolean): Boolean
    fun readAutoEnabled(): Boolean
    fun toggleAuto(): Boolean?
}

/** 可选：独立悬浮在 Bottom Dock 上方的快捷开关 & 独立扩展面板小窗（双窗解耦零抖动）。 */
internal class DockToolbarWindow(
    private val hostContext: Context,
    private val brightnessBridge: DockBrightnessBridge,
    private val onExecuteAction: (GestureAction) -> Unit,
) {
    private val windowManager = hostContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var params: WindowManager.LayoutParams? = null

    private var popupRoot: FrameLayout? = null
    private var popupComposeView: ComposeView? = null
    private var popupOwner: OverlayComposeOwner? = null
    private var popupParams: WindowManager.LayoutParams? = null

    private var edgeState by mutableStateOf(DockEdge.BOTTOM)
    private var paletteState by mutableStateOf(DockPalette.resolve(DockConfig(), true))
    private var hapticEnabledState by mutableStateOf(true)
    private var visibleState by mutableStateOf(false)
    private var targetVisibleState by mutableStateOf(false)
    private var toolbarModeState by mutableIntStateOf(0) // 0=收起 1=控制(亮度+音量+开关) 2=媒体控制
    private var popupVisibleState by mutableStateOf(false)
    private var popupTargetVisibleState by mutableStateOf(false)
    private var dockSpanPxState by mutableIntStateOf(0)
    private var currentNormalAnchorPx: Int = 0
    private var currentAlongAnchorPx: Int = 0
    private var currentScreenWidthPx: Int = 0
    private var currentWindowType: Int = 0
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var shrinkWidthRunnable: Runnable? = null

    private fun barGravity(edge: DockEdge): Int = when (edge) {
        DockEdge.BOTTOM -> Gravity.BOTTOM or Gravity.START
        DockEdge.TOP -> Gravity.TOP or Gravity.START
        DockEdge.LEFT -> Gravity.TOP or Gravity.START
        DockEdge.RIGHT -> Gravity.TOP or Gravity.END
    }

    private fun desiredBarWidthPx(edge: DockEdge, expanded: Boolean): Int {
        return if (!edge.isVertical && expanded && dockSpanPxState > 0) {
            dockSpanPxState
        } else {
            WindowManager.LayoutParams.WRAP_CONTENT
        }
    }

    private fun desiredBarHeightPx(edge: DockEdge, expanded: Boolean): Int {
        return if (edge.isVertical && expanded && dockSpanPxState > 0) {
            dockSpanPxState
        } else {
            WindowManager.LayoutParams.WRAP_CONTENT
        }
    }

    private fun updateBarWindowSize(expanded: Boolean) {
        shrinkWidthRunnable?.let { mainHandler.removeCallbacks(it) }
        shrinkWidthRunnable = null
        val r = root ?: return
        val lp = params ?: return
        if (expanded) {
            val w = desiredBarWidthPx(edgeState, true)
            val h = desiredBarHeightPx(edgeState, true)
            if (lp.width != w || lp.height != h) {
                lp.width = w
                lp.height = h
                runCatching { windowManager.updateViewLayout(r, lp) }
            }
        } else {
            val runnable = Runnable {
                shrinkWidthRunnable = null
                val curRoot = root ?: return@Runnable
                val curLp = params ?: return@Runnable
                val w = desiredBarWidthPx(edgeState, false)
                val h = desiredBarHeightPx(edgeState, false)
                if (toolbarModeState != 1 && (curLp.width != w || curLp.height != h)) {
                    curLp.width = w
                    curLp.height = h
                    runCatching { windowManager.updateViewLayout(curRoot, curLp) }
                }
            }
            shrinkWidthRunnable = runnable
            mainHandler.postDelayed(runnable, 220L)
        }
    }

    fun sync(
        show: Boolean,
        edge: DockEdge,
        palette: DockPalette,
        normalAnchorPx: Int,
        alongAnchorPx: Int,
        dockSpanPx: Int,
        screenWidthPx: Int,
        windowType: Int,
        hapticEnabled: Boolean,
    ) {
        edgeState = edge
        paletteState = palette
        hapticEnabledState = hapticEnabled
        currentNormalAnchorPx = normalAnchorPx
        currentAlongAnchorPx = alongAnchorPx
        currentScreenWidthPx = screenWidthPx
        currentWindowType = windowType
        if (dockSpanPx > 0) dockSpanPxState = dockSpanPx
        if (!show) {
            targetVisibleState = false
            popupTargetVisibleState = false
            if (root == null) visibleState = false
            if (popupRoot == null) popupVisibleState = false
            return
        }
        targetVisibleState = true
        visibleState = true
        syncPopupWindow()

        val targetGravity = barGravity(edge)
        val targetX = if (edge.isVertical) normalAnchorPx else alongAnchorPx
        val targetY = if (edge.isVertical) alongAnchorPx else normalAnchorPx
        val targetW = desiredBarWidthPx(edge, toolbarModeState == 1)
        val targetH = desiredBarHeightPx(edge, toolbarModeState == 1)

        val existingRoot = root
        val existingParams = params
        if (existingRoot != null && existingParams != null) {
            if (existingRoot.visibility != android.view.View.VISIBLE) {
                existingRoot.visibility = android.view.View.VISIBLE
            }
            var changed = false
            if (existingParams.gravity != targetGravity) { existingParams.gravity = targetGravity; changed = true }
            if (existingParams.x != targetX) { existingParams.x = targetX; changed = true }
            if (existingParams.y != targetY) { existingParams.y = targetY; changed = true }
            if (existingParams.width != targetW) { existingParams.width = targetW; changed = true }
            if (existingParams.height != targetH) { existingParams.height = targetH; changed = true }
            if (changed) {
                runCatching { windowManager.updateViewLayout(existingRoot, existingParams) }
            }
            return
        }
        val themedCtx = com.slideindex.app.overlay.OverlayCompose.themedContext(hostContext)
        val newOwner = OverlayComposeOwner()
        val cv = com.slideindex.app.overlay.OverlayCompose.createComposeView(themedCtx, newOwner).apply {
            setContent {
                DockPhysicalLayout {
                    if (visibleState) {
                        DockQuickToolbarHostContent(
                            edge = edgeState,
                            palette = paletteState,
                            mode = toolbarModeState,
                            dockSpanPx = dockSpanPxState,
                            targetVisible = targetVisibleState,
                            hapticEnabled = hapticEnabledState,
                            onToggleControls = {
                                val next = if (toolbarModeState == 1) 0 else 1
                                updateBarWindowSize(next == 1)
                                toolbarModeState = next
                                syncPopupWindow()
                            },
                            onToggleMedia = {
                                val next = if (toolbarModeState == 2) 0 else 2
                                updateBarWindowSize(false)
                                toolbarModeState = next
                                syncPopupWindow()
                            },
                            onExitComplete = {
                                if (!targetVisibleState) hideWindow()
                            },
                            onExecuteAction = onExecuteAction,
                        )
                    }
                }
            }
        }
        val container = FrameLayout(themedCtx).apply {
            com.slideindex.app.overlay.OverlayCompose.bindOwners(this, newOwner)
            addView(cv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        val lp = WindowManager.LayoutParams(
            targetW,
            targetH,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = targetGravity
            x = targetX
            y = targetY
            setTitle("XGestureDock:Toolbar")
        }
        runCatching {
            windowManager.addView(container, lp)
            root = container
            composeView = cv
            owner = newOwner
            params = lp
            ensurePopupAttached(initialVisible = false)
        }.onFailure {
            runCatching { windowManager.removeViewImmediate(container) }
            com.slideindex.app.overlay.OverlayCompose.teardownOverlayCompose(cv, newOwner)
        }
    }

    private fun resolvePopupLayout(): Triple<Int, Int, Int> {
        val density = hostContext.resources.displayMetrics.density
        val gapPx = (46f * density).roundToInt()
        return if (!edgeState.isVertical) {
            val popupW = min((316f * density).roundToInt(), max((240f * density).roundToInt(), dockSpanPxState))
            Triple(currentAlongAnchorPx, currentNormalAnchorPx + gapPx, popupW)
        } else {
            val popupW = if (toolbarModeState == 2) {
                (54f * density).roundToInt()
            } else {
                (88f * density).roundToInt()
            }
            Triple(currentNormalAnchorPx + gapPx, currentAlongAnchorPx, popupW)
        }
    }

    private fun syncPopupWindow() {
        val wantPopup = targetVisibleState && (toolbarModeState == 1 || toolbarModeState == 2)
        if (!wantPopup) {
            popupTargetVisibleState = false
            if (popupRoot == null) popupVisibleState = false
            return
        }
        val targetGravity = barGravity(edgeState)
        val (popupX, popupY, popupW) = resolvePopupLayout()
        popupTargetVisibleState = true
        popupVisibleState = true

        val existingRoot = popupRoot
        val existingParams = popupParams
        if (existingRoot != null && existingParams != null) {
            if (existingRoot.visibility != android.view.View.VISIBLE) {
                existingRoot.visibility = android.view.View.VISIBLE
            }
            var changed = false
            if (existingParams.gravity != targetGravity) { existingParams.gravity = targetGravity; changed = true }
            if (existingParams.x != popupX) { existingParams.x = popupX; changed = true }
            if (existingParams.y != popupY) { existingParams.y = popupY; changed = true }
            if (existingParams.width != popupW) { existingParams.width = popupW; changed = true }
            if (changed) {
                runCatching { windowManager.updateViewLayout(existingRoot, existingParams) }
            }
            return
        }
        ensurePopupAttached(initialVisible = true)
    }

    private fun ensurePopupAttached(initialVisible: Boolean) {
        if (popupRoot != null) return
        val targetGravity = barGravity(edgeState)
        val (popupX, popupY, popupW) = resolvePopupLayout()
        val themedCtx = com.slideindex.app.overlay.OverlayCompose.themedContext(hostContext)
        val newOwner = OverlayComposeOwner()
        val cv = com.slideindex.app.overlay.OverlayCompose.createComposeView(themedCtx, newOwner).apply {
            setContent {
                DockPhysicalLayout {
                    if (popupVisibleState) {
                        DockToolbarPopupContent(
                            edge = edgeState,
                            palette = paletteState,
                            mode = toolbarModeState,
                            targetVisible = popupTargetVisibleState,
                            brightnessBridge = brightnessBridge,
                            onExitComplete = {
                                if (!popupTargetVisibleState) hidePopupWindow()
                            },
                        )
                    }
                }
            }
        }
        val container = FrameLayout(themedCtx).apply {
            visibility = if (initialVisible) android.view.View.VISIBLE else android.view.View.GONE
            com.slideindex.app.overlay.OverlayCompose.bindOwners(this, newOwner)
            addView(cv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        val lp = WindowManager.LayoutParams(
            popupW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            currentWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = targetGravity
            x = popupX
            y = popupY
            setTitle("XGestureDock:ToolbarPopup")
        }
        runCatching {
            windowManager.addView(container, lp)
            popupRoot = container
            popupComposeView = cv
            popupOwner = newOwner
            popupParams = lp
        }.onFailure {
            runCatching { windowManager.removeViewImmediate(container) }
            com.slideindex.app.overlay.OverlayCompose.teardownOverlayCompose(cv, newOwner)
        }
    }

    private fun hidePopupWindow() {
        popupVisibleState = false
        popupTargetVisibleState = false
        popupRoot?.visibility = android.view.View.GONE
    }

    private fun dismissPopup() {
        popupVisibleState = false
        popupTargetVisibleState = false
        val r = popupRoot
        val cv = popupComposeView
        val o = popupOwner
        popupRoot = null
        popupComposeView = null
        popupOwner = null
        popupParams = null
        if (r != null) runCatching { windowManager.removeViewImmediate(r) }
        com.slideindex.app.overlay.OverlayCompose.teardownOverlayCompose(cv, o)
    }

    fun hideWindow() {
        shrinkWidthRunnable?.let { mainHandler.removeCallbacks(it) }
        shrinkWidthRunnable = null
        hidePopupWindow()
        visibleState = false
        targetVisibleState = false
        toolbarModeState = 0
        root?.visibility = android.view.View.GONE
    }

    fun dismiss() {
        shrinkWidthRunnable?.let { mainHandler.removeCallbacks(it) }
        shrinkWidthRunnable = null
        dismissPopup()
        visibleState = false
        targetVisibleState = false
        toolbarModeState = 0
        val r = root
        val cv = composeView
        val o = owner
        root = null
        composeView = null
        owner = null
        params = null
        if (r != null) runCatching { windowManager.removeViewImmediate(r) }
        com.slideindex.app.overlay.OverlayCompose.teardownOverlayCompose(cv, o)
    }
}

@Composable
private fun DockQuickToolbarHostContent(
    edge: DockEdge,
    palette: DockPalette,
    mode: Int,
    dockSpanPx: Int,
    targetVisible: Boolean,
    hapticEnabled: Boolean,
    onToggleControls: () -> Unit,
    onToggleMedia: () -> Unit,
    onExitComplete: () -> Unit,
    onExecuteAction: (GestureAction) -> Unit,
) {
    val density = LocalDensity.current.density
    val maxBarSpanDp = with(LocalDensity.current) {
        (if (dockSpanPx > 0) dockSpanPx else (320f * density).roundToInt()).toDp()
    }
    val appearProgress = remember { Animatable(0f) }

    LaunchedEffect(targetVisible) {
        if (targetVisible) {
            appearProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 680f),
            )
        } else {
            appearProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 600f),
            )
            onExitComplete()
        }
    }

    val p = appearProgress.value
    val origin = when (edge) {
        DockEdge.BOTTOM -> TransformOrigin(0.18f, 1f)
        DockEdge.TOP -> TransformOrigin(0.18f, 0f)
        DockEdge.LEFT -> TransformOrigin(0f, 0.18f)
        DockEdge.RIGHT -> TransformOrigin(1f, 0.18f)
    }
    val sizeMod = when {
        mode == 1 && !edge.isVertical -> Modifier.fillMaxWidth()
        mode == 1 && edge.isVertical -> Modifier.fillMaxHeight()
        else -> Modifier
    }
    val alignment = when (edge) {
        DockEdge.BOTTOM -> Alignment.BottomStart
        DockEdge.TOP -> Alignment.TopStart
        DockEdge.LEFT -> Alignment.TopStart
        DockEdge.RIGHT -> Alignment.TopEnd
    }
    Box(
        modifier = sizeMod
            .padding(
                vertical = if (edge.isVertical) 0.dp else 2.dp,
                horizontal = if (edge.isVertical) 2.dp else 0.dp,
            )
            .graphicsLayer {
                val s = (0.80f + 0.20f * p).coerceAtLeast(0.05f)
                transformOrigin = origin
                scaleX = s
                scaleY = s
                translationY = when (edge) {
                    DockEdge.BOTTOM -> (1f - p) * 10f * density
                    DockEdge.TOP -> -(1f - p) * 10f * density
                    else -> 0f
                }
                translationX = when (edge) {
                    DockEdge.LEFT -> -(1f - p) * 10f * density
                    DockEdge.RIGHT -> (1f - p) * 10f * density
                    else -> 0f
                }
                alpha = p.coerceIn(0f, 1f)
            },
        contentAlignment = alignment,
    ) {
        DockQuickToolbarRow(
            edge = edge,
            palette = palette,
            mode = mode,
            maxBarWidthDp = maxBarSpanDp,
            hapticEnabled = hapticEnabled,
            onToggleControls = onToggleControls,
            onToggleMedia = onToggleMedia,
            onExecuteAction = onExecuteAction,
        )
    }
}

@Composable
private fun DockToolbarPopupContent(
    edge: DockEdge,
    palette: DockPalette,
    mode: Int,
    targetVisible: Boolean,
    brightnessBridge: DockBrightnessBridge,
    onExitComplete: () -> Unit,
) {
    val density = LocalDensity.current.density
    val appearProgress = remember { Animatable(0f) }
    var renderedMode by remember { mutableIntStateOf(if (mode == 1 || mode == 2) mode else 0) }
    if (mode == 1 || mode == 2) {
        renderedMode = mode
    }

    LaunchedEffect(targetVisible) {
        if (targetVisible) {
            appearProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 680f),
            )
        } else {
            appearProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 600f),
            )
            onExitComplete()
        }
    }

    val p = appearProgress.value
    val origin = when (edge) {
        DockEdge.BOTTOM -> TransformOrigin(0.25f, 1f)
        DockEdge.TOP -> TransformOrigin(0.25f, 0f)
        DockEdge.LEFT -> TransformOrigin(0f, 0.25f)
        DockEdge.RIGHT -> TransformOrigin(1f, 0.25f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                bottom = if (edge == DockEdge.BOTTOM) 2.dp else 0.dp,
                top = if (edge == DockEdge.TOP) 2.dp else 0.dp,
            )
            .graphicsLayer {
                val s = (0.84f + 0.16f * p).coerceAtLeast(0.05f)
                transformOrigin = origin
                scaleX = s
                scaleY = s
                translationY = when (edge) {
                    DockEdge.BOTTOM -> (1f - p) * 10f * density
                    DockEdge.TOP -> -(1f - p) * 10f * density
                    else -> 0f
                }
                translationX = when (edge) {
                    DockEdge.LEFT -> -(1f - p) * 10f * density
                    DockEdge.RIGHT -> (1f - p) * 10f * density
                    else -> 0f
                }
                alpha = p.coerceIn(0f, 1f)
            },
    ) {
        when (renderedMode) {
            1 -> if (edge.isVertical) {
                DockVerticalControlsSlidersCard(palette = palette, brightnessBridge = brightnessBridge)
            } else {
                DockControlsSlidersCard(palette = palette, brightnessBridge = brightnessBridge)
            }
            2 -> if (edge.isVertical) {
                DockVerticalMediaStrip(edge = edge, palette = palette)
            } else {
                DockMediaStrip(palette = palette)
            }
        }
    }
}

@Composable
private fun DockControlsSlidersCard(
    palette: DockPalette,
    brightnessBridge: DockBrightnessBridge,
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15 }

    var brightnessFrac by remember {
        mutableStateOf(brightnessBridge.readFraction().coerceIn(0.01f, 1f))
    }
    var autoBrightness by remember {
        mutableStateOf(brightnessBridge.readAutoEnabled())
    }
    var volumeFrac by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        mutableStateOf((cur.toFloat() / maxVol).coerceIn(0f, 1f))
    }
    var lastNonZeroVol by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
        mutableIntStateOf(if (cur > 0) cur else (maxVol / 2).coerceAtLeast(1))
    }
    var lastBrightnessEditMs by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            if (SystemClock.uptimeMillis() - lastBrightnessEditMs > 600L) {
                brightnessFrac = brightnessBridge.readFraction().coerceIn(0.01f, 1f)
            }
            autoBrightness = brightnessBridge.readAutoEnabled()
            val curV = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            volumeFrac = (curV.toFloat() / maxVol).coerceIn(0f, 1f)
            if (curV > 0) lastNonZeroVol = curV
            delay(800L)
        }
    }

    val openWriteSettings: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    val applyBrightness: (Float, Boolean) -> Unit = { f, isDrag ->
        val clamped = f.coerceIn(0.01f, 1f)
        if (!brightnessBridge.hasAccess()) {
            openWriteSettings()
        } else {
            lastBrightnessEditMs = SystemClock.uptimeMillis()
            brightnessFrac = clamped
            brightnessBridge.writeFraction(
                fraction = clamped,
                duringGesture = isDrag,
                commitAutoAdj = !isDrag && autoBrightness,
            )
        }
    }

    val applyVolume: (Float) -> Unit = { f ->
        val clamped = f.coerceIn(0f, 1f)
        volumeFrac = clamped
        val target = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        if (target > 0) lastNonZeroVol = target
        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .dockSurfaceBackground(palette = palette, cornerRadiusDp = 18f, baseAlpha = 0.92f)
            .border(0.75.dp, palette.bubbleBorderColor, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BrightnessHigh,
                contentDescription = null,
                tint = palette.contentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(17.dp),
            )
            DockCapsuleSlider(
                value = brightnessFrac,
                onValueChange = { applyBrightness(it, true) },
                onDragEnd = { applyBrightness(brightnessFrac, false) },
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (autoBrightness) palette.contentColor.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable {
                        if (!brightnessBridge.hasAccess()) {
                            openWriteSettings()
                        } else {
                            val res = brightnessBridge.toggleAuto()
                            if (res != null) autoBrightness = res
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrightnessAuto,
                    contentDescription = null,
                    tint = palette.contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                        if (cur > 0) {
                            lastNonZeroVol = cur
                            applyVolume(0f)
                        } else {
                            applyVolume(lastNonZeroVol.toFloat() / maxVol)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (volumeFrac <= 0.01f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = palette.contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(17.dp),
                )
            }
            DockCapsuleSlider(
                value = volumeFrac,
                onValueChange = applyVolume,
                palette = palette,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(volumeFrac * 100).roundToInt()}%",
                color = palette.contentColor.copy(alpha = 0.78f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                modifier = Modifier.width(30.dp),
            )
        }
    }
}

@Composable
private fun DockVerticalControlsSlidersCard(
    palette: DockPalette,
    brightnessBridge: DockBrightnessBridge,
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15 }

    var brightnessFrac by remember { mutableStateOf(brightnessBridge.readFraction().coerceIn(0.01f, 1f)) }
    var autoBrightness by remember { mutableStateOf(brightnessBridge.readAutoEnabled()) }
    var volumeFrac by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        mutableStateOf((cur.toFloat() / maxVol).coerceIn(0f, 1f))
    }
    var lastNonZeroVol by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
        mutableIntStateOf(if (cur > 0) cur else (maxVol / 2).coerceAtLeast(1))
    }
    var lastBrightnessEditMs by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            if (SystemClock.uptimeMillis() - lastBrightnessEditMs > 600L) {
                brightnessFrac = brightnessBridge.readFraction().coerceIn(0.01f, 1f)
            }
            autoBrightness = brightnessBridge.readAutoEnabled()
            val curV = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            volumeFrac = (curV.toFloat() / maxVol).coerceIn(0f, 1f)
            if (curV > 0) lastNonZeroVol = curV
            delay(800L)
        }
    }

    val openWriteSettings: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    val applyBrightness: (Float, Boolean) -> Unit = { f, isDrag ->
        val clamped = f.coerceIn(0.01f, 1f)
        if (!brightnessBridge.hasAccess()) {
            openWriteSettings()
        } else {
            lastBrightnessEditMs = SystemClock.uptimeMillis()
            brightnessFrac = clamped
            brightnessBridge.writeFraction(
                fraction = clamped,
                duringGesture = isDrag,
                commitAutoAdj = !isDrag && autoBrightness,
            )
        }
    }

    val applyVolume: (Float) -> Unit = { f ->
        val clamped = f.coerceIn(0f, 1f)
        volumeFrac = clamped
        val target = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        if (target > 0) lastNonZeroVol = target
        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .dockSurfaceBackground(palette = palette, cornerRadiusDp = 18f, baseAlpha = 0.92f)
            .border(0.75.dp, palette.bubbleBorderColor, shape)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BrightnessHigh,
                contentDescription = null,
                tint = palette.contentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
            DockVerticalCapsuleSlider(
                value = brightnessFrac,
                onValueChange = { applyBrightness(it, true) },
                onDragEnd = { applyBrightness(brightnessFrac, false) },
                palette = palette,
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (autoBrightness) palette.contentColor.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable {
                        if (!brightnessBridge.hasAccess()) {
                            openWriteSettings()
                        } else {
                            val res = brightnessBridge.toggleAuto()
                            if (res != null) autoBrightness = res
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrightnessAuto,
                    contentDescription = null,
                    tint = palette.contentColor,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val isMuted = volumeFrac <= 0.005f
            Icon(
                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                contentDescription = null,
                tint = palette.contentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
            DockVerticalCapsuleSlider(
                value = volumeFrac,
                onValueChange = applyVolume,
                palette = palette,
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isMuted) palette.contentColor.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable {
                        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                        if (cur > 0) {
                            lastNonZeroVol = cur
                            volumeFrac = 0f
                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                        } else {
                            val restore = lastNonZeroVol.coerceIn(1, maxVol)
                            volumeFrac = restore.toFloat() / maxVol
                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = palette.contentColor,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun DockVerticalCapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onDragEnd: () -> Unit = {},
    palette: DockPalette,
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableIntStateOf(1) }
    val clamped = value.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .width(24.dp)
            .height(140.dp)
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange((1f - offset.y / heightPx).coerceIn(0f, 1f))
                    onDragEnd()
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, _ ->
                    change.consume()
                    onValueChange((1f - change.position.y / heightPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .width(8.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(palette.contentColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight(clamped)
                    .clip(CircleShape)
                    .background(palette.contentColor.copy(alpha = 0.82f)),
            )
        }
    }
}

@Composable
private fun DockVerticalMediaStrip(
    edge: DockEdge,
    palette: DockPalette,
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPackage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val active = queryActiveMediaInfo(context)
            if (active != null) {
                title = active.title
                artist = active.artist
                isPlaying = active.isPlaying
                mediaPackage = active.packageName
            } else {
                isPlaying = audioManager?.isMusicActive == true
                mediaPackage = null
            }
            delay(1200L)
        }
    }

    val shape = RoundedCornerShape(18.dp)
    val rotZ = if (edge == DockEdge.LEFT) 90f else -90f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .dockSurfaceBackground(palette = palette, cornerRadiusDp = 18f, baseAlpha = 0.92f)
            .border(0.75.dp, palette.bubbleBorderColor, shape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val pkg = mediaPackage
        if (!pkg.isNullOrBlank()) {
            DockAppIconImage(
                packageName = pkg,
                sizeDp = 24.dp,
                cornerRadiusDp = 6.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = palette.contentColor.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp),
            )
        }
        // 竖排旋转 90° 的标题/歌手跑马灯（占固定纵向槽位，内容超长自动滚动）。
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(104.dp),
            contentAlignment = Alignment.Center,
        ) {
            val labelWidth = 104.dp
            Column(
                modifier = Modifier
                    .width(labelWidth)
                    .graphicsLayer {
                        rotationZ = rotZ
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = when {
                        title.isNotBlank() -> title
                        isPlaying -> stringResource(R.string.dock_media_playing_fallback)
                        else -> stringResource(R.string.dock_media_empty)
                    },
                    color = palette.contentColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                if (artist.isNotBlank()) {
                    Text(
                        text = artist,
                        color = palette.contentColor.copy(alpha = 0.65f),
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                }
            }
        }
        IconButton(
            onClick = { dispatchMediaKey(audioManager, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(Icons.Rounded.SkipPrevious, null, tint = palette.contentColor, modifier = Modifier.size(18.dp))
        }
        IconButton(
            onClick = { dispatchMediaKey(audioManager, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null,
                tint = palette.contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = { dispatchMediaKey(audioManager, android.view.KeyEvent.KEYCODE_MEDIA_NEXT) },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(Icons.Rounded.SkipNext, null, tint = palette.contentColor, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DockCapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onDragEnd: () -> Unit = {},
    palette: DockPalette,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val clamped = value.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(22.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                    onDragEnd()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, _ ->
                    change.consume()
                    onValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(palette.contentColor.copy(alpha = 0.16f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(palette.contentColor.copy(alpha = 0.82f)),
            )
        }
    }
}

@Composable
private fun DockQuickToolbarRow(
    edge: DockEdge,
    palette: DockPalette,
    mode: Int,
    maxBarWidthDp: androidx.compose.ui.unit.Dp,
    hapticEnabled: Boolean,
    onToggleControls: () -> Unit,
    onToggleMedia: () -> Unit,
    onExecuteAction: (GestureAction) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val openSystemSettings: (String, String?) -> Unit = { action, fallback ->
        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val launched = runCatching {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!launched && fallback != null) {
            runCatching {
                context.startActivity(Intent(fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    val shape = RoundedCornerShape(16.dp)
    if (edge.isVertical) {
        Column(
            modifier = Modifier
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 1250f),
                )
                .clip(shape)
                .dockSurfaceBackground(palette = palette, cornerRadiusDp = 16f, baseAlpha = 0.88f)
                .border(0.7.dp, palette.bubbleBorderColor, shape)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ToolbarChipButton(
                icon = Icons.Rounded.Tune,
                active = mode == 1,
                palette = palette,
                onClick = onToggleControls,
            )
            AnimatedContent(
                targetState = mode == 1,
                transitionSpec = {
                    fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                },
                label = "toolbarColContent",
            ) { expanded ->
                if (expanded) {
                    val maxInnerHeight = (maxBarWidthDp - 84.dp).coerceAtLeast(156.dp)
                    Column(
                        modifier = Modifier
                            .heightIn(max = maxInnerHeight)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DockQuickToggleChips(
                            palette = palette,
                            openSystemSettings = openSystemSettings,
                            onExecuteAction = onExecuteAction,
                        )
                    }
                }
            }
            ToolbarChipButton(
                icon = Icons.Rounded.MusicNote,
                active = mode == 2,
                palette = palette,
                onClick = onToggleMedia,
            )
        }
        return
    }

    Row(
        modifier = Modifier
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 1250f),
            )
            .clip(shape)
            .dockSurfaceBackground(palette = palette, cornerRadiusDp = 16f, baseAlpha = 0.88f)
            .border(0.7.dp, palette.bubbleBorderColor, shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ToolbarChipButton(
            icon = Icons.Rounded.Tune,
            active = mode == 1,
            palette = palette,
            onClick = onToggleControls,
        )
        AnimatedContent(
            targetState = mode == 1,
            transitionSpec = {
                fadeIn(tween(110)) togetherWith fadeOut(tween(80))
            },
            label = "toolbarRowContent",
        ) { expanded ->
            if (expanded) {
                val maxInnerWidth = (maxBarWidthDp - 84.dp).coerceAtLeast(156.dp)
                Row(
                    modifier = Modifier
                        .widthIn(max = maxInnerWidth)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DockQuickToggleChips(
                        palette = palette,
                        openSystemSettings = openSystemSettings,
                        onExecuteAction = onExecuteAction,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.dock_toolbar_controls),
                    color = palette.contentColor.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable(onClick = onToggleControls)
                        .padding(horizontal = 6.dp),
                )
            }
        }
        ToolbarChipButton(
            icon = Icons.Rounded.MusicNote,
            active = mode == 2,
            palette = palette,
            onClick = onToggleMedia,
        )
    }
}

@Composable
private fun DockQuickToggleChips(
    palette: DockPalette,
    openSystemSettings: (String, String?) -> Unit,
    onExecuteAction: (GestureAction) -> Unit,
) {
    DockQuickToggleChip(
        action = GestureAction.ToggleWifi(),
        fallbackIcon = Icons.Rounded.Wifi,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleBluetooth(),
        fallbackIcon = Icons.Rounded.Bluetooth,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleAutoBrightness(),
        fallbackIcon = Icons.Rounded.BrightnessAuto,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleAutoRotate(),
        fallbackIcon = Icons.Rounded.ScreenRotation,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.Flashlight(),
        fallbackIcon = Icons.Rounded.FlashlightOn,
        palette = palette,
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleLocation(),
        fallbackIcon = Icons.Rounded.LocationOn,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, Settings.ACTION_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleHotspot(),
        fallbackIcon = Icons.Rounded.WifiTethering,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_WIFI_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleDarkMode(),
        fallbackIcon = Icons.Rounded.DarkMode,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleAirplane(),
        fallbackIcon = Icons.Rounded.AirplanemodeActive,
        palette = palette,
        onLongClick = { openSystemSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
    DockQuickToggleChip(
        action = GestureAction.ToggleDnd(),
        fallbackIcon = Icons.Rounded.DoNotDisturbOn,
        palette = palette,
        onLongClick = { openSystemSettings("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS) },
        onExecuteAction = onExecuteAction,
    )
}

@Composable
private fun DockQuickToggleChip(
    action: GestureAction,
    fallbackIcon: ImageVector,
    palette: DockPalette,
    onLongClick: (() -> Unit)? = null,
    onExecuteAction: (GestureAction) -> Unit,
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    // 状态读取走 IO 线程：特权热点 / 网卡探测在主线程上拿不到结果。
    val state by androidx.compose.runtime.produceState<Boolean?>(
        initialValue = null,
        action,
        refreshTick,
    ) {
        if (refreshTick > 0) delay(500L)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.slideindex.app.overlay.ToggleActionState.read(context, action)
        }
    }
    val resolvedIcon = state?.let { on ->
        com.slideindex.app.ui.ToggleSymbolIcons.vectorFor(action.type, on)
    } ?: fallbackIcon
    ToolbarChipButton(
        icon = resolvedIcon,
        active = state == true,
        palette = palette,
        onLongClick = onLongClick,
    ) {
        onExecuteAction(action)
        refreshTick++
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolbarChipButton(
    icon: ImageVector,
    active: Boolean,
    palette: DockPalette,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (active) palette.contentColor.copy(alpha = 0.22f) else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.contentColor,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun DockMediaStrip(palette: DockPalette) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPackage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val active = queryActiveMediaInfo(context)
            if (active != null) {
                title = active.title
                artist = active.artist
                isPlaying = active.isPlaying
                mediaPackage = active.packageName
            } else {
                isPlaying = audioManager?.isMusicActive == true
                mediaPackage = null
            }
            delay(1200L)
        }
    }

    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .dockSurfaceBackground(palette = palette, cornerRadiusDp = 18f, baseAlpha = 0.92f)
            .border(0.75.dp, palette.bubbleBorderColor, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val pkg = mediaPackage
        if (!pkg.isNullOrBlank()) {
            DockAppIconImage(
                packageName = pkg,
                sizeDp = 24.dp,
                cornerRadiusDp = 6.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = palette.contentColor.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    title.isNotBlank() -> title
                    isPlaying -> stringResource(R.string.dock_media_playing_fallback)
                    else -> stringResource(R.string.dock_media_empty)
                },
                color = palette.contentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    color = palette.contentColor.copy(alpha = 0.65f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
            }
        }
        IconButton(
            onClick = { dispatchMediaKey(audioManager, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(Icons.Rounded.SkipPrevious, null, tint = palette.contentColor, modifier = Modifier.size(18.dp))
        }
        IconButton(
            onClick = { dispatchMediaKey(audioManager, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null,
                tint = palette.contentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = { dispatchMediaKey(audioManager, android.view.KeyEvent.KEYCODE_MEDIA_NEXT) },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(Icons.Rounded.SkipNext, null, tint = palette.contentColor, modifier = Modifier.size(18.dp))
        }
    }
}

private fun dispatchMediaKey(am: AudioManager?, keyCode: Int) {
    if (am == null) return
    am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode))
    am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode))
}

private data class DockActiveMediaInfo(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val packageName: String?,
)

private fun queryActiveMediaInfo(context: Context): DockActiveMediaInfo? {
    return runCatching {
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
        val listener = ComponentName(context, "com.slideindex.app.service.MediaNotificationListener")
        val controllers: List<MediaController> = msm.getActiveSessions(listener)
        val playing = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
            ?: return null
        val meta = playing.metadata
        val t = meta?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val a = meta?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val isPlay = playing.playbackState?.state == PlaybackState.STATE_PLAYING
        DockActiveMediaInfo(t, a, isPlay, playing.packageName)
    }.getOrNull()
}

private fun readBatteryInfo(context: Context): Pair<Int, Boolean> {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL ||
        (bm?.isCharging == true)
    val propPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    if (propPct in 0..100) return propPct to isCharging
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
    return pct to isCharging
}
