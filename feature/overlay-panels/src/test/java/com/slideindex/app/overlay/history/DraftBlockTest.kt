package com.slideindex.app.overlay.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DraftBlock] 的收尾规则与只读投影。
 *
 * 两个草稿（「记一条」弹窗与就地编辑条）共用这一份实现，改错一次两边同时坏；
 * 而 [normalizeDraftBlocks] 的第 2 条是用户实测 bug 的根因修复
 * （「图片在正文最底部时，光标到不了图片下面」）。
 *
 * 注意：这里只测纯函数，不构造 [syncDraftMirrors] 需要的 Compose `MutableState`
 * （本模块没配 Robolectric / compose 测试依赖）。
 */
class DraftBlockTest {

    @Test
    fun normalize_emptyListGetsOneEmptyTextBlock() {
        val normalized = normalizeDraftBlocks(emptyList())
        assertEquals(1, normalized.size)
        val only = normalized.single()
        assertTrue("空列表收尾必须补文字块", only is DraftBlock.Text)
        assertEquals("", (only as DraftBlock.Text).value)
    }

    @Test
    fun normalize_trailingImageGetsTextBlockAppended() {
        val image = DraftBlock.Image(id = "c1", path = "/cache/a.jpg")
        val normalized = normalizeDraftBlocks(listOf(image))
        assertEquals(2, normalized.size)
        assertSame("图片块本身不能被改写", image, normalized[0])
        assertTrue("图片后面必须留空文字块给光标", normalized[1] is DraftBlock.Text)
    }

    @Test
    fun normalize_trailingAudioGetsTextBlockAppended() {
        val audio = DraftBlock.Audio(id = "c1", path = "/cache/a.m4a", durationMs = 1200L)
        val normalized = normalizeDraftBlocks(listOf(audio))
        assertEquals(2, normalized.size)
        assertTrue(normalized.last() is DraftBlock.Text)
    }

    @Test
    fun normalize_trailingTextReturnsSameInstance() {
        // 幂等：末尾已是文字块时原样返回同一实例，不重新发 id。
        // 否则每次重组都会让 Compose 的 key(block.id) 重建输入框、丢焦点。
        val blocks = listOf(
            DraftBlock.Text(id = "c1", value = "hello"),
            DraftBlock.Text(id = "c2", value = ""),
        )
        assertSame(blocks, normalizeDraftBlocks(blocks))
    }

    @Test
    fun normalize_doesNotMergeAdjacentEmptyTextBlocks() {
        // 删掉中间一张图后会留下两个相邻空块，这是合法的中途状态：
        // 硬合并会把焦点从用户刚站住的块挪走。
        val blocks = listOf(
            DraftBlock.Text(id = "c1", value = ""),
            DraftBlock.Text(id = "c2", value = ""),
        )
        val normalized = normalizeDraftBlocks(blocks)
        assertEquals(2, normalized.size)
        assertSame(blocks, normalized)
    }

    @Test
    fun normalize_onlyAppendsOneBlockForMediaRun() {
        val blocks = listOf(
            DraftBlock.Text(id = "c1", value = "a"),
            DraftBlock.Image(id = "c2", path = "b.jpg"),
            DraftBlock.Audio(id = "c3", path = "c.m4a", durationMs = 1L),
        )
        val normalized = normalizeDraftBlocks(blocks)
        assertEquals(4, normalized.size)
        assertTrue(normalized.last() is DraftBlock.Text)
    }

    @Test
    fun draftTextOf_joinsNonBlankTextBlocksWithNewline() {
        val blocks = listOf(
            DraftBlock.Text(id = "c1", value = "第一行"),
            DraftBlock.Image(id = "c2", path = "x.jpg"),
            DraftBlock.Text(id = "c3", value = "   "),
            DraftBlock.Text(id = "c4", value = "第二行"),
        )
        assertEquals("第一行\n第二行", draftTextOf(blocks))
    }

    @Test
    fun draftTextOf_allBlankIsEmptyString() {
        val blocks = listOf(
            DraftBlock.Text(id = "c1", value = ""),
            DraftBlock.Text(id = "c2", value = "  \n "),
        )
        assertEquals("", draftTextOf(blocks))
    }

    @Test
    fun draftImagePathsOf_keepsBlockOrder() {
        val blocks = listOf(
            DraftBlock.Image(id = "c1", path = "a.jpg"),
            DraftBlock.Text(id = "c2", value = "x"),
            DraftBlock.Image(id = "c3", path = "b.jpg"),
        )
        assertEquals(listOf("a.jpg", "b.jpg"), draftImagePathsOf(blocks))
    }

    @Test
    fun draftAudioPathsOf_keepsBlockOrderAndIgnoresImages() {
        val blocks = listOf(
            DraftBlock.Audio(id = "c1", path = "a.m4a", durationMs = 1L),
            DraftBlock.Image(id = "c2", path = "b.jpg"),
            DraftBlock.Audio(id = "c3", path = "c.m4a", durationMs = 2L),
        )
        assertEquals(listOf("a.m4a", "c.m4a"), draftAudioPathsOf(blocks))
    }

    @Test
    fun newDraftBlockId_isUniqueAndPrefixed() {
        val ids = List(50) { newDraftBlockId() }
        assertEquals("id 不能重复", ids.size, ids.toSet().size)
        assertTrue("id 需要可肉眼识别", ids.all { it.startsWith("c") })
    }

    @Test
    fun newEmptyDraftTextBlock_isEmptyTextWithFreshId() {
        val first = newEmptyDraftTextBlock()
        val second = newEmptyDraftTextBlock()
        assertEquals("", first.value)
        assertTrue("每次都要发新 id", first.id != second.id)
    }

    @Test
    fun emptyDraftImagePathsMirror_startsEmpty() {
        val mirror = emptyDraftImagePathsMirror()
        assertEquals(emptyList<String>(), mirror.value)
    }

    @Test
    fun newEmptyDraftTextBlock_idIsNotReusedAfterNormalize() {
        // 收尾补出来的空块必须拿新 id，不能和已有块撞。
        // 这里用一个非计数器格式的 id：发号器从 1 开始，手工写 "c1" 会天然撞号。
        val existing = DraftBlock.Image(id = "existing-media-block", path = "a.jpg")
        val normalized = normalizeDraftBlocks(listOf(existing))
        val text = normalized.last() as DraftBlock.Text
        assertTrue("补出的文字块 id 不能与已有块相同", text.id != existing.id)
    }
}
