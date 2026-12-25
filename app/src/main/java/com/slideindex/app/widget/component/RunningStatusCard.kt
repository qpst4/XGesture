package com.slideindex.app.widget.component

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.util.PickerAppIconBitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

const val RUNNING_STATUS_COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_RUNNING_STATUS

private val CpuColWidth = 50.dp
private val RamColWidth = 48.dp
private val TableColGap = 6.dp
private val ActionMenuHeight = 42.dp
private val ActionMenuGap = 6.dp
private const val POLL_INTERVAL_MS = 1_500L

private data class RunningStatusPalette(
    val isDark: Boolean,
    val cardFill: Color,
    val cardBorder: Color,
    val subCardFill: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accentBlue: Color,
    val trackBg: Color,
    val menuBg: Color,
    val menuHighlightBg: Color,
    val dangerRed: Color,
    val chipSelectedBg: Color,
    val searchBg: Color,
)

@Composable
private fun rememberRunningStatusPalette(isDark: Boolean, isFloatWindowBlurred: Boolean): RunningStatusPalette {
    // 模糊不可用时走不透明实色：窗口层只剩一层 tint，半透明底会透出后面的应用。
    val cardFill = when {
        isFloatWindowBlurred -> Color.Transparent
        isDark -> Color(0xFF1C1D22)
        else -> Color(0xFFF6F7FB)
    }
    return RunningStatusPalette(
        isDark = isDark,
        cardFill = cardFill,
        cardBorder = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.65f),
        subCardFill = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f),
        primaryText = if (isDark) Color(0xFFF1F3F6) else Color(0xFF1A1C1E),
        secondaryText = if (isDark) Color(0xFF9BA1AC) else Color(0xFF6B7280),
        accentBlue = Color(0xFF2196F3),
        trackBg = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFE5E7EB),
        menuBg = if (isDark) Color(0xFF2A2C33) else Color.White,
        menuHighlightBg = Color(0xFF2196F3).copy(alpha = 0.14f),
        dangerRed = Color(0xFFE53935),
        chipSelectedBg = Color(0xFF2196F3).copy(alpha = 0.15f),
        searchBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFEFF1F5),
    )
}

/**
 * 「运行情况」内置微件卡片（支持页 0 概览与页 1 迷你任务管理器，长按上滑 4 项动作菜单）。
 */
