package com.slideindex.app.widget.component

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.slideindex.app.overlay.HardwareOnlyBackgroundBlurDrawable
import com.slideindex.app.overlay.OverlayBlurGate
import java.lang.reflect.Method
import kotlin.math.roundToInt

/** 日志 tag：真机排查用 `adb logcat -s GlassRegionBlur`。 */
private const val REGION_BLUR_TAG = "GlassRegionBlur"

/**
 * 区域级实时毛玻璃背景（Android 12+）。
 *
 * 调用链与参考应用一致：
 * `View.getViewRootImpl()`（隐藏 API）→ `ViewRootImpl.createBackgroundBlurDrawable()`（隐藏 API）
 * → 把返回的 `BackgroundBlurDrawable` `setBackground` 到这块透明 View 上，
 * 模糊**只覆盖这个 View 的矩形区域**，圆角由 drawable 的 `setCornerRadius` 决定。
 *
 * 为什么是独立 View：系统按 `BackgroundBlurDrawable` 的矩形向 SurfaceFlinger 注册模糊区域，
 * 一张 drawable 只有一个矩形；要两张卡各自糊、缝隙保持清晰，只能每张卡各挂一张。
 *
 * 注意 `setColor` 的语义（AOSP `BackgroundBlurDrawable.draw()`）：颜色会被 `drawPath` 直接画成
 * 卡面 tint，`setAlpha` 只改模糊区域强度、不改 tint。所以 [color] 应传「半透明卡面 tint」，
 * 不能传不透明底色，否则糊会被盖住；[alpha] 一般给 1f（全量模糊）。
 *
 * 失败处理（API < 31 / 隐藏 API 不可用 / 系统跨窗模糊关闭 / 窗口软件渲染）：
 * - 方法查找失败会置**进程级永久放弃**标记（见 [RegionBlurReflection]），不会每帧 / 每次重组重试；
 * - 通过 [onBlurAvailableChanged] 通知调用方，由调用方铺回自己的实色 / 半透明回退；本组件不画任何底色；
 * - 全程只打日志，不崩溃。
 *
 * @param modifier 占位区域（通常 `Modifier.matchParentSize()`，大小由卡片决定）
 * @param radiusDp 模糊半径（dp）
 * @param cornerDp 圆角（dp）：既用来裁 [AndroidView]，也传给 drawable 的 `setCornerRadius`
 * @param color 卡面 tint（ARGB，自身 alpha 决定卡面不透明度）；AOSP 会把它画在模糊之上
 * @param alpha 模糊强度（传给 drawable 的 `setAlpha`，只影响 BlurRegion，不影响 tint）
 * @param onBlurAvailableChanged 模糊可用性回调：true = 已挂上，false = 不可用 / 已失效
 */
@Composable
fun RegionBlurBackdrop(
    modifier: Modifier = Modifier,
    radiusDp: Float,
    cornerDp: Float,
    color: Int,
    alpha: Float,
    onBlurAvailableChanged: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { radiusDp.dp.roundToPx() }.coerceAtLeast(0)
    val cornerPx = with(density) { cornerDp.dp.toPx() }.coerceAtLeast(0f)
    val blurAlpha = alpha.coerceIn(0f, 1f)
    val shape = remember(cornerDp) { RoundedCornerShape(cornerDp.dp) }
    val blurState = remember { RegionBlurViewState() }
    val currentOnBlurAvailable by rememberUpdatedState(onBlurAvailableChanged)
    var blurReady by remember { mutableStateOf(false) }

    val report: (Boolean) -> Unit = { ready ->
        if (blurReady != ready) {
            blurReady = ready
            currentOnBlurAvailable(ready)
        }
    }

    // 外层裁圆角：AndroidView 是真实 View，真正生效的圆角靠 drawable 的 setCornerRadius。
    Box(modifier = modifier.clip(shape)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                View(ctx).apply {
                    // 纯背景层：不接收点击 / 焦点，手势全部留给上层 Compose 内容。
                    isClickable = false
                    isFocusable = false
                    blurState.update(radiusPx, cornerPx, color, blurAlpha)
                    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(view: View) {
                            // View 刚挂上时 ViewRootImpl 可能还没就绪；post 到下一拍再反射。
                            blurState.attach(view, report)
                        }

                        override fun onViewDetachedFromWindow(view: View) = Unit
                    })
                }
            },
            update = { _ ->
                // 半径 / 圆角 / 颜色 / alpha 变化时只改已有 drawable，不重建、不重试反射。
                blurState.update(radiusPx, cornerPx, color, blurAlpha)
            },
        )
    }
}

