package com.slideindex.app.search

import com.slideindex.app.settings.AppLaunchPolicy
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.FreeWindowMode
import com.slideindex.app.settings.FreeWindowSettings
import com.slideindex.app.settings.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 特权链路的窗口形态契约。
 *
 * 回归背景：搜索面板长按「跳转 Activity」引擎期望小窗，但目标 Activity 未导出时走的是
 * 特权链路，而那条链只认 `windowingMode` 参数——两个出口以前都没传，于是长按永远全屏。
 * 这类错法编译器不会报（少传一个可空参数就是合法调用），只能靠这里兜住。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SearchEnginePrivilegedWindowModeTest {

    private fun settings(
        policy: AppLaunchPolicy = AppLaunchPolicy.FULLSCREEN_LONG_PRESS_FREE_WINDOW,
        freeWindowEnabled: Boolean = true,
        mode: FreeWindowMode = FreeWindowMode.STANDARD,
    ) = AppSettings(
        launcher = LauncherSettings(appLaunchPolicyId = policy.id),
        freeWindow = FreeWindowSettings(
            freeWindowEnabled = freeWindowEnabled,
            freeWindowModeId = mode.id,
        ),
    )

    @Test
    fun `long press under free window policy hands windowing mode to privileged launch`() {
        assertEquals(
            FreeWindowMode.STANDARD.windowingMode,
            settings().privilegedLaunchWindowMode(longPressTriggered = true),
        )
    }

    @Test
    fun `short click keeps privileged launch fullscreen`() {
        assertNull(settings().privilegedLaunchWindowMode(longPressTriggered = false))
    }

    @Test
    fun `vendor free window mode is passed through as is`() {
        assertEquals(
            FreeWindowMode.FLYME.windowingMode,
            settings(mode = FreeWindowMode.FLYME).privilegedLaunchWindowMode(longPressTriggered = true),
        )
    }

    @Test
    fun `free window master switch off keeps privileged launch fullscreen`() {
        val s = settings(policy = AppLaunchPolicy.ALWAYS_FREE_WINDOW, freeWindowEnabled = false)

        assertNull(s.privilegedLaunchWindowMode(longPressTriggered = true))
        assertNull(s.privilegedLaunchWindowMode(longPressTriggered = false))
    }

    @Test
    fun `explicit window mode override wins over the policy`() {
        val s = settings(policy = AppLaunchPolicy.ALWAYS_FREE_WINDOW)

        // 取词面板「长按直搜」这类显式指定形态的调用方：override 优先，不能被全局策略盖掉。
        assertNull(s.privilegedLaunchWindowMode(longPressTriggered = true, fullscreenOverride = true))
        assertEquals(
            FreeWindowMode.STANDARD.windowingMode,
            s.privilegedLaunchWindowMode(longPressTriggered = false, fullscreenOverride = false),
        )
    }
}
