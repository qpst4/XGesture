package com.slideindex.app.widget.component

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayMaterialSpec
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 菜单的已知尺寸常量。
 *
 * 菜单窗口是**全屏**的（MATCH_PARENT），菜单本体只是其中一块 ComposeView。因为尺寸完全由
 * 这些常量决定（不依赖测量回调），x/y 可以在 `addView` 之前就算出来并写进 ComposeView 的
 * `FrameLayout.LayoutParams`：窗口从第一帧起就在最终位置，没有「先透明布局 → 量高度 → 再跳位」
 * 的两拍过程。
 */
private val ClipboardItemMenuWidth = 176.dp
private val ClipboardItemMenuRowHeight = 40.dp
private val ClipboardItemMenuDividerHeight = 9.dp
private val ClipboardItemMenuContentVerticalPadding = 6.dp
private val ClipboardItemMenuInset = 16.dp
private val ClipboardItemMenuGap = 8.dp
private val ClipboardItemMenuCornerRadius = 12.dp
private val ClipboardItemMenuHorizontalPadding = 8.dp
private val ClipboardItemMenuIconSize = 18.dp
private val ClipboardItemMenuIconGap = 12.dp

/** 模糊不可用时的回退卡面填充：surfaceContainer 92%。 */
private const val ClipboardItemMenuSurfaceAlpha = 0.92f

/**
 * 区域模糊可用时的卡面 tint alpha。
 *
 * 模糊层自己会画这层半透明 tint（见 [RegionBlurBackdrop] 的 `color`），菜单行直接画在
 * 模糊 + tint 之上，不再叠第二层不透明底色；0.92 那种接近不透明的底会把模糊完全盖掉。
 */
private const val ClipboardItemMenuBlurTintAlpha = 0.78f

private const val WINDOW_TITLE = "XG:clipboard-item-menu"

/**
 * 窗口级的菜单项。
 *
 * 菜单已经不只是「文字 + 动作」：分享目标行要带应用图标、分组之间要画分割线，
 * 所以这里用密封类型描述行，而不是继续用 `Pair<String, () -> Unit>` 按序号猜图标。
 */
sealed interface ClipboardItemMenuEntry {

    /** 普通动作行：固定图标 + 文案 + 动作（复制 / 系统分享 / 浏览器打开）。 */
    data class Action(
        @DrawableRes val iconRes: Int,
        val label: String,
        val onClick: () -> Unit,
    ) : ClipboardItemMenuEntry

    /** 分组分割线（系统动作 ↔「分享到当前 App」目标）。 */
    data object Divider : ClipboardItemMenuEntry

    /**
     * 「分享到当前 App」目标行：应用图标 + 应用名。
     *
     * [onClick] 里已经构造好定向 `ACTION_SEND`（`setPackage`，不弹 chooser），
     * 菜单只负责展示与点击。
     */
    data class ShareTarget(
        val label: String,
        val icon: Drawable?,
        val onClick: () -> Unit,
    ) : ClipboardItemMenuEntry
}

/** 菜单高度（dp）：行 × 40dp + 分割线 × 9dp + 上下各 6dp 内边距，纯常量计算。 */
private fun clipboardItemMenuHeightDp(items: List<ClipboardItemMenuEntry>): Float {
    var rows = 0
    var dividers = 0
    items.forEach { entry ->
        if (entry is ClipboardItemMenuEntry.Divider) dividers++ else rows++
    }
    return rows * ClipboardItemMenuRowHeight.value +
        dividers * ClipboardItemMenuDividerHeight.value +
        ClipboardItemMenuContentVerticalPadding.value * 2f
}

