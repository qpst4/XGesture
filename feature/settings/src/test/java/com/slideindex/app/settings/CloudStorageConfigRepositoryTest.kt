package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.cloudstorage.WebDavStorageConfig
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CloudStorageConfigRepositoryTest {

    private lateinit var context: Context
    private lateinit var editor: SettingsPreferencesEditor
    private lateinit var repository: CloudStorageConfigRepository

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        editor = SettingsPreferencesEditor(context)
        repository = CloudStorageConfigRepository(editor, context)
        runBlocking { clearCloudSettings() }
    }

    @After
    fun tearDown() {
        runBlocking { clearCloudSettings() }
    }

    private suspend fun clearCloudSettings() {
        editor.edit { prefs ->
            prefs.remove(SettingsPreferenceKeys.CLOUD_STORAGE_SETTINGS_JSON)
        }
    }

    private fun config(id: String, name: String = id) = WebDavStorageConfig(
        id = id,
        displayName = name,
        baseDir = "/cebian",
        server = "https://dav.example.test/dav/",
        username = "user-$id",
        password = "secret-$id",
    )

    @Test
    fun saveExisting_updatesInPlaceAndSwitchesActiveAtomically() = runBlocking {
        repository.saveAndSetActive(config("a"), true).getOrThrow()
        repository.saveAndSetActive(config("b"), true).getOrThrow()

        repository.saveAndSetActive(config("b", name = "B2"), true).getOrThrow()

        val settings = repository.read()
        assertEquals(listOf("a", "b"), settings.configs.map { it.id })
        assertEquals("B2", settings.configs.first { it.id == "b" }.displayName)
        assertEquals("b", settings.activeConfigId)
    }

    @Test
    fun removeUnknownId_failsInsteadOfSilentlySucceeding() = runBlocking {
        repository.saveAndSetActive(config("a"), true).getOrThrow()

        val result = repository.remove("missing-id")

        assertTrue("找不到 id 时必须报失败，不能悄悄返回成功", result.isFailure)
        assertEquals(listOf("a"), repository.read().configs.map { it.id })
    }

    @Test
    fun removeActive_onlyDeletesItsOwnIdAndFallsBackToFirstRemaining() = runBlocking {
        // 旧 bug 可能留下同名不同 id 的副本；按 id 删只能删掉选中的那一条。
        repository.saveAndSetActive(config("a", name = "same"), true).getOrThrow()
        repository.saveAndSetActive(config("b", name = "same"), false).getOrThrow()

        repository.remove("a").getOrThrow()

        val settings = repository.read()
        assertEquals(listOf("b"), settings.configs.map { it.id })
        assertEquals("b", settings.activeConfigId)
    }
}
