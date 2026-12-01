package com.slideindex.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageGlassMaterialTest {

    private val spec = OverlayMaterialSpec(
        blurEnabled = true,
        opacityPercent = 60,
        cornerRadiusDp = 18,
    )

    /** 60% 不透明度的浅色材质底色（等价于 `Color.argb(153, 245, 245, 247)`）。 */
    private val baseTint = 0x99F5F5F7.toInt()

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
    fun `tint alpha scales with local opacity`() {
        // 60% × 80% = 48%（高于 35% 下限，不被夹）。
        assertEquals(122, alphaOf(MessageGlassMaterial.tintColor(baseTint, opacityScale = 0.8f)))
    }

    @Test
    fun `tint alpha has a readability floor`() {
        // 60% × 10% = 6% → 兜底到 35%。
        assertEquals(89, alphaOf(MessageGlassMaterial.tintColor(baseTint, opacityScale = 0.1f)))
    }

    @Test
    fun `tint never exceeds the global material opacity`() {
        // 全局只有 20% 时，下限不能把卡片抬到 35%。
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

    private fun alphaOf(argb: Int): Int = (argb ushr 24) and 0xFF
}
