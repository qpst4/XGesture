package com.slideindex.app.diagnostic

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 云存储配置（删除 / 切换 / 列表刷新）的持久化诊断追踪。
 *
 * 反馈里的“删不掉、切换不了”只看录屏分不清是哪一步：
 * 是 UI 没把请求送到、configId 对不上、DataStore 没提交、协程被取消，还是只删掉了重复记录里的一条。
 * 这里把这些事实落到 `files/diagnostics/cloud-storage-trace.log`，
 * 由「扩展 → 诊断与日志 → 顶栏分享」随诊断报告一起导出。
 *
 * 只记 UUID、类型、activeConfigId、条数、成功/失败/取消与异常类型，
 * **不记录 displayName / server / username / password** 等凭据或可能带个人信息的内容。
 *
 * 为什么不挂在 [com.slideindex.app.perf.PerfBuildFlags.debugBuild] 上：
 * 反馈用户跑的是正式包；这里的写入点只有用户主动操作云存储配置时（频率极低），
 * 每次一行，文件按 [MAX_BYTES] 轮转，开销可忽略。普通用户复现后可直接导出。
 */
object CloudStorageTrace {

    private const val MAX_BYTES = 256L * 1024
    private const val EXPORT_TAIL_BYTES = 96 * 1024

    private val io = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "cloud-storage-trace").apply { isDaemon = true }
    }

    private val clock: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS", Locale.US)

    private fun file(context: Context): File =
        File(context.applicationContext.filesDir, "diagnostics/cloud-storage-trace.log")
            .apply { parentFile?.mkdirs() }

    /** 追加一条。调用方只传 id / 数量 / 类型这类非敏感摘要。 */
    fun record(context: Context, event: String) {
        val appContext = context.applicationContext
        val line = "${Instant.now().atZone(ZoneId.systemDefault()).format(clock)} $event\n"
        io.execute {
            runCatching {
                val target = file(appContext)
                if (target.length() > MAX_BYTES) {
                    val rotated = File(target.parentFile, "cloud-storage-trace.1.log")
                    rotated.delete()
                    target.renameTo(rotated)
                }
                target.appendText(line)
            }
        }
    }

    /** 诊断报告中的一段；读到空文件也要明确写出来，避免用户以为导出器没跑。 */
    fun exportText(context: Context): String {
        val body = runCatching {
            val target = file(context.applicationContext)
            if (!target.isFile) return@runCatching ""
            val bytes = target.readBytes()
            val start = (bytes.size - EXPORT_TAIL_BYTES).coerceAtLeast(0)
            String(bytes, start, bytes.size - start, Charsets.UTF_8)
        }.getOrDefault("")
        return buildString {
            appendLine()
            appendLine("#### 云存储配置诊断追踪 (CloudStorageTrace)") // i18n-ignore: 诊断报告文本
            if (body.isBlank()) {
                appendLine("（尚未记录到云存储配置操作）") // i18n-ignore: 诊断报告文本
            } else {
                appendLine("```text")
                append(body)
                if (!body.endsWith("\n")) appendLine()
                appendLine("```")
            }
        }
    }

    /** 一行讲清异常链：类型 + message（截断），不输出整段堆栈。 */
    fun brief(error: Throwable): String {
        val chain = generateSequence(error) { it.cause }.take(4)
        return chain.joinToString(" <- ") { throwable ->
            val message = throwable.message
                ?.replace('\n', ' ')
                ?.take(180)
                .orEmpty()
            if (message.isEmpty()) {
                throwable.javaClass.name
            } else {
                "${throwable.javaClass.name}: $message"
            }
        }
    }
}
