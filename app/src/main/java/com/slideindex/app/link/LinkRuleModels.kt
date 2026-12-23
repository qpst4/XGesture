package com.slideindex.app.link

import kotlinx.serialization.Serializable
import java.util.UUID

/** 链接匹配规则类型。 */
@Serializable
enum class LinkMatchType {
    CONTAINS,
    REGEX,
    EXACT
}

/** 短链接解析策略。 */
@Serializable
enum class LinkResolveStrategy {
    NONE,
    DIRECT,
    REDISPATCH
}

/**
 * 规则命中后的动作。
 *
 * - [OPEN_URL]：把 template 的产物当 URL 打开（默认，保持旧规则行为）。
 * - [RUN_SHELL]：把 template 的产物当 Shell 命令执行。
 * - [OPEN_URL_AND_RUN_SHELL]：旧版组合动作，仅用于反序列化兼容，新规则不再产生。
 *
 * Shell 命令里的 `{url}` / `{1}` 等链接变量会先展开并做 shell 引号转义；
 * 外部 VIEW 入口默认不执行 Shell，见 LinkLauncher。
 */
@Serializable
enum class LinkRuleAction {
    OPEN_URL,
    RUN_SHELL,
    OPEN_URL_AND_RUN_SHELL,
}

/**
 * 两条规则是否"行为完全相同"：匹配方式 + 匹配内容 + 动作 + 模板 + 目标。
 *
 * 导入判重不能用 `pattern` 单键：同一条链接经常要配两条不同动作（比如「用 A 应用打开」和
 * 「只跑一段 Shell」），按 pattern 判重会让后一条在导入时被当成重复直接丢掉。
 */
fun LinkDispatchRule.sameBehavior(other: LinkDispatchRule): Boolean =
    pattern == other.pattern &&
        matchType == other.matchType &&
        action == other.action &&
        template.orEmpty() == other.template.orEmpty() &&
        extractPattern.orEmpty() == other.extractPattern.orEmpty() &&
        targetPackage == other.targetPackage &&
        component.orEmpty() == other.component.orEmpty() &&
        resolveStrategy == other.resolveStrategy &&
        textMultiMatch == other.textMultiMatch &&
        writeClipboardOnLongPress == other.writeClipboardOnLongPress &&
        clipboardTemplate.orEmpty() == other.clipboardTemplate.orEmpty()

/**
 * 链接分发规则模型。
 */
@Serializable
data class LinkDispatchRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val pattern: String = "",
    val targetPackage: String = "",
    val matchType: LinkMatchType = LinkMatchType.CONTAINS,
    val template: String? = null,
    val extractPattern: String? = null,
    val isEnabled: Boolean = true,
    val resolveShortLink: Boolean = false,
    val resolveStrategy: LinkResolveStrategy = LinkResolveStrategy.NONE,
    val excludeFromRecents: Boolean = false,
    val priority: Int = 0,
    val iconPath: String? = null,
    val hitCount: Int = 0,
    val lastHitAt: Long = 0L,
    val component: String? = null,
    val iconType: String = ICON_TYPE_DEFAULT,
    val iconValue: String = "",
    /** 命中后的动作；旧规则没有该字段时按 [LinkRuleAction.OPEN_URL] 处理。 */
    val action: LinkRuleAction = LinkRuleAction.OPEN_URL,
    /**
     * 旧版独立的 Shell 命令字段。
     *
     * 新模型只认 `action + template`；该字段仅用于读取旧 JSON，读取后由
     * [migrateLegacyShell] 搬进 template。新代码不得写入。
     */
    val shellCommand: String? = null,
    /** 打开目标前是否先拉起目标应用主入口，等一会儿再跳转。 */
    val isPreheatEnabled: Boolean = false,
    /**
     * 规则胶囊触发时，先把命中的文字写入剪贴板。
     *
     * 长按取词不会复制文字，Shell 动作却常需要读剪贴板 / `$CLIPBOARD`。写入会走系统剪贴板，
     * 胶囊协调器会按内容哈希抑制随之而来的剪贴板回环。
     */
    val writeClipboardOnLongPress: Boolean = false,
    /**
     * 写入剪贴板时用的内容模板。
     *
     * 留空 = `{url}`（命中的原始文本）；支持 `{url}` / `{text}`、捕获组和
     * `{date}` / `{time}` / `{datetime}`。
     */
    val clipboardTemplate: String? = null,
    /** 预热延迟（毫秒）；<=0 时执行端按 300ms 处理。 */
    val preheatDelayMillis: Long = 0L,
    /**
     * 文本多匹配：非链接文本按主正则的全部命中分别生成胶囊候选。
     *
     * 只对 [LinkMatchType.REGEX] 生效；默认关闭，保持旧规则对整段文本做一次匹配的行为。
     */
    val textMultiMatch: Boolean = false,
) {
    companion object {
        const val ICON_TYPE_DEFAULT = "default"
        const val ICON_TYPE_APP = "app"
        const val ICON_TYPE_CUSTOM = "custom"
    }
}

