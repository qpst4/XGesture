package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.gesture.GestureActionType
import org.json.JSONObject

/**
 * 搜索面板「库（动作与组件）」的条目偏好：别名 / 隐藏 / 是否打开配置。
 *
 * 键是**条目 key**：`action:<GestureActionType.name>` / `composite:<id>` /
 * `macro:<id>` / `component:<type>` / `direct:<ActivityShortcut.id>`。用 key 而不是
 * 类型名，是为了让组合动作、手势宏、微件组件与「我的直达」也能共用同一套偏好；
 * 动作相关的旧方法只是给 key 套一层前缀。
 *
 * 别名语义与「应用别名」一致：**设了别名就只能搜别名**，但结果里仍显示原名。
 */
object SearchLibraryPrefs {

    const val PREFS_NAME = "search_library_prefs"

    private const val KEY_ALIASES = "aliases"
    private const val KEY_HIDDEN = "hidden_types"
    private const val KEY_OPENS_CONFIG = "opens_config_types"

    fun actionKey(type: GestureActionType): String = "action:${type.name}"

    /** 「应用内直达 → 我的直达」条目的偏好 key。 */
    fun directKey(id: String): String = "direct:$id"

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

    fun aliasOf(context: Context, key: String): String = aliases(context)[key].orEmpty()

    fun setAlias(context: Context, key: String, alias: String) {
        runCatching {
            val updated = aliases(context).toMutableMap()
            val trimmed = alias.trim()
            if (trimmed.isEmpty()) updated -= key else updated[key] = trimmed
            val json = JSONObject()
            updated.forEach { (k, v) -> json.put(k, v) }
            prefs(context).edit().putString(KEY_ALIASES, json.toString()).apply()
        }
    }

    fun aliasOf(context: Context, type: GestureActionType): String = aliasOf(context, actionKey(type))

    fun setAlias(context: Context, type: GestureActionType, alias: String) =
        setAlias(context, actionKey(type), alias)

    // ---------------------------------------------------------------- 隐藏

    fun hiddenKeys(context: Context): Set<String> = runCatching {
        prefs(context).getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()
    }.getOrDefault(emptySet())

    fun isHidden(context: Context, key: String): Boolean = key in hiddenKeys(context)

    fun setHidden(context: Context, key: String, hidden: Boolean) {
        runCatching {
            val updated = hiddenKeys(context).toMutableSet()
            if (hidden) updated += key else updated -= key
            prefs(context).edit().putStringSet(KEY_HIDDEN, updated).apply()
        }
    }

    fun isHidden(context: Context, type: GestureActionType): Boolean = isHidden(context, actionKey(type))

    fun setHidden(context: Context, type: GestureActionType, hidden: Boolean) =
        setHidden(context, actionKey(type), hidden)

    // ---------------------------------------------------------------- 打开配置

    fun opensConfigKeys(context: Context): Set<String> = runCatching {
        prefs(context).getStringSet(KEY_OPENS_CONFIG, emptySet()).orEmpty().toSet()
    }.getOrDefault(emptySet())

    fun opensConfig(context: Context, key: String): Boolean = key in opensConfigKeys(context)

    fun setOpensConfig(context: Context, key: String, enabled: Boolean) {
        runCatching {
            val updated = opensConfigKeys(context).toMutableSet()
            if (enabled) updated += key else updated -= key
            prefs(context).edit().putStringSet(KEY_OPENS_CONFIG, updated).apply()
        }
    }

    fun opensConfig(context: Context, type: GestureActionType): Boolean =
        opensConfig(context, actionKey(type))

    fun setOpensConfig(context: Context, type: GestureActionType, enabled: Boolean) =
        setOpensConfig(context, actionKey(type), enabled)
}
