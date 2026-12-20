package com.slideindex.app.otp

/*
 * Portions derived from XposedSmsCode (https://github.com/tianma8023/XposedSmsCode)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

data class OtpExtractionConfig(
    val keywordsRegex: String = OtpKeywords.DEFAULT_KEYWORDS_REGEX,
    val matchRules: List<OtpMatchRule> = emptyList(),
) {
    companion object {
        fun build(
            keywordsRegex: String,
            officialRules: List<OtpMatchRule>,
            userRules: List<OtpMatchRule>,
            disabledOfficialRuleIds: Set<String>,
        ): OtpExtractionConfig {
            val enabledOfficial = officialRules.map { rule ->
                rule.copy(enabled = rule.id !in disabledOfficialRuleIds)
            }
            return OtpExtractionConfig(
                keywordsRegex = keywordsRegex,
                matchRules = enabledOfficial + userRules,
            )
        }
    }
}

data class OtpExtractionResult(
    val code: String?,
    val attempted: Boolean,
    val ruleName: String? = null,
)

object VerificationCodeExtractor {
    const val LEGACY_DEFAULT_KEYWORDS_REGEX = OtpKeywords.LEGACY_DEFAULT_KEYWORDS_REGEX

    const val DEFAULT_KEYWORDS_REGEX = OtpKeywords.DEFAULT_KEYWORDS_REGEX

    private val CODE_PATTERN = Regex("(?<!\\p{Nd})(\\p{Nd}{4,8})(?!\\p{Nd})")
    private val AFTER_KEYWORD_CODE_PATTERN = Regex("^[：:\\s为、，,.-]*(\\p{Nd}{4,8})")  // i18n-ignore
    private const val KEYWORD_PROXIMITY_CHARS = 30

    // "验证码" is sometimes clipped to "证码" in ROM notification bodies. Only use this
    // concrete tail stem; generic stems such as "验证" or "安全" match too much ordinary text.
    private val TRUNCATED_KEYWORD_ANCHOR = Regex("(?<!份)证码(?:\\s*[是为])?[：:\\s]{0,3}")  // i18n-ignore
    // Keep custom keyword settings authoritative: an anchor only runs when its source keyword
    // is still accepted by the configured regex. This prevents the fallback from bypassing
    // user intent (for example, a user who restricted keywords to "otp").
    private val TRUNCATED_ANCHOR_SOURCE_KEYWORDS = listOf("验证码", "认证码")  // i18n-ignore
    private val TRUNCATED_AFTER_ANCHOR_CODE_PATTERN = Regex("^(\\p{Nd}{4,8})(?!\\p{Nd})")
    private val DATE_TIME_PATTERN = Regex(
        "(?:20\\d{2}[-/年.]\\d{1,2}[-/月.]\\d{1,2}日?" +  // i18n-ignore
            "|\\d{1,2}:\\d{2}(?::\\d{2})?" +
            "|\\d{4}年\\d{1,2}月\\d{1,2}日)",  // i18n-ignore
    )

    fun extract(
        packageName: String,
        title: String,
        text: String,
        config: OtpExtractionConfig,
    ): OtpExtractionResult {
        val combined = buildString {
            if (title.isNotBlank()) {
                append(title)
                append('\n')
            }
            if (text.isNotBlank()) append(text)
        }.trim()
        if (combined.isBlank()) return OtpExtractionResult(code = null, attempted = false)

        val enabledRules = config.matchRules.filter { it.enabled }
        for (rule in enabledRules) {
            if (!ruleAppliesToPackage(rule, packageName)) continue
            extractWithRule(combined, rule)?.let { code ->
                return OtpExtractionResult(code = code, attempted = true, ruleName = rule.name)
            }
        }

        val keywordRegex = compileRegex(config.keywordsRegex) ?: return OtpExtractionResult(
            code = null,
            attempted = false,
        )
        if (keywordRegex.containsMatchIn(combined)) {
            val code = findCodeDirectlyAfterKeywords(combined, keywordRegex)
                ?: findCodeNearKeywords(combined, keywordRegex)
            if (code != null) {
                return OtpExtractionResult(code = normalizeDigits(code), attempted = true)
            }
        }

        if (TRUNCATED_ANCHOR_SOURCE_KEYWORDS.any { keywordRegex.containsMatchIn(it) }) {
            findCodeAfterTruncatedAnchor(combined)?.let { code ->
                return OtpExtractionResult(code = normalizeDigits(code), attempted = true)
            }
        }
        return OtpExtractionResult(code = null, attempted = true)
    }

    private fun ruleAppliesToPackage(rule: OtpMatchRule, packageName: String): Boolean {
        val rulePackage = rule.packageName ?: return true
        return rulePackage == packageName
    }

    private fun extractWithRule(text: String, rule: OtpMatchRule): String? {
        if (!text.contains(rule.keyword, ignoreCase = false)) return null
        val regex = compileRegex(rule.regex) ?: return null
        val match = regex.find(text) ?: return null
        for (index in 1 until match.groupValues.size) {
            val group = match.groupValues[index]
            if (isValidCode(group)) return group
        }
        return normalizeCode(match.value)
    }

    private fun isValidCode(value: String): Boolean =
        value.length in 4..8 && value.all { it.isDigit() }

    private fun normalizeCode(value: String): String? {
        val digits = normalizeDigits(value.filter { it.isDigit() })
        return if (isValidCode(digits)) digits else null
    }

    /** Arabic-Indic / Extended Arabic-Indic digits are normalized to ASCII before use. */
    private fun normalizeDigits(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            append(ch.digitToIntOrNull()?.let { ('0'.code + it).toChar() } ?: ch)
        }
    }

    private fun isDateTimeCandidate(text: String, codeRange: IntRange): Boolean =
        DATE_TIME_PATTERN.findAll(text).any { dateTime ->
            codeRange.first >= dateTime.range.first && codeRange.last <= dateTime.range.last
        }

    /**
     * Recovers a code from a truncated keyword stem such as "…证码是：177712…".
     * The code must immediately follow the anchor; numbers later in the text (for example a
     * hotline) must not veto an already-adjacent candidate.
     */
    private fun findCodeAfterTruncatedAnchor(text: String): String? {
        for (anchor in TRUNCATED_KEYWORD_ANCHOR.findAll(text)) {
            val afterStart = anchor.range.last + 1
            if (afterStart >= text.length) continue
            val windowEnd = minOf(text.length, afterStart + KEYWORD_PROXIMITY_CHARS)
            val window = text.substring(afterStart, windowEnd)
            val match = TRUNCATED_AFTER_ANCHOR_CODE_PATTERN.find(window) ?: continue
            val code = match.groupValues[1]
            val range = match.groups[1]?.range ?: continue
            if (isValidCode(code) && !isDateTimeCandidate(window, range)) return code
        }
        return null
    }

    private fun compileRegex(pattern: String): Regex? =
        runCatching { Regex(pattern) }.getOrNull()

    private fun findCodeDirectlyAfterKeywords(text: String, keywordRegex: Regex): String? {
        for (keywordMatch in keywordRegex.findAll(text)) {
            val afterStart = keywordMatch.range.last + 1
            if (afterStart >= text.length) continue
            val windowEnd = minOf(text.length, afterStart + KEYWORD_PROXIMITY_CHARS)
            val window = text.substring(afterStart, windowEnd)
            AFTER_KEYWORD_CODE_PATTERN.find(window)?.let { match ->
                val code = match.groupValues[1]
                val range = match.groups[1]?.range
                if (isValidCode(code) && range != null && !isDateTimeCandidate(window, range)) {
                    return code
                }
            }
        }
        return null
    }

    private fun findCodeNearKeywords(text: String, keywordRegex: Regex): String? {
        val keywordRanges = keywordRegex.findAll(text).map { it.range }.toList()
        if (keywordRanges.isEmpty()) return null

        val candidates = CODE_PATTERN.findAll(text).mapNotNull { match ->
            val value = match.groupValues[1]
            val range = match.groups[1]?.range ?: return@mapNotNull null
            if (!isValidCode(value) || isDateTimeCandidate(text, range)) return@mapNotNull null
            val distance = keywordRanges.minOf { keywordRange ->
                minDistance(match.range, keywordRange)
            }
            value to distance
        }.filter { (_, distance) -> distance <= KEYWORD_PROXIMITY_CHARS }
            .sortedWith(compareBy<Pair<String, Int>> { it.second }.thenByDescending { it.first.length })

        return candidates.firstOrNull()?.first
    }

    private fun minDistance(a: IntRange, b: IntRange): Int {
        return when {
            a.last < b.first -> b.first - a.last
            b.last < a.first -> a.first - b.last
            else -> 0
        }
    }
}
