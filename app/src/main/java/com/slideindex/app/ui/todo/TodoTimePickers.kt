package com.slideindex.app.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.todo.TodoSlotKind
import com.slideindex.app.todo.TodoTimeSlot
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TodoDateTimePickerSheet(
    show: Boolean,
    inline: Boolean = false,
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
    var error by remember(show, initialEpochMs) { mutableStateOf(false) }
    val today = LocalDate.now()
    val selectedEpoch = date.atTime(hour, minute)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val selectedIsPast = selectedEpoch <= System.currentTimeMillis()
    val selectedLabel = if (selectedIsPast) {
        stringResource(R.string.todo_picker_future)
    } else {
        date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + " " + "%02d:%02d".format(hour, minute)
    }
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inline) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "← " + stringResource(R.string.todo_slot_back),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(8.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = selectedLabel,
                    style = MiuixTheme.textStyles.body2,
                    color = if (selectedIsPast) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .background(MiuixTheme.colorScheme.primary, RoundedCornerShape(50))
                        .clickable {
                            val selected = date.atTime(hour, minute)
                                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            if (selected <= System.currentTimeMillis()) {
                                error = true
                            } else {
                                error = false
                                onConfirm(selected)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.todo_picker_confirm),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to R.string.todo_picker_today,
                    1 to R.string.todo_picker_tomorrow,
                    2 to R.string.todo_picker_day_after,
                ).forEach { (offset, label) ->
                    FilterChip(
                        selected = date == today.plusDays(offset.toLong()),
                        onClick = { date = today.plusDays(offset.toLong()) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(8.dp),
                outerHorizontalPadding = 0.dp,
                color = MiuixTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                WheelColumn(
                    values = (date.year - 3..date.year + 3).map { it.toString() },
                    selected = date.year.toString(),
                    label = "",
                    onSelect = { date = date.withYear(it.toInt()) },
                )
                WheelColumn(
                    values = (1..12).map { stringResource(R.string.todo_month_label, it) },
                    selected = stringResource(R.string.todo_month_label, date.monthValue),
                    label = "",
                    onSelect = { date = date.withMonth(it.filter(Char::isDigit).toInt()) },
                )
                WheelColumn(
                    values = (1..date.lengthOfMonth()).map { stringResource(R.string.todo_day_label, it) },
                    selected = stringResource(R.string.todo_day_label, date.dayOfMonth),
                    label = "",
                    onSelect = {
                        val day = it.filter(Char::isDigit).toInt().coerceAtMost(date.lengthOfMonth())
                        date = date.withDayOfMonth(day)
                    },
                )
            }
            }
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(8.dp),
                outerHorizontalPadding = 0.dp,
                color = MiuixTheme.colorScheme.surfaceContainer,
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelColumn(
                    values = (0..23).map { "%02d".format(it) },
                    selected = "%02d".format(hour),
                    label = stringResource(R.string.todo_hour_unit),
                    onSelect = { hour = it.toInt() },
                )
                Text(":", style = MiuixTheme.textStyles.title3)
                WheelColumn(
                    values = (0..59).map { "%02d".format(it) },
                    selected = "%02d".format(minute),
                    label = stringResource(R.string.todo_minute_unit),
                    onSelect = { minute = it.toInt() },
                )
            }
            }
            if (error) {
                Text(
                    text = stringResource(R.string.todo_picker_future),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (inline) {
        content()
    } else {
        MiuixBottomSheet(
            show = show,
            onDismissRequest = onDismiss,
            title = null,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) { content() }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodoSlotEditorSheet(
    show: Boolean,
    inline: Boolean = false,
    existing: List<TodoTimeSlot>,
    onDismiss: () -> Unit,
    onSave: (TodoTimeSlot) -> Unit,
) {
    var kind by remember(show) { mutableStateOf(TodoSlotKind.RELATIVE) }
    var minutes by remember(show) { mutableStateOf(60) }
    var dayOffset by remember(show) { mutableStateOf(0) }
    var hour by remember(show) { mutableStateOf(9) }
    var minute by remember(show) { mutableStateOf(0) }
    val duplicate = existing.any {
        if (kind == TodoSlotKind.RELATIVE) it.kind == TodoSlotKind.RELATIVE && it.minutes == minutes
        else it.kind == TodoSlotKind.ABSOLUTE && it.dayOffset == dayOffset && it.hour == hour && it.minute == minute
    }
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inline) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "← " + stringResource(R.string.todo_slot_back),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(8.dp),
                )
                Text(
                    text = stringResource(if (duplicate) R.string.todo_slot_exists else R.string.todo_slot_new),
                    style = MiuixTheme.textStyles.body2,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .background(
                            if (duplicate) MiuixTheme.colorScheme.surfaceContainer
                            else MiuixTheme.colorScheme.primary,
                            RoundedCornerShape(50),
                        )
                        .clickable(enabled = !duplicate) {
                            onSave(
                                TodoTimeSlot(
                                    id = TodoStore.newId(),
                                    kind = kind,
                                    minutes = minutes,
                                    dayOffset = dayOffset,
                                    hour = hour,
                                    minute = minute,
                                ),
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.todo_slot_save),
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (duplicate) MiuixTheme.colorScheme.onSurfaceSecondary
                        else MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = kind == TodoSlotKind.RELATIVE,
                    onClick = { kind = TodoSlotKind.RELATIVE },
                    label = { Text(stringResource(R.string.todo_slot_relative)) },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = kind == TodoSlotKind.ABSOLUTE,
                    onClick = { kind = TodoSlotKind.ABSOLUTE },
                    label = { Text(stringResource(R.string.todo_slot_absolute)) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (kind == TodoSlotKind.RELATIVE) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        15 to R.string.todo_reminder_15m,
                        30 to R.string.todo_slot_30m,
                        60 to R.string.todo_reminder_1h,
                        120 to R.string.todo_slot_2h,
                        180 to R.string.todo_slot_3h,
                        360 to R.string.todo_slot_6h,
                        720 to R.string.todo_slot_12h,
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = minutes == value,
                            onClick = { minutes = value },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            } else {
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    insidePadding = PaddingValues(8.dp),
                    outerHorizontalPadding = 0.dp,
                    color = MiuixTheme.colorScheme.surfaceContainer,
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to R.string.todo_picker_today,
                        1 to R.string.todo_picker_tomorrow,
                        2 to R.string.todo_picker_day_after,
                    ).forEach { (offset, label) ->
                        FilterChip(
                            selected = dayOffset == offset,
                            onClick = { dayOffset = offset },
                            label = { Text(stringResource(label)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                }
                CardSegment(
                    isFirst = true,
                    isLast = true,
                    insidePadding = PaddingValues(8.dp),
                    outerHorizontalPadding = 0.dp,
                    color = MiuixTheme.colorScheme.surfaceContainer,
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WheelColumn(
                        values = (0..23).map { "%02d".format(it) },
                        selected = "%02d".format(hour),
                        label = stringResource(R.string.todo_hour_unit),
                        onSelect = { hour = it.toInt() },
                    )
                    Text(":", style = MiuixTheme.textStyles.title3)
                    WheelColumn(
                        values = (0..59).map { "%02d".format(it) },
                        selected = "%02d".format(minute),
                        label = stringResource(R.string.todo_minute_unit),
                        onSelect = { minute = it.toInt() },
                    )
                }
                }
            }
        }
    }
    if (inline) {
        content()
    } else {
        MiuixBottomSheet(
            show = show,
            onDismissRequest = onDismiss,
            title = null,
            insideMargin = androidx.compose.ui.unit.DpSize(12.dp, 8.dp),
        ) { content() }
    }
}


@Composable
private fun WheelColumn(
    values: List<String>,
    selected: String,
    label: String,
    onSelect: (String) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
        }
        val state = rememberLazyListState()
        val selectedIndex = values.indexOf(selected).coerceAtLeast(0)
        LaunchedEffect(values, selected) {
            if (values.isNotEmpty()) state.animateScrollToItem(selectedIndex)
        }
        LazyColumn(
            state = state,
            modifier = Modifier
                .height(112.dp)
                .width(76.dp),
            contentPadding = PaddingValues(vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(values.size) { index ->
                val value = values[index]
                Text(
                    text = value,
                    style = if (value == selected) MiuixTheme.textStyles.body1 else MiuixTheme.textStyles.footnote2,
                    color = if (value == selected) MiuixTheme.colorScheme.onSurface
                    else MiuixTheme.colorScheme.onSurfaceSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(value) }
                        .padding(vertical = 5.dp),
                )
            }
        }
    }
}

/** 将用户保存的档位换算成从当前时间开始的具体时间戳。 */
internal fun slotEpochMs(slot: TodoTimeSlot, now: Long = System.currentTimeMillis()): Long {
    return if (slot.kind == TodoSlotKind.RELATIVE) {
        now + slot.minutes * 60_000L
    } else {
        LocalDate.now().plusDays(slot.dayOffset.toLong())
            .atTime(slot.hour, slot.minute)
            .atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli()
    }
}
