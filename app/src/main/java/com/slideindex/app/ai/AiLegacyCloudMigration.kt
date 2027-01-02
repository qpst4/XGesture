package com.slideindex.app.ai

import android.content.Context
import com.slideindex.app.R
import com.slideindex.app.eta.data.model.ApiProtocol
import com.slideindex.app.eta.data.model.CustomProviderSetting
import com.slideindex.app.eta.data.model.Model
import com.slideindex.app.eta.data.model.ModelSource
import com.slideindex.app.eta.data.model.OpenAiEndpointMode
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.model.configuredProtocol
import com.slideindex.app.eta.data.model.withApiKey
import com.slideindex.app.eta.data.model.withEnabled
import com.slideindex.app.eta.data.provider.BuiltinProviders
import com.slideindex.app.eta.data.repository.ModelRepository
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.ocr.vlm.VlmFormulaOcrEngine
import com.slideindex.app.ocr.vlm.VlmOcrConfigManager
import com.slideindex.app.ocr.vlm.VlmProvider

/**
 * 一次性导入旧 `vlm_ocr_config`。
 *
 * 旧云端 OCR / 翻译都走 OpenAI Chat Completions。为了保持旧配置迁移后立即可用：
 * - 只有协议和官方地址都一致的内置提供商（DashScope、SiliconFlow）才直接复用；
 * - 其他厂商、改过 Base URL 的配置转为 OpenAI 兼容的自定义提供商；
 * - 同地址已有不同 Key 时绝不覆盖，改为新建一个独立的旧配置提供商。
 *
 * 提示词属于功能模块，不写进 Provider 的系统提示词。
 */
internal object AiLegacyCloudMigration {
    private val officialChatBuiltIns = mapOf(
        VlmProvider.DASHSCOPE.id to BuiltinProviders.BAILIAN_ID,
        VlmProvider.SILICONFLOW.id to BuiltinProviders.SILICONFLOW_ID,
    )

    suspend fun migrateIfNeeded(context: Context) {
        if (AiServiceStore.isLegacyCloudAiMigrated(context)) return
        RuntimeConfigRepository.ensureDefaults()
        val legacy = VlmOcrConfigManager(context)

        migratePrompts(context, legacy)

        if (legacy.isProviderConfigured(legacy.activeProvider)) {
            val provider = resolveLegacyProvider(context, legacy, legacy.activeProvider)
            val modelId = ensureModel(
                providerId = provider.id,
                modelName = legacy.getModel(legacy.activeProvider),
                requiresVision = true,
            )
            RuntimeConfigRepository.setModuleSelection(
                moduleKey = AiModule.CLOUD_OCR.key,
                providerId = provider.id,
                modelId = modelId,
            )
        }

        if (legacy.isProviderConfigured(legacy.translateActiveProvider)) {
            val provider = resolveLegacyProvider(context, legacy, legacy.translateActiveProvider)
            val modelId = ensureModel(
                providerId = provider.id,
                modelName = legacy.getTranslateModel(legacy.translateActiveProvider),
                requiresVision = false,
            )
            RuntimeConfigRepository.setModuleSelection(
                moduleKey = AiModule.CLOUD_TRANSLATION.key,
                providerId = provider.id,
                modelId = modelId,
            )
        }

        AiServiceStore.markLegacyCloudAiMigrated(context)
    }

    private fun migratePrompts(context: Context, legacy: VlmOcrConfigManager) {
        val defaultOcrPrompt = VlmFormulaOcrEngine.defaultSystemPrompt(context).trim()
        val ocrPrompt = legacy.getEffectivePrompt(legacy.activeProvider).trim()
        if (ocrPrompt.isNotEmpty() && ocrPrompt != defaultOcrPrompt) {
            AiServiceStore.saveCloudOcrPrompt(context, ocrPrompt)
        }
        val translatePrompt = legacy
            .getEffectiveTranslatePrompt(legacy.translateActiveProvider)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (translatePrompt != null) {
            AiServiceStore.saveCloudTranslatePromptDraft(context, translatePrompt)
            AiServiceStore.saveCloudTranslatePromptEnabled(context, true)
        }
    }

