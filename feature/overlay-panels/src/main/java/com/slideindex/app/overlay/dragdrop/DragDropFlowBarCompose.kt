package com.slideindex.app.overlay.dragdrop

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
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
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.text.TextStyle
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
    /** 内置操作（分词/复制/钉住…）：网格里单独成行，和引擎分开。 */
    val isAction: Boolean = false,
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
    /** 侧栏的面板宽度（dp）；全屏 AUTO 追踪窗里不能拿窗口宽度当侧栏宽度。 */
    sidePanelWidthDp: Float = 0f,
    /** 底栏拉杆抬升时通知宿主把窗口加高（否则网格会被固定高度的窗口裁掉）。 */
    onBottomBarExpanded: (Boolean) -> Unit = {},
    /** 拉杆轴向尺寸（长度，dp）与轴向偏移（dp，正数向右）。 */
    handleLengthDp: Float = 64f,
    handleOffsetDp: Float = 0f,
    /** 抬升后网格每行的个数（2–8）。 */
    gridColumns: Int = 5,
    /** 底栏是否默认展开成网格。 */
    expandByDefault: Boolean = false,
    /** 侧栏展开后按「每列个数」算出的需要高度（dp）；0 = 用收起态高度。 */
    onExpandedHeightDp: (Float) -> Unit = {},
    /** 侧栏展开后按「列数上限 / 实际列数」算出的宽度（dp）。 */
    onExpandedWidthDp: (Float) -> Unit = {},
    /** 可见栏体的窗口内 bounds（全屏 AUTO 追踪时宿主用它判断触点是否还在栏上）。 */
    onBarBoundsChanged: (Rect?) -> Unit = {},
    /** 列数上限（2–8）：实际列数更少时不保留空列。 */
    maxColumns: Int = 4,
    /** 面板内引擎格子入场动画（false = 直接显示）。 */
    itemAnimation: Boolean = true,
    hapticEnabled: Boolean,
    hubExpanded: Boolean,
    canRestore: Boolean,
    ringPlateStyle: com.slideindex.app.settings.RingPlateStyle =
        com.slideindex.app.settings.RingPlateStyle.SEPARATE,
    ringCount: Int = 1,
    /** 各圈容量（第一圈=最里圈）：该圈按设定个数均匀分布。 */
    ring1Capacity: Int = 6,
    ring2Capacity: Int = 8,
    ring3Capacity: Int = 10,
    showLabels: Boolean = true,
    ringAnchorMode: com.slideindex.app.settings.RingAnchorMode =
        com.slideindex.app.settings.RingAnchorMode.CENTER,
    ringOffsetYDp: Float = 0f,
    /** 圈距：相邻图标沿圆周的间距（dp）。 */
    /** 罗盘半径（dp）：直接决定罗盘大小。 */
    ringRadiusDp: Float = 132f,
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

    LaunchedEffect(barBounds) { onBarBoundsChanged(barBounds) }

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
        // 离开判定必须贴着真实栏体。之前为防误收起放到 96dp，结果在 AUTO 下手指
        // 离开看得见的栏体后仍被当成"在面板上"，就近边判断被一直跳过。
        // RING 维持原来的大热区（环形命中按几何算）；条状栏只留 8dp 容差。
        val ringSlop = with(density) { 96.dp.toPx() }
        val barSlop = with(density) { 8.dp.toPx() }
        val stillInside = if (position == DragDropFlowPosition.RING) {
            val ring = ringGeometry
            if (ring == null) {
                true
            } else {
                kotlin.math.hypot(pos.x - ring.center.x, pos.y - ring.center.y) <=
                    (ring.ringRadiiPx.lastOrNull() ?: 0f) + ring.bandHalfPx + ringSlop
            }
        } else {
            // 条状栏就用整条栏的矩形，栏内任何位置都算"还在里面"。
            barBounds?.let { it.inflate(barSlop).contains(pos) } ?: true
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
    // 显示/收起改成"从所在边滑出、往所在边滑回"：底边从下方升起、左右从各自边缘滑入，
    // 退出方向相反；淡入淡出只作为辅助，避免纯位移显得生硬。
    val slideEnter = when (position) {
        DragDropFlowPosition.BOTTOM -> slideInVertically(
            animationSpec = tween(260, easing = FastOutSlowInEasing),
        ) { it } + fadeIn(tween(220))
        DragDropFlowPosition.LEFT -> slideInHorizontally(
            animationSpec = tween(260, easing = FastOutSlowInEasing),
        ) { -it } + fadeIn(tween(220))
        DragDropFlowPosition.RIGHT -> slideInHorizontally(
            animationSpec = tween(260, easing = FastOutSlowInEasing),
        ) { it } + fadeIn(tween(220))
        else -> fadeIn(tween(220))
    }
    val slideExit = when (position) {
        DragDropFlowPosition.BOTTOM -> slideOutVertically(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) { it } + fadeOut(tween(200))
        DragDropFlowPosition.LEFT -> slideOutHorizontally(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) { -it } + fadeOut(tween(200))
        DragDropFlowPosition.RIGHT -> slideOutHorizontally(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) { it } + fadeOut(tween(200))
        else -> fadeOut(tween(200))
    }
    AnimatedVisibility(
        visible = panelVisible,
        enter = slideEnter,
        exit = slideExit,
        modifier = Modifier.fillMaxSize(),
    ) {
        CompositionLocalProvider(
            LocalDragFlowShowLabels provides showLabels,
            LocalDragFlowItemAnimation provides itemAnimation,
            LocalDragFlowNativeBlurVisible provides panelVisible,
        ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            // 切换边时做交叉淡入淡出：窗口位置是瞬移的，但内容不再硬切。
            androidx.compose.animation.Crossfade(
                targetState = position,
                animationSpec = tween(180),
                label = "dragFlowPosition",
            ) { pos ->
            when (pos) {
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
                        onBottomBarExpanded = onBottomBarExpanded,
                        handleLengthDp = handleLengthDp,
                        handleOffsetDp = handleOffsetDp,
                        gridColumns = gridColumns,
                        expandByDefault = expandByDefault,
                    )
                }
                DragDropFlowPosition.LEFT -> {
                    SideFlowContent(
                        isLeft = true,
                        sidePanelWidthDp = sidePanelWidthDp,
                        gridColumns = gridColumns,
                        expandByDefault = expandByDefault,
                        handleLengthDp = handleLengthDp,
                        handleOffsetDp = handleOffsetDp,
                        onBottomBarExpanded = onBottomBarExpanded,
                        onExpandedHeightDp = onExpandedHeightDp,
                        onExpandedWidthDp = onExpandedWidthDp,
                        maxColumns = maxColumns,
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
                        sidePanelWidthDp = sidePanelWidthDp,
                        gridColumns = gridColumns,
                        expandByDefault = expandByDefault,
                        handleLengthDp = handleLengthDp,
                        handleOffsetDp = handleOffsetDp,
                        onBottomBarExpanded = onBottomBarExpanded,
                        onExpandedHeightDp = onExpandedHeightDp,
                        onExpandedWidthDp = onExpandedWidthDp,
                        maxColumns = maxColumns,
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
                        ring1Capacity = ring1Capacity,
                        ring2Capacity = ring2Capacity,
                        ring3Capacity = ring3Capacity,
                        anchorMode = ringAnchorMode,
                        offsetYDp = ringOffsetYDp,
                        radiusDp = ringRadiusDp,
                        iconSizeDp = ringIconSizeDp,
                        dragPosition = if (ringAnchorMode == com.slideindex.app.settings.RingAnchorMode.FOLLOW_TOUCH && dragAnchor == null) {
                            dragPosition
                        } else {
                            null
                        },
                        dragAnchor = dragAnchor,
                    )
                }
                // AUTO 在展示前已被解析成具体边，这里正常不会命中；留空避免编译期不穷尽。
                DragDropFlowPosition.AUTO -> Unit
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
    onBottomBarExpanded: (Boolean) -> Unit = {},
    handleLengthDp: Float = 64f,
    handleOffsetDp: Float = 0f,
    gridColumns: Int = 5,
    expandByDefault: Boolean = false,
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

    // 拉杆 / 网格展开态：拖拽经过拉杆就抬升成多行；手指离开（松开）后自动收回。
    var handleRect by remember { mutableStateOf<Rect?>(null) }
    // 默认展开：一出现就是网格；否则等拖到拉杆上再抬升。
    var gridExpanded by remember { mutableStateOf(expandByDefault) }
    val handleHovered = dragPosition != null &&
        handleRect?.contains(dragPosition) == true
    LaunchedEffect(handleHovered, dragPosition) {
        if (handleHovered) gridExpanded = true
    }
    // 展开后只有在确实离开栏体（拉杆本身除外）时才收起；不要因为 dragPosition 变 null
    // 就立刻收起——非全屏窗失去指针时本来就会变 null，那会造成"在面板里滑动却自动收起"。
    val outsideBar = dragPosition?.let { pos ->
        barBounds?.let { bar ->
            val slopPx = with(density) { 8.dp.toPx() }
            !bar.inflate(slopPx).contains(pos) &&
                handleRect?.inflate(slopPx)?.contains(pos) != true
        } ?: false
    } ?: false
    LaunchedEffect(outsideBar, gridExpanded) {
        if (gridExpanded && !expandByDefault && outsideBar) {
            kotlinx.coroutines.delay(180)
            gridExpanded = false
        }
    }
    // 展开要**立即**变高（否则网格被裁）；收起则先等内容淡出，再缩窗口，避免跳闪。
    LaunchedEffect(gridExpanded) {
        if (gridExpanded) {
            onBottomBarExpanded(true)
        } else {
            kotlinx.coroutines.delay(120)
            onBottomBarExpanded(false)
        }
    }
    // ⚠️ 不要在 onDispose 里再调 onBottomBarExpanded(false)：
    // 面板销毁时窗口本来就会收起，这里再触发一次尺寸动画会让"收起结束后又抖一下"。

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
            // 底部共留 28dp：10dp 这里 + 18dp 容器自带的投影留白。
            .padding(bottom = 10.dp),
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

        // 2. 拉杆：拖到它上面，底栏自动抬升成多行网格（方便挑引擎落点）。
        // 默认展开时网格一出现就是展开态，拉杆没有意义 → 隐藏。
        if (!expandByDefault) {
        ExpandHandle(
            hovered = handleHovered,
            lengthDp = handleLengthDp,
            modifier = Modifier
                .padding(bottom = 6.dp)
                .offset(x = handleOffsetDp.dp)
                .onGloballyPositioned { handleRect = it.boundsInWindow() },
        )
        }

        // 3. 引擎栏：默认单行横滑；拖到拉杆上后变成多行网格。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 左右共留 28dp：10dp 这里 + 18dp 容器自带的投影留白。
                // （底栏接近全屏宽，手指滑到两端容易落进系统返回手势区。）
                .padding(horizontal = 10.dp)
                .onGloballyPositioned { onBarPositioned(it.boundsInWindow()) },
            contentAlignment = Alignment.Center,
        ) {
            // 内容尺寸平滑变化（窗口已固定为展开尺寸，只有内容在动）。
            Box(
                modifier = Modifier.animateContentSize(
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                ),
            ) {
            GlassCapsuleContainer(cornerRadius = 24.dp, softShadow = true) {
                // 单行 ↔ 网格做交叉淡入淡出：之前是硬切，配合窗口尺寸变化就会"跳闪"。
                androidx.compose.animation.Crossfade(
                    targetState = gridExpanded,
                    animationSpec = tween(260),
                    label = "grid-fade",
                ) { expanded ->
                if (expanded) {
                    // 每行个数由「网格列数」控制（2–8）。
                    val columns = gridColumns.coerceIn(2, 15)
                    // 内置操作与引擎分行：操作自己占一行（多了就多行），
                    // 引擎从新行开始、整行填满才换行。
                    val actionItems = items.filter { it.isAction }
                    val engineItems = items.filterNot { it.isAction }
                    // 抬升后的高度：窗口高度固定为屏幕 34%，这里要扣掉底部留白（28dp）、
                    // 药丸行和拉杆占用的高度，否则网格顶端会被窗口裁掉。
                    val thirdOfScreenDp =
                        (LocalConfiguration.current.screenHeightDp * 0.34f).dp - 128.dp
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = thirdOfScreenDp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (actionItems.chunked(columns) + engineItems.chunked(columns))
                            .forEach { rowItems ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rowItems.forEach { item ->
                                    BottomFlowCell(
                                        item = item,
                                        index = items.indexOfFirst { it.id == item.id },
                                        hoveredId = hoveredId,
                                        slideInPx = slideInPx,
                                        itemBounds = itemBounds,
                                        iconBounds = iconBounds,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                // 最后一行不满时补空位，保持列宽与上面一行一致。
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    LazyRow(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(items, key = { it.id }) { item ->
                            BottomFlowCell(
                                item = item,
                                index = items.indexOfFirst { it.id == item.id },
                                hoveredId = hoveredId,
                                slideInPx = slideInPx,
                                itemBounds = itemBounds,
                                iconBounds = iconBounds,
                                modifier = Modifier,
                            )
                        }
                    }
                }
                }
            }
            }
        }
    }
}

/**
 * 底部流转栏里的单个格子（单行横滑 / 多行网格共用同一套入场动画与命中登记）。
 */
@Composable
private fun BottomFlowCell(
    item: DragDropFlowItem,
    index: Int,
    hoveredId: String?,
    slideInPx: Float,
    itemBounds: MutableMap<String, Rect>,
    iconBounds: MutableMap<String, Rect>,
    modifier: Modifier = Modifier,
    /** 图标方块边长（dp）：侧栏按可用高度动态缩小，保证 N 个都放得下。 */
    iconSizeDp: androidx.compose.ui.unit.Dp = 44.dp,
    /** 回调实测格高（px）：侧栏用它算"每列个数"需要的高度。 */
    onCellMeasured: (Float) -> Unit = {},
) {
    val animateItems = LocalDragFlowItemAnimation.current
    val appear = remember(item.id) { Animatable(if (animateItems) 0f else 1f) }
    LaunchedEffect(item.id, animateItems) {
        if (!animateItems) {
            // 关闭动画：直接到位，不做错峰延迟与弹入。
            appear.snapTo(1f)
            return@LaunchedEffect
        }
        appear.snapTo(0f)
        delay(index.coerceAtLeast(0).coerceAtMost(8) * STAGGER_MS)
        appear.animateTo(
            1f,
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                val p = appear.value
                alpha = p
                val sc = 0.55f + 0.45f * p
                scaleX = sc
                scaleY = sc
                translationX = -(1f - p) * slideInPx
            },
    ) {
        FlowItemCard(
            item = item,
            isHovered = hoveredId == item.id,
            isVertical = false,
            iconSizeDp = iconSizeDp,
            onPositioned = { rect ->
                itemBounds[item.id] = rect
                // 实测格高：侧栏用它把「每列个数」换算成精确高度。
                onCellMeasured(rect.height)
            },
            onIconPositioned = { rect -> iconBounds[item.id] = rect },
            onDisposed = {
                itemBounds.remove(item.id)
                iconBounds.remove(item.id)
            },
        )
    }
}

/** 底栏上方的拉杆：拖拽经过时把面板抬升成多行网格。 */
@Composable
private fun ExpandHandle(
    hovered: Boolean,
    lengthDp: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .width(lengthDp.dp)
            .height(18.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (hovered) {
                    scheme.primary.copy(alpha = 0.85f)
                } else {
                    scheme.surface.copy(alpha = 0.72f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (hovered) {
                        scheme.onPrimary.copy(alpha = 0.9f)
                    } else {
                        scheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                ),
        )
    }
}

/** 侧栏拉杆槽：默认展开时整段不渲染；否则渲染竖向拉杆并上报命中矩形。 */
@Composable
private fun SideHandleSlot(
    expandByDefault: Boolean,
    hovered: Boolean,
    lengthDp: Float,
    offsetDp: Float,
    onPositioned: (Rect) -> Unit,
) {
    if (expandByDefault) {
        // 默认展开没有拉杆，但**保留与拉杆同宽的占位（18dp + 行内 4dp 间距 = 22dp）**：
        // 否则 Dock 会贴到窗口内边缘，16dp 投影被窗口裁掉 → 内侧出现锐利边缘、没有阴影。
        Spacer(modifier = Modifier.width(18.dp))
        return
    }
    VerticalExpandHandle(
        hovered = hovered,
        lengthDp = lengthDp,
        modifier = Modifier
            .offset(y = offsetDp.dp)
            .onGloballyPositioned { onPositioned(it.boundsInWindow()) },
    )
}

/** 侧栏的拉杆：竖向小条（轴向=纵向），拖到上面就把侧栏向内展开成网格。 */
@Composable
private fun VerticalExpandHandle(
    hovered: Boolean,
    lengthDp: Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .width(18.dp)
            .height(lengthDp.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (hovered) {
                    scheme.primary.copy(alpha = 0.85f)
                } else {
                    scheme.surface.copy(alpha = 0.72f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (hovered) {
                        scheme.onPrimary.copy(alpha = 0.9f)
                    } else {
                        scheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                ),
        )
    }
}

/**
 * 侧边纵向流转栏排布（左侧或右侧）
 */
@Composable
private fun SideFlowContent(
    isLeft: Boolean,
    sidePanelWidthDp: Float,
    gridColumns: Int = 5,
    expandByDefault: Boolean = false,
    handleLengthDp: Float = 64f,
    handleOffsetDp: Float = 0f,
    onBottomBarExpanded: (Boolean) -> Unit = {},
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
    /** 展开后按「每列个数」算出的需要高度（dp）；0 = 用收起态高度。 */
    onExpandedHeightDp: (Float) -> Unit = {},
    /** 展开后由「列数上限 / 实际列数」算出的宽度（dp）。 */
    onExpandedWidthDp: (Float) -> Unit = {},
    /** 列数上限（2–8）：实际列数更少时不保留空列。 */
    maxColumns: Int = 4,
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

    // 与底栏同一套：默认展开 / 拖到拉杆展开，展开时向内变宽成网格。
    var handleRect by remember { mutableStateOf<Rect?>(null) }
    var gridExpanded by remember { mutableStateOf(expandByDefault) }
    val gridScroll = rememberScrollState()
    // 实测格高：有无文字标签时格子高度不同，写死 pitch 会让"个数"对不上。
    var cellHeightPx by remember { mutableStateOf(0f) }
    val showLabels = LocalDragFlowShowLabels.current
    // 标签行高用 TextMeasurer 精确量（系统字体放大时才不会少算一格的高度）：
    // 格高 = 竖向内边距 10 + 图标 44 + (有标签: 间距 3 + 标签行高)。
    // 必须用与 FlowItemCard 的 Text 相同的基底样式：直接裸 TextStyle(fontSize=11.sp)
    // 会用系统字体自身行高，而 Text 实际继承 MaterialTheme 的 bodyLarge（lineHeight 24sp），
    // 展开态固定格高会因此把标签上下裁掉。
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelTextStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 11.sp))
    val labelHeightDp = remember(showLabels, density.density, labelTextStyle) {
        if (!showLabels) {
            0f
        } else {
            val result = textMeasurer.measure(
                // 用中英文混排样本量：中文行高比 Latin 高，拿 "Ag" 会低估 1–2dp，
                // 结果就是标签下半截被裁。
                text = androidx.compose.ui.text.AnnotatedString("字国Ag"),
                style = labelTextStyle,
                maxLines = 1,
            )
            result.size.height / density.density
        }
    }
    // 勾「显示文字标签」后图标/文字**不再缩小**：格高/图标固定满尺寸。
    // 每列放不下 N 个时，内容在 Dock 内竖向滚动，而不是把格子压小。
    val screenHeightDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val perColumnCount = gridColumns.coerceIn(2, 15)
    val labelPartDp = if (showLabels) 3f + labelHeightDp + 2f else 0f
    // 固定满尺寸：图标 44dp。
    val sideIconSizeDp = 44.dp
    val cellHeightDp = 10f + 44f + labelPartDp
    // 内容自然高度；Dock 高度 = min(内容高, 屏幕预算)，超出部分竖向滚动。
    val contentHeightDp = perColumnCount * cellHeightDp + (perColumnCount - 1) * 8f + 16f
    val budgetDp = (screenHeightDp * 0.96f - 76f).coerceAtLeast(cellHeightDp + 16f)
    val dockHeightDp = contentHeightDp.coerceAtMost(budgetDp)

    // 展开后列数多了放不下：拖拽到面板左右边缘时自动横向滚动。
    LaunchedEffect(dragPosition, barBounds, gridExpanded) {
        if (!gridExpanded) return@LaunchedEffect
        val pos = dragPosition ?: return@LaunchedEffect
        val bar = barBounds ?: return@LaunchedEffect
        if (!bar.contains(pos)) return@LaunchedEffect
        val leftZone = bar.left + edgeZonePx
        val rightZone = bar.right - edgeZonePx
        when {
            pos.x < leftZone -> {
                while (isActive) {
                    val factor = ((leftZone - pos.x) / edgeZonePx).coerceIn(0.2f, 1.5f)
                    gridScroll.scrollBy(-18f * factor)
                    delay(16)
                }
            }
            pos.x > rightZone -> {
                while (isActive) {
                    val factor = ((pos.x - rightZone) / edgeZonePx).coerceIn(0.2f, 1.5f)
                    gridScroll.scrollBy(18f * factor)
                    delay(16)
                }
            }
        }
    }
    val handleHovered = dragPosition != null && handleRect?.contains(dragPosition) == true
    LaunchedEffect(handleHovered, dragPosition) {
        if (handleHovered) gridExpanded = true
    }
    // 与底栏同一套：真正离开栏体（拉杆除外）180ms 后收起；拖拽位置变 null 不立即收起。
    val outsideBar = dragPosition?.let { pos ->
        barBounds?.let { bar ->
            val slopPx = with(density) { 8.dp.toPx() }
            !bar.inflate(slopPx).contains(pos) &&
                handleRect?.inflate(slopPx)?.contains(pos) != true
        } ?: false
    } ?: false
    LaunchedEffect(outsideBar, gridExpanded) {
        if (gridExpanded && !expandByDefault && outsideBar) {
            kotlinx.coroutines.delay(180)
            gridExpanded = false
        }
    }
    LaunchedEffect(gridExpanded) {
        if (gridExpanded) {
            onBottomBarExpanded(true)
        } else {
            // 收起：等内容淡出后再缩窄窗口，避免瞬间裁切造成跳闪。
            kotlinx.coroutines.delay(120)
            onBottomBarExpanded(false)
        }
    }
    // 高度 = 每列个数 × (实测格高 + 间距) + 内边距。
    // 实测是关键：显示文字标签时格子更高，写死一个 pitch 会导致"数字对不上/底部被裁"。
    // 窗口高度 = Dock 高度 + 76dp（下方药丸区与留白）。
    LaunchedEffect(dockHeightDp) { onExpandedHeightDp(dockHeightDp + 76f) }

    // 宽度由「列数上限」控制，但**不保留空列**：实际列数 = ceil(项目数 / 每列个数)。
    val totalItems = items.size.coerceAtLeast(1)
    val neededColumns = ((totalItems + perColumnCount - 1) / perColumnCount).coerceAtLeast(1)
    val shownColumns = neededColumns.coerceAtMost(maxColumns.coerceIn(2, 8))
    val columnWidthDp = 56f
    val dockWidthDp = shownColumns * columnWidthDp + (shownColumns - 1) * 8f + 16f +
        if (expandByDefault) 0f else 22f
    LaunchedEffect(dockWidthDp) { onExpandedWidthDp(dockWidthDp) }
    // ⚠️ 不要在 onDispose 里再调 onBottomBarExpanded(false)：
    // 面板销毁时窗口本来就会收起，这里再触发一次尺寸动画会让"收起结束后又抖一下"。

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

    // 左右两栏互为镜像：左栏用 RTL 布局方向，Row/排列方向会整体翻转，
    // 不必给每个子组件单独写一套 if (isLeft)。
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides if (isLeft) {
            androidx.compose.ui.unit.LayoutDirection.Rtl
        } else {
            androidx.compose.ui.unit.LayoutDirection.Ltr
        },
    ) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        // ⚠️ 恒定使用 CenterEnd：左栏处于 RTL，CenterEnd 解析成**物理左**；
        // 右栏 LTR 解析成**物理右**。用 CenterStart 的话左栏会跑到右边，
        // 收起时看起来就是"左边缘向右侧收缩"，与预期相反。
        contentAlignment = Alignment.CenterEnd,
    ) {
        // 显式取出约束宽度（深lambda里隐式接收者不可用）。
        // 全屏 AUTO 追踪激活窗只是“接收手指位置的画布”，真正侧栏仍按原来的窄面板宽度排版；
        // 否则展开态 fillMaxWidth 会铺满整屏，图标/文字也会被挤出窗口。
        val sideAvailableWidthDp = if (sidePanelWidthDp > 0f) sidePanelWidthDp.dp else maxWidth
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(sideAvailableWidthDp),
            contentAlignment = Alignment.CenterEnd,
        ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                // ⚠️ 必须用 absolutePadding（物理左右）：
                //   `padding(start=)` 是"方向感知"的，左栏处于 RTL 时 start 会映射到**右侧**，
                //   结果左边距变成 0、右边距 10dp，两栏与屏幕边缘的距离差 10dp。
                .absolutePadding(
                    left = if (isLeft) 10.dp else 0.dp,
                    right = if (isLeft) 0.dp else 10.dp,
                ),
            // 贴外边缘对齐：收起时外侧不动、内侧向左/右收，才是正确的收缩方向。
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center,
        ) {
            // 0/1. Dock 与拉杆同排：拉杆贴在内侧边缘的外面
            //      （左侧纵向 → 栏的右侧；右侧纵向 → 栏的左侧），纵向位置可偏移。
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // 拉杆写在 Row 的逻辑起始处：RTL（左栏）会自动镜像到最右，
                // LTR（右栏）则在最左 —— 两种情况都贴在内侧边缘。
                SideHandleSlot(
                    expandByDefault = expandByDefault,
                    hovered = handleHovered,
                    lengthDp = handleLengthDp,
                    offsetDp = handleOffsetDp,
                    onPositioned = { handleRect = it },
                )
            // 侧边栏主体 Dock（展开时向内变宽成网格）
            Box(
                modifier = Modifier
                    .then(
                        if (gridExpanded) Modifier.fillMaxWidth() else Modifier.width(78.dp),
                    )
                    // 高度 = N × 精确格高 + (N-1) × 8dp 间距 + 16dp 内边距。
                    .heightIn(max = dockHeightDp.dp)
                    .onGloballyPositioned { onBarPositioned(it.boundsInWindow()) },
            ) {
                GlassCapsuleContainer(cornerRadius = 24.dp) {
                    // 单列 ↔ 网格交叉淡入淡出，避免拉杆拉出时硬切跳闪。
                    androidx.compose.animation.Crossfade(
                        targetState = gridExpanded,
                        animationSpec = tween(260),
                        label = "side-grid-fade",
                    ) { expanded ->
                    if (expanded) {
                        // 纵向展开：按「每列个数」从上往下填满一列，再往内侧开下一列。
                        val perColumn = gridColumns.coerceIn(2, 15)
                        val actionItems = items.filter { it.isAction }
                        val engineItems = items.filterNot { it.isAction }
                        // 用真实可用高度均分：每格 = (maxHeight − 上下内边距 − 间距) / 每列个数。
                        // 之前靠外部预算（屏高百分比）推算，差几 dp 就少一格，这里直接量。
                        // 竖向滚动 + 横向滚动嵌套：内容超过 Dock 高度时往上滚看，
                        // 格子保持满尺寸（图标 44dp、文字不缩）。
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                // 展开后也至少占满「每列个数」的高度，和收起态一致；
                                // 之前用 heightIn(max) 会按实际行数缩，项目少时整条栏突然变矮。
                                // max 由外层 Dock 的 heightIn(max = dockHeightDp) 兜住，内容超了仍可滚动。
                                .heightIn(min = dockHeightDp.dp),
                        ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(gridScroll)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            (actionItems.chunked(perColumn) + engineItems.chunked(perColumn))
                                .forEach { columnItems ->
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        // 列宽固定 56dp：图标可缩，但列宽与文字排版保持不变。
                                        modifier = Modifier.width(56.dp),
                                    ) {
                                        columnItems.forEach { item ->
                                            BottomFlowCell(
                                                item = item,
                                                index = items.indexOfFirst { it.id == item.id },
                                                hoveredId = hoveredId,
                                                slideInPx = slideInPx,
                                                itemBounds = itemBounds,
                                                iconBounds = iconBounds,
                                                modifier = Modifier.height(cellHeightDp.dp),
                                                iconSizeDp = sideIconSizeDp,
                                            )
                                        }
                                    }
                                }
                        }
                        }
                    } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items, key = { it.id }) { item ->
                            val index = items.indexOfFirst { it.id == item.id }
                            val animateItems = LocalDragFlowItemAnimation.current
                            val appear = remember(item.id) {
                                Animatable(if (animateItems) 0f else 1f)
                            }
                            LaunchedEffect(items, item.id, animateItems) {
                                if (!animateItems) {
                                    appear.snapTo(1f)
                                    return@LaunchedEffect
                                }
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
                }
            }

            }

            // 2. 下方【恢复】与【取消】药丸胶囊：中心线要和**面板（Dock）**的纵轴中线重合。
            //    收起时 Dock 只有 78dp、展开时是"可用宽 − 拉杆槽"，所以药丸容器直接用
            //    同一宽度并贴外缘对齐 —— 居中即等于对齐 Dock 中线（之前铺满整窗，
            //    窗口又固定成展开宽度，收起时就偏到窗口中心去了）。
            val dockWidthDp = if (gridExpanded) {
                (sideAvailableWidthDp - 10.dp - 22.dp).coerceAtLeast(0.dp)
            } else {
                78.dp
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(dockWidthDp)
                    .padding(top = 16.dp),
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
    ring1Capacity: Int,
    ring2Capacity: Int,
    ring3Capacity: Int,
    anchorMode: com.slideindex.app.settings.RingAnchorMode,
    offsetYDp: Float,
    radiusDp: Float,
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
        // 半径来自「罗盘半径」设置（图标大小不参与），再夹到窗口可用范围。
        val maxRadiusPx0 = with(density) { fitRadius.toPx() }
        val radiusPx = with(density) { radiusDp.dp.toPx() }
            .coerceAtLeast(with(density) { 80.dp.toPx() })
            .coerceAtMost(kotlin.math.max(maxRadiusPx0, with(density) { 80.dp.toPx() }))
        // 只有上一圈真的满了才创建下一圈；容量按该圈周长 / 单格占位估算。
        val maxRings = ringCount.coerceIn(1, 3)
        // 图标大小只影响底板/命中环带（等比缩放），**不影响罗盘半径**。
        val iconScale = (iconSizeDp / 44f).coerceIn(0.6f, 1.6f)
        // 圈数上限是 3：圈距调到很大时，三圈也装不下全部目标，最后一圈会硬塞成一坨。
        // 这里按"三圈总弧长刚好分摊完"回压间距 —— 用户看到的仍然是更稀疏，但不会退化成重叠。
        val ringRatiosSum = if (maxRings <= 1) {
            1f
        } else {
            (0 until maxRings).sumOf { 0.5 + 0.5 * it / (maxRings - 1) }.toFloat()
        }
        // 每圈最多几个由设置决定（第一圈=最里圈）；引擎从内向外依次填。
        val ringCaps = intArrayOf(ring1Capacity, ring2Capacity, ring3Capacity)
            .map { it.coerceIn(1, 24) }
        val computedCounts = mutableListOf<Int>()
        var remainingItems = items.size
        for (ring in 0 until maxRings) {
            val capacity = ringCaps.getOrElse(ring) { ringCaps.last() }
            // 最后一圈必须吃下所有剩余项（超出就按剩余数均匀铺开），不允许把剩余项丢掉。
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

/** 面板内引擎格子的入场动画开关（false = 直接显示，不做弹入/错峰）。 */
private val LocalDragFlowItemAnimation = staticCompositionLocalOf { true }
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
            val labelStyle = LocalTextStyle.current.merge(
                TextStyle(
                    fontSize = 11.sp,
                    fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Normal,
                ),
            )
            Text(
                text = item.title,
                style = labelStyle,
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
    /** 自绘向四周发散的柔光投影（窗口内的硬件投影容易被边界/图层裁掉）。 */
    softShadow: Boolean = false,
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

    // 自绘投影的留白：投影画在这 18dp 内，节点边界包含了投影区域，不会再被父级/窗口裁切。
    val shadowPadDp = 18.dp
    val shadowModifier = if (softShadow && allowNativeBlur) {
        Modifier
            .drawBehind {
                val pad = shadowPadDp.toPx()
                val radius = cornerRadius.toPx()
                val bodyW = size.width - pad * 2f
                val bodyH = size.height - pad * 2f
                if (bodyW > 0f && bodyH > 0f) {
                    // 多层由外向内叠加：越靠本体层数越多、越深，形成向外渐淡的柔光。
                    val baseAlpha = if (isDark) 0.42f else 0.26f
                    val steps = 8
                    val layerAlpha = 1f - Math.pow((1f - baseAlpha).toDouble(), (1.0 / steps)).toFloat()
                    for (i in steps downTo 1) {
                        val grow = pad * i / steps
                        drawRoundRect(
                            color = Color.Black.copy(alpha = layerAlpha),
                            topLeft = Offset(pad - grow, pad - grow),
                            size = androidx.compose.ui.geometry.Size(
                                bodyW + grow * 2f,
                                bodyH + grow * 2f,
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius + grow),
                        )
                    }
                }
            }
            .padding(shadowPadDp)
    } else {
        Modifier.then(
            if (allowNativeBlur) Modifier.shadow(16.dp, shape = shape, clip = false) else Modifier,
        )
    }
    Box(
        modifier = shadowModifier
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
