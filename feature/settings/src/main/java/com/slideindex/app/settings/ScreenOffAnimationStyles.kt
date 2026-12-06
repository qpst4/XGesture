package com.slideindex.app.settings

/**
 * 锁屏过渡动画样式的**唯一**取值表（索引与设置里的下拉顺序一一对应）。
 *
 * 为什么要有这个对象：样式写入（[EdgeSettingsMutator.setScreenOffAnimationStyle]）和读取
 * （[SettingsSnapshotReader]）各夹过一次范围，之前两处都写死 `coerceIn(0, 5)`——那是只有
 * 6 种样式时的上限。后来加了马赛克/火焰/玻璃/随机（6–9），选它们会被静默夹回 5，
 * 表现为"选了新动画但播的还是旧动画"，而且退出设置页再进会跳回旧值。
 *
 * ⚠️ 以后再加样式：只改这里的 [STYLE_COUNT] / [RANDOM]，写入与读取自动跟上；
 * `:app` 的 `LockScreenTransitionOverlay` 直接引用本对象的常量，不再自己写数字。
 */
object ScreenOffAnimationStyles {

    /** 0–5 是历史样式，已经存进用户设置，**永远不要改这些值**。 */
    const val RADIAL = 0
    const val SCAN_DOWN = 1
    const val CURTAIN = 2
    const val BLINDS = 3
    const val CIRCLE_SHRINK = 4
    const val POWER_BUTTON_REVEAL = 5

    /** 扩展样式从 6 开始往后排。 */
    const val MOSAIC = 6
    const val FIRE = 7
    const val GLASS = 8

    /** 「随机」哨兵值：每次锁屏从 0..[STYLE_COUNT]-1 里抽一个。 */
    const val RANDOM = 9

    /** 具体样式个数（0..8）；[RANDOM] 不参与抽取。 */
    const val STYLE_COUNT = RANDOM

    /** 允许持久化的最大取值（含 [RANDOM]）。 */
    const val MAX_PERSISTED = RANDOM

    /** 读写设置时的统一夹取：越界值落到 0..[MAX_PERSISTED]。 */
    fun coercePersisted(style: Int): Int = style.coerceIn(0, MAX_PERSISTED)
}
