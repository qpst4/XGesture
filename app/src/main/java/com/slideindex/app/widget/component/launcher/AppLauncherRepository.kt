package com.slideindex.app.widget.component.launcher

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.slideindex.app.R
import com.slideindex.app.activity.ActivityShortcut
import com.slideindex.app.activity.ActivityShortcutLauncher
import com.slideindex.app.activity.ManagedShortcutIconResolver
import com.slideindex.app.data.AppInfo
import com.slideindex.app.di.AppGraphEntryPoint
import com.slideindex.app.freezer.FreezerOperations
import com.slideindex.app.launcher.AppTarget
import com.slideindex.app.overlay.CloneAppsIndex
import com.slideindex.app.overlay.TaskSwitcherMenuItem
import com.slideindex.app.overlay.searchpanel.SearchPanelAppShare
import com.slideindex.app.settings.PrivilegeMode
import com.slideindex.app.settings.shouldLaunchFullscreen
import com.slideindex.app.shortcuts.DynamicShortcutsManager
import com.slideindex.app.ui.ShortcutTestMode
import com.slideindex.app.ui.picker.ActionPickerShortcutMode
import com.slideindex.app.ui.picker.loadActionPickerDynamicPinnedShortcuts
import com.slideindex.app.ui.picker.loadActionPickerShortcutService
import com.slideindex.app.util.AppShortcutLoader
import com.slideindex.app.util.CloneAppLauncher
import com.slideindex.app.util.FreeWindowLauncher
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.PinyinHelper
import com.slideindex.app.util.ShortcutLaunchDispatcher
import com.slideindex.app.util.ShortcutUtils
import dagger.hilt.android.EntryPointAccessors
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 应用启动器数据仓库与动作执行器。
 *
 * 复用 `AppRepository.getCachedApps()` + 进程级拼音/图标/快捷方式缓存，
 * 确保呼出启动器首帧 0ms 直出，后台静默刷新冻结态、系统统计与快捷方式。
 */
object AppLauncherRepository {

    private const val TAG = "AppLauncherRepository"
    private const val USAGE_LOOKBACK_MS = 3L * 24 * 60 * 60 * 1000
    private const val USAGE_CACHE_TTL_MS = 60_000L

    private val pinyinFirstCache = ConcurrentHashMap<String, String>()
    private val pinyinFullCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedFrozenKeys: Set<String> = emptySet()

    /**
     * 上一次 [loadApps] 补出来的分身条目（只含 cloneUserId > 0）。
     *
     * peekApps 在主线程同步拼首帧，不能在这里现查 CloneAppsIndex（会打 Binder / shell）。
     * 直接用最近一次 loadApps 的结果，并按当前主列表过滤，避免展示已卸载的残留。
     */
    @Volatile
    private var cachedCloneExtras: List<AppInfo> = emptyList()

    @Volatile
    private var cachedSystemUsage: Map<String, Pair<Int, Long>> = emptyMap()

    @Volatile
    private var lastUsageQueryAt: Long = 0L

    @Volatile
    private var cachedQuickShortcuts: List<LauncherShortcutEntry> = emptyList()

    @Volatile
    private var cachedSystemShortcutGroups: List<LauncherSystemShortcutGroup> = emptyList()

