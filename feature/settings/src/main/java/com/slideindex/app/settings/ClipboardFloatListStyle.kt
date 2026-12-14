package com.slideindex.app.settings

/**
 * 浮动剪贴板的列表呈现样式（设置项「浮动剪贴板 → 列表样式」）。
 *
 * - [CARD]：一条一张卡的两列瀑布流（上游默认外观）；
 * - [SINGLE_LINE]：一条一行的紧凑列表；
 * - [DETAIL_CARD]：本仓库个性化的**多行列表**（单栏铺满、正文多行、图集相册条、来源/收藏等），
 *   实现在 `ClipboardDetailCard.kt`。
 *
 * 前两种保持上游原实现不变，只有选中 [DETAIL_CARD] 时才走个性化 UI —— 这样同步上游时
 * 冲突面只落在样式分支的那几个 `if` 上。
 *
 * 存储用 [id]（`AppSettingsSlices.clipboardFloatListStyleId`），必须**只增不改**：
 * 老版本读到未知 id 会退化成 [SINGLE_LINE]。
 */
enum class ClipboardFloatListStyle(val id: Int) {
    CARD(0),
    SINGLE_LINE(1),
    DETAIL_CARD(2),
    ;

    companion object {
        fun fromId(id: Int): ClipboardFloatListStyle = entries.firstOrNull { it.id == id } ?: SINGLE_LINE
    }
}