@Composable
fun RunningStatusCard(
    onDismissHost: () -> Unit = {},
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    isPreview: Boolean = false,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val isFloatBlurred = LocalComponentFloatWindowBlur.current
    val palette = rememberRunningStatusPalette(isDark, isFloatBlurred)

    var snapshot by remember { mutableStateOf(RunningStatusRepository.getInitialSnapshot(context)) }
    var boostAnimating by remember { mutableStateOf(false) }

    var activeMenuProcess by remember { mutableStateOf<RunningProcess?>(null) }
    var activeMenuBounds by remember { mutableStateOf<Rect?>(null) }
    var menuIndex by remember { mutableIntStateOf(-1) }
    var containerBounds by remember { mutableStateOf<Rect?>(null) }

    val memPercentAnim = remember { Animatable(snapshot.memPercent) }
    LaunchedEffect(snapshot.memPercent, boostAnimating) {
        if (!boostAnimating) {
            memPercentAnim.animateTo(snapshot.memPercent, animationSpec = tween(420))
        }
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })

    // ── 与外层面板协商滑动权（契约见 WidgetScrollProbe）──────────────────────────
    // 横向：两页 pager 翻到边界就把翻页交还面板；纵向：当前页自己的列表（概览页 / 任务页各一份）。
    var pagerBounds by remember { mutableStateOf(Rect.Zero) }
    val overviewListState = remember { LazyListState() }
    var overviewListBounds by remember { mutableStateOf(Rect.Zero) }
    val processListState = remember { LazyListState() }
    var processListBounds by remember { mutableStateOf(Rect.Zero) }
    RegisterWidgetScrollProbe {
        RegionScrollProbe {
            listOf(
                WidgetScrollArea(
                    horizontal = true,
                    bounds = { pagerBounds },
                    canScrollBackward = { pagerState.canScrollBackward },
                    canScrollForward = { pagerState.canScrollForward },
                ),
                WidgetScrollArea(
                    horizontal = false,
                    bounds = { if (pagerState.currentPage == 0) overviewListBounds else Rect.Zero },
                    canScrollBackward = { overviewListState.canScrollBackward },
                    canScrollForward = { overviewListState.canScrollForward },
                ),
                WidgetScrollArea(
                    horizontal = false,
                    bounds = { if (pagerState.currentPage == 0) Rect.Zero else processListBounds },
                    canScrollBackward = { processListState.canScrollBackward },
                    canScrollForward = { processListState.canScrollForward },
                ),
            )
        }
    }

    // 1.5s 轮询采集；菜单打开期间暂停采集，主线程提交前二次判空。
    if (!isPreview) {
        DisposableEffect(context) {
            val job = scope.launch {
                while (isActive) {
                    if (activeMenuProcess == null) {
                        val collected = RunningStatusRepository.collectSnapshot(context)
                        if (activeMenuProcess == null) {
                            snapshot = collected
                        }
                    }
                    delay(POLL_INTERVAL_MS)
                }
            }
            onDispose { job.cancel() }
        }
    }

    val dispatchAction: (Int, RunningProcess) -> Unit = remember(context, onDismissHost) {
        { action, proc ->
            when (action) {
                RunningStatusPrefs.CLICK_FULLSCREEN -> {
                    val ok = RunningStatusRepository.launchFullscreen(context, proc.packageName)
                    if (ok) onDismissHost()
                    else Toast.makeText(context, resources.getString(R.string.running_status_launch_failed, proc.name), Toast.LENGTH_SHORT).show()
                }
                RunningStatusPrefs.CLICK_FREE_WINDOW -> {
                    scope.launch {
                        val ok = RunningStatusRepository.launchFreeWindow(context, proc.packageName)
                        if (ok) onDismissHost()
                        else Toast.makeText(context, resources.getString(R.string.running_status_launch_window_failed, proc.name), Toast.LENGTH_SHORT).show()
                    }
                }
                RunningStatusPrefs.CLICK_APP_DETAILS -> {
                    val ok = RunningStatusRepository.openAppDetails(context, proc.packageName)
                    if (ok) onDismissHost()
                }
                RunningStatusPrefs.CLICK_FORCE_STOP -> {
                    scope.launch {
                        val ok = RunningStatusRepository.forceStopPackage(proc.packageName)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val msg = if (ok) {
                resources.getString(R.string.running_status_stopped_proc, proc.name)
            } else {
                resources.getString(R.string.running_status_stop_failed)
            }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        if (ok) {
                            snapshot = RunningStatusRepository.collectSnapshot(context)
                        }
                    }
                }
            }
        }
    }

    val outerShape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(outerShape)
            .background(palette.cardFill)
            .border(1.dp, palette.cardBorder, outerShape)
            .onGloballyPositioned { coords ->
                containerBounds = coords.boundsInRoot()
            }
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = 10.dp + topExtraPadding,
                bottom = 10.dp + bottomExtraPadding,
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部标题栏
            RunningStatusHeader(
                channel = snapshot.channel,
                currentPage = pagerState.currentPage,
                palette = palette,
                onTogglePage = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        pagerState.animateScrollToPage(if (pagerState.currentPage == 0) 1 else 0)
                    }
                },
            )

            Spacer(modifier = Modifier.height(8.dp))

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isPreview && activeMenuProcess == null,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { pagerBounds = it.boundsInRoot() },
            ) { page ->
                if (page == 0) {
                    DashboardOverviewView(
                        snapshot = snapshot,
                        memPercent = memPercentAnim.value,
                        palette = palette,
                        listState = overviewListState,
                        onListBounds = { overviewListBounds = it },
                        onBoostClick = {
                            if (boostAnimating) return@DashboardOverviewView
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                boostAnimating = true
                                memPercentAnim.animateTo(12f, animationSpec = tween(260))
                                val ok = RunningStatusRepository.killAllBackground(context)
                                memPercentAnim.animateTo(snapshot.memPercent, animationSpec = tween(320))
                                boostAnimating = false
                                val msg = if (ok) {
                resources.getString(R.string.running_status_cleaned_bg)
            } else {
                resources.getString(R.string.running_status_clean_failed)
            }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (ok) {
                                    snapshot = RunningStatusRepository.collectSnapshot(context)
                                }
                            }
                        },
                        onProcessClick = { proc ->
                            dispatchAction(RunningStatusPrefs.defaultClick(context), proc)
                        },
                        onMenuStart = { proc, bounds, pointerXInRoot ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeMenuProcess = proc
                            activeMenuBounds = bounds
                            menuIndex = computeMenuIndex(containerBounds, pointerXInRoot)
                        },
                        onMenuDrag = { pointerXInRoot ->
                            menuIndex = computeMenuIndex(containerBounds, pointerXInRoot)
                        },
                        onMenuRelease = {
                            val target = activeMenuProcess
                            val idx = menuIndex
                            activeMenuProcess = null
                            activeMenuBounds = null
                            menuIndex = -1
                            if (target != null && idx in 0..3) {
                                dispatchAction(idx, target)
                            }
                        },
                        onMenuCancel = {
                            activeMenuProcess = null
                            activeMenuBounds = null
                            menuIndex = -1
                        },
                    )
                } else {
                    MiniTaskManagerView(
                        snapshot = snapshot,
                        palette = palette,
                        listState = processListState,
                        onListBounds = { processListBounds = it },
                        onProcessClick = { proc ->
                            dispatchAction(RunningStatusPrefs.defaultClick(context), proc)
                        },
                        onMenuStart = { proc, bounds, pointerXInRoot ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeMenuProcess = proc
                            activeMenuBounds = bounds
                            menuIndex = computeMenuIndex(containerBounds, pointerXInRoot)
                        },
                        onMenuDrag = { pointerXInRoot ->
                            menuIndex = computeMenuIndex(containerBounds, pointerXInRoot)
                        },
                        onMenuRelease = {
                            val target = activeMenuProcess
                            val idx = menuIndex
                            activeMenuProcess = null
                            activeMenuBounds = null
                            menuIndex = -1
                            if (target != null && idx in 0..3) {
                                dispatchAction(idx, target)
                            }
                        },
                        onMenuCancel = {
                            activeMenuProcess = null
                            activeMenuBounds = null
                            menuIndex = -1
                        },
                    )
                }
            }
        }

        // 长按上滑 4 项动作菜单浮层（盖在当前卡片之上，背景微暗）
        val menuProc = activeMenuProcess
        val rowBounds = activeMenuBounds
        val cBounds = containerBounds
        if (menuProc != null && rowBounds != null && cBounds != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.20f), outerShape),
            )
            RunningStatusUpwardActionMenu(
                containerBounds = cBounds,
                rowBounds = rowBounds,
                selectedIndex = menuIndex,
                palette = palette,
            )
        }
    }
}

