package com.slideindex.app.widget.component.launcher

import android.content.Context
import android.content.SharedPreferences

/**
 * 应用启动器微件的本地配置与运行态统计。
 *
 * - 配置存储：`app_launcher_prefs`，已登记在 `SettingsBackupExternalStore.APP_LAUNCHER`
 *   随设置备份一起导出/恢复（`AGENTS` 第八条）。
 * - 运行态统计：`app_launcher_stats`（点击次数与最近打开时间），已在 `SettingsStorageAudit`
 *   登记为不备份的运行态统计数据。
 */
object AppLauncherPrefs {
    const val PREFS_NAME = "app_launcher_prefs"
    const val STATS_PREFS_NAME = "app_launcher_stats"

    const val TAB_APPS = "apps"
    const val TAB_SHORTCUTS = "shortcuts"
    const val TAB_OTHER_SHORTCUTS = "other_shortcuts"

    const val KEYBOARD_MODE_T9 = 0
    const val KEYBOARD_MODE_DOUBLE_PINYIN = 1

    const val KEYBOARD_STATE_EXPANDED = 0
    const val KEYBOARD_STATE_COLLAPSED = 1
    const val KEYBOARD_STATE_MEMORY = 2

    const val RECENT_DRAWER_OFF = 0
    const val RECENT_DRAWER_PULL_DOWN = 1
    const val RECENT_DRAWER_DEFAULT_EXPANDED = 2

    const val RECENT_SORT_BY_TIME = 0
    const val RECENT_SORT_BY_COUNT = 1

    const val DISPLAY_LAYOUT_GRID = 0
    const val DISPLAY_LAYOUT_LIST = 1

    const val LONG_PRESS_MODE_CAPSULE = 0
    const val LONG_PRESS_MODE_BOTTOM_DRAG = 1

    const val FREEZE_CONFIRM_ALWAYS = 0
    const val FREEZE_CONFIRM_NEVER = 1
    const val FREEZE_CONFIRM_SYSTEM_ONLY = 2

    private const val KEY_SHOW_LABELS = "show_labels"
    private const val KEY_HORIZONTAL_SWIPE = "horizontal_swipe"
    private const val KEY_ENABLE_KEYBOARD_HAPTIC = "enable_keyboard_haptic"
    private const val KEY_ENABLE_HAPTIC = "enable_haptic"
    private const val KEY_CLICK_TO_OPEN_FREEFORM = "click_to_open_freeform"
    private const val KEY_KEYBOARD_MODE = "keyboard_mode"
    private const val KEY_KEYBOARD_STATE_MODE = "keyboard_state_mode"
    private const val KEY_KEYBOARD_AUTO_HIDE = "keyboard_auto_hide"
    private const val KEY_RECENT_DRAWER_MODE = "recent_drawer_mode"
    private const val KEY_RECENT_SORT_MODE = "recent_sort_mode"
    private const val KEY_DISPLAY_LAYOUT = "display_layout"
    private const val KEY_MIRROR_LAYOUT = "mirror_layout"
    private const val KEY_KEYBOARD_SWIPE_LOCK = "keyboard_swipe_lock"
    private const val KEY_LONG_PRESS_MODE = "long_press_mode"
    private const val KEY_AUTO_HIDE_DRAG_MENU = "auto_hide_drag_menu"
    private const val KEY_KEEP_SEARCH_STATE = "keep_search_state"
    private const val KEY_FREEZE_DIALOG_MODE = "freeze_dialog_mode"
    private const val KEY_DEFAULT_TAB = "default_tab"
    private const val KEY_FAVORITE_APPS_ENABLED = "favorite_apps_enabled"
    private const val KEY_FAVORITE_APPS = "favorite_apps"
    private const val KEY_LAST_KEYBOARD_EXPANDED = "last_keyboard_expanded"
    private const val KEY_LAST_SEARCH_QUERY = "last_search_query"

    private const val STAT_PREFIX_COUNT = "count:"
    private const val STAT_PREFIX_TIME = "time:"

