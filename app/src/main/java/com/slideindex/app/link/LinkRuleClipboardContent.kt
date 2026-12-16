package com.slideindex.app.link

/**
 * 「长按触发时写入剪贴板」的内容展开。
 *
 * 直接复用「动作输入框」那一套占位符解析（[LinkDispatcher.applyTemplate]），
 * 所以 `{url}` / `{1}`…`{9}` / 后缀变换的语义与动作模板**完全一致**，
 * 不再另写一份（之前自己拼 replace，结果把 Shell 命令当成 {url}、`{1}` 原样留着）。
 *
 * 规则：
 * - 模板留空 → 用 `{url}`，也就是**命中的链接本身**；
 * - 其余交给 applyTemplate：先把规则临时换成"用这份模板"，再拿命中文本展开。
 */
object LinkRuleClipboardContent {

    fun expand(rule: LinkDispatchRule, matchedText: String): String {
        val template = rule.clipboardTemplate?.takeIf { it.isNotBlank() } ?: "{url}"
        val ruleWithTemplate = rule.copy(template = template)
        return LinkDispatcher.applyTemplate(matchedText, ruleWithTemplate)
    }
}
