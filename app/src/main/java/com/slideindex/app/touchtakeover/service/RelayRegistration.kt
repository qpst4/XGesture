package com.slideindex.app.touchtakeover.service

import android.view.InputDevice
import android.view.MotionEvent

internal object RelayRegistration {
    fun prefix(session: Long): String = "XGesture Relay ${java.lang.Long.toHexString(session)} "

    fun matches(device: InputDevice?, session: Long): Boolean {
        if (device == null || session == 0L) return false
        val name = device.name ?: return false
        if (!name.startsWith(prefix(session))) return false
        if (!device.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)) return false
        val xRange = device.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_TOUCHSCREEN)
            ?: return false
        val yRange = device.getMotionRange(MotionEvent.AXIS_Y, InputDevice.SOURCE_TOUCHSCREEN)
            ?: return false
        if (xRange.min >= xRange.max || yRange.min >= yRange.max) return false
        val enabled = runCatching {
            val method = InputDevice::class.java.getMethod("isEnabled")
            method.invoke(device) as? Boolean ?: true
        }.getOrDefault(true)
        return enabled
    }
}
