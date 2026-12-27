package com.slideindex.app.ui.todo

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.Intent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Mic
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.Manifest
import android.content.ClipboardManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.ReorderableItem
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.view.Window
import android.view.WindowManager
import android.content.ContextWrapper
import android.app.Activity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.window.DialogWindowProvider
import android.view.ViewParent
import androidx.compose.ui.platform.LocalFocusManager
import android.view.inputmethod.InputMethodManager
import android.content.Context
import androidx.core.view.ViewCompat
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.TextField
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import com.slideindex.app.todo.TodoCalendarSync
import com.slideindex.app.todo.TodoFilter
import com.slideindex.app.todo.TodoItem
import com.slideindex.app.todo.TodoPriority
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.todo.TodoReminderScheduler
import com.slideindex.app.todo.TodoRepeat
import com.slideindex.app.todo.TodoSlotKind
import com.slideindex.app.todo.TodoSort
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.TodoSubtask
import com.slideindex.app.todo.TodoTimeSlot
import com.slideindex.app.todo.TodoTag
import com.slideindex.app.todo.TodoView
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.RecordVoiceOver
import com.slideindex.app.ui.ai.SherpaAsr
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodoScreen(
    onBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit = {},
    onOpenTodoPreferences: () -> Unit = {},
    sidebarMode: Boolean = false,
    sidebarBackgroundArgb: Int? = null,
    sidebarTagsSearchAtBottom: Boolean = false,
    sidebarWidthPercent: Float = 92f,
    sidebarBlurActive: Boolean = false,
    sidebarImeInset: androidx.compose.ui.unit.Dp = 0.dp,
    sidebarBottomBackgroundAlpha: Float = 0.97f,
    sidebarBottomBlurRadiusDp: Float = 0f,
) {
    val context = LocalContext.current
    val bottomHazeState = remember { HazeState() }
    var items by remember { mutableStateOf(TodoStore.loadItems(context)) }
    var tags by remember { mutableStateOf(TodoStore.loadTags(context)) }
    var selectedTagId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showCompleted by remember { mutableStateOf(false) }
    var showUndated by remember { mutableStateOf(true) }
    var showTagFilters by remember { mutableStateOf(true) }
    var todoPrefs by remember { mutableStateOf(TodoStore.loadPreferences(context)) }
    var view by remember { mutableStateOf(todoPrefs.view) }
    var sort by remember { mutableStateOf(todoPrefs.sort) }
    var filter by remember { mutableStateOf(todoPrefs.filter) }
    val updateView: (TodoView) -> Unit = { value ->
        view = value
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
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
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
    val today = LocalDate.now()
    val now = System.currentTimeMillis()

    val loaded = remember(items, selectedTagId, query, filter, sort, todoPrefs.calendarSync) {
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
            (selectedDate ?: LocalDate.now()).atStartOfDay().plusHours(9)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } else {
            null
        }
        draft = TodoItem(
            id = TodoStore.newId(),
            title = "",
            priority = priority ?: TodoPriority.IMPORTANT_NOT_URGENT,
            remindAtEpochMs = calendarRemind,
            // 先选了标签筛选再新建时，沿用当前标签，工具栏标签按钮随非空 tagIds 自动高亮。
            tagIds = listOfNotNull(selectedTagId?.takeIf { id -> visibleTags.any { it.id == id } }),
        )
        draftText = ""
        subtaskInput = ""
        showEditor = true
    }
    val openNew = { openNewWithPriority(null) }
    val openEdit: (TodoItem) -> Unit = { item ->
        draft = item
        draftText = listOfNotNull(item.title, item.notes.takeIf { it.isNotBlank() })
            .joinToString("\n")
        subtaskInput = ""
        showEditor = true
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

    val priorityColorScheme = TodoPriorityColorScheme(
        enabled = todoPrefs.itemBackgroundColorEnabled,
        colors = mapOf(
            TodoPriority.URGENT_IMPORTANT to Color(todoPrefs.colorNow),
            TodoPriority.IMPORTANT_NOT_URGENT to Color(todoPrefs.colorPlan),
            TodoPriority.URGENT_NOT_IMPORTANT to Color(todoPrefs.colorSoon),
            TodoPriority.LATER to Color(todoPrefs.colorLater),
        ),
    )
    val viewLabel = stringResource(
        when (view) {
            TodoView.LIST -> R.string.todo_view_list
            TodoView.TIMELINE -> R.string.todo_view_timeline
            TodoView.CALENDAR -> R.string.todo_view_calendar
            TodoView.QUADRANT -> R.string.todo_view_quadrant
        },
    )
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
        if (view != TodoView.LIST) {
            add(stringResource(R.string.todo_setting_view_prefix) + viewLabel)
        }
        if (filter != TodoFilter.ALL) {
            add(stringResource(R.string.todo_setting_filter_prefix) + filterLabel)
        }
        if (sort != TodoSort.DEFAULT) {
            add(stringResource(R.string.todo_setting_sort_prefix) + sortLabel)
        }
    }.joinToString(" · ")
    val sidebarControlsAtBottom = sidebarMode && sidebarTagsSearchAtBottom

    CompositionLocalProvider(
        LocalTodoPriorityColors provides priorityColorScheme,
        LocalTodoShowItemDateTime provides todoPrefs.showItemDateTime,
    ) {
    val pageContent: @Composable () -> Unit = {
    Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (sidebarMode) Modifier.hazeSource(bottomHazeState) else Modifier),
    ) {
    SettingsScreenScaffold(
        modifier = Modifier.fillMaxSize(),
        title = if (sidebarMode) "" else stringResource(R.string.todo_title),
        onBack = if (sidebarMode) null else onBack,
        containerColor = if (sidebarMode) {
            val base = Color(sidebarBackgroundArgb ?: 0xFFFFFFFF.toInt())
            if (sidebarBlurActive) {
                base.copy(alpha = base.alpha.coerceAtMost(0.72f))
            } else {
                base
            }
        } else {
            null
        },
        imePaddingEnabled = !sidebarMode,
        hideTopBar = sidebarMode,
        scrollContent = true,
        contentTopPadding = if (sidebarMode) 48.dp else 0.dp,
        actions = {
            if (!sidebarMode) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onOpenNotificationSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    SymbolsIcon(
                        name = "Notifications",
                        contentDescription = stringResource(R.string.todo_notification_settings_title),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onOpenTodoPreferences),
                    contentAlignment = Alignment.Center,
                ) {
                    SymbolsIcon(
                        name = "Settings",
                        contentDescription = stringResource(R.string.todo_preferences_title),
                        modifier = Modifier.size(20.dp),
                    )
                }
                TodoViewSwitcher(
                    view = view,
                    onViewChange = updateView,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        },
        floatingActionButton = {
            if (!sidebarMode) {
                FloatingActionButton(onClick = openNew) {
                    SymbolsIcon("Add", contentDescription = stringResource(R.string.todo_new))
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
                        FilterChip(
                            selected = quadrantFilter == priority,
                            onClick = { quadrantFilter = priority },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }
        }
        if (!sidebarControlsAtBottom) {
            if (view != TodoView.QUADRANT) {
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
            item(key = "todo-search") {
                TodoSearchRow(
                    query = query,
                    onQueryChange = { query = it },
                    showAdd = sidebarMode,
                    onAdd = openNew,
                    onFilterClick = { showManage = true },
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
                                view = TodoView.LIST
                                sort = TodoSort.DEFAULT
                                filter = TodoFilter.ALL
                                val next = todoPrefs.copy(
                                    view = TodoView.LIST,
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
                    Icon(
                        imageVector = Icons.Outlined.LocalOffer,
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
                    SymbolsIcon(
                        name = if (showTagFilters) "ExpandLess" else "ExpandMore",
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
        if (filter != TodoFilter.OVERDUE && overdueAll.isNotEmpty()) {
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
                        SymbolsIcon(
                            name = "Schedule",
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
        if (active.isEmpty() && !showCompleted) {
            item(key = "todo-empty") {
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

        when (view) {
            TodoView.LIST, TodoView.TIMELINE -> {
                var lastDate: LocalDate? = null
                active.forEach { item ->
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
                        TodoRow(
                            item = item,
                            tagNames = item.tagIds.map(tagNameOf).filter { it.isNotBlank() },
                            onToggle = { checked ->
                                TodoStore.toggleCompleted(context, item.id, checked)
                                if (checked) TodoReminderScheduler.cancel(context, item.id)
                                else TodoReminderScheduler.schedule(context, item)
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
                }
            }
            TodoView.CALENDAR -> item(key = "todo-calendar") {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    insidePadding = PaddingValues(12.dp),
                    outerHorizontalPadding = 0.dp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    TodoCalendarView(
                    month = month,
                    selectedDate = selectedDate,
                    items = loaded,
                    showLunar = todoPrefs.calendarShowLunar,
                    onShowLunarChange = { value ->
                        val next = todoPrefs.copy(calendarShowLunar = value)
                        todoPrefs = next
                        TodoStore.savePreferences(context, next)
                    },
                    weekMode = todoPrefs.calendarWeekMode,
                    onWeekModeChange = { value ->
                        val next = todoPrefs.copy(calendarWeekMode = value)
                        todoPrefs = next
                        TodoStore.savePreferences(context, next)
                    },
                    onMonthChange = { month = it },
                    onSelectDate = { selectedDate = it },
                    onItemClick = openEdit,
                    onToggle = { target, checked ->
                        TodoStore.toggleCompleted(context, target.id, checked)
                        if (checked) TodoReminderScheduler.cancel(context, target.id)
                        else TodoReminderScheduler.schedule(context, target)
                        items = TodoStore.loadItems(context)
                    },
                    onRemindChange = { target, targetAt ->
                        val updated = target.copy(remindAtEpochMs = targetAt)
                        TodoStore.upsert(context, updated)
                        TodoReminderScheduler.schedule(context, updated)
                        items = TodoStore.loadItems(context)
                    },
                    onSubtaskToggle = { target, subtaskId -> toggleSubtask(target, subtaskId) },
                    )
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
                    modifier = if (sidebarMode) {
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    } else {
                        Modifier.fillParentMaxHeight(0.58f)
                    },
                    vertical = sidebarMode,
                )
            }
        }

        item(key = "todo-completed-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCompleted = !showCompleted }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.todo_completed, completed.size),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.weight(1f),
                )
                SymbolsIcon(
                    name = if (showCompleted) "ExpandLess" else "ExpandMore",
                    contentDescription = stringResource(R.string.todo_completed, completed.size),
                    modifier = Modifier.size(18.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
        }

        if (showCompleted) {
            completed.forEach { item ->
                item(key = "todo-done-${item.id}") {
                    TodoRow(
                        item = item,
                        tagNames = item.tagIds.map(tagNameOf).filter { it.isNotBlank() },
                        onToggle = { checked ->
                            TodoStore.toggleCompleted(context, item.id, checked)
                            if (checked) TodoReminderScheduler.cancel(context, item.id)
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
                        SymbolsIcon(
                            name = if (showUndated) "ExpandLess" else "ExpandMore",
                            modifier = Modifier.size(18.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
                if (showUndated) {
                    undatedItems.forEach { item ->
                        item(key = "todo-undated-${item.id}") {
                            TodoRow(
                                item = item,
                                tagNames = item.tagIds.map(tagNameOf).filter { it.isNotBlank() },
                                onToggle = { checked ->
                                    TodoStore.toggleCompleted(context, item.id, checked)
                                    if (checked) TodoReminderScheduler.cancel(context, item.id)
                                    else TodoReminderScheduler.schedule(context, item)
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
                    }
                }
            }
        }
        item(key = "todo-bottom") {
            Spacer(Modifier.height(if (sidebarControlsAtBottom) 280.dp else 24.dp))
        }
    }
    }
    if (sidebarMode) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            TodoViewTabs(
                view = view,
                onViewChange = updateView,
                widthPercent = sidebarWidthPercent,
                modifier = Modifier
                    .align(Alignment.Center)
                    .heightIn(min = 48.dp),
            )
        }
    }
    if (sidebarControlsAtBottom) {
        val bottomShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        val requestedAlpha = sidebarBottomBackgroundAlpha.coerceIn(0f, 1f)
        // 开启模糊时给底色留出透光率，否则 100% 底色会完全遮住毛玻璃。
        val effectiveBottomAlpha = if (sidebarBottomBlurRadiusDp > 0f) {
            requestedAlpha.coerceAtMost(0.55f)
        } else {
            requestedAlpha
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(1f)
                .clip(bottomShape),
        ) {
            if (sidebarBottomBlurRadiusDp > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .hazeEffect(
                            state = bottomHazeState,
                            style = HazeDefaults.style(
                                backgroundColor = MiuixTheme.colorScheme.surface,
                                tint = HazeTint(
                                    MiuixTheme.colorScheme.surfaceContainer.copy(
                                        alpha = effectiveBottomAlpha,
                                    ),
                                ),
                                blurRadius = sidebarBottomBlurRadiusDp.dp,
                                noiseFactor = 0f,
                            ),
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            MiuixTheme.colorScheme.surface.copy(alpha = effectiveBottomAlpha),
                            bottomShape,
                        ),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp + sidebarImeInset),
            ) {
                TodoTagsRow(
                    items = items,
                    tags = visibleTags,
                    selectedTagId = selectedTagId,
                    onSelectTag = { selectedTagId = it },
                    onManageTags = { showTagManager = true },
                    wrap = true,
                )
                TodoSearchRow(
                    query = query,
                    onQueryChange = { query = it },
                    showAdd = true,
                    onAdd = openNew,
                    onFilterClick = { showManage = true },
                )
            }
        }
    }
    }
    }
    if (sidebarMode) {
        pageContent()
    } else {
        PullToRefreshBox(
            isRefreshing = isSyncingCalendar,
            onRefresh = { requestCalendarSync() },
            modifier = Modifier.fillMaxSize(),
        ) {
            pageContent()
        }
    }
    }

    // ---------- 视图与管理弹层 ----------
    TodoManageSheet(
        show = showManage,
        view = view,
        sort = sort,
        filter = filter,
        completedCount = completed.size,
        onDismiss = { showManage = false },
        onViewChange = updateView,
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
        quickAddMode = false,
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
        onOpenHistory = {
            if (TodoVoiceRecorder.isRecording()) stopVoiceRecording()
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
                    Text(stringResource(labelRes), style = MiuixTheme.textStyles.body2)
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
                FilterChip(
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
                            Icon(Icons.Outlined.LocalOffer, contentDescription = null, modifier = Modifier.size(15.dp))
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
private fun TodoCheckbox(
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
            SymbolsIcon(
                name = "Check",
                tint = MiuixTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

@Composable
private fun rememberTodoStatusBarTopDp(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val topPx = remember { mutableStateOf(0) }
    DisposableEffect(view) {
        fun read(): Int {
            val insets = ViewCompat.getRootWindowInsets(view)
            return insets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        }
        fun update() {
            val value = read()
            if (value != topPx.value) topPx.value = value
        }
        val listener = androidx.core.view.OnApplyWindowInsetsListener { _, insets ->
            update()
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(view, listener)
        ViewCompat.requestApplyInsets(view)
        update()
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(view, null) }
    }
    return (topPx.value / density).dp
}

@Composable
private fun rememberTodoImeBottomDp(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val bottomPx = remember { mutableStateOf(0) }
    LaunchedEffect(view) {
        while (true) {
            val insets = ViewCompat.getRootWindowInsets(view)
            val ime = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
            val measured = if (ime > 0) {
                ime
            } else {
                val visible = android.graphics.Rect()
                view.getWindowVisibleDisplayFrame(visible)
                val rootHeight = view.rootView.height
                val diff = if (rootHeight > 0) (rootHeight - visible.bottom).coerceAtLeast(0) else 0
                if (diff > (120 * density).toInt()) diff else 0
            }
            if (measured != bottomPx.value) bottomPx.value = measured
            delay(16L)
        }
    }
    return (bottomPx.value / density).dp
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
) {
    val allCount = items.count { !it.completed }
    val chips: @Composable () -> Unit = {
        FilterChip(
            selected = selectedTagId == null,
            onClick = { onSelectTag(null) },
            label = {
                Text(
                    if (allCount > 0) stringResource(R.string.todo_filter_all) + " $allCount"
                    else stringResource(R.string.todo_filter_all),
                )
            },
        )
        tags.forEach { tag ->
            val count = items.count { !it.completed && tag.id in it.tagIds }
            FilterChip(
                selected = selectedTagId == tag.id,
                onClick = { onSelectTag(if (selectedTagId == tag.id) null else tag.id) },
                label = {
                    Text(if (count > 0) "${tag.name} $count" else tag.name)
                },
            )
        }
    }
    val manageButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onManageTags),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.LocalOffer,
                contentDescription = stringResource(R.string.todo_manage_tags),
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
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
            chips()
            manageButton()
        }
    } else {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 44.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chips()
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
private fun TodoTagBadge(name: String) {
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
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onRemindChange: (Long) -> Unit = {},
    onSubtaskToggle: (String) -> Unit = {},
    calendarCard: Boolean = false,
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
        insidePadding = PaddingValues(12.dp),
        outerHorizontalPadding = 0.dp,
        color = when {
            selected -> MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
            priorityScheme.enabled -> priorityScheme.backgroundFor(
                item.priority,
                MiuixTheme.colorScheme.surfaceContainer,
            )
            calendarCard -> MiuixTheme.colorScheme.surfaceContainer
            else -> Color.Unspecified
        },
        borderColor = when {
            selected -> MiuixTheme.colorScheme.primary
            calendarCard -> MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        borderWidth = when {
            selected -> 1.5.dp
            calendarCard -> 0.75.dp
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
            modifier = Modifier.alpha(if (item.completed) 0.55f else 1f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (selectionMode) onToggleSelect() else onClick() },
                        onLongClick = { if (!selectionMode) onLongClick() },
                    ),
                verticalAlignment = Alignment.Top,
            ) {
                TodoCheckbox(
                    checked = if (selectionMode) false else item.completed,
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
                                    SymbolsIcon(
                                        name = "Check",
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
                                SymbolsIcon(
                                    name = "Schedule",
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
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .border(
                                        1.dp,
                                        MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.35f),
                                        RoundedCornerShape(50),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SymbolsIcon(
                                    name = "Schedule",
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
                        SymbolsIcon("Add", modifier = Modifier.size(16.dp), tint = MiuixTheme.colorScheme.primary)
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
                    SymbolsIcon("Close1", contentDescription = stringResource(R.string.todo_cancel), modifier = Modifier.size(15.dp))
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
                SelectionAction(icon = "Restore", label = stringResource(R.string.todo_restore), onClick = onRestore)
                SelectionAction(icon = "PushPin", label = pinLabel, onClick = onPin)
                SelectionAction(icon = "Label", label = stringResource(R.string.todo_change_tag), onClick = onChangeTag)
                SelectionAction(icon = "Share", label = stringResource(R.string.todo_share), onClick = onShare)
                SelectionAction(
                    icon = "Delete",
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
    icon: String,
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
        if (icon == "Label") {
            Icon(
                imageVector = Icons.Outlined.LocalOffer,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        } else {
            SymbolsIcon(name = icon, contentDescription = label, tint = tint, size = 22.dp)
        }
        Spacer(Modifier.height(3.dp))
        Text(text = label, style = MiuixTheme.textStyles.footnote2, color = tint)
    }
}

private enum class TodoEditorSection { TAGS, REMINDER, PRIORITY, SUBTASKS }

@Composable
internal fun TodoEditorSheet(
    show: Boolean,
    quickAddMode: Boolean,
    /** 快速新建独立 Activity 直接把编辑内容放进 Activity 窗口，避免再叠一层 Dialog 抢输入法焦点。 */
    useInlineHost: Boolean = false,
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
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val current = draft
    val context = LocalContext.current
    var expandedAll by remember(show) { mutableStateOf(false) }
    var activeSections by remember(show) { mutableStateOf(emptySet<TodoEditorSection>()) }
    var splitSuggestionDismissed by remember(show, current?.id) { mutableStateOf(false) }
    var viewerImagePath by remember { mutableStateOf<String?>(null) }
    var aiRecognizing by remember(show, current?.id) { mutableStateOf(false) }
    var aiAudioRecognizing by remember(show, current?.id) { mutableStateOf(false) }
    var aiTextRecognizing by remember(show, current?.id) { mutableStateOf(false) }
    var imeHiding by remember(show) { mutableStateOf(false) }
    var quickAddContentVisible by remember(show, quickAddMode) { mutableStateOf(!quickAddMode) }
    /** 本窗口是否已经真正拉起过一次自己的输入法；旧应用输入法收起造成的 inset=0 不能当成用户手动隐藏。 */
    var quickAddImeConfirmed by remember(show, quickAddMode) { mutableStateOf(!quickAddMode) }
    /** 快速新建一旦进入过工具栏/输入法切换，后续全程使用补间，避免恢复输入法时直接跳变。 */
    var quickAddUseAnimatedInset by remember(show, quickAddMode) { mutableStateOf(false) }
    val editorScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val localView = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val imeBottom = rememberTodoImeBottomDp()
    val statusBarTop = rememberTodoStatusBarTopDp()
    var lockedHeight by remember(show) { mutableStateOf<Dp?>(null) }
    var animatedLockHeight by remember(show) { mutableStateOf<Dp?>(null) }
    var measuredHeight by remember(show) { mutableStateOf(0.dp) }
    var pendingToolbarHide by remember(show) { mutableStateOf(false) }
    var inputEnabled by remember(show) { mutableStateOf(true) }
    val density = LocalDensity.current
    val editorScrollState = rememberScrollState()
    val collapseThresholdPx = with(density) { 32.dp.toPx() }
    var pullDownDistance by remember { mutableFloatStateOf(0f) }
    val expandedAllState = rememberUpdatedState(expandedAll)
    val collapseNestedScroll = remember(editorScrollState, collapseThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (!expandedAllState.value || editorScrollState.value > 0 || available.y <= 0f) {
                    if (available.y <= 0f || editorScrollState.value > 0) pullDownDistance = 0f
                    return Offset.Zero
                }
                // 在滚动容器消费之前接管下拉，列表已经在顶部时才能触发收起。
                pullDownDistance += available.y
                if (pullDownDistance >= collapseThresholdPx) {
                    pullDownDistance = 0f
                    expandedAll = false
                }
                return Offset(0f, available.y)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset.Zero
        }
    }
    LaunchedEffect(imeBottom) {
        if (imeBottom > 0.dp) {
            if (!imeHiding) {
                pendingToolbarHide = false
                if (lockedHeight != null) {
                    // 等输入法动画稳定后再解除锁定，避免面板一边缩高一边跟随 inset 跳闪。
                    delay(180L)
                    if (!imeHiding) lockedHeight = null
                }
            }
        } else {
            if (pendingToolbarHide) {
                pendingToolbarHide = false
                imeHiding = false
            } else if (
                lockedHeight == null && measuredHeight > 0.dp &&
                (!quickAddMode || quickAddImeConfirmed)
            ) {
                // 用户手动收起输入法：底边回落到屏幕底部，同时冻结当前高度，切换工具栏不再抬升。
                // 快速新建首次打开时若旧应用的输入法还在收起，inset 从 >0 变成 0 并非用户隐藏，
                // 此时不能冻结高度，否则会把仍在等待输入法的快速新建面板锁死。
                lockedHeight = measuredHeight
            }
        }
    }
    val recognizeImageForTodo: () -> Unit = {
        val image = current?.imagePaths?.firstOrNull()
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
        val audio = item?.audioPaths?.firstOrNull()
        if (item != null && audio != null && !aiAudioRecognizing) {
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
        if (input.isNotEmpty() && base != null && !aiTextRecognizing) {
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

    LaunchedEffect(lockedHeight) {
        val target = lockedHeight
        val start = animatedLockHeight
        if (target != null && start != null) {
            if (start != target) {
                animate(
                    initialValue = start.value,
                    targetValue = target.value,
                    animationSpec = tween(280),
                ) { value, _ ->
                    animatedLockHeight = value.dp
                }
            }
            animatedLockHeight = target
        } else if (target == null) {
            animatedLockHeight = null
        }
    }
    val hideIme: () -> Unit = {
        inputEnabled = false
        localView.postDelayed({ inputEnabled = true }, 180L)
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        localView.clearFocus()
        // 第 1 次尝试：立即
        runCatching {
            val imm = localView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(localView.applicationWindowToken, 0)
            ViewCompat.getWindowInsetsController(localView)?.hide(WindowInsetsCompat.Type.ime())
        }
        // 第 2 次尝试：找到 Dialog 窗口并直接操作
        localView.post {
            var parent: ViewParent? = localView.parent
            var dialogWindow: Window? = null
            while (parent != null) {
                if (parent is DialogWindowProvider) {
                    dialogWindow = parent.window
                    break
                }
                parent = parent.parent
            }
            val imm = localView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            dialogWindow?.let { window ->
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
                imm?.hideSoftInputFromWindow(window.decorView.applicationWindowToken, 0)
                WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
            }
            // 第 3 次尝试：FLAG_ALT_FOCUSABLE_IM 让此窗口的输入法请求走另一优先级，配合隐藏
            if (dialogWindow != null) {
                dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                localView.postDelayed({
                    dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                    dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED)
                }, 160L)
            }
            // 第 4 次：Activity 窗口兜底
            val activity = localView.context.findActivity()
            val activityWindow = activity?.window
            if (activityWindow != null) {
                imm?.hideSoftInputFromWindow(activityWindow.decorView.applicationWindowToken, 0)
                WindowInsetsControllerCompat(activityWindow, activityWindow.decorView).hide(WindowInsetsCompat.Type.ime())
            }
        }
    }
    val toolbarInteraction: () -> Unit = {
        if (quickAddMode) quickAddUseAnimatedInset = true
        if (imeBottom > 0.dp && !expandedAll && measuredHeight > 0.dp) {
            pendingToolbarHide = true
            imeHiding = true
            if (lockedHeight == null) {
                // 从当前高度平滑增长到“面板 + 输入法”的总高度，避免瞬间撑高闪一下。
                animatedLockHeight = measuredHeight
                lockedHeight = measuredHeight + imeBottom
            }
        }
        hideIme()
    }
    val restoreInput: () -> Unit = {
        // 保持当前锁定高度，等输入法真正显示后再由 LaunchedEffect(imeBottom) 清除锁定，
        // 避免悬浮窗先落回屏幕底部再拉起输入法。
        if (quickAddMode) quickAddUseAnimatedInset = true
        imeHiding = false
        inputEnabled = true
        localView.post {
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
            val imm = localView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(localView.rootView, InputMethodManager.SHOW_IMPLICIT)
        }
    }
    LaunchedEffect(quickAddMode, imeBottom) {
        if (!quickAddMode || imeBottom > 0.dp) quickAddContentVisible = true
    }
    LaunchedEffect(show, quickAddMode) {
        if (quickAddMode && !quickAddContentVisible) {
            // 输入法弹出慢（或外接键盘）时的兜底，避免内容一直不可见。
            delay(650L)
            quickAddContentVisible = true
        }
    }
    LaunchedEffect(show, current?.id) {
        if (show) {
            if (!quickAddMode) delay(180)
            // 快速记待办的悬浮窗没有额外的逐帧入场动画，焦点和输入法要在第一帧就拉起，
            // 否则面板会先停在屏幕底部，等 180ms 后才被输入法顶上去，看起来像卡了一下。
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
            if (quickAddMode) {
                localView.post {
                    runCatching { focusRequester.requestFocus() }
                    keyboardController?.show()
                    val imm = localView.context.getSystemService(
                        Context.INPUT_METHOD_SERVICE,
                    ) as? InputMethodManager
                    imm?.showSoftInput(
                        localView.rootView,
                        InputMethodManager.SHOW_IMPLICIT,
                    )
                }
            }
        }
    }
    // 快速新建是独立透明 Activity + Dialog：第一帧请求焦点时 Dialog 窗口可能还没拿到 window focus，
    // 系统会直接丢弃这次 showSoftInput，表现为光标在输入框里但键盘不出来。这里在窗口稳定前
    // 短暂重试；输入法已经显示、用户主动收起或切换工具栏后立即停止，不会反复拉起。
    // 特别注意：调用前原应用已经展开输入法时，Dialog 初始 inset 可能仍 > 0，不能仅凭 inset
    // 就认为键盘已经属于当前输入框；必须等本 Dialog 窗口真正拿到 focus 后再主动 show 一次。
    LaunchedEffect(show, quickAddMode, current?.id) {
        if (!show || !quickAddMode) return@LaunchedEffect
        var windowFocusSeen = false
        var focusedAttempts = 0
        var imeSampled = false
        var hadImeAtFocus = false
        var sawImeZeroAfterFocus = false
        var attempt = 0
        while (attempt < 40) {
            if (imeHiding || !inputEnabled) break
            if (!localView.hasWindowFocus()) {
                attempt++
                delay(50L)
                continue
            }
            windowFocusSeen = true
            val imePx = ViewCompat.getRootWindowInsets(localView)
                ?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
            if (!imeSampled) {
                imeSampled = true
                hadImeAtFocus = imePx > 0
            }
            if (imePx <= 0) sawImeZeroAfterFocus = true
            // 如果调用前原应用的输入法还开着，inset 会在切换过程中一直 >0；
            // 不能一看到 >0 就退出。必须等到旧输入法收起过（0 -> >0），或者
            // 连续多次主动 show 后再确认它已经属于当前窗口。
            val likelyOurIme = imePx > 0 && (
                !hadImeAtFocus || sawImeZeroAfterFocus || focusedAttempts >= 7
                )
            if (likelyOurIme && focusedAttempts > 0) {
                quickAddImeConfirmed = true
                break
            }
            if (focusedAttempts < 16) {
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
                localView.post {
                    val imm = localView.context.getSystemService(
                        Context.INPUT_METHOD_SERVICE,
                    ) as? InputMethodManager
                    imm?.showSoftInput(localView, InputMethodManager.SHOW_IMPLICIT)
                    ViewCompat.getWindowInsetsController(localView)
                        ?.show(WindowInsetsCompat.Type.ime())
                }
                focusedAttempts++
            } else if (imePx > 0) {
                quickAddImeConfirmed = true
                break
            }
            attempt++
            delay(if (attempt <= 3) 70L else 120L)
        }
    }

    val showSubtasks = expandedAll || TodoEditorSection.SUBTASKS in activeSections
    val highlightedSections: (TodoEditorSection) -> Boolean = { section ->
        when (section) {
            TodoEditorSection.TAGS -> section in activeSections || current?.tagIds?.isNotEmpty() == true
            TodoEditorSection.REMINDER -> section in activeSections || current?.remindAtEpochMs != null
            TodoEditorSection.PRIORITY -> section in activeSections ||
                current?.priority?.let { it != TodoPriority.IMPORTANT_NOT_URGENT } == true
            TodoEditorSection.SUBTASKS -> section in activeSections || current?.subtasks?.isNotEmpty() == true
        }
    }
    val splitLines = draftText.lines().map { it.trim() }.filter { it.isNotBlank() }
    val showSplitSuggestion = !expandedAll && !splitSuggestionDismissed &&
        current != null && splitLines.size > 1 && current.subtasks.isEmpty()
    val togglePrimary: (TodoEditorSection) -> Unit = { section ->
        val wasSelected = section in activeSections
        val next = if (wasSelected) {
            activeSections - section
        } else {
            (activeSections - setOf(
                TodoEditorSection.TAGS,
                TodoEditorSection.REMINDER,
                TodoEditorSection.PRIORITY,
            )) + section
        }
        activeSections = next
        if (wasSelected && next.isEmpty()) restoreInput() else toolbarInteraction()
    }
    if (!show) return
    val editorContent: @Composable () -> Unit = {
        val targetBottomInset = if (expandedAll) imeBottom else if (lockedHeight != null) 0.dp else imeBottom
        val animatedBottomInset by animateDpAsState(
            targetValue = targetBottomInset,
            animationSpec = tween(280),
            label = "todoEditorBottomInset",
        )
        // 首次快速新建直接跟随输入法 inset，避免 280ms 补间被 16ms 刷新的键盘高度重设目标；
        // 但点工具栏隐藏输入法时会同时锁定高度并补间高度，此时底部 inset 必须同步补间，
        // 否则底边瞬间落下、高度还在慢慢变，会跳闪。普通编辑页始终使用补间。
        val bottomInset = if (!quickAddMode || quickAddUseAnimatedInset) {
            animatedBottomInset
        } else {
            targetBottomInset
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomInset)
                .alpha(if (quickAddContentVisible) 1f else 0f),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val maxExpandedHeight = (maxHeight - statusBarTop - 16.dp).let {
                if (it < 200.dp) 200.dp else it
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { },
                    )
                    .pointerInput(expandedAll) {
                        if (expandedAll) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                var lastY = down.position.y
                                var pulled = 0f
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if (editorScrollState.value > 0) {
                                        pulled = 0f
                                    } else {
                                        val deltaY = change.position.y - lastY
                                        if (deltaY > 0f) pulled += deltaY else pulled = 0f
                                        if (pulled >= collapseThresholdPx) {
                                            expandedAll = false
                                            break
                                        }
                                    }
                                    lastY = change.position.y
                                }
                            }
                        } else {
                            // 收起状态下向上拖动编辑面板，等价于点击「展开」。
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                var lastY = down.position.y
                                var pulledUp = 0f
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val deltaY = change.position.y - lastY
                                    if (deltaY < 0f) pulledUp += -deltaY else pulledUp = 0f
                                    if (pulledUp >= collapseThresholdPx) {
                                        expandedAll = true
                                        break
                                    }
                                    lastY = change.position.y
                                }
                            }
                        }
                    }
                    .then(
                        when {
                            expandedAll -> Modifier.heightIn(max = maxExpandedHeight)
                            lockedHeight != null -> Modifier.height(animatedLockHeight ?: lockedHeight!!)
                            else -> Modifier
                        },
                    )
                    .onGloballyPositioned { coordinates ->
                        measuredHeight = with(density) { coordinates.size.height.toDp() }
                    }
                    .animateContentSize(animationSpec = tween(durationMillis = 280))
                    .background(
                        MiuixTheme.colorScheme.surface,
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    ),
            ) {
        if (current == null) return@Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(collapseNestedScroll)
                .verticalScroll(editorScrollState)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (current.title.isBlank()) stringResource(R.string.todo_new) else stringResource(R.string.todo_edit),
                    style = MiuixTheme.textStyles.title3,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
                if (quickAddMode || current.title.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDelete,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        SymbolsIcon(
                            name = "Delete",
                            contentDescription = stringResource(
                                if (quickAddMode) R.string.todo_quick_delete else R.string.todo_remove,
                            ),
                            modifier = Modifier.size(20.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (quickAddMode) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clickable(onClick = onOpenHistory),
                        contentAlignment = Alignment.Center,
                    ) {
                        SymbolsIcon("History", contentDescription = stringResource(R.string.todo_quick_history))
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable { expandedAll = !expandedAll }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SymbolsIcon(
                        name = if (expandedAll) "ExpandMore" else "ExpandLess",
                        contentDescription = stringResource(
                            if (expandedAll) R.string.todo_mode_compact else R.string.todo_mode_expand_all,
                        ),
                        modifier = Modifier.size(18.dp),
                        tint = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(if (expandedAll) R.string.todo_collapse else R.string.todo_expand),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            TodoInputCard(
                current = current,
                draftText = draftText,
                onDraftTextChange = onDraftTextChange,
                focusRequester = focusRequester,
                enabled = inputEnabled,
                onFocusGained = {
                    if (activeSections.isNotEmpty() || showDateTimePicker || showSlotEditor) {
                        activeSections = emptySet()
                        if (showDateTimePicker) onDismissDateTimePicker()
                        if (showSlotEditor) onDismissSlotEditor()
                        restoreInput()
                    }
                },
                showSubtasks = showSubtasks,
                subtaskInput = subtaskInput,
                onSubtaskInputChange = onSubtaskInputChange,
                onAddSubtask = onAddSubtask,
                onToggleSubtask = onToggleSubtask,
                onRemoveSubtask = onRemoveSubtask,
                onRemoveImage = onRemoveImage,
                onViewImage = { viewerImagePath = it },
                onRemoveAudio = onRemoveAudio,
            )
            if (!expandedAll && (current.tagIds.isNotEmpty() || current.remindAtEpochMs != null || showSplitSuggestion)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    current.tagIds.forEach { tagId ->
                        val tag = tags.firstOrNull { it.id == tagId } ?: return@forEach
                        TodoEditorTagChip(
                            name = tag.name,
                            onRemove = {
                                onDraftChange(current.copy(tagIds = current.tagIds - tagId))
                            },
                        )
                    }
                    TodoReminderChip(
                        current = current,
                        onClear = {
                            onDraftChange(current.copy(remindAtEpochMs = null, repeat = TodoRepeat.NONE))
                        },
                    )
                    if (showSplitSuggestion) {
                        TodoSplitSuggestionChip(
                            count = splitLines.size,
                            onClick = {
                                val newSteps = splitLines.map { TodoSubtask(TodoStore.newId(), it) }
                                onDraftTextChange("")
                                onDraftChange(current.copy(title = "", notes = "", subtasks = current.subtasks + newSteps))
                                activeSections = setOf(TodoEditorSection.SUBTASKS)
                                toolbarInteraction()
                            },
                            onDismiss = { splitSuggestionDismissed = true },
                        )
                    }
                }
            }
            if (!expandedAll) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                    ToolbarIcon(
                        selected = false,
                        icon = "Image",
                        label = stringResource(R.string.todo_image_add),
                        onClick = {
                            toolbarInteraction()
                            onPickImage()
                        },
                    )
                    ToolbarIcon(
                        selected = voiceRecording,
                        icon = if (voiceRecording) "VoiceStop" else "Voice",
                        label = stringResource(
                            if (voiceRecording) R.string.todo_voice_stop else R.string.todo_voice_start,
                        ),
                        onClick = {
                            toolbarInteraction()
                            onVoiceClick?.invoke()
                        },
                    )
                    ToolbarIcon(
                        selected = highlightedSections(TodoEditorSection.TAGS),
                        icon = "Label",
                        label = stringResource(R.string.todo_add_tag),
                        onClick = { togglePrimary(TodoEditorSection.TAGS) },
                    )
                    ToolbarIcon(
                        selected = highlightedSections(TodoEditorSection.REMINDER),
                        icon = "Notifications",
                        label = stringResource(R.string.todo_reminder),
                        onClick = { togglePrimary(TodoEditorSection.REMINDER) },
                    )
                    ToolbarIcon(
                        selected = highlightedSections(TodoEditorSection.PRIORITY),
                        icon = "ViewAgenda",
                        label = stringResource(R.string.todo_priority),
                        onClick = { togglePrimary(TodoEditorSection.PRIORITY) },
                    )
                    ToolbarIcon(
                        selected = highlightedSections(TodoEditorSection.SUBTASKS),
                        icon = "Checklist",
                        label = stringResource(R.string.todo_subtasks_section),
                        onClick = {
                            val wasSelected = TodoEditorSection.SUBTASKS in activeSections
                            val next = if (wasSelected) {
                                activeSections - TodoEditorSection.SUBTASKS
                            } else {
                                activeSections + TodoEditorSection.SUBTASKS
                            }
                            activeSections = next
                            if (wasSelected && next.isEmpty()) restoreInput() else toolbarInteraction()
                        },
                    )
                    TodoPinToggle(
                        pinned = current.pinned,
                        onClick = { onDraftChange(current.copy(pinned = !current.pinned)) },
                    )
                    if (current.audioPaths.isNotEmpty()) {
                        Spacer(Modifier.width(3.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !aiAudioRecognizing) { recognizeAudioForTodo() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (aiAudioRecognizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.RecordVoiceOver,
                                    contentDescription = stringResource(R.string.todo_ai_audio_filled),
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                    if (current.imagePaths.isNotEmpty() || draftText.isNotBlank()) {
                        val recognizeImage = current.imagePaths.isNotEmpty()
                        val recognizing = if (recognizeImage) aiRecognizing else aiTextRecognizing
                        Spacer(Modifier.width(3.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = !recognizing) {
                                    if (recognizeImage) recognizeImageForTodo()
                                    else recognizeTextForTodo()
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (recognizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = stringResource(
                                        if (recognizeImage) R.string.todo_ai_image_filled
                                        else R.string.todo_ai_text_action,
                                    ),
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.todo_ai_text_action),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                    }
                    Spacer(Modifier.width(4.dp))
                    TodoSaveButton(onClick = onSave, modifier = Modifier.padding(end = 8.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.12f)),
                )
                if (showDateTimePicker) {
                    TodoDateTimePickerSheet(
                        show = true,
                        inline = true,
                        initialEpochMs = current.remindAtEpochMs,
                        onDismiss = onDismissDateTimePicker,
                        onConfirm = onConfirmTime,
                    )
                } else if (showSlotEditor) {
                    TodoSlotEditorSheet(
                        show = true,
                        inline = true,
                        existing = slots,
                        onDismiss = onDismissSlotEditor,
                        onSave = onSaveSlot,
                    )
                } else {
                    if (TodoEditorSection.TAGS in activeSections) {
                        TodoTagsSection(current, tags, onDraftChange, onNewTag)
                    }
                    if (TodoEditorSection.REMINDER in activeSections) {
                        TodoReminderSection(
                        current,
                        onDraftChange,
                        onCustomTime = {
                            toolbarInteraction()
                            onCustomTime()
                        },
                        onAddSlot = {
                            toolbarInteraction()
                            onAddSlot()
                        },
                        slots = slots,
                    )
                    }
                    if (TodoEditorSection.PRIORITY in activeSections) {
                        TodoPrioritySection(current, onDraftChange)
                    }
                }
            } else {
                if (showDateTimePicker) {
                    TodoDateTimePickerSheet(
                        show = true,
                        inline = true,
                        initialEpochMs = current.remindAtEpochMs,
                        onDismiss = onDismissDateTimePicker,
                        onConfirm = onConfirmTime,
                    )
                } else if (showSlotEditor) {
                    TodoSlotEditorSheet(
                        show = true,
                        inline = true,
                        existing = slots,
                        onDismiss = onDismissSlotEditor,
                        onSave = onSaveSlot,
                    )
                } else {
                    TodoTagsSection(current, tags, onDraftChange, onNewTag)
                    TodoReminderSection(
                        current,
                        onDraftChange,
                        onCustomTime = {
                            toolbarInteraction()
                            onCustomTime()
                        },
                        onAddSlot = {
                            toolbarInteraction()
                            onAddSlot()
                        },
                        slots = slots,
                    )
                    TodoPrioritySection(current, onDraftChange)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Spacer(Modifier.weight(1f))
                        TodoPinToggle(
                            pinned = current.pinned,
                            onClick = { onDraftChange(current.copy(pinned = !current.pinned)) },
                        )
                        Spacer(Modifier.width(4.dp))
                        TodoSaveButton(onClick = onSave, modifier = Modifier.padding(end = 8.dp))
                    }
                }
            }
            if (expandedAll || activeSections.isNotEmpty() || showDateTimePicker || showSlotEditor) {
                Spacer(Modifier.height(8.dp))
            }
        }
            }
        }
    }
    TodoImagePreviewDialog(viewerImagePath, onDismiss = { viewerImagePath = null })
    if (useInlineHost) {
        Box(Modifier.fillMaxSize()) { editorContent() }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) { editorContent() }
    }
}

@Composable
private fun TodoViewTabs(
    view: TodoView,
    onViewChange: (TodoView) -> Unit,
    widthPercent: Float = 92f,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        TodoView.LIST to R.string.todo_view_list,
        TodoView.TIMELINE to R.string.todo_view_timeline,
        TodoView.CALENDAR to R.string.todo_view_calendar,
        TodoView.QUADRANT to R.string.todo_view_quadrant,
    )
    val panelWidth = LocalConfiguration.current.screenWidthDp.dp * (widthPercent / 100f)
    val tabsWidth = (panelWidth - 24.dp).coerceAtLeast(1.dp)
    Row(
        modifier = modifier.width(tabsWidth),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, titleRes) ->
            val selected = view == value
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.surfaceContainer,
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.55f)
                        else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onViewChange(value) }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (selected) MiuixTheme.colorScheme.onPrimary
                    else MiuixTheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TodoSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    showAdd: Boolean,
    onAdd: () -> Unit,
    onFilterClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showAdd) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                SymbolsIcon(
                    name = "Add",
                    contentDescription = stringResource(R.string.todo_new),
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            MiuixLabeledTextField(
                value = query,
                onValueChange = onQueryChange,
                label = stringResource(R.string.todo_search_hint),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable(onClick = onFilterClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        SymbolsIcon(
                            name = "FilterList",
                            contentDescription = stringResource(R.string.todo_filter),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun TodoViewSwitcher(
    view: TodoView,
    onViewChange: (TodoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewLabel = when (view) {
        TodoView.LIST -> stringResource(R.string.todo_view_list)
        TodoView.TIMELINE -> stringResource(R.string.todo_view_timeline)
        TodoView.CALENDAR -> stringResource(R.string.todo_view_calendar)
        TodoView.QUADRANT -> stringResource(R.string.todo_view_quadrant)
    }
    val viewOptions = listOf(
        TodoView.LIST to R.string.todo_view_list,
        TodoView.TIMELINE to R.string.todo_view_timeline,
        TodoView.CALENDAR to R.string.todo_view_calendar,
        TodoView.QUADRANT to R.string.todo_view_quadrant,
    )
    MiuixGlassDropdownMenu(
        entry = DropdownEntry(
            items = viewOptions.map { (value, titleRes) ->
                DropdownItem(
                    text = stringResource(titleRes),
                    selected = view == value,
                    onClick = { onViewChange(value) },
                )
            },
        ),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = viewLabel,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(3.dp))
            MiuixSymbolIcon(
                icon = MiuixIcons.Symbol.More.at(305f),
                contentDescription = viewLabel,
                tint = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun TodoPinToggle(pinned: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (pinned) MiuixTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SymbolsIcon(
            name = "PushPin",
            contentDescription = stringResource(R.string.todo_pin),
            modifier = Modifier.size(18.dp),
            tint = if (pinned) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
        )
    }
}

@Composable
private fun TodoSaveButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MiuixTheme.colorScheme.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolsIcon(
            name = "ArrowForward",
            contentDescription = stringResource(R.string.todo_send),
            modifier = Modifier.size(16.dp),
            tint = MiuixTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.todo_send),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun ToolbarIcon(selected: Boolean, icon: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(
                if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
        if (icon == "Label") {
            Icon(
                imageVector = Icons.Outlined.LocalOffer,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
        } else if (icon == "Voice") {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
        } else if (icon == "VoiceStop") {
            Icon(
                imageVector = Icons.Outlined.Stop,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
        } else {
            SymbolsIcon(name = icon, contentDescription = label, tint = tint)
        }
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
    SectionLabel(stringResource(R.string.todo_section_tags))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tags.forEach { tag ->
            FilterChip(
                selected = tag.id in current.tagIds,
                onClick = {
                    val ids = if (tag.id in current.tagIds) current.tagIds - tag.id else current.tagIds + tag.id
                    onDraftChange(current.copy(tagIds = ids))
                },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.LocalOffer,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(tag.name)
                    }
                },
            )
        }
        FilterChip(
            selected = false,
            onClick = onNewTag,
            label = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SymbolsIcon("Add", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.todo_new_tag))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodoReminderSection(
    current: TodoItem,
    onDraftChange: (TodoItem?) -> Unit,
    onCustomTime: () -> Unit,
    onAddSlot: () -> Unit,
    slots: List<TodoTimeSlot>,
) {
    SectionLabel(stringResource(R.string.todo_reminder))
    val now = System.currentTimeMillis()
    // 固定档位里已经有「15 分钟后 / 1 小时后 / 今天 17:00 / 明天 07:00」，
    // 旧默认档位或用户早先保存的同值档位不再重复展示。
    val visibleSlots = slots
        .distinctBy { listOf(it.kind, it.minutes, it.dayOffset, it.hour, it.minute).joinToString(":") }
        .filterNot { slot ->
            when (slot.kind) {
                TodoSlotKind.RELATIVE -> slot.minutes == 15 || slot.minutes == 60
                TodoSlotKind.ABSOLUTE ->
                    (slot.dayOffset == 0 && slot.hour == 17 && slot.minute == 0) ||
                        (slot.dayOffset == 1 && slot.hour == 7 && slot.minute == 0)
            }
        }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val today17 = todayAt(17, 0)
        listOf(
            now + 15 * 60_000L to stringResource(R.string.todo_reminder_15m),
            now + 60 * 60_000L to stringResource(R.string.todo_reminder_1h),
            today17 to stringResource(R.string.todo_reminder_today_17),
            tomorrowAt(7, 0) to stringResource(R.string.todo_reminder_tomorrow_7),
        ).forEach { (at, rawLabel) ->
            val past = at <= now
            FilterChip(
                selected = current.remindAtEpochMs == at,
                onClick = { if (!past) onDraftChange(current.copy(remindAtEpochMs = at)) },
                enabled = !past,
                label = { Text(if (past) stringResource(R.string.todo_reminder_past, rawLabel) else rawLabel) },
            )
        }
        visibleSlots.forEach { slot ->
            FilterChip(
                selected = false,
                onClick = {
                    val target = slotEpochMs(slot)
                    if (target > System.currentTimeMillis()) {
                        onDraftChange(current.copy(remindAtEpochMs = target))
                    }
                },
                label = { Text(slotLabel(slot)) },
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReminderActionTile(
            icon = "Schedule",
            label = stringResource(R.string.todo_custom_time),
            onClick = onCustomTime,
            modifier = Modifier.weight(1f),
        )
        ReminderActionTile(
            icon = "Add",
            label = stringResource(R.string.todo_add_slot),
            onClick = onAddSlot,
            modifier = Modifier.weight(1f),
        )
    }
    if (current.remindAtEpochMs != null || current.repeat != TodoRepeat.NONE) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = stringResource(R.string.todo_reminder_clear),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        onDraftChange(current.copy(remindAtEpochMs = null, repeat = TodoRepeat.NONE))
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
    }
    SectionLabel(stringResource(R.string.todo_repeat))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(
            TodoRepeat.NONE to stringResource(R.string.todo_repeat_none),
            TodoRepeat.DAILY to stringResource(R.string.todo_repeat_daily),
            TodoRepeat.WEEKDAYS to stringResource(R.string.todo_repeat_weekdays),
            TodoRepeat.WEEKLY to stringResource(R.string.todo_repeat_weekly),
            TodoRepeat.MONTHLY to stringResource(R.string.todo_repeat_monthly),
            TodoRepeat.EVERY_3_DAYS to stringResource(R.string.todo_repeat_3days),
        ).forEach { (repeat, label) ->
            FilterChip(
                selected = current.repeat == repeat,
                onClick = { onDraftChange(current.copy(repeat = repeat)) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun ReminderActionTile(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SymbolsIcon(name = icon, modifier = Modifier.size(16.dp), tint = MiuixTheme.colorScheme.primary)
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun TodoEditorTagChip(name: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(50))
            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.LocalOffer,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(text = name, style = MiuixTheme.textStyles.footnote2)
        Text(
            text = "×",
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
            modifier = Modifier
                .clickable(onClick = onRemove)
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun TodoSplitSuggestionChip(
    count: Int,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(
                1.dp,
                MiuixTheme.colorScheme.primary.copy(alpha = 0.55f),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolsIcon(
            name = "Checklist",
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MiuixTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = stringResource(R.string.todo_split_into_subtasks, count),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.primary,
        )
        Text(
            text = "×",
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
            modifier = Modifier
                .clickable(onClick = onDismiss)
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun TodoReminderChip(current: TodoItem, onClear: () -> Unit) {
    val remind = current.remindAtEpochMs ?: return
    val repeat = repeatLabel(current.repeat)
    Row(
        modifier = Modifier
            .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(50))
            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolsIcon("Notifications", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = reminderText(remind) + if (current.repeat != TodoRepeat.NONE) " · $repeat" else "",
            style = MiuixTheme.textStyles.footnote2,
        )
        Text(
            text = "×",
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
            modifier = Modifier
                .clickable(onClick = onClear)
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun TodoInputCard(
    current: TodoItem,
    draftText: String,
    onDraftTextChange: (String) -> Unit,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    onFocusGained: (() -> Unit)? = null,
    showSubtasks: Boolean,
    subtaskInput: String,
    onSubtaskInputChange: (String) -> Unit,
    onAddSubtask: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onRemoveSubtask: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onViewImage: (String) -> Unit = {},
    onRemoveAudio: (String) -> Unit = {},
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        insidePadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        outerHorizontalPadding = 0.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicTextField(
                value = draftText,
                onValueChange = onDraftTextChange,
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
                decorationBox = { innerTextField ->
                    Box {
                        if (draftText.isBlank()) {
                            Text(
                                text = stringResource(R.string.todo_placeholder),
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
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
            if (showSubtasks) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .height(1.dp)
                        .background(MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.15f)),
                )
                Text(
                    text = stringResource(R.string.todo_subtasks_section),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
                current.subtasks.forEach { step ->
                    CompactSubtaskRow(step = step, onToggle = { onToggleSubtask(step.id) }, onRemove = { onRemoveSubtask(step.id) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(onClick = onAddSubtask),
                        contentAlignment = Alignment.Center,
                    ) {
                        SymbolsIcon("Add", contentDescription = stringResource(R.string.todo_add), modifier = Modifier.size(17.dp))
                    }
                    BasicTextField(
                        value = subtaskInput,
                        onValueChange = onSubtaskInputChange,
                        singleLine = true,
                        textStyle = MiuixTheme.textStyles.footnote2.copy(color = MiuixTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onAddSubtask() }),
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            Box {
                                if (subtaskInput.isBlank()) {
                                    Text(
                                        text = stringResource(R.string.todo_add_subtask),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSubtaskRow(step: TodoSubtask, onToggle: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(
                    if (step.done) MiuixTheme.colorScheme.primary else Color.Transparent,
                )
                .border(
                    width = 1.dp,
                    color = if (step.done) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.6f),
                    shape = CircleShape,
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (step.done) {
                SymbolsIcon(
                    name = "Check",
                    tint = MiuixTheme.colorScheme.surface,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Text(
            text = step.title,
            style = MiuixTheme.textStyles.footnote2,
            color = if (step.done) MiuixTheme.colorScheme.onSurfaceSecondary else MiuixTheme.colorScheme.onSurface,
            textDecoration = if (step.done) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            SymbolsIcon(
                "Delete",
                contentDescription = stringResource(R.string.todo_remove),
                modifier = Modifier.size(15.dp),
                tint = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
        }
    }
}

@Composable
private fun TodoPrioritySection(current: TodoItem, onDraftChange: (TodoItem?) -> Unit) {
    SectionLabel(stringResource(R.string.todo_priority))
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
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            width = if (selected) 1.5.dp else 0.5.dp,
                            color = if (selected) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onDraftChange(current.copy(priority = priority)) }
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(priorityColor(priority), RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(labels.first, style = MiuixTheme.textStyles.body2)
                    }
                    Text(
                        text = labels.second,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodoManageSheet(
    show: Boolean,
    view: TodoView,
    sort: TodoSort,
    filter: TodoFilter,
    completedCount: Int,
    onDismiss: () -> Unit,
    onViewChange: (TodoView) -> Unit,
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
            SectionLabel(stringResource(R.string.todo_display_view))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    TodoView.LIST to stringResource(R.string.todo_view_list),
                    TodoView.TIMELINE to stringResource(R.string.todo_view_timeline),
                    TodoView.CALENDAR to stringResource(R.string.todo_view_calendar),
                    TodoView.QUADRANT to stringResource(R.string.todo_view_quadrant),
                ).forEach { (value, label) ->
                    FilterChip(value == view, { onViewChange(value) }, label = { Text(label) })
                }
            }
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
                    FilterChip(value == sort, { onSortChange(value) }, label = { Text(label) })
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
                    FilterChip(value == filter, { onFilterChange(value) }, label = { Text(label) })
                }
            }
            SectionLabel(stringResource(R.string.todo_data_manage))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(false, onCleanOldCompleted, label = { Text(stringResource(R.string.todo_clean_old)) })
                FilterChip(false, onClearCompleted, label = { Text(stringResource(R.string.todo_clear_completed, completedCount)) })
                FilterChip(false, onExportJson, label = { Text(stringResource(R.string.todo_export_json)) })
                FilterChip(false, onExportMarkdown, label = { Text(stringResource(R.string.todo_export_markdown)) })
                FilterChip(false, onImportJson, label = { Text(stringResource(R.string.todo_import_json)) })
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.onSurfaceSecondary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun TodoImageThumb(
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
                SymbolsIcon(
                    name = "Delete",
                    contentDescription = stringResource(R.string.todo_image_remove),
                    modifier = Modifier.size(15.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun TodoImagePreviewDialog(path: String?, onDismiss: () -> Unit) {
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

private data class CalendarPageState(
    val weekMode: Boolean,
    val month: YearMonth,
    val weekStart: LocalDate,
) {
    val sortKey: Long
        get() = if (weekMode) weekStart.toEpochDay() else month.atDay(1).toEpochDay()
}

private val LUNAR_MONTH_NAMES = listOf(
    "正月", "二月", "三月", "四月", "五月", "六月",
    "七月", "八月", "九月", "十月", "冬月", "腊月",
)
private val LUNAR_DAY_NAMES = listOf(
    "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
    "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
    "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
)

private fun lunarLabel(date: LocalDate): String = runCatching {
    val chinese = android.icu.util.ChineseCalendar().apply {
        timeZone = android.icu.util.TimeZone.getDefault()
        timeInMillis = java.util.Calendar.getInstance().apply {
            set(date.year, date.monthValue - 1, date.dayOfMonth, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val lunarMonth = chinese.get(android.icu.util.ChineseCalendar.MONTH)
    val lunarDay = chinese.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH)
    val leap = chinese.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) == 1
    if (lunarDay == 1) {
        (if (leap) "闰" else "") + LUNAR_MONTH_NAMES.getOrElse(lunarMonth) { "${lunarMonth + 1}月" }
    } else {
        LUNAR_DAY_NAMES.getOrElse(lunarDay - 1) { "$lunarDay" }
    }
}.getOrDefault("")

@Composable
private fun TodoCalendarView(
    month: YearMonth,
    selectedDate: LocalDate?,
    items: List<TodoItem>,
    showLunar: Boolean,
    onShowLunarChange: (Boolean) -> Unit,
    weekMode: Boolean,
    onWeekModeChange: (Boolean) -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
    onItemClick: (TodoItem) -> Unit,
    onToggle: (TodoItem, Boolean) -> Unit,
    onRemindChange: (TodoItem, Long) -> Unit,
    onSubtaskToggle: (TodoItem, String) -> Unit,
) {
    val anchor = selectedDate ?: LocalDate.now()
    val weekStart = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekEnd = weekStart.plusDays(6)
    val itemsByDate = remember(items) {
        items.groupBy { item -> item.remindAtEpochMs?.let(::dayOf) }
    }
    val modeIconRotation by animateFloatAsState(
        targetValue = if (weekMode) 180f else 0f,
        animationSpec = tween(220),
        label = "calendarModeIcon",
    )
    val changeMonth: (Long) -> Unit = { delta ->
        val newMonth = month.plusMonths(delta)
        onMonthChange(newMonth)
        val day = (selectedDate ?: LocalDate.now()).dayOfMonth.coerceAtMost(newMonth.lengthOfMonth())
        onSelectDate(newMonth.atDay(day))
    }
    val goPrev = {
        if (weekMode) onSelectDate(weekStart.minusWeeks(1))
        else changeMonth(-1L)
    }
    val goNext = {
        if (weekMode) onSelectDate(weekStart.plusWeeks(1))
        else changeMonth(1L)
    }
    var dragAmount by remember { mutableStateOf(0f) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onShowLunarChange(!showLunar) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SymbolsIcon(
                        name = if (showLunar) "Visibility" else "VisibilityOff",
                        contentDescription = stringResource(
                            if (showLunar) R.string.todo_calendar_hide_lunar
                            else R.string.todo_calendar_show_lunar,
                        ),
                        modifier = Modifier.size(18.dp),
                        tint = if (showLunar) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                    Text(
                        text = stringResource(R.string.todo_calendar_lunar_label),
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (showLunar) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val today = LocalDate.now()
                    if (selectedDate != null && selectedDate != today) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.18f))
                                .clickable {
                                    onMonthChange(YearMonth.from(today))
                                    onSelectDate(today)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.todo_today_short),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .clickable { onWeekModeChange(!weekMode) }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(if (weekMode) R.string.todo_calendar_month else R.string.todo_calendar_week),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(3.dp))
                        SymbolsIcon(
                            name = "ExpandMore",
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(modeIconRotation),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CalendarNavButton(icon = "KeyboardArrowLeft", onClick = { goPrev() })
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (weekMode) {
                        "${weekStart.monthValue}/${weekStart.dayOfMonth} - ${weekEnd.monthValue}/${weekEnd.dayOfMonth}"
                    } else {
                        stringResource(R.string.todo_year_month_long, month.year, month.monthValue)
                    },
                    style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                CalendarNavButton(icon = "KeyboardArrowRight", onClick = { goNext() })
            }
        }
        val weekdayLabels = listOf(
            R.string.todo_weekday_mon,
            R.string.todo_weekday_tue,
            R.string.todo_weekday_wed,
            R.string.todo_weekday_thu,
            R.string.todo_weekday_fri,
            R.string.todo_weekday_sat,
            R.string.todo_weekday_sun,
        ).map { stringResource(it) }
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayLabels.forEach { label ->
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(weekMode, month, selectedDate) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAmount = 0f },
                        onHorizontalDrag = { _, amount -> dragAmount += amount },
                        onDragEnd = {
                            if (dragAmount > 60f) goPrev() else if (dragAmount < -60f) goNext()
                            dragAmount = 0f
                        },
                        onDragCancel = { dragAmount = 0f },
                    )
                },
        ) {
            val page = CalendarPageState(weekMode = weekMode, month = month, weekStart = weekStart)
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState.sortKey >= initialState.sortKey
                    (slideInHorizontally(animationSpec = tween(220)) {
                        if (forward) it else -it
                    } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(180)) {
                            if (forward) -it else it
                        } + fadeOut(tween(160)))
                },
                label = "calendarPage",
            ) { currentPage ->
                Column {
                    if (currentPage.weekMode) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            repeat(7) { index ->
                                val date = currentPage.weekStart.plusDays(index.toLong())
                                CalendarDayCell(
                                    date = date,
                                    selected = selectedDate == date,
                                    isToday = date == LocalDate.now(),
                                    dots = itemsByDate[date].orEmpty().map { priorityColor(it.priority) },
                                    lunarText = if (showLunar) lunarLabel(date) else null,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectDate(date) },
                                )
                            }
                        }
                    } else {
                        val firstOfMonth = currentPage.month.atDay(1)
                        val days = currentPage.month.lengthOfMonth()
                        val firstOffset = firstOfMonth.dayOfWeek.value - 1
                        val totalCells = ((firstOffset + days + 6) / 7) * 7
                        val gridStart = firstOfMonth.minusDays(firstOffset.toLong())
                        var cell = 0
                        while (cell < totalCells) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                repeat(7) {
                                    val date = gridStart.plusDays(cell.toLong())
                                    val inMonth = YearMonth.from(date) == currentPage.month
                                    CalendarDayCell(
                                        date = date,
                                        selected = selectedDate == date,
                                        isToday = date == LocalDate.now(),
                                        dots = itemsByDate[date].orEmpty().map { priorityColor(it.priority) },
                                        lunarText = if (showLunar) lunarLabel(date) else null,
                                        dimmed = !inMonth,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (!inMonth) onMonthChange(YearMonth.from(date))
                                            onSelectDate(date)
                                        },
                                    )
                                    cell++
                                }
                            }
                        }
                    }
                }
            }
        }
        val today = LocalDate.now()
        val selected = selectedDate
        if (selected != null) {
            val dayItems = itemsByDate[selected].orEmpty()
            val weekday = weekdayLabels[(selected.dayOfWeek.value - 1).coerceIn(0, 6)]
            val dayHeader = stringResource(
                R.string.todo_calendar_day_header,
                selected.monthValue,
                selected.dayOfMonth,
                weekday,
                dayItems.size,
            )
            val relative = when (selected) {
                today -> stringResource(R.string.todo_calendar_today_prefix)
                today.minusDays(1) -> stringResource(R.string.todo_calendar_yesterday_prefix)
                today.plusDays(1) -> stringResource(R.string.todo_calendar_tomorrow_prefix)
                else -> null
            }
            Text(
                text = if (relative != null) "$relative · $dayHeader" else dayHeader,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            if (dayItems.isNotEmpty()) {
                dayItems.forEach { item ->
                    TodoRow(
                        item = item,
                        tagNames = emptyList(),
                        onToggle = { checked -> onToggle(item, checked) },
                        onClick = { onItemClick(item) },
                        onRemindChange = { target -> onRemindChange(item, target) },
                        onSubtaskToggle = { subtaskId -> onSubtaskToggle(item, subtaskId) },
                        calendarCard = true,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        SymbolsIcon(
                            "Checklist",
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.todo_calendar_empty),
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.todo_calendar_empty_hint),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarNavButton(icon: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SymbolsIcon(name = icon, modifier = Modifier.size(20.dp), tint = MiuixTheme.colorScheme.onSurfaceSecondary)
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    dots: List<Color>,
    lunarText: String? = null,
    dimmed: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(if (lunarText != null) 66.dp else 56.dp)
            .padding(3.dp)
            .background(
                if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent,
                CircleShape,
            )
            .border(
                width = if (isToday) 1.5.dp else 0.dp,
                color = if (isToday) MiuixTheme.colorScheme.primary else Color.Transparent,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MiuixTheme.textStyles.body2,
                color = if (dimmed) {
                    MiuixTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                } else {
                    MiuixTheme.colorScheme.onSurface
                },
            )
            if (!lunarText.isNullOrBlank()) {
                Text(
                    text = lunarText,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary.copy(
                        alpha = if (dimmed) 0.28f else 0.85f,
                    ),
                    fontSize = 9.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            if (dots.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    dots.take(6).forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(
                                    color.copy(alpha = if (dimmed) 0.35f else 1f),
                                    CircleShape,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoQuadrantView(
    items: List<TodoItem>,
    filter: TodoPriority?,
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
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val rows = if (vertical) priorities.chunked(1) else priorities.chunked(2)
        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (vertical) Modifier else Modifier.weight(1f),
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { priority ->
                    val list = items.filter { it.priority == priority }
                    Column(
                        modifier = (if (vertical) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier.weight(1f).fillMaxHeight()
                        })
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
                                color = priorityColor(priority).copy(alpha = 0.45f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .padding(8.dp),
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
                            MiuixTopBarIconButton(onClick = { onAdd(priority) }) {
                                SymbolsIcon("Add", contentDescription = stringResource(R.string.todo_new))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .height(1.dp)
                                .background(priorityColor(priority).copy(alpha = 0.25f)),
                        )
                        if (vertical) {
                            if (list.isEmpty()) {
                                Text(
                                    text = subtitles[priority].orEmpty(),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    list.forEach { item ->
                                        QuadrantTodoRow(
                                            item = item,
                                            onClick = { onClick(item) },
                                            onToggle = { checked -> onToggle(item, checked) },
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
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
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(top = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        list.forEach { item ->
                                            QuadrantTodoRow(
                                                item = item,
                                                onClick = { onClick(item) },
                                                onToggle = { checked -> onToggle(item, checked) },
                                            )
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
}

@Composable
private fun QuadrantTodoRow(
    item: TodoItem,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
                SymbolsIcon(
                    name = "Check",
                    tint = MiuixTheme.colorScheme.surface,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.width(7.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick),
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

private fun todayAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun tomorrowAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
private fun repeatLabel(repeat: TodoRepeat): String = when (repeat) {
    TodoRepeat.NONE -> stringResource(R.string.todo_repeat_none)
    TodoRepeat.DAILY -> stringResource(R.string.todo_repeat_daily)
    TodoRepeat.WEEKDAYS -> stringResource(R.string.todo_repeat_weekdays)
    TodoRepeat.WEEKLY -> stringResource(R.string.todo_repeat_weekly)
    TodoRepeat.MONTHLY -> stringResource(R.string.todo_repeat_monthly)
    TodoRepeat.EVERY_3_DAYS -> stringResource(R.string.todo_repeat_3days)
}

@Composable
private fun slotLabel(slot: TodoTimeSlot): String {
    if (slot.kind == com.slideindex.app.todo.TodoSlotKind.RELATIVE) {
        return when (slot.minutes) {
            15 -> stringResource(R.string.todo_reminder_15m)
            30 -> stringResource(R.string.todo_slot_30m)
            60 -> stringResource(R.string.todo_reminder_1h)
            120 -> stringResource(R.string.todo_slot_2h)
            180 -> stringResource(R.string.todo_slot_3h)
            360 -> stringResource(R.string.todo_slot_6h)
            720 -> stringResource(R.string.todo_slot_12h)
            else -> "${slot.minutes} ${stringResource(R.string.todo_minute_unit)}"
        }
    }
    val time = "%02d:%02d".format(slot.hour, slot.minute)
    return when (slot.dayOffset) {
        0 -> stringResource(R.string.todo_today_time, time)
        1 -> stringResource(R.string.todo_tomorrow_time, time)
        else -> "${slot.dayOffset + 1} ${stringResource(R.string.todo_minute_unit)}"
    }
}

@Composable
private fun reminderText(epochMs: Long): String {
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

private fun formatReminder(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))

private data class TodoPriorityColorScheme(
    val enabled: Boolean,
    val colors: Map<TodoPriority, Color>,
) {
    fun colorFor(priority: TodoPriority): Color =
        colors[priority] ?: defaultPriorityColor(priority)

    fun backgroundFor(priority: TodoPriority, surface: Color): Color =
        if (enabled) lerp(surface, colorFor(priority), 0.20f) else surface
}

private val LocalTodoPriorityColors =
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
private fun priorityColor(priority: TodoPriority): Color {
    val scheme = LocalTodoPriorityColors.current
    return if (scheme.enabled) scheme.colorFor(priority) else defaultPriorityColor(priority)
}
