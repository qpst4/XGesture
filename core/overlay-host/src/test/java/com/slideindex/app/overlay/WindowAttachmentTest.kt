package com.slideindex.app.overlay

import android.view.View
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 挂载器的三条不变量：
 * 1. 同一个窗口不会被挂两次（重复 show 不叠窗、不抛系统异常）；
 * 2. detach 幂等，计数最终归零（诊断里"挂着几份"必须可信）；
 * 3. 系统拒绝挂载时不留下"看起来挂着"的状态。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class WindowAttachmentTest {

    private class FakeSink : WindowAttachment.WindowSink {
        val added = mutableListOf<View>()
        val removed = mutableListOf<View>()
        var failAdd = false
        var failRemove = false
        override fun add(view: View, params: WindowManager.LayoutParams) {
            if (failAdd) error("boom")
            added += view
        }

        override fun remove(view: View) {
            if (failRemove) error("boom")
            removed += view
        }
    }

    private class FakeImmediateSink : WindowAttachment.ImmediateWindowSink {
        val added = mutableListOf<View>()
        val removed = mutableListOf<View>()
        val immediateRemoved = mutableListOf<View>()
        override fun add(view: View, params: WindowManager.LayoutParams) {
            added += view
        }

        override fun remove(view: View) {
            removed += view
        }

        override fun removeImmediate(view: View) {
            immediateRemoved += view
        }
    }

    @Test
    fun immediateDetachUsesRemoveImmediateWhenSupported() {
        val attachment = WindowAttachment("immediate-window")
        val view = View(context)
        val sink = FakeImmediateSink()

        assertTrue(attachment.attach(sink, view, params()))
        assertTrue(attachment.detach(immediate = true))

        assertEquals(listOf(view), sink.immediateRemoved)
        assertTrue("支持立即摘除时不应走普通 remove", sink.removed.isEmpty())
        assertEquals(0, WindowAttachment.liveCount("immediate-window"))
    }

    @Test
    fun immediateDetachFallsBackToNormalRemove() {
        val attachment = WindowAttachment("fallback-window")
        val view = View(context)
        val sink = FakeSink()

        assertTrue(attachment.attach(sink, view, params()))
        assertTrue(attachment.detach(immediate = true))

        assertEquals(listOf(view), sink.removed)
        assertEquals(0, WindowAttachment.liveCount("fallback-window"))
    }

    private val context get() = RuntimeEnvironment.getApplication()

    private fun params() = WindowManager.LayoutParams(0, 0)

    @Before
    fun resetCounters() {
        WindowAttachment.resetForTest()
    }

    @Test
    fun attachThenDetachTracksLiveCount() {
        val attachment = WindowAttachment("test-window")
        val view = View(context)
        val sink = FakeSink()

        assertTrue(attachment.attach(sink, view, params()))
        assertTrue(attachment.isAttached)
        assertSame(view, attachment.attachedView)
        assertEquals(1, WindowAttachment.liveCount("test-window"))

        assertTrue(attachment.detach())
        assertFalse(attachment.isAttached)
        assertEquals(0, WindowAttachment.liveCount("test-window"))
        assertEquals(listOf(view), sink.removed)
    }

    @Test
    fun duplicateAttachIsRejectedNotDuplicated() {
        val attachment = WindowAttachment("dup-window")
        val view1 = View(context)
        val view2 = View(context)
        val sink = FakeSink()

        assertTrue(attachment.attach(sink, view1, params()))
        assertFalse("第二次挂载必须被拒绝", attachment.attach(sink, view2, params()))
        assertEquals("只应该真的挂一次", 1, sink.added.size)
        assertSame(view1, attachment.attachedView)
        assertEquals(1, WindowAttachment.duplicateAttachCount())
        assertEquals(1, WindowAttachment.liveCount("dup-window"))
    }

    @Test
    fun detachIsIdempotent() {
        val attachment = WindowAttachment("idem-window")
        val sink = FakeSink()
        assertTrue(attachment.attach(sink, View(context), params()))

        assertTrue(attachment.detach())
        assertFalse("重复拆卸不应再删一次", attachment.detach())
        assertEquals(0, WindowAttachment.liveCount("idem-window"))
        assertEquals(1, sink.removed.size)
    }

    @Test
    fun addFailureLeavesAttachmentDetached() {
        val attachment = WindowAttachment("fail-add")
        val sink = FakeSink().apply { failAdd = true }

        assertFalse(attachment.attach(sink, View(context), params()))
        assertFalse(attachment.isAttached)
        assertEquals(0, WindowAttachment.liveCount("fail-add"))
    }

    @Test
    fun removeFailureKeepsCountForDiagnostics() {
        val attachment = WindowAttachment("fail-remove")
        val sink = FakeSink()
        assertTrue(attachment.attach(sink, View(context), params()))
        sink.failRemove = true

        assertFalse(attachment.detach())
        // 拆卸失败：不假装摘掉了，计数保留，供诊断报告暴露"僵尸窗"。
        assertEquals(1, WindowAttachment.liveCount("fail-remove"))
        assertEquals(1, WindowAttachment.detachFailureCount())
    }

    @Test
    fun differentWindowsAreCountedSeparately() {
        val a = WindowAttachment("window-a")
        val b = WindowAttachment("window-b")
        a.attach(FakeSink(), View(context), params())
        b.attach(FakeSink(), View(context), params())

        assertEquals(1, WindowAttachment.liveCount("window-a"))
        assertEquals(1, WindowAttachment.liveCount("window-b"))
        val snapshot = WindowAttachment.liveSnapshot()
        assertEquals(1, snapshot["window-a"])
        assertEquals(1, snapshot["window-b"])
    }

    @Test
    fun adoptRegistersExistingWindowAndDetachStillRemovesIt() {
        val attachment = WindowAttachment("adopted-window")
        val view = View(context)
        val sink = FakeSink()

        assertTrue(attachment.adopt(sink, view))
        assertTrue(attachment.isAttached)
        assertSame(view, attachment.attachedView)
        assertEquals(1, WindowAttachment.liveCount("adopted-window"))
        assertFalse("重复登记应被拒绝", attachment.adopt(sink, view))

        assertTrue(attachment.detach())
        assertEquals(listOf(view), sink.removed)
        assertEquals(0, WindowAttachment.liveCount("adopted-window"))
    }

    // ---- 系统摘窗后的补挂（PickTouchGuard.reattachIfDetached 的路径）----

    @Test
    fun rebindAfterExternalRemovalAddsWindowAgainWithoutRemoveCall() {
        val attachment = WindowAttachment("rebind-window")
        val view = View(context)
        val sink = FakeSink()
        assertTrue(attachment.attach(sink, view, params()))

        // 系统把窗口摘掉：挂载器账本仍是"已挂载"，这正是补挂场景。
        assertTrue("补挂必须真的成功", attachment.rebind(sink, view, params()))

        assertEquals("应该再 add 一次", listOf(view, view), sink.added)
        assertTrue("不该对已经消失的窗口调 remove", sink.removed.isEmpty())
        assertEquals("重挂后仍只算一份", 1, WindowAttachment.liveCount("rebind-window"))
        assertEquals("补挂不能被记账成重复挂载", 0, WindowAttachment.duplicateAttachCount())
        assertEquals(0, WindowAttachment.detachFailureCount())
        assertEquals(1, WindowAttachment.rebindCount())
    }

    @Test
    fun rebindWithDifferentViewIsRefused() {
        val attachment = WindowAttachment("rebind-other")
        val sink = FakeSink()
        val first = View(context)
        assertTrue(attachment.attach(sink, first, params()))

        assertFalse("换 view 应显式 detach 后重开，不能悄悄替换", attachment.rebind(sink, View(context), params()))
        assertEquals(1, sink.added.size)
        assertSame(first, attachment.attachedView)
        assertEquals(1, WindowAttachment.duplicateAttachCount())
        assertEquals(1, WindowAttachment.liveCount("rebind-other"))
    }

    @Test
    fun rebindWithoutPriorAttachmentBehavesLikeAttach() {
        val attachment = WindowAttachment("rebind-fresh")
        val view = View(context)
        val sink = FakeSink()

        assertTrue(attachment.rebind(sink, view, params()))

        assertEquals(listOf(view), sink.added)
        assertEquals(1, WindowAttachment.liveCount("rebind-fresh"))
        assertEquals("没有旧账本时不算补挂", 0, WindowAttachment.rebindCount())
    }

    @Test
    fun rebindFailureLeavesCountAtZeroInsteadOfDoubleCounting() {
        val attachment = WindowAttachment("rebind-fail")
        val view = View(context)
        val sink = FakeSink()
        assertTrue(attachment.attach(sink, view, params()))
        sink.failAdd = true

        assertFalse(attachment.rebind(sink, view, params()))

        // 旧记账已丢弃、新的没挂上：计数必须是 0，不能留个"看起来挂着一份"的假象。
        assertEquals(0, WindowAttachment.liveCount("rebind-fail"))
        assertFalse(attachment.isAttached)
    }

    @Test
    fun detachAfterRebindRemovesTheReboundWindowAndClearsCount() {
        val attachment = WindowAttachment("rebind-detach")
        val view = View(context)
        val sink = FakeSink()
        assertTrue(attachment.attach(sink, view, params()))
        assertTrue(attachment.rebind(sink, view, params()))

        assertTrue(attachment.detach())

        assertEquals(listOf(view), sink.removed)
        assertEquals(0, WindowAttachment.liveCount("rebind-detach"))
    }
}
