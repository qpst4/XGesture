package com.slideindex.app.settings

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.slideindex.app.launcher.AppTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * Dock 最近应用缓存：保留最近 20 个可启动应用目标。
 *
 * 目标 = `(包名, userId)`：主实例是裸包名，分身是 `包名\u0002userId`（[AppTarget.encode]）。
 * 由 app 层的前台目标解析器解析出目标后调用 [recordTarget] 写入；这里不再自己从包名猜 user。
 */
object DockRecentAppsStore {
    const val PREFS_NAME = "dock_recent_apps"
    private const val KEY_PACKAGES_JSON = "packages_json"
    private const val MAX_CACHED_PACKAGES = 20

    private val lock = Any()
    @Volatile
    private var loaded = false

    private val _recentTargets = MutableStateFlow<List<AppTarget>>(emptyList())
    val recentTargets: StateFlow<List<AppTarget>> = _recentTargets.asStateFlow()

    @Volatile
    private var cachedImePackages: Set<String> = emptySet()
    @Volatile
    private var imeCacheAtMs: Long = 0L

    fun getImePackages(context: Context): Set<String> {
        val now = SystemClock.uptimeMillis()
        if (now - imeCacheAtMs < 5_000L && cachedImePackages.isNotEmpty()) {
            return cachedImePackages
        }
        val appContext = context.applicationContext
        val result = buildSet {
            runCatching {
                val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.enabledInputMethodList?.forEach { info ->
                    info.packageName?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            runCatching {
                val defaultIme = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                defaultIme?.substringBefore('/')?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        cachedImePackages = result
        imeCacheAtMs = now
        return result
    }

    fun ensureLoaded(context: Context): List<AppTarget> {
        if (!loaded) {
            synchronized(lock) {
                if (!loaded) {
                    val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _recentTargets.value = parseRecentTargets(sp.getString(KEY_PACKAGES_JSON, null))
                    loaded = true
                }
            }
        }
        return _recentTargets.value
    }

    /**
     * 写入一次已解析的前台目标（调用方负责确认 package/user）。
     *
     * 只收可启动应用或桌面：与旧实现相同的过滤，防止系统窗口 / 空包污染最近列表。
     */
    fun recordTarget(context: Context, target: AppTarget) {
        val pkg = target.packageName.trim()
        if (pkg.isEmpty()) return
        val appContext = context.applicationContext
        if (!isLaunchableOrHome(appContext, pkg)) return
        val normalized = AppTarget(pkg, target.cloneUserId.coerceAtLeast(0))
        synchronized(lock) {
            val current = if (loaded) _recentTargets.value else ensureLoaded(appContext)
            if (current.firstOrNull() == normalized) return
            val next = buildList(MAX_CACHED_PACKAGES) {
                add(normalized)
                for (existing in current) {
                    if (existing.packageName.isNotBlank() && existing != normalized && size < MAX_CACHED_PACKAGES) {
                        add(existing)
                    }
                }
            }
            _recentTargets.value = next
            loaded = true
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PACKAGES_JSON, encodeRecentTargets(next))
                .apply()
        }
    }

    /** 只移除指定目标（主实例与分身各自一条，不能按包名整组删）。 */
    fun removeTarget(context: Context, packageName: String, cloneUserId: Int) {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return
        val target = AppTarget(pkg, cloneUserId.coerceAtLeast(0))
        val appContext = context.applicationContext
        synchronized(lock) {
            val current = if (loaded) _recentTargets.value else ensureLoaded(appContext)
            if (target !in current) return
            val next = current.filterNot { it == target }
            _recentTargets.value = next
            loaded = true
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PACKAGES_JSON, encodeRecentTargets(next))
                .apply()
        }
    }

    private fun isLaunchableOrHome(context: Context, packageName: String): Boolean {
        val pm = context.packageManager
        if (pm.getLaunchIntentForPackage(packageName) != null) return true
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
        return runCatching { pm.resolveActivity(homeIntent, 0) != null }.getOrDefault(false)
    }

    /** 旧版 json 是裸包名数组，`AppTarget.parse` 会解析成 user 0，天然兼容。 */
    private fun parseRecentTargets(raw: String?): List<AppTarget> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val text = array.optString(i).trim()
                    if (text.isEmpty()) continue
                    val target = AppTarget.parse(text)
                    if (target.packageName.isNotEmpty() && target !in this && size < MAX_CACHED_PACKAGES) add(target)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRecentTargets(list: List<AppTarget>): String {
        val array = JSONArray()
        list.forEach { array.put(AppTarget.encode(it.packageName, it.cloneUserId)) }
        return array.toString()
    }
}
