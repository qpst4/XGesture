package com.slideindex.app.inject

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.view.Gravity
import android.view.WindowManager
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandModeResolver
import com.slideindex.app.util.ShellCommandRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    private val editorState = mutableStateOf<EntryEditorState?>(null)
    private val groupPromptState = mutableStateOf<GroupPromptState?>(null)
    private val panelSettingsState = mutableStateOf(InjectTextPanelSettings())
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
    )

    /** 分组名输入 / 重命名确认。 */
    data class GroupPromptState(
        val group: InjectTextGroup?,
        val draftName: String,
        val askDelete: Boolean = false,
    )

    val isShowing: Boolean get() = composeView != null

    fun show(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context) }
            return
        }
        appContext = context.applicationContext
        panelSettingsState.value = InjectTextStore.loadPanelSettings(context.applicationContext)
        reload(context.applicationContext)
        if (!ensureWindow(context.applicationContext)) {
            toast(context.applicationContext, R.string.inject_text_open_failed)
        }
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        val view = composeView ?: return
        val owner = composeOwner
        composeView = null
        composeOwner = null
        layoutParams = null
        windowManager = null
        editorState.value = null
        groupPromptState.value = null
        hitRects.clear()
        hoveredEntryIdState.value = null
        hoveredGroupIdState.value = null
        pointerOnPanelState.value = false
        screenOffReceiver?.unregister()
        screenOffReceiver = null
        runCatching { attachment.detach() }
        runCatching { OverlayCompose.disposeComposeView(view) }
        owner?.destroy()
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
        entriesState.value = selected?.let { InjectTextStore.entriesOf(context, it) }.orEmpty()
    }

    private fun ensureWindow(context: Context): Boolean {
        if (composeView != null) return true
        val host = MessageOverlayHost.resolveHostContext(context) ?: return false
        val wm = host.getSystemService(android.view.WindowManager::class.java) ?: return false
        val owner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(host, owner).apply {
            isClickable = true
            isFocusable = false
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    InjectTextPanel(
                        groups = groupsState.value,
                        selectedGroupId = selectedGroupState.value,
                        entries = entriesState.value,
                        editor = editorState.value,
                        groupPrompt = groupPromptState.value,
                        panel = panelSettingsState.value,
                        topPaddingDp = topMarginDpOf(
                            screenHeightPx = screenHeightPx,
                            density = host.resources.displayMetrics.density,
                            percent = panelSettingsState.value.topMarginPercent,
                        ),
                        onSelectGroup = { groupId ->
                            selectedGroupState.value = groupId
                            InjectTextStore.setLastGroupId(context, groupId)
                            entriesState.value = InjectTextStore.entriesOf(context, groupId)
                        },
                        onAddGroup = {
                            // 分组名要输入：窗口默认 FLAG_NOT_FOCUSABLE（为了不收输入法），
                            // 这里必须切成可聚焦，否则点输入框不会弹输入法。
                            setImeMode(true)
                            groupPromptState.value = GroupPromptState(
                                group = null,
                                draftName = "",
                            )
                        },
                        onEditGroup = { group ->
                            setImeMode(true)
                            groupPromptState.value = GroupPromptState(
                                group = group,
                                draftName = group.name,
                            )
                        },
                        onGroupPromptNameChange = { name ->
                            groupPromptState.value = groupPromptState.value?.copy(draftName = name)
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
                                InjectTextStore.upsertGroup(context, target.copy(name = name))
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
                            editorState.value = EntryEditorState(
                                entry = null,
                                name = "",
                                type = InjectTextEntryType.TEXT,
                                content = "",
                                timeoutSeconds = InjectTextLimits.DEFAULT_TIMEOUT_SECONDS,
                            )
                            setImeMode(true)
                            // 记住要加到哪个组：编辑器只编辑内容，组由当前标签决定。
                            pendingGroupId = groupId
                        },
                        onEditEntry = { entry ->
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
                            )
                        },
                        onEditorChange = { state -> editorState.value = state },
                        onEditorSave = {
                            val state = editorState.value ?: return@InjectTextPanel
                            val groupId = pendingGroupId ?: return@InjectTextPanel
                            val entry = (state.entry ?: InjectTextEntry(
                                id = InjectTextStore.newId(),
                                groupId = groupId,
                                name = "",
                            )).copy(
                                groupId = groupId,
                                name = state.name.trim().ifBlank {
                                    state.content.trim().lineSequence().firstOrNull().orEmpty()
                                        .take(InjectTextLimits.MAX_NAME_LENGTH)
                                },
                                type = state.type,
                                content = state.content,
                                timeoutSeconds = state.timeoutSeconds.coerceIn(
                                    InjectTextLimits.MIN_TIMEOUT_SECONDS,
                                    InjectTextLimits.MAX_TIMEOUT_SECONDS,
                                ),
                            )
                            InjectTextStore.upsertEntry(context, entry)
                            reload(context)
                            editorState.value = null
                            setImeMode(false)
                        },
                        onEditorDismiss = {
                            editorState.value = null
                            setImeMode(false)
                        },
                        onDeleteEntry = { entry ->
                            InjectTextStore.deleteEntry(context, entry.id)
                            reload(context)
                            editorState.value = null
                            setImeMode(false)
                        },
                        onRunEntry = { entry -> runEntry(context, entry) },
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
            // 两种"模糊对象"都用同一层系统幕后模糊，差别只在遮罩：
            // - 屏幕背景：整块遮罩压暗 + 整屏模糊；
            // - 面板自身：遮罩透明，模糊只在面板底下透出来（文字/按钮永远清晰）。
            applyBlurBehind(panelSettingsState.value.blurRadiusDp)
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
    private fun android.view.WindowManager.LayoutParams.applyBlurBehind(radiusDp: Float) {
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
        params.applyBlurBehind(panelSettingsState.value.blurRadiusDp)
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
                        entriesState.value = appContext
                            ?.let { InjectTextStore.entriesOf(it, nearest) }
                            .orEmpty()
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
    fun runEntryById(context: Context, entryId: String): Boolean {
        val app = context.applicationContext
        val entry = InjectTextStore.entryById(app, entryId) ?: run {
            toastOnMain(app, R.string.inject_text_entry_missing)
            return false
        }
        runEntry(app, entry)
        return true
    }

    /** 当前编辑条目要落到哪个分组。 */
    private var pendingGroupId: String? = null

    private fun runEntry(context: Context, entry: InjectTextEntry) {
        when (entry.type) {
            InjectTextEntryType.TEXT ->
                inject(context, InjectTextPlaceholders.expand(context.applicationContext, entry.content))
            InjectTextEntryType.SHELL -> {
                val timeout = entry.timeoutSeconds.coerceIn(
                    InjectTextLimits.MIN_TIMEOUT_SECONDS,
                    InjectTextLimits.MAX_TIMEOUT_SECONDS,
                )
                toast(context, R.string.inject_text_shell_running)
                ioScope.launch {
                    val outcome = runCatching { runShell(context, entry, timeout) }
                    val output = outcome.getOrNull()
                    if (output == null) {
                        toastOnMain(context, R.string.inject_text_shell_failed)
                        return@launch
                    }
                    inject(context, output)
                }
            }
        }
    }

    /** 执行 Shell 条目：`timeout Ns sh -c '…'`，拿标准输出（超时/非 0 退出都算失败）。 */
    private fun runShell(context: Context, entry: InjectTextEntry, timeoutSeconds: Int): String? {
        // Shell 也吃占位符：`curl "…?q=${clipboard}"` 这种把剪贴板当参数发出去。
        val raw = InjectTextPlaceholders.expand(context.applicationContext, entry.content).trim()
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

    /** 关面板 → 等焦点回到目标应用 → 粘进聚焦输入框。 */
    private fun inject(context: Context, text: String) {
        if (text.isBlank()) return
        val service = SlideIndexAccessibilityService.accessibilityInstance()
        if (service == null) {
            // 和超时/粘贴失败同一条路：开了"注入失败转复制"就复制，用户还能自己粘贴。
            if (panelSettingsState.value.fallbackToClipboard) {
                copyToClipboard(context, text)
                toastOnMain(context, R.string.inject_text_copied_fallback)
            } else {
                toastOnMain(context, R.string.inject_text_requires_accessibility)
            }
            return
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { inject(context, text) }
            return
        }
        val app = context.applicationContext
        val settings = panelSettingsState.value
        // 粘贴通道是「写剪贴板 + ACTION_PASTE」，成功一次就会把剪贴板换成注入内容。
        // 先记下原内容，粘贴完成后还原，别让"注入"顺手改掉用户的剪贴板。
        val previousClip = readClipboardSnapshot(app)
        // 「注入后保持面板」：连点几条拼一段话时用；面板不获焦，目标输入框仍有焦点，
        // 所以不关面板也能直接粘。
        if (!settings.keepOpenAfterInject) dismiss()
        mainHandler.postDelayed({
            val entry = ClipboardEntry(
                id = "inject-${System.currentTimeMillis()}",
                type = ClipboardEntryType.TEXT,
                text = text,
                createdAtEpochMs = System.currentTimeMillis(),
            )
            // 粘贴是同步 IPC，正常情况下毫秒级返回；超时基本等于"目标不可粘贴"。
            // 用协程兜一层上限，超了/失败就按设置回退到复制，别让人对着输入框干等。
            ioScope.launch {
                val timeoutMs = settings.injectTimeoutSeconds.coerceIn(
                    InjectTextPanelLimits.MIN_INJECT_TIMEOUT_SECONDS,
                    InjectTextPanelLimits.MAX_INJECT_TIMEOUT_SECONDS,
                ) * 1000L
                val pasted = withTimeoutOrNull(timeoutMs) {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            ClipboardPasteHelper.pasteEntryToFocusedField(
                                service = service,
                                context = app,
                                entry = entry,
                            )
                        }.getOrNull() is PasteResult.Success
                    }
                } ?: false
                if (pasted) {
                    // 等目标应用真正消费完粘贴再还原（ACTION_PASTE 是异步队列）。
                    mainHandler.postDelayed({ restoreClipboard(app, previousClip) }, 260L)
                    return@launch
                }
                if (settings.fallbackToClipboard) {
                    copyToClipboard(app, text)
                    toastOnMain(app, R.string.inject_text_copied_fallback)
                } else {
                    toastOnMain(app, R.string.inject_text_failed)
                }
            }
        }, INJECT_FOCUS_DELAY_MS)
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
    groups: List<InjectTextGroup>,
    selectedGroupId: String?,
    entries: List<InjectTextEntry>,
    editor: InjectTextOverlayWindow.EntryEditorState?,
    groupPrompt: InjectTextOverlayWindow.GroupPromptState?,
    panel: InjectTextPanelSettings,
    topPaddingDp: androidx.compose.ui.unit.Dp,
    onSelectGroup: (String) -> Unit,
    onAddGroup: () -> Unit,
    onEditGroup: (InjectTextGroup) -> Unit,
    onGroupPromptNameChange: (String) -> Unit,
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
    onRunEntry: (InjectTextEntry) -> Unit,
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
            modifier = Modifier
                // 从"贴底 + 距底偏移"改成"贴顶 + 距顶偏移"。
                .align(Alignment.TopCenter)
                .padding(top = topPaddingDp),
            onSelectGroup = onSelectGroup,
            onAddGroup = onAddGroup,
            onEditGroup = onEditGroup,
            onAddEntry = onAddEntry,
            onEditEntry = onEditEntry,
            onRunEntry = onRunEntry,
            onRegisterHit = onRegisterHit,
            hoveredEntryId = hoveredEntryId,
            hoveredGroupId = hoveredGroupId,
            pointerOnPanel = pointerOnPanel,
            headerActions = {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.inject_text_close))
                }
            },
        )

        editor?.let { state ->
            EntryEditorOverlay(
                state = state,
                tintArgb = resolvedTintArgb,
                onChange = onEditorChange,
                onSave = onEditorSave,
                onDelete = { state.entry?.let(onDeleteEntry) },
                onDismiss = onEditorDismiss,
            )
        }
        groupPrompt?.let { prompt ->
            GroupPromptOverlay(
                state = prompt,
                tintArgb = resolvedTintArgb,
                onNameChange = onGroupPromptNameChange,
                onDeleteRequest = onGroupPromptDeleteRequest,
                onConfirm = onGroupPromptConfirm,
                onDelete = onGroupPromptDelete,
                onDismiss = onGroupPromptDismiss,
            )
        }
    }
}

