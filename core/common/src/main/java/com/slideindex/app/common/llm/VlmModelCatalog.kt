package com.slideindex.app.common.llm

import java.time.LocalDate

/** 模型生命周期。 */
enum class VlmModelStatus {
    ACTIVE,
    DEPRECATED,
}

/** 输出上限使用的参数名；不同厂商/模型代际要求不同。 */
enum class VlmTokenLimitParam {
    MAX_TOKENS,
    MAX_COMPLETION_TOKENS,
    NONE,
}

/**
 * 单个模型的元数据。
 *
 * 这里只放"会影响请求或展示"的事实，不放业务逻辑。目录是唯一真源：
 * [VlmProvider] 的默认值与预设列表、请求参数、迁移与弃用提示都从这里派生。
 */
data class VlmModelSpec(
    val id: String,
    val aliases: List<String> = emptyList(),
    val supportsVision: Boolean = false,
    val status: VlmModelStatus = VlmModelStatus.ACTIVE,
    val shutdownDate: LocalDate? = null,
    val replacement: String? = null,
    val supportsTemperature: Boolean = true,
    val tokenLimitParam: VlmTokenLimitParam = VlmTokenLimitParam.MAX_TOKENS,
) {
    val isDeprecated: Boolean get() = status == VlmModelStatus.DEPRECATED

    fun matches(modelId: String): Boolean =
        id == modelId || aliases.any { it == modelId } || id.equals(modelId, ignoreCase = true)
}

/** 单个服务商的模型目录：默认值 + 两组预设 + 全部模型元数据。 */
data class VlmProviderModels(
    val visionDefault: String,
    val translateDefault: String,
    val visionPresets: List<String>,
    val translatePresets: List<String>,
    val models: List<VlmModelSpec>,
)

/** 发请求时的参数档：由模型能力决定，而不是由调用点手写。 */
data class VlmRequestProfile(
    val supportsTemperature: Boolean,
    val tokenLimitParam: VlmTokenLimitParam,
)

/**
 * 云端模型目录。
 *
 * 约定：
 * 1. 默认视觉模型必须 supportsVision；
 * 2. 已 DEPRECATED 的模型必须给 replacement；
 * 3. 预设列表只放 ACTIVE 模型；已弃用的留在 models 里，用于迁移与提示。
 *
 * 新增/下线模型只改这里，不改调用点。
 */
