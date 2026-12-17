package com.slideindex.app.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 「系统扫码 / 快速分享」两个无参动作的 id 与映射。
 *
 * id 是持久化 ABI（规则 / 槽位里存的是 type.id），只能往后追加：
 * 152 = QR_SCAN，153 = QUICK_SHARE；同时保证全表 id 唯一。
 */
class QrScanQuickShareActionsTest {

    @Test
    fun idsAreStableAndUnique() {
        assertEquals(152, GestureActionType.QR_SCAN.id)
        assertEquals(153, GestureActionType.QUICK_SHARE.id)

        val allIds = GestureActionType.entries.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)
    }

    @Test
    fun fromIdRoundTrips() {
        assertEquals(GestureActionType.QR_SCAN, GestureActionType.fromId(152))
        assertEquals(GestureActionType.QUICK_SHARE, GestureActionType.fromId(153))
    }

    @Test
    fun fromMapsTypeToAction() {
        assertEquals(GestureAction.QrScan, GestureAction.from(GestureActionType.QR_SCAN, ""))
        assertEquals(GestureAction.QuickShare, GestureAction.from(GestureActionType.QUICK_SHARE, ""))
        assertEquals(GestureActionType.QR_SCAN, GestureAction.QrScan.type)
        assertEquals(GestureActionType.QUICK_SHARE, GestureAction.QuickShare.type)
        assertNotEquals(GestureAction.QrScan, GestureAction.QuickShare)
    }
}
