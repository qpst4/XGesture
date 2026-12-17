package com.slideindex.app.textediting

import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.slideindex.app.R
import com.slideindex.app.clipboardfloat.ClipboardPasteCoordinator
import com.slideindex.app.clipboardfloat.PasteResult
import com.slideindex.app.gesture.CursorMovement
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.util.TaskManagerUtil
import com.slideindex.app.privilege.PrivilegeGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owned by the accessibility service; actions and the toolbar share this instance. */
class TextEditingController(
    private val service: SlideIndexAccessibilityService,
    private val clipboardPasteFvStyle: () -> Boolean,
) {
    private val main = Handler(Looper.getMainLooper())
    private val toolbar = TextEditingToolbar(service, this)
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun perform(action: GestureAction): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { perform(action) }
            return true
        }
        if (action == GestureAction.EditToolbar) return toolbar.toggle().also {
            if (!it) fail(R.string.text_editing_unsupported)
        }
        if (action == GestureAction.ClipboardPaste) {
            ClipboardPasteCoordinator.pasteCurrentClipboard(
                service = service,
                context = service,
                fvStyle = clipboardPasteFvStyle(),
                onFinished = { result ->
                    if (result is PasteResult.Failure) {
                        ClipboardPasteCoordinator.toastPasteFailure(service, result.reason)
                    }
                },
            )
            return true
        }
        val node = focusedNode() ?: return fail(R.string.text_editing_no_focus)
        return try {
            val result = when (action) {
                GestureAction.TextCopy -> node.performAction(AccessibilityNodeInfo.ACTION_COPY)
                GestureAction.TextCut -> node.performAction(AccessibilityNodeInfo.ACTION_CUT)
                GestureAction.TextSelectAll -> {
                    val text = node.text
                    !node.isPassword && text != null && select(node, 0, text.length)
                }
                GestureAction.SelectWordAtCursor -> {
                    if (node.isPassword || node.textSelectionStart != node.textSelectionEnd) false
                    else TextBoundaries.word(node.text?.toString().orEmpty(), node.textSelectionStart)
                        ?.let { select(node, it.first, it.last + 1) } ?: false
                }
                GestureAction.TextDelete -> editorKey(node, KeyEvent.KEYCODE_DEL)
                GestureAction.TextUndo -> contextAction(node, android.R.id.undo)
                GestureAction.TextRedo -> contextAction(node, android.R.id.redo)
                is GestureAction.MoveCursor -> move(node, action.movement, false)
                else -> false
            }
            if (!result) fail(R.string.text_editing_unsupported) else true
        } catch (_: RuntimeException) {
            fail(R.string.text_editing_unsupported)
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    fun arrow(movement: CursorMovement, extend: Boolean) {
        val node = focusedNode() ?: run { fail(R.string.text_editing_no_focus); return }
        try {
            if (!move(node, movement, extend)) fail(R.string.text_editing_unsupported)
        } catch (_: RuntimeException) {
            fail(R.string.text_editing_unsupported)
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private fun move(node: AccessibilityNodeInfo, movement: CursorMovement, extend: Boolean): Boolean {
        if (node.isPassword) return false
        val text = node.text?.toString() ?: return false
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start !in 0..text.length || end !in 0..text.length) return false
        val endpoint = TextBoundaries.endpoint(text, end, movement)
        if (endpoint != null) return select(node, if (extend) start else endpoint, endpoint)
        val granularity = when (movement) {
            CursorMovement.PREVIOUS_CHARACTER, CursorMovement.NEXT_CHARACTER -> AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
            CursorMovement.PREVIOUS_WORD, CursorMovement.NEXT_WORD -> AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD
            CursorMovement.PREVIOUS_LINE, CursorMovement.NEXT_LINE -> AccessibilityNodeInfo.MOVEMENT_GRANULARITY_LINE
            else -> return false
        }
        val previous = movement in listOf(CursorMovement.PREVIOUS_CHARACTER, CursorMovement.PREVIOUS_WORD, CursorMovement.PREVIOUS_LINE)
        return node.performAction(
            if (previous) AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY else AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT, granularity)
                putBoolean(AccessibilityNodeInfo.ACTION_ARGUMENT_EXTEND_SELECTION_BOOLEAN, extend)
            },
        )
    }

    private fun select(node: AccessibilityNodeInfo, start: Int, end: Int): Boolean =
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end)
        })

    private fun contextAction(node: AccessibilityNodeInfo, id: Int): Boolean {
        if (Build.VERSION.SDK_INT < 33) return privilegedKey(
            if (id == android.R.id.undo) "input keycombination 113 54" else "input keycombination 113 59 54",
            node.packageName?.toString(),
        )
        val ime = service.inputMethod ?: return false
        if (ime.currentInputEditorInfo?.packageName != node.packageName?.toString()) return false
        val connection = ime.currentInputConnection ?: return false
        connection.performContextMenuAction(id)
        // The accessibility input API is asynchronous and does not report editor acceptance.
        return true
    }

    private fun editorKey(node: AccessibilityNodeInfo, code: Int): Boolean {
        if (Build.VERSION.SDK_INT < 33) return privilegedKey("input keyevent $code", node.packageName?.toString())
        val ime = service.inputMethod ?: return false
        if (ime.currentInputEditorInfo?.packageName != node.packageName?.toString()) return false
        val connection = ime.currentInputConnection ?: return false
        val now = SystemClock.uptimeMillis()
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
        return true
    }

    private fun privilegedKey(command: String, packageName: String?): Boolean {
        if (!TaskManagerUtil.hasPrivilegedAccess()) return false
        scope.launch {
            // Recheck immediately before dispatch; never send a delayed delete to another app.
            if (focusIdentity()?.substringBefore('|') != packageName) return@launch
            val result = withContext(Dispatchers.IO) {
                TaskManagerUtil.runShellCommandLine(command, useRoot = PrivilegeGateway.isRootMode())
            }
            if (!result.success) fail(R.string.text_editing_unsupported)
        }
        return true
    }

    internal fun focusIdentity(): String? {
        val node = focusedNode() ?: return null
        return try {
            val bounds = android.graphics.Rect().also { node.getBoundsInScreen(it) }
            "${node.packageName}|${node.windowId}|${node.viewIdResourceName}|$bounds"
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private fun focusedNode(): AccessibilityNodeInfo? {
        // FOCUS_INPUT, not accessibility focus: touching the toolbar must not retarget editing.
        service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { node ->
            if (node.isFocused && node.isVisibleToUser && (node.isEditable || node.text != null)) return node
            @Suppress("DEPRECATION")
            node.recycle()
        }
        val windows = service.windows.orEmpty()
        try {
            for (window in windows.sortedByDescending { it.isFocused || it.isActive }) {
                if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = window.root ?: continue
                try {
                    val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: continue
                    if (node.isFocused && node.isVisibleToUser && (node.isEditable || node.text != null)) return node
                    @Suppress("DEPRECATION")
                    node.recycle()
                } finally {
                    @Suppress("DEPRECATION")
                    root.recycle()
                }
            }
            return null
        } finally {
            @Suppress("DEPRECATION")
            windows.forEach { it.recycle() }
        }
    }

    fun onInputFocusChanged() = toolbar.onInputFocusChanged()

    private fun fail(message: Int): Boolean {
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
        return false
    }

    fun destroy() {
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        toolbar.destroy()
    }
}