/**
 * 剪贴板卡身菜单的窗口级实现（复制 / 系统分享 / 分享到当前 App / 浏览器打开）。
 *
 * 窗口模式照抄 [ComponentFloatOverlayWindow]：
 * - `TYPE_APPLICATION_OVERLAY` + 全屏 MATCH_PARENT + `PixelFormat.TRANSLUCENT`；
 * - 不设 dim（`dimAmount = 0f`）、不加 `FLAG_BLUR_BEHIND`，全屏根**不铺暗底**；
 * - 根容器挂 [OverlayComposeOwner] 的三个 tree owner；
 * - 模糊是**菜单卡片自己的区域模糊**（[RegionBlurBackdrop]，隐藏 API `ViewRootImpl
 *   .createBackgroundBlurDrawable()`，见 `docs/blur-strategies.md` 方案 2），不再给全屏根挂
 *   窗口级模糊 —— 只看菜单这一块，菜单外的卡片 / 桌面保持清晰。
 *
 * 与旧实现的关键差别：菜单位置不再靠 `onGloballyPositioned` 实测高度后二次摆位，
 * 而是用 [clipboardItemMenuHeightDp] 的常量高度在 addView 前算好 x/y，直接写进
 * 菜单 ComposeView 的 LayoutParams —— 第一帧就在正确位置，杜绝「先显示再跳」。
 * 窗口 attach 后再按**真实窗口原点 / 尺寸**把屏幕锚点换算成窗口内坐标校正一次（见
 * [syncMenuPlacementToWindow]）：导航栏 / 挖孔下全屏窗口并不等于整块屏幕，只按
 * `displayMetrics` 定位会让菜单跑出窗口。
 *
 * 全屏根的第一层是无背景的点击层：点菜单外任意位置 = 关闭菜单（用户明确不要全屏暗底）。
 *
 * 调用方（[ClipboardCard]）负责把 `resolveClipboardMenuShareTargets` 的结果塞进 [items]，
 * 菜单只决定展示顺序：复制 / 系统分享 / ── 分割线 ── / 分享目标… / 浏览器打开。
 */
object ClipboardItemMenuOverlayWindow {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootFrame: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null

    val isShowing: Boolean get() = rootFrame != null

