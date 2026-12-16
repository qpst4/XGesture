package com.slideindex.app.link

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesFileSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.slideindex.app.settings.DataStorePreferencesBackupCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicReference

/**
 * 链接分发规则、免分发域名、抓取模式以及雷达偏好的持久化仓库（多进程安全）。
 */
object LinkRuleRepository {

    private const val STORE_NAME = "slide_index_link_dispatch"

    private val KEY_RULES = stringPreferencesKey("link_dispatch_rules_user")
    private val KEY_EXTRACTS = stringPreferencesKey("link_extract_patterns")
    private val KEY_EXEMPTS = stringPreferencesKey("link_exempt_domains")

    val KEY_RADAR_SCREEN_CONTENT = booleanPreferencesKey("link_radar_screen_content")
    val KEY_RADAR_POINTER = booleanPreferencesKey("link_radar_pointer")
    val KEY_OPEN_IN_SMALL_WINDOW = booleanPreferencesKey("link_open_in_small_window")
    val KEY_RADAR_HOVER_HOLD_MS = intPreferencesKey("link_radar_hover_hold_ms")
    val KEY_FALLBACK_BROWSER = stringPreferencesKey("link_fallback_browser")
    val KEY_SELECTOR_TIMER_ENABLED = booleanPreferencesKey("link_selector_timer_enabled")
    val KEY_SELECTOR_TIMER_SECONDS = intPreferencesKey("link_selector_timer_seconds")
    val KEY_BROWSER_ORDER_LIST = stringPreferencesKey("link_browser_order_list")
    val KEY_BROWSER_HIDDEN_LIST = stringPreferencesKey("link_browser_hidden_list")
    /** 剪贴板命中规则时侧边胶囊的位置：贴哪一侧 + 纵向百分比。 */
    val KEY_CAPSULE_ON_RIGHT = booleanPreferencesKey("link_capsule_on_right")
    val KEY_CAPSULE_Y_FRACTION = floatPreferencesKey("link_capsule_y_fraction")

    /** 胶囊消息：总开关 + 外观（尺寸 / 队列间距 / 显示内容）。 */
    val KEY_CAPSULE_ENABLED = booleanPreferencesKey("link_capsule_enabled")
    val KEY_CAPSULE_SIZE_DP = floatPreferencesKey("link_capsule_size_dp")
    val KEY_CAPSULE_SPACING_DP = floatPreferencesKey("link_capsule_spacing_dp")
    val KEY_CAPSULE_DISPLAY = stringPreferencesKey("link_capsule_display")
    val KEY_CAPSULE_DURATION_SECONDS = floatPreferencesKey("link_capsule_duration_seconds")
    val KEY_CAPSULE_ANIMATION = stringPreferencesKey("link_capsule_animation")

    const val DEFAULT_RADAR_HOVER_HOLD_MS = 1000
    const val DEFAULT_SELECTOR_TIMER_SECONDS = 3

    private val dataStoreHolder = AtomicReference<DataStore<Preferences>>()

    private val Context.linkDataStore: DataStore<Preferences>
        get() = dataStoreHolder.get() ?: synchronized(dataStoreHolder) {
            dataStoreHolder.get() ?: MultiProcessDataStoreFactory.create(
                serializer = PreferencesFileSerializer,
                produceFile = { preferencesDataStoreFile(STORE_NAME) }
            ).also { dataStoreHolder.set(it) }
        }

    private val jsonSerializer = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun loadRules(context: Context): List<LinkDispatchRule> {
        val prefs = context.linkDataStore.data.first()
        val json = prefs[KEY_RULES].orEmpty()
        if (json.isEmpty()) return emptyList()
        return runCatching {
            jsonSerializer.decodeFromString<List<LinkDispatchRule>>(json)
        }.getOrDefault(emptyList())
            .migrateLegacyShell()
            .sortedBy { it.priority }
    }

    fun observeRules(context: Context): Flow<List<LinkDispatchRule>> =
        context.linkDataStore.data.map { prefs ->
            val json = prefs[KEY_RULES].orEmpty()
            if (json.isEmpty()) emptyList()
            else runCatching {
                jsonSerializer.decodeFromString<List<LinkDispatchRule>>(json)
            }.getOrDefault(emptyList())
                .migrateLegacyShell()
                .sortedBy { it.priority }
        }

