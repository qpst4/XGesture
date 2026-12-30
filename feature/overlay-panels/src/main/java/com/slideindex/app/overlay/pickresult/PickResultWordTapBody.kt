package com.slideindex.app.overlay.pickresult

import com.slideindex.app.ui.theme.LocalAppDarkTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.slideindex.app.overlay.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import android.view.HapticFeedbackConstants
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Shorter than system long-press for quicker word-split feedback. */
private const val WORD_SPLIT_LONG_PRESS_MS = 280L

/** 空格 chip 视觉宽度（略宽于真实空格，避免占满词间距）。 */
private val WORD_WHITESPACE_VISUAL_WIDTH = 14.dp
private val WORD_WHITESPACE_FULL_WIDTH = 16.dp
private val WORD_WHITESPACE_TAB_WIDTH = 22.dp

/** 空格 chip 左右 invisible 触控扩展，不改变 FlowRow 占位。 */
private val WORD_WHITESPACE_HIT_EXPAND = 8.dp

/** FlowRow 分组 token 数，避免单块过大影响测量。 */
private const val WORD_TAP_ROW_CHUNK_SIZE = 40
/** 不分词模式一屏内通常有几百个字符；分块太大性能差、太小会每 40 字强制换行。 */
private const val WORD_TAP_CHIP_FREE_ROW_CHUNK_SIZE = 240



/** 划选时接近上下边缘触发自动滚动的区域。 */
private val WORD_DRAG_EDGE_ZONE = 36.dp

/** 划选边缘自动滚动每步距离。 */
private val WORD_DRAG_EDGE_SCROLL_STEP = 12.dp

private data class WordTapChunk(
    val startIndex: Int,
    val tokens: List<String>,
)

private data class WordTapLine(
    val startIndex: Int,
    val endIndex: Int,
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
)

private fun buildWordTapLines(
    chipBounds: Array<Rect?>,
    tokenCount: Int,
    rtl: Boolean,
): List<WordTapLine> {
    val lines = mutableListOf<WordTapLine>()
    var lineStart = -1
    var lineEnd = -1
    var lineTop = Float.MAX_VALUE
    var lineBottom = Float.MIN_VALUE
    var lineLeft = Float.MAX_VALUE
    var lineRight = Float.MIN_VALUE

    for (i in 0 until tokenCount) {
        val rect = chipBounds.getOrNull(i) ?: continue
        if (lineStart == -1) {
            lineStart = i
            lineEnd = i
            lineTop = rect.top
            lineBottom = rect.bottom
            lineLeft = rect.left
            lineRight = rect.right
        } else {
            val prevRect = chipBounds[lineEnd] ?: continue
            // RTL 下词块从右往左排，回卷（换行）表现为 left 变大而不是变小。
            val wrapped = if (rtl) rect.left > prevRect.left else rect.left < prevRect.left
            val isNewLine = wrapped || rect.top >= prevRect.bottom - 2f
            if (isNewLine) {
                lines.add(
                    WordTapLine(
                        startIndex = lineStart,
                        endIndex = lineEnd,
                        top = lineTop,
                        bottom = lineBottom,
                        left = lineLeft,
                        right = lineRight,
                    ),
                )
                lineStart = i
                lineEnd = i
                lineTop = rect.top
                lineBottom = rect.bottom
                lineLeft = rect.left
                lineRight = rect.right
            } else {
                lineEnd = i
                lineTop = min(lineTop, rect.top)
                lineBottom = max(lineBottom, rect.bottom)
                lineLeft = min(lineLeft, rect.left)
                lineRight = max(lineRight, rect.right)
            }
        }
    }
    if (lineStart != -1) {
        lines.add(
            WordTapLine(
                startIndex = lineStart,
                endIndex = lineEnd,
                top = lineTop,
                bottom = lineBottom,
                left = lineLeft,
                right = lineRight,
            ),
        )
    }
    return lines
}

private data class WordTapScrollMetrics(
    val scrollFraction: Float,
    val thumbFraction: Float,
    val scrollable: Boolean,
)

/**
 * 懒加载列表的滚动几何：已量过的块用实测高度，没量过的用可见块的平均高度补。
 *
 * 为什么需要估算：改成懒加载后 Compose 不再测量整段文本，拿不到精确的内容总高；
 * 但滚动条必须能显示"当前在哪、总共有多少"。随着用户往下滚，实测块越来越多，估算会逐渐收敛。
 */
