package com.slideindex.app.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSearchEngineTest {
    @Test
    fun yandexUsesHostedUrl() {
        val yandex = ImageSearchEngine.Yandex
        assertTrue(yandex.usesHostedUrl)
        assertFalse(yandex.usesDirectPost)
        assertEquals("https://yandex.com/images/", yandex.externalPageUrl)
        assertTrue(ImageSearchEngine.hostedUrlEngines.contains(yandex))
        assertFalse(ImageSearchEngine.directPostEngines.contains(yandex))
    }

    @Test
    fun sogouUsesOwnUploadProtocol() {
        val sogou = ImageSearchEngine.Sogou
        assertTrue(sogou.usesDirectPost)
        assertTrue(sogou.usesSogouUpload)
        assertFalse(sogou.usesHostedUrl)
        assertEquals("Sogou", sogou.displayName)
        assertEquals(SogouImageSearchProtocol.HOME_URL, sogou.externalPageUrl)
        assertTrue(ImageSearchEngine.directPostEngines.contains(sogou))
    }
}
