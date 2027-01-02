package com.slideindex.app.ai

import android.content.Context
import com.slideindex.app.common.llm.CloudAiClient
import com.slideindex.app.common.llm.CloudAiPurpose
import com.slideindex.app.common.llm.CloudAiRequest
import com.slideindex.app.common.llm.CloudAiResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 把 core 模块的云端 OCR / 翻译请求转交给 Eta 的 Provider 协议层。
 * 模块选择、凭据、6 种协议、OAuth、Magpie 都由 [AiModelGateway] 统一解析。
 */
@Singleton
class AiGatewayCloudClient @Inject constructor(
    @ApplicationContext private val context: Context,
) : CloudAiClient {
    override suspend fun isConfigured(purpose: CloudAiPurpose): Boolean =
        AiModelGateway.resolveModule(purpose.toModule()).isReady

    override suspend fun systemPrompt(purpose: CloudAiPurpose): String? = when (purpose) {
        CloudAiPurpose.OCR -> AiServiceStore.loadCloudOcrPrompt(context).takeIf { it.isNotBlank() }
        CloudAiPurpose.TRANSLATION -> if (AiServiceStore.isCloudTranslatePromptEnabled(context)) {
            AiServiceStore.loadCloudTranslatePromptDraft(context).takeIf { it.isNotBlank() }
        } else {
            null
        }
    }

    override suspend fun complete(request: CloudAiRequest): CloudAiResponse {
        val module = request.purpose.toModule()
        val resolution = AiModelGateway.resolveModule(module)
        if (!resolution.isReady) {
            return CloudAiResponse.Failure(
                code = MODEL_NOT_CONFIGURED,
                message = AiModelGateway.unavailableMessage(resolution),
            )
        }
        return when (
            val result = AiModelGateway.completeForModule(
                module = module,
                systemPrompt = request.systemPrompt,
                userText = request.userText,
                imageDataUrl = request.imageDataUrl,
            )
        ) {
            is AiServiceResult.Success -> CloudAiResponse.Success(result.value)
            is AiServiceResult.Failure -> CloudAiResponse.Failure(
                code = CLOUD_REQUEST_FAILED,
                message = result.message,
            )
        }
    }

    private fun CloudAiPurpose.toModule(): AiModule = when (this) {
        CloudAiPurpose.OCR -> AiModule.CLOUD_OCR
        CloudAiPurpose.TRANSLATION -> AiModule.CLOUD_TRANSLATION
    }

    companion object {
        const val MODEL_NOT_CONFIGURED = "model_not_configured"
        const val CLOUD_REQUEST_FAILED = "cloud_request_failed"
    }
}
