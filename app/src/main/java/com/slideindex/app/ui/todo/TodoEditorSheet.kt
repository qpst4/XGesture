package com.slideindex.app.ui.todo

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.key
import androidx.compose.ui.text.font.FontWeight
import top.yukonga.miuix.kmp.icon.symbol.Ai
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.layout.SheetMotion
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.BoxWithConstraints
import com.slideindex.app.overlay.LocalFrostedGlassDrawable
import com.slideindex.app.overlay.canBlurInOverlay
import com.slideindex.app.ui.miuix.LocalMiuixPageBackdrop
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.squircle.squircleClip
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.Dialog
import com.slideindex.app.R
import com.slideindex.app.todo.TodoItem
import com.slideindex.app.todo.TodoPriority
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.todo.TodoRepeat
import com.slideindex.app.todo.TodoSlotKind
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.TodoSubtask
import com.slideindex.app.todo.TodoTag
import com.slideindex.app.todo.TodoTimeSlot
import com.slideindex.app.ui.ai.SherpaAsr
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Mic
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Tags
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class TodoEditorSection { TAGS, REMINDER, PRIORITY }

@Composable
internal fun TodoEditorSheet(
    show: Boolean,
    /** 快速新建独立 Activity 直接把编辑内容放进 Activity 窗口，避免再叠一层 Dialog 抢输入法焦点。 */
    useOverlayHost: Boolean = false,
    exiting: Boolean = false,
    onExitComplete: () -> Unit = {},
    voiceRecording: Boolean = false,
    draft: TodoItem?,
    draftText: String,
    subtaskInput: String,
    tags: List<TodoTag>,
    slots: List<TodoTimeSlot>,
    onDraftTextChange: (String) -> Unit,
    onSubtaskInputChange: (String) -> Unit,
    onDraftChange: (TodoItem?) -> Unit,
    onAddSubtask: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onRemoveSubtask: (String) -> Unit,
    onPickImage: () -> Unit,
    onRemoveImage: (String) -> Unit,
    onRemoveAudio: (String) -> Unit,
    onVoiceClick: (() -> Unit)? = null,
    onCustomTime: () -> Unit,
    onAddSlot: () -> Unit,
    onNewTag: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    showDateTimePicker: Boolean,
    showSlotEditor: Boolean,
    onConfirmTime: (Long) -> Unit,
    onDismissDateTimePicker: () -> Unit,
    onSaveSlot: (TodoTimeSlot) -> Unit,
    onDismissSlotEditor: () -> Unit,
    onDismiss: () -> Unit,
) {

    if (!show || draft == null) return
    val original = remember(draft.id) { draft }
    val originalText = remember(draft.id) { draftText }
    var discard by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val dirty = draft != original || originalText != draftText || subtaskInput.isNotBlank() || voiceRecording
    val close: () -> Unit = {
        if (dirty) {
            discard = true
        } else onDismiss()
    }
    val title = stringResource(if (original.title.isBlank()) R.string.todo_new else R.string.todo_edit)
    val current = draft
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val rawImePx = WindowInsets.ime.getBottom(density)
    var imePx by remember { mutableIntStateOf(rawImePx) }
    val navPx = WindowInsets.navigationBars.getBottom(density)
    // Only the initial automatic keyboard request and a close with a docked
    // keyboard drive the whole sheet. Tool swaps keep their own fixed slot.
    var enteringWithIme by remember(current.id) {
        mutableStateOf(useOverlayHost && original.title.isBlank() && rawImePx <= navPx)
    }
    var enterTargetPx by remember { mutableIntStateOf(0) }
    // Keep moving while a cold IME starts. Freeze this lead as soon as the
    // system takes over. With a hardware keyboard the editor settles on its own.
    val entryLead = remember(current.id) { Animatable(0f) }
    LaunchedEffect(enteringWithIme, enterTargetPx > navPx) {
        if (enteringWithIme && enterTargetPx <= navPx) {
            entryLead.animateTo(1f, tween(650, easing = FastOutLinearInEasing))
        }
    }
    var exitStartPx by remember { mutableIntStateOf(0) }
    val imeType = WindowInsetsCompat.Type.ime()
    DisposableEffect(view) {
        val root = view.rootView
        val callback = object : WindowInsetsAnimationCompat.Callback(
            WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE,
        ) {
            override fun onStart(
                animation: WindowInsetsAnimationCompat,
                bounds: WindowInsetsAnimationCompat.BoundsCompat,
            ): WindowInsetsAnimationCompat.BoundsCompat {
                if (enteringWithIme && animation.typeMask and imeType != 0) {
                    enterTargetPx = bounds.upperBound.bottom
                }
                return bounds
            }

            override fun onProgress(
                insets: WindowInsetsCompat,
                runningAnimations: MutableList<WindowInsetsAnimationCompat>,
            ): WindowInsetsCompat {
                imePx = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                return insets
            }

            override fun onEnd(animation: WindowInsetsAnimationCompat) {
                if (animation.typeMask and imeType == 0) return
                ViewCompat.getRootWindowInsets(root)?.getInsets(imeType)?.let { imePx = it.bottom }
                enteringWithIme = false
            }
        }
        ViewCompat.setWindowInsetsAnimationCallback(root, callback)
        onDispose { ViewCompat.setWindowInsetsAnimationCallback(root, null) }
    }
    var trayBudgetPx by remember {
        mutableStateOf(with(density) { TodoStore.loadImeTrayHeightDp(context).dp.toPx() })
    }

    val transitionHeight = when {
        exitStartPx > navPx -> exitStartPx
        enteringWithIme -> enterTargetPx.takeIf { it > navPx } ?: trayBudgetPx.toInt()
        else -> 0
    }
    fun keyboardFraction(): Float = if (transitionHeight <= navPx) 1f else
        ((imePx - navPx).toFloat() / (transitionHeight - navPx)).coerceIn(0f, 1f)

    var panel by remember(current.id) { mutableStateOf<TodoEditorSection?>(null) }
    // The remembered (last stable) keyboard tray height is the only budget used
    // during a tool switch. Raw imeBottom is sampled only to refresh that memory
    // while no tool tray is open, and only after the IME has been still for 180ms.
    LaunchedEffect(imePx, panel) {
        if (panel == null && imePx > navPx + with(density) { 80.dp.toPx() }) {
            delay(180)
            // LaunchedEffect(imePx) restarts on every inset change, so reaching
            // here after 180ms means this is the settled keyboard height.
            trayBudgetPx = imePx.toFloat()
            TodoStore.saveImeTrayHeightDp(context, imePx / density.density)
        }
    }
    // Composer visibility. Existing subtasks are always listed; this only controls
    // whether the inline "add subtask" field is shown.
    var showSubtasks by remember(current.id) { mutableStateOf(false) }
    var splitSuggestionDismissed by remember(show, current.id) { mutableStateOf(false) }
    var viewerImagePath by remember { mutableStateOf<String?>(null) }
    var aiRecognizing by remember(show, current.id) { mutableStateOf(false) }
    var aiAudioRecognizing by remember(show, current.id) { mutableStateOf(false) }
    var aiTextRecognizing by remember(show, current.id) { mutableStateOf(false) }
    val editorScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val subtaskFocusRequester = remember { FocusRequester() }
    val recognizeImageForTodo: () -> Unit = {
        val image = current.imagePaths.firstOrNull()
        if (image != null && !aiRecognizing) {
            aiRecognizing = true
            editorScope.launch {
                val result = TodoRecognitionRunner.recognizeImageDraft(
                    context = context,
                    imagePath = image,
                    hint = draftText,
                )
                result.fold(
                    onSuccess = { recognized ->
                        if (recognized == null) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.todo_recognition_none),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            val existing = draftText.trim()
                            val aiText = listOf(recognized.title, recognized.notes)
                                .filter { it.isNotBlank() }
                                .joinToString("\n")
                            val mergedText = if (existing.isBlank()) {
                                aiText
                            } else if (
                                recognized.notes.isNotBlank() &&
                                !existing.contains(recognized.notes)
                            ) {
                                existing + "\n" + recognized.notes
                            } else {
                                existing
                            }
                            if (mergedText.isNotBlank()) onDraftTextChange(mergedText)
                            val matchedTagId = tags.firstOrNull {
                                it.name.equals(recognized.type, ignoreCase = true)
                            }?.id
                            onDraftChange(
                                current.copy(
                                    title = current.title.ifBlank { recognized.title },
                                    notes = current.notes.ifBlank { recognized.notes },
                                    remindAtEpochMs = recognized.remindAtEpochMs
                                        ?: current.remindAtEpochMs,
                                    pinned = current.pinned || recognized.pinned,
                                    tagIds = if (
                                        matchedTagId != null && matchedTagId !in current.tagIds
                                    ) {
                                        current.tagIds + matchedTagId
                                    } else {
                                        current.tagIds
                                    },
                                ),
                            )
                            Toast.makeText(
                                context,
                                context.getString(R.string.todo_ai_image_filled),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onFailure = { error ->
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.todo_recognition_failed,
                                error.message.orEmpty(),
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
                aiRecognizing = false
            }
        }
    }

    val recognizeAudioForTodo: () -> Unit = {
        val item = current
        val audio = item.audioPaths.firstOrNull()
        if (audio != null && !aiAudioRecognizing) {
            aiAudioRecognizing = true
            editorScope.launch {
                val transcript = withContext(Dispatchers.IO) {
                    SherpaAsr.transcribe(context, audio)
                }
                transcript.fold(
                    onSuccess = { text ->
                        onDraftTextChange(text)
                        val result = TodoRecognitionRunner.recognizeTextDraft(context, text)
                        result.fold(
                            onSuccess = { recognized ->
                                if (recognized == null) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.todo_recognition_none),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    val aiText = listOf(recognized.title, recognized.notes)
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n")
                                    if (aiText.isNotBlank()) onDraftTextChange(aiText)
                                    val matchedTagId = tags.firstOrNull {
                                        it.name.equals(recognized.type, ignoreCase = true)
                                    }?.id
                                    onDraftChange(
                                        item.copy(
                                            title = recognized.title.ifBlank { item.title },
                                            notes = recognized.notes.ifBlank { item.notes },
                                            remindAtEpochMs = recognized.remindAtEpochMs
                                                ?: item.remindAtEpochMs,
                                            pinned = item.pinned || recognized.pinned,
                                            tagIds = if (
                                                matchedTagId != null &&
                                                matchedTagId !in item.tagIds
                                            ) {
                                                item.tagIds + matchedTagId
                                            } else {
                                                item.tagIds
                                            },
                                        ),
                                    )
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.todo_ai_audio_filled),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            onFailure = { error ->
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        R.string.todo_recognition_failed,
                                        error.message.orEmpty(),
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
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
                aiAudioRecognizing = false
            }
        }
    }

    val recognizeTextForTodo: () -> Unit = {
        val input = draftText.trim()
        val base = current
        if (input.isNotEmpty() && !aiTextRecognizing) {
            aiTextRecognizing = true
            editorScope.launch {
                val result = TodoRecognitionRunner.recognizeTextDraft(context, input)
                result.fold(
                    onSuccess = { recognized ->
                        if (recognized == null) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.todo_recognition_none),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            val aiText = listOf(recognized.title, recognized.notes)
                                .filter { it.isNotBlank() }
                                .joinToString("\n")
                            if (aiText.isNotBlank()) onDraftTextChange(aiText)
                            val matchedTagId = tags.firstOrNull {
                                it.name.equals(recognized.type, ignoreCase = true)
                            }?.id
                            onDraftChange(
                                base.copy(
                                    title = recognized.title.ifBlank { base.title },
                                    notes = recognized.notes.ifBlank { base.notes },
                                    remindAtEpochMs = recognized.remindAtEpochMs
                                        ?: base.remindAtEpochMs,
                                    pinned = base.pinned || recognized.pinned,
                                    tagIds = if (
                                        matchedTagId != null && matchedTagId !in base.tagIds
                                    ) {
                                        base.tagIds + matchedTagId
                                    } else {
                                        base.tagIds
                                    },
                                ),
                            )
                            Toast.makeText(
                                context,
                                context.getString(R.string.todo_ai_text_filled),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onFailure = { error ->
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.todo_recognition_failed,
                                error.message.orEmpty(),
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
                aiTextRecognizing = false
            }
        }
    }


    val editorContent: @Composable () -> Unit = {
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current

        var lastPanel by remember { mutableStateOf<TodoEditorSection?>(null) }
        var restoringKeyboard by remember { mutableStateOf(false) }
        val showKeyboard: () -> Unit = {
            focusRequester.requestFocus()
            keyboard?.show()
        }
        val collapse: () -> Unit = {
            if (panel != null) {
                restoringKeyboard = true
                showKeyboard()
            }
        }
        val toggle: (TodoEditorSection) -> Unit = { section ->
            when {
                restoringKeyboard -> Unit
                panel == section -> collapse()
                else -> {
                    if (panel == null) {
                        if (imePx > trayBudgetPx) trayBudgetPx = imePx.toFloat()
                        showSubtasks = false
                        // Keep focus: only hide the IME. Clearing focus tears down the input
                        // connection and is a big part of why the old transition felt rebuilt.
                        keyboard?.hide()
                    }
                    restoringKeyboard = false
                    lastPanel = section
                    panel = section
                }
            }
        }
        BackHandler(panel != null && !showDateTimePicker && !showSlotEditor) { collapse() }
        // OverlayBottomSheet subcomposes its content. Reading the IME outside the
        // popup and compensating inside it can pair insets from different frames.
        // Measure a single slot here. While a tool is active only its inner padding
        // moves, so the toolbar and sheet top keep the same position.
        val insetPx = maxOf(imePx, navPx, transitionHeight)
        val visibleTrayPx = if (panel == null) 0f else (trayBudgetPx - insetPx).coerceAtLeast(0f)
        val slotHeight = with(density) {
            if (useOverlayHost) (visibleTrayPx + insetPx).toDp() else visibleTrayPx.toDp()
        }
        val keyboardPadding = if (useOverlayHost) with(density) { insetPx.toDp() } else 0.dp
        val panelProgress = if (trayBudgetPx > 0f) visibleTrayPx / trayBudgetPx else 0f
        LaunchedEffect(imePx, restoringKeyboard, panel) {
            if (restoringKeyboard && panel != null && imePx > navPx + with(density) { 80.dp.toPx() }) {
                delay(180)
                if (restoringKeyboard) {
                    panel = null
                    restoringKeyboard = false
                }
            }
        }
        val splitLines = draftText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val showSplitSuggestion = !splitSuggestionDismissed &&
            splitLines.size > 1 && current.subtasks.isEmpty()
        LaunchedEffect(original.id) {
            if (original.title.isBlank()) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
        // Only fall back after an idle interval. A cold IME can start late,
        // and the automatic focus request must not time out mid-animation.
        LaunchedEffect(enteringWithIme, imePx, enterTargetPx) {
            if (enteringWithIme) {
                delay(650)
                if (imePx <= navPx && rawImePx > navPx) imePx = rawImePx
                enteringWithIme = false
            }
        }
        LaunchedEffect(showSubtasks) {
            if (showSubtasks) subtaskFocusRequester.requestFocus()
        }

        val canRecognize = draftText.isNotBlank() || current.audioPaths.isNotEmpty() || current.imagePaths.isNotEmpty()
        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // User decision: AI recognition stays as the compact chip row ABOVE
            // the input, not in the tool tray below it.
            if (canRecognize) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val aiLabel = stringResource(R.string.todo_ai_text_action)
                    if (draftText.isNotBlank()) {
                        TodoEditorChip(aiLabel, MiuixTheme.colorScheme.primary, MiuixIcons.Symbol.Ai,
                            onClick = recognizeTextForTodo)
                    }
                    if (current.audioPaths.isNotEmpty()) {
                        TodoEditorChip(aiLabel + " · " + stringResource(R.string.todo_voice_start),
                            MiuixTheme.colorScheme.primary, MiuixIcons.Symbol.Ai, onClick = recognizeAudioForTodo)
                    }
                    if (current.imagePaths.isNotEmpty()) {
                        TodoEditorChip(aiLabel + " · " + stringResource(R.string.todo_image_section),
                            MiuixTheme.colorScheme.primary, MiuixIcons.Symbol.Ai, onClick = recognizeImageForTodo)
                    }
                }
            }
            TodoInputCard(
                current = current,
                draftText = draftText,
                onDraftTextChange = onDraftTextChange,
                focusRequester = focusRequester,
                enabled = true,

                onFocusGained = {
                    if (panel != null && !restoringKeyboard) {
                        restoringKeyboard = true
                        keyboard?.show()
                    }
                },
                onInputTapped = {
                    if (panel != null && !restoringKeyboard) {
                        restoringKeyboard = true
                        keyboard?.show()
                    }
                },
                showSubtasks = showSubtasks,
                subtaskFocusRequester = subtaskFocusRequester,
                subtaskInput = subtaskInput,
                onSubtaskInputChange = onSubtaskInputChange,
                onAddSubtask = onAddSubtask,
                onToggleSubtask = onToggleSubtask,
                onRemoveSubtask = onRemoveSubtask,
                onRemoveImage = onRemoveImage,
                onViewImage = { viewerImagePath = it },
                onRemoveAudio = onRemoveAudio,
            )
            val hasAttributes = showSplitSuggestion || current.tagIds.isNotEmpty() ||
                current.priority != TodoPriority.LATER || current.remindAtEpochMs != null
            AnimatedVisibility(
                visible = hasAttributes,
                enter = expandVertically(tween(180), expandFrom = Alignment.Bottom) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(150), shrinkTowards = Alignment.Bottom) + fadeOut(tween(100)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TodoPriorityChip(
                        current = current,
                        onClick = { toggle(TodoEditorSection.PRIORITY) },
                        onClear = { onDraftChange(current.copy(priority = TodoPriority.LATER)) },
                    )
                    TodoReminderChip(
                        current = current,
                        onClick = { toggle(TodoEditorSection.REMINDER) },
                        onClear = {
                            onDraftChange(current.copy(remindAtEpochMs = null, repeat = TodoRepeat.NONE))
                        },
                    )
                    current.tagIds.forEach { tagId ->
                        val tag = tags.firstOrNull { it.id == tagId } ?: return@forEach
                        TodoEditorTagChip(
                            name = localizedTodoTagLabel(tag.name, tag.id),
                            onRemove = {
                                onDraftChange(current.copy(tagIds = current.tagIds - tagId))
                            },
                        )
                    }
                    if (showSplitSuggestion) {
                        TodoSplitSuggestionChip(
                            count = splitLines.size,
                            onClick = {
                                val newSteps = splitLines.map { TodoSubtask(TodoStore.newId(), it) }
                                onDraftTextChange("")
                                onDraftChange(current.copy(title = "", notes = "", subtasks = current.subtasks + newSteps))
                                panel = null
                                restoringKeyboard = false
                                showSubtasks = true
                            },
                            onDismiss = { splitSuggestionDismissed = true },
                        )
                    }
                }
            }

            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val toolbarWidth = maxWidth
                Row(Modifier.horizontalScroll(rememberScrollState()).then(Modifier.widthIn(min = toolbarWidth))
                    .padding(top = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    ToolbarIcon(current.imagePaths.isNotEmpty(), MiuixIcons.Symbol.Image,
                        stringResource(R.string.todo_image_add)) {
                        onPickImage()
                    }
                    ToolbarIcon(panel == TodoEditorSection.TAGS || current.tagIds.isNotEmpty(),
                        MiuixIcons.Symbol.Tags,
                        stringResource(R.string.todo_add_tag)) { toggle(TodoEditorSection.TAGS) }
                    ToolbarIcon(panel == TodoEditorSection.REMINDER || current.remindAtEpochMs != null,
                        MiuixIcons.Symbol.Notifications,
                        stringResource(R.string.todo_reminder)) { toggle(TodoEditorSection.REMINDER) }
                    ToolbarIcon(panel == TodoEditorSection.PRIORITY || current.priority != TodoPriority.LATER,
                        MiuixIcons.Symbol.GridView,
                        stringResource(R.string.todo_priority), accent = priorityColor(current.priority)) { toggle(TodoEditorSection.PRIORITY) }
                    ToolbarIcon(showSubtasks || current.subtasks.isNotEmpty(),
                        MiuixIcons.Symbol.Layers,
                        stringResource(R.string.todo_subtasks_section)) {
                        if (showSubtasks) {
                            showSubtasks = false
                            focusRequester.requestFocus()
                        } else {
                            if (panel != null) {
                                panel = null
                                restoringKeyboard = false
                            }
                            showSubtasks = true
                        }
                    }
                    ToolbarIcon(current.pinned, MiuixIcons.Symbol.Pin,
                        stringResource(if (current.pinned) R.string.todo_unpin else R.string.todo_pin)) {
                        onDraftChange(current.copy(pinned = !current.pinned))
                    }
                    if (onVoiceClick != null) {
                        ToolbarIcon(voiceRecording,
                            MiuixIcons.Symbol.Mic,
                            stringResource(if (voiceRecording) R.string.todo_voice_stop else R.string.todo_voice_start)) {
                            onVoiceClick()
                        }
                    }
                    if (original.title.isNotBlank()) {
                        ToolbarIcon(false, MiuixIcons.Symbol.Delete,
                            stringResource(R.string.todo_delete), idle = MiuixTheme.colorScheme.error) {
                            deleting = true
                        }
                    }
                }
            }
            // The tray is always in composition; clicking a tool only changes the
            // content + reveals it with the IME-driven height fraction. No block is
            // inserted late (which is what made the switch feel "temporarily built").
            Box(Modifier.fillMaxWidth().height(1.dp).graphicsLayer { alpha = panelProgress }
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = .08f)))
            val panelScroll = key(lastPanel) { rememberScrollState() }
            Column(Modifier.fillMaxWidth().height(slotHeight).padding(bottom = keyboardPadding)
                .clipToBounds().verticalScroll(panelScroll)
                .padding(vertical = 8.dp), verticalArrangement = if (lastPanel == TodoEditorSection.PRIORITY)
                    Arrangement.spacedBy(10.dp, Alignment.CenterVertically) else Arrangement.spacedBy(8.dp)) {
                when (lastPanel) {
                    TodoEditorSection.TAGS -> TodoTagsSection(current, tags, onDraftChange, onNewTag)
                    TodoEditorSection.REMINDER -> TodoReminderSection(current, onDraftChange, onCustomTime, onAddSlot, slots)
                    TodoEditorSection.PRIORITY -> TodoPrioritySection(current, onDraftChange)
                    null -> Unit
                    }
            }
        }
    }
    val cancel: @Composable () -> Unit = {
        IconButton(onClick = close) {
            MiuixSymbolIcon(MiuixIcons.Symbol.Close1.at(SymbolWeights.Normal),
                contentDescription = stringResource(R.string.todo_cancel),
                tint = MiuixTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        }
    }
    val headerEnd: @Composable () -> Unit = {
        val canSave = draftText.isNotBlank() && !exiting
        IconButton(enabled = canSave, onClick = onSave) {
            MiuixSymbolIcon(MiuixIcons.Symbol.Ok.at(SymbolWeights.Normal),
                contentDescription = stringResource(R.string.todo_send),
                tint = if (canSave) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurface.copy(alpha = .28f),
                modifier = Modifier.size(24.dp))
        }
    }
    if (useOverlayHost) {
        var visible by remember { mutableStateOf(true) }
        val modalOpen = discard || deleting || showDateTimePicker || showSlotEditor || viewerImagePath != null
        // A native drag can finish before onDismissRequest. Only permit that when
        // neither a draft confirmation nor the keyboard handoff is required.
        val allowDragDismiss = !dirty && !modalOpen && !exiting && panel == null &&
            imePx <= navPx && rawImePx <= navPx
        LaunchedEffect(exiting) {
            if (!exiting) return@LaunchedEffect
            enteringWithIme = false
            if (imePx > navPx && panel == null) {
                exitStartPx = imePx
                ViewCompat.getWindowInsetsController(view)?.hide(imeType)
                // Finish directly at the keyboard endpoint. Asking Miuix to play
                // another dismissal here would leave the editor trailing the IME.
                val hidden = kotlinx.coroutines.withTimeoutOrNull(650L) {
                    while (imePx > navPx) androidx.compose.runtime.withFrameNanos { }
                    true
                }
                if (hidden == true) {
                    onExitComplete()
                    return@LaunchedEffect
                }
                exitStartPx = 0
            }
            visible = false
        }
        // The transparent Activity owns an isolated popup host. Keep the bottom
        // inset inside the surface so there is no exposed strip behind the IME.
        var sheetBounds by remember { mutableStateOf(Rect.Zero) }
        val requestClose by rememberUpdatedState(close)
        val backdrop = LocalMiuixPageBackdrop.current
        val blurEnabled = canBlurInOverlay()
        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier.fillMaxSize()
                .then(backdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                .graphicsLayer {
                // Let Miuix start its own dim transition on the first frame.
                alpha = if (enteringWithIme) 1f else keyboardFraction()
            }.pointerInput(allowDragDismiss, modalOpen, exiting) {
                if (allowDragDismiss || modalOpen || exiting) return@pointerInput
                // Miuix disables scrim taps together with drag dismissal. Observe
                // outside taps only, without taking gestures from the sheet.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val bounds = sheetBounds
                    if (bounds.isEmpty || bounds.contains(down.position)) return@awaitEachGesture
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull() ?: return@awaitEachGesture
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop ||
                            sheetBounds.contains(change.position)) return@awaitEachGesture
                        if (!change.pressed) {
                            requestClose()
                            return@awaitEachGesture
                        }
                    } while (true)
                }
            },
        ) {
            OverlayBottomSheet(
                show = visible,
                modifier = Modifier.layout { measurable, constraints ->
                    val sheet = measurable.measure(constraints)
                    layout(sheet.width, sheet.height) {
                        val offset = if (enteringWithIme && sheet.height > 0) {
                            // Miuix has already placed the sheet below its resting position.
                            // Use the start of that spring to reveal the header immediately.
                            // As the IME arrives, let it drive the remaining travel exactly once.
                            val nativeOffset = coordinates?.let {
                                (it.positionInRoot().y + sheet.height - view.height)
                                    .coerceIn(0f, sheet.height.toFloat())
                            } ?: sheet.height.toFloat()
                            val body = (sheet.height - transitionHeight).coerceAtLeast(0).toFloat()
                            val header = 64.dp.toPx().coerceAtMost(body)
                            val reveal = (header + (body - header) * entryLead.value) *
                                (1f - nativeOffset / sheet.height)
                            (sheet.height - reveal) * (1f - keyboardFraction()) - nativeOffset
                        } else {
                            sheet.height * (1f - keyboardFraction())
                        }
                        sheet.placeRelative(0, offset.roundToInt())
                    }
                }.onGloballyPositioned { sheetBounds = it.boundsInRoot() },
                title = title,
                startAction = cancel,
                endAction = headerEnd,
                insideMargin = DpSize(12.dp, 0.dp),
                defaultWindowInsetsPadding = false,
                enableNestedScroll = false,
                allowDismiss = allowDragDismiss,
                renderInRootScaffold = false,
                motion = SheetMotion.Glass,
                surface = { editorSurface(cornerRadius, blurEnabled && !isOverscroll) },
                onDismissRequest = { if (!exiting && !modalOpen) requestClose() },
                onDismissFinished = onExitComplete,
            ) {
                BackHandler(enabled = !modalOpen && panel == null && !exiting, onBack = close)
                Box(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    editorContent()
                }
            }
        }
        if (exiting) Box(Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
        ) {})
    } else {
        MiuixBottomSheet(
            show = show, onDismissRequest = close, title = title,
            startAction = cancel, endAction = headerEnd,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) { editorContent() }
    }
    if (showDateTimePicker) TodoDateTimePickerSheet(true, current.remindAtEpochMs, onDismissDateTimePicker, onConfirmTime)
    if (showSlotEditor) TodoSlotEditorSheet(true, slots, onDismissSlotEditor, onSaveSlot)
    val dismissDialog = { discard = false; deleting = false }
    MiuixAdaptiveDialog(
        onDismissRequest = dismissDialog,
        show = discard || deleting,
        title = stringResource(if (deleting) R.string.todo_delete else R.string.activity_shortcut_discard_title),
        summary = if (deleting) draftText.lineSequence().firstOrNull() else stringResource(R.string.activity_shortcut_discard_message),
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.todo_cancel), dismissDialog),
            MiuixDialogAction(
                stringResource(if (deleting) R.string.todo_delete else R.string.activity_shortcut_discard_confirm),
                {
                    val delete = deleting
                    dismissDialog()
                    if (delete) onDelete() else onDismiss()
                }, destructive = true,
            ),
        ),
    ) {}
    TodoImagePreviewDialog(viewerImagePath, onDismiss = { viewerImagePath = null })
}

