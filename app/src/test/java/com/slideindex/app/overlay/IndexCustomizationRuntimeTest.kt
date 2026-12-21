package com.slideindex.app.overlay

import com.slideindex.app.data.AppInfo
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.settings.CustomIndexItem
import com.slideindex.app.settings.IndexAppOverride
import com.slideindex.app.settings.IndexCustomization
import com.slideindex.app.settings.IndexCustomizationCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndexCustomizationRuntimeTest {
    private val base = AppInfo(
        packageName = "com.example.app",
        label = "Original",
        letter = 'O',
        pinyinKey = "original",
    )

    @Test
    fun codecRoundTripKeepsOverridesAndCustomItems() {
        val source = IndexCustomization(
            items = listOf(
                CustomIndexItem(
                    id = "abc",
                    label = "Custom",
                    actionType = "BACK",
                    iconKey = "t:备",
                ),
            ),
            appOverrides = mapOf(
                "com.example.app" to IndexAppOverride(label = "Renamed", iconKey = "t:改"),
            ),
        )
        assertEquals(source, IndexCustomizationCodec.decode(IndexCustomizationCodec.encode(source)))
        assertEquals(IndexCustomization(), IndexCustomizationCodec.decode("not json"))
    }

    @Test
    fun applyToAppsRenamesOriginalAndAppendsVirtualCustomEntry() {
        val customization = IndexCustomization(
            items = listOf(CustomIndexItem(id = "custom-1", label = "Custom", actionType = "BACK")),
            appOverrides = mapOf("com.example.app" to IndexAppOverride(label = "Renamed")),
        )
        val result = IndexCustomizationRuntime.applyToApps(
            listOf(base),
            IndexCustomizationCodec.encode(customization),
        )
        val renamed = result.firstOrNull { it.packageName == base.packageName }!!
        assertEquals("Renamed", renamed.label)
        assertEquals('R', renamed.letter)
        assertEquals("renamed", renamed.pinyinKey)
        assertTrue(IndexCustomizationRuntime.isCustom(result.first { it.label == "Custom" }))
    }

    @Test
    fun virtualPackageMapsBackToOriginalAction() {
        val customization = IndexCustomization(
            items = listOf(CustomIndexItem(id = "custom-1", label = "自定义", actionType = "BACK")),
        )
        val custom = IndexCustomizationRuntime.applyToApps(
            emptyList(),
            IndexCustomizationCodec.encode(customization),
        ).single()
        assertEquals(GestureAction.Back, IndexCustomizationRuntime.actionForPackage(custom.packageName, customization))
        assertNotEquals(null, IndexCustomizationRuntime.itemFor(custom, customization))
    }
}
