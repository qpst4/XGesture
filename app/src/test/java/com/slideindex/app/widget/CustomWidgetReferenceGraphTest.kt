package com.slideindex.app.widget

import com.slideindex.app.settings.CustomWidgetConfig
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomWidgetReferenceGraphTest {

    private fun config(id: String, vararg customReferences: String): CustomWidgetConfig {
        val base = CustomWidgetConfig(id = id, name = id, columns = 4, rows = 4)
        val items = customReferences.mapIndexed { index, targetId ->
            WidgetPanelItem(
                appWidgetId = -(index + 1),
                x = index,
                y = 0,
                spanX = 1,
                spanY = 1,
                label = targetId,
                itemType = ITEM_TYPE_COMPONENT,
                componentType = BuiltinComponentCatalog.customComponentType(targetId),
            )
        }
        return base.withWidgetPanelPage(base.toWidgetPanelPage().copy(items = items))
    }

    @Test
    fun `sibling custom widgets without a back reference are allowed`() {
        val a = config("a", "b")
        val b = config("b")

        assertFalse(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b), "a"))
        assertFalse(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b), "b"))
    }

    @Test
    fun `a widget containing itself is a cycle`() {
        val a = config("a", "a")

        assertTrue(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a), "a"))
    }

    @Test
    fun `mutual references form a cycle`() {
        val a = config("a", "b")
        val b = config("b", "a")

        assertTrue(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b), "a"))
        assertTrue(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b), "b"))
    }

    @Test
    fun `a cycle reachable from the edited widget is detected`() {
        val a = config("a", "b")
        val b = config("b", "c")
        val c = config("c", "b")

        assertTrue(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b, c), "a"))
    }

    @Test
    fun `an unrelated branch is not reported as a cycle`() {
        val a = config("a", "b")
        val b = config("b")
        val c = config("c", "c")

        assertFalse(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b, c), "a"))
        assertTrue(CustomWidgetReferenceGraph.hasCycleFrom(listOf(a, b, c), "c"))
    }
}
