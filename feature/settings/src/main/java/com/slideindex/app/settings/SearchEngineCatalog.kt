package com.slideindex.app.settings

import android.content.Context
import com.slideindex.app.settings.R

object SearchEngineCatalog {
    private fun safeString(context: Context, resId: Int, fallback: String): String =
        runCatching { context.getString(resId) }.getOrDefault(fallback)

    /**
     * 新装默认集：只放"通用搜索 + 高频内容站"，且保证没装对应 App 时也能用。
     * 刻意不放 QQ / 微信 / 淘宝 / 美团：它们是 App 内搜索或深链，没装就是点了没反应，
     * 首启面板里出现容易让人以为坏了；需要的用户在"添加搜索引擎"里能自己加。
     */
    fun defaultEngines(context: Context): List<SearchEngineConfig> = listOf(
        SearchEngineConfig(
            id = "default-google",
            name = "Google",
            engineType = SearchEngineType.DIRECT_LINK,
            searchLink = "https://www.google.com/search?q=%s",
            sortOrder = 0,
        ),
        SearchEngineConfig(
            id = "default-duckduckgo",
            name = "DuckDuckGo",
            engineType = SearchEngineType.DIRECT_LINK,
            searchLink = "https://duckduckgo.com/?q=%s",
            sortOrder = 1,
        ),
        SearchEngineConfig(
            id = "default-bilibili",
            name = safeString(context, R.string.default_engine_bilibili, "Bilibili"),
            engineType = SearchEngineType.DIRECT_LINK,
            searchLink = "bilibili://search?keyword=%q",
            targetPackage = "com.example.piliplus",
            sortOrder = 2,
        ),
        SearchEngineConfig(
            id = "default-weibo",
            name = safeString(context, R.string.default_engine_weibo, "微博"),  // i18n-ignore
            engineType = SearchEngineType.DIRECT_LINK,
            searchLink = "sinaweibo://searchall?q=%s",
            targetPackage = "com.sina.weibo",
            sortOrder = 3,
        ),
        SearchEngineConfig(
            id = "default-zhihu",
            name = safeString(context, R.string.default_engine_zhihu, "知乎"),  // i18n-ignore
            engineType = SearchEngineType.DIRECT_LINK,
            searchLink = "zhihu://search?q=%s",
            targetPackage = "com.zhihu.android",
            sortOrder = 4,
        ),
        SearchEngineConfig(
            id = "default-douyin",
            name = safeString(context, R.string.default_engine_douyin, "抖音"),  // i18n-ignore
            engineType = SearchEngineType.JUMP_TO_ACTIVITY,
            searchLink = "snssdk1128://search/result?keyword=%s",
            targetPackage = "com.ss.android.ugc.aweme",
            targetActivity = "com.ss.android.ugc.aweme.search.activity.SearchResultActivity",
            sortOrder = 5,
        ),
        SearchEngineConfig(
            id = "default-xhs",
            name = safeString(context, R.string.default_engine_xhs, "小红书"),  // i18n-ignore
            engineType = SearchEngineType.DIRECT_LINK,
            searchLink = "xhsdiscover://search/result?keyword=%s",
            targetPackage = "com.xingin.xhs",
            sortOrder = 6,
        ),
    )
}
