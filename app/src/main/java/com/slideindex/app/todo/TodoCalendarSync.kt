package com.slideindex.app.todo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.slideindex.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 从系统日历（含日历提供商里的节假日日历）拉取事件并同步为待办。
 *
 * 使用 [CalendarContract.Instances]，因此重复事件和全年节假日会被展开成具体日期；
 * 同步范围由 [TodoCalendarSyncRange] 控制：未来最近 N 条事件，或未来 N 个月内的事件。
 * 用 eventId + begin 作为稳定来源键，重复同步不会重复创建待办；同步项统一带「日历」标签。
 * 每次成功同步后会移除已过期或不再处于当前同步范围内的旧日历待办。
 */
object TodoCalendarSync {
    const val PERMISSION = Manifest.permission.READ_CALENDAR
    const val CALENDAR_TAG_ID = "calendar"
    private const val CALENDAR_TAG_COLOR = 0xFF3F6DF6

    data class Result(
        val imported: Int,
        val updated: Int,
        val removed: Int = 0,
        val total: Int,
    )

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    suspend fun sync(context: Context, now: Long = System.currentTimeMillis()): Result =
        withContext(Dispatchers.IO) {
            if (!hasPermission(context)) return@withContext Result(0, 0, 0, 0)
            val range = TodoStore.loadPreferences(context).calendarSyncRange
            val zone = ZoneId.systemDefault()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val windowStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
            // 先查一年，条数范围取最近的 N 条，月份范围再按截止时间筛选。
            val windowEnd = today.plusYears(1).atTime(23, 59, 59).atZone(zone)
                .toInstant().toEpochMilli()
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(windowStart.toString())
                .appendPath(windowEnd.toString())
                .build()
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Instances.ALL_DAY,
            )
            val allEvents = mutableListOf<CalendarEvent>()
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val beginCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val descCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val allDayCol = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(idCol)
                    val begin = cursor.getLong(beginCol)
                    val rawEnd = cursor.getLong(endCol)
                    if (begin <= 0L) continue
                    val title = cursor.getString(titleCol).orEmpty().trim()
                    if (title.isBlank()) continue
                    val allDay = allDayCol >= 0 && cursor.getInt(allDayCol) != 0
                    val end = rawEnd.takeIf { it > begin } ?: if (allDay) {
                        begin + 24L * 60 * 60 * 1000
                    } else {
                        begin + 60L * 60 * 1000
                    }
                    val endAt = if (allDay) {
                        Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate()
                            .atStartOfDay(zone)
                            .toInstant()
                            .toEpochMilli()
                    } else {
                        end
                    }
                    if (endAt < now) continue
                    val startAt = if (allDay) {
                        Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                            .atTime(9, 0)
                            .atZone(zone)
                            .toInstant()
                            .toEpochMilli()
                    } else {
                        begin
                    }
                    val desc = if (descCol >= 0) cursor.getString(descCol).orEmpty().trim() else ""
                    val notes = desc.takeIf { it.isNotEmpty() }.orEmpty()
                    allEvents += CalendarEvent(
                        eventId = eventId,
                        begin = begin,
                        title = title,
                        notes = notes,
                        remindAtEpochMs = startAt,
                        endAtEpochMs = endAt,
                        sortMonth = startAt,
                    )
                }
            } ?: error("Calendar provider returned no cursor")

            // 部分厂商日历（小米/OPPO 等本地待办日历）的 Instances 表会漏掉没有 DTEND
            // 的条目或不可见日历，补查一次 Events 表；带 RRULE 的事件仍以 Instances 展开结果为准。
            runCatching {
                val eventsProjection = arrayOf(
                    CalendarContract.Events._ID,
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DESCRIPTION,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND,
                    CalendarContract.Events.ALL_DAY,
                    CalendarContract.Events.EVENT_LOCATION,
                )
                context.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    eventsProjection,
                    "${CalendarContract.Events.DELETED}=0 AND ${CalendarContract.Events.DTSTART} BETWEEN ? AND ?",
                    arrayOf(windowStart.toString(), windowEnd.toString()),
                    "${CalendarContract.Events.DTSTART} ASC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                    val descCol = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)
                    val locationCol = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                    val startCol = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                    val endCol = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
                    val allDayCol = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
                    while (cursor.moveToNext()) {
                        val eventId = cursor.getLong(idCol)
                        val begin = cursor.getLong(startCol)
                        if (begin <= 0L) continue
                        val title = cursor.getString(titleCol).orEmpty().trim()
                        if (title.isBlank()) continue
                        val allDay = allDayCol >= 0 && cursor.getInt(allDayCol) != 0
                        val rawEnd = cursor.getLong(endCol)
                        val end = rawEnd.takeIf { it > begin } ?: if (allDay) {
                            begin + 24L * 60 * 60 * 1000
                        } else {
                            begin + 60L * 60 * 1000
                        }
                        val endAt = if (allDay) {
                            Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate()
                                .atStartOfDay(zone).toInstant().toEpochMilli()
                        } else end
                        if (endAt < now) continue
                        val startAt = if (allDay) {
                            Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                                .atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                        } else begin
                        val notes = buildList {
                            if (descCol >= 0) {
                                cursor.getString(descCol).orEmpty().trim()
                                    .takeIf { it.isNotEmpty() }?.let(::add)
                            }
                            if (locationCol >= 0) {
                                cursor.getString(locationCol).orEmpty().trim()
                                    .takeIf { it.isNotEmpty() }?.let { add(context.getString(R.string.todo_calendar_location, it)) }
                            }
                        }.joinToString("\n")
                        allEvents += CalendarEvent(
                            eventId = eventId,
                            begin = begin,
                            title = title,
                            notes = notes,
                            remindAtEpochMs = startAt,
                            endAtEpochMs = endAt,
                            sortMonth = startAt,
                        )
                    }
                }
            }

            allEvents.sortBy { it.begin }
            val uniqueEvents = allEvents.distinctBy { "${it.eventId}:${it.begin}" }
            val events = when (range) {
                TodoCalendarSyncRange.LATEST_1 -> uniqueEvents.take(1)
                TodoCalendarSyncRange.LATEST_3 -> uniqueEvents.take(3)
                TodoCalendarSyncRange.LATEST_5 -> uniqueEvents.take(5)
                TodoCalendarSyncRange.MONTH_1 -> {
                    val cutoff = today.plusMonths(1).atTime(23, 59, 59).atZone(zone)
                        .toInstant().toEpochMilli()
                    uniqueEvents.filter { it.begin <= cutoff }
                }
                TodoCalendarSyncRange.MONTH_3 -> {
                    val cutoff = today.plusMonths(3).atTime(23, 59, 59).atZone(zone)
                        .toInstant().toEpochMilli()
                    uniqueEvents.filter { it.begin <= cutoff }
                }
            }

            val selectedKeys = events.map { "calendar:${it.eventId}:${it.begin}" }.toSet()
            val current = TodoStore.loadItems(context).toMutableList()
            val tags = TodoStore.loadTags(context).toMutableList()
            if (tags.none { it.id == CALENDAR_TAG_ID }) {
                tags += TodoTag(
                    id = CALENDAR_TAG_ID,
                    name = context.getString(R.string.todo_calendar_tag),
                    colorArgb = CALENDAR_TAG_COLOR,
                )
                TodoStore.saveTags(context, tags)
            }

            var removed = 0
            val survivors = mutableListOf<TodoItem>()
            current.forEach { item ->
                val source = item.calendarEventId
                val expired = (item.calendarEventEndEpochMs ?: item.remindAtEpochMs ?: 0L) < now
                if (source != null && (source !in selectedKeys || expired)) {
                    removed++
                    runCatching { TodoReminderScheduler.cancel(context, item.id) }
                } else {
                    survivors += item
                }
            }
            val nextItems = survivors.toMutableList()
            var imported = 0
            var updated = 0
            events.forEach { event ->
                val sourceKey = "calendar:${event.eventId}:${event.begin}"
                val stableId = "calendar_${event.eventId}_${event.begin}"
                val index = nextItems.indexOfFirst {
                    it.calendarEventId == sourceKey || it.id == stableId
                }
                if (index >= 0) {
                    val old = nextItems[index]
                    val next = old.copy(
                        title = event.title,
                        notes = event.notes,
                        remindAtEpochMs = event.remindAtEpochMs,
                        calendarEventId = sourceKey,
                        calendarEventEndEpochMs = event.endAtEpochMs,
                        tagIds = (old.tagIds + CALENDAR_TAG_ID).distinct(),
                    )
                    if (next != old) {
                        nextItems[index] = next.copy(updatedAtEpochMs = now)
                        updated++
                    }
                } else {
                    val item = TodoItem(
                        id = stableId,
                        title = event.title,
                        notes = event.notes,
                        remindAtEpochMs = event.remindAtEpochMs,
                        createdAtEpochMs = event.begin,
                        updatedAtEpochMs = now,
                        order = nextItems.size,
                        calendarEventId = sourceKey,
                        calendarEventEndEpochMs = event.endAtEpochMs,
                        tagIds = listOf(CALENDAR_TAG_ID),
                    )
                    nextItems += item
                    imported++
                }
            }
            if (removed > 0 || imported > 0 || updated > 0) {
                TodoStore.saveItems(context, nextItems)
            }
            // 旧版本已保存的日历条目也可能缺少闹钟。相同 ID 的 PendingIntent 会替换旧计划。
            nextItems.forEach { item ->
                if (item.calendarEventId != null) {
                    TodoReminderScheduler.schedule(context, item)
                }
            }
            Result(
                imported = imported,
                updated = updated,
                removed = removed,
                total = events.size,
            )
        }

    private data class CalendarEvent(
        val eventId: Long,
        val begin: Long,
        val title: String,
        val notes: String,
        val remindAtEpochMs: Long,
        val endAtEpochMs: Long,
        val sortMonth: Long = 0L,
    )
}
