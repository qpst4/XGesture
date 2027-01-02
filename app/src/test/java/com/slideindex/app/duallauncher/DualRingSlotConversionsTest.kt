package com.slideindex.app.duallauncher

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DualRingSlotConversionsTest {

    @Test
    fun appSlotRoundTripPreservesCloneTarget() {
        val item = QuickLauncherItem.app(
            packageName = "com.example.app",
            label = "Example",
            cloneUserId = 2,
        )
        val slot = item.toDualRingSlot()!!

        assertEquals(GestureActionType.LAUNCH_APP.id, slot.actionTypeId)
        assertEquals("com.example.app\u00022", slot.actionPayload)
        assertEquals(item, slot.toQuickLauncherItem())
    }

    @Test
    fun actionSlotRoundTripPreservesGesture() {
        val item = QuickLauncherItem.action(GestureAction.Home, "Home")
        val slot = item.toDualRingSlot()!!

        assertEquals(GestureActionType.HOME.id, slot.actionTypeId)
        assertEquals("", slot.actionPayload)
        val restored = slot.toQuickLauncherItem()!!
        assertEquals(QuickLauncherItemType.ACTION, restored.type)
        assertEquals(
            GestureAction.Home,
            QuickLauncherItemCodec.parseActionPayload(restored.payload),
        )
    }

    @Test
    fun launchAppActionKeepsCloneTargetInDualRingPayload() {
        val item = QuickLauncherItem.action(
            GestureAction.LaunchApp("com.example.app", cloneUserId = 3),
            "Example",
        )
        val slot = item.toDualRingSlot()!!

        assertEquals(GestureActionType.LAUNCH_APP.id, slot.actionTypeId)
        assertEquals("com.example.app\u00023", slot.actionPayload)
        val restored = GestureAction.from(
            GestureActionType.fromId(slot.actionTypeId),
            slot.actionPayload,
        ) as GestureAction.LaunchApp
        assertEquals("com.example.app", restored.packageName)
        assertEquals(3, restored.cloneUserId)
    }

    @Test
    fun shortcutSlotsRoundTripThroughThePickerModel() {
        val dynamic = QuickLauncherItem.dynamicShortcut("com.example.app", "shortcut", "Short")
        val component = QuickLauncherItem.shortcut("com.example.app/.Main", "Main")
        val intent = QuickLauncherItem.intentShortcut(
            intentUri = "intent:#Intent;action=com.example.ACTION;end",
            label = "Intent",
            hostPackage = "com.example.app",
        )

        listOf(dynamic, component, intent).forEach { item ->
            val slot = item.toDualRingSlot()!!
            assertEquals(GestureActionType.LAUNCH_SHORTCUT.id, slot.actionTypeId)
            val restored = slot.toQuickLauncherItem()!!
            assertEquals(QuickLauncherItemType.SHORTCUT, restored.type)
            assertEquals(item.payload, restored.payload)
            assertEquals(item.label, restored.label)
        }
    }

    @Test
    fun legacyGearSetWithoutConfiguredFlagKeepsEmptyAsUnconfigured() {
        val decoded = DualRingLauncherStore.decodeSets(
            """[{"id":"default","name":"Default","outer":[],"inner":[]}]""",
        ).single()

        assertFalse(decoded.slotsConfigured)
        assertEquals(
            DualRingLauncherStore.defaultSlots(DualRingRing.OUTER),
            DualRingLauncherStore.effectiveSlots(decoded, DualRingRing.OUTER),
        )
    }

    @Test
    fun configuredEmptyRingStaysEmptyInsteadOfFallingBack() {
        val decoded = DualRingLauncherStore.decodeSets(
            """[{"id":"default","name":"Default","outer":[],"inner":[],"configured":true}]""",
        ).single()

        assertTrue(decoded.slotsConfigured)
        assertTrue(DualRingLauncherStore.effectiveSlots(decoded, DualRingRing.OUTER).isEmpty())
    }
}
