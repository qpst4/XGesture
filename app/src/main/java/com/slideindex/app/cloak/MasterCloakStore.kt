package com.slideindex.app.cloak

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MasterCloakConfig(
    val cloaked: Boolean = false,
    val pauseOverlays: Boolean = true,
    val companionA11yServices: Set<String> = emptySet(),
    /** 进入隐身前记录的「原本已开启」服务列表，用于退出隐身时精确恢复。 */
    val snapshotEnabledServices: Set<String> = emptySet(),
    val snapshotSelfEnabled: Boolean = false,
)

/**
 * 一键隐身 / 银行风控避嫌模式的配置与状态存储。
 */
object MasterCloakStore {
    internal const val PREFS_NAME = "master_cloak_prefs"

    private const val KEY_CLOAKED = "cloaked"
    private const val KEY_PAUSE_OVERLAYS = "pause_overlays"
    private const val KEY_COMPANION_SERVICES = "companion_a11y_services"
    private const val KEY_SNAPSHOT_SERVICES = "snapshot_enabled_services"
    private const val KEY_SNAPSHOT_SELF = "snapshot_self_enabled"

    private val _state = MutableStateFlow(MasterCloakConfig())
    val state: StateFlow<MasterCloakConfig> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(context: Context): MasterCloakConfig {
        if (!loaded) reload(context)
        return _state.value
    }

    fun reload(context: Context): MasterCloakConfig {
        val p = prefs(context)
        val cfg = MasterCloakConfig(
            cloaked = p.getBoolean(KEY_CLOAKED, false),
            pauseOverlays = p.getBoolean(KEY_PAUSE_OVERLAYS, true),
            companionA11yServices = p.getStringSet(KEY_COMPANION_SERVICES, emptySet())
                ?.toSet().orEmpty(),
            snapshotEnabledServices = p.getStringSet(KEY_SNAPSHOT_SERVICES, emptySet())
                ?.toSet().orEmpty(),
            snapshotSelfEnabled = p.getBoolean(KEY_SNAPSHOT_SELF, false),
        )
        loaded = true
        _state.value = cfg
        return cfg
    }

    fun update(context: Context, transform: (MasterCloakConfig) -> MasterCloakConfig): MasterCloakConfig {
        val next = transform(read(context))
        prefs(context).edit()
            .putBoolean(KEY_CLOAKED, next.cloaked)
            .putBoolean(KEY_PAUSE_OVERLAYS, next.pauseOverlays)
            .putStringSet(KEY_COMPANION_SERVICES, next.companionA11yServices)
            .putStringSet(KEY_SNAPSHOT_SERVICES, next.snapshotEnabledServices)
            .putBoolean(KEY_SNAPSHOT_SELF, next.snapshotSelfEnabled)
            .apply()
        loaded = true
        _state.value = next
        return next
    }
}
