package com.slideindex.app.settings

import com.slideindex.app.floatball.FloatBallGestureType
import com.slideindex.app.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「悬浮球手势 → 按应用独立」的编解码与运行时合成。
 *
 * 与触钮的「按应用分档」无关：这里只验证"某 App 有自己的表 / 其它 App 跟随全局"。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class FloatBallAppGestureOverridesTest {

    private val global: Map<FloatBallGestureType, GestureAction> = mapOf(
        FloatBallGestureType.SINGLE_TAP to GestureAction.ClickPassthrough,
        FloatBallGestureType.LONG_PRESS to GestureAction.RingLauncher,
    )

    /** 命令正文带 `\u001F`：记录必须整段保留，不能被分隔符切开。 */
    private val nastyAction = GestureAction.ExecuteShellCommand("echo a\u001Fb")

    private val overrides: Map<String, Map<FloatBallGestureType, GestureAction>> = mapOf(
        "com.example.a" to mapOf(FloatBallGestureType.SINGLE_TAP to nastyAction),
        "com.example.b" to mapOf(FloatBallGestureType.DOUBLE_TAP to GestureAction.Home),
    )

    @Test
    fun codec_roundTripsAllAppsAndNastyActionBody() {
        val restored = FloatBallAppGestureOverridesCodec.decode(
            FloatBallAppGestureOverridesCodec.encode(overrides),
        )

        assertEquals(overrides, restored)
    }

    @Test
    fun codec_ignoresMalformedAndEmptyRecords() {
        val restored = FloatBallAppGestureOverridesCodec.decode(
            setOf(
                "",
                "fbg1",
                "fbg1\u001F",
                "fbg1\u001F\u001Fbad",
                "v2\u001Fcom.example.a\u001F0\u001Fbad",
                "fbg1\u001Fcom.example.a\u001Fnot-a-gesture",
            ),
        )

        assertTrue(restored.isEmpty())
    }

    @Test
    fun activeOverride_winsOnlyForTheMatchingApp() {
        val settings = AppSettings(
            floatBall = FloatBallSettings(
                floatBallGestureActions = global,
                floatBallAppGestureActions = overrides,
            ),
        )

        assertEquals(
            overrides.getValue("com.example.a"),
            settings.withActiveFloatBallAppGestures("com.example.a").floatBallGestureActions,
        )
        // 没配置的 App / 拿不到前台包名：跟随全局。
        assertEquals(
            global,
            settings.withActiveFloatBallAppGestures("com.example.other").floatBallGestureActions,
        )
        assertEquals(global, settings.withActiveFloatBallAppGestures(null).floatBallGestureActions)
        assertEquals(global, settings.withActiveFloatBallAppGestures("").floatBallGestureActions)
    }

    @Test
    fun materializeAppGestures_usesThatAppsOwnTable() {
        val settings = AppSettings(
            floatBall = FloatBallSettings(
                floatBallGestureActions = global,
                floatBallAppGestureActions = overrides,
            ),
        )

        assertEquals(
            overrides.getValue("com.example.b"),
            settings.materializeFloatBallAppGestures("com.example.b").floatBallGestureActions,
        )
        assertEquals(
            global,
            settings.materializeFloatBallAppGestures("com.example.missing").floatBallGestureActions,
        )
    }
}