/**
 * 一块区域模糊 View 的运行时状态：drawable 及它绑定的 ViewRootImpl。
 *
 * [drawableRoot] 必须校验：窗口被系统摘掉再挂回后 `ViewRootImpl` 会换一个，
 * 旧 `BackgroundBlurDrawable` 已失效，只按类名复用会让这扇窗整个生命周期都没有模糊。
 */
private class RegionBlurViewState {
    private var view: View? = null
    private var drawable: Drawable? = null
    private var drawableRoot: Any? = null
    private var radiusPx = 0
    private var cornerPx = 0f
    private var color = 0
    private var alpha = 1f
    private var attachPostPending = false

    /** 参数更新：drawable 已创建时原地改参数（setBlurRadius / setCornerRadius / setColor / alpha）。 */
    fun update(radiusPx: Int, cornerPx: Float, color: Int, alpha: Float) {
        this.radiusPx = radiusPx
        this.cornerPx = cornerPx
        this.color = color
        this.alpha = alpha
        drawable?.let { RegionBlurReflection.applyProps(it, radiusPx, cornerPx, color, alpha) }
    }

    /** View attach 时调用：post 到下一拍，等 ViewRootImpl 就绪后再创建 drawable。 */
    fun attach(view: View, onResult: (Boolean) -> Unit) {
        this.view = view
        if (attachPostPending) return
        attachPostPending = true
        view.post {
            attachPostPending = false
            if (view !== this.view || !view.isAttachedToWindow) return@post
            install(view, onResult)
        }
    }

    private fun install(view: View, onResult: (Boolean) -> Unit) {
        val root = RegionBlurReflection.viewRootImplOf(view)
        if (root == null) {
            Log.w(REGION_BLUR_TAG, "ViewRootImpl unavailable; falling back to card fill")
            onResult(false)
            return
        }
        val current = drawable
        if (current != null && drawableRoot === root) {
            // 同一个窗口内被摘掉再挂回：drawable 仍绑在同一个 ViewRootImpl 上，只刷参数。
            onResult(RegionBlurReflection.applyProps(current, radiusPx, cornerPx, color, alpha))
            return
        }
        // ViewRootImpl 变了（窗口被系统摘掉重挂）：旧 drawable 已失效，先摘掉再重建。
        if (current != null) {
            if (view.background === current) view.background = null
            drawable = null
            drawableRoot = null
        }
        if (RegionBlurReflection.isGivenUp || !RegionBlurReflection.canBlur(view)) {
            onResult(false)
            return
        }
        val created = RegionBlurReflection.createDrawable(root)
        if (created == null) {
            Log.w(REGION_BLUR_TAG, "createBackgroundBlurDrawable failed; falling back to card fill")
            onResult(false)
            return
        }
        val wrapped = HardwareOnlyBackgroundBlurDrawable(created, color, cornerPx)
        if (!RegionBlurReflection.applyProps(wrapped, radiusPx, cornerPx, color, alpha)) {
            onResult(false)
            return
        }
        drawable = wrapped
        drawableRoot = root
        view.background = wrapped
        Log.i(
            REGION_BLUR_TAG,
            "region blur attached: radius=${radiusPx}px corner=${cornerPx}px alpha=$alpha",
        )
        onResult(true)
    }
}

/**
 * 隐藏 API 反射入口：反射方法静态缓存，查找失败置「永久放弃」标记。
 *
 * 只缓存方法本身，不缓存 drawable：每张卡都要自己的一张（一张 drawable 只有一个模糊矩形），
 * 且窗口重挂后必须按新的 ViewRootImpl 重建。
 */
@SuppressLint("PrivateApi")
private object RegionBlurReflection {

    /** API < 31 / 隐藏 API 被拦 / ViewRootImpl 方法缺失：本进程不再重试。 */
    @Volatile
    private var givenUp = false

    @Volatile
    private var getViewRootImplMethod: Method? = null

    @Volatile
    private var createDrawableMethod: Method? = null

    @Volatile
    private var createDrawableOwner: Class<*>? = null

    @Volatile
    private var setBlurRadiusMethod: Method? = null

    @Volatile
    private var setCornerRadiusMethod: Method? = null

    @Volatile
    private var setColorMethod: Method? = null

