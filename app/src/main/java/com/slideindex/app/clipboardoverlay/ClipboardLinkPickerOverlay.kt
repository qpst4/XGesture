package com.slideindex.app.clipboardoverlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R
import com.slideindex.app.clipboardoverlay.capsule.CapsuleChip
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.link.LinkLauncher
import com.slideindex.app.link.LinkRegion
import com.slideindex.app.link.previewLinkTarget
import com.slideindex.app.overlay.LocalFrostedGlassBackdrop
import com.slideindex.app.overlay.MessageOverlayHost
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayViewBackHandler
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.search.SearchEngineLauncher
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.ui.theme.LocalAppDarkTheme
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import com.slideindex.app.util.resolveActivityCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PICKER_ANIM_MS = 280

internal data class PickerLinkEntry(
    val url: String,
    val sourcePackage: String = "",
    val sourceText: String? = null,
    val useLinkLauncher: Boolean = false,
    /** 候选列表用：覆盖默认的链接标题/副标题/图标。 */
    val titleOverride: String? = null,
    val subtitleOverride: String? = null,
    val iconOverride: ImageBitmap? = null,
    /** 对应 [showCandidates] 里 candidates 的下标；普通链接为 -1。 */
    val candidateIndex: Int = -1,
    /** 同一 URL 命中多条规则时也必须唯一，列表 key 不能只看 url。 */
    val key: String = url,
)

internal object ClipboardLinkPickerOverlay {
    private const val TAG = "ClipboardLinkPicker"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val launchScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val attachment = com.slideindex.app.overlay.WindowAttachment("clipboard-link-picker")
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var backHandler: OverlayViewBackHandler? = null
    private var panelVisible: MutableState<Boolean>? = null
    private var onHidden: (() -> Unit)? = null
    private val exitRunnable = Runnable {
        val extra = onHidden
        onHidden = null
        removeWindow()
        extra?.invoke()
    }

    val isShowing: Boolean
        get() = composeView?.isAttachedToWindow == true

    fun show(context: Context, urls: List<String>) {
        val entries = urls.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .map { PickerLinkEntry(url = it, useLinkLauncher = false) }
        showEntries(context, entries)
    }

    /**
     * 供「指针链接雷达」与「全局复制/屏幕内容链接雷达」命中同节点多条链接时弹出选择。
     */
    fun showRadarLinks(context: Context, links: List<LinkRegion>) {
        val entries = links
            .filter { it.url.isNotBlank() }
            .distinctBy { it.url.trim() }
            .map {
                PickerLinkEntry(
                    url = it.url.trim(),
                    sourcePackage = it.sourcePackage,
                    sourceText = it.sourceText,
                    useLinkLauncher = true,
                )
            }
        showEntries(context, entries)
    }

    /**
     * 展示完整的胶囊候选（链接 + 纯文本命中）。
     *
     * 点选后回到协调器按该候选锁定的规则/片段执行；这类执行可能有 Shell 等副作用，
     * 所以不提供批量全开。
     */
    fun showCandidates(
        context: Context,
        candidates: List<CapsuleChip>,
        onChoose: (CapsuleChip) -> Unit,
    ) {
        val entries = candidates.mapIndexedNotNull { index, chip ->
            val dispatchText = (chip.dispatchUrl ?: chip.url).orEmpty().trim()
            if (dispatchText.isEmpty() && chip.label.isBlank()) return@mapIndexedNotNull null
            PickerLinkEntry(
                url = dispatchText.ifEmpty { chip.label },
                titleOverride = chip.label.takeIf(String::isNotBlank),
                subtitleOverride = dispatchText
                    .replace('\n', ' ')
                    .takeIf(String::isNotBlank),
                iconOverride = chip.icon,
                candidateIndex = index,
                key = "candidate:$index",
            )
        }
        if (entries.isEmpty()) return
        showEntries(context, entries, allowBatch = false) { entry ->
            candidates.getOrNull(entry.candidateIndex)?.let(onChoose)
        }
    }

