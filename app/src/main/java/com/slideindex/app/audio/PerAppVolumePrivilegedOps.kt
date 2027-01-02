package com.slideindex.app.audio

import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.math.abs

/**
 * 分应用音量的特权实现，只由 Shizuku UserService（UID 2000）/ root 进程调用。
 *
 * 普通应用进程拿到的 AudioPlaybackConfiguration 是匿名化副本：clientUid 被清空、
 * PlayerProxy 也不可用。这里在 shell/root 身份下才能拿到真实 UID 和 PlayerProxy。
 */
internal class PerAppVolumePrivilegedOps {
    private val lock = Any()
    private val packageVolumes = HashMap<String, Float>()
    private val sessionEnhancers = HashMap<Int, LoudnessEnhancer>()
    private var audioManager: AudioManager? = null
    private var callbackContext: Context? = null
    private var playbackCallback: AudioManager.AudioPlaybackCallback? = null

    fun replaceEntries(context: Context?, entries: Array<out String>?) {
        val ctx = context ?: return
        synchronized(lock) {
            packageVolumes.clear()
            entries?.forEach { entry ->
                val sep = entry.indexOf('\t')
                if (sep <= 0) return@forEach
                val pkg = entry.substring(0, sep).trim()
                val volume = entry.substring(sep + 1).toFloatOrNull()?.coerceIn(0f, 2f) ?: return@forEach
                if (pkg.isNotEmpty() && abs(volume - 1f) >= 0.01f) {
                    packageVolumes[pkg] = volume
                }
            }
            ensureCallbackLocked(ctx)
            reapplyLocked(ctx, null)
        }
    }

    fun apply(context: Context?, packageName: String?, volume: Float): Boolean {
        val ctx = context ?: return false
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        val clamped = volume.coerceIn(0f, 2f)
        synchronized(lock) {
            if (abs(clamped - 1f) < 0.01f) {
                packageVolumes.remove(pkg)
            } else {
                packageVolumes[pkg] = clamped
            }
            ensureCallbackLocked(ctx)
            val am = audioManager ?: return false
            val configs = runCatching { am.activePlaybackConfigurations }.getOrNull().orEmpty()
            pruneLocked(configs)
            val pm = ctx.packageManager
            val targetUid = runCatching { pm.getApplicationInfo(pkg, 0).uid }.getOrDefault(-1)
            var applied = false
            for (config in configs) {
                val uid = clientUid(config)
                val packages = if (uid > 10000) {
                    runCatching { pm.getPackagesForUid(uid) }.getOrNull()
                } else {
                    null
                }
                if (uid == targetUid || packages?.contains(pkg) == true) {
                    if (applyConfigLocked(config, clamped)) applied = true
                }
            }
            return applied
        }
    }

    fun queryActivePackages(context: Context?): Array<String> {
        val ctx = context ?: return emptyArray()
        synchronized(lock) {
            ensureCallbackLocked(ctx)
            val am = audioManager ?: return emptyArray()
            val result = linkedSetOf<String>()
            val configs = runCatching { am.activePlaybackConfigurations }.getOrNull().orEmpty()
            pruneLocked(configs)
            val pm = ctx.packageManager
            for (config in configs) {
                val uid = clientUid(config)
                if (uid <= 10000) continue
                val pkg = runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull() ?: continue
                result.add(pkg)
                val saved = packageVolumes[pkg]
                if (saved != null && abs(saved - 1f) >= 0.01f) {
                    applyConfigLocked(config, saved)
                }
            }
            return result.toTypedArray()
        }
    }

