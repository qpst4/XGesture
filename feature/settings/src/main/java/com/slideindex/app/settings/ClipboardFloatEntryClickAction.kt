package com.slideindex.app.settings

/**
 * 「单击剪贴板条目」的动作。
 *
 * 上游原有 [PASTE] / [COPY] / [COPY_AND_PASTE]（旧剪贴板浮窗的点击动作）；
 * 本分支新增 [MENU] 作为剪贴板卡片「单击动作」设置的默认档：单击弹条目菜单
 *（复制 / 粘贴 / 分享 / 浏览器，见 ClipboardCard 的 openEntryMenu），保持上游现状。
 */
enum class ClipboardFloatEntryClickAction(val storageValue: String) {
    MENU("menu"),
    PASTE("paste"),
    COPY("copy"),
    COPY_AND_PASTE("copy_and_paste"),
    ;

    companion object {
        /** 剪贴板卡片「单击动作」下拉里给用户列的三档（[COPY] 仅为兼容旧存储保留，不暴露）。 */
        val selectable: List<ClipboardFloatEntryClickAction> = listOf(MENU, PASTE, COPY_AND_PASTE)

        fun fromStorage(value: String?): ClipboardFloatEntryClickAction =
            entries.firstOrNull { it.storageValue == value } ?: MENU
    }
}
