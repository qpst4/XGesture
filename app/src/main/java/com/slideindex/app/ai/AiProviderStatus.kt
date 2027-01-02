package com.slideindex.app.ai

import com.slideindex.app.eta.data.model.ProviderAuthModes
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.repository.ProviderCredentialRepository
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 本应用界面使用的“服务商是否已配置可用凭据”判定。 */
internal object AiProviderStatus {
    fun isReady(provider: ProviderSetting?): Boolean =
        provider != null && provider.isEnabled && hasUsableCredentials(provider)

    fun hasUsableCredentials(provider: ProviderSetting): Boolean {
        if (ProviderAuthModes.isOAuth(provider.authMode)) {
            val account = runCatching {
                ProviderCredentialRepository.account(provider.id, provider.authMode)
            }.getOrNull() ?: return false
            return account.planEnabled && !account.needsReauthentication
        }
        if (provider.apiKey.isNotBlank()) return true
        val url = provider.baseUrl.trim().toHttpUrlOrNull() ?: return false
        return !url.isHttps && (url.host == "localhost" || url.host == "127.0.0.1" || url.host == "::1")
    }
}
