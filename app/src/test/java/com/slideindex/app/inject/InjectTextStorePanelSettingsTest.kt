package com.slideindex.app.inject

import android.app.Application
import android.content.Context
import org.json.JSONObject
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

/** 注入文本旧版 JSON 迁移不能把「距底」当「距顶」，也不能吞掉用户手选过的底色。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class InjectTextStorePanelSettingsTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    private val prefs
        get() = context.getSharedPreferences(InjectTextStore.PREFS_NAME, Context.MODE_PRIVATE)

    @Before
    @After
    fun clearPrefs() {
        prefs.edit().clear().commit()
    }

    private fun putLegacyPanel(tint: Long, bottomMarginPercent: Double) {
        val json = JSONObject()
            .put("tint", tint)
            .put("bottomMarginPercent", bottomMarginPercent)
            .toString()
        prefs.edit().putString("panel", json).commit()
    }

    @Test
    fun legacyDefaultTintKeepsNewFollowSystemDefault() {
        putLegacyPanel(tint = 0xFF202124L, bottomMarginPercent = 0.6)

        val settings = InjectTextStore.loadPanelSettings(context)

        assertTrue(settings.followSystemTheme)
        // 旧值是「距底 60%」，含义与新设置相反，不能原样搬成「距顶 60%」。
        assertEquals(0f, settings.topMarginPercent, 0f)
    }

    @Test
    fun legacyCustomTintIsNotSilentlyIgnored() {
        putLegacyPanel(tint = 0xFF336699L, bottomMarginPercent = 0.0)

        val settings = InjectTextStore.loadPanelSettings(context)

        assertFalse(settings.followSystemTheme)
        assertEquals(0xFF336699L, settings.tintArgb)
    }

    @Test
    fun newSettingsRoundTrip() {
        val saved = InjectTextPanelSettings(
            followSystemTheme = false,
            tintArgb = 0xFF112233L,
            topMarginPercent = 0.42f,
            maxHeightPercent = 0.8f,
            groupRows = 3,
        )

        InjectTextStore.savePanelSettings(context, saved)
        val loaded = InjectTextStore.loadPanelSettings(context)

        assertEquals(saved, loaded)
    }
}
