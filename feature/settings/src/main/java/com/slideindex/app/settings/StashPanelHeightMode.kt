package com.slideindex.app.settings

/** 收纳/剪贴板侧栏高度档位。 */
enum class StashPanelHeightMode(val fraction: Float) {
    /** 满屏（默认，保持历史行为）。 */
    FULL(1f),

    /** 紧凑：约八成屏高，面板上下居中。 */
    COMPACT(0.8f),

    /** 自定义：用 `stashPanelCustomHeightFraction`。 */
    CUSTOM(0.8f),
    ;

    companion object {
        fun fromStorageKey(key: String?): StashPanelHeightMode =
            entries.firstOrNull { it.name.lowercase() == key } ?: FULL
    }
}
