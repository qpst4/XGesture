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

    /**
     * 扫码 + 付款码五个动作统一归「截屏与识别」；
     * 快速分享是系统入口归「导航与系统」。
     */
    @Test
    fun scanShareAndPayCodeFiles_useExpectedCards() {
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.QrScan),
        )
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.WechatScan),
        )
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.AlipayScan),
        )
        assertEquals(
            GestureActionCategory.Navigation,
            GestureActionCatalog.categoryOf(GestureAction.QuickShare),
        )
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.WechatPayCode),
        )
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.AlipayPayCode),
        )
    }

    /**
     * 剪贴板取词归「截屏与识别」（取词面板家族）；粘贴是输入动作，跟文本编辑一族归「文本编辑」；
     * 打开链接仍是启动外部内容，留在「面板与启动」。
     */
    @Test
    fun clipboardAndOpenLink_useExpectedCards() {
        assertEquals(
            GestureActionCategory.Intelligence,
            GestureActionCatalog.categoryOf(GestureAction.ClipboardPick),
        )
        assertEquals(
            GestureActionCategory.TextEditing,
            GestureActionCatalog.categoryOf(GestureAction.ClipboardPaste),
        )
        assertEquals(
            GestureActionCategory.Panel,
            GestureActionCatalog.categoryOf(GestureAction.OpenLink(url = "")),
        )
    }
}
