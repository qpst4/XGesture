package com.slideindex.app.overlay

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 悬浮窗模糊的**唯一决策点**：用户总开关 × 系统跨窗模糊能力。
 *
 * 覆盖范围只有两条路：
 * - A：面板内 backdrop（`LocalFrostedGlassBackdrop` / `LocalFrostedGlassDrawable` / 小组件面板的反射实现）；
 * - B：窗口级跨窗模糊（`FLAG_BLUR_BEHIND` + `setBlurBehindRadius`）。
 *
 * **不含**壁纸/截图模糊——那是"把壁纸抠出来自己糊"，与跨窗模糊是两套语义。
 *
 * 调用点只表达意图（我要多强、单项开关是否允许），能不能糊一律问这里；关闭或系统不支持时
 * 由各入口降级为实色底，**不允许**塌成一块半透明 tint。
 *
 * 读设置的 Compose 版本（`rememberOverlayBlurEnabled`）留在 `:app`：它要依赖 DI 门面，
 * 而这一层只做纯决策。
 */
object OverlayBlurGate {

    /** Android 16 起系统 BackgroundBlurDrawable$Aggregator 存在 positionLost 空数组 NPE。 */
    private const val SYSTEM_BLUR_DRAWABLE_UNSAFE_SDK = 36

    /**
     * 系统模糊能力的「代次」。
     *
     * `WindowManager.isCrossWindowBlurEnabled` 没有监听接口，而省电模式 / ROM 策略会中途改变它。
     * 这里用一个 Compose 快照状态记录代次：读取 [isSystemBlurEnabled] 的组合会订阅它，
     * 外部（省电模式广播）调 [bumpSystemBlurRevision] 后，相关浮层会在下次组合时重新求值。
     */
    private var systemBlurRevision by mutableLongStateOf(0L)

    /** 系统模糊能力可能变了（省电模式切换等）。只能在主线程调用。 */
    fun bumpSystemBlurRevision() {
        systemBlurRevision++
    }

    /** 纯决策：用户总开关关掉、或系统不支持跨窗模糊，都不许糊。 */
    fun isBlurAllowed(userEnabled: Boolean, systemBlurEnabled: Boolean): Boolean =
        userEnabled && systemBlurEnabled

    /** 系统此刻是否支持跨窗模糊（部分 ROM / 省电模式会返回 false）。 */
    fun isSystemBlurEnabled(windowManager: WindowManager?): Boolean {
        // 读取快照状态：让调用方的组合在代次变化时重组（不要挪进 remember）。
        @Suppress("UNUSED_VARIABLE")
        val revision = systemBlurRevision
        return runCatching { windowManager?.isCrossWindowBlurEnabled == true }.getOrDefault(false)
    }

    fun canBlur(windowManager: WindowManager?, userEnabled: Boolean): Boolean =
        isBlurAllowed(userEnabled, isSystemBlurEnabled(windowManager))

    /**
     * 高频创建/销毁的浮层能否安全使用系统 `BackgroundBlurDrawable`（反射 `createBackgroundBlurDrawable`）。
     *
     * Android 16（API 36，实测 nubia CN_PQ82A04 / BQ2A.250705.001）存在系统缺陷：
     * 窗口销毁时 RenderThread 上 `RenderNode::destroyHardwareResources` →
     * `BackgroundBlurDrawable$1.positionLost` → `Aggregator.getBlurRegionsForFrameLocked`
     * 会对 null 的 `BlurRegion[]` 取 length 抛 NPE；随后 libhwui 的
     * `CallStaticBooleanMethodV` 带着 pending exception 触发 ART CheckJNI `SIGABRT`，
     * 直接杀掉整个进程（应用崩溃处理器抓不到）。快速连续触发快捷轮盘时，
     * 每次呼出新建 8 层模糊 drawable、收回即销毁窗口，会稳定命中该时序竞态。
     *
     * 此类高频浮层在 API 36+ 一律不使用系统模糊 drawable，只保留色调 + 羽化层，
     * 避免向系统 Aggregator 注册任何 BlurRegion。等厂商/后续 Android 版本修复后可放开。
     */
    fun isHighFrequencyOverlayBlurDrawableSafe(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt < SYSTEM_BLUR_DRAWABLE_UNSAFE_SDK

    /**
     * 不许糊时把半径归零，供"半径 > 0 即开模糊"的既有调用点直接使用。
     */
    fun effectiveBlurRadiusDp(userEnabled: Boolean, radiusDp: Int): Int =
        if (userEnabled) radiusDp else 0
}

/**
 * 读取全局模糊开关（Compose 侧）。
 *
 * 设置还没就绪（宿主拿不到依赖、或首帧尚未 collect 到）时按默认「开启」处理，
 * 与设置项默认值一致，避免启动瞬间闪一下实色面板。
 *
 * 数据来自 [OverlayHostRuntime.overlayBlurEnabledFlow]：`:app` 在启动时把设置仓库的流接进来，
 * 模块自己不依赖 DI / DataStore。
 */
@Composable
fun rememberOverlayBlurEnabled(): Boolean {
    val context = LocalContext.current
    val flow: Flow<Boolean>? = remember(context) {
        OverlayHostRuntime.overlayBlurEnabledFlow?.invoke(context)
    }
    if (flow == null) return true
    val enabled by remember(flow) { flow.distinctUntilChanged() }.collectAsState(initial = true)
    return enabled
}