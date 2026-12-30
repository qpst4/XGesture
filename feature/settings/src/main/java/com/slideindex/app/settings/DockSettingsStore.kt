package com.slideindex.app.settings

import android.content.Context
import android.content.SharedPreferences
import com.slideindex.app.gesture.GestureActionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object DockSettingsStore {
    const val PREFS_NAME = "dock_settings"

    private const val KEY_ENABLED = "dock_enabled"
    private const val KEY_EDGE = "dock_edge"
    private const val KEY_BAR_ALIGNMENT = "dock_bar_alignment"
    private const val KEY_BACKGROUND_COLOR = "dock_background_color"
    private const val KEY_SHOW_PINNED = "dock_show_pinned_actions"
    private const val KEY_MAX_PINNED = "dock_max_pinned_items"
    private const val KEY_PINNED_ITEMS_JSON = "dock_pinned_items_json"
    private const val KEY_SHOW_RECENT = "dock_show_recent_apps"
    private const val KEY_MAX_RECENT = "dock_max_recent_apps"
    private const val KEY_ICON_SIZE_DP = "dock_icon_size_dp"
    private const val KEY_BACKGROUND_ALPHA = "dock_background_alpha"
    private const val KEY_COLLAPSE_OUTSIDE = "dock_collapse_on_outside_touch"
    private const val KEY_CAPSULE_LENGTH_DP = "dock_capsule_length_dp"
    private const val KEY_CAPSULE_THICKNESS_DP = "dock_capsule_thickness_dp"
    private const val KEY_CAPSULE_EDGE_MARGIN_DP = "dock_capsule_edge_margin_dp"
    private const val KEY_CAPSULE_ALONG_FRACTION = "dock_capsule_along_fraction"
    private const val KEY_CAPSULE_ALPHA = "dock_capsule_alpha"
    private const val KEY_HIDE_LANDSCAPE = "dock_hide_in_landscape"
    private const val KEY_HIDE_IME = "dock_hide_when_ime_visible"
    private const val KEY_HIDE_ON_LOCK_SCREEN = "dock_hide_on_lock_screen"
    private const val KEY_APP_LONG_PRESS_MENU = "dock_app_long_press_menu"
    private const val KEY_SHOW_APP_SHORTCUTS_IN_MENU = "dock_show_app_shortcuts_in_menu"
    private const val KEY_SHOW_STATUS_BAR = "dock_show_status_bar"
    private const val KEY_SHOW_TOOLBAR = "dock_show_toolbar"
    private const val KEY_DOCK_HAPTIC_ENABLED = "dock_haptic_enabled"

    private val lock = Any()
    @Volatile
    private var loaded = false

    private val _config = MutableStateFlow(DockConfig())
    val config: StateFlow<DockConfig> = _config.asStateFlow()

    fun read(context: Context): DockConfig {
        if (!loaded) {
            synchronized(lock) {
                if (!loaded) {
                    _config.value = readFromPrefs(prefs(context))
                    loaded = true
                }
            }
        }
        return _config.value
    }

    fun update(context: Context, transform: (DockConfig) -> DockConfig): DockConfig {
        synchronized(lock) {
            val current = if (loaded) _config.value else readFromPrefs(prefs(context))
            val next = transform(current).normalized()
            writeToPrefs(prefs(context), next)
            _config.value = next
            loaded = true
            return next
        }
    }

    fun resetAppearance(context: Context): DockConfig = update(context) { current ->
        current.copy(
            backgroundColor = DockConfig.DEFAULT_BACKGROUND_COLOR,
            iconSizeDp = DockConfig.DEFAULT_ICON_SIZE_DP,
            maxPinnedItems = DockConfig.DEFAULT_MAX_PINNED_ITEMS,
            maxRecentApps = DockConfig.DEFAULT_MAX_RECENT_APPS,
            backgroundAlpha = DockConfig.DEFAULT_BACKGROUND_ALPHA,
            collapseOnOutsideTouch = false,
            capsuleLengthDp = DockConfig.DEFAULT_CAPSULE_LENGTH_DP,
            capsuleThicknessDp = DockConfig.DEFAULT_CAPSULE_THICKNESS_DP,
            capsuleEdgeMarginDp = DockConfig.DEFAULT_CAPSULE_EDGE_MARGIN_DP,
            capsuleAlongFraction = DockConfig.DEFAULT_CAPSULE_ALONG_FRACTION,
            capsuleAlpha = DockConfig.DEFAULT_CAPSULE_ALPHA,
        )
    }

    fun refreshAfterImport(context: Context) {
        synchronized(lock) {
            _config.value = readFromPrefs(prefs(context))
            loaded = true
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readFromPrefs(sp: SharedPreferences): DockConfig {
        val rawPinned = if (sp.contains(KEY_PINNED_ITEMS_JSON)) {
            parsePinnedItems(sp.getString(KEY_PINNED_ITEMS_JSON, null))
        } else {
            DockConfig.defaultPinnedItems()
        }
        // 确保「最小化 Dock 栏」与「应用抽屉」始终保留在固定功能列表中（防止误删后无法恢复）
        val safePinned = buildList {
            if (rawPinned.none { it.actionType == GestureActionType.TOGGLE_DOCK }) {
                add(DockPinnedItem(id = "default_toggle_dock", actionTypeId = GestureActionType.TOGGLE_DOCK.id))
            }
            addAll(rawPinned)
            if (rawPinned.none { it.actionType == GestureActionType.DOCK_APP_DRAWER }) {
                add(DockPinnedItem(id = "default_app_drawer", actionTypeId = GestureActionType.DOCK_APP_DRAWER.id))
            }
        }
        val maxRecentRaw = if (sp.contains(KEY_MAX_RECENT)) sp.getInt(KEY_MAX_RECENT, DockConfig.DEFAULT_MAX_RECENT_APPS) else null
        val showRecent = if (sp.contains(KEY_SHOW_RECENT)) {
            sp.getBoolean(KEY_SHOW_RECENT, true)
        } else {
            maxRecentRaw == null || maxRecentRaw > 0
        }
        val maxRecent = if (maxRecentRaw != null && maxRecentRaw > 0) maxRecentRaw else DockConfig.DEFAULT_MAX_RECENT_APPS
        return DockConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            edge = DockEdge.fromWireName(sp.getString(KEY_EDGE, null)),
            barAlignment = DockBarAlignment.fromWireName(sp.getString(KEY_BAR_ALIGNMENT, null)),
            backgroundColor = sp.getString(KEY_BACKGROUND_COLOR, null) ?: DockConfig.DEFAULT_BACKGROUND_COLOR,
            showPinnedActions = sp.getBoolean(KEY_SHOW_PINNED, true),
            maxPinnedItems = sp.getInt(KEY_MAX_PINNED, DockConfig.DEFAULT_MAX_PINNED_ITEMS),
            pinnedItems = safePinned,
            showRecentApps = showRecent,
            maxRecentApps = maxRecent,
            iconSizeDp = sp.getFloat(KEY_ICON_SIZE_DP, DockConfig.DEFAULT_ICON_SIZE_DP),
            backgroundAlpha = sp.getFloat(KEY_BACKGROUND_ALPHA, DockConfig.DEFAULT_BACKGROUND_ALPHA),
            collapseOnOutsideTouch = sp.getBoolean(KEY_COLLAPSE_OUTSIDE, false),
            capsuleLengthDp = sp.getFloat(KEY_CAPSULE_LENGTH_DP, DockConfig.DEFAULT_CAPSULE_LENGTH_DP),
            capsuleThicknessDp = sp.getFloat(KEY_CAPSULE_THICKNESS_DP, DockConfig.DEFAULT_CAPSULE_THICKNESS_DP),
            capsuleEdgeMarginDp = sp.getFloat(KEY_CAPSULE_EDGE_MARGIN_DP, DockConfig.DEFAULT_CAPSULE_EDGE_MARGIN_DP),
            capsuleAlongFraction = sp.getFloat(KEY_CAPSULE_ALONG_FRACTION, DockConfig.DEFAULT_CAPSULE_ALONG_FRACTION),
            capsuleAlpha = sp.getFloat(KEY_CAPSULE_ALPHA, DockConfig.DEFAULT_CAPSULE_ALPHA),
            hideInLandscape = sp.getBoolean(KEY_HIDE_LANDSCAPE, true),
            hideWhenImeVisible = sp.getBoolean(KEY_HIDE_IME, true),
            hideOnLockScreen = sp.getBoolean(KEY_HIDE_ON_LOCK_SCREEN, true),
            appLongPressMenuEnabled = sp.getBoolean(KEY_APP_LONG_PRESS_MENU, true),
            showAppShortcutsInMenu = sp.getBoolean(KEY_SHOW_APP_SHORTCUTS_IN_MENU, false),
            showStatusBar = sp.getBoolean(KEY_SHOW_STATUS_BAR, true),
            showToolbar = sp.getBoolean(KEY_SHOW_TOOLBAR, true),
            dockHapticEnabled = sp.getBoolean(KEY_DOCK_HAPTIC_ENABLED, true),
        ).normalized()
    }

    private fun writeToPrefs(sp: SharedPreferences, config: DockConfig) {
        sp.edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_EDGE, config.edge.wireName)
            .putString(KEY_BAR_ALIGNMENT, config.barAlignment.wireName)
            .putString(KEY_BACKGROUND_COLOR, config.backgroundColor)
            .putBoolean(KEY_SHOW_PINNED, config.showPinnedActions)
            .putInt(KEY_MAX_PINNED, config.maxPinnedItems)
            .putString(KEY_PINNED_ITEMS_JSON, encodePinnedItems(config.pinnedItems))
            .putBoolean(KEY_SHOW_RECENT, config.showRecentApps)
            .putInt(KEY_MAX_RECENT, config.maxRecentApps)
            .putFloat(KEY_ICON_SIZE_DP, config.iconSizeDp)
            .putFloat(KEY_BACKGROUND_ALPHA, config.backgroundAlpha)
            .putBoolean(KEY_COLLAPSE_OUTSIDE, config.collapseOnOutsideTouch)
            .putFloat(KEY_CAPSULE_LENGTH_DP, config.capsuleLengthDp)
            .putFloat(KEY_CAPSULE_THICKNESS_DP, config.capsuleThicknessDp)
            .putFloat(KEY_CAPSULE_EDGE_MARGIN_DP, config.capsuleEdgeMarginDp)
            .putFloat(KEY_CAPSULE_ALONG_FRACTION, config.capsuleAlongFraction)
            .putFloat(KEY_CAPSULE_ALPHA, config.capsuleAlpha)
            .putBoolean(KEY_HIDE_LANDSCAPE, config.hideInLandscape)
            .putBoolean(KEY_HIDE_IME, config.hideWhenImeVisible)
            .putBoolean(KEY_HIDE_ON_LOCK_SCREEN, config.hideOnLockScreen)
            .putBoolean(KEY_APP_LONG_PRESS_MENU, config.appLongPressMenuEnabled)
            .putBoolean(KEY_SHOW_APP_SHORTCUTS_IN_MENU, config.showAppShortcutsInMenu)
            .putBoolean(KEY_SHOW_STATUS_BAR, config.showStatusBar)
            .putBoolean(KEY_SHOW_TOOLBAR, config.showToolbar)
            .putBoolean(KEY_DOCK_HAPTIC_ENABLED, config.dockHapticEnabled)
            .apply()
    }

    private fun parsePinnedItems(raw: String?): List<DockPinnedItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                    val typeId = obj.optInt("actionTypeId", GestureActionType.NONE.id)
                    val payload = obj.optString("actionPayload", "")
                    val label = obj.optString("label", "")
                    val enabled = obj.optBoolean("enabled", true)
                    add(DockPinnedItem(id = id, actionTypeId = typeId, actionPayload = payload, label = label, enabled = enabled))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePinnedItems(items: List<DockPinnedItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("actionTypeId", item.actionTypeId)
            if (item.actionPayload.isNotEmpty()) obj.put("actionPayload", item.actionPayload)
            if (item.label.isNotEmpty()) obj.put("label", item.label)
            if (!item.enabled) obj.put("enabled", false)
            array.put(obj)
        }
        return array.toString()
    }
}
