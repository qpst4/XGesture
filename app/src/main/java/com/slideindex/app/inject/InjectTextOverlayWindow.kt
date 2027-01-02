package com.slideindex.app.inject

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Handler
import android.view.Gravity
import android.view.WindowManager
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ai.AiServiceResult
import com.slideindex.app.ai.AiModelGateway
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardEntryType
import com.slideindex.app.clipboardfloat.ClipboardPasteHelper
import com.slideindex.app.clipboardfloat.PasteResult
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayScreenMetrics
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.ScreenOffDismissReceiver
import com.slideindex.app.overlay.WindowAttachment
import com.slideindex.app.service.InjectTextFilePickerTrampolineActivity
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandModeResolver
import com.slideindex.app.util.ShellCommandRunner
import com.slideindex.app.util.ShellCommandExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「注入文本」面板：分组 + 网格条目，点一条就把内容注入当前输入框。
 *
 * 数据在 [InjectTextStore]（分组、条目、Shell 超时都在那里）；这里只负责：
 * 1. 把库渲染成"分组标签 + 网格"；
 * 2. 增删改分组 / 条目（编辑用**同一个窗口内的浮层**，不另开 Dialog：overlay 窗口没
 *    Activity 的 window token，Dialog 在部分 ROM 上会直接不显示）；
 * 3. 点条目 → 关面板 → 让焦点回到目标应用 → 把文本粘进聚焦输入框。
 *
 * 注入走 `ClipboardPasteHelper.pasteEntryToFocusedField`（和剪贴板面板同一条通道）；
 * Shell 条目用 `timeout Ns sh -c '…'` 包一层，超时由系统 `timeout` 兜底，
 * 不依赖协程取消（阻塞式 shell 进程被协程取消也停不下来）。
 */
/** 「距屏幕顶部」：按屏幕高度百分比换算成 dp（拿不到屏幕高度时按 0 处理）。 */
private fun topMarginDpOf(
    screenHeightPx: Int,
    density: Float,
    percent: Float,
): androidx.compose.ui.unit.Dp {
    if (screenHeightPx <= 0 || density <= 0f) return 0.dp
    return (screenHeightPx * percent / density).dp
}

object InjectTextOverlayWindow {

    private const val TAG = "InjectText"

    /** 关面板到粘文本之间留给系统把焦点还给目标应用的窗口。 */
    private const val INJECT_FOCUS_DELAY_MS = 180L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val groupsState = mutableStateOf<List<InjectTextGroup>>(emptyList())
    private val selectedGroupState = mutableStateOf<String?>(null)
    private val entriesState = mutableStateOf<List<InjectTextEntry>>(emptyList())
    /** 当前分组的两层标签（都在这一个列表里，parentId 区分层级）。 */
    private val tagsState = mutableStateOf<List<InjectTextTag>>(emptyList())
    /** 第一层选中的标签 id；null = 「全部」。 */
    private val selectedTag1State = mutableStateOf<String?>(null)
    /** 第二层选中的标签 id；null = 「全部」。 */
    private val selectedTag2State = mutableStateOf<String?>(null)
    private val editorState = mutableStateOf<EntryEditorState?>(null)
    private var pendingEditEntryId: String? = null
    /** true：只显示条目编辑窗口，不显示注入面板本体。 */
    private val editorOnlyState = mutableStateOf(false)
    private val groupPromptState = mutableStateOf<GroupPromptState?>(null)
    private val tagPromptState = mutableStateOf<TagPromptState?>(null)
    private val panelSettingsState = mutableStateOf(InjectTextPanelSettings())
    private val editModeState = mutableStateOf(false)
    private val blurBackdropState = mutableStateOf<ImageBitmap?>(null)
    private var blurBackdropBitmap: Bitmap? = null
    /** 防止过期的异步截图回调把已经关闭/重新打开的面板再打开一次。 */
    private var showGeneration = 0
    private var externalUiHiddenView: android.view.View? = null
    private var externalUiSavedVisibility: Int = android.view.View.VISIBLE
    private var externalUiSavedFlags: Int = 0
    private var dragHiddenView: android.view.View? = null
    private var dragSavedVisibility: Int = android.view.View.VISIBLE
    private var dragSavedFlags: Int = 0
    /** 持续触发用：窗口内命中矩形（key = `g:<groupId>` / `e:<entryId>`）。 */
    private val hitRects = mutableMapOf<String, androidx.compose.ui.geometry.Rect>()
    private val hoveredEntryIdState = mutableStateOf<String?>(null)
    private val hoveredGroupIdState = mutableStateOf<String?>(null)
    private val pointerOnPanelState = mutableStateOf(false)
    /** 切组节流：手指扫过一行分组时会连续命中几个，节流避免来回跳。 */
    private var lastGroupSwitchAtMs: Long = 0L

    private var windowManager: android.view.WindowManager? = null
    private val attachment = WindowAttachment("inject-text-panel")
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var layoutParams: android.view.WindowManager.LayoutParams? = null
    private var screenOffReceiver: ScreenOffDismissReceiver? = null
    private var appContext: Context? = null
    private var screenHeightPx: Int = 0

    data class EntryEditorState(
        val entry: InjectTextEntry?,
        val name: String,
        val type: InjectTextEntryType,
        val content: String,
        val timeoutSeconds: Int,
        /** AI 条目：模型回答是否流式写入输入框。 */
        val streamInjection: Boolean = false,
        /** 条目所属分组（可在编辑弹窗里更改）。 */
        val groupId: String = "",
        /** 条目所属标签：null = 直接属于分组；否则为第一层/第二层标签 id。 */
        val tagId: String? = null,
        /** 触发词（每行一个正则）。 */
        val triggerWords: String = "",
        /** 正则文本提取分区。 */
        val regexText: String = "",
        val regexPattern: String = "",
        /** 子项列表。 */
        val subItems: List<InjectTextSubItem> = emptyList(),
    )

    /** 分组名输入 / 重命名确认。 */
    data class GroupPromptState(
        val group: InjectTextGroup?,
        val draftName: String,
        val triggerWords: String = "",
        val showEntryContent: Boolean = true,
        val askDelete: Boolean = false,
    )

    /** 标签名输入 / 重命名确认。 */
    data class TagPromptState(
        val tag: InjectTextTag?,
        val groupId: String,
        /** null = 第一层；非空 = 该第一层标签的子标签。 */
        val parentId: String?,
        val draftName: String,
        val triggerWords: String = "",
        val showEntryContent: Boolean = true,
        val askDelete: Boolean = false,
    )

    val isShowing: Boolean get() = composeView != null

