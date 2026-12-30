package com.slideindex.app.overlay.quickwheel

import com.slideindex.app.overlay.overlayHostContext

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.QuickWheelAnchorMode
import com.slideindex.app.gesture.QuickWheelLaunchShape
import com.slideindex.app.overlay.OverlayBlurGate
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.layout.QuickWheelAdaptiveScreen
import com.slideindex.app.overlay.layout.QuickWheelLayoutEngine
import com.slideindex.app.overlay.layout.QuickWheelShape
import com.slideindex.app.util.PermissionHelper
import com.slideindex.app.util.TaskExclusions
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.IconPlateMode
import com.slideindex.app.settings.QuickWheel
import com.slideindex.app.settings.QuickWheelLaunchMode
import com.slideindex.app.settings.QuickWheelSlot
import com.slideindex.app.settings.opensSomething
import com.slideindex.app.settings.withQuickWheelLaunchMode
import com.slideindex.app.settings.withoutLaunchWindowMode
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

/**
 * 「快捷轮盘」浮层宿主（Compose）。
 *
 * 由手势动作 [com.slideindex.app.gesture.GestureAction.QuickWheel] 触发，
 * 或由配置页「轮盘预览」以草稿数据直接呼出。轮盘为**驻留式**：点容器执行动作后收起，点空白处收起。
 */
@SuppressLint("StaticFieldLeak")
object QuickWheelOverlayWindow {
    private const val TAG = "QuickWheelOverlay"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var attachment = com.slideindex.app.overlay.WindowAttachment("quick-wheel")
    private var activeParams: WindowManager.LayoutParams? = null
    private var activeWindowManager: WindowManager? = null

    /** 当前窗口是否启用了系统 BackgroundBlurDrawable（决定是否走延迟退休）。 */
    private var activeBlurEnabled = false

    /**
     * 启用模糊的窗口摘除前必须存活的最短时间（ms）：
     * `BackgroundBlurDrawable$Aggregator` 需要一次 pre-draw + 一次 RT frame callback
     * 才会把 `mLastFrameBlurRegions` 从 null 初始化为非空数组；100ms ≈ 6 帧 @60Hz，
     * 即便 120Hz 或负载偏高也足够覆盖，期间窗口已透明且不可触摸，用户无感。
     */
    private const val BLUR_RETIRE_DELAY_MS = 100L

    private var activeExecutor: com.slideindex.app.overlay.panels.GestureActionRunner? = null
    private var activeSettings: AppSettings = AppSettings()

    /** 本应用包名：容器选了"始终小窗"时用于硬排除判定（桌面 / 系统界面 / 自身 → 仍全屏）。 */
    private var activeSelfPackage: String = ""

    /** 持续触发：手指由边滑手势会话接管，浮层窗口不接收触摸。 */
    private var externalTracking = false

    /** 持续触发：由内容层注册的外部移动 / 抬起回调。 */
    private var externalMoveHandler: ((Float, Float) -> Unit)? = null
    private var externalUpHandler: ((Float, Float) -> Unit)? = null

    /**
     * 当前窗口的**代次**：每次 [dismiss] / 每次成功呼出都会 +1。
     *
     * 存在的理由：[dismiss] 在非主线程调用时会 `post` 到主线程；[onDismiss] 也来自内容层回调。
     * 这些延迟执行体如果无条件收起，就会把"这段时间里刚呼出的新窗口"一起关掉
     * （实测表现：轮盘闪一下就自己消失）。所以延迟体只在自己那一代仍是当前代时才生效。
     */
    @Volatile
    private var session = 0

    val isShowing: Boolean get() = composeView != null

