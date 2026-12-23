package com.slideindex.app.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * 设置存储的 schema 版本与迁移表。
 *
 * **为什么需要**：过去的格式演进靠一堆 `*_MIGRATED` 布尔键各自守一次性逻辑
 * （键散在 [SettingsPreferenceKeys]、顺序散在 `SettingsRepository.init`）。
 * 加一个键就得再加一个标记、再挑一个执行位置，顺序错了会互相覆盖。
 * 这里把"版本号 + 有序迁移表"作为唯一入口：
 *
 * - 每次启动读 `settings_schema_version`（缺省 0）；
 * - 依次执行 `version > 当前版本` 的迁移；
 * - 全部成功后写入 [CURRENT_VERSION]。
 *
 * **新增一次格式变更的做法**：
 * 1. 在 [all] 末尾追加 `Migration(CURRENT_VERSION + 1) { prefs -> ... }`；
 * 2. 把 `CURRENT_VERSION` 加一；
 * 3. 单测覆盖 `pending(fromVersion)` 的筛选与顺序。
 *
 * 迁移必须**幂等**且**同步**（只做 Preferences 读写，不要在里面发起 IO）：中途失败时版本号不会前进，下次启动会整批重跑。
 */
internal object SettingsSchemaMigrations {

    /** 当前 schema 版本；每次新增迁移都必须同步加一。 */
    const val CURRENT_VERSION = 5

    /** 旧「隐藏快捷方式角标」键，只在 v5 反转迁移里读取一次。 */
    private val legacyHideShortcutBadge = booleanPreferencesKey("hide_shortcut_badge")

    class Migration(
        val version: Int,
        val block: (MutablePreferences) -> Unit,
    )

    /**
     * 有序迁移表。
     *
     * 既有的一次性修复（旧剪贴板键清理、FV 环启动器键迁移等）仍在 `SettingsRepository.init`
     * 里按原顺序执行，行为不变；后续新增的格式变更一律进这张表。
     */
    val all: List<Migration> = listOf(
        Migration(2) { prefs -> dropLegacyClipboardHistoryFloatHandleWidth(prefs) },
        Migration(3) { prefs ->
            if (prefs[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_COUNT] == 3) {
                prefs[SettingsPreferenceKeys.DRAG_DROP_FLOW_RING_COUNT] = 1
            }
        },
        Migration(4) { prefs ->
            // 浮动剪贴板总开关已移除、功能强制开启。旧数据里关掉总开关的用户，
            // 当时意图是「不要任何自动弹窗」；迁移成关闭键盘自动显示，手势入口不受影响。
            if (prefs[SettingsPreferenceKeys.LEGACY_CLIPBOARD_FLOAT_ENABLED] == false) {
                prefs[SettingsPreferenceKeys.CLIPBOARD_IME_AUTO_SHOW] = false
            }
            prefs.remove(SettingsPreferenceKeys.LEGACY_CLIPBOARD_FLOAT_ENABLED)
        },
        Migration(5) { prefs ->
            // 「隐藏快捷方式角标」改为正向的「快捷方式角标」：旧值取反搬进新键。
            val hidden = prefs[legacyHideShortcutBadge]
            if (hidden != null) {
                if (prefs[SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE] == null) {
                    prefs[SettingsPreferenceKeys.SHOW_SHORTCUT_BADGE] = !hidden
                }
                prefs.remove(legacyHideShortcutBadge)
            }
        },
    )

    /**
     * 剪贴历史贴边手柄宽度：旧键是 int（v1.10.x 起就有），新代码改用 float 的 `_v2` 键。
     *
     * 同名换类型会让 DataStore 在**读**的时候抛 `ClassCastException: Integer cannot be cast to Float`
     * —— 真机故障：升级后一启动就崩，无障碍服务被系统记成 crashed，所有浮层挂不上。
     *
     * **旧值不沿用**：旧量程 24..50dp 与新版 5..14dp 完全不重叠，任何换算都是猜：
     * 按相对位置会把"旧版最细 24dp"推成"新版最细 5dp"（比原来细一大截），
     * 直接钳位又会把"最细"推成"最粗"。所以只删旧键，外观回落到新版默认值，用户想调自己调。
     */
    private fun dropLegacyClipboardHistoryFloatHandleWidth(prefs: MutablePreferences) {
        // 只按名字删：这条记录可能是 int（历史版本），也可能被旧备份还原成别的类型，
        // 不带类型的 remove 才不会在读值时抛 CCE。
        prefs.remove(SettingsPreferenceKeys.LEGACY_CLIPBOARD_HISTORY_FLOAT_HANDLE_WIDTH_DP)
    }

    /** 需要从 [fromVersion] 升级到 [CURRENT_VERSION] 时，按版本号升序执行的迁移。 */
    fun pending(fromVersion: Int): List<Migration> =
        all.filter { it.version > fromVersion }.sortedBy { it.version }
}
