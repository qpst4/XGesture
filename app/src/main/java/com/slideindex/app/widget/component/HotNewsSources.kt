// i18n-ignore-file
package com.slideindex.app.widget.component

/** 热榜条目。id = 规范化 URL 的 SHA-1 前 30 位，同时用作收藏主键。 */
data class HotItem(
    val id: String,
    val title: String,
    val url: String,
    val sourceId: String,
    val sourceName: String,
    val rank: Int,
    val hotText: String? = null,
)

enum class HotSourceKind(val label: String) {
    DIRECT("直连"),
    AGGREGATE("聚合"),
    RSS("RSS"),
}

data class HotSource(
    val id: String,
    val name: String,
    val kind: HotSourceKind,
    val endpoint: String = "",
)

/** 19 个内置源：直连 5 / 聚合 8 / RSS 6。 */
object HotNewsSources {
    val ALL: List<HotSource> = listOf(
        HotSource("baidu", "百度热搜", HotSourceKind.DIRECT,
            "https://top.baidu.com/api/board?platform=wise&tab=realtime"),
        HotSource("toutiao", "头条热榜", HotSourceKind.DIRECT,
            "https://www.toutiao.com/hot-event/hot-board/?origin=toutiao_pc"),
        HotSource("bili", "B站排行", HotSourceKind.DIRECT,
            "https://api.bilibili.com/x/web-interface/ranking/v2?rid=0&type=all"),
        HotSource("github", "GitHub 趋势", HotSourceKind.DIRECT,
            "https://api.github.com/search/repositories?q=created:%3E2026-11-30&sort=stars&order=desc&per_page=15"),
        HotSource("juejin", "掘金热榜", HotSourceKind.DIRECT,
            "https://api.juejin.cn/content_api/v1/content/article_rank?category_id=1&type=hot&aid=2608&uuid=0&spider=0"),

        HotSource("weibo", "微博热搜", HotSourceKind.AGGREGATE),
        HotSource("zhihu", "知乎热榜", HotSourceKind.AGGREGATE),
        HotSource("douyin", "抖音热点", HotSourceKind.AGGREGATE),
        HotSource("thepaper", "澎湃热榜", HotSourceKind.AGGREGATE),
        HotSource("tieba", "贴吧热议", HotSourceKind.AGGREGATE),
        HotSource("hupu", "虎扑热帖", HotSourceKind.AGGREGATE),
        HotSource("v2ex", "V2EX 热门", HotSourceKind.AGGREGATE),
        HotSource("xueqiu", "雪球热帖", HotSourceKind.AGGREGATE),

        HotSource("ithome", "IT 之家", HotSourceKind.RSS, "https://www.ithome.com/rss/"),
        HotSource("sspai", "少数派", HotSourceKind.RSS, "https://sspai.com/feed"),
        HotSource("ifanr", "爱范儿", HotSourceKind.RSS, "https://www.ifanr.com/feed"),
        HotSource("geekpark", "极客公园", HotSourceKind.RSS, "https://www.geekpark.net/rss"),
        HotSource("leiphone", "雷锋网", HotSourceKind.RSS, "https://www.leiphone.com/feed"),
        HotSource("solidot", "Solidot", HotSourceKind.RSS, "https://www.solidot.org/index.rss"),
    )

    fun byId(id: String): HotSource = ALL.firstOrNull { it.id == id } ?: ALL.first()
}
