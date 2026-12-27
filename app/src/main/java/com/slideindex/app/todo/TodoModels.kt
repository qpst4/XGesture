package com.slideindex.app.todo

enum class TodoPriority { URGENT_IMPORTANT, IMPORTANT_NOT_URGENT, URGENT_NOT_IMPORTANT, LATER }

enum class TodoRepeat { NONE, DAILY, WEEKDAYS, WEEKLY, MONTHLY, EVERY_3_DAYS }

enum class TodoView { LIST, TIMELINE, CALENDAR, QUADRANT }

/** 待办侧边栏毛玻璃的作用范围。 */
enum class TodoSidebarBlurScope { SCREEN, SIDEBAR }

enum class TodoSort { DEFAULT, REMINDER, MANUAL }

enum class TodoFilter { ALL, DUE_TODAY, OVERDUE, WITH_REMINDER, WITH_IMAGE, UNCATEGORIZED }

data class TodoSubtask(
    val id: String,
    val title: String,
    val done: Boolean = false,
)

data class TodoTag(
    val id: String,
    val name: String,
    val colorArgb: Long = 0xFF5B8DEF,
)

data class TodoItem(
    val id: String,
    /** 第一行是待办标题，后续行是备注描述。 */
    val title: String,
    val notes: String = "",
    val tagIds: List<String> = emptyList(),
    val imagePaths: List<String> = emptyList(),
    val audioPaths: List<String> = emptyList(),
    val priority: TodoPriority = TodoPriority.IMPORTANT_NOT_URGENT,
    val remindAtEpochMs: Long? = null,
    val repeat: TodoRepeat = TodoRepeat.NONE,
    val subtasks: List<TodoSubtask> = emptyList(),
    val completed: Boolean = false,
    val pinned: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = createdAtEpochMs,
    /** 手动排序序号（越小越靠前）。 */
    val order: Int = 0,
    /** 从系统日历同步来的稳定来源键（eventId + occurrence begin）；空表示普通待办。 */
    val calendarEventId: String? = null,
    /** 日历事件结束时间，用于过期后自动移除同步待办。 */
    val calendarEventEndEpochMs: Long? = null,
)

/** 侧边栏背景底色：跟随系统时按深浅色取黑/白，保留用户设置的透明度。 */
fun TodoPreferences.resolveSidebarBackgroundArgb(systemDark: Boolean): Int {
    if (!sidebarBackgroundFollowSystem) return sidebarBackgroundArgb
    val alpha = (sidebarBackgroundArgb ushr 24) and 0xFF
    val rgb = if (systemDark) 0x000000 else 0xFFFFFF
    return (alpha shl 24) or rgb
}

enum class TodoSlotKind { RELATIVE, ABSOLUTE }

/**
 * 用户保存的提醒档位。
 * RELATIVE: minutes 表示相对当前时间的分钟数；
 * ABSOLUTE: dayOffset (0=今天,1=明天,2=后天) + hour/minute。
 */
data class TodoTimeSlot(
    val id: String,
    val kind: TodoSlotKind = TodoSlotKind.RELATIVE,
    val minutes: Int = 60,
    val dayOffset: Int = 0,
    val hour: Int = 9,
    val minute: Int = 0,
)

enum class TodoShareMode { SILENT, CAPSULE, EDIT }

/** 系统日历同步范围：最近 N 条即将发生的事件，或未来 N 个月内的事件。 */
enum class TodoCalendarSyncRange(val id: String) {
    LATEST_1("latest_1"),
    LATEST_3("latest_3"),
    LATEST_5("latest_5"),
    MONTH_1("month_1"),
    MONTH_3("month_3");

    companion object {
        fun fromId(id: String?): TodoCalendarSyncRange =
            entries.firstOrNull { it.id == id } ?: MONTH_3
    }
}

enum class TodoNotificationStyle { STANDARD, LIVE, SUPER_ISLAND }

data class TodoPreferences(
    val calendarSync: Boolean = true,
    val calendarSyncRange: TodoCalendarSyncRange = TodoCalendarSyncRange.MONTH_3,
    val deleteSync: Boolean = true,
    val completeSync: Boolean = true,
    val shareMode: TodoShareMode = TodoShareMode.EDIT,
    val itemBackgroundColorEnabled: Boolean = false,
    val showItemDateTime: Boolean = false,
    val colorNow: Long = 0xFFE86B7A,
    val colorPlan: Long = 0xFF5B8DEF,
    val colorSoon: Long = 0xFFE6A23C,
    val colorLater: Long = 0xFF9AA4B2,
    /** 待办页“视图与管理”里上次选择的视图/排序/筛选。 */
    val view: TodoView = TodoView.LIST,
    val sort: TodoSort = TodoSort.DEFAULT,
    val filter: TodoFilter = TodoFilter.ALL,
    val calendarShowLunar: Boolean = false,
    val calendarWeekMode: Boolean = false,
    /** 待办侧边栏设置（只影响侧边栏窗口布局）。 */
    val sidebarWidthPercent: Float = 69f,
    /** 默认 12% 透明度的底色；开启跟随系统时由主题决定黑白。 */
    val sidebarBackgroundArgb: Int = 0x1FFFFFFF,
    val sidebarBackgroundFollowSystem: Boolean = true,
    val sidebarTagsSearchAtBottom: Boolean = true,
    val sidebarTopInsetDp: Int = 65,
    val sidebarBottomInsetDp: Int = 40,
    val sidebarBlurEnabled: Boolean = true,
    val sidebarBlurScope: TodoSidebarBlurScope = TodoSidebarBlurScope.SIDEBAR,
    val sidebarBlurRadiusDp: Float = 24f,
    val sidebarBottomBackgroundAlpha: Float = 0.11f,
    val sidebarBottomBlurRadiusDp: Float = 41f,
) {
    fun colorFor(priority: TodoPriority): Long = when (priority) {
        TodoPriority.URGENT_IMPORTANT -> colorNow
        TodoPriority.IMPORTANT_NOT_URGENT -> colorPlan
        TodoPriority.URGENT_NOT_IMPORTANT -> colorSoon
        TodoPriority.LATER -> colorLater
    }
}

data class TodoNotificationSettings(
    val pinnedNotificationEnabled: Boolean = true,
    val autoPinOnReminder: Boolean = false,
    val autoClearSeconds: Int = 5,
    val style: TodoNotificationStyle = TodoNotificationStyle.SUPER_ISLAND,
    val bypassSuperIslandLimit: Boolean = false,
    val xmsfBlindMs: Int = 100,
    val autoExpand: Boolean = true,
    val glow: Boolean = false,
    val dragShare: Boolean = true,
    val diagnosticLog: Boolean = false,
)

enum class TodoRecognitionMode { OCR, AI }
