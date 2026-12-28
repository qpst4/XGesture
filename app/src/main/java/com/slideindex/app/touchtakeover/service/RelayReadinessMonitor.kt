package com.slideindex.app.touchtakeover.service

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Display
import android.view.InputDevice
import java.io.Closeable

/**
 * 校验中继虚拟触摸屏是否已被系统 InputManager 正确识别与启用。
 *
 * 只有在确认中继设备就绪（名称、SOURCE_TOUCHSCREEN、X/Y 范围、isEnabled、显示器路由全部通过）
 * 后才通知原生层 `setRelayRegistered(session, true)`；原生层绝不在未就绪时执行 EVIOCGRAB。
 */
internal class RelayReadinessMonitor(
    private val context: Context?,
    private val session: Long,
    private val sourceDeviceId: Int,
    private val detectedDisplayId: Int,
    private val onStatusChanged: (Boolean, String) -> Unit = { _, _ -> },
) : Closeable {
    private val thread = HandlerThread("xgesture-relay-ready").apply { start() }
    private val handler = Handler(thread.looper)

    @Volatile
    private var closed = false

    @Volatile
    private var lastRegistered = false

    @Volatile
    private var associatedDescriptor: String? = null

    private var retryDelayMs = 200L

    private val inputManager: InputManager? =
        context?.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val displayManager: DisplayManager? =
        context?.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager

    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = scheduleScan(50L)
        override fun onInputDeviceRemoved(deviceId: Int) = scheduleScan(50L)
        override fun onInputDeviceChanged(deviceId: Int) = scheduleScan(50L)
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = scheduleScan(100L)
        override fun onDisplayRemoved(displayId: Int) = scheduleScan(100L)
        override fun onDisplayChanged(displayId: Int) = scheduleScan(100L)
    }

    private val scanRunnable = Runnable { performScan() }

    init {
        runCatching { inputManager?.registerInputDeviceListener(inputListener, handler) }
        runCatching { displayManager?.registerDisplayListener(displayListener, handler) }
        scheduleScan(100L)
    }

    fun refresh() {
        if (!closed) {
            retryDelayMs = 200L
            scheduleScan(0L)
        }
    }

    private fun scheduleScan(delayMs: Long) {
        if (closed) return
        handler.removeCallbacks(scanRunnable)
        handler.postDelayed(scanRunnable, delayMs)
    }

    private fun performScan() {
        if (closed) return
        val deviceIds = runCatching { InputDevice.getDeviceIds() }.getOrDefault(IntArray(0))
        var matchedDevice: InputDevice? = null
        for (id in deviceIds) {
            val dev = runCatching { InputDevice.getDevice(id) }.getOrNull() ?: continue
            if (RelayRegistration.matches(dev, session)) {
                matchedDevice = dev
                break
            }
        }

        if (matchedDevice == null) {
            publish(false, "waiting-relay-device")
            val next = retryDelayMs
            retryDelayMs = (retryDelayMs * 2).coerceAtMost(5_000L)
            scheduleScan(next)
            return
        }

        val routingResult = verifyAndBindDisplay(matchedDevice)
        if (!routingResult.first) {
            publish(false, routingResult.second)
            val next = retryDelayMs
            retryDelayMs = (retryDelayMs * 2).coerceAtMost(5_000L)
            scheduleScan(next)
            return
        }

        retryDelayMs = 200L
        publish(true, routingResult.second)
    }

    private fun verifyAndBindDisplay(relayDevice: InputDevice): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < 35) {
            return true to "default-routing"
        }
        val dm = displayManager ?: return true to "no-display-manager"
        val displays = runCatching { dm.displays }.getOrDefault(emptyArray())
        val targetDisplayId = resolveTargetDisplayId()
        if (displays.size <= 1) {
            val relayAssoc = getAssociatedDisplayId(relayDevice)
            val ok = (targetDisplayId <= 0) && (relayAssoc <= 0)
            return ok to "single-display(target=$targetDisplayId,relay=$relayAssoc)"
        }

        val targetDisplay = displays.firstOrNull { it.displayId == targetDisplayId }
            ?: displays.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
            ?: return false to "target-display-missing"
        val uniqueId = getDisplayUniqueId(targetDisplay) ?: return true to "no-unique-id"
        val descriptor = relayDevice.descriptor
        if (descriptor.isNullOrBlank()) return false to "relay-no-descriptor"

        val relayAssoc = getAssociatedDisplayId(relayDevice)
        if (relayAssoc == targetDisplay.displayId) {
            return true to "multi-display-bound(${targetDisplay.displayId})"
        }
        val added = RelayDisplayAssociation.addAssociation(descriptor, uniqueId)
        if (added) {
            associatedDescriptor = descriptor
            return true to "multi-display-associated(${targetDisplay.displayId})"
        }
        return (relayAssoc <= 0 && targetDisplay.displayId == Display.DEFAULT_DISPLAY) to
            "multi-display-fallback(assoc=$relayAssoc)"
    }

    private fun resolveTargetDisplayId(): Int {
        if (detectedDisplayId >= 0) return detectedDisplayId
        if (sourceDeviceId > 0) {
            val src = runCatching { InputDevice.getDevice(sourceDeviceId) }.getOrNull()
            val assoc = src?.let(::getAssociatedDisplayId) ?: -1
            if (assoc >= 0) return assoc
        }
        return Display.DEFAULT_DISPLAY
    }

    private fun getAssociatedDisplayId(device: InputDevice): Int = runCatching {
        InputDevice::class.java.getMethod("getAssociatedDisplayId").invoke(device) as? Int ?: -1
    }.getOrDefault(-1)

    private fun getDisplayUniqueId(display: Display): String? = runCatching {
        Display::class.java.getMethod("getUniqueId").invoke(display) as? String
    }.getOrNull()

    private fun publish(registered: Boolean, detail: String) {
        if (closed) return
        if (registered != lastRegistered) {
            lastRegistered = registered
            Log.i(TAG, "Relay readiness session=$session registered=$registered ($detail)")
            TouchTakeoverNative.nativeSetRelayRegistered(session, registered)
        }
        onStatusChanged(registered, detail)
    }

    override fun close() {
        if (closed) return
        closed = true
        handler.removeCallbacksAndMessages(null)
        runCatching { inputManager?.unregisterInputDeviceListener(inputListener) }
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        associatedDescriptor?.let { RelayDisplayAssociation.removeAssociation(it) }
        associatedDescriptor = null
        if (lastRegistered) {
            lastRegistered = false
            TouchTakeoverNative.nativeSetRelayRegistered(session, false)
        }
        thread.quitSafely()
    }

    private companion object {
        const val TAG = "RelayReadiness"
    }
}
