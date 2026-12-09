package com.slideindex.app.widget.component

import android.content.Context

/**
 * 「剪贴板」内置卡片自己的轻量偏好：收藏 id 与上次停留的分类 tab。
 *
 * 卡片同时会被铺在设置面板与独立浮窗里，这两项都需要跨卡片重建保留：
 * - 收藏：`Set<String>`，值是 [com.slideindex.app.clipboard.ClipboardEntry.id]；
 * - 当前 tab：pager 的页序（`ClipboardCategory.ordinal`）。
 *
 * 为什么用独立的 `clipboard_widget` SharedPreferences 而不是主 DataStore：
 * 卡片宿主是普通 `ComposeView` / 浮窗，拿不到 Hilt 图；这两个值变化频率低、体量小，
 * 直接在 Compose 里同步读一次即可。
 *
 * 这个存储已在 `SettingsBackupExternalStore.CLIPBOARD_WIDGET` 登记，并由
 * `SettingsBackupExternalStores` 的 encode/apply 接上设置备份（见仓库 AGENTS 第八条）。
 */
object ClipboardWidgetPrefs {

    /** 物理存储名；备份登记表里的 `storageName` 必须与此一致。 */
    const val PREFS_NAME = "clipboard_widget"

    private const val KEY_FAVORITES = "favorites"
    private const val KEY_SELECTED_TAB = "selected_tab"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 当前收藏的条目 id；读取失败 / 首次使用时为空集。 */
    fun favorites(context: Context): Set<String> = runCatching {
        prefs(context).getStringSet(KEY_FAVORITES, emptySet())?.toSet().orEmpty()
    }.getOrDefault(emptySet())

    /**
     * 切换 [id] 的收藏态，返回切换后是否为「已收藏」。
     *
     * 单条收藏走这里；整组收藏/取消收藏由卡片一次算好集合后调 [setFavorites]，
     * 避免逐条 toggle 触发多次磁盘写。
     */
    fun toggleFavorite(context: Context, id: String): Boolean {
        val current = favorites(context).toMutableSet()
        val nowFavorite = if (current.remove(id)) false else current.add(id)
        setFavorites(context, current)
        return nowFavorite
    }

    /** 整组写入收藏集合（值与 [favorites] 同口径）。 */
    internal fun setFavorites(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_FAVORITES, ids).apply()
    }

    /** 上次停留的分类 tab（pager 页序）；越界由调用方按分类数夹取。 */
    fun selectedTab(context: Context): Int = runCatching {
        prefs(context).getInt(KEY_SELECTED_TAB, 0)
    }.getOrDefault(0)

    /** 翻页 / 点 tab 后写回当前页序。 */
    fun setSelectedTab(context: Context, index: Int) {
        prefs(context).edit().putInt(KEY_SELECTED_TAB, index).apply()
    }
}
