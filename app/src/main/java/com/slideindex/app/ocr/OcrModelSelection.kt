package com.slideindex.app.ocr

/** 表示“云端 OCR”在统一 OCR 模型选择字段中的占位值。 */
internal object OcrModelSelection {
    const val CLOUD_MODEL_ID = "vlm-formula-qwen"

    fun isCloud(modelId: String?): Boolean = modelId == CLOUD_MODEL_ID
}
