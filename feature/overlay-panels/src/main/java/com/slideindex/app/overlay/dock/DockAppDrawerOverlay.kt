package com.slideindex.app.overlay.dock

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.overlay.OverlayCompose
import com.slideindex.app.overlay.OverlayComposeOwner
import com.slideindex.app.overlay.OverlayWindowTypes
import com.slideindex.app.overlay.panels.R
import com.slideindex.app.settings.DockSettingsStore
import com.slideindex.app.util.PinyinHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class DrawerAppItem(
    val packageName: String,
    val label: String,
    val letter: Char,
    val pinyinFirst: String,
    val pinyinFull: String,
)

private sealed interface DrawerGridEntry {
    val key: String

    data class Header(val letter: Char) : DrawerGridEntry {
        override val key: String = "hdr:$letter"
    }

    data class App(val item: DrawerAppItem) : DrawerGridEntry {
        override val key: String = "app:${item.packageName}"
    }
}

/**
 * 悬浮应用抽屉面板：参照 T9 启动器按拼音首字母分组，配备左右双侧字母索引条与快捷搜索。
 */
object DockAppDrawerOverlay {
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var composeOwner: OverlayComposeOwner? = null
    private var isShowingState by mutableStateOf(false)
    private var pendingAnchorScreen: Offset? = null
    private var activeAnchorState by mutableStateOf<Offset?>(null)
    private var hostHapticEnabled: Boolean = true

    val isShowing: Boolean
        get() = rootContainer != null && isShowingState

    /** 记录下一次展开/收起对齐的触发图标屏幕坐标（与文件夹弹窗锚点飞出同源）。 */
    fun setPendingAnchor(screenX: Float, screenY: Float) {
        pendingAnchorScreen = Offset(screenX, screenY)
    }

    fun toggle(
        context: Context,
        hapticEnabled: Boolean = true,
        onLaunchApp: (packageName: String, freeWindow: Boolean) -> Unit,
    ) {
        if (isShowing) {
            dismiss()
        } else {
            show(context, hapticEnabled = hapticEnabled, onLaunchApp = onLaunchApp)
        }
    }

