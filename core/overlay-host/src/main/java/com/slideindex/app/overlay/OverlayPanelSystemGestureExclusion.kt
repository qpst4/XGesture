package com.slideindex.app.overlay

import android.graphics.Rect
import android.util.Log
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

/**
 * Reserves bottom (navigation) and optionally left-edge (back) strips for system gesture
 * indicators on full-screen overlay panel windows.
 *
 * When [excludeLeftBackEdge] is false, the overlay can receive back gestures to dismiss itself.
 */
object OverlayPanelSystemGestureExclusion {
    private const val BACK_EDGE_DP = 48f
    private val configTagKey: Int = "overlay_panel_system_gesture_exclusion".hashCode()
    private val logTagKey: Int = "overlay_panel_system_gesture_exclusion_log".hashCode()

    /**
     * 日志包：沿用返回链统一的 tag —— `adb logcat -s OverlayBack` 能看到
     * "这块浮窗把哪条边缘手势排除掉了"。矩形内的边缘手势归本窗，**系统返回手势进不来**。
     */
    private const val TAG = "OverlayBack"

    fun attach(
        view: View,
        excludeLeftBackEdge: Boolean = true
    ) {
        view.setTag(configTagKey, excludeLeftBackEdge)
        val layoutListener = View.OnLayoutChangeListener { target, _, _, _, _, _, _, _, _ ->
            updateExclusionRects(target)
        }
        view.addOnLayoutChangeListener(layoutListener)
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    updateExclusionRects(v)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    v.removeOnLayoutChangeListener(layoutListener)
                    v.setTag(configTagKey, null)
                    v.setTag(logTagKey, null)
                    ViewCompat.setSystemGestureExclusionRects(v, emptyList())
                }
            }
        )
        if (view.isAttachedToWindow) {
            updateExclusionRects(view)
        }
    }

    private fun updateExclusionRects(view: View) {
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) {
            ViewCompat.setSystemGestureExclusionRects(view, emptyList())
            return
        }
        val excludeLeft = view.getTag(configTagKey) as? Boolean ?: true
        val density = view.resources.displayMetrics.density
        val backEdgePx = if (excludeLeft) {
            (BACK_EDGE_DP * density).roundToInt().coerceIn(0, width)
        } else {
            0
        }
        val navBarPx = ViewCompat.getRootWindowInsets(view)
            ?.getInsets(WindowInsetsCompat.Type.systemGestures())
            ?.bottom
            ?: 0
        val rects = buildList {
            if (backEdgePx > 0) {
                add(Rect(0, 0, backEdgePx, height))
            }
            if (navBarPx > 0) {
                add(Rect(0, height - navBarPx, width, height))
            }
        }
        // 日志包：只在矩形变化时打一行（旋转 / insets 变化会重算），不刷屏。
        val label = rects.joinToString(prefix = "[", postfix = "]") {
            "${it.left},${it.top}-${it.right},${it.bottom}"
        }
        if (view.getTag(logTagKey) != label) {
            view.setTag(logTagKey, label)
            Log.i(
                TAG,
                "gesture exclusion: excludeLeftBackEdge=$excludeLeft width=$width height=$height" +
                    " rects=$label（矩形内的边缘手势归本窗，系统返回手势进不来）", // i18n-ignore
            )
        }
        ViewCompat.setSystemGestureExclusionRects(view, rects)
    }
}
