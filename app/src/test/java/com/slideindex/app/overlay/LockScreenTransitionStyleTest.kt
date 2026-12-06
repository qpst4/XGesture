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
 */
class LockScreenTransitionStyleTest {

    private val styleCount = LockScreenTransitionOverlay.CONCRETE_STYLE_COUNT

    @Test
    fun pickRandomTransitionStyle_neverRepeatsPrevious() {
        val random = Random(20261206)
        var last = -1
        repeat(500) {
            val picked = pickRandomTransitionStyle(
                styleCount = styleCount,
                lastPlayed = last,
                random = random,
            )
            assertTrue("抽出了越界样式 $picked", picked in 0 until styleCount)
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
                styleCount = styleCount,
                lastPlayed = last,
                random = random,
            )
            seen += last
        }
        assertEquals("随机应当覆盖到每个具体样式", styleCount, seen.size)
    }

    @Test
    fun pickRandomTransitionStyle_singleStyleIsStable() {
        assertEquals(
            0,
            pickRandomTransitionStyle(
                styleCount = 1,
                lastPlayed = 0,
                random = Random(1),
            ),
        )
    }

    @Test
    fun concreteStyleIndicesMatchTheSettingsList() {
        // 设置页下拉的顺序必须和这里的常量一一对应（0–5 是历史值，不能挪）。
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
        assertEquals(9, LockScreenTransitionOverlay.CONCRETE_STYLE_COUNT)
        // 索引只有一份来源：settings 侧的 ScreenOffAnimationStyles。
        // 它同时决定"设置能存到几"，两边再脱节就会回到"选了新动画播旧动画"。
        assertEquals(ScreenOffAnimationStyles.RADIAL, LockScreenTransitionOverlay.STYLE_RADIAL)
        assertEquals(ScreenOffAnimationStyles.POWER_BUTTON_REVEAL, LockScreenTransitionOverlay.STYLE_POWER_BUTTON_REVEAL)
        assertEquals(ScreenOffAnimationStyles.MOSAIC, LockScreenTransitionOverlay.STYLE_MOSAIC)
        assertEquals(ScreenOffAnimationStyles.FIRE, LockScreenTransitionOverlay.STYLE_FIRE)
        assertEquals(ScreenOffAnimationStyles.GLASS, LockScreenTransitionOverlay.STYLE_GLASS)
        assertEquals(ScreenOffAnimationStyles.RANDOM, LockScreenTransitionOverlay.STYLE_RANDOM)
        assertEquals(ScreenOffAnimationStyles.STYLE_COUNT, LockScreenTransitionOverlay.CONCRETE_STYLE_COUNT)
        assertEquals(
            "随机值必须能被设置持久化",
            ScreenOffAnimationStyles.RANDOM,
            ScreenOffAnimationStyles.coercePersisted(ScreenOffAnimationStyles.RANDOM),
        )
    }
}
