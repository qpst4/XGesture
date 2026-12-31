package com.slideindex.app.ai

import android.content.Context
import com.slideindex.app.eta.data.model.AnthropicProviderSetting
import com.slideindex.app.eta.data.model.ApiProtocol
import com.slideindex.app.eta.data.model.CustomProviderSetting
import com.slideindex.app.eta.data.model.GeminiProviderSetting
import com.slideindex.app.eta.data.model.Model
import com.slideindex.app.eta.data.model.ModelSource
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.model.withModels
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.eta.ui.screens.providers.buildUpdatedProvider
import java.util.UUID

/**
 * 把旧版 `ai_service_prefs` 里保存的连接与模型迁移到 Eta 的 Provider/Model 数据库。
 * 迁移完成后旧界面不再读取这些连接字段，但旧数据保留用于回滚。
 */
internal object AiProviderMigration {
    private val builtinMap = mapOf(
        "openai" to "builtin-openai",
        "anthropic" to "builtin-anthropic",
        "gemini" to "builtin-gemini",
        "zhipu" to "builtin-zhipu",
        "siliconflow" to "builtin-siliconflow",
        "deepseek" to "builtin-deepseek",
        "dashscope" to "builtin-dashscope",
        "volcengine" to "builtin-volcengine",
        "moonshot" to "builtin-kimi",
        "openrouter" to "builtin-openrouter",
        "xai" to "builtin-xai",
    )

    suspend fun migrateIfNeeded(context: Context) {
        if (AiServiceStore.isEtaProviderMigrated(context)) return
        RuntimeConfigRepository.ensureDefaults()
        val oldConnections = AiServiceStore.loadConnections(context)
        var recognition = AiServiceStore.loadRecognitionSettings(context)
        var selectedProviderId: String? = null
        var selectedModelId: String? = null

        oldConnections.forEach { old ->
            val mappedBuiltinId = builtinMap[old.id]
            val hasUserData = old.apiKey.isNotBlank() || old.modelEntries.isNotEmpty()
            if (old.isBuiltIn && mappedBuiltinId == null && !hasUserData) return@forEach
            if (old.isBuiltIn && mappedBuiltinId != null && !hasUserData) return@forEach

            val protocol = mapProtocol(old.protocol)
            val existing = mappedBuiltinId?.let { ProviderRepository.providerById(it) }
            val base: ProviderSetting = existing ?: newProviderBase(old, protocol)
            val parsedModels = migrateModels(old.modelEntries)
            val mergedModels = mergeModels(base.models, parsedModels)
            val updated = buildUpdatedProvider(
                source = base,
                name = old.name.ifBlank { base.name },
                baseUrl = old.baseUrl.ifBlank { defaultBaseUrl(protocol) },
                apiKey = old.apiKey,
                systemPrompt = base.systemPrompt.orEmpty(),
                isEnabled = base.isEnabled,
                protocol = protocol,
                hostedWebSearchEnabled = base.hostedWebSearchEnabled,
                anthropicVersion = (base as? AnthropicProviderSetting)?.anthropicVersion
                    ?: AnthropicProviderSetting.DEFAULT_ANTHROPIC_VERSION,
                customHeaders = base.customHeaders,
                customBody = base.customBody,
            ).withModels(mergedModels)

            val storedProviderId = if (existing != null) {
                ProviderRepository.updateProvider(updated)
                existing.id
            } else {
                ProviderRepository.addProvider(updated).id
            }

            if (recognition.connectionId == old.id) {
                val wantedModel = recognition.model.trim()
                val chosen = mergedModels.firstOrNull {
                    wantedModel.isNotEmpty() &&
                        (it.modelId.equals(wantedModel, ignoreCase = true) ||
                            it.displayName.equals(wantedModel, ignoreCase = true))
                } ?: mergedModels.firstOrNull { it.isEnabled }
                if (chosen != null) {
                    recognition = recognition.copy(connectionId = storedProviderId, model = chosen.id)
                }
                selectedProviderId = storedProviderId
                selectedModelId = chosen?.id
            }
        }

        if (recognition.connectionId != null) {
            val provider = ProviderRepository.providerById(recognition.connectionId)
            if (provider == null) {
                recognition = recognition.copy(enabled = false, connectionId = null, model = "")
            } else if (provider.models.none { it.id == recognition.model && it.isEnabled }) {
                val fallback = provider.models.filter { it.isEnabled }.minByOrNull { it.sortOrder }
                recognition = recognition.copy(model = fallback?.id.orEmpty())
            }
            AiServiceStore.saveRecognitionSettings(context, recognition)
        }
        if (selectedProviderId != null) {
            RuntimeConfigRepository.setSelectedProviderId(selectedProviderId)
            if (selectedModelId != null) {
                RuntimeConfigRepository.setSelectedModelId(selectedModelId)
            }
        }
        AiServiceStore.markEtaProviderMigrated(context)
    }

