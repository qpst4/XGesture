package com.slideindex.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

/**
 * 消息中心：扩展 tab 下的二级页（原「消息」tab 的内容）。
 *
 * 从底栏一级页降为二级页后：顶栏带返回箭头，不再预留底栏留白、不再接收重按回顶计数。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NotificationHubScreen(
    notificationListenerEnabled: Boolean,
    messageReminderEnabled: Boolean,
    messageReminderSettings: MessageSettings,
    notificationHistoryCount: Int,
    onBack: () -> Unit,
    onOpenNotificationHistory: () -> Unit,
    onOpenOtpHub: () -> Unit,
    onOpenMessageReminder: () -> Unit,
) {
    val listState = rememberLazyListState()

    val messageReminderTitle = stringResource(R.string.message_reminder_title)
    val toolsTitle = stringResource(R.string.notification_hub_section_tools)

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.main_nav_notification),
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        listState = listState,
    ) {
        settingsLazySmallTitle(key = "message_reminder_section", title = messageReminderTitle)
        groupedCardItems(
            keyPrefix = "notification_message_reminder",
            items = buildList {
                add(
                    settingsCardScopeItem("message-reminder") {
                        MessageReminderEntryCard(
                            enabled = messageReminderEnabled,
                            settings = messageReminderSettings,
                            outlinedLeadingIcons = true,
                            onClick = onOpenMessageReminder,
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "tools_section", title = toolsTitle)
        groupedCardItems(
            keyPrefix = "notification_tools",
            items = buildList {
                add(
                    settingsCardScopeItem("notification-history") {
                        NotificationHistoryEntryCard(
                            itemCount = notificationHistoryCount,
                            listenerEnabled = notificationListenerEnabled,
                            outlinedLeadingIcons = true,
                            onClick = onOpenNotificationHistory,
                        )
                    },
                )
                add(
                    settingsCardScopeItem("otp-hub") {
                        OtpHubEntryCard(
                            outlinedLeadingIcons = true,
                            onClick = onOpenOtpHub,
                        )
                    },
                )
            },
        )
    }
}
