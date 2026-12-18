package com.slideindex.app.link

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardEntryType
import com.slideindex.app.clipboard.ClipboardPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 剪贴板文本 → 链接分发规则 → 侧边胶囊。
 *
 * 判定顺序（与分发本身一致）：
 * 1. 只处理文本剪贴（图片/URI 不参与）；
 * 2. 取所有**已启用**规则，用 [LinkDispatcher.matchRule] 逐条试；
 * 3. 命中的全部保留（最多 [MAX_CAPSULES] 条）→ 交给 [LinkCapsuleOverlay] 按队列弹出；
 * 4. 点某条胶囊时，只按**那一条**规则再路由一次并执行（`preferredRule` + `strictPreferred`），
 *    不会又回到"全量规则里挑第一条"的行为。
 *
 * 去重：剪贴板监听通道（Shizuku / LSPosed / 无障碍）对同一次复制可能回调多次，
 * 同一段文本在 [DEDUP_WINDOW_MS] 内只弹一次；不同文本照常各弹一批。
 */
object LinkCapsuleNotifier {

    private const val TAG = "LinkCapsule"

    /** 一次最多弹几条：命中十几条时全弹出来会糊满半屏。 */
    private const val MAX_CAPSULES = 5

    /** 同一段文本的重复回调去重窗口。 */
    private const val DEDUP_WINDOW_MS = 2_500L

    /** 规则名太长时截断，胶囊不能变成一条长条。 */
    private const val MAX_NAME_LENGTH = 24

    /** 回环抑制窗口：我们自己写剪贴板后，这段时间内同一内容的剪贴板事件一律忽略。 */
    private const val ECHO_WINDOW_MS = 3_000L

    /** 通知 id：单一胶囊队列，重复弹用同一条通知覆盖。 */
    private const val NOTIFY_ID = 0x1C9

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * 胶囊设置的进程内快照：长按判定发生在**触摸流**（同步回调）里，
     * 而设置在 DataStore（suspend 读取），所以这里常驻一个 Flow 收集器把最新值缓存下来。
     */
    @Volatile
    var cachedSettings: LinkCapsuleSettings = LinkCapsuleSettings()
        private set

    private var cacheStarted = false