    /**
     * 在 [anchorRect]（**被点条目自己的屏幕矩形**）旁边弹出菜单。
     *
     * 定位（inset = 16dp，gap = 8dp，宽 176dp，高由 [clipboardItemMenuHeightDp] 常量算出）：
     * ```
     * menuW      = min(176dp, screenW - 2 * inset)
     * spaceAbove = max(0, anchor.top - gap - inset)
     * spaceBelow = max(0, screenH - anchor.bottom - gap - inset)
     * above      = 优先放得下且空间大的一侧（都放不下时按空间大的一侧）
     * x          = clamp(anchor.left, inset, screenW - menuW - inset)
     * y          = above ? anchor.top - gap - menuH : anchor.bottom + gap
     * ```
     * 没有悬浮窗权限时返回 false；非主线程调用会转发到主线程（返回 true 表示已受理）。
     */
    fun show(
        context: Context,
        anchorRect: RectF,
        items: List<ClipboardItemMenuEntry>,
    ): Boolean {
        if (items.isEmpty()) return false
        val appContext = context.applicationContext
        if (!Settings.canDrawOverlays(appContext)) return false
        if (Looper.myLooper() != Looper.getMainLooper()) {
            // 复制一份锚点：调用方的 RectF 是可变对象，不能跨线程长期持有。
            val anchor = RectF(anchorRect)
            mainHandler.post { show(appContext, anchor, items) }
            return true
        }
        // 同一时间只保留一层菜单：重复触发按「重建」处理。
        dismiss()

                // 小组件面板是 TYPE_ACCESSIBILITY_OVERLAY，应用层菜单会被它压住；有服务宿主时跟它同级。
        val overlayHostContext = com.slideindex.app.service.SlideIndexAccessibilityService
            .overlayHostContext()
        val windowContext = overlayHostContext ?: appContext
        val menuWindowType = if (overlayHostContext != null) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val wm = windowContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return false
        val metrics = appContext.resources.displayMetrics
        val density = metrics.density

        // ── 尺寸与位置：全部在 addView 之前算完 ────────────────────────────────
        val menuWidthPx = minOf(
            ClipboardItemMenuWidth.value * density,
            (metrics.widthPixels - ClipboardItemMenuInset.value * density * 2f).coerceAtLeast(1f),
        ).coerceAtLeast(1f)
        val menuHeightPx = (clipboardItemMenuHeightDp(items) * density).coerceAtLeast(1f)
        // 预定位先按「窗口原点 (0,0) + displayMetrics 尺寸」算；窗口 attach 后
        // [syncMenuPlacementToWindow] 会用真实窗口原点 / 尺寸再校正一次。
        val initialPlacement = clipboardItemMenuPlacement(
            anchorRect = anchorRect,
            containerWidthPx = metrics.widthPixels.toFloat().coerceAtLeast(1f),
            containerHeightPx = metrics.heightPixels.toFloat().coerceAtLeast(1f),
            menuWidthPx = menuWidthPx,
            menuHeightPx = menuHeightPx,
            density = density,
        )

        // 局部（区域）模糊：只有菜单卡片这一块糊，全屏根和窗口背景保持完全透明。
        // 系统支不支持由 [RegionBlurBackdrop] 自己判断（API < 31 / 关闭跨窗模糊时回调 false）。
        val spec = OverlayMaterialSpec.fromContext(appContext)
        val blurRadiusDp = if (spec.isWidgetPanelCardBlurEnabled) spec.blurRadiusDp.toFloat() else 0f

        val composeOwner = OverlayComposeOwner()
        // 全屏透明根：不铺任何 scrim 底色，也不挂窗口级模糊；模糊只存在于菜单卡片内部。
        val container = FrameLayout(appContext).apply {
            clipChildren = false
            clipToPadding = false
        }
        // 三个 tree owner 必须挂在「窗口根视图」（这里的 container）上：窗口根的 parent 是
        // ViewRootImpl 而不是 View，ComposeView attach 时 recomposer 会从这条根链往上找
        // owner，只挂在 ComposeView 上就会抛 "ViewTreeLifecycleOwner not found"。
        container.setViewTreeLifecycleOwner(composeOwner)
        container.setViewTreeViewModelStoreOwner(composeOwner)
        container.setViewTreeSavedStateRegistryOwner(composeOwner)

        // 第一层：全屏点击层，接住菜单外的点击并关闭（没有暗底，视觉上完全透明）。
        val outsideCatcher = View(appContext).apply {
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnClickListener { dismiss() }
        }
        container.addView(
            outsideCatcher,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        // 第二层：菜单本体。宽高 + x/y 都是上面算好的常量，addView 前就写进 LayoutParams。
        // 菜单卡片自己内含区域模糊层（见 ClipboardItemMenuContent），不再是「全屏糊 + 透明卡」。
        val view = OverlayCompose.createComposeView(appContext, composeOwner)
        view.setContent {
            ClipboardItemMenuContent(
                items = items,
                blurRadiusDp = blurRadiusDp,
                onDismiss = ::dismiss,
            )
        }
        container.addView(
            view,
            FrameLayout.LayoutParams(
                initialPlacement.widthPx.roundToInt(),
                initialPlacement.heightPx.roundToInt(),
            ).apply {
                leftMargin = initialPlacement.leftPx.roundToInt()
                topMargin = initialPlacement.topPx.roundToInt()
            },
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            menuWindowType,
            // 不可获焦：不抢当前应用的输入焦点。LAYOUT_IN_SCREEN 让窗口尽量贴住屏幕原点，
            // 但导航栏仍可能把窗口底边往上收，所以坐标以 attach 后的真实窗口为准（见下）。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            title = WINDOW_TITLE
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            // 明确不加暗底：全屏根只有点击层 + 局部模糊的菜单卡片。
            dimAmount = 0f
            // 防止 OEM 把浮层窗口当成亮度覆盖层，重挂窗口时闪一下系统亮度。
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }

        rootFrame = container
        composeView = view
        owner = composeOwner
        windowManager = wm

        val added = runCatching {
            OverlayWindowTypes.sanitizeOplusAntiFraudOverlay(params, windowContext)
            wm.addView(container, params)
        }.isSuccess
        if (!added) {
            dismiss()
            return false
        }
        // 窗口 attach 后才有真实的 ViewRootImpl 窗口原点 / 尺寸：把屏幕锚点换算成窗口内坐标，
        // 菜单就不会因为导航栏 / 挖孔造成的窗口偏移跑出视口。
        syncMenuPlacementToWindow(
            container = container,
            menuView = view,
            anchorRect = anchorRect,
            menuWidthPx = menuWidthPx,
            menuHeightPx = menuHeightPx,
            density = density,
        )
        return true
    }

    /** 拆除窗口：`removeView` 后销毁 [OverlayComposeOwner]（composition 随 detach 释放）。 */
    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        val frame = rootFrame ?: return
        rootFrame = null
        val wm = windowManager
        windowManager = null
        val view = composeView
        composeView = null
        val hostOwner = owner
        owner = null
        runCatching { wm?.removeView(frame) }
        // 顺序固定：removeView（触发 detach、DisposeOnDetachedFromWindow 拆 composition）
        // → disposeComposeView 兜底 → owner.destroy()。rootFrame 先置空，重复 dismiss 直接
        // 短路，owner 只会被 destroy 一次。
        OverlayCompose.disposeComposeView(view)
        hostOwner?.destroy()
    }
}

