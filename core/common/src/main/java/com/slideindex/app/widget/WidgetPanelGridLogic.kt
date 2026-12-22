package com.slideindex.app.widget

object WidgetPanelGridLogic {
    fun computeContentRowCount(page: WidgetPanelPage): Int {
        val maxOccupiedY = page.items.maxOfOrNull { it.y + it.spanY } ?: 0
        return maxOf(page.visibleRowCount, maxOccupiedY)
    }

    fun computeEditRowCount(page: WidgetPanelPage, bufferRows: Int = 5): Int {
        return computeContentRowCount(page) + bufferRows
    }

    fun isAreaFree(
        page: WidgetPanelPage,
        x: Int,
        y: Int,
        spanX: Int,
        spanY: Int,
        ignoreWidgetId: Int? = null,
        maxRowLimit: Int? = null,
        ignoreStackId: String? = null,
    ): Boolean {
        if (x < 0 || y < 0 || x + spanX > page.columnCount) {
            return false
        }
        if (maxRowLimit != null && y + spanY > maxRowLimit) {
            return false
        }
        for (item in page.items) {
            if (item.appWidgetId == ignoreWidgetId) continue
            if (!ignoreStackId.isNullOrBlank() && item.stackId == ignoreStackId) continue
            if (rectsOverlap(x, y, spanX, spanY, item.x, item.y, item.spanX, item.spanY)) {
                return false
            }
        }
        return true
    }

    fun findFirstFreeSlot(
        page: WidgetPanelPage,
        spanX: Int,
        spanY: Int,
        maxRowLimit: Int? = null,
    ): Pair<Int, Int>? {
        if (spanX > page.columnCount) return null
        if (maxRowLimit != null && spanY > maxRowLimit) return null
        val contentBottom = page.items.maxOfOrNull { it.y + it.spanY } ?: 0
        val searchEndExclusive = if (maxRowLimit != null) {
            (maxRowLimit - spanY + 1).coerceAtLeast(0)
        } else {
            contentBottom
        }
        for (y in 0 until searchEndExclusive) {
            for (x in 0..(page.columnCount - spanX)) {
                if (isAreaFree(page, x, y, spanX, spanY, maxRowLimit = maxRowLimit)) return x to y
            }
        }
        return if (maxRowLimit != null) null else 0 to contentBottom
    }

    fun removeItem(page: WidgetPanelPage, appWidgetId: Int): WidgetPanelPage {
        val without = page.items.filterNot { it.appWidgetId == appWidgetId }
        val updated = page.copy(items = without)
        return updated.copy(rowCount = computeContentRowCount(updated))
    }

    fun upsertItem(page: WidgetPanelPage, item: WidgetPanelItem): WidgetPanelPage {
        val without = page.items.filterNot { it.appWidgetId == item.appWidgetId }
        return page.copy(items = without + item)
    }

    /**
     * 把整页收敛到当前列数：几何夹紧 + 溢出条目重排。
     *
     * 这里**绝不能**只把越界条目的 `x` 夹进新范围。列数从 5 缩到 2 时，原来第 3~5 列
     * （x = 2、3、4）的条目会全部被夹到 x = 1，与第 2 列已有条目完全重叠；画布按
     * x/y 绝对定位、触摸只命中最上层，用户看到的就是「第 3~5 列的内容被自动删除」，
     * 而且这组重叠坐标随后会被写回设置，2 → 5 也回不来。
     *
     * 因此：
     * 1. 先做条目自身的几何合法化（跨度不超过列数、y 不为负），**不动 x**；
     * 2. 放得下（`x + spanX <= columnCount`）且不与他人重叠的条目原地不动；
     * 3. 放不下的条目按阅读顺序（y → x → 原列表下标）依次塞进新网格的第一个空位，
     *    必要时往下加行（`rowCount` 由 [computeContentRowCount] 跟着长，面板本身可滚动）；
     * 4. 返回条目顺序与原列表一致，z 序不变。
     *
     * 结果幂等：对同一页反复调用不会继续移动条目，所以它既能用在读路径（展示），
     * 也能用在写路径（落盘）。
     */
    fun fitPageToGrid(page: WidgetPanelPage): WidgetPanelPage {
        val columns = page.columnCount.coerceAtLeast(1)
        val geometryFitted = page.items.map { item ->
            item.copy(
                spanX = item.spanX.coerceIn(1, columns),
                spanY = item.spanY.coerceAtLeast(1),
                y = item.y.coerceAtLeast(0),
            )
        }
        val updated = page.copy(
            columnCount = columns,
            items = reflowOverflowItems(geometryFitted, columns),
        )
        return updated.copy(rowCount = computeContentRowCount(updated))
    }

