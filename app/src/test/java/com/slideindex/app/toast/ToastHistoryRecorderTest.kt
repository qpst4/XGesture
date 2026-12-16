package com.slideindex.app.toast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToastHistoryRecorderTest {
    @Test
    fun duplicateWithinWindow_isIgnored() {
        val recorder = ToastHistoryRecorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.record("com.example.a", "hello", 2_000)
        assertEquals(1, recorder.records.value.size)
    }

    @Test
    fun sameTextAfterWindow_isRecordedAgain() {
        val recorder = ToastHistoryRecorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.record("com.example.a", "hello", 3_000)
        assertEquals(2, recorder.records.value.size)
    }

    @Test
    fun sameTextFromDifferentPackage_isNotDuplicate() {
        val recorder = ToastHistoryRecorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.record("com.example.b", "hello", 1_000)
        assertEquals(2, recorder.records.value.size)
    }

    @Test
    fun blankText_isIgnored() {
        val recorder = ToastHistoryRecorder()
        recorder.record("com.example.a", "   ", 1_000)
        recorder.record("com.example.a", null, 1_000)
        assertTrue(recorder.records.value.isEmpty())
    }

    @Test
    fun newestRecord_comesFirst() {
        val recorder = ToastHistoryRecorder()
        recorder.record("com.example.a", "first", 1_000)
        recorder.record("com.example.a", "second", 3_000)
        assertEquals(listOf("second", "first"), recorder.records.value.map { it.text })
    }

    @Test
    fun records_areCappedAtMax() {
        val recorder = ToastHistoryRecorder()
        repeat(ToastHistoryRecorder.MAX_RECORDS + 5) { index ->
            recorder.record("com.example.a", "toast-$index", index * 2_000L)
        }
        assertEquals(ToastHistoryRecorder.MAX_RECORDS, recorder.records.value.size)
        assertEquals(
            "toast-${ToastHistoryRecorder.MAX_RECORDS + 4}",
            recorder.records.value.first().text,
        )
    }

    @Test
    fun clear_removesAllRecords() {
        val recorder = ToastHistoryRecorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.clear()
        assertTrue(recorder.records.value.isEmpty())
    }
}
