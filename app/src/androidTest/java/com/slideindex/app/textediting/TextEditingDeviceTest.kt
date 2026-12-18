package com.slideindex.app.textediting

import android.app.UiAutomation
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.slideindex.app.MainActivity
import com.slideindex.app.di.AppGraphEntryPoint
import com.slideindex.app.gesture.CursorMovement
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.gesturepicker.actionPickerActionItems
import com.slideindex.app.ui.quicklauncher.quickLauncherAddPickerActionItems
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import dagger.hilt.android.EntryPointAccessors
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Uses only a temporary input view; never changes the user's saved bindings. */
@RunWith(AndroidJUnit4::class)
class TextEditingDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation by lazy {
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).also {
            val info = it.serviceInfo
            info.flags = info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            it.serviceInfo = info
        }
    }
    private fun settle() { instrumentation.waitForIdleSync(); SystemClock.sleep(500) }
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun <T> onMain(block: () -> T): T {
        var result: T? = null
        instrumentation.runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }
    private fun waitUntil(timeoutMs: Long = 4_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() >= deadline) throw AssertionError("Timed out after ${timeoutMs}ms")
            SystemClock.sleep(35)
        }
    }
    private fun selection(field: EditText): Int = onMain { field.selectionStart }
    private fun waitForEditorConnection(activity: MainActivity, service: SlideIndexAccessibilityService) {
        waitUntil(timeoutMs = 10_000) {
            onMain {
                service.inputMethod?.currentInputConnection != null &&
                    service.inputMethod?.currentInputEditorInfo?.packageName == activity.packageName
            }
        }
    }
    private fun launch(): MainActivity = instrumentation.startActivitySync(
        Intent(instrumentation.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    ) as MainActivity

    private fun screenshot(name: String) {
        val file = File(instrumentation.targetContext.filesDir, "$name.png")
        file.outputStream().use { automation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Same accessibility bounds used by uiautomator dump, with services left enabled.
        File(instrumentation.targetContext.filesDir, "$name.xml").outputStream().use { output ->
            val xml = android.util.Xml.newSerializer()
            xml.setOutput(output, "UTF-8")
            xml.startDocument("UTF-8", true)
            xml.startTag(null, "hierarchy")
            fun write(node: AccessibilityNodeInfo) {
                val bounds = Rect().also { node.getBoundsInScreen(it) }
                xml.startTag(null, "node")
                xml.attribute(null, "text", node.text?.toString().orEmpty())
                xml.attribute(null, "content-desc", node.contentDescription?.toString().orEmpty())
                xml.attribute(null, "bounds", bounds.toShortString())
                for (i in 0 until node.childCount) node.getChild(i)?.let(::write)
                xml.endTag(null, "node")
            }
            automation.windows.forEach { it.root?.let(::write) }
            xml.endTag(null, "hierarchy")
            xml.endDocument()
        }
    }

    private fun find(text: String): AccessibilityNodeInfo? {
        fun walk(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.text?.toString() == text || node.contentDescription?.toString() == text) return node
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val found = walk(child)
                if (found != null) return found
            }
            return null
        }
        for (window in automation.windows) {
            val root = window.root ?: continue
            walk(root)?.let { return it }
        }
        return null
    }

    private fun click(text: String) {
        var node = find(text)
        repeat(15) {
            if (node != null) return@repeat
            fun scroll(root: AccessibilityNodeInfo): Boolean {
                if (root.isScrollable && root.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
                for (i in 0 until root.childCount) if (root.getChild(i)?.let(::scroll) == true) return true
                return false
            }
            automation.windows.forEach { it.root?.let(::scroll) }
            settle()
            node = find(text)
        }
        var target = requireNotNull(node) { "Missing UI text: $text" }
        while (!target.isClickable && target.parent != null) target = target.parent
        assertTrue("Click $text", target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        settle()
    }

    @Test fun nativeEditorAndToolbarPreserveFocusAndSelection() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) { "Enable the app's accessibility service first" }
        val clipboard = activity.getSystemService(ClipboardManager::class.java)
        val previousClip = clipboard.primaryClip
        lateinit var input: EditText
        lateinit var other: EditText
        try {
            main {
                input = EditText(activity).apply { setText("hello world\n第二段文字"); textSize = 24f; requestFocus() }
                other = EditText(activity).apply { setText("another editor") }
                activity.setContentView(LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(24, 120, 24, 24)
                    addView(input); addView(other)
                })
                input.requestFocus()
                activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            fun perform(action: GestureAction) { main { assertTrue(action.toString(), service.textEditing.perform(action)) }; settle() }
            fun select(start: Int, end: Int = start) { main { input.requestFocus(); input.setSelection(start, end) }; settle() }
            fun selection(start: Int, end: Int = start) { main { assertEquals(start, input.selectionStart); assertEquals(end, input.selectionEnd) } }
            select(14)
            perform(GestureAction.MoveCursor(CursorMovement.PARAGRAPH_START)); selection(12)
            perform(GestureAction.MoveCursor(CursorMovement.PARAGRAPH_END)); selection(17)
            perform(GestureAction.MoveCursor(CursorMovement.TEXT_START)); selection(0)
            perform(GestureAction.MoveCursor(CursorMovement.NEXT_CHARACTER)); selection(1)
            select(2)
            perform(GestureAction.SelectWordAtCursor); selection(0, 5)
            perform(GestureAction.TextCopy)
            main { assertEquals("hello", clipboard.primaryClip?.getItemAt(0)?.text?.toString()) }
            // Android's context-menu copy can collapse the selection; start a new cut operation.
            select(0, 5)
            perform(GestureAction.TextCut)
            main { assertEquals(" world\n第二段文字", input.text.toString()) }
            perform(GestureAction.ClipboardPaste)
            main { assertEquals("hello world\n第二段文字", input.text.toString()) }
            perform(GestureAction.TextUndo)
            main { assertEquals(" world\n第二段文字", input.text.toString()) }
            perform(GestureAction.TextRedo)
            main { assertEquals("hello world\n第二段文字", input.text.toString()) }
            select(5)
            perform(GestureAction.TextDelete)
            main { assertEquals("hell world\n第二段文字", input.text.toString()) }
            perform(GestureAction.TextSelectAll)
            main { assertEquals(0, input.selectionStart); assertEquals(input.length(), input.selectionEnd) }
            select(0)
            perform(GestureAction.EditToolbar)
            assertNotNull(find("文本编辑"))
            assertNotNull(find("拖动编辑工具栏"))
            click("扩展选择")
            click("下一个字符")
            selection(0, 1)
            main { assertTrue(input.hasFocus()) }
            val undoBounds = Rect().also { requireNotNull(find("撤销")).getBoundsInScreen(it) }
            val shiftBounds = Rect().also { requireNotNull(find("扩展选择")).getBoundsInScreen(it) }
            val selectBounds = Rect().also { requireNotNull(find("全选")).getBoundsInScreen(it) }
            val ctrlBounds = Rect().also { requireNotNull(find("按词或段落移动")).getBoundsInScreen(it) }
            assertEquals(undoBounds.left, shiftBounds.left)
            assertEquals(selectBounds.right, ctrlBounds.right)
            screenshot("text-editing-toolbar")
            main { other.requestFocus() }; settle()
            click("下一个字符")
            main { assertEquals(other.selectionStart, other.selectionEnd) }
            // Verify the mounted toolbar is hidden and shown without losing its controls.
            perform(GestureAction.EditToolbar)
            perform(GestureAction.EditToolbar)
            assertNotNull(find("扩展选择"))
        } finally {
            main {
                service.textEditing.destroy()
                if (previousClip != null) clipboard.setPrimaryClip(previousClip) else clipboard.clearPrimaryClip()
                activity.finish()
            }
        }
    }

    @Test fun bothSharedPickerFamiliesReturnTheConfiguredMovement() {
        automation
        val activity = launch()
        val chosen = mutableStateOf<GestureAction>(GestureAction.None)
        val deps = EntryPointAccessors.fromApplication(activity.applicationContext, AppGraphEntryPoint::class.java).dependencies()
        try {
            for (family in 0..1) {
                main {
                    chosen.value = GestureAction.None
                    activity.setContent {
                        CompositionLocalProvider(LocalAppDependencies provides deps) {
                            OverlayAwareModuleTheme {
                                LazyColumn {
                                    if (family == 1) quickLauncherAddPickerActionItems(
                                        filtered = listOf(GestureAction.MoveCursor()),
                                        configuredActionKeys = emptySet(),
                                        onToggleItem = { item, _ -> chosen.value = requireNotNull(QuickLauncherItemCodec.parseActionPayload(item.payload)) },
                                        onOpenExecuteShellCommand = {},
                                    ) else actionPickerActionItems(
                                        filtered = listOf(GestureAction.MoveCursor()), current = chosen.value,
                                        onSelect = { chosen.value = it }, onOpenExecuteShellCommand = {},
                                    )
                                }
                            }
                        }
                    }
                }
                settle()
                screenshot("text-editing-picker-initial-$family")
                click("移动光标")
                screenshot("text-editing-picker-$family")
                click("当前段落结尾")
                main { assertEquals(GestureAction.MoveCursor(CursorMovement.PARAGRAPH_END), chosen.value) }
                assertNull(find("选择触发动作时光标的移动方式"))
            }
        } finally { main { activity.finish() } }
    }

    @Test fun arrowsUseHostLinesAndSingleLineTextEdges() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var multi: EditText
        lateinit var single: EditText
        try {
            main {
                multi = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    setText("1111111111\n2222222222\n3333333333")
                    textSize = 24f
                }
                single = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello world")
                    textSize = 24f
                }
                activity.setContentView(LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(multi, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 420))
                    addView(single, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 140))
                })
                multi.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(multi, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            main { multi.setSelection(15) }
            settle()
            val lineX = onMain { requireNotNull(multi.layout).getPrimaryHorizontal(15) }

            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.PREVIOUS_LINE, false) })
            waitUntil { onMain { requireNotNull(multi.layout).getLineForOffset(multi.selectionStart) == 0 } }
            assertTrue(abs(onMain { requireNotNull(multi.layout).getPrimaryHorizontal(multi.selectionStart) } - lineX) <= 6f)
            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.NEXT_LINE, false) })
            waitUntil { onMain { requireNotNull(multi.layout).getLineForOffset(multi.selectionStart) == 1 } }
            assertTrue(abs(onMain { requireNotNull(multi.layout).getPrimaryHorizontal(multi.selectionStart) } - lineX) <= 6f)
            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.NEXT_LINE, false) })
            waitUntil { onMain { requireNotNull(multi.layout).getLineForOffset(multi.selectionStart) == 2 } }
            val actualLast = onMain {
                multi.selectionStart to requireNotNull(multi.layout).getPrimaryHorizontal(multi.selectionStart)
            }
            assertTrue(
                "line2 move column changed: startX=$lineX actualSelection=${actualLast.first} actualX=${actualLast.second}",
                abs(actualLast.second - lineX) <= 6f,
            )

            main {
                single.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(single, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            main { single.setSelection(5) }
            settle()
            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.PREVIOUS_LINE, false) })
            waitUntil { selection(single) == 0 }
            val boundaryBefore = onMain {
                val node = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                val state = "singleFocus=${single.hasFocus()} selection=${single.selectionStart}-${single.selectionEnd} " +
                    "node=${node?.text} sel=${node?.textSelectionStart}-${node?.textSelectionEnd} " +
                    "nodeFocused=${node?.isFocused} type=${single.inputType} " +
                    "conn=${service.inputMethod?.currentInputConnection != null}"
                @Suppress("DEPRECATION")
                node?.recycle()
                state
            }
            assertEquals(
                "state before boundary arrow: $boundaryBefore",
                CursorMoveResult.AT_BOUNDARY,
                onMain { service.textEditing.arrow(CursorMovement.PREVIOUS_LINE, false) },
            )
            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.NEXT_LINE, false) })
            waitUntil { selection(single) == 11 }
            assertEquals(CursorMoveResult.AT_BOUNDARY, onMain { service.textEditing.arrow(CursorMovement.NEXT_LINE, false) })
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun arrowsKeepColumnAcrossSoftWrappedVisualLines() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var soft: EditText
        try {
            main {
                soft = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    setText("a".repeat(240))
                    textSize = 24f
                    setPadding(12, 12, 12, 12)
                }
                activity.setContentView(LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(soft, LinearLayout.LayoutParams(360, 700))
                })
                soft.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(soft, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            val start = onMain {
                val layout = requireNotNull(soft.layout)
                check(layout.lineCount >= 3) { "expected wrapped lines, got ${layout.lineCount}" }
                check(layout.getLineEnd(1) - layout.getLineStart(1) >= 4)
                layout.getLineStart(1) + 3
            }
            main { soft.setSelection(start) }
            settle()
            val beforeX = onMain { requireNotNull(soft.layout).getPrimaryHorizontal(soft.selectionStart) }
            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.PREVIOUS_LINE, false) })
            waitUntil { onMain { requireNotNull(soft.layout).getLineForOffset(soft.selectionStart) == 0 } }
            val afterSelection = selection(soft)
            val afterX = onMain { requireNotNull(soft.layout).getPrimaryHorizontal(soft.selectionStart) }
            assertTrue("horizontal position changed: before=$beforeX after=$afterX selection=$start->$afterSelection", abs(afterX - beforeX) <= 3f)
            assertTrue("should keep a real column, not jump to line start", afterSelection > 0)
            assertEquals(CursorMoveResult.MOVED, onMain { service.textEditing.arrow(CursorMovement.NEXT_LINE, false) })
            waitUntil { onMain { requireNotNull(soft.layout).getLineForOffset(soft.selectionStart) == 1 } }
            assertTrue(abs(selection(soft) - start) <= 1)
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun quickLauncherKeepsImeSessionSoUndoStillWorksAfterDismiss() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello")
                    textSize = 24f
                    setSelection(length())
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            val connectionBefore = onMain {
                service.inputMethod?.currentInputConnection?.commitText("!", 1, null)
                service.inputMethod?.currentInputConnection != null
            }
            assertTrue(connectionBefore)
            waitUntil { onMain { input.text?.toString() == "hello!" } }
            assertEquals("hello!", onMain { input.text?.toString() })

            assertTrue(
                "quick launcher did not open; edge overlay host unavailable",
                onMain { service.dispatchExternalGestureAction(GestureAction.QuickLauncher(), 1_300f) },
            )
            SystemClock.sleep(1_000)
            screenshot("quick-launcher-ime")
            assertTrue(
                "quick launcher stole the IME input connection",
                onMain {
                    service.inputMethod?.currentInputConnection != null &&
                        service.inputMethod?.currentInputEditorInfo?.packageName == activity.packageName
                },
            )
            // 系统 Back：快速启动器非获焦，走 OverlayViewBackHandler（不能把事件漏给下层 App）。
            assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            waitUntil { onMain { !service.requestEdgePanelBackIfShowing() } }
            settle()
            assertTrue(
                "IME input connection was lost after closing quick launcher",
                onMain { service.inputMethod?.currentInputConnection != null },
            )
            assertTrue(onMain { service.textEditing.perform(GestureAction.TextUndo) })
            waitUntil { onMain { input.text?.toString() == "hello" } }
            assertEquals("hello", onMain { input.text?.toString() })
            assertTrue(onMain { input.hasFocus() })

            // 配置的「返回」手势由无障碍注入器进入同一返回链，也应在一次调用内收起浮层。
            assertTrue(onMain { service.dispatchExternalGestureAction(GestureAction.QuickLauncher(), 1_300f) })
            SystemClock.sleep(1_000)
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })
            assertTrue(onMain { service.requestEdgePanelBackIfShowing() })
            waitUntil { onMain { !service.requestEdgePanelBackIfShowing() } }
            settle()
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun longPressArrowRepeatsAndStopsAtTextBoundary() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("abcdefghij")
                    textSize = 24f
                    setSelection(0)
                }
                activity.setContentView(LinearLayout(activity).apply {
                    setPadding(24, 300, 24, 24)
                    addView(input)
                })
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            assertTrue(onMain { service.textEditing.perform(GestureAction.EditToolbar) })
            settle()
            assertNotNull(find("文本编辑"))

            fun hold(text: String) {
                val bounds = Rect().also { requireNotNull(find(text)).getBoundsInScreen(it) }
                val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
                val done = CountDownLatch(1)
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, 1_100))
                    .build()
                assertTrue(
                    onMain {
                        service.dispatchGesture(
                            gesture,
                            object : AccessibilityService.GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    done.countDown()
                                }

                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    done.countDown()
                                }
                            },
                            null,
                        )
                    },
                )
                assertTrue("gesture did not finish", done.await(3, TimeUnit.SECONDS))
                SystemClock.sleep(150)
            }

            hold("下一个字符")
            val repeated = selection(input)
            assertTrue("expected repeated arrow moves, selection=$repeated", repeated >= 4)
            assertTrue(onMain { input.hasFocus() })
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })

            main { input.setSelection(input.length() - 2) }
            settle()
            hold("下一个字符")
            assertEquals(input.length(), selection(input))
            SystemClock.sleep(300)
            assertEquals("repeat must stop silently at the boundary", input.length(), selection(input))
            assertTrue(onMain { input.hasFocus() })

        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun toolbarHeaderBackspaceAndClipboardButtonsWork() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello")
                    textSize = 24f
                    setSelection(length())
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            assertTrue(onMain { service.textEditing.perform(GestureAction.EditToolbar) })
            settle()
            val backspace = instrumentation.targetContext.getString(com.slideindex.app.R.string.text_editing_backspace)
            val clipboard = instrumentation.targetContext.getString(com.slideindex.app.R.string.clipboard_card_title)
            assertNotNull(find(backspace))
            assertNotNull(find(clipboard))

            click(backspace)
            waitUntil { onMain { input.text?.toString() == "hell" } }
            assertTrue(onMain { input.hasFocus() })

            click(clipboard)
            settle()
            assertTrue(
                onMain {
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isComponentShowing(
                        com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                    )
                },
            )
            assertFalse(
                onMain {
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isCollapsed(
                        com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                    )
                },
            )
            assertTrue(
                onMain {
                    service.textEditing.perform(GestureAction.ClipboardFloat)
                },
            )
            settle()
            assertTrue(
                onMain {
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isCollapsed(
                        com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                    )
                },
            )
            assertTrue(
                onMain {
                    service.textEditing.perform(GestureAction.ClipboardFloat)
                },
            )
            settle()
            assertFalse(
                onMain {
                    com.slideindex.app.widget.component.ComponentFloatOverlayWindow.isCollapsed(
                        com.slideindex.app.widget.component.BuiltinComponentCatalog.TYPE_CLIPBOARD,
                    )
                },
            )
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })
        } finally {
            main {
                com.slideindex.app.widget.component.ComponentFloatOverlayWindow.dismiss()
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun backspaceLongPressAndVerticalSwipesUseOwnDeleteMemory() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    hint = " "
                    setText("abcdefghij")
                    textSize = 24f
                    setSelection(10)
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            assertTrue(onMain { service.textEditing.perform(GestureAction.EditToolbar) })
            settle()
            val backspace = instrumentation.targetContext.getString(com.slideindex.app.R.string.text_editing_backspace)
            val swipePx = 60f * activity.resources.displayMetrics.density

            fun gestureOnBackspace(dyPx: Float, hold: Boolean) {
                val targetNode = requireNotNull(find(backspace)) { "Backspace button missing before gesture" }
                val bounds = Rect().also { targetNode.getBoundsInScreen(it) }
                val cx = bounds.exactCenterX()
                val cy = bounds.exactCenterY()
                val path = Path().apply {
                    moveTo(cx, cy)
                    if (dyPx != 0f) lineTo(cx, cy + dyPx)
                }
                val done = CountDownLatch(1)
                var completed = false
                var cancelled = false
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, if (hold) 1_100L else 260L))
                    .build()
                assertTrue(
                    onMain {
                        service.dispatchGesture(
                            gesture,
                            object : AccessibilityService.GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    completed = true
                                    done.countDown()
                                }

                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    cancelled = true
                                    done.countDown()
                                }
                            },
                            null,
                        )
                    },
                )
                assertTrue("gesture did not finish", done.await(3, TimeUnit.SECONDS))
                assertTrue("gesture cancelled: hold=$hold bounds=$bounds", !cancelled && completed)
                SystemClock.sleep(180)
            }

            gestureOnBackspace(0f, hold = true)
            waitUntil { onMain { (input.text?.length ?: 0) < 10 } }
            assertTrue(onMain { input.hasFocus() })

            main {
                input.setText("hello world")
                input.setSelection(5)
            }
            settle()
            gestureOnBackspace(-swipePx, hold = false)
            SystemClock.sleep(500)
            val afterUpSwipe = onMain { "${input.text}|${input.selectionStart}|${input.selectionEnd}" }
            assertEquals("after up swipe: $afterUpSwipe", " world|0|0", afterUpSwipe)
            gestureOnBackspace(swipePx, hold = false)
            SystemClock.sleep(500)
            val afterDownSwipe = onMain { "${input.text}|${input.selectionStart}|${input.selectionEnd}" }
            assertEquals("after down swipe: $afterDownSwipe", "hello world|5|5", afterDownSwipe)
            gestureOnBackspace(swipePx, hold = false)
            SystemClock.sleep(250)
            assertEquals("hello world", onMain { input.text?.toString() })

            main {
                input.setText("hello world")
                input.setSelection(0)
            }
            settle()
            gestureOnBackspace(-swipePx, hold = false)
            waitUntil { onMain { input.text?.toString() == "" && input.selectionStart == 0 } }
            gestureOnBackspace(swipePx, hold = false)
            SystemClock.sleep(500)
            val afterClearUndo = onMain { "${input.text}|${input.selectionStart}|${input.selectionEnd}" }
            assertEquals("after clear undo: $afterClearUndo", "hello world|0|0", afterClearUndo)
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun textClearActionsClearOnlyTheRequestedRange() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello world")
                    textSize = 24f
                    setSelection(0)
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
                input.setSelection(0)
            }
            settle()
            waitForEditorConnection(activity, service)
            assertEquals(0, selection(input))

            assertTrue(onMain { service.textEditing.perform(GestureAction.TextClearBeforeCursor) })
            settle()
            assertEquals("hello world", onMain { input.text?.toString() })
            assertEquals(0, selection(input))

            main { input.setSelection(5) }
            settle()
            assertTrue(onMain { service.textEditing.perform(GestureAction.TextClearBeforeCursor) })
            waitUntil { onMain { input.text?.toString() == " world" && input.selectionStart == 0 } }

            assertTrue(onMain { service.textEditing.perform(GestureAction.TextClearAll) })
            waitUntil { onMain { input.text?.toString() == "" && input.selectionStart == 0 } }
            assertTrue(onMain { service.textEditing.perform(GestureAction.TextClearAll) })
            assertEquals("", onMain { input.text?.toString() })
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun backspaceSwipeDeleteCreatesHostUndoEntry() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello world")
                    textSize = 24f
                    setSelection(5)
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            waitForEditorConnection(activity, service)

            assertTrue(onMain { service.textEditing.deleteBeforeCursorOrClearAll() })
            waitUntil { onMain { input.text?.toString() == " world" && input.selectionStart == 0 } }

            assertTrue(onMain { service.textEditing.perform(GestureAction.TextUndo) })
            waitUntil { onMain { input.text?.toString() == "hello world" } }
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun editingToolbarCanCollapseIntoMiniAndExpandBack() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello")
                    textSize = 24f
                    setSelection(length())
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
            }
            settle()
            waitForEditorConnection(activity, service)
            assertTrue(onMain { service.textEditing.perform(GestureAction.EditToolbar) })
            settle()
            val minimize = instrumentation.targetContext.getString(
                com.slideindex.app.R.string.text_editing_toolbar_minimize,
            )
            val expand = instrumentation.targetContext.getString(
                com.slideindex.app.R.string.text_editing_toolbar_expand,
            )
            assertNotNull(find(minimize))
            click(minimize)
            settle()
            assertNotNull("collapsed toolbar should show expand button", find(expand))
            assertNull(find(minimize))
            assertTrue(onMain { input.hasFocus() })
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })

            click(expand)
            settle()
            assertNotNull("expanded toolbar should show minimize button", find(minimize))
            assertNull(find(expand))
            assertTrue(onMain { input.hasFocus() })
            assertTrue(onMain { service.inputMethod?.currentInputConnection != null })
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }

    @Test fun selectBeforeAndAfterCursorExpandFromExistingSelection() {
        automation
        val activity = launch()
        repeat(40) {
            if (SlideIndexAccessibilityService.accessibilityInstance() == null) SystemClock.sleep(250)
        }
        val service = requireNotNull(SlideIndexAccessibilityService.accessibilityInstance()) {
            "Enable the app's accessibility service first"
        }
        lateinit var input: EditText
        try {
            main {
                input = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setSingleLine(true)
                    setText("hello world")
                    textSize = 24f
                    setSelection(5)
                }
                activity.setContentView(input)
                input.requestFocus()
                activity.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
                input.setSelection(5)
            }
            settle()
            waitForEditorConnection(activity, service)

            fun accessibleSelection(): String? = onMain {
                val node = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                node?.refresh()
                val value = node?.let { "${it.textSelectionStart},${it.textSelectionEnd}" }
                @Suppress("DEPRECATION")
                node?.recycle()
                value
            }
            waitUntil { accessibleSelection() == "5,5" }
            assertTrue(onMain { service.textEditing.perform(GestureAction.SelectBeforeCursor) })
            waitUntil { onMain { input.selectionStart == 0 && input.selectionEnd == 5 } }
            assertEquals("hello world", onMain { input.text?.toString() })

            assertTrue(onMain { service.textEditing.perform(GestureAction.SelectAfterCursor) })
            waitUntil { onMain { input.selectionStart == 0 && input.selectionEnd == 11 } }
            assertTrue(onMain { service.textEditing.perform(GestureAction.SelectBeforeCursor) })
            waitUntil { onMain { input.selectionStart == 0 && input.selectionEnd == 11 } }
        } finally {
            main {
                service.textEditing.destroy()
                activity.finish()
            }
        }
    }
}
