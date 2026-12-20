package com.slideindex.app.clipboardoverlay.capsule

import androidx.compose.ui.graphics.ImageBitmap
import com.slideindex.app.link.LinkDispatchResult

/**
 * 剪贴板链接悬浮胶囊的数据模型与阵列规划（纯逻辑，无 Android 依赖，便于单测）。
 *
 * 移植自 LinkGo-X `overlay/ClipboardCapsuleOverlay.kt` 的 `CapsuleItemData` / `showArray`：
 * 单链接只弹一个胶囊；多链接纵向阵列，超出「展示数量」预算的收进末尾的汇总胶囊，
 * 汇总胶囊点击后进链接选择面板。
 */
internal enum class CapsuleChipKind {
    /** 命中规则 / 默认处理应用，文案「在 X 中打开」。 */
    APP,

    /** 定位不到应用，文案是「选择应用」，点击后交给系统选择器。 */
    MANUAL,

    /** 命中 Shell / 分发型规则，文案「由 X 分发」。 */
    RULE,

    /** 多链接汇总，文案「链接选择」+ 数量角标。 */
    SUMMARY,
}

/** 一个胶囊要展示的内容（label 已按 [CapsuleChipKind] 语义归一，渲染时才拼前缀后缀）。 */
internal data class CapsuleChip(
    val label: String,
    val kind: CapsuleChipKind,
    val badge: String? = null,
    /** 该胶囊对应的链接或命中的纯文本；汇总胶囊为 null（它代表 [CapsulePlan.urls] 的所有链接）。 */
    val url: String? = null,
    val icon: ImageBitmap? = null,
    /** 正在后台解析短链：图标位显示 spinner，解析完成/超时后由 `updateChip` 清掉。 */
    val resolving: Boolean = false,
    /** 显示这一刻算好的分发结果；点击直接执行它（所见即所得），不再重新路由。 */
    val route: LinkDispatchResult? = null,
    /**
     * 该胶囊锁定的规则 id（一条链接命中多条规则时，每条规则一个胶囊）。
     *
     * 非 null 时点击不再用 [route]，而是只按这条规则重新路由并执行。
     */
    val ruleId: String? = null,
    /** 规则匹配/分发用的地址（短链解析过时是真实地址）。 */
    val dispatchUrl: String? = null,
)

/** 一次展示的完整规划：胶囊列表 + 原始（去重后）链接顺序。 */
internal data class CapsulePlan(
    val chips: List<CapsuleChip>,
    val urls: List<String>,
) {
    val isEmpty: Boolean get() = chips.isEmpty()
}

/** 单条链接的目标预测结果；[label] 为 null 表示"定位不到应用"。 */
internal data class CapsuleTarget(
    val label: String?,
    val kind: CapsuleChipKind,
    val icon: ImageBitmap? = null,
    /** 这次预测对应的分发结果；点击时直接执行，避免二次路由。 */
    val route: LinkDispatchResult? = null,
    /**
     * 这次深预测是否**真的做成了短链解析**（解析前后地址不同）。
     *
     * 「未命中规则时收起」只用于普通链接：短链解析过但没命中规则时仍要保留胶囊，
     * 所以收起判断要看这个标记。
     */
    val resolvedShortLink: Boolean = false,
    /** 规则胶囊锁定的规则 id；应用胶囊 / 选择应用胶囊为 null。 */
    val ruleId: String? = null,
    /** 规则匹配用的地址（短链解析过时是真实地址）；null 表示与链接本身相同。 */
    val dispatchUrl: String? = null,
)

internal object ClipboardLinkCapsulePlanner {

    /** 角标超过一位数就收成「9+」，避免多链接时角标把胶囊撑宽（与 LinkGo-X 一致）。 */
    fun badgeFor(count: Int): String = if (count > 9) "9+" else count.coerceAtLeast(0).toString()

    /**
     * 规划胶囊阵列。
     *
     * 与 LinkGo-X `showMultiUrlCapsule` 的分支保持一致：
     * - 展示预算 [maxItems] **大于等于**链接数：每条链接一个胶囊，没有汇总；
     * - 否则：前 `maxItems - 1` 条各一个胶囊，末尾放汇总胶囊（角标是链接总数）；
     * - 预算为 1 时只剩汇总胶囊。
     *
     * @param urls 已去重、保序的链接列表（调用方负责提取与去重）。
     * @param targets 与 [urls] 一一对应；每条链接可以有**多个**目标（一条链接命中多条规则时
     *   每条规则一个胶囊，全部弹出来）。
     */
    fun plan(
        urls: List<String>,
        maxItems: Int,
        targets: List<List<CapsuleTarget>>,
        manualLabel: String,
        summaryLabel: String,
        /** 非链接文本规则命中的目标（不属于 [urls]，只在选中时直接按 ruleId 分发）。 */
        textRuleTargets: List<CapsuleTarget> = emptyList(),
        /** 整段候选文本；纯文本规则胶囊的 [CapsuleChip.url] 指向它。 */
        sourceText: String = "",
    ): CapsulePlan {
        val distinct = urls.map(String::trim).filter(String::isNotEmpty).distinct()
        val budget = maxItems.coerceIn(1, 10)
        fun chipFor(target: CapsuleTarget, url: String) = CapsuleChip(
            label = target.label?.takeIf(String::isNotBlank) ?: manualLabel,
            kind = target.kind,
            url = url,
            icon = target.icon,
            route = target.route,
            ruleId = target.ruleId,
            dispatchUrl = target.dispatchUrl,
        )
        if (distinct.isEmpty()) {
            if (textRuleTargets.isEmpty()) return CapsulePlan(chips = emptyList(), urls = emptyList())
            return CapsulePlan(
                chips = textRuleTargets.take(budget).map { chipFor(it, sourceText) },
                urls = emptyList(),
            )
        }
        fun chipsFor(index: Int): List<CapsuleChip> {
            val url = distinct[index]
            val perUrl = targets.getOrNull(index).orEmpty()
            if (perUrl.isEmpty()) {
                return listOf(CapsuleChip(label = manualLabel, kind = CapsuleChipKind.MANUAL, url = url))
            }
            return perUrl.map { chipFor(it, url) }
        }
        val textChips = textRuleTargets.map { chipFor(it, sourceText) }

        // 单链接：命中几条规则就全弹出来，不套「展示数量」预算（用户要的就是都看得见）。
        if (distinct.size == 1) {
            return CapsulePlan(chips = chipsFor(0) + textChips, urls = distinct)
        }

        val chips = if (distinct.size <= budget) {
            distinct.indices.flatMap(::chipsFor) + textChips
        } else {
            val directCount = (budget - 1).coerceAtLeast(0)
            buildList {
                for (index in 0 until directCount) addAll(chipsFor(index))
                // 超预算进入汇总分支时，纯文本规则候选也必须保留：
                // 汇总只列出 [urls]，不能作为它们的入口。
                addAll(textChips)
                add(
                    CapsuleChip(
                        label = summaryLabel,
                        kind = CapsuleChipKind.SUMMARY,
                        badge = badgeFor(distinct.size),
                    ),
                )
            }
        }
        return CapsulePlan(chips = chips, urls = distinct)
    }
}
