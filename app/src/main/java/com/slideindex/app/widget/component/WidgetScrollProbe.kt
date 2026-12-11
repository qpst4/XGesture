package com.slideindex.app.widget.component

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView

/**
 * 内置微件卡片注册给 [com.slideindex.app.widget.WidgetCardContainer] 的手势协商标签。
 *
 * 全部内置组件共用一条契约：面板只在 probe 命中的区域内、且该方向还有滚动余量时让位。
 * 没注册 probe 的卡片会落到 `WidgetTouchScrollUtils.canScrollAtPoint` 的兜底
 * （整块让给 Compose，面板翻不了页），所以新组件接入面板时必须用
 * [RegisterWidgetScrollProbe] 登记自己的可滚区域。
 */
internal val WIDGET_SCROLL_PROBE_TAG: Int = "widget_scroll_probe".hashCode()

/**
 * 内置微件卡片与外层面板协商滑动权。
 *
 * - `x` / `y`：卡片（ComposeView）局部坐标；
 * - `axis`：`0` 纵向、非 0 横向；
 * - `delta`：手指位移，负值 = 向左/向上（向后翻页、向下滚），正值 = 向右/向下。
 *
 * 返回 `true` 表示这一方向的滚动由卡片接管，面板本次手势让位；
 * 返回 `false`（含“没命中任何可滚区域”）表示把滚动交还面板。
 */
internal interface WidgetScrollProbe {
  fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean
}

/**
 * 一个可滚动区域：只有命中 [bounds] 时才按滚动状态的边界回答，区域外一律交还面板。
 *
 * [bounds] 用 lambda 读实时值：区域矩形由 `onGloballyPositioned` 持续更新，
 * 滚动状态必须逐次查询，不能在建 probe 时拍快照。
 */
internal class WidgetScrollArea(
  val horizontal: Boolean,
  val bounds: () -> Rect,
  private val canScrollBackward: () -> Boolean,
  private val canScrollForward: () -> Boolean,
) {
  fun contains(x: Float, y: Float): Boolean = bounds().contains(Offset(x, y))

  fun canScroll(delta: Float): Boolean = when {
    delta < 0f -> canScrollForward()
    delta > 0f -> canScrollBackward()
    else -> false
  }
}

/**
 * 由若干 [WidgetScrollArea] 拼成的 probe：轴匹配且命中的第一个区域说了算。
 *
 * 区域之间必须**互不重叠**（同一轴上）。互不重叠时“命中即返回”才能同时区分
 * “区域外（交还面板）”和“区域内但已到边界（也交还面板）”。
 */
internal class RegionScrollProbe(
  private val areas: () -> List<WidgetScrollArea>,
) : WidgetScrollProbe {
  override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
    if (delta == 0f) return false
    val horizontal = axis != 0
    for (area in areas()) {
      if (area.horizontal != horizontal) continue
      if (!area.contains(x, y)) continue
      return area.canScroll(delta)
    }
    return false
  }
}

/**
 * 把 probe 挂到承载卡片的 ComposeView 上，[keys] 变化时重新注册。
 *
 * probe 在 effect 内创建，闭包捕获当次组合的值；区域矩形与滚动状态请用 lambda 读实时值，
 * 只有会变化且决定行为的配置（例如「是否允许横向滑动」）才放进 [keys]。
 */
@Composable
internal fun RegisterWidgetScrollProbe(vararg keys: Any?, probe: () -> WidgetScrollProbe) {
  val view = LocalView.current
  val composeHost = remember(view) {
    generateSequence(view as View?) { it.parent as? View }
      .firstOrNull { it is ComposeView }
  }
  DisposableEffect(composeHost, *keys) {
    val registered = probe()
    composeHost?.setTag(WIDGET_SCROLL_PROBE_TAG, registered)
    onDispose {
      if (composeHost?.getTag(WIDGET_SCROLL_PROBE_TAG) === registered) {
        composeHost.setTag(WIDGET_SCROLL_PROBE_TAG, null)
      }
    }
  }
}