    private fun newProviderBase(old: AiConnection, protocol: ApiProtocol): ProviderSetting =
        when {
            protocol == ApiProtocol.ANTHROPIC_MESSAGES -> AnthropicProviderSetting(
                id = ProviderRepository.newId(),
                name = old.name,
                baseUrl = old.baseUrl,
            )
            protocol.isGemini -> GeminiProviderSetting(
                id = ProviderRepository.newId(),
                name = old.name,
                baseUrl = old.baseUrl,
            )
            else -> CustomProviderSetting(
                id = ProviderRepository.newId(),
                name = old.name,
                baseUrl = old.baseUrl,
            )
        }

    private fun migrateModels(oldModels: List<AiModelEntry>): List<Model> =
        oldModels.mapIndexed { index, entry ->
            Model(
                id = UUID.randomUUID().toString(),
                modelId = entry.modelId.trim(),
                displayName = entry.displayName.trim().ifBlank { entry.modelId.trim() },
                isEnabled = entry.isEnabled,
                sortOrder = index,
                source = if (entry.isManual) ModelSource.MANUAL else ModelSource.REMOTE,
            )
        }

    private fun mergeModels(existing: List<Model>, migrated: List<Model>): List<Model> {
        if (migrated.isEmpty()) return existing
        if (existing.isEmpty()) return migrated
        val result = existing.toMutableList()
        var nextOrder = (result.maxOfOrNull { it.sortOrder } ?: -1) + 1
        migrated.forEach { candidate ->
            if (result.none { it.modelId.equals(candidate.modelId, ignoreCase = true) }) {
                result += candidate.copy(sortOrder = nextOrder++)
            }
        }
        return result.sortedBy { it.sortOrder }
    }

    private fun mapProtocol(wire: String): ApiProtocol = when (AiProtocol.fromWire(wire)) {
        AiProtocol.OPENAI_CHAT -> ApiProtocol.OPENAI_CHAT_COMPLETIONS
        AiProtocol.OPENAI_RESPONSES -> ApiProtocol.OPENAI_RESPONSES
        AiProtocol.ANTHROPIC_MESSAGES -> ApiProtocol.ANTHROPIC_MESSAGES
        AiProtocol.GEMINI_GENERATE_CONTENT -> ApiProtocol.GEMINI_GENERATE_CONTENT
    }

    private fun defaultBaseUrl(protocol: ApiProtocol): String = when (protocol) {
        ApiProtocol.ANTHROPIC_MESSAGES -> "https://api.anthropic.com"
        ApiProtocol.OPENAI_RESPONSES,
        ApiProtocol.OPENAI_CHAT_COMPLETIONS -> "https://api.openai.com/v1"
        ApiProtocol.GEMINI_INTERACTIONS,
        ApiProtocol.GEMINI_GENERATE_CONTENT -> GeminiProviderSetting.DEFAULT_BASE_URL
        ApiProtocol.GEMINI_VERTEX_AI -> GeminiProviderSetting.DEFAULT_VERTEX_BASE_URL
    }
}
