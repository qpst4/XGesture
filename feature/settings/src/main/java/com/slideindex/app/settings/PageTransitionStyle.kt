package com.slideindex.app.settings

/**
 * 应用内页面转场样式。持久化只存 [id]，新增样式追加枚举即可。
 *
 * 只影响 Miuix NavDisplay 承载的页面（主窗口四个 tab 的栈 + 动作参数配置页）；
 * 独立 Activity 仍走系统窗口动画。
 */
enum class PageTransitionStyle(val id: Int) {
    /** Miuix 默认：整页从右侧滑入，被覆盖页做四分之一宽视差。 */
    MIUIX(0),

    /** AOSP 卡片：AOSP 窗口动画，push/pop 位移 96dp + 淡入，手势返回时整页缩放。 */
    CARD(1),
    ;

    companion object {
        fun fromId(id: Int): PageTransitionStyle = entries.firstOrNull { it.id == id } ?: MIUIX
    }
}
