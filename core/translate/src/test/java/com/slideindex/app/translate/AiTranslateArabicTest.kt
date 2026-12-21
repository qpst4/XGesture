package com.slideindex.app.translate

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTranslateArabicTest {

    @Test
    fun arabicIsAvailableInSharedLanguageEnum() {
        assertEquals(AiTranslationLanguage.AR, AiTranslationLanguage.fromId("ar"))
        assertEquals("ar", AiTranslationLanguage.AR.bcp47)
        assertEquals("阿拉伯语", AiTranslationLanguage.AR.promptName)
    }

    @Test
    fun arabicScriptIsDetectedAcrossVariants() {
        listOf(
            "مرحبا بالعالم",
            "السَّلَامُ عَلَيْكُمْ",
            "سلام دنیا",
            "السلام علیکم",
            "ﻣﺮﺣﺒﺎ",
        ).forEach { text ->
            assertEquals(text, AiTranslationLanguage.AR, AiTranslatePrompts.hintLanguageOf(text))
        }
    }

    @Test
    fun existingScriptDetectionIsUnchanged() {
        assertEquals(AiTranslationLanguage.JA, AiTranslatePrompts.hintLanguageOf("こんにちは"))
        assertEquals(AiTranslationLanguage.KO, AiTranslatePrompts.hintLanguageOf("안녕하세요"))
        assertEquals(AiTranslationLanguage.ZH, AiTranslatePrompts.hintLanguageOf("你好"))
        assertEquals(AiTranslationLanguage.EN, AiTranslatePrompts.hintLanguageOf("hello"))
    }

    @Test
    fun arabicAlreadyTargetRequiresLetters() {
        assertTrue(AiTranslatePrompts.isAlreadyTarget("مرحبا", AiTranslationLanguage.AR))
        assertTrue(AiTranslatePrompts.isAlreadyTarget("مرحبا XGesture", AiTranslationLanguage.AR))
        assertFalse(AiTranslatePrompts.isAlreadyTarget("Hello", AiTranslationLanguage.AR))
        assertFalse(AiTranslatePrompts.isAlreadyTarget("١٢٣٤٥", AiTranslationLanguage.AR))
        assertFalse(AiTranslatePrompts.isAlreadyTarget("12345", AiTranslationLanguage.AR))
    }

    @Test
    fun arabicTextIsNotMistakenForEnglishTarget() {
        assertFalse(AiTranslatePrompts.isAlreadyTarget("Hello مرحبا", AiTranslationLanguage.EN))
        assertTrue(AiTranslatePrompts.isAlreadyTarget("Hello", AiTranslationLanguage.EN))
    }

    @Test
    fun explicitArabicTargetWinsOverAutoDetection() {
        assertEquals(
            AiTranslationLanguage.AR,
            AiTranslatePrompts.resolveEffectiveTarget(
                text = "Hello",
                source = AiTranslationLanguage.AUTO,
                target = AiTranslationLanguage.AR,
            ),
        )
    }

    @Test
    fun promptNamesArabicTarget() {
        val prompt = AiTranslatePrompts.singleTranslationPrompt(
            source = AiTranslationLanguage.AUTO,
            target = AiTranslationLanguage.AR,
            text = "Hello",
        )
        assertTrue(prompt.contains("阿拉伯语"))
    }

    @Test
    fun explicitLegacyTargetsMigrateOnlyWhenSupportedByNewEnum() {
        val locale = Locale.forLanguageTag("zh-CN")
        assertEquals(AiTranslationLanguage.ZH, AiTranslationLanguage.fromLegacyTarget("zh-CN", "", locale))
        assertEquals(AiTranslationLanguage.EN, AiTranslationLanguage.fromLegacyTarget("en", "", locale))
        assertEquals(AiTranslationLanguage.JA, AiTranslationLanguage.fromLegacyTarget("ja", "", locale))
        assertEquals(AiTranslationLanguage.KO, AiTranslationLanguage.fromLegacyTarget("ko", "", locale))
        assertEquals(AiTranslationLanguage.AR, AiTranslationLanguage.fromLegacyTarget("ar", "", locale))
        assertNull(AiTranslationLanguage.fromLegacyTarget("zh-TW", "", locale))
        assertNull(AiTranslationLanguage.fromLegacyTarget("fr", "", locale))
    }

    @Test
    fun legacyFollowAppMigratesForArabicUi() {
        assertEquals(
            AiTranslationLanguage.AR,
            AiTranslationLanguage.fromLegacyTarget("app", "ar", Locale.forLanguageTag("zh-CN")),
        )
        assertEquals(
            AiTranslationLanguage.AR,
            AiTranslationLanguage.fromLegacyTarget("", "", Locale.forLanguageTag("ar-SA")),
        )
    }

    @Test
    fun legacyFollowAppKeepsNewDefaultForOtherLanguages() {
        assertEquals(
            null,
            AiTranslationLanguage.fromLegacyTarget("app", "zh", Locale.forLanguageTag("zh-CN")),
        )
        assertEquals(
            null,
            AiTranslationLanguage.fromLegacyTarget("app", "en", Locale.forLanguageTag("en-US")),
        )
        assertEquals(
            null,
            AiTranslationLanguage.fromLegacyTarget("app", "ja", Locale.forLanguageTag("ja-JP")),
        )
        assertEquals(
            null,
            AiTranslationLanguage.fromLegacyTarget("app", "ko", Locale.forLanguageTag("ko-KR")),
        )
        assertEquals(
            null,
            AiTranslationLanguage.fromLegacyTarget("", "", Locale.forLanguageTag("en-US")),
        )
    }
}
