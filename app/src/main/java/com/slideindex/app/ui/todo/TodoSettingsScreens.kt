package com.slideindex.app.ui.todo

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.slideindex.app.R
import com.slideindex.app.todo.TodoCalendarSyncRange
import com.slideindex.app.todo.TodoHolidayStore
import com.slideindex.app.todo.TodoNotificationSettings
import com.slideindex.app.todo.TodoNotificationStyle
import com.slideindex.app.todo.TodoPreferences
import com.slideindex.app.todo.TodoShareMode
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixGlassGroupTabRow
import com.slideindex.app.ui.miuix.MiuixGroupedTabSettingsCard
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoPreferencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var prefs by remember { mutableStateOf(TodoStore.loadPreferences(context)) }
    val holidayRevision by TodoHolidayStore.revision.collectAsState()
    var holidayRefreshing by remember { mutableStateOf(false) }
    val holidayStatus = remember(holidayRevision) { TodoHolidayStore.statusSnapshot(context) }
    val update: (TodoPreferences) -> Unit = {
        prefs = it
        TodoStore.savePreferences(context, it)
    }
    val syncTitle = stringResource(R.string.todo_sync_settings)
    val shareTitle = stringResource(R.string.todo_share_import)
    val appearanceTitle = stringResource(R.string.todo_appearance_section)
    SettingsScreenScaffold(
        title = stringResource(R.string.todo_preferences_title),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "todo-pref-sync",
            title = syncTitle,
        )
        item(key = "todo-pref-sync-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(0.dp),
                outerHorizontalPadding = 12.dp,
            ) {
                Column {
                    SwitchPreference(
                        title = stringResource(R.string.todo_calendar_sync),
                        summary = stringResource(R.string.todo_calendar_sync_sub),
                        checked = prefs.calendarSync,
                        onCheckedChange = { update(prefs.copy(calendarSync = it)) },
                    )
                    if (prefs.calendarSync) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.todo_calendar_sync_range_title),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                            val ranges = listOf(
                                TodoCalendarSyncRange.LATEST_1 to R.string.todo_calendar_range_latest_1,
                                TodoCalendarSyncRange.LATEST_3 to R.string.todo_calendar_range_latest_3,
                                TodoCalendarSyncRange.LATEST_5 to R.string.todo_calendar_range_latest_5,
                                TodoCalendarSyncRange.MONTH_1 to R.string.todo_calendar_range_month_1,
                                TodoCalendarSyncRange.MONTH_3 to R.string.todo_calendar_range_month_3,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ranges.forEach { (range, label) ->
                                    TodoChip(
                                        selected = prefs.calendarSyncRange == range,
                                        onClick = {
                                            update(prefs.copy(calendarSyncRange = range))
                                        },
                                        label = { Text(stringResource(label), color = MiuixTheme.colorScheme.onSurface) },
                                    )
                                }
                            }
                        }
                    }
                    SwitchPreference(
                        title = stringResource(R.string.todo_delete_sync),
                        summary = stringResource(R.string.todo_delete_sync_sub),
                        checked = prefs.deleteSync,
                        onCheckedChange = { update(prefs.copy(deleteSync = it)) },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.todo_complete_sync),
                        summary = stringResource(R.string.todo_complete_sync_sub),
                        checked = prefs.completeSync,
                        onCheckedChange = { update(prefs.copy(completeSync = it)) },
                    )
                    val holidaySummary = when {
                        holidayRefreshing -> stringResource(R.string.todo_holiday_refreshing)
                        holidayStatus.years.isNotEmpty() && holidayStatus.updatedAtMs > 0L -> {
                            val dateText = remember(holidayStatus.updatedAtMs) {
                                Instant.ofEpochMilli(holidayStatus.updatedAtMs)
                                    .atZone(ZoneId.systemDefault())
                                    .toLocalDate()
                                    .format(DateTimeFormatter.ISO_LOCAL_DATE)
                            }
                            stringResource(
                                R.string.todo_holiday_cached_summary,
                                holidayStatus.years.joinToString(", "),
                                dateText,
                            )
                        }
                        else -> stringResource(R.string.todo_holiday_default_summary)
                    }
                    BasicComponent(
                        insideMargin = BasicComponentDefaults.InsideMargin,
                        title = stringResource(R.string.todo_holiday_refresh),
                        summary = holidaySummary,
                        enabled = !holidayRefreshing,
                        onClick = {
                            if (holidayRefreshing) return@BasicComponent
                            holidayRefreshing = true
                            scope.launch {
                                val result = TodoHolidayStore.refresh(context, force = true)
                                holidayRefreshing = false
                                val message = when (result) {
                                    is TodoHolidayStore.RefreshResult.Updated ->
                                        context.getString(
                                            R.string.todo_holiday_refresh_ok,
                                            result.years.joinToString(", "),
                                        )
                                    TodoHolidayStore.RefreshResult.Failed ->
                                        context.getString(R.string.todo_holiday_refresh_failed)
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }
        settingsLazySmallTitle(
            key = "todo-pref-share",
            title = shareTitle,
        )
        item(key = "todo-pref-share-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(16.dp),
                outerHorizontalPadding = 12.dp,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        color = MiuixTheme.colorScheme.onSurface,
                        text = stringResource(R.string.todo_share_after),
                        style = MiuixTheme.textStyles.body2,
                    )
                    Text(
                        text = stringResource(R.string.todo_share_after_sub),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                    val options = listOf(
                        TodoShareMode.SILENT to R.string.todo_share_silent,
                        TodoShareMode.CAPSULE to R.string.todo_share_capsule,
                        TodoShareMode.EDIT to R.string.todo_share_edit,
                    )

                    MiuixGlassGroupTabRow(
                        labels = options.map { stringResource(it.second) },
                        selectedIndex = options.indexOfFirst { it.first == prefs.shareMode },
                        onSelect = { update(prefs.copy(shareMode = options[it].first)) },
                    )
                }
            }
        }
        settingsLazySmallTitle(
            key = "todo-pref-appearance",
            title = appearanceTitle,
        )
        item(key = "todo-pref-color-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(0.dp),
                outerHorizontalPadding = 12.dp,
            ) {
                Column {
                    SwitchPreference(
                        title = stringResource(R.string.todo_item_background_color),
                        summary = stringResource(R.string.todo_item_background_color_sub),
                        checked = prefs.itemBackgroundColorEnabled,
                        onCheckedChange = {
                            update(prefs.copy(itemBackgroundColorEnabled = it))
                        },
                    )
                    if (prefs.itemBackgroundColorEnabled) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TodoPriorityColorRow(
                                label = stringResource(R.string.todo_color_now),
                                selectedColor = prefs.colorNow,
                                onSelect = { update(prefs.copy(colorNow = it)) },
                            )
                            TodoPriorityColorRow(
                                label = stringResource(R.string.todo_color_plan),
                                selectedColor = prefs.colorPlan,
                                onSelect = { update(prefs.copy(colorPlan = it)) },
                            )
                            TodoPriorityColorRow(
                                label = stringResource(R.string.todo_color_soon),
                                selectedColor = prefs.colorSoon,
                                onSelect = { update(prefs.copy(colorSoon = it)) },
                            )
                            TodoPriorityColorRow(
                                label = stringResource(R.string.todo_color_later),
                                selectedColor = prefs.colorLater,
                                onSelect = { update(prefs.copy(colorLater = it)) },
                            )
                        }
                    }
                    SwitchPreference(
                        title = stringResource(R.string.todo_show_item_datetime),
                        summary = stringResource(R.string.todo_show_item_datetime_sub),
                        checked = prefs.showItemDateTime,
                        onCheckedChange = {
                            update(prefs.copy(showItemDateTime = it))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TodoPriorityColorRow(
    label: String,
    selectedColor: Long,
    onSelect: (Long) -> Unit,
) {
    val palette = listOf(
        0xFFE86B7A, 0xFF5B8DEF, 0xFFE6A23C, 0xFF9AA4B2,
        0xFF43B581, 0xFF9B7BE8, 0xFF39B8C8, 0xFFE86B8C,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            color = MiuixTheme.colorScheme.onSurface,
            text = label,
            style = MiuixTheme.textStyles.body2,
            modifier = Modifier.padding(end = 10.dp),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            palette.forEach { argb ->
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selectedColor == argb) 2.dp else 0.dp,
                            color = if (selectedColor == argb) MiuixTheme.colorScheme.onSurface
                            else Color.Transparent,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(argb) },
                )
            }
        }
    }
}