    /** 幂等：宿主建好时调一次即可。 */
    fun startSettingsCache(context: Context) {
        if (cacheStarted) return
        cacheStarted = true
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                LinkRuleRepository.observeCapsuleSettings(appContext).collect {
                    cachedSettings = it
                }
            }
        }
    }

    private var lastTextHash: Int? = null
    private var lastAtMs = 0L

    /** 我们自己写剪贴板造成的内容哈希 + 时间窗：这段时间内同一内容的剪贴板事件直接忽略。 */
    @Volatile
    private var echoHash: Int? = null
    @Volatile
    private var echoAtMs = 0L

    fun onClipboardPayload(
        context: Context,
        payload: ClipboardPayload,
        /** 总开关：沿用「扩展 → 链接分发 → 链接悬浮胶囊」里的开关，避免两套开关互相打架。 */
        masterEnabled: Boolean = true,
    ) {
        if (!masterEnabled) return
        if (payload.type != ClipboardEntryType.TEXT) return
        val text = payload.text.trim()
        if (text.isEmpty()) return
        // 长按触发时我们自己写进去的内容会被系统当成"复制了一次"，这里把它吃掉。
        if (isSuppressedEcho(text)) return
        val now = SystemClock.elapsedRealtime()
        val hash = text.hashCode()
        if (hash == lastTextHash && now - lastAtMs < DEDUP_WINDOW_MS) return
        lastTextHash = hash
        lastAtMs = now
        val appContext = context.applicationContext
        scope.launch { matchAndShow(appContext, text) }
    }

    /**
     * 「长按文本触发」入口：直接拿长按抓到的文字做规则匹配（与剪贴板通道独立，
     * 但仍走同一套去重，避免长按刚复制过的同一段文字又弹一次）。
     */
    /** 供长按路径判断：这次剪贴板变化是不是我们刚写进去的回环。 */
    private fun isSuppressedEcho(text: String): Boolean {
        val hash = echoHash ?: return false
        if (hash != text.hashCode()) return false
        if (SystemClock.elapsedRealtime() - echoAtMs > ECHO_WINDOW_MS) {
            echoHash = null
            return false
        }
        return true
    }

    /** 写剪贴板并登记回环抑制（长按触发 + 规则要求写剪贴板时用）。 */
    private fun writeClipboardForRule(context: Context, text: String) {
        val cm = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
        echoHash = text.hashCode()
        echoAtMs = SystemClock.elapsedRealtime()
        runCatching {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("rule_text", text))
        }.onFailure { Log.w(TAG, "write clipboard failed", it) }
    }

    fun onLongPressText(context: Context, text: String, sourcePackage: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val hash = trimmed.hashCode()
        if (hash == lastTextHash && now - lastAtMs < DEDUP_WINDOW_MS) return
        lastTextHash = hash
        lastAtMs = now
        val appContext = context.applicationContext
        scope.launch { matchAndShow(appContext, trimmed, fromLongPress = true) }
    }

    private suspend fun matchAndShow(
        context: Context,
        text: String,
        fromLongPress: Boolean = false,
    ) {
        // 总开关在「扩展 → 链接分发 → 胶囊消息」里；关掉时连规则匹配都不必做。
        val settings = runCatching { LinkRuleRepository.readCapsuleSettings(context) }
            .getOrElse { LinkCapsuleSettings() }
        if (!settings.enabled) return
        val rules = runCatching { LinkRuleRepository.loadRules(context) }
            .onFailure { Log.w(TAG, "load rules failed", it) }
            .getOrDefault(emptyList())
            .filter { it.isEnabled }
        // 长按文本与剪贴板走同一套：提取全部链接，一条链接 × 每条命中规则 = 一个胶囊，
        // 并兼容非链接文本的规则匹配；两者此前行为不一致（剪贴板只按整段文本匹配、且只截
        // 前几条），用户看到的就是「长按都能找出来，复制到剪贴板只剩两个」。
        val urls = withContext(Dispatchers.Default) {
            runCatching { com.slideindex.app.overlay.pickresult.PickResultUrl.extractOpenableUrls(text) }
                .getOrDefault(emptyList())
        }.map(String::trim).filter(String::isNotEmpty).distinct()
        showTextCapsules(context, text, urls, rules, settings)
    }

    /**
     * 一段文本 → 胶囊（长按与剪贴板共用）：
     * - 链接位：每条链接 × 每条命中它的规则 = 一个胶囊；没有规则命中的链接（未开
     *   「无匹配时隐藏」）弹「打开链接」手动胶囊；
     * - 非链接文本：规则直接对整段文本匹配（任意匹配的文本也支持），每条命中一个胶囊；
     *   已经在链接上命中过的规则不重复弹，避免一个规则出现两条。
     * - 胶囊总数超过「最多同时显示」（[LinkCapsuleSettings.maxItems]）时，留前 N−1 条，
     *   末尾补一条「查看所有」，点它打开原有的底部链接选择面板（列出全部链接）。
     */
    private suspend fun showTextCapsules(
        context: Context,
        text: String,
        urls: List<String>,
        rules: List<LinkDispatchRule>,
        settings: LinkCapsuleSettings,
    ) {
        val matchedRuleIdsOnUrls = mutableSetOf<String>()
        val candidates = mutableListOf<Pair<LinkDispatchRule?, String>>()
        urls.forEach { url ->
            val hits = rules.filter { rule ->
                runCatching { LinkDispatcher.matchRule(url, rule) }.getOrDefault(false)
            }
            if (hits.isEmpty()) {
                // 「无匹配时隐藏」：与剪贴板胶囊同语义，未匹配的链接不弹手动胶囊。
                if (!settings.hideWhenUnmatched) candidates.add(null to url)
            } else {
                hits.forEach { rule ->
                    matchedRuleIdsOnUrls.add(rule.id)
                    candidates.add(rule to url)
                }
            }
        }
        // 任意匹配的文本：没在链接上命中过的规则，对整段文本再匹配一次。
        rules.filter { it.id !in matchedRuleIdsOnUrls }.forEach { rule ->
            val hit = runCatching { LinkDispatcher.matchRule(text, rule) }.getOrDefault(false)
            if (hit) candidates.add(rule to text)
        }
        // 去重（同规则 + 同文本只弹一条）
        val distinctCandidates = candidates.distinctBy { (rule, target) -> (rule?.id ?: "") to target }
        if (distinctCandidates.isEmpty()) return

        val maxItems = settings.maxItems.coerceAtLeast(1)
        val showAll = urls.isNotEmpty() && distinctCandidates.size > maxItems
        val visible = if (showAll) {
            distinctCandidates.take((maxItems - 1).coerceAtLeast(0))
        } else {
            distinctCandidates.take(maxItems)
        }
        val openLabel = context.getString(R.string.link_extract_open_link)
        val offers = visible.map { (rule, target) ->
            if (rule == null) {
                LinkRuleCapsuleOffer(
                    ruleId = "",
                    name = openLabel,
                    icon = null,
                    text = target,
                    sourcePackage = "",
                )
            } else {
                LinkRuleCapsuleOffer(
                    ruleId = rule.id,
                    name = rule.name.ifBlank { rule.pattern }.take(MAX_NAME_LENGTH),
                    icon = loadRuleIcon(context, rule),
                    text = target,
                    sourcePackage = "",
                )
            }
        }.toMutableList()
        if (showAll) {
            offers.add(
                LinkRuleCapsuleOffer(
                    ruleId = "",
                    name = context.getString(R.string.link_capsule_view_all),
                    icon = null,
                    text = "",
                    sourcePackage = "",
                    viewAllUrls = urls,
                ),
            )
        }
        withContext(Dispatchers.Main) {
            LinkCapsuleOverlay.show(context, offers)
        }
        if (settings.notifyEnabled && offers.isNotEmpty()) {
            runCatching { notifyCapsules(context, offers) }
                .onFailure { Log.w(TAG, "notify failed", it) }
        }
    }

    /** 弹胶囊时的一条普通通知：标题是规则名，点开回到 App，正文是剪贴板内容摘要。 */
    private fun notifyCapsules(context: Context, offers: List<LinkRuleCapsuleOffer>) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
            ?: return
        // ⚠️ 渠道重要性一旦创建就不能改：要「横幅」，必须是 IMPORTANCE_HIGH。
        // 老渠道（IMPORTANCE_DEFAULT）已存在时改不动，所以换一个新 id。
        val channelId = "link_capsule_heads_up"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                context.getString(R.string.link_capsule_notify_channel_name),
                android.app.NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.link_capsule_notify_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
        val first = offers.firstOrNull() ?: return
        val title = if (offers.size > 1) {
            context.getString(
                R.string.link_capsule_notify_multi_title,
                first.name,
                offers.size,
            )
        } else {
            first.name
        }
        val builder = androidx.core.app.NotificationCompat.Builder(context, channelId)
            .setSmallIcon(com.slideindex.app.R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(first.text.take(60))
            .setAutoCancel(true)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_RECOMMENDATION)
            .setDefaults(androidx.core.app.NotificationCompat.DEFAULT_ALL)
        manager.notify(NOTIFY_ID, builder.build())
    }

    /** 点击胶囊：只按这条规则路由并执行。 */
    fun execute(
        context: Context,
        ruleId: String,
        text: String,
        sourcePackage: String = "",
    ) {
        scope.launch {
            if (ruleId.isBlank()) {
                // 「无规则命中」的手动胶囊：直接交给系统打开这条链接。
                runCatching {
                    val intent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(text),
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure { Log.w(TAG, "manual open failed", it) }
                return@launch
            }
            val rule = runCatching { LinkRuleRepository.loadRules(context) }
                .getOrDefault(emptyList())
                .firstOrNull { it.id == ruleId }
            if (rule == null) {
                Log.w(TAG, "rule gone: $ruleId")
                return@launch
            }
            runCatching {
                val trace = LinkDispatcher.routeCandidateWithTrace(
                    context = context,
                    rawUrl = text,
                    candidateRule = rule,
                    sourcePackage = sourcePackage,
                    sourceText = text,
                )
                // 「动作最后执行，写剪贴板在动作之前」：这里拿到重构后的目标地址，
                // 先按模板写剪贴板，再交给 Launcher 执行动作。
                if (rule.writeClipboardOnLongPress) {
                    // 内容 = 命中文本按模板展开（留空即命中链接），**不是**重构结果/Shell 命令。
                    val content = com.slideindex.app.link.LinkRuleClipboardContent
                        .expand(rule, text)
                    withContext(Dispatchers.Main) { writeClipboardForRule(context, content) }
                }
                LinkLauncher.openRouted(context, text, trace.finalResult, trace.steps)
            }.onFailure { Log.w(TAG, "execute failed", it) }
        }
    }

    /** 拖动松手后的位置写回（与规则同一份 DataStore，不新增持久化容器）。 */
    fun persistPosition(context: Context, onRightEdge: Boolean, yFraction: Float) {
        scope.launch {
            runCatching {
                LinkRuleRepository.writeCapsulePosition(context, onRightEdge, yFraction)
            }
        }
    }

    /** 规则图标：自定义图 → 目标应用图标 → null（胶囊里退化成链接符号）。 */
    private fun loadRuleIcon(context: Context, rule: LinkDispatchRule): Bitmap? {
        when (rule.iconType) {
            LinkDispatchRule.ICON_TYPE_CUSTOM ->
                LinkRuleIconStorage.loadBitmap(context, rule.iconPath)?.let { return it }
            LinkDispatchRule.ICON_TYPE_APP -> {
                val pkg = rule.iconValue.ifBlank { rule.targetPackage }
                loadAppIcon(context, pkg)?.let { return it }
            }
        }
        if (rule.targetPackage.isNotBlank()) loadAppIcon(context, rule.targetPackage)?.let { return it }
        return null
    }

    private fun loadAppIcon(context: Context, packageName: String): Bitmap? {
        if (packageName.isBlank()) return null
        return runCatching {
            val pm = context.packageManager
            val drawable: Drawable = pm.getApplicationIcon(packageName)
            drawable.toBitmap(width = 96, height = 96)
        }.getOrElse { error ->
            if (error !is PackageManager.NameNotFoundException) {
                Log.w(TAG, "load icon failed: $packageName", error)
            }
            null
        }
    }
}
