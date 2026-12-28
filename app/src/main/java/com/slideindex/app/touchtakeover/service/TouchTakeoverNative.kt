package com.slideindex.app.touchtakeover.service

import android.content.Context
import android.util.Log
import com.slideindex.app.shizuku.ShizukuUserServiceHost
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

/**
 * 自研原生触摸接管库（`libxgesture_touch_takeover.so`）JNI 入口。
 *
 * 仅在特权用户服务进程（Shizuku shell / Root 守护进程）内加载调用。
 */
internal object TouchTakeoverNative {
    private const val TAG = "TouchTakeoverNative"
    private const val LIB_NAME = "xgesture_touch_takeover"
    private const val LIB_FILE_NAME = "libxgesture_touch_takeover.so"

    const val GATE_FLAG_DIRECT_CAPTURE = 0x00004000
    const val GATE_TARGET_SHIFT = 16

    @Volatile
    private var loaded = false

    @Volatile
    private var loadError: String? = null

    fun ensureLoaded(context: Context? = null): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true

            // 1. Shizuku 常规路径：java.library.path 已指向 APK nativeLibraryDir
            if (tryLoad("loadLibrary") { System.loadLibrary(LIB_NAME) }) {
                return true
            }

            // 2. Context.nativeLibraryDir 与 CLASSPATH APK 同级 lib/arm64 目录（Root 常见路径）
            val candidates = LinkedHashSet<File>()
            context?.applicationInfo?.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { dir ->
                candidates += File(dir, LIB_FILE_NAME)
            }
            val classPath = System.getProperty("java.class.path") ?: ""
            val apkFiles = ArrayList<File>()
            for (part in classPath.split(':')) {
                val f = File(part)
                if (part.endsWith(".apk") && f.exists()) {
                    apkFiles += f
                    f.parentFile?.let { parent ->
                        candidates += File(parent, "lib/arm64/$LIB_FILE_NAME")
                        candidates += File(parent, "lib/arm64-v8a/$LIB_FILE_NAME")
                    }
                }
            }
            for (candidate in candidates) {
                if (candidate.exists() && candidate.canRead()) {
                    if (tryLoad("load(${candidate.absolutePath})") { System.load(candidate.absolutePath) }) {
                        return true
                    }
                }
            }

            // 3. 兜底：从 CLASSPATH APK 解压到带版本号的临时路径，避免覆盖安装复用旧 .so
            val extracted = File("/data/local/tmp/lib${LIB_NAME}_v${ShizukuUserServiceHost.SERVICE_BUILD}.so")
            val extractResult = runCatching {
                if (!extracted.exists() || extracted.length() == 0L) {
                    var found = false
                    for (apk in apkFiles) {
                        ZipFile(apk).use { zip ->
                            val entry = zip.getEntry("lib/arm64-v8a/$LIB_FILE_NAME")
                            if (entry != null) {
                                zip.getInputStream(entry).use { input ->
                                    FileOutputStream(extracted).use { output ->
                                        input.copyTo(output)
                                    }
                                }
                                extracted.setReadable(true, false)
                                extracted.setExecutable(true, false)
                                found = true
                            }
                        }
                        if (found) break
                    }
                }
                if (extracted.exists() && extracted.length() > 0L) {
                    System.load(extracted.absolutePath)
                    loaded = true
                    loadError = null
                    Log.i(TAG, "Loaded $LIB_FILE_NAME from extracted ${extracted.absolutePath}")
                    true
                } else {
                    loadError = "so-not-found-in-apk(cp=$classPath)"
                    false
                }
            }
            return extractResult.getOrElse { error ->
                loadError = "${error.javaClass.simpleName}: ${error.message}"
                Log.e(TAG, "Failed to load $LIB_FILE_NAME: $loadError")
                false
            }
        }
    }

    private inline fun tryLoad(label: String, loader: () -> Unit): Boolean =
        try {
            loader()
            loaded = true
            loadError = null
            Log.i(TAG, "Loaded $LIB_FILE_NAME via $label")
            true
        } catch (error: Throwable) {
            loadError = "$label failed: ${error.javaClass.simpleName}: ${error.message}"
            false
        }

    fun lastLoadError(): String? = loadError

    @JvmStatic external fun nativeBeginSession(): Long

    @JvmStatic external fun nativeRun(
        devicePaths: Array<String>,
        outFd: Int,
        relayRequired: Boolean,
        session: Long,
    ): Int

    @JvmStatic external fun nativeStop()

    @JvmStatic external fun nativeConfigureTouchGate(
        session: Long,
        configGen: Long,
        gates: IntArray,
        panelMinX: Int,
        panelMinY: Int,
        panelRangeX: Int,
        panelRangeY: Int,
        screenW: Int,
        screenH: Int,
        rotation: Int,
        edgeX: Int,
        edgeY: Int,
    ): Boolean

    @JvmStatic external fun nativeCommitTouchGate(session: Long, ownerGen: Long, flag: Int): Boolean

    @JvmStatic external fun nativeReleaseTouchGate(
        session: Long,
        ownerGen: Long,
        expectedPointers: Int,
    ): Boolean

    @JvmStatic external fun nativeGetTouchGateStatus(session: Long, ownerGen: Long): Int

    @JvmStatic external fun nativeSetForwarding(
        session: Long,
        ownerGen: Long,
        forward: Boolean,
    ): Boolean

    @JvmStatic external fun nativeSetRelayRegistered(session: Long, registered: Boolean)

    @JvmStatic external fun nativeSetGrabAllowed(allowed: Boolean)

    @JvmStatic external fun nativeIsGrabbed(): Boolean

    @JvmStatic external fun nativeOwnerCurrent(session: Long, ownerGen: Long): Boolean

    @JvmStatic external fun nativeAckConsumer(session: Long, ownerGen: Long, checkpoint: Long)

    @JvmStatic external fun nativeFailConsumer(session: Long, ownerGen: Long)

    @JvmStatic external fun nativePrepareInputCancellation(session: Long, ownerGen: Long): Int

    @JvmStatic external fun nativeCancelForwardedTouch(session: Long, ownerGen: Long): Boolean

    @JvmStatic external fun nativeGetDiagnostics(): String
}
