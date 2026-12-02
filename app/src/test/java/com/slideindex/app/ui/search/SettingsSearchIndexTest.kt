package com.slideindex.app.ui.search

import android.app.Application
import com.slideindex.app.ui.MainBottomNavDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 设置搜索索引的行为校验。
 *
 * 索引现在由 `scripts/gen-settings-search-index.py` 从 Compose 源码生成（见
 * `SettingsSearchRowsGenerated.kt`），生成器能保证"语法上抓到了"，但保证不了"搜得到"：
 * 重名行会被 `rankSettingsSearch` 的 `distinctBy(title)` 收掉，排序规则也可能把某一行挤到
 * 结果之外。这两件事只有拿真实文案跑一遍匹配才看得见，所以放在单测里。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, qualifiers = "zh-rCN")
class SettingsSearchIndexTest {

    private val resources get() = RuntimeEnvironment.getApplication().resources
    private val items by lazy { buildSettingsSearchItems(resources) }

    @Test
    fun `every row title is searchable`() {
        val rows = items.filterNot { it.isPage }
        assertTrue("索引里一条设置行都没有，生成器大概率坏了", rows.isNotEmpty())
        val failures = rows.map { it.title }
            .distinct()
            .filter { title ->
                val hits = rankSettingsSearch(items, title)
                hits.isEmpty() || hits.first().title != title
            }
        assertTrue("以下行标题搜不到（或跳到了别的条目）：$failures", failures.isEmpty())
    }

    @Test
    fun `every page title is searchable as a page`() {
        val failures = items.filter { it.isPage }
            .map { it.title }
            .filter { title ->
                val hits = rankSettingsSearch(items, title)
                hits.isEmpty() || !hits.first().isPage
            }
        assertTrue("以下页面标题搜不到，或结果被同名行抢走：$failures", failures.isEmpty())
    }

    @Test
    fun `every parent points at an indexed page`() {
        val missing = SettingsSearchIndex.pages
            .mapNotNull { page -> page.parent?.takeIf { it !in SettingsSearchIndex.byKey }?.let { page.key to it } }
        assertTrue("以下页面的 parent 不在索引里，副标题路径会断：$missing", missing.isEmpty())
    }

    @Test
    fun `titles are not blank`() {
        val blank = items.filter { it.title.isBlank() || it.pageTitle.isBlank() }
        assertTrue("存在空标题的索引项：$blank", blank.isEmpty())
    }

    @Test
    fun `titles do not leak format placeholders`() {
        // 索引只存资源 id，运行时 `getString(id)` 不带参数：带 `%1$d` 的资源进索引后，
        // 结果列表会原样显示占位符。抽取器把带参数的 stringResource 当动态标题，
        // 这里再兜一层，防止手工 override 或将来改抽取规则时漏网。
        val leaked = items.filter { PlaceholderRegex.containsMatchIn(it.title) }
        assertTrue(
            "索引标题里出现未填充的格式串：${leaked.map { it.title }}",
            leaked.isEmpty(),
        )
    }

    /**
     * 行数快照。
     *
     * 为什么需要：生成器默默抽不到行时（组件改名、helper 挪到别的文件、标题变成动态值），
     * 生成文件里只是少几行，review 看不见。这里把「每个 tab 多少行」钉死，任何增删都必须
     * 显式改数字——把静默丢失变成显式动作。
     *
     * 有意增删行时，先跑生成器，再按实际值更新下面的数字。
     */
    @Test
    fun `row counts stay stable`() {
        val total = SettingsSearchIndex.pages.sumOf { it.rows.size }
        assertEquals("索引总行数变了：有意的增删请更新这个快照", 621, total)

        val byTab = SettingsSearchIndex.pages
            .groupingBy { it.tab }
            .fold(0) { acc, page -> acc + page.rows.size }
        assertEquals(
            "各 tab 行数变了：有意的增删请更新这个快照",
            mapOf(
                MainBottomNavDestination.Home to 351,
                MainBottomNavDestination.Shake to 38,
                MainBottomNavDestination.Notification to 50,
                MainBottomNavDestination.Extension to 182,
            ),
            byTab,
        )
    }

    private companion object {
        val PlaceholderRegex = Regex("""%\d+\$""")
    }
}
