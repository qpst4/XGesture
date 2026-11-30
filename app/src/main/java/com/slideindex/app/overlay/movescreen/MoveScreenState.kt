package com.slideindex.app.overlay.movescreen

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「移动屏幕」松手后在准星落点执行的点击类型。
 *
 * 与 SideGesture 的 `ActionSettings.MoveScreen.Action` 一致，顺序也保持一致：
 * 弹窗从上到下就是 单击 / 双击 / 长按。
 */
enum class MoveScreenAction {
    TAP,
    DOUBLE_TAP,
    LONG_PRESS,
}

/** 松手时算出的落点与点击类型；由浮层交给无障碍注入器执行。 */
data class MoveScreenTarget(
    val x: Int,
    val y: Int,
    val action: MoveScreenAction,
)

/**
 * 「移动屏幕」的移动速率与悬停设置。
 *
 * 只保留旧截屏版实际用到的三项：移动速率、悬停弹窗开关、悬停延迟。
 * （旧版没有「快速移动加速」，该开关是后来的准星版才加的。）
 */
data class MoveScreenSettings(
    val rate: Float = 3f,
    val hoverDelayMs: Long = 600L,
    val popupEnabled: Boolean = true,
)

/** 与 SideGesture 的 `LongSlideState` 一致：记录按下原点与当前手指。 */
abstract class LongSlideState {

    var origin: Offset by mutableStateOf(Offset.Unspecified)
        protected set

    var finger: Offset by mutableStateOf(Offset.Unspecified)
        protected set

    open fun onDragStart(offset: Offset) {
        origin = offset
        finger = offset
    }

    open fun onDrag(dragAmount: Offset) {
        finger += dragAmount
    }

    open fun onDragEnd() {
        reset()
    }

    open fun onDragCancel() {
        reset()
    }

    protected open fun reset() {
        origin = Offset.Unspecified
        finger = Offset.Unspecified
    }
}

enum class MoveScreenPhase {
    Following,
    HoverPending,
    Selecting,
}

/**
 * 「移动屏幕」状态机，逻辑逐行移植自 SideGesture `feature/movescreen/MoveScreen.kt`：
 * - 准星目标 = origin + srcOffset + offset，等价于手指位移 ×(1 + rate)；
 * - 画面平移量 = offset = 手指位移 × rate；
 * - 悬停 600ms 弹菜单，目标冻结；离开菜单恢复跟随且不跳变；
 * - 松手有选择用选择项，无选择回退单击。
 */
