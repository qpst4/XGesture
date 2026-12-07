package com.slideindex.app.external

import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.ActionCenterCatalog
import com.slideindex.app.ui.ActionTestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 动作链接的分流：能执行才执行，手势专属/缺参数/shell 一律落到动作页。
 */
class ActionLinkRouteTest {

    private fun decide(type: GestureActionType, payload: String = ""): ActionLinkTarget {
        val entry = ActionCenterCatalog.entryOf(type)
        return ActionLinkRoute.decide(type, payload, entry?.testKind, entry?.needsParams ?: false)
    }

    @Test
    fun unknownTypeIsIgnored() {
        assertEquals(
            ActionLinkTarget.IGNORE,
            ActionLinkRoute.decide(null, "", null, false),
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
    fun paramActionNeedsPayload() {
        assertEquals(ActionLinkTarget.OPEN_PAGE, decide(GestureActionType.OPEN_LINK))
        assertEquals(
            ActionLinkTarget.EXECUTE,
            decide(GestureActionType.OPEN_LINK, "https://example.com"),
        )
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
                entry.needsParams,
            )
            if (entry.testKind == ActionTestKind.DISABLED || entry.type == GestureActionType.NONE) {
                assertNotEquals(entry.type.name, ActionLinkTarget.EXECUTE, target)
            }
        }
    }
}
