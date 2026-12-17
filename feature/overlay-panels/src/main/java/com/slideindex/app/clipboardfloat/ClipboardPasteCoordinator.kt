package com.slideindex.app.clipboardfloat

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.widget.Toast
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.clipboard.ClipboardEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * FV-style paste: 2+ red-frame picker; 1 rect direct paste; 0 rects fall back to focused field.
 */
object ClipboardPasteCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun pasteEntry(
        service: AccessibilityService,
        context: Context,
        entry: ClipboardEntry,
        writeToClipboardFirst: Boolean = false,
        fvStyle: Boolean = false,
        onFinished: (PasteResult?) -> Unit,
    ) {
        scope.launch {
            if (writeToClipboardFirst) {
                com.slideindex.app.overlay.panels.PanelStashWriteHooks.writeClipboardEntry?.invoke(context, entry)
            }
            if (!fvStyle) {
                val result = withContext(Dispatchers.Default) {
                    ClipboardPasteHelper.pasteEntryToFocusedField(
                        service = service,
                        context = context,
                        entry = entry,
                    )
                }
                onFinished(result)
                return@launch
            }
            val targets = withContext(Dispatchers.IO) {
                ClipboardPasteTargetFinder.findTargetRects(service)
            }
            when {
                targets.isEmpty() -> {
                    val result = withContext(Dispatchers.Default) {
                        ClipboardPasteHelper.pasteEntryToFocusedField(
                            service = service,
                            context = context,
                            entry = entry,
                        )
                    }
                    onFinished(result)
                }
                targets.size == 1 -> {
                    val result = withContext(Dispatchers.Default) {
                        val rectResult = ClipboardPasteHelper.pasteAtScreenRect(
                            service = service,
                            context = context,
                            entry = entry,
                            rect = targets.single()
                        )
                        if (rectResult is PasteResult.Failure) {
                            ClipboardPasteHelper.pasteEntryToFocusedField(
                                service = service,
                                context = context,
                                entry = entry,
                            )
                        } else {
                            rectResult
                        }
                    }
                    onFinished(result)
                }
                else -> {
                    ClipboardPasteTargetOverlay.show(
                        context = context,
                        service = service,
                        targets = targets,
                        entry = entry,
                        onFinished = onFinished
                    )
                }
            }
        }
    }

    /**
     * 统一「粘贴」动作：把系统剪贴板当前内容交给目标输入框。
     *
     * 内容不经过历史库，也不回写/还原剪贴板；FV 模式只负责选目标输入框。
     */
    fun pasteCurrentClipboard(
        service: AccessibilityService,
        context: Context,
        fvStyle: Boolean = false,
        onFinished: (PasteResult?) -> Unit,
    ) {
        scope.launch {
            if (!fvStyle) {
                val result = withContext(Dispatchers.Default) {
                    ClipboardPasteHelper.pasteCurrentClipboardToFocusedField(service)
                }
                onFinished(result)
                return@launch
            }
            val targets = withContext(Dispatchers.IO) {
                ClipboardPasteTargetFinder.findTargetRects(service)
            }
            when {
                targets.isEmpty() -> {
                    val result = withContext(Dispatchers.Default) {
                        ClipboardPasteHelper.pasteCurrentClipboardToFocusedField(service)
                    }
                    onFinished(result)
                }
                targets.size == 1 -> {
                    val result = withContext(Dispatchers.Default) {
                        ClipboardPasteHelper.pasteCurrentClipboardAtScreenRect(service, targets.single())
                    }
                    onFinished(result)
                }
                else -> ClipboardPasteTargetOverlay.showCurrentClipboard(
                    context = context,
                    service = service,
                    targets = targets,
                    onFinished = onFinished,
                )
            }
        }
    }

    /** FV 红框点选后，粘贴系统剪贴板当前内容到该目标。 */
    fun pasteCurrentClipboardAtScreenRect(
        service: AccessibilityService,
        rect: Rect,
        onFinished: (PasteResult) -> Unit,
    ) {
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                ClipboardPasteHelper.pasteCurrentClipboardAtScreenRect(service, rect)
            }
            onFinished(result)
        }
    }

    /** Paste into a known screen rect (drag-ball / red-frame tap). Runs off the UI thread. */
    fun pasteEntryAtScreenRect(
        service: AccessibilityService,
        context: Context,
        entry: ClipboardEntry,
        rect: Rect,
        fvStyle: Boolean = false,
        onFinished: (PasteResult) -> Unit,
    ) {
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                if (!fvStyle) {
                    return@withContext ClipboardPasteHelper.pasteEntryToFocusedField(
                        service = service,
                        context = context,
                        entry = entry,
                    )
                }
                val rectResult = ClipboardPasteHelper.pasteAtScreenRect(
                    service = service,
                    context = context,
                    entry = entry,
                    rect = rect,
                )
                if (rectResult is PasteResult.Failure) {
                    ClipboardPasteHelper.pasteEntryToFocusedField(
                        service = service,
                        context = context,
                        entry = entry,
                    )
                } else {
                    rectResult
                }
            }
            onFinished(result)
        }
    }

    fun toastPasteFailure(context: Context, reason: PasteFailureReason) {
        val messageRes = when (reason) {
            PasteFailureReason.NO_ACTIVE_WINDOW -> R.string.clipboard_float_paste_no_window
            PasteFailureReason.NO_EDITABLE_FOCUS -> R.string.clipboard_float_paste_failed
            PasteFailureReason.PASTE_AND_INSERT_FAILED -> R.string.clipboard_float_paste_insert_failed
        }
        Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
    }
}
