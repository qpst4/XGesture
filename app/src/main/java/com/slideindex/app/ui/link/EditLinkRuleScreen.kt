package com.slideindex.app.ui.link

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.link.LinkDispatchResult
import com.slideindex.app.link.LinkDispatchRule
import com.slideindex.app.link.LinkDispatcher
import com.slideindex.app.link.LinkLauncher
import com.slideindex.app.link.LinkMatchType
import com.slideindex.app.link.LinkResolveStrategy
import com.slideindex.app.link.LinkRouteTrace
import com.slideindex.app.link.LinkRuleAction
import com.slideindex.app.link.LinkRuleIconStorage
import com.slideindex.app.link.LinkRuleRepository
import com.slideindex.app.ui.SegmentedControl
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.LocalMiuixSheetHeaderPadding
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.util.ExportedActivityInfo
import com.slideindex.app.util.PackageActivityResolver
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 链接分发规则沉浸式全屏编辑页面。
 *
 * 借鉴 LinkGo-X：
 * 1. 沉浸式全屏表单（彻底解决软键盘弹起对弹窗的挤压）；
 * 2. 顶栏「测试」按钮 + 实时仿真 BottomSheet（拿未保存草稿直接仿真推演与拉起验证）；
 * 3. 严格遵循 Miuix 12dp 统一基线与分组卡片体系。
 */
