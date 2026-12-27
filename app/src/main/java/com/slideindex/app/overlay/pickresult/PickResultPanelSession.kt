package com.slideindex.app.overlay.pickresult

import android.content.BroadcastReceiver
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.view.WindowManager
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import com.slideindex.app.barcode.BarcodeScanResult
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.PickResultContentOrigin
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.overlay.ScreenshotLayoutMeta
import com.slideindex.app.settings.AppSettings
import kotlinx.coroutines.Job

/**
 * 取词面板的**状态**：会话级标志 + 面板内容（图片/文字/OCR/翻译）的可观察状态。
 *
 * 这些字段原先散在 `FloatBallPickResultPanel` 里（52 个私有可变字段），和窗口引用、
 * Handler、协程作用域混在一起，导致“现在到底处在哪个阶段”只能靠通读文件推断，
 * 也写不出断言。此处只做搬迁、不改行为。
 *
 * 迁移进度（每次搬迁都会更新）：
 * - 第一批：显示/关闭/截图抑制/搜索面板顶掉/拖动挂起等 10 个会话标志；
 * - 第二批：OCR 任务、文本模式记忆、图片列表与 OCR/翻译结果等 32 个内容状态。
 *
 * 仍在面板里的：`composeView` / `backHandler`（带自定义 getter/setter 的弱引用）、
 * `windowManager` / `layoutParams` / `appContext` / `owner` / `screenOffReceiver`
 * （窗口生命周期，下一步随窗口宿主一起搬）。
 */
class PickResultPanelSession {

    // ---------------------------------------------------------------- 会话级标志

    /** 面板当前是否处于"显示中"（含关闭动画期间）。 */
    var pickPanelVisible: Boolean = false

    /** 已经请求关闭，正在等退场动画/延迟拆卸。 */
    var panelDismissing: Boolean = false

    /** OCR 切换完成后自动收起键盘的标志。 */
    var ocrSwitchOnComplete: Boolean = false

    /** 本轮展示中用户手动选过文本来源；异步结果只能补内容，不能再改来源。 */
    var textSourceChosenByUser: Boolean = false

    /** 截图前临时抑制（隐藏窗口但保留会话）。 */
    var captureSuppressed: Boolean = false

    /** 截图抑制期间窗口被真正摘掉了（恢复时要重新挂）。 */
    var captureDetached: Boolean = false

    /** 被搜索面板顶掉、暂时隐藏。 */
    var hiddenBySearchPanel: Boolean = false

    /** 被搜索面板隐藏前的窗口 flags，用于原样恢复。 */
    var flagsBeforeSearchHide: Int = 0

    /** 延迟露出的代次：过期的 Runnable 必须自行放弃。 */
    var panelRevealGeneration: Int = 0

    /** 已经排了延迟露出，等截图/加载完成后执行。 */
    var deferredRevealPending: Boolean = false

    /** 当前展示正在等待延后截图落地（可能已提前揭示，也可能还在等图揭示）。 */
    var awaitingDeferredImage: Boolean = false

    /** 拖动进行中：面板挂起，避免和系统拖拽抢窗口。 */
    var dragSuspended: Boolean = false

    // ---------------------------------------------------------------- 任务与记忆

    /** 历史 OCR 任务；换图/关闭时要取消。 */
    var historyOcrJob: Job? = null

    /** 历史 OCR 请求序号：回调回来时对不上就丢弃。 */
    var historyOcrRequestId: Int = 0

    /** 本进程内最近一次「点词」状态：DataStore 回流有延迟，重开面板时以它为准。 */
    var rememberedTextMode: PickResultTextMode? = null

    /** 已交给 DataStore 的值，避免同一状态重复写盘。 */
    var persistedTextMode: PickResultTextMode? = null

    // ---------------------------------------------------------------- 面板内容状态

    var textState: MutableState<String?>? = null
    var screenshotState: MutableState<Bitmap?>? = null
    var panelImagesState: MutableState<List<Bitmap>>? = null
    var currentImageIndexState: MutableState<Int>? = null
    var contentOriginState: MutableState<PickResultContentOrigin>? = null
    var ownsPanelImagesState: MutableState<Boolean>? = null
    var ocrTextsByImageIndexState: MutableState<Map<Int, String>>? = null
    var activeTextState: MutableState<String>? = null
    var textModeState: MutableState<PickResultTextMode>? = null
    var a11yTextState: MutableState<String?>? = null
    var ocrTextState: MutableState<String?>? = null
    var textSourceState: MutableState<PickResultTextSource>? = null
    /** 「固定来源」锁：true 时自动来源切换（OCR 完成后自动切 OCR）不再生效。 */
    var textSourceLockedState: MutableState<Boolean>? = null
    /** 锁定时被拦下的「OCR 完成后自动切 OCR」请求；解锁后补上。 */
    var ocrAutoSwitchPending: Boolean = false
    var ocrAvailableState: MutableState<Boolean>? = null
    var ocrLoadingState: MutableState<Boolean>? = null
    var a11ySourceEnabledState: MutableState<Boolean>? = null
    var isShareImageOcrState: MutableState<Boolean>? = null
    var screenRectState: MutableState<Rect?>? = null
    var layoutMetaState: MutableState<ScreenshotLayoutMeta?>? = null
    var barcodeResultsState: MutableState<List<BarcodeScanResult>>? = null
    var showingTranslationState: MutableState<Boolean>? = null
    var translateLoadingState: MutableState<Boolean>? = null
    var settingsState: MutableState<AppSettings>? = null
    var panelRevealedState: MutableState<Boolean>? = null
    var imageViewerVisibleState: MutableState<Boolean>? = null

    // ---------------------------------------------------------------- 窗口动画与拖拽

    var panelVisibilityState: MutableTransitionState<Boolean>? = null
    var panelShowTokenState: MutableIntState? = null

    /** 延迟露出的兜底 Runnable；取消时要一起清掉。 */
    var deferredRevealFallback: Runnable? = null

    var dragImageUri: Uri? = null
    var dragImageSource: Bitmap? = null

    // ---------------------------------------------------------------- 窗口与组合生命周期

    /** Compose 内容宿主（窗口 attach 时创建，拆卸时 destroy）。 */
    var owner: OverlayComposeOwner? = null

    /** 当前窗口的 WindowManager（挂载与 updateViewLayout 用）。 */
    var windowManager: WindowManager? = null

    /** 当前窗口的 LayoutParams（重建 / 更新 flags 用）。 */
    var layoutParams: WindowManager.LayoutParams? = null

    /** 熄屏一次性回调；拆卸时要反注册。 */
    var screenOffReceiver: BroadcastReceiver? = null

    /** 清掉"关闭中/挂起"类状态；显示/抑制状态由各自流程维护。 */
    fun clearTransientState() {
        panelDismissing = false
        dragSuspended = false
    }
}
