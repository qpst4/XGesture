package com.slideindex.app.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.slideindex.app.message.MessageAction
import com.slideindex.app.message.MessageDisplayPlan
import com.slideindex.app.message.NotificationData
import com.slideindex.app.message.MessageReminderPreviewController
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.message.SideBubbleHorizontalEdge
import com.slideindex.app.message.SideBubbleVerticalAnchor
import com.slideindex.app.message.SideBubbleWidth
import com.slideindex.app.message.effectiveSideBackgroundResId
import com.slideindex.app.message.MessageGestureHaptics
import com.slideindex.app.message.messageGestureActions
import com.slideindex.app.message.messageThemeBackground
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme

object SideBubbleOverlayWindow {
    private const val TAG = "SideBubbleOverlay"
    internal const val ENTRANCE_DELAY_MS = 100L
    internal const val ENTRANCE_MS = 300
    internal const val REPOSITION_MS = 300
    internal const val EXIT_MS = 100
    private const val MAX_PER_KEY = 3
    const val EDGE_MARGIN_DP = 12

    private val mainHandler = Handler(Looper.getMainLooper())
    private val items = mutableStateListOf<SideBubbleEntry>()
    private var windowManager: WindowManager? = null
    private val attachment = com.slideindex.app.overlay.WindowAttachment("side-bubble")
    private var composeView: ComposeView? = null
    private var rootLayoutParams: WindowManager.LayoutParams? = null
    private var owner: OverlayComposeOwner? = null
    private val screenOffDismissReceiver = ScreenOffDismissReceiver { onScreenOff() }
    private var appContext: Context? = null
    private var nextEntryId = 0L
    private var horizontalEdgeState = mutableStateOf(SideBubbleHorizontalEdge.Right)
    private var sideBubbleYFraction = 0.5f
    /** 正在整体拖动气泡的窗口位移状态。 */
    private var movingBubble = false

    /** 最近一次展示用的设置：锁屏开关 / 自动关闭都要读它。 */
    private var currentSettings: com.slideindex.app.message.MessageSettings? = null
    /** 锁屏中且开启了"锁屏显示"：自动关闭暂停，解锁后重新计时。 */
    private var keyguardLocked = false
    private var userPresentReceiver: BroadcastReceiver? = null

    val isShowing: Boolean get() = composeView != null

    fun containsNotification(data: NotificationData): Boolean =
        items.any { entry -> entry.matches(data) }