/**
 * 菜单在**窗口坐标系**里的矩形（px）。
 *
 * 注意和 `RectF` 的区别：这里是 `left/top/width/height`，因为要直接写进
 * [FrameLayout.LayoutParams] 的 `leftMargin/topMargin`。
 */
private data class ClipboardItemMenuPlacement(
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float,
)

/**
 * 按一墨公式在**窗口坐标系**里算菜单矩形（inset = 16dp，gap = 8dp，宽 176dp）。
 *
 * [anchorRect] 必须是窗口内坐标（窗口原点 0,0）：调用方给的是屏幕坐标时，先由
 * [syncMenuPlacementToWindow] 减掉窗口原点。`containerWidthPx/HeightPx` 也用窗口真实尺寸，
 * 不能用 `displayMetrics` —— 导航栏 / 挖孔下全屏浮层窗口会被系统收窄，按屏幕尺寸算 y 会把
 * 菜单排到窗口外面。
 */
private fun clipboardItemMenuPlacement(
    anchorRect: RectF,
    containerWidthPx: Float,
    containerHeightPx: Float,
    menuWidthPx: Float,
    menuHeightPx: Float,
    density: Float,
): ClipboardItemMenuPlacement {
    val insetPx = ClipboardItemMenuInset.value * density
    val gapPx = ClipboardItemMenuGap.value * density
    // 窗口比「菜单 + 两侧 inset」还窄时按窗口收窄；maxX 恒 >= insetPx，coerceIn 不会反区间。
    val widthPx = minOf(
        menuWidthPx,
        (containerWidthPx - insetPx * 2f).coerceAtLeast(1f),
    )
    val maxX = (containerWidthPx - widthPx - insetPx).coerceAtLeast(insetPx)
    val leftPx = anchorRect.left.coerceIn(insetPx, maxX)
    val spaceAbove = (anchorRect.top - gapPx - insetPx).coerceAtLeast(0f)
    val spaceBelow =
        (containerHeightPx - anchorRect.bottom - gapPx - insetPx).coerceAtLeast(0f)
    val fitsAbove = spaceAbove >= menuHeightPx
    val fitsBelow = spaceBelow >= menuHeightPx
    val above = when {
        fitsAbove && fitsBelow -> spaceAbove >= spaceBelow
        fitsAbove -> true
        fitsBelow -> false
        else -> spaceAbove >= spaceBelow
    }
    val rawY = if (above) {
        anchorRect.top - gapPx - menuHeightPx
    } else {
        anchorRect.bottom + gapPx
    }
    val maxY = (containerHeightPx - menuHeightPx - insetPx).coerceAtLeast(insetPx)
    val topPx = rawY.coerceIn(insetPx, maxY)
    return ClipboardItemMenuPlacement(
        leftPx = leftPx,
        topPx = topPx,
        widthPx = widthPx,
        heightPx = menuHeightPx,
    )
}

