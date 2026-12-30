package com.slideindex.app.ui.miuix

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.scrollableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRowDefaults
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.glass.glassShadow
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollHorizontal
import kotlin.math.roundToInt

/**
 * 连续玻璃滑槽 + 可横向滚动 + 选中项自动居中（移植自 c001apk-main 的 `MiuixTabs.kt` `Os4TabRow`）。
 *
 * 外层统一挂玻璃轨道（`GlassSegmentedTabRowDefaults.material()` / `stroke()` / `GlassShadows.Float`），
 * 内层透明化复用原生 `GlassSegmentedTabRow` 的弹性滑块与文字动画，并处理溢出横滑与轻点切页的手势交接。
 */
@Composable
fun MiuixGlassCapsuleTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop? = null,
    withContour: Boolean = false,
    selectedContentColor: Color = MiuixTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val selected = selectedIndex.coerceIn(tabs.indices)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val measurer = rememberTextMeasurer()
    val selectedStyle = MiuixTheme.textStyles.subtitle
    val normalStyle = MiuixTheme.textStyles.body2
    val labelSize = remember(tabs, measurer, selectedStyle, normalStyle) {
        tabs.flatMap { label ->
            listOf(
                measurer.measure(AnnotatedString(label), selectedStyle, maxLines = 1, softWrap = false).size,
                measurer.measure(AnnotatedString(label), normalStyle, maxLines = 1, softWrap = false).size,
            )
        }.let { sizes -> sizes.maxOf { it.width } to sizes.maxOf { it.height } }
    }
    val trackInset = with(density) { GlassSegmentedTabRowDefaults.TrackPadding.roundToPx() }
    val gap = with(density) { GlassSegmentedTabRowDefaults.TabGap.roundToPx() }
    val labelPadding = with(density) { GlassSegmentedTabRowDefaults.TabPaddingHorizontal.roundToPx() }
    val minLabelPadding = with(density) { 8.dp.roundToPx() }
    val naturalWidth = (labelSize.first + labelPadding * 2) * tabs.size + gap * (tabs.size - 1) + trackInset * 2
    val minNaturalWidth = (labelSize.first + minLabelPadding * 2) * tabs.size + gap * (tabs.size - 1) + trackInset * 2
    val height = with(density) {
        maxOf(GlassSegmentedTabRowDefaults.Height.roundToPx(), labelSize.second + trackInset * 2).toDp()
    }
    val shape = GlassSegmentedTabRowDefaults.shape(height)
    val trackBase = if (withContour) MiuixTheme.colorScheme.surfaceContainer else MiuixTheme.colorScheme.surface
    val indicator = GlassSegmentedTabRowDefaults.indicatorColor().compositeOver(trackBase.copy(alpha = 1f))
    val surface = if (backdrop != null) {
        Modifier.glass(
            backdrop = backdrop,
            shape = shape,
            material = GlassSegmentedTabRowDefaults.material(),
            stroke = GlassSegmentedTabRowDefaults.stroke(),
            shading = false,
        )
    } else {
        Modifier.background(trackBase, shape)
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        val viewport = if (constraints.hasBoundedWidth) constraints.maxWidth else naturalWidth
        val contentWidth = if (minNaturalWidth <= viewport) viewport else naturalWidth
        val slotWidth = (contentWidth - trackInset * 2 - gap * (tabs.size - 1)).toFloat() / tabs.size
        fun targetScroll(index: Int): Int =
            (trackInset + index * (slotWidth + gap) + slotWidth / 2 - viewport / 2f)
                .roundToInt().coerceIn(0, contentWidth - viewport)
        val scroll = rememberTabRowScroll(selected, targetScroll(selected))
        val select: (Int) -> Unit = { index ->
            if (index == selected) scroll.reveal(targetScroll(index))
            onSelect(index)
        }
        val currentOnTap by rememberUpdatedState(select)
        val viewportWidth = with(density) { viewport.toDp() }
        val contentWidthDp = with(density) { contentWidth.toDp() }
        Box(
            Modifier
                .width(viewportWidth)
                .height(height)
                .glassShadow(shape, GlassShadows.Float)
                .clip(shape)
                .then(surface)
                .then(scroll.modifier),
        ) {
            GlassSegmentedTabRow(
                tabs = tabs,
                selectedIndex = selected,
                onSelect = select,
                backdrop = rememberLayerBackdrop(),
                modifier = Modifier.width(contentWidthDp),
                height = height,
                surfaceAlpha = 0f,
                trackColor = Color.Transparent,
                material = null,
                stroke = null,
                shadow = null,
                indicatorColor = indicator,
                selectedContentColor = selectedContentColor,
                contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            if (contentWidth > viewport) {
                // 轨道溢出时拦截触摸并在按下时记录命中项，横滑由外层滚动接管，确认点击再切页。
                Box(
                    Modifier
                        .matchParentSize()
                        .pointerInput(tabs, slotWidth, trackInset, gap, layoutDirection) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val x = if (layoutDirection == LayoutDirection.Rtl) {
                                    size.width - down.position.x
                                } else {
                                    down.position.x
                                }
                                val index = ((x - trackInset + gap / 2f) / (slotWidth + gap))
                                    .toInt().coerceIn(tabs.indices)
                                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                                up.consume()
                                currentOnTap(index)
                            }
                        },
                )
            }
        }
    }
}

private class TabRowScroll(
    private val state: ScrollState,
    private val scope: CoroutineScope,
) {
    private var positioningJob: Job? = null
    private var destination: Int? = null
    private var settlingJob: Job? = null
    private var isPointerDown = false

    private val gestures = object : ScrollableState by state {
        override val isScrollInProgress: Boolean
            get() = state.isScrollInProgress && !isPointerDown

        override suspend fun scroll(
            scrollPriority: MutatePriority,
            block: suspend ScrollScope.() -> Unit,
        ) {
            if (scrollPriority != MutatePriority.Default) {
                state.scroll(scrollPriority, block)
                return
            }
            coroutineScope {
                val currentJob = coroutineContext.job
                settlingJob = currentJob
                try {
                    state.scroll(scrollPriority, block)
                } finally {
                    if (settlingJob === currentJob) settlingJob = null
                }
            }
        }
    }

    val modifier: Modifier = Modifier
        .nestedScroll(TabRowScrollBoundary)
        .overScrollHorizontal()
        .pointerInput(this) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                isPointerDown = true
                try {
                    settlingJob?.cancel()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                } finally {
                    isPointerDown = false
                }
            }
        }
        .scrollableArea(gestures, Orientation.Horizontal, overscrollEffect = null)
        .horizontalScroll(state, enabled = false, overscrollEffect = null)

    fun reveal(target: Int) {
        val isInitial = destination == null
        if (positioningJob?.isActive == true && destination == target) return
        destination = target
        positioningJob?.cancel()
        if (state.value == target) return
        positioningJob = scope.launch {
            if (isInitial) state.scrollTo(target) else state.animateScrollTo(target)
        }
    }
}

private object TabRowScrollBoundary : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        // 与 miuix Overscroll.kt 一致：仅 UserInput 消费剩余位移，SideEffect 返回 Zero。
        return if (source == NestedScrollSource.UserInput) Offset(available.x, 0f) else Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        return Velocity(available.x, 0f)
    }
}

@Composable
private fun rememberTabRowScroll(selectedIndex: Int, target: Int): TabRowScroll {
    val state = rememberScrollState()
    val scope = rememberCoroutineScope()
    val scroll = remember(state, scope) { TabRowScroll(state, scope) }
    LaunchedEffect(scroll, selectedIndex, target) { scroll.reveal(target) }
    return scroll
}