    /**
     * 把整页内容按阅读顺序聚拢，消掉删除 / 拖走后留下的空洞（编辑态右下角「整理」）。
     *
     * 规则（与蜂窝启动器「整理」同语义）：
     * 1. 按 `y → x → 原下标` 排出阅读顺序，**条目顺序（z 序）原样保留**；
     * 2. 依次塞进「从第 0 行起、逐行从左往右扫到的第一个空位」；跨度不变，只改 x / y；
     * 3. 没有任何条目移动时**返回原对象**，调用方据此跳过落盘（幂等、零成本）。
     *
     * 与 [fitPageToGrid] 的分工：那个负责「越界 / 重叠」的合法化，读路径也会跑；
     * 这个只做用户主动点的「聚拢」，不动本来合法的页面。
     */
    fun compactPage(page: WidgetPanelPage): WidgetPanelPage {
        if (page.items.size < 2) return page
        val columns = page.columnCount.coerceAtLeast(1)
        val order = page.items.indices.sortedWith(
            compareBy<Int> { page.items[it].y }.thenBy { page.items[it].x }.thenBy { it },
        )
        val placed = ArrayList<WidgetPanelItem>(page.items.size)
        val result = arrayOfNulls<WidgetPanelItem>(page.items.size)
        var moved = false
        for (index in order) {
            val item = page.items[index]
            val clamped = item.copy(
                spanX = item.spanX.coerceIn(1, columns),
                spanY = item.spanY.coerceAtLeast(1),
            )
            val slot = firstFreeSlot(placed, columns, clamped.spanX, clamped.spanY)
                // 逻辑上不可达（网格一定有下一个空位）；兜底只为「绝不丢条目」。
                ?: (item.x to item.y)
            val placedItem = clamped.copy(x = slot.first, y = slot.second)
            if (placedItem.x != item.x || placedItem.y != item.y ||
                placedItem.spanX != item.spanX || placedItem.spanY != item.spanY
            ) {
                moved = true
            }
            result[index] = placedItem
            placed += placedItem
        }
        if (!moved) return page
        val compacted = page.copy(items = result.mapNotNull { it })
        return compacted.copy(rowCount = computeContentRowCount(compacted))
    }

    /**
     * 把越界 / 重叠的条目搬到空位，返回保持原列表顺序的新列表。
     *
     * 没有任何条目需要修时直接返回原列表：读路径（每次设置回灌 / 每次组合）都会走这里，
     * 正常页面必须零成本。
     */
    private fun reflowOverflowItems(
        items: List<WidgetPanelItem>,
        columns: Int,
    ): List<WidgetPanelItem> {
        if (items.isEmpty()) return items
        val needsRepair = items.indices.any { index ->
            val item = items[index]
            if (item.x < 0 || item.x + item.spanX > columns) {
                true
            } else {
                (0 until index).any { other ->
                    val otherItem = items[other]
                    !(item.isStacked && otherItem.stackId == item.stackId) &&
                        rectsOverlap(
                            item.x,
                            item.y,
                            item.spanX,
                            item.spanY,
                            otherItem.x,
                            otherItem.y,
                            otherItem.spanX,
                            otherItem.spanY,
                        )
                }
            }
        }
        if (!needsRepair) return items

        // 谁先占原位由阅读顺序决定（同格再按原列表下标），保证重排结果稳定可复现。
        val order = items.indices.sortedWith(
            compareBy<Int> { items[it].y }.thenBy { items[it].x }.thenBy { it },
        )
        val placed = ArrayList<WidgetPanelItem>(items.size)
        val result = arrayOfNulls<WidgetPanelItem>(items.size)
        for (index in order) {
            val item = items[index]
            val keepsSlot = item.x >= 0 && item.x + item.spanX <= columns &&
                placed.none { other ->
                    !(item.isStacked && other.stackId == item.stackId) &&
                        rectsOverlap(
                            item.x,
                            item.y,
                            item.spanX,
                            item.spanY,
                            other.x,
                            other.y,
                            other.spanX,
                            other.spanY,
                        )
                }
            val target = if (keepsSlot) {
                item
            } else {
                val slot = firstFreeSlot(placed, columns, item.spanX, item.spanY)
                if (slot != null) {
                    item.copy(x = slot.first, y = slot.second)
                } else {
                    // 逻辑上不可达（网格再窄也一定有下一行空位）；兜底只为「绝不丢条目」。
                    item.copy(x = 0, y = placed.maxOfOrNull { it.y + it.spanY } ?: 0)
                }
            }
            result[index] = target
            placed += target
        }
        return result.mapNotNull { it }
    }

