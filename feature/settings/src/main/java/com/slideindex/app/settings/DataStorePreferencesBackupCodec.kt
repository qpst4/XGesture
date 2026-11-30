package com.slideindex.app.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import org.json.JSONArray
import org.json.JSONObject

/**
 * 独立 `DataStore<Preferences>` 的整份键值表备份编解码。
 *
 * 与 `SharedPreferencesBackupCodec` 使用同一套 JSON 结构（`t` 类型 + `v` 值），
 * 但这里直接操作 [Preferences]，供链接分发、快捷菜单、更新检查等独立 DataStore 使用。
 *
 * 导入是**整份替换**（先 clear 再写）：这些 DataStore 各自只服务一个功能模块，
 * 按模块恢复时整份覆盖才是“恢复成备份那一刻”的语义。
 */
object DataStorePreferencesBackupCodec {

    private const val TYPE = "t"
    private const val VALUE = "v"
    private const val TYPE_BOOLEAN = "boolean"
    private const val TYPE_INT = "int"
    private const val TYPE_LONG = "long"
    private const val TYPE_FLOAT = "float"
    private const val TYPE_STRING = "string"
    private const val TYPE_STRING_SET = "string_set"

    fun export(preferences: Preferences): String {
        val root = JSONObject()
        for ((key, value) in preferences.asMap()) {
            val entry = JSONObject()
            when (value) {
                is Boolean -> {
                    entry.put(TYPE, TYPE_BOOLEAN)
                    entry.put(VALUE, value)
                }
                is Int -> {
                    entry.put(TYPE, TYPE_INT)
                    entry.put(VALUE, value)
                }
                is Long -> {
                    entry.put(TYPE, TYPE_LONG)
                    entry.put(VALUE, value)
                }
                is Float -> {
                    entry.put(TYPE, TYPE_FLOAT)
                    entry.put(VALUE, value.toString())
                }
                is String -> {
                    entry.put(TYPE, TYPE_STRING)
                    entry.put(VALUE, value)
                }
                is Set<*> -> {
                    val strings = value.filterIsInstance<String>()
                    if (strings.size != value.size) continue
                    entry.put(TYPE, TYPE_STRING_SET)
                    entry.put(VALUE, JSONArray(strings.sorted()))
                }
                else -> continue
            }
            root.put(key.name, entry)
        }
        return root.toString()
    }

    suspend fun import(dataStore: DataStore<Preferences>, raw: String) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        dataStore.edit { prefs ->
            prefs.clear()
            for (key in root.keys()) {
                val entry = root.optJSONObject(key) ?: continue
                when (entry.optString(TYPE)) {
                    TYPE_BOOLEAN -> prefs[booleanPreferencesKey(key)] = entry.optBoolean(VALUE)
                    TYPE_INT -> prefs[intPreferencesKey(key)] = entry.optInt(VALUE)
                    TYPE_LONG -> prefs[longPreferencesKey(key)] = entry.optLong(VALUE)
                    TYPE_FLOAT -> entry.optString(VALUE).toFloatOrNull()
                        ?.let { prefs[floatPreferencesKey(key)] = it }
                    TYPE_STRING -> prefs[stringPreferencesKey(key)] = entry.optString(VALUE)
                    TYPE_STRING_SET -> {
                        val array = entry.optJSONArray(VALUE) ?: JSONArray()
                        val values = buildSet {
                            for (index in 0 until array.length()) {
                                add(array.optString(index))
                            }
                        }
                        prefs[stringSetPreferencesKey(key)] = values
                    }
                }
            }
        }
    }
}