    val isGivenUp: Boolean get() = givenUp

    /** 系统这半边能不能糊：API 版本 × 硬件加速 × 跨窗模糊开关（沿用工程唯一决策点）。 */
    fun canBlur(view: View): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            givenUp = true
            Log.w(REGION_BLUR_TAG, "API ${Build.VERSION.SDK_INT} < 31; region blur disabled")
            return false
        }
        if (view.isAttachedToWindow && !view.isHardwareAccelerated) {
            Log.w(REGION_BLUR_TAG, "window is software rendered; region blur unavailable")
            return false
        }
        val windowManager = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (!OverlayBlurGate.isSystemBlurEnabled(windowManager)) {
            Log.w(REGION_BLUR_TAG, "cross-window blur disabled by system; falling back to card fill")
            return false
        }
        return true
    }

    /** 反射 `View.getViewRootImpl()`；拿不到返回 null（未 attach 时正常返回 null，不算永久失败）。 */
    fun viewRootImplOf(view: View): Any? {
        if (givenUp) return null
        val method = getViewRootImplMethod ?: runCatching {
            View::class.java.getDeclaredMethod("getViewRootImpl").apply { isAccessible = true }
        }.onFailure {
            givenUp = true
            Log.w(REGION_BLUR_TAG, "getViewRootImpl lookup failed; region blur disabled for this process", it)
        }.getOrNull() ?: return null
        getViewRootImplMethod = method
        return runCatching { method.invoke(view) }.onFailure {
            givenUp = true
            Log.w(REGION_BLUR_TAG, "getViewRootImpl invoke failed; region blur disabled for this process", it)
        }.getOrNull()
    }

    /** 反射 `ViewRootImpl.createBackgroundBlurDrawable()`，每个 ViewRootImpl 各建一张 drawable。 */
    fun createDrawable(root: Any): Drawable? {
        if (givenUp) return null
        val rootClass = root.javaClass
        var method = if (createDrawableOwner === rootClass) createDrawableMethod else null
        if (method == null) {
            method = runCatching { rootClass.getMethod("createBackgroundBlurDrawable") }
                .onFailure {
                    givenUp = true
                    Log.w(
                        REGION_BLUR_TAG,
                        "createBackgroundBlurDrawable lookup failed; region blur disabled for this process",
                        it,
                    )
                }
                .getOrNull()
        }
        if (method == null) return null
        val resolved = method
        createDrawableMethod = resolved
        createDrawableOwner = rootClass
        return runCatching { resolved.invoke(root) as? Drawable }.onFailure {
            givenUp = true
            Log.w(
                REGION_BLUR_TAG,
                "createBackgroundBlurDrawable invoke failed; region blur disabled for this process",
                it,
            )
        }.getOrNull()
    }

    /**
     * 反射设置半径 / 圆角 / 颜色 / alpha。
     *
     * 顺序固定：先 `setColor`、后 alpha。AOSP 里 `setAlpha` 只改模糊区域强度、不动 tint，
     * 但不同 ROM 的实现有差异；万一某个实现把 alpha 写进颜色通道，反过来的话
     * 调用方传的 tint 透明度就会被覆盖。
     */
    fun applyProps(
        drawable: Drawable,
        radiusPx: Int,
        cornerPx: Float,
        color: Int,
        alpha: Float,
    ): Boolean = runCatching {
        if (drawable is HardwareOnlyBackgroundBlurDrawable) {
            drawable.setBlurRadius(radiusPx)
            drawable.setCornerRadius(cornerPx)
            drawable.setColor(color)
        } else {
            val setBlurRadius = setBlurRadiusMethod ?: drawable.javaClass
                .getMethod("setBlurRadius", java.lang.Integer.TYPE)
                .also { setBlurRadiusMethod = it }
            val setCornerRadius = setCornerRadiusMethod ?: drawable.javaClass
                .getMethod("setCornerRadius", java.lang.Float.TYPE)
                .also { setCornerRadiusMethod = it }
            val setColor = setColorMethod ?: drawable.javaClass
                .getMethod("setColor", java.lang.Integer.TYPE)
                .also { setColorMethod = it }
            setBlurRadius.invoke(drawable, radiusPx)
            setCornerRadius.invoke(drawable, cornerPx)
            setColor.invoke(drawable, color)
        }
        drawable.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        true
    }.onFailure {
        Log.w(REGION_BLUR_TAG, "apply blur params failed", it)
    }.getOrDefault(false)
}
