package com.slideindex.app.shizuku

import android.content.Context
import android.os.Build
import android.util.Log
import com.slideindex.app.gesture.XiaomiMiniWindowPosition
import com.slideindex.app.util.TaskExclusions
import com.slideindex.app.util.TaskManagerUtil

/**
 * 小米私有「迷你小窗」：
 * `service call activity_task <code> i32 <taskId> i32 <position> s16 "" s16 "null"`。
 *
 * 事务码优先反射 `IActivityTaskManager$Stub` 的两个字段，失败兜底一墨验证过的 138。
 * 位置码 1=左上、2=右上；AUTO 用触发点横向半屏判断。
 */
object MiuiMiniWindowOps {

    private const val TAG = "MiuiMiniWindow"
    private const val FALLBACK_TRANSACTION = 138

    fun isXiaomiDevice(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        return manufacturer.contains("xiaomi") || brand.contains("xiaomi") ||
            manufacturer.contains("redmi") || brand.contains("redmi") ||
            manufacturer.contains("poco") || brand.contains("poco")
    }

    fun launchForeground(
        context: Context,
        position: XiaomiMiniWindowPosition,
        triggerRawX: Float?,
    ): Boolean {
        if (!isXiaomiDevice()) {
            Log.w(TAG, "not a Xiaomi device")
            return false
        }
        val task = SystemRecentsAccess.frontTask() ?: return false
        if (TaskExclusions.shouldSkipFreeWindow(task.packageName, context.packageName)) {
            Log.w(TAG, "excluded package=${task.packageName}")
            return false
        }
        val screenWidth = context.resources.displayMetrics.widthPixels
        val positionCode = when (position) {
            XiaomiMiniWindowPosition.LEFT_TOP -> 1
            XiaomiMiniWindowPosition.RIGHT_TOP -> 2
            XiaomiMiniWindowPosition.AUTO -> if (triggerRawX != null && triggerRawX < screenWidth / 2f) {
                1
            } else {
                2
            }
        }
        val command = "service call activity_task ${transactionCode()} " +
            "i32 ${task.taskId} i32 $positionCode s16 \"\" s16 \"null\""
        Log.i(TAG, "launch taskId=${task.taskId} pkg=${task.packageName} position=$positionCode command=$command")
        val result = TaskManagerUtil.runShellCommandLine(command = command, useRoot = false)
        val failed = !result.success ||
            result.output.contains("Exception", ignoreCase = true) ||
            result.output.contains("Error", ignoreCase = true)
        if (failed) {
            Log.e(TAG, "mini window failed: ${result.output}")
        }
        return !failed
    }

    private fun transactionCode(): Int {
        runCatching {
            val clazz = Class.forName("android.app.IActivityTaskManager\$Stub")
            listOf(
                "TRANSACTION_launchMiniFreeFormWindowVersion2",
                "TRANSACTION_launchMiniFreeFormWindow",
            ).forEach { name ->
                runCatching {
                    val field = clazz.getDeclaredField(name)
                    field.isAccessible = true
                    return field.getInt(null)
                }
            }
        }.onFailure { Log.w(TAG, "reflect transaction code failed", it) }
        return FALLBACK_TRANSACTION
    }
}
