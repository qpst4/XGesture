package com.slideindex.app.ui.picker

import com.slideindex.app.gesture.GestureActionType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「选中后还要再配一步」的集合：动作选择器蓝点与动作详情 `needsParams` 共用这一份，
 * 增删二次配置动作时只改 [needsConfigOnBind]，并在这里明确写下预期。
 */
class GestureActionConfigPolicyTest {

    private val expected = setOf(
        GestureActionType.QUICK_LAUNCHER,
        GestureActionType.QUICK_WHEEL,
        GestureActionType.WIDGET_POPUP_OVERLAY,
        GestureActionType.EXECUTE_SHELL_COMMAND,
        GestureActionType.OPEN_LINK,
        GestureActionType.SIMULATE_KEY_EVENT,
        GestureActionType.RUN_MACRO,
        GestureActionType.COMPOSITE,
        GestureActionType.INJECT_TEXT,
        GestureActionType.MOVE_CURSOR,
        GestureActionType.XIAOMI_MINI_WINDOW,
        GestureActionType.SHAKE_MENU,
    )

    @Test
    fun configOnBindSet_matchesSelectionSecondSteps() {
        val actual = GestureActionType.entries.filter { it.needsConfigOnBind }.toSet()
        assertEquals(expected, actual)
    }

    @Test
    fun singleStepActions_areNotMarked() {
        // 微件组件在格子里按具体组件展开后直接选中，不经过二次配置（设置在各组件详情页）。
        assertEquals(false, GestureActionType.FLOAT_COMPONENT.needsConfigOnBind)
        assertEquals(false, GestureActionType.BACK.needsConfigOnBind)
        assertEquals(false, GestureActionType.QR_SCAN.needsConfigOnBind)
        assertEquals(false, GestureActionType.QUICK_SHARE.needsConfigOnBind)
        assertEquals(false, GestureActionType.SELECT_TO_SPEAK.needsConfigOnBind)
    }
}
