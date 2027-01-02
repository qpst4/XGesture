package com.slideindex.app.clipboardoverlay.capsule

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardLinkCapsuleModeStateTest {

    @Test
    fun requestSerials_areIndependentBetweenModes() {
        val state = ClipboardLinkCapsuleModeState()
        val legacy = state.nextRequest(releasePickMode = false)
        val releasePick = state.nextRequest(releasePickMode = true)

        assertTrue(state.isCurrent(legacy, releasePickMode = false))
        assertTrue(state.isCurrent(releasePick, releasePickMode = true))

        val nextReleasePick = state.nextRequest(releasePickMode = true)
        assertFalse(state.isCurrent(releasePick, releasePickMode = true))
        assertTrue(state.isCurrent(nextReleasePick, releasePickMode = true))
        assertTrue(
            "开启模式的新请求不能作废旧模式在途请求",
            state.isCurrent(legacy, releasePickMode = false),
        )

        val nextLegacy = state.nextRequest(releasePickMode = false)
        assertFalse(state.isCurrent(legacy, releasePickMode = false))
        assertTrue(state.isCurrent(nextLegacy, releasePickMode = false))
        assertTrue(state.isCurrent(nextReleasePick, releasePickMode = true))
    }

    @Test
    fun dedup_doesNotLeakAcrossModes() {
        val state = ClipboardLinkCapsuleModeState()
        val hash = "https://example.com/a".hashCode()

        state.recordHandledText(hash, nowMs = 1_000L, releasePickMode = true)
        assertTrue(
            "开启模式的去重记录不能压掉关闭后的旧路径回调",
            state.acceptText(hash, nowMs = 1_100L, releasePickMode = false, dedupWindowMs = 2_500L),
        )
        assertFalse(
            state.acceptText(hash, nowMs = 1_200L, releasePickMode = true, dedupWindowMs = 2_500L),
        )
        assertTrue(
            "过了去重窗口后同一模式恢复正常接收",
            state.acceptText(hash, nowMs = 3_800L, releasePickMode = true, dedupWindowMs = 2_500L),
        )
    }

    @Test
    fun legacyDedup_doesNotBlockReleasePickMode() {
        val state = ClipboardLinkCapsuleModeState()
        val hash = "https://example.com/b".hashCode()

        assertTrue(state.acceptText(hash, 1_000L, releasePickMode = false, dedupWindowMs = 2_500L))
        assertTrue(state.acceptText(hash, 1_100L, releasePickMode = true, dedupWindowMs = 2_500L))
        assertFalse(state.acceptText(hash, 1_200L, releasePickMode = false, dedupWindowMs = 2_500L))
    }

    @Test
    fun invalidateAll_cancelsBothModes() {
        val state = ClipboardLinkCapsuleModeState()
        val legacy = state.nextRequest(releasePickMode = false)
        val releasePick = state.nextRequest(releasePickMode = true)

        state.invalidateAll()

        assertFalse(state.isCurrent(legacy, releasePickMode = false))
        assertFalse(state.isCurrent(releasePick, releasePickMode = true))
    }
}
