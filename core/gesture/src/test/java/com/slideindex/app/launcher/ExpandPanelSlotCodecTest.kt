package com.slideindex.app.launcher

import com.slideindex.app.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 变长槽位编解码 + 旧版兼容。
 *
 * `legacyEncode` / `legacyDecode` 是旧版（定长 8）实现的冻结等价物——
 * "前 8 保旧序、旧版只读前 8、新版读旧串不丢"必须是断言，不是口头承诺。
 */
class ExpandPanelSlotCodecTest {

    private fun legacyEncode(slots: List<GestureAction?>): String =
        List(8) { index -> slots.getOrNull(index) }
            .joinToString(",") { action ->
                when {
                    action == null || action is GestureAction.None -> ""
                    else -> QuickLauncherItemCodec.encodeActionPayload(action)
                }
            }

    private fun legacyDecode(raw: String?): List<GestureAction?> {
        val parts = raw.orEmpty().split(",")
        return List(8) { index ->
            val part = parts.getOrNull(index).orEmpty()
            when {
                part.isBlank() -> null
                else -> QuickLauncherItemCodec.parseActionPayload(part)
                    ?: GestureAction.LaunchApp(part)
            }
        }
    }

    private fun sampleSlots(count: Int): List<GestureAction?> =
        List(count) { i -> if (i % 3 == 2) null else GestureAction.LaunchApp("com.example.app$i") }

    @Test
    fun roundTrip_variableLength_lossless() {
        val slots = sampleSlots(12)
        val decoded = ExpandPanelSlotCodec.decode(ExpandPanelSlotCodec.encode(slots))
        assertEquals(slots, decoded)
    }

    @Test
    fun trailingNulls_preserved() {
        val slots = listOf(GestureAction.LaunchApp("com.example.a"), null, null)
        val decoded = ExpandPanelSlotCodec.decode(ExpandPanelSlotCodec.encode(slots))
        assertEquals(3, decoded.size)
        assertNull(decoded[1])
        assertNull(decoded[2])
    }

    @Test
    fun emptyRaw_defaultsToEight() {
        assertEquals(List<Any?>(8) { null }, ExpandPanelSlotCodec.decode(null))
        assertEquals(List<Any?>(8) { null }, ExpandPanelSlotCodec.decode(""))
    }

    @Test
    fun legacyDecode_readsFirstEightOfNewString() {
        val slots = sampleSlots(12)
        val newRaw = ExpandPanelSlotCodec.encode(slots)
        assertEquals(slots.take(8), legacyDecode(newRaw))
    }

    @Test
    fun newDecode_readsLegacyEightTokenString() {
        val slots = sampleSlots(8)
        val legacyRaw = legacyEncode(slots)
        assertEquals(slots, ExpandPanelSlotCodec.decode(legacyRaw))
    }

    @Test
    fun legacyEncode_truncatesToEight_acceptedDowngradeRisk() {
        // 已拍板接受的窄降级风险：装回旧版后编辑槽位，第 9+ 被旧 encode 截断。
        val slots = sampleSlots(12)
        val legacyRaw = legacyEncode(slots)
        assertEquals(slots.take(8), ExpandPanelSlotCodec.decode(legacyRaw))
    }
}