private fun computeMenuIndex(containerBounds: Rect?, pointerXInRoot: Float): Int {
    val cb = containerBounds ?: return -1
    val width = cb.width.coerceAtLeast(1f)
    val relX = (pointerXInRoot - cb.left).coerceIn(0f, width - 1f)
    return ((relX / width) * 4f).toInt().coerceIn(0, 3)
}

@Composable
private fun RunningStatusHeader(
    channel: PrivilegeChannel,
    currentPage: Int,
    palette: RunningStatusPalette,
    onTogglePage: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 蓝色折线图标（Activity waveform）
        Canvas(modifier = Modifier.size(18.dp)) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.05f, h * 0.55f)
                lineTo(w * 0.26f, h * 0.55f)
                lineTo(w * 0.40f, h * 0.18f)
                lineTo(w * 0.60f, h * 0.84f)
                lineTo(w * 0.74f, h * 0.48f)
                lineTo(w * 0.95f, h * 0.48f)
            }
            drawPath(
                path = path,
                color = palette.accentBlue,
                style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Text(
            text = stringResource(R.string.running_status_title),
            color = palette.primaryText,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )

        Spacer(modifier = Modifier.width(8.dp))

        PrivilegeStatusBadge(channel = channel)

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTogglePage,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (currentPage == 0) Icons.Rounded.FormatListBulleted else Icons.Rounded.GridView,
                contentDescription = stringResource(R.string.running_status_switch_view),
                tint = palette.secondaryText,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun PrivilegeStatusBadge(channel: PrivilegeChannel) {
    val dotColor = when (channel) {
        PrivilegeChannel.SHIZUKU -> Color(0xFF4CAF50)
        PrivilegeChannel.ROOT -> Color(0xFF9C27B0)
        PrivilegeChannel.NONE -> Color(0xFFFF9800)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(dotColor.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(channel.labelRes),
            color = dotColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun DashboardOverviewView(
    snapshot: RunningStatusSnapshot,
    memPercent: Float,
    palette: RunningStatusPalette,
    listState: LazyListState,
    onListBounds: (Rect) -> Unit,
    onBoostClick: () -> Unit,
    onProcessClick: (RunningProcess) -> Unit,
    onMenuStart: (RunningProcess, Rect, Float) -> Unit,
    onMenuDrag: (Float) -> Unit,
    onMenuRelease: () -> Unit,
    onMenuCancel: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 上半部：CPU 处理器卡 + 运行内存 RAM 卡
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // CPU 处理器卡
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.subCardFill)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.running_status_cpu_title),
                    color = palette.secondaryText,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
                Text(
                    text = "${snapshot.totalCpuPercent.roundToInt()}%",
                    color = palette.primaryText,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                SparklineWaveGraph(
                    values = snapshot.cpuHistory,
                    lineColor = palette.accentBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp),
                )
            }

            // 运行内存 RAM 卡
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.subCardFill)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.running_status_ram_vertical),
                        color = palette.secondaryText,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                    )
                    Text(
                        text = "${memPercent.roundToInt()}",
                        color = palette.primaryText,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                ArcProgressGauge(
                    percent = memPercent,
                    trackColor = palette.trackBg,
                    onBoostClick = onBoostClick,
                    modifier = Modifier.size(50.dp),
                )
            }
        }

        // 下半部：高占用进程卡
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.subCardFill)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.running_status_high_usage),
                color = palette.primaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (snapshot.topHogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (snapshot.channel == PrivilegeChannel.NONE) {
                            stringResource(R.string.running_status_basic_hint)
                        } else {
                            stringResource(R.string.running_status_no_active_proc)
                        },
                        color = palette.secondaryText,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { onListBounds(it.boundsInRoot()) },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(snapshot.topHogs, key = { "${it.packageName}_${it.pid}" }) { proc ->
                        TopHogRow(
                            proc = proc,
                            memoryLabel = stringResource(
                                if (snapshot.memoryIsPss) {
                                    R.string.running_status_memory_pss
                                } else {
                                    R.string.running_status_memory_rss
                                },
                            ),
                            palette = palette,
                            onClick = { onProcessClick(proc) },
                            onMenuStart = onMenuStart,
                            onMenuDrag = onMenuDrag,
                            onMenuRelease = onMenuRelease,
                            onMenuCancel = onMenuCancel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SparklineWaveGraph(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val pts = if (values.size >= 2) values else listOf(0f, 0f)
        val w = size.width
        val h = size.height
        val maxVal = 100f
        val stepX = w / (pts.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        pts.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = h - ((v.coerceIn(0f, maxVal) / maxVal) * (h * 0.85f)) - h * 0.05f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.26f), lineColor.copy(alpha = 0.0f)),
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun ArcProgressGauge(
    percent: Float,
    trackColor: Color,
    onBoostClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progressColor = when {
        percent >= 85f -> Color(0xFFE57373)
        percent >= 70f -> Color(0xFFFFB74D)
        else -> Color(0xFF2196F3)
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.5.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = progressColor,
                startAngle = 140f,
                sweepAngle = 260f * (percent.coerceIn(0f, 100f) / 100f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        // 圆心闪电一键清理按钮（与图二一致）
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(0xFF2196F3).copy(alpha = 0.15f))
                .clickable(onClick = onBoostClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = stringResource(R.string.running_status_one_tap_clean),
                tint = Color(0xFF2196F3),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun TopHogRow(
    proc: RunningProcess,
    memoryLabel: String,
    palette: RunningStatusPalette,
    onClick: () -> Unit,
    onMenuStart: (RunningProcess, Rect, Float) -> Unit,
    onMenuDrag: (Float) -> Unit,
    onMenuRelease: () -> Unit,
    onMenuCancel: () -> Unit,
) {
    var rowBounds by remember { mutableStateOf<Rect?>(null) }
    val latestProc by rememberUpdatedState(proc)
    val latestOnClick by rememberUpdatedState(onClick)
    var dragPointerX by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .onGloballyPositioned { rowBounds = it.boundsInRoot() }
            .pointerInput(proc.packageName, proc.pid) {
                detectTapGestures(onTap = { latestOnClick() })
            }
            .pointerInput(proc.packageName, proc.pid) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val bounds = rowBounds ?: return@detectDragGesturesAfterLongPress
                        dragPointerX = bounds.left + offset.x
                        onMenuStart(latestProc, bounds, dragPointerX)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragPointerX += dragAmount.x
                        onMenuDrag(dragPointerX)
                    },
                    onDragEnd = { onMenuRelease() },
                    onDragCancel = { onMenuCancel() },
                )
            }
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProcessIcon(
            packageName = proc.packageName,
            hasAppIcon = proc.hasAppIcon,
            isSystem = proc.isSystem,
            tint = palette.secondaryText,
            size = 26.dp,
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = proc.name,
                color = palette.primaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = proc.state,
                color = palette.secondaryText,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = String.format("CPU %.1f%%", proc.cpuPercent),
                color = palette.secondaryText,
                fontSize = 10.sp,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(1.dp))
            val ramRatio = (proc.memoryMb / 1024f).coerceIn(0f, 1f)
            val ramBg = heatColor(ramRatio, palette.isDark)
            val ramText = if (proc.memoryMb >= 1024f) {
                String.format("%s %.1fG", memoryLabel, proc.memoryMb / 1024f)
            } else {
                String.format("%s %.0fM", memoryLabel, proc.memoryMb)
            }
            Text(
                text = ramText,
                color = if (ramRatio > 0.70f) palette.dangerRed else palette.primaryText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = if (ramBg != Color.Transparent) {
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(ramBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}

@Composable
private fun MiniTaskManagerView(
    snapshot: RunningStatusSnapshot,
    palette: RunningStatusPalette,
    listState: LazyListState,
    onListBounds: (Rect) -> Unit,
    onProcessClick: (RunningProcess) -> Unit,
    onMenuStart: (RunningProcess, Rect, Float) -> Unit,
    onMenuDrag: (Float) -> Unit,
    onMenuRelease: () -> Unit,
    onMenuCancel: () -> Unit,
) {
    val context = LocalContext.current
    val managerResources = LocalResources.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var selectedCategory by remember { mutableStateOf<ProcessCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }

    val configuredCol = RunningStatusPrefs.sortColumn(context)
    val configuredAsc = RunningStatusPrefs.sortAscending(context)
    var sortColumn by remember {
        mutableIntStateOf(
            if (configuredCol >= 0) configuredCol else RunningStatusPrefs.rememberedSortColumn,
        )
    }
    var sortAscending by remember {
        mutableStateOf(
            if (configuredCol >= 0) configuredAsc else RunningStatusPrefs.rememberedSortAscending,
        )
    }
    val showSystem = RunningStatusPrefs.showSystem(context)

    val expandedPackages = remember { mutableStateMapOf<String, Boolean>() }

    // 各类进程数（供底部 Tab 角标展示）
    val appCount = remember(snapshot.processes) {
        snapshot.processes.count { it.category == ProcessCategory.APP }
    }
    val bgCount = remember(snapshot.processes) {
        snapshot.processes.count { it.category == ProcessCategory.BACKGROUND }
    }
    val sysCount = remember(snapshot.processes) {
        snapshot.processes.count { it.category == ProcessCategory.SYSTEM }
    }

    // 过滤 → 包名聚合 → 排序
    val groups = remember(snapshot.processes, selectedCategory, showSystem, searchQuery, sortColumn, sortAscending) {
        val q = searchQuery.trim()
        val filtered = snapshot.processes.filter { proc ->
            val matchCategory = selectedCategory == null || proc.category == selectedCategory
            val matchSystem = showSystem || selectedCategory == ProcessCategory.SYSTEM || proc.category != ProcessCategory.SYSTEM
            val matchQuery = q.isEmpty() ||
                proc.name.contains(q, ignoreCase = true) ||
                proc.packageName.contains(q, ignoreCase = true)
            matchCategory && matchSystem && matchQuery
        }

        val byPkg = LinkedHashMap<String, MutableList<RunningProcess>>()
        for (p in filtered) {
            byPkg.getOrPut(p.packageName) { mutableListOf() }.add(p)
        }

        val aggregated = byPkg.map { (pkg, children) ->
            val sortedChildren = children.sortedByDescending { it.cpuPercent }
            val first = sortedChildren.first()
            val summary = if (sortedChildren.size == 1) {
                first
            } else {
                RunningProcess(
                    packageName = pkg,
                    name = first.name.substringBefore(" ("),
                    pid = -1,
                    state = managerResources.getString(R.string.running_status_proc_count, sortedChildren.size),
                    threads = sortedChildren.sumOf { it.threads },
                    cpuPercent = sortedChildren.sumOf { it.cpuPercent.toDouble() }.toFloat(),
                    memoryMb = sortedChildren.sumOf { it.memoryMb.toDouble() }.toFloat(),
                    isRecentTask = sortedChildren.any { it.isRecentTask },
                    isSystem = sortedChildren.all { it.isSystem },
                    isForeground = sortedChildren.any { it.isForeground },
                    uid = first.uid,
                    category = sortedChildren.minBy { it.category.ordinal }.category,
                    hasAppIcon = sortedChildren.any { it.hasAppIcon },
                    swapMb = sortedChildren.sumOf { it.swapMb.toDouble() }.toFloat(),
                    pssMb = sortedChildren.sumOf { it.pssMb.toDouble() }.toFloat(),
                )
            }
            ProcessGroup(pkg, summary, sortedChildren)
        }

        val baseComparator = compareBy<ProcessGroup> { it.summary.category.ordinal }
        val finalComparator = when (sortColumn) {
            RunningStatusPrefs.SORT_COLUMN_NAME ->
                if (sortAscending) baseComparator.thenBy { it.summary.name.lowercase() }
                else baseComparator.thenByDescending { it.summary.name.lowercase() }
            RunningStatusPrefs.SORT_COLUMN_CPU ->
                if (sortAscending) baseComparator.thenBy { it.summary.cpuPercent }
                else baseComparator.thenByDescending { it.summary.cpuPercent }
            RunningStatusPrefs.SORT_COLUMN_RAM ->
                if (sortAscending) baseComparator.thenBy { it.summary.memoryMb }
                else baseComparator.thenByDescending { it.summary.memoryMb }
            else -> baseComparator.thenByDescending { it.summary.memoryMb }
        }
        aggregated.sortedWith(finalComparator)
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val categoryTitle = selectedCategory?.let { stringResource(it.labelRes) }
        ?: stringResource(R.string.running_status_all)
    val sortArrow = if (sortAscending) "▲" else "▼"

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. 顶部表头行（严格按图三）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val onHeaderClick: (Int) -> Unit = { col ->
                if (sortColumn == col) {
                    sortAscending = !sortAscending
                } else {
                    sortColumn = col
                    sortAscending = (col == RunningStatusPrefs.SORT_COLUMN_NAME)
                }
                RunningStatusPrefs.rememberedSortColumn = sortColumn
                RunningStatusPrefs.rememberedSortAscending = sortAscending
            }

            Text(
                text = buildString {
                    append(stringResource(R.string.running_status_proc_name_dot))
                    append(categoryTitle)
                    if (sortColumn == RunningStatusPrefs.SORT_COLUMN_NAME) append(" $sortArrow")
                },
                color = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_NAME) palette.primaryText else palette.secondaryText,
                fontSize = 10.5.sp,
                fontWeight = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_NAME) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = { onHeaderClick(RunningStatusPrefs.SORT_COLUMN_NAME) }),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_CPU) "CPU% $sortArrow" else "CPU%",
                color = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_CPU) palette.primaryText else palette.secondaryText,
                fontSize = 10.5.sp,
                fontWeight = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_CPU) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .width(CpuColWidth)
                    .clickable(onClick = { onHeaderClick(RunningStatusPrefs.SORT_COLUMN_CPU) }),
            )

            Spacer(modifier = Modifier.width(TableColGap))

            Text(
                text = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_RAM) {
                    "${stringResource(if (snapshot.memoryIsPss) R.string.running_status_memory_pss else R.string.running_status_memory_rss)} $sortArrow"
                } else {
                    stringResource(
                        if (snapshot.memoryIsPss) {
                            R.string.running_status_memory_pss
                        } else {
                            R.string.running_status_memory_rss
                        },
                    )
                },
                color = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_RAM) palette.primaryText else palette.secondaryText,
                fontSize = 10.5.sp,
                fontWeight = if (sortColumn == RunningStatusPrefs.SORT_COLUMN_RAM) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .width(RamColWidth)
                    .clickable(onClick = { onHeaderClick(RunningStatusPrefs.SORT_COLUMN_RAM) }),
            )
        }

        // 2. 分组数小标题（如图三的 "应用 35"）
        Text(
            text = "$categoryTitle ${groups.size}",
            color = palette.secondaryText,
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
        )

        // 3. 进程列表
        if (groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (snapshot.channel == PrivilegeChannel.NONE) {
                        stringResource(R.string.running_status_basic_full_hint)
                    } else {
                        stringResource(R.string.running_status_no_matching_proc)
                    },
                    color = palette.secondaryText,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { onListBounds(it.boundsInRoot()) },
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                groups.forEach { group ->
                    val isExpanded = expandedPackages[group.packageName] == true
                    val hasChildren = group.children.size > 1
                    item(key = "group_${group.packageName}") {
                        ProcessTableRow(
                            proc = group.summary,
                            hasChildren = hasChildren,
                            isExpanded = isExpanded,
                            isChild = false,
                            palette = palette,
                            onClick = {
                                if (hasChildren) {
                                    expandedPackages[group.packageName] = !isExpanded
                                } else {
                                    onProcessClick(group.summary)
                                }
                            },
                            onMenuStart = onMenuStart,
                            onMenuDrag = onMenuDrag,
                            onMenuRelease = onMenuRelease,
                            onMenuCancel = onMenuCancel,
                        )
                    }
                    if (hasChildren && isExpanded) {
                        items(group.children, key = { "child_${it.packageName}_${it.pid}" }) { child ->
                            ProcessTableRow(
                                proc = child,
                                hasChildren = false,
                                isExpanded = false,
                                isChild = true,
                                palette = palette,
                                onClick = { onProcessClick(child) },
                                onMenuStart = onMenuStart,
                                onMenuDrag = onMenuDrag,
                                onMenuRelease = onMenuRelease,
                                onMenuCancel = onMenuCancel,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. 最底部：分类 Tab + 搜索图标 / 展开搜索胶囊（严格按图三）
        if (isSearchExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(palette.searchBg)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.running_status_search_hint),
                            color = palette.secondaryText,
                            fontSize = 11.5.sp,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { if (isSearchExpanded) searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.primaryText, fontSize = 11.5.sp),
                        cursorBrush = SolidColor(palette.accentBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.running_status_clear),
                        tint = palette.secondaryText,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { searchQuery = "" },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(R.string.running_status_collapse),
                    color = palette.accentBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable {
                        keyboard?.hide()
                        isSearchExpanded = false
                        searchQuery = ""
                    },
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryTabChip(
                    label = stringResource(R.string.running_status_all),
                    selected = selectedCategory == null,
                    palette = palette,
                    onClick = { selectedCategory = null },
                )
                Spacer(modifier = Modifier.width(4.dp))
                CategoryTabChip(
                    label = stringResource(R.string.running_status_cat_app_count, appCount),
                    selected = selectedCategory == ProcessCategory.APP,
                    palette = palette,
                    onClick = { selectedCategory = ProcessCategory.APP },
                )
                Spacer(modifier = Modifier.width(4.dp))
                CategoryTabChip(
                    label = stringResource(R.string.running_status_cat_bg_count, bgCount),
                    selected = selectedCategory == ProcessCategory.BACKGROUND,
                    palette = palette,
                    onClick = { selectedCategory = ProcessCategory.BACKGROUND },
                )
                Spacer(modifier = Modifier.width(4.dp))
                CategoryTabChip(
                    label = if (showSystem) {
                        stringResource(R.string.running_status_cat_sys_count, sysCount)
                    } else {
                        stringResource(R.string.running_status_category_system)
                    },
                    selected = selectedCategory == ProcessCategory.SYSTEM,
                    palette = palette,
                    onClick = { selectedCategory = ProcessCategory.SYSTEM },
                )

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { isSearchExpanded = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.running_status_search_cd),
                        tint = palette.secondaryText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTabChip(
    label: String,
    selected: Boolean,
    palette: RunningStatusPalette,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = if (selected) palette.accentBlue else palette.secondaryText,
        fontSize = 10.5.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.chipSelectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
private fun ProcessTableRow(
    proc: RunningProcess,
    hasChildren: Boolean,
    isExpanded: Boolean,
    isChild: Boolean,
    palette: RunningStatusPalette,
    onClick: () -> Unit,
    onMenuStart: (RunningProcess, Rect, Float) -> Unit,
    onMenuDrag: (Float) -> Unit,
    onMenuRelease: () -> Unit,
    onMenuCancel: () -> Unit,
) {
    var rowBounds by remember { mutableStateOf<Rect?>(null) }
    val latestProc by rememberUpdatedState(proc)
    val latestOnClick by rememberUpdatedState(onClick)
    var dragPointerX by remember { mutableFloatStateOf(0f) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        animationSpec = tween(180),
        label = "groupArrow",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .onGloballyPositioned { rowBounds = it.boundsInRoot() }
            .pointerInput(proc.packageName, proc.pid, hasChildren) {
                detectTapGestures(onTap = { latestOnClick() })
            }
            .pointerInput(proc.packageName, proc.pid) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val bounds = rowBounds ?: return@detectDragGesturesAfterLongPress
                        dragPointerX = bounds.left + offset.x
                        onMenuStart(latestProc, bounds, dragPointerX)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragPointerX += dragAmount.x
                        onMenuDrag(dragPointerX)
                    },
                    onDragEnd = { onMenuRelease() },
                    onDragCancel = { onMenuCancel() },
                )
            }
            .padding(
                start = if (isChild) 20.dp else 4.dp,
                end = 4.dp,
                top = 3.dp,
                bottom = 3.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isChild) {
            ProcessIcon(
                packageName = proc.packageName,
                hasAppIcon = proc.hasAppIcon,
                isSystem = proc.isSystem,
                tint = palette.secondaryText,
                size = 20.dp,
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = proc.name,
                color = palette.primaryText,
                fontSize = if (isChild) 10.5.sp else 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (hasChildren) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.running_status_expand_cd),
                    tint = palette.secondaryText,
                    modifier = Modifier
                        .size(14.dp)
                        .rotate(arrowRotation),
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        // CPU 热力格
        val cpuRatio = (proc.cpuPercent / 100f).coerceIn(0f, 1f)
        HeatCell(
            text = String.format("%.1f%%", proc.cpuPercent),
            ratio = cpuRatio,
            width = CpuColWidth,
            palette = palette,
        )

        Spacer(modifier = Modifier.width(TableColGap))

        // 内存热力格（归一化上限 512MB）
        val ramRatio = (proc.memoryMb / 512f).coerceIn(0f, 1f)
        val ramText = if (proc.memoryMb >= 1024f) {
            String.format("%.1fG", proc.memoryMb / 1024f)
        } else {
            String.format("%.0fM", proc.memoryMb)
        }
        HeatCell(
            text = ramText,
            ratio = ramRatio,
            width = RamColWidth,
            palette = palette,
        )
    }
}

@Composable
private fun HeatCell(
    text: String,
    ratio: Float,
    width: Dp,
    palette: RunningStatusPalette,
) {
    val bg = heatColor(ratio, palette.isDark)
    Box(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            text = text,
            color = if (ratio > 0.70f) palette.dangerRed else palette.primaryText,
            fontSize = 11.sp,
            fontWeight = if (bg != Color.Transparent) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

private fun heatColor(ratio: Float, isDark: Boolean): Color = when {
    ratio <= 0.35f -> Color.Transparent
    ratio <= 0.70f -> Color(0xFF2196F3).copy(alpha = if (isDark) 0.22f else 0.14f)
    else -> Color(0xFFE57373).copy(alpha = 0.22f)
}

@Composable
private fun ProcessIcon(
    packageName: String,
    hasAppIcon: Boolean,
    isSystem: Boolean,
    tint: Color,
    size: Dp,
) {
    val context = LocalContext.current
    var bitmap by remember(packageName, hasAppIcon) {
        mutableStateOf<ImageBitmap?>(if (hasAppIcon) PickerAppIconBitmap.peek(packageName) else null)
    }
    LaunchedEffect(packageName, hasAppIcon) {
        if (hasAppIcon && bitmap == null) {
            bitmap = PickerAppIconBitmap.load(context, packageName)
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(5.dp)),
        )
    } else {
        Icon(
            imageVector = if (isSystem) Icons.Rounded.Terminal else Icons.Rounded.Apps,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun RunningStatusUpwardActionMenu(
    containerBounds: Rect,
    rowBounds: Rect,
    selectedIndex: Int,
    palette: RunningStatusPalette,
) {
    val density = LocalDensity.current
    val menuHeightPx = with(density) { ActionMenuHeight.toPx() }
    val gapPx = with(density) { ActionMenuGap.toPx() }
    val minTopPx = with(density) { 4.dp.toPx() }
    val maxTopPx = (containerBounds.height - menuHeightPx - minTopPx).coerceAtLeast(minTopPx)

    val desiredTop = (rowBounds.top - containerBounds.top) - menuHeightPx - gapPx
    val clampedTop = desiredTop.coerceIn(minTopPx, maxTopPx).roundToInt()

    val items = listOf(
        Triple(Icons.Rounded.Fullscreen, stringResource(R.string.running_status_click_fullscreen), false),
        Triple(Icons.Rounded.OpenInNew, stringResource(R.string.running_status_click_window), false),
        Triple(Icons.Rounded.Info, stringResource(R.string.running_status_click_detail), false),
        Triple(Icons.Rounded.Close, stringResource(R.string.running_status_click_stop), true),
    )

    Row(
        modifier = Modifier
            .offset { IntOffset(0, clampedTop) }
            .fillMaxWidth()
            .widthIn(min = 220.dp)
            .height(ActionMenuHeight)
            .shadow(8.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(palette.menuBg)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { idx, (icon, label, isDanger) ->
            val selected = idx == selectedIndex
            val itemColor = when {
                isDanger -> palette.dangerRed
                selected -> palette.accentBlue
                else -> palette.primaryText
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            selected && isDanger -> palette.dangerRed.copy(alpha = 0.14f)
                            selected -> palette.menuHighlightBg
                            else -> Color.Transparent
                        },
                    ),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = itemColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = label,
                    color = itemColor,
                    fontSize = 11.sp,
                    fontWeight = if (selected || isDanger) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
