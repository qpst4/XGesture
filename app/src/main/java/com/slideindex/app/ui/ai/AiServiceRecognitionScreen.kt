package com.slideindex.app.ui.ai

import android.content.ClipData
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import java.io.File
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ai.AiConnection
import com.slideindex.app.ai.AiRecognitionSettings
import com.slideindex.app.ai.AiScene
import com.slideindex.app.ai.AiServiceClient
import com.slideindex.app.ai.AiServiceResult
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.ui.todo.TodoAudioBar
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiServiceRecognitionScreen(
    onBack: () -> Unit,
    onOpenScenes: () -> Unit,
    onSaveAsScene: (String, String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var connections by remember { mutableStateOf(AiServiceStore.loadConnections(context)) }
    var settings by remember { mutableStateOf(AiServiceStore.loadRecognitionSettings(context)) }
    var scenes by remember { mutableStateOf(AiServiceStore.loadScenes(context)) }
    var providerPicker by remember { mutableStateOf(false) }
    var modelPicker by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var imagePreview by remember { mutableStateOf<Bitmap?>(null) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var resultExpanded by remember { mutableStateOf(true) }
    var rawExpanded by remember { mutableStateOf(false) }
    var voiceRecording by remember { mutableStateOf(false) }
    var activeRecordingPath by remember { mutableStateOf<String?>(null) }
    var transcribing by remember { mutableStateOf(false) }
    var audioPath by remember {
        mutableStateOf(AiServiceStore.loadRecognitionTestAudioPath(context))
    }

    LifecycleResumeEffect(Unit) {
        connections = AiServiceStore.loadConnections(context)
        settings = AiServiceStore.loadRecognitionSettings(context)
        scenes = AiServiceStore.loadScenes(context)
        onPauseOrDispose { }
    }

    val startTranscription: (String) -> Unit = { path ->
        transcribing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SherpaAsr.transcribe(context, path)
            }
            transcribing = false
            result.fold(
                onSuccess = { text ->
                    testText = if (testText.isBlank()) {
                        text
                    } else {
                        testText.trimEnd() + "\n" + text
                    }
                },
                onFailure = { error ->
                    val missing = error.message?.contains("engine_missing") == true
                    Toast.makeText(
                        context,
                        context.getString(
                            if (missing) R.string.ai_recognition_voice_engine_missing
                            else R.string.ai_recognition_voice_stt_failed,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
    }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        imageUri = uri
        if (uri != null && AiVoiceRecorder.isRecording()) {
            val finished = AiVoiceRecorder.stop()
            voiceRecording = false
            activeRecordingPath = null
            if (finished != null) {
                val old = audioPath
                audioPath = finished
                AiServiceStore.saveRecognitionTestAudioPath(context, finished)
                if (old != null && old != finished) runCatching { File(old).delete() }
                startTranscription(finished)
            }
        }
    }
    val startVoiceRecording: () -> Unit = {
        val path = AiVoiceRecorder.newPath(context)
        if (AiVoiceRecorder.start(path)) {
            voiceRecording = true
            activeRecordingPath = path
            imageUri = null
            imagePreview = null
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.ai_recognition_voice_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoiceRecording()
    }
    val stopVoiceRecording: () -> Unit = {
        val path = AiVoiceRecorder.stop()
        voiceRecording = false
        activeRecordingPath = null
        if (path != null) {
            val old = audioPath
            audioPath = path
            AiServiceStore.saveRecognitionTestAudioPath(context, path)
            if (old != null && old != path) runCatching { File(old).delete() }
            startTranscription(path)
        }
    }
    val toggleVoiceRecording: () -> Unit = {
        if (AiVoiceRecorder.isRecording()) {
            stopVoiceRecording()
        } else if (
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startVoiceRecording()
        } else {
            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (AiVoiceRecorder.isRecording()) AiVoiceRecorder.stop()
        }
    }

    LaunchedEffect(imageUri) {
        val currentUri = imageUri
        imagePreview = if (currentUri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(currentUri)?.use { input ->
                        val options = BitmapFactory.Options().apply {
                            inSampleSize = 2
                        }
                        BitmapFactory.decodeStream(input, null, options)
                    }
                }.getOrNull()
            }
        }
    }

    val selectedConnection = connections.firstOrNull { it.id == settings.connectionId }
    val availableModels = selectedConnection?.allModels.orEmpty()
    val enabledScenes = scenes.filter { it.enabled }

    val title = stringResource(R.string.ai_service_recognition_title)
    val switchTitle = stringResource(R.string.ai_recognition_switch_title)
    val switchSub = stringResource(R.string.ai_recognition_switch_sub)
    val modelSection = stringResource(R.string.ai_recognition_section_model)
    val providerLabel = stringResource(R.string.ai_recognition_provider)
    val providerSub = stringResource(R.string.ai_recognition_provider_sub)
    val modelLabel = stringResource(R.string.ai_recognition_model)
    val modelSub = stringResource(R.string.ai_recognition_model_sub)
    val recognitionSection = stringResource(R.string.ai_recognition_section_test)
    val scenesLabel = stringResource(R.string.ai_recognition_scenes)
    val scenesCount = stringResource(R.string.ai_recognition_scenes_count, enabledScenes.size)
    val pickImage = stringResource(R.string.ai_recognition_pick_image)
    val pickImageSub = stringResource(R.string.ai_recognition_pick_image_sub)
    val textHint = stringResource(R.string.ai_recognition_text_hint)
    val startLabel = stringResource(R.string.ai_recognition_start)
    val testingLabel = stringResource(R.string.ai_recognition_testing)
    val resultLabel = stringResource(R.string.ai_recognition_result)
    val errorTemplate = stringResource(R.string.ai_recognition_error)
    val noConnection = stringResource(R.string.ai_recognition_no_connection)
    val noModel = stringResource(R.string.ai_recognition_no_model)
    val noScenes = stringResource(R.string.ai_recognition_no_scenes)
    val samplePickup = stringResource(R.string.ai_recognition_sample_pickup)
    val sampleMeeting = stringResource(R.string.ai_recognition_sample_meeting)
    val sampleMemo = stringResource(R.string.ai_recognition_sample_memo)
    val pickupText = stringResource(R.string.ai_recognition_sample_pickup_text)
    val meetingText = stringResource(R.string.ai_recognition_sample_meeting_text)
    val memoText = stringResource(R.string.ai_recognition_sample_memo_text)
    val pickerEmpty = stringResource(R.string.ai_model_picker_empty)
    val pickerTitle = stringResource(R.string.ai_model_picker_title)
    val imageSelectedTemplate = stringResource(R.string.ai_recognition_image_selected)
    val streamingTemplate = stringResource(R.string.ai_recognition_streaming)
    val streamDoneTemplate = stringResource(R.string.ai_recognition_stream_done)
    val imageReadFailed = stringResource(R.string.ai_recognition_image_read_failed)
    val testSuccessTemplate = stringResource(R.string.ai_recognition_test_success)
    val saveAsSceneLabel = stringResource(R.string.ai_recognition_save_as_scene)
    val saveAsSceneSub = stringResource(R.string.ai_recognition_save_as_scene_sub)
    val extractResultLabel = stringResource(R.string.ai_recognition_extract_result)
    val copyResultLabel = stringResource(R.string.ai_recognition_copy_result)
    val copyRawLabel = stringResource(R.string.ai_recognition_copy_raw)
    val saveTodoLabel = stringResource(R.string.ai_recognition_save_todo)
    val savedTodoTemplate = stringResource(R.string.ai_recognition_saved_todo)
    val noneTodoLabel = stringResource(R.string.ai_recognition_none_todo)
    val rawStreamLabel = stringResource(R.string.ai_recognition_raw_stream)
    val streamParsedLabel = stringResource(R.string.ai_recognition_stream_parsed)
    val collapseLabel = stringResource(R.string.ai_recognition_collapse)
    val expandLabel = stringResource(R.string.ai_recognition_expand)
    val clearLabel = stringResource(R.string.ai_recognition_clear)
    val copiedLabel = stringResource(R.string.ai_recognition_copied)
    val replaceImageLabel = stringResource(R.string.ai_recognition_replace_image)
    val removeImageLabel = stringResource(R.string.ai_recognition_remove_image)
    val voiceLabel = stringResource(R.string.ai_recognition_voice)
    val voiceStartSub = stringResource(R.string.ai_recognition_voice_start_sub)
    val voiceRecordingSub = stringResource(R.string.ai_recognition_voice_recording_sub)
    val voiceRecordedSub = stringResource(R.string.ai_recognition_voice_recorded_sub)
    val voiceTranscribingSub = stringResource(R.string.ai_recognition_voice_transcribing_sub)
    val voiceReadFailed = stringResource(R.string.ai_recognition_voice_read_failed)
    val removeAudioLabel = stringResource(R.string.ai_recognition_voice_remove)
    val transcribeAudioLabel = stringResource(R.string.ai_recognition_voice_transcribe)

    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val copyToClipboard: (String) -> Unit = { text ->
        clipboard?.setPrimaryClip(ClipData.newPlainText("ai_recognition", text))
        Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
    }

    val providerValue = selectedConnection?.name ?: ""
    val modelValue = settings.model

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "ai-recognition-switch", title = switchTitle)
        groupedCardItems(
            keyPrefix = "ai-recognition-enable",
            items = listOf(
                settingsCardScopeItem("ai-enable") {
                    SettingSwitchRow(
                        title = switchTitle,
                        subtitle = switchSub,
                        checked = settings.enabled,
                        enabled = true,
                        onCheckedChange = { checked ->
                            settings = settings.copy(enabled = checked)
                            AiServiceStore.saveRecognitionSettings(context, settings)
                        },
                    )
                },
            ),
        )
        settingsLazySmallTitle(key = "ai-recognition-model-title", title = modelSection)
        groupedCardItems(
            keyPrefix = "ai-recognition-model",
            items = listOf(
                settingsCardScopeItem("ai-provider") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.Settings.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = providerLabel,
                        subtitle = providerSub,
                        trailingContent = {
                            Text(
                                text = providerValue.ifBlank { "—" },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        },
                        onClick = { providerPicker = true },
                    )
                },
                settingsCardScopeItem("ai-model") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.Settings.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = modelLabel,
                        subtitle = modelSub,
                        trailingContent = {
                            Text(
                                text = modelValue.ifBlank { "—" },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        },
                        onClick = { modelPicker = true },
                    )
                },
            ),
        )
        settingsLazySmallTitle(key = "ai-recognition-test-title", title = recognitionSection)
        groupedCardItems(
            keyPrefix = "ai-recognition-test",
            items = buildList {
                add(settingsCardScopeItem("ai-scenes") {
                    SettingNavigationRow(
                        icon = { label ->
                            MiuixSymbolIcon(
                                icon = MiuixIcons.Symbol.Settings.at(305f),
                                contentDescription = label,
                            )
                        },
                        title = scenesLabel,
                        subtitle = scenesCount,
                        onClick = onOpenScenes,
                    )
                })
                if (imageUri == null) {
                    add(settingsCardScopeItem("ai-image") {
                        SettingNavigationRow(
                            icon = { label ->
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Image.at(305f),
                                    contentDescription = label,
                                )
                            },
                            title = pickImage,
                            subtitle = pickImageSub,
                            onClick = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        )
                    })
                }
                add(settingsCardScopeItem("ai-voice") {
                    SettingNavigationRow(
                        icon = { label ->
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = label,
                                tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                modifier = Modifier.width(22.dp).height(22.dp),
                            )
                        },
                        title = voiceLabel,
                        subtitle = when {
                            voiceRecording -> voiceRecordingSub
                            transcribing -> voiceTranscribingSub
                            audioPath != null -> voiceRecordedSub
                            else -> voiceStartSub
                        },
                        trailingContent = {
                            val recorded = audioPath
                            if (recorded != null && !voiceRecording) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    TodoAudioBar(path = recorded, showLabel = false)
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clickable(enabled = !transcribing) {
                                                startTranscription(recorded)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.TextFields,
                                            contentDescription = transcribeAudioLabel,
                                            tint = if (transcribing) {
                                                MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.35f)
                                            } else {
                                                MiuixTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clickable {
                                                runCatching { File(recorded).delete() }
                                                audioPath = null
                                                voiceRecording = false
                                                AiServiceStore.saveRecognitionTestAudioPath(context, null)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = removeAudioLabel,
                                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        },
                        onClick = toggleVoiceRecording,
                    )
                })
            },
        )
        item(key = "ai-recognition-form") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (imageUri != null) {
                        val bitmap = imagePreview
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = pickImage,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = {
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(replaceImageLabel) }
                            Button(
                                onClick = {
                                    imageUri = null
                                    imagePreview = null
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(removeImageLabel) }
                        }
                    }
                    MiuixLabeledTextField(
                        value = testText,
                        onValueChange = { testText = it },
                        label = textHint,
                        singleLine = false,
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SampleChip(samplePickup) { testText = pickupText }
                        SampleChip(sampleMeeting) { testText = meetingText }
                        SampleChip(sampleMemo) { testText = memoText }
                    }
                    Button(
                        onClick = {
                            if (testing) return@Button
                            val connection = selectedConnection
                            if (connection == null) {
                                Toast.makeText(context, noConnection, Toast.LENGTH_SHORT).show()
                            } else if (modelValue.isBlank()) {
                                Toast.makeText(context, noModel, Toast.LENGTH_SHORT).show()
                            } else if (enabledScenes.isEmpty()) {
                                Toast.makeText(context, noScenes, Toast.LENGTH_SHORT).show()
                            } else if (testText.isBlank() && imageUri == null) {
                                Toast.makeText(context, textHint, Toast.LENGTH_SHORT).show()
                            } else {
                                testing = true
                                result = ""
                                resultExpanded = true
                                rawExpanded = false
                                scope.launch {
                                    val image = imageUri?.let { uri ->
                                        withContext(Dispatchers.IO) {
                                            AiServiceClient.imageDataUrl(context, uri)
                                        }
                                    }
                                    if (imageUri != null && image == null) {
                                        testing = false
                                        result = errorTemplate.format(imageReadFailed)
                                        Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                                        return@launch
                                    }
                                    // 有图片时只发图片（不附带待测文本）；无图片时只发待测文本。
                                    // 所有启用场景合并进同一次请求，流式接收结果。
                                    val outcome = AiServiceClient.recognizeStream(
                                        baseUrl = connection.baseUrl,
                                        apiKey = connection.apiKey,
                                        model = modelValue,
                                        scenes = enabledScenes,
                                        input = if (imageUri != null) "" else testText,
                                        imageDataUrl = image,
                                        onDelta = { delta ->
                                            withContext(Dispatchers.Main.immediate) {
                                                result = (result ?: "") + delta
                                            }
                                        },
                                    )
                                    testing = false
                                    when (outcome) {
                                        is AiServiceResult.Success -> {
                                            if (result.isNullOrEmpty()) result = outcome.value
                                        }
                                        is AiServiceResult.Failure -> {
                                            result = errorTemplate.format(outcome.message)
                                            Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !testing && settings.enabled && !voiceRecording && !transcribing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (testing) {
                            CircularProgressIndicator(modifier = Modifier.height(16.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (testing) testingLabel else startLabel)
                    }
                }
            }
        }
        if (testing || result != null) {
            val resultText = result.orEmpty()
            val parsedCount = if (!testing) parseRecognizedItemCount(resultText) else null
            if (!testing && parsedCount != null) {
                item(key = "ai-recognition-success") {
                    CardSegment(
                        isFirst = true,
                        isLast = true,
                        insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = testSuccessTemplate.format(parsedCount),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSaveAsScene(testText, resultText) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = saveAsSceneLabel,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Edit.at(305f),
                                    contentDescription = saveAsSceneLabel,
                                    tint = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
            settingsLazySmallTitle(key = "ai-recognition-result-title", title = resultLabel)
            item(key = "ai-recognition-result") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (testing) {
                                    streamingTemplate.format(resultText.length)
                                } else {
                                    streamDoneTemplate.format(resultText.length)
                                },
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            CompactAction(
                                text = clearLabel,
                                color = MiuixTheme.colorScheme.error,
                                onClick = { result = null; testing = false },
                            )
                            CompactAction(
                                text = if (resultExpanded) collapseLabel else expandLabel,
                                onClick = { resultExpanded = !resultExpanded },
                            )
                        }
                        if (resultExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = extractResultLabel,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                CompactAction(
                                    text = copyResultLabel,
                                    onClick = { copyToClipboard(resultText) },
                                )
                                CompactAction(
                                    text = saveTodoLabel,
                                    onClick = {
                                        val imagePath = imageUri?.let { TodoStore.importImage(context, it) }
                                        val count = TodoRecognitionRunner.saveAiRecognitionResult(
                                            context = context,
                                            raw = resultText,
                                            scenes = enabledScenes,
                                            imagePath = imagePath,
                                        )
                                        Toast.makeText(
                                            context,
                                            if (count > 0) savedTodoTemplate.format(count) else noneTodoLabel,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                )
                            }
                            Text(text = resultText, style = MiuixTheme.textStyles.body2)
                            Text(
                                text = streamParsedLabel,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = rawStreamLabel,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            CompactAction(
                                text = copyRawLabel,
                                onClick = { copyToClipboard(resultText) },
                            )
                            CompactAction(
                                text = if (rawExpanded) collapseLabel else expandLabel,
                                onClick = { rawExpanded = !rawExpanded },
                            )
                        }
                        if (rawExpanded) {
                            Text(
                                text = resultText,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                    }
                }
            }
        }
        item(key = "ai-recognition-bottom") { Spacer(Modifier.height(24.dp)) }
    }

    if (providerPicker) {
        MiuixBottomSheet(
            show = providerPicker,
            onDismissRequest = { providerPicker = false },
            title = providerLabel,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                if (connections.isEmpty()) {
                    item {
                        Text(
                            text = noConnection,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                itemsIndexed(connections) { _, connection ->
                    ProviderRow(
                        connection = connection,
                        selected = connection.id == settings.connectionId,
                        onClick = {
                            val model = connection.allModels.firstOrNull().orEmpty()
                            settings = settings.copy(connectionId = connection.id, model = model)
                            AiServiceStore.saveRecognitionSettings(context, settings)
                            providerPicker = false
                        },
                    )
                }
            }
        }
    }

    if (modelPicker) {
        MiuixBottomSheet(
            show = modelPicker,
            onDismissRequest = { modelPicker = false },
            title = pickerTitle,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                if (availableModels.isEmpty()) {
                    item {
                        Text(
                            text = pickerEmpty,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                itemsIndexed(availableModels) { _, model ->
                    ProviderRowText(
                        text = model,
                        selected = model == settings.model,
                        onClick = {
                            settings = settings.copy(model = model)
                            AiServiceStore.saveRecognitionSettings(context, settings)
                            modelPicker = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactAction(
    text: String,
    onClick: () -> Unit,
    color: androidx.compose.ui.graphics.Color = MiuixTheme.colorScheme.primary,
) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote2,
        color = color,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    )
}

private fun parseRecognizedItemCount(raw: String): Int? {
    if (raw.isBlank()) return null
    val cleaned = raw.trim()
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
    return runCatching { JSONArray(cleaned).length() }.getOrNull()
}

@Composable
private fun ProviderRow(
    connection: AiConnection,
    selected: Boolean,
    onClick: () -> Unit,
) {
    ProviderRowText(
        text = connection.name,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun ProviderRowText(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body1,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            MiuixSymbolIcon(
                icon = MiuixIcons.Symbol.Ok.at(305f),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SampleChip(text: String, onClick: () -> Unit) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(text, style = MiuixTheme.textStyles.footnote2) },
    )
}