    suspend fun updateRules(context: Context, update: (List<LinkDispatchRule>) -> List<LinkDispatchRule>) {
        context.linkDataStore.edit { prefs ->
            val current = prefs[KEY_RULES]?.let {
                runCatching { jsonSerializer.decodeFromString<List<LinkDispatchRule>>(it) }.getOrNull()
            }.orEmpty()
            val updated = update(current.sortedBy { it.priority })
            prefs[KEY_RULES] = jsonSerializer.encodeToString(updated)
        }
    }

    suspend fun loadExtractPatterns(context: Context): List<LinkExtractPattern> {
        seedBuiltinExtractsIfNeeded(context)
        val prefs = context.linkDataStore.data.first()
        val json = prefs[KEY_EXTRACTS].orEmpty()
        if (json.isEmpty()) return LinkExtractPattern.builtinDefaults()
        return runCatching {
            jsonSerializer.decodeFromString<List<LinkExtractPattern>>(json)
        }.getOrNull() ?: LinkExtractPattern.builtinDefaults()
    }

    fun observeExtractPatterns(context: Context): Flow<List<LinkExtractPattern>> =
        context.linkDataStore.data.map { prefs ->
            val json = prefs[KEY_EXTRACTS].orEmpty()
            if (json.isEmpty()) LinkExtractPattern.builtinDefaults()
            else runCatching {
                jsonSerializer.decodeFromString<List<LinkExtractPattern>>(json)
            }.getOrNull() ?: LinkExtractPattern.builtinDefaults()
        }

    suspend fun updateExtractPatterns(context: Context, update: (List<LinkExtractPattern>) -> List<LinkExtractPattern>) {
        seedBuiltinExtractsIfNeeded(context)
        context.linkDataStore.edit { prefs ->
            val current = prefs[KEY_EXTRACTS]?.let {
                runCatching { jsonSerializer.decodeFromString<List<LinkExtractPattern>>(it) }.getOrNull()
            } ?: LinkExtractPattern.builtinDefaults()
            val updated = update(current)
            prefs[KEY_EXTRACTS] = jsonSerializer.encodeToString(updated)
        }
    }

    suspend fun loadExemptDomains(context: Context): List<LinkExemptDomain> {
        val prefs = context.linkDataStore.data.first()
        val json = prefs[KEY_EXEMPTS].orEmpty()
        if (json.isEmpty()) return emptyList()
        return runCatching {
            jsonSerializer.decodeFromString<List<LinkExemptDomain>>(json)
        }.getOrDefault(emptyList())
    }

    fun observeExemptDomains(context: Context): Flow<List<LinkExemptDomain>> =
        context.linkDataStore.data.map { prefs ->
            val json = prefs[KEY_EXEMPTS].orEmpty()
            if (json.isEmpty()) emptyList()
            else runCatching {
                jsonSerializer.decodeFromString<List<LinkExemptDomain>>(json)
            }.getOrDefault(emptyList())
        }

    suspend fun updateExemptDomains(context: Context, update: (List<LinkExemptDomain>) -> List<LinkExemptDomain>) {
        context.linkDataStore.edit { prefs ->
            val current = prefs[KEY_EXEMPTS]?.let {
                runCatching { jsonSerializer.decodeFromString<List<LinkExemptDomain>>(it) }.getOrNull()
            }.orEmpty()
            val updated = update(current)
            prefs[KEY_EXEMPTS] = jsonSerializer.encodeToString(updated)
        }
    }

    suspend fun snapshot(context: Context): LinkConfigBackup {
        seedBuiltinExtractsIfNeeded(context)
        val prefs = context.linkDataStore.data.first()
        val rules = prefs[KEY_RULES]?.let {
            runCatching { jsonSerializer.decodeFromString<List<LinkDispatchRule>>(it) }.getOrNull()
        }.orEmpty().migrateLegacyShell()
        val exempts = prefs[KEY_EXEMPTS]?.let {
            runCatching { jsonSerializer.decodeFromString<List<LinkExemptDomain>>(it) }.getOrNull()
        }.orEmpty()
        val extracts = prefs[KEY_EXTRACTS]?.let {
            runCatching { jsonSerializer.decodeFromString<List<LinkExtractPattern>>(it) }.getOrNull()
        } ?: LinkExtractPattern.builtinDefaults()
        return LinkConfigBackup(rules = rules, exempts = exempts, extracts = extracts)
    }

