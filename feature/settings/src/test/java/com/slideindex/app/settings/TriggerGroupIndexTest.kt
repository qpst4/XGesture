package com.slideindex.app.settings

import com.slideindex.app.gesture.TriggerHandle
import com.slideindex.app.overlay.PanelSide
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 触钮编辑页标题「底部触钮 · N」的取号回归。
 *
 * 旧实现三处编辑页统一用 `triggerCollectionEntries().indexOfFirst { it.handleId == handleId }`
 * 取号，而那张表**只含左右**：底部 / 顶部的 id 永远查不到、兜底成 1；默认触钮的 `default`
 * 还会撞上左右默认组。结果是不管点哪一组底部触钮，标题都显示「底部触钮 · 1」。
 *
 * ⚠️ Robolectric：`AppSettings()` 会在 `FreeWindowSettings` 里读 `Build.MANUFACTURER`。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class TriggerGroupIndexTest {

    private fun handle(id: String): TriggerHandle =
        TriggerHandle(id = id, topFraction = 0.1f, heightFraction = 0.2f)

    private fun AppSettings.withHandles(
        left: List<TriggerHandle> = leftTriggerHandles,
        right: List<TriggerHandle> = rightTriggerHandles,
        bottom: List<TriggerHandle> = bottomTriggerHandles,
        top: List<TriggerHandle> = topTriggerHandles,
    ): AppSettings = copy(
        edgeTrigger = edgeTrigger.copy(
            leftTriggerHandles = left,
            rightTriggerHandles = right,
            bottomTriggerHandles = bottom,
            topTriggerHandles = top,
        ),
    )

    /** null 用 -1 表示，避免 `assertEquals(Int, Int?)` 走对象重载。 */
    private fun AppSettings.indexOf(side: PanelSide, handleId: String): Int =
        triggerGroupIndexOf(side, handleId) ?: -1

    @Test
    fun bottomIsNumberedWithinItsOwnList() {
        val settings = AppSettings().withHandles(
            bottom = listOf(handle("b1"), handle("b2"), handle("b3")),
        )

        assertEquals(3, settings.triggerGroupCount(PanelSide.BOTTOM))
        assertEquals(0, settings.indexOf(PanelSide.BOTTOM, "b1"))
        assertEquals(1, settings.indexOf(PanelSide.BOTTOM, "b2"))
        assertEquals(2, settings.indexOf(PanelSide.BOTTOM, "b3"))
    }

    @Test
    fun topIsNumberedWithinItsOwnList() {
        val settings = AppSettings().withHandles(
            top = listOf(handle("t1"), handle("t2")),
        )

        assertEquals(2, settings.triggerGroupCount(PanelSide.TOP))
        assertEquals(1, settings.indexOf(PanelSide.TOP, "t2"))
    }

    @Test
    fun bottomDefaultHandleDoesNotBorrowTheLeftDefaultGroupNumber() {
        // 左右两组 + 底部只有默认触钮（id 也是 "default"）：底部必须算「1 组 / 第 1 个」。
        val settings = AppSettings().withHandles(
            left = listOf(handle("l1"), handle("l2")),
            right = listOf(handle("l1")),
        )

        assertEquals(1, settings.triggerGroupCount(PanelSide.BOTTOM))
        assertEquals(0, settings.indexOf(PanelSide.BOTTOM, TriggerHandle.DEFAULT_ID))
        // 左右自身的组号不变：两组合计两号。
        assertEquals(2, settings.triggerGroupCount(PanelSide.LEFT))
        assertEquals(1, settings.indexOf(PanelSide.LEFT, "l2"))
        assertEquals(0, settings.indexOf(PanelSide.RIGHT, "l1"))
    }

    @Test
    fun bottomNumberingSurvivesRemovingEveryLeftAndRightHandle() {
        val settings = AppSettings().withHandles(
            left = emptyList(),
            right = emptyList(),
            bottom = listOf(handle("b1"), handle("b2")),
        )

        assertEquals(2, settings.triggerGroupCount(PanelSide.BOTTOM))
        assertEquals(1, settings.indexOf(PanelSide.BOTTOM, "b2"))
    }

    @Test
    fun handleFromAnotherSideHasNoIndex() {
        val settings = AppSettings().withHandles(
            bottom = listOf(handle("b1")),
            top = listOf(handle("t1")),
        )

        assertEquals(-1, settings.indexOf(PanelSide.TOP, "b1"))
        assertEquals(-1, settings.indexOf(PanelSide.BOTTOM, "t1"))
    }
}
