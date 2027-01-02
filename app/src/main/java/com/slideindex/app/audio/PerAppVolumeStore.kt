package com.slideindex.app.audio

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * 分应用音量（0%–100%）偏好持久化。
 */
object PerAppVolumeStore {
    internal const val PREFS_NAME = "per_app_volume_prefs"
    private const val KEY_PREFIX = "vol_"

    private val cache = ConcurrentHashMap<String, Float>()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(context: Context, packageName: String): Float {
        cache[packageName]?.let { return it }
        val raw = prefs(context).getFloat(KEY_PREFIX + packageName, 1f).coerceIn(0f, 1f)
        cache[packageName] = raw
        return raw
    }

    fun set(context: Context, packageName: String, volume: Float): Float {
        val clamped = volume.coerceIn(0f, 1f)
        cache[packageName] = clamped
        val editor = prefs(context).edit()
        if (abs(clamped - 1f) < 0.01f) {
            editor.remove(KEY_PREFIX + packageName)
        } else {
            editor.putFloat(KEY_PREFIX + packageName, clamped)
        }
        editor.apply()
        return clamped
    }

    fun resetAll(context: Context) {
        cache.clear()
        prefs(context).edit().clear().apply()
    }

    fun allCustom(context: Context): Map<String, Float> {
        val all = prefs(context).all
        return buildMap {
            all.forEach { (k, v) ->
                if (k.startsWith(KEY_PREFIX) && v is Float) {
                    val volume = v.coerceIn(0f, 1f)
                    if (abs(volume - 1f) >= 0.01f) {
                        val pkg = k.removePrefix(KEY_PREFIX)
                        put(pkg, volume)
                    }
                }
            }
        }
    }

    fun refreshAfterImport() {
        cache.clear()
    }
}
