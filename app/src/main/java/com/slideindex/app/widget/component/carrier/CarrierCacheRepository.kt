package com.slideindex.app.widget.component.carrier

import android.content.Context
import com.slideindex.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 运营商话费流量缓存仓库与统一刷新调度器。
 *
 * 磁盘目录：`filesDir/carrier/usage_v2_<accountId>.json`（已在 `SettingsStorageAudit` 登记为 `NEVER`）。
 */
object CarrierCacheRepository {
    private const val DIR_NAME = "carrier"
    private const val THROTTLE_MS = 10_000L
    private val memoryCache = ConcurrentHashMap<String, CarrierUsageSnapshot>()
    private val lastFetchMs = ConcurrentHashMap<String, Long>()

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    private fun cacheFile(context: Context, accountId: String): File {
        val safeId = accountId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(cacheDir(context), "usage_v2_$safeId.json")
    }

    fun readCache(context: Context, accountId: String): CarrierUsageSnapshot? {
        memoryCache[accountId]?.let { return it }
        val file = cacheFile(context, accountId)
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            CarrierUsageSnapshot.fromJson(obj).also { memoryCache[accountId] = it }
        }.getOrNull()
    }

    fun writeCache(context: Context, accountId: String, snapshot: CarrierUsageSnapshot) {
        memoryCache[accountId] = snapshot
        runCatching {
            val file = cacheFile(context, accountId)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(snapshot.toJson().toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(snapshot.toJson().toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun removeCache(context: Context, accountId: String) {
        memoryCache.remove(accountId)
        runCatching { cacheFile(context, accountId).delete() }
    }

    suspend fun refresh(
        context: Context,
        account: CarrierAccount,
        bypassThrottle: Boolean = false,
    ): CarrierRefreshResult =
        withContext(Dispatchers.IO) {
            val cached = readCache(context, account.id)
            val now = System.currentTimeMillis()
            val last = lastFetchMs[account.id] ?: 0L
            if (!bypassThrottle && now - last < THROTTLE_MS) {
                val throttledMessage = context.getString(R.string.carrier_error_too_frequent)
                return@withContext if (cached != null) {
                    CarrierRefreshResult.CachedFallback(cached, CarrierError.SERVER_BUSY, throttledMessage)
                } else {
                    CarrierRefreshResult.Failure(CarrierError.SERVER_BUSY, throttledMessage)
                }
            }
            lastFetchMs[account.id] = now
            val result = when (account.type) {
                CarrierType.UNICOM -> UnicomClient.fetch(context, account)
                CarrierType.TELECOM -> TelecomClient.fetch(context, account)
                CarrierType.MOBILE -> MobileClient.fetch(context, account, cached)
            }
            when (result) {
                is CarrierRefreshResult.Success -> {
                    writeCache(context, account.id, result.snapshot)
                    result.updatedAccount?.let { updated ->
                        CarrierCredentialStore.upsertAccount(context, updated)
                    }
                    result
                }
                is CarrierRefreshResult.AuthExpired -> result
                is CarrierRefreshResult.Failure -> {
                    if (cached != null) {
                        CarrierRefreshResult.CachedFallback(cached, result.error, result.message)
                    } else {
                        result
                    }
                }
                is CarrierRefreshResult.CachedFallback -> result
            }
        }
}
