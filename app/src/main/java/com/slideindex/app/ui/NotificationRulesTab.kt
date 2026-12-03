package com.slideindex.app.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.notification.AppMatchMode
import com.slideindex.app.notification.NotificationFilterRule
import com.slideindex.app.notification.TextMatchMode
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.notificationrule.actionTypeLabel
import com.slideindex.app.ui.viewmodel.NotificationHistoryViewModel
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

fun LazyListScope.notificationRulesItems(
    rules: List<NotificationFilterRule>,
    viewModel: NotificationHistoryViewModel,
    onRemoveRule: (String) -> Unit,
    onSetRuleEnabled: (String, Boolean) -> Unit,
    onOpenRuleEditor: (String?) -> Unit,
) {
    item(key = "rules_section") {
        val context = LocalContext.current
        val exportChooserTitle = stringResource(R.string.notification_rule_export)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallTitle(
                text = stringResource(R.string.notification_rule_section_title),
                modifier = Modifier.weight(1f, fill = false),
            )
            TextButton(
                modifier = Modifier.padding(end = 28.dp),
                text = stringResource(R.string.notification_rule_export),
                onClick = {
                    val json = viewModel.exportRulesJson()
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_TEXT, json)
                    }
                    context.startActivity(Intent.createChooser(share, exportChooserTitle))
                },
            )
        }
    }
    if (rules.isEmpty()) {
        item(key = "rules_empty") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.notification_rule_empty),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
        }
    } else {
        groupedCardItems(
            keyPrefix = "notification-filter-rules",
            items = rules.map { rule ->
                CardItem(key = rule.id) {
                    NotificationRuleRowContent(
                        rule = rule.normalized(),
                        packageLabel = formatRulePackageLabel(rule.normalized(), viewModel),
                        onEnabledChange = { enabled -> onSetRuleEnabled(rule.id, enabled) },
                        onEdit = { onOpenRuleEditor(rule.id) },
                        onDelete = { onRemoveRule(rule.id) },
                    )
                }
            },
        )
    }
    item(key = "rules_bottom_spacer") {
        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
private fun formatRulePackageLabel(
    rule: NotificationFilterRule,
    viewModel: NotificationHistoryViewModel,
): String {
    return when (rule.appMode) {
        AppMatchMode.ALL -> stringResource(R.string.notification_rule_all_apps)
        AppMatchMode.INCLUDE, AppMatchMode.EXCLUDE -> {
            val prefix = when (rule.appMode) {
                AppMatchMode.INCLUDE -> stringResource(R.string.notification_rule_app_mode_include)
                AppMatchMode.EXCLUDE -> stringResource(R.string.notification_rule_app_mode_exclude)
                AppMatchMode.ALL -> ""
            }
            val names = rule.appTargets.map { it.packageName }
            if (names.isEmpty()) return prefix
            if (names.size == 1) {
                val pkg = names.first()
                val label = viewModel.ensureAppInfo(pkg)?.label
                return "$prefix: ${label ?: pkg}"
            }
            stringResource(R.string.notification_rule_selected_apps_count, names.size).let { count ->
                "$prefix $count"
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationRuleRowContent(
    rule: NotificationFilterRule,
    packageLabel: String,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = rule.displayName().ifBlank { stringResource(R.string.notification_rule_unnamed) },
                    style = MiuixTheme.textStyles.title4,
                    color = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDelete) {
                        MiuixSymbolIcon(
                            MiuixIcons.Symbol.Delete.at(430f),
                            contentDescription = stringResource(R.string.notification_rule_delete),
                            tint = MiuixTheme.colorScheme.error,
                        )
                    }
                    Switch(checked = rule.enabled, onCheckedChange = onEnabledChange)
                }
            }
            Text(
                text = stringResource(R.string.notification_rule_package_summary, packageLabel),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
            if (rule.textMode != TextMatchMode.ALL) {
                Text(
                    text = stringResource(R.string.notification_rule_text_summary, textModeLabel(rule.textMode)),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rule.actionEntries.forEach { action ->
                    Box(
                        modifier = Modifier
                            .squircleSurface(
                                color = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                                cornerRadius = 6.dp,
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = actionTypeLabel(action.type),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
    }
}

@Composable
private fun textModeLabel(mode: TextMatchMode): String = when (mode) {
    TextMatchMode.ALL -> stringResource(R.string.notification_rule_text_mode_all)
    TextMatchMode.CONTAIN_ANY -> stringResource(R.string.notification_rule_text_mode_contain_any)
    TextMatchMode.NOT_CONTAIN_ANY -> stringResource(R.string.notification_rule_text_mode_not_contain_any)
    TextMatchMode.CONTAIN_ALL -> stringResource(R.string.notification_rule_text_mode_contain_all)
    TextMatchMode.NOT_CONTAIN_ALL -> stringResource(R.string.notification_rule_text_mode_not_contain_all)
    TextMatchMode.CONTAIN_AND_NOT_CONTAIN -> stringResource(R.string.notification_rule_text_mode_contain_and_not)
    TextMatchMode.REGEX -> stringResource(R.string.notification_rule_text_mode_regex)
    TextMatchMode.ADVANCED -> stringResource(R.string.notification_rule_text_mode_advanced)
}
