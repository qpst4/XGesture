package com.slideindex.app.overlay.ringlauncher

import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.overlay.HoneycombRuntimeTarget

/** 一次检索结果铺到圆环上的结果（纯数据，便于单测覆盖槽位规则）。 */
internal data class RingLauncherSearchSlotPlan(
    val targets: List<HoneycombRuntimeTarget?>,
    /** 槽位 → 该槽位当前展示的检索候选（含原本就固定了同一项、因此保留原位的槽位）。 */
    val slotCandidates: Map<Int, RingLauncherSearchCandidate>,
    /** 所有检索命中的槽位。 */
    val matchedSlots: Set<Int>,
    /** 真正被检索结果替换掉原配置的槽位；这些槽位不能继续套用原槽位的自定义图标。 */
    val replacedSlots: Set<Int> = emptySet(),
)

/** 同一个应用/动作的身份只比较类型与 payload，不比较显示名等展示字段。 */
internal fun ringSearchItemIdentity(item: QuickLauncherItem): String =
    "${item.type.id}\u0000${item.payload}"

/**
 * 把已经排好序的检索结果（第 0 项在圆心）铺进槽位。
 *
 * 规则：
 * - 从最外圈向内圈、同圈下→上、右→左依次占用；
 * - **如果原槽位已经固定了同一项，保留它在原位，不再把同一结果填到别的槽位**，
 *   避免圆环上同时出现两个「微信」；
 * - 其余固定项（应用/动作/组合）仍可被检索结果临时覆盖，显式「透明（固定留空）」的槽位不动；
 * - 圆心项 [candidates] 的第一项不重复占用槽位；
 * - 结果不足时剩余槽位保留原配置。
 */
internal fun planRingLauncherSearchSlots(
    slotCount: Int,
    originalTargets: List<HoneycombRuntimeTarget?>,
    runtimeTargets: List<HoneycombRuntimeTarget>,
    candidates: List<RingLauncherSearchCandidate>,
    fillOrder: List<Int>,
    explicitlyEmpty: (Int) -> Boolean,
): RingLauncherSearchSlotPlan {
    val base = MutableList<HoneycombRuntimeTarget?>(slotCount) { index ->
        originalTargets.getOrNull(index)
    }
    val slotCandidates = mutableMapOf<Int, RingLauncherSearchCandidate>()
    val matchedSlots = mutableSetOf<Int>()
    val replacedSlots = mutableSetOf<Int>()
    val candidateByIdentity = LinkedHashMap<String, RingLauncherSearchCandidate>()
    candidates.forEach { candidate ->
        candidateByIdentity.putIfAbsent(ringSearchItemIdentity(candidate.item), candidate)
    }
    // 先认领原槽位里已经存在的命中项：它们留在原位，不再参与填充。
    for (slot in base.indices) {
        val target = base[slot] ?: continue
        val candidate = candidateByIdentity[ringSearchItemIdentity(target.item)] ?: continue
        matchedSlots += slot
        slotCandidates[slot] = candidate
    }
    val displayedIdentities = matchedSlots.mapNotNullTo(mutableSetOf()) { slot ->
        base[slot]?.item?.let(::ringSearchItemIdentity)
    }
    var next = 1
    for (slot in fillOrder) {
        if (next >= candidates.size) break
        if (slot !in base.indices) continue
        if (slot in matchedSlots) continue
        if (explicitlyEmpty(slot)) continue
        // 跳过原槽位里已经显示过的同一项（例如固定槽里的「微信」）。
        while (next < candidates.size &&
            ringSearchItemIdentity(candidates[next].item) in displayedIdentities
        ) {
            next++
        }
        if (next >= candidates.size) break
        val runtime = runtimeTargets.getOrNull(next) ?: break
        val candidate = candidates[next]
        val identity = ringSearchItemIdentity(candidate.item)
        val previousIdentity = base[slot]?.item?.let(::ringSearchItemIdentity)
        base[slot] = runtime
        slotCandidates[slot] = candidate
        matchedSlots += slot
        if (previousIdentity != identity) replacedSlots += slot
        displayedIdentities += identity
        next++
    }
    return RingLauncherSearchSlotPlan(
        targets = base,
        slotCandidates = slotCandidates,
        matchedSlots = matchedSlots,
        replacedSlots = replacedSlots,
    )
}
