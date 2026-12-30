package com.slideindex.app.widget.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardImageStore
import com.slideindex.app.clipboard.resolvedImageFileNames
import com.slideindex.app.clipboardfloat.ClipboardFloatHistoryAccess
import com.slideindex.app.clipboardoverlay.ClipboardOverlayIntents
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.ScreenPinManager
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 预览罩层：`0xE6000000`（约 90% 不透明的黑），保证图片本身的明暗关系不被后景干扰。 */
private val PreviewScrimColor: Int = 0xE6000000.toInt()

/** 解码上限：最长边 2048px，与 `ClipboardImageStore.DISPLAY_MAX_SIDE_PX` 同一档（钉图/预览）。 */
private const val PREVIEW_MAX_SIDE_PX = 2048

private const val WINDOW_TITLE = "XG:clipboard-preview"

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60L * MINUTE_MS
private const val DAY_MS = 24L * HOUR_MS
private const val WEEK_MS = 7L * DAY_MS

private val PreviewTitleShape = RoundedCornerShape(12.dp)
private val PreviewTitleBackground = Color(0x33000000)
private val PreviewTitleDotColor = Color(0x99FFFFFF)
private val PreviewTitleColor = Color(0xF2FFFFFF)
private val PreviewFailureTextColor = Color(0xD9FFFFFF)

/**
 * 剪贴板图片预览浮窗：从剪贴板历史里的一条图片条目弹出一层全屏预览。
 *
 * 窗口外壳与 [ComponentFloatOverlayWindow] 同一套写法（`ComposeView` + [OverlayComposeOwner]
 * + `WindowManager`）：
 * - `TYPE_APPLICATION_OVERLAY` 全屏、半透明黑底（[PreviewScrimColor] = `0xE6000000`）、
 *   `FLAG_NOT_FOCUSABLE`，点空白处（含图片区域）关闭，底部工具条除外；
 * - 内容：[Image] 居中 `ContentScale.Fit`，顶部一行「图片 · 相对时间」，
 *   底部**复用剪贴板工具条**：同一套 `ClipboardAction` 枚举 + iconoir 图标 + 颜色规则，
 *   置顶 / 收藏 / 分享 / 钉住 / 编辑 / 保存 / 删除 / 分词八个动作全部作用于当前这条 entry；
 * - 图片解码：`BitmapFactory` + `inSampleSize`，最长边压到 [PREVIEW_MAX_SIDE_PX]，
 *   免得 7K 大图整张进内存再交给 Compose；
 * - 生命周期：[show] 建窗、[dismiss] `removeView` 后销毁 owner
 *   （composition 由 `DisposeOnDetachedFromWindow` 在 detach 时释放）；三个 tree owner
 *   挂在窗口根容器（[FrameLayout]）上而不是 ComposeView 上，recomposer 才找得到。
 *
 * 没有悬浮窗权限、或该条目没有可读的本地图片文件时 [show] 返回 false，不会建窗。
 */
object ClipboardPreviewOverlayWindow {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootFrame: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var owner: OverlayComposeOwner? = null
    private var windowManager: WindowManager? = null

    val isShowing: Boolean get() = rootFrame != null

