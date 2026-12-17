package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickLauncherImeAvoiderTest {
    @Test fun rectAboveKeyboardIsUnchanged() {
        assertEquals(0f, QuickLauncherImeAvoider.shiftOffsetY(200f, 1300f, 1500, 16f, 12f), 0f)
        assertEquals(0f, QuickLauncherImeAvoider.shiftOffsetY(200f, 1300f, null, 16f, 12f), 0f)
        assertEquals(0f, QuickLauncherImeAvoider.shiftOffsetY(200f, 1480f, 1500, 16f, 12f), 0f)
    }

    @Test fun overlappingRectMovesUpByOnlyTheOverlap() {
        assertEquals(-316f, QuickLauncherImeAvoider.shiftOffsetY(900f, 1800f, 1500, 16f, 12f), 0f)
    }

    @Test fun tooTallRectStopsAtTopLimitWithoutChangingItsSize() {
        assertEquals(-288f, QuickLauncherImeAvoider.shiftOffsetY(300f, 1800f, 1500, 16f, 12f), 0f)
    }
}
