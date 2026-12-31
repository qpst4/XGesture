package com.slideindex.app.inject

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
            listOf(DATETIME, DATE, TIME, WEEKDAY, TIMESTAMP, YEAR, MONTH, DAY, HOUR, MINUTE, SECOND),
        ),
        INPUT(listOf(CLIPBOARD, MATCH)),
        CURSOR_POSITION(listOf(CURSOR)),
    }

    /** 编辑框下方占位符按类别分区。 */
    val GROUPS: List<PlaceholderGroup> = PlaceholderGroup.entries

    /** 兼容旧调用：所有占位符的扁平顺序。 */
    val KEYS: List<String> = GROUPS.flatMap { it.keys }

    fun token(key: String): String = "\${$key}"

    /**
     * 把 `content` 里的 `${key}` 换成当前值；[now] 只给单测注入固定时间用；
     * [match] 是快速输入触发词命中的原文（没有匹配上下文时为空串）。
     */
    fun expand(
        context: Context,
        content: String,
        now: Date = Date(),
        match: String = "",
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
        // 单段年月日时分秒：拼任意格式用（2026/12/13、13:09 之类）。
        out = out.replace(token(YEAR), year)
        out = out.replace(token(MONTH), month)
        out = out.replace(token(DAY), day)
        out = out.replace(token(HOUR), hour)
        out = out.replace(token(MINUTE), minute)
        out = out.replace(token(SECOND), second)
        out = out.replace(token(CURSOR), CURSOR_MARKER)
        if (out.contains(token(CLIPBOARD))) {
            out = out.replace(token(CLIPBOARD), clipboardText(context))
        }
        // 最后替换 match：匹配原文里即使含 ${date} 这类字面量也不做二次展开。
        if (out.contains(token(MATCH))) {
            out = out.replace(token(MATCH), match)
        }
        return out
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
    ): Pair<String, Int> {
        val expanded = expand(context, content, now = now, match = match)
        val marker = expanded.indexOf(CURSOR_MARKER)
        val clean = expanded.replace(CURSOR_MARKER, "")
        return clean to (if (marker >= 0) marker.coerceAtMost(clean.length) else clean.length)
    }
}
