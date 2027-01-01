package com.slideindex.app.overlay

import android.graphics.Rect
import android.util.DisplayMetrics
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class FloatBallOcrRegionsTest {
    @Test
    fun expandPoint_createsRegionAroundAnchor() {
        val metrics = DisplayMetrics().apply {
            density = 2f
            widthPixels = 1080
            heightPixels = 2400
        }
        val rect = FloatBallOcrRegions.expandPoint(metrics, 400f, 800f)
        assertTrue(rect.contains(400, 800))
        assertTrue(rect.width() >= 160)
        assertTrue(rect.height() >= 160)
    }

    @Test
    fun clampToScreen_keepsRectInsideDisplay() {
        val rect = FloatBallOcrRegions.clampToScreen(Rect(-10, -10, 20, 20), 1080, 2400)
        assertEquals(0, rect.left)
        assertEquals(0, rect.top)
        assertTrue(rect.right <= 1080)
        assertTrue(rect.bottom <= 2400)
    }

    @Test
    fun padScreenRect_expandsRectEdges() {
        val rect = Rect(100, 2186, 400, 2318)
        val padded = FloatBallOcrRegions.padScreenRect(rect, paddingPx = 3)
        assertEquals(97, padded.left)
        assertEquals(2183, padded.top)
        assertEquals(403, padded.right)
        assertEquals(2321, padded.bottom)
    }

    @Test
    fun mapScreenRectToBitmap_bottomControlWithPadding_extendsCropTowardBitmapBottom() {
        val baseRect = Rect(259, 2186, 817, 2318)
        val withoutPadding = FloatBallOcrRegions.mapScreenRectToBitmap(
            screenRect = baseRect,
            screenWidth = 1080,
            screenHeight = 2400,
            bitmapWidth = 1080,
            bitmapHeight = 2280,
        )
        val withPadding = FloatBallOcrRegions.mapScreenRectToBitmap(
            screenRect = FloatBallOcrRegions.padScreenRect(baseRect),
            screenWidth = 1080,
            screenHeight = 2400,
            bitmapWidth = 1080,
            bitmapHeight = 2280,
        )
        val cropRect = FloatBallOcrRegions.clampToScreen(withPadding, 1080, 2280)
        assertTrue(cropRect.bottom > withoutPadding.bottom)
        assertTrue(cropRect.bottom <= 2280)
        assertTrue(cropRect.height() >= 130)
        assertTrue(cropRect.width() > 500)
    }

    @Test
    fun mapScreenRectToBitmap_scalesBottomControlWhenScreenshotIsShorter() {
        // displayMetrics height (a11y coords) can exceed takeScreenshot bitmap height.
        val screenRect = Rect(259, 2186, 817, 2318)
        val mapped = FloatBallOcrRegions.mapScreenRectToBitmap(
            screenRect = screenRect,
            screenWidth = 1080,
            screenHeight = 2400,
            bitmapWidth = 1080,
            bitmapHeight = 2280,
        )
        assertTrue(mapped.top < screenRect.top)
        assertTrue(mapped.bottom <= 2280)
        val mappedHeight = mapped.bottom - mapped.top
        val sourceHeight = screenRect.bottom - screenRect.top
        assertTrue(mappedHeight >= (sourceHeight * 0.9f).roundToInt())
        assertTrue(mapped.width() > 500)
    }

    @Test
    fun expandScreenRect_expandsByFractionAndClampsToScreen() {
        val rect = Rect(100, 200, 300, 400)
        val expanded = FloatBallOcrRegions.expandScreenRect(rect, 0.12f, 1080, 2400)
        assertEquals(76, expanded.left)
        assertEquals(176, expanded.top)
        assertEquals(324, expanded.right)
        assertEquals(424, expanded.bottom)
        assertTrue(expanded.width() > rect.width())
        assertTrue(expanded.height() > rect.height())
    }

    @Test
    fun expandPointToContentBlock_coversFullWidthBlockAroundPoint() {
        val metrics = DisplayMetrics().apply {
            density = 3f
            widthPixels = 1200
            heightPixels = 2608
        }
        val rect = FloatBallOcrRegions.expandPointToContentBlock(metrics, 600f, 1100f)
        assertTrue(rect.contains(600, 1100))
        assertEquals(0, rect.left)
        assertEquals(1200, rect.right)
        assertTrue(rect.height() >= (2608 * 0.5f).toInt())
        assertTrue(rect.top >= (2608 * 0.05f).toInt())
        assertTrue(rect.bottom <= (2608 * 0.96f).toInt())
    }

    @Test
    fun expandPointToContentBlock_nearEdgesShiftsInsideMargins() {
        val metrics = DisplayMetrics().apply {
            density = 3f
            widthPixels = 1200
            heightPixels = 2608
        }
        val nearTop = FloatBallOcrRegions.expandPointToContentBlock(metrics, 600f, 120f)
        assertTrue(nearTop.top >= (2608 * 0.05f).toInt())
        assertEquals(nearTop.left, 0)
        assertEquals(nearTop.right, 1200)
        val nearBottom = FloatBallOcrRegions.expandPointToContentBlock(metrics, 600f, 2500f)
        assertTrue(nearBottom.bottom <= (2608 * 0.96f).toInt())
        assertTrue(nearBottom.height() >= (2608 * 0.5f).toInt())
    }

    @Test
    fun expandPointToScreen_coversWholeWidthBetweenStatusAndNavMargins() {
        val metrics = DisplayMetrics().apply {
            density = 3f
            widthPixels = 1200
            heightPixels = 2608
        }
        val rect = FloatBallOcrRegions.expandPointToScreen(metrics, 300f, 700f)
        assertEquals(0, rect.left)
        assertEquals(1200, rect.right)
        assertEquals((2608 * 0.06f).toInt(), rect.top)
        assertEquals(2608 - (2608 * 0.06f).toInt(), rect.bottom)
        // 整屏区域比内容块（0.58 屏高）更高，且不随按压点位置变化。
        val other = FloatBallOcrRegions.expandPointToScreen(metrics, 900f, 2400f)
        assertEquals(rect, other)
        assertTrue(rect.height() > (2608 * 0.8f).toInt())
    }

    @Test
    fun mapScreenRectToBitmap_noOpWhenSizesMatch() {
        val screenRect = Rect(100, 200, 400, 500)
        val mapped = FloatBallOcrRegions.mapScreenRectToBitmap(
            screenRect = screenRect,
            screenWidth = 1080,
            screenHeight = 2400,
            bitmapWidth = 1080,
            bitmapHeight = 2400,
        )
        assertEquals(screenRect, mapped)
    }

    @Test
    fun shouldAutoExpandPickText_trueWhenBlankOrBelowThreshold() {
        assertTrue(FloatBallOcrRegions.shouldAutoExpandPickText(null))
        assertTrue(FloatBallOcrRegions.shouldAutoExpandPickText("   \n\t "))
        assertTrue(FloatBallOcrRegions.shouldAutoExpandPickText("只取到几个字"))
        val threshold = FloatBallOcrRegions.AUTO_EXPAND_MIN_TEXT_CHARS
        val justBelow = "字".repeat(threshold - 1)
        val exactlyAt = "字".repeat(threshold)
        assertTrue(FloatBallOcrRegions.shouldAutoExpandPickText(justBelow))
        assertTrue(FloatBallOcrRegions.shouldAutoExpandPickText("字 ".repeat(threshold - 1)))
        // 达到阈值（不计空白）后不再扩大范围。
        assertEquals(false, FloatBallOcrRegions.shouldAutoExpandPickText(exactlyAt))
        assertEquals(false, FloatBallOcrRegions.shouldAutoExpandPickText("字\n".repeat(threshold)))
    }

    @Test
    fun chooseExpandedPickText_keepsOriginalUnlessExpandedHasMoreEffectiveChars() {
        val original = "短文本"
        assertEquals(original, FloatBallOcrRegions.chooseExpandedPickText(original, null))
        assertEquals(original, FloatBallOcrRegions.chooseExpandedPickText(original, "  \n"))
        assertEquals(original, FloatBallOcrRegions.chooseExpandedPickText(original, "短文本 \n"))
        val expanded = "这是一段扩大到整屏之后识别出来的更长的文本内容，明显比原来多很多字。"
        assertEquals(expanded, FloatBallOcrRegions.chooseExpandedPickText(original, expanded))
        // 原结果为空时直接采用扩大结果。
        assertEquals(expanded, FloatBallOcrRegions.chooseExpandedPickText(null, expanded))
        assertEquals(expanded, FloatBallOcrRegions.chooseExpandedPickText("", expanded))
    }
}
