package com.slideindex.app.message

enum class MessageAction(val id: Int) {
    Read(0),
    ReadInSmallWindow(1),
    Ignore(2),
    IgnoreAndRemove(3),
    Dnd5Min(4),
    QuickReply(5),
    IgnoreAll(6),
    IgnoreAndRemoveAll(7),
    QuickReplyAndIgnore(8),
    QuickReplyAndRemove(9),
    IgnoreSameSource(10),
    IgnoreSameSourceAndRemove(11),
    /** 侧边气泡专用：长按不松手直接拖动气泡位置，松手保存。 */
    MoveSideBubble(12),

    /** 打开通知聚合浮窗；没有悬浮窗权限时由宿主退回到 App 内通知历史页。 */
    OpenNotificationCenter(13),
    ;

    val affectsAllDisplayed: Boolean
        get() = this == IgnoreAll || this == IgnoreAndRemoveAll

    val affectsSameSource: Boolean
        get() = this == IgnoreSameSource || this == IgnoreSameSourceAndRemove

    val opensQuickReply: Boolean
        get() = this == QuickReply || this == QuickReplyAndIgnore || this == QuickReplyAndRemove

    companion object {
        fun fromId(id: Int): MessageAction =
            entries.firstOrNull { it.id == id } ?: Ignore
    }
}
