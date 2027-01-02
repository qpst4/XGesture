package com.slideindex.app.ui.todo

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import top.yukonga.miuix.kmp.utils.springAnimateToPage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.slideindex.app.ui.miuix.MiuixTabRowWithContour
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.todo.TodoSlotKind
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.todo.TodoTimeSlot
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TodoWheel(value: Int, range: IntRange, modifier: Modifier, onChange: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    NumberPicker(
        value = value, range = range, onValueChange = {
            if (value != it) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onChange(it)
        },
        label = { it.toString().padStart(2, '0') },
        modifier = modifier,
        textStyle = MiuixTheme.textStyles.title3,
        itemHeight = 40.dp,
        visibleItemCount = 5,
    )
}

@Composable
private fun DayShortcuts(date: LocalDate, today: LocalDate, select: (LocalDate) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(R.string.todo_picker_today, R.string.todo_picker_tomorrow, R.string.todo_picker_day_after)
            .forEachIndexed { offset, id ->
                val target = today.plusDays(offset.toLong())
                TodoChip(date == target, { select(target) }, { Text(stringResource(id)) })
            }
    }
}

@Composable
fun TodoDateTimePickerSheet(
    show: Boolean,
    initialEpochMs: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val now = System.currentTimeMillis()
    val start = remember(show, initialEpochMs) {
        if (initialEpochMs != null && initialEpochMs > now) initialEpochMs else now + 60 * 60_000L
    }
    val initialDate = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).toLocalDate()
    var date by remember(show, initialEpochMs) { mutableStateOf(initialDate) }
    var hour by remember(show, initialEpochMs) { mutableStateOf(Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).hour) }
    var minute by remember(show, initialEpochMs) { mutableStateOf(Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).minute) }
    var error by remember(date, hour, minute) { mutableStateOf(false) }
    val today = LocalDate.now()
    val selectedEpoch = date.atTime(hour, minute)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val selectedIsPast = selectedEpoch <= System.currentTimeMillis()
    val selectedLabel = if (selectedIsPast) {
        stringResource(R.string.todo_picker_future)
    } else {
        date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + " " + "%02d:%02d".format(hour, minute)
    }

    MiuixAdaptiveDialog(
        show = show, onDismissRequest = onDismiss,
        title = selectedLabel,
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.todo_cancel), onDismiss),
            MiuixDialogAction(stringResource(R.string.todo_picker_confirm), {
                if (selectedEpoch <= System.currentTimeMillis()) error = true else onConfirm(selectedEpoch)
            }, enabled = !selectedIsPast, primary = true),
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DayShortcuts(date, today) { date = it }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TodoWheel(date.year, today.year..maxOf(today.year + 100, initialDate.year), Modifier.weight(1.55f)) {
                    date = date.withYear(it)
                }
                TodoWheel(date.monthValue, 1..12, Modifier.weight(1f)) { date = date.withMonth(it) }
                TodoWheel(date.dayOfMonth, 1..date.lengthOfMonth(), Modifier.weight(1f)) {
                    date = date.withDayOfMonth(it.coerceAtMost(date.lengthOfMonth()))
                }
                Spacer(Modifier.width(10.dp))
                TodoWheel(hour, 0..23, Modifier.weight(1f)) { hour = it }
                Text(":", color = MiuixTheme.colorScheme.onSurface)
                TodoWheel(minute, 0..59, Modifier.weight(1f)) { minute = it }
            }
            if (error) Text(stringResource(R.string.todo_picker_future), color = MiuixTheme.colorScheme.error)
        }
    }
}


@Composable
internal fun durationLabel(minutes: Int): String = when {
    minutes < 60 -> stringResource(R.string.todo_preset_minutes, minutes)
    minutes % 60 == 0 -> stringResource(R.string.todo_preset_hours, minutes / 60)
    else -> stringResource(R.string.todo_preset_after, minutes / 60, minutes % 60)
}

