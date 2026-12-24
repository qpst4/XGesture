package com.slideindex.app.widget

import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * 网格组件堆叠纯逻辑（对齐 `e41.o` 判定、`d62/c62` 翻页与 `zq0` 解散/删除语义）。
 */
object WidgetPanelStackLogic {
    /**
     * 中心点必须落在目标矩形四边各内缩 28% 的区域内。
     *
     * 过宽（如 14%）会把目标中间 72%×72% 的大块区域都判成叠放，
     * 拖动大组件时还没进入普通换位求解就被抢走，体感像“没有让位”。
     */
    const val CENTER_INSET_RATIO = 0.28f

    /** 交集面积 / min(当前面积, 目标面积) >= 0.70 才认定为有效叠放候选。 */
    const val MIN_OVERLAP_RATIO = 0.70f

    data class RectF(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        val width: Float get() = max(0f, right - left)
        val height: Float get() = max(0f, bottom - top)
        val area: Float get() = width * height
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f
    }

    /**
     * 计算 [moving] 是否可叠放到 [target]：
     * 1. [moving] 中心点在 [target] 四边内缩 28% 的区域内；
     * 2. 重叠面积 / min(双方各自面积) >= 0.70。
     * 满足时返回重叠占比，否则返回 null。
     */
    fun computeStackOverlapRatio(moving: RectF, target: RectF): Float? {
        val minArea = min(moving.area, target.area)
        if (minArea <= 0f) return null
        val insetX = target.width * CENTER_INSET_RATIO
        val insetY = target.height * CENTER_INSET_RATIO
        val cx = moving.centerX
        val cy = moving.centerY
        val insideInset =
            cx >= target.left + insetX &&
                cx <= target.right - insetX &&
                cy >= target.top + insetY &&
                cy <= target.bottom - insetY
        if (!insideInset) return null

        val interW = min(moving.right, target.right) - max(moving.left, target.left)
        val interH = min(moving.bottom, target.bottom) - max(moving.top, target.top)
        if (interW <= 0f || interH <= 0f) return null
        val ratio = (interW * interH) / minArea
        return if (ratio >= MIN_OVERLAP_RATIO) ratio else null
    }

