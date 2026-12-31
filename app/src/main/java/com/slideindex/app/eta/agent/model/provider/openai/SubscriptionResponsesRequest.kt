// i18n-ignore-file: Eta 移植层；中文仅为无 Context 兜底、协议/模型匹配常量或内置数据，界面文案走字符串资源
package com.slideindex.app.eta.agent.model.provider.openai

import com.slideindex.app.eta.data.provider.ProviderConnectionProfile
import org.json.JSONArray
import org.json.JSONObject
import com.slideindex.app.eta.agent.model.provider.AgentModelClient

/** 订阅连接在无服务端存储的 Responses 中显式携带推理状态。 */
internal object SubscriptionResponsesRequest {
    fun configure(request: JSONObject, config: AgentModelClient.ModelConfig) {
        val profile = ProviderConnectionProfile.forAuthMode(config.authMode) ?: return
        if (profile == ProviderConnectionProfile.OPENAI_CODEX) {
            val unsupported = CODEX_UNSUPPORTED_FIELDS.filter(request::has)
            require(unsupported.isEmpty()) { "Codex 不支持请求参数：${unsupported.joinToString()}" }
            if (!request.has("parallel_tool_calls")) request.put("parallel_tool_calls", true)
        }
        val include = request.optJSONArray("include") ?: JSONArray()
        if ((0 until include.length()).none { include.optString(it) == "reasoning.encrypted_content" }) {
            include.put("reasoning.encrypted_content")
        }
        request.put("include", include)
    }

    private val CODEX_UNSUPPORTED_FIELDS = setOf("max_output_tokens", "max_tokens", "temperature", "top_p", "background", "conversation")
}