    /**
     * 显示 [entry] 的图片预览。
     *
     * @param imageIndex 多图条目里要显示的图片下标（对应 [resolvedImageFileNames]），默认第一张。
     * 已在显示时先拆掉旧窗再按新条目重建；非主线程调用会转发到主线程
     * （前置的权限/文件检查已在调用线程完成，返回 true 表示已受理）。
     */
    fun show(context: Context, entry: ClipboardEntry, imageIndex: Int = 0): Boolean {
        val appContext = context.applicationContext
        if (!Settings.canDrawOverlays(appContext)) return false
        if (previewFileFor(appContext, entry, imageIndex) == null) return false
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(appContext, entry, imageIndex) }
            return true
        }
        dismiss()

        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return false

        val composeOwner = OverlayComposeOwner()
        // 底色铺在宿主 View 上（而不是 Compose 里），首帧之前罩层就已经是不透光的黑。
        val container = FrameLayout(appContext).apply {
            setBackgroundColor(PreviewScrimColor)
        }
        // 三个 tree owner 必须挂在「窗口根视图」上：窗口根就是这个 FrameLayout，
        // 而 recomposer 是从根视图（`ComposeView.parent` 那条链的最顶层）往上找 owner 的，
        // 只挂在 ComposeView 上时 attach 即抛 IllegalArgumentException/IllegalStateException:
        // "ViewTreeLifecycleOwner not found from <容器>"。
        container.setViewTreeLifecycleOwner(composeOwner)
        container.setViewTreeViewModelStoreOwner(composeOwner)
        container.setViewTreeSavedStateRegistryOwner(composeOwner)
        val view = OverlayCompose.createComposeView(appContext, composeOwner)
        container.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        view.setContent {
            ClipboardPreviewContent(entry = entry, imageIndex = imageIndex, onDismiss = ::dismiss)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = WINDOW_TITLE
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        rootFrame = container
        composeView = view
        owner = composeOwner
        windowManager = wm

        return runCatching {
            OverlayWindowTypes.sanitizeOplusAntiFraudOverlay(params, appContext)
            wm.addView(container, params)
            true
        }.getOrElse {
            dismiss()
            false
        }
    }

    /** 拆除窗口：`removeView` + 销毁 [OverlayComposeOwner]（composition 在 detach 时释放）。 */
    fun dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismiss() }
            return
        }
        val frame = rootFrame ?: return
        rootFrame = null
        val wm = windowManager
        windowManager = null
        val view = composeView
        composeView = null
        val hostOwner = owner
        owner = null
        runCatching { wm?.removeView(frame) }
        // removeView 已触发 detach（DisposeOnDetachedFromWindow 会拆 composition），
        // 这里再显式收一次口，保证 owner 被销毁前 composition 一定已经释放。
        OverlayCompose.disposeComposeView(view)
        hostOwner?.destroy()
    }
}

/** 预览图的加载状态：只有 [Loaded] 才画图，[Failed] 给一行兜底文案而不是一片黑。 */
private sealed interface PreviewImageState {
    data object Loading : PreviewImageState
    data class Loaded(val bitmap: Bitmap) : PreviewImageState
    data object Failed : PreviewImageState
}

@Composable
private fun ClipboardPreviewContent(
    entry: ClipboardEntry,
    imageIndex: Int,
    onDismiss: () -> Unit,
) {
    // 工具条复用卡片那套 Miuix 图标 / 颜色规则，必须在 Miuix 主题里画。
    OverlayAwareModuleTheme {
        ClipboardPreviewBody(entry = entry, imageIndex = imageIndex, onDismiss = onDismiss)
    }
}