    /**
     * 手势触发：按 [wheelId] 取已保存的轮盘（空串取第一个）。
     *
     * @param shape 动作绑定处选定的呼出形态；[QuickWheelLaunchShape.DEFAULT] 时沿用轮盘自身形态。
     */
    fun show(
        context: Context,
        settings: AppSettings,
        wheelId: String,
        anchorRawX: Float,
        anchorRawY: Float,
        actionExecutor: com.slideindex.app.overlay.panels.GestureActionRunner,
        externalTracking: Boolean = false,
        shape: QuickWheelLaunchShape = QuickWheelLaunchShape.DEFAULT,
        /** 动作绑定处手动固定的**一级圆形**扇区；`null`（默认）= 按触发位置自适应求解。 */
        manualSectorMask: Int? = null,
        /** 圆心锚点：按下的位置（默认）/ 触发时的位置 / 触钮中心。 */
        anchorMode: QuickWheelAnchorMode = QuickWheelAnchorMode.TOUCH_DOWN,
        /** 手指**按下点**（raw 坐标）；`null` = 取不到（外部调用 / 快捷方式），退回 [anchorRawX]。 */
        touchDownRawX: Float? = null,
        touchDownRawY: Float? = null,
        /** 触钮 capture 条带中心（raw）；`null` = 非手势入口 / 取不到几何，按锚点优先级回退。 */
        triggerCenterRawX: Float? = null,
        triggerCenterRawY: Float? = null,
    ): Boolean {
        // 始终以「最新设置快照」为准：调用方（手势会话）传入的 settings 可能是旧快照，
        // 会出现"预览已改、调用仍是旧配置"，甚至取不到轮盘而不显示。
        val latestSettings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot
            ?.invoke(context)
        val effective = latestSettings ?: settings
        val resolved = resolveWheel(effective, wheelId) ?: resolveWheel(settings, wheelId) ?: run {
            Log.w(TAG, "show: 没有可用的轮盘配置（wheelId='$wheelId'）")
            return false
        }
        // 动作绑定处选定的形态优先；DEFAULT 才用轮盘自身形态。
        val wheel = applyLaunchShape(resolved, shape)
        Log.i(
            TAG,
            "show wheelId='$wheelId' shape=$shape callerWheels=${settings.launcher.quickWheels.size} " +
                "snapshotWheels=${latestSettings?.launcher?.quickWheels?.size ?: -1} " +
                "resolved=${wheel.id.take(8)} slots=${wheel.slots.size} " +
                "configured=${wheel.primaryActionCount} " +
                "primaryShape=${wheel.primaryShape} " +
                "iconSizeDp=${wheel.primaryStyle.iconSizeDp} " +
                "manualSector=${manualSectorMask ?: "auto"}",
        )
        return showInternal(
            context = context,
            settings = effective,
            wheel = wheel,
            anchorRawX = anchorRawX,
            anchorRawY = anchorRawY,
            actionExecutor = actionExecutor,
            externalTracking = externalTracking,
            // 真实手势呼出：圆形中心容器全透明不显示（其动作仍可命中触发）。
            showCenter = false,
            // 真实手势呼出：扇区 / 矩形基准角按"触发点 + 屏幕空间"自适应求解。
            adaptivePlacement = true,
            // 动作绑定处手动固定的一级圆形扇区（null = 自动）。
            primarySectorMaskOverride = manualSectorMask,
            // 圆心锚点（按下的位置 / 触发时的位置 / 触钮中心）。
            anchorMode = anchorMode,
            touchDownRawX = touchDownRawX,
            touchDownRawY = touchDownRawY,
            triggerCenterRawX = triggerCenterRawX,
            triggerCenterRawY = triggerCenterRawY,
        )
    }

    /**
     * 按动作绑定的形态覆盖一级 / 二级轮盘形态。
     *
     * `copy(shape=…).normalized()` 会把 `primaryStyle` / `secondaryStyle` 同步为对应形态的那套参数，
     * 因此圆形 / 矩形各自的调参都能被沿用。未指定的一级（`FOLLOW`）保持轮盘自身配置不动——
     * 旧值 [QuickWheelLaunchShape.CIRCLE] / [QuickWheelLaunchShape.RECT] 就是"只覆盖一级"。
     */
    private fun applyLaunchShape(wheel: QuickWheel, shape: QuickWheelLaunchShape): QuickWheel {
        val primary = shape.primaryLevel.toWheelShapeOrNull()
        val secondary = shape.secondaryLevel.toWheelShapeOrNull()
        if (primary == null && secondary == null) return wheel
        return wheel.copy(
            primaryShape = primary ?: wheel.primaryShape,
            secondaryShape = secondary ?: wheel.secondaryShape,
        ).normalized()
    }

