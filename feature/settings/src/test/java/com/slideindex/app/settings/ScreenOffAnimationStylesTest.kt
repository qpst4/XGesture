package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁屏过渡动画样式的取值范围。
 *
 * 回归背景：写入与读取曾经各自写死 `coerceIn(0, 5)`（那是只有 6 种样式时的上限），
 * 新增的 6–9 被静默夹回 5 ——「选了新动画却播旧动画」就是这么来的。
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
    fun randomIsOutsideTheConcreteStyleRange() {
        // 「随机」是哨兵值：必须 >= STYLE_COUNT，否则会被当成一个具体样式抽到。
        assertTrue(
            "随机值必须落在具体样式范围之外",
            ScreenOffAnimationStyles.RANDOM >= ScreenOffAnimationStyles.STYLE_COUNT,
        )
        assertEquals(
            "最后一个具体样式应紧挨在 STYLE_COUNT 之前",
            ScreenOffAnimationStyles.STYLE_COUNT - 1,
            ScreenOffAnimationStyles.GLASS,
        )
    }
}
