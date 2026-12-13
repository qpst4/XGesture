package com.slideindex.app.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureSlotClipboardCodecTest {

    @Test
    fun encodeDecode_roundTripsSimpleAction() {
        val encoded = GestureSlotClipboardCodec.encode(GestureAction.Back, GestureTriggerMode.CONTINUOUS)
        val decoded = GestureSlotClipboardCodec.decode(encoded)
        assertEquals(GestureAction.Back, decoded?.action)
        assertEquals(GestureTriggerMode.CONTINUOUS, decoded?.triggerMode)
    }

    @Test
    fun encodeDecode_keepsPayloadWithSeparatorsAndChinese() {
        val action = GestureAction.ExecuteShellCommand("echo 'a|b' | grep 中文")
        val encoded = GestureSlotClipboardCodec.encode(action, GestureTriggerMode.IMMEDIATE)
        // 单行、不含裸露的 '|' 之外的换行：payload 已 Base64。
        assertEquals(3, encoded.removePrefix("xgesture-slot:1:").split('|').size)
        val decoded = GestureSlotClipboardCodec.decode(encoded)
        assertEquals(action, decoded?.action)
        assertEquals(GestureTriggerMode.IMMEDIATE, decoded?.triggerMode)
    }

    @Test
    fun encodeDecode_keepsUrlPayload() {
        val action = GestureAction.OpenLink("https://example.com/a?b=1&c=2#d")
        val decoded = GestureSlotClipboardCodec.decode(
            GestureSlotClipboardCodec.encode(action, GestureTriggerMode.DEFAULT),
        )
        assertEquals(action, decoded?.action)
    }

    @Test
    fun decode_rejectsForeignClipboardText() {
        assertNull(GestureSlotClipboardCodec.decode(null))
        assertNull(GestureSlotClipboardCodec.decode(""))
        assertNull(GestureSlotClipboardCodec.decode("随便一段文字"))
        assertNull(GestureSlotClipboardCodec.decode("xgesture-slot:1:not-an-id|DEFAULT|"))
        assertNull(GestureSlotClipboardCodec.decode("xgesture-slot:1:5|NO_SUCH_MODE|"))
        assertNull(GestureSlotClipboardCodec.decode("xgesture-slot:1:5|DEFAULT"))
        assertNull(GestureSlotClipboardCodec.decode("xgesture-slot:2:5|DEFAULT|"))
    }

    @Test
    fun resolvePasteMode_fallsBackWhenModeIsNotSupported() {
        // 「持续触发」在单击槽位上跑不起来（supportsContinuousTracking 为 false）。
        val snapshot = GestureSlotClipboardCodec.Snapshot(
            action = GestureAction.Back,
            triggerMode = GestureTriggerMode.CONTINUOUS,
        )
        assertEquals(
            GestureTriggerMode.DEFAULT,
            GestureSlotClipboardCodec.resolvePasteMode(snapshot, GestureTriggerType.SHORT_SINGLE_TAP),
        )
        // 普通滑动手势上「松手触发」是合法的，原样保留。
        assertEquals(
            GestureTriggerMode.ON_RELEASE,
            GestureSlotClipboardCodec.resolvePasteMode(
                snapshot.copy(triggerMode = GestureTriggerMode.ON_RELEASE),
                GestureTriggerType.SHORT_SWIPE_IN,
            ),
        )
    }
}
