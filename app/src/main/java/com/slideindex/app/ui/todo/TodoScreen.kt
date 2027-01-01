package com.slideindex.app.ui.todo

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.icon.symbol.Alarm
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import androidx.compose.foundation.text.input.clearText
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import com.slideindex.app.ui.SymbolsIcon
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Tags
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.todo.TodoCalendarSync
import com.slideindex.app.todo.TodoFilter
import com.slideindex.app.todo.TodoItem
import com.slideindex.app.todo.TodoPriority
import com.slideindex.app.todo.TodoReminderScheduler
import com.slideindex.app.todo.TodoRepeat
import com.slideindex.app.todo.TodoSlotKind
import com.slideindex.app.todo.TodoSort
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.TodoSubtask
import com.slideindex.app.todo.TodoTag
import com.slideindex.app.todo.TodoTimeSlot
import com.slideindex.app.todo.TodoView
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixGlassIconDropdown
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.LocalMiuixScreenBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.icon.symbol.Add
import com.slideindex.app.ui.miuix.MiuixSettingsFabInset
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.rememberGlassBlurStyle
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SplitScreenVertical
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The search field is not a keyboard proxy: only the two explicit transitions
 * follow IME travel. Hiding the keyboard to read results keeps the query visible. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun rememberSearchProgress(open: Boolean, onClosed: () -> Unit): androidx.compose.runtime.State<Float> {
    val progress = remember { Animatable(0f) }
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    val navigation = WindowInsets.navigationBars
    LaunchedEffect(open) {
        fun height(insets: WindowInsets) =
            (insets.getBottom(density) - navigation.getBottom(density)).coerceAtLeast(0)
        val initial = height(ime)
        if (open && initial == 0) {
            // Show a short lead while the input method starts. Do not replace the
            // Activity's insets listener or wait indefinitely for a floating IME.
            val lead = launch {
                if (progress.value < .22f) progress.animateTo(.22f, tween(360, easing = LinearOutSlowInEasing))
            }
            val travel = withTimeoutOrNull(560L) {
                snapshotFlow { height(target) }.first { it > 0 }
            }
            lead.cancel()
            if (travel != null) {
                val start = progress.value
                withTimeoutOrNull(600L) {
                    snapshotFlow { height(ime) }.first { px ->
                        val next = start + (1f - start) * (px.toFloat() / travel).coerceIn(0f, 1f)
                        if (next > progress.value) progress.snapTo(next)
                        px >= travel
                    }
                }
            }
        } else if (!open && initial > 0 && progress.value > 0f) {
            val start = progress.value
            withTimeoutOrNull(480L) {
                snapshotFlow { height(ime) }.first { px ->
                    progress.snapTo(minOf(progress.value, start * px / initial))
                    px == 0
                }
            }
        }
        val end = if (open) 1f else 0f
        if (progress.value != end) progress.animateTo(end, tween(175))
        if (!open) onClosed()
    }
    return progress.asState()
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodoScreen(
    onBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit = {},
    onOpenTodoPreferences: () -> Unit = {},
    onOpenTodoRecognition: (() -> Unit)? = null,
    sidebarMode: Boolean = false,
    sidebarBackgroundArgb: Int? = null,
    sidebarTagsSearchAtBottom: Boolean = false,
    sidebarWidthPercent: Float = 92f,
    sidebarBlurActive: Boolean = false,
    sidebarImeInset: Dp = 0.dp,
    sidebarBottomBackgroundAlpha: Float = 0.97f,
    sidebarBottomBlurRadiusDp: Float = 0f,
) {
    val context = LocalContext.current
    val bottomHazeState = remember { HazeState() }
    var items by remember { mutableStateOf(TodoStore.loadItems(context)) }
    var tags by remember { mutableStateOf(TodoStore.loadTags(context)) }
    var selectedTagId by remember { mutableStateOf<String?>(null) }
    val searchField = remember { TextFieldState() }
    val query = searchField.text.toString()
    var showCompleted by remember { mutableStateOf(false) }
    var showUndated by remember { mutableStateOf(true) }
    var showTagFilters by remember { mutableStateOf(true) }
    var todoPrefs by remember { mutableStateOf(TodoStore.loadPreferences(context)) }
    var view by remember { mutableStateOf(todoPrefs.view) }
    var sort by remember { mutableStateOf(todoPrefs.sort) }
    var filter by remember { mutableStateOf(todoPrefs.filter) }
    val listState = rememberLazyListState()
    val updateView: (TodoView) -> Unit = { value ->
        view = value
        listState.requestScrollToItem(0)
        val next = todoPrefs.copy(view = value)
        todoPrefs = next
        TodoStore.savePreferences(context, next)
    }
    var showManage by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<TodoItem?>(null) }
    var draftText by remember { mutableStateOf("") }
    var subtaskInput by remember { mutableStateOf("") }
    var showTagDialog by remember { mutableStateOf(false) }
    var showTagManager by remember { mutableStateOf(false) }
    var tagName by remember { mutableStateOf("") }
    var editingTag by remember { mutableStateOf<TodoTag?>(null) }
    var tagColorArgb by remember { mutableStateOf(0xFF5B8DEF) }

    var selectedDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val selectedDate = LocalDate.ofEpochDay(selectedDay)
    var searching by remember { mutableStateOf(false) }
    // Keep the search host alive through collapse, including the calendar's
    // switch back to its own scaffold. The lazy item may scroll off screen.
    var searchMounted by remember { mutableStateOf(false) }
    var requestSearchFocus by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val closeSearch = {
        requestSearchFocus = false
        focusManager.clearFocus()
        searching = false
    }
    BackHandler(enabled = searching && !showManage && !showTagManager, onBack = closeSearch)
    val searchProgress = rememberSearchProgress(searching) {
        searchMounted = false
        searchField.clearText()
    }
    var quadrantFilter by remember { mutableStateOf<TodoPriority?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showBatchTagDialog by remember { mutableStateOf(false) }
    var showBatchPriorityDialog by remember { mutableStateOf(false) }
    var slots by remember { mutableStateOf(TodoStore.loadSlots(context)) }
    var showDateTimePicker by remember { mutableStateOf(false) }
    var showSlotEditor by remember { mutableStateOf(false) }
    var voiceRecording by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        items = TodoStore.loadItems(context)
        tags = TodoStore.loadTags(context)
        val freshPrefs = TodoStore.loadPreferences(context)
        todoPrefs = freshPrefs
        view = freshPrefs.view
        sort = freshPrefs.sort
        filter = freshPrefs.filter
        onPauseOrDispose { }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val path = TodoStore.importImage(context, uri)
            if (path != null) {
                val current = draft
                if (current != null) {
                    draft = current.copy(imagePaths = current.imagePaths + path)
                }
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
        if (path != null) {
            draft = draft?.let { it.copy(audioPaths = it.audioPaths + path) }
        }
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

    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val copyClipboard: (String) -> Unit = { text ->
        clipboard?.setPrimaryClip(ClipData.newPlainText("todo", text))
        Toast.makeText(context, context.getString(R.string.todo_exported), Toast.LENGTH_SHORT).show()
    }

    // 日历标签始终保留；关闭同步时只隐藏日历条目，并在点击该标签时提示开启同步。
    val visibleTags = tags
    val tagNameOf: (String) -> String = { id -> visibleTags.firstOrNull { it.id == id }?.name.orEmpty() }
    val selectedTagName = selectedTagId?.let(tagNameOf)

    var minute by remember { mutableStateOf(System.currentTimeMillis() / 60000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60000L - System.currentTimeMillis() % 60000L)
            minute = System.currentTimeMillis() / 60000L
        }
    }
    val today = LocalDate.now()
    val now = System.currentTimeMillis()

    val loaded = remember(items, minute, tags, selectedTagId, query, filter, sort, todoPrefs.calendarSync) {
        items.filter { item ->
            if (!todoPrefs.calendarSync && item.calendarEventId != null) return@filter false
            if (item.calendarEventId != null &&
                item.calendarEventEndEpochMs?.let { it < now } == true
            ) return@filter false
            val matchesTag = selectedTagId == null || selectedTagId in item.tagIds
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.notes.contains(query, ignoreCase = true) ||
                item.subtasks.any { it.title.contains(query, ignoreCase = true) } ||
                item.tagIds.any { tagNameOf(it).contains(query, ignoreCase = true) }
            val matchesFilter = when (filter) {
                TodoFilter.ALL -> true
                TodoFilter.DUE_TODAY -> item.remindAtEpochMs?.let { dayOf(it) == today } == true
                TodoFilter.OVERDUE -> !item.completed &&
                    item.remindAtEpochMs?.let { it < now } == true
                TodoFilter.WITH_REMINDER -> item.remindAtEpochMs != null
                TodoFilter.WITH_IMAGE -> item.imagePaths.isNotEmpty()
                TodoFilter.UNCATEGORIZED -> item.tagIds.isEmpty()
            }
            matchesTag && matchesQuery && matchesFilter
        }.let { list ->
            when (sort) {
                TodoSort.DEFAULT -> list.sortedWith(
                    compareBy<TodoItem>({ !it.pinned }, { it.completed }, { it.order }),
                )
                TodoSort.REMINDER -> list.sortedWith(
                    compareBy<TodoItem>(
                        { !it.pinned },
                        { it.completed },
                        { it.remindAtEpochMs ?: Long.MAX_VALUE },
                    ),
                )
                TodoSort.MANUAL -> list.sortedWith(
                    compareBy<TodoItem>({ !it.pinned }, { it.completed }, { it.order }),
                )
            }
        }
    }
    val active = loaded.filterNot { it.completed }
    val byDate = remember(loaded) { loaded.filter { it.remindAtEpochMs != null }.groupBy { dayOf(it.remindAtEpochMs!!) } }
    val completed = loaded.filter { it.completed }
    val overdueAll = items.filter {
        if (!todoPrefs.calendarSync && it.calendarEventId != null) return@filter false
        !it.completed && it.remindAtEpochMs?.let { at -> at < System.currentTimeMillis() } == true
    }
    val selectionMode = selectedIds.isNotEmpty()
    val allSelectedPinned = selectedIds.isNotEmpty() &&
        items.filter { it.id in selectedIds }.all { it.pinned }
    val pinActionLabel = stringResource(
        if (allSelectedPinned) R.string.todo_unpin else R.string.todo_pin,
    )
    val toggleSubtask: (TodoItem, String) -> Unit = { targetItem, subtaskId ->
        val all = TodoStore.loadItems(context)
        val updated = all.map { item ->
            if (item.id == targetItem.id) {
                item.copy(
                    subtasks = item.subtasks.map { step ->
                        if (step.id == subtaskId) step.copy(done = !step.done) else step
                    },
                )
            } else {
                item
            }
        }
        TodoStore.saveItems(context, updated)
        items = TodoStore.loadItems(context)
    }

    val openNewWithPriority: (TodoPriority?) -> Unit = { priority ->
        val calendarRemind = if (view == TodoView.CALENDAR) {

            calendarReminder(selectedDate, java.time.ZonedDateTime.now())
        } else {
            null
        }
        context.startActivity(
            Intent(context, TodoQuickAddActivity::class.java).apply {
                putExtra(TodoQuickAddActivity.EXTRA_PRIORITY, (priority ?: TodoPriority.LATER).name)
                calendarRemind?.let { putExtra(TodoQuickAddActivity.EXTRA_REMINDER, it) }
                // 先选了标签筛选再新建时，沿用当前标签，工具栏标签按钮随非空 tagIds 自动高亮。
                selectedTagId?.takeIf { id -> visibleTags.any { it.id == id } }
                    ?.let { putExtra(TodoQuickAddActivity.EXTRA_TAG_ID, it) }
            },
        )
    }
    val openNew = {
        openNewWithPriority(if (view == TodoView.QUADRANT) quadrantFilter else null)
    }
    val openEdit: (TodoItem) -> Unit = { item ->
        context.startActivity(
            Intent(context, TodoQuickAddActivity::class.java)
                .putExtra(TodoQuickAddActivity.EXTRA_EDIT_ID, item.id),
        )
    }
    val taskRow: @Composable (TodoItem) -> Unit = { item ->
        TodoRow(
            item = item,
            compactReminder = sidebarMode,
            tagNames = item.tagIds.map(tagNameOf).filter { it.isNotBlank() },
            onToggle = { checked ->
                TodoStore.toggleCompleted(context, item.id, checked)
                if (checked) TodoReminderScheduler.cancel(context, item.id)
                else TodoReminderScheduler.schedule(context, item.copy(completed = false))
                items = TodoStore.loadItems(context)
            },
            onClick = { openEdit(item) },
            selectionMode = selectionMode,
            selected = item.id in selectedIds,
            onToggleSelect = {
                selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
            },
            onLongClick = { selectedIds = selectedIds + item.id },
            onRemindChange = { target ->
                val updated = item.copy(remindAtEpochMs = target)
                TodoStore.upsert(context, updated)
                TodoReminderScheduler.schedule(context, updated)
                items = TodoStore.loadItems(context)
            },
            onSubtaskToggle = { subtaskId -> toggleSubtask(item, subtaskId) },
        )
    }

    val saveDraft = {
        if (TodoVoiceRecorder.isRecording()) stopVoiceRecording()
        val current = draft
        if (current != null) {
            val lines = draftText.trim().lines()
            val title = lines.firstOrNull().orEmpty().trim()
            if (title.isBlank()) {
                Toast.makeText(context, context.getString(R.string.todo_placeholder), Toast.LENGTH_SHORT).show()
            } else {
                val notes = lines.drop(1).joinToString("\n").trim()
                val updated = current.copy(title = title, notes = notes)
                TodoStore.upsert(context, updated)
                if (updated.completed) TodoReminderScheduler.cancel(context, updated.id)
                else TodoReminderScheduler.schedule(context, updated)
                items = TodoStore.loadItems(context)
                showEditor = false
                draft = null
                Toast.makeText(context, context.getString(R.string.todo_saved), Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------- 系统日历同步 ----------
    val todoScope = rememberCoroutineScope()
    var isSyncingCalendar by remember { mutableStateOf(false) }
    var pendingCalendarPermission by remember { mutableStateOf(false) }
    val runCalendarSync: () -> Unit = {
        todoScope.launch {
            isSyncingCalendar = true
            val result = runCatching { TodoCalendarSync.sync(context) }
            items = TodoStore.loadItems(context)
            isSyncingCalendar = false
            result.fold(
                onSuccess = { synced ->
                    if (!sidebarMode && synced.total > 0) {
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.todo_calendar_sync_done,
                                synced.imported + synced.updated,
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onFailure = { error ->
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.todo_calendar_sync_failed,
                            error.message ?: error.javaClass.simpleName,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
    }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            runCalendarSync()
        } else {
            isSyncingCalendar = false
            if (pendingCalendarPermission) {
                Toast.makeText(
                    context,
                    context.getString(R.string.todo_calendar_permission_denied),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            pendingCalendarPermission = false
        }
    }
    val requestCalendarSync: () -> Unit = {
        if (!isSyncingCalendar) {
            if (TodoCalendarSync.hasPermission(context)) {
                runCalendarSync()
            } else {
                pendingCalendarPermission = true
                isSyncingCalendar = true
                calendarPermissionLauncher.launch(TodoCalendarSync.PERMISSION)
            }
        }
    }
    LaunchedEffect(todoPrefs.calendarSync, todoPrefs.calendarSyncRange) {
        if (todoPrefs.calendarSync) requestCalendarSync()
    }

    val priorityColorScheme = todoPriorityColors(todoPrefs)
    val filterLabel = stringResource(
        when (filter) {
            TodoFilter.ALL -> R.string.todo_filter_all
            TodoFilter.DUE_TODAY -> R.string.todo_filter_due_today
            TodoFilter.OVERDUE -> R.string.todo_filter_overdue
            TodoFilter.WITH_REMINDER -> R.string.todo_filter_with_reminder
            TodoFilter.WITH_IMAGE -> R.string.todo_filter_with_image
            TodoFilter.UNCATEGORIZED -> R.string.todo_filter_uncategorized
        },
    )
    val sortLabel = stringResource(
        when (sort) {
            TodoSort.DEFAULT -> R.string.todo_sort_default
            TodoSort.REMINDER -> R.string.todo_sort_reminder
            TodoSort.MANUAL -> R.string.todo_sort_manual
        },
    )
    val settingSummary = buildList {
        if (filter != TodoFilter.ALL) {
            add(stringResource(R.string.todo_setting_filter_prefix) + filterLabel)
        }
        if (sort != TodoSort.DEFAULT) {
            add(stringResource(R.string.todo_setting_sort_prefix) + sortLabel)
        }
    }.joinToString(" · ")
    val sidebarControlsAtBottom = sidebarMode && sidebarTagsSearchAtBottom
    var sidebarControlsHeight by remember { mutableStateOf(112.dp) }
    val density = LocalDensity.current

    CompositionLocalProvider(
        LocalTodoPriorityColors provides priorityColorScheme,
        LocalTodoShowItemDateTime provides todoPrefs.showItemDateTime,
    ) {
    Box(Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (sidebarMode) Modifier.hazeSource(bottomHazeState) else Modifier),
    ) {
    TodoCalendarScaffold(
        calendar = view == TodoView.CALENDAR && !searchMounted,
        searching = searchMounted,
        selectedDate = selectedDate, today = today, byDate = byDate,
        showLunar = todoPrefs.calendarShowLunar, onSelectDate = { selectedDay = it.toEpochDay() },
        weekMode = todoPrefs.calendarWeekMode,
        onWeekModeChange = { value ->
            val next = todoPrefs.copy(calendarWeekMode = value)
            todoPrefs = next
            TodoStore.savePreferences(context, next)
        },
        sidebarMode = sidebarMode,
        sidebarBackgroundArgb = sidebarBackgroundArgb,
        sidebarBlurActive = sidebarBlurActive,
        listState = listState,
        title = stringResource(R.string.todo_title),
        onBack = if (searchMounted) closeSearch else onBack,
        actions = {
            if (!sidebarMode) {
            // Standard Miuix top-bar actions: each control is its own 44dp glass
            // button (AdaptiveTopAppBar already supplies the 8dp row spacing).
            TodoViewSwitcher(view, updateView)
            GlassIconButton(onClick = {
                if (searching) {
                    closeSearch()
                } else {
                    listState.requestScrollToItem(0)
                    requestSearchFocus = true
                    searchMounted = true
                    searching = true
                }
            }) {
                Box(contentAlignment = Alignment.Center) {
                    MiuixSymbolIcon(
                        MiuixIcons.Symbol.Search.at(SymbolWeights.Normal),
                        contentDescription = if (searching) null else stringResource(R.string.todo_search_hint),
                        modifier = Modifier.size(28.dp).graphicsLayer {
                            alpha = 1f - searchProgress.value
                            scaleX = .75f + .25f * alpha
                            scaleY = scaleX
                        },
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                    MiuixSymbolIcon(
                        MiuixIcons.Symbol.Close.at(SymbolWeights.Normal),
                        contentDescription = if (searching) stringResource(R.string.todo_cancel) else null,
                        modifier = Modifier.size(26.dp).graphicsLayer {
                            alpha = searchProgress.value
                            scaleX = .75f + .25f * alpha
                            scaleY = scaleX
                        },
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
            MiuixGlassIconDropdown(
                icon = MiuixIcons.Symbol.More.toImageVector(SymbolWeights.Normal),
                contentDescription = stringResource(R.string.todo_more_settings),
                entries = listOf(DropdownEntry(items = buildList {
                    add(DropdownItem(text = stringResource(R.string.todo_filter), onClick = { showManage = true }))
                    if (view == TodoView.CALENDAR) {
                        add(DropdownItem(text = stringResource(if (todoPrefs.calendarShowLunar)
                            R.string.todo_calendar_hide_lunar else R.string.todo_calendar_show_lunar), onClick = {
                            todoPrefs = todoPrefs.copy(calendarShowLunar = !todoPrefs.calendarShowLunar)
                            TodoStore.savePreferences(context, todoPrefs)
                        }))
                    }
                    add(DropdownItem(text = stringResource(R.string.todo_calendar_sync), onClick = {
                        if (!isSyncingCalendar) requestCalendarSync()
                    }))
                    add(DropdownItem(text = stringResource(R.string.todo_notification_settings_title),
                        onClick = onOpenNotificationSettings))
                    add(DropdownItem(text = stringResource(R.string.todo_preferences_title), onClick = onOpenTodoPreferences))
                    if (onOpenTodoRecognition != null) {
                        add(DropdownItem(
                            text = stringResource(R.string.todo_recognition_title),
                            onClick = onOpenTodoRecognition,
                        ))
                    }
                })),
            )
            }
        },
        floatingActionButton = {
            if (!selectionMode && !sidebarMode) {
                GlassFloatingActionButton(
                    onClick = openNew,
                    backdrop = LocalMiuixScreenBackdrop.current,
                ) {
                    MiuixSymbolIcon(
                        MiuixIcons.Symbol.Add.at(SymbolWeights.Normal),
                        contentDescription = stringResource(R.string.todo_new),
                        tint = MiuixTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
        bottomBar = {
            if (selectionMode) {
                TodoSelectionBar(
                    count = selectedIds.size,
                    pinLabel = pinActionLabel,
                    onSetQuadrant = { showBatchPriorityDialog = true },
                    onSelectAll = {
                        // 全选当前筛选/列表里看得到的条目（包括已完成分组）；
                        // 之前只选未完成项，只有已完成待办时会把 selectedIds 清空，直接退出多选。
                        val visibleIds = loaded.map { it.id }.toSet()
                        if (visibleIds.isNotEmpty()) selectedIds = visibleIds
                    },
                    onClose = { selectedIds = emptySet() },
                    onRestore = {
                        val all = TodoStore.loadItems(context).map {
                            if (it.id in selectedIds) it.copy(completed = false, completedAtEpochMs = null) else it
                        }
                        TodoStore.saveItems(context, all)
                        items = TodoStore.loadItems(context)
                        selectedIds = emptySet()
                    },
                    onPin = {
                        val targetPinned = !allSelectedPinned
                        val updated = TodoStore.loadItems(context).map {
                            if (it.id in selectedIds) it.copy(pinned = targetPinned) else it
                        }
                        TodoStore.saveItems(context, updated)
                        items = TodoStore.loadItems(context)
                        selectedIds = emptySet()
                    },
                    onChangeTag = { showBatchTagDialog = true },
                    onShare = {
                        val text = TodoStore.loadItems(context)
                            .filter { it.id in selectedIds }
                            .joinToString("\n") { "• ${it.title}" }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.todo_share)))
                    },
                    onDelete = {
                        selectedIds.forEach { id ->
                            TodoReminderScheduler.cancel(context, id)
                            TodoStore.delete(context, id)
                        }
                        items = TodoStore.loadItems(context)
                        selectedIds = emptySet()
                    },
                )
            }
        },
    ) {
        if (isSyncingCalendar) {
            item(key = "todo-calendar-syncing") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = stringResource(R.string.todo_calendar_syncing),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }
        if (sidebarMode && !sidebarTagsSearchAtBottom) {
            if (view != TodoView.QUADRANT) {
                item(key = "todo-sidebar-tags") {
                    TodoTagsRow(
                        compact = true,
                        items = items,
                        tags = visibleTags,
                        selectedTagId = selectedTagId,
                        onSelectTag = { selectedTagId = it },
                        onManageTags = { showTagManager = true },
                    )
                }
            }
            item(key = "todo-sidebar-search") {
                TodoSidebarSearchRow(
                    searchField = searchField,
                    onAdd = openNew,
                    onFilterClick = {
                        focusManager.clearFocus()
                        showManage = true
                    },
                )
            }
        }
        if (selectedTagId == TodoCalendarSync.CALENDAR_TAG_ID && !todoPrefs.calendarSync) {
            item(key = "todo-calendar-sync-off") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    insidePadding = PaddingValues(0.dp),
                    outerHorizontalPadding = 12.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenTodoPreferences)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.todo_calendar_sync_off_hint),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.todo_calendar_sync_enable),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        if (view == TodoView.QUADRANT) {
            item(key = "todo-quadrant-chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val filters = listOf(
                        null to R.string.todo_quadrant_all,
                        TodoPriority.URGENT_IMPORTANT to R.string.todo_quadrant_now,
                        TodoPriority.IMPORTANT_NOT_URGENT to R.string.todo_quadrant_plan,
                        TodoPriority.URGENT_NOT_IMPORTANT to R.string.todo_quadrant_soon,
                        TodoPriority.LATER to R.string.todo_quadrant_later,
                    )
                    filters.forEach { (priority, labelRes) ->
                        TodoChip(
                            selected = quadrantFilter == priority,
                            onClick = { quadrantFilter = priority },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }
        }
        if (!sidebarMode && view != TodoView.QUADRANT &&
            (view != TodoView.CALENDAR || searchMounted || selectedTagId != null)) {
            item(key = "todo-tags") {
                TodoTagsRow(
                    items = items,
                    tags = visibleTags,
                    selectedTagId = selectedTagId,
                    onSelectTag = { selectedTagId = it },
                    onManageTags = { showTagManager = true },
                )
            }
        }
        if (!sidebarMode && searchMounted) item(key = "todo-search") {
            val focus = remember { FocusRequester() }
            LaunchedEffect(requestSearchFocus) {
                if (requestSearchFocus) {
                    focus.requestFocus()
                    requestSearchFocus = false
                }
            }
            val active = filter != TodoFilter.ALL || sort != TodoSort.DEFAULT
            // Measure at full size so the text and touch targets never reflow.
            Box(Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                val field = measurable.measure(constraints)
                val height = (field.height * searchProgress.value).roundToInt()
                layout(field.width, height) {
                    field.placeRelativeWithLayer(0, height - field.height) {
                        alpha = searchProgress.value
                    }
                }
            }) {
                MiuixLabeledTextField(
                    state = searchField,
                    label = stringResource(R.string.todo_search_hint),
                    modifier = Modifier.focusRequester(focus)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = query.isNotEmpty(),
                                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = .8f),
                                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = .8f),
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(CircleShape).clickable {
                                        searchField.clearText()
                                        focus.requestFocus()
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MiuixSymbolIcon(
                                        MiuixIcons.Symbol.Close.at(SymbolWeights.Normal),
                                        contentDescription = stringResource(R.string.search_clear),
                                        modifier = Modifier.offset(x = 16.dp).size(18.dp),
                                        tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier.size(width = 46.dp, height = 44.dp)
                                    .semantics { selected = active }
                                    .clickable {
                                        focusManager.clearFocus()
                                        showManage = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                MiuixSymbolIcon(
                                    MiuixIcons.Symbol.Filter.at(SymbolWeights.Normal),
                                    contentDescription = stringResource(R.string.todo_filter),
                                    modifier = Modifier.size(22.dp),
                                    tint = if (active) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurfaceSecondary,
                                )
                            }
                        }
                    },
                )
            }
        }
        if (settingSummary.isNotBlank()) {
            item(key = "todo-settings-summary") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = settingSummary,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.todo_setting_reset),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                sort = TodoSort.DEFAULT
                                filter = TodoFilter.ALL
                                val next = todoPrefs.copy(
                                    view = view,
                                    sort = TodoSort.DEFAULT,
                                    filter = TodoFilter.ALL,
                                )
                                todoPrefs = next
                                TodoStore.savePreferences(context, next)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (view == TodoView.QUADRANT) {
            item(key = "todo-tag-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTagFilters = !showTagFilters }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixSymbolIcon(
                        MiuixIcons.Symbol.Tags.at(SymbolWeights.Medium),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            R.string.todo_filter_tag_value,
                            selectedTagName ?: stringResource(R.string.todo_filter_all),
                        ),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    SymbolsIcon(if (showTagFilters) "ExpandLess" else "ExpandMore", contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
            if (showTagFilters) {
                item(key = "todo-tags") {
                    TodoTagsRow(
                        items = items,
                        tags = visibleTags,
                        selectedTagId = selectedTagId,
                        onSelectTag = { selectedTagId = it },
                        onManageTags = { showTagManager = true },
                    )
                }
            }
        }
        if (view != TodoView.CALENDAR && filter != TodoFilter.OVERDUE && overdueAll.isNotEmpty()) {
            item(key = "todo-overdue-banner") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    color = MiuixTheme.colorScheme.error.copy(alpha = 0.10f),
                    borderColor = MiuixTheme.colorScheme.error.copy(alpha = 0.4f),
                    borderWidth = 1.dp,
                    insidePadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    outerHorizontalPadding = 0.dp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixSymbolIcon(MiuixIcons.Symbol.Alarm.at(SymbolWeights.Medium), contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MiuixTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.todo_overdue_banner, overdueAll.size),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.todo_overdue_view),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { filter = TodoFilter.OVERDUE }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixTheme.colorScheme.error.copy(alpha = 0.18f))
                                .clickable {
                                    overdueAll.forEach { item ->
                                        val updated = item.copy(remindAtEpochMs = tomorrowAt(9, 0))
                                        TodoStore.upsert(context, updated)
                                        TodoReminderScheduler.schedule(context, updated)
                                    }
                                    items = TodoStore.loadItems(context)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.todo_postpone_tomorrow),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        if (active.isEmpty() && !showCompleted && (view == TodoView.LIST || view == TodoView.TIMELINE)) {
            item(key = "todo-empty") {
                CardSegment(isFirst = true, isLast = true, outerHorizontalPadding = 12.dp) {
                Text(
                    text = stringResource(
                        if (query.isNotBlank() || selectedTagId != null) R.string.todo_no_search else R.string.todo_no_items,
                    ),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.padding(24.dp),
                )

                }
            }
        }
        when (view) {
            TodoView.LIST, TodoView.TIMELINE -> {
                var lastDate: LocalDate? = null
                val ordered = if (view == TodoView.TIMELINE) {
                    active.filter { it.remindAtEpochMs != null }.sortedBy { it.remindAtEpochMs }
                } else {
                    active
                }
                ordered.forEach { item ->
                    val date = item.remindAtEpochMs?.let(::dayOf)
                    if (view == TodoView.TIMELINE && date != null && date != lastDate) {
                        lastDate = date
                        item(key = "todo-date-${date}") {
                            Text(
                                text = date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
                            )
                        }
                    }
                    item(key = "todo-${item.id}") {
                        taskRow(item)
                    }
                }
                if (view == TodoView.TIMELINE) {
                    val undatedItems = active.filter { it.remindAtEpochMs == null }
                    if (undatedItems.isNotEmpty()) {
                        item(key = "todo-timeline-undated-header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showUndated = !showUndated }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.todo_undated, undatedItems.size),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                                SymbolsIcon(
                                    if (showUndated) "ExpandLess" else "ExpandMore",
                                    modifier = Modifier.size(20.dp),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                )
                            }
                        }
                        if (showUndated) {
                            undatedItems.forEach { item ->
                                item(key = "todo-timeline-undated-${item.id}") {
                                    taskRow(item)
                                }
                            }
                        }
                    }
                }
            }
            TodoView.CALENDAR -> {
                val agenda = byDate[selectedDate].orEmpty()
                item(key = "todo-agenda-header") { TodoDayHeader(selectedDate, today, agenda.size) }
                items(agenda, key = { "agenda-${it.id}" }) { taskRow(it) }
                if (agenda.isEmpty()) item(key = "todo-agenda-empty") {
                    CardSegment(isFirst = true, isLast = true, outerHorizontalPadding = 12.dp,
                        insidePadding = PaddingValues(0.dp)) {
                        Row(Modifier.fillMaxWidth().clickable(onClick = openNew).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.todo_calendar_empty), style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary, modifier = Modifier.weight(1f))
                            MiuixSymbolIcon(MiuixIcons.Symbol.Add.at(SymbolWeights.Medium), contentDescription = stringResource(R.string.todo_new),
                                tint = MiuixTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            TodoView.QUADRANT -> item(key = "todo-quadrant") {
                TodoQuadrantView(
                    items = active,
                    filter = quadrantFilter,
                    onClick = openEdit,
                    onAdd = { priority -> openNewWithPriority(priority) },
                    onToggle = { target, checked ->
                        TodoStore.toggleCompleted(context, target.id, checked)
                        if (checked) TodoReminderScheduler.cancel(context, target.id)
                        else TodoReminderScheduler.schedule(context, target)
                        items = TodoStore.loadItems(context)
                    },
                    onFocus = { quadrantFilter = it },
                    modifier = Modifier.padding(horizontal = 12.dp),
                    vertical = sidebarMode,
                )
            }
        }


        if (view != TodoView.CALENDAR) {
        item(key = "todo-completed-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCompleted = !showCompleted }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.todo_completed, completed.size),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.weight(1f),
                )
                SymbolsIcon(if (showCompleted) "ExpandLess" else "ExpandMore",
                    modifier = Modifier.size(20.dp),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
        }

        if (showCompleted) {
            completed.forEach { item ->
                item(key = "todo-done-${item.id}") {
                    taskRow(item)
                }
            }
        }

        }
        if (view == TodoView.CALENDAR) {
            val undatedItems = loaded.filter { it.remindAtEpochMs == null }
            if (undatedItems.isNotEmpty()) {
                item(key = "todo-undated-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showUndated = !showUndated }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.todo_undated, undatedItems.size),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        SymbolsIcon(if (showUndated) "ExpandLess" else "ExpandMore", contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
                if (showUndated) {
                    undatedItems.forEach { item ->
                        item(key = "todo-undated-${item.id}") {
                            taskRow(item)
                        }
                    }
                }
            }
        }

        item(key = "todo-bottom") {
            Spacer(
                Modifier.height(
                    when {
                        sidebarControlsAtBottom && !selectionMode -> sidebarControlsHeight + 12.dp
                        selectionMode -> 12.dp
                        else -> MiuixSettingsFabInset + 12.dp
                    },
                ),
            )
        }
    }
    }
    if (sidebarMode) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            TodoSidebarViewSwitcher(
                view = view,
                onViewChange = updateView,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp),
            )
        }
    }
    if (sidebarControlsAtBottom && !selectionMode) {
        TodoSidebarBottomControls(
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged {
                sidebarControlsHeight = with(density) { it.height.toDp() }
            },
            items = items,
            tags = visibleTags,
            selectedTagId = selectedTagId,
            onSelectTag = { selectedTagId = it },
            onManageTags = { showTagManager = true },
            searchField = searchField,
            onAdd = openNew,
            onFilterClick = {
                focusManager.clearFocus()
                showManage = true
            },
            bottomBackgroundAlpha = sidebarBottomBackgroundAlpha,
            bottomBlurRadiusDp = sidebarBottomBlurRadiusDp,
            imeInset = sidebarImeInset,
            hazeState = bottomHazeState,
        )
    }
    }
    }
    // ---------- 视图与管理弹层 ----------
    TodoManageSheet(
        show = showManage,
        sort = sort,
        filter = filter,
        completedCount = completed.size,
        onDismiss = { showManage = false },

        onSortChange = { value ->
            sort = value
            val next = todoPrefs.copy(sort = value)
            todoPrefs = next
            TodoStore.savePreferences(context, next)
        },
        onFilterChange = { value ->
            filter = value
            val next = todoPrefs.copy(filter = value)
            todoPrefs = next
            TodoStore.savePreferences(context, next)
        },
        onCleanOldCompleted = {
            TodoStore.clearCompletedBefore(context, System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
            items = TodoStore.loadItems(context)
            showManage = false
        },
        onClearCompleted = {
            TodoStore.clearCompleted(context)
            items = TodoStore.loadItems(context)
            showManage = false
        },
        onExportJson = { copyClipboard(TodoStore.exportJson(context)) },
        onExportMarkdown = { copyClipboard(TodoStore.exportMarkdown(context)) },
        onImportJson = {
            val raw = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (raw != null && TodoStore.importJson(context, raw)) {
                items = TodoStore.loadItems(context)
                tags = TodoStore.loadTags(context)
                Toast.makeText(context, context.getString(R.string.todo_imported), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, context.getString(R.string.todo_import_failed), Toast.LENGTH_SHORT).show()
            }
        },
    )

    // ---------- 新建/编辑待办 ----------
    TodoEditorSheet(
        show = showEditor,
        voiceRecording = voiceRecording,
        draft = draft,
        draftText = draftText,
        subtaskInput = subtaskInput,
        tags = visibleTags,
        slots = slots,
        onDraftTextChange = { draftText = it },
        onSubtaskInputChange = { subtaskInput = it },
        onDraftChange = { draft = it },
        onAddSubtask = {
            val text = subtaskInput.trim()
            if (text.isNotEmpty()) {
                draft = draft?.copy(
                    subtasks = draft!!.subtasks + TodoSubtask(TodoStore.newId(), text),
                )
                subtaskInput = ""
            }
        },
        onToggleSubtask = { subtaskId ->
            draft = draft?.copy(
                subtasks = draft!!.subtasks.map { if (it.id == subtaskId) it.copy(done = !it.done) else it },
            )
        },
        onRemoveSubtask = { subtaskId ->
            draft = draft?.copy(subtasks = draft!!.subtasks.filterNot { it.id == subtaskId })
        },
        onPickImage = {
            imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onVoiceClick = toggleVoiceRecording,
        onRemoveImage = { path ->
            draft = draft?.copy(imagePaths = draft!!.imagePaths.filterNot { it == path })
        },
        onRemoveAudio = { path ->
            draft = draft?.copy(audioPaths = draft!!.audioPaths.filterNot { it == path })
        },
        onNewTag = {
            editingTag = null
            tagName = ""
            tagColorArgb = 0xFF5B8DEF
            showTagDialog = true
        },
        onCustomTime = { showDateTimePicker = true },
        onAddSlot = { showSlotEditor = true },
        showDateTimePicker = showDateTimePicker,
        showSlotEditor = showSlotEditor,
        onConfirmTime = { epochMs ->
            draft = draft?.copy(remindAtEpochMs = epochMs)
            showDateTimePicker = false
        },
        onDismissDateTimePicker = { showDateTimePicker = false },
        onSaveSlot = { slot ->
            val target = slotEpochMs(slot)
            if (target > System.currentTimeMillis()) {
                TodoStore.upsertSlot(context, slot)
                slots = TodoStore.loadSlots(context)
                draft = draft?.copy(remindAtEpochMs = target)
                showSlotEditor = false
            } else {
                Toast.makeText(context, context.getString(R.string.todo_picker_future), Toast.LENGTH_SHORT).show()
            }
        },
        onDismissSlotEditor = { showSlotEditor = false },
        onSave = saveDraft,
        onDelete = {
            if (TodoVoiceRecorder.isRecording()) stopVoiceRecording()
            draft?.let { TodoReminderScheduler.cancel(context, it.id) }
            draft?.let { TodoStore.delete(context, it.id) }
            items = TodoStore.loadItems(context)
            showEditor = false
            draft = null
        },
        onDismiss = {
            if (TodoVoiceRecorder.isRecording()) stopVoiceRecording()
            showEditor = false
            draft = null
        },
    )

    TodoTagManagerSheet(
        show = showTagManager,
        tags = visibleTags,
        onDismiss = { showTagManager = false },
        onAddTag = {
            editingTag = null
            tagName = ""
            tagColorArgb = 0xFF5B8DEF
            showTagDialog = true
        },
        onEditTag = { tag ->
            editingTag = tag
            tagName = tag.name
            tagColorArgb = tag.colorArgb
            showTagDialog = true
        },
        onDeleteTag = { tag ->
            TodoStore.deleteTag(context, tag.id)
            tags = TodoStore.loadTags(context)
            items = TodoStore.loadItems(context)
            if (selectedTagId == tag.id) selectedTagId = null
        },
        onReorderTags = { list ->
            TodoStore.saveTags(context, list)
            tags = list
        },
    )

    MiuixAdaptiveDialog(
        onDismissRequest = { showTagDialog = false },
        show = showTagDialog,
        title = stringResource(if (editingTag != null) R.string.todo_edit_tag else R.string.todo_add_tag),
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.todo_cancel), { showTagDialog = false }),
            MiuixDialogAction(
                stringResource(R.string.todo_send),
                onClick = {
                    val name = tagName.trim()
                    if (name.isNotBlank()) {
                        val currentTag = editingTag
                        if (currentTag != null) {
                            TodoStore.upsertTag(
                                context,
                                currentTag.copy(name = name, colorArgb = tagColorArgb),
                            )
                        } else {
                            TodoStore.upsertTag(
                                context,
                                TodoTag(TodoStore.newId(), name, tagColorArgb),
                            )
                        }
                        tags = TodoStore.loadTags(context)
                        tagName = ""
                        editingTag = null
                        showTagDialog = false
                    }
                },
                primary = true,
            ),
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MiuixLabeledTextField(
                value = tagName,
                onValueChange = { tagName = it },
                label = stringResource(R.string.todo_tag_name),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val colors = listOf(
                    0xFF5B8DEF, 0xFF43B581, 0xFFE59A3A, 0xFFE86B8C,
                    0xFF9B7BE8, 0xFF39B8C8, 0xFF9AA4B2,
                )
                colors.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (tagColorArgb == argb) 2.dp else 0.dp,
                                color = MiuixTheme.colorScheme.onSurface,
                                shape = CircleShape,
                            )
                            .clickable { tagColorArgb = argb },
                    )
                }
            }
        }
    }

    MiuixAdaptiveDialog(
        onDismissRequest = { showBatchPriorityDialog = false },
        show = showBatchPriorityDialog,
        title = stringResource(R.string.todo_batch_quadrant),
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.todo_cancel), { showBatchPriorityDialog = false }),
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                TodoPriority.URGENT_IMPORTANT to R.string.todo_priority_urgent_important,
                TodoPriority.IMPORTANT_NOT_URGENT to R.string.todo_priority_important,
                TodoPriority.URGENT_NOT_IMPORTANT to R.string.todo_priority_urgent,
                TodoPriority.LATER to R.string.todo_priority_later,
            ).forEach { (priority, labelRes) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val all = TodoStore.loadItems(context).map {
                                if (it.id in selectedIds) it.copy(priority = priority) else it
                            }
                            TodoStore.saveItems(context, all)
                            items = TodoStore.loadItems(context)
                            selectedIds = emptySet()
                            showBatchPriorityDialog = false
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(priorityColor(priority), RoundedCornerShape(50)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(labelRes), color = MiuixTheme.colorScheme.onSurface, style = MiuixTheme.textStyles.body2)
                }
            }
        }
    }

    MiuixAdaptiveDialog(
        onDismissRequest = { showBatchTagDialog = false },
        show = showBatchTagDialog,
        title = stringResource(R.string.todo_batch_tag_title),
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.todo_cancel), { showBatchTagDialog = false }),
        ),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tags.forEach { tag ->
                TodoChip(
                    selected = false,
                    onClick = {
                        val all = TodoStore.loadItems(context).map {
                            if (it.id in selectedIds && tag.id !in it.tagIds) {
                                it.copy(tagIds = it.tagIds + tag.id)
                            } else {
                                it
                            }
                        }
                        TodoStore.saveItems(context, all)
                        items = TodoStore.loadItems(context)
                        selectedIds = emptySet()
                        showBatchTagDialog = false
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiuixSymbolIcon(MiuixIcons.Symbol.Tags.at(SymbolWeights.Medium), null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tag.name)
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun TodoCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (checked) MiuixTheme.colorScheme.primary else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (checked) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.7f),
                shape = RoundedCornerShape(6.dp),
            )
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            MiuixSymbolIcon(MiuixIcons.Symbol.Ok.at(SymbolWeights.Medium), contentDescription = null,
                tint = MiuixTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodoTagsRow(
    items: List<TodoItem>,
    tags: List<TodoTag>,
    selectedTagId: String?,
    onSelectTag: (String?) -> Unit,
    onManageTags: () -> Unit,
    wrap: Boolean = false,
    compact: Boolean = false,
) {
    val counts = remember(items) {
        items.filterNot { it.completed }.flatMap { it.tagIds }.groupingBy { it }.eachCount()
    }
    val allCount = items.count { !it.completed }
    val allChip: @Composable () -> Unit = {
        TodoChip(
            compact = compact,
            selected = selectedTagId == null,
            onClick = { onSelectTag(null) },
            label = {
                Text(
                    if (allCount > 0) stringResource(R.string.todo_filter_all) + " $allCount"
                    else stringResource(R.string.todo_filter_all),
                )
            },
        )
    }
    val tagChip: @Composable (TodoTag) -> Unit = { tag ->
        val count = counts[tag.id] ?: 0
        TodoChip(
            compact = compact,
            selected = selectedTagId == tag.id,
            onClick = { onSelectTag(if (selectedTagId == tag.id) null else tag.id) },
            label = {
                Text(if (count > 0) "${tag.name} $count" else tag.name)
            },
        )
    }
    val manageButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onManageTags),
            contentAlignment = Alignment.Center,
        ) {
            MiuixSymbolIcon(
                MiuixIcons.Symbol.Tags.at(SymbolWeights.Medium),
                contentDescription = stringResource(R.string.todo_manage_tags),
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp),
            )
        }
    }
    if (wrap) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            allChip()
            tags.forEach { tag -> tagChip(tag) }
            manageButton()
        }
    } else {
        Box(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 52.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item { allChip() }
                items(tags, key = { it.id }) { tag -> tagChip(tag) }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
            ) {
                manageButton()
            }
        }
    }
}

