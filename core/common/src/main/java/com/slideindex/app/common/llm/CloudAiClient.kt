package com.slideindex.app.common.llm

/**
 * 云端 OCR / 翻译到宿主 AI 模型协议层的桥接。
 *
 * 本接口只描述“发一段系统提示词和用户输入，拿回文本”这一最小能力；
 * 具体使用哪个 Provider、哪个 Model、哪种协议以及模块提示词，
 * 都由宿主应用解析，core 模块不直接接触 Eta 的 Provider 数据。
 */
enum class CloudAiPurpose {
    OCR,
    TRANSLATION,
}

data class CloudAiRequest(
    val purpose: CloudAiPurpose,
    val systemPrompt: String,
    val userText: String,
    val imageDataUrl: String? = null,
)

sealed interface CloudAiResponse {
    data class Success(val text: String) : CloudAiResponse

    data class Failure(
        val code: String,
        val message: String,
    ) : CloudAiResponse
}

interface CloudAiClient {
    /** 当前模块是否已经绑定到可用模型与凭据。 */
    suspend fun isConfigured(purpose: CloudAiPurpose): Boolean

    /** 模块级提示词；null 表示使用该模块内置默认提示词。 */
    suspend fun systemPrompt(purpose: CloudAiPurpose): String?

    suspend fun complete(request: CloudAiRequest): CloudAiResponse
}
