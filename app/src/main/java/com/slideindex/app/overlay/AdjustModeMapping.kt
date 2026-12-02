package com.slideindex.app.overlay

import android.content.Context
import com.slideindex.app.overlay.panels.PanelAdjustMode
import com.slideindex.app.util.BrightnessAdjustPanelStore
import com.slideindex.app.util.ContinuousAdjustController
import com.slideindex.app.util.VolumeAdjustPanelStore

/** `:app` 的连续调节模式 → 面板模块的枚举。 */
internal fun ContinuousAdjustController.Mode.toPanelMode(): PanelAdjustMode = when (this) {
    ContinuousAdjustController.Mode.VOLUME -> PanelAdjustMode.VOLUME
    ContinuousAdjustController.Mode.BRIGHTNESS -> PanelAdjustMode.BRIGHTNESS
}

/** 反向映射。 */
internal fun PanelAdjustMode.toAppMode(): ContinuousAdjustController.Mode = when (this) {
    PanelAdjustMode.VOLUME -> ContinuousAdjustController.Mode.VOLUME
    PanelAdjustMode.BRIGHTNESS -> ContinuousAdjustController.Mode.BRIGHTNESS
}

/** 该模式的调节面板是否允许显示；关闭只隐藏面板，调节链路照旧。 */
internal fun ContinuousAdjustController.Mode.isAdjustPanelVisible(context: Context): Boolean =
    when (this) {
        ContinuousAdjustController.Mode.VOLUME -> VolumeAdjustPanelStore.isPanelVisible(context)
        ContinuousAdjustController.Mode.BRIGHTNESS ->
            BrightnessAdjustPanelStore.isPanelVisible(context)
    }
