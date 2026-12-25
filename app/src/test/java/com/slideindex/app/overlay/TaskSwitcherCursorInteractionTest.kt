package com.slideindex.app.overlay

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import com.slideindex.app.data.AppIconOverrideProvider
import com.slideindex.app.data.AppInfo
import com.slideindex.app.data.AppLaunchIconCache
import com.slideindex.app.data.AppLaunchPort
import com.slideindex.app.data.AppRepository
import com.slideindex.app.gesture.ActionExecutor
import com.slideindex.app.gesture.GestureSession
import com.slideindex.app.gesture.GestureZoneLayout
import com.slideindex.app.gesture.IndexSessionHost
import com.slideindex.app.gesture.SlideAlongRailSession
import com.slideindex.app.gesture.SwipePathRecognizer
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.RecentAppEntry
import java.lang.reflect.Proxy
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class TaskSwitcherCursorInteractionTest {

    @Test
    fun cursorDisabled_keepsOriginalFingerDragScrolling() {
        val host = TestHost(cursorEnabled = false)
        val layout = host.controller.computeTaskSwitcherLayout()
        val x = layout.listRect.centerX()
        val y = layout.listRect.centerY()
        host.touch(MotionEvent.ACTION_DOWN, x, y)
        host.touch(MotionEvent.ACTION_MOVE, x, y - 80f)

        assertFalse(host.controller.taskSwitcherCursorVisible)
        assertTrue(host.controller.taskSwitcherScrollDragging)
        assertEquals(80f, host.controller.taskSwitcherScrollOffset, 0.01f)
        host.touch(MotionEvent.ACTION_CANCEL, x, y - 80f)
    }

    @Test
    fun stationaryCursor_keepsScrollingAndUpdatesHighlight_untilItLeavesEdge() {
        val host = TestHost()
        val ctrl = host.controller
        val layout = ctrl.computeTaskSwitcherLayout()
        val x = layout.listRect.centerX()
        val downY = layout.listRect.top + 60f
        val edgeY = layout.listRect.bottom - 5f
        host.touch(MotionEvent.ACTION_DOWN, x, downY)
        host.touch(MotionEvent.ACTION_MOVE, x, downY + (edgeY - downY) / 2f)
        val firstOffset = ctrl.taskSwitcherScrollOffset
        val firstHighlight = ctrl.taskSwitcherRowHighlight

        idleFor(250)

        assertTrue(ctrl.taskSwitcherScrollOffset > firstOffset)
        assertTrue(ctrl.taskSwitcherRowHighlight > firstHighlight)
        val middleY = layout.listRect.centerY()
        host.touch(MotionEvent.ACTION_MOVE, x, downY + (middleY - downY) / 2f)
        val stoppedOffset = ctrl.taskSwitcherScrollOffset
        idleFor(500)
        assertEquals(stoppedOffset, ctrl.taskSwitcherScrollOffset, 0.01f)
        host.touch(MotionEvent.ACTION_CANCEL, x, downY)
    }

    @Test
    fun moveFrequency_doesNotIncreaseAutoScrollSpeed_andCancelStopsIt() {
        val host = TestHost()
        val layout = host.controller.computeTaskSwitcherLayout()
        val x = layout.listRect.centerX()
        val downY = layout.listRect.top + 60f
        val fingerY = downY + (layout.listRect.bottom - 5f - downY) / 2f
        host.touch(MotionEvent.ACTION_DOWN, x, downY)
        host.touch(MotionEvent.ACTION_MOVE, x, fingerY)
        val firstOffset = host.controller.taskSwitcherScrollOffset

        repeat(100) { host.touch(MotionEvent.ACTION_MOVE, x, fingerY) }
        assertEquals(firstOffset, host.controller.taskSwitcherScrollOffset, 0.01f)
        host.touch(MotionEvent.ACTION_CANCEL, x, fingerY)
        idleFor(1_000)
        assertEquals(firstOffset, host.controller.taskSwitcherScrollOffset, 0.01f)
        assertEquals(-1, host.controller.taskSwitcherRowHighlight)
        assertFalse(host.session.isActive())
        assertEquals(OverlayPanelMode.TASK_SWITCHER, host.session.panelMode())
    }

    @Test
    fun hiddenContinuousCursor_upEndsFingerTrackingAndKeepsPanel() {
        assertHiddenRelease(continuous = true, immediate = false)
    }

    @Test
    fun hiddenImmediateCursor_upReleasesGestureLockAndKeepsPanel() {
        assertHiddenRelease(continuous = false, immediate = true)
    }

    @Test
    fun densityThree_convertsTriggerAndMovingOutsideAllowanceToPixels() {
        val host = TestHost(density = 3f, triggerX = 0f)
        host.session.sessionContinuousPick.taskSwitcher = true
        val ctrl = host.controller
        val layout = ctrl.computeTaskSwitcherLayout()
        fun pointer(x: Float): TaskSwitcherPointer {
            val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, x, 1_200f, 0)
            return try {
                ctrl.handleTaskSwitcherCursorTouch(event, x, 1_200f, layout)
            } finally {
                event.recycle()
            }
        }

        assertEquals(layout.panelRect.left - 60f, pointer(0f).x, 0.01f)
        assertEquals(layout.panelRect.right + 60f, pointer(10_000f).x, 0.01f)
        host.controller.onSessionEnd()
    }

    @Test
    fun panelExit_stopsPendingCursorScrollImmediately() {
        val host = TestHost()
        val layout = host.controller.computeTaskSwitcherLayout()
        val x = layout.listRect.centerX()
        val downY = layout.listRect.top + 60f
        host.touch(MotionEvent.ACTION_DOWN, x, downY)
        host.touch(MotionEvent.ACTION_MOVE, x, downY + (layout.listRect.bottom - 5f - downY) / 2f)
        val offset = host.controller.taskSwitcherScrollOffset

        host.controller.endTaskSwitcherSession()
        idleFor(500)

        assertTrue(host.controller.taskSwitcherExiting)
        assertEquals(offset, host.controller.taskSwitcherScrollOffset, 0.01f)
    }

    private fun assertHiddenRelease(continuous: Boolean, immediate: Boolean) {
        val host = TestHost()
        host.session.sessionContinuousPick.taskSwitcher = continuous
        host.session.sessionMoveTimeActionFired = immediate
        val layout = host.controller.computeTaskSwitcherLayout()
        val x = layout.panelRect.centerX()
        val y = 400f
        if (continuous) {
            host.touch(MotionEvent.ACTION_MOVE, x, y)
        } else {
            host.touch(MotionEvent.ACTION_DOWN, x, y)
        }
        host.touch(MotionEvent.ACTION_MOVE, x + 1_000f, y)
        idleFor(600)
        assertTrue(host.controller.taskSwitcherCursorHidden)
        host.touch(MotionEvent.ACTION_UP, x + 1_000f, y)

        assertFalse(host.controller.taskSwitcherCursorHidden)
        assertFalse(host.session.taskSwitcherContinuousPickActive())
        assertFalse(host.session.isMoveTimeActionLocked())
        assertFalse(host.session.isActive())
        assertEquals(OverlayPanelMode.TASK_SWITCHER, host.session.panelMode())
        assertTrue(host.focused)
        assertEquals(1, host.released)
        idleFor(11_000)
        assertFalse(host.controller.taskSwitcherExiting)
        assertEquals(-1, host.controller.taskSwitcherRowHighlight)
    }

    private fun idleFor(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private class TestHost(
        private val density: Float = 1f,
        triggerX: Float = 150f,
        cursorEnabled: Boolean = true,
    ) : TaskSwitcherOverlayController.Host {
        override val context: Context = RuntimeEnvironment.getApplication()
        private val handler = Handler(Looper.getMainLooper())
        private val settings = AppSettings(taskSwitcherCursorEnabled = cursorEnabled)
        private val repository = AppRepository(
            context, noOp<AppLaunchPort>(), AppLaunchIconCache(context),
            noOp<AppIconOverrideProvider>(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
        private val zone = GestureZoneLayout(PanelSide.LEFT)
        private val path = SwipePathRecognizer(PanelSide.LEFT, density)
        private val executor = ActionExecutor(context, repository)
        val session = GestureSession(
            PanelSide.LEFT, zone, SlideAlongRailSession(PanelSide.LEFT, zone, noOp<IndexSessionHost>()),
            path, executor, noOp<GestureSession.Callbacks>(),
        ).apply {
            onTouchDownForHandle("default", triggerX, 400f * density, triggerX, 400f * density)
            sessionPanelMode = OverlayPanelMode.TASK_SWITCHER
        }
        val controller = TaskSwitcherOverlayController(this).apply {
            taskSwitcherFrozenAnchorLocalY = 400f * density
            recentApps = (0 until 20).map { index ->
                RecentAppEntry(AppInfo("test.app$index", "App $index", 'A', "app"), 0L, taskId = index + 1)
            }.toMutableList()
        }
        var focused = false
        var released = 0
        fun touch(action: Int, x: Float, y: Float) {
            val event = MotionEvent.obtain(0, SystemClock.uptimeMillis(), action, x, y, 0)
            try {
                assertTrue(controller.handleTouch(event, x, y))
            } finally {
                event.recycle()
            }
        }
        override fun settings() = settings
        override fun side() = PanelSide.LEFT
        override fun appRepository() = repository
        override fun gestureSession() = session
        override fun zoneLayout() = zone
        override fun pathRecognizer() = path
        override fun actionExecutor() = executor
        override fun panelEnterProgress() = 1f
        override fun panelEnterAdjustedX(localX: Float, panel: RectF) = localX
        override fun drawWithPanelEnterAnimation(canvas: Canvas, contentRect: RectF, drawContent: () -> Unit) = drawContent()
        override fun panelContentRect() = RectF()
        override fun activeTriggerZoneRect() = RectF(0f, 0f, 30f * density, 1_000f * density)
        override fun viewWidth() = (800 * density).toInt()
        override fun viewHeight() = (1_000 * density).toInt()
        override fun dp(value: Float) = value * density
        override fun sp(value: Float) = value * density
        override fun density() = density
        override fun viewLocationOnScreen() = intArrayOf(0, 0)
        override fun invalidate() = Unit
        override fun post(action: () -> Unit) { handler.post { action() } }
        override fun postDelayed(runnable: Runnable, delayMs: Long) { handler.postDelayed(runnable, delayMs) }
        override fun removeCallbacks(runnable: Runnable) = handler.removeCallbacks(runnable)
        override fun hapticTick() = Unit
        override fun hapticConfirmLaunch() = Unit
        override fun iconFor(app: AppInfo): Bitmap = error("No drawing in touch tests")
        override fun startPanelExitAnimation(onEnd: () -> Unit) = Unit
        override fun notifyPresentationTouchRequirementChanged() = Unit
        override fun clearEdgeCaptureTouchActive() = Unit
        override fun onInitiatingEdgeGestureReleased() { released++ }
        override fun setPanelPresentationFocus(needsFocus: Boolean) { focused = needsFocus }
    }

    companion object {
        private inline fun <reified T> noOp(): T = Proxy.newProxyInstance(
            T::class.java.classLoader, arrayOf(T::class.java),
        ) { _, method, _ ->
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                else -> null
            }
        } as T
    }
}
