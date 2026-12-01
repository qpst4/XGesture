package com.slideindex.app.overlay

import androidx.annotation.ColorInt
import kotlin.math.roundToInt

/**
 * 消息提醒卡片（贴边卡 / 侧边气泡）接入悬浮窗毛玻璃材质时的公共换算。
 *
 * 材质规范本身在 `:core:overlay-host`，这里只做卡片场景特有的两件事：
 * 1. 圆角按卡片实际高度夹取——系统模糊层只接受**一个**半径，所以玻璃态放弃
 *    贴边卡"贴边侧直角"的非对称形状，四角统一圆角；
 * 2. 文字卡片比面板小得多，本地不透明度把材质底色乘小之后要有个下限，
 *    否则 12sp 正文会糊在背景上读不出来。
 */
object MessageGlassMaterial {

    /**
     * 玻璃底色的最低不透明度。
     *
     * 0.35 太低：默认是全局 61% × 本地 70% = 43%，下限根本不会被触发，浅色玻璃盖在深色应用上
     * 时底色只有中灰、半透明正文直接掉到 2:1（"发灰"）。抬到 0.55 后同样场景正文能稳在 4.5:1 以上。
     */
    const val MIN_TINT_ALPHA = 0.55f

    /**
     * 玻璃态文字色（一律不透明）。
     *
     * 不再复用 `OverlayPanelTheme.textPrimary/textSecondary`：那套颜色带 70%~90% alpha，
     * 是按**不透明**面板调的，放在半透明玻璃上会和背后内容复合 —— 浅色玻璃配深色聊天界面时
     * 正文对比只有 2:1 左右，观感就是"发灰"。
     *
     * 改成不透明 + 用**明度**做层级（primary 最重、muted 最轻），对比度只由底色决定、不随背后漂移。
     */
    data class TextColors(
        @ColorInt val primary: Int,
        @ColorInt val secondary: Int,
        @ColorInt val muted: Int,
    )

    fun textColors(isDark: Boolean): TextColors = if (isDark) {
        TextColors(
            primary = 0xFFF7F7FA.toInt(),
            secondary = 0xFFE6E6EB.toInt(),
            muted = 0xFFC9C9D0.toInt(),
        )
    } else {
        TextColors(
            primary = 0xFF16161A.toInt(),
            secondary = 0xFF2A2A30.toInt(),
            muted = 0xFF3C3C44.toInt(),
        )
    }

    /**
     * 玻璃态圆角：取材质圆角，但不超过卡片半高。
     *
     * 超过半高时系统会把圆角按椭圆处理，42dp 的贴边卡配 28dp 全局圆角会变成胶囊状，
     * 所以这里统一夹到 `height / 2`。
     */
    fun cornerRadiusPx(spec: OverlayMaterialSpec, heightPx: Int, density: Float): Float {
        if (heightPx <= 0) return 0f
        return minOf(spec.cornerRadiusPx(density), heightPx / 2f)
    }

    /**
     * 玻璃底色：保留材质色，alpha 按 [opacityScale]（各样式自己的不透明度滑块）缩放。
     *
     * 下限取 `min([MIN_TINT_ALPHA], 材质原 alpha)`：
     * - 全局「面板不透明度」调得很低时，不把卡片强行抬回 55%（那是用户自己的全局选择）；
     * - 局部滑块把底色乘得太淡（例如 61% × 10%）时兜底到 55%，保证字还看得清。
     */
    @ColorInt
    fun tintColor(spec: OverlayMaterialSpec, isDark: Boolean, opacityScale: Float = 1f): Int =
        tintColor(baseColor = spec.tintColor(isDark), opacityScale = opacityScale)

    /**
     * 只做 alpha 缩放的重载。
     *
     * 单独拆出来是因为 `OverlayMaterialSpec.tintColor()` 走 `android.graphics.Color.argb`，
     * 本地单元测试里会抛 "not mocked"；这段换算才是需要覆盖的逻辑，底色本身由核心模块负责。
     */
    @ColorInt
    fun tintColor(@ColorInt baseColor: Int, opacityScale: Float): Int {
        val baseAlpha = ((baseColor ushr 24) and 0xFF) / 255f
        if (baseAlpha <= 0f) return baseColor
        val scaled = baseAlpha * opacityScale.coerceIn(0f, 1f)
        val alpha = scaled.coerceAtLeast(minOf(MIN_TINT_ALPHA, baseAlpha))
        val alphaInt = (alpha * 255f).roundToInt().coerceIn(0, 255)
        return (baseColor and 0x00FFFFFF) or (alphaInt shl 24)
    }
}
