package com.slideindex.app.clipboard

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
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
 * 来源应用（`source_package` 列）：v7 → v8 迁移回填、按来源筛选、去重来源列表。
 *
 * 来源的真相仍是 `entry_json.sourcePackage`；列只为 SQL 筛选而冗余。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class ClipboardHistoryStoreSourceTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun cleanDatabase() {
        context.deleteDatabase(DB_NAME)
    }

    @Test
    fun v7DatabaseBackfillsSourceColumnFromEntryJson() {
        createV7Database()

        val store = ClipboardHistoryStore(context, json)
        // 按「最近一次出现」倒序：self(200) 在 mm(100) 之前；无来源的条目不参与。
        assertEquals(listOf("com.slideindex.app", "com.tencent.mm"), store.distinctSourcePackages())
        assertEquals(1, store.count(sourcePackage = "com.tencent.mm"))
        assertEquals(
            listOf("mm-old"),
            store.queryPageBefore(
                createdBeforeMs = null,
                limit = 10,
                sourcePackage = "com.tencent.mm",
            ).map { it.id },
        )
        assertEquals(
            3,
            store.queryPageBefore(createdBeforeMs = null, limit = 10).size,
        )
    }

    @Test
    fun newEntriesAreFilterableBySourceImmediately() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("a", createdAt = 100, sourcePackage = "com.tencent.mm"))
        store.insert(entry("b", createdAt = 200, sourcePackage = "com.slideindex.app"))
        store.insert(entry("c", createdAt = 300))

        assertEquals(
            listOf("com.slideindex.app", "com.tencent.mm"),
            store.distinctSourcePackages(),
        )
        assertEquals(
            listOf("a"),
            store.queryPageBefore(
                createdBeforeMs = null,
                limit = 10,
                sourcePackage = "com.tencent.mm",
            ).map { it.id },
        )
        assertTrue(
            store.queryPageBefore(
                createdBeforeMs = null,
                limit = 10,
                sourcePackage = "com.example.other",
            ).isEmpty(),
        )
    }

    @Test
    fun sourceFilterCombinesWithStarredOnly() {
        val store = ClipboardHistoryStore(context, json)
        store.insert(entry("a", createdAt = 100, sourcePackage = "com.tencent.mm", starred = true))
        store.insert(entry("b", createdAt = 200, sourcePackage = "com.tencent.mm"))

        assertEquals(1, store.count(starredOnly = true, sourcePackage = "com.tencent.mm"))
        assertEquals(
            listOf("a"),
            store.queryPageBefore(
                createdBeforeMs = null,
                limit = 10,
                starredOnly = true,
                sourcePackage = "com.tencent.mm",
            ).map { it.id },
        )
    }

    private fun entry(
        id: String,
        createdAt: Long,
        sourcePackage: String? = null,
        starred: Boolean = false,
    ): ClipboardEntry = ClipboardEntry(
        id = id,
        type = ClipboardEntryType.TEXT,
        text = id,
        createdAtEpochMs = createdAt,
        starred = starred,
        sourcePackage = sourcePackage,
        sourceKind = if (sourcePackage == null) ClipboardSourceKind.UNKNOWN else ClipboardSourceKind.APP,
    )

    /** 手工造一个 v7 库：表结构到 starred 为止（没有 source_package 列）。 */
    private fun createV7Database() {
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
                    starred INTEGER NOT NULL DEFAULT 0,
                    entry_json TEXT NOT NULL
                )
                """.trimIndent()
            )
            listOf(
                Triple("mm-old", "com.tencent.mm", 100L),
                Triple("self", "com.slideindex.app", 200L),
                Triple("unknown", null, 300L),
            ).forEach { (id, sourcePackage, createdAt) ->
                val sourceJson = if (sourcePackage != null) {
                    ",\"sourcePackage\":\"$sourcePackage\",\"sourceKind\":\"APP\""
                } else {
                    ""
                }
                db.insert(
                    "clipboard_entries",
                    null,
                    ContentValues().apply {
                        put("id", id)
                        put("created_at_ms", createdAt)
                        put("search_blob", id)
                        put("content_key", id)
                        put("fingerprint", id)
                        put("entry_type", "TEXT")
                        put("preview_text", id)
                        put("has_image", 0)
                        put("pinned", 0)
                        put("starred", 0)
                        put(
                            "entry_json",
                            """{"id":"$id","type":"TEXT","text":"$id","createdAtEpochMs":$createdAt$sourceJson}""",
                        )
                    },
                )
            }
            db.version = 7
        }
    }

    private companion object {
        const val DB_NAME = "clipboard_history.db"
    }
}
