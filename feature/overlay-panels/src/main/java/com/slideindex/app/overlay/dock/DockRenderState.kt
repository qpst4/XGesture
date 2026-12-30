package com.slideindex.app.overlay.dock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.slideindex.app.settings.DockBarAlignment
import com.slideindex.app.settings.DockConfig
import com.slideindex.app.settings.DockEdge

internal data class DockAppShortcutEntry(
    val id: String,
    val label: String,
)

internal data class DockAppMenuState(
    val packageName: String,
    val label: String,
    val anchorAlongStagePx: Float,
    val anchorNormalDp: Float,
    val fromRecentSection: Boolean,
    val cloneUserId: Int = 0,
    val hoveredAction: DockAppMenuAction? = null,
    val appShortcuts: List<DockAppShortcutEntry> = emptyList(),
    val hoveredShortcutId: String? = null,
)

internal class DockItemAnimState(
    var scale: Float = 1f,
    var scaleVel: Float = 0f,
    var offsetPx: Float = 0f,
    var offsetVel: Float = 0f,
    var appear: Float = 1f,
    var appearVel: Float = 0f,
)

internal class DockBubbleRenderState {
    var text by mutableStateOf("")
    var isCancel by mutableStateOf(false)
    var alpha by mutableFloatStateOf(0f)
    var alphaVel: Float = 0f
    var alongStagePx by mutableFloatStateOf(0f)
    var alongVel: Float = 0f
    var normalDp by mutableFloatStateOf(0f)
    var normalVel: Float = 0f
    var bounce by mutableFloatStateOf(0f)
    var bounceVel: Float = 0f
    var anchorAlongStagePx by mutableFloatStateOf(0f)
    /** 非空时表示气泡正在锚定文件夹内的子图标（目标法向距离 dp）。 */
    var customTargetNormalDp: Float? = null
    var shownAtMs: Long = 0L
    var targetVisible: Boolean = false
}

/**
 * Dock 逐帧渲染状态容器，由 `DockOverlayManager` 的弹簧协程与手势状态机驱动。
 */
internal class DockRenderState {
    var config by mutableStateOf(DockConfig())
    var palette by mutableStateOf(DockPalette.resolve(DockConfig(), isSystemDark = true))
    var displayModel by mutableStateOf(DockDisplayModel(emptyList(), 0, 0))
    var barGeometry by mutableStateOf<DockBarGeometry?>(null)
    var layoutFrame by mutableStateOf<DockLayoutFrame?>(null)

    /** 展开进度 s：0 = 胶囊，1 = 展开（上拉阻尼可达 ~1.045）。 */
    var foldProgress by mutableFloatStateOf(1f)
    var foldVel: Float = 0f

    /** 显隐/整体缩放 r：1 = 可见，0 = 隐藏退场。 */
    var presence by mutableFloatStateOf(0f)
    var presenceVel: Float = 0f

    /** 放大镜每项实时缩放、主轴换位偏移与淡入快照（同长度）。 */
    var itemScales by mutableStateOf(FloatArray(0))
    var itemOffsetsPx by mutableStateOf(FloatArray(0))
    var itemAppears by mutableStateOf(FloatArray(0))

    /** 文件夹展开进度 L（0..1）与当前打开的文件夹条目/几何。 */
    var folderOpenProgress by mutableFloatStateOf(0f)
    var folderOpenVel: Float = 0f
    var folderIsOpening by mutableStateOf(true)
    var openFolderIndex by mutableIntStateOf(-1)
    var openFolderEntry by mutableStateOf<DockEntry.Folder?>(null)
    var openFolderGeometry by mutableStateOf<DockFolderGeometry?>(null)
    var hoveredFolderChildIndex by mutableIntStateOf(-1)
    var folderChildHoverScales by mutableStateOf(FloatArray(0))
    var folderChildFocusAlphas by mutableStateOf(FloatArray(0))

    /** 点击 320ms 抬升包络（0..1）与对应项索引。 */
    var clickLiftIndex by mutableIntStateOf(-1)
    var clickLiftProgress by mutableFloatStateOf(0f)

    /** 气泡标签浮层（悬停/放大镜高亮名称 + 远离「松开取消」红底气泡）。 */
    val bubble = DockBubbleRenderState()

    /** 长按固定动作拖动贴边时的目标边缘、档位插槽与手指位置。 */
    var edgeRepositionTarget by mutableStateOf<DockEdge?>(null)
    var edgeRepositionAlignment by mutableStateOf<DockBarAlignment?>(null)
    var edgeRepositionPointerStageX by mutableFloatStateOf(0f)
    var edgeRepositionPointerStageY by mutableFloatStateOf(0f)

    /** 长按 App 图标弹出的方向快捷菜单。 */
    var appMenuState by mutableStateOf<DockAppMenuState?>(null)
    var appMenuVisible by mutableStateOf(false)

    /** 每次逐帧更新递增，通知 Canvas 重绘。 */
    var frameTick by mutableIntStateOf(0)
}
