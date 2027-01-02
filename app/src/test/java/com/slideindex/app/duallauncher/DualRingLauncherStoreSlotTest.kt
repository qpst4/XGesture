package com.slideindex.app.duallauncher

import android.content.Context
import com.slideindex.app.gesture.GestureActionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DualRingLauncherStoreSlotTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        resetStore()
    }

    @After
    fun tearDown() {
        resetStore()
    }

    @Test
    fun editingOuterFirstKeepsInnerDefaults() {
        val replacement = DualRingSlot("Custom", GestureActionType.HOME.id)

        val updated = DualRingLauncherStore.setSlot(
            context = context,
            ring = DualRingRing.OUTER,
            index = 0,
            slot = replacement,
        ).activeSet()

        assertEquals(replacement, updated.outerSlots.first())
        assertEquals(
            DualRingLauncherStore.defaultSlots(DualRingRing.INNER),
            updated.innerSlots,
        )
        assertEquals(
            DualRingLauncherStore.defaultSlots(DualRingRing.INNER),
            DualRingLauncherStore.effectiveSlots(updated, DualRingRing.INNER),
        )
    }

    @Test
    fun editingInnerFirstKeepsOuterDefaults() {
        val replacement = DualRingSlot("Custom", GestureActionType.BACK.id)

        val updated = DualRingLauncherStore.setSlot(
            context = context,
            ring = DualRingRing.INNER,
            index = 0,
            slot = replacement,
        ).activeSet()

        assertEquals(replacement, updated.innerSlots.first())
        assertEquals(
            DualRingLauncherStore.defaultSlots(DualRingRing.OUTER),
            updated.outerSlots,
        )
        assertEquals(
            DualRingLauncherStore.defaultSlots(DualRingRing.OUTER),
            DualRingLauncherStore.effectiveSlots(updated, DualRingRing.OUTER),
        )
    }

    private fun resetStore() {
        context.getSharedPreferences(DualRingLauncherStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        DualRingLauncherStore.reload(context)
    }
}
