package com.slideindex.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiProviderStatus
import com.slideindex.app.eta.data.provider.BuiltinProviders
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.ui.ai.aiModuleBindingSubtitle
import com.slideindex.app.ui.ai.rememberAiModuleBindingState
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * AI 服务的统一控制台：模型接入、默认模型、各功能实际使用的模型。
 *
 * 模型提供商只维护连接和模型列表；各功能通过“跟随默认 / 单独选择”决定实际模型，
 * 云端 OCR 与云端翻译不再在这里或旧厂商页面重复填写 API Key。
 */
@Composable
fun AiServiceHubScreen(
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenDefaultModel: () -> Unit,
    onOpenModuleModel: (AiModule) -> Unit,
) {
    val providerState by ProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val connections = providerState.orEmpty()
    val providerLoaded = providerState != null
    val defaultSelectionFlow = remember {
        combine(
            RuntimeConfigRepository.selectedProviderIdFlow(),
            RuntimeConfigRepository.selectedModelIdFlow(),
        ) { providerId, modelId -> providerId to modelId }
            .map<Pair<String?, String?>, Pair<String?, String?>?> { it }
    }
    val defaultSelection by defaultSelectionFlow
        .collectAsStateWithLifecycle(initialValue = null)
    val defaultProviderId = defaultSelection?.first
    val defaultModelId = defaultSelection?.second
    val recognitionBinding = rememberAiModuleBindingState(AiModule.RECOGNITION)
    val injectBinding = rememberAiModuleBindingState(AiModule.INJECT_TEXT)
    val translateBinding = rememberAiModuleBindingState(AiModule.CLOUD_TRANSLATION)
    val cloudOcrBinding = rememberAiModuleBindingState(AiModule.CLOUD_OCR)
    val totalConnections = connections.size
    val configuredConnections = connections.count { AiProviderStatus.isReady(it) }
    val loadingText = stringResource(R.string.ai_module_loading)
    val defaultProvider = connections.firstOrNull { it.id == defaultProviderId }
    val defaultModel = defaultProvider?.models?.firstOrNull {
        it.id == defaultModelId && it.isEnabled
    }
    val defaultSubtitle = if (!providerLoaded || defaultSelection == null) {
        loadingText
    } else if (defaultProvider != null && defaultModel != null) {
        stringResource(
            R.string.ai_service_default_model_value,
            BuiltinProviders.localizedDisplayName(defaultProvider.id, defaultProvider.name),
            defaultModel.displayName.ifBlank { defaultModel.modelId },
        )
    } else {
        stringResource(R.string.ai_service_default_model_unconfigured)
    }
    val modelsSubtitle = if (!providerLoaded) {
        loadingText
    } else if (configuredConnections > 0) {
        stringResource(
            R.string.ai_status_models_configured,
            configuredConnections,
            totalConnections,
        )
    } else {
        stringResource(R.string.ai_status_models_unconfigured)
    }
    val recognitionModelSubtitle = aiModuleBindingSubtitle(recognitionBinding)
    val injectModelSubtitle = aiModuleBindingSubtitle(injectBinding)
    val translateModelSubtitle = aiModuleBindingSubtitle(translateBinding)
    val cloudOcrModelSubtitle = aiModuleBindingSubtitle(cloudOcrBinding)
    val sectionModelAccessTitle = stringResource(R.string.ai_service_section_model_access)
    val sectionFeatureModelsTitle = stringResource(R.string.ai_service_section_feature_models)

    SettingsScreenScaffold(
        title = stringResource(R.string.ai_service_section_title),
        onBack = onBack,
        contentTopPadding = MiuixTopBarContentDefaults.ContentTopPadding,
    ) {
        settingsLazySmallTitle(
            key = "ai-service-model-access",
            title = sectionModelAccessTitle,
        )
        groupedCardItems(
            keyPrefix = "ai_service_model_access",
            items = listOf(
                settingsCardScopeItem("ai-service-models") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Key", contentDescription = label) },
                        title = stringResource(R.string.ai_service_models_title),
                        subtitle = modelsSubtitle,
                        onClick = onOpenModels,
                    )
                },
                settingsCardScopeItem("ai-service-default-model") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("StarBorder", contentDescription = label) },
                        title = stringResource(R.string.ai_service_default_model_title),
                        subtitle = defaultSubtitle,
                        onClick = onOpenDefaultModel,
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "ai-service-feature-models",
            title = sectionFeatureModelsTitle,
        )
        groupedCardItems(
            keyPrefix = "ai_service_feature_models",
            items = listOf(
                settingsCardScopeItem("ai-module-recognition") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                imageVector = AiServiceIcons.ListAi,
                                contentDescription = label,
                            )
                        },
                        title = stringResource(R.string.ai_service_module_recognition_model),
                        subtitle = recognitionModelSubtitle,
                        onClick = { onOpenModuleModel(AiModule.RECOGNITION) },
                    )
                },
                settingsCardScopeItem("ai-module-inject-text") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                imageVector = AiServiceIcons.InputAi,
                                contentDescription = label,
                            )
                        },
                        title = stringResource(R.string.ai_service_module_inject_model),
                        subtitle = injectModelSubtitle,
                        onClick = { onOpenModuleModel(AiModule.INJECT_TEXT) },
                    )
                },
                settingsCardScopeItem("ai-module-cloud-translation") {
                    SettingNavigationRow(
                        icon = { label -> SymbolsIcon("Translate", contentDescription = label) },
                        title = stringResource(R.string.ai_service_module_cloud_translate_model),
                        subtitle = translateModelSubtitle,
                        onClick = { onOpenModuleModel(AiModule.CLOUD_TRANSLATION) },
                    )
                },
                settingsCardScopeItem("ai-module-cloud-ocr") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                imageVector = AiServiceIcons.TextScanAi,
                                contentDescription = label,
                            )
                        },
                        title = stringResource(R.string.ai_service_module_cloud_ocr_model),
                        subtitle = cloudOcrModelSubtitle,
                        onClick = { onOpenModuleModel(AiModule.CLOUD_OCR) },
                    )
                },
            ),
        )

        item(key = "ai-service-bottom") { Spacer(Modifier.height(24.dp)) }
    }
}