/**
 * 旧版把 Shell 命令放在独立的 [LinkDispatchRule.shellCommand] 字段。
 *
 * 新模型只认 `action + template`：RUN_SHELL 时 template 就是命令。
 * 读取旧规则时把 shellCommand 迁移进 template；旧组合动作无法用一个 template
 * 同时表达 URL 和命令，降级为 RUN_SHELL（有命令）或 OPEN_URL。
 */
fun LinkDispatchRule.migrateLegacyShell(): LinkDispatchRule {
    val legacyCommand = shellCommand?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        action == LinkRuleAction.OPEN_URL_AND_RUN_SHELL && legacyCommand != null ->
            copy(
                action = LinkRuleAction.RUN_SHELL,
                template = legacyCommand,
                shellCommand = null,
            )
        action == LinkRuleAction.OPEN_URL_AND_RUN_SHELL ->
            copy(action = LinkRuleAction.OPEN_URL, shellCommand = null)
        action == LinkRuleAction.RUN_SHELL && template.isNullOrBlank() && legacyCommand != null ->
            copy(template = legacyCommand, shellCommand = null)
        shellCommand != null -> copy(shellCommand = null)
        else -> this
    }
}

fun List<LinkDispatchRule>.migrateLegacyShell(): List<LinkDispatchRule> =
    map { it.migrateLegacyShell() }

/**
 * 用于从长文本中抽取目标链接的正则模式。
 */
@Serializable
data class LinkExtractPattern(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val pattern: String = "",
    val isEnabled: Boolean = true,
    val isBuiltin: Boolean = false
) {
    companion object {
        const val BUILTIN_HTTP_ID = "builtin_http"
        const val BUILTIN_MAGNET_ID = "builtin_magnet"
        const val BUILTIN_CODE_ID = "builtin_code"

        fun builtinDefaults(): List<LinkExtractPattern> = listOf(
            LinkExtractPattern(
                id = BUILTIN_HTTP_ID,
                name = "标准链接", // i18n-ignore
                pattern = "(?i)(?:[a-zA-Z0-9+.-]+://)[^\\s\\u4e00-\\u9fa5]+(?<![.,!?])",
                isBuiltin = true
            ),
            LinkExtractPattern(
                id = BUILTIN_MAGNET_ID,
                name = "磁力链接", // i18n-ignore
                pattern = "(?i)magnet:\\?xt=urn:btih:[a-zA-Z0-9]+[^\\s\\u4e00-\\u9fa5<>\\[\\]{}|^]*",
                isBuiltin = true
            ),
            LinkExtractPattern(
                id = BUILTIN_CODE_ID,
                name = "带提取码链接", // i18n-ignore
                pattern = "(?i)https?://[^\\s\\u4e00-\\u9fa5<>\\[\\]{}|^]+(?:\\s*(?:提取码|访问码)[：:\\s]\\s*[a-zA-Z0-9]+|\\?pwd=[a-zA-Z0-9]+)", // i18n-ignore
                isBuiltin = true
            )
        )
    }
}

/**
 * 免分发域名白名单。
 */
@Serializable
data class LinkExemptDomain(
    val id: String = UUID.randomUUID().toString(),
    val domain: String = "",
    val sourcePackage: String = "",
    val isEnabled: Boolean = true
)

/**
 * 链接分发规则导入导出备份。
 */
@Serializable
data class LinkConfigBackup(
    val version: Int = CURRENT_VERSION,
    val rules: List<LinkDispatchRule> = emptyList(),
    val exempts: List<LinkExemptDomain> = emptyList(),
    val extracts: List<LinkExtractPattern> = emptyList()
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

/**
 * 规则导入结果。
 */
data class LinkImportResult(
    val rulesAdded: Int,
    val exemptsAdded: Int,
    val extractsAdded: Int,
    val error: String? = null
) {
    val isSuccess: Boolean get() = error == null
}
