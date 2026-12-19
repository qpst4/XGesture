package com.slideindex.app.overlay.dragdrop

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.settings.DragDropFlowPosition
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 拖放流转目标动作项数据模型。
 */
data class DragDropFlowItem(
    val id: String,
    val title: String,
    val iconBitmap: Bitmap? = null,
    val iconVector: ImageVector? = null,
    val iconPainter: Painter? = null,
    val iconDrawableRes: Int? = null,
    val iconTintColor: Color? = null,
)

/**
 * 环形流转栏当前真正接收拖放的区域。
 *
 * 窗口仍是全屏（圆心要能落在任意触发点），但触摸/拖放命中只允许：
 * - 环带（环半径 ± bandHalf）；
 * - 恢复 / 取消药丸。
 *
 * 圆心空洞和环外必须透传给下层 app。
 */
data class DragFlowRingTouchArea(
    val center: Offset,
    val innerRadiusPx: Float,
    val outerRadiusPx: Float,
    val pillRects: List<Rect>,
)

/**
 * 「操作」枢纽项的固定 id：它是收起态列表的第一项，按住它会展开动作菜单。
 */
const val DRAG_DROP_FLOW_HUB_ID = "hub"

/** 逐项入场的错峰间隔。6 项也只要 170ms 左右，再长就显得拖沓。 */
private const val STAGGER_MS = 28L

/**
 * 罗盘图标圈的固定设计半径：按「360dp 短边手机」的观感取值，132dp = (360 − 96) / 2。
 *
 * 以前半径按窗口短边实时计算（`(短边 − 96dp) / 2`），而 RING 窗口是全屏，
 * 于是折叠屏内屏（短边约 660–760dp）画出来的圆盘比外屏大近一倍，同一个圆盘
 * 在两块屏幕上成了两种尺寸。固定成这个值后，内外屏、平板画出来的实际大小一致；
 * 只有窗口比 360dp 更窄（分屏 / 小窗 / 窄屏机）时才由 fit 分支回缩。
 *
 * 想改观感只动这一个值：取 (目标短边 − 96) / 2 即可。
 */
private val RingFlowDesignRadius = 132.dp

/**
 * 全局拖拽流转 Compose 界面总入口。
 */
