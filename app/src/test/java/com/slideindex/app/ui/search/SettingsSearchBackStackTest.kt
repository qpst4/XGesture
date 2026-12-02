package com.slideindex.app.ui.search

import com.slideindex.app.ui.MainBottomNavDestination
import com.slideindex.app.ui.navigation.AppNavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索结果进页面时的父链计算。
 *
 * 为什么值得单独测：这条链直接决定"点搜索结果进去后，返回落在哪"。走的是 `parent`
 * 字段（手写页面表），填错只会在真机上表现为"返回跳错页"，没有编译期错误。
 */
class SettingsSearchBackStackTest {

    private fun page(key: AppNavKey, parent: AppNavKey? = null) = SettingsSearchPage(
        title = 0,
        tab = MainBottomNavDestination.Home,
        key = key,
        parent = parent,
    )

    @Test
    fun `chain walks up to the tab root and excludes it`() {
        val byKey: Map<AppNavKey, SettingsSearchPage> = mapOf(
            AppNavKey.HomeMain to page(AppNavKey.HomeMain),
            AppNavKey.FloatBall to page(AppNavKey.FloatBall, AppNavKey.HomeMain),
            AppNavKey.FloatBallGesture to page(AppNavKey.FloatBallGesture, AppNavKey.FloatBall),
            AppNavKey.FloatBallGestureTuning to page(
                AppNavKey.FloatBallGestureTuning,
                AppNavKey.FloatBallGesture,
            ),
        )

        assertEquals(
            listOf(AppNavKey.FloatBall, AppNavKey.FloatBallGesture, AppNavKey.FloatBallGestureTuning),
            settingsSearchBackStackChain(byKey.getValue(AppNavKey.FloatBallGestureTuning), byKey),
        )
    }

    @Test
    fun `root page chain is just itself`() {
        val byKey: Map<AppNavKey, SettingsSearchPage> = mapOf(AppNavKey.HomeMain to page(AppNavKey.HomeMain))
        assertEquals(
            listOf(AppNavKey.HomeMain),
            settingsSearchBackStackChain(byKey.getValue(AppNavKey.HomeMain), byKey),
        )
    }

    @Test
    fun `parent cycle is bounded and does not duplicate`() {
        val byKey: Map<AppNavKey, SettingsSearchPage> = mapOf(
            AppNavKey.FloatBall to page(AppNavKey.FloatBall, AppNavKey.FloatBallGesture),
            AppNavKey.FloatBallGesture to page(AppNavKey.FloatBallGesture, AppNavKey.FloatBall),
        )
        val chain = settingsSearchBackStackChain(byKey.getValue(AppNavKey.FloatBall), byKey)
        assertEquals("环里的顺序没有意义，只要求两个都在且不重复", 2, chain.size)
        assertEquals(setOf(AppNavKey.FloatBall, AppNavKey.FloatBallGesture), chain.toSet())
    }

    @Test
    fun `missing parent stops the chain`() {
        val byKey: Map<AppNavKey, SettingsSearchPage> = mapOf(
            AppNavKey.FloatBallGesture to page(AppNavKey.FloatBallGesture, AppNavKey.FloatBall),
        )
        assertEquals(
            listOf(AppNavKey.FloatBallGesture),
            settingsSearchBackStackChain(byKey.getValue(AppNavKey.FloatBallGesture), byKey),
        )
    }

    @Test
    fun `page with no parent is its own chain`() {
        val byKey: Map<AppNavKey, SettingsSearchPage> = mapOf(AppNavKey.FloatBall to page(AppNavKey.FloatBall))
        val chain = settingsSearchBackStackChain(byKey.getValue(AppNavKey.FloatBall), byKey)
        assertEquals(listOf(AppNavKey.FloatBall), chain)
        assertTrue("链里不应该出现 tab 根页", AppNavKey.HomeMain !in chain)
    }
}