@Composable
private fun ClipboardPreviewBody(
    entry: ClipboardEntry,
    imageIndex: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val scrimInteraction = remember { MutableInteractionSource() }

    val imageState by produceState<PreviewImageState>(
        initialValue = PreviewImageState.Loading,
        key1 = entry.id,
        key2 = imageIndex,
    ) {
        value = withContext(Dispatchers.IO) { loadPreviewState(appContext, entry, imageIndex) }
    }
    val imageBitmap = remember(imageState) {
        (imageState as? PreviewImageState.Loaded)?.bitmap?.asImageBitmap()
    }
    val timeLabel = remember(entry.id, entry.createdAtEpochMs, resources) {
        relativeTimeLabel(
            resources = resources,
            nowMs = System.currentTimeMillis(),
            epochMs = entry.createdAtEpochMs,
        )
    }

    // 预览底条 = 剪贴板工具条同一套动作：置顶 / 收藏 / 分享 / 钉住 / 编辑 / 保存 / 删除 / 分词。
    // 收藏与置顶是“作用于该条 entry”的，状态变化后立即换图标（收藏星 / 置顶箭头方向）。
    var starred by remember { mutableStateOf(entry.starred) }
    var pinned by remember { mutableStateOf(entry.pinned) }
    val actions = remember(entry.id, starred, pinned) {
        clipboardEntryActions(
            entry = entry,
            favorited = starred,
            pinned = pinned,
        )
    }
    val actionBar = remember(actions) {
        ClipboardActionBarState().apply { showStatic(entry, actions) }
    }
    val toast: (Int) -> Unit = { resId ->
        Toast.makeText(context, resources.getString(resId), Toast.LENGTH_SHORT).show()
    }

    val handleAction: (ClipboardAction) -> Unit = { action ->
        when (action) {
            ClipboardAction.FAVORITE, ClipboardAction.UNFAVORITE -> {
                val repo = ClipboardFloatHistoryAccess.source?.invoke(context)
                if (repo == null) {
                    toast(R.string.clipboard_card_save_failed)
                } else {
                    val target = !starred
                    scope.launch {
                        val failed = runCatching {
                            repo.setStarred(setOf(entry.id), target)
                        }.isFailure
                        if (failed) {
                            toast(R.string.clipboard_card_save_failed)
                        } else {
                            starred = target
                            toast(
                                if (target) {
                                    R.string.clipboard_preview_favorited
                                } else {
                                    R.string.clipboard_preview_unfavorited
                                },
                            )
                        }
                    }
                }
            }

            ClipboardAction.PIN_TOP, ClipboardAction.UNPIN_TOP -> {
                val repo = ClipboardFloatHistoryAccess.source?.invoke(context)
                if (repo == null) {
                    toast(R.string.clipboard_preview_pin_top_failed)
                } else {
                    scope.launch {
                        val target = !pinned
                        val failed = runCatching { repo.setPinned(entry.id, target) }.isFailure
                        if (failed) {
                            toast(R.string.clipboard_preview_pin_top_failed)
                        } else {
                            pinned = target
                            toast(
                                if (target) {
                                    R.string.clipboard_preview_pinned_top
                                } else {
                                    R.string.clipboard_preview_unpinned_top
                                },
                            )
                        }
                    }
                }
            }

            ClipboardAction.SHARE -> {
                if (shareClipboardEntry(context, entry)) {
                    onDismiss()
                } else {
                    toast(R.string.clipboard_preview_share_failed)
                }
            }

            ClipboardAction.PIN -> {
                if (!Settings.canDrawOverlays(context)) {
                    toast(R.string.clipboard_card_pin_failed)
                } else {
                    scope.launch {
                        val bitmap = withContext(Dispatchers.IO) {
                            loadClipboardEntryOriginalBitmap(appContext, entry)
                        }
                        if (bitmap != null) {
                            ScreenPinManager.pinImage(context, bitmap)
                        } else {
                            ScreenPinManager.pinClipboardEntry(context, entry)
                        }
                        toast(R.string.clipboard_card_pinned)
                    }
                }
            }

            ClipboardAction.EDIT -> {
                scope.launch {
                    val bitmap = withContext(Dispatchers.IO) {
                        loadClipboardEntryOriginalBitmap(appContext, entry)
                    }
                    if (bitmap == null) {
                        toast(R.string.clipboard_preview_edit_failed)
                    } else {
                        ClipboardOverlayIntents.launchBuiltinImageEditor(context, bitmap)
                    }
                }
            }

            ClipboardAction.SAVE_IMAGE -> {
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        saveClipboardImageToGallery(appContext, entry)
                    }
                    toast(
                        if (saved) {
                            R.string.clipboard_card_saved_to_gallery
                        } else {
                            R.string.clipboard_card_save_failed
                        },
                    )
                    if (saved) onDismiss()
                }
            }

            ClipboardAction.DELETE -> {
                // 收藏是条目的列，行删掉就没了；不再需要顺手从 prefs 里摘 id。
                val repo = ClipboardFloatHistoryAccess.source?.invoke(context)
                if (repo == null) {
                    toast(R.string.clipboard_preview_delete_failed)
                } else {
                    scope.launch {
                        val failed = runCatching { repo.delete(entry.id) }.isFailure
                        toast(
                            if (failed) {
                                R.string.clipboard_preview_delete_failed
                            } else {
                                R.string.clipboard_preview_deleted
                            },
                        )
                        if (!failed) onDismiss()
                    }
                }
            }

            ClipboardAction.SEGMENT -> {
                // 与卡片菜单共用同一个分词入口（ClipboardCard 的 openClipboardSegmentPanel）：
                // 图片条目走「原图 → OCR → openClipboardTextPanel(识别文字, image = 原图)」。
                // 旧实现拿的是 384px 预览图做 OCR，而且开面板时没把原图带上。
                scope.launch {
                    when (openClipboardSegmentPanel(context, entry)) {
                        ClipboardSegmentOutcome.OPENED -> Unit
                        ClipboardSegmentOutcome.NO_TEXT -> toast(R.string.clipboard_preview_no_segment_text)
                        ClipboardSegmentOutcome.PANEL_UNAVAILABLE -> toast(R.string.clipboard_card_segment_unavailable)
                    }
                }
            }

            else -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = stringResource(R.string.clipboard_preview_image_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 116.dp),
            )
        } else if (imageState == PreviewImageState.Failed) {
            Text(
                text = stringResource(R.string.clipboard_preview_image_load_failed),
                color = PreviewFailureTextColor,
                fontSize = 14.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp)
                .clip(PreviewTitleShape)
                .background(PreviewTitleBackground)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(PreviewTitleDotColor),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.clipboard_preview_image_title, timeLabel),
                color = PreviewTitleColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 底条：与剪贴板卡片完全同一条工具条（8 个动作 / iconoir / 颜色规则）。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 22.dp),
        ) {
            ClipboardActionBar(
                state = actionBar,
                onAction = handleAction,
            )
        }
    }
}

