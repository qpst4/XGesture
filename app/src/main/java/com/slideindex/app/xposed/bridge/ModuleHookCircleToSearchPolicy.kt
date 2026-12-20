/*
 * Portions derived from MiCTS (https://github.com/parallelcc/MiCTS)
 * Copyright parallelcc and contributors. Licensed under GPL-3.0.
 * Modified for com.slideindex.app.
 */

package com.slideindex.app.xposed.bridge

import com.slideindex.app.settings.CircleToSearchSettings
import com.slideindex.app.settings.CircleToSearchTriggerService
import org.json.JSONObject

/**
 * 下发给模块进程的即圈即搜设置（配置快照的 `circle_to_search` 段）。
 *
 * 只含模块侧真正会读取的项：默认延迟、异步触发、磁贴延迟由 App 进程消费，不进快照。
 * 缺失旧快照时所有平台 Hook 保持关闭，不用默认值主动接管用户设备。
 */
data class ModuleHookCircleToSearchPolicy(
    val triggerServiceOrdinal: Int = CircleToSearchTriggerService.VIS.ordinal,
    val vibrate: Boolean = false,
    val triggerByLongPressGesture: Boolean = false,
    val triggerByLongPressHome: Boolean = false,
    val deviceSpoof: Boolean = false,
    val spoofManufacturer: String = CircleToSearchSettings.DEFAULT_SPOOF_MANUFACTURER,
    val spoofBrand: String = CircleToSearchSettings.DEFAULT_SPOOF_BRAND,
    val spoofModel: String = CircleToSearchSettings.DEFAULT_SPOOF_MODEL,
    val spoofDevice: String = CircleToSearchSettings.DEFAULT_SPOOF_DEVICE,
) {
    fun toJson(): JSONObject = JSONObject()
        .put(KEY_TRIGGER_SERVICE, triggerServiceOrdinal)
        .put(KEY_VIBRATE, vibrate)
        .put(KEY_GESTURE_TRIGGER, triggerByLongPressGesture)
        .put(KEY_HOME_TRIGGER, triggerByLongPressHome)
        .put(KEY_DEVICE_SPOOF, deviceSpoof)
        .put(KEY_MANUFACTURER, spoofManufacturer)
        .put(KEY_BRAND, spoofBrand)
        .put(KEY_MODEL, spoofModel)
        .put(KEY_DEVICE, spoofDevice)

    companion object {
        private const val KEY_TRIGGER_SERVICE = "trigger_service"
        private const val KEY_VIBRATE = "vibrate"
        private const val KEY_GESTURE_TRIGGER = "gesture_trigger"
        private const val KEY_HOME_TRIGGER = "home_trigger"
        private const val KEY_DEVICE_SPOOF = "device_spoof"
        private const val KEY_MANUFACTURER = "manufacturer"
        private const val KEY_BRAND = "brand"
        private const val KEY_MODEL = "model"
        private const val KEY_DEVICE = "device"

        fun from(settings: CircleToSearchSettings): ModuleHookCircleToSearchPolicy =
            ModuleHookCircleToSearchPolicy(
                triggerServiceOrdinal = settings.triggerService.ordinal,
                vibrate = settings.vibrate,
                triggerByLongPressGesture = settings.triggerByLongPressGesture,
                triggerByLongPressHome = settings.triggerByLongPressHome,
                deviceSpoof = settings.deviceSpoof,
                spoofManufacturer = settings.spoofManufacturer,
                spoofBrand = settings.spoofBrand,
                spoofModel = settings.spoofModel,
                spoofDevice = settings.spoofDevice,
            )

        fun fromJson(json: JSONObject?): ModuleHookCircleToSearchPolicy {
            if (json == null) return ModuleHookCircleToSearchPolicy()
            return ModuleHookCircleToSearchPolicy(
                triggerServiceOrdinal = json.optInt(KEY_TRIGGER_SERVICE, CircleToSearchTriggerService.VIS.ordinal),
                vibrate = json.optBoolean(KEY_VIBRATE, false),
                triggerByLongPressGesture = json.optBoolean(KEY_GESTURE_TRIGGER, false),
                triggerByLongPressHome = json.optBoolean(KEY_HOME_TRIGGER, false),
                deviceSpoof = json.optBoolean(KEY_DEVICE_SPOOF, false),
                spoofManufacturer = json.optString(KEY_MANUFACTURER, CircleToSearchSettings.DEFAULT_SPOOF_MANUFACTURER),
                spoofBrand = json.optString(KEY_BRAND, CircleToSearchSettings.DEFAULT_SPOOF_BRAND),
                spoofModel = json.optString(KEY_MODEL, CircleToSearchSettings.DEFAULT_SPOOF_MODEL),
                spoofDevice = json.optString(KEY_DEVICE, CircleToSearchSettings.DEFAULT_SPOOF_DEVICE),
            )
        }
    }
}
