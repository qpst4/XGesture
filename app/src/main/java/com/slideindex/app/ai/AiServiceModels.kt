package com.slideindex.app.ai

/** 一个已保存的 OpenAI 兼容模型接入连接。 */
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
) {
    val hasRequiredCredentials: Boolean
        get() = if (AiServiceClient.allowsKeylessConnection(baseUrl)) apiKey.isBlank() else apiKey.isNotBlank()
    val allModels: List<String> get() = (selectedModels + extraModels).distinct()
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