@Composable
fun TodoNotificationSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(TodoStore.loadNotificationSettings(context)) }
    val update: (TodoNotificationSettings) -> Unit = {
        settings = it
        TodoStore.saveNotificationSettings(context, it)
    }
    val pinnedTitle = stringResource(R.string.todo_notify_pinned_section)
    val linkTitle = stringResource(R.string.todo_notify_link_section)
    val styleTitle = stringResource(R.string.todo_notify_style_section)

    val options = listOf(
        TodoNotificationStyle.STANDARD to R.string.todo_notify_style_standard,
        TodoNotificationStyle.LIVE to R.string.todo_notify_style_live,
        TodoNotificationStyle.SUPER_ISLAND to R.string.todo_notify_style_super_island,
    )
    val labels = options.map { stringResource(it.second) }
    SettingsScreenScaffold(
        title = stringResource(R.string.todo_notification_settings_title),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "todo-notify-pinned",
            title = pinnedTitle,
        )
        item(key = "todo-notify-pinned-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(0.dp),
                outerHorizontalPadding = 12.dp,
            ) {
                Column {
                    SwitchPreference(
                        title = stringResource(R.string.todo_notify_pinned_enable),
                        summary = stringResource(R.string.todo_notify_pinned_enable_sub),
                        checked = settings.pinnedNotificationEnabled,
                        onCheckedChange = { update(settings.copy(pinnedNotificationEnabled = it)) },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.todo_notify_reminder_auto_pin),
                        summary = stringResource(R.string.todo_notify_reminder_auto_pin_sub),
                        checked = settings.autoPinOnReminder,
                        onCheckedChange = { update(settings.copy(autoPinOnReminder = it)) },
                    )
                }
            }
        }
        settingsLazySmallTitle(
            key = "todo-notify-link",
            title = linkTitle,
        )
        item(key = "todo-notify-link-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(0.dp),
                outerHorizontalPadding = 12.dp,
            ) {
                TodoSettingSlider(
                    title = stringResource(R.string.todo_notify_auto_clear),
                    subtitle = stringResource(R.string.todo_notify_auto_clear_sub),
                    value = settings.autoClearSeconds.toFloat(),
                    range = 0f..60f,
                    valueLabel = stringResource(R.string.todo_notify_seconds, settings.autoClearSeconds),
                    onValueChange = {
                        update(settings.copy(autoClearSeconds = it.toInt().coerceIn(0, 60)))
                    },
                )
            }
        }
        settingsLazySmallTitle(
            key = "todo-notify-style",
            title = styleTitle,
        )

        item(key = "todo-notify-style-card") {
            val initialStyleIndex = options.indexOfFirst { it.first == settings.style }.coerceAtLeast(0)
            val stylePagerState = rememberPagerState(
                initialPage = initialStyleIndex,
                pageCount = { options.size },
            )
            val pagerScope = rememberCoroutineScope()
            LaunchedEffect(initialStyleIndex) {
                if (stylePagerState.currentPage != initialStyleIndex) {
                    stylePagerState.springAnimateToPage(initialStyleIndex)
                }
            }
            LaunchedEffect(stylePagerState.settledPage) {
                val settled = options.getOrNull(stylePagerState.settledPage)?.first ?: return@LaunchedEffect
                if (settled != settings.style) {
                    update(settings.copy(style = settled))
                }
            }
            com.slideindex.app.ui.miuix.MiuixTabSettingsCard(
                tabs = labels,
                selectedTabIndex = stylePagerState.targetPage,
                onTabSelected = { index ->
                    pagerScope.launch {
                        stylePagerState.springAnimateToPage(index)
                    }
                },
            ) {
                HorizontalPager(
                    state = stylePagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    userScrollEnabled = true,
                    verticalAlignment = Alignment.Top,
                    pageSpacing = 12.dp,
                    key = { it },
                ) { page ->
                    val pageStyle = options.getOrNull(page)?.first ?: return@HorizontalPager
                    if (pageStyle != TodoNotificationStyle.SUPER_ISLAND) {
                        androidx.compose.foundation.layout.Spacer(Modifier.fillMaxWidth())
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.todo_notify_style_hint),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                            SwitchPreference(
                                title = stringResource(R.string.todo_notify_bypass),
                                summary = stringResource(R.string.todo_notify_bypass_sub),
                                checked = settings.bypassSuperIslandLimit,
                                insideMargin = PaddingValues(vertical = 8.dp),
                                onCheckedChange = { update(settings.copy(bypassSuperIslandLimit = it)) },
                            )
                            TodoSettingSlider(
                                title = stringResource(R.string.todo_notify_xmsf),
                                subtitle = stringResource(R.string.todo_notify_xmsf_sub),
                                value = settings.xmsfBlindMs.toFloat(),
                                range = 0f..500f,
                                valueLabel = stringResource(R.string.todo_notify_ms, settings.xmsfBlindMs),
                                onValueChange = {
                                    update(settings.copy(xmsfBlindMs = it.toInt().coerceIn(0, 500)))
                                },
                            )
                            SwitchPreference(
                                title = stringResource(R.string.todo_notify_auto_expand),
                                summary = stringResource(R.string.todo_notify_auto_expand_sub),
                                checked = settings.autoExpand,
                                insideMargin = PaddingValues(vertical = 8.dp),
                                onCheckedChange = { update(settings.copy(autoExpand = it)) },
                            )
                            SwitchPreference(
                                title = stringResource(R.string.todo_notify_glow),
                                summary = stringResource(R.string.todo_notify_glow_sub),
                                checked = settings.glow,
                                insideMargin = PaddingValues(vertical = 8.dp),
                                onCheckedChange = { update(settings.copy(glow = it)) },
                            )
                            SwitchPreference(
                                title = stringResource(R.string.todo_notify_drag_share),
                                summary = stringResource(R.string.todo_notify_drag_share_sub),
                                checked = settings.dragShare,
                                insideMargin = PaddingValues(vertical = 8.dp),
                                onCheckedChange = { update(settings.copy(dragShare = it)) },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        color = MiuixTheme.colorScheme.onSurface,
                                        text = stringResource(R.string.todo_notify_test),
                                        style = MiuixTheme.textStyles.body2,
                                    )
                                    Text(
                                        text = stringResource(R.string.todo_notify_test_sub),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    )
                                }
                                Button(onClick = { sendTestTodoNotification(context) }) {
                                    Text(stringResource(R.string.todo_notify_test_button), color = MiuixTheme.colorScheme.onSurface)
                                }
                            }
                            SwitchPreference(
                                title = stringResource(R.string.todo_notify_diag),
                                summary = stringResource(R.string.todo_notify_diag_sub),
                                checked = settings.diagnosticLog,
                                insideMargin = PaddingValues(vertical = 8.dp),
                                onCheckedChange = { update(settings.copy(diagnosticLog = it)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoSettingSlider(
    title: String,
    subtitle: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
) {

    MiuixSliderRow(
        title = title, summary = subtitle, value = value, valueRange = range,
        label = valueLabel, commitOnFinish = true, onValueChange = onValueChange,
    )
}

private fun sendTestTodoNotification(context: Context) {
    val channelId = "todo_reminders"
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
        if (manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    context.getString(R.string.todo_notify_channel),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.todo_notify_channel_desc)
                },
            )
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        Toast.makeText(context, context.getString(R.string.todo_notify_test_sent), Toast.LENGTH_SHORT).show()
        return
    }
    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.todo_title))
        .setContentText(context.getString(R.string.todo_notify_test))
        .setAutoCancel(true)
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(9898, notification) }
    Toast.makeText(context, context.getString(R.string.todo_notify_test_sent), Toast.LENGTH_SHORT).show()
}
