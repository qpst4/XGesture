package com.slideindex.app.clipboard

import android.app.Application
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 剪贴板清理面板的 SQL 谓词（`previewCleanup` / `deleteCleanup`）。
 *
 * 面板最怕计数失真，所以这里用真库验证三件事：
 * 1. 四类**互斥且穷尽**，四类条数之和 = 全部条数；
 * 2. 预览的条数/字节与实际删除量来自同一份谓词；
 * 3. 范围（未收藏 / 已收藏 / 全部）与类型正交。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class ClipboardHistoryStoreCleanupTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val json = Json { ignoreUnknownKeys = true }

    private lateinit var store: ClipboardHistoryStore

    @Before
    fun setUp() {
        store = ClipboardHistoryStore(context, json)
        var clock = 1_700_000_000_000L
        fun insert(entry: ClipboardEntry) {
            store.insert(entry)
            clock += 1_000L
        }
        insert(
            ClipboardEntry(
                id = "plain-text", type = ClipboardEntryType.TEXT, text = "hello world",
                createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "code", type = ClipboardEntryType.TEXT, text = "123456",
                createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "link-text", type = ClipboardEntryType.TEXT, text = "https://example.com/a",
                createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "html-only", type = ClipboardEntryType.HTML, text = "一段正文",
                htmlText = "<p>正文</p>", createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "link-html", type = ClipboardEntryType.HTML, text = "https://example.com/b",
                htmlText = "<a href=\"https://example.com/b\">b</a>", createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "image", type = ClipboardEntryType.URI, text = "",
                uri = "content://media/external/images/1", mimeType = "image/png",
                imageFileName = "1.png", imageFileNames = listOf("1.png"), createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "file", type = ClipboardEntryType.URI, text = "report.pdf",
                uri = "content://downloads/1", mimeType = "application/pdf", createdAtEpochMs = clock,
            )
        )
        insert(
            ClipboardEntry(
                id = "intent", type = ClipboardEntryType.INTENT, text = "intent://scan/#Intent;end",
                intentUri = "intent://scan/#Intent;end", createdAtEpochMs = clock,
            )
        )
    }

    private fun typePreview(type: ClipboardCleanupType) =
        store.previewCleanup(setOf(type), ClipboardCleanupScope.ALL)

    @Test
    fun `four types partition all entries and preview equals deleted count`() {
        val total = store.count(ClipboardHistoryFilter.All)
        val previews = ClipboardCleanupType.entries.map(::typePreview)
        assertEquals(total, previews.sumOf { it.count })
        assertTrue(previews.all { it.count > 0 && it.jsonBytes > 0L })

        val deletedIds = mutableListOf<String>()
        ClipboardCleanupType.entries.forEach { type ->
            val preview = store.previewCleanup(setOf(type), ClipboardCleanupScope.ALL)
            val deleted = store.deleteCleanup(setOf(type), ClipboardCleanupScope.ALL)
            assertEquals(type.name, preview.count, deleted.size)
            deletedIds += deleted.map { it.id }
        }
        assertEquals("types must not overlap", deletedIds.size, deletedIds.toSet().size)
        assertEquals(total, deletedIds.size)
        assertEquals(0, store.count(ClipboardHistoryFilter.All))
    }

    @Test
    fun `starred scope is orthogonal to type`() {
        store.setStarred("link-text", true)
        assertEquals(
            1,
            store.previewCleanup(setOf(ClipboardCleanupType.LINK), ClipboardCleanupScope.UNSTARRED).count,
        )
        assertEquals(
            1,
            store.previewCleanup(setOf(ClipboardCleanupType.LINK), ClipboardCleanupScope.STARRED).count,
        )
        assertEquals(
            2,
            store.previewCleanup(setOf(ClipboardCleanupType.LINK), ClipboardCleanupScope.ALL).count,
        )

        val deleted = store.deleteCleanup(setOf(ClipboardCleanupType.LINK), ClipboardCleanupScope.STARRED)
        assertEquals(listOf("link-text"), deleted.map { it.id })
        assertEquals(1, store.count(ClipboardHistoryFilter.Link))
    }

    @Test
    fun `empty type set matches nothing`() {
        val preview = store.previewCleanup(emptySet(), ClipboardCleanupScope.ALL)
        assertEquals(0, preview.count)
        assertEquals(0L, preview.jsonBytes)
        assertTrue(store.deleteCleanup(emptySet(), ClipboardCleanupScope.ALL).isEmpty())
        assertEquals(8, store.count(ClipboardHistoryFilter.All))
    }
}
