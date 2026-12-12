package com.slideindex.app.overlay

import android.graphics.Path
import android.graphics.RectF
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.overlay.layout.IconShapeGeometry
import com.slideindex.app.overlay.layout.IconShapeNormalizer
import com.slideindex.app.settings.QuickLauncherDisplaySettings

/**
 * Builds clip paths for quick-launcher icon shapes.
 *
 * ⚠️ 这里只是一层薄壳：几何实现统一在 [IconShapeGeometry]（历史上有两份实现，口径不一致）。
 */
object QuickLauncherIconMask {

    fun pathFor(
        shape: FvIconShape,
        bounds: RectF,
        out: Path
    ): Path? {
        return IconShapeNormalizer.createClipPath(shape, bounds, out)
    }

    fun outlinePathFor(
        shape: FvIconShape,
        bounds: RectF,
        out: Path
    ): Path {
        return IconShapeGeometry.outlinePath(shape, bounds, out)
    }

    fun pathFor(
        shape: Int,
        bounds: RectF,
        out: Path
    ): Path {
        out.rewind()
        when (QuickLauncherDisplaySettings.coerceIconShape(shape)) {
            QuickLauncherDisplaySettings.ICON_SHAPE_CIRCLE -> {
                out.addOval(bounds, Path.Direction.CW)
            }
            QuickLauncherDisplaySettings.ICON_SHAPE_ADAPTIVE -> {
                IconShapeGeometry.outlinePath(FvIconShape.ORIGINAL, bounds, out)
            }
            else -> {
                out.addRect(bounds, Path.Direction.CW)
            }
        }
        return out
    }
}