@Composable
private fun EntryEditorOverlay(
    state: InjectTextOverlayWindow.EntryEditorState,
    /** 面板底色：弹窗跟随悬浮窗色调。 */
    tintArgb: Long,
    onChange: (InjectTextOverlayWindow.EntryEditorState) -> Unit,
    onSave: () -> Unit,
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
    val mutedColor = contentColor.copy(alpha = 0.7f)
    val imeBottom = rememberInjectImeBottom()
    // 新建/编辑条目：打开就聚焦名称输入框。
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
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(cardColor)
                .padding(16.dp)
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                value = state.name,
                onValueChange = { onChange(state.copy(name = it)) },
                label = { Text(stringResource(R.string.inject_text_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameFocus),
            )
            // 名称同样支持占位符：面板上显示的是展开后的值，这里给 chips 和实时预览。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InjectTextPlaceholders.KEYS.forEach { key ->
                    PlaceholderChip(text = InjectTextPlaceholders.describe(key)) {
                        onChange(state.copy(name = state.name + InjectTextPlaceholders.token(key)))
                    }
                }
            }
            if (state.name.contains("$")) {
                val previewContext = androidx.compose.ui.platform.LocalContext.current
                Text(
                    text = stringResource(R.string.inject_text_name_preview) + " " +
                        InjectTextPlaceholders.expand(previewContext, state.name),
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                    maxLines = 2,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
            OutlinedTextField(
                value = state.content,
                onValueChange = { onChange(state.copy(content = it)) },
                label = {
                    Text(
                        stringResource(
                            if (state.type == InjectTextEntryType.SHELL) {
                                R.string.inject_text_content_shell
                            } else {
                                R.string.inject_text_content_text
                            },
                        ),
                    )
                },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InjectTextPlaceholders.KEYS.forEach { key ->
                    PlaceholderChip(text = InjectTextPlaceholders.describe(key)) {
                        onChange(
                            state.copy(
                                content = state.content + InjectTextPlaceholders.token(key),
                            ),
                        )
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
private fun PlaceholderChip(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}
