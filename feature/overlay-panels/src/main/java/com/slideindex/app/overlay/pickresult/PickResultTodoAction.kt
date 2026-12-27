package com.slideindex.app.overlay.pickresult

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.slideindex.app.overlay.panels.R
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PickResultTodoAction { ADD, PIN, AI }

enum class PickResultTodoSource { TEXT, IMAGE }

/** 由 app 层提供：取词/图片底栏的待办按钮通过它保存待办或调用 AI 识别。 */
val LocalPickResultTodoAction =
    androidx.compose.runtime.staticCompositionLocalOf<((PickResultTodoSource, PickResultTodoAction) -> Unit)?> { null }

private val TodoItemWidth = 86.dp
private val TodoItemSpacing = 6.dp
private val TodoRowPadding = 8.dp

@Composable
fun PickResultTodoActionButton(
    source: PickResultTodoSource,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val handler = LocalPickResultTodoAction.current
    val labels = listOf(
        stringResource(R.string.pick_result_todo_add),
        stringResource(R.string.pick_result_todo_pin),
        stringResource(R.string.pick_result_todo_ai),
    )
    val icons = listOf(
        Icons.Outlined.Add,
        Icons.Outlined.PushPin,
        Icons.Outlined.AutoAwesome,
    )
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var anchorCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableIntStateOf(1) }
    var pressStartX by remember { mutableFloatStateOf(0f) }
    val screenWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
    val itemStridePx = with(density) { (TodoItemWidth + TodoItemSpacing).toPx() }
    val yCancelPx = with(density) { 72.dp.toPx() }
    val buttonSize = if (compact) 32.dp else 42.dp
    val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)

    Box(modifier = Modifier.onGloballyPositioned { anchorCoordinates = it }) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .clip(RoundedCornerShape(50))
                .then(
                    if (handler != null && enabled) {
                        Modifier
                            .pointerInput(source, handler) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val longPress = awaitLongPressOrCancellation(down.id)
                                    if (longPress == null) {
                                        // 没有形成长按：短按抬手执行「添加待办」，滑动取消则忽略。
                                        if (SystemClock.uptimeMillis() - down.uptimeMillis < 300L) {
                                            handler(source, PickResultTodoAction.ADD)
                                        }
                                        return@awaitEachGesture
                                    }
                                    val coords = anchorCoordinates ?: return@awaitEachGesture
                                    val start = coords.localToWindow(longPress.position)
                                    pressStartX = start.x
                                    hoveredIndex = 1
                                    selecting = true
                                    var movedSinceLongPress = false
                                    val longPressAtMs = SystemClock.uptimeMillis()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    var confirmed = hoveredIndex
                                    var released = false
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == longPress.id }
                                            if (change == null) continue
                                            if (!change.pressed) {
                                                if (!movedSinceLongPress &&
                                                    SystemClock.uptimeMillis() - longPressAtMs < 350L
                                                ) {
                                                    released = false
                                                } else {
                                                    released = true
                                                }
                                                change.consume()
                                                break
                                            }
                                            if (change.positionChanged()) {
                                                movedSinceLongPress = true
                                                change.consume()
                                                val current = coords.localToWindow(change.position)
                                                if (abs(current.y - start.y) > yCancelPx) {
                                                    if (hoveredIndex != -1) {
                                                        hoveredIndex = -1
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                } else {
                                                    val index = (1 + ((current.x - pressStartX) / itemStridePx).roundToInt())
                                                        .coerceIn(0, 2)
                                                    if (index != hoveredIndex) {
                                                        hoveredIndex = index
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                                confirmed = hoveredIndex
                                            }
                                        }
                                    } finally {
                                        selecting = false
                                        hoveredIndex = 1
                                    }
                                    if (released && confirmed in 0..2) {
                                        handler(source, PickResultTodoAction.entries[confirmed])
                                    }
                                }
                            }
                    } else {
                        Modifier
                    }
                )
            ,
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Checklist,
                contentDescription = stringResource(R.string.float_ball_pick_bar_todo),
                tint = tint,
                modifier = Modifier.size(if (compact) 18.dp else 22.dp),
            )
        }

        if (selecting) {
            val coords = anchorCoordinates
            if (coords != null && coords.isAttached) {
                val anchorTopLeft = coords.boundsInWindow().topLeft
                val rowWidthPx = with(density) {
                    (TodoRowPadding * 2 + TodoItemWidth * 3 + TodoItemSpacing * 2).toPx()
                }
                val desiredLeft = ((screenWidthPx - rowWidthPx) / 2f).coerceAtLeast(0f)
                val aboveButtonPx = with(density) { (buttonSize + 14.dp).toPx() }
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Popup(
                        alignment = Alignment.TopStart,
                        offset = IntOffset(
                            (desiredLeft - anchorTopLeft.x).roundToInt(),
                            (-aboveButtonPx).roundToInt(),
                        ),
                    ) {
                        PickResultTodoPaletteRow(
                            labels = labels,
                            icons = icons,
                            hoveredIndex = hoveredIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickResultTodoPaletteRow(
    labels: List<String>,
    icons: List<ImageVector>,
    hoveredIndex: Int,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .shadow(12.dp, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape,
            )
            .padding(horizontal = TodoRowPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TodoItemSpacing),
    ) {
        labels.forEachIndexed { index, label ->
            val hovered = index == hoveredIndex
            val itemScale by animateFloatAsState(
                targetValue = if (hovered) 1.04f else 1f,
                label = "pickResultTodoItemScale",
            )
            Row(
                modifier = Modifier
                    .width(TodoItemWidth)
                    .height(36.dp)
                    .scale(itemScale)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                        else Color.Transparent,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icons[index],
                    contentDescription = null,
                    tint = if (hovered) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hovered) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}
