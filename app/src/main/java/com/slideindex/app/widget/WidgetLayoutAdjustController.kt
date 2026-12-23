package com.slideindex.app.widget

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.slideindex.app.R
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 调整布局态的独立手势状态机（对齐一墨 `wf5` / `yf5`）：
 * - 单指拖动面板移位（±8dp 吸附 + 吸附目标变化重震）；
 * - 单指拉四边/四角改列数与可见行数（对侧固定 + 逐格变化重震）；
 * - 双指捏合缩放格子大小（以原网格中心为锚点 + 单元变化重震）；
 * - 重震 40ms 合并节流，防止连续每帧震动。
 */
class WidgetLayoutAdjustController(
    private val hostView: View,
    private val panelExtraWidthDp: Float = WidgetPanelLayoutMath.DEFAULT_PANEL_EXTRA_DP,
    private val panelExtraHeightDp: Float = WidgetPanelLayoutMath.DEFAULT_PANEL_EXTRA_DP,
) {
    interface Callback {
        fun currentDraft(): WidgetPanelLayoutDraft
        fun currentPanelRectPx(): FloatArray // [left, top, right, bottom]
        fun currentCellWidthDp(): Float
        fun topInsetDp(): Float
        fun bottomInsetDp(): Float
        fun currentHiddenCount(cols: Int, rows: Int): Int
        fun onDraftPreview(
            draft: WidgetPanelLayoutDraft,
            mode: LayoutAdjustMode,
            snapXRatio: Float?,
            snapYRatio: Float?,
            hudMessage: String?,
            smoothCellWidthDp: Float? = null,
            smoothLeftDp: Float? = null,
            smoothTopDp: Float? = null,
        )
        fun onGestureActiveChanged(active: Boolean)
    }

    var callback: Callback? = null

    private val density = hostView.resources.displayMetrics.density
    private var mode: LayoutAdjustMode = LayoutAdjustMode.NONE
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    private var startDraft: WidgetPanelLayoutDraft? = null
    private var startLeftDp = 0f
    private var startTopDp = 0f
    private var startPanelWDp = 0f
    private var startPanelHDp = 0f
    private var startCellWidthDp = 60f
    private var downX = 0f
    private var downY = 0f

    private var pinchStartSpan = 1f
    private var lastSnapXRatio: Float? = null
    private var lastSnapYRatio: Float? = null
    private var lastGridKey: String? = null
    private var lastHapticTimeMs = 0L

    val currentMode: LayoutAdjustMode get() = mode

    fun reset() {
        val wasActive = mode != LayoutAdjustMode.NONE
        mode = LayoutAdjustMode.NONE
        activePointerId = MotionEvent.INVALID_POINTER_ID
        startDraft = null
        lastSnapXRatio = null
        lastSnapYRatio = null
        lastGridKey = null
        if (wasActive) {
            callback?.onGestureActiveChanged(false)
        }
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        val cb = callback ?: return false
        val screenW = (hostView.width / density).coerceAtLeast(1f)
        val screenH = (hostView.height / density).coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val rect = cb.currentPanelRectPx()
                val hit = WidgetPanelLayoutMath.hitTest(
                    x = event.x,
                    y = event.y,
                    left = rect[0],
                    top = rect[1],
                    right = rect[2],
                    bottom = rect[3],
                    density = density,
                )
                if (hit == LayoutAdjustMode.NONE) {
                    return true
                }
                val draft = cb.currentDraft()
                mode = hit
                activePointerId = event.getPointerId(0)
                startDraft = draft
                startLeftDp = rect[0] / density
                startTopDp = rect[1] / density
                startPanelWDp = (rect[2] - rect[0]) / density
                startPanelHDp = (rect[3] - rect[1]) / density
                startCellWidthDp = cb.currentCellWidthDp()
                downX = event.x
                downY = event.y
                val initialSnap = WidgetPanelLayoutMath.snapPositionDp(
                    rawLeftDp = startLeftDp,
                    rawTopDp = startTopDp,
                    panelWidthDp = startPanelWDp,
                    panelHeightDp = startPanelHDp,
                    screenWidthDp = screenW,
                    screenHeightDp = screenH,
                    topInsetDp = cb.topInsetDp(),
                    bottomInsetDp = cb.bottomInsetDp(),
                )
                lastSnapXRatio = initialSnap.snapLineXRatio
                lastSnapYRatio = initialSnap.snapLineYRatio
                lastGridKey = "${draft.columnCount}x${draft.displayRowCount}x${draft.rowCount}"
                cb.onGestureActiveChanged(true)
                cb.onDraftPreview(draft, mode, null, null, buildHudForMode(mode, draft, startCellWidthDp, cb))
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    val span = pointerSpan(event)
                    if (span > 16f * density) {
                        val rect = cb.currentPanelRectPx()
                        val draft = cb.currentDraft()
                        val wasNone = mode == LayoutAdjustMode.NONE
                        mode = LayoutAdjustMode.PINCH_CELL
                        startDraft = draft
                        startLeftDp = rect[0] / density
                        startTopDp = rect[1] / density
                        startCellWidthDp = cb.currentCellWidthDp()
                        pinchStartSpan = span
                        if (wasNone) cb.onGestureActiveChanged(true)
                        cb.onDraftPreview(
                            draft = draft,
                            mode = mode,
                            snapXRatio = null,
                            snapYRatio = null,
                            hudMessage = hostView.context.getString(
                                R.string.widget_adjust_hud_cell_size,
                                draft.cellWidthPercent,
                                startCellWidthDp.roundToInt(),
                            ),
                            smoothCellWidthDp = startCellWidthDp,
                            smoothLeftDp = startLeftDp,
                            smoothTopDp = startTopDp,
                        )
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val base = startDraft ?: return true
                when (mode) {
                    LayoutAdjustMode.MOVE -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx < 0) return true
                        val dxDp = (event.getX(idx) - downX) / density
                        val dyDp = (event.getY(idx) - downY) / density
                        val snap = WidgetPanelLayoutMath.snapPositionDp(
                            rawLeftDp = startLeftDp + dxDp,
                            rawTopDp = startTopDp + dyDp,
                            panelWidthDp = startPanelWDp,
                            panelHeightDp = startPanelHDp,
                            screenWidthDp = screenW,
                            screenHeightDp = screenH,
                            topInsetDp = cb.topInsetDp(),
                            bottomInsetDp = cb.bottomInsetDp(),
                        )
                        val enteredSnapX = snap.snapLineXRatio != null && snap.snapLineXRatio != lastSnapXRatio
                        val enteredSnapY = snap.snapLineYRatio != null && snap.snapLineYRatio != lastSnapYRatio
                        if (enteredSnapX || enteredSnapY) {
                            triggerHeavyClick()
                        }
                        lastSnapXRatio = snap.snapLineXRatio
                        lastSnapYRatio = snap.snapLineYRatio

                        val leftPct = (snap.leftDp / screenW * 100f).roundToInt().coerceIn(0, 100)
                        val topPct = (snap.topDp / screenH * 100f).roundToInt().coerceIn(0, 100)
                        val nextDraft = base.copy(marginLeftPercent = leftPct, marginTopPercent = topPct)
                        cb.onDraftPreview(
                            nextDraft,
                            mode,
                            snap.snapLineXRatio,
                            snap.snapLineYRatio,
                            hostView.context.getString(R.string.widget_adjust_hud_margins, leftPct, topPct),
                        )
                    }

                    LayoutAdjustMode.RESIZE_LEFT,
                    LayoutAdjustMode.RESIZE_RIGHT,
                    LayoutAdjustMode.RESIZE_TOP,
                    LayoutAdjustMode.RESIZE_BOTTOM,
                    LayoutAdjustMode.RESIZE_TOP_LEFT,
                    LayoutAdjustMode.RESIZE_TOP_RIGHT,
                    LayoutAdjustMode.RESIZE_BOTTOM_LEFT,
                    LayoutAdjustMode.RESIZE_BOTTOM_RIGHT,
                    -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx < 0) return true
                        val nextDraft = WidgetPanelLayoutMath.computeResizeDraft(
                            mode = mode,
                            startDraft = base,
                            startLeftDp = startLeftDp,
                            startTopDp = startTopDp,
                            cellWidthDp = startCellWidthDp,
                            pointerXDp = event.getX(idx) / density,
                            pointerYDp = event.getY(idx) / density,
                            screenWidthDp = screenW,
                            screenHeightDp = screenH,
                            panelExtraWidthDp = panelExtraWidthDp,
                            panelExtraHeightDp = panelExtraHeightDp,
                            topInsetDp = cb.topInsetDp(),
                        )
                        val gridKey = "${nextDraft.columnCount}x${nextDraft.displayRowCount}x${nextDraft.rowCount}"
                        if (gridKey != lastGridKey) {
                            lastGridKey = gridKey
                            triggerHeavyClick()
                        }
                        cb.onDraftPreview(
                            nextDraft,
                            mode,
                            null,
                            null,
                            buildHudForMode(mode, nextDraft, startCellWidthDp, cb),
                        )
                    }

                    LayoutAdjustMode.PINCH_CELL -> {
                        if (event.pointerCount < 2) return true
                        val span = pointerSpan(event)
                        if (span <= 1f || pinchStartSpan <= 1f) return true
                        val preview = WidgetPanelLayoutMath.computePinchPreview(
                            startDraft = base,
                            startLeftDp = startLeftDp,
                            startTopDp = startTopDp,
                            startCellWidthDp = startCellWidthDp,
                            scaleFactor = span / pinchStartSpan,
                            screenWidthDp = screenW,
                            screenHeightDp = screenH,
                            panelExtraWidthDp = panelExtraWidthDp,
                            panelExtraHeightDp = panelExtraHeightDp,
                            topInsetDp = cb.topInsetDp(),
                            bottomInsetDp = cb.bottomInsetDp(),
                        )
                        cb.onDraftPreview(
                            draft = preview.draft,
                            mode = mode,
                            snapXRatio = null,
                            snapYRatio = null,
                            hudMessage = hostView.context.getString(
                                R.string.widget_adjust_hud_cell_size,
                                preview.draft.cellWidthPercent,
                                preview.cellWidthDp.roundToInt(),
                            ),
                            smoothCellWidthDp = preview.cellWidthDp,
                            smoothLeftDp = preview.leftDp,
                            smoothTopDp = preview.topDp,
                        )
                    }

                    else -> Unit
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (mode == LayoutAdjustMode.PINCH_CELL && event.pointerCount <= 2) {
                    finishGesture(cb)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                finishGesture(cb)
                return true
            }
        }
        return true
    }

    private fun finishGesture(cb: Callback) {
        val draft = cb.currentDraft()
        val wasActive = mode != LayoutAdjustMode.NONE
        mode = LayoutAdjustMode.NONE
        activePointerId = MotionEvent.INVALID_POINTER_ID
        startDraft = null
        lastSnapXRatio = null
        lastSnapYRatio = null
        if (wasActive) {
            cb.onGestureActiveChanged(false)
            cb.onDraftPreview(draft, LayoutAdjustMode.NONE, null, null, null)
        }
    }

    private fun buildHudForMode(
        mode: LayoutAdjustMode,
        draft: WidgetPanelLayoutDraft,
        cellDp: Float,
        cb: Callback,
    ): String {
        val hidden = cb.currentHiddenCount(draft.columnCount, draft.rowCount)
        val hiddenSuffix = if (hidden > 0) {
            hostView.context.getString(R.string.widget_adjust_hud_hidden_suffix, hidden)
        } else {
            ""
        }
        return when (mode) {
            LayoutAdjustMode.MOVE -> hostView.context.getString(
                R.string.widget_adjust_hud_margins,
                draft.marginLeftPercent,
                draft.marginTopPercent,
            )
            LayoutAdjustMode.PINCH_CELL -> hostView.context.getString(
                R.string.widget_adjust_hud_cell_size,
                draft.cellWidthPercent,
                cellDp.roundToInt(),
            )
            else -> hostView.context.getString(
                R.string.widget_adjust_hud_grid,
                draft.columnCount,
                draft.displayRowCount,
                hiddenSuffix,
            )
        }
    }

    private fun pointerSpan(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        return hypot(
            (event.getX(0) - event.getX(1)).toDouble(),
            (event.getY(0) - event.getY(1)).toDouble(),
        ).toFloat()
    }

    /** 对齐一墨 `EFFECT_HEAVY_CLICK` + 40ms 合并防抖。 */
    fun triggerHeavyClick() {
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticTimeMs < HAPTIC_COALESCE_MS) return
        lastHapticTimeMs = now
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (hostView.context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                    ?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                hostView.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                runCatching {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                    return
                }
            }
        }
        hostView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    companion object {
        private const val HAPTIC_COALESCE_MS = 40L
    }
}