    data class Config(
        val showLabels: Boolean,
        val horizontalSwipe: Boolean,
        val enableKeyboardHaptic: Boolean,
        val enableHaptic: Boolean,
        val clickToOpenFreeform: Boolean,
        val keyboardMode: Int,
        val keyboardStateMode: Int,
        val keyboardAutoHide: Boolean,
        val recentDrawerMode: Int,
        val recentSortMode: Int,
        val displayLayout: Int,
        val mirrorLayout: Boolean,
        val keyboardSwipeLock: Boolean,
        val longPressMode: Int,
        val autoHideDragMenu: Boolean,
        val keepSearchState: Boolean,
        val freezeDialogMode: Int,
        val defaultTab: String,
        val favoriteAppsEnabled: Boolean,
        val favoriteApps: List<String>,
        val lastKeyboardExpanded: Boolean,
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun statsPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(STATS_PREFS_NAME, Context.MODE_PRIVATE)

    fun readConfig(context: Context): Config {
        val p = prefs(context)
        val rawFav = p.getString(KEY_FAVORITE_APPS, "") ?: ""
        val favList = rawFav.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return Config(
            showLabels = p.getBoolean(KEY_SHOW_LABELS, true),
            horizontalSwipe = p.getBoolean(KEY_HORIZONTAL_SWIPE, true),
            enableKeyboardHaptic = p.getBoolean(KEY_ENABLE_KEYBOARD_HAPTIC, true),
            enableHaptic = p.getBoolean(KEY_ENABLE_HAPTIC, true),
            clickToOpenFreeform = p.getBoolean(KEY_CLICK_TO_OPEN_FREEFORM, false),
            keyboardMode = when (p.getInt(KEY_KEYBOARD_MODE, KEYBOARD_MODE_T9)) {
                KEYBOARD_MODE_DOUBLE_PINYIN -> KEYBOARD_MODE_DOUBLE_PINYIN
                else -> KEYBOARD_MODE_T9
            },
            keyboardStateMode = when (p.getInt(KEY_KEYBOARD_STATE_MODE, KEYBOARD_STATE_EXPANDED)) {
                KEYBOARD_STATE_COLLAPSED -> KEYBOARD_STATE_COLLAPSED
                KEYBOARD_STATE_MEMORY -> KEYBOARD_STATE_MEMORY
                else -> KEYBOARD_STATE_EXPANDED
            },
            keyboardAutoHide = p.getBoolean(KEY_KEYBOARD_AUTO_HIDE, false),
            recentDrawerMode = when (p.getInt(KEY_RECENT_DRAWER_MODE, RECENT_DRAWER_PULL_DOWN)) {
                RECENT_DRAWER_OFF -> RECENT_DRAWER_OFF
                RECENT_DRAWER_DEFAULT_EXPANDED -> RECENT_DRAWER_DEFAULT_EXPANDED
                else -> RECENT_DRAWER_PULL_DOWN
            },
            recentSortMode = when (p.getInt(KEY_RECENT_SORT_MODE, RECENT_SORT_BY_TIME)) {
                RECENT_SORT_BY_COUNT -> RECENT_SORT_BY_COUNT
                else -> RECENT_SORT_BY_TIME
            },
            displayLayout = when (p.getInt(KEY_DISPLAY_LAYOUT, DISPLAY_LAYOUT_GRID)) {
                DISPLAY_LAYOUT_LIST -> DISPLAY_LAYOUT_LIST
                else -> DISPLAY_LAYOUT_GRID
            },
            mirrorLayout = p.getBoolean(KEY_MIRROR_LAYOUT, false),
            keyboardSwipeLock = p.getBoolean(KEY_KEYBOARD_SWIPE_LOCK, false),
            longPressMode = when (p.getInt(KEY_LONG_PRESS_MODE, LONG_PRESS_MODE_CAPSULE)) {
                LONG_PRESS_MODE_BOTTOM_DRAG -> LONG_PRESS_MODE_BOTTOM_DRAG
                else -> LONG_PRESS_MODE_CAPSULE
            },
            autoHideDragMenu = p.getBoolean(KEY_AUTO_HIDE_DRAG_MENU, false),
            keepSearchState = p.getBoolean(KEY_KEEP_SEARCH_STATE, false),
            freezeDialogMode = when (p.getInt(KEY_FREEZE_DIALOG_MODE, FREEZE_CONFIRM_ALWAYS)) {
                FREEZE_CONFIRM_NEVER -> FREEZE_CONFIRM_NEVER
                FREEZE_CONFIRM_SYSTEM_ONLY -> FREEZE_CONFIRM_SYSTEM_ONLY
                else -> FREEZE_CONFIRM_ALWAYS
            },
            defaultTab = when (p.getString(KEY_DEFAULT_TAB, TAB_APPS)) {
                TAB_SHORTCUTS -> TAB_SHORTCUTS
                TAB_OTHER_SHORTCUTS -> TAB_OTHER_SHORTCUTS
                else -> TAB_APPS
            },
            favoriteAppsEnabled = p.getBoolean(KEY_FAVORITE_APPS_ENABLED, true),
            favoriteApps = favList,
            lastKeyboardExpanded = p.getBoolean(KEY_LAST_KEYBOARD_EXPANDED, true),
        )
    }

    fun setShowLabels(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_LABELS, value).apply()
    }