    /** 从第 0 行起逐行找第一个空位；[placed] 只含本次已定位的条目。 */
    private fun firstFreeSlot(
        placed: List<WidgetPanelItem>,
        columns: Int,
        spanX: Int,
        spanY: Int,
    ): Pair<Int, Int>? {
        val maxX = (columns - spanX).coerceAtLeast(0)
        val contentBottom = placed.maxOfOrNull { it.y + it.spanY } ?: 0
        // 已有内容下方再加 placed.size 行一定放得下，循环因此有硬上界。
        val lastRow = contentBottom + placed.size + spanY
        for (y in 0..lastRow) {
            for (x in 0..maxX) {
                val free = placed.none {
                    rectsOverlap(x, y, spanX, spanY, it.x, it.y, it.spanX, it.spanY)
                }
                if (free) return x to y
            }
        }
        return null
    }

    private data class MoveUnit(
        val key: String,
        val isStack: Boolean,
        val stackId: String,
        val itemIds: Set<Int>,
        var left: Int,
        var top: Int,
        val spanX: Int,
        val spanY: Int,
        val origLeft: Int,
        val origTop: Int,
    ) {
        val right: Int get() = left + spanX
        val bottom: Int get() = top + spanY
    }

    private fun buildMoveUnits(page: WidgetPanelPage): MutableList<MoveUnit> {
        val units = mutableListOf<MoveUnit>()
        val seenStacks = mutableSetOf<String>()
        for (item in page.items) {
            if (item.isStacked) {
                if (!seenStacks.add(item.stackId)) continue
                val bounds = WidgetPanelStackLogic.stackBounds(page, item.stackId) ?: continue
                val ids = page.items.filter { it.stackId == item.stackId }.mapTo(mutableSetOf()) { it.appWidgetId }
                units.add(
                    MoveUnit(
                        key = "stk:${item.stackId}",
                        isStack = true,
                        stackId = item.stackId,
                        itemIds = ids,
                        left = bounds.left,
                        top = bounds.top,
                        spanX = bounds.spanX,
                        spanY = bounds.spanY,
                        origLeft = bounds.left,
                        origTop = bounds.top,
                    ),
                )
            } else {
                units.add(
                    MoveUnit(
                        key = "itm:${item.appWidgetId}",
                        isStack = false,
                        stackId = "",
                        itemIds = setOf(item.appWidgetId),
                        left = item.x,
                        top = item.y,
                        spanX = item.spanX,
                        spanY = item.spanY,
                        origLeft = item.x,
                        origTop = item.y,
                    ),
                )
            }
        }
        return units
    }

    private fun applyUnitsToPage(page: WidgetPanelPage, units: List<MoveUnit>): WidgetPanelPage {
        val deltaByItemId = mutableMapOf<Int, Pair<Int, Int>>()
        for (u in units) {
            val dx = u.left - u.origLeft
            val dy = u.top - u.origTop
            if (dx != 0 || dy != 0) {
                for (id in u.itemIds) {
                    deltaByItemId[id] = dx to dy
                }
            }
        }
        if (deltaByItemId.isEmpty()) return page
        return page.copy(
            items = page.items.map { item ->
                val d = deltaByItemId[item.appWidgetId]
                if (d != null) item.copy(x = item.x + d.first, y = item.y + d.second) else item
            },
        )
    }

