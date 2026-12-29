package com.slideindex.app.audio

import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.LoudnessEnhancer
import android.media.session.MediaSessionManager
import android.util.Log
import com.slideindex.app.service.SlideIndexAccessibilityService
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * 分应用音量与响度放大引擎（Clean-Room 实现）。
 *
 * - 0%–100%：通过 `AudioPlaybackConfiguration` 反射 `IPlayer.setVolume` 衰减单应用播放流；
 * - 100%–200%：通过 `LoudnessEnhancer` 按 dB 增益放大（若 ROM 暴露音频 session ID）；
 * - 同时合并活跃 MediaSession 与已保存自定义音量的包名，确保小窗/画中画播放器也可调节。
 */
object PerAppVolumeEngine {
    private const val TAG = "PerAppVolumeEngine"

    data class ActiveAudioApp(
        val packageName: String,
        val label: String,
        val volume: Float,
        val hasLiveSession: Boolean,
    )

    private val enhancers = ConcurrentHashMap<Int, LoudnessEnhancer>()

    fun listActiveApps(context: Context): List<ActiveAudioApp> {
        val appCtx = context.applicationContext
        val ownPkg = appCtx.packageName
        val ignored = setOf(ownPkg, "com.android.systemui", "android")
        val pm = appCtx.packageManager
        val livePackages = linkedSetOf<String>()

        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            runCatching {
                am.activePlaybackConfigurations.forEach { cfg ->
                    val pkg = resolvePackage(appCtx, cfg)
                    if (!pkg.isNullOrBlank() && pkg !in ignored) {
                        livePackages.add(pkg)
                    }
                }
            }
        }

        val msm = appCtx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        if (msm != null) {
            runCatching {
                msm.getActiveSessions(null).forEach { controller ->
                    val pkg = controller.packageName
                    if (pkg.isNotBlank() && pkg !in ignored) {
                        livePackages.add(pkg)
                    }
                }
            }
        }

        SlideIndexAccessibilityService.currentForegroundPackage()
            ?.takeIf { it.isNotBlank() && it !in ignored }
            ?.let { fgPkg ->
                if (livePackages.isEmpty()) {
                    livePackages.add(fgPkg)
                }
            }

        val allPackages = linkedSetOf<String>()
        allPackages.addAll(livePackages)
        allPackages.addAll(PerAppVolumeStore.allCustom(appCtx).keys.filter { it !in ignored })

        return allPackages.map { pkg ->
            val label = runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(pkg)
            ActiveAudioApp(
                packageName = pkg,
                label = label,
                volume = PerAppVolumeStore.get(appCtx, pkg),
                hasLiveSession = pkg in livePackages,
            )
        }
    }

    fun setAppVolume(context: Context, packageName: String, volume: Float): Float {
        val appCtx = context.applicationContext
        val clamped = PerAppVolumeStore.set(appCtx, packageName, volume)
        applyToActiveSessions(appCtx, packageName, clamped)
        return clamped
    }

    fun resetAll(context: Context) {
        val appCtx = context.applicationContext
        val previous = PerAppVolumeStore.allCustom(appCtx).keys.toList()
        PerAppVolumeStore.resetAll(appCtx)
        previous.forEach { pkg -> applyToActiveSessions(appCtx, pkg, 1f) }
        releaseAllEnhancers()
    }

    private fun applyToActiveSessions(context: Context, targetPkg: String, volume: Float) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val configs = runCatching { am.activePlaybackConfigurations }.getOrNull().orEmpty()
        configs.forEach { cfg ->
            val pkg = resolvePackage(context, cfg) ?: return@forEach
            if (pkg != targetPkg) return@forEach
            val playerVolume = volume.coerceIn(0f, 1f)
            runCatching {
                val getPlayer = cfg.javaClass.getMethod("getPlayerProxy")
                val proxy = getPlayer.invoke(cfg) ?: return@runCatching
                val setVolume = proxy.javaClass.getMethod("setVolume", Float::class.javaPrimitiveType)
                setVolume.invoke(proxy, playerVolume)
            }.onFailure {
                Log.d(TAG, "setVolume proxy unavailable for $targetPkg: ${it.javaClass.simpleName}")
            }
            val sessionId = runCatching {
                val method = cfg.javaClass.getMethod("getAudioSessionId")
                method.invoke(cfg) as? Int
            }.getOrNull() ?: 0
            if (sessionId > 0) {
                applyLoudnessBoost(sessionId, volume)
            }
        }
    }

    private fun applyLoudnessBoost(sessionId: Int, volume: Float) {
        if (volume <= 1.01f) {
            enhancers.remove(sessionId)?.let { enhancer ->
                runCatching {
                    enhancer.setTargetGain(0)
                    enhancer.enabled = false
                    enhancer.release()
                }
            }
            return
        }
        val gainMb = (2000.0 * log10(volume.coerceIn(1f, 2f).toDouble())).roundToInt()
            .coerceIn(0, 600)
        runCatching {
            val enhancer = enhancers.getOrPut(sessionId) { LoudnessEnhancer(sessionId) }
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = true
        }.onFailure {
            Log.d(TAG, "LoudnessEnhancer failed for session=$sessionId: ${it.message}")
        }
    }

    private fun resolvePackage(context: Context, cfg: AudioPlaybackConfiguration): String? {
        val uid = runCatching {
            val method = cfg.javaClass.getMethod("getClientUid")
            method.invoke(cfg) as? Int
        }.getOrNull() ?: return null
        if (uid <= 0) return null
        return runCatching {
            context.packageManager.getPackagesForUid(uid)?.firstOrNull()
        }.getOrNull()
    }

    fun releaseAllEnhancers() {
        enhancers.values.forEach { enhancer ->
            runCatching {
                enhancer.setTargetGain(0)
                enhancer.enabled = false
                enhancer.release()
            }
        }
        enhancers.clear()
    }
}
