package com.slideindex.app.link

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「规则胶囊触发时写入剪贴板」的内容展开。
 *
 * 直接复用「动作输入框」的占位符解析（[LinkDispatcher.applyTemplate]），
 * 另补上剪贴板场景专用的 `{text}` / `{date}` / `{time}` / `{datetime}`。
 */
object LinkRuleClipboardContent {

    fun expand(
        rule: LinkDispatchRule,
        matchedText: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val template = rule.clipboardTemplate?.takeIf { it.isNotBlank() } ?: "{url}"
        val ruleWithTemplate = rule.copy(template = template)
        val now = Date(nowMillis)
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now)
        val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(now)
        return LinkDispatcher.applyTemplate(
            url = matchedText,
            rule = ruleWithTemplate,
            extraVariables = mapOf(
                "text" to matchedText,
                "date" to date,
                "time" to time,
                "datetime" to "$date $time",
            ),
        )
    }
}
