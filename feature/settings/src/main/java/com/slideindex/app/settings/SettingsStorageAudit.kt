package com.slideindex.app.settings

// i18n-ignore-file: 本文件的汉字是存储审计的登记理由（内部元数据，不渲染），不是 UI 文案。
/** `SettingsStorageAudit` 里一条存储的种类。 */
internal enum class SettingsStorageKind {
    PREFS,
    DATASTORE,
    DIRECTORY,
    SQLITE,
}

/** 一个存储不单独备份的原因类型。 */
internal enum class SettingsStoragePolicy {
    /** 不备份：运行态、可重建的镜像 / 缓存，或与设备绑定。 */
    NEVER,

    /** 不单独登记为外部存储：已由 zip 里的专用分区 / 文件覆盖。 */
    COVERED,
}

/**
 * 一条“不备份 / 不单独登记”的存储。
 *
 * @param name 源码里的物理名（prefs 文件名 / DataStore 名 / filesDir 顶层目录名）。
 * @param policy 见 [SettingsStoragePolicy]。
 * @param reason 必须写**可验证**的理由：为什么它不该进备份。禁止写“和 X 保持一致”。
 */
internal data class SettingsStorageEntry(
    val name: String,
    val kind: SettingsStorageKind,
    val policy: SettingsStoragePolicy,
    val reason: String,
)

/**
 * 备份范围的“另一侧”登记表：**不备份**的存储必须在这里出现并写理由。
 *
 * 与 [SettingsBackupExternalStore] 一起构成完整清单：
 * 可备份的进那张表，不备份的进这张表；两边都没有 = 源码扫描直接失败
 * （`scripts/check-backup-coverage.py`）。目录清单仍由 [SettingsBackupPaths] 负责。
 *
 * 判断标准：
 * - 用户能配置、影响行为、重装/换机后仍有意义 → 备份；
 * - 设备相关（触摸设备路径、媒体投影授权）→ 不备份；
 * - 能由已备份数据重建（镜像、缓存、临时锁）→ 不备份；
 * - 已由专用分区覆盖（多指手势 JSON、通知过滤偏好 JSON）→ [SettingsStoragePolicy.COVERED]。
 */
