package com.slideindex.app.ui.searchlibrary

import android.app.Application
import android.content.Context
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.macro.Macro
import com.slideindex.app.macro.MacroStore
import com.slideindex.app.settings.SearchLibraryPrefs
import com.slideindex.app.ui.composite.CompositeActionPreset
import com.slideindex.app.ui.composite.CompositeActionPresetStore
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, qualifiers = "zh-rCN")
class SearchLibraryCatalogTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        clearData()
        CompositeActionPresetStore.save(
            context,
            listOf(CompositeActionPreset(id = "combo1", name = "组合甲", actions = emptyList())),
        )
        MacroStore.save(
            context,
            listOf(Macro(id = "macro1", name = "宏甲", targetPackage = "com.example")),
        )
    }

    @After
    fun tearDown() {
        clearData()
    }

    @Test
    fun searchesActionsComponentsCompositesMacrosAndMyDirectByAlias() {
        SearchLibraryPrefs.setAlias(context, SearchLibraryPrefs.actionKey(GestureActionType.BACK), "fanhuizz")
        SearchLibraryPrefs.setAlias(context, "component:clipboard", "jiantiezz")
        SearchLibraryPrefs.setAlias(context, "composite:combo1", "zuhezz")
        SearchLibraryPrefs.setAlias(context, "macro:macro1", "hongzz")
        val direct = ActivityShortcut.component(
            label = "我的直达甲",
            packageName = "com.example",
            activityClassName = "com.example.Main",
        )
        SearchLibraryPrefs.setAlias(context, SearchLibraryPrefs.directKey(direct.id), "zhidazz")

        assertTrue(keys(search("fanhuizz")).contains("action:BACK"))
        assertTrue(keys(search("jiantiezz")).contains("component:clipboard"))
        assertTrue(keys(search("zuhezz")).contains("composite:combo1"))
        assertTrue(keys(search("hongzz")).contains("macro:macro1"))
        assertTrue(keys(search("zhidazz", listOf(direct))).contains(SearchLibraryPrefs.directKey(direct.id)))
    }

    @Test
    fun aliasReplacesOriginalNameInCatalog() {
        SearchLibraryPrefs.setAlias(context, SearchLibraryPrefs.actionKey(GestureActionType.BACK), "zzqq")

        assertFalse(keys(search("返回")).contains("action:BACK"))
        assertFalse(keys(search("fanhui")).contains("action:BACK"))
        assertTrue(keys(search("zzqq")).contains("action:BACK"))
    }

    @Test
    fun hiddenEntryDisappearsEvenWhenAliased() {
        val key = "component:clipboard"
        SearchLibraryPrefs.setAlias(context, key, "jiantiezz")
        SearchLibraryPrefs.setHidden(context, key, true)

        assertFalse(keys(search("jiantiezz")).contains(key))

        SearchLibraryPrefs.setHidden(context, key, false)
        assertTrue(keys(search("jiantiezz")).contains(key))
    }

    @Test
    fun opensConfigFlagFollowsLibraryPrefs() {
        val key = "component:clipboard"
        SearchLibraryPrefs.setAlias(context, key, "jiantiezz")
        SearchLibraryPrefs.setOpensConfig(context, key, true)

        val hit = search("jiantiezz").firstOrNull { it.key == key }
        assertNotNull(hit)
        assertTrue(hit!!.opensConfig)

        SearchLibraryPrefs.setAlias(context, "composite:combo1", "zuhezz")
        SearchLibraryPrefs.setOpensConfig(context, "composite:combo1", true)
        val compositeHit = search("zuhezz").firstOrNull { it.key == "composite:combo1" }
        assertNotNull(compositeHit)
        assertTrue(compositeHit!!.opensConfig)

        val direct = ActivityShortcut.component(
            label = "我的直达甲",
            packageName = "com.example",
            activityClassName = "com.example.Main",
        )
        val directKey = SearchLibraryPrefs.directKey(direct.id)
        SearchLibraryPrefs.setAlias(context, directKey, "zhidazz")
        SearchLibraryPrefs.setOpensConfig(context, directKey, true)
        val directHit = search("zhidazz", listOf(direct)).firstOrNull { it.key == directKey }
        assertNotNull(directHit)
        assertTrue(directHit!!.opensConfig)
    }

    private fun search(
        query: String,
        shortcuts: List<ActivityShortcut> = emptyList(),
    ): List<SearchLibraryHit> =
        SearchLibraryCatalog.search(
            context = context,
            query = query,
            activityShortcuts = shortcuts,
            limit = 20,
        )

    private fun keys(hits: List<SearchLibraryHit>): Set<String> = hits.mapTo(mutableSetOf()) { it.key }

    private fun clearData() {
        listOf(
            SearchLibraryPrefs.PREFS_NAME,
            "composite_action_presets",
            MacroStore.PREFS_NAME,
        ).forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        CompositeActionPresetStore.refreshAfterImport()
    }
}
