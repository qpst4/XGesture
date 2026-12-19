package com.slideindex.app.toast

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 一条捕获到的标准文本 Toast。 */
@Serializable
data class ToastRecord(
    val id: Long,
    val packageName: String,
    val text: String,
    val timestampMs: Long,
)

/**
 * Toast 记录的本地存储。
 *
 * 只保存通过无障碍事件 `TYPE_NOTIFICATION_STATE_CHANGED`（className 为
 * `android.widget.Toast`）抓到的标准文本 Toast。自定义 View / 应用自绘的浮层
 * 不会产生这条事件，因此在记录范围之外。
 *
 * 最多保留 [MAX_RECORDS] 条，按时间从新到旧写入本地 SharedPreferences `toast_history`，
 * 进程重启后仍保留。Toast 原文可能包含验证码/隐私消息，不参与设置备份。
 */
@Singleton
class ToastHistoryRecorder @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var nextId = 0L
    private val _records = MutableStateFlow(loadRecords())

    /** 最新一条在最前。 */
    val records: StateFlow<List<ToastRecord>> = _records.asStateFlow()

    fun record(
        packageName: String?,
        text: CharSequence?,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        val normalized = text?.toString()?.trim().orEmpty()
        if (normalized.isEmpty()) return
        val body = if (normalized.length > MAX_TEXT_CHARS) {
            normalized.take(MAX_TEXT_CHARS)
        } else {
            normalized
        }
        val pkg = packageName.orEmpty()
        synchronized(lock) {
            val current = _records.value
            val duplicate = current.any { existing ->
                existing.packageName == pkg &&
                    existing.text == body &&
                    kotlin.math.abs(timestampMs - existing.timestampMs) <= DEDUPE_WINDOW_MS
            }
            if (duplicate) return
            val next = buildList {
                add(ToastRecord(++nextId, pkg, body, timestampMs))
                addAll(current)
            }
            val limited = if (next.size > MAX_RECORDS) next.take(MAX_RECORDS) else next
            _records.value = limited
            prefs.edit().putString(RECORDS_KEY, json.encodeToString(limited)).apply()
        }
    }

    fun clear() {
        synchronized(lock) {
            _records.value = emptyList()
            prefs.edit().remove(RECORDS_KEY).apply()
        }
    }

    private fun loadRecords(): List<ToastRecord> {
        val raw = prefs.getString(RECORDS_KEY, null) ?: return emptyList()
        val stored = runCatching {
            json.decodeFromString<List<ToastRecord>>(raw)
        }.getOrDefault(emptyList())
        val cleaned = stored
            .filter { it.text.isNotBlank() }
            .sortedByDescending { it.timestampMs }
            .take(MAX_RECORDS)
        nextId = cleaned.maxOfOrNull { it.id } ?: 0L
        return cleaned
    }

    companion object {
        const val PREFS_NAME = "toast_history"
        const val MAX_RECORDS = 200
        const val MAX_TEXT_CHARS = 1000
        const val DEDUPE_WINDOW_MS = 1500L
        private const val RECORDS_KEY = "records_json"
    }
}
