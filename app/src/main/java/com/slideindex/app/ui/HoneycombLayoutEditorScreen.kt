package com.slideindex.app.ui

import top.yukonga.miuix.kmp.basic.SmallTitle
/*
 * Portions derived from FanFreeform / Hyper手势 (https://github.com/oxohang/FanFreeform)
 * Licensed under GPL-3.0. Modified for com.slideindex.app.
 */

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.data.AppInfo
import com.slideindex.app.launcher.HoneycombLauncherCodec
import com.slideindex.app.launcher.QuickLauncherItem
import com.slideindex.app.launcher.QuickLauncherItemCodec
import com.slideindex.app.launcher.showsMacroBadge
import com.slideindex.app.launcher.showsShellCommandBadge
import com.slideindex.app.launcher.showsShortcutBadge
import com.slideindex.app.overlay.HoneycombGeometry
import com.slideindex.app.overlay.drawCloneBadge
import com.slideindex.app.overlay.drawMacroBadge
import com.slideindex.app.overlay.drawShellCommandBadge
import com.slideindex.app.overlay.drawShortcutBadge
import com.slideindex.app.overlay.layout.FvIconShape
import com.slideindex.app.settings.HoneycombDisplaySettings
import com.slideindex.app.ui.compose.rememberAppRepository
import com.slideindex.app.ui.honeycomb.liveArrangement
import com.slideindex.app.ui.honeycomb.tidyHoneycomb
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.util.QuickLauncherIconResolver
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min


/** 预览卡最多放大到真机尺寸的多少倍（编辑预览比真机略大更好按、更容易看清）。 */
private const val PreviewMaxZoom = 1.4f

private val PreviewBackground = Color(0xFF15161B)
private val IconPlateColor = Color(0xFF272930)
private val SlotStrokeColor = Color(0x66FFFFFF)
private val PreviewHintColor = Color(0xB3FFFFFF)
private val DeleteZoneIdleColor = Color(0x44FFFFFF)
private val DeleteZoneActiveColor = Color(0xCCE53935)
private val DeleteZoneIconIdleColor = Color(0xB3FFFFFF)
private val DeleteZoneIconActiveColor = Color.White

private data class HoneycombPreviewLayout(
    val width: Float,
    val height: Float,
    val center: Offset,
    /** 1 个 pitch（图标大小 + 间距）对应多少屏幕像素；世界坐标单位就是 pitch。 */
    val pixelsPerPitch: Float,
    val iconRadius: Float,
    /** 当前视野半径（单位 pitch）：拖动落位不能超过它，否则就得改缩放。 */
    val worldRadius: Float,
) {
    fun toScreen(x: Float, y: Float): Offset =
        Offset(center.x + x * pixelsPerPitch, center.y + y * pixelsPerPitch)

    fun toWorld(position: Offset): Offset =
        Offset((position.x - center.x) / pixelsPerPitch, (position.y - center.y) / pixelsPerPitch)
}

