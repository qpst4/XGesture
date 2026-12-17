package com.slideindex.app.ui.gesturepicker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.XiaomiMiniWindowPosition
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixDialogActionsRow
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 「小米私有迷你小窗」的挂起位置选择弹窗；所有普通 Activity 窗口的添加入口共用。
 * 悬浮窗（window type 2038）里请用 [XiaomiMiniWindowPickOverlay]。
 */
@Composable
fun XiaomiMiniWindowConfigDialog(
    show: Boolean,
    initialPosition: XiaomiMiniWindowPosition,
    onDismissRequest: () -> Unit,
    onConfirm: (XiaomiMiniWindowPosition) -> Unit,
) {
    if (!show) return
    var position by remember(initialPosition) { mutableStateOf(initialPosition) }
    MiuixAdaptiveDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.gesture_action_xiaomi_mini_window),
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                XiaomiMiniWindowPosition.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { position = option }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = position == option,
                            onClick = { position = option },
                        )
                        Text(
                            text = stringResource(option.labelRes()),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                MiuixDialogActionsRow(
                    actions = listOf(
                        MiuixDialogAction(
                            text = stringResource(android.R.string.cancel),
                            onClick = onDismissRequest,
                        ),
                        MiuixDialogAction(
                            text = stringResource(R.string.composite_library_save),
                            onClick = { onConfirm(position) },
                            primary = true,
                        ),
                    ),
                )
            }
        },
    )
}

/**
 * 宿主一行接入的「小米小窗挂起位置」请求器：把它当 `onRequestXiaomiMiniWindow` 传给动作列表即可。
 */
@Composable
fun rememberXiaomiMiniWindowPickRequester(): ((GestureAction) -> Unit) -> Unit {
    var pending by remember { mutableStateOf<((GestureAction) -> Unit)?>(null) }
    XiaomiMiniWindowConfigDialog(
        show = pending != null,
        initialPosition = XiaomiMiniWindowPosition.RIGHT_TOP,
        onDismissRequest = { pending = null },
        onConfirm = { position ->
            val callback = pending
            pending = null
            callback?.invoke(GestureAction.XiaomiMiniWindow(position))
        },
    )
    return remember {
        { onPicked -> pending = onPicked }
    }
}

/**
 * 悬浮面板（window type 2038）里的挂起位置选择：整块换内容，不弹平台 Dialog。
 * 点一行即确认；左上「取消」回动作列表。
 */
@Composable
fun XiaomiMiniWindowPickOverlay(
    listHeight: Dp,
    initialPosition: XiaomiMiniWindowPosition,
    onBack: () -> Unit,
    onConfirm: (XiaomiMiniWindowPosition) -> Unit,
) {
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
                text = stringResource(R.string.gesture_action_xiaomi_mini_window),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(
                text = stringResource(R.string.cancel),
                onClick = onBack,
            )
        }
        XiaomiMiniWindowPosition.entries.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onConfirm(option) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = option == initialPosition,
                    onClick = { onConfirm(option) },
                )
                Text(
                    text = stringResource(option.labelRes()),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private fun XiaomiMiniWindowPosition.labelRes(): Int = when (this) {
    XiaomiMiniWindowPosition.RIGHT_TOP -> R.string.xiaomi_mini_window_right_top
    XiaomiMiniWindowPosition.LEFT_TOP -> R.string.xiaomi_mini_window_left_top
    XiaomiMiniWindowPosition.AUTO -> R.string.xiaomi_mini_window_auto
}
