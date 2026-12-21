package com.slideindex.app.settings

import android.content.Intent
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.activity.ActivityShortcutImageSupport
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.QuickLauncherItemType
import com.slideindex.app.launcher.QuickLauncherPanelCodec

/**
 * 编辑图片直达时，把它已经写进快速启动器快照的旧图片 URI 跟着改到新 URI。
 *
 * 快速启动器条目不引用 ActivityShortcut.id，而是保存展开后的 Intent。迁移前添加到面板的条目
 * 仍携带旧的 content://（或旧内部 URI）；不重写的话，即使直达目录已改成内部副本，已存在的
 * 面板条目仍会继续走旧地址。
 */
internal fun syncQuickLauncherImageUris(
    prefs: MutablePreferences,
    before: List<ActivityShortcut>,
    after: List<ActivityShortcut>,
) {
    val replacements = imageUriReplacements(before, after)
    if (replacements.isEmpty()) return

    val panelsKey = SettingsPreferenceKeys.QUICK_LAUNCHER_PANELS
    prefs[panelsKey]?.let { encoded ->
        val panels = QuickLauncherPanelCodec.decodeAll(encoded)
        var changed = false
        val updated = panels.map { panel ->
            val items = panel.items.map { item ->
                item.remapImageUri(replacements).also { if (it !== item) changed = true }
            }
            if (items == panel.items) panel else panel.copy(items = items)
        }
        if (changed) prefs[panelsKey] = QuickLauncherPanelCodec.encodeAll(updated)
    }

    remapLegacyQuickLauncherItems(
        prefs,
        SettingsPreferenceKeys.QUICK_LAUNCHER,
        replacements,
    )
    remapLegacyQuickLauncherItems(
        prefs,
        SettingsPreferenceKeys.QUICK_LAUNCHER_LEFT,
        replacements,
    )
    remapLegacyQuickLauncherItems(
        prefs,
        SettingsPreferenceKeys.QUICK_LAUNCHER_RIGHT,
        replacements,
    )
}

private fun imageUriReplacements(
    before: List<ActivityShortcut>,
    after: List<ActivityShortcut>,
): Map<String, String> {
    val oldById = before.associateBy { it.id }
    return buildMap {
        for (current in after) {
            val previous = oldById[current.id] ?: continue
            val oldUri = ActivityShortcutImageSupport.configFrom(previous)?.uri ?: continue
            val newUri = ActivityShortcutImageSupport.configFrom(current)?.uri ?: continue
            if (oldUri.isNotBlank() && newUri.isNotBlank() && oldUri != newUri) {
                put(oldUri, newUri)
            }
        }
    }
}

private fun remapLegacyQuickLauncherItems(
    prefs: MutablePreferences,
    key: Preferences.Key<Set<String>>,
    replacements: Map<String, String>,
) {
    val encoded = prefs[key] ?: return
    val items = QuickLauncherItemCodec.decodeAll(encoded)
    var changed = false
    val updated = items.map { item ->
        item.remapImageUri(replacements).also { if (it !== item) changed = true }
    }
    if (changed) prefs[key] = QuickLauncherItemCodec.encodeAll(updated)
}

private fun QuickLauncherItem.remapImageUri(replacements: Map<String, String>): QuickLauncherItem {
    if (type == QuickLauncherItemType.FOLDER) {
        val children = folderItems()
        val updated = children.map { it.remapImageUri(replacements) }
        return if (updated == children) this else withFolderItems(updated)
    }
    if (type != QuickLauncherItemType.SHORTCUT) return this
    val rawIntent = QuickLauncherItemCodec.parseIntentPayload(payload) ?: return this
    val intent = runCatching { Intent.parseUri(rawIntent, Intent.URI_INTENT_SCHEME) }.getOrNull()
        ?: return this
    val component = intent.component ?: return this
    if (component.packageName != "com.slideindex.app" ||
        component.className != "com.slideindex.app.activity.ShortcutImagePreviewActivity"
    ) {
        return this
    }
    val oldUri = intent.getStringExtra("extra_image_uri") ?: return this
    val newUri = replacements[oldUri] ?: return this
    intent.putExtra("extra_image_uri", newUri)
    return QuickLauncherItem.intentShortcut(
        intentUri = intent.toUri(Intent.URI_INTENT_SCHEME),
        label = label,
    )
}
