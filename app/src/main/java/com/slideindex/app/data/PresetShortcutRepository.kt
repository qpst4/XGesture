package com.slideindex.app.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.slideindex.app.R
import com.slideindex.app.util.PinyinHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.InputStreamReader

data class PresetShortcutItem(
    val name: String,
    val packageName: String,
    val uploader: String,
    val introduction: String,
    val targetActionUrl: String,
    val evoScheme: String,
    val pinyinName: String = "",
    val initialName: String = "",
    val pinyinIntro: String = ""
)

data class PresetShortcutAppGroup(
    val packageName: String,
    val appLabel: String,
    val shortcuts: List<PresetShortcutItem>,
    val pinyinLabel: String = ""
)

object PresetShortcutRepository {
    private const val ASSET_PATH_ZH = "shortcuts/preset_shortcuts.json"
    private val SUPPORTED_I18N_LANGS = setOf("en", "ja", "ru", "es", "ar")
    private var cachedLocaleTag: String? = null
    private var cachedItems: List<PresetShortcutItem>? = null
    private var cachedGroups: List<PresetShortcutAppGroup>? = null

    private fun primaryLanguage(context: Context): String {
        val locales = context.resources.configuration.locales
        val primary = if (!locales.isEmpty) locales[0] else java.util.Locale.getDefault()
        return primary.language.lowercase(java.util.Locale.ROOT)
    }

    private fun currentLocaleKey(context: Context): String {
        val locales = context.resources.configuration.locales
        val primary = if (!locales.isEmpty) locales[0] else java.util.Locale.getDefault()
        return primary.toLanguageTag()
    }

    private fun loadTranslations(context: Context): Map<String, String> {
        val lang = primaryLanguage(context)
        if (lang == "zh") return emptyMap()
        val targetLang = if (lang in SUPPORTED_I18N_LANGS) lang else "en"
        val assetPath = "shortcuts/preset_shortcuts_i18n_$targetLang.json"
        val primaryMap = readTranslationMap(context, assetPath)
        if (targetLang == "en") return primaryMap
        // 若目标语种偶有缺条，统一用英文译文兜底，避免非中文界面回落到中文原文。
        val enFallback = readTranslationMap(context, "shortcuts/preset_shortcuts_i18n_en.json")
        if (enFallback.isEmpty()) return primaryMap
        return HashMap<String, String>(enFallback.size + primaryMap.size).apply {
            putAll(enFallback)
            putAll(primaryMap)
        }
    }

