package com.slideindex.app.shortcuts

import android.app.Application
import android.content.Context
import com.slideindex.app.settings.PrivilegeMode
import com.slideindex.app.ui.ShortcutTestMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 快捷方式数据源模式的 round-trip。
 *
 * 这份 prefs 里还有“固化记录”，那是**刻意**不备份的（见 `DynamicShortcutsManager` 的注释）；
 * 这里只锁“可备份的那两项别漏”。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class DynamicShortcutsBackupTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `source modes survive export and import`() {
        DynamicShortcutsManager.setTestMode(context, ShortcutTestMode.DYNAMIC)
        DynamicShortcutsManager.setPrivilegeSubMode(context, PrivilegeMode.ROOT)
        val raw = DynamicShortcutsManager.exportBackupJson(context)

        DynamicShortcutsManager.setTestMode(context, ShortcutTestMode.STATIC)
        DynamicShortcutsManager.setPrivilegeSubMode(context, PrivilegeMode.SHIZUKU)
        DynamicShortcutsManager.importBackupJson(context, raw)

        assertEquals(ShortcutTestMode.DYNAMIC, DynamicShortcutsManager.getTestMode(context))
        assertEquals(PrivilegeMode.ROOT, DynamicShortcutsManager.getPrivilegeSubMode(context))
    }
}
