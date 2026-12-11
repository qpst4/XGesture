package com.slideindex.app.ui.link

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.link.LinkConfigBackup
import com.slideindex.app.link.LinkConfigCodec
import com.slideindex.app.link.LinkConfigTransfer
import com.slideindex.app.link.LinkDispatchRule
import com.slideindex.app.link.LinkMatchType
import com.slideindex.app.link.LinkRuleAction
import com.slideindex.app.link.LinkResolveStrategy
import com.slideindex.app.link.LinkRuleRepository
import com.slideindex.app.ui.components.reorderable.ReorderableCollectionItemScope
import com.slideindex.app.ui.components.reorderable.ReorderableItem
import com.slideindex.app.ui.components.reorderable.rememberReorderableLazyListState
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSettingsFab
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffoldWithExpandableSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Backup
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 链接分发规则独立管理页面：
 * 1. 严格按「分发规则 (短链重分发)」在最上方与「跳转规则 (应用直达)」在下方两级分类展示；
 * 2. 分组小标题显式指定 textColor = MiuixTheme.colorScheme.primary，恢复纯正天蓝色；
 * 3. 拖拽排序完全对齐 LinkGo：日常长按卡片进入编辑模式后，右侧 Switch 开关变为三道杠拖拽手柄直接拖拽；
 * 4. 每个规则项均为独立的带上下大圆角卡片（isFirst = true, isLast = true）；
 * 5. 彻底消除图标周围的灰暗底色剪影；
 * 6. 顶栏三点菜单采用毛玻璃圆形容器驱动，解决空 IconButton 拦截点击导致无法弹出的 Bug。
 */
