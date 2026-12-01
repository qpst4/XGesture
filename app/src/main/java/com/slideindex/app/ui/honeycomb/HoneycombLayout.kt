package com.slideindex.app.ui.honeycomb

import androidx.compose.ui.geometry.Offset
import com.slideindex.app.launcher.HoneycombLauncherCodec
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.overlay.HoneycombGeometry
import kotlin.math.atan2
import kotlin.math.hypot

/** 拖动时求让位布局的迭代次数：一般 2~3 轮就收敛，留余量给密集区域。 */
private const val RELAX_ITERATIONS = 16

/** 拖动时的"个人空间"：比最小间距再大一点，邻居在快碰上时就开始让。 */
private const val LIVE_MIN_DISTANCE = HoneycombLauncherCodec.MIN_DISTANCE + 0.12f

/**
 * 拖动中的实时让位布局。
 *
 * 被拖的图标放在指针位置（越界拉回），其它图标只在自己与别人重叠时被**轻轻推开**，
 * 一轮轮迭代到互不重叠。返回的坐标与 [items] 等长，可直接用于动画和落盘。
 *
 * @param dragX 指针位置（世界坐标，单位 pitch）
 */
internal fun liveArrangement(
    items: List<QuickLauncherItem>,
    dragIndex: Int,
    dragX: Float,
    dragY: Float,
): List<Offset> {
    if (items.isEmpty()) return emptyList()
    val positions = items.map { item ->
        if (item.hasPosition) Offset(item.posX, item.posY) else Offset.Zero
    }.toMutableList()
    val index = dragIndex.coerceIn(0, items.lastIndex)
    positions[index] = clampPoint(Offset(dragX, dragY))

    val minDistance = LIVE_MIN_DISTANCE - 0.002f
    repeat(RELAX_ITERATIONS) {
        var collided = false
        for (first in positions.indices) {
            for (second in first + 1 until positions.size) {
                val delta = positions[second] - positions[first]
                val distance = delta.getDistance()
                if (distance >= minDistance) continue
                collided = true
                val direction = if (distance > 0.0001f) delta / distance else Offset(1f, 0f)
                val push = (LIVE_MIN_DISTANCE - distance) * 0.55f
                when {
                    first == index -> positions[second] = clampPoint(positions[second] + direction * push)
                    second == index -> positions[first] = clampPoint(positions[first] - direction * push)
                    else -> {
                        positions[first] = clampPoint(positions[first] - direction * push * 0.5f)
                        positions[second] = clampPoint(positions[second] + direction * push * 0.5f)
                    }
                }
            }
        }
        if (!collided) return positions
    }
    return positions
}

/**
 * 一键收拢：按当前视觉顺序（先离中心由近到远，再按角度）压成环形紧凑布局。
 *
 * 相对顺序不变，只把空档收掉；所以用户摆好的先后关系不会被打乱。
 */
internal fun tidyHoneycomb(items: List<QuickLauncherItem>): List<QuickLauncherItem> {
    if (items.isEmpty()) return items
    val sorted = items.sortedWith(
        compareBy(
            { if (it.hasPosition) hypot(it.posX.toDouble(), it.posY.toDouble()) else Double.MAX_VALUE },
            { if (it.hasPosition) atan2(it.posY.toDouble(), it.posX.toDouble()) else 0.0 },
        ),
    )
    val positions = HoneycombGeometry.layoutSlots(sorted.size, 1f)
    return sorted.mapIndexed { index, item ->
        val position = positions.getOrNull(index) ?: return@mapIndexed item
        val clamped = HoneycombLauncherCodec.clampToBounds(position.x, position.y)
        item.copy(posX = clamped.first, posY = clamped.second)
    }
}

private fun clampPoint(point: Offset): Offset {
    val clamped = HoneycombLauncherCodec.clampToBounds(point.x, point.y)
    return Offset(clamped.first, clamped.second)
}
