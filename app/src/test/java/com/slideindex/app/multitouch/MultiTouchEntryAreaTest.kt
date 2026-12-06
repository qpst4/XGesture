package com.slideindex.app.multitouch

import android.app.Application
import android.content.Context
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.multitouch.MultiPointerGesture
import com.slideindex.app.gesture.multitouch.MultiTouchTriggerArea
import com.slideindex.app.gesture.multitouch.PathPoint
import com.slideindex.app.gesture.multitouch.PathStroke
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 「手势 → 触发区域」的保存规则。
 *
 * 回归的是 2026-12 反馈：把一条**录制**出来的单指手势从「全屏」改到「上半屏 / 下半屏」，
 * 其余录好的单指手势会一起消失。原因是区域去重拿「类型 + 手指数 + 区域」当唯一键，而所有
 * 单指绘制手势都是 `PATH + 1 指`，键退化成只剩区域——改回全屏时会一次删光其他全屏条目。
 *
 * 预设类型（滑动 / 点击等）的「同区域只留一条」是既有产品规则，这里同时钉住，避免改坏。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MultiTouchEntryAreaTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun resetPrefs() {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    /** 画一条斜线；[offset] 用来让两条录制手势的轨迹不同（匹配器按轨迹区分）。 */
    private fun stroke(offset: Float): List<PathStroke> = listOf(
        PathStroke(
            listOf(
                PathPoint(offset, offset),
                PathPoint(offset + 0.2f, offset + 0.25f),
                PathPoint(offset + 0.4f, offset + 0.1f),
            ),
        ),
    )

    private fun MultiTouchGestureSettingsStore.pathEntries() =
        state.value.entries.filter { it.isPath }

    private fun newStoreWithTwoPaths(): Pair<MultiTouchGestureSettingsStore, List<String>> {
        resetPrefs()
        val store = MultiTouchGestureSettingsStore(context)
        store.applyEntry(MultiPointerGesture.PATH, 1, stroke(0.05f), GestureAction.Home)
        store.applyEntry(MultiPointerGesture.PATH, 1, stroke(0.2f), GestureAction.Back)
        val ids = store.pathEntries().map { it.id }
        assertEquals(2, ids.size)
        return store to ids
    }

    @Test
    fun `moving one recorded gesture to top keeps the others`() {
        val (store, ids) = newStoreWithTwoPaths()

        store.setEntryArea(ids[0], MultiTouchTriggerArea.TOP)

        val paths = store.pathEntries()
        assertEquals(2, paths.size)
        assertEquals(
            MultiTouchTriggerArea.TOP,
            paths.first { it.id == ids[0] }.triggerArea,
        )
        assertEquals(
            MultiTouchTriggerArea.ANYWHERE,
            paths.first { it.id == ids[1] }.triggerArea,
        )
    }

    @Test
    fun `moving a recorded gesture back to full screen keeps the other full-screen ones`() {
        val (store, ids) = newStoreWithTwoPaths()
        store.setEntryArea(ids[0], MultiTouchTriggerArea.TOP)

        // 关键回归场景：改回「全屏」不能把其他还在全屏的录制手势一起删掉。
        store.setEntryArea(ids[0], MultiTouchTriggerArea.ANYWHERE)

        val paths = store.pathEntries()
        assertEquals(2, paths.size)
        assertEquals(
            MultiTouchTriggerArea.ANYWHERE,
            paths.first { it.id == ids[0] }.triggerArea,
        )
    }

    @Test
    fun `preset gestures still dedupe within the same area`() {
        resetPrefs()
        val store = MultiTouchGestureSettingsStore(context)
        val existing = store.state.value.entries.first {
            it.kind == MultiPointerGesture.SWIPE_UP && it.fingerCount == 3
        }
        store.setEntryArea(existing.id, MultiTouchTriggerArea.TOP)

        // 新建一条同类型同指数量：默认全屏，因此不会覆盖上半屏那条。
        store.applyEntry(
            MultiPointerGesture.SWIPE_UP,
            3,
            emptyList(),
            GestureAction.Screenshot,
        )
        val fullScreen = store.state.value.entries.first {
            it.kind == MultiPointerGesture.SWIPE_UP &&
                it.fingerCount == 3 &&
                it.triggerArea == MultiTouchTriggerArea.ANYWHERE
        }

        // 再把它改到上半屏：与已有的上半屏条目重复，旧的被移除，只保留当前这条。
        store.setEntryArea(fullScreen.id, MultiTouchTriggerArea.TOP)

        val tops = store.state.value.entries.filter {
            it.kind == MultiPointerGesture.SWIPE_UP &&
                it.fingerCount == 3 &&
                it.triggerArea == MultiTouchTriggerArea.TOP
        }
        assertEquals(1, tops.size)
        assertEquals(fullScreen.id, tops.first().id)
    }

    private companion object {
        const val PREFS_NAME = "multitouch_gesture_settings"
    }
}
