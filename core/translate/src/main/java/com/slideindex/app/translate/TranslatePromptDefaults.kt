package com.slideindex.app.translate

/**
 * 云端翻译提示词的内置模板。
 *
 * 提示词整段由用户掌握：`{lang}` 只是可选的占位符，发送前替换成当前目标语言
 * （如 `Spanish (BCP-47: es)`）。没写占位符就不注入任何东西，语言由提示词自己决定。
 */
object TranslatePromptDefaults {
    const val LANG_PLACEHOLDER: String = "{lang}"

    const val TEMPLATE: String =
        "You are a professional translator. Translate the user message into " +
            "$LANG_PLACEHOLDER while preserving the original tone and terminology. " +
            "Preserve line breaks where reasonable. Output only the translation " +
            "with no explanations, notes, or markdown code fences."
}
