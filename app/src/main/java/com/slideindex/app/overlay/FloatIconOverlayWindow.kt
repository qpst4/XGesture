package com.slideindex.app.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.slideindex.app.message.MessageAction
import com.slideindex.app.message.MessageDisplayPlan
import com.slideindex.app.message.MessageGestureHaptics
import com.slideindex.app.message.MessageReminderPreviewController
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.message.NotificationData
import com.slideindex.app.message.messageGestureActions
import com.slideindex.app.overlay.MessageBallShadow.ballShadow
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlin.math.roundToInt

private data class FloatIconEntry(
    val id: Long,
    val planState: MutableState<MessageDisplayPlan>,
    val visible: MutableState<Boolean>,
    val onAction: (MessageAction) -> Unit,
    val onDismiss: () -> Unit,
    var dismissRunnable: Runnable? = null
) {
    val plan: MessageDisplayPlan
        get() = planState.value

    fun matches(data: NotificationData): Boolean {
        val shown = plan.data
        return shown.key == data.key && shown.postTime == data.postTime
    }
}

object FloatIconOverlayWindow {
    private const val TAG = "FloatIconOverlay"
    const val ANIMATION_MS = 280
    const val EDGE_MARGIN_DP = 16f

    private val mainHandler = Handler(Looper.getMainLooper())
    private val items = mutableStateListOf<FloatIconEntry>()
    private var windowManager: WindowManager? = null
    private val attachment = com.slideindex.app.overlay.WindowAttachment("float-icon")
    private var composeView: ComposeView? = null
    private var rootLayoutParams: WindowManager.LayoutParams? = null
    private var owner: OverlayComposeOwner? = null
    private var placementSettings: MessageSettings? = null
    private val screenOffDismissReceiver = ScreenOffDismissReceiver { handleLockScreenBoundary() }
    private var appContext: Context? = null
    private var nextEntryId = 0L
    /** 锁屏期间已冻结计时的提醒，等解锁后由 [replayAfterUnlock] 补显。 */
    private var suspendedForLockScreen = false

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

        if (items.any { it.matches(plan.data) }) return

        while (items.isNotEmpty()) {
            removeEntry(items.last(), animate = false)
        }

        if (suspendedForLockScreen) {
            // 锁屏期间只入队等解锁后补显，不建窗口、不起计时（避免倒计时在锁屏期间流逝）。
            if (plan.data.key == MessageReminderPreviewController.PREVIEW_KEY) return
            items.add(
                FloatIconEntry(
                    id = ++nextEntryId,
                    planState = mutableStateOf(plan),
                    visible = mutableStateOf(false),
                    onAction = onAction,
                    onDismiss = onDismiss
                )
            )
            return
        }

        ensureWindow(hostContext, plan.settings)
        updateWindowPlacement(hostContext, plan.settings)

        val entry = FloatIconEntry(
            id = ++nextEntryId,
            planState = mutableStateOf(plan),
            visible = mutableStateOf(false),
            onAction = onAction,
            onDismiss = onDismiss
        )
        items.add(entry)
        scheduleAutoDismiss(entry)

