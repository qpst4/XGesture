package com.slideindex.app.clipboard

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * SQLite-backed clipboard history: keyset pagination, optional FTS5 search, indexed dedup.
 */
class ClipboardHistoryStore(
    context: Context,
    private val json: Json
) {
    private val openHelper = StoreOpenHelper(context.applicationContext, json)

    private val ftsEnabled: Boolean
        get() = openHelper.ftsEnabled

    /**
     * 条数。传 [filter] 就是「该筛选下的**完整**条数」—— 面板头部的条数靠它，
     * 与「已经加载了几页」无关（§0.16.4 待办 1）。
     *
     * [starredOnly] 是**另一条轴**（用户标记），与内容形态筛选是 AND 关系；
     * 默认 false 时不产生任何附加条件，与既有调用点的语义一致。
     */
    fun count(
        filter: ClipboardHistoryFilter = ClipboardHistoryFilter.All,
        starredOnly: Boolean = false,
        sourcePackage: String? = null,
    ): Int {
        val source = sourcePackage?.takeIf { it.isNotEmpty() }
        val sourceWhere = if (source == null) null else "$COL_SOURCE_PACKAGE = ?"
        val where = listOfNotNull(
            starredWhere(starredOnly),
            sourceWhere,
            filter.sqlWhere(),
            JSON_SIZE_GUARD,
        ).joinToString(" AND ")
        val db = readableDatabase
        val sql = if (where.isEmpty()) {
            "SELECT COUNT(*) FROM $TABLE"
        } else {
            "SELECT COUNT(*) FROM $TABLE WHERE $where"
        }
        val args = if (source == null) null else arrayOf(source)
        return db.rawQuery(sql, args).use { cursor ->
            if (!cursor.moveToFirst()) 0 else cursor.getInt(0)
        }
    }

    /**
     * 真正「最新」的一条：只看时间，不看置顶。
     *
     * 不能走 [queryPageBefore] 的列表排序（置顶优先），否则监听去重 / 截图保护 / 首屏预览
     * 都会把一条很久以前置顶的条目当成「刚复制的那条」。
     */
    fun queryLatest(): ClipboardEntry? {
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            JSON_SIZE_GUARD,
            null,
            null,
            null,
            "$COL_CREATED DESC",
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else decodeEntry(cursor)
        }
    }

    /** 按复制时间倒序取最近 [limit] 条（不看置顶），供占位符按时间下标引用。 */
    fun queryLatestEntries(limit: Int): List<ClipboardEntry> {
        val pageSize = limit.coerceAtLeast(1)
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            JSON_SIZE_GUARD,
            null,
            null,
            null,
            "$COL_CREATED DESC",
            pageSize.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    decodeEntry(cursor)?.let(::add)
                }
            }
        }
    }

    fun queryPageBefore(
        createdBeforeMs: Long?,
        limit: Int,
        filter: ClipboardHistoryFilter = ClipboardHistoryFilter.All,
        starredOnly: Boolean = false,
        sourcePackage: String? = null,
    ): List<ClipboardEntry> {
        val pageSize = limit.coerceAtLeast(1)
        // 列表按「置顶优先，再按时间倒序」。
        //
        // 游标仍只有 created_at 一个维度：置顶条目在第一页已经全部给出，翻页时把它们排除，
        // 否则一条很久以前置顶的条目会在每一页头部重复出现（keyset 条件匹配不到它已被消费过）。
        val cursorSelection = if (createdBeforeMs == null) {
            null
        } else {
            "$COL_CREATED < ? AND $COL_PINNED = 0"
        }
        // 「按来源筛选」走 `source_package` 列（老数据该列为空，v8 迁移会从 entry_json 回填）。
        // 它是唯一带用户输入的谓词，所以用占位符而不是字面量拼接。
        val source = sourcePackage?.takeIf { it.isNotEmpty() }
        val sourceSelection = if (source == null) null else "$COL_SOURCE_PACKAGE = ?"
        val filterSelection = filter.sqlWhere()
        // 游标条件与筛选条件是 AND：游标 / 来源带占位符，筛选条件是常量字面量，
        // 参数表必须按 selection 里 `?` 的出现顺序拼。
        // 收藏是独立的轴，与形态筛选（如果有）取交集。
        val selection = listOfNotNull(
            cursorSelection,
            sourceSelection,
            filterSelection,
            starredWhere(starredOnly),
            JSON_SIZE_GUARD,
        )
            .joinToString(" AND ")
            .takeIf { it.isNotEmpty() }
        val selectionArgs = buildList {
            createdBeforeMs?.let { add(it.toString()) }
            source?.let { add(it) }
        }.takeIf { it.isNotEmpty() }?.toTypedArray()
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            selection,
            selectionArgs,
            null,
            null,
            "$COL_PINNED DESC, $COL_CREATED DESC",
            pageSize.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    decodeEntry(cursor)?.let(::add)
                }
            }
        }
    }

    fun queryPage(offset: Int, limit: Int): List<ClipboardEntry> =
        queryPageBefore(createdBeforeMs = null, limit = limit + offset.coerceAtLeast(0))
            .drop(offset.coerceAtLeast(0))

    /**
     * 「按来源筛选」的来源列表（按最近一次出现倒序去重）。
     *
     * 老数据没有 `source_package` 列值 → v8 迁移已从 `entry_json` 回填；来源未知的行不参与。
     * 上限（默认 [MAX_SOURCE_FILTER_ITEMS]）防止来源过多把筛选行撑爆。
     */
    fun distinctSourcePackages(limit: Int = MAX_SOURCE_FILTER_ITEMS): List<String> {
        if (limit <= 0) return emptyList()
        val db = readableDatabase
        return db.rawQuery(
            "SELECT $COL_SOURCE_PACKAGE, MAX($COL_CREATED) AS latest FROM $TABLE" +
                " WHERE $COL_SOURCE_PACKAGE <> '' AND $JSON_SIZE_GUARD" +
                " GROUP BY $COL_SOURCE_PACKAGE ORDER BY latest DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
    }

    fun queryById(id: String): ClipboardEntry? {
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            "$COL_ID = ? AND $JSON_SIZE_GUARD",
            arrayOf(id),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else decodeEntry(cursor)
        }
    }

    fun queryByIds(ids: List<String>): List<ClipboardEntry> {
        if (ids.isEmpty()) return emptyList()
        val placeholders = ids.joinToString(",") { "?" }
        val db = readableDatabase
        val byId = db.query(
            TABLE,
            arrayOf(COL_ID, COL_JSON, COL_PINNED, COL_STARRED),
            "$COL_ID IN ($placeholders) AND $JSON_SIZE_GUARD",
            ids.toTypedArray(),
            null,
            null,
            null,
            null
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    decodeEntry(cursor)?.let { put(id, it) }
                }
            }
        }
        return ids.mapNotNull { byId[it] }
    }

    fun findLatestByFingerprint(fingerprint: String): ClipboardEntry? {
        if (fingerprint.isEmpty()) return null
        return queryWhere("$COL_FINGERPRINT = ?", arrayOf(fingerprint), 1).firstOrNull()
    }

    fun findLatestByContentKey(contentKey: String): ClipboardEntry? {
        if (contentKey.isEmpty()) return null
        return queryWhere("$COL_CONTENT_KEY = ?", arrayOf(contentKey), 1).firstOrNull()
    }

    fun queryByFingerprint(fingerprint: String): List<ClipboardEntry> {
        if (fingerprint.isEmpty()) return emptyList()
        return queryWhere("$COL_FINGERPRINT = ?", arrayOf(fingerprint))
    }

    fun queryByContentKey(contentKey: String): List<ClipboardEntry> {
        if (contentKey.isEmpty()) return emptyList()
        return queryWhere("$COL_CONTENT_KEY = ?", arrayOf(contentKey))
    }

    fun search(query: String, limit: Int = SEARCH_RESULT_LIMIT): List<ClipboardEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val safeLimit = limit.coerceAtLeast(1)
        if (ftsEnabled) {
            val ftsResults = runCatching { searchFts(trimmed, safeLimit) }.getOrDefault(emptyList())
            if (ftsResults.isNotEmpty()) return ftsResults
        }
        return searchLike(trimmed, safeLimit)
    }

    fun insert(entry: ClipboardEntry) {
        val safeEntry = ClipboardEntrySizeLimit.sanitize(entry, json) ?: return
        val db = writableDatabase
        db.transaction {
            insertWithOnConflict(TABLE, null, entryToValues(safeEntry), SQLiteDatabase.CONFLICT_REPLACE)
            if (ftsEnabled) syncFts(this, safeEntry)
        }
    }

    /**
     * 设置置顶。返回 false 表示没有这一条（id 已不存在）。
     *
     * 只更新 `pinned` 列、不改 `entry_json`：读路径统一用列值覆盖 JSON 里的 pinned，
     * 这样不必为翻一个布尔值重写可能接近 1MB 的整条 JSON（也避免把它推出体积上限）。
     */
    fun setPinned(id: String, pinned: Boolean): Boolean {
        if (id.isEmpty()) return false
        val values = ContentValues().apply {
            put(COL_PINNED, if (pinned) 1 else 0)
        }
        return writableDatabase.update(TABLE, values, "$COL_ID = ?", arrayOf(id)) > 0
    }

    /**
     * 设置收藏。返回 false 表示没有这一条（id 已不存在）。
     *
     * 与 [setPinned] 同一套约定：只改 `starred` 列、不重写 `entry_json`
     * （读路径统一用列值覆盖 JSON，见 [decodeEntry]）。
     */
    fun setStarred(id: String, starred: Boolean): Boolean {
        if (id.isEmpty()) return false
        val values = ContentValues().apply {
            put(COL_STARRED, if (starred) 1 else 0)
        }
        return writableDatabase.update(TABLE, values, "$COL_ID = ?", arrayOf(id)) > 0
    }

    /**
     * 批量设置收藏（一次事务内若干条 UPDATE）。返回受影响的行数。
     *
     * 多选工具条的「收藏 / 取消收藏」与旧 prefs 收藏的迁移都走这里：
     * 逐条调用 [setStarred] 会把 N 次写分散到 N 个事务里。
     */
    fun setStarred(ids: Collection<String>, starred: Boolean): Int {
        val distinct = ids.asSequence().filter { it.isNotEmpty() }.distinct().toList()
        if (distinct.isEmpty()) return 0
        val values = ContentValues().apply {
            put(COL_STARRED, if (starred) 1 else 0)
        }
        var updated = 0
        writableDatabase.transaction {
            distinct.chunked(SQLITE_MAX_VARIABLES).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                updated += update(TABLE, values, "$COL_ID IN ($placeholders)", chunk.toTypedArray())
            }
        }
        return updated
    }

    /** 读一条 meta 键值；没有该键返回 null。 */
    fun readMeta(key: String): String? {
        val db = readableDatabase
        return db.query(
            META_TABLE,
            arrayOf(META_COL_VALUE),
            "$META_COL_KEY = ?",
            arrayOf(key),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else cursor.getString(0)
        }
    }

    /** 写一条 meta 键值（幂等覆盖）。 */
    fun writeMeta(key: String, value: String) {
        val values = ContentValues().apply {
            put(META_COL_KEY, key)
            put(META_COL_VALUE, value)
        }
        writableDatabase.insertWithOnConflict(
            META_TABLE,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun delete(id: String) {
        val db = writableDatabase
        db.transaction {
            if (ftsEnabled) deleteFtsByEntryId(this, id)
            delete(TABLE, "$COL_ID = ?", arrayOf(id))
        }
    }

    fun deleteByFingerprint(fingerprint: String) {
        if (fingerprint.isEmpty()) return
        deleteWhere("$COL_FINGERPRINT = ?", arrayOf(fingerprint))
    }

    fun deleteByContentKey(contentKey: String) {
        if (contentKey.isEmpty()) return
        deleteWhere("$COL_CONTENT_KEY = ?", arrayOf(contentKey))
    }

    /**
     * 清理预览：命中条数与 `entry_json` 占用字节。
     *
     * 与 [deleteCleanup] 共用 [cleanupWhere]：面板显示的条数/字节必须与实际删除量一致。
     */
    fun previewCleanup(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): ClipboardCleanupPreview {
        val where = cleanupWhere(types, scope) ?: return ClipboardCleanupPreview(0, 0L)
        val sql = "SELECT COUNT(*), COALESCE(SUM(length(CAST($COL_JSON AS BLOB))), 0)" +
            " FROM $TABLE WHERE $where"
        return readableDatabase.rawQuery(sql, null).use { cursor ->
            if (!cursor.moveToFirst()) {
                ClipboardCleanupPreview(0, 0L)
            } else {
                ClipboardCleanupPreview(cursor.getInt(0), cursor.getLong(1))
            }
        }
    }

    /**
     * 按清理条件批量删除，返回被删除的条目（上层据此删除图片文件）。
     *
     * 与 [previewCleanup] 同一份 SQL 谓词，FTS 同步维护在 [deleteWhere] 里。
     */
    fun deleteCleanup(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): List<ClipboardEntry> {
        val where = cleanupWhere(types, scope) ?: return emptyList()
        val entries = queryWhere(where, emptyArray())
        if (entries.isEmpty()) return emptyList()
        deleteWhere(where, emptyArray())
        return entries
    }

    fun deleteAll() {
        val db = writableDatabase
        db.transaction {
            if (ftsEnabled) delete(FTS_TABLE, null, null)
            delete(TABLE, null, null)
        }
    }

    /** 备份用：取出全部条目（置顶优先，其余时间倒序；恢复不依赖顺序）。 */
    fun queryAll(): List<ClipboardEntry> {
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            JSON_SIZE_GUARD,
            null,
            null,
            null,
            "$COL_PINNED DESC, $COL_CREATED DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    decodeEntry(cursor)?.let(::add)
                }
            }
        }
    }

    /**
     * 恢复用：整表替换。
     *
     * 走数据库事务而不是覆盖 `.db` 文件——文件里还有 WAL/FTS 辅助表，直接拷文件在进程打开时
     * 会读到半截数据；这里按条目重建，FTS 也会一起同步。
     */
    fun replaceAll(entries: List<ClipboardEntry>) {
        val safeEntries = entries.mapNotNull { ClipboardEntrySizeLimit.sanitize(it, json) }
        val db = writableDatabase
        db.transaction {
            if (ftsEnabled) delete(FTS_TABLE, null, null)
            delete(TABLE, null, null)
            safeEntries.forEach { entry ->
                insertWithOnConflict(TABLE, null, entryToValues(entry), SQLiteDatabase.CONFLICT_REPLACE)
                if (ftsEnabled) syncFts(this, entry)
            }
        }
    }

    fun trimToMax(max: Int): List<ClipboardEntry> {
        if (max < 0) return emptyList()
        openHelper.purgeOversizedRows(writableDatabase)
        if (count() <= max) return emptyList()
        val db = readableDatabase
        val toRemove = db.rawQuery(
            """
                SELECT $COL_JSON FROM $TABLE
                WHERE $COL_ID IN (
                    SELECT $COL_ID FROM $TABLE
                    ORDER BY $COL_CREATED DESC
                    LIMIT -1 OFFSET ?
                )
                """.trimIndent(),
            arrayOf(max.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    decodeEntry(cursor.getString(0))?.let(::add)
                }
            }
        }
        if (toRemove.isEmpty()) return emptyList()
        val writeDb = writableDatabase
        writeDb.transaction {
            if (ftsEnabled) toRemove.forEach { deleteFtsByEntryId(this, it.id) }
            val ids = toRemove.map { it.id }.toTypedArray()
            val placeholders = ids.joinToString(",") { "?" }
            delete(TABLE, "$COL_ID IN ($placeholders)", ids)
        }
        return toRemove
    }

    fun migrateFromJsonIndex(jsonEntries: List<ClipboardEntry>) {
        if (jsonEntries.isEmpty()) return
        val safeEntries = jsonEntries.mapNotNull { ClipboardEntrySizeLimit.sanitize(it, json) }
        if (safeEntries.isEmpty()) return
        val db = writableDatabase
        db.transaction {
            safeEntries.forEach { entry ->
                insertWithOnConflict(TABLE, null, entryToValues(entry), SQLiteDatabase.CONFLICT_REPLACE)
                if (ftsEnabled) syncFts(this, entry)
            }
        }
    }

    private fun searchFts(query: String, limit: Int): List<ClipboardEntry> {
        val match = buildFtsMatchQuery(query) ?: return emptyList()
        val db = readableDatabase
        // 关联主表才能在搜索命中后按「置顶优先 + 时间倒序」取前 N 条（FTS 表自身没有这两列）。
        val ids = db.rawQuery(
            "SELECT $FTS_TABLE.$FTS_COL_ENTRY_ID FROM $FTS_TABLE" +
                " JOIN $TABLE ON $TABLE.$COL_ID = $FTS_TABLE.$FTS_COL_ENTRY_ID" +
                " WHERE $FTS_TABLE MATCH ?" +
                " ORDER BY $TABLE.$COL_PINNED DESC, $TABLE.$COL_CREATED DESC LIMIT ?",
            arrayOf(match, limit.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.getString(0))
                }
            }
        }
        return queryByIds(ids)
    }

    private fun searchLike(query: String, limit: Int): List<ClipboardEntry> {
        val pattern = "%${query.lowercase()}%"
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            "$COL_SEARCH LIKE ? AND $JSON_SIZE_GUARD",
            arrayOf(pattern),
            null,
            null,
            "$COL_PINNED DESC, $COL_CREATED DESC",
            limit.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    decodeEntry(cursor)?.let(::add)
                }
            }
        }
    }

    private fun deleteWhere(where: String, args: Array<String>) {
        val db = writableDatabase
        db.transaction {
            if (ftsEnabled) deleteFtsForWhere(this, where, args)
            delete(TABLE, where, args)
        }
    }

    private fun deleteFtsForWhere(db: SQLiteDatabase, where: String, args: Array<String>) {
        db.query(TABLE, arrayOf(COL_ID), where, args, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                deleteFtsByEntryId(db, cursor.getString(0))
            }
        }
    }

    private fun deleteFtsByEntryId(db: SQLiteDatabase, entryId: String) {
        db.delete(FTS_TABLE, "$FTS_COL_ENTRY_ID = ?", arrayOf(entryId))
    }

    private fun syncFts(db: SQLiteDatabase, entry: ClipboardEntry) {
        deleteFtsByEntryId(db, entry.id)
        val values = ContentValues().apply {
            put(FTS_COL_ENTRY_ID, entry.id)
            put(FTS_COL_SEARCH_TEXT, searchBlob(entry))
        }
        db.insert(FTS_TABLE, null, values)
    }

    private fun buildFtsMatchQuery(raw: String): String? {
        val tokens = raw.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" AND ") { token ->
            val escaped = token.replace("\"", "\"\"")
            "\"$escaped\"*"
        }
    }

    /**
     * 筛选 → SQL 谓词。**这是全部筛选语义的唯一实现**：面板头部的条数（[count]）与列表分页
     * （[queryPageBefore]）共用它，不会出现"数字和列表对不上"。
     *
     * 四类**互斥**地落在 `has_image` / `entry_type` 两个列上（口语化说明见 `ClipboardHistoryFilter`
     * 的文档表）：[ClipboardHistoryFilter.RichText] 特意排除了"整条就是链接"的 HTML（浏览器复制
     * 链接就是 HTML + 文本），否则同一条会同时出现在「链接」和「富文本」两处。
     */
    private fun ClipboardHistoryFilter.sqlWhere(): String? = when (this) {
        ClipboardHistoryFilter.All -> null
        ClipboardHistoryFilter.Image -> "$COL_HAS_IMAGE = 1"
        ClipboardHistoryFilter.File ->
            "$COL_HAS_IMAGE = 0 AND $COL_TYPE = '${ClipboardEntryType.URI.name}'"
        ClipboardHistoryFilter.RichText ->
            "$COL_HAS_IMAGE = 0 AND $COL_TYPE = '${ClipboardEntryType.HTML.name}'" +
                " AND NOT $LINK_PREDICATE"
        ClipboardHistoryFilter.Link ->
            "$COL_HAS_IMAGE = 0" +
                " AND $COL_TYPE IN ('${ClipboardEntryType.TEXT.name}', '${ClipboardEntryType.HTML.name}')" +
                " AND $LINK_PREDICATE"
    }

    /**
     * 收藏谓词（独立的轴，不属于内容形态）。
     *
     * 与 [sqlWhere] 分开是有意的：收藏是用户主动标记，前四类是内容形态推导，
     * 两条轴各自表达、用 AND 组合，谁也不去改谁的语义。
     */
    private fun starredWhere(starredOnly: Boolean): String? =
        if (starredOnly) "$COL_STARRED = 1" else null

    /**
     * 清理条件 → SQL 谓词（类型 × 范围内的交集）。
     *
     * 四类互斥且穷尽（见 [ClipboardCleanupType]），所选类型用 OR 拼起来，再与范围、体积护栏 AND。
     * 类型集合为空返回 null（调用方据此直接返回空结果，不生成永远为真的条件）。
     */
    private fun cleanupWhere(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): String? {
        if (types.isEmpty()) return null
        val typeClauses = types.map { it.sqlWhere() }
        val typeWhere = if (typeClauses.size == 1) {
            typeClauses.first()
        } else {
            typeClauses.joinToString(" OR ", prefix = "(", postfix = ")")
        }
        val scopeWhere = when (scope) {
            ClipboardCleanupScope.UNSTARRED -> "$COL_STARRED = 0"
            ClipboardCleanupScope.STARRED -> "$COL_STARRED = 1"
            ClipboardCleanupScope.ALL -> null
        }
        return listOfNotNull(typeWhere, scopeWhere, JSON_SIZE_GUARD).joinToString(" AND ")
    }

    private fun ClipboardCleanupType.sqlWhere(): String = when (this) {
        ClipboardCleanupType.IMAGE -> "$COL_HAS_IMAGE = 1"
        ClipboardCleanupType.FILE ->
            "$COL_HAS_IMAGE = 0 AND $COL_TYPE = '${ClipboardEntryType.URI.name}'"
        ClipboardCleanupType.LINK ->
            "$COL_HAS_IMAGE = 0" +
                " AND $COL_TYPE IN ('${ClipboardEntryType.TEXT.name}', '${ClipboardEntryType.HTML.name}')" +
                " AND $LINK_PREDICATE"
        ClipboardCleanupType.TEXT ->
            "$COL_HAS_IMAGE = 0" +
                " AND $COL_TYPE <> '${ClipboardEntryType.URI.name}'" +
                " AND NOT (" +
                "$COL_TYPE IN ('${ClipboardEntryType.TEXT.name}', '${ClipboardEntryType.HTML.name}')" +
                " AND $LINK_PREDICATE)"
    }

    /**
     * 按指纹 / content_key 等内部条件取条目。
     *
     * 这里**不用**置顶优先排序：调用方找的是「最近一条内容相同的记录」（监听去重、提升旧条目），
     * 置顶只影响列表展示，把一条很老的置顶条目当成 latest 会让去重和截图保护判错。
     */
    private fun queryWhere(where: String, args: Array<String>, limit: Int? = null): List<ClipboardEntry> {
        val db = readableDatabase
        return db.query(
            TABLE,
            arrayOf(COL_JSON, COL_PINNED, COL_STARRED),
            "($where) AND $JSON_SIZE_GUARD",
            args,
            null,
            null,
            "$COL_CREATED DESC",
            limit?.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    decodeEntry(cursor)?.let(::add)
                }
            }
        }
    }

    private fun entryToValues(entry: ClipboardEntry): ContentValues = ContentValues().apply {
        put(COL_ID, entry.id)
        put(COL_CREATED, entry.createdAtEpochMs)
        put(COL_SEARCH, searchBlob(entry))
        put(COL_CONTENT_KEY, ClipboardContentKey.forEntry(entry))
        put(COL_FINGERPRINT, ClipboardContentEquivalence.fingerprint(entry))
        put(COL_TYPE, entry.type.name)
        put(COL_PREVIEW, previewText(entry))
        put(COL_HAS_IMAGE, if (entry.hasImageContent()) 1 else 0)
        put(COL_PINNED, if (entry.pinned) 1 else 0)
        put(COL_STARRED, if (entry.starred) 1 else 0)
        // 冗余成列只为「按来源筛选」能在 SQL 里过滤（JSON 里的同名字段仍是真相来源）。
        put(COL_SOURCE_PACKAGE, entry.sourcePackage.orEmpty())
        put(COL_JSON, json.encodeToString(entry))
    }

    private fun previewText(entry: ClipboardEntry): String {
        val text = entry.text.trim().ifBlank { entry.uri ?: entry.intentUri.orEmpty() }
        return text.take(PREVIEW_MAX_LEN)
    }

    private fun searchBlob(entry: ClipboardEntry): String = buildString {
        append(entry.text)
        entry.uri?.let { append('\n').append(it) }
        entry.intentUri?.let { append('\n').append(it) }
    }.lowercase()

    private fun decodeEntry(raw: String): ClipboardEntry? = runCatching {
        json.decodeFromString<ClipboardEntry>(raw)
    }.getOrNull()

    /**
     * 查询结果统一从 `pinned` / `starred` 列取状态，而不是信 `entry_json`：
     * [setPinned] / [setStarred] 只改列（见方法注释），JSON 里可能仍是旧值。
     */
    private fun decodeEntry(cursor: Cursor): ClipboardEntry? {
        val raw = cursor.getString(cursor.getColumnIndexOrThrow(COL_JSON))
        val pinned = cursor.getInt(cursor.getColumnIndexOrThrow(COL_PINNED)) != 0
        val starred = cursor.getInt(cursor.getColumnIndexOrThrow(COL_STARRED)) != 0
        return decodeEntry(raw)?.copy(pinned = pinned, starred = starred)
    }

    private val readableDatabase: SQLiteDatabase
        get() = openHelper.readableDatabase

    private val writableDatabase: SQLiteDatabase
        get() = openHelper.writableDatabase

    private class StoreOpenHelper(
        context: Context,
        private val json: Json
    ) : SQLiteOpenHelper(
        context,
        DB_NAME,
        null,
        DB_VERSION
    ) {
        var ftsEnabled: Boolean = false
            private set

        override fun onConfigure(db: SQLiteDatabase) {
            db.setForeignKeyConstraintsEnabled(true)
            db.rawQuery("PRAGMA journal_mode=WAL", null).close()
        }

        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            ftsEnabled = readMetaFtsEnabled(db)
            // 兜底：旧版本可能已经写入过超大行，读表之前先把它们清掉。
            runCatching { purgeOversizedRows(db) }
        }

        override fun onCreate(db: SQLiteDatabase) {
            createTable(db)
            createIndexes(db)
            createPinnedIndex(db)
            createStarredIndex(db)
            createSourcePackageIndex(db)
            createMetaTable(db)
            val enabled = tryEnableFtsAndRebuild(db)
            writeMetaFtsEnabled(db, enabled)
            ftsEnabled = enabled
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // 先清坏行，再做任何会读 entry_json 的补列/建 FTS 迁移；
            // 否则老库里一条超大行会让升级本身也崩在 moveToNext()。
            runCatching { purgeOversizedRows(db) }
            if (oldVersion < 2) {
                migrateToV2(db)
            }
            if (oldVersion < 3) {
                migrateToV3(db)
            }
            if (oldVersion < 4) {
                migrateToV4(db)
            }
            if (oldVersion < 6) {
                migrateToV6(db)
            }
            if (oldVersion < 7) {
                migrateToV7(db)
            }
            if (oldVersion < 8) {
                migrateToV8(db)
            }
        }

        private fun createTable(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLE (
                    $COL_ID TEXT PRIMARY KEY NOT NULL,
                    $COL_CREATED INTEGER NOT NULL,
                    $COL_SEARCH TEXT NOT NULL,
                    $COL_CONTENT_KEY TEXT NOT NULL,
                    $COL_FINGERPRINT TEXT NOT NULL,
                    $COL_TYPE TEXT NOT NULL DEFAULT 'TEXT',
                    $COL_PREVIEW TEXT NOT NULL DEFAULT '',
                    $COL_HAS_IMAGE INTEGER NOT NULL DEFAULT 0,
                    $COL_PINNED INTEGER NOT NULL DEFAULT 0,
                    $COL_STARRED INTEGER NOT NULL DEFAULT 0,
                    $COL_SOURCE_PACKAGE TEXT NOT NULL DEFAULT '',
                    $COL_JSON TEXT NOT NULL
                )
                """.trimIndent()
            )
        }

        private fun createMetaTable(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $META_TABLE (
                    $META_COL_KEY TEXT PRIMARY KEY NOT NULL,
                    $META_COL_VALUE TEXT NOT NULL
                )
                """.trimIndent()
            )
        }

        private fun createFtsTable(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS $FTS_TABLE USING fts5(
                    $FTS_COL_ENTRY_ID UNINDEXED,
                    $FTS_COL_SEARCH_TEXT,
                    tokenize='unicode61'
                )
                """.trimIndent()
            )
        }

        private fun createIndexes(db: SQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_${TABLE}_created ON $TABLE($COL_CREATED DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_${TABLE}_search ON $TABLE($COL_SEARCH)")
            createDedupIndexes(db)
        }

        private fun createDedupIndexes(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_${TABLE}_fingerprint_created " +
                    "ON $TABLE($COL_FINGERPRINT, $COL_CREATED DESC)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_${TABLE}_content_key_created " +
                    "ON $TABLE($COL_CONTENT_KEY, $COL_CREATED DESC)"
            )
        }

        private fun migrateToV2(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_CONTENT_KEY TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_FINGERPRINT TEXT NOT NULL DEFAULT ''")
            createIndexes(db)
            backfillDedupColumns(db)
        }

        private fun migrateToV3(db: SQLiteDatabase) {
            db.execSQL("DROP INDEX IF EXISTS idx_${TABLE}_fingerprint")
            db.execSQL("DROP INDEX IF EXISTS idx_${TABLE}_content_key")
            createDedupIndexes(db)
        }

        private fun migrateToV4(db: SQLiteDatabase) {
            createMetaTable(db)
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_TYPE TEXT NOT NULL DEFAULT 'TEXT'")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_PREVIEW TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_HAS_IMAGE INTEGER NOT NULL DEFAULT 0")
            backfillLightweightColumns(db)
            val enabled = tryEnableFtsAndRebuild(db)
            writeMetaFtsEnabled(db, enabled)
            ftsEnabled = enabled
        }

        /**
         * v5 → v6：置顶列。
         *
         * 老条目没有这个字段，默认 0（不置顶）；`entry_json` 不动，读路径用列值覆盖
         * （见 [ClipboardHistoryStore.decodeEntry]）。
         */
        private fun migrateToV6(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_PINNED INTEGER NOT NULL DEFAULT 0")
            createPinnedIndex(db)
        }

        private fun createPinnedIndex(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_${TABLE}_pinned_created " +
                    "ON $TABLE($COL_PINNED DESC, $COL_CREATED DESC)"
            )
        }

        /**
         * v6 → v7：收藏（星标）列。
         *
         * 老条目没有这个字段，默认 0（未收藏）；`entry_json` 不动，读路径用列值覆盖
         * （见 [ClipboardHistoryStore.decodeEntry]）。旧版本存在 `SharedPreferences` 里的收藏
         * 由上层（`ClipboardHistoryRepository`）在首次打开时一次性合并进这一列。
         */
        private fun migrateToV7(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_STARRED INTEGER NOT NULL DEFAULT 0")
            createStarredIndex(db)
        }

        /** 「收藏」筛选与「只清未收藏」都按这一列走，所以建 (starred, created) 复合索引。 */
        private fun createStarredIndex(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_${TABLE}_starred_created " +
                    "ON $TABLE($COL_STARRED, $COL_CREATED DESC)"
            )
        }

        /**
         * v7 → v8：来源应用列。
         *
         * 只为「按来源筛选」能在 SQL 里过滤，条目的 `entry_json` 里本来就有 `sourcePackage`
         * （v8 之前写入的条目也带，所以这里逐行回填，回填失败的行保持空 = 来源未知）。
         */
        private fun migrateToV8(db: SQLiteDatabase) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_SOURCE_PACKAGE TEXT NOT NULL DEFAULT ''")
            createSourcePackageIndex(db)
            backfillSourcePackageColumn(db)
        }

        private fun createSourcePackageIndex(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_${TABLE}_source_created " +
                    "ON $TABLE($COL_SOURCE_PACKAGE, $COL_CREATED DESC)"
            )
        }

        private fun backfillSourcePackageColumn(db: SQLiteDatabase) {
            db.query(
                TABLE,
                arrayOf(COL_ID, COL_JSON),
                JSON_SIZE_GUARD,
                null,
                null,
                null,
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val entry = decodeEntryStatic(json, cursor.getString(1)) ?: continue
                    val source = entry.sourcePackage
                    if (source.isNullOrEmpty()) continue
                    val values = ContentValues().apply {
                        put(COL_SOURCE_PACKAGE, source)
                    }
                    db.update(TABLE, values, "$COL_ID = ?", arrayOf(id))
                }
            }
        }

        private fun tryEnableFtsAndRebuild(db: SQLiteDatabase): Boolean {
            if (!probeFts5(db)) return false
            return runCatching {
                createFtsTable(db)
                rebuildFts(db)
                true
            }.getOrDefault(false)
        }

        /**
         * 删除 `entry_json` 超过上限的行。只查 id + length，不读 JSON 本身。
         *
         * 公开给外层 [ClipboardHistoryStore.trimToMax] 复用：删旧条目前先把坏行清掉，
         * 后面的 `SELECT entry_json` 才不会踩到窗口上限。
         */
        fun purgeOversizedRows(db: SQLiteDatabase) {
            val ids = db.rawQuery(
                "SELECT $COL_ID FROM $TABLE WHERE length(CAST($COL_JSON AS BLOB)) > ?",
                arrayOf(ClipboardEntrySizeLimit.MAX_ENTRY_JSON_BYTES.toString())
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            if (ids.isEmpty()) return
            val hasFts = tableExists(db, FTS_TABLE)
            // onUpgrade 本身已经在 SQLiteOpenHelper 的事务里，不能再嵌套 beginTransaction。
            val ownsTransaction = !db.inTransaction()
            if (ownsTransaction) db.beginTransaction()
            try {
                if (hasFts) {
                    ids.forEach { entryId ->
                        db.delete(FTS_TABLE, "$FTS_COL_ENTRY_ID = ?", arrayOf(entryId))
                    }
                }
                ids.chunked(500).forEach { chunk ->
                    val placeholders = chunk.joinToString(",") { "?" }
                    db.delete(TABLE, "$COL_ID IN ($placeholders)", chunk.toTypedArray())
                }
                if (ownsTransaction) db.setTransactionSuccessful()
            } finally {
                if (ownsTransaction) db.endTransaction()
            }
        }

        private fun tableExists(db: SQLiteDatabase, table: String): Boolean =
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                arrayOf(table)
            ).use { it.moveToFirst() }

        private fun probeFts5(db: SQLiteDatabase): Boolean = runCatching {
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS $FTS_PROBE_TABLE USING fts5(x)")
            db.execSQL("DROP TABLE IF EXISTS $FTS_PROBE_TABLE")
            true
        }.getOrDefault(false)

        private fun writeMetaFtsEnabled(db: SQLiteDatabase, enabled: Boolean) {
            val values = ContentValues().apply {
                put(META_COL_KEY, META_KEY_FTS_ENABLED)
                put(META_COL_VALUE, if (enabled) META_VALUE_TRUE else META_VALUE_FALSE)
            }
            db.insertWithOnConflict(META_TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        private fun readMetaFtsEnabled(db: SQLiteDatabase): Boolean {
            if (!metaTableExists(db)) return false
            db.query(
                META_TABLE,
                arrayOf(META_COL_VALUE),
                "$META_COL_KEY = ?",
                arrayOf(META_KEY_FTS_ENABLED),
                null,
                null,
                null,
                "1"
            ).use { cursor ->
                if (!cursor.moveToFirst()) return false
                return cursor.getString(0) == META_VALUE_TRUE
            }
        }

        private fun metaTableExists(db: SQLiteDatabase): Boolean =
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                arrayOf(META_TABLE)
            ).use { it.moveToFirst() }

        private fun backfillDedupColumns(db: SQLiteDatabase) {
            db.query(
                TABLE,
                arrayOf(COL_ID, COL_JSON),
                JSON_SIZE_GUARD,
                null,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val entry = decodeEntryStatic(json, cursor.getString(1)) ?: continue
                    val values = ContentValues().apply {
                        put(COL_CONTENT_KEY, ClipboardContentKey.forEntry(entry))
                        put(COL_FINGERPRINT, ClipboardContentEquivalence.fingerprint(entry))
                    }
                    db.update(TABLE, values, "$COL_ID = ?", arrayOf(id))
                }
            }
        }

        private fun backfillLightweightColumns(db: SQLiteDatabase) {
            db.query(
                TABLE,
                arrayOf(COL_ID, COL_JSON),
                JSON_SIZE_GUARD,
                null,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val entry = decodeEntryStatic(json, cursor.getString(1)) ?: continue
                    val values = ContentValues().apply {
                        put(COL_TYPE, entry.type.name)
                        put(COL_PREVIEW, previewTextStatic(entry))
                        put(COL_HAS_IMAGE, if (entry.hasImageContent()) 1 else 0)
                    }
                    db.update(TABLE, values, "$COL_ID = ?", arrayOf(id))
                }
            }
        }

        private fun rebuildFts(db: SQLiteDatabase) {
            db.delete(FTS_TABLE, null, null)
            db.query(
                TABLE,
                arrayOf(COL_ID, COL_JSON),
                JSON_SIZE_GUARD,
                null,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val entry = decodeEntryStatic(json, cursor.getString(1)) ?: continue
                    val values = ContentValues().apply {
                        put(FTS_COL_ENTRY_ID, entry.id)
                        put(FTS_COL_SEARCH_TEXT, searchBlobStatic(entry))
                    }
                    db.insert(FTS_TABLE, null, values)
                }
            }
        }
    }

    companion object {
        private const val DB_NAME = "clipboard_history.db"
        private const val DB_VERSION = 8
        private const val TABLE = "clipboard_entries"
        private const val META_TABLE = "clipboard_meta"
        private const val FTS_TABLE = "clipboard_fts"
        private const val FTS_PROBE_TABLE = "_clipboard_fts5_probe"
        private const val COL_ID = "id"
        private const val COL_CREATED = "created_at_ms"
        private const val COL_SEARCH = "search_blob"
        private const val COL_CONTENT_KEY = "content_key"
        private const val COL_FINGERPRINT = "fingerprint"
        private const val COL_TYPE = "entry_type"
        private const val COL_PREVIEW = "preview_text"
        private const val COL_HAS_IMAGE = "has_image"
        private const val COL_PINNED = "pinned"
        private const val COL_STARRED = "starred"
        private const val COL_SOURCE_PACKAGE = "source_package"
        private const val COL_JSON = "entry_json"

        /** 「按来源筛选」来源列表的默认上限，防止来源过多把筛选行撑爆。 */
        const val MAX_SOURCE_FILTER_ITEMS = 24
        private const val JSON_SIZE_GUARD =
            "length(CAST($COL_JSON AS BLOB)) <= ${ClipboardEntrySizeLimit.MAX_ENTRY_JSON_BYTES}"
        private const val META_COL_KEY = "meta_key"
        private const val META_COL_VALUE = "meta_value"
        private const val META_KEY_FTS_ENABLED = "fts_enabled"
        private const val META_VALUE_TRUE = "1"
        private const val META_VALUE_FALSE = "0"
        private const val FTS_COL_ENTRY_ID = "entry_id"
        private const val FTS_COL_SEARCH_TEXT = "search_text"
        private const val PREVIEW_MAX_LEN = 500
        const val SEARCH_RESULT_LIMIT = 500

        /**
         * 旧版 `SharedPreferences` 收藏是否已并入 `starred` 列的标记（存在 `clipboard_meta`）。
         *
         * 迁移本身由上层做（core 不认识 SharedPreferences），这里只提供幂等标记的读写。
         */
        const val META_KEY_FAVORITES_MIGRATED = "favorites_migrated"

        /** SQLite 一条语句的绑定变量上限留足余量（历史条数上限远小于它，纯保险）。 */
        private const val SQLITE_MAX_VARIABLES = 900

        /**
         * "整条内容就是一条链接"。
         *
         * `search_blob` = 正文 + uri + intentUri（入库时拼好并 lower 过），而 TEXT / HTML 两类条目的
         * 正文**必然非空**（`ClipboardReader` 只在有文本时才产出这两类），所以 `LIKE 'http://%'`
         * 等价于"正文以它开头"。夹在长文中间的链接**不算**（理由见 `ClipboardHistoryFilter`）。
         */
        private const val LINK_PREDICATE =
            "($COL_SEARCH LIKE 'http://%' OR $COL_SEARCH LIKE 'https://%'" +
                " OR $COL_SEARCH LIKE 'www.%')"

        private fun decodeEntryStatic(json: Json, raw: String): ClipboardEntry? = runCatching {
            json.decodeFromString<ClipboardEntry>(raw)
        }.getOrNull()

        private fun previewTextStatic(entry: ClipboardEntry): String {
            val text = entry.text.trim().ifBlank { entry.uri ?: entry.intentUri.orEmpty() }
            return text.take(PREVIEW_MAX_LEN)
        }

        private fun searchBlobStatic(entry: ClipboardEntry): String = buildString {
            append(entry.text)
            entry.uri?.let { append('\n').append(it) }
            entry.intentUri?.let { append('\n').append(it) }
        }.lowercase()
    }
}