/**
 * 窗口 attach 后把菜单从「屏幕坐标」换算成「窗口内坐标」，并对齐真实窗口尺寸。
 *
 * 为什么不能只用 `displayMetrics`：`FLAG_LAYOUT_IN_SCREEN` 只忽略状态栏，导航栏仍会把窗口
 * 底边往上收；手势导航 / 挖孔 ROM 还可能整体偏移窗口原点。按屏幕算出来的 y 会让菜单落到
 * 窗口外（看起来就是「跑出视口 / 被盖住」）。
 *
 * 用 `OnPreDrawListener` 而不是 `post`：首帧 draw 之前就能拿到 `getLocationOnScreen()` 与
 * 窗口宽高；位置若与预定位不同就返回 false 丢弃这一帧（透明窗口，丢帧无感），等下一次
 * traversal 按正确位置画，避免「先出现在错的位置再跳一下」。
 */
private fun syncMenuPlacementToWindow(
    container: FrameLayout,
    menuView: View,
    anchorRect: RectF,
    menuWidthPx: Float,
    menuHeightPx: Float,
    density: Float,
) {
    container.viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            private var settled = false

            override fun onPreDraw(): Boolean {
                val observer = container.viewTreeObserver
                if (settled || !observer.isAlive) {
                    observer.removeOnPreDrawListener(this)
                    return true
                }
                if (!container.isAttachedToWindow) return true
                val windowWidthPx = container.width.toFloat()
                val windowHeightPx = container.height.toFloat()
                if (windowWidthPx <= 0f || windowHeightPx <= 0f) return true
                settled = true
                observer.removeOnPreDrawListener(this)
                val origin = IntArray(2)
                container.getLocationOnScreen(origin)
                val anchorInWindow = RectF(anchorRect).apply {
                    offset(-origin[0].toFloat(), -origin[1].toFloat())
                }
                val placement = clipboardItemMenuPlacement(
                    anchorRect = anchorInWindow,
                    containerWidthPx = windowWidthPx,
                    containerHeightPx = windowHeightPx,
                    menuWidthPx = menuWidthPx,
                    menuHeightPx = menuHeightPx,
                    density = density,
                )
                val params = menuView.layoutParams as? FrameLayout.LayoutParams
                    ?: return true
                val left = placement.leftPx.roundToInt()
                val top = placement.topPx.roundToInt()
                val width = placement.widthPx.roundToInt()
                val height = placement.heightPx.roundToInt()
                if (params.leftMargin == left &&
                    params.topMargin == top &&
                    params.width == width &&
                    params.height == height
                ) {
                    return true
                }
                params.leftMargin = left
                params.topMargin = top
                params.width = width
                params.height = height
                menuView.layoutParams = params
                // 位置/尺寸变了：丢弃这一帧，下一次 traversal 直接在最终位置画。
                return false
            }
        },
    )
}

/**
 * 菜单内容：12dp 圆角的卡片，卡面本身是**菜单区域局部模糊**（[RegionBlurBackdrop]）。
 *
 * 分层顺序（同一棵 Compose 树里从下到上）：
 * 1. 模糊不可用时的回退卡面（半透明 surfaceContainer）；
 * 2. 区域模糊层（真实 View + `BackgroundBlurDrawable`，模糊区域 = 菜单卡片矩形，不是全屏）；
 * 3. 菜单行 / 描边，后绘制所以始终压在模糊层之上。
 *
 * 每一行是「图标 + 文字」。点击行先执行动作，再关掉菜单窗口（分享 / 打开浏览器会拉起
 * 其它 Activity，菜单窗口不能继续盖在上面）。
 */