        composeView?.post { entry.visible.value = true }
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
        if (placementMatches(placementSettings, settings)) return
        placementSettings = settings
        val hostContext = appContext ?: MessageOverlayHost.resolveHostContext(context) ?: return
        val wm = windowManager ?: return
        val view = composeView ?: return
        if (!view.isAttachedToWindow) return
        val params = MessageOverlayLayout.buildFloatIconLayoutParams(hostContext, settings)
        rootLayoutParams = params
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "updateViewLayout failed", it) }
    }

    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        items.toList().forEach { removeEntry(it, animate = true) }
    }

    /**
     * 熄屏/锁屏边界：开启「解锁后继续显示悬浮球提醒」时冻结计时并隐藏窗口，
     * 否则与旧行为一致（整窗清除）。
     */
    fun handleLockScreenBoundary() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { handleLockScreenBoundary() }
            return
        }
        if (items.any { it.plan.settings.keepFloatIconAfterUnlock }) {
            suspendForLockScreen()
        } else {
            dismiss()
        }
    }

    /** 隐藏窗口但保留提醒（清除计时），等解锁后 [replayAfterUnlock] 按原时长重新计时。 */
    private fun suspendForLockScreen() {
        // 预览条目不是真实提醒，直接收掉。
        items.filter { it.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY }
            .toList()
            .forEach { removeEntry(it, animate = false) }
        items.forEach { cancelAutoDismiss(it) }
        suspendedForLockScreen = true
        detachWindow()
    }

    /** 解锁后补显锁屏期间保留下来的悬浮球提醒；未处于保留状态时无副作用。 */
    fun replayAfterUnlock() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { replayAfterUnlock() }
            return
        }
        if (!suspendedForLockScreen) return
        suspendedForLockScreen = false
        if (items.isEmpty()) return
        val context = appContext ?: return
        ensureWindow(context, items.first().plan.settings)
        items.forEach { scheduleAutoDismiss(it) }
        composeView?.post { items.forEach { it.visible.value = true } }
    }

    private fun ensureWindow(hostContext: Context, settings: MessageSettings) {
        if (composeView != null) return

        val overlayContext = OverlayCompose.themedContext(hostContext)
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val dialogOwner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(overlayContext, dialogOwner).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setContent {
                FloatIconStackContent(
                    items = items,
                    onAction = { entry, action -> onEntryAction(entry, action) },
                    onDismiss = { entry -> onEntryDismiss(entry) }
                )
            }
        }

        placementSettings = settings
        view.post { installTouchableRegion(view, hostContext) }
        val params = MessageOverlayLayout.buildFloatIconLayoutParams(hostContext, settings)
        val added = attachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
            view,
            params,
        )
        if (!added) {
            Log.e(TAG, "attach failed")
            dialogOwner.destroy()
            placementSettings = null
            return
        }

        windowManager = wm
        composeView = view
        rootLayoutParams = params
        owner = dialogOwner
        appContext = hostContext
        screenOffDismissReceiver.register(hostContext)
    }

    /**
     * 窗口为了容纳投影比球大一圈，这里只把球所在矩形声明为可触摸区域：
     * 四周透明部分由系统穿透给下层 app，避免球外多出一圈点不动的死区。
     */
    private fun installTouchableRegion(view: View, hostContext: Context) {
        val density = hostContext.resources.displayMetrics.density
        val padPx = (MessageOverlayLayout.FLOAT_ICON_SHADOW_PAD_DP * density).roundToInt()
        OverlayTouchableRegion.install(view) {
            val current = placementSettings ?: return@install null
            val ballPx = (current.floatIconSizeDp.coerceIn(32f, 64f) * density).roundToInt()
            Rect(padPx, padPx, padPx + ballPx, padPx + ballPx)
        }
    }

    private fun scheduleAutoDismiss(entry: FloatIconEntry) {
        entry.dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        val autoDismissMs = entry.plan.settings.floatIconAutoDismissSeconds.coerceIn(0, 60) * 1000L
        if (autoDismissMs <= 0L) return
        val runnable = Runnable { removeEntry(entry, animate = true) }
        entry.dismissRunnable = runnable
        mainHandler.postDelayed(runnable, autoDismissMs)
    }

    private fun cancelAutoDismiss(entry: FloatIconEntry) {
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

    private fun removeEntry(entry: FloatIconEntry, animate: Boolean) {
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
        entry.visible.value = false
        mainHandler.postDelayed({
            items.remove(entry)
            if (items.isEmpty()) cleanupWindow()
        }, ANIMATION_MS.toLong())
    }

    private fun onEntryAction(entry: FloatIconEntry, action: MessageAction) {
        if (entry.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY) return
        val settings = entry.plan.settings
        if (action == MessageAction.ReadInSmallWindow && settings.smallWindowAnchorFromSource) {
            val side = when (settings.floatIconCorner.horizontalEdge()) {
                com.slideindex.app.message.SideBubbleHorizontalEdge.Right -> PanelSide.RIGHT
                com.slideindex.app.message.SideBubbleHorizontalEdge.Left -> PanelSide.LEFT
            }
            val rawY = settings.floatIconYFraction *
                (appContext?.resources?.displayMetrics?.heightPixels ?: 0)
            com.slideindex.app.util.FreeWindowTriggerAnchor.record(side = side, rawY = rawY)
        }
        if (action.opensQuickReply) {
            cancelAutoDismiss(entry)
        }
        entry.onAction(action)
        if (action.opensQuickReply || action.affectsAllDisplayed || action.affectsSameSource) return
        removeEntry(entry, animate = true)
    }

    private fun onEntryDismiss(entry: FloatIconEntry) {
        if (entry.plan.data.key == MessageReminderPreviewController.PREVIEW_KEY) return
        entry.onDismiss()
        removeEntry(entry, animate = true)
    }

    private fun placementMatches(current: MessageSettings?, next: MessageSettings): Boolean {
        if (current == null) return false
        return current.floatIconCorner == next.floatIconCorner &&
            current.floatIconYFraction == next.floatIconYFraction &&
            current.floatIconSizeDp == next.floatIconSizeDp
    }

    private fun cleanupWindow() {
        suspendedForLockScreen = false
        detachWindow()
        appContext = null
    }

    /** 拆掉窗口但保留条目与 [appContext]，供解锁后重建。 */
    private fun detachWindow() {
        val view = composeView
        val dialogOwner = owner
        attachment.detach()
        screenOffDismissReceiver.unregister()
        OverlayCompose.teardownOverlayCompose(view, dialogOwner)
        owner = null
        composeView = null
        rootLayoutParams = null
        placementSettings = null
        windowManager = null
    }
}

