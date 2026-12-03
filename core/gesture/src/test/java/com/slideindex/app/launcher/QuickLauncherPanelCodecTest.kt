package com.slideindex.app.launcher

import com.slideindex.app.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLauncherPanelCodecTest {
    @Test
    fun encodeDecode_roundTrip() {
        val panel = QuickLauncherPanelDefaults.defaultPanel(
            name = "工作",
            columnsPerPage = 4,
            rowsPerPage = 5,
            items = listOf(QuickLauncherItem.app("com.example.app", "示例")),
            id = "panel-1",
        )
        val decoded = QuickLauncherPanelCodec.decodeAll(QuickLauncherPanelCodec.encodeAll(listOf(panel))).first()
        assertEquals(panel, decoded)
    }

    @Test
    fun encodeDecode_multiplePanels() {
        val panels = listOf(
            QuickLauncherPanelDefaults.defaultPanel(id = "a", name = "A"),
            QuickLauncherPanelDefaults.defaultPanel(id = "b", name = "B"),
        )
        val decoded = QuickLauncherPanelCodec.decodeAll(QuickLauncherPanelCodec.encodeAll(panels))
        assertEquals(panels, decoded)
    }

    @Test
    fun encodeDecode_panelWithManyItems() {
        val items = List(12) { index ->
            QuickLauncherItem.app("com.example.app$index", "App $index")
        }
        val panel = QuickLauncherPanelDefaults.defaultPanel(
            id = "panel-many",
            name = "Many",
            items = items,
        )
        val decoded = QuickLauncherPanelCodec.decodeAll(QuickLauncherPanelCodec.encodeAll(listOf(panel))).first()
        assertEquals(panel, decoded)
    }

    /** 一个面板一个元素（删除面板时的字符串引用改写依赖这个结构，见 Remap 测试）。 */
    @Test
    fun encodeAll_keepsOneElementPerPanel() {
        val panels = listOf(
            QuickLauncherPanelDefaults.defaultPanel(id = "a", name = "A"),
            QuickLauncherPanelDefaults.defaultPanel(id = "b", name = "B"),
            QuickLauncherPanelDefaults.defaultPanel(id = "c", name = "C"),
        )
        assertEquals(3, QuickLauncherPanelCodec.encodeAll(panels).size)
    }

    /**
     * 回归守卫：纯换序（内容一字不改）必须让落库值整体变化。
     *
     * 顺序只在 Set 的迭代顺序里时，换序后的 Set 与旧值 `equals`（`Set` 不比较顺序），
     * DataStore 的 `transformAndWrite` 判定"值没变"会整笔跳过写盘 —— 真机表现就是排序返回后还原。
     */
    @Test
    fun encodeAll_reorderChangesStoredValue() {
        val a = QuickLauncherPanelDefaults.defaultPanel(id = "a", name = "A")
        val b = QuickLauncherPanelDefaults.defaultPanel(id = "b", name = "B")
        val c = QuickLauncherPanelDefaults.defaultPanel(id = "c", name = "C")
        assertNotEquals(
            QuickLauncherPanelCodec.encodeAll(listOf(a, b, c)),
            QuickLauncherPanelCodec.encodeAll(listOf(c, a, b)),
        )
    }

    /** 顺序读的是元素前缀，不是 Set 的迭代顺序：集合被打乱也不能错位。 */
    @Test
    fun decodeAll_orderComesFromPrefixNotSetIteration() {
        val a = QuickLauncherPanelDefaults.defaultPanel(id = "a", name = "A")
        val b = QuickLauncherPanelDefaults.defaultPanel(id = "b", name = "B")
        val c = QuickLauncherPanelDefaults.defaultPanel(id = "c", name = "C")
        val encoded = QuickLauncherPanelCodec.encodeAll(listOf(a, b, c))
        val scrambled = LinkedHashSet(encoded.toList().reversed())
        assertEquals(listOf(a, b, c), QuickLauncherPanelCodec.decodeAll(scrambled))
    }

    /** 老数据是「一个 Set 元素一个面板、没有顺序前缀」，必须还能读出来。 */
    @Test
    fun decodeAll_legacyOnePanelPerElement_stillDecodes() {
        val a = QuickLauncherPanelDefaults.defaultPanel(id = "legacy-a", name = "A")
        val b = QuickLauncherPanelDefaults.defaultPanel(
            id = "legacy-b",
            name = "B",
            items = listOf(QuickLauncherItem.app("com.example.app", "示例")),
        )
        // 老格式的迭代顺序就是解码顺序（LinkedHashSet 才能断言顺序，普通 Set 无序）。
        val legacyOrdered = linkedSetOf(
            QuickLauncherPanelCodec.encodePanel(a),
            QuickLauncherPanelCodec.encodePanel(b),
        )
        assertEquals(listOf(a, b), QuickLauncherPanelCodec.decodeAll(legacyOrdered))
        // 无序 Set 也要能把两个面板都解出来（只是顺序不保证）。
        assertEquals(
            setOf("legacy-a", "legacy-b"),
            QuickLauncherPanelCodec.decodeAll(hashSetOf(*legacyOrdered.toTypedArray()))
                .map { it.id }
                .toSet(),
        )
    }

    /**
     * 面板里的动作载荷含 `\u001C`（`QuickLauncherItemCodec.SHORTCUT_PAYLOAD_SEP`），
     * 面板名也可能含控制符：顺序前缀必须是纯前缀，不能靠分隔符从内容里切。
     */
    @Test
    fun encodeDecode_keepsOrderWhenContentContainsControlSeparators() {
        val panels = listOf(
            QuickLauncherPanelDefaults.defaultPanel(
                id = "p1",
                name = "工作",
                items = listOf(
                    QuickLauncherItem.action(GestureAction.QuickLauncher("p2"), "跳到 p2"),
                ),
            ),
            QuickLauncherPanelDefaults.defaultPanel(
                id = "p2",
                // 名字里带 \u001C：用分隔符拼接/切分时会把这一份从中间切断。
                name = "第二个\u001C面板",
            ),
            QuickLauncherPanelDefaults.defaultPanel(
                id = "p3",
                name = "娱乐",
                items = listOf(
                    QuickLauncherItem.action(GestureAction.QuickLauncher("p1"), "跳到 p1"),
                ),
            ),
        )
        val encoded = QuickLauncherPanelCodec.encodeAll(panels)
        assertTrue(encoded.any { it.contains('\u001C') })
        assertEquals(panels, QuickLauncherPanelCodec.decodeAll(encoded))
    }

    /** 坏数据不能抛异常（读设置快照的路径每次启动都会跑）。 */
    @Test
    fun decodeAll_corruptElement_doesNotThrow() {
        assertEquals(emptyList<QuickLauncherPanel>(), QuickLauncherPanelCodec.decodeAll(setOf("\u0001")))
        assertEquals(emptyList<QuickLauncherPanel>(), QuickLauncherPanelCodec.decodeAll(setOf("12:broken")))
    }
}
