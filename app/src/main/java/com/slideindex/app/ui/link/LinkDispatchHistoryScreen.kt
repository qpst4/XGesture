package com.slideindex.app.ui.link

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableLongStateOf
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.link.LinkDispatchHistoryItem
import com.slideindex.app.link.LinkDispatchHistoryRepository
import com.slideindex.app.link.LinkLauncher
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 链接分发历史流水日志页面（按写入顺序倒序分页，搜索覆盖全部记录）。
 */
@Composable
fun LinkDispatchHistoryScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    val repository = LinkDispatchHistoryRepository
    val revision by repository.revisions.collectAsStateWithLifecycle()
    var resumeCount by remember { mutableLongStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeCount++
        onPauseOrDispose {}
    }
    val listState = rememberLazyListState()
    var page by remember { mutableStateOf<LinkDispatchHistoryRepository.Page?>(null) }
    var pendingTrim by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    var selectedItemForDetail by remember { mutableStateOf<LinkDispatchHistoryItem?>(null) }

    val query = searchQuery.trim()
    LaunchedEffect(query) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(query, revision, resumeCount) {
        if (query.isNotEmpty()) delay(200)
        var result = repository.page(context, query)
        page = result
        while (true) {
            val startAt = result.next ?: break
            snapshotFlow {
                val layout = listState.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                last >= layout.totalItemsCount - 5 && layout.totalItemsCount >= result.items.size
            }.first { it }
            val more = repository.page(context, query, startAt)
            result = more.copy(items = result.items + more.items)
            page = result
        }
    }

    fun selectCapacity(value: Int, confirmed: Int = 0) {
        scope.launch {
            val excess = repository.changeCapacity(context, value, confirmed)
            pendingTrim = if (excess > 0) value to excess else null
        }
    }

    val current = page
    val filteredList = current?.items.orEmpty()
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }

    SettingsScreenScaffold(
        title = stringResource(R.string.link_dispatch_history_title),
        onBack = onBack,
        listState = listState,
        actions = {
            if (current != null && current.total > 0) {
                MiuixTopBarIconButton(onClick = { showClearDialog = true }) {
                    MiuixSymbolIcon(
                        icon = MiuixIcons.Symbol.Delete.at(305f),
                        contentDescription = stringResource(R.string.link_dispatch_history_clear_title),
                        tint = MiuixTheme.colorScheme.error,
                    )
                }
            }
        },
    ) {
        if (current != null) {
            groupedCardItems(
                keyPrefix = "history",
                items = listOf(settingsCardScopeItem("capacity") {
                    SettingDropdownRow(
                        title = stringResource(R.string.clipboard_history_capacity_title),
                        subtitle = stringResource(R.string.link_history_capacity_summary, current.total),
                        items = repository.capacities.map {
                            if (it == repository.UNLIMITED) stringResource(R.string.clipboard_history_capacity_unlimited)
                            else stringResource(R.string.search_panel_history_capacity_value, it)
                        },
                        selectedIndex = repository.capacities.indexOf(current.capacity),
                        onSelectedIndexChange = { selectCapacity(repository.capacities[it]) },
                    )
                }),
            )
        }
        // 搜索栏
        item(key = "history_search_field") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                MiuixLabeledTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = stringResource(R.string.link_dispatch_history_search_hint),
                    useLabelAsPlaceholder = false,
                    singleLine = true,
                )
            }
        }

        if (current == null) return@SettingsScreenScaffold
        if (filteredList.isEmpty()) {
            item(key = "history_empty_state") {
                CardSegment(isFirst = true, isLast = true) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 60.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            MiuixText(
                                text = if (searchQuery.isNotBlank()) stringResource(R.string.link_dispatch_history_no_matches) else stringResource(R.string.link_dispatch_history_empty),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = filteredList,
                key = { it.id },
            ) { item ->
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) {
                    CardSegment(
                        isFirst = true,
                        isLast = true,
                        outerHorizontalPadding = 0.dp,
                    ) {
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            title = item.matchedRuleName ?: stringResource(R.string.link_dispatch_history_default_open),
                            summary = "${dateFormat.format(Date(item.timestamp))}\n${item.rawUrl}",
                            startAction = if (!item.targetPackage.isNullOrBlank()) {
                                {
                                    Box(modifier = Modifier.padding(end = 12.dp)) {
                                        LinkAppIcon(packageName = item.targetPackage, size = 38.dp)
                                    }
                                }
                            } else null,
                            endActions = {
                                val chipText = when {
                                    item.steps.size > 1 -> stringResource(R.string.link_dispatch_steps_count, item.steps.size)
                                    item.isReDispatch -> stringResource(R.string.link_dispatch_history_redispatch)
                                    else -> null
                                }
                                if (chipText != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        MiuixText(
                                            text = chipText,
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            },
                            onClick = { selectedItemForDetail = item },
                        )
                    }
                }
            }
        }
    }

    // 单项详情弹窗
    val detail = selectedItemForDetail
    if (detail != null) {
        MiuixBottomSheet(
            show = true,
            title = stringResource(R.string.link_dispatch_history_detail_title),
            onDismissRequest = { selectedItemForDetail = null },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 原始网址
                Column {
                    MiuixText(text = stringResource(R.string.link_dispatch_history_raw_url), style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(8.dp),
                    ) {
                        MiuixText(text = detail.rawUrl, style = MiuixTheme.textStyles.footnote1, fontFamily = FontFamily.Monospace)
                    }
                }

                // 桥接链路：下一跳的输入就是上一跳的产物，末跳产物取 finalUrl
                if (detail.steps.size > 1) {
                    Column {
                        MiuixText(text = stringResource(R.string.link_dispatch_redirect_chain), style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .padding(8.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                detail.steps.forEachIndexed { index, step ->
                                    val hopOutput = detail.steps.getOrNull(index + 1)?.fromUrl ?: detail.finalUrl
                                    Column {
                                        MiuixText(
                                            text = "${index + 1}. ${step.ruleName}",
                                            style = MiuixTheme.textStyles.footnote1,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        MiuixText(
                                            text = hopOutput,
                                            style = MiuixTheme.textStyles.footnote2,
                                            fontFamily = FontFamily.Monospace,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 最终跳转目标
                if (detail.finalUrl != detail.rawUrl) {
                    Column {
                        MiuixText(text = stringResource(R.string.link_dispatch_history_final_url), style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .padding(8.dp),
                        ) {
                            MiuixText(text = detail.finalUrl, style = MiuixTheme.textStyles.footnote1, fontFamily = FontFamily.Monospace, color = MiuixTheme.colorScheme.primary)
                        }
                    }
                }

                // 目标应用
                if (!detail.targetPackage.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        LinkAppIcon(packageName = detail.targetPackage, size = 36.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            val displayName = linkAppNameCache[detail.targetPackage].orEmpty().ifBlank { detail.targetPackage }
                            MiuixText(text = displayName, style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Bold)
                            MiuixText(text = detail.targetPackage, style = MiuixTheme.textStyles.footnote2, fontFamily = FontFamily.Monospace, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                }

                // 复制网址与重新打开按钮
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassDialogButton(
                        role = GlassDialogButtonRole.Normal,
                        onClick = {
                            clipboardManager.setText(AnnotatedString(detail.finalUrl))
                            Toast.makeText(context, resources.getString(R.string.link_dispatch_history_url_copied), Toast.LENGTH_SHORT).show()
                            selectedItemForDetail = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_dispatch_history_copy_url),
                            style = MiuixTheme.textStyles.button,
                            maxLines = 1,
                        )
                    }
                    GlassDialogButton(
                        role = GlassDialogButtonRole.Primary,
                        onClick = {
                            val pkg = detail.targetPackage.orEmpty()
                            scope.launch {
                                LinkLauncher.launch(
                                    context = context,
                                    url = detail.finalUrl,
                                    targetPackage = pkg,
                                    excludeFromRecents = false,
                                )
                            }
                            selectedItemForDetail = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        MiuixText(
                            text = stringResource(R.string.link_dispatch_history_reopen),
                            style = MiuixTheme.textStyles.button,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    pendingTrim?.let { (value, excess) ->
        MiuixConfirmDialog(
            show = true,
            title = stringResource(R.string.clipboard_history_capacity_title),
            message = stringResource(R.string.link_history_trim_message, value, excess),
            onDismissRequest = { pendingTrim = null },
            onConfirm = {
                pendingTrim = null
                selectCapacity(value, excess)
            },
        )
    }

    // 清空确认弹窗
    MiuixConfirmDialog(
        show = showClearDialog,
        title = stringResource(R.string.link_dispatch_history_clear_title),
        message = stringResource(R.string.link_dispatch_history_clear_message),
        onDismissRequest = { showClearDialog = false },
        confirmText = stringResource(R.string.link_dispatch_history_clear_action),
        dismissText = stringResource(R.string.link_dispatch_history_cancel),
        onConfirm = {
            showClearDialog = false
            scope.launch {
                LinkDispatchHistoryRepository.clearHistory(context)
                Toast.makeText(context, resources.getString(R.string.link_dispatch_history_cleared), Toast.LENGTH_SHORT).show()
            }
        },
    )
}
