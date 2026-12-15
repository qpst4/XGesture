package com.slideindex.app.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SogouImageSearchProtocolTest {

    @Test
    fun extractAuth_readsTokenAndUuidFromHomeHtml() {
        val html = """{"uploadToken":"token-from-html","uuid":"uuid-from-html"}"""
        val auth = SogouImageSearchProtocol.extractAuth(
            html = html,
            fallbackToken = "fallback-token",
            fallbackUuid = "fallback-uuid",
        )
        assertEquals("token-from-html", auth.token)
        assertEquals("uuid-from-html", auth.uuid)
    }

    @Test
    fun extractAuth_fallsBackPerField() {
        val auth = SogouImageSearchProtocol.extractAuth(
            html = """{"uploadToken":"token-from-html"}""",
            fallbackToken = "fallback-token",
            fallbackUuid = "fallback-uuid",
        )
        assertEquals("token-from-html", auth.token)
        assertEquals("fallback-uuid", auth.uuid)
    }

    @Test
    fun resultUrl_encodesUploadedImageAsQuery() {
        val url = SogouImageSearchProtocol.resultUrl("https://img.example/path?a=1&b=2")
        assertEquals(
            "https://pic.sogou.com/ris?query=https%3A%2F%2Fimg.example%2Fpath%3Fa%3D1%26b%3D2&flag=1&drag=0",
            url,
        )
    }

    @Test
    fun apiUrls_useSimThenRis() {
        val urls = SogouImageSearchProtocol.apiUrls("https://img.example/a.jpg")
        assertEquals(2, urls.size)
        assertTrue(urls[0].startsWith("https://pic.sogou.com/risapi/pc/sim?query="))
        assertTrue(urls[1].startsWith("https://pic.sogou.com/risapi/pc/ris?query="))
    }
}
