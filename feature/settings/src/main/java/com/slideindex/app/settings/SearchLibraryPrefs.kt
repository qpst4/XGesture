package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.gesture.GestureActionType
import org.json.JSONObject

/**
 * 搜索面板「库（动作与组件）」的条目偏好：别名 / 隐藏 / 是否打开配置。
 *
 * 键一律用 [GestureActionType.name]（不是 id）：枚举以后重排不会串味，导出备份也能人读。
 * 别名语义与「应用别名」一致——**设了别名就只能搜别名**，但结果里仍显示原名。
 *
 * 与 [com.slideindex.app.data.SearchAppPrefs] 一样是独立 SharedPreferences；
 * 已登记到 [SettingsBackupExternalStore.SEARCH_LIBRARY_PREFS]，随搜索模块一起备份。
 */
object SearchLibraryPrefs {

    const val PREFS_NAME = "search_library_prefs"

    private const val KEY_ALIASES = "aliases"
    private const val KEY_HIDDEN = "hidden_types"
    private const val KEY_OPENS_CONFIG = "opens_config_types"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- 别名

    fun aliases(context: Context): Map<String, String> = runCatching {
        val raw = prefs(context).getString(KEY_ALIASES, null) ?: return emptyMap()
        val json = JSONObject(raw)
        buildMap {
            json.keys().forEach { key ->
                val value = json.optString(key).trim()
                if (value.isNotEmpty()) put(key, value)
            }
        }
    }.getOrDefault(emptyMap())

    fun aliasOf(context: Context, type: GestureActionType): String =
        aliases(context)[type.name].orEmpty()

    fun setAlias(context: Context, type: GestureActionType, alias: String) {
        runCatching {
            val updated = aliases(context).toMutableMap()
            val trimmed = alias.trim()
            if (trimmed.isEmpty()) updated -= type.name else updated[type.name] = trimmed
            val json = JSONObject()
            updated.forEach { (key, value) -> json.put(key, value) }
            prefs(context).edit().putString(KEY_ALIASES, json.toString()).apply()
        }
    }

    // ---------------------------------------------------------------- 隐藏

    fun hiddenTypes(context: Context): Set<String> = runCatching {
        prefs(context).getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()
    }.getOrDefault(emptySet())

    fun isHidden(context: Context, type: GestureActionType): Boolean =
        type.name in hiddenTypes(context)

    fun setHidden(context: Context, type: GestureActionType, hidden: Boolean) {
        runCatching {
            val updated = hiddenTypes(context).toMutableSet()
            if (hidden) updated += type.name else updated -= type.name
            prefs(context).edit().putStringSet(KEY_HIDDEN, updated).apply()
        }
    }

    // ---------------------------------------------------------------- 打开配置

    fun opensConfigTypes(context: Context): Set<String> = runCatching {
        prefs(context).getStringSet(KEY_OPENS_CONFIG, emptySet()).orEmpty().toSet()
    }.getOrDefault(emptySet())

    /** 该动作在**搜索结果**里点击时是否打开配置页（而不是立即执行）。 */
    fun opensConfig(context: Context, type: GestureActionType): Boolean =
        type.name in opensConfigTypes(context)

    fun setOpensConfig(context: Context, type: GestureActionType, enabled: Boolean) {
        runCatching {
            val updated = opensConfigTypes(context).toMutableSet()
            if (enabled) updated += type.name else updated -= type.name
            prefs(context).edit().putStringSet(KEY_OPENS_CONFIG, updated).apply()
        }
    }
}
