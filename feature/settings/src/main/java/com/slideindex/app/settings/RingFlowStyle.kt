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
     * 圈距（相邻图标沿圆周的间距）。
     *
     * 下限只是滑杆行程的起点：实际占位不会小于一格底板宽（防止相邻图标叠在一起），
     * 所以 32~70dp 这一段主要用来"确认密度"，真正拉开距离靠上半段。
     * 上限放到 240dp：外圈周长约 830dp（设计半径 132dp），240dp 时一圈只排得下 3 个，
     * 这样才够把图标摊开。装不下时渲染层会自动回压（见 RingFlowContent 的 fitPitchPx）。
     */
    const val MIN_SPACING_DP = 32f
    const val MAX_SPACING_DP = 240f
    const val DEFAULT_SPACING_DP = 72f

    /** 图标大小（图标方块边长）：默认 44dp 与改造前的固定尺寸一致。 */
    const val MIN_ICON_DP = 32f
    const val MAX_ICON_DP = 64f
    const val DEFAULT_ICON_DP = 44f
}
