package com.slideindex.app.dragpress

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongPressReleasePickPolicyTest {

    private fun shouldPick(
        releasePickEnabled: Boolean = true,
        ready: Boolean = true,
        fired: Boolean = false,
        preparing: Boolean = false,
        shown: Boolean = false,
        hasSource: Boolean = true,
    ) = LongPressReleasePickPolicy.shouldPickOnRelease(
        releasePickEnabled = releasePickEnabled,
        ready = ready,
        fired = fired,
        preparing = preparing,
        shown = shown,
        hasSource = hasSource,
    )

    @Test
    fun readyReleaseWithoutMovePicks() {
        assertTrue(shouldPick())
    }

    @Test
    fun disabledNeverPicks() {
        assertFalse(shouldPick(releasePickEnabled = false))
    }

    @Test
    fun releaseBeforeHoldIsReadyDoesNotPick() {
        assertFalse(shouldPick(ready = false))
    }

    @Test
    fun dragAfterHoldSkipsReleasePick() {
        assertFalse(shouldPick(fired = true))
        assertFalse(shouldPick(preparing = true))
        assertFalse(shouldPick(shown = true))
    }

    @Test
    fun missingSourcePackageDoesNotPick() {
        assertFalse(shouldPick(hasSource = false))
    }

    @Test
    fun immediateHoldDragIsSuppressedByReleasePick() {
        assertTrue(LongPressReleasePickPolicy.immediateHoldDragEnabled(immediateEnabled = true, releasePickEnabled = false))
        assertFalse(LongPressReleasePickPolicy.immediateHoldDragEnabled(immediateEnabled = true, releasePickEnabled = true))
        assertFalse(LongPressReleasePickPolicy.immediateHoldDragEnabled(immediateEnabled = false, releasePickEnabled = false))
    }

    @Test
    fun vibrationOnlyAppliesToDragOrReleasePick() {
        assertTrue(
            LongPressReleasePickPolicy.vibrationAppliesToGesture(
                dragEnabled = true,
                releasePickEnabled = false,
            )
        )
        assertTrue(
            LongPressReleasePickPolicy.vibrationAppliesToGesture(
                dragEnabled = true,
                releasePickEnabled = true,
            )
        )
        assertFalse(
            "仅胶囊长按借用触摸监听时，不能触发拖拽就绪震动",
            LongPressReleasePickPolicy.vibrationAppliesToGesture(
                dragEnabled = false,
                releasePickEnabled = false,
            )
        )
    }

    @Test
    fun detectorHoldWithoutMoveStaysEligibleForReleasePick() {
        val detector = PressTriggerDetector(8f)
        detector.start(100f, 100f, 1_000L, 450L)
        detector.arm(1_450L)

        assertTrue(detector.isReady)
        assertFalse(detector.isFired)
        assertTrue(
            LongPressReleasePickPolicy.shouldPickOnRelease(
                releasePickEnabled = true,
                ready = detector.isReady,
                fired = detector.isFired,
                preparing = false,
                shown = false,
                hasSource = true,
            ),
        )
    }

    @Test
    fun detectorMoveAfterHoldFiresDragInsteadOfReleasePick() {
        val detector = PressTriggerDetector(8f)
        detector.start(100f, 100f, 1_000L, 450L)
        detector.arm(1_450L)
        detector.onPointerEvent(2, 100f, 120f, 1)

        assertTrue(detector.isFired)
        assertFalse(
            LongPressReleasePickPolicy.shouldPickOnRelease(
                releasePickEnabled = true,
                ready = detector.isReady,
                fired = detector.isFired,
                preparing = false,
                shown = false,
                hasSource = true,
            ),
        )
    }
}