@Composable
fun HoneycombLauncherItemsSection(
    items: List<QuickLauncherItem>,
    display: HoneycombDisplaySettings,
    appsByPackage: Map<String, AppInfo>,
    onItemsChange: (List<QuickLauncherItem>) -> Unit,
    onAdd: () -> Unit,
    onInteractionActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    nestedScrollEnabled: Boolean = true,
    descriptionResId: Int = R.string.honeycomb_launcher_editor_desc,
    showSectionHeader: Boolean = true,
    activityShortcuts: List<com.slideindex.app.activity.ActivityShortcut> = emptyList(),
    shellCommands: List<com.slideindex.app.shell.ShellCommand> = emptyList(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    var editing by remember { mutableStateOf(false) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragFinger by remember { mutableStateOf(Offset.Zero) }
    var dragTargets by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var deleteZoneActive by remember { mutableStateOf(false) }
    /** 每次「整理」+1：让预览视野重新按内容适配一次。 */
    var refitTick by remember { mutableIntStateOf(0) }
    val previewHeight = 360.dp
    val touchSlop = remember(context) {
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    }
    // 本地即时态：松手/删除/整理先更新界面，再异步落库；等设置回传后同步。
    // 这样不会出现"松手先弹回旧位置、几百毫秒后再跳到新位置"的抖动。
    var localItems by remember { mutableStateOf(items) }
    LaunchedEffect(items) { localItems = items }
    val itemKeys = remember(localItems) { honeycombItemKeys(localItems) }
    val iconBitmaps = remember { mutableStateMapOf<String, ImageBitmap?>() }
    LaunchedEffect(appsByPackage, activityShortcuts, shellCommands) {
        iconBitmaps.clear()
    }
    LaunchedEffect(itemKeys, appsByPackage, activityShortcuts, shellCommands) {
        val valid = itemKeys.toSet()
        iconBitmaps.keys.toList().filterNot { it in valid }.forEach { iconBitmaps.remove(it) }
        val itemsByKey = itemKeys.zip(localItems).toMap()
        val missing = itemsByKey.keys.filterNot { iconBitmaps.containsKey(it) }
        if (missing.isEmpty()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            missing.associateWith { key ->
                QuickLauncherIconResolver.iconBitmap(
                    itemsByKey.getValue(key),
                    appsByPackage,
                    192,
                    context,
                    activityShortcuts = activityShortcuts,
                    shellCommands = shellCommands,
                    // 编辑页固定画圆形底，底板也用圆形，避免圆形底上出现方圆「雾」块
                    fvShape = FvIconShape.CIRCLE,
                )?.asImageBitmap()
            }
        }
        iconBitmaps.putAll(loaded)
    }
    val scrollState = rememberScrollState()
    val interactionActive = editing || dragIndex >= 0

    LaunchedEffect(interactionActive) {
        onInteractionActiveChange(interactionActive)
    }

    Column(
        modifier = modifier
            .then(
                if (nestedScrollEnabled) {
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, enabled = !interactionActive)
                } else {
                    Modifier.fillMaxWidth()
                },
            )
            .padding(
                horizontal = if (showSectionHeader) 20.dp else 12.dp,
                vertical = if (showSectionHeader) 12.dp else 8.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (showSectionHeader) {
            Text(
                text = stringResource(descriptionResId),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SmallTitle(
                text = stringResource(R.string.honeycomb_layout_editor_title),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.honeycomb_layout_editor_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight)
                        .clip(RoundedCornerShape(16.dp))
                        .background(PreviewBackground),
                ) {
                    val contentRadius = remember(localItems) {
                        localItems.asSequence()
                            .filter { it.hasPosition }
                            .maxOfOrNull { hypot(it.posX.toDouble(), it.posY.toDouble()) }
                            ?.toFloat() ?: 0f
                    }
                    val fittedWorldRadius = remember(contentRadius) { fitWorldRadius(contentRadius) }
                    // 视野只在「进页面 / 增删图标 / 点整理」时重新适配，普通拖动不再改缩放：
                    // 否则拖一个图标到外侧，整块都会缩小，看起来像 bug。
                    var worldRadius by remember { mutableFloatStateOf(fittedWorldRadius) }
                    var appliedFitKey by remember { mutableStateOf(-1 to -1) }
                    LaunchedEffect(localItems.size, refitTick, fittedWorldRadius) {
                        val key = localItems.size to refitTick
                        if (key != appliedFitKey || worldRadius <= 0f) {
                            worldRadius = fittedWorldRadius
                            appliedFitKey = key
                        }
                    }
                    // 拖动里把视野撑大时走动画，避免整块瞬间跳一下。
                    val animatedWorldRadius by animateFloatAsState(
                        targetValue = worldRadius,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f),
                        label = "honeycombWorldRadius",
                    )
                    val layout = remember(
                        maxWidth,
                        maxHeight,
                        display.iconSizeDp,
                        display.spacingDp,
                        density.density,
                        animatedWorldRadius,
                    ) {
                        computePreviewLayout(
                            width = with(density) { maxWidth.toPx() },
                            height = with(density) { maxHeight.toPx() },
                            iconSizeDp = display.iconSizeDp,
                            spacingDp = display.spacingDp,
                            density = density.density,
                            worldRadius = animatedWorldRadius,
                        )
                    }
                    HoneycombLayoutPreview(
                        items = localItems,
                        itemKeys = itemKeys,
                        iconBitmaps = iconBitmaps,
                        shellCommands = shellCommands,
                        editing = editing,
                        dragIndex = dragIndex,
                        dragFinger = dragFinger,
                        dragTargets = dragTargets,
                        deleteZoneActive = deleteZoneActive,
                        previewLayout = layout,
                        touchSlop = touchSlop,
                        onDragStateChange = { nextDragIndex, nextFinger, nextTargets, nextDeleteZoneActive ->
                            dragIndex = nextDragIndex
                            dragFinger = nextFinger
                            dragTargets = nextTargets
                            deleteZoneActive = nextDeleteZoneActive
                        },
                        onDrop = { _, targets ->
                            // 松手时把"让位后"的整盘坐标一起落下：被挤开的图标就停在让开的位置。
                            if (targets.size == localItems.size) {
                                val next = localItems.mapIndexed { itemIndex, item ->
                                    val target = targets[itemIndex]
                                    item.copy(posX = target.x, posY = target.y)
                                }
                                localItems = next
                                onItemsChange(next)
                            }
                        },
                        onDelete = { index ->
                            val next = localItems.filterIndexed { itemIndex, _ -> itemIndex != index }
                            localItems = next
                            onItemsChange(next)
                        },
                        onLongPressHaptic = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        },
                        onSlotTickHaptic = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        },
                        onDeleteHaptic = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        },
                    )
                    if (localItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.honeycomb_layout_editor_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = PreviewHintColor,
                            )
                        }
                    }
                }
                HoneycombEditorActionsRow(
                    editMode = editing,
                    onAdd = onAdd,
                    onTidy = {
                        // 一键把当前视觉顺序压成环形紧凑布局，补掉删除留下的缺口；顺带重新适配视野。
                        val next = tidyHoneycomb(localItems)
                        localItems = next
                        onItemsChange(next)
                        refitTick++
                    },
                    onToggleEdit = {
                        val leavingEdit = editing
                        editing = !editing
                        if (leavingEdit) {
                            dragIndex = -1
                            dragFinger = Offset.Zero
                            dragTargets = emptyList()
                            deleteZoneActive = false
                            // 点「完成」时强制再提交一次当前列表，避免仅本地预览未落盘�?
                            onItemsChange(localItems)
                        }
                    },
                )
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HoneycombLayoutEditorScreen(
    items: List<QuickLauncherItem>,
    display: HoneycombDisplaySettings,
    onBack: () -> Unit,
    onItemsChange: (List<QuickLauncherItem>) -> Unit,
) {
    val appRepository = rememberAppRepository()
    var allApps by remember { mutableStateOf(appRepository.getCachedApps()) }
    val appsByPackage = remember(allApps) { allApps.associateBy { it.packageName } }

    LaunchedEffect(Unit) {
        allApps = appRepository.loadApps(force = false)
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.honeycomb_layout_editor_title),
        pageHint = stringResource(R.string.honeycomb_layout_editor_hint),
        onBack = onBack,
        scrollContent = false, modifier = Modifier.fillMaxSize(),
    ) {
        LazySettingsItem(key = "honeycomb-layout-editor-body", fillParentMaxSize = true) {
        HoneycombLauncherItemsSection(
            modifier = Modifier.fillMaxSize(),
            items = items,
            display = display,
            appsByPackage = appsByPackage,
            onItemsChange = onItemsChange,
            onAdd = {},
            onInteractionActiveChange = {},
            showSectionHeader = false,
        )
        }
    }
}