    private fun unitsOverlap(a: MoveUnit, b: MoveUnit): Boolean =
        rectsOverlap(a.left, a.top, a.spanX, a.spanY, b.left, b.top, b.spanX, b.spanY)

    private fun cloneUnits(units: List<MoveUnit>): MutableList<MoveUnit> =
        units.mapTo(mutableListOf()) { it.copy() }

    /**
     * 经典的 `react-grid-layout` / `Gridstack` 级联推开 + 腾空自动上浮求解：
     * 1. [preferPushUp] == false：先将冲突项向下连锁推开，再让其余项向原空位上浮填补；
     * 2. [preferPushUp] == true：先将冲突项向上连锁推开（适合拖到底部时把底部项顶进上方空位）。
     */
    private fun solveCascade(
        baseUnits: List<MoveUnit>,
        dragKey: String,
        targetLeft: Int,
        targetTop: Int,
        rowLimit: Int,
        preferPushUp: Boolean,
    ): List<MoveUnit>? {
        val units = cloneUnits(baseUnits)
        val dragged = units.firstOrNull { it.key == dragKey } ?: return null
        dragged.left = targetLeft
        dragged.top = targetTop

        val resolved = mutableSetOf(dragKey)
        val queue = ArrayDeque<MoveUnit>()
        queue.add(dragged)

        var safety = 0
        while (queue.isNotEmpty() && safety < 200) {
            safety++
            val blocker = queue.removeFirst()
            val conflicts = units
                .filter { it.key != blocker.key && unitsOverlap(blocker, it) }
                .sortedWith(
                    if (preferPushUp) {
                        compareByDescending<MoveUnit> { it.top }.thenBy { it.left }
                    } else {
                        compareBy<MoveUnit> { it.top }.thenBy { it.left }
                    },
                )
            for (other in conflicts) {
                if (other.key == dragKey) return null
                val nextTop = if (preferPushUp) {
                    blocker.top - other.spanY
                } else {
                    blocker.bottom
                }
                if (nextTop < 0 || nextTop + other.spanY > rowLimit) {
                    return null
                }
                if (other.top != nextTop) {
                    other.top = nextTop
                    queue.add(other)
                    resolved.add(other.key)
                }
            }
        }

        if (units.any { it.top < 0 || it.bottom > rowLimit }) return null

        // 若是向下推开方案，让非被拖组件在可行范围内向上补齐被拖组件腾出的空隙。
        if (!preferPushUp) {
            val others = units
                .filter { it.key != dragKey }
                .sortedWith(compareBy<MoveUnit> { it.top }.thenBy { it.left })
            for (u in others) {
                while (u.top > 0) {
                    u.top--
                    if (units.any { it.key != u.key && unitsOverlap(u, it) }) {
                        u.top++
                        break
                    }
                }
            }
        }

        return if (units.any { it.top < 0 || it.bottom > rowLimit }) null else units
    }

    /** 兜底：若严格同列推开无解，在 `rowLimit` 内为冲突项逐个寻找最近可用空位。 */
    private fun solveNearestFreeSlots(
        baseUnits: List<MoveUnit>,
        dragKey: String,
        targetLeft: Int,
        targetTop: Int,
        colCount: Int,
        rowLimit: Int,
    ): List<MoveUnit>? {
        val units = cloneUnits(baseUnits)
        val dragged = units.firstOrNull { it.key == dragKey } ?: return null
        dragged.left = targetLeft
        dragged.top = targetTop

        val conflicts = units
            .filter { it.key != dragKey && unitsOverlap(dragged, it) }
            .sortedWith(compareBy<MoveUnit> { it.top }.thenBy { it.left })
        val placed = units.filter { it.key != dragKey && conflicts.none { c -> c.key == it.key } }.toMutableList()
        placed.add(dragged)

        for (c in conflicts) {
            var bestSlot: Pair<Int, Int>? = null
            var bestDist = Int.MAX_VALUE
            val maxY = (rowLimit - c.spanY).coerceAtLeast(0)
            val maxX = (colCount - c.spanX).coerceAtLeast(0)
            for (y in 0..maxY) {
                for (x in 0..maxX) {
                    val collides = placed.any {
                        rectsOverlap(x, y, c.spanX, c.spanY, it.left, it.top, it.spanX, it.spanY)
                    }
                    if (!collides) {
                        val dist = kotlin.math.abs(x - c.origLeft) + kotlin.math.abs(y - c.origTop)
                        if (dist < bestDist) {
                            bestDist = dist
                            bestSlot = x to y
                        }
                    }
                }
            }
            val slot = bestSlot ?: return null
            c.left = slot.first
            c.top = slot.second
            placed.add(c)
        }
        return units
    }

