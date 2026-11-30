package com.slideindex.app.ui

import com.slideindex.app.settings.SettingsModule
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 备份导入弹窗的模块分组守卫。
 *
 * `SETTINGS_MODULE_GROUPS` 是手写列表：新增 [SettingsModule] 却忘了加组时，
 * 备份预览里会有计数、却没有可勾选的行（默认还会被恢复）。这里把“分组必须覆盖
 * 全部枚举且不能重复”变成测试，避免再次静默漂移。
 */
class SettingsModuleGroupCoverageTest {

    @Test
    fun groupsCoverEveryModuleExactlyOnce() {
        val grouped = SETTINGS_MODULE_GROUPS.flatMap { it.modules }
        assertEquals(SettingsModule.entries.toSet(), grouped.toSet())
        assertEquals("同一模块不能在两个分组里重复出现", grouped.size, grouped.toSet().size)
    }
}
