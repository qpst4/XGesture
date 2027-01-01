@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiProviderStatus
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.settings.ExtensionHubSettings
import com.slideindex.app.ui.ai.rememberAiModuleBindingState
import com.slideindex.app.ui.miuix.MiuixHubScaffold
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.settingsCardItem
import com.slideindex.app.ui.settings.components.settingsCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ai

@Composable
fun ExtensionHubScreen(
    settings: ExtensionHubSettings,
    clipboardEntryCount: Int,
    messageReminderEnabled: Boolean,
    messageReminderSettings: MessageSettings,
    notificationHistoryCount: Int,
    notificationListenerEnabled: Boolean,
    bottomContentPadding: Dp = 0.dp,
    bottomNavReselectCount: Int = 0,
    onOpenMessageReminder: () -> Unit,
    onOpenNotificationHistory: () -> Unit,
    onOpenOtpHub: () -> Unit,
    onOpenExternalInvocations: () -> Unit,
    onOpenStashClipboard: () -> Unit,
    onOpenDragDropFlow: () -> Unit = {},
    onOpenShareSheet: () -> Unit = {},
    onOpenIconLibrary: () -> Unit = {},
    onOpenIconTheme: () -> Unit = {},
    onOpenFreezer: () -> Unit = {},
    onOpenInjectText: () -> Unit = {},
    onOpenTodoReminders: () -> Unit = {},
    onOpenSettingsBackup: () -> Unit,
    onOpenNativeEnginePacks: () -> Unit,
    onOpenDiagnosticLogs: () -> Unit,
    onOpenLinkDispatch: () -> Unit = {},
    onOpenAiService: () -> Unit = {},
    onOpenAbout: () -> Unit,
) {
    val listState = rememberLazyListState()
    BottomNavReselectScrollEffect(
        reselectCount = bottomNavReselectCount,
        listState = listState
    )
    val providerState by ProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val aiConfiguredCount = providerState.orEmpty().count { AiProviderStatus.isReady(it) }
    val recognitionBinding = rememberAiModuleBindingState(AiModule.RECOGNITION)
    val injectBinding = rememberAiModuleBindingState(AiModule.INJECT_TEXT)
    val translateBinding = rememberAiModuleBindingState(AiModule.CLOUD_TRANSLATION)
    val cloudOcrBinding = rememberAiModuleBindingState(AiModule.CLOUD_OCR)
    val aiBindingLoading = providerState == null ||
        recognitionBinding.isLoading ||
        injectBinding.isLoading ||
        translateBinding.isLoading ||
        cloudOcrBinding.isLoading
    val aiReadyModules = listOf(
        recognitionBinding,
        injectBinding,
        translateBinding,
        cloudOcrBinding,
    ).count { it.isReady }
    val aiServiceSubtitle = when {
        aiBindingLoading -> stringResource(R.string.ai_module_loading)
        aiConfiguredCount == 0 -> stringResource(R.string.ai_service_hub_subtitle_unconfigured)
        else -> stringResource(
            R.string.ai_service_hub_subtitle_summary,
            aiConfiguredCount,
            aiReadyModules,
        )
    }

    val messagesTitle = stringResource(R.string.main_nav_notification)
    val aiTitle = stringResource(R.string.extension_section_ai)
    val toolsTitle = stringResource(R.string.extension_section_tools)
    val shortcutsTitle = stringResource(R.string.extension_section_shortcuts)
    val maintenanceTitle = stringResource(R.string.extension_section_maintenance)

    MiuixHubScaffold(
        title = stringResource(R.string.main_nav_extension),
        modifier = Modifier.fillMaxSize(),
        listState = listState,
        bottomContentPadding = bottomContentPadding
    ) {
        settingsLazySmallTitle(
            key = "messages_section",
            title = messagesTitle
        )
        groupedCardItems(
            keyPrefix = "extension_messages",
            items = buildList {
                add(
                    settingsCardScopeItem("message-reminder") {
                        MessageReminderEntryCard(
                            enabled = messageReminderEnabled,
                            settings = messageReminderSettings,
                            outlinedLeadingIcons = true,
                            onClick = onOpenMessageReminder,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("notification-history") {
                        NotificationHistoryEntryCard(
                            itemCount = notificationHistoryCount,
                            listenerEnabled = notificationListenerEnabled,
                            outlinedLeadingIcons = true,
                            onClick = onOpenNotificationHistory,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("otp-hub") {
                        OtpHubEntryCard(
                            outlinedLeadingIcons = true,
                            onClick = onOpenOtpHub,
                        )
                    }
                )
            }
        )

        settingsLazySmallTitle(
            key = "ai_section",
            title = aiTitle
        )
        groupedCardItems(
            keyPrefix = "extension_ai",
            items = listOf(
                settingsCardScopeItem("ai-service") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.Ai.at(330f),
                                contentDescription = label,
                            )
                        },
                        title = stringResource(R.string.ai_service_section_title),
                        subtitle = aiServiceSubtitle,
                        onClick = onOpenAiService,
                    )
                },
            )
        )

        settingsLazySmallTitle(
            key = "tools_section",
            title = toolsTitle
        )
        groupedCardItems(
            keyPrefix = "extension_tools_global",
            items = buildList {
                add(
                    settingsCardScopeItem("drag-drop-flow") {
                        val flowSub = if (settings.dragDropFlowEnabled) {
                            when (settings.dragDropFlowPositionId) {
                                1 -> stringResource(R.string.drag_drop_flow_hub_status_left)
                                2 -> stringResource(R.string.drag_drop_flow_hub_status_right)
                                3 -> stringResource(R.string.drag_drop_flow_hub_status_ring)
                                else -> stringResource(R.string.drag_drop_flow_hub_status_bottom)
                            }
                        } else {
                            stringResource(R.string.drag_drop_flow_hub_status_off)
                        }
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Drag, contentDescription = label) },
                            title = stringResource(R.string.drag_drop_flow_title),
                            subtitle = flowSub,
                            onClick = onOpenDragDropFlow,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("link-dispatch") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Link", contentDescription = label) },
                            title = stringResource(R.string.link_dispatch_title),
                            subtitle = stringResource(R.string.link_dispatch_hub_subtitle),
                            onClick = onOpenLinkDispatch,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("freezer") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("AcUnit", contentDescription = label) },
                            title = stringResource(R.string.extension_freezer_title),
                            subtitle = stringResource(R.string.extension_freezer_subtitle),
                            onClick = onOpenFreezer
                        )
                    }
                )
            }
        )
        groupedCardItems(
            keyPrefix = "extension_tools_content",
            items = buildList {
                add(
                    settingsCardScopeItem("stash-clipboard") {
                        StashClipboardEntryCard(
                            settings = settings,
                            clipboardEntryCount = clipboardEntryCount,
                            outlinedLeadingIcons = true,
                            onClick = onOpenStashClipboard
                        )
                    }
                )
                add(
                    settingsCardScopeItem("todo-reminders") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Checklist", contentDescription = label) },
                            title = stringResource(R.string.todo_title),
                            subtitle = stringResource(R.string.todo_hub_subtitle),
                            onClick = onOpenTodoReminders,
                        )
                    }
                )
                add(
                    settingsCardScopeItem("inject-text") {
                        SettingNavigationRow(
                            icon = { label ->
                                Icon(
                                    imageVector = gestureActionTypeOutlinedIcon(GestureActionType.INJECT_TEXT),
                                    contentDescription = label,
                                )
                            },
                            title = stringResource(R.string.inject_text_hub_title),
                            subtitle = stringResource(R.string.inject_text_hub_subtitle),
                            onClick = onOpenInjectText,
                        )
                    }
                )
            }
        )

        settingsLazySmallTitle(
            key = "shortcuts_section",
            title = shortcutsTitle
        )
        groupedCardItems(
            keyPrefix = "extension_shortcuts",
            items = buildList {
                add(
                    settingsCardScopeItem("external-invocation") {
                        ExternalInvocationEntryCard(
                            onClick = onOpenExternalInvocations
                        )
                    }
                )
                add(
                    settingsCardScopeItem("share-sheet") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Share", contentDescription = label) },
                            title = stringResource(R.string.share_sheet_settings_title),
                            subtitle = stringResource(R.string.share_sheet_hub_subtitle),
                            onClick = onOpenShareSheet,
                        )
                    }
                )
            }
        )

        settingsLazySmallTitle(
            key = "maintenance_section",
            title = maintenanceTitle
        )
        groupedCardItems(
            keyPrefix = "extension_maintenance_icons",
            items = buildList {
                add(
                    settingsCardScopeItem("icon-theme") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.IconSet, contentDescription = label) },
                            title = stringResource(R.string.extension_icon_theme_title),
                            subtitle = stringResource(R.string.extension_icon_theme_subtitle),
                            onClick = onOpenIconTheme
                        )
                    }
                )
                add(
                    settingsCardScopeItem("icon-library") {
                        SettingNavigationRow(
                            icon = { label -> Icon(ThinActionIcons.Favicon, contentDescription = label) },
                            title = stringResource(R.string.extension_icon_library_title),
                            subtitle = stringResource(R.string.extension_icon_library_subtitle),
                            onClick = onOpenIconLibrary
                        )
                    }
                )
            }
        )
        groupedCardItems(
            keyPrefix = "extension_maintenance_system",
            items = buildList {
                add(
                    settingsCardScopeItem("settings-backup") {
                        SettingsBackupEntryCard(
                            outlinedLeadingIcons = true,
                            onClick = onOpenSettingsBackup
                        )
                    }
                )
                add(
                    settingsCardScopeItem("native-engine-packs") {
                        NativeEnginePacksEntryCard(
                            outlinedLeadingIcons = true,
                            onClick = onOpenNativeEnginePacks
                        )
                    }
                )
                add(
                    settingsCardScopeItem("diagnostic-logs") {
                        DiagnosticLogsEntryCard(
                            outlinedLeadingIcons = true,
                            onClick = onOpenDiagnosticLogs
                        )
                    }
                )
                add(
                    settingsCardScopeItem("about") {
                        AboutEntryCard(
                            outlinedLeadingIcons = true,
                            onClick = onOpenAbout
                        )
                    }
                )
            }
        )
    }
}

