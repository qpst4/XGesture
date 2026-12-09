package com.slideindex.app.message

/**
 * 消息提醒手势动作的落盘格式：`slot` + 分隔符 + [MessageAction.id]。
 *
 * 存的是稳定 id 而不是枚举名：新增动作（如 [MessageAction.OpenNotificationCenter]）只要在枚举里
 * 给新 id，编码自动生效，不需要改这里；旧版本读到不认识的 id 由 [MessageAction.fromId] 落到
 * [MessageAction.Ignore]，旧数据里没有新 id 时行为完全不变。
 */
object MessageSettingsCodec {
    private const val SEP = "\u001E"

    fun encodeGestureAction(slot: String, action: MessageAction): String =
        "$slot$SEP${action.id}"

    fun decodeGestureActions(raw: Set<String>): Map<String, MessageAction> =
        raw.mapNotNull { entry ->
            val index = entry.indexOf(SEP)
            if (index <= 0) return@mapNotNull null
            val slot = entry.substring(0, index)
            val actionId = entry.substring(index + 1).toIntOrNull() ?: return@mapNotNull null
            slot to MessageAction.fromId(actionId)
        }.toMap()

    const val SLOT_TAP = "tap"
    const val SLOT_UP = "up"
    const val SLOT_DOWN = "down"
    const val SLOT_LEFT = "left"
    const val SLOT_RIGHT = "right"
    const val SLOT_LONG_PRESS = "long_press"
}
