package com.slideindex.app.ui.picker

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 动作分类覆盖：除了明确「不进选择器」的类型，每个动作都必须落到具体卡片，
 * 不能因为 `categoryOf` 漏了分支而掉进「其他」——长截图 / 小米迷你小窗 / 组合动作都踩过。
 */
class GestureActionCatalogCategoryTest {

    /** 这些类型不会出现在动作选择器里（应用/快捷方式有独立 Tab，REF/旧编号是落库兼容形态）。 */
    private val excluded = setOf(
        GestureActionType.LAUNCH_APP,
        GestureActionType.LAUNCH_SHORTCUT,
        GestureActionType.COMPOSITE_REF,
        GestureActionType.DELAY,
    )

    @Test
    fun pickerActions_areNotLeftInOtherCategory() {
        val leaked = GestureActionType.entries
            .filterNot { it in excluded }
            .filter { type ->
                GestureActionCatalog.categoryOf(GestureAction.from(type, "")) ==
                    GestureActionCategory.Other
            }

        assertEquals(emptyList<GestureActionType>(), leaked)
    }

    @Test
    fun newlyFiledActions_useExpectedCards() {
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.LongScreenshot),
        )
        assertEquals(
            GestureActionCategory.Navigation,
            GestureActionCatalog.categoryOf(GestureAction.XiaomiMiniWindow()),
        )
        assertEquals(
            GestureActionCategory.Pointer,
            GestureActionCatalog.categoryOf(GestureAction.Composite()),
        )
    }
}
