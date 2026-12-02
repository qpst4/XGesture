package com.slideindex.app.multitouch

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 多指手势备份的 round-trip。
 *
 * 它走的是手写 JSON（`multiTouchGestureJson`），不是整份 prefs 拷贝，所以字段级遗漏
 * 不会被任何穷举守卫发现——2026-12 新增「避开屏幕边缘」时就靠人肉同步了编解码。
 * 这里把“开关 / 键盘策略 / 避边宽度 / 条目名必须回来”钉成测试；以后再加字段，
 * 忘了改 `exportRawJson` / `importRawJson` 会在这里红。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MultiTouchGestureBackupTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun resetPrefs() {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `avoid edges and entries survive export and import`() {
        resetPrefs()
        val source = MultiTouchGestureSettingsStore(context)
        source.setEnabled(true)
        source.setKeyboardBehavior(MultiTouchGestureSettings.KEYBOARD_EVERYWHERE)
        source.setAvoidTriggerEdges(true)
        source.setEdgeAvoidWidthMm(12f)
        source.setEntryName(source.state.value.entries.first().id, "我的捏合")
        val raw = source.exportRawJson()

        resetPrefs()
        val target = MultiTouchGestureSettingsStore(context)
        // 设备相关的两项：导出时就不带，导入后应保留当前值。
        target.setProtocol(MultiTouchGestureSettings.PROTOCOL_TYPE_B)
        target.setDevicePath("/dev/input/event9")
        target.importRawJson(raw)

        val restored = target.state.value
        assertTrue(restored.enabled)
        assertEquals(MultiTouchGestureSettings.KEYBOARD_EVERYWHERE, restored.keyboardBehavior)
        assertTrue(restored.avoidTriggerEdges)
        assertEquals(12f, restored.edgeAvoidWidthMm, 0.001f)
        assertEquals("我的捏合", restored.entries.first().name)
        assertEquals(MultiTouchGestureSettings.PROTOCOL_TYPE_B, restored.protocol)
        assertEquals("/dev/input/event9", restored.devicePath)
    }

    @Test
    fun `backup without avoid fields keeps defaults`() {
        resetPrefs()
        val store = MultiTouchGestureSettingsStore(context)
        store.importRawJson("""{"enabled":true,"keyboardBehavior":"above","entries":[]}""")
        val restored = store.state.value
        assertTrue(restored.enabled)
        assertFalse(restored.avoidTriggerEdges)
        assertEquals(
            MultiTouchGestureSettings.DEFAULT_EDGE_AVOID_WIDTH_MM,
            restored.edgeAvoidWidthMm,
            0.001f,
        )
        // 条目为空时回填默认手势：用户删掉的手势不会因为空列表而复活，但空备份按默认处理。
        assertTrue(restored.entries.isNotEmpty())
    }

    private companion object {
        const val PREFS_NAME = "multitouch_gesture_settings"
    }
}
