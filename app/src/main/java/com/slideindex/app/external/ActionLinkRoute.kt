package com.slideindex.app.external

import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.ActionTestKind

/** 一条动作链接最终会落到哪儿。 */
enum class ActionLinkTarget {
    /** 直接执行，不拉起任何界面。 */
    EXECUTE,

    /** 打开动作详情页（手势专属、缺参数、被排除的动作）。 */
    OPEN_PAGE,

    /** 链接本身无效（`type` 不存在），给提示后结束。 */
    IGNORE,
}

/**
 * 动作链接的分流规则。
 *
 * 纯函数、不碰 Android：详情页、dispatcher、单测共用同一份判断，
 * 避免“详情页说能执行、链接却只开页”这类两套口径。
 */
object ActionLinkRoute {

    /**
     * 不从链接执行的动作。
     *
     * Shell 命令与组合动作可以夹带任意命令（组合还能嵌套 Shell），
     * 挂到导出的 BROWSABLE 链接上等于把特权 shell 暴露给任意应用，所以只允许在应用内执行。
     */
    private val blockedTypes: Set<GestureActionType> = setOf(
        GestureActionType.EXECUTE_SHELL_COMMAND,
        GestureActionType.COMPOSITE,
    )

    fun decide(
        type: GestureActionType?,
        payload: String,
        testKind: ActionTestKind?,
        needsParams: Boolean,
    ): ActionLinkTarget = when {
        type == null -> ActionLinkTarget.IGNORE
        // 库里没有的动作（启动应用/快捷方式等需要目标选择器的）连说明页都没有，直接判无效。
        testKind == null -> ActionLinkTarget.IGNORE
        // 「无」没有可执行内容，留在动作页说明即可。
        type == GestureActionType.NONE -> ActionLinkTarget.OPEN_PAGE
        // 手势专属动作（指针/角轮/晃动/单击穿透/宏/仅手势上下文）。
        testKind == ActionTestKind.DISABLED -> ActionLinkTarget.OPEN_PAGE
        type in blockedTypes -> ActionLinkTarget.OPEN_PAGE
        // 需要 payload 却没给：页面上的表单就是填参数的地方。
        needsParams && payload.isBlank() -> ActionLinkTarget.OPEN_PAGE
        else -> ActionLinkTarget.EXECUTE
    }
}
