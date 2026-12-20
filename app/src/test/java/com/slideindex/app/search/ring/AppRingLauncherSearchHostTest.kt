package com.slideindex.app.search.ring

import android.app.Application
import android.content.Context
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.data.AppInfo
import com.slideindex.app.data.SearchAppPrefs
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.macro.MacroStore
import com.slideindex.app.overlay.ringlauncher.RingLauncherSearchRequest
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.SearchLibraryPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, qualifiers = "zh-rCN")
class AppRingLauncherSearchHostTest {

    private lateinit var context: Context
    private lateinit var host: AppRingLauncherSearchHost

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        host = AppRingLauncherSearchHost(context)
        clearData()
    }

    @After
    fun tearDown() {
        clearData()
    }

    @Test
    fun appAndActionAreOrderedByTheSameMatchQuality() {
        val actionKey = SearchLibraryPrefs.actionKey(GestureActionType.BACK)

        // 应用原名精确命中（起点 0） > 动作别名包含命中（起点 1）。
        SearchLibraryPrefs.setAlias(context, actionKey, "xqzx")
        val appPrefix = app("com.example.prefix", "qzx")
        val first = host.search(request(query = "qzx", apps = listOf(appPrefix)))
        val appKey = "app:${appPrefix.packageName}"
        assertTrue(first.indexOfFirst { it.key == appKey } in 0 until first.indexOfFirst { it.key == actionKey })

        // 反过来：动作别名精确命中（起点 0） > 应用原名包含命中（起点 1）。
        SearchLibraryPrefs.setAlias(context, actionKey, "qzx")
        val appContains = app("com.example.contains", "xqzx")
        val second = host.search(request(query = "qzx", apps = listOf(appContains)))
        val containsKey = "app:${appContains.packageName}"
        assertTrue(second.indexOfFirst { it.key == actionKey } in 0 until second.indexOfFirst { it.key == containsKey })
    }

    @Test
    fun appAliasReplacesOriginalName() {
        val wechat = app("com.example.wechat", "微信", pinyinKey = "weixin")
        SearchAppPrefs.setAlias(context, wechat.packageName, alias = "聊天")

        val original = host.search(request(query = "wx", apps = listOf(wechat)))
        assertFalse(original.any { it.key == "app:${wechat.packageName}" })

        val alias = host.search(request(query = "lt", apps = listOf(wechat)))
        assertTrue(alias.any { it.key == "app:${wechat.packageName}" })
    }

    @Test
    fun hiddenAppIsNotSearchableEvenByAlias() {
        val wechat = app("com.example.wechat", "微信", pinyinKey = "weixin")
        SearchAppPrefs.setAlias(context, wechat.packageName, alias = "聊天")
        SearchAppPrefs.setHidden(context, wechat.packageName, hidden = true)

        val results = host.search(request(query = "lt", apps = listOf(wechat)))
        assertFalse(results.any { it.key == "app:${wechat.packageName}" })
    }

    @Test
    fun searchPanelScopeSwitchesControlAppAndLibrarySources() {
        val app = app("com.example.scope", "ScopeApp")
        val direct = ActivityShortcut.component(
            label = "直达测试",
            packageName = "com.example.direct",
            activityClassName = "com.example.direct.Main",
        )
        SearchLibraryPrefs.setAlias(
            context,
            SearchLibraryPrefs.directKey(direct.id),
            "zdtest",
        )

        val appsDisabled = host.search(
            request(
                query = "scopeapp",
                apps = listOf(app),
                settings = settings().copy(
                    searchPanel = settings().searchPanel.copy(
                        searchPanelAppSearchEnabled = false,
                    ),
                ),
            ),
        )
        assertFalse(appsDisabled.any { it.key == "app:${app.packageName}" })

        val libraryDisabled = host.search(
            request(
                query = "zdtest",
                apps = listOf(app),
                shortcuts = listOf(direct),
                settings = settings().copy(
                    searchPanel = settings().searchPanel.copy(
                        searchPanelLibrarySearchEnabled = false,
                    ),
                ),
            ),
        )
        assertFalse(libraryDisabled.any { it.key == SearchLibraryPrefs.directKey(direct.id) })

        val libraryEnabled = host.search(
            request(
                query = "zdtest",
                apps = listOf(app),
                shortcuts = listOf(direct),
            ),
        )
        assertTrue(libraryEnabled.any { it.key == SearchLibraryPrefs.directKey(direct.id) })
    }

    @Test
    fun libraryScopeIncludesMyDirect() {
        val direct = ActivityShortcut.component(
            label = "直达测试",
            packageName = "com.example.direct",
            activityClassName = "com.example.direct.Main",
        )
        SearchLibraryPrefs.setAlias(context, SearchLibraryPrefs.directKey(direct.id), "zdtest")

        val results = host.search(request(query = "zdtest", shortcuts = listOf(direct)))
        assertTrue(results.any { it.key == SearchLibraryPrefs.directKey(direct.id) })
    }

    @Test
    fun cloneAppKeepsItsUserInKeyAndLaunchItem() {
        val clone = app("com.example.clone", "聊天").copy(cloneUserId = 999)
        SearchAppPrefs.setAlias(context, clone.packageName, clone.cloneUserId, "clonechat")

        val result = host.search(request(query = "clonechat", apps = listOf(clone)))
            .firstOrNull { it.key.startsWith("app:") }

        assertTrue(result != null)
        assertEquals(999, result!!.item.appTarget?.cloneUserId ?: 0)
    }

    private fun request(
        query: String,
        apps: List<AppInfo> = emptyList(),
        shortcuts: List<ActivityShortcut> = emptyList(),
        settings: AppSettings = settings(),
    ): RingLauncherSearchRequest = RingLauncherSearchRequest(
        query = query,
        apps = apps,
        activityShortcuts = shortcuts,
        settings = settings,
        maxResults = 20,
    )

    private fun settings(): AppSettings = AppSettings()

    private fun app(
        packageName: String,
        label: String,
        pinyinKey: String = label.lowercase(),
    ): AppInfo = AppInfo(
        packageName = packageName,
        label = label,
        letter = label.firstOrNull()?.uppercaseChar() ?: '#',
        pinyinKey = pinyinKey,
    )

    private fun clearData() {
        listOf(
            SearchLibraryPrefs.PREFS_NAME,
            SearchAppPrefs.PREFS_NAME,
            MacroStore.PREFS_NAME,
            "composite_action_presets",
        ).forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }
}
