package com.slideindex.app.settings

internal object SettingsBackupPaths {
    const val VLM_OCR_CONFIG_JSON = "vlm_ocr_config.json"

    val ALWAYS_BACKUP_DIRS = listOf(
        "search_icons",
        "shell_icons",
        "shortcut_icons",
        "shortcut_images",
        "float_ball_assets",
        "stash",
        // 悬浮球「自定义手势」：GestureStore 二进制 + 元数据 JSON。
        "fooView",
        // 动作/应用自定义图标。
        "action_icons",
        // 快捷轮盘 / 圆环槽位自定义图标。
        "quick_wheel_icons",
        "fv_slot_icons",
        // 链接分发规则的自定义头像。
        "link_rule_icons",
        // 待办条目的图片、语音附件。
        "todo_images",
        "todo_audio",
        // 注入文本附件：通过选择文件/长按转换得到的文件内置备份。
        "inject_text_files",
    )

    val SENSITIVE_BACKUP_DIRS = listOf(
        "clipboard",
        "share_image_ocr_history",
    )

    private val LEGACY_DIR_ALIASES = mapOf(
        "search_engine_icons" to "search_icons",
    )

    fun dirsForExport(includeSensitiveDirectories: Boolean): List<String> =
        buildList {
            addAll(ALWAYS_BACKUP_DIRS)
            if (includeSensitiveDirectories) {
                addAll(SENSITIVE_BACKUP_DIRS)
            }
        }

    fun isBackupPath(name: String): Boolean {
        val normalized = normalizeEntryPath(name)
        return (ALWAYS_BACKUP_DIRS + SENSITIVE_BACKUP_DIRS).any { dir ->
            normalized == dir || normalized.startsWith("$dir/")
        }
    }

    fun normalizeEntryPath(name: String): String {
        for ((legacy, current) in LEGACY_DIR_ALIASES) {
            if (name == legacy || name.startsWith("$legacy/")) {
                return name.replaceFirst(legacy, current)
            }
        }
        return name
    }

    fun topLevelDir(name: String): String? {
        val normalized = normalizeEntryPath(name)
        return (ALWAYS_BACKUP_DIRS + SENSITIVE_BACKUP_DIRS).firstOrNull { dir ->
            normalized == dir || normalized.startsWith("$dir/")
        }
    }
}
