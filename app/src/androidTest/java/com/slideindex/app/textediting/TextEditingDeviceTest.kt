package com.slideindex.app.textediting

import android.app.UiAutomation
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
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
}
