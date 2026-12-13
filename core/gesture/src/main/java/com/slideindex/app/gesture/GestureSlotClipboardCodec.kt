package com.slideindex.app.gesture

import java.util.Base64

/**
 * 「触钮槽位设置」的剪贴板编解码。
 *
 * 用途：在「触钮集合 → 某个触钮 → 滑动手势」列表里，长按一行可以复制该槽位的
 * **操作类型 + 触发模式**，再长按另一行粘贴（可以跨触钮、跨侧、跨档位，因为它只是一段文本）。
 *
 * 为什么走系统剪贴板而不是进程内单例：
 * - 编辑页可能被系统回收，进程内静态变量会丢；剪贴板不会。
 * - 用户还能顺手把它贴给自己/别人，行为上仍然是"一段文本"，不需要额外的持久化登记
 *   （仓库 AGENTS §8 要求新增持久化必须在备份登记表里登记）。
 *
 * 格式刻意做成**单行、可读、带版本前缀**：
 * ```
 * xgesture-slot:1:5|CONTINUOUS|ZWNobyBoaQ==
 *   └ 前缀+版本     └ typeId └ 触发模式  └ payload（URL-safe Base64）
 * ```
 * payload 必须 Base64：它可能包含 `|`、换行、中文（Shell 命令、链接、组合动作编码串）。
 * 解码时任何一段不合法都返回 null（剪贴板里是别的文本时，粘贴菜单给"没有可粘贴的设置"）。
 */
object GestureSlotClipboardCodec {

    /** 一段可粘贴的槽位设置。 */
    data class Snapshot(
        val action: GestureAction,
        val triggerMode: GestureTriggerMode,
    )

    private const val PREFIX = "xgesture-slot:1:"
    private const val FIELD_SEPARATOR = '|'

    fun encode(action: GestureAction, triggerMode: GestureTriggerMode): String {
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(action.payload.toByteArray(Charsets.UTF_8))
        return buildString {
            append(PREFIX)
            append(action.type.id)
            append(FIELD_SEPARATOR)
            append(triggerMode.name)
            append(FIELD_SEPARATOR)
            append(payload)
        }
    }

    fun decode(text: String?): Snapshot? {
        val raw = text?.trim().orEmpty()
        if (!raw.startsWith(PREFIX)) return null
        val fields = raw.removePrefix(PREFIX).split(FIELD_SEPARATOR)
        if (fields.size != 3) return null
        val typeId = fields[0].toIntOrNull() ?: return null
        val type = GestureActionType.entries.firstOrNull { it.id == typeId } ?: return null
        val mode = GestureTriggerMode.entries.firstOrNull { it.name == fields[1] } ?: return null
        val payload = runCatching {
            String(Base64.getUrlDecoder().decode(fields[2]), Charsets.UTF_8)
        }.getOrNull() ?: return null
        return Snapshot(GestureAction.from(type, payload), mode)
    }

    /**
     * 粘贴时该用哪个触发模式：复制来的模式如果在目标触发类型上跑不起来（例如把「持续触发」
     * 粘到单击上），退回 [GestureTriggerMode.DEFAULT]，让该槽位回到"跟随该侧默认模式"。
     */
    fun resolvePasteMode(
        snapshot: Snapshot,
        trigger: GestureTriggerType,
    ): GestureTriggerMode = if (snapshot.triggerMode.supportsAction(snapshot.action, trigger)) {
        snapshot.triggerMode
    } else {
        GestureTriggerMode.DEFAULT
    }
}
