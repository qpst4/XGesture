package com.slideindex.app.widget.component

import android.content.Context

/**
 * 「剪贴板」内置卡片自己的轻量偏好：上次停留的分类 tab。
 *
 * 卡片同时会被铺在设置面板与独立浮窗里，这个值需要跨卡片重建保留：
 * pager 的页序（`ClipboardCategory.ordinal`）。
 *
 * 为什么用独立的 `clipboard_widget` SharedPreferences 而不是主 DataStore：
 * 卡片宿主是普通 `ComposeView` / 浮窗，拿不到 Hilt 图；这个值变化频率低、体量小，
 * 直接在 Compose 里同步读一次即可。
 *
 * 这个存储已在 `SettingsBackupExternalStore.CLIPBOARD_WIDGET` 登记，并由
 * `SettingsBackupExternalStores` 的 encode/apply 接上设置备份（见仓库 AGENTS 第八条）。
 *
 * **收藏不再存这里**：v7 起收藏是 `ClipboardHistoryStore` 的 `starred` 列（记录属性）。
 * 旧键只用于一次性迁移（`ClipboardHistoryRepository.mergeLegacyFavorites`）。
 */
object ClipboardWidgetPrefs {

    /** 物理存储名；备份登记表里的 `storageName` 必须与此一致。 */
    const val PREFS_NAME = "clipboard_widget"

    private const val KEY_FAVORITES = "favorites"
    private const val KEY_SELECTED_TAB = "selected_tab"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * v6 及更早版本的收藏集合（条目 id）。
     *
     * 只给一次性迁移读：v7 起收藏在数据库 `starred` 列里，**不要再往这里写**。
     */
    fun favorites(context: Context): Set<String> = runCatching {
        prefs(context).getStringSet(KEY_FAVORITES, emptySet())?.toSet().orEmpty()
    }.getOrDefault(emptySet())

    /** 迁移完成后清掉旧收藏键（含从旧备份恢复回来的数据）。 */
    internal fun clearFavorites(context: Context) {
        prefs(context).edit().remove(KEY_FAVORITES).apply()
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
