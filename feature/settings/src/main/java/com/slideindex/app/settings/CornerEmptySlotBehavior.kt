package com.slideindex.app.settings

/** 边角轮盘空槽（GestureAction.None）的显示/填充策略。 */
enum class CornerEmptySlotBehavior(val storageKey: String) {
    /** 编辑态也完全透明，不画空槽。 */
    TRANSPARENT("transparent"),

    /** 运行时用当前已安装应用动态填充空槽。 */
    AUTO_FILL("auto_fill"),
    ;

    companion object {
        fun fromStorageKey(key: String?): CornerEmptySlotBehavior =
            entries.firstOrNull { it.storageKey == key } ?: TRANSPARENT
    }
}