@Composable
private fun HoneycombEditorActionsRow(
    editMode: Boolean,
    onAdd: () -> Unit,
    onTidy: () -> Unit,
    onToggleEdit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HoneycombActionButton(onClick = onAdd) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.quick_launcher_add),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            HoneycombActionButton(onClick = onTidy) {
                Text(
                    text = stringResource(R.string.honeycomb_layout_editor_tidy),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            HoneycombActionButton(onClick = onToggleEdit, selected = editMode) {
                Text(
                    text = if (editMode) {
                        stringResource(R.string.honeycomb_layout_editor_done)
                    } else {
                        stringResource(R.string.honeycomb_layout_editor_edit)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun HoneycombActionButton(
    onClick: () -> Unit,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun HoneycombLayoutPreview(
    items: List<QuickLauncherItem>,
    itemKeys: List<String>,
    iconBitmaps: Map<String, ImageBitmap?>,
    shellCommands: List<com.slideindex.app.shell.ShellCommand>,
    editing: Boolean,
    dragIndex: Int,
    dragFinger: Offset,
    dragTargets: List<Offset>,
    deleteZoneActive: Boolean,
    previewLayout: HoneycombPreviewLayout,
    touchSlop: Float,
    onDragStateChange: (dragIndex: Int, finger: Offset, targets: List<Offset>, deleteZoneActive: Boolean) -> Unit,
    onDrop: (itemIndex: Int, targets: List<Offset>) -> Unit,
    onDelete: (itemIndex: Int) -> Unit,
    onLongPressHaptic: () -> Unit,
    onSlotTickHaptic: () -> Unit,
    onDeleteHaptic: () -> Unit,
) {
    val density = LocalDensity.current
    val densityValue = density.density
    val itemsState = rememberUpdatedState(items)
    val deleteZoneSize = 52.dp

    // 位置用"逐帧阻尼跟随"驱动：目标随时变也不会取消动画，手指一动邻居立刻开始滑。
    val targets = remember(items, dragIndex, dragTargets, deleteZoneActive) {
        if (dragIndex >= 0 && dragTargets.size == items.size && !deleteZoneActive) {
            dragTargets
        } else {
            items.map { if (it.hasPosition) Offset(it.posX, it.posY) else Offset.Zero }
        }
    }
    val targetsByKey = remember(itemKeys, targets) {
        val map = HashMap<String, Offset>(itemKeys.size)
        itemKeys.forEachIndexed { index, key ->
            targets.getOrNull(index)?.let { map[key] = it }
        }
        map
    }
    val latestTargets = rememberUpdatedState(targetsByKey)
    val currentPositions = remember { HashMap<String, Offset>() }
    val frameTick = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) {
                    0f
                } else {
                    ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                }
                lastNanos = now
                val targetsNow = latestTargets.value
                currentPositions.keys.toList().forEach { key ->
                    if (key !in targetsNow) currentPositions.remove(key)
                }
                if (dt <= 0f) {
                    targetsNow.forEach { (key, target) ->
                        if (key !in currentPositions) currentPositions[key] = target
                    }
                    return@withFrameNanos
                }
                val factor = 1f - exp(-16f * dt)
                var moved = false
                targetsNow.forEach { (key, target) ->
                    val current = currentPositions[key]
                    if (current == null) {
                        currentPositions[key] = target
                        moved = true
                    } else {
                        val delta = target - current
                        if (delta.getDistance() > 0.0015f) {
                            currentPositions[key] = current + delta * factor
                            moved = true
                        }
                    }
                }
                if (moved) frameTick.intValue++
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(editing, previewLayout, touchSlop) {
                if (!editing || itemsState.value.isEmpty()) return@pointerInput
                detectHoneycombLayoutDrag(
                    layout = previewLayout,
                    touchSlop = touchSlop,
                    density = densityValue,
                    itemAt = { position -> hitTestItem(itemsState.value, position, previewLayout) },
                    liveTargets = { itemIndex, world ->
                        liveArrangement(
                            items = itemsState.value,
                            dragIndex = itemIndex,
                            dragX = world.x,
                            dragY = world.y,
                            maxRadius = dragPlacementRadius(previewLayout),
                        )
                    },
                    onDragStateChange = onDragStateChange,
                    onDrop = onDrop,
                    onDelete = { index ->
                        onDeleteHaptic()
                        onDelete(index)
                    },
                    onLongPressHaptic = onLongPressHaptic,
                    onSlotTickHaptic = onSlotTickHaptic,
                    onDeleteZoneTickHaptic = onSlotTickHaptic,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 订阅逐帧位置更新：位置是普通 HashMap，靠这个 tick 触发重绘。
            frameTick.intValue
            val layout = previewLayout

            val slotStroke = Stroke(width = 1.5f * densityValue)

            // 位置来自条目自己的坐标 + 逐帧阻尼跟随：拖动时邻居立刻滑开，落位/整理也会滑过去。
            items.forEachIndexed { index, item ->
                if (!item.hasPosition) return@forEachIndexed
                val key = itemKeys.getOrNull(index) ?: return@forEachIndexed
                val target = targets.getOrNull(index) ?: return@forEachIndexed
                val position = currentPositions[key] ?: target
                val center = layout.toScreen(position.x, position.y)

                if (editing) {
                    drawCircle(
                        color = SlotStrokeColor,
                        radius = layout.iconRadius + 4f * densityValue,
                        center = center,
                        style = slotStroke,
                    )
                }
                if (index == dragIndex) return@forEachIndexed
                drawHoneycombIcon(
                    bitmap = iconBitmaps[key],
                    center = center,
                    radius = layout.iconRadius,
                    densityValue = densityValue,
                    showShortcutBadge = item.showsShortcutBadge(),
                    showShellCommandBadge = !item.showsShortcutBadge() &&
                        item.showsShellCommandBadge(shellCommands),
                    showMacroBadge = item.showsMacroBadge(),
                    isClone = item.appTarget?.isClone == true,
                )
            }

            if (dragIndex in items.indices) {
                val item = items[dragIndex]
                val key = itemKeys.getOrNull(dragIndex)
                drawHoneycombIcon(
                    bitmap = key?.let { iconBitmaps[it] },
                    center = dragFinger,
                    radius = layout.iconRadius * 1.12f,
                    alpha = 0.92f,
                    densityValue = densityValue,
                    showShortcutBadge = item.showsShortcutBadge(),
                    showShellCommandBadge = !item.showsShortcutBadge() &&
                        item.showsShellCommandBadge(shellCommands),
                    showMacroBadge = item.showsMacroBadge(),
                    isClone = item.appTarget?.isClone == true,
                )
            }
        }

        if (dragIndex >= 0) {
            val zoneBackground = if (deleteZoneActive) DeleteZoneActiveColor else DeleteZoneIdleColor
            val iconTint = if (deleteZoneActive) DeleteZoneIconActiveColor else DeleteZoneIconIdleColor
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .size(deleteZoneSize)
                    .clip(CircleShape)
                    .background(zoneBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.honeycomb_layout_editor_delete_zone),
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** 手指下面命中的条目（按图标半径放大一点，好按）。 */
private fun hitTestItem(
    items: List<QuickLauncherItem>,
    position: Offset,
    layout: HoneycombPreviewLayout,
): Int {
    val radius = layout.iconRadius * 1.35f
    var best = -1
    var bestDistance = radius * radius
    items.forEachIndexed { index, item ->
        if (!item.hasPosition) return@forEachIndexed
        val center = layout.toScreen(item.posX, item.posY)
        val dx = position.x - center.x
        val dy = position.y - center.y
        val distance = dx * dx + dy * dy
        if (distance <= bestDistance) {
            bestDistance = distance
            best = index
        }
    }
    return best
}

/** 条目身份键：同一张图/同一个动作重复出现时加序号，保证缓存键稳定且唯一。 */
private fun honeycombItemKeys(items: List<QuickLauncherItem>): List<String> {
    val counts = HashMap<String, Int>(items.size)
    return items.map { item ->
        val base = QuickLauncherItemCodec.encode(item)
        val ordinal = counts[base] ?: 0
        counts[base] = ordinal + 1
        if (ordinal == 0) base else "$base#$ordinal"
    }
}


/** 由内容最远半径推视野半径：+0.25 pitch 留边、量化到 0.5 一档、夹在 1.8~4.6。 */
private fun fitWorldRadius(contentRadius: Float): Float {
    val padded = contentRadius + 0.25f
    val quantized = ceil(padded / 0.5f) * 0.5f
    return quantized.coerceIn(1.8f, HoneycombLauncherCodec.MAX_RADIUS + 0.6f)
}

private fun computePreviewLayout(
    width: Float,
    height: Float,
    iconSizeDp: Int,
    spacingDp: Int,
    density: Float,
    worldRadius: Float,
): HoneycombPreviewLayout {
    val pitchPx = HoneycombGeometry.pitchPx(iconSizeDp.toFloat(), spacingDp.toFloat(), density)
    // 视野按当前内容自适应（worldRadius 由调用方算好），所以小簇不会被压小、大簇也不会溢出。
    val fitPerPitch = min(
        (width - 16f * density) / (worldRadius * 2f),
        (height - 16f * density) / (worldRadius * 2f),
    )
    val pixelsPerPitch = min(pitchPx * PreviewMaxZoom, max(1f, fitPerPitch))
    val scale = if (pitchPx > 0f) pixelsPerPitch / pitchPx else 1f
    return HoneycombPreviewLayout(
        width = width,
        height = height,
        center = Offset(width * 0.5f, height * 0.5f),
        pixelsPerPitch = pixelsPerPitch,
        iconRadius = iconSizeDp * density * 0.5f * scale,
        worldRadius = worldRadius,
    )
}

/** 拖动落位的最大半径：视野内再留出一个图标半径，保证拖不到卡片外。 */
private fun dragPlacementRadius(layout: HoneycombPreviewLayout): Float {
    val iconRadiusPitch = if (layout.pixelsPerPitch > 0f) {
        layout.iconRadius / layout.pixelsPerPitch
    } else {
        0.4f
    }
    return (layout.worldRadius - iconRadiusPitch - 0.05f).coerceAtLeast(1.0f)
}

private fun deleteZoneBounds(width: Float, height: Float, density: Float): Rect {
    val margin = 16f * density
    val size = 52f * density
    return Rect(
        left = margin,
        top = height - margin - size,
        right = margin + size,
        bottom = height - margin,
    )
}

private fun isInDeleteZone(position: Offset, width: Float, height: Float, density: Float): Boolean =
    deleteZoneBounds(width, height, density).contains(position)

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectHoneycombLayoutDrag(
    layout: HoneycombPreviewLayout,
    touchSlop: Float,
    density: Float,
    itemAt: (Offset) -> Int,
    liveTargets: (itemIndex: Int, world: Offset) -> List<Offset>,
    onDragStateChange: (dragIndex: Int, finger: Offset, targets: List<Offset>, deleteZoneActive: Boolean) -> Unit,
    onDrop: (itemIndex: Int, targets: List<Offset>) -> Unit,
    onDelete: (itemIndex: Int) -> Unit,
    onLongPressHaptic: () -> Unit,
    onSlotTickHaptic: () -> Unit,
    onDeleteZoneTickHaptic: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val downIndex = itemAt(down.position)
        if (downIndex < 0) return@awaitEachGesture

        val downPosition = down.position
        var dragIndex = -1
        var dragFinger = downPosition
        var dragTargets = emptyList<Offset>()
        var deleteZoneActive = false

        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                if (!change.pressed) {
                    if (dragIndex >= 0) {
                        if (isInDeleteZone(change.position, layout.width, layout.height, density)) {
                            onDelete(dragIndex)
                        } else {
                            onDrop(dragIndex, dragTargets)
                        }
                    }
                    break
                }

                dragFinger = change.position

                if (dragIndex < 0) {
                    // 编辑模式已禁用页面/卡片滚动，不存在抢手势：移动超过 touchSlop 直接开拖，不再长按等待。
                    if ((change.position - downPosition).getDistance() > touchSlop) {
                        dragIndex = downIndex
                        dragTargets = liveTargets(downIndex, layout.toWorld(dragFinger))
                        onLongPressHaptic()
                        onDragStateChange(dragIndex, dragFinger, dragTargets, false)
                    }
                } else {
                    change.consume()
                    val overDelete = isInDeleteZone(change.position, layout.width, layout.height, density)
                    if (overDelete != deleteZoneActive) {
                        deleteZoneActive = overDelete
                        if (overDelete) onDeleteZoneTickHaptic()
                    }
                    if (!overDelete) {
                        val next = liveTargets(dragIndex, layout.toWorld(change.position))
                        val previous = dragTargets.getOrNull(dragIndex)
                        val current = next.getOrNull(dragIndex)
                        if (previous != null && current != null && (current - previous).getDistance() > 0.25f) {
                            onSlotTickHaptic()
                        }
                        dragTargets = next
                    }
                    onDragStateChange(dragIndex, dragFinger, dragTargets, deleteZoneActive)
                }
            }
        } finally {
            onDragStateChange(-1, Offset.Zero, emptyList(), false)
        }
    }
}

private fun DrawScope.drawHoneycombIcon(
    bitmap: ImageBitmap?,
    center: Offset,
    radius: Float,
    densityValue: Float,
    alpha: Float = 1f,
    showShortcutBadge: Boolean = false,
    showShellCommandBadge: Boolean = false,
    showMacroBadge: Boolean = false,
    isClone: Boolean = false,
) {
    drawCircle(color = IconPlateColor, radius = radius, center = center, alpha = alpha)
    if (bitmap != null) {
        val inset = radius * 0.10f
        val iconSize = ((radius - inset) * 2f).toInt().coerceAtLeast(1)
        val topLeft = Offset(center.x - radius + inset, center.y - radius + inset)
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
            dstSize = IntSize(iconSize, iconSize),
            alpha = alpha,
        )
    }
    if (showShortcutBadge) {
        drawShortcutBadge(
            iconCenterX = center.x,
            iconCenterY = center.y,
            iconDiameter = radius * 2f,
            alpha = alpha,
            density = densityValue,
        )
    } else if (showShellCommandBadge) {
        drawShellCommandBadge(
            iconCenterX = center.x,
            iconCenterY = center.y,
            iconDiameter = radius * 2f,
            alpha = alpha,
            density = densityValue,
        )
    } else if (showMacroBadge) {
        drawMacroBadge(
            iconCenterX = center.x,
            iconCenterY = center.y,
            iconDiameter = radius * 2f,
            alpha = alpha,
            density = densityValue,
        )
    }
    if (isClone) {
        // 蜂窝图标是圆形：黄点必须走 45° 圆内安全位
        drawCloneBadge(
            iconCenterX = center.x,
            iconCenterY = center.y,
            iconSize = radius * 2f,
            circular = true,
            alpha = alpha,
            density = densityValue,
        )
    }
}
