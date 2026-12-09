package com.slideindex.app.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势动作落盘格式的兼容性守卫。
 *
 * 存储里只有 `slot` + [MessageAction.id]，所以「新增动作」不需要改动编码器，但也意味着：
 * 旧数据没有新 id 时必须照常解码，旧版本读到未来新增的 id 时必须退化成忽略而不是崩。
 */
class MessageSettingsCodecTest {

    private val sep = '\u001E'

    @Test
    fun everyAction_roundTripsForEverySlot() {
        val slots = listOf(
            MessageSettingsCodec.SLOT_TAP,
            MessageSettingsCodec.SLOT_UP,
            MessageSettingsCodec.SLOT_DOWN,
            MessageSettingsCodec.SLOT_LEFT,
            MessageSettingsCodec.SLOT_RIGHT,
            MessageSettingsCodec.SLOT_LONG_PRESS,
        )
        MessageAction.entries.forEach { action ->
            val encoded = slots.map { slot -> MessageSettingsCodec.encodeGestureAction(slot, action) }
            val decoded = MessageSettingsCodec.decodeGestureActions(encoded.toSet())
            slots.forEach { slot ->
                assertEquals("$slot 上的动作必须原样往返", action, decoded[slot])
            }
        }
    }

    @Test
    fun openNotificationCenter_isStoredAsItsId() {
        val encoded = MessageSettingsCodec.encodeGestureAction(
            MessageSettingsCodec.SLOT_LONG_PRESS,
            MessageAction.OpenNotificationCenter,
        )
        assertEquals(
            "${MessageSettingsCodec.SLOT_LONG_PRESS}$sep${MessageAction.OpenNotificationCenter.id}",
            encoded,
        )
        assertEquals(
            MessageAction.OpenNotificationCenter,
            MessageSettingsCodec.decodeGestureActions(setOf(encoded))
                .getValue(MessageSettingsCodec.SLOT_LONG_PRESS),
        )
    }

    @Test
    fun oldDataWithoutNewAction_decodesUnchanged() {
        val oldData = setOf(
            "${MessageSettingsCodec.SLOT_TAP}$sep${MessageAction.Read.id}",
            "${MessageSettingsCodec.SLOT_LONG_PRESS}$sep${MessageAction.MoveSideBubble.id}",
        )
        val decoded = MessageSettingsCodec.decodeGestureActions(oldData)

        assertEquals(MessageAction.Read, decoded[MessageSettingsCodec.SLOT_TAP])
        assertEquals(MessageAction.MoveSideBubble, decoded[MessageSettingsCodec.SLOT_LONG_PRESS])
        assertFalse(decoded.containsValue(MessageAction.OpenNotificationCenter))
    }

    @Test
    fun unknownFutureId_fallsBackToIgnore() {
        // 旧版本读到新版本写下的 id 时不崩、不误判，退化成忽略。
        val futureId = MessageAction.entries.maxOf { it.id } + 1
        val decoded = MessageSettingsCodec.decodeGestureActions(
            setOf("${MessageSettingsCodec.SLOT_TAP}$sep$futureId"),
        )
        assertEquals(MessageAction.Ignore, decoded[MessageSettingsCodec.SLOT_TAP])
    }

    @Test
    fun malformedEntries_areDropped() {
        val decoded = MessageSettingsCodec.decodeGestureActions(
            setOf("tap", "$sep${MessageAction.Read.id}", "tap${sep}not-a-number"),
        )
        assertTrue(decoded.isEmpty())
    }
}