    fun show(
        context: Context,
        hapticEnabled: Boolean = true,
        onLaunchApp: (packageName: String, freeWindow: Boolean) -> Unit,
    ) {
        hostHapticEnabled = hapticEnabled
        val anchor = pendingAnchorScreen
        pendingAnchorScreen = null
        if (rootContainer != null) {
            if (anchor != null) activeAnchorState = anchor
            isShowingState = true
            return
        }
        activeAnchorState = anchor
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val windowType = OverlayWindowTypes.overlayWindowType(context)
        val themedCtx = OverlayCompose.themedContext(context)
        val owner = OverlayComposeOwner()

        val cv = OverlayCompose.createComposeView(themedCtx, owner).apply {
            setContent {
                DockAppDrawerContent(
                    visible = isShowingState,
                    anchorScreen = activeAnchorState,
                    isHapticEnabled = {
                        hostHapticEnabled && DockSettingsStore.read(context).dockHapticEnabled
                    },
                    onDismiss = { dismiss() },
                    onExitComplete = {
                        if (!isShowingState) destroyWindow()
                    },
                    onLaunchApp = { pkg, freeWindow ->
                        dismiss()
                        onLaunchApp(pkg, freeWindow)
                    },
                )
            }
        }

        val root = object : FrameLayout(themedCtx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    dismiss()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            OverlayCompose.bindOwners(this, owner)
            isFocusableInTouchMode = true
            requestFocus()
            addView(cv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            setTitle("XGestureDock:AppDrawer")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            OverlayWindowTypes.ensureNoBrightnessOverride(this)
        }

        runCatching {
            wm.addView(root, params)
            windowManager = wm
            rootContainer = root
            composeView = cv
            composeOwner = owner
            isShowingState = true
        }.onFailure {
            runCatching { wm.removeViewImmediate(root) }
            OverlayCompose.teardownOverlayCompose(cv, owner)
        }
    }

    fun dismiss() {
        if (rootContainer == null) {
            isShowingState = false
            return
        }
        isShowingState = false
    }

    private fun destroyWindow() {
        val wm = windowManager
        val root = rootContainer
        val cv = composeView
        val owner = composeOwner
        isShowingState = false
        activeAnchorState = null
        windowManager = null
        rootContainer = null
        composeView = null
        composeOwner = null
        if (wm != null && root != null) {
            runCatching { wm.removeViewImmediate(root) }
        }
        OverlayCompose.teardownOverlayCompose(cv, owner)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockAppDrawerContent(
    visible: Boolean,
    anchorScreen: Offset?,
    isHapticEnabled: () -> Boolean,
    onDismiss: () -> Unit,
    onExitComplete: () -> Unit,
    onLaunchApp: (packageName: String, freeWindow: Boolean) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val config = remember { DockSettingsStore.read(context) }
    val isDark = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val palette = remember(config, isDark) { DockPalette.resolve(config, isDark) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val columns = if (isLandscape) 6 else 4

    var allApps by remember { mutableStateOf<List<DrawerAppItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var sortAscending by remember { mutableStateOf(true) }
    var activeIndexLetter by remember { mutableStateOf<Char?>(null) }

    LaunchedEffect(Unit) {
        val apps = withContext(Dispatchers.IO) {
            loadLaunchableApps(context)
        }
        allApps = apps
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            for (app in apps) {
                DockAppIconCache.load(appCtx, app.packageName)
            }
        }
    }

    val isSearching = query.isNotBlank()
    val (gridEntries, sectionLetters, sectionStartIndex) = remember(allApps, query, sortAscending) {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isNotEmpty()) {
            val matched = allApps.filter {
                it.label.lowercase(Locale.getDefault()).contains(q) ||
                    it.pinyinFirst.contains(q) ||
                    it.pinyinFull.contains(q) ||
                    it.packageName.lowercase(Locale.getDefault()).contains(q)
            }.map { DrawerGridEntry.App(it) }
            Triple(matched, emptyList<Char>(), emptyMap<Char, Int>())
        } else {
            val grouped = allApps.groupBy { it.letter }
            val keys = grouped.keys.sortedWith { a, b ->
                val cmp = when {
                    a == b -> 0
                    a == '#' -> 1
                    b == '#' -> -1
                    else -> a.compareTo(b)
                }
                if (sortAscending) cmp else -cmp
            }
            val list = ArrayList<DrawerGridEntry>(allApps.size + keys.size)
            val indexMap = HashMap<Char, Int>(keys.size)
            for (letter in keys) {
                indexMap[letter] = list.size
                list.add(DrawerGridEntry.Header(letter))
                grouped[letter].orEmpty().forEach { list.add(DrawerGridEntry.App(it)) }
            }
            Triple(list, keys, indexMap)
        }
    }

    val gridState = rememberLazyGridState()
    val onJumpToLetter: (Char) -> Unit = { letter ->
        if (activeIndexLetter != letter) {
            activeIndexLetter = letter
            if (isHapticEnabled()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val targetIdx = sectionStartIndex[letter]
        if (targetIdx != null) {
            scope.launch { gridState.scrollToItem(targetIdx) }
        }
    }

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            // 复用 Dock 文件夹展开/收起物理手感：欠阻尼轻弹展开，临界阻尼干脆收回原按钮锚点。
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 480f),
            )
        } else {
            animProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 620f),
            )
            onExitComplete()
        }
    }

    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    val p = animProgress.value
    val pClamped = p.coerceIn(0f, 1f)
    val panelAlpha = if (visible) {
        (pClamped / 0.42f).coerceIn(0f, 1f)
    } else {
        (pClamped / 0.55f).coerceIn(0f, 1f)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { stageSize = it }
            .background(Color.Black.copy(alpha = 0.24f * pClamped))
            .then(
                if (visible) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        val shape = RoundedCornerShape(22.dp)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val s = (0.34f + 0.66f * p).coerceAtLeast(0.08f)
                    scaleX = s
                    scaleY = s
                    val anchor = anchorScreen
                    if (anchor != null && stageSize.width > 0 && stageSize.height > 0) {
                        translationX = (anchor.x - stageSize.width * 0.5f) * (1f - p)
                        translationY = (anchor.y - stageSize.height * 0.5f) * (1f - p)
                    } else {
                        translationY = (1f - p) * 24.dp.toPx()
                    }
                    alpha = panelAlpha
                }
                .padding(horizontal = 14.dp, vertical = 42.dp)
                .widthIn(max = if (isLandscape) 600.dp else 420.dp)
                .heightIn(min = 280.dp, max = if (isLandscape) 350.dp else 560.dp)
                .fillMaxWidth()
                .clip(shape)
                .border(0.75.dp, palette.contentColor.copy(alpha = 0.14f), shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val tex = palette.textureId
                    if (tex != null) {
                        drawDockProceduralTexture(
                            textureId = tex,
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = 22.dp.toPx(),
                            alpha = palette.textureBgAlpha.coerceAtLeast(0.88f),
                        )
                    } else {
                        drawRect(color = palette.baseOpaque.copy(alpha = palette.solidBgAlpha.coerceAtLeast(0.90f)))
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 12.dp),
                ) {
                    // 顶部搜索与排序栏
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.contentColor.copy(alpha = 0.10f))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.contentColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.dock_app_drawer_search_hint),
                                    color = palette.contentColor.copy(alpha = 0.5f),
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = palette.contentColor,
                                    fontSize = 14.sp,
                                ),
                                cursorBrush = SolidColor(palette.contentColor),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = palette.contentColor.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { sortAscending = !sortAscending },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SortByAlpha,
                                contentDescription = null,
                                tint = palette.contentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (!isSearching && sectionLetters.isNotEmpty()) {
                                DrawerAlphabetSidebar(
                                    letters = sectionLetters,
                                    activeLetter = activeIndexLetter,
                                    textColor = palette.contentColor,
                                    onSelectLetter = onJumpToLetter,
                                    onRelease = { activeIndexLetter = null },
                                )
                            }

                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(
                                    items = gridEntries,
                                    key = { it.key },
                                    span = { entry ->
                                        when (entry) {
                                            is DrawerGridEntry.Header -> GridItemSpan(columns)
                                            is DrawerGridEntry.App -> GridItemSpan(1)
                                        }
                                    },
                                ) { entry ->
                                    when (entry) {
                                        is DrawerGridEntry.Header -> {
                                            Text(
                                                text = entry.letter.toString(),
                                                color = palette.contentColor.copy(alpha = 0.65f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        is DrawerGridEntry.App -> {
                                            val app = entry.item
                                            Column(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .combinedClickable(
                                                        onClick = { onLaunchApp(app.packageName, false) },
                                                        onLongClick = {
                                                            if (isHapticEnabled()) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            }
                                                            onLaunchApp(app.packageName, true)
                                                        },
                                                    )
                                                    .padding(vertical = 5.dp, horizontal = 2.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                DockAppIconImage(
                                                    packageName = app.packageName,
                                                    sizeDp = 44.dp,
                                                    cornerRadiusDp = 11.dp,
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = app.label,
                                                    color = palette.contentColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isSearching && sectionLetters.isNotEmpty()) {
                                DrawerAlphabetSidebar(
                                    letters = sectionLetters,
                                    activeLetter = activeIndexLetter,
                                    textColor = palette.contentColor,
                                    onSelectLetter = onJumpToLetter,
                                    onRelease = { activeIndexLetter = null },
                                )
                            }
                        }

                        // 索引拖动时的中央大字母提示
                        activeIndexLetter?.let { letter ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(palette.baseOpaque.copy(alpha = 0.92f))
                                    .border(1.dp, palette.contentColor.copy(alpha = 0.25f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = letter.toString(),
                                    color = palette.contentColor,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
    }
}

@Composable
private fun DrawerAlphabetSidebar(
    letters: List<Char>,
    activeLetter: Char?,
    textColor: Color,
    onSelectLetter: (Char) -> Unit,
    onRelease: () -> Unit,
) {
    var heightPx by remember { mutableIntStateOf(1) }
    val pickLetterAtY: (Float) -> Unit = { y ->
        if (letters.isNotEmpty() && heightPx > 0) {
            val idx = ((y / heightPx) * letters.size).toInt().coerceIn(0, letters.lastIndex)
            onSelectLetter(letters[idx])
        }
    }
    Column(
        modifier = Modifier
            .width(20.dp)
            .fillMaxHeight()
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(letters) {
                detectTapGestures(
                    onPress = { offset ->
                        pickLetterAtY(offset.y)
                        tryAwaitRelease()
                        onRelease()
                    },
                )
            }
            .pointerInput(letters) {
                detectDragGestures(
                    onDragStart = { offset -> pickLetterAtY(offset.y) },
                    onDrag = { change, _ ->
                        change.consume()
                        pickLetterAtY(change.position.y)
                    },
                    onDragEnd = onRelease,
                    onDragCancel = onRelease,
                )
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        letters.forEach { letter ->
            val selected = letter == activeLetter
            Text(
                text = letter.toString(),
                color = if (selected) textColor else textColor.copy(alpha = 0.55f),
                fontSize = if (selected) 11.sp else 9.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

private fun loadLaunchableApps(context: Context): List<DrawerAppItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }
    val seen = HashSet<String>(resolved.size)
    return resolved.mapNotNull { ri ->
        val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
        if (!seen.add(pkg)) return@mapNotNull null
        val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
        DrawerAppItem(
            packageName = pkg,
            label = label,
            letter = PinyinHelper.firstLetter(label),
            pinyinFirst = PinyinHelper.initialKey(label),
            pinyinFull = PinyinHelper.sortKey(label),
        )
    }.sortedWith { a, b ->
        when {
            a.letter != b.letter -> when {
                a.letter == '#' -> 1
                b.letter == '#' -> -1
                else -> a.letter.compareTo(b.letter)
            }
            else -> a.pinyinFull.compareTo(b.pinyinFull)
        }
    }
}
