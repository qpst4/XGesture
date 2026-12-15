package com.slideindex.app.clipboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 来源合并规则：同内容回声再次入库时，**低精度不得覆盖高精度**。
 *
 * 精度顺序：取词 / 截图（3）> 普通复制（2）> 本应用（1）> 未知（0）。
 */
class ClipboardSourceTest {

    private fun source(pkg: String?, kind: ClipboardSourceKind) = ClipboardSource(pkg, kind)

    private fun entry(
        pkg: String?,
        kind: ClipboardSourceKind,
    ) = ClipboardEntry(
        id = "e",
        type = ClipboardEntryType.TEXT,
        text = "x",
        createdAtEpochMs = 1L,
        sourcePackage = pkg,
        sourceKind = kind,
    )

    @Test
    fun unknownNeverReplacesKnownSource() {
        val existing = entry("com.tencent.mm", ClipboardSourceKind.PICKED)
        assertFalse(ClipboardSource.Unknown.shouldReplaceSourceOf(existing))
    }

    @Test
    fun lowerPrecisionIncomingKeepsExistingSource() {
        val existing = entry("com.tencent.mm", ClipboardSourceKind.SCREENSHOT)
        val incoming = source("com.slideindex.app", ClipboardSourceKind.SELF)
        assertFalse(incoming.shouldReplaceSourceOf(existing))
    }

    @Test
    fun higherPrecisionIncomingReplacesExistingSource() {
        val existing = entry("com.slideindex.app", ClipboardSourceKind.SELF)
        val incoming = source("com.android.chrome", ClipboardSourceKind.PICKED)
        assertTrue(incoming.shouldReplaceSourceOf(existing))
    }

    @Test
    fun incomingWithPackageFillsMissingExistingPackage() {
        val existing = entry(null, ClipboardSourceKind.APP)
        val incoming = source("com.android.chrome", ClipboardSourceKind.APP)
        assertTrue(incoming.shouldReplaceSourceOf(existing))
    }

    @Test
    fun sameKindWithExistingPackageAllowsUpdate() {
        val existing = entry("com.tencent.mm", ClipboardSourceKind.APP)
        val incoming = source("com.android.chrome", ClipboardSourceKind.APP)
        assertTrue(incoming.shouldReplaceSourceOf(existing))
    }

    @Test
    fun higherPrecisionWithoutPackageStillReplacesKind() {
        val existing = entry("com.tencent.mm", ClipboardSourceKind.APP)
        val incoming = source(null, ClipboardSourceKind.PICKED)
        assertTrue(incoming.shouldReplaceSourceOf(existing))
    }
}