@Composable
private fun FloatIconStackContent(
    items: SnapshotStateList<FloatIconEntry>,
    onAction: (FloatIconEntry, MessageAction) -> Unit,
    onDismiss: (FloatIconEntry) -> Unit
) {
    val entry = items.firstOrNull() ?: return

    OverlayAwareModuleTheme {
        Box(contentAlignment = Alignment.Center) {
            FloatIconItem(
                entry = entry,
                onAction = { action -> onAction(entry, action) },
                onDismiss = { onDismiss(entry) }
            )
        }
    }
}

@Composable
private fun FloatIconItem(
    entry: FloatIconEntry,
    onAction: (MessageAction) -> Unit,
    onDismiss: () -> Unit
) {
    val plan = entry.planState.value
    val settings = plan.settings
    val data = plan.data
    val isPreview = data.key == MessageReminderPreviewController.PREVIEW_KEY
    val visible = entry.visible.value
    val presence by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(FloatIconOverlayWindow.ANIMATION_MS, easing = FastOutSlowInEasing),
        label = "floatIconPresence"
    )
    val scalePulse by animateFloatAsState(
        targetValue = if (visible) 1f else 0.6f,
        animationSpec = tween(FloatIconOverlayWindow.ANIMATION_MS, easing = FastOutSlowInEasing),
        label = "floatIconScale"
    )

    if (presence <= 0.001f && !visible) return

    val sizeDp = settings.floatIconSizeDp.coerceIn(32f, 64f)
    val iconSize = sizeDp.dp
    val shadowPad = MessageOverlayLayout.FLOAT_ICON_SHADOW_PAD_DP.dp
    val slideOffset = if (visible) 0f else 24f
    val view = LocalView.current
    val contentAlpha = presence * settings.floatIconOpacity.coerceIn(0f, 1f)

    var iconModifier = Modifier
        .padding(end = (slideOffset * (1f - presence)).dp)
        .alpha(contentAlpha)
        .scale(scalePulse)
        .clip(CircleShape)
        .background(Color.White.copy(alpha = 0.95f))
    if (!isPreview) {
        iconModifier = iconModifier.messageGestureActions(
            gestureKey = entry.id,
            settings = settings,
            onAction = onAction,
            onLongPressMenu = onDismiss,
            onLongPressHaptic = { MessageGestureHaptics.longPress(view) }
        )
    }
    // 投影自绘在球节点外（见 MessageBallShadow），外层必须留出 shadowPad 的窗口空间，
    // 否则悬浮窗的矩形边界会把阴影裁成直边。
    Box(
        modifier = Modifier
            .ballShadow(ballSize = iconSize * scalePulse, alpha = contentAlpha)
            .padding(shadowPad),
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            modifier = iconModifier
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            MessageNotificationIcon(
                iconBitmap = data.largeIcon,
                appIconBitmap = data.appIcon,
                sizeDp = iconSize - 4.dp
            )
        }
    }
}