// The editor is in a different window from the underlying app. Its own
// Compose backdrop is reserved for dialogs; sample behind the window here.
@Composable
private fun editorSurface(radius: androidx.compose.ui.unit.Dp, blurEnabled: Boolean): Modifier {
    val view = LocalView.current
    val base = MiuixTheme.colorScheme.surface
    val blur = remember(view, blurEnabled) { if (blurEnabled) LocalFrostedGlassDrawable(view) else null }
    DisposableEffect(blur) { onDispose { blur?.clear() } }
    return Modifier.squircleClip(radius, radius, 0.dp, 0.dp).drawWithCache {
        val bounds = android.graphics.RectF(0f, 0f, size.width, size.height + radius.toPx())
        val tint = base.copy(alpha = if (base.luminance() < .5f) .82f else .78f).toArgb()
        val blurPx = 32.dp.roundToPx()
        onDrawBehind {
            val drawn = blur?.draw(drawContext.canvas.nativeCanvas, bounds, radius.toPx(), blurPx, tint) == true
            if (!drawn) drawRect(base)
        }
    }
}

@Composable
private fun TodoEditorChip(
    label: String,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    symbol: VariableSymbol? = null,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val height = maxOf(32.dp, with(LocalDensity.current) { 22.sp.toDp() + 8.dp })
    Row(
        Modifier.height(height).clip(RoundedCornerShape(50))
            .background(lerp(colors.surface, colors.onSurface, .075f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 10.dp, end = if (onRemove == null) 10.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (symbol != null) {
            MiuixSymbolIcon(symbol.at(SymbolWeights.Medium), contentDescription = null,
                tint = tint, modifier = Modifier.size(16.dp))
        }
        if (symbol != null) Spacer(Modifier.width(5.dp))
        Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (onRemove != null) {
            Box(Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onRemove),
                contentAlignment = Alignment.Center) {
                MiuixSymbolIcon(MiuixIcons.Symbol.Close1.at(SymbolWeights.Regular),
                    contentDescription = stringResource(R.string.todo_cancel) + " " + label,
                    tint = colors.onSurfaceSecondary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun TodoPriorityChip(current: TodoItem, onClick: () -> Unit, onClear: () -> Unit) {
    val label = when (current.priority) {
        TodoPriority.URGENT_IMPORTANT -> R.string.todo_priority_urgent_important
        TodoPriority.IMPORTANT_NOT_URGENT -> R.string.todo_priority_important
        TodoPriority.URGENT_NOT_IMPORTANT -> R.string.todo_priority_urgent
        TodoPriority.LATER -> return
    }
    TodoEditorChip(stringResource(label), priorityColor(current.priority), MiuixIcons.Symbol.GridView, onClick, onClear)
}

@Composable
private fun MoreAction(label: String, danger: Boolean = false, busy: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = .055f))
        .clickable(enabled = !busy, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (danger) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurface,
            style = MiuixTheme.textStyles.body2, modifier = Modifier.weight(1f))
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun ToolbarIcon(
    selected: Boolean,
    icon: VariableSymbol,
    label: String,
    accent: Color = MiuixTheme.colorScheme.primary,
    idle: Color = MiuixTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    val fill by animateColorAsState(if (selected) accent else accent.copy(alpha = 0f),
        tween(130), label = "toolFill")
    Box(
        modifier = Modifier.size(40.dp).padding(2.dp).clip(RoundedCornerShape(10.dp))
            .background(fill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (!selected) idle else if (accent.luminance() > .65f) Color.Black else Color.White
        MiuixSymbolIcon(
            icon.at(SymbolWeights.Medium),
            contentDescription = label,
            modifier = Modifier.size(21.dp),
            tint = tint,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodoTagsSection(
    current: TodoItem,
    tags: List<TodoTag>,
    onDraftChange: (TodoItem?) -> Unit,
    onNewTag: () -> Unit,
) {
    EditorOptions {
        tags.forEach { tag ->
            val selected = tag.id in current.tagIds
            EditorOption(localizedTodoTagLabel(tag.name, tag.id), selected, MiuixIcons.Symbol.Tags) {
                val ids = if (selected) current.tagIds - tag.id else current.tagIds + tag.id
                onDraftChange(current.copy(tagIds = ids))
            }
        }
        EditorOption(stringResource(R.string.todo_new_tag), icon = MiuixIcons.Symbol.Add, onClick = onNewTag)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorOptions(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun EditorOption(
    label: String,
    selected: Boolean? = null,
    icon: VariableSymbol? = null,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val active = selected == true
    val shape = RoundedCornerShape(14.dp)
    val tint = if (active) colors.onPrimary else colors.onSurface
    Row(
        modifier = Modifier.heightIn(min = 40.dp).clip(shape)
            .then(if (active) Modifier.background(colors.primary)
                else Modifier.border(1.dp, colors.onSurface.copy(alpha = .09f), shape))
            .then(if (selected != null) Modifier.selectable(selected, onClick = onClick)
                else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            MiuixSymbolIcon(icon.at(SymbolWeights.Medium), null, Modifier.size(16.dp), tint)
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val standardReminders = listOf(
    TodoTimeSlot("m15", minutes = 15), TodoTimeSlot("m60", minutes = 60),
    TodoTimeSlot("pm", kind = TodoSlotKind.ABSOLUTE, hour = 17),
    TodoTimeSlot("am", kind = TodoSlotKind.ABSOLUTE, dayOffset = 1, hour = 7),
)

@Composable
private fun TodoReminderSection(
    current: TodoItem,
    onDraftChange: (TodoItem?) -> Unit,
    onCustomTime: () -> Unit,
    onAddSlot: () -> Unit,
    slots: List<TodoTimeSlot>,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - now % 60_000L)
            now = System.currentTimeMillis()
        }
    }
    val choices = remember(slots) {
        (standardReminders + slots).distinctBy {
            if (it.kind == TodoSlotKind.RELATIVE) it.minutes.toString() else "${it.dayOffset}/${it.hour}/${it.minute}"
        }
    }
    val reminder = current.remindAtEpochMs
    EditorOptions {
        choices.forEach { slot ->
            val target = slotEpochMs(slot, now)
            if (target > now) {
                EditorOption(slotLabel(slot), target / 60000 == reminder?.div(60000)) {
                    val time = slotEpochMs(slot)
                    if (time > System.currentTimeMillis()) onDraftChange(current.copy(remindAtEpochMs = time))
                }
            }
        }
        EditorOption(stringResource(R.string.todo_custom_time), onClick = onCustomTime)
        EditorOption(stringResource(R.string.todo_add_slot), onClick = onAddSlot)
        if (reminder != null || current.repeat != TodoRepeat.NONE) {
            EditorOption(stringResource(R.string.todo_reminder_clear)) {
                onDraftChange(current.copy(remindAtEpochMs = null, repeat = TodoRepeat.NONE))
            }
        }
    }
    if (reminder != null) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.onSurface.copy(alpha = .07f)))
        EditorOptions {
            TodoRepeat.entries.forEach { rule ->
                EditorOption(repeatLabel(rule), current.repeat == rule) {
                    onDraftChange(current.copy(repeat = rule))
                }
            }
        }
    }
}

@Composable
private fun TodoEditorTagChip(name: String, onRemove: () -> Unit) {
    TodoEditorChip(name, symbol = MiuixIcons.Symbol.Tags, onRemove = onRemove)
}

@Composable
private fun TodoSplitSuggestionChip(count: Int, onClick: () -> Unit, onDismiss: () -> Unit) {
    TodoEditorChip(stringResource(R.string.todo_split_into_subtasks, count),
        MiuixTheme.colorScheme.primary, onClick = onClick, onRemove = onDismiss)
}

@Composable
private fun TodoReminderChip(current: TodoItem, onClick: () -> Unit, onClear: () -> Unit) {
    val remind = current.remindAtEpochMs ?: return
    val repeat = repeatLabel(current.repeat)
    TodoEditorChip(reminderText(remind) + if (current.repeat != TodoRepeat.NONE) " · $repeat" else "",
        symbol = MiuixIcons.Symbol.Notifications, onClick = onClick, onRemove = onClear)
}

// Keep selection and IME composition in the editor. Only external changes (AI fill,
// split and subtask reset) should replace the text and move the caret.
@Composable
private fun rememberDraftField(value: String, onChange: (String) -> Unit): TextFieldState {
    val field = remember { TextFieldState(value) }
    val emit by rememberUpdatedState(onChange)
    var lastValue by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != lastValue) {
            lastValue = value
            field.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { text ->
            if (text != lastValue) {
                lastValue = text
                emit(text)
            }
        }
    }
    return field
}

@Composable
private fun TodoInputCard(
    current: TodoItem,
    draftText: String,
    onDraftTextChange: (String) -> Unit,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    onFocusGained: (() -> Unit)? = null,
    onInputTapped: (() -> Unit)? = null,
    showSubtasks: Boolean,
    subtaskFocusRequester: FocusRequester,
    subtaskInput: String,
    onSubtaskInputChange: (String) -> Unit,
    onAddSubtask: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onRemoveSubtask: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onViewImage: (String) -> Unit = {},
    onRemoveAudio: (String) -> Unit = {},
) {

    val latestInputTap by rememberUpdatedState(onInputTapped)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .pointerInput(Unit) {
                // TextField keeps focus while a tool tray is open, so tapping it does
                // not emit onFocusChanged again. Observe (without consuming) the first
                // down so the tray can collapse and the keyboard come back naturally.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    latestInputTap?.invoke()
                }
            },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicTextField(
                state = rememberDraftField(draftText, onDraftTextChange),
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 6),
                enabled = enabled,
                textStyle = MiuixTheme.textStyles.body1.copy(color = MiuixTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { state ->
                        if (state.isFocused) onFocusGained?.invoke()
                    },
                decorator = { innerTextField ->
                    Box {
                        if (draftText.isBlank()) {
                            Text(
                                text = stringResource(R.string.todo_placeholder),
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (current.imagePaths.isNotEmpty() || current.audioPaths.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    current.imagePaths.forEach { path ->
                        TodoImageThumb(
                            path = path,
                            onRemove = { onRemoveImage(path) },
                            onView = { onViewImage(path) },
                        )
                    }
                    current.audioPaths.forEach { path ->
                        TodoAudioBar(path = path, onRemove = { onRemoveAudio(path) })
                    }
                }
            }
            // Keep this container (and its AnimatedVisibility) in composition from the start.
            // If the whole block is wrapped in `if (showSubtasks)`, its first frame already has
            // visible=true and the enter transition is skipped — the field just pops in.
            Column(
                modifier = Modifier.fillMaxWidth().animateContentSize(tween(200)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                current.subtasks.forEach { step ->
                    SubtaskRow(
                        step = step,
                        showDelete = showSubtasks,
                        onToggle = { onToggleSubtask(step.id) },
                        onRemove = { onRemoveSubtask(step.id) },
                    )
                }
                AnimatedVisibility(
                    visible = showSubtasks,
                    enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(160)),
                ) {
                    SubtaskComposerRow(
                        value = subtaskInput,
                        onValueChange = onSubtaskInputChange,
                        onAdd = onAddSubtask,
                        focusRequester = subtaskFocusRequester,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtaskComposerRow(
    value: String,
    onValueChange: (String) -> Unit,
    onAdd: () -> Unit,
    focusRequester: FocusRequester,
) {
    GlassTextField(
        state = rememberDraftField(value, onValueChange),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .focusRequester(focusRequester),
        label = stringResource(R.string.todo_add_subtask),
        useLabelAsPlaceholder = true,
        insideMargin = DpSize(12.dp, 10.dp),
        cornerRadius = 14.dp,
        colors = GlassTextFieldDefaults.textFieldColors(
            backgroundColor = MiuixTheme.colorScheme.onSurface.copy(alpha = .055f),
            borderColor = Color.Transparent,
        ),
        textStyle = MiuixTheme.textStyles.body2,
        leadingIcon = {
            MiuixSymbolIcon(
                MiuixIcons.Symbol.Add.at(SymbolWeights.Medium),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, end = 8.dp).size(18.dp),
            )
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        onKeyboardAction = { onAdd() },
        lineLimits = TextFieldLineLimits.SingleLine,
    )
}

@Composable
private fun SubtaskRow(
    step: TodoSubtask,
    showDelete: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val done by animateFloatAsState(if (step.done) 1f else 0f, tween(170), label = "subtaskDone")
    val checkFill by animateColorAsState(
        if (step.done) colors.primary else Color.Transparent, tween(160), label = "subtaskCheckFill",
    )
    val checkBorder by animateColorAsState(
        if (step.done) colors.primary else colors.onSurfaceSecondary.copy(alpha = 0.55f),
        tween(160), label = "subtaskCheckBorder",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(checkFill)
                .border(width = 1.dp, color = checkBorder, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MiuixSymbolIcon(
                MiuixIcons.Symbol.Ok.at(SymbolWeights.Medium), contentDescription = null,
                tint = colors.surface,
                modifier = Modifier.size(13.dp).alpha(done),
            )
        }
        Text(
            text = step.title,
            style = MiuixTheme.textStyles.body2,
            color = if (step.done) colors.onSurfaceSecondary else colors.onSurface,
            textDecoration = if (step.done) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showDelete) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                MiuixSymbolIcon(
                    MiuixIcons.Symbol.Delete.at(SymbolWeights.Medium),
                    contentDescription = stringResource(R.string.todo_remove),
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceSecondary,
                )
            }
        }
    }
}

@Composable
private fun TodoPrioritySection(current: TodoItem, onDraftChange: (TodoItem?) -> Unit) {
    val priorities = listOf(
        TodoPriority.URGENT_IMPORTANT to (stringResource(R.string.todo_priority_urgent_important) to stringResource(R.string.todo_priority_urgent_important_sub)),
        TodoPriority.IMPORTANT_NOT_URGENT to (stringResource(R.string.todo_priority_important) to stringResource(R.string.todo_priority_important_sub)),
        TodoPriority.URGENT_NOT_IMPORTANT to (stringResource(R.string.todo_priority_urgent) to stringResource(R.string.todo_priority_urgent_sub)),
        TodoPriority.LATER to (stringResource(R.string.todo_priority_later) to stringResource(R.string.todo_priority_later_sub)),
    )
    priorities.chunked(2).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { (priority, labels) ->
                val selected = current.priority == priority
                val colors = MiuixTheme.colorScheme
                val accent = priorityColor(priority)
                val shape = RoundedCornerShape(16.dp)
                val fill by animateColorAsState(accent.copy(alpha = if (selected) .13f else 0f),
                    tween(160), label = "priorityFill")
                val border by animateColorAsState(if (selected) accent else colors.onSurface.copy(alpha = .09f),
                    tween(160), label = "priorityBorder")
                Row(
                    Modifier.weight(1f).heightIn(min = 70.dp).clip(shape).background(fill)
                        .border(if (selected) 2.dp else 1.dp, border, shape)
                        .clickable { onDraftChange(current.copy(priority = priority)) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(9.dp).background(accent, CircleShape))
                    Column {
                        Text(labels.first, color = if (selected) accent else colors.onSurface,
                            style = MiuixTheme.textStyles.body2, fontSize = 15.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                        Text(labels.second, style = MiuixTheme.textStyles.footnote2, fontSize = 13.sp,
                            color = colors.onSurfaceSecondary)
                    }
                }
            }
        }
    }
}
