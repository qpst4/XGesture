package com.slideindex.app.shell

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.slideindex.app.ui.TextIconLayout
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.File

object ShellCommandIconResolver {
    private const val ICON_CORNER_FRACTION = 0.24f

    fun resolveBitmap(context: Context, command: ShellCommand, sizePx: Int): Bitmap? {
        val safeSize = sizePx.coerceAtLeast(1)
        return when (command.iconType) {
            ShellCommandIconType.URI -> loadUriBitmap(context, command.iconPath, safeSize)
            ShellCommandIconType.TEXT -> renderTextBitmap(command.textIcon, command.label, safeSize)
            ShellCommandIconType.OTHER -> null
        }
    }

    fun loadUriBitmap(context: Context, iconPath: String?, sizePx: Int): Bitmap? {
        val relative = iconPath?.takeIf { it.isNotBlank() } ?: return null
        val file = File(context.filesDir, relative)
        if (!file.exists()) return null
        val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        if (decoded.width == sizePx && decoded.height == sizePx) return decoded
        return decoded.scale(sizePx, sizePx)
    }

    fun renderTextBitmap(textIcon: String?, fallbackLabel: String, sizePx: Int): Bitmap {
        val source = textIcon?.trim().orEmpty().ifBlank { fallbackLabel.trim().take(1).ifBlank { "?" } }
        val spec = TextIconLayout.spec(source)
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val corner = sizePx * ICON_CORNER_FRACTION
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF5C6BC0.toInt()
        }
        canvas.drawRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), corner, corner, bgPaint)
        if (spec != null) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
                textSize = sizePx * spec.fontSizeFraction
            }
            val lineHeight = textPaint.textSize * TextIconLayout.LINE_HEIGHT_FRACTION
            val top = (sizePx - lineHeight * spec.lines.size) / 2f
            spec.lines.forEachIndexed { index, line ->
                val centerY = top + lineHeight * (index + 0.5f)
                canvas.drawText(
                    line,
                    sizePx / 2f,
                    centerY - (textPaint.descent() + textPaint.ascent()) / 2f,
                    textPaint
                )
            }
        }
        return bitmap
    }

    fun findForCommandLine(
        commandLine: String,
        shellCommands: List<ShellCommand>
    ): ShellCommand? =
        shellCommands.firstOrNull { it.command.trim() == commandLine.trim() && it.hasCustomIcon() }
}
