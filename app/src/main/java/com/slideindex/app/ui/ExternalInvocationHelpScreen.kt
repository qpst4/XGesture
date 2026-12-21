@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Shortcut
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.external.AppLinks
import com.slideindex.app.external.ExternalInvocationCatalog
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.settings.components.MiuixNavigationRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle

@Composable
fun ExternalInvocationHelpScreen(
    onOpenLauncherShortcutMenu: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.external_invocation_copied)
    val hintText = stringResource(R.string.external_invocation_hint)
    val queryHintText = stringResource(R.string.external_invocation_query_hint)
    val deeplinkSectionTitle = stringResource(R.string.external_invocation_deeplink_section)
    val actionLinkSectionTitle = stringResource(R.string.external_invocation_action_link_section)
    val actionLinkHintText = stringResource(R.string.external_invocation_action_link_hint)
    val actionSectionTitle = stringResource(R.string.external_invocation_action_section)
    val actionHintText = stringResource(R.string.external_invocation_action_hint)
    var showLinkGenerator by remember { mutableStateOf(false) }
    var generatedTypeName by remember { mutableStateOf(GestureActionType.BACK.name) }
    var generatedPayload by remember { mutableStateOf("") }
    val generatedType = GestureActionType.entries.firstOrNull {
        it.name.equals(generatedTypeName.trim(), ignoreCase = true)
    }
    val generatedLink = generatedType?.let { AppLinks.actionUriString(it.name, generatedPayload) }.orEmpty()

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.external_invocation_title),
        pageHint = stringResource(R.string.external_invocation_entry_desc),
        onBack = onBack
    ) {
        settingsLazyTipCard(
            key = "external_invocation_hint",
            text = hintText
        )
        settingsLazyTipCard(
            key = "external_invocation_query_hint",
            text = queryHintText
        )

        groupedCardItems(
            keyPrefix = "external_invocation_launcher_shortcut",
            items = listOf(
                settingsCardScopeItem("launcher-shortcut-menu") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                Icons.AutoMirrored.Filled.Shortcut,
                                contentDescription = label,
                            )
                        },
                        title = stringResource(R.string.launcher_shortcut_menu_entry_title),
                        subtitle = stringResource(R.string.launcher_shortcut_menu_entry_desc),
                        onClick = onOpenLauncherShortcutMenu,
                    )
                },
            ),
        )

        settingsLazySmallTitle(
            key = "external_invocation_deeplink_section",
            title = deeplinkSectionTitle
        )
        groupedCardItems(
            keyPrefix = "external_invocation_deeplink",
            items = ExternalInvocationCatalog.deeplinks.map { entry ->
                settingsCardScopeItem("deeplink-${entry.path}") {
                    ExternalInvocationDeeplinkRow(
                        entry = entry,
                        copiedMessage = copiedMessage
                    )
                }
            }
        )

        settingsLazySmallTitle(
            key = "external_invocation_action_link_section",
            title = actionLinkSectionTitle
        )
        settingsLazyTipCard(
            key = "external_invocation_action_link_hint",
            text = actionLinkHintText
        )
        groupedCardItems(
            keyPrefix = "external_invocation_action_link",
            items = buildList {
                add(
                    settingsCardScopeItem("action-link-generator") {
                        SettingNavigationRow(
                            icon = { label -> Icon(Icons.Outlined.Link, contentDescription = label) },
                            title = stringResource(R.string.external_invocation_generate_link_title),
                            subtitle = stringResource(R.string.external_invocation_generate_link_desc),
                            onClick = { showLinkGenerator = true },
                        )
                    },
                )
                ExternalInvocationCatalog.actionLinkExamples().forEachIndexed { index, (titleRes, uri) ->
                    add(
                        settingsCardScopeItem("action-link-$index") {
                            ExternalInvocationCopyRow(
                                title = stringResource(titleRes),
                                subtitle = uri,
                                copyText = uri,
                                copiedMessage = copiedMessage
                            )
                        },
                    )
                }
            },
        )

        settingsLazySmallTitle(
            key = "external_invocation_action_section",
            title = actionSectionTitle
        )
        settingsLazyTipCard(
            key = "external_invocation_action_hint",
            text = actionHintText
        )
        groupedCardItems(
            keyPrefix = "external_invocation_action",
            items = ExternalInvocationCatalog.actions.map { entry ->
                settingsCardScopeItem("action-${entry.action}") {
                    ExternalInvocationActionRow(
                        entry = entry,
                        copiedMessage = copiedMessage
                    )
                }
            }
        )
    }

    MiuixAdaptiveDialog(
        show = showLinkGenerator,
        title = stringResource(R.string.external_invocation_generate_link_title),
        summary = stringResource(R.string.external_invocation_generate_link_desc),
        onDismissRequest = { showLinkGenerator = false },
        actions = listOf(
            MiuixDialogAction(
                text = stringResource(R.string.cancel),
                onClick = { showLinkGenerator = false },
            ),
            MiuixDialogAction(
                text = stringResource(R.string.external_invocation_copy_link),
                primary = true,
                onClick = {
                    if (generatedLink.isNotEmpty()) {
                        copyToClipboard(context, generatedLink)
                        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                    }
                },
            ),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MiuixLabeledTextField(
                value = generatedTypeName,
                onValueChange = { generatedTypeName = it },
                label = stringResource(R.string.external_invocation_action_type_label),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(12.dp))
            MiuixLabeledTextField(
                value = generatedPayload,
                onValueChange = { generatedPayload = it },
                label = stringResource(R.string.external_invocation_payload_label),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (generatedType == null) {
                    stringResource(R.string.external_invocation_action_type_invalid)
                } else {
                    generatedLink
                },
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCardScope.ExternalInvocationDeeplinkRow(
    entry: ExternalInvocationCatalog.DeeplinkEntry,
    copiedMessage: String
) {
    val uri = ExternalInvocationCatalog.deeplinkUri(entry.path)
    val title = stringResource(entry.titleRes)
    val description = stringResource(entry.descriptionRes)
    val subtitle = buildString {
        append(description)
        append('\n')
        append(uri)
        if (entry.supportsQuery) {
            append('\n')
            val keywordExample = stringResource(R.string.external_invocation_keyword_example).trim().trim('"', '«', '»')
            append(stringResource(R.string.external_invocation_query_example, "${QUERY_PARAM}=$keywordExample"))
        }
    }
    ExternalInvocationCopyRow(
        title = title,
        subtitle = subtitle,
        copyText = uri,
        copiedMessage = copiedMessage
    )
}

@Composable
private fun SettingsCardScope.ExternalInvocationActionRow(
    entry: ExternalInvocationCatalog.ActionEntry,
    copiedMessage: String
) {
    val context = LocalContext.current
    val title = stringResource(entry.titleRes)
    val description = stringResource(entry.descriptionRes)
    val adbCommand = ExternalInvocationCatalog.adbActionCommand(context, entry)
    val subtitle = buildString {
        append(description)
        append('\n')
        append(entry.action)
        append('\n')
        append(stringResource(R.string.external_invocation_action_component, entry.componentClass))
        if (entry.supportsQuery) {
            append('\n')
            append(stringResource(R.string.external_invocation_action_query_extra, QUERY_PARAM))
        }
    }
    ExternalInvocationCopyRow(
        title = title,
        subtitle = subtitle,
        copyText = adbCommand,
        copiedMessage = copiedMessage
    )
}

@Composable
private fun SettingsCardScope.ExternalInvocationCopyRow(
    title: String,
    subtitle: String,
    copyText: String,
    copiedMessage: String
) {
    val context = LocalContext.current
    MiuixNavigationRow(
        title = title,
        summary = subtitle,
        onClick = {
            copyToClipboard(context, copyText)
            Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
        },
        rowKey = copyText
    )
}

@Composable
fun SettingsCardScope.ExternalInvocationEntryCard(onClick: () -> Unit) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Link", contentDescription = label) },
        title = stringResource(R.string.external_invocation_entry_title),
        subtitle = stringResource(R.string.external_invocation_entry_desc),
        onClick = onClick
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("external_invocation", text))
}

private const val QUERY_PARAM = ExternalInvocationCatalog.QUERY_PARAM
