package com.slideindex.app.touchtakeover.service

import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent

/**
 * 针对中继设备（`XGesture Relay <hex> `）精准注入 ACTION_CANCEL（WAIT_FOR_FINISH），
 * 用于已转发给系统的触摸需要同步取消的场景。
 */
internal class RelayCancellationInjector {
    private class InputApi {
        val manager: Any = Class.forName("android.hardware.input.IInputManager\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(
                null,
                Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String::class.java)
                    .invoke(null, "input"),
            )!!
        val inject = Class.forName("android.hardware.input.IInputManager")
            .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        val setDisplay = InputEvent::class.java
            .getMethod("setDisplayId", Int::class.javaPrimitiveType)
    }

    private val api by lazy { InputApi() }

    fun synchronize(session: Long, displayId: Int, pointerIds: IntArray): Boolean {
        val relayDevice = findRelayDevice(session) ?: return false
        val ids = if (pointerIds.isEmpty()) intArrayOf(0) else pointerIds
        val props = Array(ids.size) { idx ->
            MotionEvent.PointerProperties().apply {
                id = ids[idx]
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(ids.size) {
            MotionEvent.PointerCoords().apply {
                x = 0f
                y = 0f
                pressure = 0f
                size = 0f
            }
        }
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(
            now,
            now,
            MotionEvent.ACTION_CANCEL,
            ids.size,
            props,
            coords,
            0,
            0,
            1f,
            1f,
            relayDevice.id,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
        )
        val identity = Binder.clearCallingIdentity()
        return try {
            val targetDisplay = runCatching {
                val assoc = InputDevice::class.java.getMethod("getAssociatedDisplayId")
                    .invoke(relayDevice) as? Int ?: -1
                if (assoc >= 0) assoc else displayId.coerceAtLeast(0)
            }.getOrDefault(displayId.coerceAtLeast(0))
            api.setDisplay.invoke(event, targetDisplay)
            api.inject.invoke(api.manager, event, 2 /* WAIT_FOR_FINISH */) as? Boolean ?: false
        } catch (error: Throwable) {
            Log.w(TAG, "inject ACTION_CANCEL failed: ${error.message}")
            false
        } finally {
            event.recycle()
            Binder.restoreCallingIdentity(identity)
        }
    }

    private fun findRelayDevice(session: Long): InputDevice? {
        val ids = runCatching { InputDevice.getDeviceIds() }.getOrDefault(IntArray(0))
        for (id in ids) {
            val dev = runCatching { InputDevice.getDevice(id) }.getOrNull() ?: continue
            if (RelayRegistration.matches(dev, session)) return dev
        }
        return null
    }

    private companion object {
        const val TAG = "RelayCancelInjector"
    }
}
