package com.slideindex.app.clipboard

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.slideindex.app.clipboard.monitor.ClipboardMonitorController
import com.slideindex.app.clipboard.monitor.ClipboardMonitorProcess
import com.slideindex.app.service.OverlayService
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.ClipboardMonitoringMode
import com.slideindex.app.settings.effectiveClipboardMonitoringMode
import com.slideindex.app.widget.component.ClipboardWidgetPrefs
import com.slideindex.app.settings.SettingsRepository
import com.slideindex.app.xposed.bridge.ModuleBridgeStatusStore
import com.slideindex.app.xposed.bridge.ModuleBridgeStatusProbe
import com.slideindex.app.xposed.bridge.ModuleHookBridgeContract
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


@Singleton
class ClipboardHistoryRepository @Inject constructor(
    @ApplicationContext appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val clipboardMonitorController: ClipboardMonitorController
) : com.slideindex.app.clipboard.ClipboardHistoryQuery {
    private val context = appContext.applicationContext
    private val storageDir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
    private val indexFile = File(storageDir, INDEX_FILE_NAME)
    private val writeMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val store = ClipboardHistoryStore(context, json)
    private val _entryCount = MutableStateFlow(0)
    override val entryCount: StateFlow<Int> = _entryCount.asStateFlow()
    private val _revision = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = _revision.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 上次主动探测 LSPosed 模块状态的时间（节流用）。 */
    private var lastModuleProbeAtMs = 0L

    private var screenshotMonitor: ScreenshotMonitor? = null
    private var lastCapturedKey: String? = null
    private var lastCapturedFingerprint: String? = null
    private var lastCapturedAtMs: Long = 0L
    private var lastScreenshotIngestAtMs: Long = 0L
    private var outgoingWriteKey: String? = null
    private var outgoingWriteFingerprint: String? = null
    private var outgoingWriteSuppressUntilMs: Long = 0L
    private var suppressedOutgoingEntryId: String? = null
    private val inFlightFingerprints = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    init {
        ClipboardAccess.repository = this
        com.slideindex.app.clipboard.ClipboardService.query = this
        migrateLegacyJsonIfNeeded()
        runCatching { migrateLegacyFavoritesIfNeeded() }
        refreshEntryCount()
        clipboardMonitorController.onPayloadCaptured = { payload, trusted ->
            ingestPayload(payload, showOverlay = true, trustedTrigger = trusted)
        }
        // 截图监听跟随设置流，而不是在进程刚起来时读一次快照：
        // 覆盖安装后 DataStore 往往还没加载完，一次性读取会拿到默认 false，
        // 于是监听永远不启动（表现：设置里开着截图监听，系统截图却一直不进历史）。
        scope.launch {
            settingsRepository.settings
                .map { it.clipboardScreenshotMonitoring }
                .distinctUntilChanged()
                .collect { enabled ->
                    // 这里直接用流里拿到的 enabled，不再回读 cachedSettings：
                    // 覆盖安装后的启动初期快照可能还是默认值，回读会被它挡住。
                    if (enabled && ClipboardPermissionHelper.hasMediaReadPermission(context)) {
                        stopScreenshotMonitoring()
                        startScreenshotMonitor()
                    } else {
                        stopScreenshotMonitoring()
                    }
                }
        }
    }

    suspend fun addPayload(
        payload: ClipboardPayload,
        promoteExistingOnMatch: Boolean = true,
        fromPassiveRefresh: Boolean = false,
        /** 显式来源（取词/截图）；null = 按"复制那一刻的前台应用"推断。 */
        source: ClipboardSource? = null,
    ) {
        // 来源必须在入库前解析好：协程调度/IO 延迟期间前台应用可能已经变了。
        val resolvedSource = source ?: resolveSourceFor(payload)
        if (payload.text.trim().isEmpty() &&
            payload.uri.isNullOrBlank() &&
            payload.intentUri.isNullOrBlank() &&
            !payload.hasImageContent()
        ) {
            return
        }
        // 超长文本不落库：先在入口拦掉，避免先写图片文件、再被 store 丢弃留下孤儿文件。
        if (ClipboardEntrySizeLimit.isTextTooLarge(payload)) return
        writeMutex.withLock {
            val contentKey = payload.contentKey()
            val fingerprint = ClipboardContentEquivalence.fingerprint(payload)
            findMatchingEntry(payload)?.let { existing ->
                if (!promoteExistingOnMatch) return
                if (shouldBlockDisplacingScreenshot(payload, fromPassiveRefresh)) return
                lastCapturedKey = contentKey
                lastCapturedFingerprint = fingerprint
                lastCapturedAtMs = System.currentTimeMillis()
                promoteExistingEntry(existing, resolvedSource)
                return
            }
            val entryId = UUID.randomUUID().toString()
            val imageFileNames = persistPayloadImages(entryId, payload)
            val imageSources = ClipboardImageStore.collectImageSources(payload)
            val baseEntry = payload.toEntry(
                id = entryId,
                createdAtEpochMs = System.currentTimeMillis(),
                sourcePackageOverride = resolvedSource.packageName,
                sourceKindOverride = resolvedSource.kind,
            ).copy(
                imageFileName = imageFileNames.firstOrNull() ?: payload.imageFileName,
                imageFileNames = imageFileNames.ifEmpty { payload.resolvedImageFileNames() }
            )
            val entry = baseEntry.copy(
                contentBlocks = ClipboardBlockParser.buildBlocks(
                    text = baseEntry.text,
                    htmlText = baseEntry.htmlText,
                    imageFileNames = baseEntry.resolvedImageFileNames(),
                    imageSources = imageSources
                )
            )
            if (shouldBlockDisplacingScreenshot(payload, fromPassiveRefresh)) return
            removeMatchingEntries(payload, fingerprint)
            lastCapturedKey = contentKey
            lastCapturedFingerprint = fingerprint
            lastCapturedAtMs = System.currentTimeMillis()
            store.insert(entry)
            applyTrimToConfiguredMaxLocked()
            bumpRevisionLocked()
        }
    }

    suspend fun addText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        addPayload(
            ClipboardPayload(
                type = ClipboardEntryType.TEXT,
                text = trimmed
            )
        )
    }

    override suspend fun delete(id: String) {
        writeMutex.withLock {
            val removed = store.queryById(id)
            removed?.let { ClipboardImageStore.deleteEntryImages(context, it) }
            store.delete(id)
            bumpRevisionLocked()
        }
    }

    /**
     * 置顶 / 取消置顶。
     *
     * 只影响展示排序（列表查询按 `pinned DESC, created_at DESC`），不动 `createdAtEpochMs`；
     * 条目内容没变，所以不重建 JSON / 图片。id 不存在时静默返回。
     */
    override suspend fun setPinned(id: String, pinned: Boolean) {
        if (id.isEmpty()) return
        writeMutex.withLock {
            if (!store.setPinned(id, pinned)) return@withLock
            bumpRevisionLocked()
        }
    }

    /**
     * 收藏 / 取消收藏。
     *
     * 与 [setPinned] 同一套：只写 `starred` 列 + bump 版本号，卡片靠重拉拿新状态
     * （不再维护一份卡片内的 id 集合，避免与别的窗口不同步）。
     */
    suspend fun setStarred(id: String, starred: Boolean) {
        if (id.isEmpty()) return
        setStarred(listOf(id), starred)
    }

    /** 批量收藏（多选工具条）：一次写多行，只 bump 一次版本号。 */
    suspend fun setStarred(ids: Collection<String>, starred: Boolean) {
        if (ids.isEmpty()) return
        writeMutex.withLock {
            val updated = store.setStarred(ids, starred)
            if (updated > 0) bumpRevisionLocked()
        }
    }

    /** 清理预览（类型 × 范围）：直接问 SQLite，口径与 [deleteCleanup] 一致。 */
    suspend fun previewCleanup(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): ClipboardCleanupPreview = withContext(Dispatchers.IO) {
        store.previewCleanup(types, scope)
    }

    /**
     * 按条件批量删除：同一事务里删行 + 删图片文件 + 只 bump 一次版本号。
     */
    suspend fun deleteCleanup(
        types: Set<ClipboardCleanupType>,
        scope: ClipboardCleanupScope,
    ): List<ClipboardEntry> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val removed = store.deleteCleanup(types, scope)
            if (removed.isNotEmpty()) {
                removed.forEach { ClipboardImageStore.deleteEntryImages(context, it) }
                bumpRevisionLocked()
            }
            removed
        }
    }

    suspend fun clearAll() {
        writeMutex.withLock {
            var cursor: Long? = null
            while (true) {
                val batch = store.queryPageBefore(cursor, 100)
                if (batch.isEmpty()) break
                batch.forEach { ClipboardImageStore.deleteEntryImages(context, it) }
                if (batch.size < 100) break
                cursor = batch.last().createdAtEpochMs
            }
            store.deleteAll()
            bumpRevisionLocked()
        }
    }

    suspend fun trimToConfiguredMax() {
        writeMutex.withLock {
            applyTrimToConfiguredMaxLocked()
            bumpRevisionLocked()
        }
    }

    /**
     * 兜底补读：主动读一次系统剪贴板，把最新一条补进历史。
     *
     * 用途：特权监听失效期间（Shizuku 没起来、监听服务被停、binder 掉线）复制的内容，
     * 在用户进入应用或打开剪贴板界面时补回来。
     *
     * 与「监听事件驱动的入库」相比：
     * - 不弹复制预览浮窗、不置顶已存在的内容；
     * - 无视「自己写剪贴板」的 skip 计数：这是一次主动采样，不是在消化事件流；
     * - 无视「截图保护」：用户主动打开界面的意图优先于该保护。
     *
     * @param skipWhenListening 监听正常时不重复补读（进应用、打开剪贴板浮窗用 true；
     *   剪贴板面板用 false，保持「打开面板总能刷新一次」的既有行为）。
     */
    fun catchUpLatestClipboard(
        triggerContext: Context? = null,
        skipWhenListening: Boolean = true,
    ) {
        // 只有默认进程参与补读：引擎进程与 Shizuku 用户服务等旁支进程没有剪贴板宿主。
        if (!com.slideindex.app.util.AppProcess.isMain) return
        if (skipWhenListening) {
            if (!settingsRepository.readSnapshot().clipboardBackgroundMonitoring) return
            if (clipboardMonitorController.isListening) return
        }
        val readContext = triggerContext ?: context
        val direct = ClipboardReader.read(readContext)
        if (direct != null) {
            ClipboardReadTelemetry.onCatchUp(readContext, "direct", true)
            ingestCatchUpPayload(direct)
            return
        }
        // 直接读不到通常是还没有窗口焦点（例如刚回到前台），用焦点探针补一次。
        ClipboardFocusReader.read(readContext) { payload ->
            ClipboardReadTelemetry.onCatchUp(readContext, "focus", payload != null)
            if (payload != null) ingestCatchUpPayload(payload)
        }
    }

    private fun ingestCatchUpPayload(payload: ClipboardPayload) {
        ingestPayload(
            payload = payload,
            promoteExistingOnMatch = false,
            fromPassiveRefresh = false,
            showOverlay = false,
        )
    }

    fun noteOutgoingWrite(entry: ClipboardEntry) {
        val key = entry.contentKey()
        val fingerprint = ClipboardContentEquivalence.fingerprint(entry)
        lastCapturedKey = key
        lastCapturedFingerprint = fingerprint
        lastCapturedAtMs = System.currentTimeMillis()
        outgoingWriteKey = key
        outgoingWriteFingerprint = fingerprint
        suppressedOutgoingEntryId = entry.id
        outgoingWriteSuppressUntilMs = System.currentTimeMillis() + 4_000L
        clipboardMonitorController.config.ignoreOwnClipboardWrite()
    }

    /**
     * 本应用主动写剪贴板（取词复制）前的轻量回声压制。
     *
     * 与 [noteOutgoingWrite] 的区别：
     * - 不调用 `ignoreOwnClipboardWrite()`：那会让监听 **3 秒全哑**，
     *   用户紧接着在别的应用里复制的内容会整条丢失；
     * - 只按「内容 + 1.5 秒」窗口压制这次写入的回声，其它事件一律放行。
     */
    fun beginSelfWrite(payload: ClipboardPayload) {
        val key = payload.contentKey()
        val fingerprint = ClipboardContentEquivalence.fingerprint(payload)
        val now = System.currentTimeMillis()
        lastCapturedKey = key
        lastCapturedFingerprint = fingerprint
        lastCapturedAtMs = now
        outgoingWriteKey = key
        outgoingWriteFingerprint = fingerprint
        outgoingWriteSuppressUntilMs = now + SELF_WRITE_ECHO_WINDOW_MS
        suppressedOutgoingEntryId = null
    }

    fun promoteById(id: String) {
        scope.launch {
            writeMutex.withLock {
                val existing = store.queryById(id) ?: return@withLock
                promoteExistingEntry(existing)
            }
        }
    }

    /**
     * @param trustedTrigger 事件是否来自可信的变更信号（标准 `OnPrimaryClipChangedListener`
     *   或隐藏 API 的写入回调）。logcat 行只是“可能复制了”的线索，必须再比对一次内容：
     *   没变就什么都不做 —— 既不弹预览，也不把旧条目重新置顶。
     *   典型误报：别家应用读剪贴板被系统拒绝时也会打日志（抖音进页面时就有），
     *   被当成复制信号就会每进一个页面重弹一次旧内容的预览。
     */
    fun ingestPayload(
        payload: ClipboardPayload,
        promoteExistingOnMatch: Boolean = true,
        fromPassiveRefresh: Boolean = false,
        showOverlay: Boolean = false,
        trustedTrigger: Boolean = true,
        /** 跳过"自己写剪贴板"的回声压制（主动写入同时显式入库时用）。 */
        bypassOutgoingSkip: Boolean = false,
        /**
         * 显式来源：由本应用主动发起的动作（取词 / 截图）。
         *
         * 非 null 时这条不是"自我写入的回声"，所以要跳过下面两层抑制，
         * 并且用这个来源而不是"当前前台应用"。
         */
        explicitSource: ClipboardSource? = null,
    ) {
        val explicit = explicitSource != null ||
            payload.sourcePackage?.isNotBlank() == true ||
            payload.sourceKind != ClipboardSourceKind.UNKNOWN
        // bypassOutgoingSkip 与 explicit 都跳过「自己写剪贴板」的回声压制：
        // 主动写入同时显式入库时，这次事件必须真的落库，不能再被 outgoing 窗口吞掉。
        val skipOutgoingSuppression = explicit || bypassOutgoingSkip
        // bypassOutgoingSkip 保留给"主动写入 + 显式入库"的调用方语义说明：
        // explicit 分支本身已跳过回声压制，不再额外维护吞事件计数。
        if (payload.text.trim().isEmpty() &&
            payload.uri.isNullOrBlank() &&
            payload.intentUri.isNullOrBlank() &&
            !payload.hasImageContent()
        ) {
            Log.d(TAG, "ingest skip: empty payload")
            return
        }
        val contentKey = payload.contentKey()
        val fingerprint = ClipboardContentEquivalence.fingerprint(payload)
        // 来源在 ingest 入口就解析定：前台应用可能随协程调度/IO 延迟变化。
        val resolvedSource = explicitSource ?: resolveSourceFor(payload)
        // 不可信的线索必须真的看到内容变化才算一次复制，见 trustedTrigger 的说明。
        if (!explicit && !trustedTrigger &&
            (contentKey == lastCapturedKey || fingerprint == lastCapturedFingerprint)
        ) {
            Log.d(TAG, "ingest skip: untrusted duplicate")
            return
        }
        val now = System.currentTimeMillis()
        if (!explicit &&
            (contentKey == lastCapturedKey || fingerprint == lastCapturedFingerprint) &&
            now - lastCapturedAtMs < SAME_CLIP_DEDUP_MS
        ) {
            maybeShowClipboardOverlay(payload, fromPassiveRefresh, showOverlay)
            if (promoteExistingOnMatch) {
                promoteExistingPayloadIfNeeded(payload, fromPassiveRefresh, resolvedSource)
            }
            return
        }
        if (!skipOutgoingSuppression && now < outgoingWriteSuppressUntilMs) {
            if (contentKey == outgoingWriteKey || fingerprint == outgoingWriteFingerprint) {
                lastCapturedKey = contentKey
                lastCapturedFingerprint = fingerprint
                lastCapturedAtMs = now
                Log.d(TAG, "ingest skip: own outgoing write")
                return
            }
            suppressedOutgoingEntryId?.let { entryId ->
                val suppressedEntry = store.queryById(entryId)
                if (suppressedEntry != null && ClipboardContentEquivalence.matches(suppressedEntry, payload)) {
                    lastCapturedKey = contentKey
                    lastCapturedFingerprint = fingerprint
                    lastCapturedAtMs = now
                    Log.d(TAG, "ingest skip: own outgoing entry")
                    return
                }
            }
        }
        if (!inFlightFingerprints.add(fingerprint)) {
            Log.d(TAG, "ingest skip: in-flight duplicate")
            if (promoteExistingOnMatch) {
                promoteExistingPayloadIfNeeded(payload, fromPassiveRefresh, resolvedSource)
            }
            return
        }
        lastCapturedKey = contentKey
        lastCapturedFingerprint = fingerprint
        lastCapturedAtMs = now
        maybeShowClipboardOverlay(payload, fromPassiveRefresh, showOverlay)
        scope.launch {
            try {
                addPayload(payload, promoteExistingOnMatch, fromPassiveRefresh, resolvedSource)
            } finally {
                inFlightFingerprints.remove(fingerprint)
            }
        }
    }

    /**
     * 一次复制后的浮层反馈。
     *
     * 两条链路互相独立、可同时出现（开关也各自独立）：
     * - 「已复制」预览浮窗（`clipboardOverlayEnabled`，默认关）；
     * - 链接悬浮胶囊 + 实时活动通知（`clipboardLinkCapsuleEnabled`，默认开）。
     *
     * 胶囊只认链接文本，是否真的弹由协调器再判一次（开关/悬浮窗权限/锁屏）。
     */
    private fun maybeShowClipboardOverlay(
        payload: ClipboardPayload,
        fromPassiveRefresh: Boolean,
        showOverlay: Boolean,
    ) {
        if (!showOverlay || fromPassiveRefresh) {
            Log.d(TAG, "overlay skip: show=$showOverlay passive=$fromPassiveRefresh")
            return
        }
        val settings = settingsRepository.readSnapshot()
        if (settings.clipboardOverlayEnabled) {
            mainHandler.post {
                com.slideindex.app.clipboardoverlay.ClipboardOverlayWindow.show(context, payload)
            }
        }
        com.slideindex.app.clipboardoverlay.capsule.ClipboardLinkCapsuleCoordinator.onClipboardCaptured(
            context = context,
            payload = payload,
            settings = settings,
        )
    }

    fun ingestCapturedText(text: String) {
        ingestPayload(
            ClipboardPayload(
                type = ClipboardEntryType.TEXT,
                text = text
            )
        )
    }

    /**
     * @param showOverlay 是否弹「已复制」浮窗。默认不弹：系统截图监听如果每张都弹会很吵；
     * 用户手动「保存图片」时由调用方传 true，给一次明确反馈。
     */
    fun ingestScreenshot(
        uri: Uri,
        displayName: String?,
        mimeType: String? = "image/png",
        showOverlay: Boolean = false,
    ) {
        val label = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: "screenshot"
        val payload = ClipboardPayload(
            type = ClipboardEntryType.URI,
            text = label,
            uri = uri.toString(),
            mimeType = mimeType?.takeIf { it.isNotBlank() } ?: "image/*",
            imageUris = listOf(uri.toString())
        )
        // 同一次截图会被两条链路各送一次（保存图片显式入库 / 截图监听），两者的 uri 只是同一个
        // 媒体项的聚合卷与主卷别名，内容指纹对不上 —— 会存成两条。见 ScreenshotIngestDedup。
        val now = System.currentTimeMillis()
        if (ScreenshotIngestDedup.isDuplicate(store.queryLatest(), label, now)) {
            // 监听链路可能先入库（它不弹窗），手动保存这次被判重 —— 但用户点的是「保存」，
            // 仍然要给他一次浮窗反馈，否则表现就是"保存成功却没有任何提示"。
            if (showOverlay) maybeShowClipboardOverlay(payload, fromPassiveRefresh = false, showOverlay = true)
            return
        }
        lastScreenshotIngestAtMs = now
        ingestPayload(
            payload = payload,
            showOverlay = showOverlay,
            // 截图是「本应用发起的动作」：来源 = 截图那一刻的前台应用（精确），并标记为 SCREENSHOT。
            explicitSource = ClipboardSource(
                packageName = currentForegroundPackageOrNull(),
                kind = ClipboardSourceKind.SCREENSHOT,
            ),
        )
    }

    fun syncClipboardMonitoringFromSettings() {
        if (!ClipboardMonitorProcess.isMonitorProcess()) {
            syncExternalMonitorService()
            return
        }
        val settings = settingsRepository.readSnapshot()
        if (!settings.clipboardBackgroundMonitoring) {
            stopClipboardListening()
            return
        }
        clipboardMonitorController.startIfNeeded(resolveClipboardMonitoringMode())
    }

    fun restartClipboardMonitoringFromSettings() {
        if (!ClipboardMonitorProcess.isMonitorProcess()) {
            syncExternalMonitorService()
            return
        }
        val settings = settingsRepository.readSnapshot()
        if (!settings.clipboardBackgroundMonitoring) {
            stopClipboardListening()
            return
        }
        clipboardMonitorController.restart(resolveClipboardMonitoringMode())
    }

    /**
     * 非监听进程：按设置启停跑在 `:clipboard-monitor` 的前台服务。
     *
     * 模式解析交给监听进程自己（见 [com.slideindex.app.clipboard.monitor.ClipboardMonitorForegroundService]），
     * 这里只负责"该起就起、该停就停"，不再依赖 overlay 进程转发。
     */
    private fun syncExternalMonitorService() {
        if (!settingsRepository.readSnapshot().clipboardBackgroundMonitoring) {
            clipboardMonitorController.stopMonitorServiceFromOutside()
            return
        }
        clipboardMonitorController.startMonitorServiceFromOutside()
    }

    /**
     * 解析当前该用哪个监听模式。
     *
     * - 用户显式选了某个模式：照用；
     * - 「跟随特权模式」：先 Shizuku / Root（非 root 用户照旧首选），后端起不来时退 LSPosed 白名单，
     *   模块也没响应才退标准公开 API。
     */
    private fun resolveClipboardMonitoringMode(): ClipboardMonitoringMode {
        val settings = settingsRepository.readSnapshot()
        // 旧字段 clipboardBackgroundMonitoringMode 只是历史遗留（老版本 UI 直接选具体模式时写的）；
        // 只有它被显式设成具体模式才尊重它，否则一律按新的 channel + capture 解析 ——
        // 否则设置页勾了 Root、监听却仍按旧字段以 Shizuku 启动（真机现象：勾选 Root / 状态显示 Shizuku）。
        val legacy = settings.clipboardBackgroundMonitoringMode
        if (legacy != ClipboardMonitoringMode.FOLLOW_PRIVILEGE) {
            return legacy.effective(settings.privilegeMode)
        }
        if (settings.clipboardMonitoringChannel !=
            com.slideindex.app.settings.ClipboardMonitoringChannel.FOLLOW_PRIVILEGE
        ) {
            return settings.effectiveClipboardMonitoringMode().effective(settings.privilegeMode)
        }
        // 「跟随特权模式」：Shizuku 可能只是**还没就绪**（监听进程刚起/binder 刚断重连），
        // 这时不该立刻降级到别的通道（用户会看到"我选的跟随特权，怎么跑在 LSPosed 上"）。
        // 先等一小会儿再判，等不到才降级。
        runCatching {
            if (settings.privilegeMode == com.slideindex.app.settings.PrivilegeMode.SHIZUKU &&
                !rikka.shizuku.Shizuku.pingBinder()
            ) {
                val deadline = android.os.SystemClock.elapsedRealtime() + SHIZUKU_READY_WAIT_MS
                while (android.os.SystemClock.elapsedRealtime() < deadline &&
                    !rikka.shizuku.Shizuku.pingBinder()
                ) {
                    Thread.sleep(SHIZUKU_READY_POLL_MS)
                }
            }
        }
        val privileged = settings.effectiveClipboardMonitoringMode().effective(settings.privilegeMode)
        if (clipboardMonitorController.isBackendAvailable(privileged)) return privileged
        if (isLsposedModuleResponsive()) return ClipboardMonitoringMode.LSPOSED
        return ClipboardMonitoringMode.STANDARD
    }

    /**
     * 模块可用性：只要曾经响应过、且状态不是「未就绪」就认为可用。
     *
     * 不再设新鲜度上限——否则重启后旧状态过期，「跟随特权模式」就不会退到 LSPosed。
     * 没有记录或明确未就绪时主动探一次（带节流），探到可用就重新同步监听。
     */
    private fun isLsposedModuleResponsive(): Boolean {
        val snapshot = ModuleBridgeStatusStore.read(context)
        if (snapshot.updatedAtMs > 0L &&
            snapshot.state != ModuleHookBridgeContract.STATUS_STATE_NOT_READY
        ) {
            return true
        }
        val now = System.currentTimeMillis()
        if (now - lastModuleProbeAtMs >= MODULE_PROBE_THROTTLE_MS) {
            lastModuleProbeAtMs = now
            ModuleBridgeStatusProbe.probe(context) { status, _ ->
                if (status != ModuleBridgeStatusProbe.Status.NotReady) {
                    syncClipboardMonitoringFromSettings()
                }
            }
        }
        return false
    }

    fun startClipboardListening() {
        restartClipboardMonitoringFromSettings()
    }

    fun stopClipboardListening() {
        clipboardMonitorController.stop()
    }

    fun startScreenshotMonitoring() {
        stopScreenshotMonitoring()
        if (!settingsRepository.readSnapshot().clipboardScreenshotMonitoring) return
        if (!ClipboardPermissionHelper.hasMediaReadPermission(context)) return
        startScreenshotMonitor()
    }

    fun stopScreenshotMonitoring() {
        screenshotMonitor?.stop()
        screenshotMonitor = null
    }

    fun startListening() {
        startClipboardListening()
        startScreenshotMonitoring()
    }

    fun stopListening() {
        stopClipboardListening()
        stopScreenshotMonitoring()
    }

    suspend fun reloadFromDisk() {
        writeMutex.withLock {
            if (indexFile.exists()) {
                val legacy = runCatching {
                    json.decodeFromString<List<ClipboardEntry>>(indexFile.readText())
                }.getOrDefault(emptyList())
                store.deleteAll()
                if (legacy.isNotEmpty()) {
                    store.migrateFromJsonIndex(trimLegacyToConfiguredMax(legacy))
                }
                indexFile.renameTo(File(storageDir, "$INDEX_FILE_NAME.migrated"))
            }
            refreshEntryCountLocked()
            bumpRevisionLocked()
        }
    }

    /** 备份用：整份剪贴板历史（文字 + 图片文件名），图片文件本身在 `files/clipboard/` 目录里。 */
    suspend fun exportRawJson(): String = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            json.encodeToString(store.queryAll())
        }
    }

    /**
     * 恢复用：整表替换并刷新计数/版本。
     *
     * @return 数据能解析并写回时 true。
     */
    suspend fun importRawJson(raw: String): Boolean = withContext(Dispatchers.IO) {
        if (raw.isBlank()) return@withContext false
        val entries = runCatching {
            json.decodeFromString<List<ClipboardEntry>>(raw)
        }.getOrNull() ?: return@withContext false
        writeMutex.withLock {
            store.replaceAll(entries)
            refreshEntryCountLocked()
            bumpRevisionLocked()
        }
        // 旧备份里的收藏还在 `clipboard_widget` 偏好里，且它排在剪贴板历史**之后**恢复
        //（`SettingsBackupExternalStore` 的枚举顺序），此处的 prefs 还没有备份带回来的收藏。
        // 合并交给恢复流程的最后一步（`BackupImportApplier` 调 [mergeLegacyFavoritesFromPrefs]）。
        true
    }

    /**
     * 把旧 `SharedPreferences` 里的收藏并进 `starred` 列（合并后清掉旧键）。
     *
     * 两个时机：启动时的 [migrateLegacyFavoritesIfNeeded]，以及**备份恢复完成之后**——
     * 后者是必需的，因为恢复顺序是"先剪贴板历史（条目表）、后 `clipboard_widget`（旧收藏键）"，
     * 条目表写入时还读不到备份里的收藏。
     */
    suspend fun mergeLegacyFavoritesFromPrefs() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            if (mergeLegacyFavorites() > 0) bumpRevisionLocked()
        }
    }

    suspend fun peekLatestEntry(): ClipboardEntry? = withContext(Dispatchers.IO) {
        store.queryLatest()
    }

    /**
     * 某个筛选下的**完整**条数（不是"已经加载了几页"）。
     *
     * 面板搜索框右侧那个数字用它：剪贴板是分页加载的，用「已加载条数」当总数会随着下滑变大
     * （`docs/capsule-refactor-plan.md` §0.16.4 待办 1）。这里直接问 SQLite。
     */
    /** 按复制时间倒序读取最近文本（占位符 `${clipboard[n]}` 用，不改变面板排序）。 */
    fun recentClipboardTexts(limit: Int): List<String> =
        runCatching { store.queryLatestEntries(limit).map { it.text.trim() } }
            .getOrDefault(emptyList())

    suspend fun countEntries(filter: ClipboardHistoryFilter = ClipboardHistoryFilter.All): Int =
        withContext(Dispatchers.IO) {
            store.count(filter)
        }

    /**
     * 取一页。
     *
     * [filter] 是内容形态筛选；[starredOnly] 是"只看已收藏"这条独立的轴（卡片「收藏」页用），
     * 两者可同时给（取交集），互不改变对方语义。
     */
    suspend fun loadHistoryPage(
        createdBeforeMs: Long? = null,
        limit: Int,
        filter: ClipboardHistoryFilter = ClipboardHistoryFilter.All,
        starredOnly: Boolean = false,
        sourcePackage: String? = null,
    ): ClipboardHistoryPage = withContext(Dispatchers.IO) {
        val pageSize = limit.coerceAtLeast(1)
        val total = store.count(filter, starredOnly, sourcePackage)
        val slice = store.queryPageBefore(createdBeforeMs, pageSize, filter, starredOnly, sourcePackage)
        ClipboardHistoryPage(
            entries = slice,
            totalCount = total,
            hasMore = slice.size == pageSize
        )
    }

    /** 「按来源筛选」的来源列表（按最近一次出现倒序去重）。 */
    suspend fun distinctSourcePackages(): List<String> = withContext(Dispatchers.IO) {
        store.distinctSourcePackages()
    }

    /** @deprecated 使用 keyset [loadHistoryPage]；offset 仅作兼容。 */
    suspend fun loadFloatHistoryPage(offset: Int, limit: Int): ClipboardHistoryPage {
        var cursor: Long? = null
        var skipped = 0
        val target = offset.coerceAtLeast(0)
        val pageSize = limit.coerceAtLeast(1)
        while (skipped < target) {
            val step = minOf(100, target - skipped)
            val page = loadHistoryPage(cursor, step)
            if (page.entries.isEmpty()) {
                return ClipboardHistoryPage(emptyList(), page.totalCount, hasMore = false)
            }
            skipped += page.entries.size
            cursor = page.nextCursor
            if (!page.hasMore) break
        }
        return loadHistoryPage(cursor, pageSize)
    }

    suspend fun searchHistory(query: String, limit: Int = ClipboardHistoryStore.SEARCH_RESULT_LIMIT): List<ClipboardEntry> =
        withContext(Dispatchers.IO) {
            store.search(query, limit)
        }

    // ---- ClipboardHistoryQuery（P1 只读接口）----

    override suspend fun loadPage(
        createdBeforeMs: Long?,
        limit: Int,
        filter: ClipboardHistoryFilter,
    ): ClipboardHistoryPage = loadHistoryPage(createdBeforeMs, limit, filter)

    override suspend fun count(filter: ClipboardHistoryFilter): Int = countEntries(filter)

    override suspend fun search(query: String, limit: Int): List<ClipboardEntry> =
        searchHistory(query, limit)

    override suspend fun peekLatest(): ClipboardEntry? = peekLatestEntry()
    private fun startScreenshotMonitor() {
        if (!ClipboardPermissionHelper.hasMediaReadPermission(context)) return
        screenshotMonitor = ScreenshotMonitor(context) { uri, displayName, mimeType ->
            // 系统/第三方截图也弹一次「已复制」，否则用户截完图完全不知道进了历史；
            // 是否真的弹由 clipboardOverlayEnabled 决定，和普通复制共用同一个开关。
            ingestScreenshot(uri, displayName, mimeType, showOverlay = true)
        }.also { it.start() }
    }

    private fun shouldBlockDisplacingScreenshot(
        payload: ClipboardPayload,
        fromPassiveRefresh: Boolean
    ): Boolean {
        if (!fromPassiveRefresh) return false
        if (payload.hasImageContent()) return false
        if (System.currentTimeMillis() - lastScreenshotIngestAtMs >= SCREENSHOT_TOP_GUARD_MS) return false
        val top = store.queryLatest() ?: return false
        return top.hasImageContent()
    }

    private fun findMatchingEntry(payload: ClipboardPayload): ClipboardEntry? {
        val fingerprint = ClipboardContentEquivalence.fingerprint(payload)
        if (fingerprint.isNotEmpty()) {
            store.findLatestByFingerprint(fingerprint)?.let { return it }
        }
        val contentKey = payload.contentKey()
        store.findLatestByContentKey(contentKey)?.let { return it }
        return null
    }

    private fun promoteExistingPayloadIfNeeded(
        payload: ClipboardPayload,
        fromPassiveRefresh: Boolean = false,
        source: ClipboardSource? = null,
    ) {
        if (shouldBlockDisplacingScreenshot(payload, fromPassiveRefresh)) return
        val existing = findMatchingEntry(payload) ?: return
        scope.launch {
            writeMutex.withLock {
                val match = store.queryById(existing.id) ?: return@withLock
                if (store.queryLatest()?.id == match.id) return@withLock
                promoteExistingEntry(match, source ?: resolveSourceFor(payload))
            }
        }
    }

    /**
     * 把已存在的条目提到最前。
     *
     * @param source 非 null 时顺带**更新来源**（同内容再次复制时用最近一次的信息补全/升级）；
     *   ⚠️ 低精度来源不能覆盖高精度（剪贴板回声会以"本应用/前台应用"的身份再来一次），
     *   判定见 [ClipboardSource.shouldReplaceSourceOf]。
     */
    private fun promoteExistingEntry(existing: ClipboardEntry, source: ClipboardSource? = null) {
        val fingerprint = ClipboardContentEquivalence.fingerprint(existing)
        val contentKey = existing.contentKey()
        val preservedImageNames = existing.resolvedImageFileNames().toSet()
        val matching = collectMatchingEntries(fingerprint, contentKey)
        matching
            .filter { it.id != existing.id }
            .forEach { deleteEntryImagesExceptPreserved(it, preservedImageNames) }
        deleteMatchingRows(fingerprint, contentKey)
        val nextSource = source?.takeIf { it.shouldReplaceSourceOf(existing) }
        val promoted = existing.copy(
            createdAtEpochMs = System.currentTimeMillis(),
            sourcePackage = nextSource?.packageName ?: existing.sourcePackage,
            sourceKind = nextSource?.kind ?: existing.sourceKind,
        )
        store.insert(promoted)
        applyTrimToConfiguredMaxLocked()
        bumpRevisionLocked()
    }

    private fun removeMatchingEntries(payload: ClipboardPayload, fingerprint: String) {
        val contentKey = payload.contentKey()
        collectMatchingEntries(fingerprint, contentKey).forEach { entry ->
            ClipboardImageStore.deleteEntryImages(context, entry)
        }
        deleteMatchingRows(fingerprint, contentKey)
    }

    private fun collectMatchingEntries(fingerprint: String, contentKey: String): List<ClipboardEntry> {
        val byId = linkedMapOf<String, ClipboardEntry>()
        if (fingerprint.isNotEmpty()) {
            store.queryByFingerprint(fingerprint).forEach { byId[it.id] = it }
        }
        if (contentKey.isNotEmpty()) {
            store.queryByContentKey(contentKey).forEach { byId[it.id] = it }
        }
        return byId.values.toList()
    }

    private fun deleteMatchingRows(fingerprint: String, contentKey: String) {
        if (fingerprint.isNotEmpty()) {
            store.deleteByFingerprint(fingerprint)
        }
        if (contentKey.isNotEmpty()) {
            store.deleteByContentKey(contentKey)
        }
    }

    private fun deleteEntryImagesExceptPreserved(entry: ClipboardEntry, preserved: Set<String>) {
        entry.resolvedImageFileNames()
            .filter { it !in preserved }
            .forEach { ClipboardImageStore.delete(context, it) }
    }

    private fun persistPayloadImages(entryId: String, payload: ClipboardPayload): List<String> {
        if (!payload.hasImageContent()) return emptyList()
        val existing = payload.resolvedImageFileNames().filter {
            ClipboardImageStore.imageFile(context, it).exists()
        }
        if (existing.isNotEmpty()) return existing
        return ClipboardImageStore.persistAllFromPayload(context, entryId, payload)
    }

    private fun configuredMaxEntries(): Int =
        settingsRepository.readSnapshot().clipboardHistoryMaxEntries

    private fun applyTrimToConfiguredMaxLocked() {
        val max = configuredMaxEntries()
        if (max < 0) return
        val removed = store.trimToMax(max)
        removed.forEach { entry ->
            ClipboardImageStore.deleteEntryImages(context, entry)
        }
    }

    private fun migrateLegacyJsonIfNeeded(force: Boolean = false) {
        if (!force && store.count() > 0) return
        if (!indexFile.exists()) return
        val legacy = runCatching {
            json.decodeFromString<List<ClipboardEntry>>(indexFile.readText())
        }.getOrDefault(emptyList())
        if (legacy.isEmpty()) return
        if (force) {
            store.deleteAll()
        }
        store.migrateFromJsonIndex(trimLegacyToConfiguredMax(legacy))
        indexFile.renameTo(File(storageDir, "$INDEX_FILE_NAME.migrated"))
    }


    private fun trimLegacyToConfiguredMax(entries: List<ClipboardEntry>): List<ClipboardEntry> {
        val max = configuredMaxEntries()
        if (max < 0) return entries
        if (entries.size <= max) return entries
        val kept = entries.take(max)
        entries.drop(max).forEach { entry ->
            ClipboardImageStore.deleteEntryImages(context, entry)
        }
        return kept
    }

    /**
     * 旧版本把收藏存在 `SharedPreferences`（`ClipboardWidgetPrefs.favorites`）。
     *
     * v7 起 `starred` 列是**唯一真相**：启动时把旧集合一次性并进库，然后清掉旧键。
     * 标记写在 `clipboard_meta`，保证只合并一次 —— 否则用户取消收藏后，下次启动会被旧集合
     * 重新标回收藏。收藏了但条目已被容量裁剪的 id 无处安放，直接丢弃并记日志。
     */
    private fun migrateLegacyFavoritesIfNeeded() {
        val migrated =
            store.readMeta(ClipboardHistoryStore.META_KEY_FAVORITES_MIGRATED) == META_VALUE_TRUE
        if (migrated) return
        mergeLegacyFavorites()
        store.writeMeta(ClipboardHistoryStore.META_KEY_FAVORITES_MIGRATED, META_VALUE_TRUE)
    }

    /**
     * 把旧 prefs 里的收藏并进 `starred` 列，然后清空旧键。
     *
     * 返回真正被标成收藏的条数（旧集合里已被容量裁剪掉的 id 不计入）。
     */
    private fun mergeLegacyFavorites(): Int {
        val legacy = ClipboardWidgetPrefs.favorites(context)
        if (legacy.isEmpty()) {
            ClipboardWidgetPrefs.clearFavorites(context)
            return 0
        }
        val merged = store.setStarred(legacy, true)
        val dropped = legacy.size - merged
        if (dropped > 0) {
            Log.i(TAG, "legacy favorites merged=$merged dropped=$dropped (entries trimmed)")
        }
        ClipboardWidgetPrefs.clearFavorites(context)
        return merged
    }

    /**
     * 取当前前台应用包名（用于「复制那一刻的来源」推断）。
     *
     * 无障碍前台跟踪最及时；服务未连接时退回 OverlayService 的缓存值。
     */
    private fun currentForegroundPackageOrNull(): String? {
        val tracked = runCatching {
            SlideIndexAccessibilityService.currentForegroundPackageName()
        }.getOrNull()
        return (tracked ?: OverlayService.foregroundPackage)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /**
     * 解析一条载荷的来源。
     *
     * 载荷自带显式来源（取词 / 截图）时优先采用；只指定了方式（如 `PICKED`）没给包名时，
     * 用当前前台应用补包名（[ClipboardSourceKind.SELF] 除外，自身写入不记包名）。
     * 否则按「复制那一刻的前台应用」推断：前台是本应用 → SELF，其它 → APP，取不到 → UNKNOWN。
     */
    private fun resolveSourceFor(payload: ClipboardPayload): ClipboardSource {
        val explicitPackage = payload.sourcePackage?.trim()?.takeIf { it.isNotEmpty() }
        val explicitKind = payload.sourceKind
        if (explicitPackage != null || explicitKind != ClipboardSourceKind.UNKNOWN) {
            val packageName = explicitPackage ?: when (explicitKind) {
                ClipboardSourceKind.SELF -> null
                ClipboardSourceKind.PICKED,
                ClipboardSourceKind.SCREENSHOT,
                ClipboardSourceKind.APP,
                -> currentForegroundPackageOrNull()?.takeIf { it != context.packageName }
                ClipboardSourceKind.UNKNOWN -> currentForegroundPackageOrNull()
            }
            return ClipboardSource(packageName, explicitKind)
        }
        val foreground = currentForegroundPackageOrNull() ?: return ClipboardSource.Unknown
        return if (foreground == context.packageName) {
            ClipboardSource(null, ClipboardSourceKind.SELF)
        } else {
            ClipboardSource(foreground, ClipboardSourceKind.APP)
        }
    }

    private fun refreshEntryCount() {
        _entryCount.value = store.count()
    }

    private fun refreshEntryCountLocked() {
        _entryCount.value = store.count()
    }

    private fun bumpRevisionLocked() {
        refreshEntryCountLocked()
        _revision.value = _revision.value + 1L
    }

    companion object {
        private const val TAG = "ClipboardRepo"
        /** `clipboard_meta` 里的布尔真值（与 `ClipboardHistoryStore` 的 meta 约定一致）。 */
        private const val META_VALUE_TRUE = "1"
        private const val DIR_NAME = "clipboard"
        private const val INDEX_FILE_NAME = "history.json"
        private const val SAME_CLIP_DEDUP_MS = 400L
        /** 主动写剪贴板后压制自身回声的窗口（[beginSelfWrite] 用）。 */
        private const val SELF_WRITE_ECHO_WINDOW_MS = 1_500L
        private const val SCREENSHOT_TOP_GUARD_MS = 10_000L
        /** 主动探测模块状态的节流间隔。 */
        private const val MODULE_PROBE_THROTTLE_MS = 30_000L
        /** 「跟随特权」时等 Shizuku 就绪的上限与轮询间隔（避免刚启动就被判定不可用而降级）。 */
        private const val SHIZUKU_READY_WAIT_MS = 3_000L
        private const val SHIZUKU_READY_POLL_MS = 200L
    }
}
