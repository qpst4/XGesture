package com.slideindex.app.overlay.dock

import android.graphics.Color as AndroidColor
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.slideindex.app.settings.DockConfig

/**
 * Dock 栏运行期调色板（支持纯色、自动深浅色与原创程序化纹理）。
 */
internal data class DockPalette(
    val textureId: String?,
    /** true 表示浅色表面（黑色图标/文字），false 表示深色表面（白色图标/文字）。 */
    val isLightSurface: Boolean,
    val baseOpaque: Color,
    val contentColor: Color,
    val solidBgAlpha: Float,
    val textureBgAlpha: Float,
    val capsuleFillColor: Color,
    val capsuleStrokeColor: Color,
    val bubbleBgColor: Color,
    val bubbleBorderColor: Color,
) {
    companion object {
        val CANCEL_BUBBLE_BG = Color(0xEB991B1B)
        val CANCEL_BUBBLE_BORDER = Color.White.copy(alpha = 0.28f)
        val CANCEL_BUBBLE_TEXT = Color.White

        private val LIGHT_TEXTURES = setOf("linen_paper")

        fun resolve(config: DockConfig, isSystemDark: Boolean): DockPalette {
            val raw = config.backgroundColor.trim()
            val isAuto = raw.isEmpty() || raw.equals(DockConfig.AUTO_THEME_VALUE, ignoreCase = true)
            val isTexture = raw.startsWith(DockConfig.PATTERN_PREFIX)

            var textureId: String? = null
            var colorAlpha = 1f
            val baseColorInt: Int = when {
                isAuto -> if (isSystemDark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
                isTexture -> {
                    val id = raw.removePrefix(DockConfig.PATTERN_PREFIX)
                    textureId = if (id in DockConfig.PRESET_PATTERNS) id else DockConfig.PRESET_PATTERNS.first()
                    if (textureId in LIGHT_TEXTURES) 0xFFF5F1E8.toInt() else 0xFF181A22.toInt()
                }
                else -> {
                    val parsed = runCatching { AndroidColor.parseColor(raw) }.getOrElse { 0xFF1C1C1E.toInt() }
                    if (raw.length == 9) {
                        colorAlpha = (AndroidColor.alpha(parsed) / 255f).coerceIn(0.15f, 1f)
                    }
                    parsed or (0xFF shl 24)
                }
            }

            val r = AndroidColor.red(baseColorInt) / 255f
            val g = AndroidColor.green(baseColorInt) / 255f
            val b = AndroidColor.blue(baseColorInt) / 255f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val isLight = luma > 0.5f

            val baseOpaque = Color(baseColorInt or (0xFF shl 24))
            val contentColor = if (isLight) Color.Black else Color.White

            val bgAlphaSetting = config.backgroundAlpha.coerceIn(0.2f, 1f)
            val solidBgAlpha = (colorAlpha * bgAlphaSetting).coerceIn(0.2f, 1f)
            val textureBgAlpha = bgAlphaSetting.coerceIn(0.3f, 1f)

            val capsuleAlpha = config.capsuleAlpha.coerceIn(0.05f, 0.95f)
            val capsuleFill = baseOpaque.copy(alpha = capsuleAlpha)
            val strokeScale = (capsuleAlpha / 0.55f).coerceIn(0f, 1.25f)
            val capsuleStrokeAlpha = (strokeScale * if (isLight) 0.12f else 0.24f).coerceIn(0f, 0.30f)
            val capsuleStroke = contentColor.copy(alpha = capsuleStrokeAlpha)

            val bubbleBg = baseOpaque.copy(alpha = 0.96f)
            val bubbleBorder = contentColor.copy(alpha = if (isLight) 0.08f else 0.16f)

            return DockPalette(
                textureId = textureId,
                isLightSurface = isLight,
                baseOpaque = baseOpaque,
                contentColor = contentColor,
                solidBgAlpha = solidBgAlpha,
                textureBgAlpha = textureBgAlpha,
                capsuleFillColor = capsuleFill,
                capsuleStrokeColor = capsuleStroke,
                bubbleBgColor = bubbleBg,
                bubbleBorderColor = bubbleBorder,
            )
        }
    }
}

/**
 * 原创程序化纹理绘制（用于 Dock 背景、文件夹面板与设置页缩略图，无任何外部图片素材）。
 */
fun DrawScope.drawDockProceduralTexture(
    textureId: String,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    alpha: Float,
) {
    if (width <= 1f || height <= 1f || alpha <= 0.002f) return
    val clip = Path().apply {
        addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = left + width,
                bottom = top + height,
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
            ),
        )
    }
    clipPath(clip) {
        val topLeft = Offset(left, top)
        val rectSize = Size(width, height)
        val end = Offset(left + width, top + height)

        when (textureId) {
            "aurora_mist" -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF1A1F36), Color(0xFF2B2D5C), Color(0xFF16384C)),
                        start = topLeft,
                        end = end,
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    alpha = alpha,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF5EEAD4).copy(alpha = 0.34f * alpha), Color.Transparent),
                        center = Offset(left + width * 0.22f, top + height * 0.25f),
                        radius = maxOf(width, height) * 0.55f,
                    ),
                    radius = maxOf(width, height) * 0.55f,
                    center = Offset(left + width * 0.22f, top + height * 0.25f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFA78BFA).copy(alpha = 0.32f * alpha), Color.Transparent),
                        center = Offset(left + width * 0.80f, top + height * 0.78f),
                        radius = maxOf(width, height) * 0.55f,
                    ),
                    radius = maxOf(width, height) * 0.55f,
                    center = Offset(left + width * 0.80f, top + height * 0.78f),
                )
            }
            "ocean_glass" -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF0B1F3A), Color(0xFF12456B), Color(0xFF0E6C84)),
                        start = topLeft,
                        end = end,
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    alpha = alpha,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.35f * alpha), Color.Transparent),
                        center = Offset(left + width * 0.72f, top + height * 0.20f),
                        radius = maxOf(width, height) * 0.6f,
                    ),
                    radius = maxOf(width, height) * 0.6f,
                    center = Offset(left + width * 0.72f, top + height * 0.20f),
                )
            }
            "sunset_silk" -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF3A1C3C), Color(0xFF7B2D52), Color(0xFFB4533C)),
                        start = topLeft,
                        end = end,
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    alpha = alpha,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFBBF24).copy(alpha = 0.30f * alpha), Color.Transparent),
                        center = Offset(left + width * 0.85f, top + height * 0.25f),
                        radius = maxOf(width, height) * 0.58f,
                    ),
                    radius = maxOf(width, height) * 0.58f,
                    center = Offset(left + width * 0.85f, top + height * 0.25f),
                )
            }
            "emerald_wave" -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF0E2925), Color(0xFF134E4A), Color(0xFF1E6F5C)),
                        start = topLeft,
                        end = end,
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    alpha = alpha,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF6EE7B7).copy(alpha = 0.26f * alpha), Color.Transparent),
                        center = Offset(left + width * 0.30f, top + height * 0.80f),
                        radius = maxOf(width, height) * 0.6f,
                    ),
                    radius = maxOf(width, height) * 0.6f,
                    center = Offset(left + width * 0.30f, top + height * 0.80f),
                )
            }
            "obsidian_grid" -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF12141C), Color(0xFF1E2230), Color(0xFF141824)),
                        start = topLeft,
                        end = end,
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    alpha = alpha,
                )
                val step = 18f * density
                val lineColor = Color.White.copy(alpha = 0.06f * alpha)
                var x = left + step
                while (x < left + width) {
                    drawLine(lineColor, Offset(x, top), Offset(x, top + height), strokeWidth = 1f)
                    x += step
                }
                var y = top + step
                while (y < top + height) {
                    drawLine(lineColor, Offset(left, y), Offset(left + width, y), strokeWidth = 1f)
                    y += step
                }
            }
            "linen_paper" -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFF7F3EA), Color(0xFFEDE6D8), Color(0xFFF3EFE6)),
                        start = topLeft,
                        end = end,
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    alpha = alpha,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFD6C7AE).copy(alpha = 0.32f * alpha), Color.Transparent),
                        center = Offset(left + width * 0.25f, top + height * 0.20f),
                        radius = maxOf(width, height) * 0.65f,
                    ),
                    radius = maxOf(width, height) * 0.65f,
                    center = Offset(left + width * 0.25f, top + height * 0.20f),
                )
            }
            else -> {
                drawRect(
                    color = Color(0xFF1C1C1E).copy(alpha = alpha),
                    topLeft = topLeft,
                    size = rectSize,
                )
            }
        }
    }
}