object VlmModelCatalog {
    private val providers: Map<String, VlmProviderModels> = mapOf(
        "dashscope" to VlmProviderModels(
            visionDefault = "qwen-vl-plus",
            translateDefault = "qwen-plus",
            visionPresets = listOf("qwen-vl-plus", "qwen-vl-max", "qwen-vl-ocr"),
            translatePresets = listOf("qwen-plus", "qwen-turbo", "qwen3-max"),
            models = listOf(
                spec("qwen-vl-plus", vision = true),
                spec("qwen-vl-max", vision = true),
                spec("qwen-vl-ocr", vision = true),
                spec("qwen-plus"),
                spec("qwen-turbo"),
                spec("qwen3-max"),
            ),
        ),
        "zhipu" to VlmProviderModels(
            visionDefault = "glm-4v-plus",
            translateDefault = "glm-4-plus",
            visionPresets = listOf("glm-4v-plus", "glm-4v", "glm-4v-flash"),
            translatePresets = listOf("glm-4-plus", "glm-4-flash", "glm-4-air"),
            models = listOf(
                spec("glm-4v-plus", vision = true),
                spec("glm-4v", vision = true),
                spec("glm-4v-flash", vision = true),
                spec("glm-4-plus"),
                spec("glm-4-flash"),
                spec("glm-4-air"),
            ),
        ),
        "siliconflow" to VlmProviderModels(
            visionDefault = "Qwen/Qwen2.5-VL-72B-Instruct",
            translateDefault = "Qwen/Qwen3-32B",
            visionPresets = listOf(
                "Qwen/Qwen2.5-VL-72B-Instruct",
                "Qwen/Qwen2-VL-72B-Instruct",
                "Qwen/Qwen2-VL-7B-Instruct",
                "THUDM/glm-4v-9b",
            ),
            translatePresets = listOf(
                "Qwen/Qwen3-32B",
                "deepseek-ai/DeepSeek-V3",
                "zai-org/GLM-4.5",
            ),
            models = listOf(
                spec("Qwen/Qwen2.5-VL-72B-Instruct", vision = true),
                spec("Qwen/Qwen2-VL-72B-Instruct", vision = true),
                spec("Qwen/Qwen2-VL-7B-Instruct", vision = true),
                spec("THUDM/glm-4v-9b", vision = true),
                spec("Qwen/Qwen3-32B"),
                spec("deepseek-ai/DeepSeek-V3"),
                spec("zai-org/GLM-4.5"),
            ),
        ),
        "gemini" to VlmProviderModels(
            visionDefault = "gemini-3.8-flash",
            translateDefault = "gemini-3.8-flash",
            visionPresets = listOf("gemini-3.8-flash", "gemini-2.5-flash", "gemini-2.5-pro"),
            translatePresets = listOf("gemini-3.8-flash", "gemini-2.5-flash"),
            models = listOf(
                spec("gemini-3.8-flash", vision = true),
                spec("gemini-2.5-flash", vision = true),
                spec("gemini-2.5-pro", vision = true),
            ),
        ),
        "openai" to VlmProviderModels(
            visionDefault = "gpt-6.1-terra",
            translateDefault = "gpt-6.1-terra",
            visionPresets = listOf("gpt-6.1-terra", "gpt-6.2-sol", "gpt-6-luna"),
            translatePresets = listOf("gpt-6.1-terra", "gpt-6.2-sol", "gpt-6-luna"),
            models = listOf(
                reasoningSpec("gpt-6.1-terra", vision = true),
                reasoningSpec("gpt-6.2-sol", vision = true),
                reasoningSpec("gpt-6-luna", vision = true),
                // 2026-12-11 关停；保留元数据用于迁移与提示。
                reasoningSpec(
                    "gpt-5-mini",
                    vision = true,
                    deprecated = true,
                    shutdown = "2026-12-11",
                    replacement = "gpt-6.1-terra",
                    aliases = listOf("gpt-5-mini-2025-08-07"),
                ),
                reasoningSpec(
                    "gpt-5",
                    vision = true,
                    deprecated = true,
                    shutdown = "2026-12-11",
                    replacement = "gpt-6.2-sol",
                    aliases = listOf("gpt-5-2025-08-07"),
                ),
                reasoningSpec(
                    "gpt-5-nano",
                    vision = true,
                    deprecated = true,
                    shutdown = "2026-12-11",
                    replacement = "gpt-6-luna",
                    aliases = listOf("gpt-5-nano-2025-08-07"),
                ),
                reasoningSpec(
                    "gpt-5-pro",
                    deprecated = true,
                    shutdown = "2026-12-11",
                    replacement = "gpt-6.2-sol",
                    aliases = listOf("gpt-5-pro-2025-10-06"),
                ),
                reasoningSpec(
                    "o3",
                    deprecated = true,
                    shutdown = "2026-12-11",
                    replacement = "gpt-6.2-sol",
                    aliases = listOf("o3-2025-04-16"),
                ),
                reasoningSpec(
                    "o3-pro",
                    deprecated = true,
                    shutdown = "2026-12-11",
                    replacement = "gpt-6.2-sol",
                    aliases = listOf("o3-pro-2025-06-10"),
                ),
            ),
        ),
        "anthropic" to VlmProviderModels(
            visionDefault = "claude-sonnet-5-5",
            translateDefault = "claude-haiku-4-5-20251001",
            visionPresets = listOf("claude-sonnet-5-5", "claude-opus-5-5", "claude-haiku-4-5-20251001"),
            translatePresets = listOf(
                "claude-haiku-4-5-20251001",
                "claude-sonnet-5-5",
                "claude-opus-5-5",
            ),
            models = listOf(
                spec("claude-sonnet-5-5", vision = true),
                spec("claude-opus-5-5", vision = true),
                spec("claude-haiku-4-5-20251001", vision = true),
            ),
        ),
        "deepseek" to VlmProviderModels(
            visionDefault = "deepseek-flash",
            translateDefault = "deepseek-flash",
            visionPresets = listOf("deepseek-flash", "deepseek-v4-pro"),
            translatePresets = listOf("deepseek-flash", "deepseek-v4-pro"),
            models = listOf(
                spec("deepseek-flash", vision = true),
                spec("deepseek-v4-pro", vision = true),
            ),
        ),
        "groq" to VlmProviderModels(
            visionDefault = "qwen/qwen3.8-27b",
            translateDefault = "openai/gpt-oss-120b",
            visionPresets = listOf("qwen/qwen3.8-27b", "openai/gpt-oss-120b", "openai/gpt-oss-20b"),
            translatePresets = listOf(
                "openai/gpt-oss-120b",
                "openai/gpt-oss-20b",
                "llama-3.3-70b-versatile",
            ),
            models = listOf(
                spec("qwen/qwen3.8-27b", vision = true),
                // Groq 只有 qwen 支持图片；这两个是历史预设，能力标记为纯文本，
                // 保留在列表里避免行为突变，后续版本再清理。
                spec("openai/gpt-oss-120b"),
                spec("openai/gpt-oss-20b"),
                spec("llama-3.3-70b-versatile"),
            ),
        ),
        "xai" to VlmProviderModels(
            visionDefault = "grok-4.7",
            translateDefault = "grok-4.7",
            visionPresets = listOf("grok-4.7", "grok-4.6", "grok-4.5"),
            translatePresets = listOf("grok-4.7", "grok-4.3"),
            models = listOf(
                spec("grok-4.7", vision = true),
                spec("grok-4.6", vision = true),
                spec("grok-4.5", vision = true),
                spec("grok-4.3"),
            ),
        ),
        "custom" to VlmProviderModels(
            visionDefault = "gpt-6-luna",
            translateDefault = "gpt-6-luna",
            visionPresets = listOf("gpt-6-luna", "gpt-6.1-terra", "claude-sonnet-5-5"),
            translatePresets = listOf("gpt-6-luna", "gpt-6.1-terra", "claude-haiku-4-5-20251001"),
            models = listOf(
                reasoningSpec("gpt-6-luna", vision = true),
                reasoningSpec("gpt-6.1-terra", vision = true),
                spec("claude-sonnet-5-5", vision = true),
                spec("claude-haiku-4-5-20251001"),
                spec("gpt-4o", vision = true),
                spec("gpt-4o-mini"),
                spec("claude-3-5-sonnet", vision = true),
            ),
        ),
    )

