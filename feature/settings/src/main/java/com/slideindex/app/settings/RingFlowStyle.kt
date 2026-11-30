package com.slideindex.app.settings

/** 环形罗盘图标底板：现状是每格独立，新增一整块圆盘。 */
enum class RingPlateStyle(val storageKey: String) {
    SEPARATE("separate"),
    UNIFIED_DISC("unified_disc"),
    ;

    companion object {
        fun fromStorageKey(key: String?): RingPlateStyle =
            entries.firstOrNull { it.storageKey == key } ?: SEPARATE
    }
}

/** 环形罗盘圆心：固定屏幕中心，或跟随拖拽触点。 */
enum class RingAnchorMode(val storageKey: String) {
    CENTER("center"),
    FOLLOW_TOUCH("follow_touch"),
    ;

    companion object {
        fun fromStorageKey(key: String?): RingAnchorMode =
            entries.firstOrNull { it.storageKey == key } ?: CENTER
    }
}
