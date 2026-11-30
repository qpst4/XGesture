package com.slideindex.app.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 独立 DataStore 备份编解码的往返测试。
 *
 * 链接分发、快捷菜单、更新检查都把整份 DataStore 交给它；类型漏一种或 clear 前写值
 * 都会让“恢复后雷达/浏览器顺序丢一半”这类问题重新出现。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class DataStorePreferencesBackupCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var store: DataStore<Preferences>

    @Before
    fun setUp() {
        store = PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.root, "test.preferences_pb") },
        )
    }

    @Test
    fun exportThenImport_restoresEverySupportedType() = runBlocking {
        val booleanKey = booleanPreferencesKey("b")
        val intKey = intPreferencesKey("i")
        val longKey = longPreferencesKey("l")
        val floatKey = floatPreferencesKey("f")
        val stringKey = stringPreferencesKey("s")
        val setKey = stringSetPreferencesKey("set")

        store.edit { prefs ->
            prefs[booleanKey] = true
            prefs[intKey] = 7
            prefs[longKey] = 9_000_000_000L
            prefs[floatKey] = 1.5f
            prefs[stringKey] = "hello"
            prefs[setKey] = setOf("a", "b")
        }

        val raw = DataStorePreferencesBackupCodec.export(store.data.first())

        store.edit { it.clear() }
        DataStorePreferencesBackupCodec.import(store, raw)

        val restored = store.data.first()
        assertEquals(true, restored[booleanKey])
        assertEquals(7, restored[intKey])
        assertEquals(9_000_000_000L, restored[longKey])
        assertEquals(1.5f, restored[floatKey])
        assertEquals("hello", restored[stringKey])
        assertEquals(setOf("a", "b"), restored[setKey])
    }
}
