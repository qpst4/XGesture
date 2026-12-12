package com.slideindex.app.diagnostic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import com.slideindex.app.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 调试出口（**仅 debug 包**）：一条广播把 EdgeDiag 环形缓冲落盘，排查时 `adb` 直接拉，
 * 不必让用户手动走「诊断与日志 → 分享」。
 *
 * 用法：
 * ```
 * adb shell am broadcast -a com.slideindex.app.action.DEBUG_DUMP_DIAG -p com.slideindex.app
 * adb exec-out run-as com.slideindex.app cat files/diagnostics/edge_diag_<时间>.txt
 * ```
 *
 * release 包里 [register] 直接返回，不注册任何接收器（R8 也会把这个分支折掉）。
 * 落盘文件只保留最近 [MAX_FILES] 份，避免每触发一次就多一个文件。
 */
internal object DebugDiagDump {
    private const val ACTION = "com.slideindex.app.action.DEBUG_DUMP_DIAG"
    private const val TAG = "DebugDiagDump"
    private const val DIR_NAME = "diagnostics"
    private const val PREFIX = "edge_diag_"
    private const val MAX_FILES = 10

    fun register(context: Context) {
        if (!BuildConfig.DEBUG) return
        val app = context.applicationContext
        ContextCompat.registerReceiver(
            app,
            object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val dir = File(app.filesDir, DIR_NAME).apply { mkdirs() }
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val file = File(dir, "$PREFIX$stamp.txt")
                    val ok = runCatching { file.writeText(EdgeDiag.exportText(app)) }.isSuccess
                    prune(dir)
                    Log.i(TAG, "dump ok=$ok -> ${file.absolutePath}")
                }
            },
            IntentFilter(ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun prune(dir: File) {
        val files = dir.listFiles { file -> file.isFile && file.name.startsWith(PREFIX) }
            ?.sortedBy { it.name }
            ?: return
        files.dropLast(MAX_FILES).forEach { runCatching { it.delete() } }
    }
}
