package com.slideindex.app.inject

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.slideindex.app.clipboard.ClipboardAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「注入文本」里的占位符：编辑时插标签，执行时替换成真值。
 *
 * 语法统一是 `${key}`（带花括号），原因：Shell 里 `$date` 会被 shell 自己当成变量吞掉，
 * 而 `${date}` 在替换后被我们换成具体值，不会残留任何 `$`。
 *
 * 只有这几个固定 key，没有表达式求值——占位符是给人看的，不是模板语言。
 * 未知的 `${...}` 原样保留：用户可能就是想把这段字面量注入进输入框。
 */
object InjectTextPlaceholders {

    const val DATE = "date"
    const val TIME = "time"
    const val DATETIME = "datetime"
    const val WEEKDAY = "weekday"
    const val TIMESTAMP = "timestamp"
    /** 毫秒级时间戳（Unix epoch 毫秒）。 */
    const val TIMESTAMP_MS = "timestamp_ms"
    const val CLIPBOARD = "clipboard"
    /** 快速输入触发时命中的触发词原文（正则匹配到的整段文本）。 */
    const val MATCH = "match"
    const val YEAR = "yyyy"
    const val MONTH = "MM"
    const val DAY = "dd"
    const val HOUR = "HH"
    const val MINUTE = "mm"
    const val SECOND = "ss"
    /** 注入后的光标落点占位符：最终文本中会被移除，只用于定位光标。 */
    const val CURSOR = "cursor"
    /** expansion 内部的光标哨兵，注入前必须剥离并换算为光标位置。 */
    const val CURSOR_MARKER = "\uE000"

    enum class PlaceholderGroup(val keys: List<String>) {
        DATE_TIME(
            listOf(
                DATETIME, DATE, TIME, WEEKDAY, TIMESTAMP, TIMESTAMP_MS,
                YEAR, MONTH, DAY, HOUR, MINUTE, SECOND,
            ),
        ),
        INPUT(listOf(CLIPBOARD, MATCH)),
        CURSOR_POSITION(listOf(CURSOR)),
    }

    /** 编辑框下方占位符按类别分区。 */
    val GROUPS: List<PlaceholderGroup> = PlaceholderGroup.entries

    /** 兼容旧调用：所有占位符的扁平顺序。 */
    val KEYS: List<String> = GROUPS.flatMap { it.keys }

    fun token(key: String): String = "\${$key}"

    private val clipboardTokenRegex = Regex("""\$\{clipboard(?:\[([^\]]*)\])?\}""")
    internal const val MAX_CLIPBOARD_HISTORY_QUERY = 2000
    private const val CLIPBOARD_HISTORY_CACHE_MS = 1_000L
    private const val CLIPBOARD_HISTORY_CACHE_NS = CLIPBOARD_HISTORY_CACHE_MS * 1_000_000L

    private data class ClipboardHistoryCache(
        val loadedAtNanos: Long,
        val fetchedLimit: Int,
        val texts: List<String>,
    )

    @Volatile
    private var clipboardHistoryCache: ClipboardHistoryCache? = null

    /**
     * 把 `content` 里的 `${key}` 换成当前值；[now] 只给单测注入固定时间用；
     * [match] 是快速输入触发词命中的原文（没有匹配上下文时为空串）；
     * [regexText]/[regexPattern] 是条目内配置的“正则文本提取”分区。
     */
    fun expand(
        context: Context,
        content: String,
        now: Date = Date(),
        match: String = "",
        regexText: String = "",
        regexPattern: String = "",
    ): String {
        if (content.isEmpty() || !content.contains("\${")) return content

        // 正则分组变量在最后替换 match 之前处理；正则源文本本身支持所有普通占位符，
        // 但不支持用 `${1}` 再嵌套引用正则分组，避免递归求值。
        var out = expandBase(context, content, now)
        val regex = if (regexPattern.isBlank()) null else runCatching { Regex(regexPattern) }.getOrNull()
        if (regex != null) {
            val source = expandBase(
                context, regexText, now, match, replaceMatch = true,
            ).replace(CURSOR_MARKER, "")
            val result = regex.find(source)
            val groupCount = runCatching {
                regex.toPattern().matcher("").groupCount()
            }.getOrDefault(0)
            for (index in 0..groupCount) {
                val value = result?.groupValues?.getOrNull(index).orEmpty()
                out = out.replace("\${$index}", value)
            }
        }
        // match 最后替换：匹配原文里即使含 ${date}/${1} 这类字面量也不做二次展开。
        return out.replace(token(MATCH), match)
    }

