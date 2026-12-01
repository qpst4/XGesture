package com.slideindex.app.physicalkey

import android.app.Application
import android.content.Context
import com.slideindex.app.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 实体按键动作「存 → 读」回归测试。
 *
 * 背景（用户反馈）：
 * - 空 payload 的动作（任务切换器 / 通知栏 / 快捷菜单…）保存时只写类型 id；
 * - 旧解码只认 12 种历史动作，其余类型一律变 None；
 * - `enabled` 又是按「有没有解出动作」反推的，于是冷启动后这些条目全部变"未启用"，
 *   targets 为空；用户再保存任意一条，就会把内存里的 None 写回磁盘（action=7），
 *   看起来像"保存一个手势冲掉了其它手势"。
 *
 * 新建 [PhysicalKeySettingsStore] 实例等价于进程重启后的重新读盘。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PhysicalKeySettingsCodecTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun payloadLessActionsSurviveReload() {
        val store = PhysicalKeySettingsStore(context)
        store.updateEntry(
            PhysicalKeyGesture.VOLUME_UP_DOUBLE_PRESS,
            enabled = true,
            action = GestureAction.TaskSwitcher,
        )
        store.updateEntry(
            PhysicalKeyGesture.VOLUME_DOWN_DOUBLE_PRESS,
            enabled = true,
            action = GestureAction.OpenNotifications,
        )
        store.updateEntry(
            PhysicalKeyGesture.VOLUME_BOTH_PRESS,
            enabled = true,
            action = GestureAction.QuickMenu,
        )

        val reloaded = PhysicalKeySettingsStore(context).state.value.entries

        assertEquals(
            GestureAction.TaskSwitcher,
            reloaded[PhysicalKeyGesture.VOLUME_UP_DOUBLE_PRESS]?.action,
        )
        assertEquals(
            GestureAction.OpenNotifications,
            reloaded[PhysicalKeyGesture.VOLUME_DOWN_DOUBLE_PRESS]?.action,
        )
        assertEquals(
            GestureAction.QuickMenu,
            reloaded[PhysicalKeyGesture.VOLUME_BOTH_PRESS]?.action,
        )
        assertTrue(reloaded[PhysicalKeyGesture.VOLUME_UP_DOUBLE_PRESS]?.enabled == true)
    }

    @Test
    fun savingOneGestureAfterReloadKeepsOthers() {
        val first = PhysicalKeySettingsStore(context)
        first.updateEntry(
            PhysicalKeyGesture.VOLUME_UP_DOUBLE_PRESS,
            enabled = true,
            action = GestureAction.TaskSwitcher,
        )
        first.updateEntry(
            PhysicalKeyGesture.VOLUME_BOTH_PRESS,
            enabled = true,
            action = GestureAction.QuickMenu,
        )

        // 重启后只改其中一条，另一条不能被写成 None。
        val second = PhysicalKeySettingsStore(context)
        second.updateEntry(
            PhysicalKeyGesture.VOLUME_UP_DOUBLE_PRESS,
            enabled = true,
            action = GestureAction.Screenshot,
        )

        val entries = PhysicalKeySettingsStore(context).state.value.entries
        assertEquals(
            GestureAction.Screenshot,
            entries[PhysicalKeyGesture.VOLUME_UP_DOUBLE_PRESS]?.action,
        )
        assertEquals(
            GestureAction.QuickMenu,
            entries[PhysicalKeyGesture.VOLUME_BOTH_PRESS]?.action,
        )
        assertTrue(entries[PhysicalKeyGesture.VOLUME_BOTH_PRESS]?.enabled == true)
    }
}
