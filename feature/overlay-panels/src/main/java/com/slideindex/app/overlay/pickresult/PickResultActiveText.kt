package com.slideindex.app.overlay.pickresult

/**
 * 取词面板「当前要操作的文本」三态计算（[PickResultTextMode]）。
 *
 * 为什么抽成纯函数：原先是 `PickResultInteractiveText` 组合体里的局部函数，闭包持有
 * `selectionStart/End` 与 `TextFieldValue`，**越界夹取写错也没法单测**。同一族的
 * `OverlaySelectionToolbar` 就因为在组合体里直接 `substring(selection.min, selection.max)`
 * 吃过 `IndexOutOfBoundsException`（2026-12 修，`a6f7298a8`），那之后它统一改成
 * 两端都 `coerceIn`；这里的两处夹取当时漏改，仍是单边夹取，`selectionStart > text.length`
 * 时会得到 `substring(5, 3)` 直接抛异常。现已对齐成两端 `coerceIn`。
 *
 * 参数刻意用 Int / String / Set：调用方负责把 Compose 状态摊平，函数本身不依赖 Android。
 */
fun pickResultActiveText(
    mode: PickResultTextMode,
    text: String,
    wordTokens: List<String>,
    selectedWordIndices: Set<Int>,
    selectionStart: Int,
    selectionEnd: Int,
    fieldText: String,
    fieldSelectionStart: Int,
    fieldSelectionEnd: Int,
    fieldSelectionCollapsed: Boolean,
): String = when (mode) {
    PickResultTextMode.WORD_TAP -> wordTapActiveText(text, wordTokens, selectedWordIndices)
    PickResultTextMode.SELECT ->
        if (selectionEnd > selectionStart) {
            // 两端都要夹：只夹 end 时，start 越界（IME 组合态会瞬时给出越界 selection）
            // 会得到 substring(5, 3) → StringIndexOutOfBoundsException，直接崩在取词面板里。
            text.substring(
                selectionStart.coerceIn(0, text.length),
                selectionEnd.coerceIn(0, text.length),
            )
        } else {
            text
        }
    PickResultTextMode.EDIT ->
        if (!fieldSelectionCollapsed) {
            fieldText.substring(
                fieldSelectionStart.coerceIn(0, fieldText.length),
                fieldSelectionEnd.coerceIn(0, fieldText.length),
            )
        } else {
            fieldText.ifBlank { text }
        }
}

/**
 * 点词模式：没选词 → 全文；全选 → 全文；否则按 token 顺序拼接。
 *
 * 选中的空白 token 原样保留（拼接后才不会把 "hello world" 变成 "helloworld"），
 * 非空白 token 逐个 trim；拼出来是空串就退回全文（例如越界索引取不到 token）。
 */
private fun wordTapActiveText(
    text: String,
    wordTokens: List<String>,
    selectedWordIndices: Set<Int>,
): String {
    if (selectedWordIndices.isEmpty()) return text
    if (wordTokens.isNotEmpty() && selectedWordIndices.size == wordTokens.size) return text
    return selectedWordIndices.sorted().joinToString(separator = "") { index ->
        val token = wordTokens.getOrElse(index) { "" }
        if (PickResultWordTokenizer.isWhitespaceToken(token)) token else token.trim()
    }.ifBlank { text }
}
