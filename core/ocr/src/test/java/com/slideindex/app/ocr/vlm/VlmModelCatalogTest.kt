package com.slideindex.app.ocr.vlm

import com.slideindex.app.common.llm.VlmModelCatalog
import com.slideindex.app.common.llm.VlmModelStatus
import com.slideindex.app.common.llm.VlmTokenLimitParam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VlmModelCatalogTest {

    @Test
    fun everyProviderHasCatalogWithValidDefaults() {
        VlmProvider.entries.forEach { provider ->
            val models = VlmModelCatalog.modelsOf(provider.id)
            assertTrue(
                "${provider.id} visionDefault should be in visionPresets",
                models.visionPresets.contains(models.visionDefault),
            )
            assertTrue(
                "${provider.id} translateDefault should be in translatePresets",
                models.translatePresets.contains(models.translateDefault),
            )
        }
    }

    @Test
    fun defaultVisionModelSupportsVisionAndIsActive() {
        VlmProvider.entries.forEach { provider ->
            val models = VlmModelCatalog.modelsOf(provider.id)
            val spec = VlmModelCatalog.find(provider.id, models.visionDefault)
            assertNotNull("${provider.id} defaultVision missing spec", spec)
            assertTrue("${provider.id} defaultVision must support vision", spec!!.supportsVision)
            assertEquals(VlmModelStatus.ACTIVE, spec.status)
        }
    }

    @Test
    fun presetsOnlyContainActiveModels() {
        VlmProvider.entries.forEach { provider ->
            val models = VlmModelCatalog.modelsOf(provider.id)
            (models.visionPresets + models.translatePresets).forEach { id ->
                val spec = VlmModelCatalog.find(provider.id, id)
                assertNotNull("${provider.id} preset $id missing spec", spec)
                assertEquals(
                    "${provider.id} preset $id should be active",
                    VlmModelStatus.ACTIVE,
                    spec!!.status,
                )
            }
        }
    }

    @Test
    fun openAiRetiredModelsHaveReplacements() {
        val expected = mapOf(
            "gpt-5-mini" to "gpt-6.1-terra",
            "gpt-5" to "gpt-6.2-sol",
            "gpt-5-nano" to "gpt-6-luna",
            "gpt-5-mini-2025-08-07" to "gpt-6.1-terra",
            "o3" to "gpt-6.2-sol",
        )
        expected.forEach { (id, replacement) ->
            val spec = VlmModelCatalog.find(VlmProvider.OPENAI.id, id)
            assertNotNull("missing $id", spec)
            assertTrue("$id should be deprecated", spec!!.isDeprecated)
            assertEquals(replacement, spec.replacement)
        }
    }

    @Test
    fun requestProfileOmitsTemperatureForReasoningModels() {
        assertFalse(VlmModelCatalog.requestProfile("gpt-6.1-terra").supportsTemperature)
        assertFalse(VlmModelCatalog.requestProfile("gpt-5-mini").supportsTemperature)
        assertFalse(VlmModelCatalog.requestProfile("o3-mini").supportsTemperature)
        assertFalse(VlmModelCatalog.requestProfile("openai/gpt-6.1-terra").supportsTemperature)
        assertTrue(VlmModelCatalog.requestProfile("qwen-vl-plus").supportsTemperature)
        assertTrue(VlmModelCatalog.requestProfile("gpt-4o").supportsTemperature)
        assertEquals(
            VlmTokenLimitParam.MAX_COMPLETION_TOKENS,
            VlmModelCatalog.requestProfile("gpt-6.1-terra").tokenLimitParam,
        )
        assertEquals(
            VlmTokenLimitParam.MAX_TOKENS,
            VlmModelCatalog.requestProfile("qwen-vl-plus").tokenLimitParam,
        )
    }

    @Test
    fun modelUnavailableIsOnlyDetectedForModelErrors() {
        assertTrue(
            VlmModelCatalog.looksLikeModelUnavailable(
                404,
                """{"error":{"code":"model_not_found","message":"The model 'gpt-5-mini' does not exist"}}""",
            ),
        )
        assertTrue(
            VlmModelCatalog.looksLikeModelUnavailable(
                404,
                """{"error":{"message":"model gpt-5-mini not found"}}""",
            ),
        )
        assertFalse(
            VlmModelCatalog.looksLikeModelUnavailable(
                400,
                """{"error":{"message":"Unsupported value: 'temperature' does not support 0.1"}}""",
            ),
        )
        assertFalse(
            VlmModelCatalog.looksLikeModelUnavailable(
                401,
                """{"error":{"message":"Incorrect API key provided"}}""",
            ),
        )
        assertFalse(VlmModelCatalog.looksLikeModelUnavailable(404, ""))
    }
}
