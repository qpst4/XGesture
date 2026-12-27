package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁屏过渡动画样式的取值范围与存储值契约。
 *
 * 回归背景：写入与读取曾经各自写死 `coerceIn(0, 5)`（那是只有 6 种样式时的上限），
 * 新增的 6–9 被静默夹回 5 ——「选了新动画却播旧动画」就是这么来的。
 * 另外「随机」的旧值 9 已被写入用户设置，新增烟花必须使用新值，不能复用它。
 */
class ScreenOffAnimationStylesTest {

    @Test
    fun coercePersisted_keepsEverySelectableStyle() {
        for (style in 0..ScreenOffAnimationStyles.MAX_PERSISTED) {
            assertEquals(
                "可选的样式 $style 不该被夹掉",
                style,
                ScreenOffAnimationStyles.coercePersisted(style),
            )
        }
    }

    @Test
    fun coercePersisted_clampsOutOfRange() {
        assertEquals(0, ScreenOffAnimationStyles.coercePersisted(-1))
        assertEquals(
            ScreenOffAnimationStyles.MAX_PERSISTED,
            ScreenOffAnimationStyles.coercePersisted(99),
        )
    }

    @Test
    fun concreteStylesAreUniqueAndDoNotContainRandom() {
        val concrete = ScreenOffAnimationStyles.concreteStyles
        assertEquals(ScreenOffAnimationStyles.STYLE_COUNT, concrete.size)
        assertEquals(concrete.size, concrete.distinct().size)
        assertTrue("随机是哨兵值，不能被抽成具体样式", ScreenOffAnimationStyles.RANDOM !in concrete)
        assertTrue("烟花应属于具体样式", ScreenOffAnimationStyles.FIREWORKS in concrete)
        assertTrue(concrete.all { it in 0..ScreenOffAnimationStyles.MAX_PERSISTED })
    }

    @Test
    fun storedValuesStayCompatible() {
        // 9 曾经是随机的持久化值，必须保持；烟花接在新值 10 上。
        assertEquals(9, ScreenOffAnimationStyles.RANDOM)
        assertEquals(10, ScreenOffAnimationStyles.FIREWORKS)
        assertEquals(
            ScreenOffAnimationStyles.concreteStyles + ScreenOffAnimationStyles.RANDOM,
            ScreenOffAnimationStyles.pickerOrder,
        )
        assertEquals(ScreenOffAnimationStyles.RANDOM, ScreenOffAnimationStyles.pickerOrder.last())
    }
}
