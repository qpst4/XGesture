package com.slideindex.app.clipboard

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 置顶：v5 → v6 迁移（老条目默认不置顶）与列表排序（置顶优先 + 时间倒序）。
 *
 * 排序在 SQL 层做（`ClipboardHistoryStore.queryPageBefore`），所以这里拿真库跑；
 * 另有一条对 keyset 翻页的断言：置顶条目只在第一页给出，不会在每一页头部重复。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class ClipboardHistoryStorePinnedTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun cleanDatabase() {
        context.deleteDatabase(DB_NAME)
    }

    @Test
    fun `v5 database upgrades with pinned defaulting to zero and then sorts pinned first`() {
        createV5Database()

        val store = ClipboardHistoryStore(context, json)
        // 老数据没有 pinned 字段 / 列：反序列化 + 迁移列都必须落回 false。
        val migrated = store.queryAll()
        assertEquals(listOf("old-new", "old-mid", "old-old"), migrated.map { it.id })
        assertTrue(migrated.none { it.pinned })

        assertTrue(store.setPinned("old-old", true))
        assertEquals(true, store.queryById("old-old")?.pinned)
        // 置顶优先：最老的条目排到最前，其余仍按时间倒序。
        assertEquals(
            listOf("old-old", "old-new", "old-mid"),
            store.queryPageBefore(createdBeforeMs = null, limit = 10).map { it.id },
        )
        // 「最新一条」仍按时间算，不受置顶影响。
        assertEquals("old-new", store.queryLatest()?.id)
    }

    @Test
    fun `list orders pinned first and page two does not repeat pinned rows`() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("a", createdAt = 100))
        store.insert(entry("b", createdAt = 200))
        store.insert(entry("c", createdAt = 300))
        store.insert(entry("d", createdAt = 400))
        assertTrue(store.setPinned("a", true))

        // 置顶优先，其余按时间倒序。
        assertEquals(
            listOf("a", "d", "c", "b"),
            store.queryPageBefore(createdBeforeMs = null, limit = 10).map { it.id },
        )

        // keyset 只有 created_at 一个维度：第一页已经把置顶条目给了，第二页必须排除它，
        // 否则一条很老的置顶条目会在每次翻页时重复出现。
        val firstPage = store.queryPageBefore(createdBeforeMs = null, limit = 2)
        assertEquals(listOf("a", "d"), firstPage.map { it.id })
        val secondPage = store.queryPageBefore(
            createdBeforeMs = firstPage.last().createdAtEpochMs,
            limit = 10,
        )
        assertEquals(listOf("c", "b"), secondPage.map { it.id })
        assertFalse(secondPage.any { it.pinned })
    }

    @Test
    fun `pinned survives a reinsert such as promoting the same content again`() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("old", createdAt = 100))
        store.insert(entry("new", createdAt = 200))
        assertTrue(store.setPinned("old", true))

        // 与 ClipboardHistoryRepository.promoteExistingEntry 同款：读旧条目 → 改时间 → 重新入库。
        val existing = requireNotNull(store.queryById("old"))
        store.insert(existing.copy(createdAtEpochMs = 300))

        assertEquals(true, store.queryById("old")?.pinned)
        assertEquals(listOf("old", "new"), store.queryPageBefore(null, 10).map { it.id })
    }

    @Test
    fun `setPinned reports missing ids and can unpin`() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("a", createdAt = 100))
        store.insert(entry("b", createdAt = 200))

        assertTrue(store.setPinned("a", true))
        assertEquals("a", store.queryPageBefore(null, 10).first().id)

        assertTrue(store.setPinned("a", false))
        assertEquals("b", store.queryPageBefore(null, 10).first().id)

        assertFalse(store.setPinned("missing", true))
    }

    @Test
    fun `old entry json without pinned field still deserializes`() {
        val decoded = json.decodeFromString<ClipboardEntry>(
            """{"id":"legacy","type":"TEXT","text":"hello","createdAtEpochMs":1}"""
        )
        assertFalse(decoded.pinned)
    }

    private fun entry(id: String, createdAt: Long): ClipboardEntry = ClipboardEntry(
        id = id,
        type = ClipboardEntryType.TEXT,
        text = id,
        createdAtEpochMs = createdAt,
    )

    /** 手工造一个 v5 库：表结构与 v5 一致（没有 pinned 列），老条目的 JSON 里也没有 pinned 字段。 */
    private fun createV5Database() {
        val file = context.getDatabasePath(DB_NAME)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                """
                CREATE TABLE clipboard_entries (
                    id TEXT PRIMARY KEY NOT NULL,
                    created_at_ms INTEGER NOT NULL,
                    search_blob TEXT NOT NULL,
                    content_key TEXT NOT NULL,
                    fingerprint TEXT NOT NULL,
                    entry_type TEXT NOT NULL DEFAULT 'TEXT',
                    preview_text TEXT NOT NULL DEFAULT '',
                    has_image INTEGER NOT NULL DEFAULT 0,
                    entry_json TEXT NOT NULL
                )
                """.trimIndent()
            )
            listOf(
                Triple("old-old", "oldest", 100L),
                Triple("old-mid", "middle", 200L),
                Triple("old-new", "newest", 300L),
            ).forEach { (id, text, createdAt) ->
                db.insert(
                    "clipboard_entries",
                    null,
                    ContentValues().apply {
                        put("id", id)
                        put("created_at_ms", createdAt)
                        put("search_blob", text)
                        put("content_key", id)
                        put("fingerprint", id)
                        put("entry_type", "TEXT")
                        put("preview_text", text)
                        put("has_image", 0)
                        put(
                            "entry_json",
                            """{"id":"$id","type":"TEXT","text":"$text","createdAtEpochMs":$createdAt}""",
                        )
                    },
                )
            }
            db.version = 5
        }
    }

    private companion object {
        const val DB_NAME = "clipboard_history.db"
    }
}
