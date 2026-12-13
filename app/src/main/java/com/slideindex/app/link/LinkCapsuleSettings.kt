package com.slideindex.app.link

/**
 * 剪贴板命中链接规则时，侧边胶囊消息里显示什么。
 *
 * 三种形态都保留：有人只想看图标（一眼认出是哪个 App），有人只想看规则名（图标都差不多时更快），
 * 默认两者都显示。
 */
enum class LinkCapsuleDisplay(val storageKey: String) {
    ICON("icon"),
    NAME("name"),
    ICON_AND_NAME("icon_and_name"),
    ;

    companion object {
        fun fromStorageKey(key: String?): LinkCapsuleDisplay =
            entries.firstOrNull { it.storageKey == key } ?: ICON_AND_NAME
    }
}

/**
 * 队列弹出动画。
 *
 * 三种都用同一套"逐条错开"的节奏，只是入场方式不同：
 * 有人喜欢从边缘推出来（滑入，默认，最贴近"贴着侧边"的语义），
 * 有人觉得淡入最安静，也有人喜欢带一点回弹的缩放。
 */
enum class LinkCapsuleAnimation(val storageKey: String) {
    SLIDE("slide"),
    FADE("fade"),
    SCALE("scale"),
    ;

    companion object {
        fun fromStorageKey(key: String?): LinkCapsuleAnimation =
            entries.firstOrNull { it.storageKey == key } ?: SLIDE
    }
}

/** 胶囊消息的外观设置（扩展 → 链接分发 → 胶囊消息）。 */
data class LinkCapsuleSettings(
    /** 总开关：关掉后剪贴板命中规则不再弹胶囊（已有实现照旧，只是不提示）。 */
    val enabled: Boolean = true,
    /** 胶囊高度（dp）；图标、字号、内边距都按它等比缩放。 */
    val sizeDp: Float = LinkCapsuleLimits.DEFAULT_SIZE_DP,
    /** 队列里相邻两条胶囊的间距（dp）。 */
    val spacingDp: Float = LinkCapsuleLimits.DEFAULT_SPACING_DP,
    val display: LinkCapsuleDisplay = LinkCapsuleDisplay.ICON_AND_NAME,
    /** 每条胶囊停留多久后自动收起（秒）；拖动/吸附期间不计时。 */
    val dismissSeconds: Float = LinkCapsuleLimits.DEFAULT_DURATION_SECONDS,
    val animation: LinkCapsuleAnimation = LinkCapsuleAnimation.SLIDE,
)

/**
 * 取值范围与默认值：读写两侧共用一份，避免"滑杆能拖到 56、读回被夹到 48"。
 *
 * 默认值刻意等于改造前的硬编码尺寸（36dp 高、6dp 间距），所以老用户不动设置时外观不变。
 */
object LinkCapsuleLimits {
    const val MIN_SIZE_DP = 32f
    const val MAX_SIZE_DP = 56f
    const val DEFAULT_SIZE_DP = 36f

    const val MIN_SPACING_DP = 0f
    const val MAX_SPACING_DP = 24f
    const val DEFAULT_SPACING_DP = 6f

    /** 停留时长（秒）：默认 8 秒，与改造前一致；下限 2 秒避免"还没看清就没了"。 */
    const val MIN_DURATION_SECONDS = 2f
    const val MAX_DURATION_SECONDS = 20f
    const val DEFAULT_DURATION_SECONDS = 8f
}