    /** 从快速输入悬浮窗左滑打开某条目的编辑窗口。 */
    fun editEntry(context: Context, entryId: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { editEntry(context, entryId) }
            return
        }
        pendingEditEntryId = entryId
        show(context)
    }

    private fun openEntryEditor(entry: InjectTextEntry) {
        setImeMode(true)
        pendingGroupId = entry.groupId
        editorState.value = EntryEditorState(
            entry = entry,
            name = entry.name,
            type = entry.type,
            content = entry.content,
            timeoutSeconds = entry.timeoutSeconds.coerceIn(
                InjectTextLimits.MIN_TIMEOUT_SECONDS,
                InjectTextLimits.MAX_TIMEOUT_SECONDS,
            ),
            streamInjection = entry.streamInjection,
            groupId = entry.groupId,
            tagId = entry.tagId,
            triggerWords = entry.triggerWords,
            regexText = entry.regexText,
            regexPattern = entry.regexPattern,
            subItems = entry.subItems,
        )
    }

    fun show(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context) }
            return
        }
        val app = context.applicationContext
        appContext = app
        editorOnlyState.value = pendingEditEntryId != null
        val generation = ++showGeneration
        if (composeView != null) {
            showNow(app)
            return
        }
        val settings = InjectTextStore.loadPanelSettings(app)
        val needsBackdrop = settings.blurRadiusDp > 0f &&
            settings.blurScope == InjectTextBlurScope.PANEL
        if (!needsBackdrop) {
            setBlurBackdrop(null)
            showNow(app)
            return
        }
        // 仅悬浮窗区域模糊：在面板出现前截一张屏幕图，面板内部再裁剪/模糊它。
        // 截不到图时正常显示面板，只是没有背景模糊。
        val started = runCatching {
            SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                mainHandler.post {
                    val bitmap = (outcome as? ScreenshotCaptureOutcome.Success)?.bitmap
                    if (generation != showGeneration) {
                        runCatching { bitmap?.recycle() }
                        return@post
                    }
                    setBlurBackdrop(bitmap)
                    showNow(app)
                }
            }
        }.getOrDefault(false)
        if (!started) {
            setBlurBackdrop(null)
            showNow(app)
        }
    }

    private fun showNow(context: Context) {
        appContext = context.applicationContext
        panelSettingsState.value = InjectTextStore.loadPanelSettings(context.applicationContext)
        editModeState.value = false
        selectedTag1State.value = null
        selectedTag2State.value = null
        reload(context.applicationContext)
        if (!ensureWindow(context.applicationContext)) {
            setBlurBackdrop(null)
            toast(context.applicationContext, R.string.inject_text_open_failed)
            pendingEditEntryId = null
        } else {
            pendingEditEntryId?.let { id ->
                pendingEditEntryId = null
                InjectTextStore.loadEntries(context.applicationContext)
                    .firstOrNull { it.id == id }
                    ?.let(::openEntryEditor)
            }
        }
    }

    private fun setBlurBackdrop(bitmap: Bitmap?) {
        val old = blurBackdropBitmap
        blurBackdropBitmap = bitmap
        blurBackdropState.value = bitmap?.asImageBitmap()
        if (old != null && old !== bitmap) runCatching { old.recycle() }
    }

    /** 拖拽期间隐藏注入面板：与剪贴板面板共用同一套 INVISIBLE + 不可触摸策略。 */
    fun hideForDrag() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hideForDrag() }
            return
        }
        if (dragHiddenView != null) return
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        dragHiddenView = view
        dragSavedVisibility = view.visibility
        dragSavedFlags = params.flags
        view.visibility = android.view.View.INVISIBLE
        params.flags = params.flags or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(view, params) }
    }

    fun restoreAfterDrag() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreAfterDrag() }
            return
        }
        val view = dragHiddenView ?: return
        dragHiddenView = null
        if (composeView !== view) return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        view.visibility = dragSavedVisibility
        params.flags = dragSavedFlags
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** 打开系统文件管理器前临时隐藏悬浮窗，避免无障碍悬浮层盖住系统选择器。 */
    fun hideForExternalUi() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hideForExternalUi() }
            return
        }
        if (externalUiHiddenView != null) return
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        externalUiHiddenView = view
        externalUiSavedVisibility = view.visibility
        externalUiSavedFlags = params.flags
        view.visibility = android.view.View.INVISIBLE
        params.flags = params.flags or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** 文件选择器返回后恢复悬浮窗。 */
    fun restoreAfterExternalUi() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { restoreAfterExternalUi() }
            return
        }
        val view = externalUiHiddenView ?: return
        externalUiHiddenView = null
        if (composeView !== view) return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        view.visibility = externalUiSavedVisibility
        params.flags = externalUiSavedFlags
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** 面板附件条目右滑：在面板右侧（空间不足时左侧）打开与快速输入一致的多选悬浮窗。 */
    private fun openAttachmentPicker(entry: InjectTextEntry, centerY: Float?) {
        val app = appContext ?: return
        val view = composeView ?: return
        if (!entry.type.isAttachment) {
            if (entry.subItems.isNotEmpty()) openSubItemPicker(entry, centerY)
            return
        }
        val density = view.resources.displayMetrics.density
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        val panel = panelSettingsState.value
        val desired = minOf((230f * density).toInt(), (screenW * 0.45f).toInt())
            .coerceAtLeast(1)
        // 以实际条目按钮的屏幕矩形定位：默认紧贴按钮右边缘；右侧放不下时放到按钮左侧。
        val entryRect = hitRects["e:${entry.id}"]
        val viewLoc = IntArray(2).also { view.getLocationOnScreen(it) }
        val entryLeft = if (entryRect != null) viewLoc[0] + entryRect.left.toInt() else 0
        val entryRight = if (entryRect != null) viewLoc[0] + entryRect.right.toInt() else screenW
        val rightSpace = screenW - entryRight
        val maxWidth = desired
        val x = when {
            rightSpace >= desired -> entryRight
            entryLeft >= desired -> entryLeft - desired
            else -> (screenW - desired).coerceAtLeast(0)
        }
        val anchorY = (centerY ?: (view.height / 2f)).toInt().coerceIn(0, screenH)
        val posX = x.coerceIn(0, screenW - maxWidth)
        InjectTextQuickAttachmentPickerWindow.show(
            context = app,
            entry = entry,
            anchorX = posX,
            anchorY = anchorY,
            anchorCenterY = centerY,
            maxWidthPx = maxWidth,
            maxHeightPx = view.height.coerceAtLeast(1),
            settings = panel,
            panelStyle = true,
            onHideQuickWindow = { hideForDrag() },
            onRestoreQuickWindow = { restoreAfterDrag() },
        )
    }

    /** 面板内非附件条目右滑：显示子项单选悬浮窗，点击后注入子项内容。 */
    private fun openSubItemPicker(entry: InjectTextEntry, centerY: Float?) {
        val app = appContext ?: return
        val view = composeView ?: return
        val density = view.resources.displayMetrics.density
        val (screenW, screenH) = OverlayScreenMetrics.sizePx(view.context)
        val panel = panelSettingsState.value
        val desired = minOf((230f * density).toInt(), (screenW * 0.45f).toInt())
            .coerceAtLeast(1)
        val entryRect = hitRects["e:${entry.id}"]
        val viewLoc = IntArray(2).also { view.getLocationOnScreen(it) }
        val entryLeft = if (entryRect != null) viewLoc[0] + entryRect.left.toInt() else 0
        val entryRight = if (entryRect != null) viewLoc[0] + entryRect.right.toInt() else screenW
        val rightSpace = screenW - entryRight
        val x = when {
            rightSpace >= desired -> entryRight
            entryLeft >= desired -> entryLeft - desired
            else -> (screenW - desired).coerceAtLeast(0)
        }
        val anchorY = (centerY ?: (view.height / 2f)).toInt().coerceIn(0, screenH)
        InjectTextQuickSubItemPickerWindow.show(
            context = app,
            entry = entry,
            anchorX = x.coerceIn(0, screenW - desired),
            anchorY = anchorY,
            anchorCenterY = centerY,
            maxWidthPx = desired,
            maxHeightPx = screenH.coerceAtLeast(1),
            settings = panel,
            panelStyle = true,
            onPick = { subItem ->
                InjectTextOverlayWindow.runEntryWithContent(
                    app,
                    entry.id,
                    subItem.content,
                    nameOverride = subItem.name,
                )
            },
            onLongPick = { subItem ->
                InjectTextOverlayWindow.runEntryWithContent(
                    app,
                    entry.id,
                    subItem.content,
                    nameOverride = subItem.name,
                )
            },
        )
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        showGeneration++
        externalUiHiddenView = null
        dragHiddenView = null
        val view = composeView ?: run {
            setBlurBackdrop(null)
            return
        }
        val owner = composeOwner
        composeView = null
        composeOwner = null
        layoutParams = null
        windowManager = null
        editorState.value = null
        groupPromptState.value = null
        tagPromptState.value = null
        editModeState.value = false
        hitRects.clear()
        pendingEditEntryId = null
        editorOnlyState.value = false
        InjectTextQuickAttachmentPickerWindow.dismiss()
        InjectTextQuickSubItemPickerWindow.dismiss()
        hoveredEntryIdState.value = null
        hoveredGroupIdState.value = null
        pointerOnPanelState.value = false
        screenOffReceiver?.unregister()
        screenOffReceiver = null
        runCatching { attachment.detach() }
        runCatching { OverlayCompose.disposeComposeView(view) }
        owner?.destroy()
        setBlurBackdrop(null)
    }

    private fun reload(context: Context) {
        // 面板只显示"可见"的分组；隐藏的仍然留在设置页里，方便随时打开。
        val groups = InjectTextStore.loadGroups(context).filter { it.visible }
        groupsState.value = groups
        // 优先用"上一次在这台设备上用过的分组"，其次才退回第一个。
        val remembered = InjectTextStore.lastGroupId(context)
            ?.takeIf { id -> groups.any { it.id == id } }
        val selected = remembered
            ?: selectedGroupState.value?.takeIf { id -> groups.any { it.id == id } }
            ?: groups.firstOrNull()?.id
        selectedGroupState.value = selected
        reloadTagsAndEntries(context, selected)
    }

    /** 加载当前分组的两层标签，并按选中的标签过滤条目（选中的标签被删/切组后自动回到「全部」）。 */
    private fun reloadTagsAndEntries(context: Context, groupId: String? = selectedGroupState.value) {
        val tags = groupId?.let { InjectTextStore.tagsOfGroup(context, it) }.orEmpty()
        tagsState.value = tags
        val l1 = selectedTag1State.value?.takeIf { id -> tags.any { it.id == id && it.parentId == null } }
        selectedTag1State.value = l1
        val l2 = selectedTag2State.value?.takeIf { id ->
            l1 != null && tags.any { it.id == id && it.parentId == l1 }
        }
        selectedTag2State.value = l2
        val groupEntries = groupId?.let { InjectTextStore.entriesOf(context, it) }.orEmpty()
        entriesState.value = injectTextEntriesForTag(groupEntries, tags, l1, l2)
    }

    /** 切换/新增/删除标签后重新过滤条目。 */
    private fun refreshTagFilteredEntries(context: Context) {
        val tags = tagsState.value
        val l1 = selectedTag1State.value?.takeIf { id -> tags.any { it.id == id && it.parentId == null } }
        selectedTag1State.value = l1
        val l2 = selectedTag2State.value?.takeIf { id ->
            l1 != null && tags.any { it.id == id && it.parentId == l1 }
        }
        selectedTag2State.value = l2
        val groupId = selectedGroupState.value ?: return
        entriesState.value = injectTextEntriesForTag(
            InjectTextStore.entriesOf(context, groupId),
            tags,
            l1,
            l2,
        )
    }

    private fun ensureWindow(context: Context): Boolean {
        if (composeView != null) return true
        val host = MessageOverlayHost.resolveHostContext(context) ?: return false
        val wm = host.getSystemService(android.view.WindowManager::class.java) ?: return false
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(host, owner).apply {
            isClickable = true
            isFocusable = false
            setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                    // 点击面板内任意位置先关闭多选悬浮窗；不消费事件，不关闭面板。
                    InjectTextQuickAttachmentPickerWindow.dismiss()
                }
                false
            }
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    InjectTextPanel(
                        editorOnly = editorOnlyState.value,
                        groups = groupsState.value,
                        selectedGroupId = selectedGroupState.value,
                        entries = entriesState.value,
                        editor = editorState.value,
                        groupPrompt = groupPromptState.value,
                        tagPrompt = tagPromptState.value,
                        tags = tagsState.value,
                        selectedTag1Id = selectedTag1State.value,
                        selectedTag2Id = selectedTag2State.value,
                        panel = panelSettingsState.value,
                        blurBackdrop = blurBackdropState.value,
                        editMode = editModeState.value,
                        onToggleEditMode = { editModeState.value = !editModeState.value },
                        topPaddingDp = topMarginDpOf(
                            screenHeightPx = screenHeightPx,
                            density = host.resources.displayMetrics.density,
                            percent = panelSettingsState.value.topMarginPercent,
                        ),
                        onSelectGroup = { groupId ->
                            selectedGroupState.value = groupId
                            InjectTextStore.setLastGroupId(context, groupId)
                            // 切分组：两层标签都回到「全部」。
                            selectedTag1State.value = null
                            selectedTag2State.value = null
                            reloadTagsAndEntries(context, groupId)
                        },
                        onReorderGroups = { orderedIds ->
                            val current = groupsState.value
                            val byId = current.associateBy { it.id }
                            val ordered = orderedIds.mapNotNull { byId[it] } +
                                current.filter { it.id !in orderedIds }
                            groupsState.value = ordered
                        },
                        onReorderGroupsDone = { orderedIds ->
                            InjectTextStore.reorderGroups(context, orderedIds)
                            reload(context)
                        },
                        onSelectTag1 = { tagId ->
                            selectedTag1State.value = tagId
                            selectedTag2State.value = null
                            refreshTagFilteredEntries(context)
                        },
                        onSelectTag2 = { tagId ->
                            selectedTag2State.value = tagId
                            refreshTagFilteredEntries(context)
                        },
                        onAddTag1 = {
                            val groupId = selectedGroupState.value ?: return@InjectTextPanel
                            setImeMode(true)
                            tagPromptState.value = TagPromptState(
                                tag = null,
                                groupId = groupId,
                                parentId = null,
                                draftName = "",
                                triggerWords = "",
                                showEntryContent = true,
                            )
                        },
                        onAddTag2 = {
                            val groupId = selectedGroupState.value ?: return@InjectTextPanel
                            val parentId = selectedTag1State.value ?: return@InjectTextPanel
                            setImeMode(true)
                            tagPromptState.value = TagPromptState(
                                tag = null,
                                groupId = groupId,
                                parentId = parentId,
                                draftName = "",
                                triggerWords = "",
                                showEntryContent = true,
                            )
                        },
                        onEditTag = { tag ->
                            setImeMode(true)
                            tagPromptState.value = TagPromptState(
                                tag = tag,
                                groupId = tag.groupId,
                                parentId = tag.parentId,
                                draftName = tag.name,
                                triggerWords = tag.triggerWords,
                                showEntryContent = tag.showEntryContent,
                            )
                        },
                        onTagPromptNameChange = { name ->
                            tagPromptState.value = tagPromptState.value?.copy(draftName = name)
                        },
                        onTagPromptTriggerWordsChange = { words ->
                            tagPromptState.value = tagPromptState.value?.copy(triggerWords = words)
                        },
                        onTagPromptShowEntryContentChange = { show ->
                            tagPromptState.value =
                                tagPromptState.value?.copy(showEntryContent = show)
                        },
                        onTagPromptDeleteRequest = {
                            tagPromptState.value = tagPromptState.value?.copy(askDelete = true)
                        },
                        onTagPromptConfirm = {
                            val prompt = tagPromptState.value ?: return@InjectTextPanel
                            val name = prompt.draftName.trim()
                                .take(InjectTextLimits.MAX_GROUP_NAME_LENGTH)
                            if (name.isBlank()) {
                                tagPromptState.value = null
                                setImeMode(false)
                            } else {
                                val target = prompt.tag
                                    ?: InjectTextTag(
                                        id = InjectTextStore.newId(),
                                        groupId = prompt.groupId,
                                        parentId = prompt.parentId,
                                        name = name,
                                    )
                                InjectTextStore.upsertTag(
                                    context,
                                    target.copy(
                                        name = name,
                                        triggerWords = prompt.triggerWords,
                                        showEntryContent = prompt.showEntryContent,
                                    ),
                                )
                                // 新建后自动选中它；改名保持原来的选中状态。
                                if (prompt.tag == null) {
                                    if (target.parentId == null) {
                                        selectedTag1State.value = target.id
                                        selectedTag2State.value = null
                                    } else {
                                        selectedTag1State.value = target.parentId
                                        selectedTag2State.value = target.id
                                    }
                                }
                                reloadTagsAndEntries(context)
                                tagPromptState.value = null
                                setImeMode(false)
                            }
                        },
                        onTagPromptDelete = {
                            val tag = tagPromptState.value?.tag ?: return@InjectTextPanel
                            InjectTextStore.deleteTag(context, tag.id)
                            if (selectedTag1State.value == tag.id) {
                                selectedTag1State.value = null
                                selectedTag2State.value = null
                            }
                            if (selectedTag2State.value == tag.id) selectedTag2State.value = null
                            reloadTagsAndEntries(context)
                            tagPromptState.value = null
                            setImeMode(false)
                        },
                        onTagPromptDismiss = {
                            tagPromptState.value = null
                            setImeMode(false)
                        },
                        onReorderTags = { parentId, orderedIds ->
                            // 拖动过程中只更新本地顺序（同层级替换 order）。
                            val current = tagsState.value
                            val scope = current.filter {
                                it.groupId == selectedGroupState.value && it.parentId == parentId
                            }
                            val byId = scope.associateBy { it.id }
                            val ordered = orderedIds.mapNotNull { byId[it] } +
                                scope.filter { it.id !in orderedIds }
                            val newOrder = ordered.mapIndexed { index, tag ->
                                tag.copy(order = index)
                            }.associateBy { it.id }
                            tagsState.value = current.map { newOrder[it.id] ?: it }
                        },
                        onReorderTagsDone = { parentId, orderedIds ->
                            val groupId = selectedGroupState.value ?: return@InjectTextPanel
                            InjectTextStore.reorderTags(context, groupId, parentId, orderedIds)
                            reloadTagsAndEntries(context, groupId)
                        },
                        onAddGroup = {
                            // 分组名要输入：窗口默认 FLAG_NOT_FOCUSABLE（为了不收输入法），
                            // 这里必须切成可聚焦，否则点输入框不会弹输入法。
                            setImeMode(true)
                            groupPromptState.value = GroupPromptState(
                                group = null,
                                draftName = "",
                                triggerWords = "",
                                showEntryContent = true,
                            )
                        },
                        onEditGroup = { group ->
                            setImeMode(true)
                            groupPromptState.value = GroupPromptState(
                                group = group,
                                draftName = group.name,
                                triggerWords = group.triggerWords,
                                showEntryContent = group.showEntryContent,
                            )
                        },
                        onGroupPromptNameChange = { name ->
                            groupPromptState.value = groupPromptState.value?.copy(draftName = name)
                        },
                        onGroupPromptTriggerWordsChange = { words ->
                            groupPromptState.value = groupPromptState.value?.copy(triggerWords = words)
                        },
                        onGroupPromptShowEntryContentChange = { show ->
                            groupPromptState.value =
                                groupPromptState.value?.copy(showEntryContent = show)
                        },
                        onGroupPromptDeleteRequest = {
                            groupPromptState.value = groupPromptState.value?.copy(askDelete = true)
                        },
                        onGroupPromptConfirm = {
                            val prompt = groupPromptState.value ?: return@InjectTextPanel
                            val name = prompt.draftName.trim()
                                .take(InjectTextLimits.MAX_GROUP_NAME_LENGTH)
                            if (name.isBlank()) {
                                groupPromptState.value = null
                                setImeMode(false)
                            } else {
                                val target = prompt.group
                                    ?: InjectTextGroup(id = InjectTextStore.newId(), name = name)
                                InjectTextStore.upsertGroup(
                                    context,
                                    target.copy(
                                        name = name,
                                        triggerWords = prompt.triggerWords,
                                        showEntryContent = prompt.showEntryContent,
                                    ),
                                )
                                selectedGroupState.value = target.id
                                reload(context)
                                groupPromptState.value = null
                                setImeMode(false)
                            }
                        },
                        onGroupPromptDelete = {
                            val group = groupPromptState.value?.group ?: return@InjectTextPanel
                            InjectTextStore.deleteGroup(context, group.id)
                            if (selectedGroupState.value == group.id) selectedGroupState.value = null
                            reload(context)
                            groupPromptState.value = null
                            setImeMode(false)
                        },
                        onGroupPromptDismiss = {
                            groupPromptState.value = null
                            setImeMode(false)
                        },
                        onAddEntry = {
                            val groupId = selectedGroupState.value ?: return@InjectTextPanel
                            // 新条目默认落到当前选中的标签：优先第二层，其次第一层，都「全部」则直接归分组。
                            val currentTagId =
                                selectedTag2State.value ?: selectedTag1State.value
                            editorState.value = EntryEditorState(
                                entry = null,
                                name = "",
                                type = InjectTextEntryType.TEXT,
                                content = "",
                                timeoutSeconds = InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
                                streamInjection = false,
                                groupId = groupId,
                                tagId = currentTagId,
                            )
                            setImeMode(true)
                            // 记住要加到哪个组：编辑器只编辑内容，组由当前标签决定。
                            pendingGroupId = groupId
                        },
                        onEditEntry = { entry -> openEntryEditor(entry) },
                        onEditorChange = { state -> editorState.value = state },
                        onEditorSave = {
                            val state = editorState.value ?: return@InjectTextPanel
                            val groupId = state.groupId.ifBlank { pendingGroupId ?: "" }
                                .ifBlank { return@InjectTextPanel }
                            val entry = (state.entry ?: InjectTextEntry(
                                id = InjectTextStore.newId(),
                                groupId = groupId,
                                name = "",
                            )).copy(
                                groupId = groupId,
                                name = state.name.trim().ifBlank {
                                    val fallback = if (state.type.isAttachment) {
                                        InjectTextAttachments.fileNameFromPath(
                            InjectTextAttachments.resolvedPathsCached(state.content).firstOrNull().orEmpty(),
                        )
                                    } else {
                                        state.content.trim().lineSequence().firstOrNull().orEmpty()
                                    }
                                    fallback.take(InjectTextLimits.MAX_NAME_LENGTH)
                                },
                                type = state.type,
                                content = state.content,
                                timeoutSeconds = state.timeoutSeconds.coerceIn(
                                    InjectTextLimits.MIN_TIMEOUT_SECONDS,
                                    InjectTextLimits.MAX_TIMEOUT_SECONDS,
                                ),
                                streamInjection = state.streamInjection,
                                tagId = state.tagId,
                                triggerWords = state.triggerWords,
                                regexText = state.regexText,
                                regexPattern = state.regexPattern,
                                subItems = state.subItems,
                            )
                            InjectTextStore.upsertEntry(context, entry)
                            reload(context)
                            editorState.value = null
                            setImeMode(false)
                            if (editorOnlyState.value) dismiss()
                        },
                        onEditorDismiss = {
                            editorState.value = null
                            setImeMode(false)
                            if (editorOnlyState.value) dismiss()
                        },
                        onDeleteEntry = { entry ->
                            InjectTextStore.deleteEntry(context, entry.id)
                            reload(context)
                            editorState.value = null
                            setImeMode(false)
                            if (editorOnlyState.value) dismiss()
                        },
                        onCopyEntry = { state ->
                            state.entry?.let { source ->
                                val copy = source.copy(
                                    id = InjectTextStore.newId(),
                                    groupId = state.groupId.ifBlank { source.groupId },
                                    name = state.name.trim().ifBlank { source.name },
                                    type = state.type,
                                    content = state.content,
                                    timeoutSeconds = state.timeoutSeconds.coerceIn(
                                        InjectTextLimits.MIN_TIMEOUT_SECONDS,
                                        InjectTextLimits.MAX_TIMEOUT_SECONDS,
                                    ),
                                    streamInjection = state.streamInjection,
                                    tagId = state.tagId,
                                    triggerWords = state.triggerWords,
                                    regexText = state.regexText,
                                    regexPattern = state.regexPattern,
                                    subItems = state.subItems,
                                )
                                InjectTextStore.upsertEntry(context, copy)
                                reload(context)
                                // 复制后保持编辑窗口，并把当前编辑对象切到副本；
                                // 继续保存只会更新副本，不会改到原条目。
                                editorState.value = state.copy(entry = copy)
                            }
                        },
                        onRunEntry = { entry -> runEntry(context, entry) },
                        onSwipeRightAttachment = { entry, centerY ->
                            openAttachmentPicker(entry, centerY)
                        },
                        onRegisterHit = { key, rect -> hitRects[key] = rect },
                        hoveredEntryId = hoveredEntryIdState.value,
                        hoveredGroupId = hoveredGroupIdState.value,
                        pointerOnPanel = pointerOnPanelState.value,
                        onDismiss = { dismiss() },
                    )
                }
            }
        }
        val params = buildLayoutParams(host)
        layoutParams = params
        val added = attachment.attach(WindowAttachment.fromWindowManager(wm), view, params)
        if (!added) {
            layoutParams = null
            OverlayCompose.disposeComposeView(view)
            owner.destroy()
            return false
        }
        windowManager = wm
        composeView = view
        composeOwner = owner
        screenOffReceiver = ScreenOffDismissReceiver { dismiss() }.also { it.register(host) }
        return true
    }

    private fun buildLayoutParams(host: Context): android.view.WindowManager.LayoutParams {
        val (widthPx, heightPx) = OverlayScreenMetrics.sizePx(host)
        screenHeightPx = heightPx
        return android.view.WindowManager.LayoutParams(
            widthPx,
            heightPx,
            OverlayWindowTypes.contentPanelWindowType(host),
            android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // 关键：默认**不可获焦**。可获焦窗口一出现就把焦点从目标应用抢走，
                // 系统随即收起输入法——面板只是"选一条文本"，没必要打断用户正在打的字。
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            x = 0
            y = 0
            // 默认不碰输入法；只有打开编辑浮层时才临时切到可获焦（见 setImeMode）。
            softInputMode = android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
            // 屏幕背景用系统跨窗模糊；仅悬浮窗区域则在面板内容里用打开前截图模糊。
            applyBlurBehind(panelSettingsState.value)
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
            alpha = 1f
        }
    }

    /**
     * 毛玻璃：`FLAG_BLUR_BEHIND` + `blurBehindRadius`。
     *
     * 这是系统级的跨窗口模糊，只有部分 ROM 打开"窗口背景模糊"后才有效；
     * 无效时只是看不到模糊，不会报错，也不会退化成半透明背景。
     */
    private fun android.view.WindowManager.LayoutParams.applyBlurBehind(
        settings: InjectTextPanelSettings,
    ) {
        // 仅悬浮窗区域模式不能走整窗 FLAG_BLUR_BEHIND，否则会把面板外的屏幕也一起模糊。
        val radiusDp = if (settings.blurScope == InjectTextBlurScope.SCREEN) {
            settings.blurRadiusDp
        } else {
            0f
        }
        val px = radiusDp * resources_density()
        if (px > 0f) {
            flags = flags or android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            blurBehindRadius = px.toInt()
        } else {
            flags = flags and android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            blurBehindRadius = 0
        }
    }

    private fun resources_density(): Float = appContext?.resources?.displayMetrics?.density ?: 1f

    /** 设置页改了外观后立刻生效（不用关掉重开面板）。 */
    /**
     * 编辑浮层要打字时才临时获焦并拉起输入法；关掉浮层立刻退回不可获焦。
     *
     * 面板本身没有任何输入框，所以默认不抢焦点：唤出面板时目标应用（微信/浏览器…）
     * 的输入法不会收起，注入完成后还能继续打字。
     */
    private fun setImeMode(needIme: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setImeMode(needIme) }
            return
        }
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        view.isFocusable = needIme
        view.isFocusableInTouchMode = needIme
        val notFocusable = android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        params.flags = if (needIme) {
            params.flags and notFocusable.inv()
        } else {
            params.flags or notFocusable
        }
        params.softInputMode = if (needIme) {
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        } else {
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
        }
        runCatching { wm.updateViewLayout(view, params) }
        if (needIme) {
            mainHandler.postDelayed({
                runCatching {
                    view.context.getSystemService(
                        android.view.inputmethod.InputMethodManager::class.java,
                    )?.showSoftInput(view, 0)
                }
            }, 120L)
        }
    }

    private fun applyPanelChrome() {
        val view = composeView ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return
        params.applyBlurBehind(panelSettingsState.value)
        runCatching { wm.updateViewLayout(view, params) }
    }

    /**
     * 持续触发时手指移动：落在分组标签上就切组，落在条目上就高亮。
     *
     * 坐标是**屏幕坐标**（手势层给的 rawX/rawY），面板窗口有自己的 x/y 偏移，
     * 而命中矩形是窗口内坐标，所以这里要先减掉窗口偏移。
     */
    fun onPointerMove(screenX: Float, screenY: Float) {
        // 手势回调不一定在主线程：状态写回统一切到主线程，避免读屏/重组时序错乱。
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { onPointerMove(screenX, screenY) }
            return
        }
        if (composeView == null) return
        val local = toWindowPoint(screenX, screenY) ?: return

        // 手指是否落在面板范围内（条目 / 分组矩形 + 24dp 容差，面板上下留白也算）。
        val insidePanel = hitRects.values.any { rect -> rect.contains(local) } ||
            hitRects.values.any { rect ->
                local.y >= rect.top - 24f && local.y <= rect.bottom + 24f
            }
        pointerOnPanelState.value = insidePanel

        // —— 分组带：横滑切换。
        // 分组按钮只有 ~28dp 高，要求"精确压在按钮上"很难；这里把**整条分组带**（所有分组
        // 按钮的垂直范围再上下放宽 12dp）都算作分组区，横向取最近的那一个。
        val groupRects = hitRects.entries
            .filter { it.key.startsWith("g:") }
            .map { it.key.removePrefix("g:") to it.value }
        if (groupRects.isNotEmpty()) {
            val bandTop = groupRects.minOf { it.second.top } - 12f
            val bandBottom = groupRects.maxOf { it.second.bottom } + 12f
            if (local.y in bandTop..bandBottom) {
                val nearest = groupRects.minByOrNull { (_, rect) ->
                    kotlin.math.abs(local.x - rect.center.x)
                }?.first
                hoveredGroupIdState.value = nearest
                if (nearest != null && nearest != selectedGroupState.value) {
                    val now = System.currentTimeMillis()
                    if (now - lastGroupSwitchAtMs >= 150L) {
                        lastGroupSwitchAtMs = now
                        selectedGroupState.value = nearest
                        appContext?.let { InjectTextStore.setLastGroupId(it, nearest) }
                        // 条目列表换了，旧矩形这一帧失效：先丢掉，等重新布局登记。
                        hitRects.keys.removeAll { it.startsWith("e:") }
                        hoveredEntryIdState.value = null
                        // 切组：两层标签回到「全部」，并按新组重新过滤条目。
                        selectedTag1State.value = null
                        selectedTag2State.value = null
                        appContext?.let { ctx -> reloadTagsAndEntries(ctx, nearest) }
                    }
                }
            } else {
                hoveredGroupIdState.value = null
            }
        }

        // —— 条目：划过就高亮（松手才执行）。
        hoveredEntryIdState.value = hitRects.entries.firstOrNull { (key, rect) ->
            key.startsWith("e:") && rect.contains(local)
        }?.key?.removePrefix("e:")
    }

    /** 持续触发松手：落在条目上就直接执行那一条。 */
    fun onPointerRelease(screenX: Float, screenY: Float) {
        val local = toWindowPoint(screenX, screenY)
        val entryId = local?.let { point ->
            hitRects.entries.firstOrNull { (key, rect) ->
                key.startsWith("e:") && rect.contains(point)
            }?.key?.removePrefix("e:")
        }
        hoveredEntryIdState.value = null
        hoveredGroupIdState.value = null
        pointerOnPanelState.value = false
        val app = appContext ?: return
        val entry = entryId?.let { InjectTextStore.entryById(app, it) } ?: return
        runEntry(app, entry)
    }

    private fun toWindowPoint(screenX: Float, screenY: Float): androidx.compose.ui.geometry.Offset? {
        val params = layoutParams ?: return null
        return androidx.compose.ui.geometry.Offset(screenX - params.x, screenY - params.y)
    }

    /** 绑定了单条的动作走这里：直接注入，不弹面板。 */
    fun runEntryById(
        context: Context,
        entryId: String,
        matchValue: String? = null,
    ): Boolean {
        val app = context.applicationContext
        val entry = InjectTextStore.entryById(app, entryId) ?: run {
            toastOnMain(app, R.string.inject_text_entry_missing)
            return false
        }
        runEntry(app, entry, matchValue)
        return true
    }

    /** 注入子项：沿用条目的类型（纯文本 / Shell / AI），只替换内容与显示名称。 */
    fun runEntryWithContent(
        context: Context,
        entryId: String,
        contentOverride: String,
        matchValue: String? = null,
        nameOverride: String? = null,
    ): Boolean {
        val app = context.applicationContext
        val entry = InjectTextStore.entryById(app, entryId) ?: run {
            toastOnMain(app, R.string.inject_text_entry_missing)
            return false
        }
        runEntry(
            app,
            entry.copy(
                name = nameOverride ?: entry.name,
                content = contentOverride,
                subItems = emptyList(),
            ),
            matchValue,
        )
        return true
    }

    /** 当前编辑条目要落到哪个分组。 */
    private var pendingGroupId: String? = null

    private fun runEntry(
        context: Context,
        entry: InjectTextEntry,
        matchValue: String? = null,
    ) {
        when (entry.type) {
            InjectTextEntryType.TEXT -> ioScope.launch {
                val expanded = InjectTextPlaceholders.expandAsync(
                    context.applicationContext,
                    entry.content,
                    match = matchValue.orEmpty(),
                    regexText = entry.regexText,
                    regexPattern = entry.regexPattern,
                )
                inject(context, expanded)
            }
            InjectTextEntryType.SHELL -> {
                val timeout = entry.timeoutSeconds.coerceIn(
                    InjectTextLimits.MIN_TIMEOUT_SECONDS,
                    InjectTextLimits.MAX_TIMEOUT_SECONDS,
                )
                toast(context, R.string.inject_text_shell_running)
                ioScope.launch {
                    val outcome = runCatching { runShell(context, entry, timeout, matchValue) }
                    val output = outcome.getOrNull()
                    if (output == null) {
                        toastOnMain(context, R.string.inject_text_shell_failed)
                        return@launch
                    }
                    inject(context, output)
                }
            }
            InjectTextEntryType.AI -> runAiEntry(context, entry, matchValue)
            InjectTextEntryType.IMAGE,
            InjectTextEntryType.VIDEO,
            InjectTextEntryType.FILE -> {
                if (!InjectTextAttachments.share(context, entry)) {
                    toast(context, R.string.inject_text_attachment_share_failed)
                }
            }
        }
    }

    /** AI 条目：问题内容发给 AI 服务，回答注入当前输入框；开启流式时逐段写入。 */
    private fun runAiEntry(
        context: Context,
        entry: InjectTextEntry,
        matchValue: String? = null,
    ) {
        val app = context.applicationContext
        ioScope.launch {
            val prompt = InjectTextPlaceholders.expandAsync(
                app,
                entry.content,
                match = matchValue.orEmpty(),
                regexText = entry.regexText,
                regexPattern = entry.regexPattern,
            ).replace(InjectTextPlaceholders.CURSOR_MARKER, "").trim()
            withContext(Dispatchers.Main) {
                if (prompt.isEmpty()) {
                    toast(app, R.string.inject_text_ai_empty)
                    return@withContext
                }
                val settings = InjectTextStore.loadPanelSettings(app)
                if (!settings.keepOpenAfterInject) dismiss()
                if (entry.streamInjection) {
                    ioScope.launch {
                delay(INJECT_FOCUS_DELAY_MS)
                val config = AiModelGateway.configFor(AiModule.INJECT_TEXT)
                if (config == null) {
                    toastOnMain(app, R.string.inject_text_ai_not_configured)
                    return@launch
                }
                var receivedAny = false
                var streamedAny = false
                var streamFailed = false
                val outcome = AiModelGateway.chatTextStream(
                    prompt = prompt,
                    onDelta = { delta ->
                        receivedAny = true
                        val service = SlideIndexAccessibilityService.accessibilityInstance()
                        if (service != null && settings.injectMethodAccessibility && !streamFailed) {
                            val ok = runCatching {
                                ClipboardPasteHelper.setTextIntoFocusedField(service, delta)
                            }.getOrDefault(false)
                            if (ok) streamedAny = true else streamFailed = true
                        }
                    },
                    config = config,
                )
                when (outcome) {
                    is AiServiceResult.Success -> {
                        if (!receivedAny || !streamedAny) inject(app, outcome.value)
                    }
                    is AiServiceResult.Failure -> {
                        toastOnMain(app, R.string.inject_text_ai_failed)
                    }
                }
                    }
                } else {
                    ioScope.launch {
                delay(INJECT_FOCUS_DELAY_MS)
                val config = AiModelGateway.configFor(AiModule.INJECT_TEXT)
                if (config == null) {
                    toastOnMain(app, R.string.inject_text_ai_not_configured)
                    return@launch
                }
                val outcome = AiModelGateway.chatText(
                    prompt = prompt,
                    config = config,
                )
                when (outcome) {
                    is AiServiceResult.Success -> inject(app, outcome.value)
                    is AiServiceResult.Failure -> toastOnMain(app, R.string.inject_text_ai_failed)
                }
                    }
                }
            }
        }
    }

    /** 执行 Shell 条目：`timeout Ns sh -c '…'`，拿标准输出（超时/非 0 退出都算失败）。 */
    private fun runShell(
        context: Context,
        entry: InjectTextEntry,
        timeoutSeconds: Int,
        matchValue: String? = null,
    ): String? {
        // Shell 也吃占位符：`curl "…?q=${clipboard}"` 这种把剪贴板当参数发出去。
        val raw = InjectTextPlaceholders.expand(
            context.applicationContext,
            entry.content,
            match = matchValue.orEmpty(),
            regexText = entry.regexText,
            regexPattern = entry.regexPattern,
        ).replace(InjectTextPlaceholders.CURSOR_MARKER, "").trim()
        if (raw.isEmpty()) return null
        // 单引号转义：命令里出现 ' 时不能把外层 sh -c 的引号提前闭合。
        val quoted = raw.replace("'", "'\\''")
        val wrapped = "timeout ${timeoutSeconds}s sh -c '$quoted'"
        val outcome = ShellCommandRunner.execute(
            context = context,
            command = ShellCommand(
                label = entry.name.ifBlank { "inject-text" },
                command = wrapped,
                executionMode = ShellCommandModeResolver.currentDefault(),
                // 结果由我们自己拿去注入，不要再弹一次结果弹窗。
                resultDisplay = com.slideindex.app.shell.ShellResultDisplay.NONE,
            ),
        )
        if (outcome.exitCode != 0) {
            Log.w(TAG, "shell exit=${outcome.exitCode} out=${outcome.output.take(200)}")
            return null
        }
        return outcome.output.trim().takeIf { it.isNotEmpty() }
    }

    /**
     * 注入文本：优先走不污染剪贴板的策略，依次为
     * 1) 无障碍 ACTION_SET_TEXT（InputConnection 策略已取消）；
     * 2) Shell `input text`；
     * 3) Shell `input keyevent` 模拟键盘事件；
     * 全部失败才回退到原来的「写剪贴板 + ACTION_PASTE」（会临时替换剪贴板，随后还原）。
     */
    private fun inject(context: Context, rawText: String) {
        val markerIndex = rawText.indexOf(InjectTextPlaceholders.CURSOR_MARKER)
        val text = rawText.replace(InjectTextPlaceholders.CURSOR_MARKER, "")
        val cursorOffsetInInserted = markerIndex
            .takeIf { it >= 0 }
            ?.coerceIn(0, text.length)
        if (text.isBlank()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { inject(context, rawText) }
            return
        }
        val app = context.applicationContext
        // 直接读 Store：快捷输入、手势绑定单条动作都走 runEntryById，不经过 show() 刷新
        // panelSettingsState，用旧状态会忽略用户刚改的注入方式/超时设置。
        val settings = InjectTextStore.loadPanelSettings(app)
        val service = SlideIndexAccessibilityService.accessibilityInstance()
        // 「注入后保持面板」：连点几条拼一段话时用；面板不获焦，目标输入框仍有焦点。
        if (!settings.keepOpenAfterInject) dismiss()
        mainHandler.postDelayed({
            val timeoutMs = settings.injectTimeoutSeconds.coerceIn(
                InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS,
                InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS,
            ) * 1000L
            ioScope.launch {
                val deadline = android.os.SystemClock.uptimeMillis() + timeoutMs
                // 所有策略都在这里同步跑完再决定是否兜底：不再用协程超时强行取消阻塞中的
                // Shell / ACTION_SET_TEXT，避免超时后后台仍在写入、兜底又写一次。
                val injected = withContext(Dispatchers.Default) {
                    runCatching {
                        injectWithoutClipboard(
                            app, service, text, settings, deadline, cursorOffsetInInserted,
                        )
                    }.getOrDefault(false)
                }
                if (injected) return@launch

                val nowBeforeClipboard = android.os.SystemClock.uptimeMillis()
                if (!InjectTextInjectionPolicy.canContinue(nowBeforeClipboard, deadline)) {
                    // 已到超时：不再启动新的写入尝试，按失败兜底（复制/提示）。
                    handleInjectFailure(app, service, text, settings)
                    return@launch
                }
                if (!InjectTextInjectionPolicy.shouldAttemptClipboard(
                        settings = settings,
                        serviceAvailable = service != null,
                        nowUptimeMs = nowBeforeClipboard,
                        deadlineUptimeMs = deadline,
                    )
                ) {
                    // 剪贴板方式被关闭或无障碍不可用：直接走失败兜底。
                    handleInjectFailure(app, service, text, settings)
                    return@launch
                }

                val activeService = service
                if (activeService == null) {
                    handleInjectFailure(app, service, text, settings)
                    return@launch
                }
                // —— 最后的兜底：原来的剪贴板粘贴（成功一次就会把剪贴板换成注入内容，
                // 所以先记下原内容，粘贴完成后还原）；同样等它同步返回后再决定结果。——
                val previousClip = readClipboardSnapshot(app)
                val entry = ClipboardEntry(
                    id = "inject-${System.currentTimeMillis()}",
                    type = ClipboardEntryType.TEXT,
                    text = text,
                    createdAtEpochMs = System.currentTimeMillis(),
                )
                val pasted = withContext(Dispatchers.Default) {
                    runCatching {
                        ClipboardPasteHelper.pasteEntryToFocusedField(
                            service = activeService,
                            context = app,
                            entry = entry,
                        )
                    }.getOrNull() is PasteResult.Success
                }
                if (pasted) {
                    // 等目标应用真正消费完粘贴再还原（ACTION_PASTE 是异步队列）。
                    mainHandler.postDelayed({ restoreClipboard(app, previousClip) }, 260L)
                    return@launch
                }
                handleInjectFailure(app, service, text, settings)
            }
        }, INJECT_FOCUS_DELAY_MS)
    }

    /** 注入彻底失败后的统一兜底：按设置复制到剪贴板，或给出对应提示。 */
    private fun handleInjectFailure(
        app: Context,
        service: AccessibilityService?,
        text: String,
        settings: InjectTextPanelSettings,
    ) {
        if (settings.fallbackToClipboard) {
            copyToClipboard(app, text)
            toastOnMain(app, R.string.inject_text_copied_fallback)
        } else if (service == null) {
            toastOnMain(app, R.string.inject_text_requires_accessibility)
        } else {
            toastOnMain(app, R.string.inject_text_failed)
        }
    }

    /** 不写剪贴板的三层策略：ACTION_SET_TEXT → Shell input text → Shell 模拟按键。 */
    private fun injectWithoutClipboard(
        context: Context,
        service: AccessibilityService?,
        text: String,
        settings: InjectTextPanelSettings,
        deadlineUptimeMs: Long,
        cursorOffsetInInserted: Int? = null,
    ): Boolean {
        for (method in InjectTextInjectionPolicy.nonClipboardMethods(settings)) {
            if (!InjectTextInjectionPolicy.canContinue(
                    android.os.SystemClock.uptimeMillis(),
                    deadlineUptimeMs,
                )
            ) return false
            val ok = runCatching {
                when (method) {
                    InjectTextInjectionPolicy.Method.ACCESSIBILITY_SET_TEXT ->
                        service?.let {
                            ClipboardPasteHelper.setTextIntoFocusedField(
                                it, text, cursorOffsetInInserted,
                            )
                        } ?: false
                    InjectTextInjectionPolicy.Method.SHELL_INPUT_TEXT ->
                        shellInputText(context, service, text, deadlineUptimeMs)
                    InjectTextInjectionPolicy.Method.SHELL_KEY_EVENTS ->
                        shellKeyEvents(context, service, text, deadlineUptimeMs)
                }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    /** 执行一条注入用的 shell 命令；退出码 0 视为命令执行成功，等待时间不超过注入剩余预算。 */
    private fun runInjectShell(context: Context, command: String, deadlineUptimeMs: Long): Boolean {
        val remainingMs = InjectTextInjectionPolicy.remainingMillis(
            android.os.SystemClock.uptimeMillis(),
            deadlineUptimeMs,
        )
        if (remainingMs <= 0L) return false
        // 直接用 ShellCommandExecutor 而不是 ShellCommandRunner：
        // 后者会把命令写进 Shell 输出历史，注入的文本会被存下来（隐私问题）。
        val outcome = ShellCommandExecutor.execute(
            ShellCommand(
                label = "inject-text-input",
                command = command,
                executionMode = ShellCommandModeResolver.currentDefault(),
                resultDisplay = com.slideindex.app.shell.ShellResultDisplay.NONE,
            ),
            timeoutMs = remainingMs,
        )
        return outcome.exitCode == 0
    }

    private fun focusedFieldText(service: AccessibilityService?): String? {
        if (service == null) return null
        return runCatching { ClipboardPasteHelper.focusedEditableText(service) }.getOrNull()
    }

    /** Shell / 按键注入后的校验：必须读得到聚焦节点的前后文本，且变了才算成功。 */
    private fun verifyShellInjection(
        service: AccessibilityService?,
        before: String?,
    ): Boolean {
        if (service == null) return false
        val after = focusedFieldText(service) ?: return false
        return InjectTextInjectionPolicy.shellTextChanged(before, after)
    }

    /** 策略 2：`input text`（换行拆成多次，并配 `input keyevent KEYCODE_ENTER`）。 */
    private fun shellInputText(
        context: Context,
        service: AccessibilityService?,
        text: String,
        deadlineUptimeMs: Long,
    ): Boolean {
        val before = focusedFieldText(service)
        val lines = text.split('\n')
        lines.forEachIndexed { index, line ->
            if (android.os.SystemClock.uptimeMillis() >= deadlineUptimeMs) return false
            if (line.isNotEmpty()) {
                // input text 用 %s 表示空格；单引号做 shell 转义。
                val arg = line.replace(" ", "%s").replace("'", "'\\''")
                if (!runInjectShell(context, "input text '$arg'", deadlineUptimeMs)) return false
            }
            if (index < lines.lastIndex) {
                if (!runInjectShell(context, "input keyevent KEYCODE_ENTER", deadlineUptimeMs)) return false
            }
        }
        if (service != null) android.os.SystemClock.sleep(60L)
        return verifyShellInjection(service, before)
    }

    /** 策略 3：用 `input keyevent` 逐个模拟按键。 */
    private fun shellKeyEvents(
        context: Context,
        service: AccessibilityService?,
        text: String,
        deadlineUptimeMs: Long,
    ): Boolean {
        val codes = ArrayList<String>(text.length)
        for (ch in text) {
            val code = injectKeyCodeName(ch) ?: return false
            codes.add(code)
        }
        if (codes.isEmpty()) return false
        val before = focusedFieldText(service)
        // input keyevent 支持一次多个键码：分块发送，减少 shell 启动次数。
        codes.chunked(24).forEach { chunk ->
            if (android.os.SystemClock.uptimeMillis() >= deadlineUptimeMs) return false
            if (!runInjectShell(context, "input keyevent " + chunk.joinToString(" "), deadlineUptimeMs)) {
                return false
            }
        }
        if (service != null) android.os.SystemClock.sleep(60L)
        return verifyShellInjection(service, before)
    }

    /** 字符 → `input keyevent` 键名；不支持大写字母与复杂符号（交给剪贴板兜底）。 */
    private fun injectKeyCodeName(ch: Char): String? = when (ch) {
        in 'a'..'z' -> "KEYCODE_" + ch.uppercaseChar()
        in '0'..'9' -> "KEYCODE_$ch"
        ' ' -> "KEYCODE_SPACE"
        '\n' -> "KEYCODE_ENTER"
        '\t' -> "KEYCODE_TAB"
        '.' -> "KEYCODE_PERIOD"
        ',' -> "KEYCODE_COMMA"
        '-' -> "KEYCODE_MINUS"
        '=' -> "KEYCODE_EQUALS"
        '/' -> "KEYCODE_SLASH"
        ';' -> "KEYCODE_SEMICOLON"
        '\'' -> "KEYCODE_APOSTROPHE"
        '[' -> "KEYCODE_LEFT_BRACKET"
        ']' -> "KEYCODE_RIGHT_BRACKET"
        '\\' -> "KEYCODE_BACKSLASH"
        '`' -> "KEYCODE_GRAVE"
        '@' -> "KEYCODE_AT"
        '#' -> "KEYCODE_POUND"
        '*' -> "KEYCODE_STAR"
        '+' -> "KEYCODE_PLUS"
        else -> null
    }

    private data class ClipboardSnapshot(val text: String?, val hadClip: Boolean)

    private fun readClipboardSnapshot(context: Context): ClipboardSnapshot {
        val manager = context.getSystemService(android.content.ClipboardManager::class.java)
        val clip = manager?.primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()
        return ClipboardSnapshot(text = text, hadClip = clip != null)
    }

    /** 还原剪贴板；原来没内容就清掉，不把注入文本留在剪贴板里。 */
    private fun restoreClipboard(context: Context, snapshot: ClipboardSnapshot) {
        val manager = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
        runCatching {
            val text = snapshot.text
            if (!snapshot.hadClip || text == null) {
                manager.clearPrimaryClip()
            } else {
                manager.setPrimaryClip(android.content.ClipData.newPlainText("restore", text))
            }
        }
    }

    /** 注入失败时的兜底：写进系统剪贴板，用户自己长按粘贴。 */
    private fun copyToClipboard(context: Context, text: String) {
        runCatching {
            val manager = context.getSystemService(android.content.ClipboardManager::class.java)
            manager?.setPrimaryClip(
                android.content.ClipData.newPlainText("inject-text", text),
            )
        }
    }

    private fun toast(context: Context, res: Int) {
        toastOnMain(context, res)
    }

    private fun toastOnMain(context: Context, res: Int) {
        mainHandler.post {
            runCatching { Toast.makeText(context, res, Toast.LENGTH_SHORT).show() }
        }
    }
}

// ---------------------------------------------------------------- 面板 UI

/**
 * overlay 窗里的键盘高度。
 *
 * 面板窗平时是 `FLAG_NOT_FOCUSABLE`（为了不把目标 App 的输入法收掉），所以
 * `WindowInsets.ime` 经常是 0；这里再退回「窗口可见区底部差」，两条都拿不到才当 0。
 * 与 `com.slideindex.app.overlay.rememberOverlayImeBottomHeight` 同一套做法，
 * 因为 :app 这边不一定能直接引用那个模块。
 */
@Composable
private fun rememberInjectImeBottom(): androidx.compose.ui.unit.Dp {
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val bottomPx = remember { mutableStateOf(0) }
    DisposableEffect(view) {
        fun read(): Int {
            val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view)
            val ime = insets
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
                ?.bottom ?: 0
            if (ime > 0) return ime
            val visible = android.graphics.Rect()
            view.getWindowVisibleDisplayFrame(visible)
            val rootHeight = view.rootView.height
            return if (rootHeight > 0) (rootHeight - visible.bottom).coerceAtLeast(0) else 0
        }
        fun update() {
            val value = read()
            if (value != bottomPx.value) bottomPx.value = value
        }
        val listener = androidx.core.view.OnApplyWindowInsetsListener { _, insets ->
            update()
            insets
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, listener)
        androidx.core.view.ViewCompat.requestApplyInsets(view)
        update()
        onDispose { androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, null) }
    }
    return (bottomPx.value / density).dp
}


