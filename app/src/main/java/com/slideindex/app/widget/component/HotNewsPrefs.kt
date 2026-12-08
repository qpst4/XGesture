package com.slideindex.app.widget.component

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 热点资讯的本地配置与收藏。
 *
 * 存储：SharedPreferences `hot_news_prefs`，已登记在 `SettingsBackupExternalStore.HOT_NEWS`，
 * 随设置备份一起导出/恢复（`AGENTS` 第八条：新增持久化必须在备份表登记）。
 */
object HotNewsPrefs {

    const val PREFS_NAME = "hot_news_prefs"

    private const val KEY_ENABLED = "enabled_sources"   // 逗号分隔的 sourceId，按展示顺序
    private const val KEY_REFRESH = "refresh_minutes"
    private const val KEY_SHOW_HOT = "show_hot"
    private const val KEY_FAVORITES = "favorites"        // JSON 数组
    private const val KEY_FLOAT_W = "float_width_dp"
    private const val KEY_FLOAT_H = "float_height_dp"
    private const val KEY_CUSTOM = "custom_sources"
    private const val KEY_AGGREGATE = "aggregate_bases"
    private const val KEY_OPEN_IN_APP = "open_in_app"
    private const val KEY_WIDGET_STYLE = "widget_style"
    private const val KEY_WIDGET_SORT_MODE = "widget_sort_mode"

