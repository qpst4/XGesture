package com.slideindex.app.settings

/**
 * 取词文本工具条「来源」芯片（无障碍 / OCR / 条码）的外观。
 *
 * 面板默认是胶囊底 + 选中态铺主色；[PLAIN] 去掉外层底板与填充，只保留文字和字重，
 * 给嫌那一行「椭圆模糊层 + 深色高亮块」太抢眼的用户。
 */
enum class PickResultSourceChipStyle(val storageKey: String) {
    PILL("pill"),
    PLAIN("plain"),
    ;

    companion object {
        fun fromStorageKey(key: String?): PickResultSourceChipStyle =
            entries.firstOrNull { it.storageKey == key } ?: PILL
    }
}