    /** 网格整数包围框（左闭右开）。 */
    data class GridRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val spanX: Int get() = max(0, right - left)
        val spanY: Int get() = max(0, bottom - top)
    }

    /** 计算同 `stackId` 成员矩形的并集包围框（每次实时重算，不缓存旧 max）。 */
    fun stackBounds(page: WidgetPanelPage, stackId: String): GridRect? {
        val group = stackItems(page, stackId)
        if (group.isEmpty()) return null
        return GridRect(
            left = group.minOf { it.x },
            top = group.minOf { it.y },
            right = group.maxOf { it.x + it.spanX },
            bottom = group.maxOf { it.y + it.spanY },
        )
    }

    /** 同堆叠条目按 [WidgetPanelItem.stackOrder] 排序。 */
    fun stackItems(page: WidgetPanelPage, stackId: String): List<WidgetPanelItem> {
        if (stackId.isBlank()) return emptyList()
        return page.items
            .filter { it.stackId == stackId }
            .sortedWith(compareBy<WidgetPanelItem> { it.stackOrder }.thenBy { it.appWidgetId })
    }

    /** 下一张堆叠卡片索引；支持循环或夹到 `[0, count-1]`。 */
    fun nextIndex(currentIndex: Int, delta: Int, count: Int, loopDisabled: Boolean): Int {
        if (count <= 1) return 0
        val raw = currentIndex + delta
        return if (loopDisabled) {
            raw.coerceIn(0, count - 1)
        } else {
            ((raw % count) + count) % count
        }
    }

    /**
     * 将 [sourceId] 叠放到 [targetId] 所在槽位：
     * - 若目标已在堆叠中，加入该堆叠并置于末尾；
     * - 若目标未堆叠，生成新的 `stackId`，目标 order=0、来源 order=1。
     * - [wholeSourceStack] 为 true 且来源本身在堆叠里时，把来源堆叠的全部成员一起并入，
     *   保持源组内的 `stackOrder` 先后顺序并追加到目标堆叠末尾；不能让其余成员留在原地。
     */
    fun stackOnto(
        page: WidgetPanelPage,
        sourceId: Int,
        targetId: Int,
        wholeSourceStack: Boolean = false,
        newStackId: () -> String = { "stk_${UUID.randomUUID().toString().take(8)}" },
    ): WidgetPanelPage {
        if (sourceId == targetId) return page
        val source = page.items.firstOrNull { it.appWidgetId == sourceId } ?: return page
        val target = page.items.firstOrNull { it.appWidgetId == targetId } ?: return page
        if (source.isStacked && source.stackId == target.stackId) return page

        val sid = target.stackId.ifBlank { newStackId() }
        val existingMaxOrder = page.items
            .filter { it.stackId == sid }
            .maxOfOrNull { it.stackOrder } ?: 0
        val sourceMembers = if (wholeSourceStack && source.isStacked) {
            page.items
                .filter { it.stackId == source.stackId }
                .sortedWith(compareBy<WidgetPanelItem> { it.stackOrder }.thenBy { it.appWidgetId })
        } else {
            listOf(source)
        }
        val sourceIds = sourceMembers.mapTo(mutableSetOf()) { it.appWidgetId }
        val sourceNextOrder = if (target.isStacked) existingMaxOrder + 1 else 1
        val targetNextOrder = if (target.isStacked) target.stackOrder else 0
        val sourceOrders = sourceMembers
            .withIndex()
            .associate { (index, item) -> item.appWidgetId to sourceNextOrder + index }

        val updated = page.items.map { item ->
            when {
                item.appWidgetId == targetId -> item.copy(
                    stackId = sid,
                    stackOrder = targetNextOrder,
                )
                item.appWidgetId in sourceIds -> item.copy(
                    x = target.x,
                    y = target.y,
                    stackId = sid,
                    stackOrder = sourceOrders.getValue(item.appWidgetId),
                    stackLoopDisabled = target.stackLoopDisabled,
                )
                else -> item
            }
        }
        return normalizeSingleItemStacks(page.copy(items = updated))
    }

    /** 解散指定堆叠到网格空位，并清空堆叠字段；若放不下会自动扩总行数。 */
    fun dissolveStack(page: WidgetPanelPage, stackId: String): WidgetPanelPage {
        val group = stackItems(page, stackId)
        if (group.isEmpty()) return page
        var working = page.copy(
            items = page.items.map { item ->
                if (item.stackId == stackId) {
                    item.copy(stackId = "", stackOrder = 0, stackLoopDisabled = false)
                } else {
                    item
                }
            },
        )
        // 第一项保留原槽位，其余项依次寻找空闲位置。
        for (index in 1 until group.size) {
            val moving = group[index]
            val cleared = working.items.first { it.appWidgetId == moving.appWidgetId }
            val slot = findFreeSlot(
                page = working,
                spanX = cleared.spanX,
                spanY = cleared.spanY,
                excludeId = cleared.appWidgetId,
            )
            val placed = cleared.copy(x = slot.first, y = slot.second)
            working = working.copy(
                items = working.items.map { if (it.appWidgetId == placed.appWidgetId) placed else it },
                rowCount = max(working.rowCount, placed.y + placed.spanY),
            )
        }
        return working
    }

    /** 删除整个堆叠。 */
    fun deleteStack(page: WidgetPanelPage, stackId: String): WidgetPanelPage =
        if (stackId.isBlank()) page else page.copy(items = page.items.filterNot { it.stackId == stackId })

    /** 只剩 1 个条目的堆叠自动取消堆叠。 */
    fun normalizeSingleItemStacks(page: WidgetPanelPage): WidgetPanelPage {
        val counts = page.items
            .filter { it.isStacked }
            .groupingBy { it.stackId }
            .eachCount()
        val singles = counts.filterValues { it <= 1 }.keys
        if (singles.isEmpty()) return page
        return page.copy(
            items = page.items.map { item ->
                if (item.stackId in singles) {
                    item.copy(stackId = "", stackOrder = 0, stackLoopDisabled = false)
                } else {
                    item
                }
            },
        )
    }

    /** 更新堆叠循环开关。 */
    fun setStackLoopDisabled(page: WidgetPanelPage, stackId: String, disabled: Boolean): WidgetPanelPage =
        if (stackId.isBlank()) page else page.copy(
            items = page.items.map { item ->
                if (item.stackId == stackId) item.copy(stackLoopDisabled = disabled) else item
            },
        )

    /** 将指定条目从堆叠中移出到空闲格位；若原堆叠仅剩 1 项则自动取消堆叠。 */
    fun ejectFromStack(page: WidgetPanelPage, stackId: String, appWidgetId: Int): WidgetPanelPage {
        val target = page.items.firstOrNull { it.appWidgetId == appWidgetId && it.stackId == stackId }
            ?: return page
        var working = page.copy(
            items = page.items.map { item ->
                if (item.appWidgetId == appWidgetId) {
                    item.copy(stackId = "", stackOrder = 0, stackLoopDisabled = false)
                } else {
                    item
                }
            },
        )
        val slot = findFreeSlot(
            page = working,
            spanX = target.spanX,
            spanY = target.spanY,
            excludeId = target.appWidgetId,
        )
        working = working.copy(
            items = working.items.map { item ->
                if (item.appWidgetId == appWidgetId) item.copy(x = slot.first, y = slot.second) else item
            },
            rowCount = max(working.rowCount, slot.second + target.spanY),
        )
        return normalizeSingleItemStacks(working)
    }

    /** 按新顺序重写同堆叠条目的 `stackOrder`。 */
    fun reorderStack(page: WidgetPanelPage, stackId: String, orderedIds: List<Int>): WidgetPanelPage {
        if (stackId.isBlank() || orderedIds.isEmpty()) return page
        val orderMap = orderedIds.withIndex().associate { (index, id) -> id to index }
        return page.copy(
            items = page.items.map { item ->
                if (item.stackId == stackId) {
                    val newOrder = orderMap[item.appWidgetId] ?: orderedIds.size
                    item.copy(stackOrder = newOrder)
                } else {
                    item
                }
            },
        )
    }

    private fun findFreeSlot(
        page: WidgetPanelPage,
        spanX: Int,
        spanY: Int,
        excludeId: Int,
    ): Pair<Int, Int> {
        val maxCols = page.columnCount.coerceAtLeast(1)
        val clampedSpanX = spanX.coerceIn(1, maxCols)
        var y = 0
        while (y < 60) {
            for (x in 0..(maxCols - clampedSpanX)) {
                if (WidgetPanelGridLogic.isAreaFree(page, x, y, clampedSpanX, spanY, excludeId)) {
                    return x to y
                }
            }
            y++
        }
        val fallbackY = page.items.maxOfOrNull { it.y + it.spanY } ?: 0
        return 0 to fallbackY
    }
}
