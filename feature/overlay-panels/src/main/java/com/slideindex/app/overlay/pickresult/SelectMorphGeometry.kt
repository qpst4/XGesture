package com.slideindex.app.overlay.pickresult

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.abs

internal const val PICK_TEXT_MORPH_MAX_TOKENS = 600

/**
 * 选择模式正文的 token 几何快照，供点词 ↔ 选择的共享过渡使用。
 *
 * 只在主线程读写；坐标是选择正文内容区（去掉 paddedModifier 的 4dp 内边距后）的 px，
 * 已扣除纵向滚动偏移，和点词 chipBounds 的坐标原点一致。
 */
internal class SelectMorphGeometry {
    private var layout: TextLayoutResult? = null
    private var tokenStarts: IntArray = IntArray(0)
    private var tokenEnds: IntArray = IntArray(0)

    var scrollY: Int = 0

    fun update(
        layout: TextLayoutResult,
        text: String,
        tokens: List<String>,
        scrollY: Int,
    ) {
        this.layout = layout
        this.scrollY = scrollY
        val starts = IntArray(tokens.size)
        val ends = IntArray(tokens.size)
        var cursor = 0
        for (index in tokens.indices) {
            starts[index] = cursor
            cursor += tokens[index].length
            ends[index] = cursor
        }
        if (cursor == text.length) {
            tokenStarts = starts
            tokenEnds = ends
        } else {
            tokenStarts = IntArray(0)
            tokenEnds = IntArray(0)
        }
    }

    fun tokenCenter(index: Int): Offset? {
        val textLayout = layout ?: return null
        if (index !in tokenStarts.indices) return null
        val start = tokenStarts[index]
        val end = tokenEnds[index]
        val textLength = textLayout.layoutInput.text.length
        if (start >= end || start >= textLength) return null
        val last = (end - 1).coerceAtMost(textLength - 1)
        val firstBox = runCatching { textLayout.getBoundingBox(start) }.getOrNull() ?: return null
        val lastBox = runCatching { textLayout.getBoundingBox(last) }.getOrNull() ?: return null
        // 跨行的 token 没有单一中心，直接放弃这一颗的共享位移。
        if (abs(firstBox.top - lastBox.top) > 1f) return null
        val left = minOf(firstBox.left, lastBox.left)
        val right = maxOf(firstBox.right, lastBox.right)
        val top = minOf(firstBox.top, lastBox.top)
        val bottom = maxOf(firstBox.bottom, lastBox.bottom)
        if (right <= left || bottom <= top) return null
        return Offset((left + right) / 2f, (top + bottom) / 2f - scrollY)
    }
}
