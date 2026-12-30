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

    /**
     * 高频浮层禁用系统 `BackgroundBlurDrawable` 的 SDK 下限（仅 API >= 此值才禁用）。
     *
     * SIGABRT 已在窗口层根治（见 [needsDeferredBlurRetire]：让启用模糊的浮层窗口
     * 至少活过 Aggregator 首帧 RT 回调再 detach），因此这里默认全版本放行。
     * 保留常量作为应急旋钮：若将来某 ROM 复现同类崩溃，把它改回 36 即可临时降级。
     */
    private const val SYSTEM_BLUR_DRAWABLE_UNSAFE_SDK = Int.MAX_VALUE

    /** Android 16 起 Aggregator 的 positionLost 空数组 NPE 需要延迟退休窗口规避。 */
    private const val BLUR_RETIRE_MIN_SDK = 36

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
     * 高频创建/销毁的浮层能否使用系统 `BackgroundBlurDrawable`（反射 `createBackgroundBlurDrawable`）。
     *
     * 历史风险：Android 16（API 36，实测 nubia CN_PQ82A04 / BQ2A.250705.001）存在系统缺陷：
     * 窗口销毁时 RenderThread 上 `RenderNode::destroyHardwareResources` →
     * `BackgroundBlurDrawable$1.positionLost` → `Aggregator.getBlurRegionsForFrameLocked`
     * 会对 null 的 `BlurRegion[]` 取 length 抛 NPE；随后 libhwui 的
     * `CallStaticBooleanMethodV` 带着 pending exception 触发 ART CheckJNI `SIGABRT`，
     * 直接杀掉整个进程（应用崩溃处理器抓不到）。
     *
     * 根因（AOSP android16-release `BackgroundBlurDrawable.java`）：Aggregator 的
     * `mLastFrameNumber = 0`、`mLastFrameBlurRegions = null`；窗口在首帧 RT 回调
     * （`registerRtFrameCallback`）执行前销毁时，`positionLost(0)` 命中
     * `mLastFrameNumber == frameNumber`，把 null 数组以 `forceUpdate = true` 传进
     * `getBlurRegionsForFrameLocked` 并访问 `.length`。
     *
     * 现已由窗口层根治：启用模糊的浮层在 [needsDeferredBlurRetire] 为 true 时延迟
     * detach，保证至少完成首帧 RT 回调，因此不再需要按 SDK 禁用系统模糊。
     */
    fun isHighFrequencyOverlayBlurDrawableSafe(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt < SYSTEM_BLUR_DRAWABLE_UNSAFE_SDK

    /**
     * 销毁启用系统模糊的浮层时是否必须延迟 detach（先不可见、不拦触摸，等首帧 RT 回调完成再摘窗）。
     *
     * 只有 [blurEnabled] 且 API >= 36 才需要：未启用模糊时没有 `BackgroundBlurDrawable`
     * 注册 position listener，可立即摘窗，不影响快速连续触发的响应速度。
     */
    fun needsDeferredBlurRetire(
        blurEnabled: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Boolean = blurEnabled && sdkInt >= BLUR_RETIRE_MIN_SDK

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