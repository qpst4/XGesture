package com.slideindex.app.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.TextView
import com.slideindex.app.R
import com.slideindex.app.overlay.OverlayPanelTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 调整布局态面板中央浮层（对齐一墨 `adjusted.png`）：
 * 1. 上排白色/深色药丸：`−  共 X 行  +`，支持点按 ±1 与按住中间上下拖（`SCRUB_ROWS`，每 14dp = 1 行）；
 * 2. 下排实时 HUD 提示条（移位百分比 / 缩放格子大小 / 行列与暂隐计数 / 默认操作提示）。
 */
class WidgetAdjustRowStepperView(context: Context) : LinearLayout(context) {

    var onRowCountStep: ((delta: Int) -> Unit)? = null
    var onScrubStateChanged: ((active: Boolean) -> Unit)? = null
    var onScrubRowCount: ((newRowCount: Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val isDark = OverlayPanelTheme.isDarkTheme(context)

    private val minusBtn: TextView
    private val rowCountLabel: TextView
    private val plusBtn: TextView
    private val hudText: TextView

    private var currentRowCount: Int = 8
    private var scrubStartRowCount = 8
    private var scrubDownX = 0f
    private var scrubDownY = 0f
    private var scrubbing = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        visibility = GONE

        val pill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val hPad = (6f * density).roundToInt()
            val vPad = (4f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                setColor(if (isDark) 0xFF222429.toInt() else 0xFFFFFFFF.toInt())
                setStroke((1f * density).roundToInt(), if (isDark) 0x33FFFFFF else 0x1F000000)
                cornerRadius = 22f * density
            }
            elevation = 6f * density
        }

        val btnBg = if (isDark) 0xFF32363F.toInt() else 0xFFF1F3F5.toInt()
        val textColor = if (isDark) 0xFFF3F4F6.toInt() else 0xFF1F2937.toInt()
        val btnSize = (32f * density).roundToInt()

        minusBtn = createStepButton("−", btnBg, textColor) {
            onRowCountStep?.invoke(-1)
        }
        pill.addView(minusBtn, LayoutParams(btnSize, btnSize))

        rowCountLabel = TextView(context).apply {
            text = context.getString(R.string.widget_adjust_row_count, 8)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textColor)
            gravity = Gravity.CENTER
            minWidth = (74f * density).roundToInt()
            val hPad = (10f * density).roundToInt()
            setPadding(hPad, 0, hPad, 0)
            setupScrubTouch(this)
        }
        pill.addView(rowCountLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        plusBtn = createStepButton("+", btnBg, textColor) {
            onRowCountStep?.invoke(1)
        }
        pill.addView(plusBtn, LayoutParams(btnSize, btnSize))

        addView(pill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        hudText = TextView(context).apply {
            text = context.getString(R.string.widget_adjust_default_hint)
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            val hPad = (10f * density).roundToInt()
            val vPad = (4f * density).roundToInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                setColor(0xFF111827.toInt())
                cornerRadius = 12f * density
            }
        }
        addView(
            hudText,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8f * density).roundToInt()
            },
        )
    }

    private fun createStepButton(
        symbol: String,
        bgColor: Int,
        textColor: Int,
        onClick: () -> Unit,
    ): TextView = TextView(context).apply {
        text = symbol
        textSize = 16f
        setTypeface(null, Typeface.BOLD)
        setTextColor(textColor)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
        setOnClickListener { onClick() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupScrubTouch(view: TextView) {
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    scrubDownX = event.rawX
                    scrubDownY = event.rawY
                    scrubStartRowCount = currentRowCount
                    scrubbing = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - scrubDownX
                    val dy = event.rawY - scrubDownY
                    if (!scrubbing && abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                        scrubbing = true
                        onScrubStateChanged?.invoke(true)
                    }
                    if (scrubbing) {
                        val nextRows = WidgetPanelLayoutMath.computeScrubRowCount(
                            startRowCount = scrubStartRowCount,
                            dyDp = dy / density,
                        )
                        if (nextRows != currentRowCount) {
                            onScrubRowCount?.invoke(nextRows)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (scrubbing) {
                        scrubbing = false
                        onScrubStateChanged?.invoke(false)
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun updateState(rowCount: Int, hudMessage: String?) {
        currentRowCount = rowCount
        rowCountLabel.text = context.getString(R.string.widget_adjust_row_count, rowCount)
        minusBtn.alpha = if (rowCount > WidgetPanelLayoutMath.MIN_ROWS) 1f else 0.35f
        plusBtn.alpha = if (rowCount < WidgetPanelLayoutMath.MAX_ROWS) 1f else 0.35f
        hudText.text = hudMessage.takeUnless { it.isNullOrBlank() }
            ?: context.getString(R.string.widget_adjust_default_hint)
    }
}
