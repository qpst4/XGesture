package com.slideindex.app.overlay

import android.content.pm.PackageInfo
import android.view.View
import android.view.WindowManager
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * `FloatBallTouchWindowLayout`（A3 拆出的触摸窗口类）里可独立验证的判断。
 *
 * 全屏判定决定了拖动中是否还要再扩窗；判错会导致重复扩窗或漏扩。
 */
@RunWith(RobolectricTestRunner::class)
class FloatBallTouchWindowLayoutTest {

    @Test
    fun `match parent on both axes counts as fullscreen`() {
        val params = WindowManager.LayoutParams().apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
        }

        assertTrue(FloatBallTouchWindowLayout.isTouchHostFullscreen(params))
    }

    @Test
    fun `fixed size window is not fullscreen`() {
        val params = WindowManager.LayoutParams().apply {
            width = 144
            height = 144
        }

        assertFalse(FloatBallTouchWindowLayout.isTouchHostFullscreen(params))
    }

    @Test
    fun `single axis match parent is not fullscreen`() {
        val params = WindowManager.LayoutParams().apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = 2400
        }

        assertFalse(FloatBallTouchWindowLayout.isTouchHostFullscreen(params))
    }

    @Test
    @Config(sdk = [35])
    fun `expanded touch window is sanitized before window update`() {
        val context = RuntimeEnvironment.getApplication()
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = "com.oplus.safecenter"
        })
        val view = View(context)
        val params = WindowManager.LayoutParams().apply {
            width = 1
            height = 1
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            alpha = 1f
        }
        var alphaAtUpdate: Float? = null
        val wm = Proxy.newProxyInstance(WindowManager::class.java.classLoader, arrayOf(WindowManager::class.java)) { _, method, args ->
            if (method.name == "updateViewLayout") {
                alphaAtUpdate = (args[1] as WindowManager.LayoutParams).alpha
            }
            null
        } as WindowManager
        val previousWm = FloatBallOverlay.windowManager
        FloatBallOverlay.windowManager = wm
        try {
            FloatBallTouchWindowLayout.expandTouchHostToFullscreen(view, params)
            assertEquals(WindowManager.LayoutParams.MATCH_PARENT, params.width)
            assertEquals(WindowManager.LayoutParams.MATCH_PARENT, params.height)
            assertEquals(0.94f, alphaAtUpdate ?: -1f, 0.0001f)
        } finally {
            FloatBallOverlay.fullscreenTouchBackup.remove(params)
            FloatBallOverlay.windowManager = previousWm
        }
    }
}
