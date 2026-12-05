package com.slideindex.app.overlay.corner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.panels.PanelRuntimeHooks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 边角轮盘的槽位图标必须和快速启动器 / 圆环启动器一样，先看「图标库」里的全局覆盖。
 *
 * 回归点：corner 整组迁出 `:feature:overlay-panels`（1d9dc8c3）时删掉了
 * [CornerSlotIconBitmap.get] 顶部的覆盖查询（面板模块看不到 `:app` 的 `ActionIconBitmap`），
 * 于是动作自定义图标在轮盘里又变回默认矢量图标；快速启动器 / 圆环启动器走
 * `QuickLauncherIconResolver`，那边是查覆盖的，所以只有轮盘不对。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CornerSlotIconOverrideTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private val overrideBitmap: Bitmap =
        Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }

    private val legacyBitmap: Bitmap =
        Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }

    @After
    fun tearDown() {
        PanelRuntimeHooks.globalIconKey = null
        PanelRuntimeHooks.actionIconBitmapFull = null
        PanelRuntimeHooks.managedShortcutBitmap = null
        PanelRuntimeHooks.iconOverrideBitmap = null
    }

    /**
     * 应用级覆盖（图标库 → 应用）按**包名**存，必须靠包名维查到。
     *
     * 回归点：`globalIconKey` 只传 `action.type.name`（LAUNCH_APP）时永远匹配不到
     * `app:<包名>`，轮盘会掉进下面的真实应用图标分支、命中改图标之前的旧缓存。
     */
    @Test
    fun appLevelOverride_winsOverCachedRealAppIcon() {
        var appIconLoads = 0
        PanelRuntimeHooks.globalIconKey = { token ->
            if (token == "com.example.target") "l:wechat" else null
        }
        PanelRuntimeHooks.iconOverrideBitmap = { _, pkg, size ->
            assertEquals("com.example.target", pkg)
            assertEquals(24, size)
            appIconLoads++
            overrideBitmap
        }

        val out = CornerSlotIconBitmap.get(
            context = context,
            action = GestureAction.LaunchApp("com.example.target"),
            sizePx = 24,
            tintArgb = Color.WHITE,
        )
        // 同一帧尺寸重复绘制命中本对象的 LRU，不能每帧重新解码
        val again = CornerSlotIconBitmap.get(
            context = context,
            action = GestureAction.LaunchApp("com.example.target"),
            sizePx = 24,
            tintArgb = Color.WHITE,
        )

        assertSame("设了应用图标后，轮盘必须画自定义图标而不是原图标", overrideBitmap, out)
        assertSame(overrideBitmap, again)
        assertEquals("同一份应用覆盖图标只该渲染一次", 1, appIconLoads)
    }

    /** 主题（动作类型）覆盖优先于应用覆盖，与 ActionIconKeyResolver 的优先级一致。 */
    @Test
    fun actionTypeOverride_winsOverAppOverride() {
        PanelRuntimeHooks.globalIconKey = { token ->
            when (token) {
                "LAUNCH_APP" -> "t:type"
                "com.example.target" -> "l:wechat"
                else -> null
            }
        }
        PanelRuntimeHooks.actionIconBitmapFull = { _, _, _, _, _, _, _ -> overrideBitmap }
        PanelRuntimeHooks.iconOverrideBitmap = { _, _, _ -> legacyBitmap }

        val out = CornerSlotIconBitmap.get(
            context = context,
            action = GestureAction.LaunchApp("com.example.target"),
            sizePx = 24,
            tintArgb = Color.WHITE,
        )

        assertSame("动作类型覆盖优先，轮盘不能因为多了应用维就换成应用图标", overrideBitmap, out)
    }

    /** 覆盖必须排在「快捷方式自身图标」分支之前：图标库是按动作类型设的，快捷方式也是动作类型。 */
    @Test
    fun actionTypeOverride_winsBeforeShortcutIconBranch() {
        PanelRuntimeHooks.globalIconKey = { token -> if (token == "LAUNCH_SHORTCUT") "l:back" else null }
        PanelRuntimeHooks.actionIconBitmapFull = { _, _, _, _, _, _, _ -> overrideBitmap }
        PanelRuntimeHooks.managedShortcutBitmap = { _, _, _, _ -> legacyBitmap }

        val out = CornerSlotIconBitmap.get(
            context = context,
            action = GestureAction.LaunchShortcut.component("com.example.host/.MainActivity"),
            sizePx = 24,
            tintArgb = Color.WHITE,
        )

        assertSame("设了动作类型覆盖后，轮盘不能再显示快捷方式原图", overrideBitmap, out)
    }

    /** 没设覆盖时仍走原分支（快捷方式自身图标），不能因为加了覆盖查询就改变默认行为。 */
    @Test
    fun noOverride_keepsShortcutIconBranch() {
        PanelRuntimeHooks.globalIconKey = { null }
        PanelRuntimeHooks.actionIconBitmapFull = { _, _, _, _, _, _, _ -> overrideBitmap }
        PanelRuntimeHooks.managedShortcutBitmap = { _, _, _, _ -> legacyBitmap }

        val out = CornerSlotIconBitmap.get(
            context = context,
            action = GestureAction.LaunchShortcut.component("com.example.host/.MainActivity"),
            sizePx = 24,
            tintArgb = Color.WHITE,
        )

        assertSame(legacyBitmap, out)
    }

    /** 渲染参数要原样透传：尺寸 / 着色 / 描边 / 底板（plateFallback=false 的功能环是裸图标）/ 形状。 */
    @Test
    fun overrideRender_receivesSizeTintAndPlateFlag() {
        var capturedSize = -1
        var capturedTint = -1
        var capturedOutlined = false
        var capturedWithPlate = true
        var capturedShape = -1
        PanelRuntimeHooks.globalIconKey = { "t:替" }
        PanelRuntimeHooks.actionIconBitmapFull = { _, _, size, tint, outlined, withPlate, shape ->
            capturedSize = size
            capturedTint = tint
            capturedOutlined = outlined
            capturedWithPlate = withPlate
            capturedShape = shape
            overrideBitmap
        }

        CornerSlotIconBitmap.get(
            context = context,
            action = GestureAction.OpenIndex,
            sizePx = 40,
            tintArgb = Color.GREEN,
            shape = FvIconShape.SQUIRCLE,
            plateFallback = false,
        )

        assertEquals(40, capturedSize)
        assertEquals(Color.GREEN, capturedTint)
        assertEquals(true, capturedOutlined)
        assertEquals(false, capturedWithPlate)
        assertEquals(2, capturedShape) // SQUIRCLE 在 GestureActionPlateShape 里是第 3 个
    }

    /** 轮盘是每帧重绘，覆盖位图必须命中缓存，否则字体图标每帧都要重新排版。 */
    @Test
    fun overrideBitmap_cachedAcrossFrames() {
        var renderCalls = 0
        PanelRuntimeHooks.globalIconKey = { "t:替" }
        PanelRuntimeHooks.actionIconBitmapFull = { _, _, _, _, _, _, _ ->
            renderCalls++
            overrideBitmap
        }

        repeat(3) {
            CornerSlotIconBitmap.get(
                context = context,
                action = GestureAction.OpenIndex,
                sizePx = 24,
                tintArgb = Color.WHITE,
            )
        }

        assertEquals("同一份覆盖图标只该渲染一次", 1, renderCalls)
    }
}