private class WordTapScrollGeometry(
    /** 每块在内容坐标系里的起始 y（px）；长度 = 块数 + 1，最后一项是内容总高。 */
    val itemStarts: FloatArray,
) {
    val totalHeight: Float get() = itemStarts.lastOrNull() ?: 0f

    fun indexAtOffset(offsetPx: Float): Int {
        if (itemStarts.size < 2) return 0
        var low = 0
        var high = itemStarts.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (itemStarts[mid] <= offsetPx) low = mid else high = mid - 1
        }
        return low.coerceIn(0, itemStarts.size - 2)
    }
}

private fun buildWordTapScrollGeometry(
    listState: LazyListState,
    chunkHeights: FloatArray,
    viewportHeightPx: Float,
    spacingPx: Float,
): WordTapScrollGeometry? {
    val count = chunkHeights.size
    if (count <= 0 || viewportHeightPx <= 0f) return null

    var knownSum = 0f
    var knownCount = 0
    for (height in chunkHeights) {
        if (height > 0f) {
            knownSum += height
            knownCount++
        }
    }
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val fallbackHeight = if (visibleItems.isNotEmpty()) {
        visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
    } else {
        viewportHeightPx / 3f
    }
    val estimatedHeight = if (knownCount > 0) knownSum / knownCount else fallbackHeight

    val starts = FloatArray(count + 1)
    var offset = 0f
    for (index in 0 until count) {
        starts[index] = offset
        val height = chunkHeights[index]
        offset += (if (height > 0f) height else estimatedHeight) + spacingPx
    }
    starts[count] = (offset - spacingPx).coerceAtLeast(0f)
    return WordTapScrollGeometry(starts)
}

private fun computeWordTapScrollMetrics(
    listState: LazyListState,
    geometry: WordTapScrollGeometry?,
    viewportHeightPx: Float,
): WordTapScrollMetrics {
    if (geometry == null || viewportHeightPx <= 0f || geometry.totalHeight <= viewportHeightPx) {
        return WordTapScrollMetrics(scrollFraction = 0f, thumbFraction = 1f, scrollable = false)
    }

    val totalHeight = geometry.totalHeight
    val firstIndex = listState.firstVisibleItemIndex.coerceIn(0, geometry.itemStarts.size - 2)
    val offsetPx = listState.firstVisibleItemScrollOffset.toFloat()
    val scrollFraction = ((geometry.itemStarts[firstIndex] + offsetPx) / totalHeight).coerceIn(0f, 1f)
    val thumbFraction = (viewportHeightPx / totalHeight).coerceIn(0.08f, 1f)
    return WordTapScrollMetrics(
        scrollFraction = scrollFraction,
        thumbFraction = thumbFraction,
        scrollable = true,
    )
}

private suspend fun scrollWordTapToFraction(
    listState: LazyListState,
    chunkHeights: FloatArray,
    spacingPx: Float,
    viewportHeightPx: Float,
    fraction: Float,
) {
    val geometry = buildWordTapScrollGeometry(
        listState = listState,
        chunkHeights = chunkHeights,
        viewportHeightPx = viewportHeightPx,
        spacingPx = spacingPx,
    ) ?: return
    if (geometry.totalHeight <= 0f) return
    val target = fraction.coerceIn(0f, 1f) * geometry.totalHeight
    val index = geometry.indexAtOffset(target)
    val itemOffset = (target - geometry.itemStarts[index]).roundToInt().coerceAtLeast(0)
    listState.scrollToItem(index, itemOffset)
}



