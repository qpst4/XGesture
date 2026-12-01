package com.slideindex.app.ui.honeycomb

import androidx.compose.ui.geometry.Offset
import com.slideindex.app.launcher.QuickLauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 蜂窝自由摆放的编辑逻辑：拖动时邻居实时让位、整理按视觉顺序收拢。
 *
 * 回归点：被拖的图标严格跟手；邻居只在自己与别人重叠时被推开；
 * 无论怎么拖，最终都不会有两个图标叠在一起。
 */
class HoneycombLayoutTest {

    private fun item(label: String, x: Float, y: Float): QuickLauncherItem =
        QuickLauncherItem.app("pkg.$label", label).copy(posX = x, posY = y)

    @Test
    fun liveArrangement_keepsDraggedIconUnderTheFinger() {
        val items = listOf(item("a", 0f, 0f), item("b", 3f, 0f))

        val positions = liveArrangement(items, dragIndex = 1, dragX = 1.4f, dragY = -0.6f)

        assertEquals(1.4f, positions[1].x, 0.001f)
        assertEquals(-0.6f, positions[1].y, 0.001f)
    }

    @Test
    fun liveArrangement_pushesNeighbourOutOfTheWay() {
        val items = listOf(item("a", 0f, 0f), item("b", 3f, 0f))

        val positions = liveArrangement(items, dragIndex = 1, dragX = 0.1f, dragY = 0f)

        val distance = hypot(
            (positions[0].x - positions[1].x).toDouble(),
            (positions[0].y - positions[1].y).toDouble(),
        )
        assertTrue("邻居应该被推开，实际距离 $distance", distance >= 0.95)
    }

    @Test
    fun liveArrangement_neverLeavesOverlaps() {
        val items = listOf(
            item("a", 0f, 0f),
            item("b", 1f, 0f),
            item("c", 0f, 1f),
            item("d", 1f, 1f),
        )

        val positions = liveArrangement(items, dragIndex = 2, dragX = 0.2f, dragY = 0.2f)

        for (first in positions.indices) {
            for (second in first + 1 until positions.size) {
                val distance = hypot(
                    (positions[first].x - positions[second].x).toDouble(),
                    (positions[first].y - positions[second].y).toDouble(),
                )
                assertTrue("$first/$second 距离 $distance", distance >= 0.9)
            }
        }
    }

    @Test
    fun liveArrangement_clampsDraggedIconInsideBounds() {
        val items = listOf(item("a", 0f, 0f), item("b", 1f, 0f))

        val positions = liveArrangement(items, dragIndex = 1, dragX = 99f, dragY = 0f)

        assertTrue(hypot(positions[1].x.toDouble(), positions[1].y.toDouble()) <= 4.01)
    }

    @Test
    fun tidy_preservesVisualOrderAndClosesGaps() {
        val items = listOf(
            item("far-bottom", 0f, 3f),
            item("center", 0f, 0f),
            item("far-right", 3f, 0f),
        )

        val tidied = tidyHoneycomb(items)

        // 由近到远：center -> far-right(角度 0) -> far-bottom(角度 90)
        assertEquals(listOf("center", "far-right", "far-bottom"), tidied.map { it.label })
        assertEquals(0f, tidied[0].posX, 0.001f)
        assertEquals(0f, tidied[0].posY, 0.001f)
        assertEquals(0.5f, tidied[1].posX, 0.001f)
        assertEquals(-0.866f, tidied[1].posY, 0.001f)
        assertEquals(1f, tidied[2].posX, 0.001f)
        assertEquals(0f, tidied[2].posY, 0.001f)
    }

    @Test
    fun tidy_keepsEveryItemAndAvoidsOverlap() {
        val items = (0 until 9).map { index -> item("i$index", index * 0.3f, index * 0.2f) }

        val tidied = tidyHoneycomb(items)

        assertEquals(items.map { it.label }.toSet(), tidied.map { it.label }.toSet())
        for (first in tidied.indices) {
            for (second in first + 1 until tidied.size) {
                val distance = hypot(
                    (tidied[first].posX - tidied[second].posX).toDouble(),
                    (tidied[first].posY - tidied[second].posY).toDouble(),
                )
                assertTrue("overlap at $first/$second", distance >= 0.99)
            }
        }
    }

    @Test
    fun emptyInput_isNoOp() {
        assertTrue(liveArrangement(emptyList(), dragIndex = 0, dragX = 1f, dragY = 1f).isEmpty())
        assertTrue(tidyHoneycomb(emptyList()).isEmpty())
    }

    @Test
    fun liveArrangement_returnsOnePositionPerItem() {
        val items = listOf(item("a", 0f, 0f), item("b", 2f, 0f), item("c", 0f, 2f))

        val positions = liveArrangement(items, dragIndex = 0, dragX = 0.4f, dragY = 0.4f)

        assertEquals(items.size, positions.size)
        assertTrue(positions.all { it is Offset })
    }
}
