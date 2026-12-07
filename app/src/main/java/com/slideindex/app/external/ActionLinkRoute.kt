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
 * 纯函数、不碰 Android：dispatcher 与单测共用同一份判断，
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

    /**
     * 没有 payload 就没有意义、且**没有默认值可退**的动作。
     *
     * 只放「空 payload 会执行一个用户没指定的东西」的两类：
     * - 打开链接：空 URL 什么也打不开；
     * - 模拟按键：空 payload 会退化成菜单键，不是用户要的键。
     *
     * 注意：快速启动器 / 快捷轮盘 / 小组件面板的 payload 空串是**合法的默认值**
     * （取第一页 / 第一个面板），绝不能当“缺参数”拦成开页。
     */
    private val inputRequiredTypes: Set<GestureActionType> = setOf(
        GestureActionType.OPEN_LINK,
        GestureActionType.SIMULATE_KEY_EVENT,
    )

    fun decide(
        type: GestureActionType?,
        payload: String,
        testKind: ActionTestKind?,
    ): ActionLinkTarget = when {
        type == null -> ActionLinkTarget.IGNORE
        // 库里没有的动作（启动应用/快捷方式等需要目标选择器的）连说明页都没有，直接判无效。
        testKind == null -> ActionLinkTarget.IGNORE
        // 「无」没有可执行内容，留在动作页说明即可。
        type == GestureActionType.NONE -> ActionLinkTarget.OPEN_PAGE
        // 手势专属动作（指针/角轮/晃动/单击穿透/宏/仅手势上下文）。
        testKind == ActionTestKind.DISABLED -> ActionLinkTarget.OPEN_PAGE
        type in blockedTypes -> ActionLinkTarget.OPEN_PAGE
        type in inputRequiredTypes && payload.isBlank() -> ActionLinkTarget.OPEN_PAGE
        else -> ActionLinkTarget.EXECUTE
    }
}