@Composable
private fun InjectTextPanel(
    editorOnly: Boolean,
    blurBackdrop: ImageBitmap?,
    editMode: Boolean,
    onToggleEditMode: () -> Unit,
    groups: List<InjectTextGroup>,
    selectedGroupId: String?,
    entries: List<InjectTextEntry>,
    editor: InjectTextOverlayWindow.EntryEditorState?,
    groupPrompt: InjectTextOverlayWindow.GroupPromptState?,
    tagPrompt: InjectTextOverlayWindow.TagPromptState?,
    tags: List<InjectTextTag>,
    selectedTag1Id: String?,
    selectedTag2Id: String?,
    panel: InjectTextPanelSettings,
    topPaddingDp: androidx.compose.ui.unit.Dp,
    onSelectGroup: (String) -> Unit,
    onAddGroup: () -> Unit,
    onEditGroup: (InjectTextGroup) -> Unit,
    onReorderGroups: (List<String>) -> Unit,
    onReorderGroupsDone: (List<String>) -> Unit,
    onSelectTag1: (String?) -> Unit,
    onSelectTag2: (String?) -> Unit,
    onAddTag1: () -> Unit,
    onAddTag2: () -> Unit,
    onEditTag: (InjectTextTag) -> Unit,
    onTagPromptNameChange: (String) -> Unit,
    onTagPromptTriggerWordsChange: (String) -> Unit,
    onTagPromptShowEntryContentChange: (Boolean) -> Unit,
    onTagPromptDeleteRequest: () -> Unit,
    onTagPromptConfirm: () -> Unit,
    onTagPromptDelete: () -> Unit,
    onTagPromptDismiss: () -> Unit,
    onReorderTags: (parentId: String?, orderedIds: List<String>) -> Unit,
    onReorderTagsDone: (parentId: String?, orderedIds: List<String>) -> Unit,
    onGroupPromptNameChange: (String) -> Unit,
    onGroupPromptTriggerWordsChange: (String) -> Unit,
    onGroupPromptShowEntryContentChange: (Boolean) -> Unit,
    onGroupPromptDeleteRequest: () -> Unit,
    onGroupPromptConfirm: () -> Unit,
    onGroupPromptDelete: () -> Unit,
    onGroupPromptDismiss: () -> Unit,
    onAddEntry: () -> Unit,
    onEditEntry: (InjectTextEntry) -> Unit,
    onEditorChange: (InjectTextOverlayWindow.EntryEditorState) -> Unit,
    onEditorSave: () -> Unit,
    onEditorDismiss: () -> Unit,
    onDeleteEntry: (InjectTextEntry) -> Unit,
    onCopyEntry: (InjectTextOverlayWindow.EntryEditorState) -> Unit,
    onRunEntry: (InjectTextEntry) -> Unit,
    onSwipeRightAttachment: (InjectTextEntry, Float?) -> Unit,
    onRegisterHit: (String, androidx.compose.ui.geometry.Rect) -> Unit,
    hoveredEntryId: String?,
    hoveredGroupId: String?,
    pointerOnPanel: Boolean,
    onDismiss: () -> Unit,
) {
    // 弹窗与面板同色：跟随系统亮/暗主题解析一次实际底色。
    val resolvedTintArgb = panel.effectiveTintArgb(
        androidx.compose.foundation.isSystemInDarkTheme(),
    )
    Box(modifier = Modifier.fillMaxSize()) {
        if (!editorOnly) {
        // 点面板外收起；整屏压暗一点，让浮层和后面的内容分得开。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f))
                .clickable(onClick = onDismiss),
        )
        // 面板本体与设置页预览共用同一个 composable，保证两边看起来完全一致。
        InjectTextPanelContent(
            groups = groups,
            selectedGroupId = selectedGroupId,
            entries = entries,
            panel = panel,
            editing = editMode,
            blurBackdrop = blurBackdrop,
            modifier = Modifier
                // 每次触摸面板（包括条目内部）都先关闭多选悬浮窗；不消费事件。
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.pressed && !it.previousPressed }) {
                                InjectTextQuickAttachmentPickerWindow.dismiss()
                                InjectTextQuickSubItemPickerWindow.dismiss()
                            }
                        }
                    }
                }
                // 空白区域也吃掉点击，避免穿透到后面的遮罩层导致面板关闭；
                // 子条目/标签自己的点击仍优先处理。
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                // 从"贴底 + 距底偏移"改成"贴顶 + 距顶偏移"。
                .align(Alignment.TopCenter)
                .padding(top = topPaddingDp),
            onSelectGroup = onSelectGroup,
            onAddGroup = onAddGroup,
            onEditGroup = onEditGroup,
            onReorderGroups = onReorderGroups,
            onReorderGroupsDone = onReorderGroupsDone,
            tags = tags,
            selectedTag1Id = selectedTag1Id,
            selectedTag2Id = selectedTag2Id,
            onSelectTag1 = onSelectTag1,
            onSelectTag2 = onSelectTag2,
            onAddTag1 = onAddTag1,
            onAddTag2 = onAddTag2,
            onEditTag = onEditTag,
            onReorderTags = onReorderTags,
            onReorderTagsDone = onReorderTagsDone,
            onAddEntry = onAddEntry,
            onEditEntry = onEditEntry,
            onRunEntry = { entry -> if (editMode) onEditEntry(entry) else onRunEntry(entry) },
            onSwipeRightAttachment = onSwipeRightAttachment,
            onRegisterHit = onRegisterHit,
            hoveredEntryId = hoveredEntryId,
            hoveredGroupId = hoveredGroupId,
            pointerOnPanel = pointerOnPanel,
            headerActions = {
                TextButton(onClick = onToggleEditMode) {
                    Text(
                        text = stringResource(
                            if (editMode) R.string.inject_text_done else R.string.inject_text_edit,
                        ),
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.inject_text_close))
                }
            },
        )

        }
        editor?.let { state ->
            EntryEditorOverlay(
                state = state,
                groups = groups,
                tintArgb = resolvedTintArgb,
                onChange = onEditorChange,
                onSave = onEditorSave,
                onDelete = { state.entry?.let(onDeleteEntry) },
                onCopy = { onCopyEntry(state) },
                onDismiss = onEditorDismiss,
            )
        }
        groupPrompt?.let { prompt ->
            GroupPromptOverlay(
                state = prompt,
                tintArgb = resolvedTintArgb,
                onNameChange = onGroupPromptNameChange,
                onTriggerWordsChange = onGroupPromptTriggerWordsChange,
                onShowEntryContentChange = onGroupPromptShowEntryContentChange,
                onDeleteRequest = onGroupPromptDeleteRequest,
                onConfirm = onGroupPromptConfirm,
                onDelete = onGroupPromptDelete,
                onDismiss = onGroupPromptDismiss,
            )
        }
        tagPrompt?.let { prompt ->
            TagPromptOverlay(
                state = prompt,
                tintArgb = resolvedTintArgb,
                onNameChange = onTagPromptNameChange,
                onTriggerWordsChange = onTagPromptTriggerWordsChange,
                onShowEntryContentChange = onTagPromptShowEntryContentChange,
                onDeleteRequest = onTagPromptDeleteRequest,
                onConfirm = onTagPromptConfirm,
                onDelete = onTagPromptDelete,
                onDismiss = onTagPromptDismiss,
            )
        }
    }
}