    private fun dependencies(context: Context) = runCatching {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            AppGraphEntryPoint::class.java,
        ).dependencies()
    }.getOrNull()

    private fun cachedInitialKey(label: String): String =
        pinyinFirstCache.getOrPut(label) { PinyinHelper.initialKey(label) }

    private fun cachedSortKey(label: String, precomputed: String? = null): String =
        pinyinFullCache.getOrPut(label) {
            if (!precomputed.isNullOrEmpty()) precomputed else PinyinHelper.sortKey(label)
        }

    /**
     * 首帧同步直出：直接从 `AppRepository.getCachedApps()` 与进程缓存组装应用列表，
     * 0 次 Binder IPC、0 次事件扫描。
     */
    fun peekApps(
        context: Context,
        config: AppLauncherPrefs.Config,
    ): List<LauncherAppEntry> {
        val deps = dependencies(context) ?: return emptyList()
        val cachedRaw = deps.appRepository.getCachedApps()
        if (cachedRaw.isEmpty()) return emptyList()
        return buildAppEntries(
            context = context,
            rawApps = mergeCachedClones(cachedRaw),
            config = config,
            frozenKeys = cachedFrozenKeys,
            systemUsage = cachedSystemUsage,
            deps = deps,
        )
    }

    /** 把上一次 loadApps 的克隆条目并回当前主列表；主列表里已经没有的包不保留。 */
    private fun mergeCachedClones(base: List<AppInfo>): List<AppInfo> {
        val clones = cachedCloneExtras
        if (clones.isEmpty()) return base
        val packages = base.mapTo(HashSet()) { it.packageName }
        val alive = clones.filter { it.packageName in packages }
        return if (alive.isEmpty()) base else base + alive
    }

    fun peekQuickShortcuts(): List<LauncherShortcutEntry> = cachedQuickShortcuts

    fun peekSystemShortcuts(): List<LauncherSystemShortcutGroup> = cachedSystemShortcutGroups

    suspend fun loadApps(
        context: Context,
        config: AppLauncherPrefs.Config,
    ): List<LauncherAppEntry> = withContext(Dispatchers.IO) {
        val deps = dependencies(context) ?: return@withContext emptyList()
        val baseApps = runCatching { deps.appRepository.loadApps(force = false) }
            .getOrElse { emptyList() }
        // 主实例列表只有当前 user；分身只在 CloneAppsIndex.enrich 里补出来（与挑应用页、
        // 搜索、快捷启动器同一个来源）。这一步必须在 IO 线程，peekApps 只读它的缓存结果。
        val rawApps = runCatching { CloneAppsIndex.enrich(baseApps) }.getOrElse { baseApps }
        cachedCloneExtras = rawApps.filter { it.cloneUserId > 0 }
        val pm = context.packageManager

        val frozenKeys = HashSet<String>()
        rawApps.forEach { app ->
            val key = AppTarget.encode(app.packageName, app.cloneUserId)
            val frozen = runCatching {
                if (app.cloneUserId > 0) {
                    // enrich 已经按目标 user 查过 enabled，不再重复一次跨 user IPC。
                    app.isFrozen
                } else {
                    !pm.getApplicationInfo(app.packageName, 0).enabled
                }
            }.getOrDefault(app.isFrozen)
            if (frozen) frozenKeys.add(key)
        }
        cachedFrozenKeys = frozenKeys

        val systemUsage = querySystemUsageCached(context)
        buildAppEntries(
            context = context,
            rawApps = rawApps,
            config = config,
            frozenKeys = frozenKeys,
            systemUsage = systemUsage,
            deps = deps,
        )
    }

    private fun buildAppEntries(
        context: Context,
        rawApps: List<AppInfo>,
        config: AppLauncherPrefs.Config,
        frozenKeys: Set<String>,
        systemUsage: Map<String, Pair<Int, Long>>,
        deps: com.slideindex.app.di.AppDependencies,
    ): List<LauncherAppEntry> {
        val localStats = AppLauncherPrefs.readAllStats(context)
        val favoriteSet = if (config.favoriteAppsEnabled) {
            config.favoriteApps.withIndex().associate { it.value to it.index }
        } else {
            emptyMap()
        }

        val entries = rawApps.map { app ->
            val key = AppTarget.encode(app.packageName, app.cloneUserId)
            val frozen = key in frozenKeys || app.isFrozen
            val local = localStats[key]
            // UsageStats 只有包名维度，分不出 user；分身不能吃主实例的系统统计。
            val sys = if (app.cloneUserId > 0) null else systemUsage[app.packageName]
            val clickCount = maxOf(local?.first ?: 0, sys?.first ?: 0)
            val lastTime = maxOf(local?.second ?: 0L, sys?.second ?: 0L)
            LauncherAppEntry(
                key = key,
                packageName = app.packageName,
                cloneUserId = app.cloneUserId,
                name = app.label,
                letter = app.letter,
                pinyinFirst = cachedInitialKey(app.label),
                pinyinFull = cachedSortKey(app.label, app.pinyinKey),
                isSystem = app.isSystem,
                isFrozen = frozen,
                icon = null,
                clickCount = clickCount,
                lastLaunchTime = lastTime,
                // 收藏键就是目标键（主实例 = 裸包名，分身 = 包名\u0002userId）。
                // 不能再回退到 packageName：那会把收藏主实例的同名分身也标成收藏。
                isFavorite = key in favoriteSet,
            )
        }

        return entries.sortedWith { a, b ->
            val aFavIdx = favoriteSet[a.key] ?: Int.MAX_VALUE
            val bFavIdx = favoriteSet[b.key] ?: Int.MAX_VALUE
            when {
                aFavIdx != bFavIdx -> aFavIdx.compareTo(bFavIdx)
                a.letter != b.letter -> {
                    if (a.letter == '#') 1
                    else if (b.letter == '#') -1
                    else a.letter.compareTo(b.letter)
                }
                else -> a.pinyinFull.compareTo(b.pinyinFull)
            }
        }
    }

    /**
     * 通过系统 [UsageStatsManager] 查询最近 3 天内各应用的打开次数与最后使用时间（带 60s 内存缓存）。
     */
    private fun querySystemUsageCached(context: Context): Map<String, Pair<Int, Long>> {
        val now = System.currentTimeMillis()
        if (now - lastUsageQueryAt < USAGE_CACHE_TTL_MS && cachedSystemUsage.isNotEmpty()) {
            return cachedSystemUsage
        }
        if (!PermissionHelper.hasUsageAccess(context)) return emptyMap()
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val start = now - USAGE_LOOKBACK_MS
        val counts = HashMap<String, Int>()
        val times = HashMap<String, Long>()

        @Suppress("DEPRECATION")
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }

        runCatching {
            val events = manager.queryEvents(start, now)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == foregroundType) {
                    val pkg = event.packageName ?: continue
                    if (pkg == context.packageName) continue
                    counts[pkg] = (counts[pkg] ?: 0) + 1
                    val prev = times[pkg] ?: 0L
                    if (event.timeStamp > prev) {
                        times[pkg] = event.timeStamp
                    }
                }
            }
            val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, now)
            stats?.forEach { stat ->
                val pkg = stat.packageName ?: return@forEach
                if (pkg == context.packageName || stat.lastTimeUsed <= 0L) return@forEach
                val prev = times[pkg] ?: 0L
                if (stat.lastTimeUsed > prev) {
                    times[pkg] = stat.lastTimeUsed
                }
            }
        }

        val allKeys = counts.keys + times.keys
        val result = allKeys.associateWith { pkg -> (counts[pkg] ?: 0) to (times[pkg] ?: 0L) }
        cachedSystemUsage = result
        lastUsageQueryAt = now
        return result
    }

    /**
     * 闪电 Tab：加载「应用内直达」列表（[AppSettings.activityShortcuts]）。
     */
    suspend fun loadQuickShortcuts(context: Context): List<LauncherShortcutEntry> =
        withContext(Dispatchers.IO) {
            val deps = dependencies(context) ?: return@withContext emptyList()
            val shortcuts = deps.settingsRepository.readSnapshot().activityShortcuts
            val pm = context.packageManager
            val result = shortcuts.mapIndexed { idx, sc ->
                val label = sc.label.ifBlank { context.getString(R.string.app_launcher_unnamed_shortcut) }
                val groupName = if (sc.packageName.isNotBlank()) {
                    runCatching {
                        val ai = pm.getApplicationInfo(sc.packageName, 0)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrDefault(context.getString(R.string.app_launcher_shortcut_added))
                } else {
                    context.getString(R.string.app_launcher_shortcut_added)
                }
                LauncherShortcutEntry(
                    id = "${sc.id}:$idx",
                    groupName = groupName,
                    name = label,
                    shortcut = sc,
                    pinyinFirst = cachedInitialKey(label),
                    pinyinFull = cachedSortKey(label),
                )
            }
            cachedQuickShortcuts = result
            result
        }

    /**
     * 拼图 Tab：复用「库 → 快捷方式」Tab 所选中的特权扫描方式（Root / Shizuku）与静态快捷方式合并。
     */
    suspend fun loadSystemShortcuts(context: Context): List<LauncherSystemShortcutGroup> =
        withContext(Dispatchers.IO) {
            val deps = dependencies(context) ?: return@withContext emptyList()
            val apps = deps.appRepository.getCachedApps().ifEmpty {
                runCatching { deps.appRepository.loadApps(force = false) }.getOrElse { emptyList() }
            }
            DynamicShortcutsManager.ensureInitialized(context)
            val testMode = DynamicShortcutsManager.testModeFlow.value
            val privilegeMode = when (DynamicShortcutsManager.privilegeSubModeFlow.value) {
                PrivilegeMode.ROOT -> ActionPickerShortcutMode.ROOT
                PrivilegeMode.SHIZUKU -> ActionPickerShortcutMode.SHIZUKU
            }

            // 1. 按库 → 快捷方式 Tab 选中的方式（特权 Root/Shizuku、或桌面固化、或静态）读取快捷方式
            val serviceGroups = runCatching {
                when (testMode) {
                    ShortcutTestMode.DYNAMIC ->
                        loadActionPickerDynamicPinnedShortcuts(context, apps).catalog.groups
                    ShortcutTestMode.STATIC -> {
                        val appsByPackage = apps.associateBy { it.packageName }
                        val staticApps = ShortcutUtils.getAllAppsWithShortcut(context)
                        staticApps.mapNotNull { sa ->
                            val appInfo = appsByPackage[sa.packageName] ?: return@mapNotNull null
                            val items = sa.shortcuts.map { sc ->
                                val componentName = if (sc.className.isNotBlank()) {
                                    android.content.ComponentName(sc.packageName, sc.className).flattenToString()
                                } else {
                                    null
                                }
                                com.slideindex.app.overlay.TaskSwitcherMenuItem(
                                    label = sc.label,
                                    type = com.slideindex.app.overlay.TaskSwitcherMenuItemType.SHORTCUT,
                                    shortcutId = sc.className.takeIf { it.isNotBlank() },
                                    intentUris = sc.intents.takeIf { it.isNotEmpty() },
                                    targetComponent = componentName,
                                )
                            }
                            if (items.isEmpty()) null else AppShortcutLoader.AppShortcutGroup(appInfo, items)
                        }
                    }
                    else ->
                        loadActionPickerShortcutService(context, apps, privilegeMode).catalog.groups
                }
            }.getOrElse { emptyList() }

            // 2. 补充基础 LauncherApps/Manifest 静态快捷方式并按包名去重合并
            val baseGroups = runCatching {
                AppShortcutLoader.loadShortcutCatalog(context, apps).groups
            }.getOrElse { emptyList() }

            val mergedByPkg = LinkedHashMap<String, Pair<AppInfo, LinkedHashMap<String, TaskSwitcherMenuItem>>>()
            for (group in serviceGroups) {
                if (group.shortcuts.isEmpty()) continue
                val bucket = mergedByPkg.getOrPut(group.app.packageName) {
                    group.app to LinkedHashMap()
                }.second
                for (sc in group.shortcuts) {
                    val dedupKey = sc.shortcutId?.takeIf { it.isNotBlank() } ?: sc.label
                    bucket.putIfAbsent(dedupKey, sc)
                }
            }
            for (group in baseGroups) {
                if (group.shortcuts.isEmpty()) continue
                val bucket = mergedByPkg.getOrPut(group.app.packageName) {
                    group.app to LinkedHashMap()
                }.second
                for (sc in group.shortcuts) {
                    val dedupKey = sc.shortcutId?.takeIf { it.isNotBlank() } ?: sc.label
                    bucket.putIfAbsent(dedupKey, sc)
                }
            }

            val result = mergedByPkg.values.map { (app, bucket) ->
                val entries = bucket.values.mapIndexed { idx, shortcut ->
                    LauncherSystemShortcutEntry(
                        id = "${app.packageName}:${shortcut.shortcutId ?: idx}:${shortcut.label}",
                        packageName = app.packageName,
                        appName = app.label,
                        label = shortcut.label,
                        menuItem = shortcut,
                        pinyinFirst = cachedInitialKey(shortcut.label),
                        pinyinFull = cachedSortKey(shortcut.label),
                    )
                }
                LauncherSystemShortcutGroup(
                    packageName = app.packageName,
                    appName = app.label,
                    appIcon = null,
                    shortcuts = entries,
                )
            }
            cachedSystemShortcutGroups = result
            result
        }

    /** 纯读内存缓存（不阻塞主线程）。 */
    fun peekAppIconDrawable(context: Context, packageName: String): Drawable? =
        dependencies(context)?.appRepository?.peekLaunchIconDrawable(packageName)

    /** 在 IO 线程按需加载并解码单个应用图标。 */
    suspend fun loadAppIconDrawable(context: Context, packageName: String): Drawable? =
        withContext(Dispatchers.IO) {
            runCatching {
                dependencies(context)?.appRepository?.launchIconDrawable(packageName)
                    ?: context.packageManager.getApplicationIcon(packageName)
            }.getOrNull()
        }

    fun loadShortcutDrawable(
        context: Context,
        shortcut: ActivityShortcut,
    ): Drawable? {
        ManagedShortcutIconResolver.drawableForManaged(context, shortcut)?.let { return it }
        if (shortcut.packageName.isNotBlank()) {
            dependencies(context)?.appRepository?.launchIconDrawable(shortcut.packageName)?.let { return it }
            return runCatching { context.packageManager.getApplicationIcon(shortcut.packageName) }
                .getOrNull()
        }
        return null
    }

    fun loadSystemShortcutDrawable(
        context: Context,
        entry: LauncherSystemShortcutEntry,
    ): Drawable? {
        val deps = dependencies(context)
        return runCatching {
            deps?.appRepository?.launchIconDrawable(entry.packageName)
                ?: context.packageManager.getApplicationIcon(entry.packageName)
        }.getOrNull()
    }

    suspend fun launchApp(
        context: Context,
        app: LauncherAppEntry,
        fullscreen: Boolean,
    ) {
        AppLauncherPrefs.recordLaunch(context, app.key)
        val deps = dependencies(context) ?: return
        val settings = deps.settingsRepository.readSnapshot()
        val targetInfo = AppInfo(
            packageName = app.packageName,
            label = app.name,
            letter = app.letter,
            pinyinKey = app.pinyinFull,
            isSystem = app.isSystem,
            isFrozen = app.isFrozen,
            cloneUserId = app.cloneUserId,
        )
        withContext(Dispatchers.IO) {
            if (app.isFrozen || app.key in settings.freezerAppPackages) {
                FreezerOperations.launchAndRestore(
                    context = context,
                    appRepository = deps.appRepository,
                    settings = settings,
                    app = targetInfo,
                    fullscreen = fullscreen,
                )
            } else if (app.cloneUserId > 0) {
                CloneAppLauncher.launch(
                    context = context,
                    packageName = app.packageName,
                    userId = app.cloneUserId,
                    settings = settings,
                    fullscreen = fullscreen,
                )
            } else if (fullscreen) {
                CloneAppLauncher.launchMainAsync(context, app.packageName) {
                    deps.appRepository.launchApp(targetInfo, settings, fullscreen = true)
                }
            } else {
                CloneAppLauncher.launchWindowedAsync(context, app.packageName, settings) {
                    deps.appRepository.launchApp(targetInfo, settings, fullscreen = false)
                }
            }
        }
    }

    fun launchSystemShortcut(
        context: Context,
        entry: LauncherSystemShortcutEntry,
        fullscreen: Boolean,
    ) {
        val deps = dependencies(context) ?: return
        val settings = deps.settingsRepository.readSnapshot()
        val item: TaskSwitcherMenuItem = entry.menuItem

        runCatching {
            val sid = item.shortcutId
            val optionsBundle = if (!fullscreen) {
                FreeWindowLauncher.launchOptionsBundle(context, settings)
            } else {
                null
            }
            // 仅当本应用具有默认桌面 LauncherApps 权限时优先走 startShortcut；
            // 失败或无权限时不阻断，继续回落走 Intent + ShortcutLaunchDispatcher 提权链路。
            if (!sid.isNullOrBlank() &&
                !item.useShellLaunch &&
                DynamicShortcutsManager.hasPermission(context)
            ) {
                val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE)
                    as? android.content.pm.LauncherApps
                val launched = runCatching {
                    launcherApps?.startShortcut(
                        entry.packageName,
                        sid,
                        null,
                        optionsBundle,
                        android.os.Process.myUserHandle(),
                    )
                    true
                }.getOrDefault(false)
                if (launched) return
            }

            val intent = item.shortcutIntent
                ?: item.intentUris?.firstOrNull()?.let {
                    Intent.parseUri(it, Intent.URI_INTENT_SCHEME)
                }
                ?: item.targetComponent?.let { flat ->
                    android.content.ComponentName.unflattenFromString(flat)?.let { cn ->
                        Intent(Intent.ACTION_VIEW).setComponent(cn)
                    }
                }
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ShortcutLaunchDispatcher.launch(
                    context = context,
                    packageName = entry.packageName,
                    intent = intent,
                    exportedLaunch = { resolved ->
                        context.startActivity(resolved, optionsBundle)
                        true
                    },
                )
            }
        }.onFailure {
            Log.w(TAG, "launchSystemShortcut failed: ${entry.packageName}/${entry.label}", it)
        }
    }

    fun launchQuickShortcut(
        context: Context,
        entry: LauncherShortcutEntry,
        fullscreen: Boolean,
    ) {
        val deps = dependencies(context) ?: return
        val settings = deps.settingsRepository.readSnapshot()
        val globalDefaultFullscreen = settings.shouldLaunchFullscreen(longPressTriggered = false)
        val longPressTriggered = fullscreen != globalDefaultFullscreen
        ActivityShortcutLauncher.launch(
            context = context,
            shortcut = entry.shortcut,
            settings = settings,
            longPressTriggered = longPressTriggered,
        )
    }

    suspend fun toggleFreeze(context: Context, app: LauncherAppEntry): Boolean {
        val target = AppTarget(app.packageName, app.cloneUserId)
        val nextFrozen = !app.isFrozen
        return FreezerOperations.setFrozen(context, target, nextFrozen)
    }

    suspend fun shareApk(
        context: Context,
        app: LauncherAppEntry,
        dismissSource: (() -> Unit)? = null,
    ): Boolean = SearchPanelAppShare.shareApk(
        context = context,
        packageName = app.packageName,
        dismissSource = dismissSource,
    )

    fun openAppDetails(context: Context, packageName: String) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            context.startActivity(intent)
        }.onFailure {
            Log.w(TAG, "openAppDetails failed: $packageName", it)
        }
    }
}
