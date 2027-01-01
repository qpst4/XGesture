package com.slideindex.app.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiModuleUnavailableReason
import com.slideindex.app.ai.AiProviderStatus
import com.slideindex.app.eta.data.datastore.SettingsDataStore
import com.slideindex.app.eta.data.model.Model
import com.slideindex.app.eta.data.model.ProviderSetting
import com.slideindex.app.eta.data.provider.BuiltinProviders
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal data class AiModuleBindingUiState(
    val followsDefault: Boolean,
    val provider: ProviderSetting?,
    val model: Model?,
    val credentialsReady: Boolean,
    val reason: AiModuleUnavailableReason?,
    val isLoading: Boolean = false,
) {
    val isReady: Boolean
        get() = !isLoading && reason == null && provider != null && model != null && credentialsReady
}

private data class AiModuleLoadedBinding(
    val providers: List<ProviderSetting>,
    val defaultProviderId: String?,
    val defaultModelId: String?,
    val selection: SettingsDataStore.ModuleSelection?,
)

internal fun resolveAiModuleBindingUiState(
    module: AiModule,
    providers: List<ProviderSetting>,
    defaultProviderId: String?,
    defaultModelId: String?,
    selection: SettingsDataStore.ModuleSelection?,
): AiModuleBindingUiState {
    val followsDefault = selection == null
    val providerId = selection?.providerId ?: defaultProviderId
    val modelId = selection?.modelId ?: defaultModelId
    val provider = providers.firstOrNull { it.id == providerId }
    val model = provider?.models?.firstOrNull { it.id == modelId }
    val reason = when {
        provider == null || model == null -> AiModuleUnavailableReason.NOT_CONFIGURED
        !provider.isEnabled -> AiModuleUnavailableReason.PROVIDER_DISABLED
        !model.isEnabled -> AiModuleUnavailableReason.MODEL_DISABLED
        module.requiresVision && model.isKnownTextOnly -> AiModuleUnavailableReason.VISION_REQUIRED
        else -> null
    }
    return AiModuleBindingUiState(
        followsDefault = followsDefault,
        provider = provider,
        model = model,
        credentialsReady = AiProviderStatus.isReady(provider),
        reason = reason,
    )
}

@Composable
internal fun rememberAiModuleBindingState(module: AiModule): AiModuleBindingUiState {
    val flow = remember(module.key) {
        combine(
            ProviderRepository.providersFlow(),
            RuntimeConfigRepository.selectedProviderIdFlow(),
            RuntimeConfigRepository.selectedModelIdFlow(),
            RuntimeConfigRepository.moduleSelectionFlow(module.key),
        ) { providers, defaultProviderId, defaultModelId, selection ->
            AiModuleLoadedBinding(
                providers = providers,
                defaultProviderId = defaultProviderId,
                defaultModelId = defaultModelId,
                selection = selection,
            )
        }.map<AiModuleLoadedBinding, AiModuleLoadedBinding?> { it }
    }
    val loaded by flow.collectAsStateWithLifecycle(initialValue = null)
    val binding = loaded ?: return AiModuleBindingUiState(
        followsDefault = false,
        provider = null,
        model = null,
        credentialsReady = false,
        reason = null,
        isLoading = true,
    )
    return remember(module, binding) {
        resolveAiModuleBindingUiState(
            module = module,
            providers = binding.providers,
            defaultProviderId = binding.defaultProviderId,
            defaultModelId = binding.defaultModelId,
            selection = binding.selection,
        )
    }
}

@Composable
internal fun aiModuleBindingSubtitle(state: AiModuleBindingUiState): String {
    if (state.isLoading) {
        return stringResource(R.string.ai_module_loading)
    }
    val providerName = state.provider?.let {
        BuiltinProviders.localizedDisplayName(it.id, it.name)
    }.orEmpty()
    val modelName = state.model?.displayName?.ifBlank { state.model.modelId }.orEmpty()
    val issue = when {
        state.reason != null -> stringResource(
            when (state.reason) {
                AiModuleUnavailableReason.NOT_CONFIGURED -> R.string.ai_module_model_unconfigured
                AiModuleUnavailableReason.PROVIDER_DISABLED -> R.string.ai_module_provider_unavailable
                AiModuleUnavailableReason.MODEL_DISABLED -> R.string.ai_recognition_no_model
                AiModuleUnavailableReason.VISION_REQUIRED -> R.string.ai_module_vision_required
            },
        )
        !state.credentialsReady -> stringResource(R.string.ai_module_credentials_missing)
        else -> null
    }
    val value = if (providerName.isNotEmpty() && modelName.isNotEmpty()) {
        if (state.followsDefault) {
            stringResource(R.string.ai_service_feature_model_follow_default, providerName, modelName)
        } else {
            stringResource(R.string.ai_service_feature_model_selected, providerName, modelName)
        }
    } else {
        null
    }
    return listOfNotNull(value, issue).joinToString(" · ")
}
