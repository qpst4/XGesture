package com.slideindex.app.textediting

import android.accessibilityservice.InputMethod
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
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
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.ClipboardCard
import com.slideindex.app.widget.component.ComponentFloatOverlayWindow
import com.slideindex.app.privilege.PrivilegeGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CursorMoveResult { MOVED, AT_BOUNDARY, UNSUPPORTED }

internal enum class BackspaceStepResult { DELETED, AT_BOUNDARY, UNSUPPORTED }

/** Owned by the accessibility service; actions and the toolbar share this instance. */
class TextEditingController(
    private val service: SlideIndexAccessibilityService,
    private val clipboardPasteFvStyle: () -> Boolean,
) {
    private val main = Handler(Looper.getMainLooper())
    private val toolbar = TextEditingToolbar(service, this)
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastSwipeDelete: SwipeDeleteUndo? = null
    private var deleteRequestGeneration = 0L

    private data class SwipeDeleteUndo(
        val fieldIdentity: String,
        val deletedPrefix: String,
        val expectedText: String,
        val originalSelectionStart: Int,
        val originalSelectionEnd: Int,
    )

    fun perform(action: GestureAction): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { perform(action) }
            return true
        }
        if (action == GestureAction.EditToolbar) return toolbar.toggle().also {
            if (!it) fail(R.string.text_editing_unsupported)
        }
        if (action == GestureAction.ClipboardPaste) {
            lastSwipeDelete = null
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
        if (action == GestureAction.ClipboardFloat) {
            if (ComponentFloatOverlayWindow.isComponentShowing(BuiltinComponentCatalog.TYPE_CLIPBOARD)) {
                return ComponentFloatOverlayWindow.toggleCollapsed(BuiltinComponentCatalog.TYPE_CLIPBOARD)
            }
            val shown = ComponentFloatOverlayWindow.show(
                context = service,
                componentType = BuiltinComponentCatalog.TYPE_CLIPBOARD,
            ) {
                ClipboardCard(resetCategoryOnEnter = true)
            }
            if (!shown) fail(R.string.text_editing_unsupported)
            return shown
        }
        val node = focusedNode() ?: return fail(R.string.text_editing_no_focus)
        return try {
            val result = when (action) {
                GestureAction.TextCopy -> node.performAction(AccessibilityNodeInfo.ACTION_COPY)
                GestureAction.TextCut -> {
                    lastSwipeDelete = null
                    node.performAction(AccessibilityNodeInfo.ACTION_CUT)
                }
                GestureAction.TextSelectAll -> {
                    val text = node.text
                    !node.isPassword && text != null && select(node, 0, text.length)
                }
                GestureAction.SelectWordAtCursor -> {
                    if (node.isPassword || node.textSelectionStart != node.textSelectionEnd) false
                    else TextBoundaries.word(node.text?.toString().orEmpty(), node.textSelectionStart)
                        ?.let { select(node, it.first, it.last + 1) } ?: false
                }
                GestureAction.TextDelete -> {
                    lastSwipeDelete = null
                    editorKey(node, KeyEvent.KEYCODE_DEL)
                }
                GestureAction.TextClearAll -> clearAllText(node)
                GestureAction.TextClearBeforeCursor -> clearBeforeCursorText(node)
                GestureAction.SelectBeforeCursor -> selectBeforeCursorText(node)
                GestureAction.SelectAfterCursor -> selectAfterCursorText(node)
                GestureAction.TextUndo -> {
                    deleteRequestGeneration++
                    contextAction(node, android.R.id.undo)
                }
                GestureAction.TextRedo -> {
                    deleteRequestGeneration++
                    contextAction(node, android.R.id.redo)
                }
                is GestureAction.MoveCursor -> move(node, action.movement, false) != CursorMoveResult.UNSUPPORTED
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

    /** 长按连删的一步；只操作当前焦点框，选区优先于退格。 */
    internal fun backspaceStep(): BackspaceStepResult {
        if (Build.VERSION.SDK_INT < 33) return BackspaceStepResult.UNSUPPORTED
        val node = focusedNode() ?: return BackspaceStepResult.UNSUPPORTED
        try {
            node.refresh()
            val text = accessibleInputText(node)
            val start = node.textSelectionStart
            val end = node.textSelectionEnd
            if (text != null) {
                if (text.isEmpty() && start < 0 && end < 0) return BackspaceStepResult.AT_BOUNDARY
                if (start !in 0..text.length || end !in 0..text.length) return BackspaceStepResult.UNSUPPORTED
                if (start == end && start == 0) return BackspaceStepResult.AT_BOUNDARY
            } else if ((start == 0 && end == 0) || (start < 0 && end < 0)) {
                return BackspaceStepResult.AT_BOUNDARY
            }
            lastSwipeDelete = null
            return if (editorKey(node, KeyEvent.KEYCODE_DEL)) {
                BackspaceStepResult.DELETED
            } else {
                BackspaceStepResult.UNSUPPORTED
            }
        } catch (_: RuntimeException) {
            return BackspaceStepResult.UNSUPPORTED
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private fun clearAllText(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return false
        node.refresh()
        val text = accessibleInputText(node).orEmpty()
        if (text.isEmpty()) return true
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start !in 0..text.length || end !in 0..text.length) return false
        return startHostUndoableDelete(node, text, text.length, start, end, rememberUndo = false)
    }

    private fun clearBeforeCursorText(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return false
        node.refresh()
        val text = accessibleInputText(node).orEmpty()
        if (text.isEmpty()) return true
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start !in 0..text.length || end !in 0..text.length) return false
        val rangeEnd = if (start != end) maxOf(start, end) else start
        if (rangeEnd <= 0) return true
        return startHostUndoableDelete(node, text, rangeEnd, start, end, rememberUndo = false)
    }

    private fun selectBeforeCursorText(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return false
        node.refresh()
        val text = accessibleInputText(node).orEmpty()
        if (text.isEmpty()) return true
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start !in 0..text.length || end !in 0..text.length) return false
        val targetEnd = maxOf(start, end)
        if (targetEnd <= 0 || minOf(start, end) == 0) return true
        deleteRequestGeneration++
        return select(node, 0, targetEnd)
    }

    private fun selectAfterCursorText(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return false
        node.refresh()
        val text = accessibleInputText(node).orEmpty()
        if (text.isEmpty()) return true
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start !in 0..text.length || end !in 0..text.length) return false
        val targetStart = minOf(start, end)
        if (targetStart >= text.length || maxOf(start, end) == text.length) return true
        deleteRequestGeneration++
        return select(node, targetStart, text.length)
    }

    /**
     * Backspace 上滑：删掉光标前全部内容；光标前为空则清空整个文本框。
     * 只记这一次删除的纯文本快照，下滑撤回不依赖宿主编辑器自己的撤销栈。
     */
    internal fun deleteBeforeCursorOrClearAll(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val node = focusedNode() ?: return false
        try {
            node.refresh()
            if (node.isPassword) return false
            val text = accessibleInputText(node) ?: return false
            val start = node.textSelectionStart
            val end = node.textSelectionEnd
            if (start !in 0..text.length || end !in 0..text.length) return false
            val rangeEnd = when {
                start != end -> maxOf(start, end)
                start > 0 -> start
                else -> text.length
            }
            if (rangeEnd <= 0) return false
            return startHostUndoableDelete(node, text, rangeEnd, start, end, rememberUndo = true)
        } catch (_: RuntimeException) {
            lastSwipeDelete = null
            return false
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    /** 部分机型/连续测试后的无障碍输入连接会静默丢弃编辑命令；直接 SET_TEXT 更可靠。 */
    private fun replaceTextWithSelection(
        node: AccessibilityNodeInfo,
        text: CharSequence,
        selectionStart: Int,
        selectionEnd: Int,
    ): Boolean {
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) return false
        node.refresh()
        select(node, selectionStart, selectionEnd)
        return true
    }

    /**
     * 部分输入框（如番茄评论的 PasteEditText）清空后仍把占位空白作为 text 暴露，
     * 同时以 isShowingHintText=true 标明这不是已输入内容；不能把它当成恢复后的文字。
     */
    private fun accessibleInputText(node: AccessibilityNodeInfo): String? {
        if (node.isShowingHintText) return ""
        return node.text?.toString()
    }

    /**
     * 优先沿编辑器的原生路径设选区再发删除键，让宿主能把这次删除记入自己的撤销栈。
     * 无障碍命令是异步的，所以延迟刷新确认；宿主不执行时才回退到 ACTION_SET_TEXT 整段替换。
     */
    private fun startHostUndoableDelete(
        node: AccessibilityNodeInfo,
        originalText: String,
        rangeEnd: Int,
        originalSelectionStart: Int,
        originalSelectionEnd: Int,
        rememberUndo: Boolean,
    ): Boolean {
        val token = ++deleteRequestGeneration
        lastSwipeDelete = null
        val expectedText = originalText.substring(rangeEnd)
        val originalIdentity = stableFieldIdentity(node)
        val connection = if (Build.VERSION.SDK_INT >= 33) activeInputConnection(node) else null
        if (Build.VERSION.SDK_INT >= 33 && connection != null) {
            try {
                connection.setSelection(0, rangeEnd)
                val now = SystemClock.uptimeMillis()
                connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
                connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
                main.postDelayed({
                    verifyHostUndoableDelete(
                        token = token,
                        originalIdentity = originalIdentity,
                        originalText = originalText,
                        expectedText = expectedText,
                        rangeEnd = rangeEnd,
                        originalSelectionStart = originalSelectionStart,
                        originalSelectionEnd = originalSelectionEnd,
                        rememberUndo = rememberUndo,
                        attempt = 0,
                    )
                }, HOST_DELETE_VERIFY_INTERVAL_MS)
                return true
            } catch (_: RuntimeException) {
                // 某些宿主的输入连接会丢命令，继续走 ACTION_SET_TEXT 回退。
            }
        }
        return applyDeleteFallback(
            node,
            originalText,
            expectedText,
            rangeEnd,
            originalSelectionStart,
            originalSelectionEnd,
            rememberUndo,
        )
    }

    private fun verifyHostUndoableDelete(
        token: Long,
        originalIdentity: String,
        originalText: String,
        expectedText: String,
        rangeEnd: Int,
        originalSelectionStart: Int,
        originalSelectionEnd: Int,
        rememberUndo: Boolean,
        attempt: Int,
    ) {
        if (token != deleteRequestGeneration) return
        val node = focusedNode()
        if (node == null) {
            if (attempt + 1 < HOST_DELETE_VERIFY_ATTEMPTS) {
                main.postDelayed({
                    verifyHostUndoableDelete(
                        token,
                        originalIdentity,
                        originalText,
                        expectedText,
                        rangeEnd,
                        originalSelectionStart,
                        originalSelectionEnd,
                        rememberUndo,
                        attempt + 1,
                    )
                }, HOST_DELETE_VERIFY_INTERVAL_MS)
            }
            return
        }
        try {
            node.refresh()
            val currentText = accessibleInputText(node).orEmpty()
            if (currentText == expectedText) {
                val start = node.textSelectionStart
                val end = node.textSelectionEnd
                val emptyPlaceholderSelection = currentText.isEmpty() && start < 0 && end < 0
                if ((start != 0 || end != 0) && !emptyPlaceholderSelection) {
                    select(node, 0, 0)
                }
                rememberDeletedPrefix(
                    node,
                    originalText,
                    expectedText,
                    rangeEnd,
                    originalSelectionStart,
                    originalSelectionEnd,
                    rememberUndo,
                )
                return
            }
            if (currentText != originalText || stableFieldIdentity(node) != originalIdentity) return
            if (attempt + 1 < HOST_DELETE_VERIFY_ATTEMPTS) {
                main.postDelayed({
                    verifyHostUndoableDelete(
                        token,
                        originalIdentity,
                        originalText,
                        expectedText,
                        rangeEnd,
                        originalSelectionStart,
                        originalSelectionEnd,
                        rememberUndo,
                        attempt + 1,
                    )
                }, HOST_DELETE_VERIFY_INTERVAL_MS)
            } else {
                applyDeleteFallback(
                    node,
                    originalText,
                    expectedText,
                    rangeEnd,
                    originalSelectionStart,
                    originalSelectionEnd,
                    rememberUndo,
                )
            }
        } catch (_: RuntimeException) {
            // 单次确认失败还会继续重试；到上限时走 ACTION_SET_TEXT 回退。
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private fun applyDeleteFallback(
        node: AccessibilityNodeInfo,
        originalText: String,
        expectedText: String,
        rangeEnd: Int,
        originalSelectionStart: Int,
        originalSelectionEnd: Int,
        rememberUndo: Boolean,
    ): Boolean {
        if (!replaceTextWithSelection(node, expectedText, 0, 0)) return false
        rememberDeletedPrefix(
            node,
            originalText,
            expectedText,
            rangeEnd,
            originalSelectionStart,
            originalSelectionEnd,
            rememberUndo,
        )
        return true
    }

    private fun rememberDeletedPrefix(
        node: AccessibilityNodeInfo,
        originalText: String,
        expectedText: String,
        rangeEnd: Int,
        originalSelectionStart: Int,
        originalSelectionEnd: Int,
        rememberUndo: Boolean,
    ) {
        if (!rememberUndo || originalText.length > SWIPE_DELETE_UNDO_MAX_CHARS) return
        lastSwipeDelete = SwipeDeleteUndo(
            fieldIdentity = stableFieldIdentity(node),
            deletedPrefix = originalText.substring(0, rangeEnd),
            expectedText = expectedText,
            originalSelectionStart = originalSelectionStart,
            originalSelectionEnd = originalSelectionEnd,
        )
    }

    /** Backspace 下滑：只恢复最近一次由本控制器上滑删除的内容；文本或选区变了就不动。 */
    internal fun undoSwipeDelete(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val record = lastSwipeDelete ?: return false
        val node = focusedNode() ?: return false
        try {
            node.refresh()
            val rawText = node.text?.toString()
            val text = if (node.isShowingHintText) "" else rawText.orEmpty()
            val rawStart = node.textSelectionStart
            val rawEnd = node.textSelectionEnd
            val missingEmptySelection = text.isEmpty() && rawStart < 0 && rawEnd < 0
            val start = if (missingEmptySelection) 0 else rawStart
            val end = if (missingEmptySelection) 0 else rawEnd
            val unchanged = !node.isPassword &&
                stableFieldIdentity(node) == record.fieldIdentity &&
                text == record.expectedText &&
                start == 0 && end == 0
            if (!unchanged) {
                lastSwipeDelete = null
                return false
            }
            val selectionCollapsed = record.originalSelectionStart == record.originalSelectionEnd
            val originalText = record.deletedPrefix + record.expectedText
            if (replaceTextWithSelection(
                    node,
                    originalText,
                    record.originalSelectionStart,
                    record.originalSelectionEnd,
                )
            ) {
                lastSwipeDelete = null
                return true
            }
            val connection = activeInputConnection(node) ?: return false
            val cursorPosition = if (
                selectionCollapsed && record.originalSelectionStart == 0 &&
                record.deletedPrefix.length != record.originalSelectionStart
            ) {
                0
            } else {
                1
            }
            connection.commitText(record.deletedPrefix, cursorPosition, null)
            if (!selectionCollapsed) {
                connection.setSelection(record.originalSelectionStart, record.originalSelectionEnd)
            }
            lastSwipeDelete = null
            return true
        } catch (_: RuntimeException) {
            lastSwipeDelete = null
            return false
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    fun arrow(movement: CursorMovement, extend: Boolean): CursorMoveResult {
        val node = focusedNode() ?: run {
            fail(R.string.text_editing_no_focus)
            return CursorMoveResult.UNSUPPORTED
        }
        try {
            // 连续按键/长按连发时上一帧的节点选区可能还是旧值；动之前主动拉一次最新状态。
            node.refresh()
            val result = move(node, movement, extend)
            if (result == CursorMoveResult.UNSUPPORTED) fail(R.string.text_editing_unsupported)
            return result
        } catch (_: RuntimeException) {
            fail(R.string.text_editing_unsupported)
            return CursorMoveResult.UNSUPPORTED
        } finally {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private fun move(
        node: AccessibilityNodeInfo,
        movement: CursorMovement,
        extend: Boolean,
    ): CursorMoveResult {
        if (node.isPassword) return CursorMoveResult.UNSUPPORTED
        val text = node.text?.toString() ?: return CursorMoveResult.UNSUPPORTED
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start !in 0..text.length || end !in 0..text.length) return CursorMoveResult.UNSUPPORTED
        if (movement == CursorMovement.PREVIOUS_LINE || movement == CursorMovement.NEXT_LINE) {
            return moveByLine(node, text, start, end, extend, movement == CursorMovement.PREVIOUS_LINE)
        }
        val endpoint = TextBoundaries.endpoint(text, end, movement)
        if (endpoint != null) {
            if (endpoint == end && (extend || start == end)) return CursorMoveResult.AT_BOUNDARY
            val targetStart = if (extend) start else endpoint
            return if (select(node, targetStart, endpoint)) {
                CursorMoveResult.MOVED
            } else {
                CursorMoveResult.UNSUPPORTED
            }
        }
        val granularity = when (movement) {
            CursorMovement.PREVIOUS_CHARACTER, CursorMovement.NEXT_CHARACTER -> AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
            CursorMovement.PREVIOUS_WORD, CursorMovement.NEXT_WORD -> AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD
            else -> return CursorMoveResult.UNSUPPORTED
        }
        val previous = movement in listOf(CursorMovement.PREVIOUS_CHARACTER, CursorMovement.PREVIOUS_WORD, CursorMovement.PREVIOUS_LINE)
        val moved = node.performAction(
            if (previous) AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY else AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT, granularity)
                putBoolean(AccessibilityNodeInfo.ACTION_ARGUMENT_EXTEND_SELECTION_BOOLEAN, extend)
            },
        )
        return if (moved) CursorMoveResult.MOVED else CursorMoveResult.AT_BOUNDARY
    }

    /**
     * 上下移动：
     * - 单行不把方向键交给宿主（可能触发焦点导航），由文本边界直接去全文首尾；
     * - 多行优先经输入连接发送宿主自己的 DPAD_UP/DOWN，让 EditText 按实际 Layout 的视觉行与
     *   水平位置移动。AccessibilityNodeInfo 的“行粒度”是无障碍段遍历，只到段首/段尾，会丢列。
     * - 没有输入连接时只能按显式换行分段 + 码点列兜底（自动折行无法精确保持，需要宿主 Layout）。
     */
    private fun moveByLine(
        node: AccessibilityNodeInfo,
        text: String,
        start: Int,
        end: Int,
        extend: Boolean,
        backwards: Boolean,
    ): CursorMoveResult {
        if (!extend && start != end) {
            val target = if (backwards) minOf(start, end) else maxOf(start, end)
            return if (select(node, target, target)) CursorMoveResult.MOVED else CursorMoveResult.UNSUPPORTED
        }
        val connection = if (isMultiLine(node, text)) activeInputConnection(node) else null
        if (connection != null) {
            if (start == end && ((backwards && start == 0) || (!backwards && start == text.length))) {
                return CursorMoveResult.AT_BOUNDARY
            }
            sendVerticalKey(connection, backwards, extend)
            return CursorMoveResult.MOVED
        }
        val target = TextBoundaries.explicitLineTarget(text, end, if (backwards) -1 else 1)
        if (target == end) return CursorMoveResult.AT_BOUNDARY
        return if (select(node, if (extend) start else target, target)) {
            CursorMoveResult.MOVED
        } else {
            CursorMoveResult.UNSUPPORTED
        }
    }

    private fun isMultiLine(node: AccessibilityNodeInfo, text: String): Boolean {
        fun declared(inputType: Int): Boolean =
            (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
                (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (declared(node.inputType)) return true
        if (Build.VERSION.SDK_INT >= 33) {
            val editorInfo = service.inputMethod?.currentInputEditorInfo
            if (editorInfo != null && editorInfo.packageName == node.packageName?.toString() &&
                declared(editorInfo.inputType)
            ) return true
        }
        return text.any { it == '\n' || it == '\r' || it == '\u2028' || it == '\u2029' }
    }

    private fun activeInputConnection(node: AccessibilityNodeInfo): InputMethod.AccessibilityInputConnection? {
        if (Build.VERSION.SDK_INT < 33) return null
        val ime = service.inputMethod ?: return null
        if (ime.currentInputEditorInfo?.packageName != node.packageName?.toString()) return null
        return ime.currentInputConnection
    }

    private fun sendVerticalKey(
        connection: InputMethod.AccessibilityInputConnection,
        backwards: Boolean,
        extend: Boolean,
    ) {
        if (Build.VERSION.SDK_INT < 33) return
        val now = SystemClock.uptimeMillis()
        val key = if (backwards) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
        val meta = if (extend) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        if (extend) {
            connection.sendKeyEvent(
                KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, meta),
            )
        }
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0, meta))
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0, meta))
        if (extend) {
            connection.sendKeyEvent(
                KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0, 0),
            )
        }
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
        val connection = activeInputConnection(node) ?: return false
        connection.performContextMenuAction(id)
        // The accessibility input API is asynchronous and does not report editor acceptance.
        return true
    }

    private fun editorKey(node: AccessibilityNodeInfo, code: Int): Boolean {
        if (Build.VERSION.SDK_INT < 33) return privilegedKey("input keyevent $code", node.packageName?.toString())
        val connection = activeInputConnection(node) ?: return false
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

    /** 不含 bounds：清空整段文本可能改变输入框高度，但仍是同一个编辑目标。 */
    private fun stableFieldIdentity(node: AccessibilityNodeInfo): String =
        "${node.packageName}|${node.windowId}|${node.viewIdResourceName}|${node.className}|${node.hintText}"

    internal fun stableFocusIdentity(): String? {
        val node = focusedNode() ?: return null
        return try {
            stableFieldIdentity(node)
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

    fun onInputFocusChanged() {
        toolbar.onInputFocusChanged()
    }

    private fun fail(message: Int): Boolean {
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
        return false
    }

    fun destroy() {
        lastSwipeDelete = null
        deleteRequestGeneration++
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        toolbar.destroy()
    }

    private companion object {
        /** 上滑可能删掉很长的前缀；只在这一上限内保存内存快照，超长仍可删除但不提供恢复。 */
        const val SWIPE_DELETE_UNDO_MAX_CHARS = 8_192
        const val HOST_DELETE_VERIFY_INTERVAL_MS = 40L
        const val HOST_DELETE_VERIFY_ATTEMPTS = 8
    }
}
