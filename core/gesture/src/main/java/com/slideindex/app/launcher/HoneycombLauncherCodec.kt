package com.slideindex.app.launcher

import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 蜂窝启动器的布局编码：条目 + 自己的相对坐标（单位 = pitch）。
 *
 * 存储格式是一个字符串，按顺序拼接每个条目：
 * `@<x>@<y>@<itemEncodedLength>@<itemEncoded>`。
 * 长度前缀让解析与条目内容完全无关（label / payload 里出现任何分隔符都不会串位）。
 *
 * 兼容两种旧格式：
 * - 上一版的槽位号格式 `@<slot>@<len>@<item>`：按环形枚举换算出坐标；
 * - 更早的通用格式（以类型 id 数字开头、没有 `@`）：按列表顺序摆成环形。
 */
object HoneycombLauncherCodec {
    private const val MARKER = '@'

    /** 两个图标的最小圆心距（单位 pitch）；pitch 已含间距，1.0 保证既不重叠也不贴死。 */
    const val MIN_DISTANCE = 1.0f

    /** 允许摆放的最大半径（单位 pitch），超出会被拉回边界。 */
    const val MAX_RADIUS = 4.0f

    /** 环形格子间距是 √3/2 的浮点近似，判定"占位"时留一点误差，别把合法邻居当重叠。 */
    private const val OVERLAP_EPSILON = 1e-3f

    fun encodeAll(items: List<QuickLauncherItem>): Set<String> {
        if (items.isEmpty()) return emptySet()
        val body = StringBuilder(items.size * 40)
        for (item in resolvePositions(items)) {
            val encoded = QuickLauncherItemCodec.encode(item)
            body.append(MARKER).append(format(item.posX))
                .append(MARKER).append(format(item.posY))
                .append(MARKER).append(encoded.length)
                .append(MARKER).append(encoded)
        }
        return setOf(body.toString())
    }

    fun decodeAll(raw: Set<String>): List<QuickLauncherItem> {
        if (raw.isEmpty()) return emptyList()
        val blob = if (raw.size == 1) raw.first() else raw.joinToString("\u001F")
        val items = when {
            blob.startsWith(MARKER) -> decodeMarked(blob)
            else -> QuickLauncherItemCodec.decodeAll(raw)
        }
        return resolvePositions(items)
    }

    /**
     * 只给"还没有坐标"的条目补位，**绝不移动已有坐标**。
     *
     * 保存、读取都走这里：删除、改名、列表重排都不会让别的图标换位置；
     * 两个图标真的重叠也保持原样（由用户自己拖开，或点「整理」）。
     * 补位优先填最靠中心的空位：有洞先填洞，没洞才向外长。
     */
    fun resolvePositions(items: List<QuickLauncherItem>): List<QuickLauncherItem> {
        if (items.isEmpty()) return items
        if (items.all { it.hasPosition }) return items
        val occupied = items.filter { it.hasPosition }.map { it.posX to it.posY }.toMutableList()
        val resolved = ArrayList<QuickLauncherItem>(items.size)
        var changed = false
        for (item in items) {
            if (item.hasPosition) {
                resolved.add(item)
                continue
            }
            val spot = nearestFreeSpot(occupied, 0f, 0f)
            occupied.add(spot)
            resolved.add(item.copy(posX = spot.first, posY = spot.second))
            changed = true
        }
        return if (changed) resolved else items
    }

    /** 离 [desiredX], [desiredY] 最近的空位：落点被占时向外螺旋搜索。 */
    fun nearestFreeSpot(
        occupied: List<Pair<Float, Float>>,
        desiredX: Float,
        desiredY: Float,
    ): Pair<Float, Float> {
        val start = clampToBounds(desiredX, desiredY)
        if (isFree(occupied, start.first, start.second)) return start
        var radius = 0.1f
        while (radius <= MAX_RADIUS * 2f) {
            var degrees = 0
            while (degrees < 360) {
                val radians = Math.toRadians(degrees.toDouble())
                val x = start.first + (radius * Math.cos(radians)).toFloat()
                val y = start.second + (radius * Math.sin(radians)).toFloat()
                if (hypot(x, y) <= MAX_RADIUS && isFree(occupied, x, y)) {
                    return x to y
                }
                degrees += 15
            }
            radius += 0.1f
        }
        return start
    }

    fun clampToBounds(x: Float, y: Float): Pair<Float, Float> {
        val distance = hypot(x, y)
        if (!distance.isFinite()) return 0f to 0f
        if (distance <= MAX_RADIUS) return x to y
        val scale = MAX_RADIUS / distance
        return x * scale to y * scale
    }

