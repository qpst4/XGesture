package com.slideindex.app.eta.data.repository

import com.slideindex.app.eta.agent.model.provider.AgentModelClient
import com.slideindex.app.eta.data.datastore.SettingsDataStore
import com.slideindex.app.eta.data.model.AnthropicProviderSetting
import com.slideindex.app.eta.data.model.ApiProtocol
import com.slideindex.app.eta.data.model.GeminiEndpointMode
import com.slideindex.app.eta.data.model.GeminiProviderSetting
import com.slideindex.app.eta.data.model.Model
import com.slideindex.app.eta.data.model.ModelReasoningCapabilities
import com.slideindex.app.eta.data.model.ProviderAuthModes
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.model.ProviderSourceTypes
import com.slideindex.app.eta.data.model.ReasoningEffort
import com.slideindex.app.eta.data.model.enabledModel
import com.slideindex.app.eta.data.model.runtimeProviderType
import com.slideindex.app.eta.data.model.selectedOrFirstModel
import com.slideindex.app.eta.data.provider.GeminiModelCapabilities
import com.slideindex.app.eta.data.provider.ProviderConnectionProfile
import com.slideindex.app.eta.data.provider.ProviderSourceRegistry
import com.slideindex.app.eta.data.provider.ReasoningCapabilityResolver
import com.slideindex.app.eta.data.provider.effectiveBaseUrlFor
import com.slideindex.app.eta.data.provider.effectiveProtocolFor
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal object RuntimeConfigRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun selectedProviderIdFlow() = SettingsDataStore.selectedProviderIdFlow()

    fun selectedModelIdFlow() = SettingsDataStore.selectedModelIdFlow()

    fun cachedSelectedProviderId(): String? = SettingsDataStore.cachedSettingsOrNull()?.selectedProviderId

    fun cachedSelectedModelId(): String? = SettingsDataStore.cachedSettingsOrNull()?.selectedModelId

    fun moduleSelectionFlow(moduleKey: String) =
        SettingsDataStore.moduleSelectionFlow(moduleKey)

    suspend fun moduleSelection(moduleKey: String) =
        SettingsDataStore.moduleSelection(moduleKey)

    suspend fun setModuleSelection(moduleKey: String, providerId: String, modelId: String) {
        ProviderRepository.ensureBuiltInsMerged()
        val provider = ProviderRepository.providerById(providerId)
            ?.takeIf { it.isEnabled } ?: return
        val model = provider.models.firstOrNull { it.id == modelId && it.isEnabled } ?: return
        SettingsDataStore.setModuleSelection(moduleKey, provider.id, model.id)
    }

    suspend fun clearModuleSelection(moduleKey: String) {
        SettingsDataStore.clearModuleSelection(moduleKey)
    }

    suspend fun selectedProvider(): ProviderSetting? {
        val settings = ProviderRepository.repairSelection()
        return settings.selectedProviderId?.let { ProviderRepository.providerById(it) }
    }

    suspend fun setSelectedProviderId(id: String?) {
        val settings = SettingsDataStore.settings()
        val provider = id?.let { ProviderRepository.providerById(it) }
            ?.takeIf { it.isEnabled }
        val activeModel = provider
            ?.takeIf { it.id == settings.selectedProviderId }
            ?.models
            ?.firstOrNull { it.id == settings.selectedModelId && it.isEnabled }
        val rememberedModelId = provider?.let {
            SettingsDataStore.selectedModelIdForProvider(it.id)
        }
        val model = activeModel ?: provider?.selectedOrFirstModel(rememberedModelId)
        SettingsDataStore.setSelection(
            providerId = provider?.id,
            modelId = model?.id,
        )
        ProviderRepository.repairSelection()
    }

    suspend fun setSelectedModelId(id: String?) {
        val provider = id?.let { ProviderRepository.providerByModelId(it) }
            ?.takeIf { it.isEnabled }
        val model = provider?.models?.firstOrNull { it.id == id && it.isEnabled }
        SettingsDataStore.setSelection(
            providerId = provider?.id,
            modelId = model?.id,
        )
        ProviderRepository.repairSelection()
    }

    suspend fun currentRuntimeConfig(): AgentModelClient.ModelConfig? {
        ProviderRepository.ensureBuiltInsMerged()
        val settings = ProviderRepository.repairSelection()
        val provider = settings.selectedProviderId?.let { ProviderRepository.providerById(it) } ?: return null
        val model = provider.selectedOrFirstModel(settings.selectedModelId) ?: return null
        return buildRuntimeConfig(provider, model)
    }

    /** 会话绑定的模型仍可用时使用它，否则回落到默认模型。 */
    suspend fun runtimeConfigFor(modelId: String?): AgentModelClient.ModelConfig? {
        ProviderRepository.ensureBuiltInsMerged()
        ProviderRepository.allProviders().enabledModel(modelId)?.let { (provider, model) ->
            return buildRuntimeConfig(provider, model)
        }
        return currentRuntimeConfig()
    }

    suspend fun oauthRuntimeConfigFor(
        providerId: String,
        authMode: String,
        modelName: String,
    ): AgentModelClient.ModelConfig? {
        if (!ProviderAuthModes.isOAuth(authMode)) return null
        val provider = ProviderRepository.providerById(providerId)
            ?.takeIf { it.isEnabled && it.authMode == authMode } ?: return null
        val model = provider.models.firstOrNull { it.isEnabled && it.modelId == modelName } ?: return null
        return buildRuntimeConfig(provider, model)
    }

    /**
     * Eta 会把运行时配置同步到独立进程的 RemotePreferences；本应用没有该跨进程消费者，
     * 保留同名入口并返回 false，表示没有远端副本需要写入。
     */
    suspend fun syncToRemotePreferences(service: Any? = null): Boolean = false

    suspend fun ensureDefaults(service: Any? = null) {
        ProviderRepository.ensureBuiltInsMerged()
        ProviderRepository.repairSelection()
    }

    fun runtimeConfigJson(config: AgentModelClient.ModelConfig): String =
        json.encodeToString(if (config.authMode == ProviderAuthModes.API_KEY) config else config.copy(apiKey = ""))

    fun buildRuntimeConfig(provider: ProviderSetting, model: Model): AgentModelClient.ModelConfig {
        val systemPrompt = provider.systemPrompt.orEmpty().trim()
        val effectiveProtocol = provider.effectiveProtocolFor(model)
        val effectiveBaseUrl = provider.effectiveBaseUrlFor(model)
        val sourceType = resolveSourceType(provider, effectiveProtocol, effectiveBaseUrl)
        val reasoningCapabilities = reasoningCapabilities(provider, model)
        return AgentModelClient.ModelConfig(
            providerId = provider.id,
            providerName = provider.name,
            providerType = effectiveProtocol.runtimeProviderType,
            providerSourceType = sourceType,
            baseUrl = effectiveBaseUrl,
            apiKey = provider.apiKey.trim().takeIf { provider.authMode == ProviderAuthModes.API_KEY }.orEmpty(),
            authMode = provider.authMode,
            model = model.modelId.trim(),
            modelDisplayName = model.displayName.trim(),
            contextWindow = model.effectiveContextWindow,
            maxOutputTokens = model.effectiveMaxOutputTokens,
            supportsImageInput = !model.isKnownTextOnly,
            supportsTemperature = model.supportsTemperature,
            reasoningReplayField = model.normalizedReasoningField,
            autoCompactionEnabled = false,
            subagentTools = false,
            systemPrompt = systemPrompt,
            anthropicVersion = (provider as? AnthropicProviderSetting)?.anthropicVersion
                ?: AnthropicProviderSetting.DEFAULT_ANTHROPIC_VERSION,
            openAiEndpointMode = if (effectiveProtocol.isOpenAi) effectiveProtocol.openAiEndpointMode else "",
            geminiEndpointMode = if (effectiveProtocol.isGemini) {
                effectiveProtocol.geminiEndpointMode
            } else {
                GeminiEndpointMode.AI_STUDIO
            },
            vertexProject = (provider as? GeminiProviderSetting)?.vertexProject?.trim().orEmpty(),
            vertexLocation = (provider as? GeminiProviderSetting)?.vertexLocation?.trim()
                ?.ifBlank { GeminiProviderSetting.DEFAULT_VERTEX_LOCATION }
                ?: GeminiProviderSetting.DEFAULT_VERTEX_LOCATION,
            hostedWebSearchEnabled = provider.hostedWebSearchEnabled && effectiveProtocol.supportsHostedWebSearch,
            thinkingEnabled = reasoningCapabilities != null,
            reasoningEffort = reasoningCapabilities?.let { ReasoningEffort.DEFAULT } ?: ReasoningEffort.OFF,
            reasoningCapabilities = reasoningCapabilities,
            customHeaders = provider.customHeaders + model.customHeaders,
            customBody = provider.customBody + model.customBody,
        )
    }

    fun reasoningCapabilities(provider: ProviderSetting, model: Model): ModelReasoningCapabilities? {
        val effectiveProtocol = provider.effectiveProtocolFor(model)
        if (effectiveProtocol.isGemini) {
            if (effectiveProtocol == ApiProtocol.GEMINI_GENERATE_CONTENT) {
                return GeminiModelCapabilities.resolveGenerateContentReasoning(model)
            }
            return GeminiModelCapabilities.resolveReasoning(model)
        }
        val effectiveBaseUrl = provider.effectiveBaseUrlFor(model)
        val sourceType = resolveSourceType(provider, effectiveProtocol, effectiveBaseUrl)
        val inferOpenAiCatalog = sourceType == ProviderSourceTypes.CUSTOM &&
            effectiveProtocol == ApiProtocol.OPENAI_RESPONSES
        return ReasoningCapabilityResolver.resolve(
            sourceType = if (inferOpenAiCatalog) ProviderSourceTypes.OPENAI else sourceType,
            model = model,
            inferExactCatalogModel = inferOpenAiCatalog,
        )
    }

    private fun resolveSourceType(
        provider: ProviderSetting,
        effectiveProtocol: ApiProtocol,
        effectiveBaseUrl: String,
    ): String = ProviderConnectionProfile.forAuthMode(provider.authMode)?.sourceType
        ?: ProviderSourceRegistry.resolve(
            providerId = provider.id,
            sourceType = provider.sourceType.takeUnless {
                effectiveProtocol.runtimeProviderType != provider.runtimeProviderType
            },
            baseUrl = effectiveBaseUrl,
            providerType = effectiveProtocol.runtimeProviderType,
        )
}
