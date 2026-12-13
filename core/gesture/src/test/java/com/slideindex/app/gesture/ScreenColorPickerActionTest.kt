package com.slideindex.app.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 「屏幕取色」动作（从快捷菜单里提出来的独立动作）。
 *
 * 关键约束：类型 id 稳定（落库绑定只存 id + payload）、无载荷、能从 id 反解回来。
 */
class ScreenColorPickerActionTest {

    @Test
    fun typeId_isStableAndUnique() {
        assertEquals(148, GestureActionType.SCREEN_COLOR_PICKER.id)
        assertEquals(GestureActionType.SCREEN_COLOR_PICKER, GestureActionType.fromId(148))
        val ids = GestureActionType.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun from_mapsTypeToAction() {
        assertSame(GestureAction.ScreenColorPicker, GestureAction.from(GestureActionType.SCREEN_COLOR_PICKER, ""))
        // 取色参数都在工具页自己的存储里，绑定不该带载荷。
        assertEquals("", GestureAction.ScreenColorPicker.payload)
        assertEquals(GestureActionType.SCREEN_COLOR_PICKER, GestureAction.ScreenColorPicker.type)
    }

    @Test
    fun isEffectiveAndNormalizedIdentity() {
        assertSame(GestureAction.ScreenColorPicker, GestureAction.ScreenColorPicker.normalized())
    }
}