    private fun readTranslationMap(context: Context, assetPath: String): Map<String, String> =
        runCatching {
            val raw = context.applicationContext.assets.open(assetPath).use { stream ->
                InputStreamReader(stream, Charsets.UTF_8).readText()
            }
            val obj = org.json.JSONObject(raw)
            val result = HashMap<String, String>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val translated = obj.optString(key, "").trim()
                if (translated.isNotEmpty()) result[key] = translated
            }
            result
        }.getOrDefault(emptyMap())

    suspend fun loadItems(context: Context): List<PresetShortcutItem> = withContext(Dispatchers.IO) {
        val localeKey = currentLocaleKey(context)
        if (cachedLocaleTag == localeKey) {
            cachedItems?.let { return@withContext it }
        } else {
            cachedLocaleTag = localeKey
            cachedItems = null
            cachedGroups = null
        }
        val appContext = context.applicationContext
        val translations = loadTranslations(context)
        val list = mutableListOf<PresetShortcutItem>()
        val seenKeys = HashSet<String>()

        runCatching {
            val jsonString = appContext.assets.open(ASSET_PATH_ZH).use { stream ->
                InputStreamReader(stream, Charsets.UTF_8).readText()
            }
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val rawName = obj.optString("name", "").trim()
                var pkg = obj.optString("package", "").trim()
                val uploader = obj.optString("uploader", "").trim()
                val rawIntro = obj.optString("introduction", "").trim()
                val targetUrl = obj.optString("target_action_url", "").trim()
                val scheme = obj.optString("evo_scheme", "").trim()

                if (rawName.isEmpty() || targetUrl.isEmpty()) continue

                val name = translations[rawName] ?: rawName
                val intro = if (rawIntro.isNotEmpty()) translations[rawIntro] ?: rawIntro else ""

                if (pkg.isEmpty()) {
                    pkg = inferPackageName(targetUrl, scheme)
                }

                val dedupKey = "$pkg|$rawName|$targetUrl"
                if (!seenKeys.add(dedupKey)) {
                    continue
                }

                list.add(
                    PresetShortcutItem(
                        name = name,
                        packageName = pkg,
                        uploader = uploader,
                        introduction = intro,
                        targetActionUrl = targetUrl,
                        evoScheme = scheme,
                        pinyinName = PinyinHelper.sortKey(name),
                        initialName = PinyinHelper.initialKey(name),
                        pinyinIntro = PinyinHelper.sortKey(intro)
                    )
                )
            }
        }
        cachedItems = list
        list
    }

    suspend fun loadGroups(context: Context): List<PresetShortcutAppGroup> = withContext(Dispatchers.IO) {
        val localeKey = currentLocaleKey(context)
        if (cachedLocaleTag == localeKey) {
            cachedGroups?.let { return@withContext it }
        }
        val items = loadItems(context)
        val pm = context.applicationContext.packageManager
        buildGroups(items, pm, context).also { cachedGroups = it }
    }

    /**
     * 只返回当前设备已安装应用对应的预设分组（无法关联包名的条目视为可用）。
     * 刻意不做缓存：每次调用重新检查安装状态，避免应用装卸后列表过期。
     */
    suspend fun loadInstalledGroups(context: Context): List<PresetShortcutAppGroup> = withContext(Dispatchers.IO) {
        val items = loadItems(context)
        val pm = context.applicationContext.packageManager
        val installed = installedPackages(pm)
        buildGroups(items, pm, context) { pkg -> pkg.isBlank() || pkg in installed }
    }

    private fun buildGroups(
        items: List<PresetShortcutItem>,
        pm: PackageManager,
        context: Context,
        keep: (String) -> Boolean = { true }
    ): List<PresetShortcutAppGroup> {
        val grouped = LinkedHashMap<String, MutableList<PresetShortcutItem>>()
        for (item in items) {
            if (!keep(item.packageName)) continue
            grouped.getOrPut(item.packageName) { mutableListOf() }.add(item)
        }

        return grouped.map { (pkg, shortcutList) ->
            val appLabel = if (pkg.isNotBlank()) {
                runCatching {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: resolveFallbackLabel(context, pkg)
            } else {
                context.getString(R.string.preset_shortcut_category_other)
            }

            val pinyinLabel = PinyinHelper.sortKey(appLabel)
            PresetShortcutAppGroup(
                packageName = pkg,
                appLabel = appLabel,
                shortcuts = shortcutList.sortedBy { it.pinyinName },
                pinyinLabel = pinyinLabel
            )
        }.sortedBy { it.pinyinLabel }
    }

    private fun installedPackages(pm: PackageManager): Set<String> = runCatching {
        val applications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }
        applications.mapTo(HashSet()) { it.packageName }
    }.getOrDefault(emptySet())

    fun filterGroups(
        groups: List<PresetShortcutAppGroup>,
        query: String
    ): List<PresetShortcutAppGroup> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return groups

        return groups.mapNotNull { group ->
            val appLabelMatches = group.appLabel.lowercase().contains(q) ||
                group.packageName.lowercase().contains(q) ||
                group.pinyinLabel.contains(q) ||
                PinyinHelper.initialKey(group.appLabel).contains(q)

            val filteredShortcuts = group.shortcuts.filter { item ->
                appLabelMatches ||
                    item.name.lowercase().contains(q) ||
                    item.introduction.lowercase().contains(q) ||
                    item.pinyinName.contains(q) ||
                    item.initialName.contains(q) ||
                    item.pinyinIntro.contains(q) ||
                    item.targetActionUrl.lowercase().contains(q)
            }

            if (filteredShortcuts.isEmpty()) null
            else group.copy(shortcuts = filteredShortcuts)
        }
    }

    private fun inferPackageName(targetActionUrl: String, evoScheme: String): String {
        val lowerUrl = targetActionUrl.lowercase()
        return when {
            lowerUrl.startsWith("tbopen://") || lowerUrl.contains("taobao.com") -> "com.taobao.taobao"
            lowerUrl.startsWith("alipays://") || lowerUrl.startsWith("alipayqr://") || lowerUrl.contains("alipay") -> "com.eg.android.AlipayGphone"
            lowerUrl.startsWith("weixin://") || lowerUrl.startsWith("wechat://") || lowerUrl.contains("tencent.mm") -> "com.tencent.mm"
            lowerUrl.startsWith("mqq://") || lowerUrl.startsWith("mqqapi://") || lowerUrl.contains("tencent.mobileqq") -> "com.tencent.mobileqq"
            lowerUrl.startsWith("bilibili://") -> "tv.danmaku.bili"
            lowerUrl.startsWith("imeituan://") -> "com.sankuai.meituan"
            lowerUrl.startsWith("pinduoduo://") -> "com.xunmeng.pinduoduo"
            lowerUrl.startsWith("openapp.jdmobile://") -> "com.jingdong.app.mall"
            lowerUrl.startsWith("snssdk1128://") -> "com.ss.android.ugc.aweme"
            lowerUrl.startsWith("coolmarket://") -> "com.coolapk.market"
            lowerUrl.startsWith("orpheus://") -> "com.netease.cloudmusic"
            lowerUrl.startsWith("qqmusic://") -> "com.tencent.qqmusic"
            lowerUrl.startsWith("upwallet://") -> "com.unionpay"
            lowerUrl.contains("component=") -> {
                val comp = lowerUrl.substringAfter("component=").substringBefore(';').substringBefore('"').substringBefore('&')
                comp.substringBefore('/')
            }
            lowerUrl.contains("package=") -> {
                lowerUrl.substringAfter("package=").substringBefore(';').substringBefore('"').substringBefore('&')
            }
            else -> ""
        }
    }

    private fun resolveFallbackLabel(context: Context, packageName: String): String {
        return when {
            packageName.contains("AlipayGphone", ignoreCase = true) -> context.getString(R.string.preset_app_alipay)
            packageName.contains("coolapk", ignoreCase = true) -> context.getString(R.string.preset_app_coolapk)
            packageName.contains("tencent.mm", ignoreCase = true) -> context.getString(R.string.preset_app_wechat)
            packageName.contains("sankuai.meituan", ignoreCase = true) -> context.getString(R.string.preset_app_meituan)
            packageName.contains("taobao", ignoreCase = true) -> context.getString(R.string.preset_app_taobao)
            packageName.contains("bili", ignoreCase = true) -> context.getString(R.string.preset_app_bilibili)
            packageName.contains("mobileqq", ignoreCase = true) -> "QQ"
            packageName.contains("qqmusic", ignoreCase = true) -> context.getString(R.string.preset_app_qq_music)
            packageName.contains("netease.cloudmusic", ignoreCase = true) -> context.getString(R.string.preset_app_netease_music)
            packageName.contains("unionpay", ignoreCase = true) -> context.getString(R.string.preset_app_unionpay)
            packageName.contains("android.settings", ignoreCase = true) -> context.getString(R.string.preset_app_system_settings)
            packageName.contains("miui.securitycenter", ignoreCase = true) -> context.getString(R.string.preset_app_miui_security)
            packageName.contains("pinduoduo", ignoreCase = true) -> context.getString(R.string.preset_app_pinduoduo)
            packageName.contains("jd", ignoreCase = true) -> context.getString(R.string.preset_app_jd)
            packageName.contains("aweme", ignoreCase = true) -> context.getString(R.string.preset_app_douyin)
            else -> packageName.substringAfterLast('.')
        }
    }
}
