package com.slideindex.app.ui

import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.picker.GestureActionCategory
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动作中心必须按 [GestureActionType] 全量生成：只排除无操作、需要目标选择器的启动动作和提醒旧变体，
 * 并且每个未排除的类型至少出现一次；「微件组件」按内置组件目录展开成多条，其它类型恰好一条。
 */
class ActionCenterCatalogTest {

    private val excluded = buildSet {
        add(GestureActionType.LAUNCH_APP)
        add(GestureActionType.LAUNCH_SHORTCUT)
        add(GestureActionType.COMPOSITE_REF)
        add(GestureActionType.DELAY)
        add(GestureActionType.OPEN_CLIPBOARD_FLOAT)
        add(GestureActionType.OPEN_CLIPBOARD_PANEL)
        addAll(GestureAction.legacyRemindTypes)
    }

    @Test
    fun entriesCoverEveryNonExcludedTypeExactlyOnce() {
        val entries = ActionCenterCatalog.entries
        val expectedTypes = GestureActionType.entries
            .filterNot { it in excluded }
            .toSet()

        // 「微件组件」按内置组件目录展开成多条（热点资讯 / 通知聚合…），其它类型仍恰好一条。
        assertEquals(expectedTypes, entries.map { it.type }.toSet())
        assertTrue(entries.none { it.type in excluded })
        assertEquals(1, entries.count { it.type == GestureActionType.REMIND })
        val duplicatedTypes = entries.groupBy { it.type }.filterValues { it.size > 1 }.keys
        assertEquals(setOf(GestureActionType.FLOAT_COMPONENT), duplicatedTypes)
        assertEquals(
            BuiltinComponentCatalog.ALL.size,
            entries.count { it.type == GestureActionType.FLOAT_COMPONENT },
        )
    }

    @Test
    fun specialEntriesAreMarkedForTheirEntry() {
        val entries = ActionCenterCatalog.entries
        assertEquals(6, entries.count { it.special == ActionSpecialMark.POINTER })
        assertEquals(2, entries.count { it.special == ActionSpecialMark.CORNER })
        // 「点击穿透」已进库（归导航与系统），单角标重新出现。
        assertEquals(1, entries.count { it.special == ActionSpecialMark.SINGLE_TAP })
        assertEquals(1, entries.count { it.special == ActionSpecialMark.SHAKE })

        assertTrue(
            entries.filter { it.special == ActionSpecialMark.CORNER }
                .all { it.category == GestureActionCategory.Navigation },
        )
        assertTrue(
            entries.filter { it.special == ActionSpecialMark.SHAKE }
                .all { it.category == GestureActionCategory.Panel },
        )
    }

    @Test
    fun volumeFamilyStaysAdjacentInDisplayOrder() {
        val order = ActionCenterCatalog.entries.map { it.type }
        val volumeFamily = listOf(
            GestureActionType.ADJUST_VOLUME,
            GestureActionType.VOLUME_UP,
            GestureActionType.VOLUME_DOWN,
            GestureActionType.OPEN_VOLUME_SLIDER,
            GestureActionType.OPEN_VOLUME_PANEL,
        )
        val firstIndex = order.indexOf(volumeFamily.first())
        assertTrue("音量族不在清单里", firstIndex >= 0)
        assertEquals(volumeFamily, order.subList(firstIndex, firstIndex + volumeFamily.size))
    }

    @Test
    fun parameterAndDisabledPoliciesMatchTheDetailScreen() {
        val entries = ActionCenterCatalog.entries
        assertEquals(
            ActionTestKind.OPEN_LINK,
            entries.first { it.type == GestureActionType.OPEN_LINK }.testKind,
        )
        assertEquals(
            ActionTestKind.SHELL,
            entries.first { it.type == GestureActionType.EXECUTE_SHELL_COMMAND }.testKind,
        )
        assertEquals(
            ActionTestKind.KEY,
            entries.first { it.type == GestureActionType.SIMULATE_KEY_EVENT }.testKind,
        )
        assertEquals(
            ActionTestKind.REMIND,
            entries.first { it.type == GestureActionType.REMIND }.testKind,
        )
        assertEquals(
            ActionTestKind.DISABLED,
            entries.first { it.type == GestureActionType.RUN_MACRO }.testKind,
        )
        assertTrue(entries.first { it.type == GestureActionType.OPEN_LINK }.needsParams)
        assertTrue(entries.first { it.type == GestureActionType.QUICK_LAUNCHER }.needsParams)
        assertTrue(!entries.first { it.type == GestureActionType.BACK }.needsParams)
        // 蓝点与详情页提示共用 needsConfigOnBind：会弹二级选择器/配置页的都算。
        assertTrue(entries.first { it.type == GestureActionType.COMPOSITE }.needsParams)
        assertTrue(entries.first { it.type == GestureActionType.INJECT_TEXT }.needsParams)
        assertTrue(entries.first { it.type == GestureActionType.XIAOMI_MINI_WINDOW }.needsParams)
        assertTrue(entries.first { it.type == GestureActionType.SHAKE_MENU }.needsParams)
        // 蓝点也覆盖「有设置页/内联设置项」的动作（内置动作页口径）。
        assertTrue(entries.first { it.type == GestureActionType.OPEN_INDEX }.needsParams)
        assertTrue(entries.first { it.type == GestureActionType.LOCK_SCREEN }.needsParams)
        assertTrue(entries.first { it.type == GestureActionType.SCREENSHOT }.needsParams)
        // 微件组件：有独立设置页的组件（T9 启动器）有点，无设置页的组件（图搜）没有。
        val appLauncher = entries.first {
            it.type == GestureActionType.FLOAT_COMPONENT &&
                it.componentType == com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_APP_LAUNCHER
        }
        val imageSearch = entries.first {
            it.type == GestureActionType.FLOAT_COMPONENT &&
                it.componentType == com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_IMAGE_SEARCH
        }
        assertTrue(appLauncher.needsParams)
        assertTrue(!imageSearch.needsParams)
    }


    /** 每个非「其他」tab 的动作都必须被该 tab 的分组表覆盖，不能再冒「其他」分组。 */
    @org.junit.Test
    fun everyTabCoversItsEntriesWithoutFallback() {
        val entries = ActionCenterCatalog.entries
        for (tab in ActionCenterTab.entries) {
            if (tab == ActionCenterTab.OTHER) continue
            val tabEntries = entries.filter { tab.contains(it) && !it.isEntryOnly }
            val groups = ActionCenterCatalog.subGroups(tab, tabEntries, includeFallback = false)
            val covered = groups.flatMap { it.second }.toSet()
            assertEquals(
                "tab $tab 有未分组动作：${tabEntries.map { it.type } - covered.map { it.type }}",
                tabEntries.size,
                covered.size,
            )
        }
    }

    /** 库内动作（非专属）都应该映射到具体 tab，不能掉进「其他」。 */
    @org.junit.Test
    fun tabForFallsBackToOtherOnlyForUncovered() {
        for (entry in ActionCenterCatalog.entries.filterNot { it.isEntryOnly }) {
            org.junit.Assert.assertNotEquals(
                "库内动作 ${entry.type} 掉进了「其他」",
                ActionCenterTab.OTHER,
                ActionCenterCatalog.tabFor(entry.type),
            )
        }
    }
}
