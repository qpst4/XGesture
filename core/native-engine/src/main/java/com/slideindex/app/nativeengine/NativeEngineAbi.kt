package com.slideindex.app.nativeengine

import android.os.Build

/**
 * Resolves the preferred native library ABI for the current device.
 *
 * Defaults to [ARM64_V8A] when running outside Android (e.g. JVM unit tests where
 * [Build.SUPPORTED_ABIS] is empty) so existing behavior is preserved.
 */
object NativeEngineAbi {
    const val ARM64_V8A = "arm64-v8a"
    const val ARMEABI_V7A = "armeabi-v7a"

    val SUPPORTED_ENGINE_ABIS = listOf(ARM64_V8A, ARMEABI_V7A)

    fun current(): String = selectPreferredAbi(
        runCatching { Build.SUPPORTED_ABIS }.getOrNull(),
    )

    internal fun selectPreferredAbi(deviceAbis: Array<String>?): String {
        if (deviceAbis.isNullOrEmpty()) return ARM64_V8A
        return deviceAbis.firstOrNull { it in SUPPORTED_ENGINE_ABIS } ?: ARM64_V8A
    }
}
