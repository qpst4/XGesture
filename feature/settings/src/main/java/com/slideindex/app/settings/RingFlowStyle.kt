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

/**
 * 环形罗盘的布局取值范围。
 *
 * 读写两侧（[SettingsSnapshotReader] / [OverlaySettingsMutator]）共用同一份上下限，
 * 避免"滑杆能拖到 120、读回来被夹到 96"这种两边各写一份常量、迟早不一致的老问题。
 */
object DragDropFlowRingLimits {
    /**
     * 罗盘半径（图标圈半径）。
     *
     * 这个值**直接决定罗盘大小**；图标大小不再参与半径计算（只影响图块/底板尺寸）。
     * 实际渲染仍会被"窗口可用半径"夹一次，避免超出可视区。
     */
    const val MIN_RADIUS_DP = 80f
    const val MAX_RADIUS_DP = 240f
    const val DEFAULT_RADIUS_DP = 132f

    /** 图标大小（图标方块边长）：默认 44dp 与改造前的固定尺寸一致。 */
    const val MIN_ICON_DP = 32f
    const val MAX_ICON_DP = 64f
    const val DEFAULT_ICON_DP = 44f
}
