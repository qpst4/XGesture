package com.slideindex.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.barcode.QrCodeGenerator
import com.slideindex.app.cloudstorage.CloudStorageConfig
import com.slideindex.app.cloudstorage.CloudStoragePath
import com.slideindex.app.ui.miuix.MiuixDialogActionButton
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 照 ClipShare 的目录选择体验：从根目录开始逐层进入子目录，可选择当前目录，也可新建文件夹。
 * 网络调用在 ViewModel/Coordinator 的 IO 中执行，这里只负责 UI 状态。
 */
@Composable
internal fun CloudStorageDirectoryPickerDialog(
    show: Boolean,
    /** baseDir 已被置空的配置：用于从服务器根开始浏览。 */
    config: CloudStorageConfig,
    onListDirectories: suspend (CloudStorageConfig, String) -> Result<List<String>>,
    onCreateDirectory: suspend (CloudStorageConfig, String) -> Result<Unit>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf("") }
    var reloadToken by remember { mutableIntStateOf(0) }
    var directories by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }
    val invalidNameMessage = stringResource(R.string.cloud_storage_dir_picker_invalid_name)

    fun closeAndReset() {
        if (creating) return
        showCreate = false
        folderName = ""
        createError = null
        path = ""
        directories = emptyList()
        loadError = null
        loading = false
        onDismiss()
    }

    LaunchedEffect(show, path, reloadToken) {
        if (!show) return@LaunchedEffect
        loading = true
        loadError = null
        onListDirectories(config, path)
            .onSuccess { directories = it }
            .onFailure { error ->
                directories = emptyList()
                loadError = error.message ?: error.javaClass.simpleName
            }
        loading = false
    }

    MiuixFormDialog(
        show = show && !showCreate,
        onDismissRequest = { closeAndReset() },
        title = stringResource(R.string.cloud_storage_dir_picker_title),
        confirmText = stringResource(R.string.cloud_storage_dir_picker_pick_current),
        confirmEnabled = !loading && loadError == null,
        onConfirm = {
            onPick(path)
            closeAndReset()
        },
        dismissText = stringResource(android.R.string.cancel),
        dismissOnConfirm = false,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (path.isEmpty()) "/" else "/$path",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiuixDialogActionButton(
                    text = stringResource(R.string.cloud_storage_dir_picker_up),
                    onClick = { path = CloudStoragePath.parent(path) },
                    enabled = path.isNotEmpty() && !loading,
                    modifier = Modifier.weight(1f),
                )
                MiuixDialogActionButton(
                    text = stringResource(R.string.quick_launcher_new_folder),
                    onClick = {
                        folderName = ""
                        createError = null
                        showCreate = true
                    },
                    enabled = !loading && loadError == null,
                    modifier = Modifier.weight(1f),
                )
            }
            when {
                loading -> {
                    Text(
                        text = stringResource(R.string.cloud_storage_dir_picker_loading),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }

                loadError != null -> {
                    Text(
                        text = loadError.orEmpty(),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.error,
                    )
                    MiuixDialogActionButton(
                        text = stringResource(R.string.cloud_storage_dir_picker_retry),
                        onClick = { reloadToken++ },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                directories.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.cloud_storage_dir_picker_empty),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }

                else -> {
                    directories.forEach { name ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !loading) {
                                    path = CloudStoragePath.join(path, name)
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = name,
                                style = MiuixTheme.textStyles.body2,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "›",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    MiuixFormDialog(
        show = show && showCreate,
        onDismissRequest = {
            if (!creating) {
                showCreate = false
                createError = null
            }
        },
        title = stringResource(R.string.cloud_storage_dir_picker_new_folder),
        confirmText = stringResource(R.string.confirm),
        confirmEnabled = !creating && folderName.isNotBlank(),
        onConfirm = {
            val name = folderName.trim()
            if (name.isEmpty() || name == "." || name == ".." || name.contains('/') || name.contains('\\')) {
                createError = invalidNameMessage
            } else {
                val newPath = CloudStoragePath.join(path, name)
                scope.launch {
                    creating = true
                    createError = null
                    onCreateDirectory(config, newPath)
                        .onSuccess {
                            creating = false
                            folderName = ""
                            showCreate = false
                            path = newPath
                        }
                        .onFailure { error ->
                            creating = false
                            createError = error.message ?: error.javaClass.simpleName
                        }
                }
            }
        },
        dismissText = stringResource(android.R.string.cancel),
        dismissOnConfirm = false,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MiuixLabeledTextField(
                value = folderName,
                onValueChange = {
                    folderName = it
                    createError = null
                },
                label = stringResource(R.string.cloud_storage_dir_picker_folder_name),
                singleLine = true,
            )
            createError?.let { error ->
                Text(
                    text = error,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
        }
    }
}

/** 云存储配置二维码；文本含明文凭据，由调用方保证只在用户主动点“二维码”时展示。 */
@Composable
internal fun CloudStorageQrDialog(
    show: Boolean,
    content: String,
    onDismiss: () -> Unit,
) {
    val bitmap = remember(show, content) {
        if (!show) {
            null
        } else {
            QrCodeGenerator.generate(
                content = content,
                style = QrCodeGenerator.Style(sizePx = 720),
            )
        }
    }
    MiuixFormDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.cloud_storage_qr_title),
        confirmText = stringResource(R.string.confirm),
        onConfirm = onDismiss,
        dismissText = null,
        dismissOnConfirm = false,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.cloud_storage_qr_title),
                    modifier = Modifier.size(260.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Text(
                    text = stringResource(R.string.cloud_storage_qr_generate_failed),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            Text(
                text = stringResource(R.string.cloud_storage_qr_credential_warning),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.error,
            )
        }
    }
}
