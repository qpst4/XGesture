package com.slideindex.app.ui.search

import com.slideindex.app.ui.MainBottomNavDestination
import com.slideindex.app.ui.navigation.AppNavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置搜索的排序档位。
 *
 * 为什么值得单测：搜索是纯字符串匹配，档位顺序错了不会编译失败，只会在真机上表现成
 * "输入 xfq 搜不到悬浮球"或"精确标题被拼音结果挤到第二屏"。首字母档是 2026-12 新增的，
 * 它必须排在「包含」之后，否则短查询会把真正的命中压下去。
 */
class SettingsSearchRankTest {

    private fun item(title: String, isPage: Boolean = false) = SettingsSearchItem(
        title = title,
        pageTitle = "测试页",
        path = "首页 › 测试页",
        page = SettingsSearchPage(
            title = 0,
            tab = MainBottomNavDestination.Home,
            key = AppNavKey.FloatBall,
        ),
        isPage = isPage,
    )

    @Test
    fun `pinyin initials hit a chinese title`() {
        val items = listOf(item("悬浮球"), item("屏幕常亮"))
        val hits = rankSettingsSearch(items, "xfq")
        assertEquals("输入 xfq 应命中「悬浮球」", "悬浮球", hits.firstOrNull()?.title)
    }

    @Test
    fun `full pinyin still works`() {
        val items = listOf(item("悬浮球"), item("悬浮窗材质"))
        val hits = rankSettingsSearch(items, "xuanfuqiu")
        assertEquals("输入全拼应命中「悬浮球」", "悬浮球", hits.firstOrNull()?.title)
    }

    @Test
    fun `literal contains outranks initials`() {
        // 兄弟条目标题里真的含 "xfq"：它属于「包含」档（2），必须压在首字母档（4）前面。
        val items = listOf(item("悬浮球"), item("xfq 工具箱"))
        val hits = rankSettingsSearch(items, "xfq")
        assertEquals("字面包含应排在首字母命中之前", "xfq 工具箱", hits.firstOrNull()?.title)
        assertEquals(setOf("悬浮球", "xfq 工具箱"), hits.map { it.title }.toSet())
    }

    @Test
    fun `exact title outranks shorter prefix sibling`() {
        val items = listOf(item("悬浮球设置"), item("悬浮球"))
        val hits = rankSettingsSearch(items, "悬浮球")
        assertEquals("全等命中应排第一", "悬浮球", hits.firstOrNull()?.title)
    }

    @Test
    fun `latin titles match case-insensitively`() {
        val items = listOf(item("Display"), item("显示"))
        val hits = rankSettingsSearch(items, "DISP")
        assertEquals("Display", hits.firstOrNull()?.title)
    }

    @Test
    fun `blank query returns nothing`() {
        assertTrue(rankSettingsSearch(listOf(item("悬浮球")), "   ").isEmpty())
    }

    @Test
    fun `duplicate titles collapse to one hit`() {
        val items = listOf(item("悬浮球"), item("悬浮球"))
        assertEquals(1, rankSettingsSearch(items, "xfq").size)
    }

    @Test
    fun `mixed title matches by initials`() {
        val items = listOf(item("悬浮球 2.0"))
        assertTrue(
            "中英混排标题的首字母应可检索",
            rankSettingsSearch(items, "xfq").any { it.title == "悬浮球 2.0" },
        )
    }
}
