package com.slideindex.app.toast

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ToastHistoryRecorderTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(ToastHistoryRecorder.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun recorder() = ToastHistoryRecorder(context)

    @Test
    fun duplicateWithinWindow_isIgnored() {
        val recorder = recorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.record("com.example.a", "hello", 2_000)
        assertEquals(1, recorder.records.value.size)
    }

    @Test
    fun sameTextAfterWindow_isRecordedAgain() {
        val recorder = recorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.record("com.example.a", "hello", 3_000)
        assertEquals(2, recorder.records.value.size)
    }

    @Test
    fun sameTextFromDifferentPackage_isNotDuplicate() {
        val recorder = recorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.record("com.example.b", "hello", 1_000)
        assertEquals(2, recorder.records.value.size)
    }

    @Test
    fun blankText_isIgnored() {
        val recorder = recorder()
        recorder.record("com.example.a", "   ", 1_000)
        recorder.record("com.example.a", null, 1_000)
        assertTrue(recorder.records.value.isEmpty())
    }

    @Test
    fun newestRecord_comesFirst() {
        val recorder = recorder()
        recorder.record("com.example.a", "first", 1_000)
        recorder.record("com.example.a", "second", 3_000)
        assertEquals(listOf("second", "first"), recorder.records.value.map { it.text })
    }

    @Test
    fun records_areCappedAtMax() {
        val recorder = recorder()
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
        val recorder = recorder()
        recorder.record("com.example.a", "hello", 1_000)
        recorder.clear()
        assertTrue(recorder.records.value.isEmpty())
    }

    @Test
    fun records_persistAcrossRecorderInstances() {
        val first = recorder()
        first.record("com.example.a", "hello", 1_000)

        val second = recorder()
        assertEquals(
            listOf(ToastRecord(1, "com.example.a", "hello", 1_000)),
            second.records.value,
        )

        second.record("com.example.a", "second", 3_000)
        assertEquals(2L, second.records.value.first().id)
    }

    @Test
    fun clear_persistsAcrossRecorderInstances() {
        val first = recorder()
        first.record("com.example.a", "hello", 1_000)
        first.clear()

        assertTrue(recorder().records.value.isEmpty())
    }

    @Test
    fun corruptStoredRecords_fallBackToEmptyAndStayWritable() {
        context.getSharedPreferences(ToastHistoryRecorder.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("records_json", "not json")
            .commit()

        val recorder = recorder()
        assertTrue(recorder.records.value.isEmpty())
        recorder.record("com.example.a", "hello", 1_000)
        assertEquals(listOf("hello"), recorder.records.value.map { it.text })
    }
}
