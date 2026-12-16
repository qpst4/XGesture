package com.slideindex.app.gesture

/**
 * 搜索面板「库（动作与组件）」里**不提供**的内置动作。
 *
 * 三类：
 * 1. 没有实际效果或只作占位：无、点击穿透、取消；
 * 2. 依赖手势会话（脱离手势跑不起来）：晃动菜单、打开功能环、指针录制 / 实时手势 /
 *    实时双指缩放 / 实时滚动、滑动调节（页面滚动）、移动屏幕、指尖轮盘；
 * 3. 由「动作组合库」「手势宏」两个分区单独提供：组合动作、手势宏、执行 Shell 命令。
 *
 * 用**类型**而不是动作实例判断：`ExecuteShellCommand` 这类动作的 payload 各不相同，
 * 按实例比较永远匹配不到（相同类型的不同参数会被当成不同动作）。
 */
object SearchLibraryExclusions {

    val types: Set<GestureActionType> = setOf(
        GestureActionType.NONE,
        GestureActionType.CLICK_PASSTHROUGH,
        GestureActionType.CORNER_INNER_CANCEL,
        GestureActionType.SHAKE_MENU,
        GestureActionType.OPEN_FLOATING_POINTER_RADIAL_MENU,
        GestureActionType.POINTER_GESTURE_RECORDER,
        GestureActionType.POINTER_REALTIME_GESTURE,
        GestureActionType.REALTIME_PINCH,
        GestureActionType.REALTIME_SCROLL,
        GestureActionType.PAGE_SCROLL,
        GestureActionType.MOVE_SCREEN,
        GestureActionType.FINGERTIP_RING,
        GestureActionType.RUN_MACRO,
    GestureActionType.FLOAT_COMPONENT,
        GestureActionType.COMPOSITE,
        GestureActionType.COMPOSITE_REF,
        GestureActionType.EXECUTE_SHELL_COMMAND,
    )

    fun isExcluded(type: GestureActionType): Boolean = type in types
}
