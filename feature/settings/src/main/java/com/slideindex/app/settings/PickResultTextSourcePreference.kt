package com.slideindex.app.settings

/** 取词同时拿到无障碍文本和 OCR 文本时的取舍偏好。 */
enum class PickResultTextSourcePreference(val storageKey: String) {
    /** 保持原行为：延后 OCR 按原规则，已同时到位时取最长行更完整的来源。 */
    AUTO("auto"),
    ACCESSIBILITY_FIRST("accessibility_first"),
    OCR_FIRST("ocr_first"),
    ;

    companion object {
        fun fromStorageKey(key: String?): PickResultTextSourcePreference =
            entries.firstOrNull { it.storageKey == key } ?: AUTO
    }
}
