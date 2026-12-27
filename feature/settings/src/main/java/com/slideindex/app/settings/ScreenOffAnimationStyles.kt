package com.slideindex.app.settings

/**
 * 锁屏过渡动画样式的**唯一**取值表。
 *
 * 为什么要有这个对象：样式写入（[EdgeSettingsMutator.setScreenOffAnimationStyle]）和读取
 * （[SettingsSnapshotReader]）各夹过一次范围，之前两处都写死 `coerceIn(0, 5)`——那是只有
 * 6 种样式时的上限。后来加了马赛克/火焰/玻璃/随机（6–9），选它们会被静默夹回 5，
 * 表现为"选了新动画但播的还是旧动画"，而且退出设置页再进会跳回旧值。
 *
 * 存储值是一条历史契约，**已存在的值不要挪**：
 * - 0–5：最初的六种样式；
 * - 6–8：马赛克/火焰/玻璃；
 * - 9：「随机」哨兵值（旧版本已落盘，不能被新样式占用）；
 * - 10：烟花（新增样式接在后面，避免把旧的随机值误读成烟花）。
 *
 * 设置页的下拉顺序由 [pickerOrder] 单独给出：具体样式在前、随机最后。
 * 随机抽取只遍历 [concreteStyles]，不会抽到 [RANDOM] 本身。
 * [STYLE_COUNT] 是具体样式的**数量**，不是最大 id；以后新增样式继续追加新值。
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

    /** 「随机」哨兵值：旧版本已经把它存为 9，必须保持不动。 */
    const val RANDOM = 9

    /** 烟花：新增具体样式，追加在随机值之后，不能改用旧哨兵值 9。 */
    const val FIREWORKS = 10

    /** 具体样式个数（[concreteStyles] 的长度）；[RANDOM] 不参与抽取。 */
    const val STYLE_COUNT = 10

    /** 允许持久化的最大取值（含 [RANDOM]）。 */
    const val MAX_PERSISTED = FIREWORKS

    /** 所有具体样式的存储值；随机抽取只从这些值里取。 */
    val concreteStyles: List<Int> = listOf(
        RADIAL,
        SCAN_DOWN,
        CURTAIN,
        BLINDS,
        CIRCLE_SHRINK,
        POWER_BUTTON_REVEAL,
        MOSAIC,
        FIRE,
        GLASS,
        FIREWORKS,
    )

    /** 设置页下拉顺序：具体样式在前，「随机」最后。 */
    val pickerOrder: List<Int> = concreteStyles + RANDOM

    /** 读写设置时的统一夹取：越界值落到 0..[MAX_PERSISTED]。 */
    fun coercePersisted(style: Int): Int = style.coerceIn(0, MAX_PERSISTED)
}
