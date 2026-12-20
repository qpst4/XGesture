package com.slideindex.app.overlay.ringlauncher

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.overlay.HoneycombRuntimeTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class RingLauncherSearchSlotPlanTest {

    @Test
    fun searchResultsOverrideFixedAppActionAndCompositeSlots() {
        val fixedApp = target(
            QuickLauncherItem.app("com.example.fixed", "固定应用"),
            "固定应用",
        )
        val fixedAction = target(
            QuickLauncherItem.action(GestureActionType.HOME.sampleAction(), "主屏"),
            "主屏",
        )
        val fixedComposite = target(
            QuickLauncherItem.action(GestureAction.CompositeRef("preset-a"), "组合"),
            "组合",
        )
        val original = listOf(fixedApp, fixedAction, null, fixedComposite)

        val candidates = listOf(
            candidate("app:center", "中心项", QuickLauncherItem.app("com.example.center")),
            candidate("action:BACK", "返回", QuickLauncherItem.action(GestureActionType.BACK.sampleAction())),
            candidate("component:clipboard", "剪贴板", QuickLauncherItem.action(GestureAction.FloatComponent("clipboard"))),
            candidate("direct:mine", "我的直达", QuickLauncherItem.shortcut("com.example/.Main")),
            candidate("macro:one", "宏", QuickLauncherItem.action(GestureAction.RunMacro("one"))),
        )
        val runtimeTargets = candidates.map { candidate ->
            HoneycombRuntimeTarget(candidate.item, candidate.title, null)
        }

        val plan = planRingLauncherSearchSlots(
            slotCount = 4,
            originalTargets = original,
            runtimeTargets = runtimeTargets,
            candidates = candidates,
            fillOrder = listOf(3, 2, 1, 0),
            explicitlyEmpty = { false },
        )

        // 固定槽位（应用/动作/组合）全部被检索结果覆盖；中心项不重复占槽。
        assertEquals("返回", plan.targets[3]?.label)
        assertEquals("剪贴板", plan.targets[2]?.label)
        assertEquals("我的直达", plan.targets[1]?.label)
        assertEquals("宏", plan.targets[0]?.label)
        assertEquals(setOf(3, 2, 1, 0), plan.matchedSlots)
        assertEquals(setOf(3, 2, 1, 0), plan.replacedSlots)
        assertEquals("macro:one", plan.slotCandidates[0]?.key)
    }

    @Test
    fun explicitEmptySlotStaysBlankAndRemainingSlotsKeepOriginal() {
        val fixedApp = target(QuickLauncherItem.app("com.example.fixed"), "固定应用")
        val original = listOf(fixedApp, null, null, null)
        val candidates = listOf(
            candidate("app:center", "中心项", QuickLauncherItem.app("com.example.center")),
            candidate("action:BACK", "返回", QuickLauncherItem.action(GestureActionType.BACK.sampleAction())),
        )
        val runtimeTargets = candidates.map { HoneycombRuntimeTarget(it.item, it.title, null) }

        val plan = planRingLauncherSearchSlots(
            slotCount = 4,
            originalTargets = original,
            runtimeTargets = runtimeTargets,
            candidates = candidates,
            fillOrder = listOf(1, 0, 2, 3),
            explicitlyEmpty = { it == 1 },
        )

        // 槽 1 是显式留空，保持空白；下一结果落到槽 0，覆盖原本固定的应用。
        assertNull(plan.targets[1])
        assertEquals("返回", plan.targets[0]?.label)
        assertEquals(setOf(0), plan.matchedSlots)
        assertEquals(setOf(0), plan.replacedSlots)
        // 结果不足，未占用的槽 2/3 保留原值（null）。
        assertNull(plan.targets[2])
        assertNull(plan.targets[3])
    }

    @Test
    fun centerResultDoesNotOccupyAnySlotWhenItIsTheOnlyResult() {
        val original = target(QuickLauncherItem.app("com.example.fixed"), "固定应用")
        val candidates = listOf(
            candidate("app:center", "中心项", QuickLauncherItem.app("com.example.center")),
        )
        val plan = planRingLauncherSearchSlots(
            slotCount = 1,
            originalTargets = listOf(original),
            runtimeTargets = listOf(HoneycombRuntimeTarget(candidates[0].item, candidates[0].title, null)),
            candidates = candidates,
            fillOrder = listOf(0),
            explicitlyEmpty = { false },
        )

        assertSame(original, plan.targets[0])
        assertEquals(emptySet<Int>(), plan.matchedSlots)
        assertEquals(emptySet<Int>(), plan.replacedSlots)
        assertEquals(emptyMap<Int, RingLauncherSearchCandidate>(), plan.slotCandidates)
    }

    @Test
    fun existingMatchingSlotIsKeptAndTheResultIsNotFilledTwice() {
        val fixedWechat = target(
            QuickLauncherItem.app("com.tencent.mm", "微信"),
            "微信",
        )
        val otherFixed = target(QuickLauncherItem.app("com.example.other", "其他"), "其他")
        val original = listOf(fixedWechat, otherFixed)
        val candidates = listOf(
            candidate("app:wifi", "Wi-Fi", QuickLauncherItem.app("com.example.wifi")),
            candidate("app:com.tencent.mm", "微信", QuickLauncherItem.app("com.tencent.mm", "微信")),
            candidate("action:BACK", "返回", QuickLauncherItem.action(GestureActionType.BACK.sampleAction())),
        )
        val runtimeTargets = candidates.map { HoneycombRuntimeTarget(it.item, it.title, null) }

        val plan = planRingLauncherSearchSlots(
            slotCount = 2,
            originalTargets = original,
            runtimeTargets = runtimeTargets,
            candidates = candidates,
            fillOrder = listOf(1, 0),
            explicitlyEmpty = { false },
        )

        // 原本固定「微信」的槽位保留原位；微信结果不再被填到另一个槽位。
        assertSame(fixedWechat, plan.targets[0])
        assertEquals("app:com.tencent.mm", plan.slotCandidates[0]?.key)
        assertEquals(setOf(0, 1), plan.matchedSlots)
        // 另一个固定应用「其他」被后续结果「返回」覆盖。
        assertEquals("返回", plan.targets[1]?.label)
        assertEquals(setOf(1), plan.replacedSlots)
        // 两个槽位上没有出现两个「微信」。
        assertEquals(1, plan.targets.count { it?.label == "微信" })
    }

    private fun target(item: QuickLauncherItem, label: String): HoneycombRuntimeTarget =
        HoneycombRuntimeTarget(item, label, null)

    private fun candidate(
        key: String,
        title: String,
        item: QuickLauncherItem,
    ): RingLauncherSearchCandidate =
        RingLauncherSearchCandidate(key = key, title = title, item = item)
}

private fun GestureActionType.sampleAction(): GestureAction = GestureAction.from(this, "")
