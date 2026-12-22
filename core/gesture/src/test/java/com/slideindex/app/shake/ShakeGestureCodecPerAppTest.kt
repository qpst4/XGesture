package com.slideindex.app.shake

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.LaunchWindowMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ShakeGestureCodecPerAppTest {

    @Test
    fun perAppActions_roundTripsCompositeContainingLaunchWindowMode() {
        // 回归：组合里的 LaunchApp 固定形态会带 \u001D，旧版 per-app 用 \u001D 拼/拆记录时会把
        // Composite 截断，读回后启动步骤消失。
        val composite = GestureAction.Composite(
            listOf(
                GestureAction.LaunchApp("com.example.app", LaunchWindowMode.ALWAYS_FREE_WINDOW),
                GestureAction.Back,
            ),
        )
        val original = mapOf(
            "com.example.app" to mapOf(ShakeGestureType.LEFT_FLIP to composite),
        )

        val decoded = ShakeGestureCodec.decodePerAppActions(
            ShakeGestureCodec.encodePerAppActions(original),
        )

        assertEquals(original, decoded)
    }

    @Test
    fun perAppActions_roundTripsMultipleDirectionsAndDelimiterPayloads() {
        val original = mapOf(
            "com.example.multi" to mapOf(
                ShakeGestureType.LEFT_FLIP to GestureAction.LaunchApp(
                    "com.example.first",
                    LaunchWindowMode.ALWAYS_FREE_WINDOW,
                    cloneUserId = 10,
                ),
                ShakeGestureType.RIGHT_FLIP to GestureAction.Composite(
                    listOf(
                        GestureAction.LaunchApp(
                            "com.example.second",
                            LaunchWindowMode.ALWAYS_FULLSCREEN,
                        ),
                        GestureAction.Home,
                    ),
                ),
                ShakeGestureType.FORWARD_FLIP to GestureAction.Back,
            ),
        )

        val encoded = ShakeGestureCodec.encodePerAppActions(original)
        val decoded = ShakeGestureCodec.decodePerAppActions(encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun perAppActions_decodesLegacyJoinedEncoding() {
        val packageName = "com.example.legacy"
        val first = ShakeGestureCodec.encodeAction(
            ShakeGestureType.LEFT_FLIP,
            GestureAction.LaunchApp(packageName),
        )
        val second = ShakeGestureCodec.encodeAction(
            ShakeGestureType.RIGHT_FLIP,
            GestureAction.Home,
        )

        val decoded = ShakeGestureCodec.decodePerAppActions(
            setOf("$packageName\u001F$first\u001D$second"),
        )

        assertEquals(
            mapOf(
                packageName to mapOf(
                    ShakeGestureType.LEFT_FLIP to GestureAction.LaunchApp(packageName),
                    ShakeGestureType.RIGHT_FLIP to GestureAction.Home,
                ),
            ),
            decoded,
        )
    }
}
