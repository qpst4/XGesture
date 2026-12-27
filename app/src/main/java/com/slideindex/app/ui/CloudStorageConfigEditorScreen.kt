package com.slideindex.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.barcode.ZxingBarcodeScanner
import com.slideindex.app.cloudstorage.CloudStorageConfig
import com.slideindex.app.cloudstorage.CloudStoragePath
import com.slideindex.app.cloudstorage.S3StorageConfig
import com.slideindex.app.cloudstorage.WebDavStorageConfig
import com.slideindex.app.settings.CloudStorageConfigQrCodec
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyHint
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.ui.viewmodel.CloudConnectionTestState
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val DEFAULT_BASE_DIR = "/cebian"
private const val TYPE_WEBDAV_INDEX = 0
private const val TYPE_S3_INDEX = 1

/**
 * 单个云存储后端的编辑页。
 *
 * 类型选择只有两项，且**不区分"阿里云 OSS / 标准 S3"**：
 * OSS 兼容 S3 API 且支持 SigV4，原生端点会在请求前自动改写为 S3 兼容端点
 * （见 `ObjectStorageEndpoint`），所以用户不必像用 ClipShare 那样先选对存储类型。
 */
@Composable
fun CloudStorageConfigEditorScreen(
    initial: CloudStorageConfig?,
    /** 路由里的目标 ID；新建为空串。加载首帧 initial 还是 null 时用它保持旧配置的 ID。 */
    requestedConfigId: String = "",
    isActiveTarget: Boolean,
    connectionTest: CloudConnectionTestState,
    onTestConnection: (CloudStorageConfig) -> Unit,
    onDismissConnectionTest: () -> Unit,
    onSave: (config: CloudStorageConfig, makeActive: Boolean) -> Unit,
    onRemove: (configId: String) -> Unit,
    onListDirectories: suspend (CloudStorageConfig, String) -> Result<List<String>>,
    onCreateDirectory: suspend (CloudStorageConfig, String) -> Result<Unit>,
    onBack: () -> Unit,
) {
    val isNew = initial == null
    // 配置 id 必须跨重组稳定。已有配置在数据流首帧到达前 initial 为 null，
    // 这里曾无条件生成新 UUID，随后回填的只是表单字段，configId 还是“新”的：
    // 删除旧项过滤不到任何记录，保存则追加同名副本（反馈 #9/#22）。
    val configId = remember {
        initial?.id ?: requestedConfigId.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString()
    }
    val initialWebDav = initial as? WebDavStorageConfig
    val initialS3 = initial as? S3StorageConfig
    // 配置来自 DataStore 流，首帧可能还没读出来（initial 为 null）：
    // 以 id 为 key，等真正的配置到达后再把表单种子值填一遍，
    // 否则编辑已有配置时会先渲染空表单、并把用户的配置覆盖成空。
    val seedKey = initial?.id
    val initialUserAgent = initialWebDav?.userAgent ?: initialS3?.userAgent

    // mutableIntStateOf 而不是 mutableStateOf：避免 lint 的 AutoboxingStateCreation
    var typeIndex by remember(seedKey) {
        mutableIntStateOf(if (initialS3 != null) TYPE_S3_INDEX else TYPE_WEBDAV_INDEX)
    }
    var displayName by remember(seedKey) { mutableStateOf(initial?.displayName.orEmpty()) }
    var baseDir by remember(seedKey) {
        mutableStateOf(initial?.baseDir?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_DIR)
    }
    var userAgent by remember(seedKey) { mutableStateOf(initialUserAgent.orEmpty()) }
    var makeActive by remember(seedKey) { mutableStateOf(isActiveTarget) }
    var confirmRemove by remember { mutableStateOf(false) }

    var server by remember(seedKey) { mutableStateOf(initialWebDav?.server.orEmpty()) }
    var username by remember(seedKey) { mutableStateOf(initialWebDav?.username.orEmpty()) }
    var password by remember(seedKey) { mutableStateOf(initialWebDav?.password.orEmpty()) }

    var endpoint by remember(seedKey) { mutableStateOf(initialS3?.endpoint.orEmpty()) }
    var accessKey by remember(seedKey) { mutableStateOf(initialS3?.accessKey.orEmpty()) }
    var secretKey by remember(seedKey) { mutableStateOf(initialS3?.secretKey.orEmpty()) }
    var bucket by remember(seedKey) { mutableStateOf(initialS3?.bucket.orEmpty()) }
    var region by remember(seedKey) { mutableStateOf(initialS3?.region.orEmpty()) }
    var pathStyle by remember(seedKey) { mutableStateOf(initialS3?.pathStyle ?: false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDirPicker by remember { mutableStateOf(false) }
    var showQrCode by remember { mutableStateOf(false) }

    fun applyImportedConfig(imported: CloudStorageConfig) {
        displayName = imported.displayName
        baseDir = imported.baseDir
        when (imported) {
            is WebDavStorageConfig -> {
                typeIndex = TYPE_WEBDAV_INDEX
                server = imported.server
                username = imported.username
                password = imported.password
                userAgent = imported.userAgent.orEmpty()
            }

            is S3StorageConfig -> {
                typeIndex = TYPE_S3_INDEX
                endpoint = imported.endpoint
                accessKey = imported.accessKey
                secretKey = imported.secretKey
                bucket = imported.bucket
                region = imported.region.orEmpty()
                pathStyle = imported.pathStyle
                userAgent = imported.userAgent.orEmpty()
            }
        }
    }

    val qrImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) { decodeQrFromImage(context, uri) }
            val decoded = raw?.let { CloudStorageConfigQrCodec.decode(it, configId) }
            if (decoded == null) {
                Toast.makeText(context, R.string.cloud_storage_qr_import_failed, Toast.LENGTH_SHORT).show()
            } else {
                applyImportedConfig(decoded)
                Toast.makeText(context, R.string.cloud_storage_qr_import_done, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val isWebDav = typeIndex == TYPE_WEBDAV_INDEX

    fun buildConfig(): CloudStorageConfig = if (isWebDav) {
        WebDavStorageConfig(
            id = configId,
            displayName = displayName.trim(),
            baseDir = baseDir.trim(),
            server = server.trim(),
            username = username.trim(),
            password = password,
            userAgent = userAgent.trim().takeIf { it.isNotEmpty() },
        )
    } else {
        S3StorageConfig(
            id = configId,
            displayName = displayName.trim(),
            baseDir = baseDir.trim(),
            endpoint = endpoint.trim(),
            accessKey = accessKey.trim(),
            secretKey = secretKey.trim(),
            bucket = bucket.trim(),
            region = region.trim().takeIf { it.isNotEmpty() },
            pathStyle = pathStyle,
            userAgent = userAgent.trim().takeIf { it.isNotEmpty() },
        )
    }

    val baseDirEmpty = CloudStoragePath.normalize(baseDir).isEmpty()
    val credentialsFilled = if (isWebDav) {
        server.trim().startsWith("http") && username.isNotBlank() && password.isNotBlank()
    } else {
        endpoint.isNotBlank() && accessKey.isNotBlank() && secretKey.isNotBlank() && bucket.isNotBlank()
    }
    val valid = displayName.isNotBlank() && baseDir.isNotBlank() && !baseDirEmpty && credentialsFilled

    // settingsLazyXxx 是 LazyListScope 扩展、不是 @Composable 上下文，文案要提前取好
    val typeSectionTitle = stringResource(R.string.cloud_storage_editor_type_section)
    val fieldsSectionTitle = stringResource(R.string.cloud_storage_editor_fields_section)
    val baseDirHint = stringResource(R.string.cloud_storage_base_dir_hint)
    val credentialsTip = stringResource(R.string.cloud_storage_credentials_tip)
    val typeLabels = listOf(
        stringResource(R.string.cloud_storage_type_webdav),
        stringResource(R.string.cloud_storage_type_s3),
    )

    SettingsScreenScaffold(
        title = stringResource(
            if (isNew) R.string.cloud_storage_editor_title_new else R.string.cloud_storage_editor_title_edit,
        ),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "cloud-storage-editor-type", title = typeSectionTitle)
        groupedCardItems(
            keyPrefix = "cloud-storage-editor-type",
            items = buildList {
                add(
                    settingsCardScopeItem("cloud-storage-editor-type-pick") {
                        SettingDropdownRow(
                            title = stringResource(R.string.cloud_storage_editor_type_label),
                            items = typeLabels,
                            selectedIndex = typeIndex,
                            onSelectedIndexChange = { typeIndex = it },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("cloud-storage-editor-active") {
                        SettingSwitchRow(
                            title = stringResource(R.string.cloud_storage_make_active),
                            subtitle = stringResource(R.string.cloud_storage_make_active_subtitle),
                            checked = makeActive,
                            enabled = true,
                            onCheckedChange = { makeActive = it },
                        )
                    },
                )
            },
        )

        settingsLazySmallTitle(key = "cloud-storage-editor-fields", title = fieldsSectionTitle)
        item(key = "cloud-storage-editor-fields-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiuixLabeledTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = stringResource(R.string.cloud_storage_field_name),
                    )
                    if (isWebDav) {
                        MiuixLabeledTextField(
                            value = server,
                            onValueChange = { server = it },
                            label = stringResource(R.string.cloud_storage_field_server),
                        )
                        MiuixLabeledTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = stringResource(R.string.cloud_storage_field_username),
                        )
                        MiuixLabeledTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.cloud_storage_field_password),
                        )
                    } else {
                        MiuixLabeledTextField(
                            value = endpoint,
                            onValueChange = { endpoint = it },
                            label = stringResource(R.string.cloud_storage_field_endpoint),
                        )
                        Text(
                            text = stringResource(R.string.cloud_storage_endpoint_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        MiuixLabeledTextField(
                            value = accessKey,
                            onValueChange = { accessKey = it },
                            label = stringResource(R.string.cloud_storage_field_access_key),
                        )
                        MiuixLabeledTextField(
                            value = secretKey,
                            onValueChange = { secretKey = it },
                            label = stringResource(R.string.cloud_storage_field_secret_key),
                        )
                        MiuixLabeledTextField(
                            value = bucket,
                            onValueChange = { bucket = it },
                            label = stringResource(R.string.cloud_storage_field_bucket),
                        )
                        MiuixLabeledTextField(
                            value = region,
                            onValueChange = { region = it },
                            label = stringResource(R.string.cloud_storage_field_region),
                        )
                        Text(
                            text = stringResource(R.string.cloud_storage_region_hint),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                    MiuixLabeledTextField(
                        value = baseDir,
                        onValueChange = { baseDir = it },
                        label = stringResource(R.string.cloud_storage_field_base_dir),
                    )
                    if (baseDirEmpty) {
                        Text(
                            text = stringResource(R.string.cloud_storage_root_dir_blocked),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            text = stringResource(R.string.cloud_storage_browse_dir),
                            onClick = { showDirPicker = true },
                            enabled = credentialsFilled,
                        )
                    }
                    MiuixLabeledTextField(
                        value = userAgent,
                        onValueChange = { userAgent = it },
                        label = stringResource(R.string.cloud_storage_field_user_agent),
                    )
                }
            }
        }
        settingsLazyHint(key = "cloud-storage-editor-base-dir-hint", text = baseDirHint)

        if (!isWebDav) {
            groupedCardItems(
                keyPrefix = "cloud-storage-editor-advanced",
                items = buildList {
                    add(
                        settingsCardScopeItem("cloud-storage-editor-path-style") {
                            SettingSwitchRow(
                                title = stringResource(R.string.cloud_storage_field_path_style),
                                subtitle = stringResource(R.string.cloud_storage_path_style_hint),
                                checked = pathStyle,
                                enabled = true,
                                onCheckedChange = { pathStyle = it },
                            )
                        },
                    )
                },
            )
        }

        LazySettingsItem(key = "cloud-storage-editor-actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = { onTestConnection(buildConfig()) },
                        enabled = valid && !connectionTest.testing,
                    ) {
                        if (connectionTest.testing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                        }
                        Text(stringResource(R.string.cloud_storage_test_connection))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        text = stringResource(R.string.cloud_storage_qr_show),
                        onClick = { showQrCode = true },
                        enabled = valid,
                    )
                    TextButton(
                        text = stringResource(R.string.cloud_storage_qr_import),
                        onClick = { qrImagePicker.launch("image/*") },
                    )
                }
                Button(
                    onClick = { onSave(buildConfig(), makeActive) },
                    enabled = valid,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(stringResource(R.string.cloud_storage_save))
                }
                if (!valid) {
                    Text(
                        text = stringResource(R.string.cloud_storage_invalid_form),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                if (!isNew) {
                    Button(
                        onClick = { confirmRemove = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_storage_delete),
                            color = MiuixTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        settingsLazyTipCard(key = "cloud-storage-editor-credentials-tip", text = credentialsTip)
    }

    MiuixConfirmDialog(
        show = connectionTest.message != null,
        onDismissRequest = onDismissConnectionTest,
        title = stringResource(
            if (connectionTest.success == true) {
                R.string.cloud_storage_connection_ok_title
            } else {
                R.string.cloud_storage_connection_failed_title
            },
        ),
        message = connectionTest.message,
        onConfirm = onDismissConnectionTest,
        dismissText = stringResource(android.R.string.cancel),
    )

    MiuixConfirmDialog(
        show = confirmRemove,
        onDismissRequest = { confirmRemove = false },
        title = stringResource(R.string.cloud_storage_delete_confirm_title),
        message = stringResource(R.string.cloud_storage_delete_confirm_message),
        onConfirm = {
            confirmRemove = false
            onRemove(configId)
        },
        confirmText = stringResource(R.string.cloud_storage_delete),
        dismissText = stringResource(android.R.string.cancel),
    )

    CloudStorageQrDialog(
        show = showQrCode,
        content = if (showQrCode) CloudStorageConfigQrCodec.encode(buildConfig()) else "",
        onDismiss = { showQrCode = false },
    )

    CloudStorageDirectoryPickerDialog(
        show = showDirPicker,
        config = buildConfig().withBaseDir(""),
        onListDirectories = onListDirectories,
        onCreateDirectory = onCreateDirectory,
        onPick = { picked -> baseDir = if (picked.isEmpty()) "/" else "/$picked" },
        onDismiss = { showDirPicker = false },
    )
}

private fun CloudStorageConfig.withBaseDir(baseDir: String): CloudStorageConfig = when (this) {
    is WebDavStorageConfig -> copy(baseDir = baseDir)
    is S3StorageConfig -> copy(baseDir = baseDir)
}

/** 从用户选中的图片里识别一个二维码；无码/读图失败返回 null。 */
private fun decodeQrFromImage(context: android.content.Context, uri: Uri): String? {
    val bitmap = runCatching {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull() ?: return null
    try {
        val direct = runCatching { ZxingBarcodeScanner.scanBitmap(bitmap) }
            .getOrDefault(emptyList())
            .firstOrNull { it.text.isNotBlank() }
        if (direct != null) return direct.text
        // 相册/相机图片可能带方向；二维码正着扫不出时再尝试 90/180/270 度。
        for (degrees in listOf(90, 180, 270)) {
            val rotated = runCatching {
                Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.width,
                    bitmap.height,
                    Matrix().apply { postRotate(degrees.toFloat()) },
                    true,
                )
            }.getOrNull() ?: continue
            val results = runCatching { ZxingBarcodeScanner.scanBitmap(rotated) }
                .getOrDefault(emptyList())
            if (rotated !== bitmap) rotated.recycle()
            val found = results.firstOrNull { it.text.isNotBlank() }
            if (found != null) return found.text
        }
        return null
    } finally {
        runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
    }
}
