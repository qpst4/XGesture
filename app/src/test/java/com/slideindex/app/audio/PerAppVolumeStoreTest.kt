package com.slideindex.app.audio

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
class PerAppVolumeStoreTest {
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
    fun valuesClampToFullVolumeAndFullRemovesOverride() {
        assertEquals(0.35f, PerAppVolumeStore.set(context, "low", 0.35f), 0.0001f)
        assertEquals(0.35f, PerAppVolumeStore.get(context, "low"), 0.0001f)
        assertEquals(0.35f, PerAppVolumeStore.allCustom(context)["low"] ?: -1f, 0.0001f)

        assertEquals(1f, PerAppVolumeStore.set(context, "low", 2f), 0.0001f)
        assertEquals(1f, PerAppVolumeStore.get(context, "low"), 0.0001f)
        assertFalse(PerAppVolumeStore.allCustom(context).containsKey("low"))
    }

    @Test
    fun legacyValueAboveFullVolumeIsTreatedAsDefault() {
        context.getSharedPreferences(PerAppVolumeStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("vol_legacy", 2f)
            .commit()
        PerAppVolumeStore.refreshAfterImport()

        assertEquals(1f, PerAppVolumeStore.get(context, "legacy"), 0.0001f)
        assertTrue(PerAppVolumeStore.allCustom(context).isEmpty())
    }

    private fun resetStore() {
        context.getSharedPreferences(PerAppVolumeStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        PerAppVolumeStore.refreshAfterImport()
    }
}