@Stable
class MoveScreenState(
    private val settings: MoveScreenSettings,
    private val coroutineScope: CoroutineScope,
    private val hoverRadiusPx: Int,
    private val screenSizeProvider: () -> IntSize,
    private val hoverDelay: suspend (Long) -> Unit = { delay(it) },
    private val onActionSelected: () -> Unit = {},
) : LongSlideState() {

    var visible: Boolean by mutableStateOf(false)
        private set

    var offset: Offset by mutableStateOf(Offset.Zero)
        private set

    val fingerOnScreen: Offset by derivedStateOf {
        origin + srcOffset * 2f + (offset - srcOffset)
    }

    val displayFingerOnScreen: Offset
        get() = frozenTarget ?: fingerOnScreen

    var popupAnchor: Offset by mutableStateOf(Offset.Unspecified)
        private set

    var phase: MoveScreenPhase by mutableStateOf(MoveScreenPhase.Following)
        private set

    val showMoveScreenActionPopup: Boolean
        get() = phase == MoveScreenPhase.Selecting

    var pendingAction: MoveScreenAction? by mutableStateOf(null)
        private set

    private var srcOffset: Offset by mutableStateOf(Offset.Zero)
    private var longPressJob: Job? = null
    private var hoverBounds: Rect? = null
    private var popupBounds: Rect? = null
    private val actionBounds = mutableMapOf<MoveScreenAction, Rect>()
    private var frozenTarget: Offset? by mutableStateOf(null)
    private var hoverGeneration = 0L
    private var popupPointerMoved = false

    override fun onDragStart(offset: Offset) {
        super.onDragStart(offset)
        visible = true
    }

    override fun onDrag(dragAmount: Offset) {
        super.onDrag(dragAmount)

        if (phase == MoveScreenPhase.Selecting) {
            updatePopupSelection()
            return
        }

        offset += dragAmount * settings.rate
        srcOffset += dragAmount
        updateHoverState()
    }

    fun updateActionPopupBounds(bounds: Rect) {
        if (phase != MoveScreenPhase.Selecting) return
        popupBounds = bounds
        if (!bounds.contains(finger)) {
            resumeFollowing()
        } else if (popupPointerMoved) {
            updatePopupSelection()
        }
    }

    fun updateActionBounds(action: MoveScreenAction, bounds: Rect) {
        if (phase != MoveScreenPhase.Selecting) return
        actionBounds[action] = bounds
        if (popupPointerMoved) {
            updatePopupSelection()
        }
    }

    fun done(): MoveScreenTarget {
        val target = if (phase == MoveScreenPhase.Selecting) {
            frozenTarget ?: fingerOnScreen
        } else {
            fingerOnScreen
        }
        return MoveScreenTarget(
            x = target.x.toInt(),
            y = target.y.toInt(),
            action = if (phase == MoveScreenPhase.Selecting) {
                pendingAction ?: MoveScreenAction.TAP
            } else {
                MoveScreenAction.TAP
            },
        )
    }

    override fun reset() {
        super.reset()
        visible = false
        offset = Offset.Zero
        srcOffset = Offset.Zero
        invalidateHover()
        popupBounds = null
        actionBounds.clear()
        frozenTarget = null
        popupAnchor = Offset.Unspecified
        pendingAction = null
        popupPointerMoved = false
        phase = MoveScreenPhase.Following
    }

    private fun updatePopupSelection() {
        popupPointerMoved = true
        val popupBounds = popupBounds ?: return
        if (!popupBounds.contains(finger)) {
            resumeFollowing()
            return
        }

        val action = MoveScreenAction.entries.firstOrNull {
            actionBounds[it]?.contains(finger) == true
        }
        if (pendingAction == action) return
        pendingAction = action
        if (action != null) {
            onActionSelected()
        }
    }

    private fun resumeFollowing() {
        invalidateHover()
        popupBounds = null
        actionBounds.clear()
        frozenTarget = null
        pendingAction = null
        popupPointerMoved = false
        phase = MoveScreenPhase.Following
        updateHoverState()
    }

    private fun updateHoverState() {
        if (!settings.popupEnabled) {
            cancelPendingHover()
            return
        }

        val target = fingerOnScreen
        val screenSize = screenSizeProvider()
        if (target.x.toInt() !in 0..screenSize.width ||
            target.y.toInt() !in 0..screenSize.height
        ) {
            cancelPendingHover()
            return
        }

        val currentHoverBounds = hoverBounds
        if (currentHoverBounds != null && currentHoverBounds.contains(finger)) return

        hoverBounds = Rect(center = finger, radius = hoverRadiusPx.toFloat())
        longPressJob?.cancel()
        hoverGeneration++
        val generation = hoverGeneration
        phase = MoveScreenPhase.HoverPending
        longPressJob = coroutineScope.launch {
            hoverDelay(settings.hoverDelayMs)
            if (generation != hoverGeneration || phase != MoveScreenPhase.HoverPending) {
                return@launch
            }
            frozenTarget = fingerOnScreen
            popupAnchor = finger
            pendingAction = null
            popupBounds = null
            actionBounds.clear()
            popupPointerMoved = false
            hoverBounds = null
            phase = MoveScreenPhase.Selecting
            longPressJob = null
        }
    }

    private fun cancelPendingHover() {
        if (phase != MoveScreenPhase.HoverPending && longPressJob == null) return
        invalidateHover()
        phase = MoveScreenPhase.Following
    }

    private fun invalidateHover() {
        hoverGeneration++
        longPressJob?.cancel()
        longPressJob = null
        hoverBounds = null
    }
}
