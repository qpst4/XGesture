package com.slideindex.app.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayPanelTheme
import kotlin.math.roundToInt

/**
 * 编辑态点击堆叠组件右上角删除按钮时弹出的「移除堆叠组件」底部选择面板。
 * 挂载在 [WidgetPopupRootLayout] 内，不新开 WindowManager 窗口。
 */
@SuppressLint("ViewConstructor")
class WidgetStackRemoveSheet(
    context: Context,
    private val itemTitle: String,
    private val stackCount: Int,
    private val onRemoveCurrent: () -> Unit,
    private val onDissolveStack: () -> Unit,
    private val onDeleteAll: () -> Unit,
    private val onDismiss: () -> Unit,
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private val isDark = OverlayPanelTheme.isDarkTheme(context)

    private val sheetBgColor = if (isDark) 0xFF1F2228.toInt() else Color.WHITE
    private val textPrimary = if (isDark) 0xFFF3F4F6.toInt() else 0xFF111827.toInt()
    private val textSecondary = if (isDark) 0xFF9CA3AF.toInt() else 0xFF6B7280.toInt()
    private val rowBg = if (isDark) 0xFF2B2F37.toInt() else 0xFFF3F4F6.toInt()
    private val dangerBg = if (isDark) 0xFF3A1E1E.toInt() else 0xFFFEF2F2.toInt()
    private val dangerStroke = if (isDark) 0xFF7F1D1D.toInt() else 0xFFFECACA.toInt()
    private val dangerText = if (isDark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()

    private val sheetCard: LinearLayout
    private var dismissed = false

    init {
        setBackgroundColor(0x66000000)
        isClickable = true
        isFocusable = true
        setOnClickListener { dismiss() }

        sheetCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val hPad = dp(20)
            val vPad = dp(20)
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                setColor(sheetBgColor)
                cornerRadius = 24f * density
            }
            elevation = 16f * density
            isClickable = true
            isFocusable = true
        }

        val sheetLp = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply {
            marginStart = dp(10)
            marginEnd = dp(10)
            bottomMargin = dp(16)
        }
        addView(sheetCard, sheetLp)

        // Title + Summary
        sheetCard.addView(
            TextView(context).apply {
                text = context.getString(R.string.widget_stack_remove_title)
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(textPrimary)
            },
        )
        sheetCard.addView(
            TextView(context).apply {
                text = context.getString(R.string.widget_stack_count, stackCount)
                textSize = 13f
                setTextColor(textSecondary)
            },
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(14)
            },
        )

        // Option 1: remove current
        sheetCard.addView(
            buildOptionRow(
                iconType = 0,
                title = context.getString(R.string.widget_stack_remove_one, itemTitle),
                subtitle = context.getString(R.string.widget_stack_remove_one_desc),
                bgColor = rowBg,
                strokeColor = null,
                titleColor = textPrimary,
                iconColor = textPrimary,
                onClick = {
                    dismissImmediate()
                    onRemoveCurrent()
                },
            ),
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Option 2: dissolve
        sheetCard.addView(
            buildOptionRow(
                iconType = 1,
                title = context.getString(R.string.widget_stack_dissolve),
                subtitle = context.getString(R.string.widget_stack_dissolve_desc),
                bgColor = rowBg,
                strokeColor = null,
                titleColor = textPrimary,
                iconColor = textPrimary,
                onClick = {
                    dismissImmediate()
                    onDissolveStack()
                },
            ),
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            },
        )

        // Option 3: delete all (destructive)
        sheetCard.addView(
            buildOptionRow(
                iconType = 2,
                title = context.getString(R.string.widget_stack_delete_title),
                subtitle = context.getString(R.string.widget_stack_delete_desc, stackCount),
                bgColor = dangerBg,
                strokeColor = dangerStroke,
                titleColor = dangerText,
                iconColor = dangerText,
                onClick = {
                    dismissImmediate()
                    onDeleteAll()
                },
            ),
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            },
        )

        // Cancel button
        val cancelBtn = TextView(context).apply {
            text = context.getString(R.string.cancel)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textPrimary)
            gravity = Gravity.CENTER
            setPadding(0, dp(13), 0, dp(13))
            background = GradientDrawable().apply {
                setColor(rowBg)
                cornerRadius = 16f * density
            }
            isClickable = true
            setOnClickListener { dismiss() }
        }
        sheetCard.addView(
            cancelBtn,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
    }

    fun applyBottomInset(bottomInsetPx: Int) {
        val lp = sheetCard.layoutParams as? LayoutParams ?: return
        val desired = bottomInsetPx + dp(10)
        if (lp.bottomMargin != desired) {
            lp.bottomMargin = desired
            sheetCard.layoutParams = lp
        }
    }

    fun playEnterAnimation() {
        alpha = 0f
        sheetCard.translationY = 120f * density
        animate().alpha(1f).setDuration(180L).start()
        sheetCard.animate()
            .translationY(0f)
            .setDuration(220L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        animate().alpha(0f).setDuration(160L).start()
        sheetCard.animate()
            .translationY(120f * density)
            .setDuration(180L)
            .withEndAction { onDismiss() }
            .start()
    }

    private fun dismissImmediate() {
        if (dismissed) return
        dismissed = true
        onDismiss()
    }

    private fun buildOptionRow(
        iconType: Int,
        title: String,
        subtitle: String,
        bgColor: Int,
        strokeColor: Int?,
        titleColor: Int,
        iconColor: Int,
        onClick: () -> Unit,
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = 16f * density
            if (strokeColor != null) {
                setStroke(dp(1), strokeColor)
            }
        }
        isClickable = true
        setOnClickListener { onClick() }

        addView(
            OptionIconView(context, iconType, iconColor),
            LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                marginEnd = dp(14)
            },
        )
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        col.addView(
            TextView(context).apply {
                text = title
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(titleColor)
                maxLines = 1
            },
        )
        col.addView(
            TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(textSecondary)
                maxLines = 1
            },
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            },
        )
        addView(col, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(
            ChevronView(context, textSecondary),
            LinearLayout.LayoutParams(dp(16), dp(16)),
        )
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private class OptionIconView(
        context: Context,
        private val type: Int,
        color: Int,
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.8f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            when (type) {
                0 -> { // cross
                    val r = 5.2f * d
                    canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
                    canvas.drawLine(cx + r, cy - r, cx - r, cy + r, paint)
                }
                1 -> { // split box
                    val pad = 3.5f * d
                    rect.set(pad, pad, width - pad, height - pad)
                    canvas.drawRoundRect(rect, 2f * d, 2f * d, paint)
                    canvas.drawLine(cx, pad, cx, height - pad, paint)
                }
                else -> { // trash
                    val bodyTop = cy - 3.5f * d
                    val bodyBot = cy + 6.5f * d
                    val halfW = 5.2f * d
                    canvas.drawLine(cx - 6.8f * d, bodyTop, cx + 6.8f * d, bodyTop, paint)
                    canvas.drawLine(cx - 2.5f * d, bodyTop - 2.5f * d, cx + 2.5f * d, bodyTop - 2.5f * d, paint)
                    rect.set(cx - halfW, bodyTop, cx + halfW, bodyBot)
                    canvas.drawRoundRect(rect, 1.8f * d, 1.8f * d, paint)
                    canvas.drawLine(cx - 1.8f * d, bodyTop + 2.8f * d, cx - 1.8f * d, bodyBot - 2.5f * d, paint)
                    canvas.drawLine(cx + 1.8f * d, bodyTop + 2.8f * d, cx + 1.8f * d, bodyBot - 2.5f * d, paint)
                }
            }
        }
    }

    private class ChevronView(context: Context, color: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.6f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val cx = width / 2f
            val cy = height / 2f
            val r = 3.5f * d
            canvas.drawLine(cx - r * 0.5f, cy - r, cx + r * 0.7f, cy, paint)
            canvas.drawLine(cx + r * 0.7f, cy, cx - r * 0.5f, cy + r, paint)
        }
    }
}
