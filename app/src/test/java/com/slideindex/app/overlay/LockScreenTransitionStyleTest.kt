package com.slideindex.app.overlay

import com.slideindex.app.settings.ScreenOffAnimationStyles
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「随机」锁屏样式抽取：不能连播同一个，且要覆盖到所有具体样式。
 *
 * 抽成纯函数（`pickRandomTransitionStyle`）就是为了这里能注入种子、把随机行为钉死。
 * 随机只遍历 [ScreenOffAnimationStyles.concreteStyles]：9 是随机哨兵，不参与抽取；
 * 烟花（10）与 0–8 一样是具体样式。
 */
class LockScreenTransitionStyleTest {

    private val concreteStyles = ScreenOffAnimationStyles.concreteStyles

    @Test
    fun pickRandomTransitionStyle_neverRepeatsPrevious() {
        val random = Random(20261206)
        var last = -1
        repeat(500) {
            val picked = pickRandomTransitionStyle(
                concreteStyles = concreteStyles,
                lastPlayed = last,
                random = random,
            )
            assertTrue("抽出了非具体样式 $picked", picked in concreteStyles)
            assertTrue("连着抽到同一个样式 $picked", picked != last)
            last = picked
        }
    }

    @Test
    fun pickRandomTransitionStyle_coversEveryStyle() {
        val random = Random(7)
        val seen = HashSet<Int>()
        var last = -1
        repeat(2000) {
            last = pickRandomTransitionStyle(
                concreteStyles = concreteStyles,
                lastPlayed = last,
                random = random,
            )
            seen += last
        }
        assertEquals("随机应当覆盖到每个具体样式", concreteStyles.size, seen.size)
    }

    @Test
    fun pickRandomTransitionStyle_eachRemainingStyleHasOneDrawIndex() {
        for (previous in concreteStyles) {
            val expected = concreteStyles - previous
            val actual = expected.indices.map { draw ->
                val random = object : Random() {
                    override fun nextBits(bitCount: Int): Int = error("应使用有界索引抽取")

                    override fun nextInt(until: Int): Int {
                        assertEquals(expected.size, until)
                        return draw
                    }
                }
                pickRandomTransitionStyle(concreteStyles, previous, random)
            }
            assertEquals(expected, actual)
        }
    }

    @Test
    fun pickRandomTransitionStyle_singleStyleIsStable() {
        assertEquals(
            0,
            pickRandomTransitionStyle(
                concreteStyles = listOf(0),
                lastPlayed = 0,
                random = Random(1),
            ),
        )
    }

    @Test
    fun concreteStyleIndicesMatchTheSettingsList() {
        // 0–8 是历史值，不能挪；9 仍是随机；烟花用新值 10。
        assertEquals(0, LockScreenTransitionOverlay.STYLE_RADIAL)
        assertEquals(1, LockScreenTransitionOverlay.STYLE_SCAN_DOWN)
        assertEquals(2, LockScreenTransitionOverlay.STYLE_CURTAIN)
        assertEquals(3, LockScreenTransitionOverlay.STYLE_BLINDS)
        assertEquals(4, LockScreenTransitionOverlay.STYLE_CIRCLE_SHRINK)
        assertEquals(5, LockScreenTransitionOverlay.STYLE_POWER_BUTTON_REVEAL)
        assertEquals(6, LockScreenTransitionOverlay.STYLE_MOSAIC)
        assertEquals(7, LockScreenTransitionOverlay.STYLE_FIRE)
        assertEquals(8, LockScreenTransitionOverlay.STYLE_GLASS)
        assertEquals(9, LockScreenTransitionOverlay.STYLE_RANDOM)
        assertEquals(10, LockScreenTransitionOverlay.STYLE_FIREWORKS)
        assertEquals(10, LockScreenTransitionOverlay.CONCRETE_STYLE_COUNT)
        // 索引只有一份来源：settings 侧的 ScreenOffAnimationStyles。
        // 它同时决定"设置能存到几"，两边再脱节就会回到"选了新动画播旧动画"。
        assertEquals(ScreenOffAnimationStyles.RADIAL, LockScreenTransitionOverlay.STYLE_RADIAL)
        assertEquals(ScreenOffAnimationStyles.POWER_BUTTON_REVEAL, LockScreenTransitionOverlay.STYLE_POWER_BUTTON_REVEAL)
        assertEquals(ScreenOffAnimationStyles.MOSAIC, LockScreenTransitionOverlay.STYLE_MOSAIC)
        assertEquals(ScreenOffAnimationStyles.FIRE, LockScreenTransitionOverlay.STYLE_FIRE)
        assertEquals(ScreenOffAnimationStyles.GLASS, LockScreenTransitionOverlay.STYLE_GLASS)
        assertEquals(ScreenOffAnimationStyles.FIREWORKS, LockScreenTransitionOverlay.STYLE_FIREWORKS)
        assertEquals(ScreenOffAnimationStyles.RANDOM, LockScreenTransitionOverlay.STYLE_RANDOM)
        assertEquals(ScreenOffAnimationStyles.STYLE_COUNT, LockScreenTransitionOverlay.CONCRETE_STYLE_COUNT)
        assertEquals(ScreenOffAnimationStyles.STYLE_COUNT, concreteStyles.size)
        assertTrue(ScreenOffAnimationStyles.RANDOM !in concreteStyles)
        assertEquals(
            "随机值必须能被设置持久化",
            ScreenOffAnimationStyles.RANDOM,
            ScreenOffAnimationStyles.coercePersisted(ScreenOffAnimationStyles.RANDOM),
        )
        assertEquals(
            "烟花也必须能被设置持久化",
            ScreenOffAnimationStyles.FIREWORKS,
            ScreenOffAnimationStyles.coercePersisted(ScreenOffAnimationStyles.FIREWORKS),
        )
    }
}
