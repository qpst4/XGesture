package com.slideindex.app.widget.component

import android.content.Context
import android.util.Xml
import com.slideindex.app.R
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 热榜数据层：19 源取数、URL 规范化去重、磁盘缓存（TTL）。
 *
 * 逆向结论对应关系：
 * - 聚合端点 `{base}/api/s?id=<sourceId>`，多实例顺序 failover；
 * - 去重键 = 规范化 URL 的 SHA-1 前 30 位；
 * - 缓存 `cacheDir/hotnews/<id>.json`，TTL 由调用方给（对应 `hot_news_refresh_minutes`）。
 */
class HotNewsRepository(
    private val context: Context,
    private val aggregateBases: List<String> = listOf(DEFAULT_AGGREGATE_BASE),
) {

    data class LoadResult(
        val items: List<HotItem>,
        val fromCache: Boolean,
        val fetchedAt: Long,
        val error: String? = null,
        /**
         * item.id → 发布时间（epoch millis）。只有 RSS 解析会填；聚合 / 直连没有发布时间，
         * 保持空表（UI 按「无时间」排序）。
         */
        val publishedAt: Map<String, Long> = emptyMap(),
    )

    /** 一次抓取的原始结果：条目 + RSS 才有的发布时间旁表。 */
    private data class Fetched(
        val items: List<HotItem>,
        val publishedAt: Map<String, Long> = emptyMap(),
    )

    /** 磁盘缓存内容：条目、发布时间旁表、写入时刻。 */
    private data class CachedItems(
        val items: List<HotItem>,
        val publishedAt: Map<String, Long>,
        val savedAt: Long,
    )

    private val cacheDir: File get() = File(context.cacheDir, "hotnews").apply { mkdirs() }

    suspend fun load(source: HotSource, ttlMs: Long, force: Boolean = false): LoadResult =
        withContext(Dispatchers.IO) {
            val cached = readCache(source.id)
            val now = System.currentTimeMillis()
            if (!force && cached != null && now - cached.savedAt <= ttlMs) {
                return@withContext LoadResult(
                    items = cached.items,
                    fromCache = true,
                    fetchedAt = cached.savedAt,
                    publishedAt = cached.publishedAt,
                )
            }
            val fetched = runCatching { fetch(source) }
            fetched.fold(
                onSuccess = { result ->
                    if (result.items.isEmpty()) {
                        LoadResult(
                            items = cached?.items.orEmpty(),
                            fromCache = cached != null,
                            fetchedAt = cached?.savedAt ?: now,
                            error = context.getString(R.string.hot_news_add_custom_empty_feed),
                            publishedAt = cached?.publishedAt.orEmpty(),
                        )
                    } else {
                        writeCache(source.id, result.items, result.publishedAt)
                        LoadResult(
                            items = result.items,
                            fromCache = false,
                            fetchedAt = now,
                            publishedAt = result.publishedAt,
                        )
                    }
                },
                onFailure = { t ->
                    LoadResult(
                        items = cached?.items.orEmpty(),
                        fromCache = cached != null,
                        fetchedAt = cached?.savedAt ?: now,
                        error = t.message ?: t.javaClass.simpleName,
                        publishedAt = cached?.publishedAt.orEmpty(),
                    )
                },
            )
        }

    private fun fetch(source: HotSource): Fetched = when (source.kind) {
        HotSourceKind.DIRECT -> Fetched(fetchDirect(source))
        HotSourceKind.AGGREGATE -> Fetched(fetchAggregate(source))
        HotSourceKind.RSS -> fetchRss(source)
    }

    // ---------------------------------------------------------------- 直连

    private fun fetchDirect(source: HotSource): List<HotItem> {
        val url = when (source.id) {
            "github" -> {
                val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -7) }
                val since = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                "https://api.github.com/search/repositories?q=created:%3E$since&sort=stars&order=desc&per_page=15"
            }
            else -> source.endpoint
        }
        // B 站接口要求带 Referer，否则部分网络环境直接 412；其它源不受影响。
        val headers = if (source.id == "bili") BILI_HEADERS else emptyMap()
        val body = httpGet(url, accept = "application/json", headers = headers)
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        return when (source.id) {
            "baidu" -> parseBaidu(root, source)
            "toutiao" -> parseToutiao(root, source)
            "bili" -> parseBili(root, source)
            "github" -> parseGithub(root, source)
            "juejin" -> parseJuejin(root, source)
            else -> emptyList()
        }
    }

    private fun parseBaidu(root: JSONObject, source: HotSource): List<HotItem> {
        val out = ArrayList<HotItem>()
        val cards = root.optJSONObject("data")?.optJSONArray("cards") ?: return out
        for (i in 0 until cards.length()) {
            // 实际结构：data.cards[].content[].content[]（外层是 tab 卡片，内层才是热搜条目）
            val blocks = cards.optJSONObject(i)?.optJSONArray("content") ?: continue
            for (j in 0 until blocks.length()) {
                val block = blocks.optJSONObject(j) ?: continue
                val inner = block.optJSONArray("content") ?: continue
                for (k in 0 until inner.length()) {
                    val o = inner.optJSONObject(k) ?: continue
                    val word = o.optString("word").trim()
                    if (word.isEmpty()) continue
                    val link = o.optString("url").ifEmpty {
                        "https://www.baidu.com/s?wd=" + URLEncoder.encode(word, "UTF-8")
                    }
                    val hot = o.optString("hotScore").ifBlank { o.optString("hotTag") }.ifBlank { null }
                    out += buildItem(source, word, link, hot, out.size + 1)
                }
            }
        }
        return out
    }

    private fun parseToutiao(root: JSONObject, source: HotSource): List<HotItem> {
        val out = ArrayList<HotItem>()
        val data = root.optJSONArray("data") ?: return out
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            val title = o.optString("Title").trim()
            if (title.isEmpty()) continue
            val url = o.optString("Url").ifEmpty { o.optString("url") }
            out += buildItem(source, title, url, o.optString("HotValue").ifEmpty { null }, out.size + 1)
        }
        return out
    }

    private fun parseBili(root: JSONObject, source: HotSource): List<HotItem> {
        val out = ArrayList<HotItem>()
        val list = root.optJSONObject("data")?.optJSONArray("list") ?: return out
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            if (title.isEmpty()) continue
            val url = biliVideoUrl(
                bvid = o.optString("bvid").trim(),
                rawUrl = o.optString("short_link").trim(),
                title = title,
            )
            val view = o.optJSONObject("stat")?.optLong("view")?.takeIf { it > 0 }?.toString()
            out += buildItem(source, title, url, view, out.size + 1)
        }
        return out
    }

    /**
     * B 站条目链接规范化，保证最终一定是可加载的 http(s) 地址：
     * 1. `bvid` 非空 → `https://www.bilibili.com/video/<bvid>`；
     * 2. 原始地址是 `bilibili://video/<aid>` → `https://www.bilibili.com/video/av<aid>`；
     * 3. 原始地址本身就是 http/https → 原样保留；
     * 4. 其余（空 / 站内相对路径 / 其它 scheme）→ 搜索页兜底。
     */
    private fun biliVideoUrl(bvid: String, rawUrl: String, title: String): String {
        if (bvid.isNotEmpty()) return "https://www.bilibili.com/video/$bvid"
        biliVideoFromScheme(rawUrl)?.let { return it }
        if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) return rawUrl
        return "https://search.bilibili.com/all?keyword=" + URLEncoder.encode(title, "UTF-8")
    }

    /** `bilibili://video/<aid>` 或 `bilibili://video/av<aid>` → 规范视频页；其它 scheme 返回 null。 */
    private fun biliVideoFromScheme(rawUrl: String): String? {
        if (rawUrl.isEmpty()) return null
        val uri = runCatching { java.net.URI(rawUrl) }.getOrNull() ?: return null
        if (!uri.scheme.equals("bilibili", ignoreCase = true)) return null
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty().trim('/')
        val aid = when {
            host.equals("video", ignoreCase = true) -> path.substringBefore('/')
            path.startsWith("video/") -> path.removePrefix("video/").substringBefore('/')
            else -> ""
        }
        if (aid.isEmpty()) return null
        val av = if (aid.startsWith("av", ignoreCase = true)) aid else "av$aid"
        return "https://www.bilibili.com/video/$av"
    }

    private fun parseGithub(root: JSONObject, source: HotSource): List<HotItem> {
        val out = ArrayList<HotItem>()
        val items = root.optJSONArray("items") ?: return out
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val name = o.optString("full_name").trim()
            if (name.isEmpty()) continue
            val stars = o.optLong("stargazers_count").takeIf { it > 0 }?.toString()
            out += buildItem(source, name, o.optString("html_url"), stars, out.size + 1)
        }
        return out
    }

    private fun parseJuejin(root: JSONObject, source: HotSource): List<HotItem> {
        val out = ArrayList<HotItem>()
        val data = root.optJSONArray("data") ?: return out
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            val content = o.optJSONObject("content") ?: continue
            val title = content.optString("title").trim()
            if (title.isEmpty()) continue
            val id = content.optString("content_id").ifEmpty { o.optString("content_id") }
            val url = if (id.isNotEmpty()) "https://juejin.cn/post/$id" else ""
            out += buildItem(source, title, url, null, out.size + 1)
        }
        return out
    }

    // ---------------------------------------------------------------- 聚合

    private fun fetchAggregate(source: HotSource): List<HotItem> {
        var lastError: Throwable? = null
        for (baseRaw in aggregateBases) {
            val base = baseRaw.trim().trimEnd('/')
            if (base.isEmpty()) continue
            try {
                val body = httpGet("$base/api/s?id=${source.id}", accept = "application/json")
                val root = JSONObject(body)
                if (root.optString("status") == "failed") continue
                val items = root.optJSONArray("items") ?: return emptyList()
                val out = ArrayList<HotItem>()
                for (i in 0 until items.length()) {
                    val o = items.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    if (title.isEmpty()) continue
                    var url = o.optString("mobileUrl")
                    if (!url.startsWith("http://") && !url.startsWith("https://")) url = o.optString("url")
                    val hot = o.optJSONObject("extra")?.optString("info")?.takeIf { it.isNotBlank() }
                    out += buildItem(source, title, url, hot, i + 1)
                }
                return out
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException(context.getString(R.string.hot_news_no_aggregate_url))
    }

    // ---------------------------------------------------------------- RSS

    private fun fetchRss(source: HotSource): Fetched {
        if (source.endpoint.isBlank()) error(context.getString(R.string.hot_news_missing_feed_url))
        val conn = open(source.endpoint, "application/rss+xml, application/xml, text/xml")
        conn.inputStream.use { input ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setInput(input, "UTF-8")
            val out = ArrayList<HotItem>()
            // RSS 2.0 的 pubDate、Dublin Core 的 dc:date、Atom 的 published / updated 都可能出现；
            // 抓不到或解析失败一律 null，交给 UI 按「无时间」排在后面。
            val publishedAt = HashMap<String, Long>()
            var title: String? = null
            var link: String? = null
            var published: Long? = null
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                        "item", "entry" -> {
                            title = null
                            link = null
                            published = null
                        }
                        "title" -> title = parser.nextText().trim()
                        "link" -> {
                            val href = parser.getAttributeValue("http://www.w3.org/1999/xlink", "href")
                                ?: parser.getAttributeValue(null, "href")
                            link = href ?: runCatching { parser.nextText().trim() }.getOrDefault("")
                        }
                        "pubdate", "published", "updated", "date" -> {
                            published = parsePublishedAt(runCatching { parser.nextText() }.getOrNull())
                        }
                    }
                    XmlPullParser.END_TAG -> if (
                        parser.name.equals("item", ignoreCase = true) ||
                        parser.name.equals("entry", ignoreCase = true)
                    ) {
                        val t = title
                        if (!t.isNullOrEmpty()) {
                            val item = buildItem(source, t, link.orEmpty(), null, out.size + 1)
                            out += item
                            published?.let { publishedAt[item.id] = it }
                        }
                    }
                }
                parser.next()
            }
            return Fetched(out, publishedAt)
        }
    }

    /**
     * RSS / Atom 时间文本 → epoch millis。
     *
     * 覆盖三类常见写法：
     * - ISO 8601（`dc:date`、Atom `published` / `updated`）：`2026-12-08T10:00:00+08:00`；
     * - RFC 822（RSS `pubDate`）：`Tue, 08 Dec 2026 10:00:00 +0800`；
     * - 无时区的 `yyyy-MM-dd HH:mm:ss` 兜底（按 UTC 记）。
     * 解析失败返回 null，不抛异常。
     */
    private fun parsePublishedAt(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        runCatching { OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME) }
            .getOrNull()?.let { return it.toInstant().toEpochMilli() }
        runCatching { Instant.parse(text) }.getOrNull()?.let { return it.toEpochMilli() }
        runCatching { LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME) }
            .getOrNull()?.let { return it.toInstant(ZoneOffset.UTC).toEpochMilli() }
        runCatching { ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME) }
            .getOrNull()?.let { return it.toInstant().toEpochMilli() }
        for (pattern in FALLBACK_DATE_PATTERNS) {
            runCatching { SimpleDateFormat(pattern, Locale.US).parse(text)?.time }
                .getOrNull()?.let { return it }
        }
        return null
    }

    // ---------------------------------------------------------------- 公共

    private fun buildItem(
        source: HotSource,
        title: String,
        url: String,
        hot: String?,
        rank: Int,
    ): HotItem {
        // 明文 http 会被系统拦（ERR_CLEARTEXT_NOT_PERMITTED），统一升级成 https。
        val rawUrl = url.ifBlank { "https://www.baidu.com/s?wd=" + URLEncoder.encode(title, "UTF-8") }
        val finalUrl = if (rawUrl.startsWith("http://")) {
            "https://" + rawUrl.removePrefix("http://")
        } else {
            rawUrl
        }
        return HotItem(
            id = itemId(finalUrl),
            title = title,
            url = finalUrl,
            sourceId = source.id,
            sourceName = source.name,
            rank = rank,
            hotText = hot,
        )
    }

    private fun httpGet(
        urlText: String,
        accept: String,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val conn = open(urlText, accept, headers)
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            error("HTTP $code")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun open(
        urlText: String,
        accept: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpURLConnection {
        val conn = (URL(urlText).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", accept)
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0 Mobile Safari/537.36",
            )
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
            instanceFollowRedirects = true
        }
        return conn
    }

    /** 规范化 URL → SHA-1 取前 30 字符（对应 HotItem.id）。 */
    private fun itemId(url: String): String {
        val normalized = normalizeUrl(url)
        val digest = MessageDigest.getInstance("SHA-1").digest(normalized.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return hex.take(30)
    }

    private fun normalizeUrl(raw: String): String {
        val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull()
            ?: return raw.trim().lowercase(Locale.ROOT)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: "https"
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.rawPath.orEmpty()
        val kept = ArrayList<String>()
        uri.rawQuery?.split('&')?.forEach { pair ->
            if (pair.isBlank()) return@forEach
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            if (key.startsWith("utm_") || key in TRACKING_PARAMS) return@forEach
            kept += pair
        }
        val query = if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
        return "$scheme://$host$path$query"
    }

    // ---------------------------------------------------------------- 缓存

    private fun cacheFile(sourceId: String): File =
        File(cacheDir, sourceId.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".json")

    /**
     * 设置页行内 meta 用：只读磁盘缓存摘要（条数 + 保存时间），**不触发网络**。
     *
     * 返回 null 表示该源还没有可用缓存（页面上显示「等待刷新」）。调用方负责放到 IO 线程。
     */
    fun cachedSummary(sourceId: String): Pair<Int, Long>? =
        readCache(sourceId)?.let { it.items.size to it.savedAt }

    private fun readCache(sourceId: String): CachedItems? {
        val f = cacheFile(sourceId)
        if (!f.exists()) return null
        val savedAt = f.lastModified()
        val parsed = runCatching {
            val arr = JSONArray(f.readText())
            val list = ArrayList<HotItem>(arr.length())
            val publishedAt = HashMap<String, Long>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val item = HotItem(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    url = o.getString("url"),
                    sourceId = o.getString("sourceId"),
                    sourceName = o.getString("sourceName"),
                    rank = o.optInt("rank", i + 1),
                    hotText = o.optString("hotText").takeIf { it.isNotBlank() },
                )
                list += item
                // 旧缓存没有这个字段 → 0；保持 null 语义（无发布时间）。
                o.optLong("publishedAt", 0L).takeIf { it > 0L }?.let { publishedAt[item.id] = it }
            }
            CachedItems(list, publishedAt, savedAt)
        }.getOrNull() ?: return null
        return parsed
    }

    private fun writeCache(sourceId: String, items: List<HotItem>, publishedAt: Map<String, Long>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("url", item.url)
                        .put("sourceId", item.sourceId)
                        .put("sourceName", item.sourceName)
                        .put("rank", item.rank)
                        .put("hotText", item.hotText.orEmpty())
                        .put("publishedAt", publishedAt[item.id] ?: 0L),
                )
            }
            val target = cacheFile(sourceId)
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
            target.setLastModified(System.currentTimeMillis())
        }
    }

    companion object {
        const val DEFAULT_AGGREGATE_BASE = "https://newsnow.busiyi.world"

        /** B 站接口需要的额外请求头，只用于 bili 源。 */
        private val BILI_HEADERS = mapOf("Referer" to "https://www.bilibili.com/")

        /** 与逆向结果一致的 16 个跟踪参数。 */
        private val TRACKING_PARAMS = setOf(
            "from", "refer", "referer", "spm", "share_token", "share_from", "band_rank", "t",
            "sa", "iz", "lk3s", "x-expires", "x-signature", "wfr", "fee", "source",
        )

        /** RSS 时间兜底格式：无时区的 `yyyy-MM-dd HH:mm:ss`、带 `Z` / `+0800` 的变体。 */
        private val FALLBACK_DATE_PATTERNS = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
        )
    }
}
