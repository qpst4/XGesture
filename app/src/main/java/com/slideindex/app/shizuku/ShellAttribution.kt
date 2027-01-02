package com.slideindex.app.shizuku

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Process
import android.util.Log

/**
 * Shizuku UserService 的 AudioEffect 归属修复。
 *
 * Android 16 的 AudioFlinger 会校验 AttributionSource 中的 UID 与包名是否匹配。
 * UID 2000 的 UserService 默认归属包名是 `android`，与 UID 不匹配，创建
 * LoudnessEnhancer 会直接以 EX_SECURITY 失败。这里把当前应用 Context 的归属
 * 改为 UID 2000 对应的 `com.android.shell`。
 */
internal object ShellAttribution {
    private const val TAG = "ShellAttribution"
    private const val SHELL_UID = 2000
    internal const val SHELL_PACKAGE_NAME = "com.android.shell"

    internal fun packageNameForUid(uid: Int): String? =
        if (uid == SHELL_UID) SHELL_PACKAGE_NAME else null

    fun installIfShellUid(context: Context?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val packageName = packageNameForUid(Process.myUid()) ?: return
        val source = AttributionSource.Builder(Process.myUid())
            .setPackageName(packageName)
            .build()
        patchContextAttribution(context, source)
        val currentApplication = currentApplication()
        patchContextAttribution(currentApplication, source)
        val applied = runCatching {
            currentApplication?.attributionSource?.packageName == packageName ||
                context?.attributionSource?.packageName == packageName
        }.getOrDefault(false)
        if (applied) {
            Log.i(TAG, "Shell attribution installed for uid=${Process.myUid()}")
        } else {
            Log.w(TAG, "Shell attribution not applied for uid=${Process.myUid()}")
        }
    }

    private fun currentApplication(): Context? =
        runCatching {
            val activityThread = Class.forName("android.app.ActivityThread")
            activityThread.getMethod("currentApplication").invoke(null) as? Context
        }.getOrNull()

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun patchContextAttribution(context: Context?, source: AttributionSource) {
        var current = context
        var depth = 0
        while (current != null && depth < 10) {
            var cls: Class<*>? = current.javaClass
            while (cls != null && cls != Any::class.java) {
                try {
                    val field = cls.getDeclaredField("mAttributionSource")
                    field.isAccessible = true
                    field.set(current, source)
                } catch (_: NoSuchFieldException) {
                } catch (error: Exception) {
                    Log.w(TAG, "patch attribution failed on ${cls.name}", error)
                }
                cls = cls.superclass
            }
            current = (current as? ContextWrapper)?.baseContext
            depth++
        }
    }
}
