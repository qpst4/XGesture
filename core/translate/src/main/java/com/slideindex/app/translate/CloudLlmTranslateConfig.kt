package com.slideindex.app.translate

fun interface CloudLlmTranslateConfig {
    fun current(): CloudLlmTranslateCredentials
}

data class CloudLlmTranslateCredentials(
    val apiKey: String,
    val baseUrl: String,
    val model: String,
    /** 用户自定义的翻译提示词；null 表示用内置默认。 */
    val customPrompt: String? = null,
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank()
}
