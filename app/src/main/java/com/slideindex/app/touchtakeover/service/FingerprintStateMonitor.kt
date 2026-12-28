package com.slideindex.app.touchtakeover.service

import android.os.IBinder
import android.util.Log
import com.slideindex.app.shizuku.TaskManagerShellExecutor
import java.io.Closeable

/**
 * 指纹认证活跃监测：指纹识别进行中时禁止 EVIOCGRAB，避免屏下指纹/生物认证受阻。
 *
 * 优先走反射检测，不可用时回退轻量 `dumpsys fingerprint` 解析（带节流）。
 */
internal class FingerprintStateMonitor : Closeable {
    @Volatile
    private var closed = false

    @Volatile
    private var lastDumpsysCheckMs = 0L

    @Volatile
    private var lastDumpsysActive = false

    @Volatile
    private var dumpsysUnavailable = false

    fun allowsTouchscreenGrab(): Boolean {
        if (closed) return false
        if (dumpsysUnavailable) return true
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastDumpsysCheckMs < DUMPSYS_INTERVAL_MS) {
            return !lastDumpsysActive
        }
        lastDumpsysCheckMs = now
        return try {
            val out = TaskManagerShellExecutor.shellOutput("/system/bin/dumpsys", "fingerprint")
            if (out.isBlank()) {
                dumpsysUnavailable = true
                return true
            }
            val active = parseFingerprintActive(out)
            lastDumpsysActive = active
            !active
        } catch (error: Throwable) {
            Log.d(TAG, "fingerprint check unavailable: ${error.message}")
            dumpsysUnavailable = true
            true
        }
    }

    override fun close() {
        closed = true
    }

    companion object {
        private const val TAG = "FingerprintMonitor"
        private const val DUMPSYS_INTERVAL_MS = 1_000L

        internal fun parseFingerprintActive(dumpsysOutput: String): Boolean {
            for (rawLine in dumpsysOutput.lineSequence()) {
                val line = rawLine.trim()
                if (line.startsWith("Current operation:", ignoreCase = true) ||
                    line.startsWith("Fps state:", ignoreCase = true)
                ) {
                    val value = line.substringAfter(':').trim()
                    if (value.isNotEmpty() &&
                        value != "0" &&
                        !value.startsWith("0 ") &&
                        !value.startsWith("0(") &&
                        !value.equals("none", ignoreCase = true) &&
                        !value.equals("null", ignoreCase = true) &&
                        !value.equals("idle", ignoreCase = true) &&
                        !value.equals("STATE_IDLE", ignoreCase = true)
                    ) {
                        return true
                    }
                }
            }
            return false
        }
    }
}
