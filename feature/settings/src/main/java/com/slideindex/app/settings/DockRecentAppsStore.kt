package com.slideindex.app.settings

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * Dock 最近应用包名缓存：由无障碍前台窗口事件驱动，保留最近 20 个可启动应用包名。
 */
object DockRecentAppsStore {
    const val PREFS_NAME = "dock_recent_apps"
    private const val KEY_PACKAGES_JSON = "packages_json"
    private const val MAX_CACHED_PACKAGES = 20

    private val lock = Any()
    @Volatile
    private var loaded = false

    private val _recentPackages = MutableStateFlow<List<String>>(emptyList())
    val recentPackages: StateFlow<List<String>> = _recentPackages.asStateFlow()

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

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

    fun ensureLoaded(context: Context): List<String> {
        if (!loaded) {
            synchronized(lock) {
                if (!loaded) {
                    val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _recentPackages.value = parseList(sp.getString(KEY_PACKAGES_JSON, null))
                    loaded = true
                }
            }
        }
        return _recentPackages.value
    }

    fun setForegroundOnly(packageName: String?) {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isNotEmpty()) {
            _foregroundPackage.value = pkg
        }
    }

    fun recordForeground(context: Context, packageName: String?) {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return
        val appContext = context.applicationContext
        _foregroundPackage.value = pkg
        if (pkg in getImePackages(appContext)) return
        if (!isLaunchableOrHome(appContext, pkg)) return
        synchronized(lock) {
            val current = if (loaded) _recentPackages.value else ensureLoaded(appContext)
            if (current.firstOrNull() == pkg) return
            val next = buildList(MAX_CACHED_PACKAGES) {
                add(pkg)
                for (existing in current) {
                    if (existing.isNotBlank() && existing != pkg && size < MAX_CACHED_PACKAGES) {
                        add(existing)
                    }
                }
            }
            _recentPackages.value = next
            loaded = true
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PACKAGES_JSON, encodeList(next))
                .apply()
        }
    }

    fun removePackage(context: Context, packageName: String) {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return
        val appContext = context.applicationContext
        synchronized(lock) {
            val current = if (loaded) _recentPackages.value else ensureLoaded(appContext)
            if (pkg !in current) return
            val next = current.filterNot { it == pkg }
            _recentPackages.value = next
            loaded = true
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PACKAGES_JSON, encodeList(next))
                .apply()
        }
    }

    private fun isLaunchableOrHome(context: Context, packageName: String): Boolean {
        val pm = context.packageManager
        if (pm.getLaunchIntentForPackage(packageName) != null) return true
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
        return runCatching { pm.resolveActivity(homeIntent, 0) != null }.getOrDefault(false)
    }

    private fun parseList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val pkg = array.optString(i).trim()
                    if (pkg.isNotEmpty() && pkg !in this && size < MAX_CACHED_PACKAGES) add(pkg)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeList(list: List<String>): String {
        val array = JSONArray()
        list.forEach { array.put(it) }
        return array.toString()
    }
}
