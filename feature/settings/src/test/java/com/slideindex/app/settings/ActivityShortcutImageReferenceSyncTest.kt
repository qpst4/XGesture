package com.slideindex.app.settings

import android.content.Intent
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.slideindex.app.activity.ActivityShortcutImageSupport
import com.slideindex.app.activity.ImageShortcutConfig
import com.slideindex.app.activity.ImageSourceType
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherPanel
import com.slideindex.app.launcher.QuickLauncherPanelCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ActivityShortcutImageReferenceSyncTest {

    @Test
    fun editingImageShortcut_replacesSnapshotUriInPanelsAndFolders() {
        val shortcutId = "shortcut-image-1"
        val oldConfig = ImageShortcutConfig(
            uri = "content://media/picker_get_content/0/provider/media/42",
            sourceType = ImageSourceType.LOCAL,
        )
        val newConfig = oldConfig.copy(
            uri = ActivityShortcutImageSupport.storedImageUri("a".repeat(64)),
        )
        val before = listOf(ActivityShortcutImageSupport.toShortcut("图片", oldConfig, id = shortcutId))
        val after = listOf(ActivityShortcutImageSupport.toShortcut("图片", newConfig, id = shortcutId))
        val item = previewItem(oldConfig.uri, label = "图片")
        val nested = previewItem(oldConfig.uri, label = "文件夹内图片")
        val unrelated = QuickLauncherItem.app("com.example.app", "应用")
        val panels = listOf(
            QuickLauncherPanel(
                id = "p1",
                items = listOf(item, QuickLauncherItem.folder("文件夹", listOf(nested)), unrelated),
            ),
        )
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS to QuickLauncherPanelCodec.encodeAll(panels),
        )

        syncQuickLauncherImageUris(prefs, before, after)

        val decoded = QuickLauncherPanelCodec.decodeAll(
            prefs[SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS].orEmpty(),
        )
        val decodedItems = decoded.single().items
        assertEquals(newConfig.uri, previewUri(decodedItems[0]))
        assertEquals("图片", decodedItems[0].label)
        assertEquals(newConfig.uri, previewUri(decodedItems[1].folderItems().single()))
        assertEquals(unrelated, decodedItems[2])
    }

    @Test
    fun editingImageShortcut_replacesSnapshotUriInLegacyQuickLauncherSet() {
        val oldConfig = ImageShortcutConfig(uri = "content://legacy/old", sourceType = ImageSourceType.LOCAL)
        val newConfig = oldConfig.copy(uri = ActivityShortcutImageSupport.storedImageUri("b".repeat(64)))
        val before = listOf(ActivityShortcutImageSupport.toShortcut("旧图片", oldConfig, id = "id-old"))
        val after = listOf(ActivityShortcutImageSupport.toShortcut("旧图片", newConfig, id = "id-old"))
        val prefs = mutablePreferencesOf(
            SettingsPreferenceKeys.QUICK_LAUNCHER to QuickLauncherItemCodec.encodeAll(
                listOf(previewItem(oldConfig.uri, "旧图片")),
            ),
        )

        syncQuickLauncherImageUris(prefs, before, after)

        val decoded = QuickLauncherItemCodec.decodeAll(
            prefs[SettingsPreferenceKeys.QUICK_LAUNCHER].orEmpty(),
        ).single()
        assertEquals(newConfig.uri, previewUri(decoded))
    }

    private fun previewItem(uri: String, label: String): QuickLauncherItem {
        val intent = Intent().apply {
            setClassName(
                "com.slideindex.app",
                "com.slideindex.app.activity.ShortcutImagePreviewActivity",
            )
            putExtra("extra_image_uri", uri)
        }
        return QuickLauncherItem.intentShortcut(
            intentUri = intent.toUri(Intent.URI_INTENT_SCHEME),
            label = label,
        )
    }

    private fun previewUri(item: QuickLauncherItem): String? {
        val rawIntent = QuickLauncherItemCodec.parseIntentPayload(item.payload) ?: return null
        val intent = Intent.parseUri(rawIntent, Intent.URI_INTENT_SCHEME)
        return intent.getStringExtra("extra_image_uri").also { assertNotNull(it) }
    }
}
