package com.slideindex.app.ui.todo

import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.Manifest
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.slideindex.app.R
import com.slideindex.app.todo.TodoItem
import com.slideindex.app.todo.TodoPriority
import com.slideindex.app.todo.TodoReminderScheduler
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.TodoSubtask
import com.slideindex.app.todo.TodoTag
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import com.slideindex.app.ui.miuix.LocalMiuixBlurBackdropEnabled
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import com.slideindex.app.ui.miuix.LocalMiuixSquircleEnabled
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import com.slideindex.app.overlay.canBlurInOverlay
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled
import androidx.compose.ui.res.stringResource

/**
 * 待办编辑浮窗的透明 Activity 入口：普通新建/编辑、快速新建都走这里。
 * 不创建待办主页面；点击悬浮窗里的“历史”才跳转到待办列表页。
 */
class TodoQuickAddActivity : ComponentActivity() {
    companion object {
        const val EXTRA_EDIT_ID = "todo_edit_id"
        const val EXTRA_PRIORITY = "todo_initial_priority"
        const val EXTRA_REMINDER = "todo_initial_reminder"
        const val EXTRA_TAG_ID = "todo_initial_tag"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The editor owns its IME geometry; the activity window must not resize.
        val editId = intent.getStringExtra(EXTRA_EDIT_ID)
        val keyboardState = if (editId == null) {
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        } else {
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        }
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or keyboardState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            TodoEditorHost {
                var exiting by remember { mutableStateOf(false) }
                TodoQuickAddEditor(
                    editId = editId,
                    initialPriority = intent.getStringExtra(EXTRA_PRIORITY)
                        ?.let { name -> runCatching { TodoPriority.valueOf(name) }.getOrNull() }
                        ?: TodoPriority.LATER,
                    initialReminder = intent.getLongExtra(EXTRA_REMINDER, Long.MIN_VALUE)
                        .takeIf { it != Long.MIN_VALUE },
                    initialTagId = intent.getStringExtra(EXTRA_TAG_ID),
                    exiting = exiting,
                    onExitComplete = { finish() },
                    onFinish = { exiting = true },
                )
            }
        }
    }
}

// This is a hardware Activity, unlike the service overlays that share the theme.
// The outer host draws confirmation dialogs above the editor's own popup host.
@Composable
private fun TodoEditorHost(content: @Composable () -> Unit) {
    OverlayAwareModuleTheme {
        val view = LocalView.current
        val hardware = view.isHardwareAccelerated
        val glass = hardware && canBlurInOverlay()
        val priorities = remember(view) { todoPriorityColors(TodoStore.loadPreferences(view.context)) }
        CompositionLocalProvider(
            LocalSquircleEnabled provides hardware,
            LocalMiuixSquircleEnabled provides hardware,
            LocalMiuixBlurBackdropEnabled provides glass,
            LocalTodoPriorityColors provides priorities,
        ) {
            // A filled page backdrop would cover the Activity underneath the sheet.
            val backdrop = if (glass && isRuntimeShaderSupported()) rememberLayerBackdrop() else null
            CompositionLocalProvider(LocalMiuixPageBackdrop provides backdrop) {
                Scaffold(containerColor = Color.Transparent) { content() }
            }
        }
    }
}

