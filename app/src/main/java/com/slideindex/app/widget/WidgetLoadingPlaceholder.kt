package com.slideindex.app.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.slideindex.app.R
import kotlin.math.roundToInt

/**
 * Placeholder card shown while an [android.appwidget.AppWidgetHostView] is loading,
 * or as a 1-tap restore prompt when a restored backup widget needs re-binding.
 */
class WidgetLoadingPlaceholder(context: Context) : FrameLayout(context) {

  private val density = context.resources.displayMetrics.density
  private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = "#B0B0B0".toColorInt()
    style = Paint.Style.STROKE
    strokeWidth = 1.2f * density
    pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
  }
  private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = "#E8E8E8".toColorInt()
    style = Paint.Style.FILL
  }
  private val shimmerRect = RectF()
  private var shimmerPhase = 0f
  private var shimmerAnimator: ValueAnimator? = null
  private var restoreMode = false

  private val loadingLabel: TextView
  private val restoreBox: LinearLayout
  private val restoreTitle: TextView
  private val restoreHint: TextView

  init {
    setWillNotDraw(false)
    setBackgroundColor("#F5F5F5".toColorInt())
    loadingLabel = TextView(context).apply {
      text = context.getString(R.string.widget_loading)
      setTextColor("#9E9E9E".toColorInt())
      textSize = 13f
    }
    addView(
      loadingLabel,
      LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER),
    )

    restoreTitle = TextView(context).apply {
      setTextColor("#222222".toColorInt())
      textSize = 13f
      gravity = Gravity.CENTER
      maxLines = 2
    }
    restoreHint = TextView(context).apply {
      text = context.getString(R.string.widget_restore_tap_hint)
      setTextColor("#2563EB".toColorInt())
      textSize = 12f
      gravity = Gravity.CENTER
      val hPad = (10 * density).roundToInt()
      val vPad = (4 * density).roundToInt()
      setPadding(hPad, vPad, hPad, vPad)
      background = GradientDrawable().apply {
        cornerRadius = 12f * density
        setColor(0x1A2563EB)
      }
    }
    restoreBox = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER
      val pad = (12 * density).roundToInt()
      setPadding(pad, pad, pad, pad)
      visibility = GONE
      addView(restoreTitle)
      addView(
        restoreHint,
        LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.WRAP_CONTENT,
          LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = (6 * density).roundToInt() },
      )
    }
    addView(
      restoreBox,
      LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER),
    )
  }

  fun showRestorePrompt(widgetLabel: String, onRestoreClick: () -> Unit) {
    restoreMode = true
    shimmerAnimator?.cancel()
    shimmerAnimator = null
    loadingLabel.visibility = GONE
    restoreBox.visibility = VISIBLE
    restoreTitle.text = widgetLabel.ifBlank { context.getString(R.string.widget_restore_title) }
    isClickable = true
    setOnClickListener { onRestoreClick() }
    invalidate()
  }

  fun showLoading() {
    restoreMode = false
    restoreBox.visibility = GONE
    loadingLabel.visibility = VISIBLE
    isClickable = false
    setOnClickListener(null)
    if (isAttachedToWindow && shimmerAnimator == null) {
      startShimmer()
    }
    invalidate()
  }

  private fun startShimmer() {
    shimmerAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
      duration = 1200L
      repeatCount = ValueAnimator.INFINITE
      repeatMode = ValueAnimator.REVERSE
      interpolator = LinearInterpolator()
      addUpdateListener {
        shimmerPhase = it.animatedValue as Float
        invalidate()
      }
      start()
    }
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (!restoreMode) {
      startShimmer()
    }
  }

  override fun onDetachedFromWindow() {
    shimmerAnimator?.cancel()
    shimmerAnimator = null
    super.onDetachedFromWindow()
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val step = (24 * density).roundToInt().coerceAtLeast(8)
    val inset = (8 * density).roundToInt()
    var y = inset
    while (y < height - inset) {
      var x = inset
      while (x < width - inset) {
        canvas.drawCircle(x.toFloat(), y.toFloat(), 1.5f * density, gridPaint)
        x += step
      }
      y += step
    }
    if (restoreMode) return
    val barHeight = (12 * density).roundToInt()
    val barWidth = (width * 0.55f).roundToInt()
    val left = ((width - barWidth) * shimmerPhase).roundToInt().coerceIn(0, width - barWidth)
    val top = (height / 2f + 28 * density).roundToInt()
    shimmerRect.set(left.toFloat(), top.toFloat(), (left + barWidth).toFloat(), (top + barHeight).toFloat())
    canvas.drawRoundRect(shimmerRect, barHeight / 2f, barHeight / 2f, shimmerPaint)
  }
}
