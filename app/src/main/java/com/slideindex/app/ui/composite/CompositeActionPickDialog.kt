package com.slideindex.app.ui.composite

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixGlassSurfaceScope
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 「选择组合」弹窗（所有“添加动作”入口共用）。
 *
 * 只列已保存的组合，不提供新建；新建统一在 扩展 → 组合动作库。
 */
@Composable
fun CompositeActionPickDialog(
    onDismissRequest: () -> Unit,
    onPick: (CompositeActionPreset) -> Unit,
    show: Boolean = true,
    onDismissFinished: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val presets = remember { CompositeActionPresetStore.load(context) }
    val title = stringResource(R.string.gesture_action_composite)

    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (presets.isEmpty()) {
                Text(
                    text = stringResource(R.string.composite_pick_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    presets.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismissRequest()
                                    onPick(preset)
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = preset.name.ifBlank {
                                    stringResource(R.string.composite_library_untitled)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    R.string.composite_library_action_count,
                                    preset.actions.size,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
    }

    MiuixAdaptiveDialog(
        onDismissRequest = onDismissRequest,
        show = show,
        onDismissFinished = onDismissFinished,
        title = title,
        content = body,
    )
}

/**
 * 悬浮面板（window type 2038）里的「选择组合」覆盖层：整块换内容，不弹平台 Dialog。
 * 点一行即确认；左上「取消」回动作列表。
 */
@Composable
fun CompositeActionPickOverlay(
    listHeight: Dp,
    onBack: () -> Unit,
    onConfirm: (CompositeActionPreset) -> Unit,
) {
    val context = LocalContext.current
    val presets = remember { CompositeActionPresetStore.load(context) }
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
                text = stringResource(R.string.gesture_action_composite),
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
            if (presets.isEmpty()) {
                Text(
                    text = stringResource(R.string.composite_pick_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            } else {
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConfirm(preset) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = preset.name.ifBlank {
                                stringResource(R.string.composite_library_untitled)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.composite_library_action_count,
                                preset.actions.size,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
/**
 * 宿主一行接入：al requestComposite = rememberCompositePickRequester()，
 * 把它当 onRequestComposite 传给动作列表即可；弹窗由本函数自己渲染。
 */
@Composable
fun rememberCompositePickRequester(): ((GestureAction) -> Unit) -> Unit {
    var deliver by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<((GestureAction) -> Unit)?>(null)
    }
    var visible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var pending by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<CompositeActionPreset?>(null)
    }
    deliver?.let { target ->
        CompositeActionPickDialog(
            show = visible,
            onDismissRequest = { visible = false },
            onPick = { preset ->
                pending = preset
                visible = false
            },
            onDismissFinished = {
                pending?.let { target(GestureAction.CompositeRef(it.id)) }
                pending = null
                deliver = null
                visible = false
            },
        )
    }
    return { target ->
        deliver = target
        visible = true
    }
}

/** 「打开链接」共享弹窗（所有添加动作入口复用）。 */
@Composable
fun OpenLinkActionDialog(
    initialUrl: String = "",
    initialLabel: String = "",
    onDismissRequest: () -> Unit,
    onConfirm: (url: String, label: String) -> Unit,
    show: Boolean = true,
    onDismissFinished: (() -> Unit)? = null,
) {
    val urlState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(initialUrl) }
    val labelState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(initialLabel) }
    // 常驻组合后状态不会随打开重置，每次打开回填当前动作。
    androidx.compose.runtime.LaunchedEffect(show) {
        if (show) {
            urlState.value = initialUrl
            labelState.value = initialLabel
        }
    }
    val url = urlState.value
    val label = labelState.value
    val canSave = url.trim().isNotBlank()
    val title = stringResource(R.string.gesture_action_open_link)
    val body: @Composable () -> Unit = {
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxWidth()) {
            com.slideindex.app.ui.miuix.MiuixLabeledTextField(
                value = url,
                onValueChange = { urlState.value = it },
                label = stringResource(R.string.gesture_open_link_url_field),
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            com.slideindex.app.ui.miuix.MiuixLabeledTextField(
                value = label,
                onValueChange = { labelState.value = it },
                label = stringResource(R.string.gesture_open_link_label_field),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = stringResource(android.R.string.cancel),
                            onClick = onDismissRequest,
                        ),
                        MiuixDialogAction(
                            text = stringResource(R.string.composite_library_save),
                            onClick = { onConfirm(url.trim(), label.trim()) },
                            enabled = canSave,
                            primary = true,
                        ),
                    ),
                )
            }
        }
    }
    MiuixAdaptiveDialog(
        onDismissRequest = onDismissRequest,
        show = show,
        onDismissFinished = onDismissFinished,
        title = title,
        content = body,
    )
}

/** 宿主一行接入：拿到“要配置打开链接”的回调，弹窗由本函数渲染。 */
@Composable
fun rememberOpenLinkRequester(): ((GestureAction) -> Unit) -> Unit {
    var deliver by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<((GestureAction) -> Unit)?>(null)
    }
    var visible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var pending by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<GestureAction.OpenLink?>(null)
    }
    deliver?.let { target ->
        OpenLinkActionDialog(
            show = visible,
            onDismissRequest = { visible = false },
            onConfirm = { url, label ->
                pending = GestureAction.OpenLink(url = url, label = label)
                visible = false
            },
            onDismissFinished = {
                pending?.let(target)
                pending = null
                deliver = null
                visible = false
            },
        )
    }
    return { target ->
        deliver = target
        visible = true
    }
}