    /** 把呼出形态按级拆解成引擎形态；`null` = 该级跟随轮盘自身配置（`com.slideindex.app.ui`）。 */

    /** 配置页「轮盘预览」：直接用草稿轮盘呼出。 */
    fun showPreview(
        context: Context,
        settings: AppSettings,
        wheel: QuickWheel,
        anchorRawX: Float,
        anchorRawY: Float,
        actionExecutor: com.slideindex.app.overlay.panels.GestureActionRunner,
    ): Boolean = showInternal(
        context = context,
        settings = settings,
        wheel = wheel,
        anchorRawX = anchorRawX,
        anchorRawY = anchorRawY,
        actionExecutor = actionExecutor,
        externalTracking = false,
        // 配置页预览：显示中心大圆，便于查看与试玩中心动作。
        showCenter = true,
        // 配置页预览不做自适应：按"扇区测试选择"渲染在它的理论位置上（锚点由调用方给出）。
        adaptivePlacement = false,
    )

    private fun showInternal(
        context: Context,
        settings: AppSettings,
        wheel: QuickWheel,
        anchorRawX: Float,
        anchorRawY: Float,
        actionExecutor: com.slideindex.app.overlay.panels.GestureActionRunner,
        externalTracking: Boolean,
        showCenter: Boolean,
        adaptivePlacement: Boolean,
        /** 手动固定的一级圆形扇区（`null` = 自适应求解；动作页"空环"即 null）。 */
        primarySectorMaskOverride: Int? = null,
        /** 圆心锚点：按下的位置（默认）/ 触发时的位置 / 触钮中心。 */
        anchorMode: QuickWheelAnchorMode = QuickWheelAnchorMode.TOUCH_DOWN,
        /** 手指按下点（raw）；`null` = 取不到，退回 [anchorRawX] / [anchorRawY]。 */
        touchDownRawX: Float? = null,
        touchDownRawY: Float? = null,
        /** 触钮 capture 条带中心（raw）；`null` = 取不到，按锚点优先级回退。 */
        triggerCenterRawX: Float? = null,
        triggerCenterRawY: Float? = null,
    ): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            // ⚠️ 等待期间主线程可能已经 dismiss()（手势会话结束 / dismissAllPanels）。
            // 那时这次呼出必须作废：否则下面仍会 addView，而 composeView 等字段已被清空，
            // 结果是"窗口留在屏幕上、再没有任何人能移除它"，且 isShowing 永远是 true。
            val expected = session
            var result = false
            val latch = java.util.concurrent.CountDownLatch(1)
            mainHandler.post {
                // 快速连续触发时调用线程会排着队等主线程；哪怕 showInternal 意外抛异常，
                // 也必须放行 latch，否则调用方会白等满 500ms，连续触发下堆积成卡顿 / ANR。
                try {
                    result = if (session != expected) {
                        Log.i(TAG, "show: 等待主线程期间窗口已被收起，作废本次呼出")
                        false
                    } else {
                        showInternal(
                            context = context,
                            settings = settings,
                            wheel = wheel,
                            anchorRawX = anchorRawX,
                            anchorRawY = anchorRawY,
                            actionExecutor = actionExecutor,
                            externalTracking = externalTracking,
                            showCenter = showCenter,
                            adaptivePlacement = adaptivePlacement,
                            primarySectorMaskOverride = primarySectorMaskOverride,
                            anchorMode = anchorMode,
                            touchDownRawX = touchDownRawX,
                            touchDownRawY = touchDownRawY,
                            triggerCenterRawX = triggerCenterRawX,
                            triggerCenterRawY = triggerCenterRawY,
                        )
                    }
                } catch (t: Throwable) {
                    // 浮层显示失败不应把主线程（进而整个 App）带崩。
                    Log.e(TAG, "show: 主线程呼出失败", t)
                    result = false
                } finally {
                    latch.countDown()
                }
            }
            runCatching { latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS) }
            return result
        }

        dismiss()
        // dismiss() 之后 session 就是"这一次呼出"的代号；本函数在主线程上是同步跑完的，
        // 中途不会再有人改它，记下来给 onDismiss / 延迟回调核对"要关的是不是我"。
        val mySession = session
        this.externalTracking = externalTracking
        if (wheel.slots.isEmpty() && !wheel.centerSlot.isConfigured) {
            Log.w(TAG, "show: 轮盘为空，忽略")
            return false
        }

        val hostContext = overlayHostContext() ?: context
        val wm = hostContext.getSystemService(WindowManager::class.java) ?: return false
        val metrics = hostContext.resources.displayMetrics
        val density = if (metrics.density > 0f) metrics.density else 1f
        val screenWidthPx = metrics.widthPixels.toFloat()
        val screenHeightPx = metrics.heightPixels.toFloat()

        // ⚠️ 锚点 = 调用方给的触发点（真实呼出 = 触发动作那一帧的手指位置；配置页预览 = 该扇区的"理论位置"）。
        // 以前这里会把轮盘强行摆到屏幕正中，导致"轮盘出现的位置和触发动作对不上、还容易缺容器"。
        // 圆心锚点：
        // - TOUCH_DOWN（默认）：手指**按下**的位置 —— 边缘触钮本来就在屏边，等于"从触钮长出来"；
        //   位置稳定，不随滑动距离 / 触发模式（即时、松手）漂移；
        // - FOLLOW_FINGER：动作**触发那一帧**的手指位置 —— 滑得越远圆心越靠内，圆盘更完整。
        // - TRIGGER_CENTER：本次命中触钮的 capture 条带中心 —— 与手指落点、滑动距离、触发模式
        //   都无关，位置绝对固定；多触钮时各取自己那一条的中心。
        // 取不到按下点 / 条带中心时（外部调用 / 快捷方式 / 语音）按优先级回退到当前触发点。
        val (anchorX, anchorY) = resolveWheelAnchor(
            mode = anchorMode,
            triggerX = anchorRawX,
            triggerY = anchorRawY,
            touchDownX = touchDownRawX,
            touchDownY = touchDownRawY,
            triggerCenterX = triggerCenterRawX,
            triggerCenterY = triggerCenterRawY,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
        )
        // 真实呼出：扇区（圆形）/ 网格基准角（矩形）按"锚点 + 所有容器都在屏内"自适应求解。
        val adaptive = if (adaptivePlacement) {
            QuickWheelAdaptiveScreen(
                widthPx = screenWidthPx,
                heightPx = screenHeightPx,
                marginPx = QuickWheelLayoutEngine.ADAPTIVE_MARGIN_DP * density,
            )
        } else {
            null
        }
        // 配置页预览（一级非自适应）：**二级仍按屏幕求解** —— 一级保持"所见即所得"（用户配的扇区），
        // 二级与真机一致（锚点 = 被展开的父容器中心，保证二级容器都在屏内）。
        val secondaryAdaptive = if (adaptivePlacement) {
            null
        } else {
            QuickWheelAdaptiveScreen(
                widthPx = screenWidthPx,
                heightPx = screenHeightPx,
                marginPx = QuickWheelLayoutEngine.ADAPTIVE_MARGIN_DP * density,
            )
        }

        // 背景模糊：不再走窗口级 FLAG_BLUR_BEHIND（那会把整屏糊掉），而是和「快速启动器」等面板
        // 一样，在内容层用 BackgroundBlurDrawable 画在**指定区域**上 —— 见 QuickWheelBackdropDim。
        // 必须在这里算好：下面的 setContent 要用它。
        val blurDp = OverlayBlurGate.effectiveBlurRadiusDp(
            settings.overlayBlurEnabled,
            QuickWheelLayoutEngine.clampBackdropBlurDp(wheel.backdropBlurDp),
        )
        // ⚠️ 系统 BackgroundBlurDrawable$Aggregator 在部分版本的窗口销毁 positionLost
        // 回调里对 null BlurRegion[] 取 length 抛 NPE，进而被 CheckJNI 放大成 SIGABRT；
        // 是否放行由 OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe 统一裁决
        // （SIGABRT 已由 dismiss 的延迟退休根治，全版本放行系统模糊）。
        val blurRadiusPx = if (blurDp > 0 &&
            OverlayBlurGate.isSystemBlurEnabled(wm) &&
            OverlayBlurGate.isHighFrequencyOverlayBlurDrawableSafe()
        ) {
            (blurDp * density).toInt().coerceIn(1, 80)
        } else {
            0
        }
        activeBlurEnabled = blurRadiusPx > 0
        // 色调边缘羽化（只对「仅轮盘区域」有意义）：用浓度渐变把模糊的硬边界包住。
        val featherPx = QuickWheelLayoutEngine.clampBackdropFeatherDp(wheel.backdropFeatherDp) * density

        activeExecutor = actionExecutor
        activeSettings = settings
        activeSelfPackage = hostContext.packageName

        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(hostContext, owner).apply {
            setContent {
                OverlayAwareModuleTheme {
                    QuickWheelOverlayContent(
                        wheel = wheel,
                        anchorX = anchorX,
                        anchorY = anchorY,
                        screenWidthPx = screenWidthPx,
                        onExecuteTap = { slot ->
                            if (mySession == session) executeSlot(slot, longPress = false, anchorX, anchorY)
                        },
                        onExecuteLongPress = { slot ->
                            if (mySession == session) executeSlot(slot, longPress = true, anchorX, anchorY)
                        },
                        onDismiss = { dismissForSession(mySession) },
                        externalTracking = externalTracking,
                        showCenter = showCenter,
                        showSecondaryDots = !wheel.hideSecondaryDots,
                        adaptive = adaptive,
                        secondaryAdaptive = secondaryAdaptive,
                        primarySectorMaskOverride = primarySectorMaskOverride,
                        // 容器以外区域的背景色调 + 浓度（容器本身不透明，不受影响）。
                        backdropDimAlpha = QuickWheelLayoutEngine
                            .clampBackdropDimPercent(wheel.backdropDimPercent) / 100f,
                        backdropDimColorArgb = wheel.backdropDimColorArgb,
                        backdropBlurRadiusPx = blurRadiusPx,
                        backdropBlurScope = wheel.backdropBlurScope,
                        backdropDimScope = wheel.backdropDimScope,
                        backdropFeatherPx = featherPx,
                        // 二级展开时一级容器的压暗强度（0 = 不压暗、1 = 完全淡出）。
                        primaryDimStrength = QuickWheelLayoutEngine
                            .clampPrimaryDimPercent(wheel.primaryDimPercent) / 100f,
                        shellCommands = settings.shellCommands,
                        // 与圆环启动器同一套触觉：划过容器 / 按满长按时间 / 松手执行。
                        hapticSettings = settings,
                        // 内置图标跟随「面板图标底板」。
                        iconPlateMode = IconPlateMode.fromId(settings.iconPlateModeId),
                        // ⚠️ 触钮快速连续触发时，旧 ComposeView 的延迟 composition / dispose 可能
                        // 晚于新窗口执行；只接受当前代次的注册与注销，避免旧窗口把新窗口的
                        // 外部事件回调覆盖成自己的（或清空），导致跟手 / 松手错乱甚至崩溃。
                        onExternalHandlers = { move, up ->
                            if (mySession == session) {
                                externalMoveHandler = move
                                externalUpHandler = up
                            }
                        },
                    )
                }
            }
            // 与「圆环启动器」一致：显式声明视图不透明（View 默认即 1f，
            // AppSwitcherOverlayController.show 里同样显式写 next.alpha = 1f）。
            alpha = 1f
        }

        // ⚠️ 容器必须**完全不透明**：优先 TYPE_APPLICATION_OVERLAY。
        // 权限判定必须用 applicationContext —— 用浮层 host context 会误判成 false，
        // 一旦退回 TYPE_ACCESSIBILITY_OVERLAY，部分 OEM（如 Flyme）会强制叠加 ~0.8 alpha，
        // 整个轮盘（含容器）发灰半透明。
        val canHostOpaqueOverlay = runCatching {
            PermissionHelper.canDrawOverlays(hostContext.applicationContext)
        }.getOrDefault(false)
        val params = OverlayWindowTypes.createPresentationParams(hostContext).apply {
            OverlayWindowTypes.applyFullScreen(this)
            // ⚠️ 不能用"放行触摸"的实现（= 加 FLAG_NOT_TOUCHABLE）：实测 Oplus/ColorOS（本机 RMX8899，
            // Realme UI）的 WindowManager 会把「type=2038 + FLAG_NOT_TOUCHABLE + alpha>0.8」的窗口
            // 强制压到 alpha=0.8，表现就是整个轮盘（含容器）发灰半透明。系统原话：
            //   App com.slideindex.app has a system alert window (type = 2038) with FLAG_NOT_TOUCHABLE
            //   and LayoutParams.alpha = 1.00 > 0.80, setting alpha to 0.80 to let touches pass through
            //   (if this is isn't desirable, remove flag FLAG_NOT_TOUCHABLE).
            // 因此持续触发与松手触发统一为「可触摸 + NOT_TOUCH_MODAL + NOT_FOCUSABLE」，
            // 与「圆环启动器」(AppSwitcherOverlayController) 完全一致。
            // 安全性：手势的 ACTION_DOWN 已被边滑捕获窗口锁定，之后再出现的窗口不会抢走进行中的
            // 事件流，所以跟手高亮 / 松手确认仍由外部事件（onExternalMove / confirmContinuousRelease）
            // 驱动；同机上的圆环启动器用的就是同一套模型（它持续触发时同样不带 NOT_TOUCHABLE）。
            OverlayWindowTypes.applyPresentationInteractiveFlags(this)
            type = if (canHostOpaqueOverlay) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                OverlayWindowTypes.overlayWindowType(hostContext)
            }
            // 显式声明窗口不透明（默认值即 1f）。参照「圆环启动器」
            // （AppSwitcherOverlayController.show 里同样显式写 params.alpha = 1f），
            // 用于排除部分 OEM 读取 / 继承窗口 alpha、导致整窗（含容器）发透的可能。
            alpha = 1f
            // 便于真机排查：adb shell dumpsys window windows | findstr SlideIndexQuickWheel
            title = "SlideIndexQuickWheel"
        }
        Log.i(
            TAG,
            "show params: type=${params.type} opaqueHost=$canHostOpaqueOverlay " +
                "flags=0x${Integer.toHexString(params.flags)} alpha=${params.alpha} " +
                "externalTracking=$externalTracking " +
                "blurDp=$blurDp blurRadiusPx=$blurRadiusPx dim=${wheel.backdropDimPercent} " +
                "primaryDim=${QuickWheelLayoutEngine.clampPrimaryDimPercent(wheel.primaryDimPercent)} " +
                "scope=${wheel.backdropBlurScope}/${wheel.backdropDimScope} " +
                "featherPx=$featherPx",
        )

        if (!attachment.attach(
                com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
                view,
                params,
            )
        ) {
            Log.w(TAG, "show: attach 失败")
            activeBlurEnabled = false
            OverlayCompose.disposeComposeView(view)
            owner.destroy()
            return false
        }
        composeView = view
        composeOwner = owner
        activeParams = params
        activeWindowManager = wm
        return true
    }

    /** 持续触发：边滑会话喂入的移动坐标（跟手高亮）。 */
    fun onExternalMove(rawX: Float, rawY: Float) {
        val expected = session
        val handler = externalMoveHandler ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (expected == session) handler(rawX, rawY)
        } else {
            // 迟到的旧手势坐标不能喂给快速连续触发后刚呼出的新窗口。
            mainHandler.post {
                if (expected == session) externalMoveHandler?.invoke(rawX, rawY)
            }
        }
    }

    /** 持续触发：松手确认，按落点执行动作或收起。 */
    fun confirmContinuousRelease(rawX: Float, rawY: Float) {
        val expected = session
        val handler = externalUpHandler ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (expected == session) handler(rawX, rawY)
        } else {
            mainHandler.post {
                if (expected == session) externalUpHandler?.invoke(rawX, rawY)
            }
        }
    }

    /** 边滑手势会话结束：外部模式下落空则收起（已确认执行时会自行 dismiss）。 */
    fun onGestureSessionEnd() {
        if (externalTracking) dismiss()
    }

    /** 内容层回调：只收起**属于 [expected] 代**的那个窗口（迟到的回调不再误伤新窗口）。 */
    private fun dismissForSession(expected: Int) {
        if (expected != session) return
        dismiss()
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            // ⚠️ 必须比对"投递那一刻"的代次：无条件执行的话，这个延迟 dismiss 会把
            // 投递之后新呼出的窗口一起关掉。
            val expected = session
            mainHandler.post { if (expected == session) dismiss() }
            return
        }
        // 作废所有在途的延迟 dismiss（它们持有的是旧代次）。
        session++
        val view = composeView
        val owner = composeOwner
        val params = activeParams
        val wm = activeWindowManager
        val blurEnabled = activeBlurEnabled
        composeView = null
        composeOwner = null
        activeParams = null
        activeWindowManager = null
        activeBlurEnabled = false
        activeExecutor = null
        activeSettings = AppSettings()
        activeSelfPackage = ""
        externalTracking = false
        externalMoveHandler = null
        externalUpHandler = null

        if (view != null && OverlayBlurGate.needsDeferredBlurRetire(blurEnabled)) {
            // ⚠️ 绕开 Android 16 BackgroundBlurDrawable$Aggregator.positionLost 空数组 NPE
            // → CheckJNI SIGABRT（详见 OverlayBlurGate）。
            // 窗口先立即完全透明 + FLAG_NOT_TOUCHABLE（不挡手势），但保留在系统里
            // 至少 BLUR_RETIRE_DELAY_MS，等 Aggregator 完成首帧 RT 回调把
            // mLastFrameBlurRegions 从 null 初始化，再真正 detach 销毁 RenderNode。
            // 新一次 show 不受影响：attachment 已换成新账本，可立即挂载新窗口。
            val retiringAttachment = attachment
            attachment = com.slideindex.app.overlay.WindowAttachment("quick-wheel")
            view.alpha = 0f
            if (params != null && wm != null) {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                params.alpha = 0f
                runCatching { wm.updateViewLayout(view, params) }
                    .onFailure { Log.w(TAG, "dismiss: 退休窗口隐藏失败", it) }
            }
            mainHandler.postDelayed({
                retiringAttachment.detach()
                // ⚠️ 走仓库统一的拆除路径：等 ComposeView 真正 detach 之后再 destroy owner，
                // 避免 layout 阶段 "ViewTreeLifecycleOwner not found"。
                OverlayCompose.teardownOverlayCompose(view, owner)
            }, BLUR_RETIRE_DELAY_MS)
        } else {
            attachment.detach()
            // ⚠️ 走仓库统一的拆除路径：它等 ComposeView 真正 detach 之后再 destroy owner，
            // 避免 layout 阶段 "ViewTreeLifecycleOwner not found"
            //（composition 本身由 DisposeOnDetachedFromWindow 释放）。
            // 以前这里是 disposeComposeView + owner.destroy() 立即执行，与其它浮层不一致。
            OverlayCompose.teardownOverlayCompose(view, owner)
        }
    }

    private fun executeSlot(slot: QuickWheelSlot, longPress: Boolean, anchorX: Float, anchorY: Float) {
        val rawAction = if (longPress) slot.longPressAction else slot.tapAction
        if (rawAction.type == GestureActionType.NONE) return
        val executor = activeExecutor ?: return
        val settings = activeSettings
        // 容器「打开方式」：单击 / 长按**各自**一份。显式选了全屏 / 小窗时——
        //   ① 先把**动作自带**的启动形态归零（容器是唯一来源，动作不该再自带形态）；
        //   ② 再套一份**只改「应用启动方式」档位**的设置快照执行本次动作。
        // "跟随"（INHERIT）时两样都不做 → 完全交给「应用与启动」，行为与历史版本一致。
        // 只对真的会打开东西的动作生效：返回 / 面板 / 执行命令等不受影响。
        val launchMode = if (longPress) slot.longPressLaunchMode else slot.tapLaunchMode
        val appliesOverride = launchMode != QuickWheelLaunchMode.INHERIT && rawAction.opensSomething()
        val action = if (appliesOverride) rawAction.withoutLaunchWindowMode() else rawAction
        val effectiveSettings = if (!appliesOverride) {
            settings
        } else {
            settings.withQuickWheelLaunchMode(
                mode = launchMode,
                targetSupportsFreeWindow = rawAction.freeWindowTargetPackage()
                    ?.let { pkg -> !TaskExclusions.shouldSkipFreeWindow(pkg, activeSelfPackage) }
                    ?: true,
            )
        }
        runCatching {
            executor.run(
                action,
                effectiveSettings,
                longPress,
                anchorX,
                anchorY,
                null,
            )
        }.onFailure { Log.w(TAG, "executeSlot 失败", it) }
    }

    /** 目标包名（拿不到就返回 null：不参与"桌面 / 系统界面 / 自身"的硬排除判定）。 */
    private fun GestureAction.freeWindowTargetPackage(): String? =
        (this as? GestureAction.LaunchApp)?.packageName

    private fun resolveWheel(settings: AppSettings, wheelId: String): QuickWheel? {
        val wheels = settings.launcher.quickWheels
        if (wheels.isEmpty()) return null
        if (wheelId.isBlank()) return wheels.firstOrNull()
        return wheels.firstOrNull { it.id == wheelId } ?: wheels.firstOrNull()
    }
}

