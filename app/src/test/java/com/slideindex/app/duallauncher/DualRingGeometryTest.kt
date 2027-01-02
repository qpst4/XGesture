package com.slideindex.app.duallauncher

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DualRingGeometryTest {

    @Test
    fun focusedSlotAndSnapAlignWithReticle() {
        val count = 8
        assertEquals(0, DualRingGeometry.focusedSlotIndex(count, rotationDeg = 180f, reticleAngleDeg = 180f))
        assertEquals(1, DualRingGeometry.focusedSlotIndex(count, rotationDeg = 135f, reticleAngleDeg = 180f))
        assertEquals(135f, DualRingGeometry.snapRotationDeg(count, rotationDeg = 140f, reticleAngleDeg = 180f), 0.01f)
    }

    @Test
    fun gearSetsRoundTripJson() {
        val sets = listOf(
            DualRingGearSet(
                id = "work",
                name = "Work",
                outerSlots = listOf(DualRingSlot("Home", 5, "")),
                innerSlots = listOf(DualRingSlot("Back", 4, "")),
            ),
        )
        val decoded = DualRingLauncherStore.decodeSets(DualRingLauncherStore.encodeSets(sets))
        assertEquals(sets, decoded)
    }
}
