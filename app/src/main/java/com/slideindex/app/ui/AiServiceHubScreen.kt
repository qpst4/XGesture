package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsCardScopeContent
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Settings

/**
 * AI 服务的低频配置入口：从首页移到「扩展」，进入后再选模型接入、识别或 OCR 规则。
 * 首页只保留高频的手势开关 / 权限 / 快捷手势。
 */
@Composable
fun AiServiceHubScreen(
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenRecognition: () -> Unit,
    onOpenOcrRules: () -> Unit,
) {
    val title = stringResource(R.string.ai_service_section_title)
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
                                    MiuixSymbolIcon(MiuixIcons.Symbol.Settings.at(305f), contentDescription = label)
                                },
                                title = stringResource(R.string.ai_service_models_title),
                                subtitle = stringResource(R.string.ai_service_models_subtitle),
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
                                    MiuixSymbolIcon(MiuixIcons.Symbol.Image.at(305f), contentDescription = label)
                                },
                                title = stringResource(R.string.ai_service_recognition_title),
                                subtitle = stringResource(R.string.ai_service_recognition_subtitle),
                                onClick = onOpenRecognition,
                            )
                        }
                    },
                )
                add(
                    settingsCardItem("ai-service-ocr-rules") {
                        SettingsCardScopeContent {
                            SettingNavigationRow(
                                icon = { label ->
                                    MiuixSymbolIcon(MiuixIcons.Symbol.File.at(305f), contentDescription = label)
                                },
                                title = stringResource(R.string.ai_service_ocr_rules_title),
                                subtitle = stringResource(R.string.ai_service_ocr_rules_subtitle),
                                onClick = onOpenOcrRules,
                            )
                        }
                    },
                )
            },
        )
    }
}
