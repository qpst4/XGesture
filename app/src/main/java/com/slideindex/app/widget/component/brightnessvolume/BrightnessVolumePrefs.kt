package com.slideindex.app.widget.component.brightnessvolume

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 「亮度音量」微件的本地配置。
 *
 * 存储：SharedPreferences `brightness_volume_prefs`，已登记在
 * `SettingsBackupExternalStore.BRIGHTNESS_VOLUME`。
 */
object BrightnessVolumePrefs {

    const val PREFS_NAME = "brightness_volume_prefs"

    private const val KEY_VERTICAL = "vertical"

    private val _verticalFlow = MutableStateFlow<Boolean?>(null)
    val verticalFlow: StateFlow<Boolean?> = _verticalFlow.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isVertical(context: Context): Boolean {
        val cached = _verticalFlow.value
        if (cached != null) return cached
        val value = prefs(context).getBoolean(KEY_VERTICAL, false)
        _verticalFlow.value = value
        return value
    }

    fun setVertical(context: Context, vertical: Boolean) {
        prefs(context).edit().putBoolean(KEY_VERTICAL, vertical).apply()
        _verticalFlow.value = vertical
    }

    fun refreshAfterImport(context: Context) {
        _verticalFlow.value = prefs(context).getBoolean(KEY_VERTICAL, false)
    }
}