@Composable
fun SettingsCardScope.NativeEnginePacksEntryCard(
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit
) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Memory", contentDescription = label) },
        title = stringResource(R.string.extension_native_engine_packs_entry_title),
        subtitle = stringResource(R.string.extension_native_engine_packs_entry_desc),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.DiagnosticLogsEntryCard(
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit
) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("BugReport", contentDescription = label) },
        title = stringResource(R.string.diagnostic_report_entry_title),
        subtitle = stringResource(R.string.diagnostic_report_entry_subtitle),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.AboutEntryCard(
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit
) {
    SettingNavigationRow(
        icon = { label -> Icon(HubLeadingIcons.about(outlinedLeadingIcons), contentDescription = label) },
        title = stringResource(R.string.about_section_title),
        subtitle = stringResource(R.string.extension_about_subtitle),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.PrivacyPolicyEntryCard(onClick: () -> Unit) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Article", contentDescription = label, mirrored = true) },
        title = stringResource(R.string.privacy_policy_entry_title),
        subtitle = stringResource(R.string.privacy_policy_entry_desc),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.OpenSourceLicenseEntryCard(onClick: () -> Unit) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Gavel", contentDescription = label) },
        title = stringResource(R.string.about_open_source_license_title),
        subtitle = stringResource(R.string.about_open_source_license_desc),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.ThirdPartyNoticesEntryCard(onClick: () -> Unit) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Favorite", contentDescription = label) },
        title = stringResource(R.string.about_third_party_notices_title),
        subtitle = stringResource(R.string.about_third_party_notices_subtitle),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.SettingsBackupEntryCard(
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit
) {
    SettingNavigationRow(
        icon = { label -> Icon(HubLeadingIcons.settingsBackup(outlinedLeadingIcons), contentDescription = label) },
        title = stringResource(R.string.settings_backup_entry_title),
        subtitle = stringResource(R.string.settings_backup_entry_desc),
        onClick = onClick
    )
}

@Composable
fun SettingsCardScope.QuickWheelEntryCard(
    outlinedLeadingIcons: Boolean = false,
    onClick: () -> Unit
) {
    SettingNavigationRow(
        icon = { label ->
            Icon(
                gestureActionTypeOutlinedIcon(GestureActionType.QUICK_WHEEL),
                contentDescription = label,
            )
        },
        title = stringResource(R.string.extension_quick_wheel_entry_title),
        subtitle = stringResource(R.string.extension_quick_wheel_entry_desc),
        onClick = onClick
    )
}