    fun clear(context: Context?) {
        val ctx = context
        synchronized(lock) {
            packageVolumes.clear()
            val am = audioManager ?: ctx?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                runCatching {
                    am.activePlaybackConfigurations.forEach { applyConfigLocked(it, 1f) }
                }
            }
            releaseEnhancersLocked()
        }
    }

    fun destroy() {
        synchronized(lock) {
            val am = audioManager
            val cb = playbackCallback
            if (am != null && cb != null) {
                runCatching { am.unregisterAudioPlaybackCallback(cb) }
            }
            playbackCallback = null
            audioManager = null
            callbackContext = null
            releaseEnhancersLocked()
            packageVolumes.clear()
        }
    }

    private fun ensureCallbackLocked(ctx: Context) {
        if (playbackCallback != null) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cb = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
                synchronized(lock) {
                    callbackContext?.let { reapplyLocked(it, configs) }
                }
            }
        }
        val looper = Looper.getMainLooper() ?: Looper.myLooper()
        val registered = if (looper != null) {
            runCatching { am.registerAudioPlaybackCallback(cb, Handler(looper)) }.isSuccess
        } else {
            runCatching { am.registerAudioPlaybackCallback(cb, null) }.isSuccess
        }
        audioManager = am
        callbackContext = ctx.applicationContext ?: ctx
        if (registered) {
            playbackCallback = cb
        }
    }

    private fun reapplyLocked(ctx: Context, configs: List<AudioPlaybackConfiguration>?) {
        val am = audioManager ?: return
        val actual = configs ?: runCatching { am.activePlaybackConfigurations }.getOrNull().orEmpty()
        pruneLocked(actual)
        if (packageVolumes.isEmpty()) return
        val pm = ctx.packageManager
        for (config in actual) {
            val uid = clientUid(config)
            if (uid <= 10000) continue
            val pkg = runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull() ?: continue
            val volume = packageVolumes[pkg]
            if (volume != null && abs(volume - 1f) >= 0.01f) {
                applyConfigLocked(config, volume)
            }
        }
    }

    private fun pruneLocked(configs: List<AudioPlaybackConfiguration>) {
        if (sessionEnhancers.isEmpty()) return
        val activeIds = HashSet<Int>(configs.size)
        configs.forEach { config ->
            val id = sessionId(config)
            if (id != null && id > 0) activeIds.add(id)
        }
        val iterator = sessionEnhancers.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in activeIds) {
                runCatching {
                    entry.value.enabled = false
                    entry.value.release()
                }
                iterator.remove()
            }
        }
    }

    private fun applyConfigLocked(config: AudioPlaybackConfiguration, volume: Float): Boolean {
        return try {
            val proxy = config.javaClass.getMethod("getPlayerProxy").invoke(config) ?: return false
            val setVol = proxy.javaClass.getMethod("setVolume", Float::class.javaPrimitiveType)
            val sessionId = sessionId(config) ?: 0
            if (volume <= 1f) {
                sessionEnhancers.remove(sessionId)?.let {
                    runCatching {
                        it.enabled = false
                        it.release()
                    }
                }
                setVol.invoke(proxy, volume)
            } else {
                setVol.invoke(proxy, 1f)
                if (sessionId > 0) {
                    val gainMb = ((volume - 1f) * 1000f).toInt().coerceIn(0, 1000)
                    val enhancer = sessionEnhancers.getOrPut(sessionId) { LoudnessEnhancer(sessionId) }
                    enhancer.setTargetGain(gainMb)
                    enhancer.enabled = gainMb > 0
                }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "applyConfigVolume failed: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun releaseEnhancersLocked() {
        sessionEnhancers.values.forEach {
            runCatching {
                it.enabled = false
                it.release()
            }
        }
        sessionEnhancers.clear()
    }

    private fun clientUid(config: AudioPlaybackConfiguration): Int =
        runCatching { config.javaClass.getMethod("getClientUid").invoke(config) as? Int ?: -1 }
            .getOrDefault(-1)

    private fun sessionId(config: AudioPlaybackConfiguration): Int? =
        runCatching { config.javaClass.getMethod("getSessionId").invoke(config) as? Int }.getOrNull()
            ?: runCatching {
                config.javaClass.getMethod("getAudioSessionId").invoke(config) as? Int
            }.getOrNull()

    private companion object {
        const val TAG = "PerAppVolumeService"
    }
}
