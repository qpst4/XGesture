package com.slideindex.app.ui.miuix

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.glassSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 移植自 c001apk-Revived 的 Tabs.kt 和 ContentPress.kt，选中项随分页自动滚入可见区域。 */
@Composable
fun AutoTrackingScrollableTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop? = null,
    surfaceAlpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return

    val safeIndex = selectedIndex.coerceIn(tabs.indices)
    val listState = rememberLazyListState()
    val pillGlassVisuals = GlassPopupDefaults.visuals()
    LaunchedEffect(safeIndex, tabs.size) {
        val info = listState.layoutInfo
        val visible = info.visibleItemsInfo.firstOrNull { it.index == safeIndex }
        val viewportWidth = info.viewportEndOffset - info.viewportStartOffset
        if (visible != null && viewportWidth > 0) {
            val itemCenter = visible.offset + visible.size / 2
            val delta = (itemCenter - viewportWidth / 2).toFloat()
            if (abs(delta) > 8f) {
                listState.animateScrollBy(delta)
            }
        } else {
            listState.animateScrollToItem(safeIndex)
        }
    }
    LazyRow(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(tabs) { index, label ->
            val selected = index == safeIndex
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (surfaceAlpha > 0.5f) 0.78f else 0.55f)
                },
                animationSpec = tween(180),
                label = "tab-pill-bg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) {
                    MiuixTheme.colorScheme.onPrimary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                animationSpec = tween(180),
                label = "tab-pill-fg",
            )
            val useGlass = !selected && backdrop != null
            val glassModifier = if (useGlass) {
                glassSurface(backdrop = backdrop, visuals = pillGlassVisuals)(CircleShape)
            } else {
                Modifier.background(containerColor)
            }
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .tabContentPress()
                    .clip(CircleShape)
                    .then(glassModifier)
                    .then(
                        if (!selected && !useGlass) {
                            Modifier.border(
                                width = 0.75.dp,
                                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = CircleShape,
                            )
                        } else Modifier
                    )
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                top.yukonga.miuix.kmp.basic.Text(
                    text = label,
                    color = contentColor,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Modifier.tabContentPress(): Modifier {
    val pressedScale = 0.985f
    val source = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f, visibilityThreshold = 0.0001f) }
    LaunchedEffect(source, pressedScale) {
        source.interactions.collectLatest { interaction ->
            scale.animateTo(
                if (interaction is PressInteraction.Press) pressedScale else 1f,
                spring(dampingRatio = 0.85f, stiffness = 350f, visibilityThreshold = 0.0001f),
            )
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }.pointerInput(source) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val press = PressInteraction.Press(down.position)
            source.tryEmit(press)
            var finished = false
            try {
                var released = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if ((pointer.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    if (!pointer.pressed) {
                        released = true
                        break
                    }
                }
                source.tryEmit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                finished = true
            } finally {
                if (!finished) source.tryEmit(PressInteraction.Cancel(press))
            }
        }
    }
}