    /** 重占位符展开的异步入口；剪贴板历史查询和用户正则不得阻塞 UI / 无障碍主线程。 */
    suspend fun expandAsync(
        context: Context,
        content: String,
        now: Date = Date(),
        match: String = "",
        regexText: String = "",
        regexPattern: String = "",
    ): String = withContext(Dispatchers.Default) {
        expand(
            context = context,
            content = content,
            now = now,
            match = match,
            regexText = regexText,
            regexPattern = regexPattern,
        )
    }

    /** 普通占位符展开；是否替换 match 由调用方决定（主文本最后替换）。 */
    private fun expandBase(
        context: Context,
        content: String,
        now: Date,
        match: String = "",
        replaceMatch: Boolean = false,
    ): String {
        if (content.isEmpty() || !content.contains("\${")) return content
        val locale = Locale.getDefault()
        val date = SimpleDateFormat("yyyy-MM-dd", locale).format(now)
        val time = SimpleDateFormat("HH:mm", locale).format(now)
        val datetime = SimpleDateFormat("yyyy-MM-dd HH:mm", locale).format(now)
        val weekday = SimpleDateFormat("EEEE", locale).format(now)
        val year = SimpleDateFormat("yyyy", locale).format(now)
        val month = SimpleDateFormat("MM", locale).format(now)
        val day = SimpleDateFormat("dd", locale).format(now)
        val hour = SimpleDateFormat("HH", locale).format(now)
        val minute = SimpleDateFormat("mm", locale).format(now)
        val second = SimpleDateFormat("ss", locale).format(now)
        var out = content
        // 长的先换：`${datetime}` 必须早于 `${date}` 处理，否则会被拆成两半。
        out = out.replace(token(DATETIME), datetime)
        out = out.replace(token(DATE), date)
        out = out.replace(token(TIME), time)
        out = out.replace(token(WEEKDAY), weekday)
        out = out.replace(token(TIMESTAMP), (now.time / 1000L).toString())
        out = out.replace(token(TIMESTAMP_MS), now.time.toString())
        // 单段年月日时分秒：拼任意格式用（2026/12/13、13:09 之类）。
        out = out.replace(token(YEAR), year)
        out = out.replace(token(MONTH), month)
        out = out.replace(token(DAY), day)
        out = out.replace(token(HOUR), hour)
        out = out.replace(token(MINUTE), minute)
        out = out.replace(token(SECOND), second)
        out = out.replace(token(CURSOR), CURSOR_MARKER)
        out = replaceClipboardTokens(context, out)
        if (replaceMatch) out = out.replace(token(MATCH), match)
        return out
    }

    /**
     * `${clipboard}` 与 `${clipboard[0]}`：最近一条剪贴板内容；
     * `${clipboard[n]}`：历史第 n 条（0 是最近一条）；`${clipboard[a:b]}`：第 a..b-1 条，
     * 多条切片用换行连接。历史不存在时回退到系统剪贴板当前内容。
     */
    private fun replaceClipboardTokens(context: Context, text: String): String {
        if (!text.contains("\${clipboard")) return text
        val specs = clipboardTokenRegex.findAll(text).map { it.groupValues[1] }.toList()
        if (specs.isEmpty()) return text
        val needed = requiredHistoryCount(specs)
        val history = clipboardHistory(context, needed)
        return clipboardTokenRegex.replace(text) { match ->
            val spec = match.groupValues[1]
            when {
                spec.isEmpty() -> history.firstOrNull() ?: clipboardText(context)
                spec.contains(':') -> {
                    val parts = spec.split(':')
                    if (parts.size != 2) return@replace match.value
                    val startRaw = parts[0].trim()
                    val endRaw = parts[1].trim()
                    val start = if (startRaw.isEmpty()) 0 else startRaw.toIntOrNull() ?: return@replace match.value
                    val end = if (endRaw.isEmpty()) history.size else endRaw.toIntOrNull() ?: return@replace match.value
                    sliceHistory(history, start, end).joinToString("\n")
                }
                else -> {
                    val index = spec.trim().toIntOrNull() ?: return@replace match.value
                    val normalized = normalizeIndex(index, history.size) ?: return@replace ""
                    history.getOrNull(normalized) ?: clipTextIfIndexZero(context, index)
                }
            }
        }
    }

