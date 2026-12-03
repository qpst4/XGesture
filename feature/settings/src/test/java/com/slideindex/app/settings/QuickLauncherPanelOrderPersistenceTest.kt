package com.slideindex.app.settings

import com.slideindex.app.launcher.QuickLauncherPanel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 「只换序、不改内容」的面板写盘也必须真的落库。
 *
 * DataStore 的 `updateData` 在「新值 == 旧值」时整笔跳过写盘（`DataStoreImpl.transformAndWrite`），
 * 而面板顺序历史上只存在于 `Set` 的迭代顺序里、`Set.equals` 又不比较顺序 —— 于是换序写盘被静默丢弃，
 * 真机表现是「列表页里排好了，返回再进来又恢复原顺序」（快捷轮盘有显式 order 字段所以没事）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class QuickLauncherPanelOrderPersistenceTest {

    @Test
    fun reorderOnly_isPersisted() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val repository = testSettingsRepository(context)
        val a = QuickLauncherPanel(id = "order-a", name = "A")
        val b = QuickLauncherPanel(id = "order-b", name = "B")
        val c = QuickLauncherPanel(id = "order-c", name = "C")

        assertTrue(repository.setQuickLauncherPanels(listOf(a, b, c)).isSuccess)
        assertTrue(repository.setQuickLauncherPanels(listOf(c, a, b)).isSuccess)

        assertEquals(
            listOf("order-c", "order-a", "order-b"),
            repository.settings.first().quickLauncherPanels.map { it.id },
        )
    }

    /** 多拖几次也要每次都落库（旧的「一个面板一个 Set 元素」格式每一步都会被判成"没变"）。 */
    @Test
    fun repeatedReorders_arePersistedEachTime() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val repository = testSettingsRepository(context)
        val a = QuickLauncherPanel(id = "order-2-a", name = "A")
        val b = QuickLauncherPanel(id = "order-2-b", name = "B")
        val c = QuickLauncherPanel(id = "order-2-c", name = "C")

        repository.setQuickLauncherPanels(listOf(a, b, c)).getOrThrow()
        repository.setQuickLauncherPanels(listOf(b, c, a)).getOrThrow()
        assertEquals(
            listOf("order-2-b", "order-2-c", "order-2-a"),
            repository.settings.first().quickLauncherPanels.map { it.id },
        )

        repository.setQuickLauncherPanels(listOf(c, b, a)).getOrThrow()
        assertEquals(
            listOf("order-2-c", "order-2-b", "order-2-a"),
            repository.settings.first().quickLauncherPanels.map { it.id },
        )
    }
}
