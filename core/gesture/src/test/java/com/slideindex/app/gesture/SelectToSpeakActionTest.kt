package com.slideindex.app.gesture

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「随选朗读」无参动作的 id 与默认动作映射。
 *
 * id 是持久化 ABI（规则 / 槽位里存的是 type.id），只能往后追加：
 * 169 = SELECT_TO_SPEAK；同时保证全表 id 唯一。
 */
class SelectToSpeakActionTest {

    @Test
    fun idsAreStableAndUnique() {
        assertEquals(169, GestureActionType.SELECT_TO_SPEAK.id)

        val allIds = GestureActionType.entries.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)
    }

    @Test
    fun fromIdAndFactoryRoundTrip() {
        assertEquals(GestureActionType.SELECT_TO_SPEAK, GestureActionType.fromId(169))
        assertEquals(
            GestureAction.SelectToSpeak,
            GestureAction.from(GestureActionType.SELECT_TO_SPEAK, "ignored"),
        )
        assertEquals(GestureActionType.SELECT_TO_SPEAK, GestureAction.SelectToSpeak.type)
        assertEquals("", GestureAction.SelectToSpeak.payload)
    }
}
