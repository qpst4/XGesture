package com.slideindex.app.textediting

import org.junit.Assert.assertEquals
import org.junit.Test

class TextEditingToolbarGeometryTest {
    @Test fun horizontalClampKeepsRequestedVisibleStrip() {
        assertEquals(-136, TextEditingToolbarGeometry.clampX(-500, 360, 1000, 224))
        assertEquals(776, TextEditingToolbarGeometry.clampX(900, 360, 1000, 224))
        assertEquals(100, TextEditingToolbarGeometry.clampX(100, 360, 1000, 224))
    }

    @Test fun miniClampAllowsPartialOffscreenButVisibleTouchStrip() {
        assertEquals(-24, TextEditingToolbarGeometry.clampX(-100, 56, 1000, 32))
        assertEquals(968, TextEditingToolbarGeometry.clampX(1000, 56, 1000, 32))
        assertEquals(968, TextEditingToolbarGeometry.clampX(1000, 56, 1000, 32))
    }

    @Test fun verticalClampNeverMovesTopOffscreenAndAllowsPartialBottomOverhang() {
        assertEquals(0, TextEditingToolbarGeometry.clampY(-40, 147, 2000, 49))
        assertEquals(1951, TextEditingToolbarGeometry.clampY(2000, 147, 2000, 49))
        assertEquals(500, TextEditingToolbarGeometry.clampY(500, 147, 2000, 49))
    }
}
