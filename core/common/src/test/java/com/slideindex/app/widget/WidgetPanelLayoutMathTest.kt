package com.slideindex.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPanelLayoutMathTest {

    private val screenW = 400f
    private val screenH = 800f

    private fun sampleItem(id: Int, x: Int, y: Int, spanX: Int = 1, spanY: Int = 1) = WidgetPanelItem(
        appWidgetId = id,
        x = x,
        y = y,
        spanX = spanX,
        spanY = spanY,
        itemType = ITEM_TYPE_APP,
        packageName = "pkg.$id",
    )

    @Test
    fun `codec roundtrip preserves percent and landscape overrides and stays backward compatible`() {
        val legacyPage = WidgetPanelPage(
            id = 1L,
            name = "主面板",
            columnCount = 4,
            rowCount = 12,
            visibleRowCount = 6,
            cellWidthDp = 62,
            marginLeftDp = WidgetPanelPage.LEGACY_CENTERED_MARGIN_LEFT_DP,
            marginTopDp = 100,
            items = listOf(sampleItem(1, 0, 0)),
        )
        val legacyEncoded = WidgetPanelCodec.encodePage(legacyPage)
        assertFalse("无百分比覆盖时不应附带扩展段", legacyEncoded.contains("\u001C"))
        assertEquals(legacyPage, WidgetPanelCodec.decodePage(legacyEncoded))

        val extendedPage = legacyPage.copy(
            rowCount = 55,
            cellWidthPercent = 18,
            marginLeftPercent = 10,
            marginTopPercent = 20,
            landDisplayRowCount = 4,
            landCellWidthPercent = 15,
            landMarginLeftPercent = 25,
            landMarginTopPercent = 12,
        )
        val extendedEncoded = WidgetPanelCodec.encodePage(extendedPage)
        assertTrue(extendedEncoded.contains("\u001C"))
        assertEquals(extendedPage, WidgetPanelCodec.decodePage(extendedEncoded))
    }

    @Test
    fun `legacy centered marginLeftDp stays centered instead of jumping to 18dp`() {
        val page = WidgetPanelPage(
            columnCount = 4,
            cellWidthDp = 60,
            marginLeftDp = WidgetPanelPage.LEGACY_CENTERED_MARGIN_LEFT_DP,
            marginTopDp = 100,
        )
        val resolved = WidgetPanelLayoutMath.resolveMetrics(
            page = page,
            screenWidthDp = screenW,
            screenHeightDp = screenH,
            isPortrait = true,
            panelExtraWidthDp = 32f,
        )
        // panelW = 4 * 60 + 32 = 272；居中左边距 = (400 - 272) / 2 = 64dp
        assertTrue(resolved.isCenteredLegacy)
        assertEquals(64f, resolved.marginLeftDp, 0.01f)
        assertEquals(16, resolved.marginLeftPercent)
    }

    @Test
    fun `hitTest prioritizes corners then edges then interior then none`() {
        val density = 2f
        val l = 100f
        val t = 200f
        val r = 500f
        val b = 700f

        assertEquals(LayoutAdjustMode.RESIZE_TOP_LEFT, WidgetPanelLayoutMath.hitTest(l, t, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.RESIZE_TOP_RIGHT, WidgetPanelLayoutMath.hitTest(r, t, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.RESIZE_BOTTOM_LEFT, WidgetPanelLayoutMath.hitTest(l, b, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.RESIZE_BOTTOM_RIGHT, WidgetPanelLayoutMath.hitTest(r, b, l, t, r, b, density))

        assertEquals(LayoutAdjustMode.RESIZE_LEFT, WidgetPanelLayoutMath.hitTest(l, 450f, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.RESIZE_RIGHT, WidgetPanelLayoutMath.hitTest(r, 450f, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.RESIZE_TOP, WidgetPanelLayoutMath.hitTest(300f, t, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.RESIZE_BOTTOM, WidgetPanelLayoutMath.hitTest(300f, b, l, t, r, b, density))

        assertEquals(LayoutAdjustMode.MOVE, WidgetPanelLayoutMath.hitTest(300f, 450f, l, t, r, b, density))
        assertEquals(LayoutAdjustMode.NONE, WidgetPanelLayoutMath.hitTest(20f, 20f, l, t, r, b, density))
    }

    @Test
    fun `snapPositionDp snaps to center, left 8dp, right 8dp and vertical center`() {
        val panelW = 240f
        val panelH = 300f

        // 水平接近中线：(400 - 240) / 2 = 80
        val centerSnap = WidgetPanelLayoutMath.snapPositionDp(
            rawLeftDp = 84f,
            rawTopDp = 246f, // (800 - 300) / 2 = 250
            panelWidthDp = panelW,
            panelHeightDp = panelH,
            screenWidthDp = screenW,
            screenHeightDp = screenH,
        )
        assertEquals(80f, centerSnap.leftDp, 0.01f)
        assertEquals(250f, centerSnap.topDp, 0.01f)
        assertNotNull(centerSnap.snapLineXRatio)
        assertNotNull(centerSnap.snapLineYRatio)
        assertEquals(0.5f, centerSnap.snapLineXRatio!!, 0.01f)
        assertEquals(0.5f, centerSnap.snapLineYRatio!!, 0.01f)

        // 左贴 8dp
        val leftSnap = WidgetPanelLayoutMath.snapPositionDp(
            rawLeftDp = 4f,
            rawTopDp = 120f,
            panelWidthDp = panelW,
            panelHeightDp = panelH,
            screenWidthDp = screenW,
            screenHeightDp = screenH,
        )
        assertEquals(8f, leftSnap.leftDp, 0.01f)
        assertNotNull(leftSnap.snapLineXRatio)
        assertNull(leftSnap.snapLineYRatio)
    }

    @Test
    fun `computeResizeDraft anchors opposite edge when dragging left or top`() {
        val start = WidgetPanelLayoutDraft(
            columnCount = 4,
            rowCount = 8,
            displayRowCount = 6,
            cellWidthPercent = 15,
            marginLeftPercent = 20, // 80dp
            marginTopPercent = 25, // 200dp
        )
        // 拉左边向左扩 1 列（60dp）：新列数 = 5，新左边距 = 80 - 60 = 20dp（5%）
        val expandedLeft = WidgetPanelLayoutMath.computeResizeDraft(
            mode = LayoutAdjustMode.RESIZE_LEFT,
            startDraft = start,
            startLeftDp = 80f,
            startTopDp = 200f,
            cellWidthDp = 60f,
            pointerXDp = 20f,
            pointerYDp = 300f,
            screenWidthDp = screenW,
            screenHeightDp = screenH,
            panelExtraWidthDp = 32f,
            panelExtraHeightDp = 32f,
        )
        assertEquals(5, expandedLeft.columnCount)
        assertEquals(5, expandedLeft.marginLeftPercent)

        // 拉下边扩到 10 行：总行数应同步抬高到 10
        val expandedBottom = WidgetPanelLayoutMath.computeResizeDraft(
            mode = LayoutAdjustMode.RESIZE_BOTTOM,
            startDraft = start,
            startLeftDp = 80f,
            startTopDp = 200f,
            cellWidthDp = 60f,
            pointerXDp = 200f,
            pointerYDp = 200f + 32f + 10 * 60f,
            screenWidthDp = screenW,
            screenHeightDp = screenH,
            panelExtraWidthDp = 32f,
            panelExtraHeightDp = 32f,
            topInsetDp = 0f,
        )
        // screenH=800，maxRowsByScreen = (800 - 32)/60 = 12
        assertEquals(10, expandedBottom.displayRowCount)
        assertEquals(10, expandedBottom.rowCount)
    }

    @Test
    fun `computePinchDraft keeps grid center anchored and clamps bounds`() {
        val start = WidgetPanelLayoutDraft(
            columnCount = 4,
            rowCount = 8,
            displayRowCount = 4,
            cellWidthPercent = 15, // 60dp on 400dp
            marginLeftPercent = 16, // 64dp
            marginTopPercent = 25, // 200dp
        )
        val (scaled, cellDp) = WidgetPanelLayoutMath.computePinchDraft(
            startDraft = start,
            startLeftDp = 64f,
            startTopDp = 200f,
            startCellWidthDp = 60f,
            scaleFactor = 1.25f, // 75dp -> ~19%
            screenWidthDp = screenW,
            screenHeightDp = screenH,
        )
        assertTrue(scaled.cellWidthPercent > start.cellWidthPercent)
        assertTrue(cellDp > 60f)
        // 放大后居中锚点左移，左边距百分比应减小
        assertTrue(scaled.marginLeftPercent < start.marginLeftPercent)
    }

    @Test
    fun `countHiddenItems and syncLayoutToTarget match specification`() {
        val items = listOf(
            sampleItem(1, 0, 0, 1, 1),
            sampleItem(2, 3, 0, 1, 1), // cols=3 时超出
            sampleItem(3, 0, 5, 1, 2), // rows=6 时 y+spanY=7 超出
        )
        assertEquals(2, WidgetPanelLayoutMath.countHiddenItems(items, columnCount = 3, rowCount = 6))
        assertEquals(0, WidgetPanelLayoutMath.countHiddenItems(items, columnCount = 4, rowCount = 7))

        val source = WidgetPanelPage(
            id = 1,
            columnCount = 3,
            rowCount = 5,
            visibleRowCount = 4,
            cellWidthPercent = 16,
            marginLeftPercent = 10,
            marginTopPercent = 15,
        )
        val target = WidgetPanelPage(
            id = 2,
            columnCount = 5,
            rowCount = 12,
            visibleRowCount = 8,
            cellWidthPercent = 20,
            marginLeftPercent = 5,
            marginTopPercent = 25,
        )
        // 只同步行列时，目标可见行数夹到 min(8, 5) = 5，位置大小不变
        val syncedRowsOnly = WidgetPanelLayoutMath.syncLayoutToTarget(
            source = source,
            target = target,
            syncPositionAndSize = false,
            syncRowsAndColumns = true,
            isPortrait = true,
        )
        assertEquals(3, syncedRowsOnly.columnCount)
        assertEquals(5, syncedRowsOnly.rowCount)
        assertEquals(5, syncedRowsOnly.visibleRowCount)
        assertEquals(20, syncedRowsOnly.cellWidthPercent)
    }
}
