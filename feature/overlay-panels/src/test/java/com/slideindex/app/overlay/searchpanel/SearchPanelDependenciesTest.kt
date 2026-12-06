package com.slideindex.app.overlay.searchpanel

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 依赖注入切片的最小验证：
 * 1. 注入 fake 后，面板侧拿到的是 fake（不依赖 :app、不依赖 Android）；
 * 2. 没注入时退化成 no-op，而不是崩溃或误用上一个 fake。
 */
class SearchPanelDependenciesTest {

    @After
    fun resetProvider() {
        SearchPanelDependencyProvider.current = null
    }

    @Test
    fun fakeIsUsedWhenInjected() = runBlocking {
        val fake = SearchPanelDependencies().apply {
            webSuggestions = { query -> listOf("fake:$query") }
        }
        SearchPanelDependencyProvider.current = fake

        val result = searchPanelDeps.webSuggestions?.invoke("abc")

        assertEquals(listOf("fake:abc"), result)
    }

    @Test
    fun missingInjectionFallsBackToNoop() = runBlocking {
        SearchPanelDependencyProvider.current = null

        assertNull(searchPanelDeps.peekPickerIconBitmap?.invoke("pkg"))
        assertTrue(searchPanelDeps.webSuggestions?.invoke("abc").isNullOrEmpty())
        assertTrue(searchPanelDeps.searchClipboardHistory?.invoke("abc", 10).isNullOrEmpty())
    }
}
