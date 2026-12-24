package com.slideindex.app.search

import com.slideindex.app.settings.SearchEngineConfig
import com.slideindex.app.settings.SearchEngineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 启动前解冻只针对「引擎明确要拉起的 App」，包名口径必须和实际启动链一致。 */
class SearchEngineTargetAppPackageTest {

    @Test
    fun `app launch engines use their target package`() {
        SearchEngineType.entries
            .filter {
                it == SearchEngineType.SHARE_IMAGE_TO_APP ||
                    it == SearchEngineType.SHARE_TO_APP ||
                    it == SearchEngineType.JUMP_TO_ACTIVITY
            }
            .forEach { type ->
                val engine = SearchEngineConfig(
                    name = "probe",
                    engineType = type,
                    targetPackage = "com.example.target",
                )
                assertEquals(type.name, "com.example.target", searchEngineTargetAppPackage(engine))
            }
    }

    @Test
    fun `link engines prefer target package and fall back to extern package`() {
        listOf(SearchEngineType.DIRECT_LINK, SearchEngineType.EXTERN_JUMP_LINK).forEach { type ->
            val withTarget = SearchEngineConfig(
                name = "probe",
                engineType = type,
                searchLink = "example://search?q=%s",
                targetPackage = "com.example.target",
                externJumpPackage = "com.example.legacy",
            )
            assertEquals(type.name, "com.example.target", searchEngineTargetAppPackage(withTarget))

            val legacyOnly = withTarget.copy(targetPackage = null)
            assertEquals(type.name, "com.example.legacy", searchEngineTargetAppPackage(legacyOnly))
        }
    }

    @Test
    fun `group and file share engines do not have a single restore target`() {
        listOf(SearchEngineType.SEARCH_GROUP, SearchEngineType.SHARE_FILE_TO_APP).forEach { type ->
            val engine = SearchEngineConfig(
                name = "probe",
                engineType = type,
                targetPackage = "com.example.target",
            )
            assertNull(type.name, searchEngineTargetAppPackage(engine))
        }
    }

    @Test
    fun `blank packages are treated as no target`() {
        val engine = SearchEngineConfig(
            name = "probe",
            engineType = SearchEngineType.DIRECT_LINK,
            targetPackage = "  ",
            externJumpPackage = "",
        )
        assertNull(searchEngineTargetAppPackage(engine))
    }
}
