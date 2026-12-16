package com.slideindex.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.ringlauncher.HandwritingModelFailure
import com.slideindex.app.overlay.ringlauncher.HandwritingModelState
import com.slideindex.app.ui.miuix.miuixGroupedRowInsets
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 手写识别模型的设置行。
 *
 * 运行时引擎页和圆环启动器设置页共用这一行与 `RingHandwritingRecognizer.modelState`，
 * 不再各写一份下载/删除逻辑。`title` 由调用方传入，便于设置搜索索引从调用点抽取。
 */
@Composable
internal fun HandwritingModelRow(
    title: String,
    state: HandwritingModelState,
    onDownload: () -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val busy = state.downloading || state.deleting
    Row(
        modifier = modifier
            .fillMaxWidth()
            .miuixGroupedRowInsets(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    state.downloading -> stringResource(R.string.native_engine_handwriting_model_downloading)
                    state.deleting -> stringResource(R.string.native_engine_handwriting_model_deleting)
                    state.failure == HandwritingModelFailure.DOWNLOAD ->
                        stringResource(R.string.native_engine_handwriting_model_failed)

                    state.failure == HandwritingModelFailure.DELETE ->
                        stringResource(R.string.native_engine_handwriting_model_delete_failed)

                    state.downloaded == true -> stringResource(R.string.native_engine_handwriting_model_installed)
                    else -> stringResource(R.string.native_engine_handwriting_model_desc)
                },
                style = MiuixTheme.textStyles.body2,
                color = when {
                    state.failure != null -> MiuixTheme.colorScheme.error
                    state.downloaded == true && !busy -> MiuixTheme.colorScheme.primary
                    else -> MiuixTheme.colorScheme.onSurfaceSecondary
                },
            )
            if (busy) {
                Spacer(modifier = Modifier.height(6.dp))
                // RemoteModelManager 只回调成功/失败，没有百分比进度；用不确定进度条给出反馈。
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        when {
            state.downloaded != true -> Button(
                onClick = onDownload,
                enabled = !busy,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.native_engine_handwriting_model_download))
            }

            onDelete != null -> Button(
                onClick = onDelete,
                enabled = !busy,
            ) {
                Text(stringResource(R.string.native_engine_pack_delete))
            }
        }
    }
}