    private fun clipTextIfIndexZero(context: Context, index: Int): String =
        if (index == 0) clipboardText(context) else ""

    internal fun sliceHistory(history: List<String>, start: Int, end: Int): List<String> {
        val from = (if (start < 0) history.size + start else start).coerceIn(0, history.size)
        val to = (if (end < 0) history.size + end else end).coerceIn(0, history.size)
        if (to <= from) return emptyList()
        return history.subList(from, to)
    }

    internal fun normalizeIndex(index: Int, size: Int): Int? {
        val normalized = if (index < 0) size + index else index
        return normalized.takeIf { it in 0 until size }
    }

    internal fun requiredHistoryCount(specs: List<String>): Int {
        var needed = 1
        specs.forEach { spec ->
            if (spec.isEmpty()) return@forEach
            val parts = spec.split(':')
            if (parts.size == 2) {
                val startRaw = parts[0].trim()
                val endRaw = parts[1].trim()
                val start = startRaw.toIntOrNull()
                val end = endRaw.toIntOrNull()
                // 开放结尾、负下标都依赖完整历史长度，必须取到上限；否则只能拿到截断列表。
                if (startRaw.isNotEmpty() && (start == null || start < 0)) {
                    return MAX_CLIPBOARD_HISTORY_QUERY
                }
                if (endRaw.isEmpty() || end == null || end < 0) {
                    return MAX_CLIPBOARD_HISTORY_QUERY
                }
                if (end > needed) needed = end
            } else {
                spec.trim().toIntOrNull()?.let { index ->
                    if (index < 0) return MAX_CLIPBOARD_HISTORY_QUERY
                    if (index + 1 > needed) needed = index + 1
                }
            }
        }
        return needed.coerceAtMost(MAX_CLIPBOARD_HISTORY_QUERY)
    }

    private fun clipboardHistory(context: Context, limit: Int): List<String> {
        val nowNanos = System.nanoTime()
        clipboardHistoryCache?.let { cached ->
            if (nowNanos - cached.loadedAtNanos in 0 until CLIPBOARD_HISTORY_CACHE_NS &&
                cached.fetchedLimit >= limit
            ) {
                return cached.texts.take(limit)
            }
        }
        val appContext = context.applicationContext
        val repository = ClipboardAccess.repository
        var texts = if (repository != null) {
            val history = runCatching { repository.recentClipboardTexts(limit) }
                .getOrDefault(emptyList())
            history
        } else {
            emptyList()
        }
        if (texts.isEmpty()) {
            val fallback = clipboardText(appContext)
            if (fallback.isNotEmpty()) texts = listOf(fallback)
        }
        clipboardHistoryCache = ClipboardHistoryCache(
            loadedAtNanos = nowNanos,
            fetchedLimit = limit,
            texts = texts,
        )
        return texts.take(limit)
    }

    /** 读系统剪贴板第一段文本；读不到就给空串（`${clipboard}` 不能留成字面量）。 */
    fun clipboardText(context: Context): String {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return ""
        val clip: ClipData = manager.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        val text = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
        return text.trim()
    }

    /** 面板里标签按钮上显示的字面量（`${date}` 原样展示，避免用户以为要写日期格式）。 */
    fun describe(key: String): String = token(key)

    /** 去掉光标哨兵；返回清除后的文本和光标位置（无占位符时位于末尾）。 */
    fun expandWithCursor(
        context: Context,
        content: String,
        now: Date = Date(),
        match: String = "",
        regexText: String = "",
        regexPattern: String = "",
    ): Pair<String, Int> {
        val expanded = expand(
            context, content, now = now, match = match,
            regexText = regexText, regexPattern = regexPattern,
        )
        val marker = expanded.indexOf(CURSOR_MARKER)
        val clean = expanded.replace(CURSOR_MARKER, "")
        return clean to (if (marker >= 0) marker.coerceAtMost(clean.length) else clean.length)
    }
}