    fun moveItemWithAutoSwapOrShift(
        page: WidgetPanelPage,
        targetItem: WidgetPanelItem,
        targetX: Int,
        targetY: Int,
    ): WidgetPanelPage {
        val units = buildMoveUnits(page)
        val dragKey = if (targetItem.isStacked) "stk:${targetItem.stackId}" else "itm:${targetItem.appWidgetId}"
        val dragged = units.firstOrNull { it.key == dragKey } ?: return page

        val offsetFromLeft = targetItem.x - dragged.origLeft
        val offsetFromTop = targetItem.y - dragged.origTop
        val rowLimit = maxOf(page.rowCount, page.visibleRowCount).coerceAtLeast(1)
        val clampedLeft = (targetX - offsetFromLeft).coerceIn(0, (page.columnCount - dragged.spanX).coerceAtLeast(0))
        val clampedTop = (targetY - offsetFromTop).coerceIn(0, (rowLimit - dragged.spanY).coerceAtLeast(0))

        if (clampedLeft == dragged.origLeft && clampedTop == dragged.origTop) return page

        // 快捷路径：目标格完全空闲，直接落位（并保留其余组件原地不动）。
        val directlyFree = units.none {
            it.key != dragKey &&
                rectsOverlap(clampedLeft, clampedTop, dragged.spanX, dragged.spanY, it.left, it.top, it.spanX, it.spanY)
        }
        if (directlyFree) {
            dragged.left = clampedLeft
            dragged.top = clampedTop
            return applyUnitsToPage(page, units)
        }

        // 快捷路径：与单个同尺寸非堆叠组件直接 1 对 1 互换。
        val directConflicts = units.filter {
            it.key != dragKey &&
                rectsOverlap(clampedLeft, clampedTop, dragged.spanX, dragged.spanY, it.left, it.top, it.spanX, it.spanY)
        }
        if (!dragged.isStack && directConflicts.size == 1) {
            val other = directConflicts.first()
            if (!other.isStack && other.spanX == dragged.spanX && other.spanY == dragged.spanY) {
                dragged.left = clampedLeft
                dragged.top = clampedTop
                other.left = dragged.origLeft
                other.top = dragged.origTop
                return applyUnitsToPage(page, units)
            }
        }

        // 成熟网格求解：拖向下方时优先尝试「向上推开」（可将底部组件顶进上方空位），
        // 再尝试「向下级联推开 + 自动上浮」，最后兜底按曼哈顿距离找最近空位。
        val movingDown = clampedTop > dragged.origTop
        val candidates = listOfNotNull(
            solveCascade(units, dragKey, clampedLeft, clampedTop, rowLimit, preferPushUp = movingDown),
            solveCascade(units, dragKey, clampedLeft, clampedTop, rowLimit, preferPushUp = !movingDown),
            solveNearestFreeSlots(units, dragKey, clampedLeft, clampedTop, page.columnCount, rowLimit),
        )
        val best = candidates.firstOrNull() ?: return page
        return applyUnitsToPage(page, best)
    }

    private fun rectsOverlap(
        x1: Int,
        y1: Int,
        w1: Int,
        h1: Int,
        x2: Int,
        y2: Int,
        w2: Int,
        h2: Int,
    ): Boolean {
        return x1 < x2 + w2 && x1 + w1 > x2 && y1 < y2 + h2 && y1 + h1 > y2
    }
}
