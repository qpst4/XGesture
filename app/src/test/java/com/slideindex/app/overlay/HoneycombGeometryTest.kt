package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 蜂窝槽位几何：位置只由「第几个」决定，与总数无关。
 *
 * 回归点：旧实现每次按总数重选行型 + 质心平移 + 按半径重排，
 * 加一个图标就会让已有图标整体换位（7→8 时 7/7 都动，最大约 2.2 个 pitch）。
 */
class HoneycombGeometryTest {

    private val pitch = 100f

    @Test
    fun appendingSlot_keepsAllExistingSlots() {
        for (count in 1 until 60) {
            val before = HoneycombGeometry.layoutSlots(count, pitch)
            val after = HoneycombGeometry.layoutSlots(count + 1, pitch)

            assertEquals(count, before.size)
            assertEquals(count + 1, after.size)
            for (index in 0 until count) {
                assertEquals("count=$count index=$index x", before[index].x, after[index].x, 0f)
                assertEquals("count=$count index=$index y", before[index].y, after[index].y, 0f)
            }
        }
    }

    @Test
    fun firstSlot_isAtOrigin() {
        val slots = HoneycombGeometry.layoutSlots(12, pitch)

        assertEquals(0f, slots[0].x, 0f)
        assertEquals(0f, slots[0].y, 0f)
    }

    @Test
    fun ringBoundaryCounts_fillWholeRings() {
        val boundaries = mapOf(1 to 0, 7 to 1, 19 to 2, 37 to 3)

        for ((count, ring) in boundaries) {
            val slots = HoneycombGeometry.layoutSlots(count, pitch)
            val farthest = slots.maxOf { hypot(it.x.toDouble(), it.y.toDouble()) }

            assertEquals(count, slots.size)
            assertEquals(ring * pitch.toDouble(), farthest, pitch * 0.01)
        }
    }

    @Test
    fun slots_areUnique() {
        val slots = HoneycombGeometry.layoutSlots(60, pitch)
        val unique = slots.map { it.x to it.y }.toSet()

        assertEquals(slots.size, unique.size)
    }

    @Test
    fun fullRings_areCenteredOnOrigin() {
        for (count in listOf(1, 7, 19, 37)) {
            val slots = HoneycombGeometry.layoutSlots(count, pitch)

            assertEquals(0.0, slots.sumOf { it.x.toDouble() }, 0.01)
            assertEquals(0.0, slots.sumOf { it.y.toDouble() }, 0.01)
        }
    }

    @Test
    fun neighbourSpacing_isPitch() {
        val slots = HoneycombGeometry.layoutSlots(37, pitch)
        var minimum = Double.MAX_VALUE

        for (first in slots.indices) {
            for (second in first + 1 until slots.size) {
                val distance = hypot(
                    (slots[first].x - slots[second].x).toDouble(),
                    (slots[first].y - slots[second].y).toDouble(),
                )
                if (distance < minimum) minimum = distance
            }
        }

        assertEquals(pitch.toDouble(), minimum, pitch * 0.01)
    }

    @Test
    fun layoutIsDeterministic() {
        val first = HoneycombGeometry.layoutSlots(23, 73.5f)
        val second = HoneycombGeometry.layoutSlots(23, 73.5f)

        assertEquals(first.size, second.size)
        for (index in first.indices) {
            assertEquals(first[index].x, second[index].x, 0f)
            assertEquals(first[index].y, second[index].y, 0f)
        }
    }

    @Test
    fun emptyInputs_produceNoSlots() {
        assertTrue(HoneycombGeometry.layoutSlots(0, pitch).isEmpty())
        assertTrue(HoneycombGeometry.layoutSlots(-3, pitch).isEmpty())
        assertTrue(HoneycombGeometry.layoutSlots(5, 0f).isEmpty())
    }
}
