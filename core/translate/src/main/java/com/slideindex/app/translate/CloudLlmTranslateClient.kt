package com.slideindex.app.translate

import android.util.Log
import com.slideindex.app.common.llm.CloudAiClient
import com.slideindex.app.common.llm.CloudAiPurpose
import com.slideindex.app.common.llm.CloudAiRequest
import com.slideindex.app.common.llm.CloudAiResponse
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class CloudLlmTranslateClient @Inject constructor(
    private val cloudAiClient: CloudAiClient,
) {
    suspend fun translate(text: String, targetLang: String): TranslateResult = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext TranslateResult.Failure("empty_text")

        val targetLabel = TranslateLanguageCatalog.displayName(targetLang)
        val targetPhrase = "$targetLabel (BCP-47: $targetLang)"
        // 自定义提示词整段交给用户：只把 {lang} 换成目标语言，不额外注入任何东西。
        // 用户没写占位符就代表语言由提示词自己决定。
        val customPrompt = cloudAiClient.systemPrompt(CloudAiPurpose.TRANSLATION).orEmpty().trim()
        val useCustomPrompt = customPrompt.isNotEmpty()
        val systemPrompt = if (useCustomPrompt) {
            customPrompt.replace(
                TranslatePromptDefaults.LANG_PLACEHOLDER,
                targetPhrase,
                ignoreCase = true,
            )
        } else {
            "You are a professional translator. Translate the user message into $targetPhrase. " +
                "Preserve line breaks where reasonable. Output only the translation " +
                "with no explanations, notes, or markdown code fences."
        }
        return@withContext when (
            val response = cloudAiClient.complete(
                CloudAiRequest(
                    purpose = CloudAiPurpose.TRANSLATION,
                    systemPrompt = systemPrompt,
                    userText = trimmed,
                ),
            )
        ) {
            is CloudAiResponse.Success -> {
                val content = sanitizeTranslationOutput(response.text)
                if (content.isBlank()) {
                    TranslateResult.Failure("cloud_empty")
                } else {
                    TranslateResult.Success(translatedText = content)
                }
            }
            is CloudAiResponse.Failure -> {
                Log.w(TAG, "cloud translate failed: ${response.code} ${response.message}")
                val code = if (response.code == "model_not_configured") {
                    "api_key_not_configured"
                } else {
                    response.message.ifBlank { "cloud_empty" }
                }
                TranslateResult.Failure(code)
            }
        }
    }

    private fun sanitizeTranslationOutput(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val end = text.lastIndexOf("```")
            if (end > 3) {
                text = text.substring(3, end).trim()
                val firstLineBreak = text.indexOf('\n')
                if (firstLineBreak > 0 && text.substring(0, firstLineBreak).all { it.isLetter() || it == '-' }) {
                    text = text.substring(firstLineBreak + 1).trim()
                }
            }
        }
        return text.trim()
    }

    private companion object {
        const val TAG = "CloudLlmTranslate"
    }
}
