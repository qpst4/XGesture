package com.slideindex.app.ocr.vlm

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VlmOcrConfigMigrationTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("vlm_ocr_config", Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }

    @Test
    fun retiredModelsAreReplacedForOfficialEndpoint() {
        prefs.edit()
            .putString("provider_api_key_openai", "key")
            .putString("provider_model_openai", "gpt-5-mini")
            .putString("provider_translate_model_openai", "gpt-5")
            .apply()

        val manager = VlmOcrConfigManager(context)

        assertEquals("gpt-6.1-terra", manager.getModel(VlmProvider.OPENAI))
        assertEquals("gpt-6.2-sol", manager.getTranslateModel(VlmProvider.OPENAI))
    }

    @Test
    fun datedSnapshotIsAlsoReplaced() {
        prefs.edit()
            .putString("provider_model_openai", "gpt-5-mini-2025-08-07")
            .apply()

        val manager = VlmOcrConfigManager(context)

        assertEquals("gpt-6.1-terra", manager.getModel(VlmProvider.OPENAI))
    }

    @Test
    fun customBaseUrlKeepsStoredModel() {
        prefs.edit()
            .putString("provider_base_url_openai", "https://proxy.example.com/v1")
            .putString("provider_model_openai", "gpt-5-mini")
            .apply()

        val manager = VlmOcrConfigManager(context)

        assertEquals("gpt-5-mini", manager.getModel(VlmProvider.OPENAI))
    }

    @Test
    fun repeatedConstructionIsIdempotent() {
        prefs.edit().putString("provider_model_openai", "gpt-5-mini").apply()

        val first = VlmOcrConfigManager(context)
        val second = VlmOcrConfigManager(context)

        assertEquals("gpt-6.1-terra", first.getModel(VlmProvider.OPENAI))
        assertEquals("gpt-6.1-terra", second.getModel(VlmProvider.OPENAI))
    }

    @Test
    fun importingOldBackupRunsMigration() {
        val manager = VlmOcrConfigManager(context)
        // 模拟旧备份里的值：直接写 prefs，再导出。
        prefs.edit().putString("provider_model_openai", "gpt-5-mini").apply()
        val raw = manager.exportRawJson()

        prefs.edit().clear().apply()
        manager.importRawJson(raw, replaceExisting = true)

        assertEquals("gpt-6.1-terra", manager.getModel(VlmProvider.OPENAI))
    }

    @Test
    fun explicitModelCanReturnToAuto() {
        val manager = VlmOcrConfigManager(context)
        manager.setModel(VlmProvider.OPENAI, "gpt-6.2-sol")
        assertFalse(manager.isModelAuto(VlmProvider.OPENAI))
        assertEquals("gpt-6.2-sol", manager.getModel(VlmProvider.OPENAI))

        manager.setModelAuto(VlmProvider.OPENAI)
        assertTrue(manager.isModelAuto(VlmProvider.OPENAI))
        assertEquals("gpt-6.1-terra", manager.getModel(VlmProvider.OPENAI))
    }

    @Test
    fun translateModelCanReturnToAuto() {
        val manager = VlmOcrConfigManager(context)
        manager.setTranslateModel(VlmProvider.OPENAI, "gpt-6.2-sol")
        assertFalse(manager.isTranslateModelAuto(VlmProvider.OPENAI))
        assertEquals("gpt-6.2-sol", manager.getTranslateModel(VlmProvider.OPENAI))

        manager.setTranslateModelAuto(VlmProvider.OPENAI)
        assertTrue(manager.isTranslateModelAuto(VlmProvider.OPENAI))
        assertEquals("gpt-6.1-terra", manager.getTranslateModel(VlmProvider.OPENAI))
    }

    @Test
    fun deprecationInfoOnlyForOfficialEndpoint() {
        val manager = VlmOcrConfigManager(context)
        val info = manager.deprecationOf(VlmProvider.OPENAI, "gpt-5-mini")
        assertNotNull(info)
        assertEquals("gpt-6.1-terra", info!!.replacement)

        manager.setBaseUrl(VlmProvider.OPENAI, "https://proxy.example.com/v1")
        assertNull(manager.deprecationOf(VlmProvider.OPENAI, "gpt-5-mini"))
    }
}