@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PickResultWordTapBody(
    wordTokens: List<String>,
    selectedWordIndices: Set<Int>,
    onSelectionChange: (Set<Int>) -> Unit,
    onWordLongPress: (Int) -> Unit,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    textSizeSp: Float = 15f,
    fillAvailableHeight: Boolean = false,
    hapticEnabled: Boolean = true,
    onScrollableChange: ((Boolean) -> Unit)? = null,
    chipFree: Boolean = false,
    morphGeometry: SelectMorphGeometry? = null,
    morphProgress: () -> Float = { 1f },
    morphEnabled: Boolean = false,
) {
    val view = LocalView.current
    val bodyTextSize = textSizeSp.sp
    val delimiterTextSize = (textSizeSp * 13f / 15f).sp
    val bodyLineHeight = (textSizeSp * 20f / 15f).sp
    val chunkSize = if (chipFree) WORD_TAP_CHIP_FREE_ROW_CHUNK_SIZE else WORD_TAP_ROW_CHUNK_SIZE
    val chunks = remember(wordTokens, chunkSize) {
        wordTokens.chunked(chunkSize).mapIndexed { chunkIndex, tokens ->
            WordTapChunk(
                startIndex = chunkIndex * chunkSize,
                tokens = tokens,
            )
        }
    }
    // 内容级 RTL：阿拉伯语/希伯来语要按右到左排词块，否则读者看到的是倒序（issue #54）。
    val rtlText = remember(wordTokens) { PickResultTextDirection.isRtl(wordTokens) }
    val chipBounds = remember(wordTokens) { arrayOfNulls<Rect>(wordTokens.size) }
    var containerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var gestureCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val density = LocalDensity.current
    val edgeZonePx = with(density) { WORD_DRAG_EDGE_ZONE.toPx() }
    val edgeScrollStepPx = with(density) { WORD_DRAG_EDGE_SCROLL_STEP.toPx() }
    val gestureScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    /** 每块实测高度（px，0 = 还没量到）；只给滚动条估总高用，不参与组合、不在布局期写状态。 */
    val chunkHeights = remember(chunks) { FloatArray(chunks.size) }
    val chunkSpacing = if (chipFree) 0.dp else 4.dp
    val chunkSpacingPx = with(density) { chunkSpacing.toPx() }
    val scrollable by remember {
        derivedStateOf {
            listState.canScrollForward || listState.canScrollBackward
        }
    }
    val currentOnScrollableChange by rememberUpdatedState(onScrollableChange)
    LaunchedEffect(scrollable) {
        currentOnScrollableChange?.invoke(scrollable)
    }
    val currentSelectedIndices by rememberUpdatedState(selectedWordIndices)
    val currentOnWordLongPress by rememberUpdatedState(onWordLongPress)

    fun recordChipBounds(index: Int, coordinates: LayoutCoordinates) {
        if (wordTokens.getOrNull(index) == "\n") return
        val box = containerCoordinates ?: return
        if (!box.isAttached || !coordinates.isAttached) return
        val topLeft = box.localPositionOf(coordinates, Offset.Zero)
        val bottomRight = box.localPositionOf(
            coordinates,
            Offset(
                coordinates.size.width.toFloat(),
                coordinates.size.height.toFloat(),
            ),
        )
        chipBounds[index] = run {
            var rect = Rect(topLeft, bottomRight)
            val token = wordTokens.getOrNull(index)
            if (token != null && PickResultWordTokenizer.isWhitespaceToken(token) && token != "\n") {
                val inflatePx = with(density) { WORD_WHITESPACE_HIT_EXPAND.toPx() }
                rect = Rect(
                    left = rect.left - inflatePx,
                    top = rect.top,
                    right = rect.right + inflatePx,
                    bottom = rect.bottom,
                )
            }
            rect
        }
    }

    fun pointerInGestureSpace(pointerInContainer: Offset): Offset? {
        val container = containerCoordinates ?: return null
        val gesture = gestureCoordinates ?: return null
        if (!container.isAttached || !gesture.isAttached) return null
        return gesture.localPositionOf(container, pointerInContainer)
    }

    fun indexAt(pointerInGesture: Offset, allowLineProjection: Boolean = false): Int? {
        val box = containerCoordinates ?: return null
        val gesture = gestureCoordinates ?: return null
        if (!box.isAttached || !gesture.isAttached) return null
        val pointerInBox = box.localPositionOf(gesture, pointerInGesture)
        var bestIndex: Int? = null
        var bestArea = Float.MAX_VALUE
        for (index in wordTokens.indices) {
            val rect = chipBounds[index] ?: continue
            if (!rect.contains(pointerInBox)) continue
            val area = rect.width * rect.height
            if (area < bestArea) {
                bestArea = area
                bestIndex = index
            }
        }
        if (bestIndex != null || !allowLineProjection) return bestIndex

        val lines = buildWordTapLines(chipBounds, wordTokens.size, rtlText)
        if (lines.isEmpty()) return null

        if (pointerInBox.y < lines.first().top) {
            return lines.first().startIndex
        }
        if (pointerInBox.y > lines.last().bottom) {
            return lines.last().endIndex
        }

        val targetLine = if (lines.size == 1) {
            lines.first()
        } else {
            var matched: WordTapLine? = null
            for (i in lines.indices) {
                val line = lines[i]
                val prevBottom = if (i > 0) lines[i - 1].bottom else line.top
                val nextTop = if (i < lines.lastIndex) lines[i + 1].top else line.bottom
                val topBoundary = (line.top + prevBottom) / 2f
                val bottomBoundary = (line.bottom + nextTop) / 2f
                if (pointerInBox.y in topBoundary..bottomBoundary) {
                    matched = line
                    break
                }
            }
            matched ?: lines.minByOrNull { line ->
                when {
                    pointerInBox.y < line.top -> line.top - pointerInBox.y
                    pointerInBox.y > line.bottom -> pointerInBox.y - line.bottom
                    else -> 0f
                }
            } ?: lines.last()
        }

        // RTL 下行的左右两侧与 token 顺序相反：右边是行首，左边是行尾。
        if (pointerInBox.x >= targetLine.right) {
            return if (rtlText) targetLine.startIndex else targetLine.endIndex
        }
        if (pointerInBox.x <= targetLine.left) {
            return if (rtlText) targetLine.endIndex else targetLine.startIndex
        }

        var closestIndex = targetLine.startIndex
        var minDistance = Float.MAX_VALUE
        for (idx in targetLine.startIndex..targetLine.endIndex) {
            val rect = chipBounds[idx] ?: continue
            val dist = when {
                pointerInBox.x < rect.left -> rect.left - pointerInBox.x
                pointerInBox.x > rect.right -> pointerInBox.x - rect.right
                else -> 0f
            }
            if (dist < minDistance) {
                minDistance = dist
                closestIndex = idx
            }
        }
        return closestIndex
    }

    fun indexAtInContainer(pointerInContainer: Offset, allowLineProjection: Boolean = false): Int? {
        val pointerInGesture = pointerInGestureSpace(pointerInContainer) ?: return null
        return indexAt(pointerInGesture, allowLineProjection)
    }

    fun wordTapRange(anchor: Int, current: Int): IntRange {
        val start = min(anchor, current)
        val end = max(anchor, current)
        return start..end
    }

    /** 把区间并/差到已有选中集上：只做一次拷贝，不再先造一个几千元素的区间 Set。 */
    fun applyWordTapRange(baseline: Set<Int>, range: IntRange, add: Boolean): Set<Int> {
        val result = LinkedHashSet<Int>(
            if (add) baseline.size + (range.last - range.first + 1) else baseline.size,
        )
        if (add) {
            result.addAll(baseline)
            for (index in range) {
                result.add(index)
            }
        } else {
            for (index in baseline) {
                if (index < range.first || index > range.last) {
                    result.add(index)
                }
            }
        }
        return result
    }

    Box(
        modifier = modifier.then(
            if (fillAvailableHeight) {
                Modifier.fillMaxHeight()
            } else {
                Modifier.heightIn(max = maxHeight)
            },
        )
            .onGloballyPositioned {
                containerCoordinates = it
                viewportHeightPx = it.size.height.toFloat()
            }
            .pointerInput(wordTokens, touchSlop) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    val startIndex = indexAtInContainer(down.position, allowLineProjection = false) ?: return@awaitEachGesture

                    val baseline = currentSelectedIndices
                    val selecting = startIndex !in baseline
                    val firstIndexAtDown = listState.firstVisibleItemIndex
                    val firstOffsetAtDown = listState.firstVisibleItemScrollOffset
                    var accumulated = Offset.Zero
                    var wordDragArmed = false
                    var longPressTriggered = false
                    var scrollGestureStarted = false
                    var lastRangeIndex = startIndex
                    // 已经提交过的选区末端：MOVE 事件远多于"跨过词块"的次数，
                    // 每个事件都重建几千元素的选中集会把主线程塞满，所以只在跨块时提交。
                    var appliedRangeIndex = -1

                    val longPressJob = gestureScope.launch {
                        delay(WORD_SPLIT_LONG_PRESS_MS)
                        if (!wordDragArmed && !scrollGestureStarted &&
                            accumulated.getDistance() < touchSlop
                        ) {
                            longPressTriggered = true
                            currentOnWordLongPress(startIndex)
                        }
                    }

                    var lastPointerPosition = down.position
                    var autoScrollJob: kotlinx.coroutines.Job? = null

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break

                            if (listState.firstVisibleItemIndex != firstIndexAtDown ||
                                listState.firstVisibleItemScrollOffset != firstOffsetAtDown
                            ) {
                                scrollGestureStarted = true
                                longPressJob.cancel()
                            }

                            val delta = change.positionChange()
                            accumulated += delta

                            if (!wordDragArmed && !longPressTriggered) {
                                val isClearlyVerticalScroll =
                                    abs(accumulated.y) > abs(accumulated.x) * 1.5f &&
                                        abs(accumulated.y) > touchSlop
                                val isHorizontalOrDiagonalSelect =
                                    abs(accumulated.x) > touchSlop * 0.7f &&
                                        abs(accumulated.x) >= abs(accumulated.y) * 0.5f
                                when {
                                    isHorizontalOrDiagonalSelect -> {
                                        wordDragArmed = true
                                        longPressJob.cancel()
                                    }
                                    isClearlyVerticalScroll -> {
                                        scrollGestureStarted = true
                                        longPressJob.cancel()
                                        return@awaitEachGesture
                                    }
                                }
                            }

                            if (wordDragArmed) {
                                lastPointerPosition = change.position
                                val currentIndex =
                                    indexAtInContainer(change.position, allowLineProjection = true) ?: lastRangeIndex
                                if (currentIndex != appliedRangeIndex) {
                                    val movedToNewChip = currentIndex != lastRangeIndex
                                    lastRangeIndex = currentIndex
                                    appliedRangeIndex = currentIndex
                                    if (movedToNewChip && hapticEnabled) {
                                        view.performHapticFeedback(
                                            HapticFeedbackConstants.CLOCK_TICK,
                                            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                                        )
                                    }
                                    onSelectionChange(
                                        applyWordTapRange(
                                            baseline = baseline,
                                            range = wordTapRange(startIndex, currentIndex),
                                            add = selecting,
                                        ),
                                    )
                                }
                                change.consume()

                                if (autoScrollJob == null) {
                                    autoScrollJob = gestureScope.launch {
                                        while (isActive) {
                                            val currentY = lastPointerPosition.y
                                            if (viewportHeightPx > 0f && edgeZonePx > 0f) {
                                                val bottomThreshold = viewportHeightPx - edgeZonePx
                                                if (currentY >= bottomThreshold && listState.canScrollForward) {
                                                    val beyond = (currentY - bottomThreshold).coerceAtLeast(0f)
                                                    val step = edgeScrollStepPx * (1f + beyond / edgeZonePx)
                                                    listState.scrollBy(step)
                                                    val updatedIndex = indexAtInContainer(lastPointerPosition, allowLineProjection = true) ?: lastRangeIndex
                                                    if (updatedIndex != lastRangeIndex) {
                                                        if (hapticEnabled) {
                                                            view.performHapticFeedback(
                                                                HapticFeedbackConstants.CLOCK_TICK,
                                                                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                                                            )
                                                        }
                                                        lastRangeIndex = updatedIndex
                                                        appliedRangeIndex = updatedIndex
                                                        onSelectionChange(
                                                            applyWordTapRange(
                                                                baseline = baseline,
                                                                range = wordTapRange(startIndex, updatedIndex),
                                                                add = selecting,
                                                            ),
                                                        )
                                                    }
                                                } else if (currentY <= edgeZonePx && listState.canScrollBackward) {
                                                    val beyond = (edgeZonePx - currentY).coerceAtLeast(0f)
                                                    val step = edgeScrollStepPx * (1f + beyond / edgeZonePx)
                                                    listState.scrollBy(-step)
                                                    val updatedIndex = indexAtInContainer(lastPointerPosition, allowLineProjection = true) ?: lastRangeIndex
                                                    if (updatedIndex != lastRangeIndex) {
                                                        if (hapticEnabled) {
                                                            view.performHapticFeedback(
                                                                HapticFeedbackConstants.CLOCK_TICK,
                                                                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                                                            )
                                                        }
                                                        lastRangeIndex = updatedIndex
                                                        appliedRangeIndex = updatedIndex
                                                        onSelectionChange(
                                                            applyWordTapRange(
                                                                baseline = baseline,
                                                                range = wordTapRange(startIndex, updatedIndex),
                                                                add = selecting,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                            delay(16L)
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        longPressJob.cancel()
                        autoScrollJob?.cancel()
                    }

                    val didScroll = listState.firstVisibleItemIndex != firstIndexAtDown ||
                        listState.firstVisibleItemScrollOffset != firstOffsetAtDown
                    val isTap = accumulated.getDistance() < touchSlop
                    if (!wordDragArmed && !longPressTriggered && !scrollGestureStarted && !didScroll && isTap) {
                        if (hapticEnabled) {
                            view.performHapticFeedback(
                                HapticFeedbackConstants.CLOCK_TICK,
                                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                            )
                        }
                        onSelectionChange(
                            if (startIndex in baseline) baseline - startIndex else baseline + startIndex,
                        )
                    }
                }
            },
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (rtlText) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (fillAvailableHeight) {
                            Modifier.fillMaxHeight()
                        } else {
                            Modifier.heightIn(max = maxHeight)
                        },
                    )
                    .padding(
                        start = 0.dp,
                        top = 2.dp,
                        end = 0.dp,
                    )
                    .onGloballyPositioned {
                        gestureCoordinates = it
                    },
                verticalArrangement = Arrangement.spacedBy(chunkSpacing),
            ) {
                itemsIndexed(
                    items = chunks,
                    key = { _, chunk -> chunk.startIndex },
                ) { chunkIndex, chunk ->
                    // 懒列表会回收滑出屏幕的块：回收时清掉它登记的命中框，
                    // 否则滚动后手指可能命中一块早已离屏、坐标却还停在原处的旧词块。
                    DisposableEffect(chunk.startIndex) {
                        onDispose {
                            if (chunkIndex < chunkHeights.size) chunkHeights[chunkIndex] = 0f
                            val startIndex = chunk.startIndex
                            val endIndex = startIndex + chunk.tokens.size
                            for (index in startIndex until endIndex) {
                                if (index in chipBounds.indices) chipBounds[index] = null
                            }
                        }
                    }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                if (chunkIndex < chunkHeights.size) {
                                    chunkHeights[chunkIndex] = coordinates.size.height.toFloat()
                                }
                            },
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalArrangement = Arrangement.spacedBy(chunkSpacing),
                    ) {
                        chunk.tokens.forEachIndexed { localIndex, token ->
                            val index = chunk.startIndex + localIndex
                            val nextToken = chunk.tokens.getOrNull(localIndex + 1)
                            val trailingGap = !chipFree && nextToken != null &&
                                !PickResultWordTokenizer.isWhitespaceToken(token) &&
                                !PickResultWordTokenizer.isWhitespaceToken(nextToken)
                            WordTapTokenChip(
                                token = token,
                                selected = index in selectedWordIndices,
                                bodyTextSize = bodyTextSize,
                                delimiterTextSize = delimiterTextSize,
                                bodyLineHeight = bodyLineHeight,
                                trailingGap = trailingGap,
                                chipFree = chipFree,
                                onPositioned = { coordinates -> recordChipBounds(index, coordinates) },
                                morphProgress = if (morphEnabled) morphProgress else null,
                                morphSourceCenter = if (morphEnabled && morphGeometry != null) {
                                    { morphGeometry.tokenCenter(index) }
                                } else {
                                    null
                                },
                                morphTargetCenter = if (morphEnabled) {
                                    { chipBounds.getOrNull(index)?.center }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        if (scrollable) {
            PickResultWordTapScrollbar(
                listState = listState,
                chunkHeights = chunkHeights,
                trackHeight = maxHeight,
                viewportHeightPx = viewportHeightPx,
                spacingPx = chunkSpacingPx,
                onDragToFraction = { fraction ->
                    gestureScope.launch {
                        scrollWordTapToFraction(
                            listState = listState,
                            chunkHeights = chunkHeights,
                            spacingPx = chunkSpacingPx,
                            viewportHeightPx = viewportHeightPx,
                            fraction = fraction,
                        )
                    }
                },
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = 8.dp),
            )
        }
    }
}

@Composable
private fun PickResultWordTapScrollbar(
    listState: LazyListState,
    chunkHeights: FloatArray,
    trackHeight: Dp,
    viewportHeightPx: Float,
    spacingPx: Float,
    onDragToFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val trackTouchWidth = 12.dp
    val thumbWidth = 5.dp
    // 滚动进度只在这个组件内部读：正文那边不再因为"滚动一像素"就整段重组。
    val metrics by remember(listState, chunkHeights, viewportHeightPx, spacingPx) {
        derivedStateOf {
            val geometry = buildWordTapScrollGeometry(
                listState = listState,
                chunkHeights = chunkHeights,
                viewportHeightPx = viewportHeightPx,
                spacingPx = spacingPx,
            )
            computeWordTapScrollMetrics(
                listState = listState,
                geometry = geometry,
                viewportHeightPx = viewportHeightPx,
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .width(trackTouchWidth)
            .height(trackHeight)
            .pointerInput(listState, spacingPx) {
                fun fractionAt(y: Float): Float =
                    (y / size.height.toFloat()).coerceIn(0f, 1f)

                detectVerticalDragGestures(
                    onDragStart = { offset -> onDragToFraction(fractionAt(offset.y)) },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        onDragToFraction(fractionAt(change.position.y))
                    },
                )
            },
    ) {
        val trackHeightPx = constraints.maxHeight.toFloat()
        if (trackHeightPx <= 0f || !constraints.hasBoundedHeight) return@BoxWithConstraints

        val currentMetrics = metrics
        if (!currentMetrics.scrollable) return@BoxWithConstraints

        val thumbHeightPx = (trackHeightPx * currentMetrics.thumbFraction).coerceAtLeast(1f)
        val maxThumbOffsetPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val thumbOffsetPx = currentMetrics.scrollFraction * maxThumbOffsetPx
        val density = LocalDensity.current

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, thumbOffsetPx.roundToInt()) }
                .width(thumbWidth)
                .height(with(density) { thumbHeightPx.toDp() })
                .background(thumbColor, RoundedCornerShape(thumbWidth / 2)),
        )
    }
}

@Composable
private fun WordTapTokenChip(
    token: String,
    selected: Boolean,
    bodyTextSize: androidx.compose.ui.unit.TextUnit,
    delimiterTextSize: androidx.compose.ui.unit.TextUnit,
    bodyLineHeight: androidx.compose.ui.unit.TextUnit,
    trailingGap: Boolean,
    chipFree: Boolean,
    onPositioned: (LayoutCoordinates) -> Unit,
    morphProgress: (() -> Float)? = null,
    morphSourceCenter: (() -> Offset?)? = null,
    morphTargetCenter: (() -> Offset?)? = null,
) {
    val isWhitespace = PickResultWordTokenizer.isWhitespaceToken(token)
    val isDark = LocalAppDarkTheme.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val selectionProgress = if (selected) 1f else 0f
    val morphModifier = morphOffsetModifier(
        progress = morphProgress,
        sourceCenter = morphSourceCenter,
        targetCenter = morphTargetCenter,
    )

    if (isWhitespace) {
        if (token == "\n") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
            )
            return
        }

        if (chipFree) {
            // 不分词模式：空白就是真正的空白，不再画固定宽度的“小砖”。
            val shown = when (token) {
                " " -> "\u00A0"
                "\t" -> "\u00A0\u00A0\u00A0\u00A0"
                else -> token
            }
            Text(
                text = shown,
                modifier = Modifier
                    .onGloballyPositioned(onPositioned)
                    .then(morphModifier),
                fontSize = bodyTextSize,
                lineHeight = bodyLineHeight,
                color = if (isDark) androidx.compose.ui.graphics.Color(0xFFE8E8ED)
                else androidx.compose.ui.graphics.Color(0xFF1E2430),
            )
            return
        }

        // 普通空格以轻透小字砖呈现
        val whitespaceWidth = when (token) {
            "\u3000" -> WORD_WHITESPACE_FULL_WIDTH
            "\t" -> WORD_WHITESPACE_TAB_WIDTH
            else -> WORD_WHITESPACE_VISUAL_WIDTH
        }
        val density = LocalDensity.current
        val whitespaceContentHeight = with(density) { (bodyLineHeight.toDp() + 8.dp) }
        val chipCorner = 6.dp
        val chipShape = RoundedCornerShape(chipCorner)
        val spaceBg = lerp(
            if (isDark) androidx.compose.ui.graphics.Color(0x0EFFFFFF) else androidx.compose.ui.graphics.Color(0x08000000),
            if (isDark) androidx.compose.ui.graphics.Color(0xFF433968) else androidx.compose.ui.graphics.Color(0xFFEDE9FE),
            selectionProgress,
        )
        val spaceBorder = lerp(
            if (isDark) androidx.compose.ui.graphics.Color(0x14FFFFFF) else androidx.compose.ui.graphics.Color(0x0C000000),
            if (isDark) androidx.compose.ui.graphics.Color(0xFFA29BFE) else androidx.compose.ui.graphics.Color(0xFF8C7AE6),
            selectionProgress,
        )

        Box(
            modifier = Modifier
                .onGloballyPositioned(onPositioned)
                .then(morphModifier)
                .then(
                    if (trailingGap) Modifier.padding(end = 3.dp) else Modifier
                )
                .width(whitespaceWidth)
                .height(whitespaceContentHeight)
                // 圆角交给 background/border 自己画：Modifier.clip 会转成 graphicsLayer，
                // 一屏几百颗词块就是几百个 RenderNode，滚动时每帧都要重放一遍（大文本卡顿的主因）。
                .background(spaceBg, chipShape)
                .border(0.5.dp, spaceBorder, chipShape),
            contentAlignment = Alignment.Center
        ) {
            // 空白字砖内部保持极淡的居中占位指示
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(2.dp)
                    .background(
                        if (isDark) androidx.compose.ui.graphics.Color(0x28FFFFFF)
                        else androidx.compose.ui.graphics.Color(0x18000000),
                        RoundedCornerShape(1.dp)
                    )
            )
        }
        return
    }

    val display = token.trim().ifEmpty { token }
    val isSingleChar = display.length == 1
    val isDelimiter = PickResultWordTokenizer.isDelimiterToken(display)

    if (chipFree) {
        // 不分词模式：正常文字排版，选中只铺一层高亮，不加边框/阴影/内边距，也不改字重。
        val highlight = if (isDark) {
            primaryColor.copy(alpha = 0.35f)
        } else {
            primaryColor.copy(alpha = 0.22f)
        }
        val highlightAlpha = (highlight.alpha * selectionProgress).coerceIn(0f, 1f)
        val highlightModifier = if (selectionProgress > 0.001f) {
            Modifier.background(highlight.copy(alpha = highlightAlpha), RoundedCornerShape(2.dp))
        } else {
            Modifier
        }
        Text(
            text = display,
            modifier = Modifier
                .onGloballyPositioned(onPositioned)
                .then(morphModifier)
                .then(
                    if (selectionProgress > 0.001f) {
                        highlightModifier
                    } else {
                        Modifier
                    },
                ),
            fontSize = if (isDelimiter) delimiterTextSize else bodyTextSize,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            lineHeight = bodyLineHeight,
            color = if (isDark) androidx.compose.ui.graphics.Color(0xFFE8E8ED)
            else androidx.compose.ui.graphics.Color(0xFF1E2430),
        )
        return
    }

    val textColor = lerp(
        if (isDark) androidx.compose.ui.graphics.Color(0xFFE8E8ED) else androidx.compose.ui.graphics.Color(0xFF1E2430),
        if (isDark) androidx.compose.ui.graphics.Color(0xFFDDD6FE) else androidx.compose.ui.graphics.Color(0xFF5B21B6),
        selectionProgress,
    )
    val background = lerp(
        if (isDark) androidx.compose.ui.graphics.Color(0x0EFFFFFF) else androidx.compose.ui.graphics.Color(0x08000000),
        if (isDark) androidx.compose.ui.graphics.Color(0xFF433968) else androidx.compose.ui.graphics.Color(0xFFEDE9FE),
        selectionProgress,
    )
    val borderColor = lerp(
        if (isDark) androidx.compose.ui.graphics.Color(0x14FFFFFF) else androidx.compose.ui.graphics.Color(0x0C000000),
        if (isDark) androidx.compose.ui.graphics.Color(0xFFA29BFE) else androidx.compose.ui.graphics.Color(0xFF8C7AE6),
        selectionProgress,
    )
    val borderWidth = (0.5f + selectionProgress).dp

    val chipCorner = 6.dp
    val chipShape = RoundedCornerShape(chipCorner)

    Text(
        text = display,
        modifier = Modifier
            .onGloballyPositioned(onPositioned)
            .then(morphModifier)
            .then(
                if (trailingGap) {
                    Modifier.padding(end = 3.dp)
                } else {
                    Modifier
                },
            )
            .then(
                if (selectionProgress > 0.001f) {
                    Modifier
                        .shadow(
                            elevation = 3.dp,
                            shape = chipShape,
                            spotColor = primaryColor.copy(alpha = 0.5f),
                            ambientColor = primaryColor.copy(alpha = 0.2f),
                            clip = false,
                        )
                        // 不再 .clip()：背景/描边各自带圆角，clip 只会多建一层 graphicsLayer。
                        .background(background, chipShape)
                        .border(borderWidth, borderColor, chipShape)
                } else {
                    Modifier
                        .background(background, chipShape)
                        .border(borderWidth, borderColor, chipShape)
                }
            )
            // 选中态只改绘制（背景 / 描边 / 文字颜色），**不改内边距与字重**：
            // 一旦 padding 或 fontWeight 随选中变化，chip 会被撑宽 2dp（单字还会矮 2dp），
            // 行尾 chip 换行、整段文字重排；划选过程中手指下的命中索引也会跟着跳。
            .padding(
                horizontal = if (isSingleChar) 7.dp else 9.dp,
                vertical = 6.dp,
            ),
        fontSize = if (isDelimiter) delimiterTextSize else bodyTextSize,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
        lineHeight = bodyLineHeight,
        color = textColor,
    )
}

/**
 * 模式共享过渡：把 chip 从选择模式里对应 token 的中心移到自己的 chip 中心。
 * 只在 layout 阶段读取进度，不触发 chip 重组；进度到 1 时偏移为 0。
 */
private fun morphOffsetModifier(
    progress: (() -> Float)?,
    sourceCenter: (() -> Offset?)?,
    targetCenter: (() -> Offset?)?,
): Modifier {
    if (progress == null || sourceCenter == null || targetCenter == null) return Modifier
    return Modifier.offset {
        val p = progress().coerceIn(0f, 1f)
        if (p >= 0.999f) return@offset IntOffset.Zero
        val source = sourceCenter() ?: return@offset IntOffset.Zero
        val target = targetCenter() ?: return@offset IntOffset.Zero
        val factor = 1f - p
        IntOffset(
            ((source.x - target.x) * factor).roundToInt(),
            ((source.y - target.y) * factor).roundToInt(),
        )
    }
}
