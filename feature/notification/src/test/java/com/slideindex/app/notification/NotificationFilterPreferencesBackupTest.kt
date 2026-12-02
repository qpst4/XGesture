package com.slideindex.app.notification

import android.app.Application
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Modifier

/**
 * 通知过滤偏好的备份编解码守卫。
 *
 * 它和主 DataStore 分开存，靠手写 JSON 编解码。新增设置字段却忘了同步 codec 时，
 * 用户恢复备份后就少一项——这里用“数据类字段 == JSON key 集合”把遗漏变成红灯。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class NotificationFilterPreferencesBackupTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `backup json covers every settings field`() = runBlocking {
        val prefs = NotificationFilterPreferences(context)
        val keys = JSONObject(prefs.exportRawJson()).keys().asSequence().toSet()
        val fields = NotificationFilterSettings::class.java.declaredFields
            .filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) }
            .map { it.name }
            .toSet()
        assertEquals(
            "备份 JSON 字段与 NotificationFilterSettings 不一致：新增字段要同步 exportRawJson / importRawJson",
            fields,
            keys,
        )
    }

    @Test
    fun `import applies history settings`() = runBlocking {
        val prefs = NotificationFilterPreferences(context)
        prefs.importRawJson(
            """{"notificationHistoryEnabled":false,"notificationHistoryMaxCount":120,"groupHistoryByApp":true}""",
        ).getOrThrow()
        val restored = withTimeout(5_000) {
            prefs.settings.first { it.notificationHistoryMaxCount == 120 }
        }
        assertFalse(restored.notificationHistoryEnabled)
        assertTrue(restored.groupHistoryByApp)
    }
}