    suspend fun importConfig(context: Context, incoming: LinkConfigBackup): LinkImportResult {
        seedBuiltinExtractsIfNeeded(context)
        var result = LinkImportResult(0, 0, 0)
        context.linkDataStore.edit { prefs ->
            val curRules = prefs[KEY_RULES]?.let {
                runCatching { jsonSerializer.decodeFromString<List<LinkDispatchRule>>(it) }.getOrNull()
            }.orEmpty().migrateLegacyShell()
            val curExempts = prefs[KEY_EXEMPTS]?.let {
                runCatching { jsonSerializer.decodeFromString<List<LinkExemptDomain>>(it) }.getOrNull()
            }.orEmpty()
            val curExtracts = prefs[KEY_EXTRACTS]?.let {
                runCatching { jsonSerializer.decodeFromString<List<LinkExtractPattern>>(it) }.getOrNull()
            } ?: LinkExtractPattern.builtinDefaults()

            val (merged, added) = LinkConfigCodec.merge(curRules, curExempts, curExtracts, incoming)
            prefs[KEY_RULES] = jsonSerializer.encodeToString(merged.rules)
            prefs[KEY_EXEMPTS] = jsonSerializer.encodeToString(merged.exempts)
            prefs[KEY_EXTRACTS] = jsonSerializer.encodeToString(merged.extracts)
            result = added
        }
        return result
    }

    suspend fun isRadarScreenContentEnabled(context: Context): Boolean =
        context.linkDataStore.data.first()[KEY_RADAR_SCREEN_CONTENT] ?: true

    fun observeRadarScreenContent(context: Context): Flow<Boolean> =
        context.linkDataStore.data.map { it[KEY_RADAR_SCREEN_CONTENT] ?: true }

