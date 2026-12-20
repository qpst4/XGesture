package com.slideindex.app.overlay

import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.settings.GestureSettings
import com.slideindex.app.settings.OverlayBlurSettings
import com.slideindex.app.settings.OverlaySettings
import com.slideindex.app.settings.PrivilegeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy

/** 用同一帧完整快照更新宿主；不依赖另一个协程何时刷新仓库缓存。 */
internal fun Flow<AppSettings>.distinctOverlaySettings(): Flow<AppSettings> =
    distinctUntilChangedBy {
        OverlaySettingsFlowKey(
            gestureSettings = GestureSettings.from(it),
            overlaySettings = OverlaySettings.from(it),
            globalIconShape = it.globalIconShape,
            overlayBlur = it.overlayBlur,
            // 全局长按强行拖拽的触摸流由当前特权通道（Shizuku / Root）常驻，不跟浮层窗口一起重建。
            // 它的启用条件不在 Gesture/Overlay 切片里，必须单独进 key：
            // 否则改开关会被 distinctUntilChangedBy 吞掉，触摸流永远不会被拉起。
            globalPressDragEnabled = it.dragDropFlowEnabled && it.dragDropFlowGlobalPressEnabled,
            // 切换 Shizuku/Root 必须重建触摸流（旧连接指向旧通道）。
            privilegeMode = it.privilegeMode,
        )
    }

private data class OverlaySettingsFlowKey(
    val gestureSettings: GestureSettings,
    val overlaySettings: OverlaySettings,
    val globalIconShape: FvIconShape,
    val overlayBlur: OverlayBlurSettings,
    val globalPressDragEnabled: Boolean,
    val privilegeMode: PrivilegeMode,
)