    private suspend fun resolveLegacyProvider(
        context: Context,
        legacy: VlmOcrConfigManager,
        legacyProvider: VlmProvider,
    ): ProviderSetting {
        val baseUrl = normalizeBaseUrl(legacy.getBaseUrl(legacyProvider))
        val apiKey = legacy.getApiKey(legacyProvider).trim()
        val providers = ProviderRepository.allProviders()

        val builtinId = officialChatBuiltIns[legacyProvider.id]
        if (builtinId != null) {
            val builtin = providers.firstOrNull { it.id == builtinId }
            if (builtin != null &&
                builtin.configuredProtocol == ApiProtocol.OPENAI_CHAT_COMPLETIONS &&
                normalizeBaseUrl(builtin.baseUrl) == baseUrl &&
                baseUrl == normalizeBaseUrl(legacyProvider.defaultBaseUrl) &&
                (builtin.apiKey.isBlank() || builtin.apiKey == apiKey)
            ) {
                if (builtin.apiKey.isBlank()) {
                    ProviderRepository.updateProvider(builtin.withApiKey(apiKey))
                }
                return enabledProvider(ProviderRepository.providerById(builtin.id) ?: builtin)
            }
        }

        val exact = providers.firstOrNull {
            it.configuredProtocol == ApiProtocol.OPENAI_CHAT_COMPLETIONS &&
                normalizeBaseUrl(it.baseUrl) == baseUrl &&
                it.apiKey == apiKey
        }
        if (exact != null) return enabledProvider(exact)

        val blankApiKey = providers.firstOrNull {
            !it.isBuiltIn &&
                it.configuredProtocol == ApiProtocol.OPENAI_CHAT_COMPLETIONS &&
                normalizeBaseUrl(it.baseUrl) == baseUrl &&
                it.apiKey.isBlank()
        }
        if (blankApiKey != null) {
            ProviderRepository.updateProvider(blankApiKey.withApiKey(apiKey))
            return enabledProvider(ProviderRepository.providerById(blankApiKey.id) ?: blankApiKey)
        }

        val displayName = legacyProvider.displayName(context)
        val created = ProviderRepository.addProvider(
            CustomProviderSetting(
                id = ProviderRepository.newId(),
                name = uniqueProviderName(context, displayName),
                baseUrl = baseUrl,
                sourceType = com.slideindex.app.eta.data.model.ProviderSourceTypes.CUSTOM,
                apiKey = apiKey,
                endpointMode = OpenAiEndpointMode.CHAT_COMPLETIONS,
                models = emptyList(),
            ),
        )
        return created
    }

    private suspend fun enabledProvider(provider: ProviderSetting): ProviderSetting {
        if (provider.isEnabled) return provider
        ProviderRepository.updateProvider(provider.withEnabled(true))
        return ProviderRepository.providerById(provider.id) ?: provider.withEnabled(true)
    }

    private suspend fun uniqueProviderName(context: Context, displayName: String): String {
        val existing = ProviderRepository.allProviders().mapTo(mutableSetOf()) { it.name }
        val baseName = context.getString(R.string.ai_legacy_provider_name, displayName)
        if (baseName !in existing) return baseName
        var index = 2
        while (true) {
            val candidate = "$baseName $index"
            if (candidate !in existing) return candidate
            index++
        }
    }

    private suspend fun ensureModel(
        providerId: String,
        modelName: String,
        requiresVision: Boolean,
    ): String {
        val provider = requireNotNull(ProviderRepository.providerById(providerId))
        val wantedModelId = modelName.trim()
        val existing = provider.models.firstOrNull {
            it.modelId.equals(wantedModelId, ignoreCase = true)
        }
        if (existing != null) {
            if (!existing.isEnabled || (requiresVision && !existing.supportsVision)) {
                ProviderRepository.replaceModels(
                    providerId,
                    provider.models.map { model ->
                        if (model.id != existing.id) {
                            model
                        } else {
                            model.copy(
                                isEnabled = true,
                                attachment = if (requiresVision) true else model.attachment,
                                inputModalities = if (requiresVision) {
                                    (model.inputModalities + Model.IMAGE_MODALITY).distinct()
                                } else {
                                    model.inputModalities
                                },
                            )
                        }
                    },
                )
            }
            return existing.id
        }
        val model = Model(
            id = ModelRepository.newId(),
            modelId = wantedModelId,
            displayName = wantedModelId,
            isEnabled = true,
            sortOrder = (provider.models.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            inputModalities = if (requiresVision) {
                listOf(Model.TEXT_MODALITY, Model.IMAGE_MODALITY)
            } else {
                listOf(Model.TEXT_MODALITY)
            },
            attachment = if (requiresVision) true else null,
            source = ModelSource.MANUAL,
        )
        ProviderRepository.replaceModels(providerId, provider.models + model)
        return model.id
    }

    private fun normalizeBaseUrl(value: String): String =
        value.trim().trimEnd('/').lowercase()
}
