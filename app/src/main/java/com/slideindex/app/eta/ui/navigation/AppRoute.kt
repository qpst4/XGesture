package com.slideindex.app.eta.ui.navigation

/**
 * Eta 模型提供商页面使用的路由子集，名称与参数保持与 Eta 源实现一致。
 * 由本应用的导航入口把这里的目标映射到实际 AppNavKey。
 */
internal sealed interface AppRoute {
    data object ModelProviders : AppRoute
    data object CommunityCatalog : AppRoute
    data class CommunityCatalogProvider(val catalogId: String) : AppRoute
    data class ModelProviderDetail(val providerId: String) : AppRoute
    data class ModelProviderNew(val providerType: NewProviderType = NewProviderType.Custom) : AppRoute
    data class ModelEditor(val providerId: String, val modelId: String? = null) : AppRoute
    data object LocalMagpie : AppRoute
}

internal enum class NewProviderType { Custom, OpenAiCompatible, Anthropic, Gemini }
