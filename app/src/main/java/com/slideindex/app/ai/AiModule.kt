package com.slideindex.app.ai

/**
 * 可以使用模型提供商的功能模块。
 *
 * [key] 是持久化键，只增不改；[requiresVision] 的模块在解析和选择器里都要求
 * 模型允许图片输入。云端 OCR 的提示词、测试与请求都通过同一模块键解析。
 */
enum class AiModule(
    val key: String,
    val requiresVision: Boolean = false,
) {
    RECOGNITION("recognition"),
    INJECT_TEXT("inject_text"),
    CLOUD_TRANSLATION("cloud_translation"),
    CLOUD_OCR("cloud_ocr", requiresVision = true),
    ;

    companion object {
        fun fromKey(key: String?): AiModule? = entries.firstOrNull { it.key == key }
    }
}