@Composable
fun EditLinkRuleScreen(
    ruleId: String? = null,
    /** 选择器「规则」模式带过来的原始链接：新规则默认按它的 host 命中。 */
    prefillUrl: String? = null,
    /** 选择器「规则」模式带过来的目标应用包名。 */
    prefillPackage: String? = null,
    /** 选择器「规则」模式带过来的目标应用名（拿来当规则名）。 */
    prefillLabel: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // 资源查询必须走 LocalResources：LocalContext 在配置变化后可能拿到过期的 Resources。
    val resources = LocalResources.current
    val resolveSectionTitle = stringResource(R.string.link_dispatch_rule_section_resolve)
    val redispatchSectionTitle = stringResource(R.string.link_dispatch_rule_section_redispatch)
    val scope = rememberCoroutineScope()

    var rules by remember { mutableStateOf<List<LinkDispatchRule>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        rules = LinkRuleRepository.loadRules(context)
        isLoaded = true
    }

    val originalRule = remember(rules, ruleId) {
        if (ruleId != null) rules.find { it.id == ruleId } else null
    }
    val prefillPattern = remember(prefillUrl) { prefillUrl?.let(::linkRulePrefillPattern).orEmpty() }

    var name by remember(originalRule, prefillLabel) {
        mutableStateOf(originalRule?.name ?: prefillLabel.orEmpty())
    }
    var pattern by remember(originalRule, prefillPattern) {
        mutableStateOf(originalRule?.pattern ?: prefillPattern)
    }
    var targetPackage by remember(originalRule, prefillPackage) {
        mutableStateOf(originalRule?.targetPackage ?: prefillPackage.orEmpty())
    }
    var component by remember(originalRule) { mutableStateOf(originalRule?.component.orEmpty()) }
    val templateState = rememberTextFieldState(originalRule?.template.orEmpty())
    LaunchedEffect(originalRule) {
        val initialTemplate = originalRule?.template.orEmpty()
        if (templateState.text.toString() != initialTemplate) {
            templateState.edit {
                replace(0, length, initialTemplate)
            }
        }
    }
    val template = templateState.text.toString()
    var extractPattern by remember(originalRule) { mutableStateOf(originalRule?.extractPattern.orEmpty()) }
    var ruleAction by remember(originalRule) {
        mutableStateOf(originalRule?.action ?: LinkRuleAction.OPEN_URL)
    }
    var preheatEnabled by remember(originalRule) {
        mutableStateOf(originalRule?.isPreheatEnabled == true)
    }
    // 规则胶囊触发时先把命中文字（按模板展开）写入剪贴板，Shell 动作可读 $CLIPBOARD。
    var writeClipboardOnLongPress by remember(originalRule) {
        mutableStateOf(originalRule?.writeClipboardOnLongPress == true)
    }
    var clipboardTemplate by remember(originalRule) {
        mutableStateOf(originalRule?.clipboardTemplate.orEmpty())
    }
    var preheatDelayText by remember(originalRule) {
        mutableStateOf(
            originalRule?.preheatDelayMillis
                ?.takeIf { it > 0L }
                ?.toString()
                .orEmpty()
        )
    }
    var matchType by remember(originalRule) { mutableStateOf(originalRule?.matchType ?: LinkMatchType.CONTAINS) }
    var textMultiMatch by remember(originalRule) {
        mutableStateOf(originalRule?.textMultiMatch == true)
    }
    var excludeFromRecents by remember(originalRule) { mutableStateOf(originalRule?.excludeFromRecents ?: false) }

    val initialResolveShort = remember(originalRule) { originalRule?.resolveShortLink == true }
    var resolveShortLink by remember(originalRule) { mutableStateOf(initialResolveShort) }
    var resolveStrategy by remember(originalRule) {
        val strat = originalRule?.resolveStrategy ?: LinkResolveStrategy.NONE
        mutableStateOf(if (strat == LinkResolveStrategy.NONE) LinkResolveStrategy.DIRECT else strat)
    }
    var isEnabled by remember(originalRule) { mutableStateOf(originalRule?.isEnabled ?: true) }

    var showAppPickerSheet by remember { mutableStateOf(false) }
    var showActivityPickerSheet by remember { mutableStateOf(false) }
    var showTestBottomSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    var iconType by remember(originalRule) { mutableStateOf(originalRule?.iconType ?: LinkDispatchRule.ICON_TYPE_DEFAULT) }
    var iconValue by remember(originalRule) { mutableStateOf(originalRule?.iconValue.orEmpty()) }
    var showAppIconPickerSheet by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val savedPath = LinkRuleIconStorage.saveIconFromUri(context, uri)
            if (savedPath != null) {
                iconType = LinkDispatchRule.ICON_TYPE_CUSTOM
                iconValue = savedPath
            }
        }
    }

    val chooseAppIconLabel = stringResource(R.string.link_edit_choose_app_icon)
    val pickImageFromGalleryLabel = stringResource(R.string.link_edit_pick_image_from_gallery)
    val restoreDefaultLabel = stringResource(R.string.link_edit_restore_default)
    val iconMenuEntry = remember(
        iconType,
        iconValue,
        chooseAppIconLabel,
        pickImageFromGalleryLabel,
        restoreDefaultLabel,
    ) {
        val isCustomized = iconType != LinkDispatchRule.ICON_TYPE_DEFAULT || iconValue.isNotBlank()
        DropdownEntry(
            items = buildList {
                add(
                    DropdownItem(
                        text = chooseAppIconLabel,
                        onClick = { showAppIconPickerSheet = true },
                    )
                )
                add(
                    DropdownItem(
                        text = pickImageFromGalleryLabel,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    )
                )
                if (isCustomized) {
                    add(
                        DropdownItem(
                            text = restoreDefaultLabel,
                            onClick = {
                                iconType = LinkDispatchRule.ICON_TYPE_DEFAULT
                                iconValue = ""
                            },
                        )
                    )
                }
            }
        )
    }

    var targetAppDisplayName by remember(targetPackage) {
        mutableStateOf(linkAppNameCache[targetPackage].orEmpty())
    }

    LaunchedEffect(targetPackage) {
        if (targetPackage.isBlank()) {
            targetAppDisplayName = ""
            return@LaunchedEffect
        }
        val cached = linkAppNameCache[targetPackage]
        if (!cached.isNullOrBlank()) {
            targetAppDisplayName = cached
            return@LaunchedEffect
        }
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(targetPackage, 0)).toString()
            }.getOrNull()
        }
        if (!resolved.isNullOrBlank()) {
            linkAppNameCache[targetPackage] = resolved
            targetAppDisplayName = resolved
        } else {
            targetAppDisplayName = targetPackage
        }
    }

    // 实时构造未保存的草稿规则供仿真测试使用
    val currentCandidateRule = remember(
        originalRule, name, pattern, targetPackage, component, template,
        extractPattern, matchType, textMultiMatch, excludeFromRecents, resolveShortLink,
        resolveStrategy, isEnabled, iconType, iconValue, ruleAction,
        preheatEnabled, preheatDelayText, writeClipboardOnLongPress, clipboardTemplate,
    ) {
        LinkDispatchRule(
            id = originalRule?.id ?: "draft_test",
            name = name.trim().ifEmpty { pattern.trim() },
            pattern = pattern.trim(),
            targetPackage = targetPackage.trim(),
            component = component.trim().takeIf { it.isNotEmpty() },
            template = template.trim().takeIf { it.isNotEmpty() },
            extractPattern = extractPattern.trim().takeIf { it.isNotEmpty() },
            matchType = matchType,
            excludeFromRecents = excludeFromRecents,
            resolveShortLink = resolveShortLink,
            resolveStrategy = effectiveStrategyFor(resolveShortLink, resolveStrategy),
            isEnabled = isEnabled,
            iconType = iconType,
            iconValue = iconValue,
            action = ruleAction,
            isPreheatEnabled = preheatEnabled,
            preheatDelayMillis = preheatDelayText.toLongOrNull()?.coerceIn(0, 10_000) ?: 0L,
            writeClipboardOnLongPress = writeClipboardOnLongPress,
            clipboardTemplate = clipboardTemplate.trim().takeIf { it.isNotEmpty() },
            textMultiMatch = textMultiMatch,
        )
    }

    fun handleSave() {
        val trimmedPattern = pattern.trim()
        if (trimmedPattern.isEmpty()) {
            Toast.makeText(context, resources.getString(R.string.link_edit_pattern_required), Toast.LENGTH_SHORT).show()
            return
        }
        val trimmedPkg = targetPackage.trim()
        val effectiveStrategy = effectiveStrategyFor(resolveShortLink, resolveStrategy)
        if (ruleAction != LinkRuleAction.OPEN_URL && template.isBlank()) {
            Toast.makeText(
                context,
                R.string.link_dispatch_shell_missing_command,
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        if (trimmedPkg.isEmpty() &&
            effectiveStrategy != LinkResolveStrategy.REDISPATCH &&
            ruleAction == LinkRuleAction.OPEN_URL
        ) {
            Toast.makeText(context, resources.getString(R.string.link_edit_target_app_required), Toast.LENGTH_SHORT).show()
            return
        }
        val ruleToSave = (originalRule ?: LinkDispatchRule(id = UUID.randomUUID().toString())).copy(
            name = name.trim().ifEmpty { trimmedPattern },
            pattern = trimmedPattern,
            targetPackage = trimmedPkg,
            component = component.trim().takeIf { it.isNotEmpty() },
            template = template.trim().takeIf { it.isNotEmpty() },
            extractPattern = extractPattern.trim().takeIf { it.isNotEmpty() },
            matchType = matchType,
            excludeFromRecents = excludeFromRecents,
            resolveShortLink = resolveShortLink,
            resolveStrategy = effectiveStrategy,
            isEnabled = isEnabled,
            iconType = iconType,
            iconValue = iconValue,
            action = ruleAction,
            isPreheatEnabled = preheatEnabled,
            preheatDelayMillis = preheatDelayText.toLongOrNull()?.coerceIn(0, 10_000) ?: 0L,
            writeClipboardOnLongPress = writeClipboardOnLongPress,
            clipboardTemplate = clipboardTemplate.trim().takeIf { it.isNotEmpty() },
            textMultiMatch = textMultiMatch,
        )
        scope.launch {
            LinkRuleRepository.updateRules(context) { list ->
                val idx = list.indexOfFirst { it.id == ruleToSave.id }
                if (idx >= 0) {
                    list.toMutableList().apply {
                        set(
                            idx,
                            ruleToSave.copy(
                                hitCount = list[idx].hitCount,
                                lastHitAt = list[idx].lastHitAt,
                                priority = list[idx].priority,
                            ),
                        )
                    }
                } else {
                    val nextPriority = (list.maxOfOrNull { it.priority } ?: -1) + 1
                    list + ruleToSave.copy(priority = nextPriority)
                }
            }
            Toast.makeText(context, resources.getString(R.string.link_edit_rule_saved), Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    SettingsScreenScaffold(
        title = if (originalRule == null) {
            stringResource(R.string.link_edit_new_rule)
        } else {
            stringResource(R.string.link_edit_edit_rule)
        },
        onBack = onBack,
        actions = {
            GlassIconButton(
                onClick = { showTestBottomSheet = true },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_science_lab),
                    contentDescription = stringResource(R.string.link_edit_test_rule),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
            GlassIconButton(
                onClick = { handleSave() },
            ) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Ok.at(305f),
                    contentDescription = stringResource(R.string.link_edit_save_rule),
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        },
    ) {
        // 1. 匹配条件
        settingsLazySmallTitle(
            key = "edit_rule_title_conditions",
            title = resources.getString(R.string.link_edit_match_conditions),
        )

        groupedCardItems(
            keyPrefix = "edit_rule_condition",
            items = buildList {
                add(CardItem("name") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MiuixGlassDropdownMenu(entry = iconMenuEntry) {
                                LinkRuleIcon(
                                    iconType = iconType,
                                    iconValue = iconValue,
                                    targetPackage = targetPackage,
                                    size = 56.dp,
                                    shape = RoundedCornerShape(14.dp),
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MiuixLabeledTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = stringResource(R.string.link_edit_rule_name),
                                    useLabelAsPlaceholder = false,
                                    singleLine = true,
                                )
                            }
                        }
                        MiuixText(
                            text = stringResource(R.string.link_edit_rule_name_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                })
                add(CardItem("match_type") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_edit_match_type),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        SegmentedControl(
                            items = listOf(LinkMatchType.CONTAINS, LinkMatchType.REGEX, LinkMatchType.EXACT),
                            selected = matchType,
                            labelRes = { type ->
                                when (type) {
                                    LinkMatchType.CONTAINS -> R.string.link_rule_match_contains
                                    LinkMatchType.REGEX -> R.string.link_rule_match_regex
                                    LinkMatchType.EXACT -> R.string.link_rule_match_exact
                                }
                            },
                            onSelect = { matchType = it },
                        )
                    }
                })
                add(CardItem("pattern") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        MiuixLabeledTextField(
                            value = pattern,
                            onValueChange = { pattern = it },
                            label = stringResource(R.string.link_edit_match_content),
                            useLabelAsPlaceholder = false,
                            singleLine = false,
                            minLines = 1,
                            maxLines = 8,
                        )
                        MiuixText(
                            text = stringResource(R.string.link_edit_pattern_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                })
                if (matchType == LinkMatchType.REGEX) {
                    add(CardItem("text_multi_match") {
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            title = stringResource(R.string.link_edit_text_multi_match),
                            summary = stringResource(R.string.link_edit_text_multi_match_summary),
                            onClick = { textMultiMatch = !textMultiMatch },
                            endActions = {
                                Switch(
                                    checked = textMultiMatch,
                                    onCheckedChange = { textMultiMatch = it },
                                )
                            },
                        )
                    })
                }
            },
        )

        // 2. 短链解析
        settingsLazySmallTitle(
            key = "edit_rule_title_resolve",
            title = resolveSectionTitle,
        )
        groupedCardItems(
            keyPrefix = "edit_rule_resolve",
            items = listOf(
                CardItem("resolve_short_link") {
                    BasicComponent(
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(R.string.link_edit_resolve_short_link),
                        summary = stringResource(R.string.link_edit_resolve_short_summary),
                        onClick = {
                            val next = !resolveShortLink
                            resolveShortLink = next
                            if (next && resolveStrategy == LinkResolveStrategy.NONE) {
                                resolveStrategy = LinkResolveStrategy.DIRECT
                            }
                        },
                        endActions = {
                            Switch(
                                checked = resolveShortLink,
                                onCheckedChange = { checked ->
                                    resolveShortLink = checked
                                    if (checked && resolveStrategy == LinkResolveStrategy.NONE) {
                                        resolveStrategy = LinkResolveStrategy.DIRECT
                                    }
                                },
                            )
                        },
                    )
                },
            ),
        )

        // 3. 重构模板 (可选)

        settingsLazySmallTitle(
            key = "edit_rule_title_template",
            title = resources.getString(R.string.link_edit_template_section),
        )

        val templateCardItems = buildList {
            add(
                CardItem("reconstruct_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // 1. 正则提取输入框
                        MiuixLabeledTextField(
                            value = extractPattern,
                            onValueChange = { extractPattern = it },
                            label = stringResource(R.string.link_edit_regex_extract),
                            useLabelAsPlaceholder = false,
                            singleLine = false,
                            minLines = 1,
                            maxLines = 6,
                        )

                        // 写入剪贴板（流程上先复制、再执行动作）
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                MiuixText(
                                    text = stringResource(
                                        R.string.link_edit_write_clipboard_long_press,
                                    ),
                                    style = MiuixTheme.textStyles.body1,
                                    fontWeight = FontWeight.Medium,
                                )
                                MiuixText(
                                    text = stringResource(
                                        R.string.link_edit_write_clipboard_long_press_desc,
                                    ),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Switch(
                                checked = writeClipboardOnLongPress,
                                onCheckedChange = { writeClipboardOnLongPress = it },
                            )
                        }
                        if (writeClipboardOnLongPress) {
                            MiuixLabeledTextField(
                                value = clipboardTemplate,
                                onValueChange = { clipboardTemplate = it },
                                label = stringResource(R.string.link_edit_clipboard_content),
                                useLabelAsPlaceholder = false,
                                singleLine = false,
                                minLines = 1,
                                maxLines = 4,
                            )
                            MiuixText(
                                text = stringResource(R.string.link_edit_clipboard_content_hint),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val clipVars = listOf(
                                    "{url}" to stringResource(R.string.link_edit_var_full_url),
                                    "{1}" to stringResource(
                                        R.string.link_edit_var_extract_group_1,
                                    ),
                                    "{2}" to stringResource(
                                        R.string.link_edit_var_extract_group_2,
                                    ),
                                    "{text}" to stringResource(
                                        R.string.link_edit_clipboard_var_text,
                                    ),
                                    "{date}" to stringResource(R.string.link_edit_clipboard_var_date),
                                    "{time}" to stringResource(R.string.link_edit_clipboard_var_time),
                                )
                                clipVars.forEach { (tag, label) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MiuixTheme.colorScheme.surface)
                                            .clickable { clipboardTemplate += tag }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            MiuixText(
                                                text = tag,
                                                style = MiuixTheme.textStyles.footnote2,
                                                fontFamily = FontFamily.Monospace,
                                                color = MiuixTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            MiuixText(
                                                text = label,
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. 动作：打开应用 / 执行 Shell
                        MiuixText(
                            text = stringResource(R.string.link_dispatch_rule_action_label),
                            style = MiuixTheme.textStyles.footnote2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        SegmentedControl(
                            items = listOf(LinkRuleAction.OPEN_URL, LinkRuleAction.RUN_SHELL),
                            selected = ruleAction,
                            labelRes = { action ->
                                when (action) {
                                    LinkRuleAction.OPEN_URL ->
                                        R.string.link_dispatch_rule_action_open
                                    LinkRuleAction.RUN_SHELL ->
                                        R.string.link_dispatch_rule_action_shell
                                    LinkRuleAction.OPEN_URL_AND_RUN_SHELL ->
                                        R.string.link_dispatch_rule_action_open_and_shell
                                }
                            },
                            onSelect = { ruleAction = it },
                        )

                        // 3. 重构链接 / Shell 命令输入框：同一个 template
                        MiuixLabeledTextField(
                            state = templateState,
                            label = if (ruleAction == LinkRuleAction.RUN_SHELL) {
                                stringResource(R.string.link_dispatch_rule_shell_command)
                            } else {
                                stringResource(R.string.link_edit_template_label)
                            },
                            useLabelAsPlaceholder = false,
                            singleLine = false,
                            minLines = 1,
                            maxLines = 8,
                        )
                        if (ruleAction == LinkRuleAction.RUN_SHELL) {
                            MiuixText(
                                text = stringResource(R.string.link_dispatch_rule_shell_hint),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        // 4. 变换后缀（LinkGo 原生规范）
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MiuixText(
                                text = stringResource(R.string.link_edit_transform_options),
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val transforms = listOf(
                                    "_url_enc" to stringResource(R.string.link_edit_transform_url_encode),
                                    "_url_dec" to stringResource(R.string.link_edit_transform_url_decode),
                                    "_b64_enc" to stringResource(R.string.link_edit_transform_b64_encode),
                                    "_b64_dec" to stringResource(R.string.link_edit_transform_b64_decode),
                                )
                                transforms.forEach { (tag, label) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MiuixTheme.colorScheme.surface)
                                            .border(
                                                0.5.dp,
                                                MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f),
                                                RoundedCornerShape(6.dp),
                                            )
                                            .clickable {
                                                templateState.edit {
                                                    val sel = selection
                                                    replace(sel.min, sel.max, tag)
                                                    selection = TextRange(sel.min + tag.length)
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            MiuixText(
                                                text = tag,
                                                style = MiuixTheme.textStyles.footnote2,
                                                fontFamily = FontFamily.Monospace,
                                                color = MiuixTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            MiuixText(
                                                text = label,
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4. 常用变量说明与点击快速插入
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MiuixText(
                                text = stringResource(R.string.link_edit_common_variables),
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val vars = listOf(
                                    "{url}" to stringResource(R.string.link_edit_var_full_url),
                                    "{1}" to stringResource(R.string.link_edit_var_extract_group_1),
                                    "{2}" to stringResource(R.string.link_edit_var_extract_group_2),
                                    "\$1" to stringResource(R.string.link_edit_var_regex_group_1),
                                    "\$2" to stringResource(R.string.link_edit_var_regex_group_2),
                                )
                                vars.forEach { (tag, desc) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MiuixTheme.colorScheme.surface)
                                            .border(
                                                0.5.dp,
                                                MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f),
                                                RoundedCornerShape(6.dp),
                                            )
                                            .clickable {
                                                templateState.edit {
                                                    val sel = selection
                                                    replace(sel.min, sel.max, tag)
                                                    val cursor = if (tag.startsWith("{") && tag.endsWith("}")) {
                                                        sel.min + tag.length - 1
                                                    } else {
                                                        sel.min + tag.length
                                                    }
                                                    selection = TextRange(cursor)
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            MiuixText(
                                                text = tag,
                                                style = MiuixTheme.textStyles.footnote2,
                                                fontFamily = FontFamily.Monospace,
                                                color = MiuixTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            MiuixText(
                                                text = desc,
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 5. 变量与变换详细说明面板
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.5f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            MiuixText(
                                text = stringResource(R.string.link_edit_variables_help),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                },
            )
        }

        groupedCardItems(
            keyPrefix = "edit_rule_template_group",
            items = templateCardItems,
        )

        // 4. 二次规则分发
        settingsLazySmallTitle(
            key = "edit_rule_title_redispatch",
            title = redispatchSectionTitle,
        )
        if (resolveStrategy == LinkResolveStrategy.REDISPATCH) {
            settingsLazySmallTitle(
                key = "edit_rule_title_bridge",
                title = resources.getString(R.string.link_edit_bridge_dispatch),
            )
            item(key = "edit_rule_bridge_note") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    outerHorizontalPadding = 12.dp,
                    color = MiuixTheme.colorScheme.surfaceContainer,
                ) {
                    MiuixText(
                        text = stringResource(R.string.link_edit_bridge_mode_note),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        groupedCardItems(
            keyPrefix = "edit_rule_redispatch",
            items = listOf(
                CardItem("redispatch") {
                    BasicComponent(
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(R.string.link_edit_redispatch),
                        summary = stringResource(R.string.link_edit_redispatch_summary),
                        onClick = {
                            resolveStrategy = if (resolveStrategy == LinkResolveStrategy.REDISPATCH) {
                                if (resolveShortLink) LinkResolveStrategy.DIRECT else LinkResolveStrategy.NONE
                            } else {
                                LinkResolveStrategy.REDISPATCH
                            }
                        },
                        endActions = {
                            Switch(
                                checked = resolveStrategy == LinkResolveStrategy.REDISPATCH,
                                onCheckedChange = { checked ->
                                    resolveStrategy = if (checked) {
                                        LinkResolveStrategy.REDISPATCH
                                    } else if (resolveShortLink) {
                                        LinkResolveStrategy.DIRECT
                                    } else {
                                        LinkResolveStrategy.NONE
                                    }
                                },
                            )
                        },
                    )
                },
            ),
        )

        // 6. 打开目标
        if (resolveStrategy != LinkResolveStrategy.REDISPATCH && ruleAction != LinkRuleAction.RUN_SHELL) {
        settingsLazySmallTitle(
            key = "edit_rule_title_target",
            title = resources.getString(R.string.link_edit_open_target),
        )

        val targetCardItems = buildList {
            add(
                CardItem("target_app") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MiuixLabeledTextField(
                            value = targetPackage,
                            onValueChange = { targetPackage = it },
                            label = stringResource(R.string.link_edit_target_package),
                            useLabelAsPlaceholder = false,
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { showAppPickerSheet = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Adjust,
                                        contentDescription = stringResource(R.string.link_edit_choose_app),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            },
                        )
                        MiuixText(
                            text = if (targetPackage.isBlank() && resolveShortLink && resolveStrategy == LinkResolveStrategy.REDISPATCH) {
                                stringResource(R.string.link_edit_no_target_redispatch_hint)
                            } else {
                                stringResource(R.string.link_edit_target_package_hint)
                            },
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                },
            )
            add(
                CardItem("target_component") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MiuixLabeledTextField(
                            value = component,
                            onValueChange = { component = it },
                            label = stringResource(R.string.link_edit_target_component),
                            useLabelAsPlaceholder = false,
                            singleLine = false,
                            minLines = 1,
                            maxLines = 4,
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        if (targetPackage.isNotBlank()) {
                                             showActivityPickerSheet = true
                                        } else {
                                             showAppPickerSheet = true
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Adjust,
                                        contentDescription = stringResource(R.string.link_edit_choose_activity),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            },
                        )
                        MiuixText(
                            text = stringResource(R.string.link_edit_component_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                },
            )
            add(
                CardItem("preheat") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                MiuixText(
                                    text = stringResource(R.string.link_dispatch_rule_preheat),
                                    style = MiuixTheme.textStyles.body1,
                                    fontWeight = FontWeight.Medium,
                                )
                                MiuixText(
                                    text = stringResource(R.string.link_dispatch_rule_preheat_desc),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Switch(
                                checked = preheatEnabled,
                                onCheckedChange = { preheatEnabled = it },
                            )
                        }
                        if (preheatEnabled) {
                            MiuixLabeledTextField(
                                value = preheatDelayText,
                                onValueChange = { value ->
                                    if (value.all { it.isDigit() }) preheatDelayText = value
                                },
                                label = stringResource(R.string.link_dispatch_rule_preheat_delay),
                                useLabelAsPlaceholder = false,
                                singleLine = true,
                            )
                            MiuixText(
                                text = stringResource(R.string.link_dispatch_rule_preheat_delay_hint),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                },
            )
            add(
                CardItem("exclude_from_recents") {
                    BasicComponent(
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(R.string.link_edit_exclude_from_recents),
                        summary = stringResource(R.string.link_edit_exclude_from_recents_summary),
                        onClick = { excludeFromRecents = !excludeFromRecents },
                        endActions = {
                            Switch(
                                checked = excludeFromRecents,
                                onCheckedChange = { excludeFromRecents = it },
                            )
                        },
                    )
                },
            )
        }

        groupedCardItems(
            keyPrefix = "edit_rule_target",
            items = targetCardItems,
        )
        }


    }

    // 目标应用选择弹窗
    LinkTargetAppPickerBottomSheet(
        show = showAppPickerSheet,
        selectedPackage = targetPackage,
        allowClearForRedispatch = resolveStrategy == LinkResolveStrategy.REDISPATCH,
        onDismissRequest = { showAppPickerSheet = false },
        onSelectApp = { pkg, appLabel ->
            if (pkg != targetPackage) {
                component = ""
            }
            targetPackage = pkg
            targetAppDisplayName = appLabel
            showAppPickerSheet = false
        },
    )

    // 规则头像：应用图标选择弹窗
    LinkTargetAppPickerBottomSheet(
        show = showAppIconPickerSheet,
        selectedPackage = if (iconType == LinkDispatchRule.ICON_TYPE_APP) iconValue else "",
        title = stringResource(R.string.link_edit_choose_app_icon),
        onDismissRequest = { showAppIconPickerSheet = false },
        onSelectApp = { pkg, _ ->
            iconType = LinkDispatchRule.ICON_TYPE_APP
            iconValue = pkg
            showAppIconPickerSheet = false
        },
    )

    // 目标活动选择弹窗
    LinkTargetActivityPickerBottomSheet(
        show = showActivityPickerSheet,
        packageName = targetPackage,
        selectedClassName = component,
        onDismissRequest = { showActivityPickerSheet = false },
        onSelectActivity = { chosenClass ->
            component = chosenClass
            showActivityPickerSheet = false
        },
    )

    // 顶栏实时仿真测试弹窗
    LinkRuleLiveTestBottomSheet(
        show = showTestBottomSheet,
        candidateRule = currentCandidateRule,
        onDismissRequest = { showTestBottomSheet = false },
    )

    // 删除确认弹窗
    MiuixConfirmDialog(
        show = showDeleteConfirmDialog && originalRule != null,
        title = stringResource(R.string.link_edit_delete_rule),
        message = stringResource(R.string.link_edit_delete_confirm_message, originalRule?.name.orEmpty()),
        onDismissRequest = { showDeleteConfirmDialog = false },
        confirmText = stringResource(R.string.link_edit_delete),
        dismissText = stringResource(R.string.link_edit_cancel),
        onConfirm = {
            showDeleteConfirmDialog = false
            originalRule?.let { rule ->
                scope.launch {
                    LinkRuleRepository.updateRules(context) { list ->
                        list.filterNot { it.id == rule.id }
                    }
                    Toast.makeText(context, resources.getString(R.string.link_dispatch_rule_deleted, rule.name), Toast.LENGTH_SHORT).show()
                    onBack()
                }
            }
        },
    )
}

/**
 * 规则实时仿真测试弹窗（拿未保存草稿直接仿真推演与拉起验证）。
 */
@Composable
internal fun LinkRuleLiveTestBottomSheet(
    show: Boolean,
    candidateRule: LinkDispatchRule? = null,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    var testUrl by remember(candidateRule?.pattern) {
        val initial = candidateRule?.pattern?.trim()?.trimStart('^') ?: ""
        mutableStateOf(
            if (initial.isBlank()) ""
            else if (initial.startsWith("http")) initial
            else "https://$initial"
        )
    }
    var traceResult by remember { mutableStateOf<LinkRouteTrace?>(null) }
    var isSimulating by remember { mutableStateOf(false) }

    LaunchedEffect(show, testUrl, candidateRule) {
        if (!show) return@LaunchedEffect
        val trimmed = testUrl.trim()
        if (trimmed.isBlank()) {
            traceResult = null
            isSimulating = false
            return@LaunchedEffect
        }
        // 每个键都重新路由会让面板内容在"结果↔加载"之间来回切，看着就是在闪。
        // 这里去抖 250ms：连续输入期间只保留上一次结果，停手后才更新。
        delay(250)
        isSimulating = true
        traceResult = withContext(Dispatchers.IO) {
            if (candidateRule != null) {
                LinkDispatcher.routeCandidateWithTrace(context, trimmed, candidateRule)
            } else {
                LinkDispatcher.routeWithTrace(context, trimmed)
            }
        }
        isSimulating = false
    }

    MiuixBottomSheet(
        show = show,
        title = if (candidateRule != null) {
            stringResource(R.string.link_edit_live_test_title)
        } else {
            stringResource(R.string.link_edit_rule_test_title)
        },
        onDismissRequest = onDismissRequest,
        scrollUnderHeader = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(LocalMiuixSheetHeaderPadding.current)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. 输入待测试的链接（支持多行自动撑大展开）
            MiuixLabeledTextField(
                value = testUrl,
                onValueChange = { testUrl = it },
                label = stringResource(R.string.link_edit_test_url_label),
                useLabelAsPlaceholder = false,
                singleLine = false,
                minLines = 1,
                maxLines = 5,
            )

            // 2. 双操作按钮（清空内容 / 粘贴最新，对标 LinkGo 12dp 大圆角与主次对比）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 清空内容（次级按钮：白底 + 细边框 + 蓝色内容）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .border(
                            width = 1.dp,
                            color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { testUrl = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.link_edit_clear_content),
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        MiuixText(
                            text = stringResource(R.string.link_edit_clear_content),
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }

                // 粘贴最新（主级按钮：Primary 实心蓝底 + 白色内容）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.primary)
                        .clickable {
                            val clipText = clipboardManager.getText()?.text
                            if (!clipText.isNullOrBlank()) {
                                testUrl = clipText.trim()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = stringResource(R.string.link_edit_paste_latest),
                            tint = MiuixTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        MiuixText(
                            text = stringResource(R.string.link_edit_paste_latest),
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            // 3. 仿真结果卡片流
            // 只有"还没有任何结果"时才用 loading 占据这块位置；有旧结果就继续显示旧结果，
            // 否则每输入一个字符高度就在"结果↔转圈"之间跳一次，看起来就是在闪。
            if (isSimulating && traceResult == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    MiuixText(text = stringResource(R.string.link_edit_testing), style = MiuixTheme.textStyles.footnote1)
                }
            } else {
                val trace = traceResult
                if (trace == null || testUrl.isBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_edit_test_url_hint),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                } else if (trace.finalResult is LinkDispatchResult.NoRule) {
                    // 完全未命中任何规则
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MiuixTheme.colorScheme.error.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    MiuixText(
                                        text = stringResource(R.string.link_edit_no_match),
                                        style = MiuixTheme.textStyles.footnote2,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.error,
                                    )
                                }
                                val currentRuleLabel = stringResource(R.string.link_edit_current_rule)
                                MiuixText(
                                    text = candidateRule?.name?.ifBlank { currentRuleLabel }
                                        ?: stringResource(R.string.link_edit_rule_library),
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            MiuixText(
                                text = if (candidateRule != null) {
                                    stringResource(R.string.link_edit_pattern_not_matched, candidateRule.pattern)
                                } else {
                                    stringResource(R.string.link_edit_no_rule_matched)
                                },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                } else {
                    val activeRule = candidateRule ?: (trace.finalResult as? LinkDispatchResult.Routed)?.rule
                    val firstStep = trace.steps.firstOrNull()

                    // 卡片 1：推演过程卡片（若有短链解析或命中规则）
                    if (activeRule != null || firstStep?.resolvedUrl != null || trace.steps.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .padding(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // 头部
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MiuixTheme.colorScheme.onSurface)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        MiuixText(
                                            text = if (activeRule != null) {
                                                if (candidateRule != null) {
                                                    stringResource(R.string.link_edit_current_rule)
                                                } else {
                                                    stringResource(R.string.link_edit_rule_hit)
                                                }
                                            } else {
                                                stringResource(R.string.link_edit_short_link_resolve)
                                            },
                                            style = MiuixTheme.textStyles.footnote2,
                                            fontWeight = FontWeight.Bold,
                                            color = MiuixTheme.colorScheme.surface,
                                        )
                                    }
                                    val matchedRuleLabel = stringResource(R.string.link_edit_matched_rule)
                                    MiuixText(
                                        text = activeRule?.name?.ifBlank { matchedRuleLabel }
                                            ?: stringResource(R.string.link_edit_short_link_redirect),
                                        style = MiuixTheme.textStyles.body2,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    val actionTag = when {
                                        activeRule?.resolveShortLink == true &&
                                            activeRule.resolveStrategy == LinkResolveStrategy.REDISPATCH ->
                                            stringResource(R.string.link_edit_action_resolve_and_redispatch)
                                        activeRule?.resolveShortLink == true ->
                                            stringResource(R.string.link_edit_action_resolve)
                                        !activeRule?.template.isNullOrBlank() ->
                                            stringResource(R.string.link_edit_action_rewrite)
                                        else -> stringResource(R.string.link_edit_action_direct)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MiuixTheme.colorScheme.surface)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        MiuixText(
                                            text = actionTag,
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }

                                // 原始链接
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    MiuixText(
                                        text = stringResource(R.string.link_edit_original_url),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    MiuixText(text = testUrl, style = MiuixTheme.textStyles.footnote1, fontFamily = FontFamily.Monospace)
                                }

                                // HTTP 解析结果（若有）
                                if (firstStep?.resolvedUrl != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MiuixText(
                                            text = stringResource(R.string.link_edit_label_http_resolved),
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                        ) {
                                            MiuixText(
                                                text = firstStep.resolvedUrl,
                                                style = MiuixTheme.textStyles.footnote1,
                                                fontFamily = FontFamily.Monospace,
                                                color = MiuixTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }

                                // 模板改写指示（若有）
                                if (!activeRule?.template.isNullOrBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            MiuixText(
                                                text = "● ${activeRule.template}",
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.primary,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(MiuixTheme.colorScheme.surface),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ArrowDownward,
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        val candidateOutputUrl = when (val res = trace.finalResult) {
                                            is LinkDispatchResult.Routed -> if (activeRule.resolveStrategy == LinkResolveStrategy.REDISPATCH) {
                                                res.inputUrl
                                            } else {
                                                res.url
                                            }
                                            is LinkDispatchResult.SystemDefault -> if (activeRule.resolveStrategy == LinkResolveStrategy.REDISPATCH) {
                                                res.inputUrl
                                            } else {
                                                res.url
                                            }
                                            else -> firstStep?.resolvedUrl ?: testUrl
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MiuixTheme.colorScheme.surface)
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                        ) {
                                            MiuixText(
                                                text = candidateOutputUrl,
                                                style = MiuixTheme.textStyles.footnote1,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 卡片 2：最终匹配 / 落地结果（独立卡片，无论命中 App 还是默认浏览器均展示）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            when (val res = trace.finalResult) {
                                is LinkDispatchResult.Routed -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MiuixTheme.colorScheme.onSurface)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            MiuixText(
                                                text = stringResource(R.string.link_edit_final_match),
                                                style = MiuixTheme.textStyles.footnote2,
                                                fontWeight = FontWeight.Bold,
                                                color = MiuixTheme.colorScheme.surface,
                                            )
                                        }
                                        val appName = linkAppNameCache[res.rule.targetPackage].orEmpty().ifBlank { res.rule.targetPackage }
                                        MiuixText(text = appName, style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Bold)
                                    }

                                    // 输入链接
                                    val isUrlChanged = res.inputUrl.isNotBlank() && res.inputUrl != testUrl
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        MiuixText(
                                            text = if (isUrlChanged) {
                                                stringResource(R.string.link_edit_input_url_after_resolve)
                                            } else {
                                                stringResource(R.string.link_edit_input_url)
                                            },
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        MiuixText(
                                            text = if (res.inputUrl.isNotBlank()) res.inputUrl else testUrl,
                                            style = MiuixTheme.textStyles.footnote1,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }

                                    // 目标应用卡片行
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp),
                                    ) {
                                        LinkAppIcon(packageName = res.rule.targetPackage, size = 38.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                val displayName = linkAppNameCache[res.rule.targetPackage].orEmpty().ifBlank { res.rule.targetPackage }
                                                MiuixText(
                                                    text = displayName,
                                                    style = MiuixTheme.textStyles.body1,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                if (res.rule.excludeFromRecents) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                                    ) {
                                                        MiuixText(
                                                            text = stringResource(R.string.link_edit_exclude_from_recents),
                                                            style = MiuixTheme.textStyles.footnote2,
                                                            color = MiuixTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                            MiuixText(
                                                text = res.rule.targetPackage,
                                                style = MiuixTheme.textStyles.footnote2,
                                                fontFamily = FontFamily.Monospace,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }

                                    // 最终跳转地址
                                    Column(modifier = Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MiuixText(
                                            text = stringResource(R.string.link_edit_final_url),
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MiuixTheme.colorScheme.surface)
                                                .padding(8.dp),
                                        ) {
                                            MiuixText(
                                                text = res.url,
                                                style = MiuixTheme.textStyles.footnote1,
                                                fontFamily = FontFamily.Monospace,
                                                color = MiuixTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                                is LinkDispatchResult.SystemDefault -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MiuixTheme.colorScheme.onSurface)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            MiuixText(
                                                text = stringResource(R.string.link_edit_final_match),
                                                style = MiuixTheme.textStyles.footnote2,
                                                fontWeight = FontWeight.Bold,
                                                color = MiuixTheme.colorScheme.surface,
                                            )
                                        }
                                        MiuixText(
                                            text = stringResource(R.string.link_edit_default_browser),
                                            style = MiuixTheme.textStyles.body2,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }

                                    // 输入链接
                                    val isUrlChanged = res.inputUrl.isNotBlank() && res.inputUrl != testUrl
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        MiuixText(
                                            text = if (isUrlChanged) {
                                                stringResource(R.string.link_edit_input_url_after_resolve)
                                            } else {
                                                stringResource(R.string.link_edit_input_url)
                                            },
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        MiuixText(
                                            text = if (res.inputUrl.isNotBlank()) res.inputUrl else testUrl,
                                            style = MiuixTheme.textStyles.footnote1,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }

                                    // 浅蓝卡片（1:1 还原 LinkGo 提示框）
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(androidx.compose.ui.graphics.Color(0xFFEFF4FE))
                                            .padding(12.dp),
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(
                                                    imageVector = Icons.Default.HelpOutline,
                                                    contentDescription = null,
                                                    tint = androidx.compose.ui.graphics.Color(0xFF2E63FF),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                MiuixText(
                                                    text = stringResource(R.string.link_edit_no_downstream_rule),
                                                    style = MiuixTheme.textStyles.footnote1,
                                                    fontWeight = FontWeight.Bold,
                                                    color = androidx.compose.ui.graphics.Color(0xFF2E63FF),
                                                )
                                            }
                                            MiuixText(
                                                text = stringResource(R.string.link_edit_no_subsequent_handler),
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = androidx.compose.ui.graphics.Color(0xFF334A70),
                                                lineHeight = 16.sp,
                                            )
                                        }
                                    }
                                }
                                is LinkDispatchResult.Exempted -> {
                                    MiuixText(
                                        text = stringResource(R.string.link_edit_domain_exempted, res.domain),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                LinkDispatchResult.Failed -> {
                                    MiuixText(
                                        text = stringResource(R.string.link_edit_dispatch_failed),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.error,
                                    )
                                }
                                else -> {}
                            }
                        }
                    }
                }
            }

            // 4. 执行最终跳转测试大按钮（对标 LinkGo 底部纯蓝圆角矩形 + 外部跳转图标）
            val canLaunch = testUrl.isNotBlank() && traceResult != null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canLaunch) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.primary.copy(alpha = 0.4f))
                    .clickable(enabled = canLaunch) {
                        val finalResult = traceResult?.finalResult
                        if (finalResult is LinkDispatchResult.Routed) {
                            scope.launch {
                                LinkLauncher.openRouted(
                                    context = context,
                                    rawUrl = testUrl,
                                    result = finalResult,
                                    steps = traceResult?.steps.orEmpty(),
                                )
                            }
                        } else {
                            val finalUrl = when (finalResult) {
                                is LinkDispatchResult.SystemDefault -> finalResult.url
                                else -> traceResult?.steps?.firstOrNull()?.resolvedUrl ?: testUrl
                            }
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }.onFailure {
                                Toast.makeText(context, resources.getString(R.string.link_edit_no_app_for_link), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = stringResource(R.string.link_edit_run_final_jump_test),
                        tint = MiuixTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    MiuixText(
                        text = stringResource(R.string.link_edit_run_final_jump_test),
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

/**
 * 目标 Activity (活动) 选择弹窗（带「未导出 / 需提权」警示胶囊）。
 */
@Composable
private fun LinkTargetActivityPickerBottomSheet(
    show: Boolean,
    packageName: String,
    selectedClassName: String,
    onDismissRequest: () -> Unit,
    onSelectActivity: (String) -> Unit,
) {
    val context = LocalContext.current
    var activities by remember(packageName) { mutableStateOf<List<ExportedActivityInfo>>(emptyList()) }
    var loading by remember(packageName) { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(packageName, show) {
        if (show && packageName.isNotBlank()) {
            loading = true
            activities = withContext(Dispatchers.IO) {
                PackageActivityResolver.listActivities(context, packageName)
            }
            loading = false
        }
    }

    val filtered = remember(activities, query) {
        if (query.isBlank()) activities
        else PackageActivityResolver.searchActivities(activities, query)
    }

    MiuixBottomSheet(
        show = show,
        title = stringResource(R.string.link_edit_choose_target_activity),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 搜索框
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            ) {
                MiuixLabeledTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(R.string.link_edit_search_activity),
                    useLabelAsPlaceholder = false,
                    singleLine = true,
                )
            }

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixText(
                        text = if (activities.isEmpty()) {
                            stringResource(R.string.link_edit_app_has_no_activity)
                        } else {
                            stringResource(R.string.link_edit_no_matching_activity)
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.85f),
                ) {
                    items(filtered, key = { it.className }) { act ->
                        val isSelected = act.className == selectedClassName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) MiuixTheme.colorScheme.primary.copy(alpha = 0.08f)
                                    else MiuixTheme.colorScheme.surface
                                )
                                .clickable {
                                    onSelectActivity(act.className)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MiuixText(
                                        text = act.label.ifBlank { act.className.substringAfterLast('.') },
                                        style = MiuixTheme.textStyles.body1,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    // 未导出标签（需 Shizuku/Root 提权）
                                    if (!act.exported) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MiuixTheme.colorScheme.error.copy(alpha = 0.12f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            MiuixText(
                                                text = stringResource(R.string.link_edit_not_exported),
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.error,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    } else if (act.launcherEntry) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            MiuixText(
                                                text = stringResource(R.string.link_edit_launcher_entry),
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.primary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                                MiuixText(
                                    text = act.className,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun effectiveStrategyFor(
    resolveShortLink: Boolean,
    strategy: LinkResolveStrategy,
): LinkResolveStrategy = when {
    strategy == LinkResolveStrategy.REDISPATCH -> LinkResolveStrategy.REDISPATCH
    resolveShortLink && strategy == LinkResolveStrategy.NONE -> LinkResolveStrategy.DIRECT
    resolveShortLink -> strategy
    else -> LinkResolveStrategy.NONE
}

/**
 * 从选择器带过来的链接推导默认命中模式。
 *
 * 规则默认按 CONTAINS 匹配整条 URL，host 是它的子串，所以「这个站点 → 这个应用」
 * 用 host 最稳；解析不出 host（自定义 scheme / 纯文本）时退回整条链接。
 */
private fun linkRulePrefillPattern(url: String): String =
    runCatching { Uri.parse(url).host }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: url
