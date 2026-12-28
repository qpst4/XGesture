package com.slideindex.app.touchtakeover

import com.slideindex.app.touchtakeover.client.TouchConsumptionState
import com.slideindex.app.touchtakeover.client.TouchOwnership
import com.slideindex.app.touchtakeover.client.TouchTakeoverRectBuilder
import com.slideindex.app.touchtakeover.service.FingerprintStateMonitor
import com.slideindex.app.touchtakeover.service.TouchTakeoverNative
import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import com.slideindex.app.xposed.takeover.TakeoverRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchTakeoverUnitTest {

    @Test
    fun ownershipAndConsumptionRejectStaleRevision() {
        val ownership = TouchOwnership()
        val state = TouchConsumptionState(ownership)
        ownership.open(100L)

        val owner1 = ownership.accept(100L, 1L)
        assertTrue(ownership.current(owner1))
        val rev1 = state.begin(owner1)
        assertTrue(rev1 > 0L)

        // Newer generation arrives before rev1 completes
        val owner2 = ownership.accept(100L, 2L)
        assertFalse(ownership.current(owner1))
        assertTrue(ownership.current(owner2))

        state.complete(owner1, rev1, true)
        assertFalse(state.isConsumed(owner1))
        assertFalse(state.isConsumed(owner2))

        val rev2 = state.begin(owner2)
        state.complete(owner2, rev2, true)
        assertTrue(state.isConsumed(owner2))

        state.endContact(owner2)
        assertFalse(state.isConsumed(owner2))
        assertEquals(-1L, state.beginActive(owner2))
    }

    @Test
    fun encodeRectsToGatesMapsPortraitAndLandscapePanelCoords() {
        val leftEdge = TakeoverRect(
            sideId = ModuleHookBridgeContract.SIDE_LEFT,
            left = 0f,
            top = 300f,
            right = 60f,
            bottom = 1200f,
        )
        // Portrait (rotation = 0): screen 1080x2400, panel 10800x24000
        val portrait = TouchTakeoverRectBuilder.encodeRectsToGates(
            rects = listOf(leftEdge),
            screenW = 1080,
            screenH = 2400,
            panelRangeX = 10800,
            panelRangeY = 24000,
            rotation = 0,
        )
        assertEquals(6, portrait.size)
        assertEquals(0, portrait[0])
        assertEquals(3000, portrait[1])
        assertEquals(600, portrait[2])
        assertEquals(12000, portrait[3])
        assertEquals(
            TouchTakeoverNative.GATE_FLAG_DIRECT_CAPTURE or
                (ModuleHookBridgeContract.SIDE_LEFT shl TouchTakeoverNative.GATE_TARGET_SHIFT),
            portrait[4],
        )
        assertEquals(1, portrait[5])

        // Landscape (rotation = 1): screen 2400x1080, rotW = panelRangeY = 24000, rotH = panelRangeX = 10800
        val topEdgeLandscape = TakeoverRect(
            sideId = ModuleHookBridgeContract.SIDE_TOP,
            left = 0f,
            top = 0f,
            right = 2400f,
            bottom = 54f,
        )
        val landscape = TouchTakeoverRectBuilder.encodeRectsToGates(
            rects = listOf(topEdgeLandscape),
            screenW = 2400,
            screenH = 1080,
            panelRangeX = 10800,
            panelRangeY = 24000,
            rotation = 1,
        )
        assertEquals(6, landscape.size)
        assertEquals(0, landscape[0])
        assertEquals(0, landscape[1])
        assertEquals(24000, landscape[2])
        assertEquals(540, landscape[3])
        assertEquals(
            TouchTakeoverNative.GATE_FLAG_DIRECT_CAPTURE or
                (ModuleHookBridgeContract.SIDE_TOP shl TouchTakeoverNative.GATE_TARGET_SHIFT),
            landscape[4],
        )
    }

    @Test
    fun fingerprintDumpsysParserDetectsActiveOperation() {
        assertFalse(
            FingerprintStateMonitor.parseFingerprintActive(
                "Current operation: none\nFps state: STATE_IDLE\n",
            ),
        )
        assertFalse(
            FingerprintStateMonitor.parseFingerprintActive(
                "Dumping for sensorId: 37748992\nFps state: 0\n",
            ),
        )
        assertTrue(
            FingerprintStateMonitor.parseFingerprintActive(
                "Current operation: FingerprintAuthenticationClient\n",
            ),
        )
        assertTrue(
            FingerprintStateMonitor.parseFingerprintActive(
                "Fps state: STATE_ENROLLING\n",
            ),
        )
    }

    @Test
    fun resolveDockTakeoverRectRespectsEdgeGroupMapping() {
        val bottomDock = com.slideindex.app.overlay.dock.DockTakeoverHitBox(
            left = 200,
            top = 2280,
            right = 880,
            bottom = 2340,
            edge = com.slideindex.app.settings.DockEdge.BOTTOM,
        )
        // Only SIDES enabled -> bottom Dock should not be included
        assertEquals(
            null,
            TouchTakeoverRectBuilder.resolveDockTakeoverRect(
                dockHitBox = bottomDock,
                groups = ModuleHookBridgeContract.GROUP_SIDES,
                screenW = 1080,
                screenH = 2340,
            ),
        )
        // BOTTOM enabled -> bottom Dock included with TARGET_DOCK
        val resolved = TouchTakeoverRectBuilder.resolveDockTakeoverRect(
            dockHitBox = bottomDock,
            groups = ModuleHookBridgeContract.GROUP_BOTTOM,
            screenW = 1080,
            screenH = 2340,
        )
        assertEquals(ModuleHookBridgeContract.TARGET_DOCK, resolved?.sideId)
        assertEquals(200f, resolved?.left)
        assertEquals(2280f, resolved?.top)
    }
}
