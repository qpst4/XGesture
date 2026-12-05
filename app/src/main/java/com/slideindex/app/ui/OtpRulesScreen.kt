package com.slideindex.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.otp.OtpMatchRule
import com.slideindex.app.otp.VerificationCodeExtractor
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixSettingsFab
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold
import com.slideindex.app.ui.settings.components.SettingExpandableRow
import com.slideindex.app.ui.settings.components.SettingsHintText
import com.slideindex.app.ui.settings.components.SettingsLabeledTextFieldRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 验证码提取规则：测试入口 + 统一规则表 + 高级兜底词表。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OtpRulesScreen(
    settings: AppSettings,
    officialRules: List<OtpMatchRule>,
    onBack: () -> Unit,
    onRefreshOfficialRules: () -> Unit,
    onOfficialRuleEnabledChange: (String, Boolean) -> Unit,
    onUserRulesChange: (List<OtpMatchRule>) -> Unit,
    onKeywordsRegexChange: (String) -> Unit,
    onExportRules: () -> Unit,
    onImportRules: () -> Unit,
) {
    var showTestDialog by rememberSaveable { mutableStateOf(false) }
    var showRulesMenu by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<OtpMatchRule?>(null) }
    var keywordsExpanded by rememberSaveable { mutableStateOf(false) }
    val keywordsText = remember(settings.otpKeywordsRegex) { mutableStateOf(settings.otpKeywordsRegex) }

    val advancedItems = listOf(
        settingsCardScopeItem("fallback-keywords") {
            // 共享折叠卡：点击行展开，箭头旋转、内容同卡内动画展开。
            SettingExpandableRow(
                title = stringResource(R.string.otp_keywords_fallback_entry_title),
                subtitle = stringResource(R.string.otp_keywords_fallback_entry_desc),
                expanded = keywordsExpanded,
                onExpandedChange = { keywordsExpanded = it },
            ) {
                SettingsLabeledTextFieldRow(
                    key = "fallback-keywords-input",
                    label = stringResource(R.string.otp_keywords_regex_label),
                    value = keywordsText.value,
                    onValueChange = { keywordsText.value = it },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 6,
                )
                SettingsHintText(stringResource(R.string.otp_keywords_regex_hint))
                BasicComponent(
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(R.string.otp_keywords_save),
                    summary = stringResource(R.string.otp_keywords_save_desc),
                    onClick = { onKeywordsRegexChange(keywordsText.value) },
                    endActions = {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        )
                    },
                )
                BasicComponent(
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(R.string.otp_keywords_reset),
                    summary = stringResource(R.string.otp_keywords_reset_desc),
                    onClick = {
                        val defaultRegex = VerificationCodeExtractor.DEFAULT_KEYWORDS_REGEX
                        keywordsText.value = defaultRegex
                        onKeywordsRegexChange(defaultRegex)
                    },
                    endActions = {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        )
                    },
                )
            }
        },
    )
    val advancedTitle = stringResource(R.string.otp_advanced_section)
    // 菜单项要在 composable 上下文里建好再传进去：LazyListScope 的 content 里取不到 stringResource。
    val rulesMenuItems = listOf(
        DropdownItem(
            text = stringResource(R.string.otp_rules_export),
            onClick = { onExportRules() },
        ),
        DropdownItem(
            text = stringResource(R.string.otp_rules_import),
            onClick = { onImportRules() },
        ),
        DropdownItem(
            text = stringResource(R.string.otp_rules_refresh),
            onClick = { onRefreshOfficialRules() },
        ),
    )

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.otp_match_rules_entry_title),
        subtitle = stringResource(R.string.otp_match_rules_entry_desc),
        onBack = onBack,
        floatingActionButton = {
            MiuixSettingsFab(
                onClick = {
                    editingRule = null
                    showEditor = true
                },
                icon = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.otp_rules_add),
            )
        },
    ) {
        otpRulesListItems(
            embeddedInHub = true,
            officialRules = officialRules,
            userRules = settings.otpUserMatchRules,
            disabledOfficialRuleIds = settings.otpDisabledOfficialRuleIds,
            onOfficialRuleEnabledChange = onOfficialRuleEnabledChange,
            onUserRulesChange = onUserRulesChange,
            onShowTestDialog = { showTestDialog = true },
            onEditRule = { rule ->
                editingRule = rule
                showEditor = true
            },
            onCopyOfficialRule = { rule ->
                onUserRulesChange(
                    settings.otpUserMatchRules +
                        rule.copy(id = java.util.UUID.randomUUID().toString(), isOfficial = false),
                )
            },
            rulesMenuItems = rulesMenuItems,
        )
        settingsLazySmallTitle(key = "otp_advanced_section", title = advancedTitle)
        groupedCardItems(keyPrefix = "otp-advanced", animateItems = true, items = advancedItems)
    }

    if (showTestDialog) {
        OtpTestDialogHost(
            settings = settings,
            officialRules = officialRules,
            keywordsRegex = keywordsText.value,
            onDismiss = { showTestDialog = false },
        )
    }
    OtpRuleEditorDialog(
        show = showEditor,
        initialRule = editingRule,
            keywordsRegex = keywordsText.value,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                val updated = if (editingRule != null) {
                    settings.otpUserMatchRules.map { if (it.id == saved.id) saved else it }
                } else {
                    settings.otpUserMatchRules + saved
                }
                onUserRulesChange(updated)
                showEditor = false
            },
            onDismissFinished = { editingRule = null },
        )
}