    private fun showEntries(
        context: Context,
        entries: List<PickerLinkEntry>,
        allowBatch: Boolean = true,
        onChoose: ((PickerLinkEntry) -> Unit)? = null,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { showEntries(context, entries, allowBatch, onChoose) }
            return
        }
        if (entries.isEmpty()) return
        dismissImmediate()
        val host = MessageOverlayHost.resolveHostContext(context) ?: context
        val overlayContext = OverlayCompose.themedContext(host)
        val wm = host.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val dialogOwner = OverlayComposeOwner()
        val view = OverlayCompose.createComposeView(overlayContext, dialogOwner)
        val visibleState = mutableStateOf(false)
        panelVisible = visibleState
        view.setContent {
            OverlayAwareModuleTheme {
                ClipboardLinkPickerContent(
                    visible = visibleState.value,
                    entries = entries,
                    allowBatch = allowBatch,
                    onOpen = { entry ->
                        dismiss {
                            if (onChoose != null) {
                                onChoose(entry)
                            } else if (entry.useLinkLauncher) {
                                launchScope.launch {
                                    LinkLauncher.openUrl(host, entry.url, entry.sourcePackage, entry.sourceText)
                                }
                            } else {
                                openUrl(host, entry.url)
                            }
                        }
                    },
                    onOpenBatch = { batch ->
                        dismiss {
                            if (batch.any { it.useLinkLauncher }) {
                                launchScope.launch {
                                    batch.forEach { entry ->
                                        LinkLauncher.openUrl(host, entry.url, entry.sourcePackage, entry.sourceText)
                                        delay(100)
                                    }
                                }
                            } else {
                                ClipboardLinkOpenAllActivity.start(host, batch.map { it.url })
                            }
                        }
                    },
                    onDismiss = { dismiss() },
                )
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            OverlayWindowTypes.contentPanelWindowType(host),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            title = "ClipboardLinkPicker"
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }
        val added = attachment.attach(
            com.slideindex.app.overlay.WindowAttachment.fromWindowManager(wm),
            view,
            params,
        )
        if (!added) {
            Log.e(TAG, "attach failed")
            panelVisible = null
            dialogOwner.destroy()
            return
        }
        composeView = view
        owner = dialogOwner
        backHandler = OverlayViewBackHandler(view) { dismiss() }.also { it.attach() }
        view.requestFocus()
        view.post { visibleState.value = true }
    }

    fun dismiss(afterHide: (() -> Unit)? = null) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss(afterHide) }
            return
        }
        if (composeView == null) {
            afterHide?.invoke()
            return
        }
        val visible = panelVisible
        if (visible == null || !visible.value) return
        onHidden = afterHide
        visible.value = false
        mainHandler.removeCallbacks(exitRunnable)
        mainHandler.postDelayed(exitRunnable, PICKER_ANIM_MS.toLong())
    }

    fun dismissImmediate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissImmediate() }
            return
        }
        mainHandler.removeCallbacks(exitRunnable)
        onHidden = null
        removeWindow()
    }

    private fun removeWindow() {
        backHandler?.detach()
        backHandler = null
        attachment.detach()
        OverlayCompose.teardownOverlayCompose(composeView, owner)
        owner = null
        composeView = null
        panelVisible = null
    }

    private fun openUrl(context: Context, url: String) {
        val settings = OverlayDependencyAccess.overlayDependencies(context)
            ?.settingsRepository?.readSnapshot()
            ?: AppSettings()
        val opened = runCatching {
            SearchEngineLauncher.launchOpenableUri(context, url, settings)
        }.getOrDefault(false)
        if (!opened) {
            Toast.makeText(context, R.string.float_ball_action_failed, Toast.LENGTH_SHORT).show()
        }
    }
}

private data class LinkHandlerInfo(
    val label: String?,
    val icon: androidx.compose.ui.graphics.ImageBitmap?,
)