@Composable
private fun EntryEditorOverlay(
    state: InjectTextOverlayWindow.EntryEditorState,
    /** 全部用于选择条目所属分组。 */
    groups: List<InjectTextGroup>,
    /** 面板底色：弹窗跟随悬浮窗色调。 */
    tintArgb: Long,
    onChange: (InjectTextOverlayWindow.EntryEditorState) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cardColor = androidx.compose.ui.graphics.Color(tintArgb)
    val luminance = 0.299f * cardColor.red + 0.587f * cardColor.green + 0.114f * cardColor.blue
    val contentColor = if (luminance > 0.55f) {
        androidx.compose.ui.graphics.Color(0xFF1B1B1F)
    } else {
        androidx.compose.ui.graphics.Color.White
    }
    val mutedColor = contentColor.copy(alpha = 0.7f)
    val imeBottom = rememberInjectImeBottom()
    val context = androidx.compose.ui.platform.LocalContext.current
    val editorTags = remember(state.groupId) {
        InjectTextStore.tagsOfGroup(context, state.groupId)
    }
    val l1Tags = injectTextTopLevelTags(editorTags, state.groupId)
    val currentTag = editorTags.firstOrNull { it.id == state.tagId }
    val selectedL1 = l1Tags.firstOrNull { it.id == state.tagId }
        ?: currentTag?.parentId?.let { pid -> l1Tags.firstOrNull { it.id == pid } }
    val l2Tags = injectTextChildTags(editorTags, selectedL1?.id)
    val selectedL2 = l2Tags.firstOrNull { it.id == state.tagId }
    // 新建/编辑条目：打开就聚焦名称输入框。
    val nameFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }
    var regexSourceFocused by remember { mutableStateOf(false) }
    // 当前聚焦的子项内容框：占位符会插到它里面。
    var focusedSubItem by remember { mutableStateOf<Int?>(null) }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
    ) {
        // 外层悬浮窗固定用 darkColorScheme；这里按卡片实际底色切换亮/暗配色，
        // 否则浅色面板（跟随系统浅色）上输入框文字是白色，整块看不见。
        MaterialTheme(
            colorScheme = if (luminance > 0.55f) lightColorScheme() else darkColorScheme(),
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = imeBottom),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(cardColor)
                .padding(16.dp)
                // 窗口调高；底部按钮行固定，不跟内容一起滚动。
                .heightIn(max = 840.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            Text(
                text = if (state.entry == null) {
                    stringResource(R.string.inject_text_entry_new)
                } else {
                    stringResource(R.string.inject_text_entry_edit)
                },
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
            )
            OutlinedTextField(
                value = state.triggerWords,
                onValueChange = { onChange(state.copy(triggerWords = it)) },
                label = { Text(stringResource(R.string.inject_text_trigger_words)) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            OutlinedTextField(
                value = state.name,
                onValueChange = { onChange(state.copy(name = it)) },
                label = { Text(stringResource(R.string.inject_text_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameFocus),
            )
            if (state.type.isAttachment) {
                Text(
                    text = stringResource(R.string.inject_text_attachment_name_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                )
            }
            // 名称同样支持占位符：面板上显示的是展开后的值，这里按类别提供 chips 和实时预览。
            PlaceholderGroups(includeCursor = false) { key ->
                onChange(state.copy(name = state.name + InjectTextPlaceholders.token(key)))
            }
            if (state.name.contains("$")) {
                val previewContext = androidx.compose.ui.platform.LocalContext.current
                val namePreviewState = produceState(
                    initialValue = state.name,
                    state.name,
                ) {
                    value = withContext(Dispatchers.Default) {
                        InjectTextPlaceholders.expand(previewContext.applicationContext, state.name)
                            .replace(InjectTextPlaceholders.CURSOR_MARKER, "")
                    }
                }
                Text(
                    text = stringResource(R.string.inject_text_name_preview) + " " +
                        namePreviewState.value,
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                    maxLines = 2,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TypeChip(
                    text = stringResource(R.string.inject_text_type_text),
                    selected = state.type == InjectTextEntryType.TEXT,
                    onClick = { onChange(state.copy(type = InjectTextEntryType.TEXT)) },
                )
                TypeChip(
                    text = stringResource(R.string.inject_text_type_shell),
                    selected = state.type == InjectTextEntryType.SHELL,
                    onClick = { onChange(state.copy(type = InjectTextEntryType.SHELL)) },
                )
                TypeChip(
                    text = stringResource(R.string.inject_text_type_ai),
                    selected = state.type == InjectTextEntryType.AI,
                    onClick = { onChange(state.copy(type = InjectTextEntryType.AI)) },
                )
                TypeChip(
                    text = stringResource(R.string.inject_text_type_image),
                    selected = state.type == InjectTextEntryType.IMAGE,
                    onClick = { onChange(state.copy(type = InjectTextEntryType.IMAGE)) },
                )
                TypeChip(
                    text = stringResource(R.string.inject_text_type_video),
                    selected = state.type == InjectTextEntryType.VIDEO,
                    onClick = { onChange(state.copy(type = InjectTextEntryType.VIDEO)) },
                )
                TypeChip(
                    text = stringResource(R.string.inject_text_type_file),
                    selected = state.type == InjectTextEntryType.FILE,
                    onClick = { onChange(state.copy(type = InjectTextEntryType.FILE)) },
                )
            }
            // 所属分组：与设置页一致的分组芯片行（只用来选，不在这里增删）。
            Text(
                text = stringResource(R.string.inject_text_section_groups),
                style = MaterialTheme.typography.labelLarge,
                color = mutedColor,
            )
            InjectTextGroupChipsRow(
                groups = groups,
                selectedGroupId = state.groupId,
                contentColor = contentColor,
                mutedColor = mutedColor,
                interactive = true,
                onSelectGroup = { gid ->
                    onChange(state.copy(groupId = gid, tagId = null))
                },
            )
            Text(
                text = stringResource(R.string.inject_text_tag_section_l1),
                style = MaterialTheme.typography.labelLarge,
                color = mutedColor,
            )
            InjectTextTagRow(
                tags = l1Tags,
                selectedTag = selectedL1,
                allLabel = stringResource(R.string.inject_text_tag_all),
                editLabel = stringResource(R.string.inject_text_tag_edit_action),
                contentColor = contentColor,
                mutedColor = mutedColor,
                interactive = true,
                canAdd = false,
                onSelect = { id -> onChange(state.copy(tagId = id)) },
                onAdd = {},
                onEdit = {},
                onReorder = {},
                onReorderDone = {},
                showAdd = false,
                showEdit = false,
            )
            Text(
                text = stringResource(R.string.inject_text_tag_section_l2),
                style = MaterialTheme.typography.labelLarge,
                color = mutedColor,
            )
            InjectTextTagRow(
                tags = l2Tags,
                selectedTag = selectedL2,
                allLabel = stringResource(R.string.inject_text_tag_all),
                editLabel = stringResource(R.string.inject_text_tag_edit_action),
                contentColor = contentColor,
                mutedColor = mutedColor,
                interactive = true,
                canAdd = false,
                onSelect = { id ->
                    onChange(state.copy(tagId = id ?: selectedL1?.id))
                },
                onAdd = {},
                onEdit = {},
                onReorder = {},
                onReorderDone = {},
                showAdd = false,
                showEdit = false,
            )
            if (state.type == InjectTextEntryType.AI) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.inject_text_ai_stream),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.inject_text_ai_stream_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedColor,
                        )
                    }
                    Switch(
                        checked = state.streamInjection,
                        onCheckedChange = { onChange(state.copy(streamInjection = it)) },
                    )
                }
            }
            if (state.type.isAttachment) {
                Text(
                    text = stringResource(R.string.inject_text_attachment_path_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                )
                InjectTextAttachmentPathsEditor(
                    paths = InjectTextAttachments.attachmentEditorPaths(state.content),
                    onPathsChange = { paths ->
                        onChange(state.copy(content = paths.joinToString("\n")))
                    },
                    contentColor = contentColor,
                    mutedColor = mutedColor,
                    pathPlaceholder = stringResource(R.string.inject_text_content_attachment),
                    pickFileLabel = stringResource(R.string.inject_text_pick_file),
                    addPathLabel = stringResource(R.string.inject_text_add_path),
                    removePathLabel = stringResource(R.string.inject_text_remove_path),
                    onPickFile = { _, onPicked ->
                        InjectTextOverlayWindow.hideForExternalUi()
                        InjectTextFilePickerTrampolineActivity.launch(context) { picked ->
                            InjectTextOverlayWindow.restoreAfterExternalUi()
                            onPicked(picked)
                        }
                    },
                )
            } else {
                Text(
                    text = stringResource(R.string.inject_text_regex_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = mutedColor,
                )
                OutlinedTextField(
                    value = state.regexText,
                    onValueChange = { onChange(state.copy(regexText = it)) },
                    label = { Text(stringResource(R.string.inject_text_regex_source)) },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            if (it.isFocused) {
                                regexSourceFocused = true
                                focusedSubItem = null
                            }
                        },
                )
                OutlinedTextField(
                    value = state.regexPattern,
                    onValueChange = { onChange(state.copy(regexPattern = it)) },
                    label = { Text(stringResource(R.string.inject_text_regex_pattern)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.inject_text_regex_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                )
                OutlinedTextField(
                    value = state.content,
                    onValueChange = { onChange(state.copy(content = it)) },
                    label = {
                        Text(
                            stringResource(
                                when (state.type) {
                                    InjectTextEntryType.SHELL -> R.string.inject_text_content_shell
                                    InjectTextEntryType.AI -> R.string.inject_text_content_ai
                                    else -> R.string.inject_text_content_text
                                },
                            ),
                        )
                    },
                    minLines = 10,
                    maxLines = 20,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            if (it.isFocused) {
                                regexSourceFocused = false
                                focusedSubItem = null
                            }
                        },
                )
                if (state.subItems.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                contentColor.copy(alpha = 0.22f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.subItems.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = item.name,
                                    onValueChange = { value ->
                                        val next = state.subItems.toMutableList()
                                        next[index] = item.copy(name = value)
                                        onChange(state.copy(subItems = next))
                                    },
                                    label = { Text(stringResource(R.string.inject_text_subitem_name)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.4f),
                                )
                                OutlinedTextField(
                                    value = item.content,
                                    onValueChange = { value ->
                                        val next = state.subItems.toMutableList()
                                        next[index] = item.copy(content = value)
                                        onChange(state.copy(subItems = next))
                                    },
                                    label = { Text(stringResource(R.string.inject_text_subitem_content)) },
                                    minLines = 1,
                                    maxLines = 4,
                                    modifier = Modifier
                                        .weight(0.6f)
                                        .onFocusChanged {
                                            if (it.isFocused) {
                                                regexSourceFocused = false
                                                focusedSubItem = index
                                            }
                                        },
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            val next = state.subItems.toMutableList()
                                            next.removeAt(index)
                                            if (focusedSubItem == index) focusedSubItem = null
                                            onChange(state.copy(subItems = next))
                                        }
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "×",
                                        color = mutedColor,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        onChange(
                            state.copy(subItems = state.subItems + InjectTextSubItem()),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.inject_text_subitem_add))
                }
                PlaceholderGroups(includeCursor = state.type == InjectTextEntryType.TEXT) { key ->
                    val token = InjectTextPlaceholders.token(key)
                    val subIndex = focusedSubItem
                    if (subIndex != null && subIndex in state.subItems.indices) {
                        val next = state.subItems.toMutableList()
                        next[subIndex] = next[subIndex].copy(
                            content = next[subIndex].content + token,
                        )
                        onChange(state.copy(subItems = next))
                    } else if (regexSourceFocused) {
                        onChange(state.copy(regexText = state.regexText + token))
                    } else {
                        onChange(state.copy(content = state.content + token))
                    }
                }
            }
            if (state.type == InjectTextEntryType.SHELL) {
                Text(
                    text = stringResource(
                        R.string.inject_text_timeout_value,
                        state.timeoutSeconds,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = state.timeoutSeconds.toFloat(),
                    onValueChange = {
                        onChange(state.copy(timeoutSeconds = it.toInt()))
                    },
                    valueRange = InjectTextLimits.MIN_TIMEOUT_SECONDS.toFloat()..
                        InjectTextLimits.MAX_TIMEOUT_SECONDS.toFloat(),
                    steps = InjectTextLimits.MAX_TIMEOUT_SECONDS -
                        InjectTextLimits.MIN_TIMEOUT_SECONDS - 1,
                )
            }
            }
            HorizontalDivider(
                thickness = 0.7.dp,
                color = contentColor.copy(alpha = 0.16f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.entry != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            text = stringResource(R.string.inject_text_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(onClick = onCopy) {
                        Text(stringResource(R.string.inject_text_copy))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.inject_text_cancel))
                }
                Button(onClick = onSave) {
                    Text(stringResource(R.string.inject_text_save))
                }
            }
        }
        }
        }
    }
}

