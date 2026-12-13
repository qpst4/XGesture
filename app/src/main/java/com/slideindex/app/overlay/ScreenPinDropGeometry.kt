package com.slideindex.app.overlay

import android.graphics.Rect
import kotlin.math.roundToInt

/**
 * 拖拽钉图时的投放口几何：三个「半隐」标签的位置、可投放区、命中判定。
 *
 * 为什么单独一层：这套算术有三条容易被改坏的隐式约定，而它们都不会让编译失败——
 * 1. 三个矩形故意**跨过**各自的安全线一半，命中时和可投放区求交后只剩屏内那一半；
 * 2. 命中容错只往标签**内侧**外扩，且外扩被夹在可投放区里，贴着状态栏/导航栏的边不会多出误触带；
 * 3. 「删除」比另外两个高，因为它半隐在屏幕底边外，露出的高度必须和另外两个视觉厚度对齐。
 *
 * 抽成纯函数后可以直接单测；[ScreenPinManager] 只负责把 Compose 上报的 bounds 换算成屏幕坐标。
 */

internal enum class ScreenPinDropZone {
    NONE,
    STASH,
    DELETE,
    NOTIFICATION,
}

/** 投放口贴的安全线：状态栏 / 导航栏 / 刘海所占的那几段不算可投放区。 */
internal class DropTargetInsets(
    val topPx: Int = 0,
    val bottomPx: Int = 0,
    val rightPx: Int = 0,
)

/** 三个投放口 + 可投放区的屏幕坐标；纯数据，不含 Compose 状态。 */
internal class DropBounds(
    val notifyBounds: Rect,
    val deleteBounds: Rect,
    val stashBounds: Rect,
    val usable: Rect,
)

/** 命中容错：只在贴边标签的**内侧**外扩这么多；值越大越容易和贴边吸附抢手势。 */
internal const val DROP_TARGET_HIT_SLOP_DP = 4f

/**
 * 三个投放口的尺寸；必须和 `ScreenPinDropTargets` 里的 dp 值、[fallbackDropBounds] 完全一致。
 * 半隐：顶部/底部只露上/下一半、右侧只露左一半，所以「半隐方向」的尺寸是 **可见尺寸 × 2**。
 */
internal const val DROP_TARGET_NOTIFY_WIDTH_DP = 168f
internal const val DROP_TARGET_NOTIFY_HEIGHT_DP = 64f
internal const val DROP_TARGET_STASH_WIDTH_DP = 136f
internal const val DROP_TARGET_STASH_HEIGHT_DP = 104f
internal const val DROP_TARGET_DELETE_WIDTH_DP = 176f

/**
 * 「删除」比另外两个高：它半隐在屏幕底边外，露出的高度正好是一半。
 *
 * 64 时只露 32（=通知的可见高度被透明状态栏"撑"成 64 的一半），实测太矮；96 → 露出 48，
 * 和另外两个视觉厚度对齐（反馈：删除区域矮了）。
 */
internal const val DROP_TARGET_DELETE_HEIGHT_DP = 96f

/** 可投放区：整屏去掉状态栏 / 导航栏 / 刘海那几条安全线。 */
internal fun computeUsableDropArea(widthPx: Int, heightPx: Int, insets: DropTargetInsets): Rect =
    Rect(
        0,
        insets.topPx.coerceIn(0, heightPx),
        (widthPx - insets.rightPx).coerceIn(0, widthPx),
        (heightPx - insets.bottomPx).coerceIn(0, heightPx),
    )

/**
 * 命中判定：矩形先和可投放区求交（贴进状态栏/导航栏里的部分不算），再只往**屏内**扩
 * [DROP_TARGET_HIT_SLOP_DP]。外扩被夹在可用区里，所以贴着安全线的那条边不会多出一圈误触带。
 */
internal fun isInsideDropTarget(
    bounds: Rect,
    x: Int,
    y: Int,
    density: Float,
    usable: Rect,
): Boolean {
    if (bounds.isEmpty) return false
    val slop = (DROP_TARGET_HIT_SLOP_DP * density).roundToInt()
    val left = (bounds.left - slop).coerceAtLeast(usable.left)
    val top = (bounds.top - slop).coerceAtLeast(usable.top)
    val right = (bounds.right + slop).coerceAtMost(usable.right)
    val bottom = (bounds.bottom + slop).coerceAtMost(usable.bottom)
    if (right <= left || bottom <= top) return false
    return x >= left && x < right && y >= top && y < bottom
}

/**
 * Compose 首次上报 bounds 之前的兜底：三个投放口按屏幕/安全线摆好。
 *
 * 半隐方向故意跨过安全线一半（`top - h/2`），命中时和 [computeUsableDropArea] 求交后
 * 只剩屏内那一半；这是"露出一半"视觉与"只在屏内算命中"两件事同时成立的原因。
 */
internal fun fallbackDropBounds(
    widthPx: Int,
    heightPx: Int,
    density: Float,
    insets: DropTargetInsets,
): DropBounds {
    val notifyW = (DROP_TARGET_NOTIFY_WIDTH_DP * density).roundToInt()
    val notifyH = (DROP_TARGET_NOTIFY_HEIGHT_DP * density).roundToInt()
    val stashW = (DROP_TARGET_STASH_WIDTH_DP * density).roundToInt()
    val stashH = (DROP_TARGET_STASH_HEIGHT_DP * density).roundToInt()
    val deleteW = (DROP_TARGET_DELETE_WIDTH_DP * density).roundToInt()
    val deleteH = (DROP_TARGET_DELETE_HEIGHT_DP * density).roundToInt()
    val top = insets.topPx.coerceIn(0, heightPx)
    val bottom = (heightPx - insets.bottomPx).coerceIn(0, heightPx)
    val right = (widthPx - insets.rightPx).coerceIn(0, widthPx)
    return DropBounds(
        notifyBounds = Rect(
            widthPx / 2 - notifyW / 2,
            top - notifyH / 2,
            widthPx / 2 + notifyW / 2,
            top + notifyH / 2,
        ),
        deleteBounds = Rect(
            widthPx / 2 - deleteW / 2,
            bottom - deleteH / 2,
            widthPx / 2 + deleteW / 2,
            bottom + deleteH / 2,
        ),
        stashBounds = Rect(
            right - stashW / 2,
            heightPx / 2 - stashH / 2,
            right + stashW / 2,
            heightPx / 2 + stashH / 2,
        ),
        usable = computeUsableDropArea(widthPx, heightPx, insets),
    )
}

/**
 * 手指落点 → 投放口。优先级：删除 > 通知 > 收藏；都不命中返回 [ScreenPinDropZone.NONE]。
 * 传入的矩形是**屏幕坐标**（已由调用方换算），null 表示该口尚未上报/不可用。
 */
internal fun classifyDropZone(
    x: Int,
    y: Int,
    deleteBounds: Rect?,
    notifyBounds: Rect?,
    stashBounds: Rect?,
    density: Float,
    usable: Rect,
): ScreenPinDropZone {
    if (deleteBounds != null && isInsideDropTarget(deleteBounds, x, y, density, usable)) {
        return ScreenPinDropZone.DELETE
    }
    if (notifyBounds != null && isInsideDropTarget(notifyBounds, x, y, density, usable)) {
        return ScreenPinDropZone.NOTIFICATION
    }
    if (stashBounds != null && isInsideDropTarget(stashBounds, x, y, density, usable)) {
        return ScreenPinDropZone.STASH
    }
    return ScreenPinDropZone.NONE
}
