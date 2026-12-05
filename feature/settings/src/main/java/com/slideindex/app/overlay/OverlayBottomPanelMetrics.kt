package com.slideindex.app.overlay

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.settings.PickResultPanelPlacement

private val LandscapePanelMaxWidth = 560.dp
private val LandscapePickPanelMaxWidth = 660.dp
private const val LandscapePanelWidthFraction = 0.72f
private const val PortraitPanelMaxHeightFraction = 0.85f
private const val LandscapePanelMaxHeightFraction = 0.92f
/**
 * 屏幕中间样式：竖屏高度上限与宽度上限（避免整屏宽的居中大卡片）。
 *
 * 0.70/0.80 都会在「长文本 + 两行搜索网格」或「四行搜索网格」时先顶到上限，
 * 最后一个子项（搜索区）被压掉整整一行（真机日志：请求 246dp、实测 174.5dp）。
 * 面板本身是 wrapContent，普通内容不会变高；这里直接放宽到接近满屏，
 * 优先保证搜索区完整，内容特别多时接受居中面板接近全屏的观感。
 */
private const val CenteredPortraitPanelMaxHeightFraction = 0.96f
private const val CenteredPortraitPanelWidthFraction = 0.92f

/** 覆盖层底部面板：宽 > 高视为横屏。 */
@Composable
fun overlayIsLandscape(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    return size.width > size.height
}

@Composable
fun overlayContainerWidthDp(): Dp {
    val density = LocalDensity.current
    return with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
}

@Composable
fun overlayContainerHeightDp(): Dp {
    val density = LocalDensity.current
    return with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
}

/** 竖屏不限宽（返回 null）；横屏居中限宽。 */
@Composable
fun overlayBottomPanelMaxWidth(): Dp? {
    if (!overlayIsLandscape()) return null
    val screenWidth = overlayContainerWidthDp()
    return minOf(LandscapePanelMaxWidth, screenWidth * LandscapePanelWidthFraction)
}

@Composable
fun overlayBottomPanelMaxHeightFraction(): Float =
    if (overlayIsLandscape()) LandscapePanelMaxHeightFraction else PortraitPanelMaxHeightFraction

@Composable
fun overlayBottomPanelMaxHeight(): Dp =
    overlayContainerHeightDp() * overlayBottomPanelMaxHeightFraction()

@Composable
fun Modifier.overlayBottomPanelWidth(): Modifier {
    val maxWidth = overlayBottomPanelMaxWidth()
    return if (maxWidth != null) {
        // 必须先夹上限再填满：反过来（fillMaxWidth().widthIn）会被已钉死的宽度约束夹回原值，限宽失效。
        widthIn(max = maxWidth).fillMaxWidth()
    } else {
        fillMaxWidth()
    }
}

@Composable
fun Modifier.overlayBottomPanelHeightCap(): Modifier =
    heightIn(max = overlayBottomPanelMaxHeight())

/** 取词面板落位方式对应的高度上限比例。 */
@Composable
fun overlayPickPanelMaxHeightFraction(placement: PickResultPanelPlacement): Float =
    if (placement == PickResultPanelPlacement.CENTER) {
        if (overlayIsLandscape()) LandscapePanelMaxHeightFraction else CenteredPortraitPanelMaxHeightFraction
    } else {
        overlayBottomPanelMaxHeightFraction()
    }

/**
 * 竖屏取词面板的宽度上限。
 *
 * 手机竖屏普遍 360–430dp，这个上限在手机上不生效（面板仍铺满）；平板与折叠屏内屏
 * （≥600dp）会被收窄，避免同一份内容换到大屏就变成一张横跨整屏的巨卡。
 *
 * 480dp 与一墨那类窄卡的观感接近：正文行宽不至于拉得过长，引擎图标也不会被甩到两端。
 */
internal val PickPanelPortraitMaxWidth = 480.dp

/**
 * 取词面板宽度上限（纯函数，便于单测）。
 *
 * 横屏沿用旧规则：双栏布局需要更宽的画布（660dp / 72% 屏宽；居中时 660dp / 92% 屏宽）。
 * 竖屏统一收窄到 [PickPanelPortraitMaxWidth]；居中样式再乘 0.92 留出两侧留白。
 */
fun pickPanelMaxWidthCap(
    containerWidth: Dp,
    placement: PickResultPanelPlacement,
    isLandscape: Boolean,
): Dp {
    if (isLandscape) {
        return if (placement == PickResultPanelPlacement.CENTER) {
            minOf(containerWidth * CenteredPortraitPanelWidthFraction, LandscapePickPanelMaxWidth)
        } else {
            minOf(LandscapePickPanelMaxWidth, containerWidth * LandscapePanelWidthFraction)
        }
    }
    val available = if (placement == PickResultPanelPlacement.CENTER) {
        containerWidth * CenteredPortraitPanelWidthFraction
    } else {
        containerWidth
    }
    return minOf(available, PickPanelPortraitMaxWidth)
}

/** 取词面板落位方式对应的最大宽度。 */
@Composable
fun overlayPickPanelMaxWidth(placement: PickResultPanelPlacement): Dp =
    pickPanelMaxWidthCap(
        containerWidth = overlayContainerWidthDp(),
        placement = placement,
        isLandscape = overlayIsLandscape(),
    )

/** 取词面板落位方式对应的宽度约束：不超过 [overlayPickPanelMaxWidth]，居中由外层对齐负责。 */
@Composable
fun Modifier.overlayPickPanelWidth(placement: PickResultPanelPlacement): Modifier {
    val maxWidth = overlayPickPanelMaxWidth(placement)
    // 必须先夹上限再填满：反过来（fillMaxWidth().widthIn）会被已钉死的宽度约束夹回原值，限宽失效。
    return widthIn(max = maxWidth).fillMaxWidth()
}
