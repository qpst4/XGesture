package com.slideindex.app.touchtakeover.service

import android.os.IBinder
import android.util.Log
import java.io.Closeable

/**
 * 200ms 轮询屏幕亮灭、锁屏与指纹状态：任一条件不满足即立刻 `nativeSetGrabAllowed(false)`。
 * 构造时先强制置 false，退出时同样强制置 false，确保绝不残留抓取状态。
 */
internal class RelayScreenMonitor(
    private val onStateChanged: (Boolean, Boolean, String) -> Unit = { _, _, _ -> },
) : Closeable {
    private val fingerprintMonitor = FingerprintStateMonitor()

    @Volatile
    private var closed = false

    @Volatile
    private var grabEnabled = true

    @Volatile
    private var lastAllowed = false

    private val powerManager: Any? by lazy { getSystemService("power", "android.os.IPowerManager\$Stub") }
    private val windowManager: Any? by lazy { getSystemService("window", "android.view.IWindowManager\$Stub") }

    private val worker: Thread

    init {
        TouchTakeoverNative.nativeSetGrabAllowed(false)
        worker = Thread({ pollLoop() }, "xgesture-relay-screen").apply {
            isDaemon = true
            start()
        }
    }

    fun setGrabEnabled(enabled: Boolean) {
        grabEnabled = enabled
        if (!enabled) {
            publishAllowed(false, "disabled-by-client")
        }
    }

    private fun pollLoop() {
        try {
            while (!closed) {
                refreshOnce()
                try {
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    if (closed) break
                }
            }
        } finally {
            TouchTakeoverNative.nativeSetGrabAllowed(false)
            fingerprintMonitor.close()
        }
    }

    private fun refreshOnce() {
        if (closed) return
        val enabled = grabEnabled
        if (!enabled) {
            publishAllowed(false, "grab-disabled")
            return
        }
        val interactive = isScreenInteractive()
        if (!interactive) {
            publishAllowed(false, "screen-off")
            return
        }
        val keyguardLocked = isKeyguardLocked()
        if (keyguardLocked) {
            publishAllowed(false, "keyguard-locked")
            return
        }
        val fpAllows = fingerprintMonitor.allowsTouchscreenGrab()
        if (!fpAllows) {
            publishAllowed(false, "fingerprint-active")
            return
        }
        publishAllowed(true, "allowed")
    }

    private fun publishAllowed(allowed: Boolean, reason: String) {
        if (allowed != lastAllowed) {
            lastAllowed = allowed
            Log.i(TAG, "setGrabAllowed($allowed) reason=$reason")
            TouchTakeoverNative.nativeSetGrabAllowed(allowed)
        }
        val grabbed = TouchTakeoverNative.nativeIsGrabbed()
        onStateChanged(allowed, grabbed, reason)
    }

    private fun isScreenInteractive(): Boolean {
        val pm = powerManager ?: return false
        return runCatching {
            val zeroArg = pm.javaClass.methods.firstOrNull {
                it.name == "isInteractive" && it.parameterTypes.isEmpty()
            }
            if (zeroArg != null) {
                zeroArg.invoke(pm) as? Boolean ?: false
            } else {
                val oneArg = pm.javaClass.methods.firstOrNull {
                    it.name == "isInteractive" && it.parameterTypes.size == 1
                }
                oneArg?.invoke(pm, 0) as? Boolean ?: false
            }
        }.getOrDefault(false)
    }

    private fun isKeyguardLocked(): Boolean {
        val wm = windowManager ?: return true
        return runCatching {
            wm.javaClass.getMethod("isKeyguardLocked").invoke(wm) as? Boolean ?: true
        }.getOrDefault(true)
    }

    private fun getSystemService(name: String, stubClassName: String): Any? = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, name) as? IBinder
            ?: return@runCatching null
        Class.forName(stubClassName).getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    }.getOrNull()

    override fun close() {
        if (closed) return
        closed = true
        worker.interrupt()
        TouchTakeoverNative.nativeSetGrabAllowed(false)
        fingerprintMonitor.close()
    }

    private companion object {
        const val TAG = "RelayScreenMonitor"
        const val POLL_INTERVAL_MS = 200L
    }
}