    fun modelsOf(providerId: String): VlmProviderModels =
        providers[providerId] ?: error("missing model catalog for $providerId")

    fun find(providerId: String, modelId: String): VlmModelSpec? {
        val id = modelId.trim()
        if (id.isEmpty()) return null
        return providers[providerId]?.models?.firstOrNull { it.matches(id) }
    }

    /** 跨服务商按模型名查能力；用于请求端（只拿到 model 字符串的场景）。 */
    fun findAnywhere(modelId: String): VlmModelSpec? {
        val id = modelId.trim()
        if (id.isEmpty()) return null
        return providers.values.firstNotNullOfOrNull { models ->
            models.models.firstOrNull { it.matches(id) }
        }
    }

    /**
     * 请求参数档。目录里查不到时按模型名前缀兜底：
     * OpenAI 的 gpt-5/gpt-6/o 系列是推理模型，默认推理模式下不接受 temperature，
     * 且输出上限要求 max_completion_tokens。
     */
    fun requestProfile(modelId: String): VlmRequestProfile {
        findAnywhere(modelId)?.let { spec ->
            return VlmRequestProfile(spec.supportsTemperature, spec.tokenLimitParam)
        }
        return if (looksLikeOpenAiReasoningModel(modelId)) {
            VlmRequestProfile(
                supportsTemperature = false,
                tokenLimitParam = VlmTokenLimitParam.MAX_COMPLETION_TOKENS,
            )
        } else {
            VlmRequestProfile(
                supportsTemperature = true,
                tokenLimitParam = VlmTokenLimitParam.MAX_TOKENS,
            )
        }
    }

    /** 处理 "openai/gpt-5-mini" 这类带前缀的 ID。 */
    fun looksLikeOpenAiReasoningModel(modelId: String): Boolean {
        val normalized = modelId.trim().lowercase().substringAfterLast('/')
        return normalized.startsWith("gpt-5") ||
            normalized.startsWith("gpt-6") ||
            normalized.startsWith("o1") ||
            normalized.startsWith("o3") ||
            normalized.startsWith("o4")
    }

    /**
     * 4xx 响应是否表示"模型不存在/已下线"。
     *
     * 用来把生硬的 HTTP 码换成"去设置里换模型"的可自救提示；匹配不上就保持原样，
     * 避免把限流、鉴权失败误判成模型问题。
     */
    fun looksLikeModelUnavailable(httpCode: Int, body: String): Boolean {
        val text = body.lowercase()
        if (text.isBlank()) return false
        return text.contains("model_not_found") ||
            text.contains("model not found") ||
            text.contains("model does not exist") ||
            text.contains("model_not_exist") ||
            (httpCode == 404 && text.contains("model"))
    }
}

private fun reasoningSpec(
    id: String,
    vision: Boolean = false,
    deprecated: Boolean = false,
    shutdown: String? = null,
    replacement: String? = null,
    aliases: List<String> = emptyList(),
): VlmModelSpec = spec(
    id = id,
    vision = vision,
    deprecated = deprecated,
    shutdown = shutdown,
    replacement = replacement,
    aliases = aliases,
    temperature = false,
    token = VlmTokenLimitParam.MAX_COMPLETION_TOKENS,
)

private fun spec(
    id: String,
    vision: Boolean = false,
    deprecated: Boolean = false,
    shutdown: String? = null,
    replacement: String? = null,
    aliases: List<String> = emptyList(),
    temperature: Boolean = true,
    token: VlmTokenLimitParam = VlmTokenLimitParam.MAX_TOKENS,
): VlmModelSpec = VlmModelSpec(
    id = id,
    aliases = aliases,
    supportsVision = vision,
    status = if (deprecated) VlmModelStatus.DEPRECATED else VlmModelStatus.ACTIVE,
    shutdownDate = shutdown?.let { LocalDate.parse(it) },
    replacement = replacement,
    supportsTemperature = temperature,
    tokenLimitParam = token,
)