@Composable
private fun ClipboardLinkPickerContent(
    visible: Boolean,
    entries: List<PickerLinkEntry>,
    allowBatch: Boolean,
    onOpen: (PickerLinkEntry) -> Unit,
    onOpenBatch: (List<PickerLinkEntry>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val isDark = LocalAppDarkTheme.current
    val handlers = remember(entries) { mutableStateMapOf<String, LinkHandlerInfo>() }
    val selectedKeys = remember(entries) { mutableStateListOf<String>() }

    LaunchedEffect(entries) {
        for (entry in entries) {
            // 候选列表的标题/图标已随胶囊预算好，不能再按链接默认预览覆盖成第一条规则。
            if (entry.candidateIndex >= 0) continue
            val predicted = try {
                previewLinkTarget(context, entry.url, entry.sourcePackage, entry.sourceText)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (predicted != null) {
                val bitmap = runCatching {
                    val drawable = predicted.rawIcon ?: return@runCatching null
                    val size = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
                    drawable.toBitmap(width = size, height = size).asImageBitmap()
                }.getOrNull() ?: predicted.icon
                handlers[entry.key] = LinkHandlerInfo(predicted.label, bitmap)
            } else {
                handlers[entry.key] = resolveHandler(context, entry.url)
            }
        }
    }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val cornerPx = with(density) { 28.dp.toPx() }
    val sheetTint = if (isDark) 0x991C1C1E.toInt() else 0x99F5F5F7.toInt()
    // 弹窗高度按当前配置取屏幕高度的 60%（跟随 LocalConfiguration，已随配置变化重组）。
    @android.annotation.SuppressLint("ConfigurationScreenWidthHeight")
    val maxListHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    val scrimInteraction = remember { MutableInteractionSource() }
    val sheetInteraction = remember { MutableInteractionSource() }
    val fadeSpec = tween<Float>(PICKER_ANIM_MS, easing = FastOutSlowInEasing)
    val slideSpec = tween<IntOffset>(PICKER_ANIM_MS, easing = FastOutSlowInEasing)

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(fadeSpec),
            exit = fadeOut(fadeSpec),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.2f))
                    .clickable(
                        indication = null,
                        interactionSource = scrimInteraction,
                        onClick = onDismiss,
                    ),
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(fadeSpec) + slideInVertically(slideSpec) { it },
            exit = fadeOut(fadeSpec) + slideOutVertically(slideSpec) { it },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .then(if (!visible) Modifier.background(Color(sheetTint)) else Modifier)
                    .clickable(
                        indication = null,
                        interactionSource = sheetInteraction,
                        onClick = {},
                    )
                    .navigationBarsPadding(),
            ) {
                Box {
                    if (visible) {
                        LocalFrostedGlassBackdrop(
                            modifier = Modifier.matchParentSize(),
                            cornerRadiusPx = cornerPx,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp),
                    ) {
                        val allSelected = selectedKeys.size == entries.size && entries.isNotEmpty()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    if (allowBatch) {
                                        R.string.clipboard_overlay_pick_links_title
                                    } else {
                                        R.string.clipboard_link_picker_candidates_title
                                    },
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.clipboard_overlay_pick_links_count, entries.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            if (allowBatch) {
                                Text(
                                    text = if (allSelected) {
                                        stringResource(R.string.clipboard_link_picker_overlay_deselect_all)
                                    } else {
                                        stringResource(R.string.clipboard_link_picker_overlay_select_all)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            if (allSelected) {
                                                selectedKeys.clear()
                                            } else {
                                                selectedKeys.clear()
                                                selectedKeys.addAll(entries.map { it.key })
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxListHeight),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                        ) {
                            items(entries, key = { it.key }) { entry ->
                                val handler = if (entry.candidateIndex >= 0) {
                                    null
                                } else {
                                    handlers[entry.key] ?: remember(entry.key) {
                                        resolveHandler(context, entry.url)
                                    }
                                }
                                val isChecked = allowBatch && entry.key in selectedKeys
                                val subtitle = entry.subtitleOverride
                                    ?: handler?.label?.let {
                                        stringResource(R.string.clipboard_overlay_open_with, it)
                                    }
                                LinkRow(
                                    title = entry.titleOverride?.takeIf(String::isNotBlank)
                                        ?: displayUrl(entry.url),
                                    subtitle = subtitle,
                                    icon = entry.iconOverride ?: handler?.icon,
                                    checked = if (allowBatch) isChecked else null,
                                    onClick = { onOpen(entry) },
                                    onToggleCheck = {
                                        if (allowBatch) {
                                            if (isChecked) {
                                                selectedKeys.remove(entry.key)
                                            } else {
                                                selectedKeys.add(entry.key)
                                            }
                                        }
                                    },
                                    onLongClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("url", entry.url))
                                        val copied = resources.getString(
                                            R.string.clipboard_link_picker_overlay_link_copied,
                                        )
                                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (allowBatch) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.primary,
                                    ),
                                ) {
                                    Text(stringResource(R.string.clipboard_overlay_pick_links_cancel))
                                }
                                Button(
                                    onClick = {
                                        val targetBatch = if (selectedKeys.isNotEmpty()) {
                                            entries.filter { it.key in selectedKeys }
                                        } else {
                                            entries
                                        }
                                        onOpenBatch(targetBatch)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = CircleShape,
                                ) {
                                    val confirmLabel = if (selectedKeys.isNotEmpty()) {
                                        stringResource(
                                            R.string.clipboard_link_picker_overlay_open_selected,
                                            selectedKeys.size,
                                        )
                                    } else {
                                        stringResource(R.string.clipboard_overlay_pick_links_open_all)
                                    }
                                    Text(confirmLabel)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary,
                                ),
                            ) {
                                Text(stringResource(R.string.clipboard_overlay_pick_links_cancel))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LinkRow(
    title: String,
    subtitle: String?,
    icon: ImageBitmap?,
    checked: Boolean?,
    onClick: () -> Unit,
    onToggleCheck: () -> Unit,
    onLongClick: () -> Unit,
) {
    val isChecked = checked == true
    val shape = RoundedCornerShape(16.dp)
    val bgColor = if (isChecked) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    }
    val borderMod = if (isChecked) {
        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), shape)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(borderMod)
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_clipboard_overlay_open),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSecondaryContainer),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            AutoScrollingUrlText(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (checked != null) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggleCheck() },
            )
        }
    }
}

