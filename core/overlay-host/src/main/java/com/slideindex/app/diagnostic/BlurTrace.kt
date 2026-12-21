package com.slideindex.app.diagnostic

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.view.WindowManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 模糊失效的持久化诊断追踪（只诊断构建启用）。
 *
 * 反馈的“用一两天后变透明、开关权限恢复”是过程问题：导出瞬间的快照往往已经恢复。
 * 这里只记模糊状态机变化（drawable 重建、draw 失败、系统开关/powerSave 快照），
 * 不逐帧刷日志；文件最多 512 KiB，重启/权限开关后记录仍在。
 */
object BlurTrace {
    private const val MAX_BYTES = 512L * 1024
    private val io = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "blur-trace").apply { isDaemon = true }
    }
    private val clock = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private fun file(context: Context): File =
        File(context.filesDir, "diagnostics/blur-trace.log").apply { parentFile?.mkdirs() }

    fun record(context: Context, event: String) {
        if (!EdgeDiag.enabled) return
        val appContext = context.applicationContext
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val systemBlur = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wm?.isCrossWindowBlurEnabled
            else null
        }.getOrNull()
        val powerSave = runCatching {
            (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode
        }.getOrNull()
        val line = "${clock.format(Date())} pid=${Process.myPid()} " +
            "sysBlur=$systemBlur powerSave=$powerSave $event\n"
        io.execute {
            runCatching {
                val target = file(appContext)
                if (target.length() > MAX_BYTES) {
                    val rotated = File(target.parentFile, "blur-trace.1.log")
                    rotated.delete()
                    target.renameTo(rotated)
                }
                target.appendText(line)
            }
        }
    }

    fun exportText(context: Context): String {
        val body = runCatching {
            val target = file(context.applicationContext)
            if (target.isFile) target.readText().takeLast(128 * 1024) else ""
        }.getOrDefault("")
        return buildString {
            appendLine()
            appendLine("#### 模糊诊断追踪 (BlurTrace)") // i18n-ignore
            if (!EdgeDiag.enabled) {
                appendLine("⚠️ 正式包未开启埋点；需使用诊断构建复现") // i18n-ignore
            } else if (body.isBlank()) {
                appendLine("（尚未记录到模糊状态变化）") // i18n-ignore
            } else {
                appendLine("```text")
                append(body)
                if (!body.endsWith("\n")) appendLine()
                appendLine("```")
            }
        }
    }
}
