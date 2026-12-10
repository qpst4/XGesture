package com.slideindex.app.ui.miuix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 仅供「库」页顶栏使用的悬浮模糊胶囊 TabBar：
 * - 按各 Tab 实际文字宽度 + 相等留白排布，保证相邻 Tab 视觉间距完全一致；
 * - 总宽超出时自动横向滚动，选中项平滑居中；
 * - 支持传入 [previousSelectedIndex]，即使宿主 Scaffold 重建，滑块仍从旧位置丝滑滑向新位置。
 */
@Composable
fun LibraryFloatingTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    previousSelectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentHorizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 0.dp,
    height: Dp = 44.dp,
) {
    if (tabs.isEmpty()) return

    val backdrop = LocalMiuixScreenBackdrop.current
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val resolvedHeight = height.coerceAtLeast(36.dp)
    val outerPadding = 4.dp
    val selectedIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex)
    val prevIndex = previousSelectedIndex.coerceIn(0, tabs.lastIndex)

    val labelStyle = MiuixTheme.textStyles.body1
    val selectedLabelStyle = labelStyle.copy(fontWeight = FontWeight.SemiBold)

    val textWidthsDp = remember(tabs, selectedLabelStyle, density) {
        tabs.map { label ->
            val pxWidth = textMeasurer.measure(
                text = label,
                style = selectedLabelStyle,
                maxLines = 1,
            ).size.width
            with(density) { pxWidth.toDp() }
        }
    }

    val containerBg = when {
        backdrop != null && isDark -> MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
        backdrop != null -> Color.White.copy(alpha = 0.78f)
        isDark -> MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
        else -> Color.White.copy(alpha = 0.94f)
    }
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }
    val selectedPillColor = if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.065f)
    }
    val selectedTextColor = MiuixTheme.colorScheme.onSurface
    val unselectedTextColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = contentHorizontalPadding, vertical = verticalPadding)
            .height(resolvedHeight)
            .shadow(
                elevation = 4.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.08f),
            )
            .clip(CircleShape)
            .then(
                if (backdrop != null) {
                    Modifier
                        .textureBlur(
                            backdrop = backdrop,
                            shape = CircleShape,
                            blurRadius = 48f,
                            colors = BlurColors(),
                            enabled = true,
                        )
                        .background(containerBg, CircleShape)
                } else {
                    Modifier.background(containerBg, CircleShape)
                },
            )
            .border(width = 0.75.dp, color = borderColor, shape = CircleShape)
            .padding(outerPadding),
    ) {
        val innerWidth = (maxWidth - outerPadding * 2).coerceAtLeast(1.dp)
        val baseHPadding = 28.dp
        val minTotalWidth = textWidthsDp.fold(0.dp) { acc, w -> acc + w + baseHPadding }
        val shouldScroll = minTotalWidth > innerWidth

        // 未溢出时把多余空间均匀加到每个 Tab 的左右留白上，确保相邻文字间距绝对一致。
        val perTabPadding = if (shouldScroll) {
            baseHPadding
        } else {
            baseHPadding + (innerWidth - minTotalWidth) / tabs.size
        }
        val itemWidths: List<Dp> = remember(textWidthsDp, perTabPadding) {
            textWidthsDp.map { it + perTabPadding }
        }
        val itemOffsets: List<Dp> = remember(itemWidths) {
            var acc = 0.dp
            itemWidths.map { w ->
                val start = acc
                acc += w
                start
            }
        }

        val initialOffset = itemOffsets.getOrElse(prevIndex) { 0.dp }.value
        val initialWidth = itemWidths.getOrElse(prevIndex) { 0.dp }.value
        val indicatorOffsetAnim = remember { Animatable(initialOffset) }
        val indicatorWidthAnim = remember { Animatable(initialWidth) }

        val scrollState = rememberScrollState()

        LaunchedEffect(selectedIndex, prevIndex, itemOffsets, itemWidths) {
            val targetOffset = itemOffsets.getOrElse(selectedIndex) { 0.dp }.value
            val targetWidth = itemWidths.getOrElse(selectedIndex) { 0.dp }.value
            launch {
                indicatorOffsetAnim.animateTo(
                    targetValue = targetOffset,
                    animationSpec = spring(stiffness = 460f, dampingRatio = 0.85f),
                )
            }
            launch {
                indicatorWidthAnim.animateTo(
                    targetValue = targetWidth,
                    animationSpec = spring(stiffness = 460f, dampingRatio = 0.85f),
                )
            }
        }

        LaunchedEffect(selectedIndex, shouldScroll, itemOffsets, itemWidths, innerWidth) {
            if (shouldScroll) {
                val targetCenterPx = with(density) {
                    (itemOffsets[selectedIndex] + itemWidths[selectedIndex] / 2f).toPx()
                }
                val halfViewportPx = with(density) { (innerWidth / 2f).toPx() }
                val targetScroll = (targetCenterPx - halfViewportPx)
                    .toInt()
                    .coerceIn(0, scrollState.maxValue)
                scrollState.animateScrollTo(targetScroll)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .then(if (shouldScroll) Modifier.horizontalScroll(scrollState) else Modifier),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffsetAnim.value.dp)
                    .width(indicatorWidthAnim.value.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(selectedPillColor),
            )

            Row(
                modifier = Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = index == selectedIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .width(itemWidths[index])
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onTabSelected(index) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = title,
                            style = if (isSelected) selectedLabelStyle else labelStyle,
                            color = if (isSelected) selectedTextColor else unselectedTextColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
