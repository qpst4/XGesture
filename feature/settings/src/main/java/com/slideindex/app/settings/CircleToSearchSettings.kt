/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.settings

import android.annotation.SuppressLint
import android.content.res.Resources
import android.os.Build

/**
 * 设置项移植自 MiCTS（https://github.com/parallelcc/MiCTS，GPL-3.0）。
 * 即圈即搜动作的 MiCTS 设置项。
 *
 * 与 MiCTS 的 `XposedConfig` / `AppConfig` 对应；设置存进主 DataStore，随主设置备份自动往返。
 * 模块真正需要的字段再投影到 `ModuleHookCircleToSearchPolicy` 快照，由现有 LSPosed 配置通道下发。
 */
data class CircleToSearchSettings(
    val defaultTriggerDelayMs: Long = 0L,
    val tileTriggerDelayMs: Long = 400L,
    val vibrate: Boolean = false,
    val asyncTrigger: Boolean = false,
    val triggerService: CircleToSearchTriggerService = CircleToSearchTriggerService.VIS,
    val triggerByLongPressGesture: Boolean = false,
    val triggerByLongPressHome: Boolean = false,
    val deviceSpoof: Boolean = true,
    val spoofManufacturer: String = "Google",
    val spoofBrand: String = "google",
    val spoofModel: String = "Pixel 9 Pro",
    val spoofDevice: String = "caiman",
) {
    fun normalized(): CircleToSearchSettings {
        val service = triggerService.takeIf { it.isSupported() } ?: CircleToSearchTriggerService.default()
        return copy(
            defaultTriggerDelayMs = normalizeDelay(defaultTriggerDelayMs),
            tileTriggerDelayMs = normalizeDelay(tileTriggerDelayMs),
            triggerService = service,
        )
    }

    companion object {
        const val TRIGGER_DELAY_MIN_MS = 0L
        const val TRIGGER_DELAY_MAX_MS = 2000L
        const val TRIGGER_DELAY_STEP_MS = 50L

        const val DEFAULT_SPOOF_MANUFACTURER = "Google"
        const val DEFAULT_SPOOF_BRAND = "google"
        const val DEFAULT_SPOOF_MODEL = "Pixel 9 Pro"
        const val DEFAULT_SPOOF_DEVICE = "caiman"

        /** MiCTS 的默认值在读取时按厂商决定是否开启平台手势入口。 */
        fun defaultsForDevice(
            manufacturer: String? = Build.MANUFACTURER,
        ): CircleToSearchSettings = CircleToSearchSettings(
            triggerService = CircleToSearchTriggerService.default(),
            triggerByLongPressGesture = manufacturer == "Xiaomi",
            triggerByLongPressHome = manufacturer == "Xiaomi" || manufacturer == "meizu",
        )

        fun normalizeDelay(valueMs: Long): Long {
            val clamped = valueMs.coerceIn(TRIGGER_DELAY_MIN_MS, TRIGGER_DELAY_MAX_MS)
            val stepsFromMin = (clamped - TRIGGER_DELAY_MIN_MS + TRIGGER_DELAY_STEP_MS / 2) /
                TRIGGER_DELAY_STEP_MS
            return (TRIGGER_DELAY_MIN_MS + stepsFromMin * TRIGGER_DELAY_STEP_MS)
                .coerceIn(TRIGGER_DELAY_MIN_MS, TRIGGER_DELAY_MAX_MS)
        }
    }
}

/** MiCTS `TriggerService` 的对应类型；枚举顺序必须保持 VIS、CSHelper、CSService。 */
enum class CircleToSearchTriggerService(val displayName: String) {
    VIS("VIS"),
    CS_HELPER("CSHelper"),
    CS_SERVICE("CSService"),
    ;

    fun isSupported(): Boolean = this in supportedServices

    @SuppressLint("DiscouragedApi")
    private fun detectSupported(): Boolean = when (this) {
        VIS -> true
        CS_HELPER -> runCatching {
            Resources.getSystem().getIdentifier(
                "config_defaultContextualSearchKey",
                "string",
                "android",
            ) != 0
        }.getOrDefault(false)
        CS_SERVICE -> runCatching {
            Class.forName("android.app.contextualsearch.ContextualSearchManager")
            true
        }.getOrDefault(false)
    }

    companion object {
        /** 设备能力在一次进程生命周期内不变；设置快照每次解析都会读，避免反复查资源/类。 */
        private val supportedServices: List<CircleToSearchTriggerService> by lazy {
            entries.filter { it.detectSupported() }
        }

        fun supported(): List<CircleToSearchTriggerService> = supportedServices

        fun default(): CircleToSearchTriggerService = supported().lastOrNull() ?: VIS

        fun fromOrdinal(ordinal: Int?): CircleToSearchTriggerService? =
            entries.getOrNull(ordinal ?: -1)
    }
}
