package com.slideindex.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份登记表的守卫。
 *
 * 备份“漏一项”不会编译失败，也不会崩，只会让用户恢复后少一个开关。所以这里把
 * 登记表本身的不变量钉死：
 * - 可备份的存储必须给出物理名（脚本靠它和源码对账）；
 * - 不备份的存储必须写明可验证理由，且不能和可备份的存储重名；
 * - 2026-12 补的三项（移动屏幕 / 亮度面板 / 快捷轮盘提示）回归锁。
 */
class SettingsStorageAuditTest {

    @Test
    fun `every backup store declares a storage name`() {
        val missing = SettingsBackupExternalStore.entries.filter { it.storageName.isBlank() }
        assertTrue("以下备份存储没有 storageName：$missing", missing.isEmpty())
    }

    @Test
    fun `audit entries are unique and never empty`() {
        val names = SettingsStorageAudit.entries.map { it.name }
        assertEquals("SettingsStorageAudit 里有重复登记", names.size, names.toSet().size)
        assertTrue("SettingsStorageAudit 为空", SettingsStorageAudit.entries.isNotEmpty())
    }

    @Test
    fun `every never storage explains itself`() {
        val silent = SettingsStorageAudit.entries.filter {
            it.policy == SettingsStoragePolicy.NEVER && it.reason.length < 4
        }
        assertTrue("以下不备份存储没有写理由：$silent", silent.isEmpty())
    }

    @Test
    fun `audit never duplicates a backup store`() {
        val backupNames = SettingsBackupExternalStore.entries.map { it.storageName }.toSet()
        val overlap = SettingsStorageAudit.entries.filter { it.name in backupNames }
        assertTrue("以下存储在两张表里都出现，语义打架：$overlap", overlap.isEmpty())
    }

    @Test
    fun `stores missed by the 2026-12 audit are registered`() {
        val moveScreen = SettingsBackupExternalStore.MOVE_SCREEN
        assertEquals(SettingsModule.EDGE_GESTURE, moveScreen.module)
        assertEquals("move_screen", moveScreen.storageName)

        val brightnessPanel = SettingsBackupExternalStore.BRIGHTNESS_ADJUST_PANEL
        assertEquals(SettingsModule.GENERAL, brightnessPanel.module)
        assertEquals("brightness_adjust_panel", brightnessPanel.storageName)

        val quickWheelHint = SettingsBackupExternalStore.QUICK_WHEEL_HINT
        assertEquals(SettingsModule.QUICK_WHEEL, quickWheelHint.module)
        assertEquals("quick_wheel_hint", quickWheelHint.storageName)
    }

    @Test
    fun `device bound and derived stores are explicitly excluded`() {
        val never = SettingsStorageAudit.entries
            .filter { it.policy == SettingsStoragePolicy.NEVER }
            .map { it.name }
            .toSet()
        assertTrue("媒体投影授权应明确不备份", "media_projection_store" in never)
        assertTrue("服务开关镜像应明确不备份", "gesture_service_enabled_mirror" in never)
        assertTrue("临时免打扰应明确不备份", "timed_dnd_state" in never)
    }
}
