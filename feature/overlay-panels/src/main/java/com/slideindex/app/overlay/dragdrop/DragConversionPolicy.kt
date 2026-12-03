package com.slideindex.app.overlay.dragdrop

/**
 * 「另一根手指轻点」在图片/文字之间切换时的方向规则。
 *
 * 抽成纯函数是为了能单测：方向只由当前 `ClipData` 的 mime 决定，文件/音视频不参与；
 * 同时带图和文字时以图为准（用户看到的是图，先转文字）。
 */
object DragConversionPolicy {
    const val CONVERT_TO_TEXT = "convert_to_text"
    const val CONVERT_TO_IMAGE = "convert_to_image"

    /** 当前内容该往哪个方向转；null = 不可转换。 */
    fun targetFor(hasImage: Boolean, hasText: Boolean): String? = when {
        hasImage -> CONVERT_TO_TEXT
        hasText -> CONVERT_TO_IMAGE
        else -> null
    }

    /** 这一格是不是图文转换项（松手命中它时会走另一套「直接转/分享」动作）。 */
    fun isConversionTarget(id: String?): Boolean =
        id == CONVERT_TO_TEXT || id == CONVERT_TO_IMAGE
}
