package com.slideindex.app.data

import android.content.Context
import android.content.Intent
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.PinyinHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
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
class AppRepositoryTest {

    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        repository = AppRepository(
            context = RuntimeEnvironment.getApplication(),
            appLaunchPort = object : AppLaunchPort {
                override fun launch(intent: Intent, settings: AppSettings, fullscreen: Boolean) = Unit
            },
            launchIconCache = AppLaunchIconCache(RuntimeEnvironment.getApplication()),
            appIconOverride = object : AppIconOverrideProvider {
                override fun bitmap(context: Context, packageName: String, sizePx: Int) = null
                override fun peekBitmap(context: Context, packageName: String, sizePx: Int) = null
                override fun drawable(context: Context, packageName: String, sizePx: Int) = null
                override fun peekDrawable(context: Context, packageName: String, sizePx: Int) = null
                override fun preload(
                    context: Context,
                    packageNames: Collection<String>,
                    sizePx: Int,
                ) = Unit
            },
            applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
    }

    @Test
    fun groupedItems_insertsHeadersByLetter() {
        val apps = listOf(
            app("com.b.app", "Beta", 'B'),
            app("com.a.app", "Alpha", 'A'),
            app("com.a.two", "Another", 'A'),
        )
        val items = repository.groupedItems(apps)
        val alpha = apps.first { it.label == "Alpha" }
        val another = apps.first { it.label == "Another" }
        val beta = apps.first { it.label == "Beta" }
        assertEquals(
            listOf(
                AppListItem.Header('A'),
                AppListItem.App(alpha),
                AppListItem.App(another),
                AppListItem.Header('B'),
                AppListItem.App(beta),
            ),
            items,
        )
    }

    @Test
    fun searchApps_matchesLabelAndPinyinKey() {
        val apps = listOf(
            app("com.tencent.mm", "微信", 'W'),
            app("com.android.chrome", "Chrome", 'C'),
        )
        val byLabel = repository.searchApps(apps, "chrome")
        assertEquals(listOf(apps[1]), byLabel)

        // 包名不再参与搜索
        val byPackage = repository.searchApps(apps, "tencent")
        assertEquals(emptyList<AppInfo>(), byPackage)
    }

    @Test
    fun searchApps_emptyQueryReturnsOriginalList() {
        val apps = listOf(app("com.a", "A", 'A'))
        assertEquals(apps, repository.searchApps(apps, "   "))
    }

    @Test
    fun searchApps_hiddenWinsOverAlias() {
        val context = RuntimeEnvironment.getApplication()
        val wechat = app("com.tencent.mm", "微信", 'W')
        SearchAppPrefs.setAlias(context, wechat.packageName, alias = "聊天")
        SearchAppPrefs.setHidden(context, wechat.packageName, hidden = true)
        try {
            assertEquals(emptyList<AppInfo>(), repository.searchApps(listOf(wechat), "lt"))
        } finally {
            SearchAppPrefs.setHidden(context, wechat.packageName, hidden = false)
            SearchAppPrefs.setAlias(context, wechat.packageName, alias = "")
        }
    }

    @Test
    fun availableLetters_collectsHeaders() {
        val items = listOf(
            AppListItem.Header('A'),
            AppListItem.App(app("com.a", "A", 'A')),
            AppListItem.Header('Z'),
        )
        assertEquals(listOf('A', 'Z'), repository.availableLetters(items))
    }

    @Test
    fun sortedByLetter_ordersByLetterThenPinyin() {
        val apps = listOf(
            app("com.b", "Beta", 'B'),
            app("com.a.two", "Another", 'A'),
            app("com.a", "Alpha", 'A'),
            app("com.digit", "1号", '#'),
        )
        assertEquals(
            listOf("com.digit", "com.a", "com.a.two", "com.b"),
            repository.sortedByLetter(apps).map { it.packageName },
        )
    }

    @Test
    fun mergeActivityTargets_dedupesByPackage() {
        val launchable = listOf(app("com.a", "Alpha", 'A'))
        val extras = listOf(
            app("com.a", "Alpha", 'A'),
            app("com.android.systemui", "系统界面", 'X'),
        )
        assertEquals(
            listOf("com.a", "com.android.systemui"),
            repository.mergeActivityTargets(launchable, extras).map { it.packageName },
        )
    }

    @Test
    fun resolveInstalledPackage_returnsNullForBlankIdentifier() {
        assertNull(repository.resolveInstalledPackage("  "))
    }

    @Test
    fun launchApp_returnsFalseWhenNoLaunchIntent() {
        val info = app("com.nonexistent.fake", "Fake", 'F')
        assertTrue(!repository.launchApp(info, AppSettings(), fullscreen = false))
    }

    private fun app(packageName: String, label: String, letter: Char): AppInfo =
        AppInfo(
            packageName = packageName,
            label = label,
            letter = letter,
            pinyinKey = PinyinHelper.sortKey(label),
        )
}
