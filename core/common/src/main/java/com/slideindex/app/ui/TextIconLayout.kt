package com.slideindex.app.ui

import java.text.BreakIterator
import java.util.Locale

/** 文字图标最多支持的字符数（全 App 统一）。 */
const val SearchTextIconMaxGraphemes = 4

/**
 * 按 grapheme 截断文字图标，避免 emoji / 组合字符被 UTF-16 长度切坏。
 */
fun searchTextIconGraphemes(text: String, max: Int = SearchTextIconMaxGraphemes): List<String> {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || max <= 0) return emptyList()
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(trimmed)
    val result = ArrayList<String>(max)
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE && result.size < max) {
        val grapheme = trimmed.substring(start, end)
        if (grapheme.isNotBlank()) result += grapheme
        start = end
        end = iterator.next()
    }
    return result
}

/**
 * 文字图标的排版规范（全 App 统一）：
 *
 * - 最多 [MAX_GRAPHEMES] 个字（按 grapheme 截断，不切坏 emoji / 组合字符）；
 * - 1 字：最大，单行；
 * - 2 字：次之，单行；
 * - 3–4 字：自动两行（2+1 / 2+2）。
 *
 * 字号是相对图标边长的比例；Compose（`SearchTextIcon`）与 Canvas / Bitmap 渲染共用这一份。
 */
object TextIconLayout {
    const val MAX_GRAPHEMES = SearchTextIconMaxGraphemes

    data class Spec(
        val lines: List<String>,
        /** 字号 / 图标边长。 */
        val fontSizeFraction: Float,
    )

    fun spec(text: String): Spec? {
        val graphemes = searchTextIconGraphemes(text)
        if (graphemes.isEmpty()) return null
        return when (graphemes.size) {
            1 -> Spec(listOf(graphemes[0]), 0.62f)
            2 -> Spec(listOf(graphemes.joinToString("")), 0.46f)
            else -> Spec(
                lines = graphemes.chunked(2).map { it.joinToString("") },
                fontSizeFraction = 0.34f,
            )
        }
    }

    /** 行高系数（相对字号）。 */
    const val LINE_HEIGHT_FRACTION = 1.06f
}
