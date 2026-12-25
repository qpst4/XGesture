package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** 「按应用分档」里键盘弹出时相关的快照字段：只改指定方向，且不动其它字段。 */
class GestureProfileKeyboardTriggerTest {

    private val base = GestureProfileSnapshot(
        leftEdgeTriggerWidthDp = 33f,
        keyboardTriggerBehaviorPortrait = KeyboardTriggerBehavior.OVERLAY,
        keyboardTriggerBehaviorLandscape = KeyboardTriggerBehavior.MOVE_UP,
        keyboardTriggerNarrowPercentPortrait = 20,
        keyboardTriggerNarrowPercentLandscape = 70,
    )

    @Test
    fun withKeyboardTriggerBehavior_editsOnlyTheRequestedOrientation() {
        val portrait = base.withKeyboardTriggerBehavior(isLandscape = false, KeyboardTriggerBehavior.DISABLE)
        assertEquals(
            base.copy(keyboardTriggerBehaviorPortrait = KeyboardTriggerBehavior.DISABLE),
            portrait,
        )

        val landscape = base.withKeyboardTriggerBehavior(isLandscape = true, KeyboardTriggerBehavior.NARROW)
        assertEquals(
            base.copy(keyboardTriggerBehaviorLandscape = KeyboardTriggerBehavior.NARROW),
            landscape,
        )
    }

    @Test
    fun withKeyboardTriggerNarrowPercent_editsOnlyTheRequestedOrientationAndClamps() {
        val portrait = base.withKeyboardTriggerNarrowPercent(isLandscape = false, 12)
        assertEquals(
            base.copy(keyboardTriggerNarrowPercentPortrait = 12),
            portrait,
        )

        val landscape = base.withKeyboardTriggerNarrowPercent(isLandscape = true, 120)
        assertEquals(
            base.copy(keyboardTriggerNarrowPercentLandscape = KeyboardTriggerNarrowPercents.MAX),
            landscape,
        )
        assertEquals(
            base.copy(
                keyboardTriggerNarrowPercentPortrait = KeyboardTriggerNarrowPercents.MIN,
                keyboardTriggerNarrowPercentLandscape = KeyboardTriggerNarrowPercents.MIN,
            ),
            base
                .withKeyboardTriggerNarrowPercent(isLandscape = false, -5)
                .withKeyboardTriggerNarrowPercent(isLandscape = true, -5),
        )
    }
}