    const val WIDGET_STYLE_DIFFUSE = 0
    const val WIDGET_STYLE_MINIMAL = 1
    const val SORT_DEFAULT = 0
    const val SORT_HOT = 1
    const val SORT_TIME = 2

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 启用中的源，按用户排序；空 = 全部启用（默认顺序）。 */
    fun enabledSources(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_ENABLED, null) ?: return HotNewsSources.ALL.map { it.id }
        val ids = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val known = ids.filter { id -> HotNewsSources.ALL.any { it.id == id } }
        return known.ifEmpty { HotNewsSources.ALL.map { it.id } }
    }

    fun setEnabledSources(context: Context, ids: List<String>) {
        prefs(context).edit().putString(KEY_ENABLED, ids.joinToString(",")).apply()
    }

    fun refreshMinutes(context: Context): Int =
        prefs(context).getInt(KEY_REFRESH, 10).coerceIn(1, 120)

    fun setRefreshMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_REFRESH, minutes.coerceIn(1, 120)).apply()
    }

    fun showHot(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_HOT, true)

    fun setShowHot(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_HOT, value).apply()
    }

    fun floatSize(context: Context): Pair<Int, Int> = prefs(context).let {
        it.getInt(KEY_FLOAT_W, 310).coerceIn(200, 900) to it.getInt(KEY_FLOAT_H, 420).coerceIn(160, 1200)
    }

    fun setFloatSize(context: Context, widthDp: Int, heightDp: Int) {
        prefs(context).edit()
            .putInt(KEY_FLOAT_W, widthDp.coerceIn(200, 900))
            .putInt(KEY_FLOAT_H, heightDp.coerceIn(160, 1200))
            .apply()
    }

    // ---------------------------------------------------------------- 自定义 RSS / 聚合实例 / 单击动作

    data class CustomSource(val id: String, val name: String, val url: String)

    fun customSources(context: Context): List<CustomSource> {
        val raw = prefs(context).getString(KEY_CUSTOM, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: continue
                add(
                    CustomSource(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        url = o.optString("url"),
                    ),
                )
            }
        }
    }

    fun addCustomSource(context: Context, url: String, name: String): CustomSource {
        val id = "custom_" + System.currentTimeMillis().toString(36)
        val display = name.ifBlank { runCatching { java.net.URI(url).host }.getOrNull().orEmpty() }
        val list = customSources(context) + CustomSource(id, display.ifBlank { url }, url)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)) }
        prefs(context).edit().putString(KEY_CUSTOM, arr.toString()).apply()
        return list.last()
    }

    fun removeCustomSource(context: Context, id: String) {
        val list = customSources(context).filterNot { it.id == id }
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)) }
        prefs(context).edit().putString(KEY_CUSTOM, arr.toString()).apply()
    }

    /** 聚合实例地址：每行一个；空 = 用默认常量。 */
    fun aggregateBases(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_AGGREGATE, null).orEmpty()
        val list = raw.split('\n').map { it.trim() }.filter { it.startsWith("http") }
        return list.ifEmpty { listOf(HotNewsRepository.DEFAULT_AGGREGATE_BASE) }
    }

    fun setAggregateBases(context: Context, text: String) {
        prefs(context).edit().putString(KEY_AGGREGATE, text.trim()).apply()
    }

    /** true = 内置详情页，false = 浏览器打开。 */
    fun openInApp(context: Context): Boolean = prefs(context).getBoolean(KEY_OPEN_IN_APP, true)

    fun setOpenInApp(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_OPEN_IN_APP, value).apply()
    }

    /** 组件样式：[WIDGET_STYLE_DIFFUSE]（0 弥散光感）或 [WIDGET_STYLE_MINIMAL]（1 经典极简）。 */
    fun widgetStyle(context: Context): Int =
        prefs(context).getInt(KEY_WIDGET_STYLE, WIDGET_STYLE_DIFFUSE)
            .coerceIn(WIDGET_STYLE_DIFFUSE, WIDGET_STYLE_MINIMAL)

    fun setWidgetStyle(context: Context, style: Int) {
        prefs(context).edit()
            .putInt(KEY_WIDGET_STYLE, style.coerceIn(WIDGET_STYLE_DIFFUSE, WIDGET_STYLE_MINIMAL))
            .apply()
    }

    /** 卡片排序方式：[SORT_DEFAULT]=0 / [SORT_HOT]=1 / [SORT_TIME]=2。 */
    fun widgetSortMode(context: Context): Int =
        prefs(context).getInt(KEY_WIDGET_SORT_MODE, SORT_DEFAULT).coerceIn(SORT_DEFAULT, SORT_TIME)

    fun setWidgetSortMode(context: Context, mode: Int) {
        prefs(context).edit()
            .putInt(KEY_WIDGET_SORT_MODE, mode.coerceIn(SORT_DEFAULT, SORT_TIME))
            .apply()
    }

    // ---------------------------------------------------------------- 收藏

    fun favorites(context: Context): List<HotItem> {
        val raw = prefs(context).getString(KEY_FAVORITES, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<HotItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: continue
            out += HotItem(
                id = o.optString("id"),
                title = o.optString("title"),
                url = o.optString("url"),
                sourceId = o.optString("sourceId"),
                sourceName = o.optString("sourceName"),
                rank = o.optInt("rank", 0),
                hotText = o.optString("hotText").takeIf { it.isNotBlank() },
            )
        }
        return out
    }

    fun isFavorite(context: Context, id: String): Boolean =
        favorites(context).any { it.id == id }

    /** 返回 true 表示加入收藏，false 表示取消。 */
    fun toggleFavorite(context: Context, item: HotItem): Boolean {
        val current = favorites(context).toMutableList()
        val existed = current.any { it.id == item.id }
        if (existed) {
            current.removeAll { it.id == item.id }
        } else {
            current.add(0, item)
        }
        val arr = JSONArray()
        current.forEach { fav ->
            arr.put(
                JSONObject()
                    .put("id", fav.id)
                    .put("title", fav.title)
                    .put("url", fav.url)
                    .put("sourceId", fav.sourceId)
                    .put("sourceName", fav.sourceName)
                    .put("rank", fav.rank)
                    .put("hotText", fav.hotText.orEmpty()),
            )
        }
        prefs(context).edit().putString(KEY_FAVORITES, arr.toString()).apply()
        return !existed
    }
}
