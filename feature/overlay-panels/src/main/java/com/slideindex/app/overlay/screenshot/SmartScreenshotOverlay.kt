package com.slideindex.app.overlay.screenshot

import com.slideindex.app.overlay.overlayHostContext

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.slideindex.app.overlay.history.HistoryDragPreview
import com.slideindex.app.overlay.history.HistoryEntryDragHelper
import com.slideindex.app.overlay.dragdrop.DragFlowSession
import com.slideindex.app.overlay.dragdrop.DragFlowSource
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.overlay.OverlayComposeDialogHost
import com.slideindex.app.overlay.buildScreenshotLayoutMeta
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import com.slideindex.app.util.PermissionHelper
import kotlin.math.roundToInt

@SuppressLint("StaticFieldLeak")
object SmartScreenshotOverlay {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var dialogHost: OverlayComposeDialogHost? = null
    private val state = SmartScreenshotState()
    private var overlayContext: Context? = null
    private var screenshotBitmap: Bitmap? = null

    val isShowing: Boolean get() = dialogHost != null && state.visible

    /**
     * @param freeSelection 默认 true：不显示预设框，由用户拖动框选；
     *                      传 false 可恢复旧的「居中固定框」行为。
     */
    fun show(
        context: Context,
        screenshot: Bitmap,
        freeSelection: Boolean = true,
        /** 长截图：进入后直接选中整张长图。 */
        selectAll: Boolean = false,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, screenshot, freeSelection, selectAll) }
            return
        }

        if (!PermissionHelper.canDrawOverlays(context)) {
            context.startActivity(PermissionHelper.overlaySettingsIntent(context))
            return
        }

        val hostContext = overlayHostContext() ?: context.applicationContext
        overlayContext = hostContext
        screenshotBitmap = screenshot
        val minSelectionPx = (48 * hostContext.resources.displayMetrics.density).toInt()
        state.show(screenshot, minSelectionPx, freeSelection)
        if (selectAll) state.selectFullImage()

        val host = dialogHost ?: OverlayComposeDialogHost(
            context = hostContext,
            fullScreen = true
        ).also { dialogHost = it }

        host.show(
            onBackPressed = {
                dismiss()
                true
            }
        ) {
            OverlayAwareModuleTheme {
                SmartScreenshotEditor(
                    bitmap = screenshot,
                    state = state,
                    onCancel = { dismiss() },
                    onSave = {
                        val cropped = ScreenshotCropper.crop(screenshot, state.selectionRect, state.shape, state.freeformPath)
                        val uri = ScreenshotStorage.saveToGallery(hostContext, cropped)
                        if (uri != null) {
                            Toast.makeText(hostContext, R.string.smart_screenshot_saved, Toast.LENGTH_SHORT).show()
                        }
                        dismiss()
                    },
                    onCopy = {
                        val cropped = ScreenshotCropper.crop(screenshot, state.selectionRect, state.shape, state.freeformPath)
                        val uri = ScreenshotStorage.createClipboardUri(hostContext, cropped)
                        if (uri != null) {
                            ScreenshotStorage.copyToClipboard(hostContext, uri)
                            Toast.makeText(hostContext, R.string.smart_screenshot_copied, Toast.LENGTH_SHORT).show()
                        }
                        dismiss()
                    },
                    onShare = {
                        val cropped = ScreenshotCropper.crop(screenshot, state.selectionRect, state.shape, state.freeformPath)
                        val uri = ScreenshotStorage.createShareUri(hostContext, cropped)
                        if (uri != null) {
                            ScreenshotStorage.share(hostContext, uri)
                        }
                        dismiss()
                    },
                    onPin = {
                        val cropped = ScreenshotCropper.crop(screenshot, state.selectionRect, state.shape, state.freeformPath)
                        val rect = android.graphics.Rect(
                            state.selectionRect.left.roundToInt(),
                            state.selectionRect.top.roundToInt(),
                            state.selectionRect.right.roundToInt(),
                            state.selectionRect.bottom.roundToInt()
                        )
                        val layoutMeta = buildScreenshotLayoutMeta(
                            bitmap = screenshot,
                            screenWidthPx = hostContext.resources.displayMetrics.widthPixels,
                            screenHeightPx = hostContext.resources.displayMetrics.heightPixels
                        )
                        com.slideindex.app.overlay.panels.PanelStashWriteHooks.pinImage
            ?.invoke(hostContext, cropped, rect, layoutMeta)
                        dismiss()
                    },
                    onWordSegmentation = {
                        val cropped = ScreenshotCropper.crop(screenshot, state.selectionRect, state.shape, state.freeformPath)
                        val rect = android.graphics.Rect(
                            state.selectionRect.left.roundToInt(),
                            state.selectionRect.top.roundToInt(),
                            state.selectionRect.right.roundToInt(),
                            state.selectionRect.bottom.roundToInt()
                        )
                        val layoutMeta = buildScreenshotLayoutMeta(
                            bitmap = screenshot,
                            screenWidthPx = hostContext.resources.displayMetrics.widthPixels,
                            screenHeightPx = hostContext.resources.displayMetrics.heightPixels
                        )
                        SmartScreenshotOcr.pickTextFromBitmap(hostContext, cropped, screenRect = rect, layoutMeta = layoutMeta)
                        dismiss()
                    },
                    onEdit = {
                        val cropped = ScreenshotCropper.crop(screenshot, state.selectionRect, state.shape, state.freeformPath)
                        val rect = android.graphics.Rect(
                            state.selectionRect.left.roundToInt(),
                            state.selectionRect.top.roundToInt(),
                            state.selectionRect.right.roundToInt(),
                            state.selectionRect.bottom.roundToInt()
                        )
                        val layoutMeta = buildScreenshotLayoutMeta(
                            bitmap = screenshot,
                            screenWidthPx = hostContext.resources.displayMetrics.widthPixels,
                            screenHeightPx = hostContext.resources.displayMetrics.heightPixels
                        )
                        val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot
                            ?.invoke(hostContext)
                        val targetPackage = settings?.defaultImageViewerPackage
                        val opened = com.slideindex.app.overlay.panels.PanelRuntimeHooks.viewScreenshot
                            ?.invoke(hostContext, cropped, targetPackage, rect) ?: false
                        if (opened) {
                            dismiss()
                        }
                    },
                    onDragOut = { startDragOut() },
                )
            }
        }
    }

    /**
     * 长按已提交的选区 → 把裁好的图交给系统拖拽。
     *
     * 关键点：整屏浮层必须先隐藏并置 `FLAG_NOT_TOUCHABLE`，否则 drop 永远落回自己身上
     * （屏幕绘制 / 全局复制都踩过同一个坑）。拖拽结束后：
     * - 被流转栏认领 → 由它按落点 restore / discard；
     * - 没有被认领且投放被接住 → 关掉浮层（截图动作完成）；
     * - 投放被拒 / 取消 → 恢复浮层，用户可以继续编辑。
     */
    private fun startDragOut() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { startDragOut() }
            return
        }
        val host = dialogHost ?: return
        val context = overlayContext ?: return
        val view = host.rootView ?: return
        val screenshot = screenshotBitmap ?: return
        val cropped = ScreenshotCropper.crop(
            screenshot,
            state.selectionRect,
            state.shape,
            state.freeformPath,
        )
        val uri = ScreenshotStorage.createShareUri(context, cropped)
        if (uri == null) {
            Toast.makeText(context, R.string.smart_screenshot_saved_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val clipData = ClipData.newUri(context.contentResolver, "Screenshot", uri)
        var rejected = false
        val source = DragFlowSource(
            onRestore = { host.setDragHidden(false) },
            onDiscard = { dismiss() },
        )
        val started = HistoryEntryDragHelper.startDrag(
            view = view,
            clipData = clipData,
            preview = HistoryDragPreview(bitmap = cropped),
            onDragStart = {},
            onDragEnd = {
                // 流转栏没认领时由源自己收尾：投放成功就关，被拒/取消恢复浮层。
                if (!rejected && !source.claimed) dismiss()
            },
            onDropRejected = {
                rejected = true
                host.setDragHidden(false)
            },
            dragFlowSource = source,
        )
        if (started) {
            // 起拖成功后再让出触摸：拖影已经交给系统，此时隐藏不会中断会话。
            host.setDragHidden(true)
        } else {
            runCatching { DragFlowSession.end(source) }
            Toast.makeText(context, R.string.smart_screenshot_drag_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        state.dismiss()
        dialogHost?.dismiss()
        dialogHost = null
        overlayContext = null
        screenshotBitmap = null
    }
}
