package com.slideindex.app.settings

import kotlinx.serialization.Serializable

@Serializable
data class SettingsBackupDocument(
    val formatVersion: Int,
    val exportedAtEpochMs: Long,
    val appVersionName: String,
    val preferences: List<SettingsPreferenceEntry>,
    /**
     * 这份备份**只包含**这些模块（`SettingsModule.id`）。空 = 全量备份（旧文件也是空）。
     *
     * 只用于提示与兼容：导入时一律以文件里实际存在的键为准，
     * 不能仅凭这个字段就认定「某模块被备份过」。
     */
    val includedModules: List<String> = emptyList(),
    val otpRecordsJson: String? = null,
    val notificationHistoryJson: String? = null,
    val notificationFilterRulesJson: String? = null,
    val notificationFilterPreferencesJson: String? = null,
    val otpAutoFillStatsJson: String? = null,
    val shellOutputHistoryJson: String? = null,
    val searchPanelHistoryJson: String? = null,
    /**
     * 全局触控（多指手势）的开关、键盘策略、避边开关与宽度、手势条目；存在独立
     * SharedPreferences 里。触摸协议 / 触摸设备跟驱动绑定，刻意不导出，导入时保留当前值。
     */
    val multiTouchGestureJson: String? = null,
    /**
     * 主 DataStore 之外的独立存储（宏、剪贴板历史、stash_meta、动作自定义名/图标等）。
     *
     * key = [SettingsBackupExternalStore.id]，value 由各存储自己编码（JSON / 原文）。
     * 旧版本读不到这个字段时按空处理；新版本对空 map 不做任何覆盖。
     */
    val externalStores: Map<String, String> = emptyMap(),
)

@Serializable
data class SensitiveBackupSections(
    val otpRecordsJson: String? = null,
    val notificationHistoryJson: String? = null,
    val notificationFilterRulesJson: String? = null,
    val notificationFilterPreferencesJson: String? = null,
    val otpAutoFillStatsJson: String? = null,
    val shellOutputHistoryJson: String? = null,
    val searchPanelHistoryJson: String? = null,
    /** 全局触控（多指手势）的开关、条目与手绘轨迹。 */
    val multiTouchGestureJson: String? = null,
    val includeDirectories: Boolean = false,
    /** 主 DataStore 之外的独立存储；见 [SettingsBackupExternalStore]。 */
    val externalStores: Map<String, String> = emptyMap(),
) {
    val hasAny: Boolean
        get() = includeDirectories ||
            externalStores.isNotEmpty() ||
            listOf(
                otpRecordsJson,
                notificationHistoryJson,
                notificationFilterRulesJson,
                notificationFilterPreferencesJson,
                otpAutoFillStatsJson,
                shellOutputHistoryJson,
                searchPanelHistoryJson,
                multiTouchGestureJson,
            ).any { !it.isNullOrBlank() }
}

data class SettingsBackupImportResult(
    val preferencesImported: Int,
    val sensitive: SensitiveBackupSections,
    val importedClipboardDirectory: Boolean = false,
    val importedShareImageOcrHistoryDirectory: Boolean = false,
    val importedCloudLlmConfig: Boolean = false,
)

@Serializable
data class SettingsPreferenceEntry(
    val key: String,
    val type: String,
    val value: String,
    val values: List<String> = emptyList(),
)
