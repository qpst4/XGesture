package com.slideindex.app.link

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesFileSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class LinkDispatchHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val rawUrl: String,
    val finalUrl: String,
    val matchedRuleName: String? = null,
    val targetPackage: String? = null,
    val isSuccess: Boolean = true,
    val isReDispatch: Boolean = false,
    /** 桥接链路的每一跳（老记录没有该字段，反序列化为空）。 */
    val steps: List<LinkRouteStep> = emptyList(),
)

@Serializable
private data class HistoryBackup(val capacity: Int, val items: List<LinkDispatchHistoryItem>)

object LinkDispatchHistoryRepository {
    const val UNLIMITED = -1
    val capacities = listOf(200, 500, 1000, 2000, UNLIMITED)
    private const val DEFAULT_CAPACITY = 200
    private const val PAGE_SIZE = 50
    private const val DB_NAME = "link_dispatch_history.db"
    private const val STORE_NAME = "slide_index_link_history"

    data class Page(
        val capacity: Int,
        val total: Int,
        val items: List<LinkDispatchHistoryItem>,
        val next: Long?,
    )

    private val changes = MutableStateFlow(0L)
    val revisions = changes.asStateFlow()

    private class Database(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE history (
                    seq INTEGER PRIMARY KEY AUTOINCREMENT,
                    payload TEXT NOT NULL,
                    raw_url TEXT NOT NULL,
                    final_url TEXT NOT NULL,
                    rule_name TEXT,
                    target_package TEXT
                )
            """.trimIndent())
            // 配置行与旧记录在同一事务写入，空历史也能判定迁移已完成。
            db.execSQL("CREATE TABLE settings (id INTEGER PRIMARY KEY, capacity INTEGER NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            error("Unsupported history database upgrade: $oldVersion to $newVersion")
        }
    }

    private val helper = AtomicReference<Database>()

    private fun SQLiteDatabase.capacity(): Int? =
        rawQuery("SELECT capacity FROM settings WHERE id = 1", null).use {
            if (it.moveToFirst()) it.getInt(0) else null
        }

    private fun SQLiteDatabase.setCapacity(value: Int) {
        execSQL("INSERT OR REPLACE INTO settings (id, capacity) VALUES (1, ?)", arrayOf(value))
    }

    private fun SQLiteDatabase.insert(item: LinkDispatchHistoryItem) {
        val values = ContentValues().apply {
            put("payload", jsonSerializer.encodeToString(item))
            put("raw_url", item.rawUrl.lowercase())
            put("final_url", item.finalUrl.lowercase())
            put("rule_name", item.matchedRuleName?.lowercase())
            put("target_package", item.targetPackage?.lowercase())
        }
        insertOrThrow("history", null, values)
    }

    private fun SQLiteDatabase.trim(capacity: Int) {
        if (capacity == UNLIMITED) return
        execSQL("""
            DELETE FROM history WHERE seq <= (
                SELECT seq FROM history ORDER BY seq DESC LIMIT 1 OFFSET ?
            )
        """.trimIndent(), arrayOf(capacity))
    }

    private suspend fun database(context: Context): SQLiteDatabase {
        val app = context.applicationContext
        val db = (helper.get() ?: synchronized(helper) {
            helper.get() ?: Database(app).also { helper.set(it) }
        }).writableDatabase
        if (db.capacity() != null) return db

        val legacy = app.historyDataStore.data.first()[KEY_HISTORY]
        val items = if (legacy.isNullOrEmpty()) emptyList()
            else jsonSerializer.decodeFromString<List<LinkDispatchHistoryItem>>(legacy)
        db.transaction {
            if (capacity() == null) {
                items.asReversed().forEach { insert(it) }
                setCapacity(DEFAULT_CAPACITY)
            }
        }
        if (legacy != null) app.historyDataStore.edit { it.remove(KEY_HISTORY) }
        return db
    }

    private suspend fun write(context: Context, operation: SQLiteDatabase.() -> Unit) {
        withContext(Dispatchers.IO) {
            database(context).transaction { operation() }
            changes.update { it + 1 }
        }
    }

    private val KEY_HISTORY = stringPreferencesKey("link_dispatch_history_list")

    private val dataStoreHolder = AtomicReference<DataStore<Preferences>>()

    private val Context.historyDataStore: DataStore<Preferences>
        get() = dataStoreHolder.get() ?: synchronized(dataStoreHolder) {
            dataStoreHolder.get() ?: MultiProcessDataStoreFactory.create(
                serializer = PreferencesFileSerializer,
                produceFile = { preferencesDataStoreFile(STORE_NAME) },
            ).also { dataStoreHolder.set(it) }
        }

    private val jsonSerializer = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun record(
        context: Context,
        rawUrl: String,
        finalUrl: String,
        matchedRuleName: String? = null,
        targetPackage: String? = null,
        isSuccess: Boolean = true,
        isReDispatch: Boolean = false,
        steps: List<LinkRouteStep> = emptyList(),
    ) {
        val item = LinkDispatchHistoryItem(
            rawUrl = rawUrl,
            finalUrl = finalUrl,
            matchedRuleName = matchedRuleName,
            targetPackage = targetPackage,
            isSuccess = isSuccess,
            isReDispatch = isReDispatch,
            steps = steps,
        )
        write(context) {
            insert(item)
            trim(checkNotNull(capacity()))
        }
    }

    suspend fun page(context: Context, query: String, startAt: Long? = null): Page =
        withContext(Dispatchers.IO) {
            database(context).transaction {
                val term = query.trim().lowercase()
                val args = mutableListOf<String>()
                val conditions = mutableListOf<String>()
                if (term.isNotEmpty()) {
                    conditions.add("""
                        (instr(raw_url, ?1) > 0 OR instr(final_url, ?1) > 0
                         OR instr(rule_name, ?1) > 0 OR instr(target_package, ?1) > 0)
                    """.trimIndent())
                    args.add(term)
                }
                if (startAt != null) {
                    conditions.add("seq <= ?")
                    args.add(startAt.toString())
                }
                val where = conditions.joinToString(" AND ").ifEmpty { "1" }
                val items = mutableListOf<LinkDispatchHistoryItem>()
                var next: Long? = null
                rawQuery(
                    "SELECT seq, payload FROM history WHERE $where ORDER BY seq DESC LIMIT ${PAGE_SIZE + 1}",
                    args.toTypedArray(),
                ).use { cursor ->
                    while (items.size < PAGE_SIZE && cursor.moveToNext()) {
                        items.add(jsonSerializer.decodeFromString(cursor.getString(1)))
                    }
                    if (items.size == PAGE_SIZE && cursor.moveToNext()) {
                        next = cursor.getLong(0)
                    }
                }
                Page(checkNotNull(capacity()), count(), items, next)
            }
        }

    private fun SQLiteDatabase.count(): Int =
        rawQuery("SELECT count(*) FROM history", null).use {
            it.moveToFirst()
            it.getInt(0)
        }

    // 写入期间可能又有新记录，删除数增加时重新征求确认。
    suspend fun changeCapacity(context: Context, value: Int, confirmed: Int = 0): Int {
        require(value in capacities)
        var excess = 0
        write(context) {
            if (value != UNLIMITED) excess = (count() - value).coerceAtLeast(0)
            if (excess <= confirmed) {
                setCapacity(value)
                trim(value)
                excess = 0
            }
        }
        return excess
    }

    suspend fun clearHistory(context: Context) {
        write(context) { delete("history", null, null) }
    }

    suspend fun exportBackupJson(context: Context): String = withContext(Dispatchers.IO) {
        database(context).transaction {
            // 每行已是完整 JSON，导出时直接拼接，避免为无限制历史再创建一份对象列表。
            val limit = checkNotNull(capacity())
            buildString {
                append("{\"capacity\":")
                append(limit)
                append(",\"items\":[")
                rawQuery("SELECT payload FROM history ORDER BY seq DESC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        if (cursor.position > 0) append(',')
                        append(cursor.getString(0))
                    }
                }
                append("]}")
            }
        }
    }

    suspend fun importBackupJson(context: Context, raw: String) = withContext(Dispatchers.IO) {
        val root = JSONObject(raw)
        val backup = if (root.has("items")) {
            jsonSerializer.decodeFromString<HistoryBackup>(raw)
        } else {
            // 旧版 DataStore 导出为 {key: {t: "string", v: "[...]"}}，清空后为 {}。
            val entry = if (root.length() == 0) null else root.getJSONObject(KEY_HISTORY.name)
            val items = if (entry == null) emptyList()
                else jsonSerializer.decodeFromString<List<LinkDispatchHistoryItem>>(entry.getString("v"))
            HistoryBackup(DEFAULT_CAPACITY, items)
        }
        require(backup.capacity in capacities)
        require(backup.capacity == UNLIMITED || backup.items.size <= backup.capacity)
        write(context) {
            delete("history", null, null)
            backup.items.asReversed().forEach { insert(it) }
            setCapacity(backup.capacity)
        }
    }
}