    fun show(
        context: Context,
        plan: MessageDisplayPlan,
        onAction: (MessageAction) -> Unit,
        onDismiss: () -> Unit
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context, plan, onAction, onDismiss) }
            return
        }

        val hostContext = MessageOverlayHost.resolveHostContext(context)
            ?: run {
                Log.w(TAG, "overlay permission not granted")
                return
            }

        currentSettings = plan.settings
        keyguardLocked = isKeyguardLocked(hostContext)
        ensureWindow(hostContext, plan.settings)
        applyWindowPlacement(hostContext, plan.settings)

        if (items.any { it.matches(plan.data) }) return

        while (items.count { it.plan.data.key == plan.data.key } >= MAX_PER_KEY) {
            items.filter { it.plan.data.key == plan.data.key }
                .minByOrNull { it.plan.data.postTime }
                ?.let { removeEntry(it, animate = false) }
                ?: break
        }

        val maxCount = plan.settings.sideMaxCount.coerceIn(1, 9)
        if (items.size >= maxCount) {
            removeEntry(
                entry = items.first(),
                animate = true,
                exitDirection = SideBubbleExitDirection.Top
            )
        }

        val entry = SideBubbleEntry(
            id = ++nextEntryId,
            planState = mutableStateOf(plan),
            visible = mutableStateOf(true),
            entranceStarted = mutableStateOf(false),
            onAction = onAction,
            onDismiss = onDismiss
        )
        items.add(entry)
        scheduleAutoDismiss(entry)
    }

    fun dismissEntry(key: String, postTime: Long) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissEntry(key, postTime) }
            return
        }
        val entry = items.firstOrNull {
            it.plan.data.key == key && it.plan.data.postTime == postTime
        } ?: return
        removeEntry(entry, animate = true)
    }

    fun dismissEntriesForKey(key: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissEntriesForKey(key) }
            return
        }
        items.filter { it.plan.data.key == key }
            .toList()
            .forEach { removeEntry(it, animate = true) }
    }

    fun dismissImmediate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissImmediate() }
            return
        }
        items.toList().forEach { removeEntry(it, animate = false) }
    }

    fun snapshotDisplayedKeys(): Set<String> = items.map { it.plan.data.key }.toSet()

    fun snapshotDisplayedKeysForSource(sourceKey: String): Set<String> =
        items.filter { it.plan.data.conversationSourceKey == sourceKey }
            .map { it.plan.data.key }
            .toSet()

    fun dismissSameSource(sourceKey: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissSameSource(sourceKey) }
            return
        }
        items.filter { it.plan.data.conversationSourceKey == sourceKey }
            .toList()
            .forEach { removeEntry(it, animate = true) }
    }

    fun dismissPreview() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissPreview() }
            return
        }
        items.filter { it.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY }
            .toList()
            .forEach { removeEntry(it, animate = false) }
    }

    fun updatePreviewPlan(plan: MessageDisplayPlan) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updatePreviewPlan(plan) }
            return
        }
        val entry = items.firstOrNull {
            it.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY
        } ?: return
        entry.planState.value = plan
    }

    fun updateWindowPlacement(context: Context, settings: MessageSettings) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updateWindowPlacement(context, settings) }
            return
        }
        applyWindowPlacement(
            hostContext = appContext ?: MessageOverlayHost.resolveHostContext(context) ?: return,
            settings = settings
        )
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        items.toList().forEach { removeEntry(it, animate = true) }
    }

    private fun ensureWindow(hostContext: Context, settings: com.slideindex.app.message.MessageSettings) {
        if (composeView != null) return

        val overlayContext = OverlayCompose.themedContext(hostContext)
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val dialogOwner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(overlayContext, dialogOwner).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setContent {
                SideBubbleStackContent(
                    items = items,
                    horizontalEdgeState = horizontalEdgeState,
                    onAction = { entry, action -> onEntryAction(entry, action) },
                    onDismiss = { entry -> onEntryDismiss(entry) },
                    onClearAll = { dismiss() },
                    cancelAutoDismiss = ::cancelAutoDismiss,
                    scheduleAutoDismiss = ::scheduleAutoDismiss,
                    onMoveStart = { entry -> beginBubbleMove(entry) },
                    onMove = { dx, dy -> moveBubbleBy(dx, dy) },
                    onMoveEnd = { entry -> finishBubbleMove(entry) },
                )
            }
        }

        horizontalEdgeState.value = settings.sideBubbleHorizontalEdge
        sideBubbleYFraction = settings.sideBubbleYFraction
        val params = MessageOverlayLayout.buildSideBubbleLayoutParams(hostContext, settings)
        val added = attachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
            view,
            params,
        )
        if (!added) {
            Log.e(TAG, "attach failed")
            dialogOwner.destroy()
            return
        }

        windowManager = wm
        composeView = view
        rootLayoutParams = params
        owner = dialogOwner
        appContext = hostContext
        screenOffDismissReceiver.register(hostContext)
        registerUserPresentReceiver(hostContext)
    }

    /** 熄屏：开了"锁屏显示"就留在屏幕上并暂停倒计时，否则按旧行为直接消失。 */
    private fun onScreenOff() {
        if (currentSettings?.sideBubbleShowOnLockScreen == true) {
            keyguardLocked = true
            items.toList().forEach { cancelAutoDismiss(it) }
        } else {
            dismiss()
        }
    }

    /**
     * 锁屏 / 熄屏边界（由 [GlobalOverlayDismissHelper] 统一调用）。
     *
     * 之前这里是**无条件** `dismiss()`，所以"锁屏显示"开关在窗口层做得再对，也会被这一下清掉。
     * 现在与悬浮球提醒 / 贴边卡同款：开了锁屏显示就保留并暂停倒计时，没开才清。
     */
    fun handleLockScreenBoundary() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { handleLockScreenBoundary() }
            return
        }
        if (currentSettings?.sideBubbleShowOnLockScreen == true) {
            keyguardLocked = true
            items.toList().forEach { cancelAutoDismiss(it) }
        } else {
            dismiss()
        }
    }

    /** 解锁：恢复倒计时并重新套一遍位置（锁屏期间的坐标系可能不同）。 */
    private fun registerUserPresentReceiver(hostContext: Context) {
        if (userPresentReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_USER_PRESENT) return
                keyguardLocked = false
                val settings = currentSettings
                val host = appContext
                if (settings != null && host != null) {
                    // 部分 ROM 会在锁屏期间把浮层窗口摘掉：解锁时补挂一次。
                    if (composeView == null && items.isNotEmpty()) {
                        ensureWindow(host, settings)
                    }
                    applyWindowPlacement(host, settings)
                }
                items.toList().forEach { scheduleAutoDismiss(it) }
            }
        }
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                hostContext.applicationContext.registerReceiver(
                    receiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                hostContext.applicationContext.registerReceiver(receiver, filter)
            }
            userPresentReceiver = receiver
        }.onFailure { Log.w(TAG, "register user-present receiver failed", it) }
    }

    private fun isKeyguardLocked(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE)
            as? android.app.KeyguardManager ?: return false
        return keyguard.isKeyguardLocked
    }

    private fun applyWindowPlacement(
        hostContext: Context,
        settings: com.slideindex.app.message.MessageSettings
    ) {
        if (settings.sideBubbleHorizontalEdge == horizontalEdgeState.value &&
            settings.sideBubbleYFraction == sideBubbleYFraction
        ) {
            return
        }
        horizontalEdgeState.value = settings.sideBubbleHorizontalEdge
        sideBubbleYFraction = settings.sideBubbleYFraction
        val wm = windowManager ?: return
        val view = composeView ?: return
        if (!view.isAttachedToWindow) return
        val params = MessageOverlayLayout.buildSideBubbleLayoutParams(hostContext, settings)
        rootLayoutParams = params
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "updateViewLayout failed", it) }
    }

    private fun scheduleAutoDismiss(entry: SideBubbleEntry) {
        entry.dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        // 锁屏期间暂停倒计时：否则锁屏收到、还没解锁就已经自己关掉了。
        if (keyguardLocked && currentSettings?.sideBubbleShowOnLockScreen == true) return
        val autoDismissMs = entry.plan.settings.sideBubbleAutoDismissSeconds.coerceIn(0, 60) * 1000L
        if (autoDismissMs <= 0L) return
        val runnable = Runnable { removeEntry(entry, animate = true) }
        entry.dismissRunnable = runnable
        mainHandler.postDelayed(runnable, autoDismissMs)
    }

    private fun cancelAutoDismiss(entry: SideBubbleEntry) {
        entry.dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        entry.dismissRunnable = null
    }

    fun resumeAutoDismiss(key: String, postTime: Long) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { resumeAutoDismiss(key, postTime) }
            return
        }
        val entry = items.firstOrNull {
            it.plan.data.key == key && it.plan.data.postTime == postTime
        } ?: return
        scheduleAutoDismiss(entry)
    }

    fun pauseAutoDismiss(key: String, postTime: Long) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { pauseAutoDismiss(key, postTime) }
            return
        }
        items.filter {
            it.plan.data.key == key && it.plan.data.postTime == postTime
        }.forEach { cancelAutoDismiss(it) }
    }

    private fun removeEntry(
        entry: SideBubbleEntry,
        animate: Boolean,
        exitDirection: SideBubbleExitDirection = SideBubbleExitDirection.Side
    ) {
        entry.dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        entry.dismissRunnable = null
        if (!items.contains(entry)) return
        if (!animate) {
            items.remove(entry)
            if (items.isEmpty()) cleanupWindow()
            return
        }
        if (!entry.visible.value) {
            items.remove(entry)
            if (items.isEmpty()) cleanupWindow()
            return
        }
        entry.exitDirection = exitDirection
        entry.entranceStarted.value = true
        entry.visible.value = false
        mainHandler.postDelayed({
            items.remove(entry)
            if (items.isEmpty()) cleanupWindow()
        }, EXIT_MS.toLong())
    }

    private fun onEntryAction(entry: SideBubbleEntry, action: MessageAction) {
        if (entry.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY) return
        val settings = entry.plan.settings
        if (action == MessageAction.ReadInSmallWindow &&
            settings.smallWindowAnchorFromSource
        ) {
            // 气泡没有“手势触点”，用气泡自身的位置当一次性锚点：
            // 横向贴气泡那一侧，纵向以气泡高度居中（FreeWindowLauncher 读 3 秒内的锚点）。
            val side = when (settings.sideBubbleHorizontalEdge) {
                com.slideindex.app.message.SideBubbleHorizontalEdge.Right -> PanelSide.RIGHT
                com.slideindex.app.message.SideBubbleHorizontalEdge.Left -> PanelSide.LEFT
            }
            val rawY = settings.sideBubbleYFraction *
                android.content.res.Resources.getSystem().displayMetrics.heightPixels
            com.slideindex.app.util.FreeWindowTriggerAnchor.record(
                side = side,
                rawY = rawY,
            )
        }
        if (action.opensQuickReply) {
            cancelAutoDismiss(entry)
        }
        entry.onAction(action)
        if (action.opensQuickReply || action.affectsAllDisplayed || action.affectsSameSource) return
        removeEntry(entry, animate = true)
    }

    private fun onEntryDismiss(entry: SideBubbleEntry) {
        if (entry.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY) return
        entry.onDismiss()
        removeEntry(entry, animate = true)
    }

    /**
     * 「移动气泡」动作：长按成立后把窗口从“贴边 gravity”切成绝对坐标，
     * 后续位移直接 updateViewLayout；松手吸附最近一侧并写回设置。
     */
    private fun beginBubbleMove(entry: SideBubbleEntry) {
        if (movingBubble) return
        val wm = windowManager ?: return
        val view = composeView ?: return
        val params = rootLayoutParams ?: return
        val metrics = view.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels
        val horizontalGravity = params.gravity and Gravity.HORIZONTAL_GRAVITY_MASK
        val absoluteX = if (horizontalGravity == Gravity.END) {
            screenWidth - params.x - view.width
        } else {
            params.x
        }
        params.gravity = Gravity.TOP or Gravity.START
        params.x = absoluteX.coerceIn(0, (screenWidth - view.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (screenHeight - view.height).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
        movingBubble = true
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        if (!movingBubble) return
        val wm = windowManager ?: return
        val view = composeView ?: return
        val params = rootLayoutParams ?: return
        val metrics = view.resources.displayMetrics
        params.x = (params.x + dx.roundToInt()).coerceIn(
            0,
            (metrics.widthPixels - view.width).coerceAtLeast(0),
        )
        params.y = (params.y + dy.roundToInt()).coerceIn(
            0,
            (metrics.heightPixels - view.height).coerceAtLeast(0),
        )
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun finishBubbleMove(entry: SideBubbleEntry) {
        if (!movingBubble) return
        movingBubble = false
        val wm = windowManager ?: return
        val view = composeView ?: return
        val params = rootLayoutParams ?: return
        val metrics = view.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels
        val density = metrics.density
        val edge = if (params.x + view.width / 2f < screenWidth / 2f) {
            SideBubbleHorizontalEdge.Left
        } else {
            SideBubbleHorizontalEdge.Right
        }
        val fraction = ((params.y + view.height / 2f) / screenHeight)
            .coerceIn(0.05f, 0.95f)
        val margin = (EDGE_MARGIN_DP * density).roundToInt()
        params.gravity = Gravity.TOP or Gravity.START
        params.x = if (edge == SideBubbleHorizontalEdge.Left) {
            margin
        } else {
            (screenWidth - margin - view.width).coerceAtLeast(margin)
        }
        params.y = (fraction * screenHeight - view.height / 2f).roundToInt()
            .coerceIn(margin, (screenHeight - view.height - margin).coerceAtLeast(margin))
        runCatching { wm.updateViewLayout(view, params) }
        horizontalEdgeState.value = edge
        sideBubbleYFraction = fraction
        val host = appContext ?: view.context
        val repository = com.slideindex.app.di.OverlayDependencyAccess
            .overlayDependencies(host)?.settingsRepository
        if (repository != null) {
            CoroutineScope(Dispatchers.Main.immediate).launch {
                runCatching {
                    repository.setMessageSideHorizontalEdge(edge.id)
                    repository.setMessageSideBubbleYFraction(fraction)
                }
            }
        }
    }

    private fun cleanupWindow() {
        val view = composeView
        val dialogOwner = owner
        attachment.detach()
        screenOffDismissReceiver.unregister()
        userPresentReceiver?.let { receiver ->
            runCatching { appContext?.applicationContext?.unregisterReceiver(receiver) }
            userPresentReceiver = null
        }
        currentSettings = null
        keyguardLocked = false
        OverlayCompose.teardownOverlayCompose(view, dialogOwner)
        owner = null
        composeView = null
        rootLayoutParams = null
        windowManager = null
        appContext = null
    }
}

private enum class SideBubbleExitDirection {
    Side,
    Top,
}

private data class SideBubbleEntry(
    val id: Long,
    val planState: MutableState<MessageDisplayPlan>,
    val visible: MutableState<Boolean>,
    val entranceStarted: MutableState<Boolean>,
    val onAction: (MessageAction) -> Unit,
    val onDismiss: () -> Unit,
    var exitDirection: SideBubbleExitDirection = SideBubbleExitDirection.Side,
    var dismissRunnable: Runnable? = null
) {
    val plan: MessageDisplayPlan
        get() = planState.value

    fun matches(data: NotificationData): Boolean {
        val shown = plan.data
        return shown.key == data.key && shown.postTime == data.postTime
    }
}

@Composable
private fun SideBubbleStackContent(
    items: SnapshotStateList<SideBubbleEntry>,
    horizontalEdgeState: MutableState<SideBubbleHorizontalEdge>,
    onAction: (SideBubbleEntry, MessageAction) -> Unit,
    onDismiss: (SideBubbleEntry) -> Unit,
    onClearAll: () -> Unit,
    cancelAutoDismiss: (SideBubbleEntry) -> Unit,
    scheduleAutoDismiss: (SideBubbleEntry) -> Unit,
    onMoveStart: (SideBubbleEntry) -> Unit,
    onMove: (Float, Float) -> Unit,
    onMoveEnd: (SideBubbleEntry) -> Unit,
) {
    if (items.isEmpty()) return

    val horizontalEdge = horizontalEdgeState.value
    val stackAlignment = when (horizontalEdge) {
        SideBubbleHorizontalEdge.Left -> Alignment.TopStart
        SideBubbleHorizontalEdge.Right -> Alignment.TopEnd
    }
    val itemAlignment = when (horizontalEdge) {
        SideBubbleHorizontalEdge.Left -> Alignment.Start
        SideBubbleHorizontalEdge.Right -> Alignment.End
    }

    OverlayAwareModuleTheme {
        LazyColumn(
            modifier = Modifier.wrapContentSize(stackAlignment),
            horizontalAlignment = itemAlignment,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            userScrollEnabled = false
        ) {
            items(items, key = { it.id }) { entry ->
                SideBubbleItem(
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(0),
                        placementSpec = tween(
                            durationMillis = SideBubbleOverlayWindow.REPOSITION_MS,
                            easing = FastOutLinearInEasing
                        ),
                        fadeOutSpec = tween(0)
                    ),
                    entry = entry,
                    onAction = { action -> onAction(entry, action) },
                    onDismiss = { onDismiss(entry) },
                    onClearAll = onClearAll,
                    onAutoDismissHoldChanged = { hold ->
                        if (hold) cancelAutoDismiss(entry) else scheduleAutoDismiss(entry)
                    },
                    onMoveStart = { onMoveStart(entry) },
                    onMove = onMove,
                    onMoveEnd = { onMoveEnd(entry) },
                )
            }
        }
    }
}

@Composable
private fun SideBubbleItem(
    modifier: Modifier = Modifier,
    entry: SideBubbleEntry,
    onAction: (MessageAction) -> Unit,
    onDismiss: () -> Unit,
    onClearAll: () -> Unit,
    onAutoDismissHoldChanged: (Boolean) -> Unit,
    onMoveStart: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onMoveEnd: () -> Unit,
) {
    val plan = entry.planState.value
    val theme = plan.sideTheme ?: return
    val settings = plan.settings
    val data = plan.data
    val isPreview = data.key == MessageReminderPreviewController.PREVIEW_KEY
    val visible = entry.visible.value
    val entranceStarted = entry.entranceStarted.value
    val progress = remember { Animatable(0f) }

    LaunchedEffect(entry.id) {
        delay(SideBubbleOverlayWindow.ENTRANCE_DELAY_MS)
        entry.entranceStarted.value = true
    }

    LaunchedEffect(visible, entranceStarted) {
        when {
            !visible -> progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = SideBubbleOverlayWindow.EXIT_MS,
                    easing = LinearEasing
                )
            )
            entranceStarted -> progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SideBubbleOverlayWindow.ENTRANCE_MS,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    if (progress.value <= 0.001f && !visible) return

    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    var menuExpanded by remember { mutableStateOf(false) }
    var expanded by remember(entry.id) { mutableStateOf(false) }
    var contentTruncated by remember(entry.id) { mutableStateOf(false) }

    LaunchedEffect(menuExpanded, expanded) {
        onAutoDismissHoldChanged(menuExpanded || expanded)
    }
    LaunchedEffect(expanded, entry.id) {
        if (expanded) {
            kotlinx.coroutines.delay(5000)
            expanded = false
        }
    }

    var bubbleWidthPx by remember { mutableFloatStateOf(0f) }
    var bubbleHeightPx by remember { mutableFloatStateOf(0f) }
    val glassEnabled = settings.sideBubbleGlassEnabled
    val materialSpec = rememberOverlayMaterialSpec()
    val glassIsDark = isSystemInDarkTheme()
    val maxWidth = remember(settings.sideMaxWidthDp, screenWidthDp) {
        SideBubbleWidth.renderMaxDp(settings.sideMaxWidthDp, screenWidthDp).dp
    }
    val slideDistancePx = bubbleWidthPx.takeIf { it > 0f }
        ?: with(density) { 100.dp.toPx() }
    val exitDistancePx = with(density) { 100.dp.toPx() }
    val slideSign = when (settings.sideBubbleHorizontalEdge) {
        SideBubbleHorizontalEdge.Left -> -1f
        SideBubbleHorizontalEdge.Right -> 1f
    }
    val presence = progress.value
    val useTopExit = !visible && entry.exitDirection == SideBubbleExitDirection.Top

    var bubbleModifier = modifier
        .onSizeChanged {
            bubbleWidthPx = it.width.toFloat()
            bubbleHeightPx = it.height.toFloat()
        }
        .graphicsLayer {
            alpha = presence
            scaleX = presence
            scaleY = presence
            if (useTopExit) {
                translationX = 0f
                translationY = (1f - presence) * -exitDistancePx
            } else {
                translationX = (1f - presence) * slideSign * slideDistancePx
                translationY = 0f
            }
        }
        .widthIn(max = maxWidth)
    // 玻璃态用材质圆角（按气泡实际高度夹取上限），经典样式继续用主题自带形状/圆角。
    val glassCornerPx = if (!glassEnabled) {
        0f
    } else if (bubbleHeightPx > 0f) {
        MessageGlassMaterial.cornerRadiusPx(materialSpec, bubbleHeightPx.toInt(), density.density)
    } else {
        materialSpec.cornerRadiusPx(density.density)
    }
    if (glassEnabled) {
        bubbleModifier = bubbleModifier.clip(
            RoundedCornerShape(with(density) { glassCornerPx.toDp() }),
        )
    } else if (theme.cornerRadiusDp > 0f) {
        bubbleModifier = bubbleModifier.clip(RoundedCornerShape(theme.cornerRadiusDp.dp))
    }

    val avatarOnRight = settings.sideBubbleHorizontalEdge == SideBubbleHorizontalEdge.Right
    val fontMetrics = sideBubbleFontMetrics(settings.sideBubbleFontSizeLevel)
    // 玻璃态文字用**不透明**色：面板调色板那套带 70% alpha，是给不透明面板调的，
    // 放在半透明玻璃上会和背后内容复合（浅色玻璃 + 深色应用 = 正文 2:1，发灰）。
    // 当前实现用 `buildSideBubbleContentText` 的 titleColor 画整段正文，所以正文取 primary、小标题取 secondary。
    val glassColors = if (glassEnabled) MessageGlassMaterial.textColors(glassIsDark) else null
    val titleColor = glassColors?.let { Color(it.secondary) } ?: Color(theme.contentColorArgb)
    val subTitleColor = glassColors?.let { Color(it.primary) } ?: Color(theme.titleColorArgb)
    val contentColor = glassColors?.let { Color(it.primary) } ?: Color(theme.contentColorArgb)

    Box(modifier = bubbleModifier) {
        // 毛玻璃样式：材质铺在内容之下（含高光与描边），系统不支持时由 backdrop 自己退实色。
        if (glassEnabled) {
            LocalFrostedGlassBackdrop(
                modifier = Modifier.matchParentSize(),
                spec = materialSpec,
                isDark = glassIsDark,
                cornerRadiusPx = glassCornerPx,
                tintColor = MessageGlassMaterial.tintColor(
                    spec = materialSpec,
                    isDark = glassIsDark,
                    opacityScale = settings.sideBubbleOpacity,
                ),
                enabled = true,
            )
        }
        var rowModifier: Modifier = if (glassEnabled) {
            Modifier
        } else {
            Modifier.messageThemeBackground(
                theme = theme.copy(backgroundResId = theme.effectiveSideBackgroundResId()),
                opacity = settings.sideBubbleOpacity
            )
        }
        if (!isPreview) {
            rowModifier = rowModifier.messageGestureActions(
                gestureKey = entry.id,
                settings = settings,
                onAction = onAction,
                onLongPressMenu = { menuExpanded = true },
                onLongPressHaptic = { MessageGestureHaptics.longPress(view) },
                onMoveStart = {
                    onAutoDismissHoldChanged(true)
                    onMoveStart()
                },
                onMove = onMove,
                onMoveEnd = {
                    onMoveEnd()
                    onAutoDismissHoldChanged(false)
                },
                onTap = {
                    if (settings.sideBubbleTapToExpand &&
                        !expanded &&
                        contentTruncated
                    ) {
                        expanded = true
                        true
                    } else {
                        false
                    }
                },
            )
        }
        Row(
            modifier = rowModifier
                .padding(
                    horizontal = theme.paddingHorizontalDp.dp,
                    vertical = theme.paddingVerticalDp.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!avatarOnRight) {
                MessageNotificationIcon(
                    iconBitmap = data.largeIcon,
                    appIconBitmap = data.appIcon,
                    sizeDp = 28.dp,
                    badgeAlignment = Alignment.BottomStart
                )
            }
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                SideBubbleTitleText(
                    text = data.title.ifBlank { data.packageName },
                    color = titleColor,
                    fontSize = fontMetrics.titleSize,
                    lineHeight = fontMetrics.titleLineHeight
                )
                if (data.content.isNotBlank()) {
                    SideBubbleContentText(
                        title = data.title.ifBlank { data.packageName },
                        text = data.content,
                        titleColor = subTitleColor,
                        contentColor = contentColor,
                        maxLines = if (expanded) 8 else settings.sideMaxLines.coerceIn(1, 3),
                        fontSize = fontMetrics.contentSize,
                        lineHeight = fontMetrics.contentLineHeight,
                        marquee = settings.sideBubbleMarquee,
                        onOverflowChange = { contentTruncated = it },
                    )
                }
            }
            if (avatarOnRight) {
                MessageNotificationIcon(
                    iconBitmap = data.largeIcon,
                    appIconBitmap = data.appIcon,
                    sizeDp = 28.dp,
                    badgeAlignment = Alignment.BottomEnd
                )
            }
        }
        if (!isPreview) {
            MessageOverlayContextMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                onCopy = {
                    copyNotificationText(context, data)
                    menuExpanded = false
                },
                onClose = {
                    menuExpanded = false
                    onDismiss()
                },
                onClearAll = {
                    menuExpanded = false
                    onClearAll()
                }
            )
        }
    }
}