@Composable
private fun TypeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun GroupPromptOverlay(
    state: InjectTextOverlayWindow.GroupPromptState,
    /** 面板底色（跟随悬浮窗的色调设置，而不是主题白）。 */
    tintArgb: Long,
    onNameChange: (String) -> Unit,
    onTriggerWordsChange: (String) -> Unit,
    onShowEntryContentChange: (Boolean) -> Unit,
    onDeleteRequest: () -> Unit,
    onConfirm: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 卡片色调跟着悬浮面板走；文字颜色按底色亮度自适应（深底用白字）。
    val cardColor = androidx.compose.ui.graphics.Color(tintArgb)
    val luminance = 0.299f * cardColor.red + 0.587f * cardColor.green + 0.114f * cardColor.blue
    val contentColor = if (luminance > 0.55f) {
        androidx.compose.ui.graphics.Color(0xFF1B1B1F)
    } else {
        androidx.compose.ui.graphics.Color.White
    }
    // 输入法高度：让卡片整体抬到键盘上方，否则下半截会被遮住。
    val imeBottom = rememberInjectImeBottom()
    // 打开就聚焦，省掉"再点一下输入框"这一步（窗口已切到可聚焦模式）。
    val nameFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
    ) {
        // 紧凑型对话框：只占中间一小块（原来铺满整窗，看起来"面板太大"）。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = imeBottom),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(cardColor)
                .padding(16.dp)
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (state.group == null) {
                    stringResource(R.string.inject_text_group_new)
                } else {
                    stringResource(R.string.inject_text_group_edit)
                },
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
            )
            OutlinedTextField(
                value = state.draftName,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.inject_text_group_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameFocus),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = state.triggerWords,
                onValueChange = onTriggerWordsChange,
                label = { Text(stringResource(R.string.inject_text_trigger_words)) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.inject_text_quick_show_content),
                    color = contentColor,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = state.showEntryContent,
                    onCheckedChange = onShowEntryContentChange,
                )
            }
            if (state.askDelete) {
                Text(
                    text = stringResource(R.string.inject_text_group_delete_confirm),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.group != null) {
                    TextButton(
                        onClick = { if (state.askDelete) onDelete() else onDeleteRequest() },
                    ) {
                        Text(
                            text = stringResource(R.string.inject_text_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.inject_text_cancel))
                }
                Button(onClick = onConfirm) {
                    Text(stringResource(R.string.inject_text_save))
                }
            }
        }
        }
    }
}

