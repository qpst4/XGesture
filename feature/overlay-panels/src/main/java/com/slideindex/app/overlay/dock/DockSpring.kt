package com.slideindex.app.overlay.dock

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

internal data class SpringResult(
    val value: Float,
    val velocity: Float,
)

/**
 * 逐帧解析解阻尼弹簧积分器：支持临界阻尼与欠阻尼模型，以及越界橡胶带阻尼。
 */
internal object DockSpring {
    fun stepCriticallyDamped(
        value: Float,
        velocity: Float,
        target: Float,
        omega: Float,
        dt: Float,
    ): SpringResult {
        val delta = value - target
        if (abs(delta) < 1e-5f && abs(velocity) < 1e-4f) {
            return SpringResult(target, 0f)
        }
        val decay = exp(-omega * dt)
        val coeff = omega * delta + velocity
        val nextValue = (coeff * dt + delta) * decay + target
        val nextVelocity = (velocity - coeff * omega * dt) * decay
        return SpringResult(nextValue, nextVelocity)
    }

    fun stepUnderdamped(
        value: Float,
        velocity: Float,
        target: Float,
        omega: Float,
        zeta: Float,
        dt: Float,
    ): SpringResult {
        val clampedZeta = zeta.coerceIn(0.1f, 1.0f)
        if (clampedZeta >= 0.999f) {
            return stepCriticallyDamped(value, velocity, target, omega, dt)
        }
        val delta = value - target
        if (abs(delta) < 1e-5f && abs(velocity) < 1e-4f) {
            return SpringResult(target, 0f)
        }
        val omegaD = omega * sqrt(1f - clampedZeta * clampedZeta)
        val decay = exp(-clampedZeta * omega * dt)
        val cosTerm = cos(omegaD * dt)
        val sinTerm = sin(omegaD * dt)
        val b = (clampedZeta * omega * delta + velocity) / omegaD
        val nextValue = (b * sinTerm + delta * cosTerm) * decay + target
        val nextVelocity = (velocity * cosTerm - ((omega * omega * delta + clampedZeta * omega * velocity) / omegaD) * sinTerm) * decay
        return SpringResult(nextValue, nextVelocity)
    }

    /** 拖拽展开超过 1.0 时的柔和越界阻尼。 */
    fun rubberBandFold(raw: Float): Float = when {
        raw < 0f -> 0f
        raw <= 1f -> raw
        else -> 1f + 0.045f * (1f - exp(-(raw - 1f) * 2.2f))
    }
}