@Composable
fun LinkRulesScreen(
    onBack: () -> Unit,
    onNavigateToEditRule: (String?) -> Unit,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToExtractionRules: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val rules by LinkRuleRepository.observeRules(context).collectAsStateWithLifecycle(initialValue = emptyList())
    val extracts by LinkRuleRepository.observeExtractPatterns(context).collectAsStateWithLifecycle(initialValue = emptyList())
    var isReorderMode by rememberSaveable { mutableStateOf(false) }

    // 规范化：短链重分发规则置顶，应用直达规则在后
    fun normalizeRuleOrder(raw: List<LinkDispatchRule>): List<LinkDispatchRule> {
        val (dispatch, redirect) = raw.partition { it.resolveStrategy == LinkResolveStrategy.REDISPATCH }
        return dispatch + redirect
    }

    var localRules by remember(rules) { mutableStateOf(normalizeRuleOrder(rules)) }
    LaunchedEffect(rules) {
        // 排序模式下禁止外部异步更新冲刷打断当前的拖拽内存队列
        if (!isReorderMode) {
            localRules = normalizeRuleOrder(rules)
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    val lazyListState = rememberLazyListState()

    // 采用工程内置的 sh.calvin.reorderable 拖拽重排控制器（同组内平滑重排，不跨组乱序）
    val reorderableLazyListState = rememberReorderableLazyListState(lazyListState = lazyListState) { from, to ->
        val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
        val toKey = to.key as? String ?: return@rememberReorderableLazyListState
        val fromRule = localRules.firstOrNull { it.id == fromKey } ?: return@rememberReorderableLazyListState
        val toRule = localRules.firstOrNull { it.id == toKey } ?: return@rememberReorderableLazyListState
        val fromIsDispatch = fromRule.resolveStrategy == LinkResolveStrategy.REDISPATCH
        val toIsDispatch = toRule.resolveStrategy == LinkResolveStrategy.REDISPATCH
        // 严格限制：短链重分发只在短链内部换位，应用直达只在直达内部换位
        if (fromIsDispatch != toIsDispatch) return@rememberReorderableLazyListState
        val fromIdx = localRules.indexOfFirst { it.id == fromKey }
        val toIdx = localRules.indexOfFirst { it.id == toKey }
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
            val mutable = localRules.toMutableList()
            val item = mutable.removeAt(fromIdx)
            mutable.add(toIdx, item)
            localRules = mutable
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val onDragSave: () -> Unit = {
        val reordered = localRules.mapIndexed { idx, r -> r.copy(priority = idx) }
        scope.launch {
            LinkRuleRepository.updateRules(context) { reordered }
        }
    }

    var showBuiltinImportDialog by remember { mutableStateOf(false) }
    var clipboardParsedBackup by remember { mutableStateOf<LinkConfigBackup?>(null) }
    var clipboardPreviewVisible by remember { mutableStateOf(false) }
    var showLiveTestSheet by remember { mutableStateOf(false) }
    var showDataManagementSheet by remember { mutableStateOf(false) }
    var showManualImportDialog by remember { mutableStateOf(false) }
    var manualImportText by remember { mutableStateOf("") }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    var pendingExportRules by remember { mutableStateOf<List<LinkDispatchRule>?>(null) }
    var pendingLinkBackup by remember { mutableStateOf<LinkConfigBackup?>(null) }
    var previewVisible by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }

    fun exitSelectionMode(saveOrder: Boolean = true) {
        isReorderMode = false
        selectedIds.clear()
        if (saveOrder) onDragSave()
    }

    fun importText(text: String) {
        val backup = LinkConfigTransfer.parseText(text)
        if (backup == null) {
            Toast.makeText(context, resources.getString(R.string.link_rules_nothing_to_import), Toast.LENGTH_SHORT).show()
            return
        }
        if (backup.rules.isEmpty() && backup.extracts.isEmpty() && backup.exempts.isEmpty()) {
            Toast.makeText(context, resources.getString(R.string.link_rules_nothing_to_import), Toast.LENGTH_SHORT).show()
            return
        }
        pendingLinkBackup = backup
        previewVisible = true
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                    }.getOrNull()
                }
                if (text.isNullOrBlank()) {
                    Toast.makeText(context, resources.getString(R.string.link_rules_read_file_failed), Toast.LENGTH_SHORT).show()
                } else {
                    importText(text)
                }
            }
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val snapshot = LinkRuleRepository.snapshot(context)
                val rulesToExport = pendingExportRules ?: snapshot.rules
                pendingExportRules = null
                val json = LinkConfigCodec.export(rulesToExport, snapshot.exempts, snapshot.extracts)
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(json.toByteArray())
                        } != null
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (ok) {
                        resources.getString(R.string.link_rules_backup_saved)
                    } else {
                        resources.getString(R.string.link_rules_save_failed)
                    },
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    BackHandler(enabled = isReorderMode) {
        exitSelectionMode()
    }

    val filteredRules = remember(localRules, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) localRules
        else localRules.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.pattern.contains(q, ignoreCase = true) ||
                it.targetPackage.contains(q, ignoreCase = true)
        }
    }

    // 两级分类：1. 分发规则（短链重分发）在最上方；2. 跳转规则（应用直达）在下方
    val dispatchRules = remember(filteredRules) {
        filteredRules.filter { it.resolveStrategy == LinkResolveStrategy.REDISPATCH }
    }
    val redirectRules = remember(filteredRules) {
        filteredRules.filter { it.resolveStrategy != LinkResolveStrategy.REDISPATCH }
    }

    val moreMenuEntry = remember {
        DropdownEntry(
            items = listOf(
                DropdownItem(
                    text = resources.getString(R.string.link_rules_import_from_clipboard),
                    onClick = {
                        val parsed = LinkConfigTransfer.parseClipboardBackup(context)
                        if (parsed != null && parsed.rules.isNotEmpty()) {
                            clipboardParsedBackup = parsed
                            clipboardPreviewVisible = true
                        } else {
                            scope.launch {
                                val res = LinkConfigTransfer.importFromClipboard(context)
                                if (res.isSuccess) {
                                    Toast.makeText(
                                        context,
                                        resources.getString(R.string.link_rules_import_success_count, res.rulesAdded),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    Toast.makeText(context, resources.getString(R.string.link_rules_clipboard_no_valid_rules), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                ),
                DropdownItem(
                    text = resources.getString(R.string.link_rules_export_all_to_clipboard),
                    onClick = {
                        scope.launch {
                            val ok = LinkConfigTransfer.exportToClipboard(context)
                            Toast.makeText(
                                context,
                                if (ok) {
                                    resources.getString(R.string.link_rules_exported_all_to_clipboard)
                                } else {
                                    resources.getString(R.string.link_rules_export_failed)
                                },
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ),
                DropdownItem(
                    text = resources.getString(R.string.link_rules_builtin_rules_recommended),
                    onClick = { showBuiltinImportDialog = true },
                ),
            ),
        )
    }

    val pageTitle = if (isReorderMode) {
        stringResource(R.string.link_rules_reorder_title, selectedIds.size)
    } else {
        stringResource(R.string.link_rules_title)
    }

    SettingsLazyScreenScaffoldWithExpandableSearch(
        title = pageTitle,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        listState = lazyListState,
        contentTopPadding = 12.dp,
        onBack = {
            if (isReorderMode) {
                exitSelectionMode()
            } else {
                onBack()
            }
        },
        hintResId = R.string.shortcut_test_search_hint,
        extraActions = {
            if (isReorderMode) {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(onClick = { exitSelectionMode() })
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixText(
                        text = stringResource(R.string.link_rules_done),
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
                GlassIconButton(onClick = { showDataManagementSheet = true }) {
                    MiuixSymbolIcon(
                        icon = MiuixIcons.Symbol.Backup.at(330f),
                        contentDescription = stringResource(R.string.link_rules_data_management),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            } else {
                // 1. 数据管理
                GlassIconButton(onClick = { showDataManagementSheet = true }) {
                    MiuixSymbolIcon(
                        icon = MiuixIcons.Symbol.Backup.at(330f),
                        contentDescription = stringResource(R.string.link_rules_data_management),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
                // 2. 规则测试（毛玻璃胶囊）
                GlassIconButton(onClick = { showLiveTestSheet = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_science_lab),
                        contentDescription = stringResource(R.string.link_rules_rule_test),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        floatingActionButton = {
            if (!isReorderMode) {
                MiuixSettingsFab(
                    onClick = { onNavigateToEditRule(null) },
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.link_rules_new_rule),
                )
            }
        },
        fabInset = if (!isReorderMode) MiuixSettingsFabInset else 0.dp,
        bottomBar = {
            if (isReorderMode) {
                val selectedRules = localRules.filter { it.id in selectedIds }
                val allEnabled = selectedIds.isNotEmpty() &&
                    selectedRules.all { it.isEnabled }
                LinkSelectionBottomBar(
                    onToggleSelectAll = {
                        if (selectedIds.size == filteredRules.size && filteredRules.isNotEmpty()) {
                            selectedIds.clear()
                        } else {
                            selectedIds.clear()
                            selectedIds.addAll(filteredRules.map { it.id })
                        }
                    },
                    allSelected = selectedIds.size == filteredRules.size && filteredRules.isNotEmpty(),
                    onToggleEnabled = {
                        val target = !allEnabled
                        val ids = selectedIds.toSet()
                        scope.launch {
                            LinkRuleRepository.updateRules(context) { cur ->
                                cur.map {
                                    if (it.id in ids) it.copy(isEnabled = target) else it
                                }
                            }
                            localRules = localRules.map {
                                if (it.id in ids) it.copy(isEnabled = target) else it
                            }
                        }
                    },
                    allEnabled = allEnabled,
                    onShare = {
                        val json = LinkConfigCodec.export(
                            selectedRules,
                            emptyList(),
                            emptyList(),
                        )
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, json)
                        }
                        context.startActivity(
                            android.content.Intent.createChooser(send, resources.getString(R.string.link_rules_share_selected))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    onSaveToFile = {
                        pendingExportRules = selectedRules
                        createDocumentLauncher.launch("link_rules_selected.json")
                    },
                    onDuplicate = {
                        val source = selectedRules
                        scope.launch {
                            val copies = source.mapIndexed { index, rule ->
                                rule.copy(
                                    id = java.util.UUID.randomUUID().toString(),
                                    name = resources.getString(R.string.link_rules_duplicate_name, rule.name),
                                    priority = localRules.size + index,
                                    hitCount = 0,
                                    lastHitAt = 0L,
                                )
                            }
                            LinkRuleRepository.updateRules(context) { cur -> cur + copies }
                            localRules = localRules + copies
                            exitSelectionMode(saveOrder = false)
                        }
                    },
                    onDelete = { showDeleteSelectedDialog = true },
                    anySelected = selectedIds.isNotEmpty(),
                )
            }
        },
    ) {
        // 顶部简述卡片
        item(key = "rule_summary_card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                outerHorizontalPadding = 12.dp,
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                BasicComponent(
                    modifier = Modifier.fillMaxWidth(),
                    title = if (searchQuery.isBlank()) {
                        stringResource(R.string.link_rules_overview_title)
                    } else {
                        stringResource(R.string.link_rules_search_results_title)
                    },
                    summary = if (searchQuery.isBlank()) {
                        if (isReorderMode) stringResource(R.string.link_rules_selection_mode_hint)
                        else stringResource(
                            R.string.link_rules_summary_counts,
                            rules.size,
                            dispatchRules.size,
                            redirectRules.size,
                        )
                    } else {
                        stringResource(R.string.link_rules_search_results_count, filteredRules.size, rules.size)
                    },
                )
            }
        }

        item(key = "extraction_rules_entry") {
            CardSegment(
                isFirst = true,
                isLast = true,
                outerHorizontalPadding = 12.dp,
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                BasicComponent(
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(R.string.link_extraction_rules_title),
                    summary = stringResource(R.string.link_rules_extraction_pattern_summary, extracts.size),
                    startAction = {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.FindInPage,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    },
                    endActions = {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    },
                    onClick = onNavigateToExtractionRules,
                )
            }
        }

        if (filteredRules.isEmpty()) {
            item(key = "rule_empty_tip") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    outerHorizontalPadding = 12.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiuixText(
                            text = if (rules.isEmpty()) {
                                stringResource(R.string.link_rules_empty_hint)
                            } else {
                                stringResource(R.string.link_rules_no_match)
                            },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        } else {
            // 1. 分发规则（短链重分发）—— 在最上方，显式指定 Miuix 天蓝色小标题
            if (dispatchRules.isNotEmpty()) {
                item(key = "header_dispatch_rules") {
                    SmallTitle(
                        text = stringResource(R.string.link_rules_section_redispatch),
                        textColor = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(
                    items = dispatchRules,
                    key = { it.id },
                ) { rule ->
                    val appName = linkAppNameCache[rule.targetPackage].orEmpty().ifBlank { rule.targetPackage }

                    ReorderableItem(
                        state = reorderableLazyListState,
                        key = rule.id,
                    ) { isDragging ->
                        LinkDispatchRuleItemRow(
                            rule = rule,
                            appName = appName,
                            isFirst = true,
                            isLast = true,
                            isReorderMode = isReorderMode,
                            isSelected = rule.id in selectedIds,
                            isDragging = isDragging,
                            reorderItemScope = this,
                            onClick = {
                                if (isReorderMode) {
                                    if (rule.id in selectedIds) selectedIds.remove(rule.id)
                                    else selectedIds.add(rule.id)
                                } else {
                                    onNavigateToEditRule(rule.id)
                                }
                            },
                            onLongClick = {
                                if (!isReorderMode) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    isReorderMode = true
                                    selectedIds.clear()
                                    selectedIds.add(rule.id)
                                }
                            },
                            onToggleEnabled = { enabled ->
                                scope.launch {
                                    LinkRuleRepository.updateRules(context) { cur ->
                                        cur.map { if (it.id == rule.id) it.copy(isEnabled = enabled) else it }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            // 2. 跳转规则（应用直达）—— 在下方，显式指定 Miuix 天蓝色小标题
            if (redirectRules.isNotEmpty()) {
                item(key = "header_redirect_rules") {
                    SmallTitle(
                        text = stringResource(R.string.link_rules_section_redirect),
                        textColor = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(
                    items = redirectRules,
                    key = { it.id },
                ) { rule ->
                    val appName = linkAppNameCache[rule.targetPackage].orEmpty().ifBlank { rule.targetPackage }

                    ReorderableItem(
                        state = reorderableLazyListState,
                        key = rule.id,
                    ) { isDragging ->
                        LinkDispatchRuleItemRow(
                            rule = rule,
                            appName = appName,
                            isFirst = true,
                            isLast = true,
                            isReorderMode = isReorderMode,
                            isSelected = rule.id in selectedIds,
                            isDragging = isDragging,
                            reorderItemScope = this,
                            onClick = {
                                if (isReorderMode) {
                                    if (rule.id in selectedIds) selectedIds.remove(rule.id)
                                    else selectedIds.add(rule.id)
                                } else {
                                    onNavigateToEditRule(rule.id)
                                }
                            },
                            onLongClick = {
                                if (!isReorderMode) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    isReorderMode = true
                                    selectedIds.clear()
                                    selectedIds.add(rule.id)
                                }
                            },
                            onToggleEnabled = { enabled ->
                                scope.launch {
                                    LinkRuleRepository.updateRules(context) { cur ->
                                        cur.map { if (it.id == rule.id) it.copy(isEnabled = enabled) else it }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    // 内置模板导入选择弹窗
    LinkTemplateImportDialog(
        show = showBuiltinImportDialog,
        existingRules = rules,
        dialogTitle = stringResource(R.string.link_rules_import_builtin_title),
        dialogDescription = stringResource(R.string.link_rules_import_builtin_desc),
        onDismissRequest = { showBuiltinImportDialog = false },
        onImport = { chosen ->
            scope.launch {
                val res = LinkRuleRepository.importConfig(context, LinkConfigBackup(rules = chosen))
                Toast.makeText(
                    context,
                    resources.getString(R.string.link_rules_import_success_count, res.rulesAdded),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        },
    )

    // 剪贴板冲突/覆盖导入选择弹窗
    val clipboardPreviewBackup = clipboardParsedBackup ?: LinkConfigBackup()
    LinkTemplateImportDialog(
        show = clipboardPreviewVisible,
        existingRules = rules,
        customCandidates = clipboardPreviewBackup.rules,
        dialogTitle = stringResource(R.string.link_rules_import_clipboard_title),
        dialogDescription = stringResource(
            R.string.link_rules_import_clipboard_desc,
            clipboardPreviewBackup.rules.size,
        ),
        onDismissRequest = { clipboardPreviewVisible = false },
        onDismissFinished = { clipboardParsedBackup = null },
        onImport = { chosen ->
            scope.launch {
                val res = LinkRuleRepository.importConfig(context, LinkConfigBackup(rules = chosen))
                Toast.makeText(
                    context,
                    resources.getString(R.string.link_rules_import_success_count, res.rulesAdded),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        },
    )

    // 顶栏规则测试弹窗（全局规则库沙盒）
    LinkRuleLiveTestBottomSheet(
        show = showLiveTestSheet,
        candidateRule = null,
        onDismissRequest = { showLiveTestSheet = false },
    )

    LinkDataManagementSheet(
        show = showDataManagementSheet,
        onDismiss = { showDataManagementSheet = false },
            onImportClipboard = {
                showDataManagementSheet = false
                val text = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                if (text.isBlank()) {
                    Toast.makeText(context, resources.getString(R.string.link_rules_clipboard_empty), Toast.LENGTH_SHORT).show()
                } else {
                    importText(text)
                }
            },
            onImportFile = {
                showDataManagementSheet = false
                openDocumentLauncher.launch(arrayOf("application/json", "text/plain"))
            },
            onManualImport = {
                showDataManagementSheet = false
                manualImportText = ""
                showManualImportDialog = true
            },
            onOpenBuiltinRules = {
                showDataManagementSheet = false
                showBuiltinImportDialog = true
            },
            onExportClipboard = {
                showDataManagementSheet = false
                scope.launch {
                    val ok = LinkConfigTransfer.exportToClipboard(context)
                    Toast.makeText(
                        context,
                        if (ok) {
                            resources.getString(R.string.link_rules_exported_to_clipboard)
                        } else {
                            resources.getString(R.string.link_rules_export_failed)
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onExportFile = {
                showDataManagementSheet = false
                pendingExportRules = null
                createDocumentLauncher.launch("link_rules_backup.json")
            },
    )

    val previewBackup = pendingLinkBackup ?: LinkConfigBackup()
    LinkTemplateImportDialog(
        show = previewVisible,
        existingRules = localRules,
        customCandidates = previewBackup.rules,
        customExtracts = previewBackup.extracts,
        dialogTitle = stringResource(R.string.link_rules_import_preview_title),
        dialogDescription = buildString {
            val redispatch = previewBackup.rules.count {
                it.resolveStrategy == LinkResolveStrategy.REDISPATCH
            }
            append(resources.getString(R.string.link_rules_import_preview_summary, redispatch, previewBackup.rules.size - redispatch))
            if (previewBackup.extracts.isNotEmpty()) {
                append(resources.getString(R.string.link_rules_import_preview_extracts, previewBackup.extracts.size))
            }
            append(resources.getString(R.string.link_rules_import_preview_suffix))
        },
        onDismissRequest = { previewVisible = false },
        onDismissFinished = { pendingLinkBackup = null },
        onImport = {},
        onImportWithExtracts = { selected, selectedExtracts ->
            scope.launch {
                val result = LinkRuleRepository.importConfig(
                    context,
                    previewBackup.copy(rules = selected, extracts = selectedExtracts),
                )
                isReorderMode = false
                selectedIds.clear()
                localRules = normalizeRuleOrder(LinkRuleRepository.loadRules(context))
                Toast.makeText(
                    context,
                    resources.getString(R.string.link_rules_new_rules_added, result.rulesAdded, result.extractsAdded),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        },
    )

    MiuixFormDialog(
        show = showManualImportDialog,
        onDismissRequest = { showManualImportDialog = false },
        title = stringResource(R.string.link_rules_manual_import_title),
        confirmEnabled = manualImportText.isNotBlank(),
        onConfirm = {
            showManualImportDialog = false
            importText(manualImportText)
        },
    ) {
        MiuixLabeledTextField(
            value = manualImportText,
            onValueChange = { manualImportText = it },
            label = stringResource(R.string.link_rules_paste_rules_json),
            singleLine = false,
            minLines = 6,
            maxLines = 12,
        )
    }

    MiuixFormDialog(
        show = showDeleteSelectedDialog,
        onDismissRequest = { showDeleteSelectedDialog = false },
        title = stringResource(R.string.link_rules_delete_confirm_title),
        confirmText = stringResource(R.string.link_rules_delete_permanently),
        onConfirm = {
            showDeleteSelectedDialog = false
            val ids = selectedIds.toSet()
            scope.launch {
                LinkRuleRepository.updateRules(context) { cur ->
                    cur.filterNot { it.id in ids }
                }
                localRules = localRules.filterNot { it.id in ids }
                exitSelectionMode(saveOrder = false)
            }
        },
    ) {
        MiuixText(text = stringResource(R.string.link_rules_delete_selected_message, selectedIds.size))
    }
}

/**
 * 单条规则行：
 * 1. 采用解耦后的 [LinkRuleIcon] 驱动图标展示，彻底消除外露底色剪影；
 * 2. 对齐 LinkGo：长按卡片进入排序模式后，右侧 Switch 开关直接变为三道杠拖拽手柄 [Icons.Default.DragHandle]；
 * 3. 每个卡片均为独立卡片（isFirst = true, isLast = true），间距匀称。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LinkDispatchRuleItemRow(
    rule: LinkDispatchRule,
    appName: String,
    isFirst: Boolean,
    isLast: Boolean,
    isReorderMode: Boolean,
    isSelected: Boolean,
    isDragging: Boolean,
    reorderItemScope: ReorderableCollectionItemScope,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val matchLabel = stringResource(
        when (rule.matchType) {
            LinkMatchType.CONTAINS -> R.string.link_rules_match_contains
            LinkMatchType.REGEX -> R.string.link_rules_match_regex
            LinkMatchType.EXACT -> R.string.link_rules_match_exact
        },
    )
    val untitledRuleLabel = stringResource(R.string.link_rules_untitled_rule)
    val unspecifiedTargetLabel = stringResource(R.string.link_rules_target_app_unspecified)
    val unsetPatternLabel = stringResource(R.string.link_rules_pattern_not_set)

    val context = LocalContext.current
    val resources = LocalResources.current
    var isAppInstalled by remember(rule.targetPackage) { mutableStateOf(true) }
    LaunchedEffect(rule.targetPackage) {
        if (rule.targetPackage.isNotBlank()) {
            isAppInstalled = withContext(Dispatchers.IO) {
                runCatching {
                    context.packageManager.getPackageInfo(rule.targetPackage, 0)
                    true
                }.getOrDefault(false)
            }
        }
    }

    val itemColor = when {
        isDragging -> MiuixTheme.colorScheme.surfaceContainerHigh
        isSelected -> MiuixTheme.colorScheme.primary.copy(alpha = 0.08f)
        else -> MiuixTheme.colorScheme.surfaceContainer
    }

    CardSegment(
        isFirst = isFirst,
        isLast = isLast,
        color = itemColor,
        outerHorizontalPadding = 12.dp,
        borderColor = if (isSelected) {
            MiuixTheme.colorScheme.primary
        } else {
            androidx.compose.ui.graphics.Color.Transparent
        },
        borderWidth = if (isSelected) 2.dp else 0.dp,
        modifier = modifier.padding(bottom = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 1. 头像区（纯净渲染 LinkRuleIcon，彻底拿掉灰色背景 Box，解决剪影脏角）
                LinkRuleIcon(
                    iconType = rule.iconType,
                    iconValue = rule.iconValue,
                    targetPackage = rule.targetPackage,
                    isRedispatch = rule.resolveStrategy == LinkResolveStrategy.REDISPATCH,
                    size = 40.dp,
                    shape = RoundedCornerShape(10.dp),
                )

                Spacer(modifier = Modifier.width(12.dp))

                // 2. 标题与目标应用名
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MiuixText(
                            text = rule.name.ifBlank { untitledRuleLabel },
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!isAppInstalled && rule.targetPackage.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MiuixTheme.colorScheme.error.copy(alpha = 0.12f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                MiuixText(
                                    text = stringResource(R.string.link_rules_app_not_installed),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    MiuixText(
                        text = if (rule.resolveStrategy == LinkResolveStrategy.REDISPATCH) {
                            if (appName.isNotBlank() && appName != rule.targetPackage) {
                                stringResource(R.string.link_rules_redispatch_with_app, appName)
                            } else {
                                stringResource(R.string.link_rules_redispatch_short)
                            }
                        } else {
                            appName.ifBlank { unspecifiedTargetLabel }
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 3. 右侧状态操作区：选择模式为 LinkGo 三道杠拖拽手柄，常规模式为启停开关
                if (isReorderMode) {
                    with(reorderItemScope) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .draggableHandle(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_iconoir_menu),
                                contentDescription = stringResource(R.string.link_rules_drag_to_reorder),
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                } else {
                    Switch(
                        checked = rule.isEnabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
            }

            // 4. 第二行：Pattern 浅底等宽代码微标签 + 特征胶囊
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 等宽 Pattern 浅底小标签
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    MiuixText(
                        text = rule.pattern.ifBlank { unsetPatternLabel },
                        style = MiuixTheme.textStyles.footnote2,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 匹配模式胶囊
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    MiuixText(
                        text = matchLabel,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }

                // 短链重定向特性
                if (rule.resolveShortLink) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_rules_short_link),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                // 模板改写特性
                if (!rule.template.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_rules_rewrite),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                // Shell 动作特性
                if (rule.action != LinkRuleAction.OPEN_URL) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        MiuixText(
                            text = "Shell",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                // 触发计数胶囊
                if (rule.hitCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_rules_hit_count, rule.hitCount),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}
