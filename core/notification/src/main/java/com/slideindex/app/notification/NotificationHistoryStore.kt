package com.slideindex.app.notification

import android.util.Log
import com.slideindex.app.util.CrossProcessStore
import java.io.File

/**
 * 通知历史的文件层：读、原子写、损坏隔离。
 *
 * 为什么要单独一层：`NotificationHistoryCodec.decode` **从不抛异常**（内部 `runCatching`
 * 后返回 `emptyList`），所以"文件被写成半截 JSON"和"确实一条历史都没有"在读盘结果上
 * 完全一样。仓库层原先的写法是 `runCatching { decode(...) }.getOrDefault(emptyList())`，
 * 再以这个空列表为基准合并落盘——一次截断就把整份历史永久清零，且没有任何日志。
 *
 * 这里改用**原始文本**区分两种情况：解析出 0 条、但文本既不是空白也不是 `[]` 时，
 * 视为损坏，把坏字节改名留档（`<name>.corrupt-<时间戳>`），让数据可人工恢复，
 * 同时在 logcat 留一条明确记录。
 */
class NotificationHistoryStore(private val file: File) {

    /** 读全部历史。缺失 / 空白 / `[]` 都返回空列表；损坏则隔离后返回空（不静默丢证据）。 */
    fun read(): List<NotificationHistoryItem> {
        if (!file.exists()) return emptyList()
        val raw = runCatching { file.readText() }.getOrElse { error ->
            Log.w(TAG, "read(${file.name}) failed", error)
            return emptyList()
        }
        if (raw.isBlank()) return emptyList()
        val decoded = NotificationHistoryCodec.decode(raw)
        if (decoded.isEmpty() && raw.trim() != EMPTY_HISTORY_JSON) {
            quarantine(raw)
        }
        return decoded
    }

    /** 原子写：半截文件不可能出现在正式路径上（临时文件 + rename）。 */
    fun write(items: List<NotificationHistoryItem>) {
        CrossProcessStore.writeAtomically(file, NotificationHistoryCodec.encode(items))
    }

    /**
     * 把坏文件挪走留档。
     *
     * `rename` 失败（被占用 / 只读）时退化成"另存一份坏字节再删原文件"；两者都失败时
     * 只记日志、保留原文件——宁可下次写盘覆盖，也不能在没有任何痕迹的情况下删掉。
     */
    private fun quarantine(raw: String) {
        val parent = file.parentFile ?: file
        val target = File(parent, "${file.name}.corrupt-${System.currentTimeMillis()}")
        runCatching {
            if (!file.renameTo(target)) {
                target.writeText(raw)
                file.delete()
            }
        }.onSuccess {
            Log.e(
                TAG,
                "history file corrupt (${raw.length} chars, ${file.name}) → quarantined as ${target.name}",
            )
        }.onFailure { error ->
            Log.e(TAG, "history file corrupt and quarantine failed (${file.name})", error)
        }
    }

    private companion object {
        private const val TAG = "NotificationHistoryStore"

        /** 合法空历史：codec 对 `[]` 与空白都返回空列表，只有前者算"正常"。 */
        private const val EMPTY_HISTORY_JSON = "[]"
    }
}
