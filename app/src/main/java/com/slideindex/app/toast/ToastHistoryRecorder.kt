package com.slideindex.app.toast

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 一条捕获到的标准文本 Toast。 */
data class ToastRecord(
    val id: Long,
    val packageName: String,
    val text: String,
    val timestampMs: Long,
)

/**
 * Toast 记录的内存存储。
 *
 * 只保存**本次进程运行期间**通过无障碍事件 `TYPE_NOTIFICATION_STATE_CHANGED`
 * （className 为 `android.widget.Toast`）抓到的标准文本 Toast。自定义 View /
 * 应用自绘的浮层不会产生这条事件，因此在记录范围之外。
 *
 * 先放内存是有意的：用于验证抓取命中率；持久化与总开关另行设计（届时需按仓库
 * 备份登记规则处理）。无障碍服务与界面同在主进程，直接通过 Hilt 单例共享。
 */
@Singleton
class ToastHistoryRecorder @Inject constructor() {
    private val lock = Any()
    private var nextId = 0L
    private val _records = MutableStateFlow<List<ToastRecord>>(emptyList())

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
            _records.value = if (next.size > MAX_RECORDS) next.take(MAX_RECORDS) else next
        }
    }

    fun clear() {
        synchronized(lock) {
            _records.value = emptyList()
        }
    }

    companion object {
        const val MAX_RECORDS = 200
        const val MAX_TEXT_CHARS = 1000
        const val DEDUPE_WINDOW_MS = 1500L
    }
}