    fun setHorizontalSwipe(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_HORIZONTAL_SWIPE, value).apply()
    }

    fun setEnableKeyboardHaptic(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLE_KEYBOARD_HAPTIC, value).apply()
    }

    fun setEnableHaptic(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLE_HAPTIC, value).apply()
    }

    fun setClickToOpenFreeform(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_CLICK_TO_OPEN_FREEFORM, value).apply()
    }

    fun setKeyboardMode(context: Context, value: Int) {
        val normalized = if (value == KEYBOARD_MODE_DOUBLE_PINYIN) {
            KEYBOARD_MODE_DOUBLE_PINYIN
        } else {
            KEYBOARD_MODE_T9
        }
        prefs(context).edit().putInt(KEY_KEYBOARD_MODE, normalized).apply()
    }

    fun setKeyboardStateMode(context: Context, value: Int) {
        val normalized = when (value) {
            KEYBOARD_STATE_COLLAPSED -> KEYBOARD_STATE_COLLAPSED
            KEYBOARD_STATE_MEMORY -> KEYBOARD_STATE_MEMORY
            else -> KEYBOARD_STATE_EXPANDED
        }
        prefs(context).edit().putInt(KEY_KEYBOARD_STATE_MODE, normalized).apply()
    }

    fun setKeyboardAutoHide(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEYBOARD_AUTO_HIDE, value).apply()
    }

    fun setRecentDrawerMode(context: Context, value: Int) {
        val normalized = when (value) {
            RECENT_DRAWER_OFF -> RECENT_DRAWER_OFF
            RECENT_DRAWER_DEFAULT_EXPANDED -> RECENT_DRAWER_DEFAULT_EXPANDED
            else -> RECENT_DRAWER_PULL_DOWN
        }
        prefs(context).edit().putInt(KEY_RECENT_DRAWER_MODE, normalized).apply()
    }

    fun setRecentSortMode(context: Context, value: Int) {
        val normalized = if (value == RECENT_SORT_BY_COUNT) {
            RECENT_SORT_BY_COUNT
        } else {
            RECENT_SORT_BY_TIME
        }
        prefs(context).edit().putInt(KEY_RECENT_SORT_MODE, normalized).apply()
    }

    fun setDisplayLayout(context: Context, value: Int) {
        val normalized = if (value == DISPLAY_LAYOUT_LIST) {
            DISPLAY_LAYOUT_LIST
        } else {
            DISPLAY_LAYOUT_GRID
        }
        prefs(context).edit().putInt(KEY_DISPLAY_LAYOUT, normalized).apply()
    }

    fun setMirrorLayout(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_MIRROR_LAYOUT, value).apply()
    }

    fun setKeyboardSwipeLock(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEYBOARD_SWIPE_LOCK, value).apply()
    }

    fun setLongPressMode(context: Context, value: Int) {
        val normalized = if (value == LONG_PRESS_MODE_BOTTOM_DRAG) {
            LONG_PRESS_MODE_BOTTOM_DRAG
        } else {
            LONG_PRESS_MODE_CAPSULE
        }
        prefs(context).edit().putInt(KEY_LONG_PRESS_MODE, normalized).apply()
    }

    fun setAutoHideDragMenu(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_HIDE_DRAG_MENU, value).apply()
    }

    fun setKeepSearchState(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEEP_SEARCH_STATE, value).apply()
    }

    fun setFreezeDialogMode(context: Context, value: Int) {
        val normalized = when (value) {
            FREEZE_CONFIRM_NEVER -> FREEZE_CONFIRM_NEVER
            FREEZE_CONFIRM_SYSTEM_ONLY -> FREEZE_CONFIRM_SYSTEM_ONLY
            else -> FREEZE_CONFIRM_ALWAYS
        }
        prefs(context).edit().putInt(KEY_FREEZE_DIALOG_MODE, normalized).apply()
    }

    fun setDefaultTab(context: Context, value: String) {
        val normalized = when (value) {
            TAB_SHORTCUTS -> TAB_SHORTCUTS
            TAB_OTHER_SHORTCUTS -> TAB_OTHER_SHORTCUTS
            else -> TAB_APPS
        }
        prefs(context).edit().putString(KEY_DEFAULT_TAB, normalized).apply()
    }

    fun setFavoriteAppsEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_FAVORITE_APPS_ENABLED, value).apply()
    }

    fun setFavoriteApps(context: Context, keys: List<String>) {
        val serialized = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")
        prefs(context).edit().putString(KEY_FAVORITE_APPS, serialized).apply()
    }

    fun setLastKeyboardExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_LAST_KEYBOARD_EXPANDED, expanded).apply()
    }

    fun lastSearchQuery(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_LAST_SEARCH_QUERY, "") ?: ""
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun setLastSearchQuery(context: Context, tokens: List<String>) {
        prefs(context).edit().putString(KEY_LAST_SEARCH_QUERY, tokens.joinToString(",")).apply()
    }

    fun recordLaunch(context: Context, appKey: String) {
        val sp = statsPrefs(context)
        val countKey = "$STAT_PREFIX_COUNT$appKey"
        val timeKey = "$STAT_PREFIX_TIME$appKey"
        val nextCount = sp.getInt(countKey, 0) + 1
        sp.edit()
            .putInt(countKey, nextCount)
            .putLong(timeKey, System.currentTimeMillis())
            .apply()
    }

    fun clickCount(context: Context, appKey: String): Int =
        statsPrefs(context).getInt("$STAT_PREFIX_COUNT$appKey", 0)

    fun lastLaunchTime(context: Context, appKey: String): Long =
        statsPrefs(context).getLong("$STAT_PREFIX_TIME$appKey", 0L)

    fun readAllStats(context: Context): Map<String, Pair<Int, Long>> {
        val all = statsPrefs(context).all
        val counts = HashMap<String, Int>()
        val times = HashMap<String, Long>()
        for ((k, v) in all) {
            when {
                k.startsWith(STAT_PREFIX_COUNT) && v is Int ->
                    counts[k.removePrefix(STAT_PREFIX_COUNT)] = v
                k.startsWith(STAT_PREFIX_TIME) && v is Long ->
                    times[k.removePrefix(STAT_PREFIX_TIME)] = v
            }
        }
        val keys = counts.keys + times.keys
        return keys.associateWith { key -> (counts[key] ?: 0) to (times[key] ?: 0L) }
    }

    fun registerChangeListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) {
        prefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }
}
