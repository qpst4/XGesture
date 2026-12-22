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
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    val allModels: List<String> get() = (selectedModels + extraModels).distinct()
}

enum class AiTimeRule { DIRECT, RELATIVE, NONE }

enum class AiItemMode { SPLIT, MERGE }

/** 识别场景：提示词、输出类型名与展示参数。 */
data class AiScene(
    val id: String,
    val name: String,
    val extractionPrompt: String,
    val typeNames: String,
    val timeRule: AiTimeRule = AiTimeRule.DIRECT,
    val itemMode: AiItemMode = AiItemMode.SPLIT,
    val pinTodo: Boolean = false,
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val exampleInput: String = "",
    val exampleOutput: String = "",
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