    private fun isFree(occupied: List<Pair<Float, Float>>, x: Float, y: Float): Boolean =
        occupied.none { distance(it.first, it.second, x, y) < MIN_DISTANCE - OVERLAP_EPSILON }

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float =
        hypot((x1 - x2).toDouble(), (y1 - y2).toDouble()).toFloat()

    private fun format(value: Float): String {
        if (!value.isFinite()) return "NaN"
        return (value * 1000f).roundToInt().let { it / 1000f }.toString()
    }

    /**
     * 解析带 `@` 前缀的两种格式：新的是 `@x@y@len@item`，旧的是 `@slot@len@item`。
     * 逐个条目尝试，解析不了就退回旧格式，两种可以混在同一个字符串里。
     */
    private fun decodeMarked(blob: String): List<QuickLauncherItem> {
        val items = ArrayList<QuickLauncherItem>()
        var index = 0
        while (index < blob.length) {
            if (blob[index] != MARKER) break
            val parsed = parsePositionEntry(blob, index) ?: parseSlotEntry(blob, index) ?: break
            items.add(parsed.first)
            index = parsed.second
        }
        return items
    }

    private fun parsePositionEntry(blob: String, start: Int): Pair<QuickLauncherItem, Int>? {
        var cursor = start
        if (cursor >= blob.length || blob[cursor] != MARKER) return null
        cursor++
        val xEnd = blob.indexOf(MARKER, cursor)
        if (xEnd < 0) return null
        val x = blob.substring(cursor, xEnd).toFloatOrNull() ?: return null
        val yEnd = blob.indexOf(MARKER, xEnd + 1)
        if (yEnd < 0) return null
        val y = blob.substring(xEnd + 1, yEnd).toFloatOrNull() ?: return null
        val lengthEnd = blob.indexOf(MARKER, yEnd + 1)
        if (lengthEnd < 0) return null
        val length = blob.substring(yEnd + 1, lengthEnd).toIntOrNull() ?: return null
        val itemStart = lengthEnd + 1
        val itemEnd = itemStart + length
        if (length < 0 || itemEnd > blob.length) return null
        val item = QuickLauncherItemCodec.decode(blob.substring(itemStart, itemEnd)) ?: return null
        return item.copy(posX = x, posY = y) to itemEnd
    }

    private fun parseSlotEntry(blob: String, start: Int): Pair<QuickLauncherItem, Int>? {
        var cursor = start
        if (cursor >= blob.length || blob[cursor] != MARKER) return null
        cursor++
        val slotEnd = blob.indexOf(MARKER, cursor)
        if (slotEnd < 0) return null
        val slot = blob.substring(cursor, slotEnd).toIntOrNull() ?: return null
        val lengthEnd = blob.indexOf(MARKER, slotEnd + 1)
        if (lengthEnd < 0) return null
        val length = blob.substring(slotEnd + 1, lengthEnd).toIntOrNull() ?: return null
        val itemStart = lengthEnd + 1
        val itemEnd = itemStart + length
        if (length < 0 || itemEnd > blob.length) return null
        val item = QuickLauncherItemCodec.decode(blob.substring(itemStart, itemEnd)) ?: return null
        val spot = ringPosition(slot)
        return item.copy(posX = spot.first, posY = spot.second) to itemEnd
    }

    /** 环形枚举里第 [slot] 个格子的坐标（pitch = 1）。 */
    private fun ringPosition(slot: Int): Pair<Float, Float> {
        if (slot <= 0) return 0f to 0f
        var ring = 1
        while (true) {
            val base = 3 * ring * (ring - 1) + 1
            if (slot < base + 6 * ring) {
                val cells = ringCells(ring)
                return cells[slot - base]
            }
            ring++
        }
    }

    private fun ringCells(ring: Int): List<Pair<Float, Float>> {
        val cells = ArrayList<Pair<Float, Float>>(6 * ring)
        for (axialQ in -ring..ring) {
            for (axialR in -ring..ring) {
                if ((kotlin.math.abs(axialQ) + kotlin.math.abs(axialR) + kotlin.math.abs(axialQ + axialR)) / 2 != ring) {
                    continue
                }
                val x = axialQ + axialR * 0.5f
                val y = axialR * 0.8660254f
                cells.add(x to y)
            }
        }
        cells.sortBy { angleFromTop(it.first, it.second) }
        return cells
    }

    private fun angleFromTop(x: Float, y: Float): Double {
        val angle = Math.atan2(x.toDouble(), -y.toDouble())
        return if (angle < 0) angle + Math.PI * 2 else angle
    }
}
