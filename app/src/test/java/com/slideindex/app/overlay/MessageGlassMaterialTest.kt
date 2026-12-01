package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageGlassMaterialTest {

    private val spec = OverlayMaterialSpec(
        blurEnabled = true,
        opacityPercent = 60,
        cornerRadiusDp = 18,
    )

    /** 60% 不透明度的浅色材质底色（等价于 `Color.argb(153, 245, 245, 247)`）。 */
    private val baseTint = 0x99F5F5F7.toInt()

    /** 100% 不透明度的浅色材质底色。 */
    private val opaqueTint = 0xFFF5F5F7.toInt()

    @Test
    fun `corner radius keeps material radius when card is tall enough`() {
        // 42dp 卡片半高 = 21dp > 材质 18dp，取材质值。
        assertEquals(18f, MessageGlassMaterial.cornerRadiusPx(spec, heightPx = 42, density = 1f), 0.01f)
    }

    @Test
    fun `corner radius clamps to half height`() {
        assertEquals(10f, MessageGlassMaterial.cornerRadiusPx(spec, heightPx = 20, density = 1f), 0.01f)
        assertEquals(0f, MessageGlassMaterial.cornerRadiusPx(spec, heightPx = 0, density = 1f), 0.01f)
    }

    @Test
    fun `corner radius scales with density`() {
        assertEquals(36f, MessageGlassMaterial.cornerRadiusPx(spec, heightPx = 200, density = 2f), 0.01f)
    }

    @Test
    fun `tint keeps material color and alpha without local scale`() {
        assertEquals(baseTint, MessageGlassMaterial.tintColor(baseTint, opacityScale = 1f))
    }

    @Test
    fun `tint alpha scales with local opacity above the floor`() {
        // 100% × 80% = 80%，高于 55% 下限，正常缩放。
        assertEquals(204, alphaOf(MessageGlassMaterial.tintColor(opaqueTint, opacityScale = 0.8f)))
    }

    @Test
    fun `tint alpha has a readability floor`() {
        // 60% × 10% = 6% → 兜底到 55%（这是浅色玻璃盖深色应用还能读的下限）。
        assertEquals(140, alphaOf(MessageGlassMaterial.tintColor(baseTint, opacityScale = 0.1f)))
    }

    @Test
    fun `tint never exceeds the global material opacity`() {
        // 全局只有 20% 时，下限不能把卡片抬到 55%。
        val lowGlobalTint = 0x33F5F5F7.toInt()

        assertEquals(51, alphaOf(MessageGlassMaterial.tintColor(lowGlobalTint, opacityScale = 0.1f)))
    }

    @Test
    fun `fully transparent material stays transparent`() {
        val transparentTint = 0x00F5F5F7

        assertEquals(
            0,
            alphaOf(MessageGlassMaterial.tintColor(transparentTint, opacityScale = 0.5f)),
        )
    }

    @Test
    fun `glass text colors are fully opaque`() {
        listOf(false, true).forEach { isDark ->
            val colors = MessageGlassMaterial.textColors(isDark)
            assertEquals("primary dark=$isDark", 255, alphaOf(colors.primary))
            assertEquals("secondary dark=$isDark", 255, alphaOf(colors.secondary))
            assertEquals("muted dark=$isDark", 255, alphaOf(colors.muted))
        }
    }

    @Test
    fun `light glass text uses descending luminance hierarchy`() {
        val colors = MessageGlassMaterial.textColors(isDark = false)

        assertTrue(luminanceOf(colors.primary) < luminanceOf(colors.secondary))
        assertTrue(luminanceOf(colors.secondary) < luminanceOf(colors.muted))
    }

    @Test
    fun `dark glass text uses ascending luminance hierarchy`() {
        val colors = MessageGlassMaterial.textColors(isDark = true)

        assertTrue(luminanceOf(colors.primary) > luminanceOf(colors.secondary))
        assertTrue(luminanceOf(colors.secondary) > luminanceOf(colors.muted))
    }

    private fun alphaOf(argb: Int): Int = (argb ushr 24) and 0xFF

    private fun luminanceOf(argb: Int): Double {
        fun channel(value: Int): Double {
            val c = value / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