private fun displayUrl(url: String): String {
    val withoutScheme = url.substringAfter("://", missingDelimiterValue = url)
    return withoutScheme.ifBlank { url }
}

@Composable
private fun AutoScrollingUrlText(
    text: String,
    color: Color,
    style: TextStyle,
) {
    // 用 basicMarquee 代替 horizontalScroll + animateScrollTo：
    // 后者会让 ScrollState 长期处于 isScrollInProgress，行内横向滚动因此在按下瞬间
    // 零阈值抢走手势（行点击失效、外层 LazyColumn 竖滑被取消）。
    // basicMarquee 是纯绘制动画，不消费触摸。
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .basicMarquee(
                iterations = Int.MAX_VALUE,
                repeatDelayMillis = 900,
                initialDelayMillis = 700,
            ),
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

private fun resolveHandler(context: Context, url: String): LinkHandlerInfo {
    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val resolved = runCatching {
        context.packageManager.resolveActivityCompat(intent)
    }.getOrNull() ?: return LinkHandlerInfo(null, null)
    val label = runCatching { resolved.loadLabel(context.packageManager).toString() }.getOrNull()
    val icon = runCatching {
        val drawable = resolved.loadIcon(context.packageManager) ?: return@runCatching null
        val size = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
        drawable.toBitmap(width = size, height = size).asImageBitmap()
    }.getOrNull()
    return LinkHandlerInfo(label, icon)
}
