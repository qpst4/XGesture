package com.slideindex.app.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 蜂窝自由摆放的编码 + 落位规则。
 *
 * 回归点：坐标跟着条目走（不随列表顺序变）；没摆过的条目补空位但不动已有的；
 * 旧格式（无坐标 / 槽位号）升级后仍能读出来。
 */
class HoneycombLauncherCodecTest {

    private fun item(packageName: String, x: Float = Float.NaN, y: Float = Float.NaN): QuickLauncherItem =
        QuickLauncherItem.app(packageName, packageName).copy(posX = x, posY = y)

    @Test
    fun roundTrip_keepsItemsAndPositions() {
        val items = listOf(
            item("a", 0f, 0f),
            item("b", -1.5f, 2.25f),
            item("c", 3.125f, -0.5f),
        )

        val decoded = HoneycombLauncherCodec.decodeAll(HoneycombLauncherCodec.encodeAll(items))

        assertEquals(listOf("a", "b", "c"), decoded.map { it.payload })
        assertEquals(listOf(0f, -1.5f, 3.125f), decoded.map { it.posX })
        assertEquals(listOf(0f, 2.25f, -0.5f), decoded.map { it.posY })
    }

    @Test
    fun legacyBlobWithoutPositions_getsPlacedWithoutOverlap() {
        val legacy = QuickLauncherItemCodec.encodeAll(
            listOf(item("a"), item("b"), item("c"), item("d")),
        )

        val decoded = HoneycombLauncherCodec.decodeAll(legacy)

        assertEquals(4, decoded.size)
        assertTrue(decoded.all { it.hasPosition })
        assertNoOverlap(decoded)
    }

    @Test
    fun legacySlotBlob_isMigratedToRingPositions() {
        val items = listOf(item("a", 0f, 0f), item("b", 1f, 0f), item("c", 0.5f, 0.86f))
        // 上一版格式：@slot@len@item
        val body = items.mapIndexed { index, entry ->
            val encoded = QuickLauncherItemCodec.encode(entry)
            "@$index@${encoded.length}@$encoded"
        }.joinToString("")

        val decoded = HoneycombLauncherCodec.decodeAll(setOf(body))

        assertEquals(3, decoded.size)
        assertEquals(0f, decoded[0].posX, 0.001f)
        assertEquals(0f, decoded[0].posY, 0.001f)
        assertTrue(decoded[1].hasPosition && decoded[2].hasPosition)
        assertNoOverlap(decoded)
    }

    @Test
    fun placedItems_areNotMovedByUnplacedOnes() {
        val items = listOf(
            item("a", 0f, 0f),
            item("b", 2f, 0f),
            item("c", Float.NaN, Float.NaN),
        )

        val resolved = HoneycombLauncherCodec.resolvePositions(items)

        assertEquals(0f, resolved[0].posX, 0f)
        assertEquals(2f, resolved[1].posX, 0f)
        assertTrue(resolved[2].hasPosition)
        assertNoOverlap(resolved)
    }

    /**
     * 回归点：保存/读取都**不许**搬动已有坐标——否则删掉一个图标后，
     * 别的图标会被"重新落位"，看起来就像自动补位。
     */
    @Test
    fun existingPositions_areNeverMoved() {
        val items = listOf(
            item("a", 0f, 0f),
            item("b", 0f, 0f),
            item("c", 9f, 9f),
        )

        val resolved = HoneycombLauncherCodec.resolvePositions(items)

        assertEquals(0f, resolved[0].posX, 0f)
        assertEquals(0f, resolved[1].posX, 0f)
        assertEquals(9f, resolved[2].posX, 0f)
        assertEquals(9f, resolved[2].posY, 0f)
    }

    @Test
    fun encodeRoundTrip_doesNotMoveExistingPositions() {
        val items = listOf(item("a", 0f, 0f), item("b", 0f, 0f), item("c", 2f, 2f))

        val decoded = HoneycombLauncherCodec.decodeAll(HoneycombLauncherCodec.encodeAll(items))

        assertEquals(listOf(0f, 0f, 2f), decoded.map { it.posX })
        assertEquals(listOf(0f, 0f, 2f), decoded.map { it.posY })
    }

    @Test
    fun nearestFreeSpot_avoidsExistingIcon() {
        val occupied = listOf(0f to 0f)

        val spot = HoneycombLauncherCodec.nearestFreeSpot(occupied, 0.1f, 0f)

        assertTrue(hypot(spot.first.toDouble(), spot.second.toDouble()) >= HoneycombLauncherCodec.MIN_DISTANCE - 0.01)
    }

    @Test
    fun dropOutsideBounds_isClampedInside() {
        val spot = HoneycombLauncherCodec.nearestFreeSpot(emptyList(), 99f, 0f)

        assertEquals(HoneycombLauncherCodec.MAX_RADIUS, hypot(spot.first.toDouble(), spot.second.toDouble()).toFloat(), 0.01f)
    }

    @Test
    fun renamingKeepsPosition() {
        val stored = listOf(item("a", 1.25f, -2.5f))
        val decoded = HoneycombLauncherCodec.decodeAll(HoneycombLauncherCodec.encodeAll(stored))

        val renamed = decoded.map { it.copy(label = "新名字") }

        assertEquals(1.25f, renamed.single().posX, 0f)
        assertEquals(-2.5f, renamed.single().posY, 0f)
    }

    @Test
    fun labelsContainingMarkers_surviveRoundTrip() {
        val tricky = QuickLauncherItem.app("com.example.tricky", "名@字\u001F带\u001C标记")
            .copy(posX = 1.5f, posY = -1.5f)

        val decoded = HoneycombLauncherCodec.decodeAll(HoneycombLauncherCodec.encodeAll(listOf(tricky)))

        assertEquals(1, decoded.size)
        assertEquals(tricky.label, decoded.single().label)
        assertEquals(1.5f, decoded.single().posX, 0f)
        assertEquals(-1.5f, decoded.single().posY, 0f)
    }

    @Test
    fun emptyInput_staysEmpty() {
        assertTrue(HoneycombLauncherCodec.encodeAll(emptyList()).isEmpty())
        assertTrue(HoneycombLauncherCodec.decodeAll(emptySet()).isEmpty())
    }

    private fun assertNoOverlap(items: List<QuickLauncherItem>) {
        val minimum = HoneycombLauncherCodec.MIN_DISTANCE - 0.01
        for (first in items.indices) {
            for (second in first + 1 until items.size) {
                val distance = hypot(
                    (items[first].posX - items[second].posX).toDouble(),
                    (items[first].posY - items[second].posY).toDouble(),
                )
                assertTrue("$first/$second overlap: $distance < $minimum", distance >= minimum)
            }
        }
    }
}
