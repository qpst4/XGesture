package com.slideindex.app.link

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LinkRuleClipboardContentTest {

    @Test
    fun blankClipboardTemplateWritesMatchedText_notActionTemplate() {
        val rule = LinkDispatchRule(
            pattern = "example.com",
            template = "echo danger {url}",
            action = LinkRuleAction.RUN_SHELL,
            clipboardTemplate = null,
        )
        assertEquals(
            "https://example.com/a",
            LinkRuleClipboardContent.expand(rule, "https://example.com/a"),
        )
        assertEquals(
            "https://example.com/a",
            LinkRuleClipboardContent.expand(rule.copy(clipboardTemplate = "   "), "https://example.com/a"),
        )
    }

    @Test
    fun clipboardTemplateExpandsUrlCapturesAndDateTimeVariables() {
        val now = 1_700_000_000_000L
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(now))
        val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(now))
        val rule = LinkDispatchRule(
            pattern = "订单(\\d+)",
            matchType = LinkMatchType.REGEX,
            clipboardTemplate = "text={text}; captured={1}; date={date}; time={time}; datetime={datetime}",
        )
        assertEquals(
            "text=订单123; captured=123; date=$date; time=$time; datetime=$date $time",
            LinkRuleClipboardContent.expand(rule, "订单123", now),
        )
    }

    @Test
    fun extraPlaceholdersStayLiteralWhenCallerDoesNotProvideThem() {
        val rule = LinkDispatchRule(
            pattern = "example.com",
            template = "literal {text} {date}",
        )
        assertEquals(
            "literal {text} {date}",
            LinkDispatcher.applyTemplate("https://example.com/a", rule),
        )
    }
}