@Composable
private fun TodoQuickAddEditor(
    editId: String?,
    initialPriority: TodoPriority,
    initialReminder: Long?,
    initialTagId: String?,
    exiting: Boolean,
    onExitComplete: () -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val existing = remember(editId) {
        editId?.let { id -> TodoStore.loadItems(context).firstOrNull { it.id == id } }
    }
    var draft by remember {
        mutableStateOf(
            existing ?: TodoItem(
                id = TodoStore.newId(),
                title = "",
                priority = initialPriority,
                remindAtEpochMs = initialReminder,
                tagIds = listOfNotNull(initialTagId),
            ),
        )
    }
    var draftText by remember {
        mutableStateOf(
            existing?.let { item ->
                listOfNotNull(item.title, item.notes.takeIf { it.isNotBlank() }).joinToString("\n")
            }.orEmpty(),
        )
    }
    var subtaskInput by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(TodoStore.loadTags(context)) }
    var slots by remember { mutableStateOf(TodoStore.loadSlots(context)) }
    var showDateTimePicker by remember { mutableStateOf(false) }
    var showSlotEditor by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var tagName by remember { mutableStateOf("") }
    var voiceRecording by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val path = TodoStore.importImage(context, uri)
            if (path != null) {
                draft = draft.copy(imagePaths = draft.imagePaths + path)
            }
        }
    }

    val startVoiceRecording: () -> Unit = {
        val path = TodoVoiceRecorder.newPath(context)
        if (TodoVoiceRecorder.start(context, path)) {
            voiceRecording = true
        } else {
            Toast.makeText(context, context.getString(R.string.todo_voice_start), Toast.LENGTH_SHORT).show()
        }
    }
    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoiceRecording()
    }
    val stopVoiceRecording: () -> Unit = {
        val path = TodoVoiceRecorder.stop()
        voiceRecording = false
        if (path != null) draft = draft.copy(audioPaths = draft.audioPaths + path)
    }
    val toggleVoiceRecording: () -> Unit = {
        if (TodoVoiceRecorder.isRecording()) {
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
            if (TodoVoiceRecorder.isRecording()) TodoVoiceRecorder.stop()
        }
    }

    TodoEditorSheet(
        show = true,
        useOverlayHost = true,
        exiting = exiting,
        onExitComplete = onExitComplete,
        voiceRecording = voiceRecording,
        draft = draft,
        draftText = draftText,
        subtaskInput = subtaskInput,
        tags = tags,
        slots = slots,
        onDraftTextChange = { draftText = it },
        onSubtaskInputChange = { subtaskInput = it },
        onDraftChange = { draft = it ?: draft },
        onAddSubtask = {
            val text = subtaskInput.trim()
            if (text.isNotEmpty()) {
                draft = draft.copy(
                    subtasks = draft.subtasks + TodoSubtask(TodoStore.newId(), text),
                )
                subtaskInput = ""
            }
        },
        onToggleSubtask = { subtaskId ->
            draft = draft.copy(
                subtasks = draft.subtasks.map { if (it.id == subtaskId) it.copy(done = !it.done) else it },
            )
        },
        onRemoveSubtask = { subtaskId ->
            draft = draft.copy(subtasks = draft.subtasks.filterNot { it.id == subtaskId })
        },
        onPickImage = {
            imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onRemoveImage = { path ->
            draft = draft.copy(imagePaths = draft.imagePaths.filterNot { it == path })
        },
        onRemoveAudio = { path ->
            draft = draft.copy(audioPaths = draft.audioPaths.filterNot { it == path })
        },
        onVoiceClick = toggleVoiceRecording,
        onNewTag = { showTagDialog = true },
        onCustomTime = { showDateTimePicker = true },
        onAddSlot = { showSlotEditor = true },
        showDateTimePicker = showDateTimePicker,
        showSlotEditor = showSlotEditor,
        onConfirmTime = { epochMs ->
            draft = draft.copy(remindAtEpochMs = epochMs)
            showDateTimePicker = false
        },
        onDismissDateTimePicker = { showDateTimePicker = false },
        onSaveSlot = { slot ->
            val target = slotEpochMs(slot)
            if (target > System.currentTimeMillis()) {
                TodoStore.upsertSlot(context, slot)
                slots = TodoStore.loadSlots(context)
                draft = draft.copy(remindAtEpochMs = target)
                showSlotEditor = false
            } else {
                Toast.makeText(context, context.getString(R.string.todo_picker_future), Toast.LENGTH_SHORT).show()
            }
        },
        onDismissSlotEditor = { showSlotEditor = false },
        onSave = {
            if (TodoVoiceRecorder.isRecording()) stopVoiceRecording()
            val lines = draftText.trim().lines()
            val title = lines.firstOrNull().orEmpty().trim()
            if (title.isBlank()) {
                Toast.makeText(context, context.getString(R.string.todo_placeholder), Toast.LENGTH_SHORT).show()
            } else {
                val updated = draft.copy(
                    title = title,
                    notes = lines.drop(1).joinToString("\n").trim(),
                )
                TodoStore.upsert(context, updated)
                if (updated.completed) TodoReminderScheduler.cancel(context, updated.id)
                else TodoReminderScheduler.schedule(context, updated)
                onFinish()
            }
        },
        onDelete = {
            TodoReminderScheduler.cancel(context, draft.id)
            TodoStore.delete(context, draft.id)
            onFinish()
        },
        onDismiss = onFinish,
    )

    if (showTagDialog) {
        MiuixAdaptiveDialog(
            onDismissRequest = { showTagDialog = false },
            show = showTagDialog,
            title = stringResource(R.string.todo_add_tag),
            actions = listOf(
                MiuixDialogAction(stringResource(R.string.todo_cancel), { showTagDialog = false }),
                MiuixDialogAction(
                    stringResource(R.string.todo_send),
                    onClick = {
                        val name = tagName.trim()
                        if (name.isNotBlank()) {
                            TodoStore.upsertTag(context, TodoTag(TodoStore.newId(), name))
                            tags = TodoStore.loadTags(context)
                            tagName = ""
                            showTagDialog = false
                        }
                    },
                    primary = true,
                ),
            ),
        ) {
            MiuixLabeledTextField(
                value = tagName,
                onValueChange = { tagName = it },
                label = stringResource(R.string.todo_tag_name),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
