package com.slideindex.app.ui.search

import android.app.Application
import com.slideindex.app.ui.MainBottomNavDestination
import com.slideindex.app.ui.navigation.AppNavKey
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
    fun `ai service belongs to home and todo-specific ai settings stay in extension`() {
        listOf(
            AppNavKey.AiServiceHub,
            AppNavKey.AiServiceModels,
            AppNavKey.AiCommunityCatalog,
            AppNavKey.AiMagpieGateway,
        ).forEach { key ->
            assertEquals(
                "$key 应跟随首页的 AI 服务入口",
                MainBottomNavDestination.Home,
                SettingsSearchIndex.byKey.getValue(key).tab,
            )
        }
        listOf(
            AppNavKey.AiServiceRecognition,
            AppNavKey.AiServiceScenes,
            AppNavKey.AiServiceOcrRules,
        ).forEach { key ->
            assertEquals(
                "$key 属于待办识别链路，仍归扩展 tab",
                MainBottomNavDestination.Extension,
                SettingsSearchIndex.byKey.getValue(key).tab,
            )
        }
    }

    @Test
    fun `shared-key pages get unique result keys`() {
        // 索引允许多个标题共用同一路由（历史上的「内置动作」与「应用内直达」都落库根）：
        // 列表 key 必须带标题，否则 LazyColumn 抛重复 key（2026-12-11 真机崩溃）。
        // 现网索引已拆成各自路由，这条守卫用构造数据钉住 `settingsSearchPageItemKey` 的行为。
        val sharedPage = SettingsSearchPage(
            title = 0,
            tab = MainBottomNavDestination.Library,
            key = AppNavKey.LibraryHub,
        )
        val hits = listOf(
            SettingsSearchItem("内置动作", "库", "库", sharedPage, isPage = true),
            SettingsSearchItem("应用内直达", "库", "库", sharedPage, isPage = true),
        )
        val keys = hits.map { settingsSearchPageItemKey(it) }
        assertEquals("页面命中 key 重复", keys.size, keys.distinct().size)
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
        val byTab = SettingsSearchIndex.pages
            .groupingBy { it.tab }
            .fold(0) { acc, page -> acc + page.rows.size }
        // 2026-12-21：注入文本设置页新增注入方式开关（4）、快速输入悬浮窗设置（4），Extension +8。
        // 2026-12-23：新增独立界面主题设置页，Home +2（主题模式、图标底板）。
        // 2026-12-23：取词面板新增「文本区优先扫码」一行（Home +1）。
        // 2026-12-27：PR #183 的 AI 服务/待办条目入库，AI 服务配置收进扩展 hub（新增 3 行）并把三页从 Home 移到 Extension。
        // 2026-12-27：待办偏好页新增「更新节假日调休数据」一行（Extension +1）；搜索匹配特性空壳下拉暂不展示。
        // 2026-12-28：Dock 新增锁屏隐藏（Home +1），布局设置 13 行从 Extension 移至 Library。
        // 2026-12-28：Shizuku/Root 原生触摸接管新增 5 个设置行（Home +5）。
        // 2026-12-30：Dock 新增「菜单中显示应用快捷方式」一行（Home +1）。
        // 2027-01-01：全局长按新增「长按松手取词」一行（Extension +1）；同时校准 main 此前未同步的行数漂移。
        // 2027-01-01：合并上游 AI/OCR 设置调整后行数再增：Home 419 → 420、Extension 339 → 340（总行数 905 → 907）。
        // 2027-01-01：随后 main 又合入注入文本设置（Extension +6）与剪贴板历史容量（Extension +1），总行数 907 → 914。
        // 2027-01-02：AI 服务入口移回首页顶栏；扩展 hub 入口删除 1 行，4 个 AI 页共 22 行从 Extension 改挂 Home。
        // 2027-01-02：合入 feat/lightspeed-suite：扩展 hub 新增隐身入口 + 隐身设置页 3 行（Extension +4），
        //             库 hub 新增双环启动器入口 + 双环设置页 3 行（Library +4），总行数 913 → 921。
        // 2027-01-02：双环设置页新增内/外环的「添加快捷项」入口（Library +1），总行数 921 → 922。
        // 2027-01-02：移除双环齿轮启动器：库入口 1 行 + 双环设置页 4 行（Library -5），总行数 922 → 917。
        // 2027-01-02：库 hub 的「面板与启动」拆成两张卡并新增应用索引入口（Library +1），总行数 917 → 918。
        // 2027-01-02：移除一键隐身：扩展入口 1 行 + 隐身设置页 3 行（Extension -4），总行数 918 → 914。
        assertEquals("索引总行数变了：有意的增删请更新这个快照", 914, total)
        assertEquals(
            "各 tab 行数变了：有意的增删请更新这个快照",
            mapOf(
                // 2026-12-11：7 个内置组件搜索统一落库组件页——热点 4 行、通知 2 行、运行 4 行
                // 经 rowsKey 挂 Library；热点设置页条目保留（Home，4 行重复计）；HotNews 页移出索引；
                // 扩展 hub 新增热点入口行 +1（Extension）。
                // 2026-12-12：侧边面板模糊模式接入「悬浮面板模式」卡片（Home +1）。
                // 2026-12-13：剪贴板链接胶囊外观设置（链接分发页，Extension +13）。
                // 2026-12-13：库 hub 拆四个正常页面——库根 4 行 + 快捷方式页 4 行（Library +8），
                // 「内置动作」从扩展移回库（0 行，两 tab 都不变）。
                // 2026-12-13：扩展 → 库收口——组合动作/快速启动器/快捷轮盘/小组件面板/Shell 命令面板
                // 连带各自设置行改挂库（Library +），热点资讯数据源页改为库/扩展共用入口，
                // 扩展 hub 删「快捷轮盘」残留搜索行。
                // 2026-12-14：合并 PR #129——注入文本设置页 11 行 + 扩展 hub「注入文本」入口 1 行
                // （Extension +12），悬浮指针文本态/控件高亮/截图态三套参数 14 行（Home +14）。
                // 2026-12-14：三态样式收进「取词 → 提示样式」新页（Home +2：取词页入口行 + 页内总开关行）。
                // 2026-12-14：合并 PR #134 时按实际行数校准——主分支已有 5 行未同步的漂移，
                // 加上本 PR 剪贴板浮窗设置新增的 3 行（Extension 250 → 258）。
                // 2026-12-15：蜂窝/圆环/全息/HotNewsSettings 迁入 Library；侧边栏与剪贴板结构调整。
                // 2026-12-15：手势宏移到库动作与组件，并在库页增加搜索行（Library +1）。
                // 2026-12-15：Dock 设置页 15 行与首页 dock_title 行从 Library 迁到 Home（Home +16 / Library -16）。
                // 2026-12-16：剪贴板设置页平铺进侧边栏（行随页迁移，总数不变）；
                //             移除浮动剪贴板总开关行（Extension -1）；
                //             删除「剪贴板」分组标题与入口标题重复行（Extension -2）。
                // 2026-12-16：合并 PR #141/#142/#143 后按主分支实际行数校准（Home +1 / Library +1）；
                //             PR #140 新增全局图标「放大量」滑条（Home +1）；
                // 2026-12-16：扩展 hub 新增「Toast 记录」入口（Extension +1）。
                // 2026-12-18：搜索「动作与组件」开关入口 + 展示样式各加一行（Home +2）。
                // 2026-12-18：面板行为新增「全选文本弹出编辑胶囊」一行（Home +1）。
                // 2026-12-18：震动页新增「Dock 栏震动」一行（Home +1）。
                // 2026-12-19：Toast 记录入口从扩展 hub 移入通知滤盒三点菜单（Extension -1）。
                // 2026-12-19：圆环启动器删除「位置」搜索行（Library -1）。
                // 2026-12-19：悬浮面板材质新增「阴影显示开关」（Home +1）；同时把 main 此前
                //             未同步的 Extension +15 行计入（747 → 763）。
                // 2026-12-20：链接悬浮胶囊新增「长按文本触发 / 长按判定时长」（Extension +2）。
                // 2026-12-20：LSPosed 短信捕获开关新增搜索行（Extension +1）。
                // 2026-12-21：反馈批量新增隐藏快捷方式角标、取词页签极简、取词来源偏好
                //             （Home +3）；应用切换器纵向卡片样式、应用索引自定义入口
                //             （Extension +2）。
                // 2026-12-23：取词面板新增「文本区优先扫码」一行（Home +1）。
                // PR #183：AI 服务与待办接入搜索；2026-12-27 AI 服务配置入口移到扩展 hub：
                // Home 的 AI 三页与入口移出（Home 432 → 412），扩展 hub +1 行、AI hub 新页 3 行（Extension 300 → 334）。
                // 2027-01-01：全局长按新增「长按松手取词」一行（Extension +1）；同时校准 main 此前未同步的
                //             Extension 漂移 +16（扩展 hub 322 → 339，总行数 888 → 905）。
                // 2027-01-01：合并上游 AI/OCR 设置调整后 Home +1（420）、Extension +1（340），总行数 907。
                // 2027-01-01：main 后续注入文本设置 +6、剪贴板历史容量 +1（均 Extension），总行数 914。
                MainBottomNavDestination.Home to 442,
                MainBottomNavDestination.Shake to 38,
                MainBottomNavDestination.Library to 110,
                MainBottomNavDestination.Extension to 324,
            ),
            byTab,
        )
    }

    private companion object {
        val PlaceholderRegex = Regex("""%\d+\$""")
    }
}
