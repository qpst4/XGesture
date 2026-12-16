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
    /** 显示命中的那段文字（作者版的「句子」样式）：一眼看出为什么弹。 */
    SENTENCE("sentence"),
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
    /** 粒子聚合：一圈小点从外向内收拢，同时胶囊本体淡入放大。 */
    PARTICLE("particle"),
    ;

    companion object {
        fun fromStorageKey(key: String?): LinkCapsuleAnimation =
            entries.firstOrNull { it.storageKey == key } ?: SLIDE
    }
}

/**
 * 弹出方向（"滑入"动画的位移方向）。
 *
 * - [AUTO]：跟随胶囊贴的边——贴右边就从屏幕内侧往边推（自内向外），贴左边反之；
 * - [INNER_TO_OUTER] / [OUTER_TO_INNER]：屏幕内侧 ↔ 外侧，与贴哪边无关；
 * - [LEFT_TO_RIGHT] / [RIGHT_TO_LEFT] / [TOP_TO_BOTTOM] / [BOTTOM_TO_TOP]：显式方向。
 *
 * 说明：`OUTER_TO_INNER`（自外向内）与显式朝外侧的方向，起始位移落在窗口之外，
 * 会被窗口边界裁掉——视觉上正好是"从屏幕边缘后面滑出来"。
 */
enum class LinkCapsuleAnimationDirection(val storageKey: String) {
    AUTO("auto"),
    INNER_TO_OUTER("inner_out"),
    OUTER_TO_INNER("outer_in"),
    LEFT_TO_RIGHT("ltr"),
    RIGHT_TO_LEFT("rtl"),
    TOP_TO_BOTTOM("ttb"),
    BOTTOM_TO_TOP("btt"),
    ;

    companion object {
        fun fromStorageKey(key: String?): LinkCapsuleAnimationDirection =
            entries.firstOrNull { it.storageKey == key } ?: AUTO
    }
}

/**
 * 队列退出效果。
 *
 * [TOGETHER]：一起淡出（改造前的行为，最省事）；
 * [SEQUENTIAL]：依次退出，**先弹出的先退**（FIFO）——一眼能看出"处理完了"。
 */
enum class LinkCapsuleExitMode(val storageKey: String) {
    TOGETHER("together"),
    SEQUENTIAL("sequential"),
    ;

    companion object {
        fun fromStorageKey(key: String?): LinkCapsuleExitMode =
            entries.firstOrNull { it.storageKey == key } ?: TOGETHER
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
    /** 队列里相邻两条的入场错开间隔（毫秒）；0 = 同时入场。 */
    val staggerMs: Int = LinkCapsuleLimits.DEFAULT_STAGGER_MS,
    /** 滑入方向（仅"滑入"动画使用）。 */
    val direction: LinkCapsuleAnimationDirection = LinkCapsuleAnimationDirection.AUTO,
    /** 退出效果：一起退 / 依次退（先弹出的先退）。 */
    val exitMode: LinkCapsuleExitMode = LinkCapsuleExitMode.TOGETHER,
    /** 入场阻尼系数：1.0 = 临界阻尼（不回弹），越小回弹越明显。 */
    val damping: Float = LinkCapsuleLimits.DEFAULT_DAMPING,
    /** 队列里最多同时显示几条（多出来的按顺序截断）。 */
    val maxItems: Int = LinkCapsuleLimits.DEFAULT_MAX_ITEMS,
    /** 点面板外空白处收起。 */
    val dismissOnTouchOutside: Boolean = true,
    /** 没有命中任何规则时，也弹一条「打开链接」的手动胶囊。 */
    val hideWhenUnmatched: Boolean = false,
    /** 弹胶囊时同时发一条通知（内容可点、可复制）。 */
    val notifyEnabled: Boolean = false,
    /** 入场动画时长（毫秒）；缩放/阻尼动画仍由弹簧决定。 */
    val animationDurationMs: Int = LinkCapsuleLimits.DEFAULT_ANIMATION_MS,
    /** 长按文本触发规则匹配（需要 Shizuku 触摸流，和全局长按拖拽共用）。 */
    val longPressEnabled: Boolean = false,
    /** 长按判定时长（毫秒）。 */
    val longPressMs: Int = LinkCapsuleLimits.DEFAULT_LONG_PRESS_MS,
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

    /** 队列错开间隔（毫秒）：默认 60，与改造前一致。 */
    const val MIN_STAGGER_MS = 0
    const val MAX_STAGGER_MS = 300
    const val DEFAULT_STAGGER_MS = 60

    /** 阻尼系数：1.0 不回弹；0.4 明显回弹（弹簧感）。 */
    const val MIN_DAMPING = 0.4f
    const val MAX_DAMPING = 1.0f
    const val DEFAULT_DAMPING = 1.0f

    /** 队列最多几条：1–12，默认 6。 */
    const val MIN_MAX_ITEMS = 1
    const val MAX_MAX_ITEMS = 12
    const val DEFAULT_MAX_ITEMS = 6

    /** 入场动画时长（毫秒）：200–1200，默认 420。 */
    const val MIN_ANIMATION_MS = 200
    const val MAX_ANIMATION_MS = 1200
    const val DEFAULT_ANIMATION_MS = 420

    /** 长按判定时长：200–1500ms，默认 500。 */
    const val MIN_LONG_PRESS_MS = 200
    const val MAX_LONG_PRESS_MS = 1500
    const val DEFAULT_LONG_PRESS_MS = 500
}