@Composable
fun DragDropFlowBarLayout(
    visible: Boolean,
    position: DragDropFlowPosition,
    items: List<DragDropFlowItem>,
    dragPosition: Offset?,
    dragAnchor: Offset? = null,
    hapticEnabled: Boolean,
    hubExpanded: Boolean,
    canRestore: Boolean,
    ringPlateStyle: com.slideindex.app.settings.RingPlateStyle =
        com.slideindex.app.settings.RingPlateStyle.SEPARATE,
    ringCount: Int = 1,
    showLabels: Boolean = true,
    ringAnchorMode: com.slideindex.app.settings.RingAnchorMode =
        com.slideindex.app.settings.RingAnchorMode.CENTER,
    ringOffsetYDp: Float = 0f,
    /** 圈距：相邻图标沿圆周的间距（dp）。 */
    ringSpacingDp: Float = 72f,
    /** 图标大小（dp，图标方块边长）；底板与命中环带都按它等比缩放。 */
    ringIconSizeDp: Float = 44f,
    onHoverChanged: (String?) -> Unit,
    onHubHoverChanged: (Boolean) -> Unit,
    onLeavePanel: () -> Unit,
    onSelectTarget: (String) -> Unit,
    onRingTouchAreaChanged: (DragFlowRingTouchArea?) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }
    /** 震动区：只绑 48dp 图标。命中区可以放宽到整格（图标 + 标签），震动不必跟着放宽。 */
    val iconBounds = remember { mutableStateMapOf<String, Rect>() }
    var cancelBounds by remember { mutableStateOf<Rect?>(null) }
    var restoreBounds by remember { mutableStateOf<Rect?>(null) }
    var barBounds by remember { mutableStateOf<Rect?>(null) }
    var ringGeometry by remember { mutableStateOf<RingGeometry?>(null) }
    var hoveredId by remember { mutableStateOf<String?>(null) }
    var lastVibratedTarget by remember { mutableStateOf<String?>(null) }

    // 当前这一列真实存在的 id。动画期间新旧两列会同时在组合里，热区判定只能用这份集合过滤。
    val currentIds = remember(items) { items.map { it.id }.toSet() }

    // 当可见性关闭或 items 列表变更时及时清理幽灵热区
    LaunchedEffect(visible, items) {
        if (!visible) {
            itemBounds.clear()
            iconBounds.clear()
            cancelBounds = null
            restoreBounds = null
            barBounds = null
            ringGeometry = null
            hoveredId = null
            lastVibratedTarget = null
            onHoverChanged(null)
            onHubHoverChanged(false)
        } else {
            val validIds = items.map { it.id }.toSet()
            itemBounds.keys.retainAll(validIds)
            iconBounds.keys.retainAll(validIds)
        }
    }

    // 没有可恢复的源（外部应用拖拽）时恢复药丸不显示，热区必须一起作废，
    // 否则上一次拖拽残留的矩形还会把手指骗到"已恢复"上。
    LaunchedEffect(canRestore) {
        if (!canRestore) restoreBounds = null
    }

    // 监听手指拖拽位置并计算当前命中的目标项
    LaunchedEffect(
        dragPosition,
        itemBounds,
        cancelBounds,
        restoreBounds,
        barBounds,
        ringGeometry,
        position,
        items,
    ) {
        val pos = dragPosition
        if (pos == null) {
            hoveredId = null
            lastVibratedTarget = null
            onHoverChanged(null)
            return@LaunchedEffect
        }

        val curBar = barBounds
        val curRing = ringGeometry
        val targetId: String? = when {
            cancelBounds?.contains(pos) == true -> "__cancel__"
            restoreBounds?.contains(pos) == true -> "__restore__"
            position == DragDropFlowPosition.RING && curRing != null -> {
                // 多圈也按角度取最近目标：先径向选圈，再在该圈里选扇区。
                RingFlowGeometry.targetIndexAt(
                    x = pos.x,
                    y = pos.y,
                    centerX = curRing.center.x,
                    centerY = curRing.center.y,
                    ringItemCounts = curRing.ringItemCounts,
                    ringRadiiPx = curRing.ringRadiiPx,
                    bandHalfPx = curRing.bandHalfPx,
                )?.let { index -> items.getOrNull(index)?.id }
            }
            curBar?.contains(pos) == true -> {
                // 仅在当前 Dock 视口内部查找，且确保项中心未被移出视口。
                // 必须过滤掉不在当前 items 里的旧格子：整列切换的动画期间，淡出的那列还会继续上报矩形。
                itemBounds.entries.firstOrNull { (id, rect) ->
                    id in currentIds && rect.contains(pos) && curBar.contains(rect.center)
                }?.key
            }
            else -> null
        }

        if (targetId != hoveredId) {
            hoveredId = targetId
            onHoverChanged(targetId)
            // 条状栏的震动收窄到图标：命中区已经扩到整格，不这样手指扫过标签就会连抖。
            // 圆盘按角度命中，本来就没有图标矩形，保持原样。
            val overIcon = position == DragDropFlowPosition.RING ||
                (targetId != null && iconBounds[targetId]?.contains(pos) == true)
            if (targetId != null && targetId != lastVibratedTarget && hapticEnabled && overIcon) {
                lastVibratedTarget = targetId
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    // 「操作」枢纽的进出场：收起态靠手指压住它开始计时；展开态只要手指还在流转栏上就保持。
    // 判据必须是整条栏，不能用每一格的图标热区——图标之间有标签和间距，手指一扫过去就会掉进空地。
    LaunchedEffect(dragPosition, hubExpanded, barBounds, ringGeometry, itemBounds.size, position) {
        val pos = dragPosition
        if (pos == null) {
            onHubHoverChanged(false)
            return@LaunchedEffect
        }
        val currentHub = itemBounds[DRAG_DROP_FLOW_HUB_ID]?.takeIf { DRAG_DROP_FLOW_HUB_ID in currentIds }
        if (!hubExpanded) {
            onHubHoverChanged(currentHub?.contains(pos) == true)
            return@LaunchedEffect
        }
        val slop = with(density) { 16.dp.toPx() }
        val stillInside = if (position == DragDropFlowPosition.RING) {
            val ring = ringGeometry
            if (ring == null) {
                true
            } else {
                kotlin.math.hypot(pos.x - ring.center.x, pos.y - ring.center.y) <=
                    (ring.ringRadiiPx.lastOrNull() ?: 0f) + ring.bandHalfPx + slop
            }
        } else {
            // 条状栏就用整条栏的矩形，栏内任何位置都算"还在里面"。
            barBounds?.let { it.inflate(slop).contains(pos) } ?: true
        }
        if (!stillInside) {
            onLeavePanel()
        }
    }

    // 展开的那一下给一次触觉反馈，否则用户只能靠画面察觉“菜单出来了”。
    LaunchedEffect(hubExpanded) {
        if (hubExpanded && hapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // 环形窗口是全屏的；只把环带和恢复/取消药丸声明为可触摸区域，
    // 其余位置交给系统透传给下层 app。标题胶囊不是目标，故意不纳入，
    // 否则那块会变成「drop 被吃掉但不触发任何目标」的死区。
    LaunchedEffect(position, visible, ringGeometry, restoreBounds, cancelBounds) {
        val ring = ringGeometry
        if (position == DragDropFlowPosition.RING && visible && ring != null) {
            val inner = (ring.ringRadiiPx.minOrNull() ?: 0f) - ring.bandHalfPx
            val outer = (ring.ringRadiiPx.maxOrNull() ?: 0f) + ring.bandHalfPx
            val pills = listOfNotNull(restoreBounds, cancelBounds)
                .filter { it.width > 0f && it.height > 0f }
            onRingTouchAreaChanged(
                DragFlowRingTouchArea(
                    center = ring.center,
                    innerRadiusPx = inner.coerceAtLeast(0f),
                    outerRadiusPx = outer,
                    pillRects = pills,
                )
            )
        } else {
            onRingTouchAreaChanged(null)
        }
    }

    val panelVisible = visible && (position != DragDropFlowPosition.RING || dragAnchor != null)
    AnimatedVisibility(
        visible = panelVisible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize(),
    ) {
        CompositionLocalProvider(
            LocalDragFlowShowLabels provides showLabels,
            LocalDragFlowNativeBlurVisible provides panelVisible,
        ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            when (position) {
                DragDropFlowPosition.BOTTOM -> {
                    BottomFlowContent(
                        items = items,
                        canRestore = canRestore,
                        hoveredId = hoveredId,
                        dragPosition = dragPosition,
                        itemBounds = itemBounds,
                        iconBounds = iconBounds,
                        barBounds = barBounds,
                        onBarPositioned = { barBounds = it },
                        onCancelPositioned = { cancelBounds = it },
                        onRestorePositioned = { restoreBounds = it },
                    )
                }
                DragDropFlowPosition.LEFT -> {
                    SideFlowContent(
                        isLeft = true,
                        items = items,
                        canRestore = canRestore,
                        hoveredId = hoveredId,
                        dragPosition = dragPosition,
                        itemBounds = itemBounds,
                        iconBounds = iconBounds,
                        barBounds = barBounds,
                        onBarPositioned = { barBounds = it },
                        onCancelPositioned = { cancelBounds = it },
                        onRestorePositioned = { restoreBounds = it },
                    )
                }
                DragDropFlowPosition.RIGHT -> {
                    SideFlowContent(
                        isLeft = false,
                        items = items,
                        canRestore = canRestore,
                        hoveredId = hoveredId,
                        dragPosition = dragPosition,
                        itemBounds = itemBounds,
                        iconBounds = iconBounds,
                        barBounds = barBounds,
                        onBarPositioned = { barBounds = it },
                        onCancelPositioned = { cancelBounds = it },
                        onRestorePositioned = { restoreBounds = it },
                    )
                }
                DragDropFlowPosition.RING -> {
                    RingFlowContent(
                        items = items,
                        canRestore = canRestore,
                        hoveredId = hoveredId,
                        itemBounds = itemBounds,
                        iconBounds = iconBounds,
                        onGeometryChanged = { ringGeometry = it },
                        onCancelPositioned = { cancelBounds = it },
                        onRestorePositioned = { restoreBounds = it },
                        plateStyle = ringPlateStyle,
                        ringCount = ringCount,
                        anchorMode = ringAnchorMode,
                        offsetYDp = ringOffsetYDp,
                        spacingDp = ringSpacingDp,
                        iconSizeDp = ringIconSizeDp,
                        dragPosition = if (ringAnchorMode == com.slideindex.app.settings.RingAnchorMode.FOLLOW_TOUCH && dragAnchor == null) {
                            dragPosition
                        } else {
                            null
                        },
                        dragAnchor = dragAnchor,
                    )
                }
            }
        }
    }
}
}

/**
 * 底部横向流转栏排布
 */
@Composable
private fun BottomFlowContent(
    items: List<DragDropFlowItem>,
    canRestore: Boolean,
    hoveredId: String?,
    dragPosition: Offset?,
    itemBounds: MutableMap<String, Rect>,
    iconBounds: MutableMap<String, Rect>,
    barBounds: Rect?,
    onBarPositioned: (Rect) -> Unit,
    onCancelPositioned: (Rect) -> Unit,
    onRestorePositioned: (Rect) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 整列被换掉（收起态 ↔ 动作菜单）时必须回到顶部，否则会停在上一次的滚动位置。
    LaunchedEffect(items) {
        if (items.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    val density = LocalDensity.current
    val edgeZonePx = with(density) { 54.dp.toPx() }

    // 入场时从枢纽那一端滑进来：底栏横向、侧栏纵向。
    val slideInPx = with(density) { 16.dp.toPx() }

    // 边缘自适应自动滚动：当手指拖动至底栏左端或右端时，持续平滑滚动
    LaunchedEffect(dragPosition, barBounds) {
        val pos = dragPosition ?: return@LaunchedEffect
        val bar = barBounds ?: return@LaunchedEffect
        if (!bar.contains(pos)) return@LaunchedEffect

        val leftEdgeZone = bar.left + edgeZonePx
        val rightEdgeZone = bar.right - edgeZonePx

        when {
            pos.x < leftEdgeZone -> {
                while (isActive) {
                    val factor = ((leftEdgeZone - pos.x) / edgeZonePx).coerceIn(0.2f, 1.5f)
                    listState.scrollBy(-18f * factor)
                    delay(16)
                }
            }
            pos.x > rightEdgeZone -> {
                while (isActive) {
                    val factor = ((pos.x - rightEdgeZone) / edgeZonePx).coerceIn(0.2f, 1.5f)
                    listState.scrollBy(18f * factor)
                    delay(16)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. 中间偏下居中展示【恢复】与【取消】药丸胶囊（安全避让间距 20dp）
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 20.dp),
        ) {
            // 只有本应用注册过拖拽源（面板 / 浮窗 / 画布 / 选区）时才谈得上"恢复"；
            // 外部应用拖进来的内容没有源可回，别给一个按了只会说"已恢复"的假按钮。
            if (canRestore) {
                PillActionCapsule(
                    text = stringResource(R.string.drag_drop_flow_restore),
                    isHovered = hoveredId == "__restore__",
                    onPositioned = onRestorePositioned,
                )
            }
            PillActionCapsule(
                text = stringResource(R.string.drag_drop_flow_cancel),
                isHovered = hoveredId == "__cancel__",
                onPositioned = onCancelPositioned,
            )
        }

        // 2. 底部横向滑动引擎栏
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .onGloballyPositioned { onBarPositioned(it.boundsInWindow()) },
            contentAlignment = Alignment.Center,
        ) {
            GlassCapsuleContainer(cornerRadius = 24.dp) {
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(items, key = { it.id }) { item ->
                        val index = items.indexOfFirst { it.id == item.id }
                        val appear = remember(item.id) { Animatable(0f) }
                        LaunchedEffect(items, item.id) {
                            appear.snapTo(0f)
                            delay(index.coerceAtLeast(0).coerceAtMost(8) * STAGGER_MS)
                            appear.animateTo(
                                1f,
                                spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                // 淡出交给列表自己做（旧格子会立刻消失），淡入由下面这层弹簧负责。
                                .animateItem(fadeInSpec = null, fadeOutSpec = tween(90))
                                .graphicsLayer {
                                    val p = appear.value
                                    alpha = p
                                    val s = 0.55f + 0.45f * p
                                    scaleX = s
                                    scaleY = s
                                    translationX = -(1f - p) * slideInPx
                                },
                        ) {
                            FlowItemCard(
                                item = item,
                                isHovered = hoveredId == item.id,
                                isVertical = false,
                                onPositioned = { rect -> itemBounds[item.id] = rect },
                                onIconPositioned = { rect -> iconBounds[item.id] = rect },
                                onDisposed = {
                                    itemBounds.remove(item.id)
                                    iconBounds.remove(item.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 侧边纵向流转栏排布（左侧或右侧）
 */
@Composable
private fun SideFlowContent(
    isLeft: Boolean,
    items: List<DragDropFlowItem>,
    canRestore: Boolean,
    hoveredId: String?,
    dragPosition: Offset?,
    itemBounds: MutableMap<String, Rect>,
    iconBounds: MutableMap<String, Rect>,
    barBounds: Rect?,
    onBarPositioned: (Rect) -> Unit,
    onCancelPositioned: (Rect) -> Unit,
    onRestorePositioned: (Rect) -> Unit,
) {
    val listState = rememberLazyListState()

    // 整列被换掉（收起态 ↔ 动作菜单）时必须回到顶部，否则会停在上一次的滚动位置。
    LaunchedEffect(items) {
        if (items.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    val density = LocalDensity.current
    val edgeZonePx = with(density) { 54.dp.toPx() }

    // 入场时从枢纽那一端滑进来：底栏横向、侧栏纵向。
    val slideInPx = with(density) { 16.dp.toPx() }

    // 边缘自适应自动滚动：当手指拖动至侧栏上端或下端时，持续平滑滚动
    LaunchedEffect(dragPosition, barBounds) {
        val pos = dragPosition ?: return@LaunchedEffect
        val bar = barBounds ?: return@LaunchedEffect
        if (!bar.contains(pos)) return@LaunchedEffect

        val topEdgeZone = bar.top + edgeZonePx
        val bottomEdgeZone = bar.bottom - edgeZonePx

        when {
            pos.y < topEdgeZone -> {
                while (isActive) {
                    val factor = ((topEdgeZone - pos.y) / edgeZonePx).coerceIn(0.2f, 1.5f)
                    listState.scrollBy(-18f * factor)
                    delay(16)
                }
            }
            pos.y > bottomEdgeZone -> {
                while (isActive) {
                    val factor = ((pos.y - bottomEdgeZone) / edgeZonePx).coerceIn(0.2f, 1.5f)
                    listState.scrollBy(18f * factor)
                    delay(16)
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    start = if (isLeft) 10.dp else 0.dp,
                    end = if (!isLeft) 10.dp else 0.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 1. 侧边栏主体 Dock
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .fillMaxHeight(0.58f)
                    .onGloballyPositioned { onBarPositioned(it.boundsInWindow()) },
            ) {
                GlassCapsuleContainer(cornerRadius = 24.dp) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items, key = { it.id }) { item ->
                            val index = items.indexOfFirst { it.id == item.id }
                            val appear = remember(item.id) { Animatable(0f) }
                            LaunchedEffect(items, item.id) {
                                appear.snapTo(0f)
                                delay(index.coerceAtLeast(0).coerceAtMost(8) * STAGGER_MS)
                                appear.animateTo(
                                    1f,
                                    spring(
                                        dampingRatio = 0.72f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .animateItem(fadeInSpec = null, fadeOutSpec = tween(90))
                                    .graphicsLayer {
                                        val p = appear.value
                                        alpha = p
                                        val s = 0.55f + 0.45f * p
                                        scaleX = s
                                        scaleY = s
                                        translationY = -(1f - p) * slideInPx
                                    },
                            ) {
                                FlowItemCard(
                                    item = item,
                                    isHovered = hoveredId == item.id,
                                    isVertical = true,
                                    onPositioned = { rect -> itemBounds[item.id] = rect },
                                    onIconPositioned = { rect -> iconBounds[item.id] = rect },
                                    onDisposed = {
                                        itemBounds.remove(item.id)
                                        iconBounds.remove(item.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // 2. 下方【恢复】与【取消】药丸胶囊（同轴严格居中对齐）
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                if (canRestore) {
                    PillActionCapsule(
                        text = stringResource(R.string.drag_drop_flow_restore),
                        isHovered = hoveredId == "__restore__",
                        onPositioned = onRestorePositioned,
                    )
                }
                PillActionCapsule(
                    text = stringResource(R.string.drag_drop_flow_cancel),
                    isHovered = hoveredId == "__cancel__",
                    onPositioned = onCancelPositioned,
                )
            }
        }
    }
}

/**
 * 环形排布对外公布的几何：圆心、图标圈半径、环带内外沿（窗口坐标，像素）。
 *
 * 命中判定只要环带这两条边，不用图标圈半径——图标圈只影响画在哪。
 */
private data class RingGeometry(
    val center: Offset,
    val ringItemCounts: List<Int>,
    val ringRadiiPx: List<Float>,
    val bandHalfPx: Float,
)

/**
 * 环形罗盘排布（Radial / Ring Flow Bar）。
 *
 * 与条状栏最大的区别是命中方式：圆盘按“角度”判定，手指从圆心往外划，落在哪个扇区
 * 就是哪个目标，不用精确压在 48dp 图标上；环带以内、以外都算没瞄准。
 */
@Composable
private fun RingFlowContent(
    items: List<DragDropFlowItem>,
    canRestore: Boolean,
    hoveredId: String?,
    itemBounds: MutableMap<String, Rect>,
    iconBounds: MutableMap<String, Rect>,
    onGeometryChanged: (RingGeometry) -> Unit,
    onCancelPositioned: (Rect) -> Unit,
    onRestorePositioned: (Rect) -> Unit,
    plateStyle: com.slideindex.app.settings.RingPlateStyle,
    ringCount: Int,
    anchorMode: com.slideindex.app.settings.RingAnchorMode,
    offsetYDp: Float,
    spacingDp: Float,
    iconSizeDp: Float,
    dragPosition: Offset?,
    dragAnchor: Offset?,
) {
    val density = LocalDensity.current
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    val hoveredTitle = items.firstOrNull { it.id == hoveredId }?.title

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() },
        contentAlignment = Alignment.Center,
    ) {
        // 图标中心所在圆：按固定设计尺寸画，窗口装不下时才回缩。
        // 这样折叠屏内外屏、平板上的罗盘外径一致，不再随屏幕短边整体放大。
        val fitRadius = ((minOf(maxWidth, maxHeight) - 96.dp) / 2).coerceAtLeast(0.dp)
        val radiusPx = with(density) { minOf(RingFlowDesignRadius, fitRadius).toPx() }
        // 只有上一圈真的满了才创建下一圈；容量按该圈周长 / 单格占位估算。
        val maxRings = ringCount.coerceIn(1, 3)
        // 圈距：相邻图标沿圆周的间距，直接决定"一圈塞得下几个"（容量 = 周长 / 圈距）。
        val spacingPx = with(density) { spacingDp.dp.toPx() }
        // 图标大小相对默认 44dp 的缩放：底板、命中环带都跟着等比走，避免"图标变大但底板没变"。
        val iconScale = (iconSizeDp / 44f).coerceIn(0.6f, 1.6f)
        // 单格实际占位：圈距归用户调，但**不能小于一格底板宽**，否则相邻两个图标会叠在一起。
        // 于是"圈距"读作"图标之间的最小间距"：调小到贴边为止，调大则图标更稀疏、更快溢出到下一圈。
        val slotPitchPx = kotlin.math.max(
            spacingPx,
            with(density) { (66.dp * iconScale).toPx() + 4.dp.toPx() },
        )
        // 圈数上限是 3：圈距调到很大时，三圈也装不下全部目标，最后一圈会硬塞成一坨。
        // 这里按"三圈总弧长刚好分摊完"回压间距 —— 用户看到的仍然是更稀疏，但不会退化成重叠。
        val ringRatiosSum = if (maxRings <= 1) {
            1f
        } else {
            (0 until maxRings).sumOf { 0.5 + 0.5 * it / (maxRings - 1) }.toFloat()
        }
        val totalArcPx = 2f * Math.PI.toFloat() * radiusPx * ringRatiosSum
        val fitPitchPx = if (items.isEmpty()) Float.MAX_VALUE else totalArcPx / items.size
        val effectivePitchPx = kotlin.math.max(1f, kotlin.math.min(slotPitchPx, fitPitchPx))
        val computedCounts = mutableListOf<Int>()
        var remainingItems = items.size
        for (ring in 0 until maxRings) {
            // 内圈压到 0.5r：两圈时圈间距 = 66dp，正好容得下两块底板（多圈且圆心留空，
            // 见下方"圆心"注释）。0.64 时内圈底板会和外圈底板在径向重叠。
            val ratio = if (maxRings <= 1) 1f else 0.5f + 0.5f * ring / (maxRings - 1)
            val capacity = kotlin.math.max(
                1,
                (2f * Math.PI.toFloat() * radiusPx * ratio / effectivePitchPx).toInt(),
            )
            // 最后一圈必须吃下所有剩余项：ringCount=1 时就是“全部硬挤一圈”，
            // 不允许 take=min 后把剩余项丢掉，否则它们会落到同一角度重叠。
            val take = if (ring == maxRings - 1) {
                remainingItems
            } else {
                kotlin.math.min(remainingItems, capacity)
            }
            if (take <= 0) break
            computedCounts.add(take)
            remainingItems -= take
            if (remainingItems <= 0) break
        }
        if (computedCounts.isEmpty()) computedCounts.add(items.size)
        val ringItemCounts = computedCounts
        val effectiveRingCount = ringItemCounts.size
        // 单圈沿用原半径；多圈把第一圈压到 0.5r（圆心留空，见下方"圆心"注释）。
        val ringRadiiPx = if (effectiveRingCount <= 1) {
            listOf(radiusPx)
        } else {
            List(effectiveRingCount) { index ->
                radiusPx * (0.5f + 0.5f * index / (effectiveRingCount - 1))
            }
        }
        val outerRadiusPx = ringRadiiPx.lastOrNull() ?: radiusPx
        val bandHalfPx = with(density) { (if (effectiveRingCount > 1) 34.dp else 44.dp).toPx() } * iconScale
        // 多圈时底板按圈间距收：底板半高必须小于半间距，否则内圈底板上沿会伸进外圈底板。
        val ringSpacingPx = ringRadiiPx.zipWithNext { a, b -> b - a }.minOrNull() ?: 0f
        val multiRingPlateHeight = if (effectiveRingCount > 1) {
            with(density) { (ringSpacingPx - 8.dp.toPx()).toDp() }
                .coerceAtLeast(40.dp * iconScale)
        } else {
            86.dp
        }
        val multiRingPlateWidth = multiRingPlateHeight * (52f / 64f)
        val bandOuterPx = outerRadiusPx + bandHalfPx
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val halfWidth = widthPx / 2f
        val halfHeight = heightPx / 2f
        val edgeMargin = bandOuterPx
        val maxShiftX = (halfWidth - edgeMargin).coerceAtLeast(0f)
        val maxShiftY = (halfHeight - edgeMargin).coerceAtLeast(0f)
        val desiredX = if (anchorMode ==
            com.slideindex.app.settings.RingAnchorMode.FOLLOW_TOUCH &&
            (dragAnchor ?: dragPosition) != null
        ) {
            (dragAnchor ?: dragPosition)!!.x
        } else {
            halfWidth
        }
        val desiredY = if (anchorMode ==
            com.slideindex.app.settings.RingAnchorMode.FOLLOW_TOUCH &&
            (dragAnchor ?: dragPosition) != null
        ) {
            (dragAnchor ?: dragPosition)!!.y
        } else {
            halfHeight
        }
        val centerShiftX = (desiredX - halfWidth).coerceIn(-maxShiftX, maxShiftX)
        val centerShiftY = (desiredY - halfHeight + with(density) { offsetYDp.dp.toPx() })
            .coerceIn(-maxShiftY, maxShiftY)
        val centerShift = Offset(centerShiftX, centerShiftY)

        LaunchedEffect(rootBounds, ringItemCounts, ringRadiiPx, bandHalfPx, centerShift) {
            val bounds = rootBounds ?: return@LaunchedEffect
            if (ringRadiiPx.isNotEmpty() && bandHalfPx > 0f) {
                onGeometryChanged(
                    RingGeometry(
                        center = bounds.center + centerShift,
                        ringItemCounts = ringItemCounts,
                        ringRadiiPx = ringRadiiPx,
                        bandHalfPx = bandHalfPx,
                    )
                )
            }
        }

        val scheme = MaterialTheme.colorScheme
        val plateShape = RoundedCornerShape(18.dp)
        if (plateStyle == com.slideindex.app.settings.RingPlateStyle.UNIFIED_DISC) {
            val nativeBlurVisible = LocalDragFlowNativeBlurVisible.current
            val discDiameterPx = bandOuterPx * 2f
            val fallbackDiscColor = if (isSystemInDarkTheme()) {
                scheme.surface.copy(alpha = 0.58f)
            } else {
                scheme.surface.copy(alpha = 0.56f)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(centerShiftX.roundToInt(), centerShiftY.roundToInt())
                    }
                    .size(with(density) { discDiameterPx.toDp() })
                    .clip(CircleShape)
                    .then(if (!nativeBlurVisible) Modifier.background(fallbackDiscColor) else Modifier)
                    .border(
                        BorderStroke(1.dp, scheme.outline.copy(alpha = 0.16f)),
                        CircleShape,
                    ),
            ) {
                if (nativeBlurVisible) {
                    LocalFrostedGlassBackdrop(
                        modifier = Modifier.matchParentSize(),
                        cornerRadiusPx = discDiameterPx / 2f,
                        solidFallbackColor = scheme.surface.toArgb(),
                    )
                }
            }
        }
        items.forEachIndexed { index, item ->
            var ringIndex = 0
            var localIndex = index
            for (ring in ringItemCounts.indices) {
                val countInRing = ringItemCounts[ring]
                if (localIndex < countInRing) {
                    ringIndex = ring
                    break
                }
                localIndex -= countInRing
            }
            val countInRing = ringItemCounts.getOrElse(ringIndex) { items.size }
            val ringRadius = ringRadiiPx.getOrElse(ringIndex) { radiusPx }
            val (dx, dy) = RingFlowGeometry.offsetFor(localIndex, countInRing, ringRadius)
            val appear = remember(item.id) { Animatable(0f) }
            LaunchedEffect(items, item.id) {
                appear.snapTo(0f)
                delay(index.coerceAtMost(8) * STAGGER_MS)
                appear.animateTo(
                    1f,
                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            (dx + centerShiftX).roundToInt(),
                            (dy + centerShiftY).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        val p = appear.value
                        alpha = p
                        val s = 0.6f + 0.4f * p
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 每格独立底板：模糊只落在这块板子里，圆心保持透明。
                // 整块圆盘样式走上面的 UNIFIED_DISC，不会走这里。
                if (plateStyle == com.slideindex.app.settings.RingPlateStyle.SEPARATE) {
                    val itemNativeBlurVisible = LocalDragFlowNativeBlurVisible.current && appear.value > 0.01f
                    val fallbackPlateColor = if (isSystemInDarkTheme()) {
                        scheme.surface.copy(alpha = 0.58f)
                    } else {
                        scheme.surface.copy(alpha = 0.56f)
                    }
                    Box(
                        modifier = Modifier
                            .size(
                                width = if (effectiveRingCount > 1) {
                                    multiRingPlateWidth
                                } else {
                                    66.dp * iconScale
                                },
                                height = if (effectiveRingCount > 1) {
                                    multiRingPlateHeight
                                } else {
                                    86.dp * iconScale
                                },
                            )
                            .clip(plateShape)
                            .then(if (!itemNativeBlurVisible) Modifier.background(fallbackPlateColor) else Modifier)
                            .border(BorderStroke(1.dp, scheme.outline.copy(alpha = 0.16f)), plateShape),
                    ) {
                        if (itemNativeBlurVisible) {
                            LocalFrostedGlassBackdrop(
                                modifier = Modifier.matchParentSize(),
                                cornerRadiusPx = with(density) { 18.dp.toPx() },
                                solidFallbackColor = scheme.surface.toArgb(),
                            )
                        }
                    }
                }
                FlowItemCard(
                    item = item,
                    isHovered = hoveredId == item.id,
                    isVertical = false,
                    iconSizeDp = iconSizeDp.dp,
                    onPositioned = { rect -> itemBounds[item.id] = rect },
                    onIconPositioned = { rect -> iconBounds[item.id] = rect },
                    onDisposed = {
                        itemBounds.remove(item.id)
                        iconBounds.remove(item.id)
                    },
                )
            }
        }

        // 圆心：当前瞄准的目标 +【恢复】/【取消】。指在圆心里不算命中任何目标。
        //
        // 两圈以上时圆心放不下任何东西：内圈被压到 0.5r（≈66dp），而"提示+恢复/取消"整列
        // 至少 82dp 高、174dp 宽，画在中心必然压住内圈图标（且它是后绘制的，压在最上层，
        // 命中判定又会先命中药丸）——这就是"图标挤到提示底下"的根因。
        // 所以多圈改成：提示贴顶、恢复/取消贴底，圆心留空。
        val titlePill: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .widthIn(min = 96.dp, max = 168.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.46f))
                    .border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
                        RoundedCornerShape(17.dp),
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = hoveredTitle ?: stringResource(R.string.drag_drop_flow_release_to_send),
                    fontSize = 12.sp,
                    fontWeight = if (hoveredTitle != null) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val actionPills: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canRestore) {
                    PillActionCapsule(
                        text = stringResource(R.string.drag_drop_flow_restore),
                        isHovered = hoveredId == "__restore__",
                        onPositioned = onRestorePositioned,
                    )
                }
                PillActionCapsule(
                    text = stringResource(R.string.drag_drop_flow_cancel),
                    isHovered = hoveredId == "__cancel__",
                    onPositioned = onCancelPositioned,
                )
            }
        }
        if (effectiveRingCount <= 1) {
            Column(
                modifier = Modifier.offset {
                    IntOffset(centerShiftX.roundToInt(), centerShiftY.roundToInt())
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                titlePill()
                actionPills()
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp),
            ) {
                titlePill()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            ) {
                actionPills()
            }
        }
    }
}

/**
 * 【恢复】/【取消】药丸胶囊按钮（真毛玻璃 + 动态荧光高亮）
 */
@Composable
private fun PillActionCapsule(
    text: String,
    isHovered: Boolean,
    onPositioned: (Rect) -> Unit,
) {
    val scaleState = animateFloatAsState(
        targetValue = if (isHovered) 1.15f else 1.0f,
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "pillScale",
    )
    val shape = RoundedCornerShape(20.dp)
    val isDark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current

    val tintColor = when {
        isHovered -> scheme.primary.copy(alpha = 0.82f)
        isDark -> scheme.surface.copy(alpha = 0.42f)
        else -> scheme.surface.copy(alpha = 0.38f)
    }
    val textColor = when {
        isHovered -> Color.White
        else -> scheme.onSurface.copy(alpha = 0.92f)
    }

    val nativeBlurVisible = LocalDragFlowNativeBlurVisible.current
    Box(
        modifier = Modifier
            .width(82.dp)
            .height(38.dp)
            // 先上报未缩放的静态布局矩形，再套用 graphicsLayer 缩放，避免动画期间每帧改写
            // cancelBounds / restoreBounds 引发顶层重组、LaunchedEffect 重启与环形触区重算。
            .onGloballyPositioned { onPositioned(it.boundsInWindow()) }
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .then(if (nativeBlurVisible) Modifier.shadow(if (isHovered) 10.dp else 4.dp, shape) else Modifier)
            .clip(shape)
            .then(if (!nativeBlurVisible) Modifier.background(tintColor) else Modifier)
            .border(
                BorderStroke(
                    width = 1.dp,
                    color = if (isHovered) Color.White.copy(alpha = 0.60f) else scheme.outline.copy(alpha = 0.22f),
                ),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (nativeBlurVisible) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = with(density) { 20.dp.toPx() },
                solidFallbackColor = scheme.surface.toArgb(),
            )
        }
        Text(
            text = text,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/**
 * 单个搜索引擎/动作卡片项。
 *
 * 命中区 = 整格（图标 + 标签）：松手落在名字上也该算选中，以前只算图标，
 * 用户对着名字松手就会"看起来没反应"。震动另用 [onIconPositioned] 收窄到图标。
 */
private val LocalDragFlowShowLabels = staticCompositionLocalOf { true }
private val LocalDragFlowNativeBlurVisible = compositionLocalOf { true }

@Composable
private fun FlowItemCard(
    item: DragDropFlowItem,
    isHovered: Boolean,
    isVertical: Boolean,
    /** 图标方块边长；默认 44dp 与改造前一致。底板与文字都按它等比缩放。 */
    iconSizeDp: Dp = 44.dp,
    onPositioned: (Rect) -> Unit,
    onIconPositioned: (Rect) -> Unit,
    onDisposed: () -> Unit,
) {
    DisposableEffect(item.id) {
        onDispose {
            onDisposed()
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isHovered) 1.15f else 1.0f,
        animationSpec = tween(120),
        label = "itemScale",
    )
    val showLabels = LocalDragFlowShowLabels.current
    val buttonShape = RoundedCornerShape(14.dp)
    val iconClipShape = RoundedCornerShape(10.dp)

    Column(
        modifier = Modifier
            .scale(scale)
            .width(iconSizeDp * (56f / 44f))
            .onGloballyPositioned { onPositioned(it.boundsInWindow()) }
            .background(
                if (isHovered) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                },
                shape = buttonShape,
            )
            .border(
                BorderStroke(
                    width = if (isHovered) 2.dp else 0.dp,
                    color = if (isHovered) MaterialTheme.colorScheme.primary else Color.Transparent,
                ),
                shape = buttonShape,
            )
            .padding(horizontal = 2.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // 图标圆角容器：震动热区只绑定在此 44dp 区域，杜绝边缘虚假震动
        Box(
            modifier = Modifier
                .size(iconSizeDp)
                .onGloballyPositioned { onIconPositioned(it.boundsInWindow()) },
            contentAlignment = Alignment.Center,
        ) {
            when {
                item.iconBitmap != null -> {
                    Image(
                        bitmap = item.iconBitmap.asImageBitmap(),
                        contentDescription = item.title,
                        modifier = Modifier
                            .size(iconSizeDp * (38f / 44f))
                            .clip(iconClipShape),
                    )
                }
                item.iconVector != null -> {
                    Icon(
                        imageVector = item.iconVector,
                        contentDescription = item.title,
                        tint = item.iconTintColor ?: MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                item.iconPainter != null -> {
                    Icon(
                        painter = item.iconPainter,
                        contentDescription = item.title,
                        tint = item.iconTintColor ?: MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                item.iconDrawableRes != null -> {
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(item.iconDrawableRes),
                        contentDescription = item.title,
                        tint = item.iconTintColor ?: MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }

        // 标签文字
        if (showLabels) {
            Text(
                text = item.title,
                fontSize = 11.sp,
                fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Normal,
                color = if (isHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/**
 * 柔光毛玻璃背景胶囊容器（高透水润质感）
 */
@Composable
private fun GlassCapsuleContainer(
    cornerRadius: Dp = 24.dp,
    allowNativeBlur: Boolean = LocalDragFlowNativeBlurVisible.current,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val isDark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val containerColor = if (isDark) scheme.surface.copy(alpha = 0.58f) else scheme.surface.copy(alpha = 0.56f)

    val softGlassBorder = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.35f),
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.05f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.85f),
                Color(0xFF8E8E93).copy(alpha = 0.20f),
                Color.Black.copy(alpha = 0.12f),
            )
        )
    }

    Box(
        modifier = Modifier
            .then(if (allowNativeBlur) Modifier.shadow(16.dp, shape = shape) else Modifier)
            .clip(shape)
            .then(if (!allowNativeBlur) Modifier.background(containerColor) else Modifier)
            .border(BorderStroke(1.dp, softGlassBorder), shape),
    ) {
        if (allowNativeBlur) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                cornerRadiusPx = with(LocalDensity.current) { cornerRadius.toPx() },
                solidFallbackColor = scheme.surface.toArgb(),
            )
        }
        content()
    }
}

/**
 * 独立于流转栏命中窗口的屏幕中上方「放大悬停预览气泡」（1:1 对齐 GestureEVO DragActionPreview）：
 * - 当手指在左侧/右侧/底部流转栏的小图标上滑动时，手指会遮挡住底下的图标与文字；
 * - 在独立 `FLAG_NOT_TOUCHABLE` 浮窗中同步展示当前命中的大图标与动作/应用名称，不参与任何拖拽命中测试。
 */
@Composable
fun DragActionPreviewBubble(
    item: DragDropFlowItem?,
) {
    var displayItem by remember { mutableStateOf(item) }
    if (item != null) {
        displayItem = item
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = item != null,
            enter = fadeIn(tween(130)) + scaleIn(tween(130), initialScale = 0.82f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.85f),
        ) {
            val current = displayItem
            if (current != null) {
                val iconShape = RoundedCornerShape(14.dp)
                GlassCapsuleContainer(
                    cornerRadius = 24.dp,
                    allowNativeBlur = item != null,
                ) {
                    Column(
                        modifier = Modifier
                            .size(100.dp)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .background(
                                    if (current.iconBitmap == null) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = iconShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                current.iconBitmap != null -> {
                                    Image(
                                        bitmap = current.iconBitmap.asImageBitmap(),
                                        contentDescription = current.title,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(iconShape),
                                    )
                                }
                                current.iconVector != null -> {
                                    Icon(
                                        imageVector = current.iconVector,
                                        contentDescription = current.title,
                                        tint = current.iconTintColor ?: MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                                current.iconPainter != null -> {
                                    Icon(
                                        painter = current.iconPainter,
                                        contentDescription = current.title,
                                        tint = current.iconTintColor ?: MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                                current.iconDrawableRes != null -> {
                                    Icon(
                                        painter = androidx.compose.ui.res.painterResource(current.iconDrawableRes),
                                        contentDescription = current.title,
                                        tint = current.iconTintColor ?: MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = current.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
