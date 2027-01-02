package com.slideindex.app.ai

/** 模型接入使用的接口协议。 */
enum class AiProtocol(
    val wireId: String,
    val label: String,
    val defaultBaseUrl: String,
) {
    OPENAI_CHAT(
        wireId = "openai_chat_completions",
        label = "OpenAI Chat",
        defaultBaseUrl = "https://api.openai.com/v1",
    ),
    OPENAI_RESPONSES(
        wireId = "openai_responses",
        label = "OpenAI Responses",
        defaultBaseUrl = "https://api.openai.com/v1",
    ),
    ANTHROPIC_MESSAGES(
        wireId = "anthropic_messages",
        label = "Anthropic Messages",
        defaultBaseUrl = "https://api.anthropic.com/v1",
    ),
    GEMINI_GENERATE_CONTENT(
        wireId = "gemini_generate_content",
        label = "Gemini GenerateContent",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    ),
    ;

    companion object {
        fun fromWire(value: String?): AiProtocol =
            entries.firstOrNull { it.wireId.equals(value?.trim(), ignoreCase = true) }
                ?: OPENAI_CHAT
    }
}

/** 单个模型条目的可见状态（名称、启用、是否手动添加）。 */
data class AiModelEntry(
    val modelId: String,
    val displayName: String = modelId,
    val isEnabled: Boolean = true,
    val isManual: Boolean = false,
)

/** 一个已保存的模型接入连接。 */
data class AiConnection(
    val id: String,
    val name: String,
    val baseUrl: String,
    /** 仅保存在本机，并按敏感数据参与备份选择。 */
    val apiKey: String,
    /** 用户在“获取模型列表”里勾选的模型。 */
    val selectedModels: List<String> = emptyList(),
    /** 手动补充、模型列表接口没返回的模型。 */
    val extraModels: List<String> = emptyList(),
    val protocol: String = AiProtocol.OPENAI_CHAT.wireId,
    val isBuiltIn: Boolean = false,
    val models: List<AiModelEntry> = emptyList(),
) {
    val effectiveProtocol: AiProtocol get() = AiProtocol.fromWire(protocol)
    val modelEntries: List<AiModelEntry>
        get() = if (models.isNotEmpty()) {
            models
        } else {
            buildList {
                selectedModels.distinct().forEach { add(AiModelEntry(modelId = it)) }
                extraModels.filterNot { it in selectedModels }.distinct().forEach {
                    add(AiModelEntry(modelId = it, isManual = true))
                }
            }
        }
    val allModels: List<String>
        get() = modelEntries.filter { it.isEnabled }.map { it.modelId }.distinct()
}

enum class AiTimeRule { DIRECT, LEAD, NONE }

enum class AiItemMode { SINGLE, MULTI }

data class AiSceneType(
    val id: String,
    val defaultStatus: String = "",
    val statuses: List<String> = emptyList(),
)

data class AiSceneExample(
    val input: String = "",
    val output: String = "",
)

/** 识别场景：字段名与场景 JSON 参数保持一致。 */
data class AiScene(
    val id: String,
    val name: String,
    val version: Int = 1,
    val builtin: Boolean = false,
    val icon: String? = null,
    val promptFragment: String,
    val itemMode: AiItemMode = AiItemMode.SINGLE,
    val timeRule: AiTimeRule = AiTimeRule.DIRECT,
    val leadMinutes: Int = 10,
    val pinned: Boolean = false,
    val types: List<AiSceneType> = emptyList(),
    val examples: List<AiSceneExample> = emptyList(),
    val updatedAt: Long = 0L,
    val enabled: Boolean = true,
)

/** AI 识别页的全局选择。 */
data class AiRecognitionSettings(
    val enabled: Boolean = false,
    val connectionId: String? = null,
    val model: String = "",
)

/** OCR 规则配置页的一组规则（取餐 / 快递共用结构）。 */
data class AiOcrRuleSet(
    val brands: String = "",
    val keywords: String = "",
    val regexes: String = "",
)

data class AiOcrRules(
    val takeout: AiOcrRuleSet = AiOcrRuleSet(),
    val express: AiOcrRuleSet = AiOcrRuleSet(),
)
