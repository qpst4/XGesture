package com.slideindex.app.todo

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 在线节假日与调休数据缓存（来源：NateScarlet/holiday-cn）。
 *
 * 农历、节气与传统节日仍由 `lunar-java` 离线计算；
 * 本缓存只覆盖法定放假（「休」）与调休补班（「班」）标记。
 * 某年份未拉取到时自动回退到 `lunar-java` 内置数据。
 */
object TodoHolidayStore {
    private const val DIR_NAME = "todo_holidays"
    private const val FILE_NAME = "holidays.json"
    private const val STALE_MS = 30L * 24 * 60 * 60 * 1000L
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000

    private val mutex = Mutex()
    private val daysMap = ConcurrentHashMap<String, Boolean>() // date("YYYY-MM-DD") -> isOffDay
    @Volatile private var coveredYears: Set<Int> = emptySet()
    @Volatile private var updatedAtMs: Long = 0L
    @Volatile private var loaded: Boolean = false

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    data class Status(
        val years: List<Int>,
        val updatedAtMs: Long,
    )

    sealed interface RefreshResult {
        data class Updated(val years: List<Int>, val updatedAtMs: Long) : RefreshResult
        data object Failed : RefreshResult
    }

    private fun cacheFile(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        return File(dir, FILE_NAME)
    }

    @Synchronized
    fun loadIfNeeded(context: Context) {
        if (loaded) return
        loaded = true
        val file = cacheFile(context)
        if (!file.isFile) return
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val yearsJson = root.optJSONArray("years") ?: JSONArray()
            val years = buildSet {
                for (i in 0 until yearsJson.length()) {
                    add(yearsJson.optInt(i))
                }
            }.filter { it in 2000..2100 }.toSet()
            val daysJson = root.optJSONObject("days") ?: JSONObject()
            val parsedDays = mutableMapOf<String, Boolean>()
            val keys = daysJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                parsedDays[key] = daysJson.optBoolean(key)
            }
            val updatedAt = root.optLong("updatedAtMs", 0L)
            daysMap.clear()
            daysMap.putAll(parsedDays)
            coveredYears = years
            updatedAtMs = updatedAt
            if (years.isNotEmpty()) {
                _revision.value += 1
            }
        }
    }

    fun statusSnapshot(context: Context): Status {
        loadIfNeeded(context)
        return Status(
            years = coveredYears.sorted(),
            updatedAtMs = updatedAtMs,
        )
    }

    fun isStale(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        loadIfNeeded(context)
        val currentYear = LocalDate.now().year
        return coveredYears.isEmpty() ||
            currentYear !in coveredYears ||
            updatedAtMs <= 0L ||
            (nowMs - updatedAtMs) > STALE_MS
    }

    /**
     * 若缓存已覆盖 [date.year]，返回 `false`（休）、`true`（班）或 `null`（普通日）；
     * 若缓存未覆盖该年份，返回 `null`，调用方通过 [isYearCovered] 决定是否回退 `lunar-java`。
     */
    fun isYearCovered(year: Int): Boolean = year in coveredYears

    fun isWorkOverride(date: LocalDate): Boolean? {
        if (date.year !in coveredYears) return null
        val key = date.toString() // ISO-8601: YYYY-MM-DD
        val isOffDay = daysMap[key] ?: return null
        return !isOffDay
    }

    suspend fun refresh(context: Context, force: Boolean = false): RefreshResult =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val appContext = context.applicationContext
                loadIfNeeded(appContext)
                if (!force && !isStale(appContext)) {
                    return@withLock RefreshResult.Updated(coveredYears.sorted(), updatedAtMs)
                }
                val currentYear = LocalDate.now().year
                val targetYears = listOf(currentYear, currentYear + 1)
                val nextDays = HashMap(daysMap)
                val nextYears = HashSet(coveredYears)
                var fetchedAny = false

                for (year in targetYears) {
                    val fetched = fetchYear(year) ?: continue
                    // 先清除该年份旧条目，再写入最新条目，避免国务院调整后残留过期标记。
                    val prefix = "$year-"
                    nextDays.keys.removeAll { it.startsWith(prefix) }
                    nextDays.putAll(fetched)
                    nextYears.add(year)
                    fetchedAny = true
                }

                if (!fetchedAny) {
                    return@withLock RefreshResult.Failed
                }

                val nowMs = System.currentTimeMillis()
                val sortedYears = nextYears.sorted()
                val saved = runCatching {
                    val file = cacheFile(appContext)
                    file.parentFile?.mkdirs()
                    val daysJson = JSONObject()
                    nextDays.forEach { (date, isOffDay) -> daysJson.put(date, isOffDay) }
                    val root = JSONObject()
                        .put("years", JSONArray(sortedYears))
                        .put("updatedAtMs", nowMs)
                        .put("days", daysJson)
                    val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                    tmp.writeText(root.toString(), Charsets.UTF_8)
                    if (file.exists()) file.delete()
                    check(tmp.renameTo(file)) { "rename failed" }
                }.isSuccess

                if (!saved) {
                    return@withLock RefreshResult.Failed
                }

                daysMap.clear()
                daysMap.putAll(nextDays)
                coveredYears = nextYears
                updatedAtMs = nowMs
                _revision.value += 1
                RefreshResult.Updated(sortedYears, nowMs)
            }
        }

    private fun fetchYear(year: Int): Map<String, Boolean>? {
        val urls = listOf(
            "https://raw.githubusercontent.com/NateScarlet/holiday-cn/master/$year.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/NateScarlet/holiday-cn/master/$year.json",
        )
        for (url in urls) {
            val parsed = runCatching { downloadAndParse(url) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun downloadAndParse(urlString: String): Map<String, Boolean>? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "XGesture")
        }
        return try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val days = root.optJSONArray("days") ?: return null
            val result = mutableMapOf<String, Boolean>()
            for (i in 0 until days.length()) {
                val item = days.optJSONObject(i) ?: continue
                val date = item.optString("date").trim()
                if (date.length != 10 || !item.has("isOffDay")) continue
                result[date] = item.optBoolean("isOffDay")
            }
            result
        } finally {
            conn.disconnect()
        }
    }
}