@Composable
fun TodoSlotEditorSheet(
    show: Boolean,
    existing: List<TodoTimeSlot>,
    onDismiss: () -> Unit,
    onSave: (TodoTimeSlot) -> Unit,
) {
    var kind by remember(show) { mutableStateOf(TodoSlotKind.RELATIVE) }

    var minutes by remember(show) { mutableStateOf(45) }
    var dayOffset by remember(show) { mutableStateOf(1) }
    var hour by remember(show) { mutableStateOf(9) }
    var minute by remember(show) { mutableStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - now % 60_000L)
            now = System.currentTimeMillis()
        }
    }
    val relative = kind == TodoSlotKind.RELATIVE
    val draft = TodoTimeSlot(id = "", kind = kind, minutes = minutes,
        dayOffset = dayOffset, hour = hour, minute = minute)
    val target = slotEpochMs(draft, now)
    val duplicate = existing.any {
        it.kind == kind && if (relative) it.minutes == minutes
        else it.dayOffset == dayOffset && it.hour == hour && it.minute == minute
    } || (relative && minutes in listOf(15, 60)) ||
        (!relative && minute == 0 && ((dayOffset == 0 && hour == 17) || (dayOffset == 1 && hour == 7)))
    val preview = Instant.ofEpochMilli(target).atZone(ZoneId.systemDefault())
    val caption = when {
        duplicate -> stringResource(R.string.todo_slot_exists)
        target <= now -> stringResource(R.string.todo_picker_future)
        else -> preview.format(DateTimeFormatter.ofPattern("MMM d  EEE   HH:mm"))
    }
    MiuixAdaptiveDialog(
        show = show, onDismissRequest = onDismiss, title = stringResource(R.string.todo_quick_reminder),
        actions = listOf(
            MiuixDialogAction(stringResource(R.string.todo_cancel), onDismiss),
            MiuixDialogAction(stringResource(R.string.todo_preset_save), {
                onSave(draft.copy(id = TodoStore.newId()))
            }, enabled = !duplicate && target > now, primary = true),
        ),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MiuixTabRowWithContour(
                tabs = listOf(stringResource(R.string.todo_slot_relative), stringResource(R.string.todo_slot_absolute)),
                selectedTabIndex = if (relative) 0 else 1,
                onTabSelected = { kind = if (it == 0) TodoSlotKind.RELATIVE else TodoSlotKind.ABSOLUTE },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            val modePagerState = rememberPagerState(
                initialPage = if (relative) 0 else 1,
                pageCount = { 2 },
            )
            LaunchedEffect(relative) {
                val target = if (relative) 0 else 1
                if (modePagerState.currentPage != target) {
                    modePagerState.springAnimateToPage(target)
                }
            }
            HorizontalPager(
                state = modePagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                userScrollEnabled = false,
                verticalAlignment = Alignment.Top,
                key = { it },
            ) { page ->
                val isRelative = page == 0
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (isRelative) durationLabel(minutes) else slotLabel(draft),
                        style = MiuixTheme.textStyles.title3, color = MiuixTheme.colorScheme.onSurface)
                    Text(caption, style = MiuixTheme.textStyles.footnote2,
                        color = if (duplicate || target <= now) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceSecondary)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val h = if (isRelative) minutes / 60 else hour
                        val m = if (isRelative) minutes % 60 else minute
                        TodoWheel(h, 0..23, Modifier.weight(1f)) {
                            if (isRelative) minutes = it * 60 + minutes % 60 else hour = it
                        }
                        Text(stringResource(R.string.todo_hour_unit), color = MiuixTheme.colorScheme.onSurfaceSecondary)
                        Spacer(Modifier.width(16.dp))
                        TodoWheel(m, 0..59, Modifier.weight(1f)) {
                            if (isRelative) minutes = minutes / 60 * 60 + it else minute = it
                        }
                        Text(stringResource(R.string.todo_minute_unit), color = MiuixTheme.colorScheme.onSurfaceSecondary)
                    }
                    if (isRelative) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 45, 90).forEach { n ->
                                TodoChip(minutes == n, { minutes = n }, { Text("$n " + stringResource(R.string.todo_minute_unit)) })
                            }
                        }
                    } else {
                        val today = LocalDate.now()
                        DayShortcuts(today.plusDays(dayOffset.toLong()), today) { dayOffset = (it.toEpochDay() - today.toEpochDay()).toInt() }
                    }
                }
            }
        }
    }
}

/** 将用户保存的档位换算成从当前时间开始的具体时间戳。 */
internal fun slotEpochMs(slot: TodoTimeSlot, now: Long = System.currentTimeMillis()): Long {
    return if (slot.kind == TodoSlotKind.RELATIVE) {
        now + slot.minutes * 60_000L
    } else {
        Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(slot.dayOffset.toLong())
            .atTime(slot.hour, slot.minute)
            .atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli()
    }
}
