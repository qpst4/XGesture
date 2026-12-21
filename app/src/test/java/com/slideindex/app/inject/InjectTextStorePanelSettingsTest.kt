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

    @Test
    fun injectMethodTogglesRoundTrip() {
        val saved = InjectTextPanelSettings(
            injectMethodAccessibility = false,
            injectMethodShellInput = true,
            injectMethodKeyEvents = true,
            injectMethodClipboard = true,
        )
        InjectTextStore.savePanelSettings(context, saved)
        val loaded = InjectTextStore.loadPanelSettings(context)
        assertEquals(false, loaded.injectMethodAccessibility)
        assertEquals(true, loaded.injectMethodShellInput)
        assertEquals(true, loaded.injectMethodKeyEvents)
        assertEquals(true, loaded.injectMethodClipboard)
    }

    @Test
    fun quickWindowOffsetIsScreenRelativeAndOldPixelKeysIgnored() {
        prefs.edit()
            .putFloat("quick_offset_dx", 123f)
            .putFloat("quick_offset_dy", 456f)
            .commit()
        val old = InjectTextStore.quickWindowOffsetFraction(context)
        assertTrue(old.first.isNaN() && old.second.isNaN())

        InjectTextStore.setQuickWindowOffsetFraction(context, 0.25f, -0.5f)
        val loaded = InjectTextStore.quickWindowOffsetFraction(context)
        assertEquals(0.25f, loaded.first, 0f)
        assertEquals(-0.5f, loaded.second, 0f)
        assertFalse(prefs.contains("quick_offset_dx"))
    }

    @Test
    fun deleteTagCascadesChildrenAndClearsEntryTag() {
        val gid = "g-test"
        InjectTextStore.upsertGroup(context, InjectTextGroup(id = gid, name = "G"))
        InjectTextStore.upsertTag(context, InjectTextTag(id = "t1", groupId = gid, name = "L1", order = 0))
        InjectTextStore.upsertTag(
            context,
            InjectTextTag(id = "t2", groupId = gid, parentId = "t1", name = "L2", order = 0),
        )
        InjectTextStore.upsertEntry(
            context,
            InjectTextEntry(id = "e1", groupId = gid, name = "E", tagId = "t2"),
        )
        InjectTextStore.deleteTag(context, "t1")
        assertTrue(InjectTextStore.tagsOfGroup(context, gid).isEmpty())
        assertEquals(null, InjectTextStore.entryById(context, "e1")?.tagId)
    }

    @Test
    fun reorderEntriesPersistsOrderWithinGroup() {
        val gid = "g-order"
        InjectTextStore.upsertGroup(context, InjectTextGroup(id = gid, name = "G"))
        InjectTextStore.upsertEntry(context, InjectTextEntry(id = "e1", groupId = gid, name = "1"))
        InjectTextStore.upsertEntry(context, InjectTextEntry(id = "e2", groupId = gid, name = "2"))
        InjectTextStore.upsertEntry(context, InjectTextEntry(id = "e3", groupId = gid, name = "3"))
        InjectTextStore.reorderEntries(context, gid, listOf("e3", "e1", "e2"))
        assertEquals(
            listOf("e3", "e1", "e2"),
            InjectTextStore.entriesOf(context, gid).sortedBy { it.order }.map { it.id },
        )
    }
}
