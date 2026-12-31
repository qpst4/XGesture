package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.ai.AiProviderStatus
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsCardScopeContent
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardItem

/**
 * AI 服务的配置入口：模型接入、AI 识别、OCR 模型与识别规则。
 *
 * 从扩展页「工具」进入；行副标题使用真实的配置状态，而不是子页面目录。
 */
@Composable
fun AiServiceHubScreen(
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenRecognition: () -> Unit,
    onOpenOcrRules: () -> Unit,
    onOpenOcrModels: () -> Unit,
) {
    val context = LocalContext.current
    val title = stringResource(R.string.ai_service_section_title)
    val connections by ProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    var recognitionEnabled by remember { mutableStateOf(false) }
    var enabledSceneCount by remember { mutableIntStateOf(0) }

    LifecycleResumeEffect(Unit) {
        val recognition = AiServiceStore.loadRecognitionSettings(context)
        val scenes = AiServiceStore.loadScenes(context)
        recognitionEnabled = recognition.enabled
        enabledSceneCount = scenes.count { it.enabled }
        onPauseOrDispose { }
    }
    val totalConnections = connections.size
    val configuredConnections = connections.count { AiProviderStatus.isReady(it) }
    val selectedConnection = connections.firstOrNull { it.id == selectedProviderId }
    val selectedModel = selectedConnection?.models?.firstOrNull {
        it.id == selectedModelId && it.isEnabled
    }
    val recognitionReady = AiProviderStatus.isReady(selectedConnection) &&
        selectedModel != null && enabledSceneCount > 0

    val modelsSubtitle = if (configuredConnections > 0) {
        stringResource(
            R.string.ai_status_models_configured,
            configuredConnections,
            totalConnections,
        )
    } else {
        stringResource(R.string.ai_status_models_unconfigured)
    }
    val recognitionSubtitle = when {
        !recognitionEnabled -> stringResource(
            R.string.ai_status_recognition_off,
            enabledSceneCount,
        )
        !recognitionReady -> stringResource(R.string.ai_status_recognition_incomplete)
        else -> stringResource(
            R.string.ai_status_recognition_on,
            enabledSceneCount,
        )
    }
    val ocrModelsSubtitle = stringResource(R.string.ocr_models_subtitle)
    val ocrRulesSubtitle = stringResource(R.string.ai_service_ocr_rules_subtitle)

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        contentTopPadding = MiuixTopBarContentDefaults.ContentTopPadding,
    ) {
        groupedCardItems(
            keyPrefix = "ai_service_hub",
            items = buildList {
                add(
                    settingsCardItem("ai-service-models") {
                        SettingsCardScopeContent {
                            SettingNavigationRow(
                                icon = { label ->
                                    SymbolsIcon("Key", contentDescription = label)
                                },
                                title = stringResource(R.string.ai_service_models_title),
                                subtitle = modelsSubtitle,
                                onClick = onOpenModels,
                            )
                        }
                    },
                )
                add(
                    settingsCardItem("ai-service-recognition") {
                        SettingsCardScopeContent {
                            SettingNavigationRow(
                                icon = { label ->
                                    SymbolsIcon("DocumentScanner", contentDescription = label)
                                },
                                title = stringResource(R.string.ai_service_recognition_title),
                                subtitle = recognitionSubtitle,
                                onClick = onOpenRecognition,
                            )
                        }
                    },
                )
                add(
                    settingsCardItem("ai-service-ocr-models") {
                        SettingsCardScopeContent {
                            SettingNavigationRow(
                                icon = { label ->
                                    SymbolsIcon("Memory", contentDescription = label)
                                },
                                title = stringResource(R.string.ocr_models_title),
                                subtitle = ocrModelsSubtitle,
                                onClick = onOpenOcrModels,
                            )
                        }
                    },
                )
                add(
                    settingsCardItem("ai-service-ocr-rules") {
                        SettingsCardScopeContent {
                            SettingNavigationRow(
                                icon = { label ->
                                    SymbolsIcon("Rule", contentDescription = label)
                                },
                                title = stringResource(R.string.ai_service_ocr_rules_title),
                                subtitle = ocrRulesSubtitle,
                                onClick = onOpenOcrRules,
                            )
                        }
                    },
                )
            },
        )
    }
}
