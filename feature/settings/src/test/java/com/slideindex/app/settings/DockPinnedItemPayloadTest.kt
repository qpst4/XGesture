package com.slideindex.app.settings

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.LaunchWindowMode
import com.slideindex.app.launcher.QuickLauncherItemCodec
import org.junit.Assert.assertEquals
import org.junit.Test

/** Dock 固定项落库/回读的 LaunchApp 字段（分身 + 启动形态）往返。 */
class DockPinnedItemPayloadTest {

    private fun itemFor(action: GestureAction) = DockPinnedItem(
        id = "test",
        actionTypeId = action.type.id,
        actionPayload = QuickLauncherItemCodec.encodeActionBody(action),
    )

    @Test
    fun launchAppCloneAndWindowMode_surviveRoundTrip() {
        val action = GestureAction.LaunchApp(
            packageName = "com.example.app",
            windowMode = LaunchWindowMode.ALWAYS_FREE_WINDOW,
            cloneUserId = 999,
        )
        assertEquals(action, itemFor(action).toGestureAction())
    }

    @Test
    fun launchAppMainCloneUserIdZero_keepsLegacyPayload() {
        val action = GestureAction.LaunchApp("com.example.app")
        assertEquals("com.example.app", QuickLauncherItemCodec.encodeActionBody(action))
        assertEquals(action, itemFor(action).toGestureAction())
    }

    @Test
    fun legacyBarePackagePayload_parsesAsMainInstance() {
        val item = DockPinnedItem(
            id = "legacy",
            actionTypeId = GestureActionType.LAUNCH_APP.id,
            actionPayload = "com.example.app",
        )
        assertEquals(GestureAction.LaunchApp("com.example.app"), item.toGestureAction())
    }

    @Test
    fun legacyClonePayload_parsesAsClone() {
        val item = DockPinnedItem(
            id = "legacy-clone",
            actionTypeId = GestureActionType.LAUNCH_APP.id,
            actionPayload = "com.example.app\u0002999",
        )
        assertEquals(
            GestureAction.LaunchApp("com.example.app", cloneUserId = 999),
            item.toGestureAction(),
        )
    }

    @Test
    fun nonLaunchAction_roundTrips() {
        val action = GestureAction.Home
        assertEquals(action, itemFor(action).toGestureAction())
    }
}