/**
 * 按 [QuickWheelAnchorMode] 选圆心（raw 坐标）并夹进屏幕。
 *
 * - [QuickWheelAnchorMode.TOUCH_DOWN]：按下点，取不到退回触发点；
 * - [QuickWheelAnchorMode.FOLLOW_FINGER]：触发点；
 * - [QuickWheelAnchorMode.TRIGGER_CENTER]：触钮 capture 条带中心，取不到退回按下点 / 触发点。
 *
 * 抽成顶层纯函数，便于单测覆盖「非手势入口」的回退链，不牵扯 WindowManager / ComposeView。
 */
internal fun resolveWheelAnchor(
    mode: QuickWheelAnchorMode,
    triggerX: Float,
    triggerY: Float,
    touchDownX: Float?,
    touchDownY: Float?,
    triggerCenterX: Float?,
    triggerCenterY: Float?,
    screenWidthPx: Float,
    screenHeightPx: Float,
): Pair<Float, Float> {
    val baseX = when (mode) {
        QuickWheelAnchorMode.TOUCH_DOWN -> touchDownX ?: triggerX
        QuickWheelAnchorMode.FOLLOW_FINGER -> triggerX
        QuickWheelAnchorMode.TRIGGER_CENTER -> triggerCenterX ?: touchDownX ?: triggerX
    }
    val baseY = when (mode) {
        QuickWheelAnchorMode.TOUCH_DOWN -> touchDownY ?: triggerY
        QuickWheelAnchorMode.FOLLOW_FINGER -> triggerY
        QuickWheelAnchorMode.TRIGGER_CENTER -> triggerCenterY ?: touchDownY ?: triggerY
    }
    return baseX.coerceIn(0f, screenWidthPx) to baseY.coerceIn(0f, screenHeightPx)
}
