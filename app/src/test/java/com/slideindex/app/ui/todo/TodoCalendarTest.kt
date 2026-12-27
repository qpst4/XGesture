package com.slideindex.app.ui.todo

import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodoCalendarTest {
    @Test fun shortMonthKeepsPreferredDay() {
        val january = LocalDate.of(2024, 1, 31)
        assertEquals(LocalDate.of(2024, 2, 29), pageDate(january, 1, false, 31))
        assertEquals(LocalDate.of(2024, 3, 31), pageDate(january, 2, false, 31))
        assertEquals(LocalDate.of(2025, 2, 28), pageDate(january, 13, false, 31))
        assertEquals(LocalDate.of(2023, 12, 31), pageDate(january, -1, false, 31))
    }

    @Test fun weeklySwipePreservesWeekdayAcrossNewYear() {
        val thursday = LocalDate.of(2026, 12, 31)
        assertEquals(LocalDate.of(2027, 1, 7), pageDate(thursday, 1, true, 31))
        assertEquals(thursday, pageDate(thursday.plusWeeks(1), -1, true, 7))
    }

    @Test fun defaultReminderIsFutureAndBelongsToSelectedDay() {
        val now = ZonedDateTime.parse("2026-12-26T15:12:00+08:00")
        val day = now.toLocalDate()
        assertNull(calendarReminder(day.minusDays(1), now))
        assertNull(calendarReminder(day, now.withHour(23)))
        assertEquals(now.withHour(16).withMinute(0).toInstant().toEpochMilli(), calendarReminder(day, now))
        assertEquals(now.plusDays(1).withHour(9).withMinute(0).toInstant().toEpochMilli(),
            calendarReminder(day.plusDays(1), now))
    }

    @Test fun gridsUseOnlyRequiredRows() {
        assertEquals(4, monthRows(LocalDate.of(2021, 2, 1)))
        assertEquals(5, monthRows(LocalDate.of(2026, 12, 26)))
        assertEquals(6, monthRows(LocalDate.of(2026, 8, 31)))
    }

    @Test fun festivalAndWorkdayAreIndependent() {
        assertEquals("春节", almanac(LocalDate.of(2026, 2, 17)).text)
        assertEquals(false, almanac(LocalDate.of(2026, 2, 17)).work)
        assertEquals(true, almanac(LocalDate.of(2026, 2, 14)).work)
        assertEquals("清明", almanac(LocalDate.of(2026, 4, 5)).text.take(2))
    }

    @Test fun customDurationUsesAllMinutes() {
        val slot = com.slideindex.app.todo.TodoTimeSlot("test", minutes = 135)
        assertEquals(8_101_000L, slotEpochMs(slot, 1000L))
    }
}
