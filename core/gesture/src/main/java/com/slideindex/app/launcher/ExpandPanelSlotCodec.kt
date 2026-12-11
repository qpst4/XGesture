package com.slideindex.app.launcher

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.SlotPickerKind
import com.slideindex.app.gesture.sanitizeForSlotPicker

object ExpandPanelSlotCodec {
    /** 新装默认槽位数。存储与 UI 不再以此为上限（反馈：快捷应用不固定限制 8 个）。 */
    const val DEFAULT_SLOT_COUNT = 8
    private const val SLOT_SEP = ","

    /**
     * 变长编码：逐槽写 token（空槽 = 空 token），**不截断、不补空**——
     * 尾空槽原样保留，格数不会因编解码跳变。
     *
     * 旧版兼容：旧 decode 只读前 8 个 token（第 9+ 忽略）；旧 encode 会把 >8 截断——
     * 这是已拍板接受的窄降级风险（仅"装回旧版后编辑槽位"触发；备份是原始键值往返，不丢）。
     */
    fun encode(slots: List<GestureAction?>): String =
        slots.joinToString(SLOT_SEP) { action ->
            when {
                action == null || action is GestureAction.None -> ""
                else -> QuickLauncherItemCodec.encodeActionPayload(sanitizeAction(action))
            }
        }

    fun decode(raw: String?): List<GestureAction?> {
        if (raw.isNullOrBlank()) return List(DEFAULT_SLOT_COUNT) { null }
        return raw.split(SLOT_SEP).map { part ->
            when {
                part.isBlank() -> null
                else -> QuickLauncherItemCodec.parseActionPayload(part)?.let(::sanitizeAction)
                    ?: GestureAction.LaunchApp(part)
            }
        }
    }

    private fun sanitizeAction(action: GestureAction): GestureAction =
        action.sanitizeForSlotPicker(SlotPickerKind.OverlayTap)
}