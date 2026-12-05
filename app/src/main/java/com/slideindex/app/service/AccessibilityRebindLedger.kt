package com.slideindex.app.service

import android.content.Context
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 无障碍条目改写的“账本”。
 *
 * 两个职责，都只服务于**事后解释**：
 *
 * 1. **中断标记**：`nudge` 的流程是「删自己 → 等 2.5s → 写回」。进程在中间被杀，
 *    条目就永久缺失，而下一轮检查因为“未启用”直接退出，永远不会补。
 *    所以删之前先把“我删过、何时删的”落盘，任何一次启动/巡检看到它就先补回来。
 *    TTL 之内才算“我们造成的”；超时视为用户或系统后来改过，只清标记、不写回。
 *
 * 2. **写入轨迹**：诊断报告里要能看到“谁在何时改了什么”。只留最近 12 条，
 *    覆盖“掉线 → 重绑 → 再掉线”这一轮，不占空间也不含用户内容。
 *
 * 这是运行态数据，不进备份；登记见 `SettingsStorageAudit`。
 */
internal object AccessibilityRebindLedger {

    private const val PREFS_NAME = "accessibility_rebind_state"
    private const val KEY_PENDING_AT = "pending_since_elapsed_ms"
    private const val KEY_TRACE = "write_trace"
    private const val TRACE_LIMIT = 12

    /** 超过这个时间还没补回，就不再认为是“我们摘的”。 */
    const val PENDING_TTL_MS = 10 * 60 * 1000L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun markPending(context: Context, atElapsedMs: Long = SystemClock.elapsedRealtime()) {
        prefs(context).edit().putLong(KEY_PENDING_AT, atElapsedMs).apply()
        record(context, "remove-self")
    }

    fun pendingSince(context: Context): Long =
        prefs(context).getLong(KEY_PENDING_AT, 0L)

    /** 只在 TTL 内有效；过期标记由 [clear] 负责清掉。 */
    fun isPending(
        context: Context,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    ): Boolean {
        val since = pendingSince(context)
        if (since <= 0L) return false
        return nowElapsedMs - since in 0..PENDING_TTL_MS
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_PENDING_AT).apply()
    }

    /** 记录一次对系统无障碍列表的写入（动作名 + 前后条目数，不写包名以外的内容）。 */
    fun record(
        context: Context,
        action: String,
        before: String? = null,
        after: String? = null,
        atWallClockMs: Long = System.currentTimeMillis(),
    ) {
        val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(atWallClockMs))
        val detail = buildString {
            append(stamp)
            append(' ')
            append(action)
            if (before != null || after != null) {
                append(": ")
                append(AccessibilityEntryList.entries(before).size)
                append(" -> ")
                append(AccessibilityEntryList.entries(after).size)
                append(" entries")
            }
        }
        val old = prefs(context).getString(KEY_TRACE, null).orEmpty()
        val lines = (old.split('\n').filter { it.isNotBlank() } + detail).takeLast(TRACE_LIMIT)
        prefs(context).edit().putString(KEY_TRACE, lines.joinToString("\n")).apply()
    }

    fun trace(context: Context): List<String> =
        prefs(context).getString(KEY_TRACE, null).orEmpty()
            .split('\n')
            .filter { it.isNotBlank() }
}