    suspend fun setRadarScreenContentEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_RADAR_SCREEN_CONTENT] = enabled }
    }

    suspend fun isRadarPointerEnabled(context: Context): Boolean =
        context.linkDataStore.data.first()[KEY_RADAR_POINTER] ?: true

    fun observeRadarPointer(context: Context): Flow<Boolean> =
        context.linkDataStore.data.map { it[KEY_RADAR_POINTER] ?: true }

    suspend fun setRadarPointerEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_RADAR_POINTER] = enabled }
    }

    suspend fun isOpenInSmallWindowEnabled(context: Context): Boolean =
        context.linkDataStore.data.first()[KEY_OPEN_IN_SMALL_WINDOW] ?: true

    fun observeOpenInSmallWindow(context: Context): Flow<Boolean> =
        context.linkDataStore.data.map { it[KEY_OPEN_IN_SMALL_WINDOW] ?: true }

    suspend fun setOpenInSmallWindowEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_OPEN_IN_SMALL_WINDOW] = enabled }
    }

    /**
     * 悬浮球指针停留在链接上时，保持显示雷达横幅的时长（毫秒）；0 表示始终保持横幅、不自动变黄切换为取词。
     */
    suspend fun getRadarHoverHoldMs(context: Context): Int =
        context.linkDataStore.data.first()[KEY_RADAR_HOVER_HOLD_MS] ?: DEFAULT_RADAR_HOVER_HOLD_MS

    fun observeRadarHoverHoldMs(context: Context): Flow<Int> =
        context.linkDataStore.data.map { it[KEY_RADAR_HOVER_HOLD_MS] ?: DEFAULT_RADAR_HOVER_HOLD_MS }

    suspend fun setRadarHoverHoldMs(context: Context, holdMs: Int) {
        context.linkDataStore.edit { it[KEY_RADAR_HOVER_HOLD_MS] = holdMs }
    }

    suspend fun getFallbackBrowser(context: Context): String? =
        context.linkDataStore.data.first()[KEY_FALLBACK_BROWSER]?.takeIf { it.isNotBlank() }

    fun observeFallbackBrowser(context: Context): Flow<String?> =
        context.linkDataStore.data.map { it[KEY_FALLBACK_BROWSER]?.takeIf { pkg -> pkg.isNotBlank() } }

    suspend fun setFallbackBrowser(context: Context, packageName: String?) {
        context.linkDataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) {
                prefs.remove(KEY_FALLBACK_BROWSER)
            } else {
                prefs[KEY_FALLBACK_BROWSER] = packageName
            }
        }
    }

    suspend fun isSelectorTimerEnabled(context: Context): Boolean =
        context.linkDataStore.data.first()[KEY_SELECTOR_TIMER_ENABLED] ?: false

    fun observeSelectorTimerEnabled(context: Context): Flow<Boolean> =
        context.linkDataStore.data.map { it[KEY_SELECTOR_TIMER_ENABLED] ?: false }

    suspend fun setSelectorTimerEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_SELECTOR_TIMER_ENABLED] = enabled }
    }

    suspend fun getSelectorTimerSeconds(context: Context): Int =
        context.linkDataStore.data.first()[KEY_SELECTOR_TIMER_SECONDS] ?: DEFAULT_SELECTOR_TIMER_SECONDS

    fun observeSelectorTimerSeconds(context: Context): Flow<Int> =
        context.linkDataStore.data.map { it[KEY_SELECTOR_TIMER_SECONDS] ?: DEFAULT_SELECTOR_TIMER_SECONDS }

    suspend fun setSelectorTimerSeconds(context: Context, seconds: Int) {
        context.linkDataStore.edit { it[KEY_SELECTOR_TIMER_SECONDS] = seconds }
    }

    suspend fun getBrowserOrderList(context: Context): List<String> {
        val json = context.linkDataStore.data.first()[KEY_BROWSER_ORDER_LIST].orEmpty()
        return if (json.isEmpty()) emptyList() else runCatching { jsonSerializer.decodeFromString<List<String>>(json) }.getOrDefault(emptyList())
    }

    suspend fun setBrowserOrderList(context: Context, order: List<String>) {
        context.linkDataStore.edit { it[KEY_BROWSER_ORDER_LIST] = jsonSerializer.encodeToString(order) }
    }

    suspend fun getBrowserHiddenList(context: Context): List<String> {
        val json = context.linkDataStore.data.first()[KEY_BROWSER_HIDDEN_LIST].orEmpty()
        return if (json.isEmpty()) emptyList() else runCatching { jsonSerializer.decodeFromString<List<String>>(json) }.getOrDefault(emptyList())
    }

    suspend fun setBrowserHiddenList(context: Context, hidden: List<String>) {
        context.linkDataStore.edit { it[KEY_BROWSER_HIDDEN_LIST] = jsonSerializer.encodeToString(hidden) }
    }

    /** 备份用：整个 DataStore 的键值表（规则、抓取、免分发、雷达、兜底浏览器、选择器、浏览器排序）。 */
    suspend fun exportBackupJson(context: Context): String =
        DataStorePreferencesBackupCodec.export(context.linkDataStore.data.first())

    /** 恢复用：整份替换，保证规则顺序、雷达偏好、浏览器排序都回到备份那一刻。 */
    suspend fun importBackupJson(context: Context, raw: String) {
        DataStorePreferencesBackupCodec.import(context.linkDataStore, raw)
    }

    private suspend fun seedBuiltinExtractsIfNeeded(context: Context) {
        val prefs = context.linkDataStore.data.first()
        if (prefs[KEY_EXTRACTS].isNullOrEmpty()) {
            context.linkDataStore.edit { p ->
                if (p[KEY_EXTRACTS].isNullOrEmpty()) {
                    p[KEY_EXTRACTS] = jsonSerializer.encodeToString(LinkExtractPattern.builtinDefaults())
                }
            }
        }
    }

    // 胶囊动画的四个新参数（其余键定义在文件上方的胶囊分区里）。
    val KEY_CAPSULE_STAGGER_MS = intPreferencesKey("link_capsule_stagger_ms")
    val KEY_CAPSULE_DIRECTION = stringPreferencesKey("link_capsule_direction")
    val KEY_CAPSULE_EXIT_MODE = stringPreferencesKey("link_capsule_exit_mode")
    val KEY_CAPSULE_DAMPING = floatPreferencesKey("link_capsule_damping")
    val KEY_CAPSULE_MAX_ITEMS = intPreferencesKey("link_capsule_max_items")
    val KEY_CAPSULE_DISMISS_OUTSIDE = booleanPreferencesKey("link_capsule_dismiss_outside")
    val KEY_CAPSULE_HIDE_UNMATCHED = booleanPreferencesKey("link_capsule_hide_unmatched")
    val KEY_CAPSULE_NOTIFY = booleanPreferencesKey("link_capsule_notify")
    val KEY_CAPSULE_ANIM_MS = intPreferencesKey("link_capsule_animation_ms")
    val KEY_CAPSULE_LONG_PRESS = booleanPreferencesKey("link_capsule_long_press")
    val KEY_CAPSULE_LONG_PRESS_MS = intPreferencesKey("link_capsule_long_press_ms")

    suspend fun readCapsulePosition(context: Context): Pair<Boolean, Float> {
        val prefs = context.linkDataStore.data.first()
        val onRight = prefs[KEY_CAPSULE_ON_RIGHT] ?: true
        val fraction = (prefs[KEY_CAPSULE_Y_FRACTION] ?: 0.5f).coerceIn(0f, 1f)
        return onRight to fraction
    }

    suspend fun writeCapsulePosition(context: Context, onRightEdge: Boolean, yFraction: Float) {
        context.linkDataStore.edit { prefs ->
            prefs[KEY_CAPSULE_ON_RIGHT] = onRightEdge
            prefs[KEY_CAPSULE_Y_FRACTION] = yFraction.coerceIn(0f, 1f)
        }
    }

    suspend fun readCapsuleSettings(context: Context): LinkCapsuleSettings {
        val prefs = context.linkDataStore.data.first()
        return LinkCapsuleSettings(
            enabled = prefs[KEY_CAPSULE_ENABLED] ?: true,
            sizeDp = (prefs[KEY_CAPSULE_SIZE_DP] ?: LinkCapsuleLimits.DEFAULT_SIZE_DP)
                .coerceIn(LinkCapsuleLimits.MIN_SIZE_DP, LinkCapsuleLimits.MAX_SIZE_DP),
            spacingDp = (prefs[KEY_CAPSULE_SPACING_DP] ?: LinkCapsuleLimits.DEFAULT_SPACING_DP)
                .coerceIn(LinkCapsuleLimits.MIN_SPACING_DP, LinkCapsuleLimits.MAX_SPACING_DP),
            display = LinkCapsuleDisplay.fromStorageKey(prefs[KEY_CAPSULE_DISPLAY]),
            dismissSeconds = (prefs[KEY_CAPSULE_DURATION_SECONDS]
                ?: LinkCapsuleLimits.DEFAULT_DURATION_SECONDS)
                .coerceIn(
                    LinkCapsuleLimits.MIN_DURATION_SECONDS,
                    LinkCapsuleLimits.MAX_DURATION_SECONDS,
                ),
            animation = LinkCapsuleAnimation.fromStorageKey(prefs[KEY_CAPSULE_ANIMATION]),
            staggerMs = (prefs[KEY_CAPSULE_STAGGER_MS]
                ?: LinkCapsuleLimits.DEFAULT_STAGGER_MS).coerceIn(
                LinkCapsuleLimits.MIN_STAGGER_MS,
                LinkCapsuleLimits.MAX_STAGGER_MS,
            ),
            direction = LinkCapsuleAnimationDirection.fromStorageKey(prefs[KEY_CAPSULE_DIRECTION]),
            exitMode = LinkCapsuleExitMode.fromStorageKey(prefs[KEY_CAPSULE_EXIT_MODE]),
            damping = (prefs[KEY_CAPSULE_DAMPING] ?: LinkCapsuleLimits.DEFAULT_DAMPING)
                .coerceIn(LinkCapsuleLimits.MIN_DAMPING, LinkCapsuleLimits.MAX_DAMPING),
            maxItems = (prefs[KEY_CAPSULE_MAX_ITEMS] ?: LinkCapsuleLimits.DEFAULT_MAX_ITEMS)
                .coerceIn(LinkCapsuleLimits.MIN_MAX_ITEMS, LinkCapsuleLimits.MAX_MAX_ITEMS),
            dismissOnTouchOutside = prefs[KEY_CAPSULE_DISMISS_OUTSIDE] ?: true,
            hideWhenUnmatched = prefs[KEY_CAPSULE_HIDE_UNMATCHED] ?: false,
            notifyEnabled = prefs[KEY_CAPSULE_NOTIFY] ?: false,
            animationDurationMs = (prefs[KEY_CAPSULE_ANIM_MS]
                ?: LinkCapsuleLimits.DEFAULT_ANIMATION_MS).coerceIn(
                LinkCapsuleLimits.MIN_ANIMATION_MS,
                LinkCapsuleLimits.MAX_ANIMATION_MS,
            ),
            longPressEnabled = prefs[KEY_CAPSULE_LONG_PRESS] ?: false,
            longPressMs = (prefs[KEY_CAPSULE_LONG_PRESS_MS]
                ?: LinkCapsuleLimits.DEFAULT_LONG_PRESS_MS).coerceIn(
                LinkCapsuleLimits.MIN_LONG_PRESS_MS,
                LinkCapsuleLimits.MAX_LONG_PRESS_MS,
            ),
        )
    }

    fun observeCapsuleSettings(context: Context): Flow<LinkCapsuleSettings> =
        context.linkDataStore.data.map { prefs ->
            LinkCapsuleSettings(
                enabled = prefs[KEY_CAPSULE_ENABLED] ?: true,
                sizeDp = (prefs[KEY_CAPSULE_SIZE_DP] ?: LinkCapsuleLimits.DEFAULT_SIZE_DP)
                    .coerceIn(LinkCapsuleLimits.MIN_SIZE_DP, LinkCapsuleLimits.MAX_SIZE_DP),
                spacingDp = (prefs[KEY_CAPSULE_SPACING_DP] ?: LinkCapsuleLimits.DEFAULT_SPACING_DP)
                    .coerceIn(LinkCapsuleLimits.MIN_SPACING_DP, LinkCapsuleLimits.MAX_SPACING_DP),
                display = LinkCapsuleDisplay.fromStorageKey(prefs[KEY_CAPSULE_DISPLAY]),
                dismissSeconds = (prefs[KEY_CAPSULE_DURATION_SECONDS]
                    ?: LinkCapsuleLimits.DEFAULT_DURATION_SECONDS)
                    .coerceIn(
                        LinkCapsuleLimits.MIN_DURATION_SECONDS,
                        LinkCapsuleLimits.MAX_DURATION_SECONDS,
                    ),
                animation = LinkCapsuleAnimation.fromStorageKey(prefs[KEY_CAPSULE_ANIMATION]),
                maxItems = (prefs[KEY_CAPSULE_MAX_ITEMS] ?: LinkCapsuleLimits.DEFAULT_MAX_ITEMS)
                    .coerceIn(LinkCapsuleLimits.MIN_MAX_ITEMS, LinkCapsuleLimits.MAX_MAX_ITEMS),
                dismissOnTouchOutside = prefs[KEY_CAPSULE_DISMISS_OUTSIDE] ?: true,
                hideWhenUnmatched = prefs[KEY_CAPSULE_HIDE_UNMATCHED] ?: false,
                notifyEnabled = prefs[KEY_CAPSULE_NOTIFY] ?: false,
                animationDurationMs = (prefs[KEY_CAPSULE_ANIM_MS]
                    ?: LinkCapsuleLimits.DEFAULT_ANIMATION_MS).coerceIn(
                    LinkCapsuleLimits.MIN_ANIMATION_MS,
                    LinkCapsuleLimits.MAX_ANIMATION_MS,
                ),
                longPressEnabled = prefs[KEY_CAPSULE_LONG_PRESS] ?: false,
                longPressMs = (prefs[KEY_CAPSULE_LONG_PRESS_MS]
                    ?: LinkCapsuleLimits.DEFAULT_LONG_PRESS_MS).coerceIn(
                    LinkCapsuleLimits.MIN_LONG_PRESS_MS,
                    LinkCapsuleLimits.MAX_LONG_PRESS_MS,
                ),
            staggerMs = (prefs[KEY_CAPSULE_STAGGER_MS]
                ?: LinkCapsuleLimits.DEFAULT_STAGGER_MS).coerceIn(
                LinkCapsuleLimits.MIN_STAGGER_MS,
                LinkCapsuleLimits.MAX_STAGGER_MS,
            ),
            direction = LinkCapsuleAnimationDirection.fromStorageKey(prefs[KEY_CAPSULE_DIRECTION]),
            exitMode = LinkCapsuleExitMode.fromStorageKey(prefs[KEY_CAPSULE_EXIT_MODE]),
            damping = (prefs[KEY_CAPSULE_DAMPING] ?: LinkCapsuleLimits.DEFAULT_DAMPING)
                .coerceIn(LinkCapsuleLimits.MIN_DAMPING, LinkCapsuleLimits.MAX_DAMPING),
            )
        }

    suspend fun setCapsuleEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_CAPSULE_ENABLED] = enabled }
    }

    suspend fun setCapsuleSizeDp(context: Context, value: Float) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_SIZE_DP] = value.coerceIn(
                LinkCapsuleLimits.MIN_SIZE_DP,
                LinkCapsuleLimits.MAX_SIZE_DP,
            )
        }
    }

    suspend fun setCapsuleSpacingDp(context: Context, value: Float) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_SPACING_DP] = value.coerceIn(
                LinkCapsuleLimits.MIN_SPACING_DP,
                LinkCapsuleLimits.MAX_SPACING_DP,
            )
        }
    }

    suspend fun setCapsuleDisplay(context: Context, display: LinkCapsuleDisplay) {
        context.linkDataStore.edit { it[KEY_CAPSULE_DISPLAY] = display.storageKey }
    }

    suspend fun setCapsuleDismissSeconds(context: Context, seconds: Float) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_DURATION_SECONDS] = seconds.coerceIn(
                LinkCapsuleLimits.MIN_DURATION_SECONDS,
                LinkCapsuleLimits.MAX_DURATION_SECONDS,
            )
        }
    }

    suspend fun setCapsuleAnimation(context: Context, animation: LinkCapsuleAnimation) {
        context.linkDataStore.edit { it[KEY_CAPSULE_ANIMATION] = animation.storageKey }
    }

    suspend fun setCapsuleStaggerMs(context: Context, ms: Int) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_STAGGER_MS] = ms.coerceIn(
                LinkCapsuleLimits.MIN_STAGGER_MS,
                LinkCapsuleLimits.MAX_STAGGER_MS,
            )
        }
    }

    suspend fun setCapsuleDirection(context: Context, direction: LinkCapsuleAnimationDirection) {
        context.linkDataStore.edit { it[KEY_CAPSULE_DIRECTION] = direction.storageKey }
    }

    suspend fun setCapsuleExitMode(context: Context, mode: LinkCapsuleExitMode) {
        context.linkDataStore.edit { it[KEY_CAPSULE_EXIT_MODE] = mode.storageKey }
    }

    suspend fun setCapsuleMaxItems(context: Context, value: Int) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_MAX_ITEMS] = value.coerceIn(
                LinkCapsuleLimits.MIN_MAX_ITEMS,
                LinkCapsuleLimits.MAX_MAX_ITEMS,
            )
        }
    }

    suspend fun setCapsuleDismissOnTouchOutside(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_CAPSULE_DISMISS_OUTSIDE] = enabled }
    }

    suspend fun setCapsuleHideWhenUnmatched(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_CAPSULE_HIDE_UNMATCHED] = enabled }
    }

    suspend fun setCapsuleAnimationDurationMs(context: Context, ms: Int) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_ANIM_MS] = ms.coerceIn(
                LinkCapsuleLimits.MIN_ANIMATION_MS,
                LinkCapsuleLimits.MAX_ANIMATION_MS,
            )
        }
    }

    suspend fun setCapsuleLongPressEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_CAPSULE_LONG_PRESS] = enabled }
    }

    suspend fun setCapsuleLongPressMs(context: Context, ms: Int) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_LONG_PRESS_MS] = ms.coerceIn(
                LinkCapsuleLimits.MIN_LONG_PRESS_MS,
                LinkCapsuleLimits.MAX_LONG_PRESS_MS,
            )
        }
    }

    suspend fun setCapsuleNotifyEnabled(context: Context, enabled: Boolean) {
        context.linkDataStore.edit { it[KEY_CAPSULE_NOTIFY] = enabled }
    }

    suspend fun setCapsuleDamping(context: Context, damping: Float) {
        context.linkDataStore.edit {
            it[KEY_CAPSULE_DAMPING] = damping.coerceIn(
                LinkCapsuleLimits.MIN_DAMPING,
                LinkCapsuleLimits.MAX_DAMPING,
            )
        }
    }

}
