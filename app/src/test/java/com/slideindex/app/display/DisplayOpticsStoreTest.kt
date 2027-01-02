package com.slideindex.app.display

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DisplayOpticsStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        resetStore()
    }

    @After
    fun tearDown() {
        resetStore()
    }

    @Test
    fun sensorOffsetIsClampedAndPersisted() {
        assertEquals(0, DisplayOpticsStore.read(context).sensorOffsetPct)

        DisplayOpticsStore.update(context) { it.copy(sensorOffsetPct = 40) }
        assertEquals(20, DisplayOpticsStore.read(context).sensorOffsetPct)
        assertEquals(20, DisplayOpticsStore.reload(context).sensorOffsetPct)

        DisplayOpticsStore.update(context) { it.copy(sensorOffsetPct = -40) }
        assertEquals(-10, DisplayOpticsStore.read(context).sensorOffsetPct)
        assertEquals(-10, DisplayOpticsStore.reload(context).sensorOffsetPct)
    }

    @Test
    fun smartPixelsCastBypassDefaultsOnAndPersists() {
        assertTrue(DisplayOpticsStore.read(context).smartPixelsDisableOnCast)
        DisplayOpticsStore.update(context) { it.copy(smartPixelsDisableOnCast = false) }
        assertFalse(DisplayOpticsStore.read(context).smartPixelsDisableOnCast)
        assertFalse(DisplayOpticsStore.reload(context).smartPixelsDisableOnCast)
    }

    private fun resetStore() {
        context.getSharedPreferences(DisplayOpticsStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        DisplayOpticsStore.reload(context)
    }
}
