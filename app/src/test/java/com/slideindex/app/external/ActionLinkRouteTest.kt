package com.slideindex.app.external

import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.ActionTestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 动作链接的分流：能执行才执行，手势专属/缺参数/shell 一律落到动作页。
 *
 * 重点守住「payload 空串是合法默认值」的几类配置型动作：它们必须执行，不能当成缺参数。
 */
class ActionLinkRouteTest {

    private fun decide(type: GestureActionType, payload: String = ""): ActionLinkTarget {
        val entry = ActionCenterCatalog.entryOf(type)
        return ActionLinkRoute.decide(type, payload, entry?.testKind)
    }

    @Test
    fun unknownTypeIsIgnored() {
        assertEquals(
            ActionLinkTarget.IGNORE,
            ActionLinkRoute.decide(null, "", null),
        )
    }

    /** 库外动作（启动应用/快捷方式）没有说明页，链接必须判无效而不是打开空白页。 */
    @Test
    fun actionsOutsideTheCatalogAreIgnored() {
        assertEquals(ActionLinkTarget.IGNORE, decide(GestureActionType.LAUNCH_APP))
        assertEquals(ActionLinkTarget.IGNORE, decide(GestureActionType.COMPOSITE_REF))
    }

    @Test
    fun disabledEntriesNeverExecute() {
        val fingertip = ActionCenterCatalog.entryOf(GestureActionType.FINGERTIP_RING)!!
        assertEquals(ActionTestKind.DISABLED, fingertip.testKind)
        assertEquals(ActionLinkTarget.OPEN_PAGE, decide(GestureActionType.FINGERTIP_RING))
    }

    @Test
    fun noneOpensPage() {
        assertEquals(ActionLinkTarget.OPEN_PAGE, decide(GestureActionType.NONE))
    }

    @Test
    fun shellNeverExecutesEvenWithPayload() {
        assertEquals(
            ActionLinkTarget.OPEN_PAGE,
            decide(GestureActionType.EXECUTE_SHELL_COMMAND, "echo hi"),
        )
    }

    @Test
    fun compositeNeverExecutes() {
        assertEquals(ActionLinkTarget.OPEN_PAGE, decide(GestureActionType.COMPOSITE))
    }

    @Test
    fun openLinkNeedsPayload() {
        assertEquals(ActionLinkTarget.OPEN_PAGE, decide(GestureActionType.OPEN_LINK))
        assertEquals(
            ActionLinkTarget.EXECUTE,
            decide(GestureActionType.OPEN_LINK, "https://example.com"),
        )
    }

    @Test
    fun keyEventNeedsPayload() {
        assertEquals(ActionLinkTarget.OPEN_PAGE, decide(GestureActionType.SIMULATE_KEY_EVENT))
        assertEquals(
            ActionLinkTarget.EXECUTE,
            decide(GestureActionType.SIMULATE_KEY_EVENT, "3:false:BACK"),
        )
    }

    /**
     * 配置型动作的 payload 空串就是默认值（第一页/第一个面板/第一个轮盘），
     * 必须直接执行——这是“快速启动器/快捷轮盘链接没反应”的回归测试。
     */
    @Test
    fun configPanelsExecuteWithoutPayload() {
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.QUICK_LAUNCHER))
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.QUICK_WHEEL))
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.WIDGET_POPUP_OVERLAY))
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.APP_RING_LAUNCHER))
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.HONEYCOMB_LAUNCHER))
    }

    @Test
    fun plainActionExecutes() {
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.BACK))
        assertEquals(ActionLinkTarget.EXECUTE, decide(GestureActionType.TOGGLE_WIFI))
    }

    /** 库里的每个条目都必须有明确落点；手势专属与「无」永远不能走执行分支。 */
    @Test
    fun catalogEntriesRespectTheGate() {
        for (entry in ActionCenterCatalog.entries) {
            val target = ActionLinkRoute.decide(
                entry.type,
                "",
                entry.testKind,
            )
            if (entry.testKind == ActionTestKind.DISABLED || entry.type == GestureActionType.NONE) {
                assertNotEquals(entry.type.name, ActionLinkTarget.EXECUTE, target)
            }
        }
    }
}