internal object SettingsStorageAudit {
    val entries: List<SettingsStorageEntry> = listOf(
        // —— SharedPreferences：主设置镜像 / 运行态 / 可重建 ——
        SettingsStorageEntry("slide_index_link_history", SettingsStorageKind.DATASTORE, SettingsStoragePolicy.NEVER, "旧版跳转记录迁移源，SQLite 事务提交后移除历史键，备份由 link_dispatch_history.db 提供"),
        SettingsStorageEntry("gesture_service_enabled_mirror", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "服务开关镜像：service_enabled 在主设置里且已备份，启动时重写"),
        SettingsStorageEntry("shake_enabled_mirror", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "摇一摇开关镜像：shake_enabled 在主设置里，启动时重写"),
        SettingsStorageEntry("predictive_back_startup_mirror", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "预测性返回启动镜像：主设置已备份，attachBaseContext 期间重写"),
        SettingsStorageEntry("app_locale_cache", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "语言缓存：主设置 app_ui_language_tag 已备份，启动时按它重建"),
        SettingsStorageEntry("stash_remind_mirror", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "收纳提醒闹钟镜像：提醒本身在 stash_meta 里，恢复后重排"),
        SettingsStorageEntry("stash_remind_snooze_mirror", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "收纳提醒稍后提醒镜像：运行态，恢复后由 stash_meta 重排"),
        SettingsStorageEntry("stash_remind_notified_mirror", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "收纳提醒已通知镜像：运行态，恢复后由 stash_meta 重排"),
        SettingsStorageEntry("remind_pending", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "提醒排程镜像：分钟数→触发时间，到点/取消/开机补排后清空，可由用户重新设置"), // i18n-ignore
        SettingsStorageEntry("drag_file_mirror_records", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "拖放文件临时镜像：每次拖放重建，不是用户设置"),
        SettingsStorageEntry("media_projection_store", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "屏幕录制授权是一次性系统状态，恢复后必须重新授权"),
        SettingsStorageEntry("module_bridge_status", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "LSPosed 模块探测结果：运行时重新探测，跨设备无意义"),
        SettingsStorageEntry("native_engine_migration_notice", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "迁移提示只显示一次，属于设备状态"),
        SettingsStorageEntry("task_switcher_locks", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "任务切换器的用户锁列表：恢复后应跟随当前系统任务重新锁，旧包名列表无意义"),
        SettingsStorageEntry("slide_index_image_editor", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "图片编辑器上次工具/颜色/线宽：可重建的编辑状态，不是设置页选项"),
        SettingsStorageEntry("accessibility_rebind_state", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "无障碍条目改写账本：中断标记有 10 分钟 TTL、写入轨迹只留 12 条，补回或过期即清空，换设备无意义"), // i18n-ignore
        SettingsStorageEntry("toast_history", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "Toast 原文可能含验证码或隐私消息；仅保留当前设备最近 200 条，不参与备份或换机恢复"),

        SettingsStorageEntry("component_float_prefs", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "浮窗尺寸，可重新拖拽设置"), // i18n-ignore
        SettingsStorageEntry("app_launcher_stats", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "应用启动器点击次数与最近打开时间：本地运行态统计，随新设备使用自然重新积累"), // i18n-ignore
        SettingsStorageEntry("dock_recent_apps", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "Dock 最近应用包名缓存：由无障碍前台窗口事件实时积累，跨设备可重建"), // i18n-ignore

        // —— SharedPreferences：已由专用分区覆盖 ——
        SettingsStorageEntry("multitouch_gesture_settings", SettingsStorageKind.PREFS, SettingsStoragePolicy.COVERED, "由备份里的 multiTouchGestureJson 分区覆盖（开关、避边、宽度、条目）"),
        SettingsStorageEntry("vlm_ocr_config", SettingsStorageKind.PREFS, SettingsStoragePolicy.COVERED, "由 zip 内的 vlm_ocr_config.json 覆盖"),

        // —— DataStore ——
        SettingsStorageEntry("slide_index_settings", SettingsStorageKind.DATASTORE, SettingsStoragePolicy.COVERED, "主设置 DataStore：settings.json 的 preferences 全量覆盖"),
        SettingsStorageEntry("timed_dnd_state", SettingsStorageKind.DATASTORE, SettingsStoragePolicy.NEVER, "临时免打扰计时属于运行态，恢复后会自然结束"),
        SettingsStorageEntry("notification_filter_preferences", SettingsStorageKind.DATASTORE, SettingsStoragePolicy.COVERED, "由备份里的 notificationFilterPreferencesJson 分区覆盖"),

        // —— filesDir 顶层目录：可下载 / 日志 / 缓存 ——
        SettingsStorageEntry("native-engine-packs", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "可重新下载的引擎包，体积大且与设备绑定"),
        SettingsStorageEntry("ocr-models", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "可重新下载的 OCR 模型，体积大"),
        SettingsStorageEntry("translate-models", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "可重新下载的翻译模型，体积大"),
        SettingsStorageEntry("diagnostics", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "诊断日志，不是用户设置"),
        SettingsStorageEntry("diagnostic", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "剪贴板读取诊断日志，不是用户设置"),
        SettingsStorageEntry("crashes", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "崩溃日志，不是用户设置"),
        SettingsStorageEntry("download_progress", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "下载进度缓存，可重建"),
        SettingsStorageEntry("carrier_credentials", SettingsStorageKind.PREFS, SettingsStoragePolicy.NEVER, "运营商账号凭据使用本机 Keystore AES-GCM 加密，换机无法解密"),
        SettingsStorageEntry("carrier", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "运营商话费流量查询缓存，可联网重建"),
        SettingsStorageEntry("ai_audio", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "AI 识别测试用的临时录音，只服务当前测试请求，不承载用户设置"),
        SettingsStorageEntry("todo_holidays", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "在线节假日与调休缓存（holiday-cn），可联网重新拉取且离线有内置库兜底"),
        SettingsStorageEntry("catalog", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "models.dev 目录缓存：可联网重新拉取，APK 内置快照兜底"),
        SettingsStorageEntry("magpie", SettingsStorageKind.DIRECTORY, SettingsStoragePolicy.NEVER, "Magpie 官方可执行文件、网关日志/进程号及其独立配置目录；二进制按官方清单校验重下，独立网关数据不纳入应用设置备份"),
    )
}