/**
 * 该条目对应的本地图片文件；没有文件名 / 文件不存在 / 空文件时返回 null。
 *
 * @param imageIndex 多图条目里的目标下标（对应 [resolvedImageFileNames]）；越界时回退第一张。
 * 历史数据里只有列表形式时走 [resolvedImageFileNames]——两条路径都指向 [ClipboardImageStore.imageFile]。
 */
private fun previewFileFor(context: Context, entry: ClipboardEntry, imageIndex: Int): File? {
    val fileNames = entry.resolvedImageFileNames()
    val fileName = fileNames.getOrNull(imageIndex.coerceAtLeast(0))
        ?: entry.imageFileName?.takeIf { it.isNotBlank() }
        ?: fileNames.firstOrNull()
        ?: return null
    val file = ClipboardImageStore.imageFile(context, fileName)
    return file.takeIf { it.isFile && it.length() > 0L }
}

private fun loadPreviewState(
    context: Context,
    entry: ClipboardEntry,
    imageIndex: Int,
): PreviewImageState {
    val file = previewFileFor(context, entry, imageIndex) ?: return PreviewImageState.Failed
    val bitmap = runCatching { decodePreviewBitmap(file) }.getOrNull()
    return if (bitmap != null) PreviewImageState.Loaded(bitmap) else PreviewImageState.Failed
}

/** 两段式解码：先量尺寸算 `inSampleSize`，再按采样率真解码，最长边不超过 [PREVIEW_MAX_SIDE_PX]。 */
private fun decodePreviewBitmap(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sampleSize = calculateInSampleSize(
        width = bounds.outWidth,
        height = bounds.outHeight,
        maxSidePx = PREVIEW_MAX_SIDE_PX,
    )
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}

private fun calculateInSampleSize(width: Int, height: Int, maxSidePx: Int): Int {
    var sampleSize = 1
    val longestSide = maxOf(width, height)
    while (longestSide / sampleSize > maxSidePx) {
        sampleSize *= 2
    }
    return sampleSize.coerceAtLeast(1)
}

/** 「刚刚 / N 分钟前 / N 小时前 / N 天前 / yyyy-MM-dd」，与仓库里其它相对时间的口径一致。 */
private fun relativeTimeLabel(
    resources: android.content.res.Resources,
    nowMs: Long,
    epochMs: Long,
): String {
    val elapsedMs = (nowMs - epochMs).coerceAtLeast(0L)
    return when {
        elapsedMs < MINUTE_MS -> resources.getString(R.string.clipboard_preview_time_just_now)
        elapsedMs < HOUR_MS -> {
            val minutes = (elapsedMs / MINUTE_MS).toInt()
            resources.getQuantityString(
                R.plurals.clipboard_preview_time_minutes_ago, minutes, minutes,
            )
        }
        elapsedMs < DAY_MS -> {
            val hours = (elapsedMs / HOUR_MS).toInt()
            resources.getQuantityString(
                R.plurals.clipboard_preview_time_hours_ago, hours, hours,
            )
        }
        elapsedMs < WEEK_MS -> {
            val days = (elapsedMs / DAY_MS).toInt()
            resources.getQuantityString(
                R.plurals.clipboard_preview_time_days_ago, days, days,
            )
        }
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochMs))
    }
}
