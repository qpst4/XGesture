package com.slideindex.app.service

import com.slideindex.app.util.TaskManagerUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviousAppSwitcherTest {

    private fun task(taskId: Int, packageName: String): PreviousTaskCandidate =
        PreviousTaskCandidate(
            taskId = taskId,
            packageName = packageName,
            identifier = "$packageName/.Main",
            topComponent = "$packageName/.Main",
        )

    private fun select(
        tasks: List<PreviousTaskCandidate>,
        currentPackage: String? = null,
        anchorTaskId: Int = 0,
        homePackage: String? = "com.android.launcher3",
        excludedPackages: Set<String> = emptySet(),
        excludedTaskIds: Set<Int> = emptySet(),
    ): PreviousTaskCandidate? = selectPreviousAppTask(
        tasks = tasks,
        currentPackage = currentPackage,
        anchorTaskId = anchorTaskId,
        selfPackage = SELF,
        homePackage = homePackage,
        excludedPackages = excludedPackages,
        excludedTaskIds = excludedTaskIds,
    )

    @Test
    fun picksTaskAfterCurrentApp() {
        val tasks = listOf(task(1, "app.a"), task(2, "app.b"), task(3, "app.c"))

        assertEquals(2, select(tasks, currentPackage = "app.a")?.taskId)
    }

    @Test
    fun previousAppIsSelf_isNotSkipped() {
        // 从 XGesture 设置页切到 app.a，再按「上一个应用」应回到 XGesture 自己。
        val tasks = listOf(task(1, "app.a"), task(5, SELF), task(2, "app.b"))

        assertEquals(5, select(tasks, currentPackage = "app.a")?.taskId)
    }

    @Test
    fun homeForegroundAbsentFromList_picksFirstApp() {
        // 划掉 A 之后回到桌面：桌面可能根本不在任务列表里。
        val tasks = listOf(task(2, "app.b"), task(3, "app.c"))

        assertEquals(2, select(tasks, currentPackage = HOME)?.taskId)
    }

    @Test
    fun homeForegroundInList_skipsHome() {
        val tasks = listOf(task(9, HOME), task(2, "app.b"), task(3, "app.c"))

        assertEquals(2, select(tasks, currentPackage = HOME)?.taskId)
    }

    @Test
    fun ownAppForeground_picksPreviousApp() {
        val tasks = listOf(task(5, SELF), task(1, "app.a"), task(2, "app.b"))

        assertEquals(1, select(tasks, currentPackage = SELF)?.taskId)
    }

    @Test
    fun nullCurrentPackage_picksFirst() {
        val tasks = listOf(task(1, "app.a"), task(2, "app.b"))

        assertEquals(1, select(tasks, currentPackage = null)?.taskId)
    }

    @Test
    fun blacklistedPackageSkipped() {
        val tasks = listOf(
            task(1, "app.a"),
            task(2, "app.blocked"),
            task(3, "app.c"),
        )

        assertEquals(
            3,
            select(tasks, currentPackage = "app.a", excludedPackages = setOf("app.blocked"))?.taskId,
        )
    }

    @Test
    fun samePackageMultipleTasks_picksTheOtherTask() {
        val tasks = listOf(
            task(11, "app.chrome"),
            task(12, "app.chrome"),
            task(13, "app.c"),
        )

        assertEquals(12, select(tasks, currentPackage = "app.chrome")?.taskId)
    }

    @Test
    fun anchorTaskIdAdvancesFromLastSwitch() {
        // 刚切到 B：[B, A, C]；再按一次应该回 A（切换语义），而不是 C。
        val tasks = listOf(task(2, "app.b"), task(1, "app.a"), task(3, "app.c"))

        assertEquals(1, select(tasks, currentPackage = "app.a", anchorTaskId = 2)?.taskId)
    }

    @Test
    fun anchorMissing_fallsBackToCurrentPackage() {
        val tasks = listOf(task(1, "app.a"), task(2, "app.b"))

        assertEquals(2, select(tasks, currentPackage = "app.a", anchorTaskId = 999)?.taskId)
    }

    @Test
    fun singleTask_returnsNull() {
        assertNull(select(listOf(task(1, "app.a")), currentPackage = "app.a"))
    }

    @Test
    fun everythingExcluded_returnsNull() {
        val tasks = listOf(task(1, SELF), task(2, HOME))

        assertNull(select(tasks, currentPackage = SELF))
    }

    @Test
    fun retryExcludesFailedTask() {
        val tasks = listOf(task(1, "app.a"), task(2, "app.b"), task(3, "app.c"))

        assertEquals(
            3,
            select(tasks, currentPackage = "app.a", excludedTaskIds = setOf(2))?.taskId,
        )
    }

    @Test
    fun invalidTaskIdIgnored() {
        val tasks = listOf(task(0, "app.broken"), task(2, "app.b"))

        assertEquals(2, select(tasks, currentPackage = "app.a")?.taskId)
    }

    @Test
    fun candidateUsesIdentifierPackageForComponentRows() {
        val ref = TaskManagerUtil.RecentTaskRef(
            taskId = 7,
            identifier = "com.example.pkg/.MainActivity",
            topComponent = null,
        )

        val candidate = ref.toPreviousTaskCandidate()

        assertEquals(7, candidate?.taskId)
        assertEquals("com.example.pkg", candidate?.packageName)
        assertEquals("com.example.pkg/.MainActivity", candidate?.topComponent)
    }

    private companion object {
        const val SELF = "com.slideindex.app"
        const val HOME = "com.android.launcher3"
    }
}
