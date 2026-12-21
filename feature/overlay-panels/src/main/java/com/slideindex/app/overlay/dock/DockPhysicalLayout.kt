package com.slideindex.app.overlay.dock

import android.annotation.SuppressLint
import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Dock 的位置全部按物理像素计算；强制 LTR，避免系统为阿拉伯语等 RTL 语言时，
 * Compose 的 Start/End 对齐把绝对坐标再镜像一次。
 */
@Composable
internal fun DockPhysicalLayout(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        content = content,
    )
}

/**
 * Dock 各窗口的 x/y 都是相对物理左边缘的偏移，不能使用会随系统 RTL 翻转的 Gravity.START。
 */
@SuppressLint("RtlHardcoded")
internal object DockWindowGravity {
    const val TOP_LEFT: Int = Gravity.TOP or Gravity.LEFT
    const val BOTTOM_LEFT: Int = Gravity.BOTTOM or Gravity.LEFT
}
