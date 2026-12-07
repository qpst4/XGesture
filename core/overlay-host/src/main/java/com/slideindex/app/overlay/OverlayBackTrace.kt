package com.slideindex.app.overlay

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 日志包：返回链路最近 [MAX_LINES] 条的**内存环形记录**（重启即清，不落盘、不参与备份）。
 *
 * 为什么除了 logcat 还要单开这份：`OverlayBack` 的 logcat 只有接了 adb 才拿得到，
 * 而反馈用户大多只能点「分享诊断报告」。把同一条链路同时记在这里，
 * `LocalCrashHandler.generateDiagnosticReport` 就能把现场一并带走，不用再教用户抓日志。
 *
 * ⚠️ 只在"返回相关事件"上调用（一次返回几条），**不要**放到点击/绘制等热路径上。
 */
object OverlayBackTrace {

    /** 环形容量：一次返回通常 2~3 条，40 条足够覆盖十几轮"返回没反应"的复现。 */
    private const val MAX_LINES = 40

    private val lines = ArrayDeque<String>(MAX_LINES)
    private val lock = Any()

    /** 记一条（线程安全）。时间戳只到毫秒，便于和 logcat 的 threadtime 对齐。 */
    fun record(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        synchronized(lock) {
            if (lines.size >= MAX_LINES) lines.removeFirst()
            lines.addLast("$stamp $message")
        }
    }

    /** 供诊断报告追加；没有记录时返回空串（调用方据此决定要不要加这一节）。 */
    fun dump(): String = synchronized(lock) { lines.joinToString("\n") }

    /** 清空（仅测试/诊断报告清空时用）。 */
    fun clear() {
        synchronized(lock) { lines.clear() }
    }
}
