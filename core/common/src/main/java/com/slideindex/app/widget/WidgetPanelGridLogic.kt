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

    private fun translateStack(
        items: List<WidgetPanelItem>,
        stackId: String,
        dx: Int,
        dy: Int,
    ): List<WidgetPanelItem> {
        if (stackId.isBlank() || (dx == 0 && dy == 0)) return items
        return items.map { item ->
            if (item.stackId == stackId) item.copy(x = item.x + dx, y = item.y + dy) else item
        }
    }

    fun moveItemWithAutoSwapOrShift(
        page: WidgetPanelPage,
        targetItem: WidgetPanelItem,
        targetX: Int,
        targetY: Int,
    ): WidgetPanelPage {
        val ignoreStackId = targetItem.stackId.takeIf { it.isNotBlank() }
        val unionBounds = if (targetItem.isStacked) {
            WidgetPanelStackLogic.stackBounds(page, targetItem.stackId)
        } else {
            null
        }
        val moveSpanX = unionBounds?.spanX ?: targetItem.spanX
        val moveSpanY = unionBounds?.spanY ?: targetItem.spanY
        val originLeft = unionBounds?.left ?: targetItem.x
        val originTop = unionBounds?.top ?: targetItem.y
        val offsetFromLeft = targetItem.x - originLeft
        val offsetFromTop = targetItem.y - originTop
        val rowLimit = maxOf(page.rowCount, page.visibleRowCount).coerceAtLeast(1)
        val clampedLeft = (targetX - offsetFromLeft).coerceIn(0, (page.columnCount - moveSpanX).coerceAtLeast(0))
        val clampedTop = (targetY - offsetFromTop).coerceIn(0, (rowLimit - moveSpanY).coerceAtLeast(0))
        val dx = clampedLeft - originLeft
        val dy = clampedTop - originTop
        val clampedX = targetItem.x + dx
        val clampedY = targetItem.y + dy

        if (dx == 0 && dy == 0) return page

        if (isAreaFree(
                page = page,
                x = clampedLeft,
                y = clampedTop,
                spanX = moveSpanX,
                spanY = moveSpanY,
                ignoreWidgetId = targetItem.appWidgetId,
                maxRowLimit = rowLimit,
                ignoreStackId = ignoreStackId,
            )
        ) {
            return if (targetItem.isStacked) {
                page.copy(items = translateStack(page.items, targetItem.stackId, dx, dy))
            } else {
                upsertItem(page, targetItem.copy(x = clampedX, y = clampedY))
            }
        }

        // Find overlapping items (excluding own stack siblings)
        val overlapping = page.items.filter {
            it.appWidgetId != targetItem.appWidgetId &&
                !(targetItem.isStacked && it.stackId == targetItem.stackId) &&
                rectsOverlap(clampedLeft, clampedTop, moveSpanX, moveSpanY, it.x, it.y, it.spanX, it.spanY)
        }

        // 1-to-1 exact swap if single overlap matches span and neither side is a multi-item stack
        if (!targetItem.isStacked && overlapping.size == 1) {
            val other = overlapping.first()
            if (!other.isStacked && other.spanX == targetItem.spanX && other.spanY == targetItem.spanY) {
                val updatedItems = page.items.map { item ->
                    when (item.appWidgetId) {
                        targetItem.appWidgetId -> item.copy(x = clampedX, y = clampedY)
                        other.appWidgetId -> item.copy(x = targetItem.x, y = targetItem.y)
                        else -> item
                    }
                }
                return page.copy(items = updatedItems)
            }
        }

        // General push / shift to next free slot using uniform delta for stacks
        val baseItems = if (targetItem.isStacked) {
            translateStack(page.items, targetItem.stackId, dx, dy)
        } else {
            page.items.filterNot { it.appWidgetId == targetItem.appWidgetId } +
                targetItem.copy(x = clampedX, y = clampedY)
        }
        var tempPage = page.copy(items = baseItems)
        val remainingItems = tempPage.items.toMutableList()
        val shiftedStackIds = mutableSetOf<String>()
        for (overlap in overlapping) {
            if (overlap.isStacked && !shiftedStackIds.add(overlap.stackId)) continue
            val overlapBounds = if (overlap.isStacked) {
                WidgetPanelStackLogic.stackBounds(tempPage, overlap.stackId)
            } else {
                null
            }
            val oSpanX = overlapBounds?.spanX ?: overlap.spanX
            val oSpanY = overlapBounds?.spanY ?: overlap.spanY
            val oLeft = overlapBounds?.left ?: overlap.x
            val oTop = overlapBounds?.top ?: overlap.y
            val pageWithoutOverlap = tempPage.copy(
                items = remainingItems.filterNot {
                    it.appWidgetId == overlap.appWidgetId ||
                        (overlap.isStacked && it.stackId == overlap.stackId)
                },
            )
            val freeSlot = findFirstFreeSlot(pageWithoutOverlap, oSpanX, oSpanY, maxRowLimit = rowLimit)
            if (freeSlot != null) {
                val nextList = if (overlap.isStacked) {
                    translateStack(remainingItems, overlap.stackId, freeSlot.first - oLeft, freeSlot.second - oTop)
                } else {
                    remainingItems.map { item ->
                        if (item.appWidgetId == overlap.appWidgetId) {
                            item.copy(x = freeSlot.first, y = freeSlot.second)
                        } else {
                            item
                        }
                    }
                }
                remainingItems.clear()
                remainingItems.addAll(nextList)
                tempPage = tempPage.copy(items = remainingItems)
            } else {
                return page
            }
        }
        return tempPage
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
