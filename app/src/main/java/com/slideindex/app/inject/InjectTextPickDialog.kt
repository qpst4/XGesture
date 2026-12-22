package com.slideindex.app.inject

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 「注入文本」绑定弹窗：选"整块面板"或"某一条"。
 *
 * 与「组合动作」的选组合弹窗同一套形态：动作库里点这个动作时弹出来，选中即绑定。
 * 绑单条时动作会带上条目 id（`GestureAction.InjectText(entryId)`），触发就直接注入，
 * 不再弹面板——轮盘/触钮里放一条常用文本时走这条路。
 */
@Composable
fun InjectTextPickDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    onPickPanel: () -> Unit,
    onPickEntry: (InjectTextEntry) -> Unit,
) {
    val context = LocalContext.current
    val groups = remember { InjectTextStore.loadGroups(context) }
    val entries = remember { InjectTextStore.loadEntries(context) }

    MiuixAdaptiveDialog(
        onDismissRequest = onDismissRequest,
        show = show,
        title = stringResource(R.string.inject_text_pick_title),
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPickPanel)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.inject_text_pick_panel),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.inject_text_pick_panel_desc),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (entries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.inject_text_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        groups.forEach { group ->
                            val groupEntries = entries.filter { it.groupId == group.id }
                            if (groupEntries.isEmpty()) return@forEach
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = 8.dp,
                                    top = 8.dp,
                                    bottom = 2.dp,
                                ),
                            )
                            groupEntries.forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPickEntry(entry) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.name.ifBlank {
                                            entry.content.take(16)
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            when (entry.type) {
                                                InjectTextEntryType.SHELL -> R.string.inject_text_type_shell
                                                InjectTextEntryType.AI -> R.string.inject_text_type_ai
                                                else -> R.string.inject_text_type_text
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = stringResource(android.R.string.cancel),
                            onClick = onDismissRequest,
                        ),
                    ),
                )
            }
        },
    )
}

/**
 * 宿主一行接入的「注入文本」请求器：把它当 `onRequestInjectText` 传给动作列表即可。
 * 选中后回调带 entryId 的 [GestureAction.InjectText]；「整块面板」回调空 entryId。
 */
@Composable
fun rememberInjectTextPickRequester(): ((GestureAction) -> Unit) -> Unit {
    var pending by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
    InjectTextPickDialog(
        show = pending != null,
        onDismissRequest = { pending = null },
        onPickPanel = {
            val callback = pending
            pending = null
            callback?.invoke(GestureAction.InjectText())
        },
        onPickEntry = { entry ->
            val callback = pending
            pending = null
            callback?.invoke(GestureAction.InjectText(entry.id))
        },
    )
    return remember {
        { onPicked -> pending = onPicked }
    }
}

/**
 * 悬浮面板（window type 2038）里的「注入文本」选择：整块换内容，不弹平台 Dialog。
 * 点「整块面板」或某一条即确认；左上「取消」回动作列表。
 */
@Composable
fun InjectTextPickOverlay(
    listHeight: Dp,
    onBack: () -> Unit,
    onConfirm: (GestureAction) -> Unit,
) {
    val context = LocalContext.current
    val groups = remember { InjectTextStore.loadGroups(context) }
    val entries = remember { InjectTextStore.loadEntries(context) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(listHeight),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.inject_text_pick_title),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(
                text = stringResource(R.string.cancel),
                onClick = onBack,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onConfirm(GestureAction.InjectText()) }
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.inject_text_pick_panel),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.inject_text_pick_panel_desc),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.inject_text_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            } else {
                groups.forEach { group ->
                    val groupEntries = entries.filter { it.groupId == group.id }
                    if (groupEntries.isEmpty()) return@forEach
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            start = 8.dp,
                            top = 8.dp,
                            bottom = 2.dp,
                        ),
                    )
                    groupEntries.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onConfirm(GestureAction.InjectText(entry.id)) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.name.ifBlank { entry.content.take(16) },
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    if (entry.type == InjectTextEntryType.SHELL) {
                                        R.string.inject_text_type_shell
                                    } else {
                                        R.string.inject_text_type_text
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