@Composable
private fun TagPromptOverlay(
    state: InjectTextOverlayWindow.TagPromptState,
    /** 面板底色（跟随悬浮窗的色调设置，而不是主题白）。 */
    tintArgb: Long,
    onNameChange: (String) -> Unit,
    onTriggerWordsChange: (String) -> Unit,
    onShowEntryContentChange: (Boolean) -> Unit,
    onDeleteRequest: () -> Unit,
    onConfirm: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cardColor = androidx.compose.ui.graphics.Color(tintArgb)
    val luminance = 0.299f * cardColor.red + 0.587f * cardColor.green + 0.114f * cardColor.blue
    val contentColor = if (luminance > 0.55f) {
        androidx.compose.ui.graphics.Color(0xFF1B1B1F)
    } else {
        androidx.compose.ui.graphics.Color.White
    }
    val imeBottom = rememberInjectImeBottom()
    val nameFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { nameFocus.requestFocus() } }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = imeBottom),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 28.dp)
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardColor)
                    .padding(16.dp)
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (state.tag == null) {
                        stringResource(R.string.inject_text_tag_new)
                    } else {
                        stringResource(R.string.inject_text_tag_edit)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                )
                OutlinedTextField(
                    value = state.draftName,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.inject_text_tag_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocus),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.triggerWords,
                    onValueChange = onTriggerWordsChange,
                    label = { Text(stringResource(R.string.inject_text_trigger_words)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.inject_text_quick_show_content),
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = state.showEntryContent,
                        onCheckedChange = onShowEntryContentChange,
                    )
                }
                if (state.askDelete) {
                    Text(
                        text = stringResource(R.string.inject_text_tag_delete_confirm),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.tag != null) {
                        TextButton(
                            onClick = { if (state.askDelete) onDelete() else onDeleteRequest() },
                        ) {
                            Text(
                                text = stringResource(R.string.inject_text_delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.inject_text_cancel))
                    }
                    Button(onClick = onConfirm) {
                        Text(stringResource(R.string.inject_text_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun placeholderGroupTitle(group: InjectTextPlaceholders.PlaceholderGroup): String =
    stringResource(
        when (group) {
            InjectTextPlaceholders.PlaceholderGroup.DATE_TIME ->
                R.string.inject_text_placeholder_group_datetime
            InjectTextPlaceholders.PlaceholderGroup.INPUT ->
                R.string.inject_text_placeholder_group_input
            InjectTextPlaceholders.PlaceholderGroup.CURSOR_POSITION ->
                R.string.inject_text_placeholder_group_cursor
        },
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceholderGroups(
    includeCursor: Boolean,
    onClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        InjectTextPlaceholders.GROUPS.forEach { group ->
            if (!includeCursor && group == InjectTextPlaceholders.PlaceholderGroup.CURSOR_POSITION) {
                return@forEach
            }
            Text(
                text = placeholderGroupTitle(group),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                group.keys.forEach { key ->
                    PlaceholderChip(text = InjectTextPlaceholders.describe(key)) {
                        onClick(key)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderChip(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}