@Composable
internal fun TodoTagBadge(name: String) {
    Text(
        text = "#$name",
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f))
            .border(
                0.75.dp,
                MiuixTheme.colorScheme.primary.copy(alpha = 0.35f),
                RoundedCornerShape(50),
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodoRow(
    item: TodoItem,
    tagNames: List<String>,
    compactReminder: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onRemindChange: (Long) -> Unit = {},
    onSubtaskToggle: (String) -> Unit = {},
) {
    var showPostpone by remember(item.id) { mutableStateOf(false) }
    var viewerImagePath by remember(item.id) { mutableStateOf<String?>(null) }
    val overdue = !item.completed && item.remindAtEpochMs?.let { it < System.currentTimeMillis() } == true
    val pinnedColor = MiuixTheme.colorScheme.primary
    val priorityScheme = LocalTodoPriorityColors.current
    val showItemDateTime = LocalTodoShowItemDateTime.current
    val createdAtText = remember(item.updatedAtEpochMs) {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(
            Instant.ofEpochMilli(item.updatedAtEpochMs).atZone(ZoneId.systemDefault()),
        )
    }
    CardSegment(
        isFirst = true,
        isLast = true,
        insidePadding = PaddingValues(0.dp),
        outerHorizontalPadding = 0.dp,
        color = when {
            selected -> MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
            priorityScheme.enabled -> priorityScheme.backgroundFor(
                item.priority,
                MiuixTheme.colorScheme.surfaceContainer,
            )
            else -> Color.Unspecified
        },
        borderColor = when {
            selected -> MiuixTheme.colorScheme.primary
            else -> Color.Transparent
        },
        borderWidth = when {
            selected -> 1.5.dp
            else -> 0.dp
        },
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .drawWithContent {
                drawContent()
                if (item.pinned) {
                    val radius = 16.dp.toPx()
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                Rect(0f, 0f, size.width, size.height),
                                CornerRadius(radius),
                            ),
                        )
                    }
                    clipPath(path) {
                        drawRect(color = pinnedColor, size = Size(3.dp.toPx(), size.height))
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { if (selectionMode) onToggleSelect() else onClick() },
                    onLongClick = { if (!selectionMode) onLongClick() },
                )
                .padding(12.dp)
                .alpha(if (item.completed) 0.55f else 1f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                TodoCheckbox(
                    checked = if (selectionMode) selected else item.completed,
                    onCheckedChange = { if (selectionMode) onToggleSelect() else onToggle(it) },
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MiuixTheme.textStyles.body2,
                        color = if (item.completed) MiuixTheme.colorScheme.onSurfaceSecondary else MiuixTheme.colorScheme.onSurface,
                        textDecoration = if (item.completed) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.notes.isNotBlank()) {
                        Text(
                            text = item.notes,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            textDecoration = if (item.completed) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (item.imagePaths.isNotEmpty() || item.audioPaths.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .widthIn(max = 150.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item.imagePaths.forEach { path ->
                            TodoImageThumb(
                                path = path,
                                onRemove = null,
                                onView = { viewerImagePath = path },
                                size = 48.dp,
                            )
                        }
                        item.audioPaths.forEach { path ->
                            TodoAudioBar(path = path, showLabel = false)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .size(10.dp)
                        .background(priorityColor(item.priority), RoundedCornerShape(50)),
                )
            }
            if (item.subtasks.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 30.dp, top = 2.dp),
                ) {
                    item.subtasks.forEach { step ->
                        val stepDone = step.done || item.completed
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSubtaskToggle(step.id) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (stepDone) MiuixTheme.colorScheme.primary.copy(alpha = 0.7f)
                                        else Color.Transparent,
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (stepDone) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.6f),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (stepDone) {
                                    MiuixSymbolIcon(MiuixIcons.Symbol.Ok.at(SymbolWeights.Medium), contentDescription = null,
                                        tint = MiuixTheme.colorScheme.surface,
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = step.title,
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (stepDone) MiuixTheme.colorScheme.onSurfaceSecondary
                                else MiuixTheme.colorScheme.onSurface,
                                textDecoration = if (stepDone) TextDecoration.LineThrough else null,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            val remind = item.remindAtEpochMs
            if (remind != null || tagNames.isNotEmpty() || showItemDateTime) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 30.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (remind != null) {
                    if (overdue) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, MiuixTheme.colorScheme.error.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .clickable { showPostpone = !showPostpone }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiuixSymbolIcon(MiuixIcons.Symbol.Alarm.at(SymbolWeights.Medium), contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MiuixTheme.colorScheme.error,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = reminderText(remind),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                    } else {
                        val reminderModifier = if (compactReminder) Modifier else Modifier
                            .clip(RoundedCornerShape(50))
                            .border(
                                1.dp,
                                MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.35f),
                                RoundedCornerShape(50),
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                        Row(
                            modifier = reminderModifier,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiuixSymbolIcon(MiuixIcons.Symbol.Alarm.at(SymbolWeights.Medium), contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = reminderText(remind),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                textDecoration = if (item.completed) TextDecoration.LineThrough else null,
                            )
                        }
                    }
                    }
                    if (tagNames.isNotEmpty()) {
                        if (remind != null) Spacer(Modifier.width(6.dp))
                        Row(
                            modifier = Modifier
                                .widthIn(max = 170.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tagNames.forEach { name -> TodoTagBadge(name) }
                        }
                    }
                    if (showItemDateTime) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = createdAtText,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
                if (overdue && showPostpone) {
                    val now = System.currentTimeMillis()
                    val options = listOf(
                        stringResource(R.string.todo_postpone_15m) to now + 15 * 60_000L,
                        stringResource(R.string.todo_postpone_1h) to now + 60 * 60_000L,
                        stringResource(R.string.todo_postpone_3h) to now + 180 * 60_000L,
                        stringResource(R.string.todo_postpone_tomorrow_morning) to tomorrowAt(9, 0),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 30.dp, top = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .border(
                                0.5.dp,
                                MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.2f),
                                RoundedCornerShape(10.dp),
                            ),
                    ) {
                        options.forEach { (label, target) ->
                            Text(
                                color = MiuixTheme.colorScheme.onSurface,
                                text = label,
                                style = MiuixTheme.textStyles.footnote2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showPostpone = false
                                        onRemindChange(target)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    TodoImagePreviewDialog(viewerImagePath, onDismiss = { viewerImagePath = null })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodoTagManagerSheet(
    show: Boolean,
    tags: List<TodoTag>,
    onDismiss: () -> Unit,
    onAddTag: () -> Unit,
    onEditTag: (TodoTag) -> Unit,
    onDeleteTag: (TodoTag) -> Unit,
    onReorderTags: (List<TodoTag>) -> Unit,
) {
    var dragOrder by remember { mutableStateOf<List<TodoTag>?>(null) }
    val displayTags = dragOrder ?: tags
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        val fromId = from.key as? String ?: return@rememberReorderableLazyGridState
        val toId = to.key as? String ?: return@rememberReorderableLazyGridState
        val current = dragOrder ?: tags
        val fromIndex = current.indexOfFirst { it.id == fromId }
        val toIndex = current.indexOfFirst { it.id == toId }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            dragOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        }
    }
    LaunchedEffect(tags) {
        if (dragOrder != null && dragOrder?.map { it.id } != tags.map { it.id }) {
            dragOrder = null
        }
    }
    MiuixBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        title = null,
        insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    color = MiuixTheme.colorScheme.onSurface,
                    text = stringResource(R.string.todo_manage_tags),
                    style = MiuixTheme.textStyles.title3,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.todo_tag_count, tags.size),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
            Text(
                text = stringResource(R.string.todo_tag_manage_hint),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
            val columns = 4
            val totalItems = displayTags.size + 1
            val rows = (totalItems + columns - 1) / columns
            val cellHeight = 40.dp
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                userScrollEnabled = false,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cellHeight * rows + 8.dp * (rows - 1).coerceAtLeast(0)),
            ) {
                items(displayTags, key = { it.id }) { tag ->
                    ReorderableItem(state = reorderState, key = tag.id) { _ ->
                        TagManagerChip(
                            tag = tag,
                            onEdit = { onEditTag(tag) },
                            onDelete = { onDeleteTag(tag) },
                            dragHandleModifier = Modifier.draggableHandle(
                                onDragStarted = {
                                    dragOrder = tags
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    onReorderTags(dragOrder ?: tags)
                                    dragOrder = null
                                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item(key = "__new_tag__") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(cellHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                1.dp,
                                MiuixTheme.colorScheme.primary,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable(onClick = onAddTag)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        MiuixSymbolIcon(MiuixIcons.Symbol.Add.at(SymbolWeights.Medium), contentDescription = null, modifier = Modifier.size(16.dp), tint = MiuixTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.todo_new_tag),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(300.dp))
        }
    }
}

@Composable
private fun TagManagerChip(
    tag: TodoTag,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    dragHandleModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.22f),
                RoundedCornerShape(12.dp),
            )
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onEdit)
            .padding(start = 4.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .then(dragHandleModifier),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.size(14.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(2) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(2.5.dp)
                                    .background(
                                        MiuixTheme.colorScheme.onSurfaceSecondary,
                                        RoundedCornerShape(50),
                                    ),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(3.dp))
        Text(
            color = MiuixTheme.colorScheme.onSurface,
            text = tag.name,
            style = MiuixTheme.textStyles.footnote2,
            maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "×",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
        }
    }
}

@Composable
private fun TodoSelectionBar(
    count: Int,
    pinLabel: String,
    onSetQuadrant: () -> Unit,
    onSelectAll: () -> Unit,
    onClose: () -> Unit,
    onRestore: () -> Unit,
    onPin: () -> Unit,
    onChangeTag: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        insidePadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        outerHorizontalPadding = 8.dp,
        modifier = Modifier.padding(bottom = 28.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.todo_selected_count, count),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.todo_batch_quadrant),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSetQuadrant)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.todo_select_all),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSelectAll)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixSymbolIcon(MiuixIcons.Symbol.Close.at(SymbolWeights.Medium), contentDescription = stringResource(R.string.todo_cancel), modifier = Modifier.size(15.dp))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .height(1.dp)
                    .background(MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.15f)),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                SelectionAction(icon = MiuixIcons.Symbol.Undo, label = stringResource(R.string.todo_restore), onClick = onRestore)
                SelectionAction(icon = MiuixIcons.Symbol.Pin, label = pinLabel, onClick = onPin)
                SelectionAction(icon = MiuixIcons.Symbol.Tags, label = stringResource(R.string.todo_change_tag), onClick = onChangeTag)
                SelectionAction(icon = MiuixIcons.Symbol.Share, label = stringResource(R.string.todo_share), onClick = onShare)
                SelectionAction(
                    icon = MiuixIcons.Symbol.Delete,
                    label = stringResource(R.string.todo_delete),
                    onClick = onDelete,
                    tint = MiuixTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun RowScope.SelectionAction(
    icon: VariableSymbol,
    label: String,
    onClick: () -> Unit,
    tint: Color = MiuixTheme.colorScheme.onSurface,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MiuixSymbolIcon(icon.at(SymbolWeights.Medium), label, Modifier.size(22.dp), tint)
        Spacer(Modifier.height(3.dp))
        Text(text = label, style = MiuixTheme.textStyles.footnote2, color = tint)
    }
}

@Composable
private fun TodoViewSwitcher(
    view: TodoView,
    onViewChange: (TodoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewLabel = when (view) {
        TodoView.LIST -> stringResource(R.string.todo_list_short)
        TodoView.TIMELINE -> stringResource(R.string.todo_timeline_short)
        TodoView.CALENDAR -> stringResource(R.string.todo_calendar_short)
        TodoView.QUADRANT -> stringResource(R.string.todo_view_quadrant)
    }
    val icon = when (view) {
        TodoView.LIST -> MiuixIcons.Symbol.ListView.toImageVector(SymbolWeights.Normal)
        TodoView.TIMELINE -> MiuixIcons.Symbol.SplitScreenVertical.toImageVector(SymbolWeights.Normal)
        TodoView.CALENDAR -> MiuixIcons.Symbol.Months.toImageVector(SymbolWeights.Normal)
        TodoView.QUADRANT -> MiuixIcons.Symbol.GridView.toImageVector(SymbolWeights.Normal)
    }
    MiuixGlassIconDropdown(
        modifier = modifier,
        icon = icon,
        contentDescription = viewLabel,
        entries = listOf(DropdownEntry(
            items = todoViewOptions(view, onViewChange),
        )),
    )
}

@Composable
private fun todoViewOptions(view: TodoView, onViewChange: (TodoView) -> Unit): List<DropdownItem> {
    val options = listOf(
        TodoView.LIST to R.string.todo_view_list,
        TodoView.TIMELINE to R.string.todo_view_timeline,
        TodoView.CALENDAR to R.string.todo_view_calendar,
        TodoView.QUADRANT to R.string.todo_view_quadrant,
    )
    return options.map { (value, titleRes) ->
        DropdownItem(
            text = stringResource(titleRes),
            selected = view == value,
            onClick = { onViewChange(value) },
        )
    }
}

@Composable
private fun TodoSidebarViewSwitcher(
    view: TodoView,
    onViewChange: (TodoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = todoViewOptions(view, onViewChange)
    MiuixGlassDropdownMenu(
        entry = DropdownEntry(items = options),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = options.first { it.selected }.text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.primary,
            )
            SymbolsIcon("ExpandMore", modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun TodoSidebarSearchRow(
    searchField: TextFieldState,
    onAdd: () -> Unit,
    onFilterClick: () -> Unit,
    showAdd: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showAdd) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                MiuixSymbolIcon(
                    MiuixIcons.Symbol.Add.at(SymbolWeights.Normal),
                    contentDescription = stringResource(R.string.todo_new),
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        val colors = MiuixTheme.colorScheme
        val style = MiuixTheme.textStyles.footnote2
        BasicTextField(
            state = searchField,
            modifier = Modifier.weight(1f),
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = style.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            decorator = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .background(colors.surfaceContainer, RoundedCornerShape(16.dp))
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (searchField.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.todo_sidebar_search_hint),
                                style = style,
                                color = colors.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                    Box(
                        modifier = Modifier.size(40.dp).clickable(onClick = onFilterClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiuixSymbolIcon(
                            MiuixIcons.Symbol.Filter.at(SymbolWeights.Normal),
                            contentDescription = stringResource(R.string.todo_filter),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun TodoSidebarBottomControls(
    modifier: Modifier = Modifier,
    items: List<TodoItem>,
    tags: List<TodoTag>,
    selectedTagId: String?,
    onSelectTag: (String?) -> Unit,
    onManageTags: () -> Unit,
    searchField: TextFieldState,
    onAdd: () -> Unit,
    onFilterClick: () -> Unit,
    bottomBackgroundAlpha: Float,
    bottomBlurRadiusDp: Float,
    imeInset: Dp,
    hazeState: HazeState,
) {
    val requestedAlpha = bottomBackgroundAlpha.coerceIn(0f, 1f)
    // 开启模糊时给底色留出更多透光率，避免底部变成一块生硬的实白盖子。
    val effectiveBottomAlpha = if (bottomBlurRadiusDp > 0f) {
        requestedAlpha.coerceAtMost(0.38f)
    } else {
        requestedAlpha
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(1f),
    ) {
        if (bottomBlurRadiusDp > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .hazeBlur(
                        input = HazeInput.Sources(hazeState),
                        style = rememberGlassBlurStyle(
                            background = MiuixTheme.colorScheme.surface,
                            tint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = effectiveBottomAlpha),
                            radius = bottomBlurRadiusDp.dp,
                            noise = 0f,
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        MiuixTheme.colorScheme.surface.copy(alpha = effectiveBottomAlpha),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 8.dp + imeInset),
        ) {
            TodoTagsRow(
                items = items,
                tags = tags,
                selectedTagId = selectedTagId,
                onSelectTag = onSelectTag,
                onManageTags = onManageTags,
                compact = true,
            )
            TodoSidebarSearchRow(
                searchField = searchField,
                onAdd = onAdd,
                onFilterClick = onFilterClick,
            )
        }
    }
}

@Composable
private fun TodoManageSheet(
    show: Boolean,
    sort: TodoSort,
    filter: TodoFilter,
    completedCount: Int,
    onDismiss: () -> Unit,
    onSortChange: (TodoSort) -> Unit,
    onFilterChange: (TodoFilter) -> Unit,
    onCleanOldCompleted: () -> Unit,
    onClearCompleted: () -> Unit,
    onExportJson: () -> Unit,
    onExportMarkdown: () -> Unit,
    onImportJson: () -> Unit,
) {
    MiuixBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.todo_manage_title),
        insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionLabel(stringResource(R.string.todo_sort_mode))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    TodoSort.DEFAULT to stringResource(R.string.todo_sort_default),
                    TodoSort.REMINDER to stringResource(R.string.todo_sort_reminder),
                    TodoSort.MANUAL to stringResource(R.string.todo_sort_manual),
                ).forEach { (value, label) ->
                    TodoChip(value == sort, { onSortChange(value) }, label = { Text(label) })
                }
            }
            SectionLabel(stringResource(R.string.todo_smart_filter))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    TodoFilter.ALL to stringResource(R.string.todo_filter_all),
                    TodoFilter.DUE_TODAY to stringResource(R.string.todo_filter_due_today),
                    TodoFilter.OVERDUE to stringResource(R.string.todo_filter_overdue),
                    TodoFilter.WITH_REMINDER to stringResource(R.string.todo_filter_with_reminder),
                    TodoFilter.WITH_IMAGE to stringResource(R.string.todo_filter_with_image),
                    TodoFilter.UNCATEGORIZED to stringResource(R.string.todo_filter_uncategorized),
                ).forEach { (value, label) ->
                    TodoChip(value == filter, { onFilterChange(value) }, label = { Text(label) })
                }
            }
            SectionLabel(stringResource(R.string.todo_data_manage))

            var cleanup by remember { mutableStateOf<Int?>(null) }
            GlassCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                listOf(
                    R.string.todo_export_json to onExportJson,
                    R.string.todo_export_markdown to onExportMarkdown,
                    R.string.todo_import_json to onImportJson,
                ).forEach { (label, action) ->
                    BasicComponent(
                        title = stringResource(label),
                        onClick = action,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            GlassCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                listOf(R.string.todo_clean_old, R.string.todo_clear_completed).forEach { id ->
                    BasicComponent(
                        title = stringResource(id, completedCount),
                        onClick = { cleanup = id },
                        enabled = completedCount > 0,
                        titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val pendingCleanup = cleanup
            MiuixAdaptiveDialog(
                onDismissRequest = { cleanup = null },
                show = pendingCleanup != null,
                title = pendingCleanup?.let { stringResource(it, completedCount) },
                actions = if (pendingCleanup != null) listOf(
                    MiuixDialogAction(stringResource(R.string.todo_cancel), { cleanup = null }),
                    MiuixDialogAction(stringResource(R.string.todo_delete), {
                        cleanup = null
                        if (pendingCleanup == R.string.todo_clean_old) onCleanOldCompleted() else onClearCompleted()
                    }, destructive = true),
                ) else emptyList(),
            ) {}
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.onSurfaceSecondary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
internal fun TodoImageThumb(
    path: String,
    onRemove: (() -> Unit)? = null,
    onView: () -> Unit = {},
    size: Dp = 72.dp,
) {
    val bitmap = remember(path) {
        runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
    }
    Box {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.todo_image_section),
                modifier = Modifier
                    .size(size)
                    .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp))
                    .clickable(onClick = onView),
            )
        }
        if (onRemove != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(22.dp)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                MiuixSymbolIcon(MiuixIcons.Symbol.Delete.at(SymbolWeights.Medium),
                    contentDescription = stringResource(R.string.todo_image_remove),
                    modifier = Modifier.size(15.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun TodoImagePreviewDialog(path: String?, onDismiss: () -> Unit) {
    if (path == null) return
    val bitmap = remember(path) {
        runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = stringResource(R.string.todo_image_section),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

@Composable
private fun TodoQuadrantView(
    items: List<TodoItem>,
    filter: TodoPriority?,
    onFocus: (TodoPriority) -> Unit,
    onClick: (TodoItem) -> Unit,
    onAdd: (TodoPriority) -> Unit,
    onToggle: (TodoItem, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    val labels = mapOf(
        TodoPriority.URGENT_IMPORTANT to stringResource(R.string.todo_quadrant_now),
        TodoPriority.IMPORTANT_NOT_URGENT to stringResource(R.string.todo_quadrant_plan),
        TodoPriority.URGENT_NOT_IMPORTANT to stringResource(R.string.todo_quadrant_soon),
        TodoPriority.LATER to stringResource(R.string.todo_quadrant_later),
    )
    val subtitles = mapOf(
        TodoPriority.URGENT_IMPORTANT to stringResource(R.string.todo_priority_urgent_important_sub),
        TodoPriority.IMPORTANT_NOT_URGENT to stringResource(R.string.todo_priority_important_sub),
        TodoPriority.URGENT_NOT_IMPORTANT to stringResource(R.string.todo_priority_urgent_sub),
        TodoPriority.LATER to stringResource(R.string.todo_priority_later_sub),
    )
    val priorities = if (filter != null) listOf(filter) else listOf(
        TodoPriority.URGENT_IMPORTANT,
        TodoPriority.IMPORTANT_NOT_URGENT,
        TodoPriority.URGENT_NOT_IMPORTANT,
        TodoPriority.LATER,
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val rows = if (vertical) priorities.chunked(1) else priorities.chunked(2)
        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (vertical) Modifier else Modifier.height(IntrinsicSize.Min)),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { priority ->
                    val list = items.filter { it.priority == priority }
                    Column(
                        modifier = (if (vertical) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier.weight(1f).fillMaxHeight()
                        })
                            .heightIn(min = 144.dp)
                            .background(
                                if (LocalTodoPriorityColors.current.enabled) {
                                    priorityColor(priority).copy(alpha = 0.07f)
                                } else {
                                    Color.Transparent
                                },
                                RoundedCornerShape(16.dp),
                            )
                            .border(
                                width = 1.dp,
                                color = priorityColor(priority).copy(alpha = 0.15f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable { onFocus(priority) }.padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(priorityColor(priority), RoundedCornerShape(50)),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = labels[priority].orEmpty(),
                                style = MiuixTheme.textStyles.body2,
                                color = priorityColor(priority),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = list.size.toString(),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.size(36.dp).clip(CircleShape).clickable { onAdd(priority) }, contentAlignment = Alignment.Center) {
                                MiuixSymbolIcon(MiuixIcons.Symbol.Add.at(SymbolWeights.Medium), contentDescription = stringResource(R.string.todo_new))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .height(1.dp)
                                .background(priorityColor(priority).copy(alpha = 0.25f)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 76.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (list.isEmpty()) {
                                Text(
                                    text = subtitles[priority].orEmpty(),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    (if (filter == null) list.take(3) else list).forEach { item ->
                                        QuadrantTodoRow(
                                            item = item,
                                            onClick = { onClick(item) },
                                            onToggle = { checked -> onToggle(item, checked) },
                                        )
                                    }
                                    if (filter == null && list.size > 3) {
                                        Text("+${list.size - 3}", color = MiuixTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuadrantTodoRow(
    item: TodoItem,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(if (item.completed) MiuixTheme.colorScheme.primary else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (item.completed) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.7f),
                    shape = CircleShape,
                )
                .clickable { onToggle(!item.completed) },
            contentAlignment = Alignment.Center,
        ) {
            if (item.completed) {
                MiuixSymbolIcon(MiuixIcons.Symbol.Ok.at(SymbolWeights.Medium), contentDescription = null,
                    tint = MiuixTheme.colorScheme.surface,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.width(7.dp))
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = item.title,
                style = MiuixTheme.textStyles.body2,
                color = if (item.completed) MiuixTheme.colorScheme.onSurfaceSecondary
                else MiuixTheme.colorScheme.onSurface,
                textDecoration = if (item.completed) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val details = buildList {
                item.remindAtEpochMs?.let { add(formatReminder(it)) }
                if (item.subtasks.isNotEmpty()) {
                    add("${item.subtasks.count { it.done }}/${item.subtasks.size}")
                }
            }
            if (details.isNotEmpty()) {
                Text(
                    text = details.joinToString(" · "),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun dayOf(epochMs: Long): LocalDate =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun todayAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

internal fun tomorrowAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
internal fun repeatLabel(repeat: TodoRepeat): String = when (repeat) {
    TodoRepeat.NONE -> stringResource(R.string.todo_repeat_none)
    TodoRepeat.DAILY -> stringResource(R.string.todo_repeat_daily)
    TodoRepeat.WEEKDAYS -> stringResource(R.string.todo_repeat_weekdays)
    TodoRepeat.WEEKLY -> stringResource(R.string.todo_repeat_weekly)
    TodoRepeat.MONTHLY -> stringResource(R.string.todo_repeat_monthly)
    TodoRepeat.EVERY_3_DAYS -> stringResource(R.string.todo_repeat_3days)
}

@Composable
internal fun slotLabel(slot: TodoTimeSlot): String {
    if (slot.kind == com.slideindex.app.todo.TodoSlotKind.RELATIVE) {
        return when (slot.minutes) {
            15 -> stringResource(R.string.todo_reminder_15m)
            30 -> stringResource(R.string.todo_slot_30m)
            60 -> stringResource(R.string.todo_reminder_1h)
            120 -> stringResource(R.string.todo_slot_2h)
            180 -> stringResource(R.string.todo_slot_3h)
            360 -> stringResource(R.string.todo_slot_6h)
            720 -> stringResource(R.string.todo_slot_12h)
            else -> durationLabel(slot.minutes)
        }
    }
    val time = "%02d:%02d".format(slot.hour, slot.minute)
    return when (slot.dayOffset) {
        0 -> stringResource(R.string.todo_today_time, time)
        1 -> stringResource(R.string.todo_tomorrow_time, time)
        else -> stringResource(R.string.todo_preset_after_day, time)
    }
}

@Composable
internal fun reminderText(epochMs: Long): String {
    val date = dayOf(epochMs)
    val time = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    val today = LocalDate.now()
    return when (date) {
        today.minusDays(1) -> stringResource(R.string.todo_yesterday_time, time)
        today -> stringResource(R.string.todo_today_time, time)
        today.plusDays(1) -> stringResource(R.string.todo_tomorrow_time, time)
        else -> formatReminder(epochMs)
    }
}

internal fun formatReminder(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))

internal fun todoPriorityColors(todoPrefs: com.slideindex.app.todo.TodoPreferences) = TodoPriorityColorScheme(
    enabled = todoPrefs.itemBackgroundColorEnabled,
    colors = mapOf(
        TodoPriority.URGENT_IMPORTANT to Color(todoPrefs.colorNow),
        TodoPriority.IMPORTANT_NOT_URGENT to Color(todoPrefs.colorPlan),
        TodoPriority.URGENT_NOT_IMPORTANT to Color(todoPrefs.colorSoon),
        TodoPriority.LATER to Color(todoPrefs.colorLater),
    ),
)

internal data class TodoPriorityColorScheme(
    val enabled: Boolean,
    val colors: Map<TodoPriority, Color>,
) {
    fun colorFor(priority: TodoPriority): Color =
        colors[priority] ?: defaultPriorityColor(priority)

    fun backgroundFor(priority: TodoPriority, surface: Color): Color =
        if (enabled) lerp(surface, colorFor(priority), 0.20f) else surface
}

internal val LocalTodoPriorityColors =
    androidx.compose.runtime.compositionLocalOf { TodoPriorityColorScheme(false, emptyMap()) }

private val LocalTodoShowItemDateTime =
    androidx.compose.runtime.compositionLocalOf { false }

private fun defaultPriorityColor(priority: TodoPriority): Color = when (priority) {
    TodoPriority.URGENT_IMPORTANT -> Color(0xFFE86B7A)
    TodoPriority.IMPORTANT_NOT_URGENT -> Color(0xFF5B8DEF)
    TodoPriority.URGENT_NOT_IMPORTANT -> Color(0xFFE6A23C)
    TodoPriority.LATER -> Color(0xFF9AA4B2)
}

@Composable
internal fun priorityColor(priority: TodoPriority): Color {
    val scheme = LocalTodoPriorityColors.current
    return if (scheme.enabled) scheme.colorFor(priority) else defaultPriorityColor(priority)
}

internal fun calendarReminder(date: LocalDate, now: java.time.ZonedDateTime): Long? {
    if (date.isBefore(now.toLocalDate())) return null
    val morning = date.atTime(9, 0).atZone(now.zone)
    val next = if (morning.isAfter(now)) morning else now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
    return next.takeIf { it.toLocalDate() == date }?.toInstant()?.toEpochMilli()
}