@Composable
private fun ClipboardItemMenuContent(
    items: List<ClipboardItemMenuEntry>,
    blurRadiusDp: Float,
    onDismiss: () -> Unit,
) {
    OverlayAwareModuleTheme {
        val scheme = MiuixTheme.colorScheme
        val shape = RoundedCornerShape(ClipboardItemMenuCornerRadius)
        // 模糊可用性：false / 尚未就绪时先铺原来的半透明卡面，避免闪一下全透明。
        var blurReady by remember(blurRadiusDp) { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape),
        ) {
            if (blurRadiusDp <= 0f || !blurReady) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            scheme.surfaceContainer.copy(alpha = ClipboardItemMenuSurfaceAlpha),
                        ),
                )
            }
            if (blurRadiusDp > 0f) {
                // 模糊区域 = 这个 Box 的矩形 = 菜单卡片矩形（整块窗口只有这一份注册）。
                RegionBlurBackdrop(
                    modifier = Modifier.matchParentSize(),
                    radiusDp = blurRadiusDp,
                    cornerDp = ClipboardItemMenuCornerRadius.value,
                    color = scheme.surfaceContainer
                        .copy(alpha = ClipboardItemMenuBlurTintAlpha)
                        .toArgb(),
                    alpha = 1f,
                    onBlurAvailableChanged = { blurReady = it },
                )
            }
            // 菜单行在模糊层之后声明 → 后绘制，天然压在模糊之上。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = ClipboardItemMenuContentVerticalPadding),
            ) {
                items.forEach { entry ->
                    when (entry) {
                        is ClipboardItemMenuEntry.Action -> ClipboardItemMenuActionRow(
                            entry = entry,
                            onDismiss = onDismiss,
                        )

                        is ClipboardItemMenuEntry.ShareTarget -> ClipboardItemMenuShareRow(
                            entry = entry,
                            onDismiss = onDismiss,
                        )

                        ClipboardItemMenuEntry.Divider -> ClipboardItemMenuDividerLine()
                    }
                }
            }
            // 描边最后画：区域模糊是真实 View，描边必须压在它和内容之上。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.dp,
                        color = scheme.onSurface.copy(alpha = 0.08f),
                        shape = shape,
                    ),
            )
        }
    }
}

/** 普通动作行：固定 40dp 高，图标 + 文字，整行可点。 */
@Composable
private fun ClipboardItemMenuActionRow(
    entry: ClipboardItemMenuEntry.Action,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ClipboardItemMenuRowHeight)
            .clickable {
                entry.onClick()
                onDismiss()
            }
            .padding(horizontal = ClipboardItemMenuHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(entry.iconRes),
            contentDescription = null,
            tint = scheme.onSurfaceVariantSummary,
            modifier = Modifier.size(ClipboardItemMenuIconSize),
        )
        Spacer(Modifier.width(ClipboardItemMenuIconGap))
        Text(
            text = entry.label,
            color = scheme.onSurface,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 「分享到当前 App」目标行：应用图标 + 应用名，点击直接定向分享（不弹 chooser）。 */
@Composable
private fun ClipboardItemMenuShareRow(
    entry: ClipboardItemMenuEntry.ShareTarget,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val iconPx = with(LocalDensity.current) { ClipboardItemMenuIconSize.roundToPx() }
    val iconBitmap = remember(entry.icon, iconPx) {
        entry.icon?.let { drawable ->
            runCatching { drawable.toBitmap(iconPx, iconPx).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ClipboardItemMenuRowHeight)
            .clickable {
                entry.onClick()
                onDismiss()
            }
            .padding(horizontal = ClipboardItemMenuHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(ClipboardItemMenuIconSize)
                    .clip(RoundedCornerShape(4.dp)),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_iconoir_share_android),
                contentDescription = null,
                tint = scheme.onSurfaceVariantSummary,
                modifier = Modifier.size(ClipboardItemMenuIconSize),
            )
        }
        Spacer(Modifier.width(ClipboardItemMenuIconGap))
        Text(
            text = entry.label,
            color = scheme.onSurface,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 分组分割线：1dp 细线居中，上下各留 4dp（总高 [ClipboardItemMenuDividerHeight]）。 */
@Composable
private fun ClipboardItemMenuDividerLine() {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ClipboardItemMenuDividerHeight),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ClipboardItemMenuHorizontalPadding)
                .height(1.dp)
                .background(scheme.onSurface.copy(alpha = 0.10f)),
        )
    }
}
