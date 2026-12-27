package com.slideindex.app.overlay.pickresult

import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickResultPanelInputFlagsTest {
    private val unrelatedFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    private val restingFlags = unrelatedFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE

    @Test
    fun browsingMode_isFocusable_andDoesNotInteractWithIme() {
        val flags = pickResultPanelInputFlags(restingFlags, editMode = false)

        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0)
        assertEquals(unrelatedFlags or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM, flags)
    }

    @Test
    fun editMode_isFocusable_andCanInteractWithIme() {
        val browsingFlags = pickResultPanelInputFlags(restingFlags, editMode = false)
        val flags = pickResultPanelInputFlags(browsingFlags, editMode = true)

        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        assertEquals(unrelatedFlags, flags)
    }

    @Test
    fun leavingEditMode_restoresBrowsingImeIsolation() {
        val editFlags = pickResultPanelInputFlags(restingFlags, editMode = true)
        val flags = pickResultPanelInputFlags(editFlags, editMode = false)

        assertEquals(0, flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0)
        assertEquals(unrelatedFlags or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM, flags)
    }
}
