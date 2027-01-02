package com.slideindex.app.duallauncher

import android.content.Context
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

enum class DualRingShape(val id: String) {
    GEAR("gear"),
    HEX("hex"),
    CIRCLE("circle"),
    DIAMOND("diamond"),
    ;

    companion object {
        fun fromId(raw: String?): DualRingShape =
            entries.firstOrNull { it.id == raw } ?: GEAR
    }
}

/**
 * 双环齿轮启动器的纯几何与角度吸附算法（Clean-Room 实现）。
 */
object DualRingGeometry {

    private const val CONTINUOUS_ABORT_DEPTH_DP = -8f
    private const val CONTINUOUS_OUTER_MAX_DEPTH_DP = 50f
    private const val CONTINUOUS_INNER_MAX_DEPTH_DP = 120f
    private const val CONTINUOUS_ROTATION_DEG_PER_DP = 1.35f

    /**
     * 基于物理屏幕 DPI 计算单位缩放，使圆环半径在大拇指下的真实物理尺寸不受系统 DPI 缩放影响。
     */
    fun computeUnitScale(
        density: Float,
        xdpi: Float,
        ydpi: Float,
        minDimPx: Int,
        dpiIndependent: Boolean,
    ): Float {
        if (!dpiIndependent) return density.coerceAtLeast(1f)
        val physicalDpi = if (xdpi > 80f && ydpi > 80f) {
            (xdpi + ydpi) / 2f
        } else {
            (minDimPx.toFloat() / 392.7f) * 160f
        }
        return (physicalDpi / 160f).coerceIn(1.5f, 5.0f)
    }

    /**
     * 计算指定旋转角下最接近目标准星角的槽位索引。
     */
    fun focusedSlotIndex(
        slotCount: Int,
        rotationDeg: Float,
        reticleAngleDeg: Float,
    ): Int {
        if (slotCount <= 0) return -1
        val step = 360f / slotCount.toFloat()
        val rel = normalizeDeg(reticleAngleDeg - rotationDeg)
        return ((rel + step / 2f) / step).toInt() % slotCount
    }

    /**
     * 将任意旋转角吸附到最近槽位的目标旋转角。
     */
    fun snapRotationDeg(
        slotCount: Int,
        rotationDeg: Float,
        reticleAngleDeg: Float,
    ): Float {
        if (slotCount <= 0) return rotationDeg
        val step = 360f / slotCount.toFloat()
        val idx = focusedSlotIndex(slotCount, rotationDeg, reticleAngleDeg)
        return reticleAngleDeg - idx * step
    }

    fun normalizeDeg(deg: Float): Float {
        var d = deg % 360f
        if (d < 0f) d += 360f
        return d
    }

    /**
     * 持续触发时按“从手势起点向屏幕内拖动”的深度选环。
     *
     * @return 1=外环，2=内环，0=中心齿轮（打开设置），-1=已退回边缘（松手取消）。
     */
    fun externalRingForDepth(depthPx: Float, density: Float): Int {
        val depthDp = depthPx / density.coerceAtLeast(0.1f)
        return when {
            depthDp < CONTINUOUS_ABORT_DEPTH_DP -> -1
            depthDp <= CONTINUOUS_OUTER_MAX_DEPTH_DP -> 1
            depthDp <= CONTINUOUS_INNER_MAX_DEPTH_DP -> 2
            else -> 0
        }
    }

    fun externalRotationDeltaDeg(crossAxisDeltaPx: Float, density: Float): Float =
        crossAxisDeltaPx / density.coerceAtLeast(0.1f) * CONTINUOUS_ROTATION_DEG_PER_DP

    fun slotCenter(
        cx: Float,
        cy: Float,
        radius: Float,
        index: Int,
        slotCount: Int,
        rotationDeg: Float,
    ): Pair<Float, Float> {
        val step = 360.0 / slotCount.coerceAtLeast(1)
        val rad = Math.toRadians(rotationDeg + index * step)
        return (cx + radius * cos(rad).toFloat()) to (cy + radius * sin(rad).toFloat())
    }

    fun buildRingPath(
        cx: Float,
        cy: Float,
        radius: Float,
        rotationDeg: Float,
        shape: DualRingShape,
        outPath: Path,
    ) {
        outPath.rewind()
        val rotRad = Math.toRadians(rotationDeg.toDouble())
        when (shape) {
            DualRingShape.CIRCLE -> {
                outPath.addCircle(cx, cy, radius, Path.Direction.CW)
            }
            DualRingShape.HEX -> {
                val sides = 6
                val step = (2.0 * Math.PI) / sides
                for (i in 0 until sides) {
                    val a = i * step + rotRad
                    val x = cx + radius * cos(a).toFloat()
                    val y = cy + radius * sin(a).toFloat()
                    if (i == 0) outPath.moveTo(x, y) else outPath.lineTo(x, y)
                }
                outPath.close()
            }
            DualRingShape.DIAMOND -> {
                val sides = 8
                val step = (2.0 * Math.PI) / sides
                for (i in 0 until sides) {
                    val r = if (i % 2 == 0) radius * 1.04f else radius * 0.90f
                    val a = i * step + rotRad
                    val x = cx + r * cos(a).toFloat()
                    val y = cy + r * sin(a).toFloat()
                    if (i == 0) outPath.moveTo(x, y) else outPath.lineTo(x, y)
                }
                outPath.close()
            }
            DualRingShape.GEAR -> {
                val teeth = 16
                val step = (2.0 * Math.PI) / (teeth * 2)
                val innerR = radius * 0.95f
                val outerR = radius * 1.04f
                for (i in 0 until teeth * 2) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val a = i * step + rotRad
                    val x = cx + r * cos(a).toFloat()
                    val y = cy + r * sin(a).toFloat()
                    if (i == 0) outPath.moveTo(x, y) else outPath.lineTo(x, y)
                }
                outPath.close()
            }
        }
    }

    fun unitScaleForContext(context: Context, dpiIndependent: Boolean): Float {
        val dm = context.resources.displayMetrics
        return computeUnitScale(
            density = dm.density,
            xdpi = dm.xdpi,
            ydpi = dm.ydpi,
            minDimPx = minOf(dm.widthPixels, dm.heightPixels),
            dpiIndependent = dpiIndependent,
        )
    }
}
