// i18n-ignore-file: Eta 移植层；中文仅为无 Context 兜底、协议/模型匹配常量或内置数据，界面文案走字符串资源
package com.slideindex.app.eta.agent.model.provider

import com.slideindex.app.eta.data.model.GeminiEndpointMode
import com.slideindex.app.eta.data.model.ProviderTypes
import com.slideindex.app.eta.data.model.OpenAiEndpointMode
import com.slideindex.app.eta.data.provider.ProviderConnectionProfile
import com.slideindex.app.eta.agent.model.provider.anthropic.AnthropicMessagesProvider
import com.slideindex.app.eta.agent.model.provider.gemini.GeminiGenerateContentProvider
import com.slideindex.app.eta.agent.model.provider.gemini.GeminiInteractionsProvider
import com.slideindex.app.eta.agent.model.provider.gemini.VertexGenerateContentProvider
import com.slideindex.app.eta.agent.model.provider.openai.OpenAiChatCompletionsProvider
import com.slideindex.app.eta.agent.model.provider.openai.OpenAiResponsesProvider

internal object ProviderClientFactory {

    fun getClient(config: AgentModelClient.ModelConfig): AgentProviderClient {
        ProviderConnectionProfile.forAuthMode(config.authMode)?.let { profile ->
            return when (profile.endpointMode) {
                OpenAiEndpointMode.RESPONSES -> OpenAiResponsesProvider
                else -> OpenAiChatCompletionsProvider
            }
        }
        return when (config.providerType) {
            ProviderTypes.OPENAI_COMPATIBLE -> when (config.openAiEndpointMode) {
                OpenAiEndpointMode.RESPONSES -> OpenAiResponsesProvider
                else -> OpenAiChatCompletionsProvider
            }
            ProviderTypes.ANTHROPIC -> AnthropicMessagesProvider
            ProviderTypes.GEMINI -> when (GeminiEndpointMode.normalize(config.geminiEndpointMode)) {
                GeminiEndpointMode.VERTEX_AI -> VertexGenerateContentProvider
                GeminiEndpointMode.GENERATE_CONTENT -> GeminiGenerateContentProvider
                else -> GeminiInteractionsProvider
            }
            else -> error("不支持的 Provider 协议类型：${config.providerType}")
        }
    }
}
