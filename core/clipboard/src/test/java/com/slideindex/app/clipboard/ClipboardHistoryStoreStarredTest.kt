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
 * 收藏（`starred`）：v6 → v7 迁移、列覆盖 JSON、单条 / 批量写入、收藏筛选与分页。
 *
 * 迁移只加列不重写 JSON（与 `pinned` 同一套约定），所以这里同时断言"老库落回 false"与
 * "列是唯一真相"两件事。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class ClipboardHistoryStoreStarredTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun cleanDatabase() {
        context.deleteDatabase(DB_NAME)
    }

    @Test
    fun `v6 database upgrades with starred defaulting to false and then filters`() {
        createV6Database()

        val store = ClipboardHistoryStore(context, json)
        // 老数据没有 starred 字段 / 列：反序列化 + 迁移列都必须落回 false。
        val migrated = store.queryAll()
        assertEquals(listOf("old-new", "old-mid", "old-old"), migrated.map { it.id })
        assertTrue(migrated.none { it.starred })
        assertEquals(0, store.count(ClipboardHistoryFilter.Starred))

        assertTrue(store.setStarred("old-mid", true))
        assertEquals(1, store.count(ClipboardHistoryFilter.Starred))
        assertEquals(
            listOf("old-mid"),
            store.queryPageBefore(createdBeforeMs = null, limit = 10, filter = ClipboardHistoryFilter.Starred)
                .map { it.id },
        )

        assertTrue(store.setStarred("old-mid", false))
        assertEquals(0, store.count(ClipboardHistoryFilter.Starred))
    }

    @Test
    fun `starred round trips through insert and batch updates`() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("a", createdAt = 100))
        store.insert(entry("b", createdAt = 200))
        store.insert(entry("c", createdAt = 300))

        assertEquals(2, store.setStarred(listOf("a", "b"), true))
        assertEquals(true, store.queryById("a")?.starred)
        assertEquals(true, store.queryById("b")?.starred)
        assertEquals(false, store.queryById("c")?.starred)
        assertEquals(2, store.count(ClipboardHistoryFilter.Starred))

        // 批量取消只影响传入的 id；不存在的 id 不计入受影响行数。
        assertEquals(1, store.setStarred(listOf("b", "missing"), false))
        assertEquals(true, store.queryById("a")?.starred)
        assertEquals(false, store.queryById("b")?.starred)

        assertFalse(store.setStarred("missing", true))
        assertEquals(0, store.setStarred(emptyList(), true))
    }

    @Test
    fun `starred column overrides stale json value`() {
        val store = ClipboardHistoryStore(context, json)
        // 入库时 JSON 与列都是 true，然后只改列：读路径必须以列为准。
        store.insert(entry("a", createdAt = 100, starred = true))
        assertTrue(store.setStarred("a", false))
        assertEquals(false, store.queryById("a")?.starred)
        assertEquals(0, store.count(ClipboardHistoryFilter.Starred))
    }

    @Test
    fun `keyset pagination walks only starred rows`() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("a", createdAt = 100))
        store.insert(entry("b", createdAt = 200))
        store.insert(entry("c", createdAt = 300))
        store.insert(entry("d", createdAt = 400))
        store.insert(entry("e", createdAt = 500))
        assertEquals(3, store.setStarred(listOf("a", "c", "e"), true))

        val firstPage = store.queryPageBefore(
            createdBeforeMs = null,
            limit = 1,
            filter = ClipboardHistoryFilter.Starred,
        )
        assertEquals(listOf("e"), firstPage.map { it.id })
        val secondPage = store.queryPageBefore(
            createdBeforeMs = firstPage.last().createdAtEpochMs,
            limit = 10,
            filter = ClipboardHistoryFilter.Starred,
        )
        assertEquals(listOf("c", "a"), secondPage.map { it.id })

        // 计数与分页同源（头部数字与列表必须一致）。
        assertEquals(
            store.count(ClipboardHistoryFilter.Starred),
            store.queryPageBefore(null, 100, ClipboardHistoryFilter.Starred).size,
        )
    }

    @Test
    fun `entry json without starred field still deserializes`() {
        val decoded = json.decodeFromString<ClipboardEntry>(
            """{"id":"legacy","type":"TEXT","text":"hello","createdAtEpochMs":1}"""
        )
        assertFalse(decoded.starred)
    }

    private fun entry(id: String, createdAt: Long, starred: Boolean = false): ClipboardEntry =
        ClipboardEntry(
            id = id,
            type = ClipboardEntryType.TEXT,
            text = id,
            createdAtEpochMs = createdAt,
            starred = starred,
        )

    /** 手工造一个 v6 库：表结构与 v6 一致（有 pinned、没有 starred），JSON 里也没有 starred 字段。 */
    private fun createV6Database() {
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
                    pinned INTEGER NOT NULL DEFAULT 0,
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
                        put("pinned", 0)
                        put(
                            "entry_json",
                            """{"id":"$id","type":"TEXT","text":"$text","createdAtEpochMs":$createdAt}""",
                        )
                    },
                )
            }
            db.version = 6
        }
    }

    private companion object {
        const val DB_NAME = "clipboard_history.db"
    }
}
