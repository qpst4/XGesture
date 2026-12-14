package com.slideindex.app.longshot.fv

import com.slideindex.app.longshot.port.storage.CaptureFiles
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SmartVerticalStitcherTest {

    private fun buildFeatures(
        height: Int,
        headerRows: Int,
        tailRows: Int,
        scrollOffset: Int,
        extraStaticTopRows: Int = 0,
    ): SmartVerticalStitcher.RowFeatures {
        val stripsPerRow = 24
        val strips = ByteArray(height * stripsPerRow)
        val edgeEnergy = FloatArray(height)
        for (y in 0 until height) {
            val base = y * stripsPerRow
            val isHeader = y < headerRows + extraStaticTopRows
            val isTail = y >= height - tailRows
            for (b in 0 until stripsPerRow) {
                val lum = when {
                    isHeader -> (40 + b * 3) and 0xFF
                    isTail -> (200 - b * 2) and 0xFF
                    else -> {
                        val contentRow = (y - headerRows) + scrollOffset
                        val hash = (contentRow * 1_103_515_245 + b * 12_345) ushr 16
                        (hash and 0xFF)
                    }
                }
                strips[base + b] = lum.toByte()
            }
            edgeEnergy[y] = if (isHeader || isTail) 8f else 28f
        }
        return SmartVerticalStitcher.RowFeatures(
            width = 1080,
            height = height,
            strips = strips,
            edgeEnergy = edgeEnergy,
        )
    }

    @Test
    fun secondFrameTrimsFirstFrameTailAndFindsOverlap() {
        val stitcher = SmartVerticalStitcher()
        val f1 = buildFeatures(height = 1000, headerRows = 80, tailRows = 120, scrollOffset = 0)
        val f2 = buildFeatures(height = 1000, headerRows = 80, tailRows = 120, scrollOffset = 300)

        assertNull(stitcher.planStitch(f1, a11yHeaderRows = 0, a11yTailRows = 0))
        val plan = stitcher.planStitch(f2, a11yHeaderRows = 0, a11yTailRows = 0)
        assertNotNull(plan)
        plan!!
        assertFalse(plan.isDuplicate)
        assertEquals(80, plan.headerRows)
        assertEquals(120, plan.tailRows)
        // 第 2 帧必须把第 1 帧末尾的 120 行底栏裁掉，避免夹在第一条接缝中
        assertEquals(120, plan.accTrimTail)
        assertEquals(500, plan.overlapRows)
        assertEquals(80 + 500, plan.pageCutTop)
    }

    @Test
    fun staticHeaderNarrowsAcrossFramesAndRespectsInsetFloor() {
        val stitcher = SmartVerticalStitcher()
        val f1 = buildFeatures(height = 1000, headerRows = 60, tailRows = 50, scrollOffset = 0, extraStaticTopRows = 40)
        val f2 = buildFeatures(height = 1000, headerRows = 60, tailRows = 50, scrollOffset = 200, extraStaticTopRows = 40)
        val f3 = buildFeatures(height = 1000, headerRows = 60, tailRows = 50, scrollOffset = 500, extraStaticTopRows = 0)

        assertNull(stitcher.planStitch(f1, a11yHeaderRows = 0, a11yTailRows = 0, insetHeaderRows = 40, insetTailRows = 90))
        val p2 = stitcher.planStitch(f2, a11yHeaderRows = 0, a11yTailRows = 0, insetHeaderRows = 40, insetTailRows = 90)!!
        assertEquals(100, p2.headerRows)
        // tail 图像只检测到 50，但系统栏 insetTailRows=90 作为下限保底
        assertEquals(90, p2.tailRows)

        val p3 = stitcher.planStitch(f3, a11yHeaderRows = 0, a11yTailRows = 0, insetHeaderRows = 40, insetTailRows = 90)!!
        // 第 3 帧静态顶栏交集收紧回 60，不再被第 2 帧的 100 锁死
        assertEquals(60, p3.headerRows)
        assertEquals(90, p3.tailRows)
    }

    @Test
    fun captureFilesInsetsRoundTrip() {
        val dir = Files.createTempDirectory("fv-insets-test").toFile()
        try {
            val files = CaptureFiles(dir)
            files.writeInsets(48, 96)
            assertEquals(48 to 96, files.readInsets())
        } finally {
            dir.deleteRecursively()
        }
    }
}
