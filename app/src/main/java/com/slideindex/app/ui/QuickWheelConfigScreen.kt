package com.slideindex.app.ui

import com.slideindex.app.ui.miuix.MiuixSwitchRow
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownItem
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixGlassDropdownMenu
import com.slideindex.app.ui.miuix.MiuixGlassDropdownPreference
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.overlay.layout.QuickWheelLayoutEngine
import com.slideindex.app.overlay.layout.QuickWheelOpenAnimation
import com.slideindex.app.overlay.layout.QuickWheelShape
import com.slideindex.app.overlay.layout.QuickWheelStyleSpec
import com.slideindex.app.overlay.quickwheel.QuickWheelBackdropDim
import com.slideindex.app.overlay.quickwheel.QuickWheelHintPrefs
import com.slideindex.app.overlay.quickwheel.QuickWheelOverlayWindow
import com.slideindex.app.overlay.quickwheel.QUICK_WHEEL_BACKDROP_PADDING_DP
import com.slideindex.app.overlay.quickwheel.backdropRegion
import com.slideindex.app.settings.QuickWheel
import com.slideindex.app.settings.QuickWheelBackdropScope
import com.slideindex.app.settings.QuickWheelCodec
import com.slideindex.app.settings.withSectorToggled
import com.slideindex.app.ui.miuix.MiuixColorPickerDialog
import com.slideindex.app.ui.miuix.MiuixSettingsScreenScaffold
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingsCardRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsGroupedRowBackground
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlin.math.hypot
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent

private enum class QuickWheelStyleLevel { PRIMARY, SECONDARY }

/**
 * 调二级外观参数时，圆形样本二级的容器个数。
 *
 * 取 6：格位是从跨度起点开始排的，6 个正好关于水平轴对称（扇形），最容易看清半径 / 尺寸 /
 * 圆角 / 间距；取 4 会挤在一侧，取 12 则铺满整圈、偏拥挤。
 */
private const val PREVIEW_SECONDARY_CIRCLE_SLOTS = 6

/** 外观参数（形态 / 样式）控件被触摸时的回调，由配置页注入。 */
private val LocalQuickWheelAppearanceInteract = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * 配置页草稿的持久化器。
 *
 * 必须能被保存：跳到「容器编辑子页」再返回时页面重组，普通 remember 会重建，
 * 不保存就会把刚调好的参数丢掉。
 *
 * 只存"本页可改的元数据"（名称 / 长按时间 / 形态 / 扇区 / 两套样式 / 背景模糊与遮罩 /
 * 呼出动画）——正好是 [QuickWheelCodec.encodeEntry] 的口径；容器相关字段不参与草稿，
 * 所以不需要存 slots。
 */
private val QuickWheelDraftSaver: Saver<QuickWheel, String> = Saver(
    save = { wheel -> QuickWheelCodec.encodeEntry(wheel) },
    restore = { raw -> QuickWheelCodec.decodeEntry(raw) },
)

/**
 * 页面 2：轮盘配置页。
 *
 * - 不预留常驻预览区；**只有开始调整外观参数时才浮出实时预览**，点轮盘外的空白区即收起
 *   （预览层吞掉触摸，不会穿透到底下的设置项）
 *   （该次按下仍照常操作下方控件，不会被打断）；
 * - 「轮盘预览」以真实浮层呼出（可执行动作试玩）；
 * - 「轮盘功能设置」以悬浮编辑层叠加在本页之上；
 * - **草稿模式**：本页改的字段（名称 / 长按时间 / 形态 / 扇区 / 两套样式）先只进 [draft]，
 *   右上「保存」才写回设置；带着未保存改动返回会先弹窗确认（保存后退出 / 直接退出）；
 * - 容器相关（编辑层增删排序、容器编辑子页）仍**立即写回**设置，因此 [effective] 的
 *   `slots` / `centerSlot` 永远取设置里的最新值——否则从容器编辑页返回时旧草稿会把
 *   那边刚保存的改动覆盖掉（同步 / 交换会"看似无效"）。
 * - 系统返回按「确认弹窗 → 编辑层 → 实时预览 → 轮盘预览浮层 → 未保存确认 → 退出本页」逐层处理。
 */
@Composable
fun QuickWheelConfigScreen(
    settingsWheel: QuickWheel,
    onBack: () -> Unit,
    onPatch: (QuickWheel) -> Unit,
    onPreview: (QuickWheel) -> Unit,
    onOpenSlot: (String) -> Unit,
    /** 点「+」或空容器（空白占位 / 空中心）：直接进动作选择，跳过空的编辑页。 */
    onOpenActionPick: (String) -> Unit = onOpenSlot,
    /**
     * 本次会话里刚新建、还没保存过的轮盘。
     *
     * 把"未保存"直接算进 `dirty`：即使一个字没改，退出也会先问"保存后退出 / 直接退出"，
     * 而不是静默丢弃（未保存退出时由导航层把这个轮盘删掉）。
     */
    isNewWheel: Boolean = false,
) {
    // 草稿：只承载本页可改的字段；容器字段一律忽略（见上方注释），不参与草稿。
    // 用 rememberSaveable：容器编辑子页往返后仍保留未保存的改动（见 QuickWheelDraftSaver）。
    var draft by rememberSaveable(settingsWheel.id, stateSaver = QuickWheelDraftSaver) {
        mutableStateOf(settingsWheel)
    }
    // 设置最新值 + 本页草稿。normalized() 让 primaryStyle / secondaryStyle 始终等于
    // "当前形态"那一套，切换形态后下方参数项立刻正确（否则会短暂沿用另一形态的样式）。
    val effective = remember(settingsWheel, draft) {
        settingsWheel.copy(
            name = draft.name,
            longPressMs = draft.longPressMs,
            // ⚠️ 背景模糊 / 色调 / 浓度同样属于本页草稿：不并进来的话滑条会"拖不动"、
            // 颜色点了没反应（UI 读的都是 effective，value 一直是设置里的旧值），
            // 并且 dirty 检测不到、保存时也会被静默丢掉。
            backdropBlurDp = draft.backdropBlurDp,
            backdropDimPercent = draft.backdropDimPercent,
            backdropDimColorArgb = draft.backdropDimColorArgb,
            backdropBlurScope = draft.backdropBlurScope,
            backdropDimScope = draft.backdropDimScope,
            backdropFeatherDp = draft.backdropFeatherDp,
            hideSecondaryDots = draft.hideSecondaryDots,
            primaryDimPercent = draft.primaryDimPercent,
            // ⚠️ 动画效果 / 速度同理：不并进 effective 的话下拉与滑条都会"点了没反应、拖动被弹回"，
            // dirty 检测不到 → 保存时被静默丢掉。
            openAnimation = draft.openAnimation,
            animationSpeedPercent = draft.animationSpeedPercent,
            primaryShape = draft.primaryShape,
            secondaryShape = draft.secondaryShape,
            sectorMask = draft.sectorMask,
            primaryStyle = draft.primaryStyle,
            secondaryStyle = draft.secondaryStyle,
            primaryCircleStyle = draft.primaryCircleStyle,
            primaryRectStyle = draft.primaryRectStyle,
            secondaryCircleStyle = draft.secondaryCircleStyle,
            secondaryRectStyle = draft.secondaryRectStyle,
        ).normalized()
    }
    // ⚠️ 本页后续一律用 `wheel`（= 设置最新值 + 本页草稿），避免到处写 effective。
    val wheel = effective
    val normalizedSettings = remember(settingsWheel) { settingsWheel.normalized() }
    // 有未保存的改动。用 normalized() 比较，避免编解码规范化造成"永远显示未保存"。
    // 新建的轮盘本身就算"待保存"：一个字没改，退出也要先问（由导航层在未保存退出时删除它）。
    val dirty = isNewWheel || effective != normalizedSettings
    var showLeaveDialog by remember { mutableStateOf(false) }

    var nameInput by remember(settingsWheel.id) { mutableStateOf(settingsWheel.name) }
    var styleLevel by remember { mutableStateOf(QuickWheelStyleLevel.PRIMARY) }
    var editMode by rememberSaveable(settingsWheel.id) { mutableStateOf(false) }
    var previewVisible by remember(settingsWheel.id) { mutableStateOf(false) }
    // 页内实时预览的展开动画：预览每次浮出、或切换动画效果时播一遍。
    // ⚠️ 以"可见性 / 效果"为 key 重建、初值直接给 0：不会先按最终位置画一帧再跳回起点。
    // ⚠️ speed **不**参与 key：拖着速度滑条时每一档都从 0 重播反而会一直抖；
    // 想感受新速度请看真机呼出，或「轮盘预览」浮窗（每次打开都会按当前速度播一遍）。
    val previewAppear = remember(previewVisible, wheel.openAnimation) {
        Animatable(
            if (previewVisible && wheel.openAnimation != QuickWheelOpenAnimation.NONE) 0f else 1f,
        )
    }
    LaunchedEffect(previewAppear) {
        if (previewAppear.value < 1f) {
            previewAppear.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = QuickWheelLayoutEngine.openAnimationDurationMs(
                        wheel.animationSpeedPercent,
                    ),
                    easing = LinearOutSlowInEasing,
                ),
            )
        }
    }
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }

    /** 改动先写进草稿（不落盘）。 */
    fun patchDraft(transform: (QuickWheel) -> QuickWheel) {
        draft = transform(draft)
    }

    /** 右上「保存」：草稿写回设置（此后草稿与设置一致，未保存标记自动消除）。 */
    fun saveDraft() {
        onPatch(effective)
        draft = effective
    }

    /**
     * 系统返回 / 顶栏返回：按层级逐层处理。
     *
     * 先收浮层（确认弹窗 → 编辑层 → 实时预览 → 轮盘预览浮层），再在"有未保存改动"时询问，
     * 最后才真正退出本页——避免返回时把正在看的轮盘浮层一起带走。
     */
    fun handleBack() {
        when {
            showLeaveDialog -> showLeaveDialog = false
            editMode -> editMode = false
            previewVisible -> previewVisible = false
            // 「轮盘预览」是独立浮层窗口：点空白能收，返回键也要能收。
            QuickWheelOverlayWindow.isShowing -> QuickWheelOverlayWindow.dismiss()
            dirty -> showLeaveDialog = true
            else -> onBack()
        }
    }

    BackHandler { handleBack() }

    val context = LocalContext.current
    // 反馈 #380：轮盘「上方提示」总开关（运行时动作提示条 + 配置页提示胶囊），改完立即生效。
    var wheelHintEnabled by remember { mutableStateOf(QuickWheelHintPrefs.isEnabled(context)) }
    val metrics = context.resources.displayMetrics
    val density = if (metrics.density > 0f) metrics.density else 1f
    val screenWidthPx = metrics.widthPixels.toFloat()
    val screenHeightPx = metrics.heightPixels.toFloat()

    // 扇区不再做展示归一化：选了什么扇区，编辑层 / 预览 / 列表就显示什么（WYSIWYG）。
    val previewWheel = wheel
    // 预览锚点：圆形按（归一化后的）扇区反推理论位置（选左半圆 → 出现在右边缘），矩形用屏幕正中；
    // 再扣掉本页在窗口中的偏移，保证「轮盘预览浮层」与「调参实时预览」位置一致。
    // 预览锚点（屏幕坐标）：编辑层也用同一个 → 两处的"形状 + 位置"完全一致。
    val previewAnchor = remember(previewWheel, density, screenWidthPx, screenHeightPx) {
        quickWheelPreviewAnchor(
            wheel = previewWheel,
            density = density,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
        )
    }
    // 正在调**二级**外观参数时：实时预览里放一组"样本二级容器"，参数一动就能看到效果。
    // 父容器优先取"没有子容器的格位"（不掩盖真实二级、也不会引起误解）；样本同样走
    // buildQuickWheelLayout 内的"二级按屏幕求解"，因此预览口径与真机一致。
    val previewSecondaryParent = if (styleLevel == QuickWheelStyleLevel.SECONDARY) {
        QuickWheelLayoutEngine.pickPreviewSecondaryParentIndex(
            hasSubSlots = wheel.slots.map { it.subSlots.isNotEmpty() },
        )
    } else {
        -1
    }
    val previewSecondarySlots = if (previewSecondaryParent >= 0) {
        when (wheel.secondaryShape) {
            QuickWheelShape.CIRCLE -> PREVIEW_SECONDARY_CIRCLE_SLOTS
            // 矩形：2 行（按列数）→ 行距与列距都能看清。
            QuickWheelShape.RECT -> wheel.secondaryStyle.columnCount * 2
        }
    } else {
        null
    }
    val previewLayout = remember(
        previewWheel,
        previewAnchor,
        hostOrigin,
        density,
        screenWidthPx,
        screenHeightPx,
        previewSecondaryParent,
        previewSecondarySlots,
    ) {
        buildQuickWheelLayout(
            wheel = previewWheel,
            expandedPrimaryIndex = previewSecondaryParent,
            anchorX = previewAnchor.first - hostOrigin.x,
            anchorY = previewAnchor.second - hostOrigin.y,
            density = density,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            screenOriginX = hostOrigin.x,
            screenOriginY = hostOrigin.y,
            previewSecondarySlots = previewSecondarySlots,
        )
    }

    val primaryLabel = stringResource(R.string.quick_wheel_level_primary)
    val secondaryLabel = stringResource(R.string.quick_wheel_level_secondary)
    val levelStyle = when (styleLevel) {
        QuickWheelStyleLevel.PRIMARY -> wheel.primaryStyle
        QuickWheelStyleLevel.SECONDARY -> wheel.secondaryStyle
    }
    // 当前正在配置的那一级的形态：决定下方显示哪一组专属参数。
    val levelShape = when (styleLevel) {
        QuickWheelStyleLevel.PRIMARY -> wheel.primaryShape
        QuickWheelStyleLevel.SECONDARY -> wheel.secondaryShape
    }

    // settingsLazySmallTitle 接收普通 String（非 @Composable），需先在此处解析。
    val sectionBasicTitle = stringResource(R.string.quick_wheel_section_basic)
    val sectionShapeTitle = stringResource(R.string.quick_wheel_section_shape)
    val sectionAnimationTitle = stringResource(R.string.quick_wheel_animation)
    val sectionStyleTitle = stringResource(R.string.quick_wheel_section_appearance)
    // 背景参数是轮盘级（一、二级共用），与「按级各一套」的外观设置分开成章。
    val sectionBackdropTitle = stringResource(R.string.quick_wheel_section_backdrop)

    /** 把样式改动应用到**指定 level** 的两套样式上（"当前形态"那套 + 形态专属字段）。 */
    fun QuickWheel.withStyleAt(
        transform: (QuickWheelStyleSpec) -> QuickWheelStyleSpec,
    ): QuickWheel = when (styleLevel) {
        QuickWheelStyleLevel.PRIMARY -> {
            val updated = transform(primaryStyle)
            copy(
                primaryStyle = updated,
                primaryCircleStyle = if (primaryShape == QuickWheelShape.CIRCLE) {
                    updated
                } else {
                    primaryCircleStyle
                },
                primaryRectStyle = if (primaryShape == QuickWheelShape.RECT) {
                    updated
                } else {
                    primaryRectStyle
                },
            )
        }

        QuickWheelStyleLevel.SECONDARY -> {
            val updated = transform(secondaryStyle)
            copy(
                secondaryStyle = updated,
                secondaryCircleStyle = if (secondaryShape == QuickWheelShape.CIRCLE) {
                    updated
                } else {
                    secondaryCircleStyle
                },
                secondaryRectStyle = if (secondaryShape == QuickWheelShape.RECT) {
                    updated
                } else {
                    secondaryRectStyle
                },
            )
        }
    }

    fun updateStyle(transform: (QuickWheelStyleSpec) -> QuickWheelStyleSpec) {
        patchDraft { current -> current.withStyleAt(transform) }
    }

    /**
     * 「开关类」样式的**立即保存**：写草稿的同时把这一处改动直接写回设置。
     *
     * 只把改动套用到"设置里的最新值"再写回，**不**连带保存草稿里其它未提交的调整
     * （滑条拖到一半时点开关，不应该顺手把半截的尺寸 / 圆角也落盘）。
     */
    fun updateStyleAndPersist(transform: (QuickWheelStyleSpec) -> QuickWheelStyleSpec) {
        draft = draft.withStyleAt(transform)
        onPatch(settingsWheel.withStyleAt(transform))
    }

    /** 位图图标（应用 / 图库）的透明开关：对一级/二级、圆形/矩形四套样式同时生效。 */
    fun QuickWheel.withTransparentUserIcons(value: Boolean): QuickWheel = copy(
        primaryStyle = primaryStyle.copy(transparentUserIcons = value),
        primaryCircleStyle = primaryCircleStyle.copy(transparentUserIcons = value),
        primaryRectStyle = primaryRectStyle.copy(transparentUserIcons = value),
        secondaryStyle = secondaryStyle.copy(transparentUserIcons = value),
        secondaryCircleStyle = secondaryCircleStyle.copy(transparentUserIcons = value),
        secondaryRectStyle = secondaryRectStyle.copy(transparentUserIcons = value),
    )

    /** 「内置图标透明」：四套样式一起写；与位图开关互相独立，不要求它先打开。 */
    fun QuickWheel.withTransparentBuiltinIcons(value: Boolean): QuickWheel = copy(
        primaryStyle = primaryStyle.copy(transparentBuiltinIcons = value),
        primaryCircleStyle = primaryCircleStyle.copy(transparentBuiltinIcons = value),
        primaryRectStyle = primaryRectStyle.copy(transparentBuiltinIcons = value),
        secondaryStyle = secondaryStyle.copy(transparentBuiltinIcons = value),
        secondaryCircleStyle = secondaryCircleStyle.copy(transparentBuiltinIcons = value),
        secondaryRectStyle = secondaryRectStyle.copy(transparentBuiltinIcons = value),
    )

    /** 「文字图标透明」：四套样式一起写；与另两个开关互相独立。 */
    fun QuickWheel.withTransparentTextIcons(value: Boolean): QuickWheel = copy(
        primaryStyle = primaryStyle.copy(transparentTextIcons = value),
        primaryCircleStyle = primaryCircleStyle.copy(transparentTextIcons = value),
        primaryRectStyle = primaryRectStyle.copy(transparentTextIcons = value),
        secondaryStyle = secondaryStyle.copy(transparentTextIcons = value),
        secondaryCircleStyle = secondaryCircleStyle.copy(transparentTextIcons = value),
        secondaryRectStyle = secondaryRectStyle.copy(transparentTextIcons = value),
    )

    // 预览只由「形态 / 外观参数真的被改动」驱动：触摸、点击、滚动都不会再触发。
    // 用样式快照对比实现——拖滑条、切下拉、拨开关、点扇区都会改变它。
    val styleSnapshot = listOf(
        wheel.primaryShape,
        wheel.secondaryShape,
        wheel.sectorMask,
        // 「正在调哪一级」也算：切到二级立刻浮出带"样本二级"的预览，不必先拖一下滑条。
        styleLevel,
        // 背景模糊 / 色调 / 羽化也算"外观参数"：拖它们同样要浮出实时预览（遮罩页内可见）。
        wheel.backdropBlurDp,
        wheel.backdropDimPercent,
        wheel.backdropDimColorArgb,
        wheel.backdropFeatherDp,
        wheel.backdropBlurScope,
        wheel.backdropDimScope,
        wheel.primaryDimPercent,
        wheel.primaryStyle.toString(),
        wheel.secondaryStyle.toString(),
    ).toString()
    var lastStyleSnapshot by remember(wheel.id) { mutableStateOf(styleSnapshot) }
    LaunchedEffect(styleSnapshot) {
        if (styleSnapshot != lastStyleSnapshot) {
            lastStyleSnapshot = styleSnapshot
            previewVisible = true
        }
    }

    CompositionLocalProvider(
        // 不再"触摸即预览"：这里留空，仅作为控件内部的占位回调。
        LocalQuickWheelAppearanceInteract provides { },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { hostOrigin = it.positionInWindow() },
        ) {
            MiuixSettingsScreenScaffold(
                title = stringResource(R.string.quick_wheel_config_title),
                // 实时预览"背景模糊"：页内做不了跨窗口模糊，这里用 Compose blur 近似，
                // 让拖动立刻有反馈（真实效果请看「轮盘预览」）。浮层画在 scaffold 之后，不会被糊。
                // ⚠️ 必须走 previewBlurSigmaDp：Compose 的 radius 是 sigma，系统的是半径，直接传会糊一倍。
                modifier = Modifier.blur(
                    radius = if (previewVisible) {
                        previewBlurSigmaDp(previewWheel.backdropBlurDp, density).dp
                    } else {
                        0.dp
                    },
                ),
                onBack = { handleBack() },
                actions = {
                    // 右上「保存」：文字按钮更醒目；有未保存改动时用强调色点亮，无改动时置灰。
                    TextButton(
                        onClick = { saveDraft() },
                        enabled = dirty,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = QuickWheelAccent,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                .copy(alpha = 0.38f),
                        ),
                    ) {
                        Text(stringResource(R.string.quick_wheel_save))
                    }
                },
            ) {
                settingsLazySmallTitle(key = "quick_wheel_basic", title = sectionBasicTitle)
                groupedCardItems(
                    keyPrefix = "quick_wheel_basic",
                    items = buildList {
                        add(
                            settingsCardScopeItem("name") {
                                MiuixLabeledTextField(
                                    value = nameInput,
                                    onValueChange = { value ->
                                        nameInput = value
                                        patchDraft { it.copy(name = value) }
                                    },
                                    label = stringResource(R.string.quick_wheel_name_hint),
                                    singleLine = true,
                                    useLabelAsPlaceholder = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("long-press-time") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_long_press_time),
                                    description = stringResource(R.string.quick_wheel_long_press_time_desc),
                                    value = wheel.longPressMs.toFloat(),
                                    range = QuickWheelLayoutEngine.MIN_LONG_PRESS_MS.toFloat()..
                                        QuickWheelLayoutEngine.MAX_LONG_PRESS_MS.toFloat(),
                                    unit = "ms",
                                    onValueChange = { value ->
                                        patchDraft { it.copy(longPressMs = value.toInt()) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("hide-secondary-dots") {
                                QuickWheelSwitchRow(
                                    title = stringResource(R.string.quick_wheel_hide_secondary_dots),
                                    description = stringResource(R.string.quick_wheel_hide_secondary_dots_desc),
                                    checked = wheel.hideSecondaryDots,
                                    onCheckedChange = { checked ->
                                        patchDraft { d -> d.copy(hideSecondaryDots = checked) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("primary-dim") {
                                QuickWheelPrimaryDimSliderRow(
                                    title = stringResource(R.string.quick_wheel_primary_dim),
                                    description = stringResource(R.string.quick_wheel_primary_dim_desc),
                                    percent = wheel.primaryDimPercent,
                                    onValueChange = { value ->
                                        patchDraft { it.copy(primaryDimPercent = value.toInt()) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("preview") {
                                QuickWheelNavRow(
                                    title = stringResource(R.string.quick_wheel_preview),
                                    description = stringResource(R.string.quick_wheel_preview_desc),
                                    onClick = { onPreview(wheel) },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("function") {
                                QuickWheelNavRow(
                                    title = stringResource(R.string.quick_wheel_function),
                                    description = stringResource(R.string.quick_wheel_function_desc),
                                    onClick = { editMode = true },
                                )
                            }
                        )
                    },
                )

                settingsLazySmallTitle(key = "quick_wheel_shape", title = sectionShapeTitle)
                groupedCardItems(
                    keyPrefix = "quick_wheel_shape",
                    items = buildList {
                        add(
                            settingsCardScopeItem("primary-shape") {
                                QuickWheelSegmentedRow(
                                    rowKey = "primary-shape",
                                    title = stringResource(R.string.quick_wheel_primary_shape),
                                    items = QuickWheelShape.entries.toList(),
                                    selected = wheel.primaryShape,
                                    labels = QuickWheelShape.entries.map { quickWheelShapeLabel(it) },
                                    onSelect = { shape -> patchDraft { it.copy(primaryShape = shape) } },
                                )
                            }
                        )
                        if (wheel.primaryShape == QuickWheelShape.CIRCLE) {
                            add(
                                settingsCardScopeItem("sector-ring") {
                                    QuickWheelSectorRow(
                                        sectorMask = wheel.sectorMask,
                                        onToggleSector = { index ->
                                            patchDraft { it.withSectorToggled(index) }
                                        },
                                    )
                                }
                            )
                        }
                        add(
                            settingsCardScopeItem("secondary-shape") {
                                QuickWheelSegmentedRow(
                                    rowKey = "secondary-shape",
                                    title = stringResource(R.string.quick_wheel_secondary_shape),
                                    items = QuickWheelShape.entries.toList(),
                                    selected = wheel.secondaryShape,
                                    labels = QuickWheelShape.entries.map { quickWheelShapeLabel(it) },
                                    onSelect = { shape -> patchDraft { it.copy(secondaryShape = shape) } },
                                )
                            }
                        )
                    },
                )

                settingsLazySmallTitle(
                    key = "quick_wheel_animation",
                    title = sectionAnimationTitle,
                )
                groupedCardItems(
                    keyPrefix = "quick_wheel_animation",
                    items = buildList {
                        add(
                            settingsCardScopeItem("open-animation") {
                                QuickWheelDropdownRow(
                                    title = stringResource(R.string.quick_wheel_open_animation),
                                    description = stringResource(
                                        R.string.quick_wheel_open_animation_desc,
                                    ),
                                    value = wheel.openAnimation,
                                    options = QuickWheelOpenAnimation.entries.toList(),
                                    labelOf = { animation ->
                                        stringResource(
                                            when (animation) {
                                                QuickWheelOpenAnimation.NONE ->
                                                    R.string.quick_wheel_open_animation_none

                                                QuickWheelOpenAnimation.EXPAND_FROM_CENTER ->
                                                    R.string.quick_wheel_open_animation_expand
                                            },
                                        )
                                    },
                                    onSelect = { animation ->
                                        patchDraft { it.copy(openAnimation = animation) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("animation-speed") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_animation_speed),
                                    description = stringResource(
                                        R.string.quick_wheel_animation_speed_desc,
                                    ),
                                    value = wheel.animationSpeedPercent.toFloat(),
                                    range = QuickWheelLayoutEngine.MIN_ANIMATION_SPEED_PERCENT
                                        .toFloat()..
                                        QuickWheelLayoutEngine.MAX_ANIMATION_SPEED_PERCENT
                                            .toFloat(),
                                    unit = "%",
                                    onValueChange = { value ->
                                        patchDraft {
                                            it.copy(animationSpeedPercent = value.toInt())
                                        }
                                    },
                                )
                            }
                        )
                    },
                )

                settingsLazySmallTitle(key = "quick_wheel_style", title = sectionStyleTitle)
                groupedCardItems(
                    keyPrefix = "quick_wheel_style",
                    items = buildList {
                        add(
                            settingsCardScopeItem("style-level") {
                                QuickWheelSegmentedRow(
                                    rowKey = "style-level",
                                    title = stringResource(R.string.quick_wheel_style_level),
                                    items = QuickWheelStyleLevel.entries.toList(),
                                    selected = styleLevel,
                                    labels = listOf(primaryLabel, secondaryLabel),
                                    onSelect = { styleLevel = it },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("show-labels") {
                                QuickWheelSwitchRow(
                                    title = stringResource(R.string.quick_wheel_show_labels),
                                    description = stringResource(R.string.quick_wheel_show_labels_desc),
                                    checked = levelStyle.showLabels,
                                    // 开关类改了立即保存，不需要再按「保存」。
                                    onCheckedChange = { value ->
                                        updateStyleAndPersist { it.copy(showLabels = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("show-hint") {
                                QuickWheelSwitchRow(
                                    title = stringResource(R.string.quick_wheel_hint_switch_title),
                                    description = stringResource(
                                        R.string.quick_wheel_hint_switch_desc,
                                    ),
                                    checked = wheelHintEnabled,
                                    // 全局开关，立即落盘，不参与本页草稿 / 「保存」。
                                    onCheckedChange = { value ->
                                        wheelHintEnabled = value
                                        QuickWheelHintPrefs.setEnabled(context, value)
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("transparent-user-icons") {
                                QuickWheelSwitchRow(
                                    title = stringResource(R.string.quick_wheel_transparent_container),
                                    description = stringResource(
                                        R.string.quick_wheel_transparent_container_desc,
                                    ),
                                    checked = levelStyle.transparentUserIcons,
                                    // 只管位图图标（应用 / 图库），四套样式一起写，并**立即保存**，不等「保存」按钮。
                                    // 内置矢量 / 文字这两个开关在下面同级并列，互不门控。
                                    onCheckedChange = { value ->
                                        draft = draft.withTransparentUserIcons(value)
                                        onPatch(settingsWheel.withTransparentUserIcons(value))
                                    },
                                )
                            }
                        )
                        // 三个透明开关是**并列**关系（各自管一种图标来源），互不门控：
                        // 位图（应用 / 图库）看上面那项，内置矢量看这一项，文字看下一项。
                        add(
                            settingsCardScopeItem("transparent-builtin-icons") {
                                QuickWheelSwitchRow(
                                    title = stringResource(R.string.quick_wheel_transparent_builtin),
                                    description = stringResource(
                                        R.string.quick_wheel_transparent_builtin_desc,
                                    ),
                                    checked = levelStyle.transparentBuiltinIcons,
                                    onCheckedChange = { value ->
                                        draft = draft.withTransparentBuiltinIcons(value)
                                        onPatch(settingsWheel.withTransparentBuiltinIcons(value))
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("transparent-text-icons") {
                                QuickWheelSwitchRow(
                                    title = stringResource(R.string.quick_wheel_transparent_text),
                                    description = stringResource(
                                        R.string.quick_wheel_transparent_text_desc,
                                    ),
                                    checked = levelStyle.transparentTextIcons,
                                    onCheckedChange = { value ->
                                        draft = draft.withTransparentTextIcons(value)
                                        onPatch(settingsWheel.withTransparentTextIcons(value))
                                    },
                                )
                            },
                        )
                        // 矩形形态专属：每行容器列数（2–10），超出自动换行。
                        if (levelShape == QuickWheelShape.RECT) {
                            add(
                                settingsCardScopeItem("column-count") {
                                    QuickWheelIntRow(
                                        title = stringResource(R.string.quick_wheel_column_count),
                                        description = stringResource(R.string.quick_wheel_column_count_desc),
                                        value = levelStyle.columnCount,
                                        range = QuickWheelLayoutEngine.MIN_COLUMN_COUNT..
                                            QuickWheelLayoutEngine.MAX_COLUMN_COUNT,
                                        onValueChange = { value ->
                                            updateStyle { it.copy(columnCount = value) }
                                        },
                                    )
                                }
                            )
                        }
                        // 圆形形态专属：初始半径（矩形形态由列数决定，不使用本项）。
                        if (levelShape == QuickWheelShape.CIRCLE) {
                            add(
                                settingsCardScopeItem("initial-radius") {
                                    QuickWheelSliderRow(
                                        title = stringResource(R.string.quick_wheel_initial_radius),
                                        description = stringResource(R.string.quick_wheel_initial_radius_desc),
                                        value = levelStyle.initialRadiusDp,
                                        // 下限按级别取：二级锚点 = 父容器中心（不画中心大圆），
                                        // 下限只需"不压住父容器"，比一级的 60 小得多。
                                        range = (if (styleLevel == QuickWheelStyleLevel.SECONDARY) {
                                            QuickWheelLayoutEngine.MIN_SECONDARY_INITIAL_RADIUS_DP
                                        } else {
                                            QuickWheelLayoutEngine.MIN_INITIAL_RADIUS_DP
                                        })..QuickWheelLayoutEngine.MAX_INITIAL_RADIUS_DP,
                                        unit = "dp",
                                        onValueChange = { value ->
                                            updateStyle { it.copy(initialRadiusDp = value) }
                                        },
                                    )
                                }
                            )
                        }
                        add(
                            settingsCardScopeItem("container-gap") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_container_gap),
                                    description = stringResource(R.string.quick_wheel_container_gap_desc),
                                    value = levelStyle.containerGapDp,
                                    range = QuickWheelLayoutEngine.MIN_CONTAINER_GAP_DP..
                                        QuickWheelLayoutEngine.MAX_CONTAINER_GAP_DP,
                                    unit = "dp",
                                    onValueChange = { value ->
                                        updateStyle { it.copy(containerGapDp = value) }
                                    },
                                )
                            }
                        )
                        // 圆形形态专属：环间距（矩形形态按行排列，不使用本项）。
                        if (levelShape == QuickWheelShape.CIRCLE) {
                            add(
                                settingsCardScopeItem("ring-gap") {
                                    QuickWheelSliderRow(
                                        title = stringResource(R.string.quick_wheel_ring_gap),
                                        description = stringResource(R.string.quick_wheel_ring_gap_desc),
                                        value = levelStyle.ringGapDp,
                                        range = QuickWheelLayoutEngine.MIN_RING_GAP_DP..
                                            QuickWheelLayoutEngine.MAX_RING_GAP_DP,
                                        unit = "dp",
                                        onValueChange = { value ->
                                            updateStyle { it.copy(ringGapDp = value) }
                                        },
                                    )
                                }
                            )
                        }
                        add(
                            settingsCardScopeItem("container-size") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_container_size),
                                    description = stringResource(R.string.quick_wheel_container_size_desc),
                                    value = levelStyle.containerSizeDp,
                                    range = QuickWheelLayoutEngine.MIN_CONTAINER_SIZE_DP..
                                        QuickWheelLayoutEngine.MAX_CONTAINER_SIZE_DP,
                                    unit = "dp",
                                    onValueChange = { value ->
                                        updateStyle { it.copy(containerSizeDp = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("container-corner") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_container_corner),
                                    description = stringResource(R.string.quick_wheel_container_corner_desc),
                                    value = levelStyle.containerCornerDp,
                                    range = QuickWheelLayoutEngine.MIN_CONTAINER_CORNER_DP..
                                        QuickWheelLayoutEngine.MAX_CONTAINER_CORNER_DP,
                                    unit = "dp",
                                    onValueChange = { value ->
                                        updateStyle { it.copy(containerCornerDp = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("icon-size") {
                                QuickWheelPercentRow(
                                    title = stringResource(R.string.quick_wheel_icon_size),
                                    description = stringResource(R.string.quick_wheel_icon_size_desc),
                                    value = levelStyle.iconSizePercent,
                                    onValueChange = { value ->
                                        updateStyle { it.copy(iconSizePercent = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("label-size-factor") {
                                QuickWheelPercentRow(
                                    title = stringResource(R.string.quick_wheel_label_size_factor),
                                    description = stringResource(R.string.quick_wheel_label_size_factor_desc),
                                    value = levelStyle.labelSizeFactorPercent,
                                    onValueChange = { value ->
                                        updateStyle { it.copy(labelSizeFactorPercent = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("builtin-icon-size") {
                                QuickWheelPercentRow(
                                    title = stringResource(R.string.quick_wheel_builtin_icon_size),
                                    description = stringResource(R.string.quick_wheel_builtin_icon_size_desc),
                                    value = levelStyle.builtinIconSizePercent,
                                    onValueChange = { value ->
                                        updateStyle { it.copy(builtinIconSizePercent = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("offset-x") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_offset_x),
                                    description = stringResource(R.string.quick_wheel_offset_x_desc),
                                    value = levelStyle.offsetXDp,
                                    range = QuickWheelLayoutEngine.MIN_OFFSET_DP..
                                        QuickWheelLayoutEngine.MAX_OFFSET_DP,
                                    unit = "dp",
                                    onValueChange = { value ->
                                        updateStyle { it.copy(offsetXDp = value) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("offset-y") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_offset_y),
                                    description = stringResource(R.string.quick_wheel_offset_y_desc),
                                    value = levelStyle.offsetYDp,
                                    range = QuickWheelLayoutEngine.MIN_OFFSET_DP..
                                        QuickWheelLayoutEngine.MAX_OFFSET_DP,
                                    unit = "dp",
                                    onValueChange = { value ->
                                        updateStyle { it.copy(offsetYDp = value) }
                                    },
                                )
                            }
                        )
                    },
                )

                // 「模糊与色调」：这些参数作用于**整个轮盘**（一级 / 二级共用同一套背景），
                // 不随「样式层级」变化，所以从按级各一套的「外观设置」里拆出来单独成章。
                settingsLazySmallTitle(key = "quick_wheel_backdrop", title = sectionBackdropTitle)
                groupedCardItems(
                    keyPrefix = "quick_wheel_backdrop",
                    items = buildList {
                        add(
                            settingsCardScopeItem("backdrop-blur") {
                                // 非线性刻度：滑条位置平方映射到 dp，低段（0–30）更细，高段更粗
                                // —— 观感上 30dp 以后几乎没差别，没必要给它一半以上的行程。
                                MiuixSliderRow(
                                    title = stringResource(R.string.quick_wheel_backdrop_blur),
                                    value = blurSliderPos(wheel.backdropBlurDp.toFloat()),
                                    valueRange = 0f..BLUR_SLIDER_MAX_DP,
                                    steps = 0,
                                    formatLabel = { pos -> "${blurSliderDp(pos).roundToInt()} dp" },
                                    onValueChange = { pos ->
                                        patchDraft { it.copy(backdropBlurDp = blurSliderDp(pos).roundToInt()) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("backdrop-blur-scope") {
                                QuickWheelBackdropScopeRow(
                                    rowKey = "backdrop-blur-scope",
                                    title = stringResource(R.string.quick_wheel_backdrop_blur_scope),
                                    scope = wheel.backdropBlurScope,
                                    onSelect = { scope ->
                                        patchDraft { it.copy(backdropBlurScope = scope) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("backdrop-tint") {
                                QuickWheelBackdropTintRow(
                                    currentArgb = wheel.backdropDimColorArgb,
                                    onPick = { color ->
                                        patchDraft { it.copy(backdropDimColorArgb = color) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("backdrop-dim") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_backdrop_dim),
                                    value = wheel.backdropDimPercent.toFloat(),
                                    range = QuickWheelLayoutEngine.MIN_BACKDROP_DIM_PERCENT.toFloat()..
                                        QuickWheelLayoutEngine.MAX_BACKDROP_DIM_PERCENT.toFloat(),
                                    unit = "%",
                                    onValueChange = { value ->
                                        patchDraft { it.copy(backdropDimPercent = value.toInt()) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("backdrop-dim-scope") {
                                QuickWheelBackdropScopeRow(
                                    rowKey = "backdrop-dim-scope",
                                    title = stringResource(R.string.quick_wheel_backdrop_dim_scope),
                                    scope = wheel.backdropDimScope,
                                    onSelect = { scope ->
                                        patchDraft { it.copy(backdropDimScope = scope) }
                                    },
                                )
                            }
                        )
                        add(
                            settingsCardScopeItem("backdrop-feather") {
                                QuickWheelSliderRow(
                                    title = stringResource(R.string.quick_wheel_backdrop_feather),
                                    description = stringResource(R.string.quick_wheel_backdrop_feather_desc),
                                    value = wheel.backdropFeatherDp.toFloat(),
                                    range = QuickWheelLayoutEngine.MIN_BACKDROP_FEATHER_DP.toFloat()..
                                        QuickWheelLayoutEngine.MAX_BACKDROP_FEATHER_DP.toFloat(),
                                    unit = "dp",
                                    onValueChange = { value ->
                                        patchDraft { it.copy(backdropFeatherDp = value.toInt()) }
                                    },
                                )
                            }
                        )
                    },
                )
            }

            if (editMode) {
                // 编辑模式：接管触摸，提供提示条与增删/拖动能力。
                QuickWheelEditorOverlay(
                    // 与「轮盘预览 / 调参实时预览」同一套扇区 + 同一个锚点：
                    // 形状与位置都一致（默认左半圆时，圆心同样落在屏幕右边缘）。
                    wheel = previewWheel,
                    anchorOverride = previewAnchor,
                    // 编辑层只改容器：写回时保留设置里的外观字段，
                    // 避免把本页还没保存的外观草稿一起落盘。
                    onChange = { updated ->
                        onPatch(
                            settingsWheel.copy(
                                slots = updated.slots,
                                centerSlot = updated.centerSlot,
                            ),
                        )
                    },
                    onOpenSlot = onOpenSlot,
                    onOpenActionPick = onOpenActionPick,
                    onClose = { editMode = false },
                )
            } else if (previewVisible) {
                // 调参实时预览：只在调整外观参数时出现。
                //
                // ⚠️ 预览可见时**整层吞掉触摸**：它只是"呼出效果的示意"，不是真的轮盘，
                // 点它不能穿透到下面的设置项，也不执行任何动作。
                // 点轮盘之外的空白区 = 收起预览（与「轮盘预览」浮层点空白的表现一致）。
                // 正在进行中的拖动不受影响：Compose 的指针路径在按下时就已确定。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(previewVisible, previewLayout) {
                            detectTapGestures { position ->
                                // 只有点在轮盘之外（空白区）才收起；点在轮盘上只是"看"，
                                // 两种情况下都由这一层消费，不会穿透到底下的设置项。
                                //
                                // ⚠️ 矩形形态不能再用「到圆心的距离 > outerRadiusPx」：
                                // outerRadiusPx 是圆心到**最远角落容器**的距离，宽矩形能把大半个屏幕
                                // 都算成轮盘内部，于是点很远也收不起来（横向 / 纵向偏移后更糟）。
                                // 矩形改用「全部容器的外接矩形 + 余量」：行 / 列缝隙自然算内部，
                                // 外围空白立刻算外部。圆形保持原判定，行为完全不变。
                                val tolerantPx = 24f * density
                                val outside = if (previewWheel.primaryShape == QuickWheelShape.RECT) {
                                    val slots = previewLayout.primarySlots + previewLayout.secondarySlots
                                    if (slots.isEmpty()) {
                                        true
                                    } else {
                                        val left = slots.minOf { it.centerX - it.sizePx / 2f } - tolerantPx
                                        val right = slots.maxOf { it.centerX + it.sizePx / 2f } + tolerantPx
                                        val top = slots.minOf { it.centerY - it.sizePx / 2f } - tolerantPx
                                        val bottom = slots.maxOf { it.centerY + it.sizePx / 2f } + tolerantPx
                                        position.x < left || position.x > right ||
                                            position.y < top || position.y > bottom
                                    }
                                } else {
                                    hypot(
                                        position.x - previewLayout.centerX,
                                        position.y - previewLayout.centerY,
                                    ) > previewLayout.outerRadiusPx + tolerantPx
                                }
                                if (outside) previewVisible = false
                            }
                        },
                )
                // 预览里把用户留出的空位显示为"空白阴影"（真实呼出时是全透明的）。
                // 背景遮罩按参数同步铺一层（页内做不了跨窗口模糊，模糊效果请看「轮盘预览」）。
                if (previewWheel.backdropDimPercent > 0) {
                    // 与真机同一套区域计算：选「仅轮盘区域」时预览也只铺在轮盘外接区域上。
                    val previewDensity = LocalDensity.current.density
                    val previewRegions = remember(
                        previewLayout,
                        previewWheel.primaryShape,
                        previewWheel.secondaryShape,
                        previewDensity,
                    ) {
                        previewLayout.backdropRegion(
                            primaryShape = previewWheel.primaryShape,
                            secondaryShape = previewWheel.secondaryShape,
                            paddingPx = QUICK_WHEEL_BACKDROP_PADDING_DP * previewDensity,
                        )
                    }
                    QuickWheelBackdropDim(
                        alpha = previewWheel.backdropDimPercent / 100f,
                        colorArgb = previewWheel.backdropDimColorArgb,
                        // 页内预览不做真模糊：设置页整体那一层 Compose blur 已经在模拟它了。
                        blurRadiusPx = 0,
                        blurScope = previewWheel.backdropBlurScope,
                        dimScope = previewWheel.backdropDimScope,
                        featherPx = previewWheel.backdropFeatherDp * previewDensity,
                        regions = previewRegions,
                        primaryDimStrength = previewWheel.primaryDimPercent / 100f,
                        // 样本二级是直接就位的静态预览：与下面渲染器共用同一份展开状态。
                        primaryDimProgress = {
                            if (previewLayout.expandedPrimaryIndex >= 0) 1f else 0f
                        },
                    )
                }
                QuickWheelWheelRenderer(
                    layout = previewLayout,
                    wheel = wheel,
                    // 页内预览也走同一套展开动画（lambda 读取，动画期间不重组）。
                    appearProgress = { previewAppear.value },
                    // 调二级外观参数时，布局里的"样本二级"没有对应的真实数据（样本父容器特意选的是
                    // "没有子容器"的格位，避免掩盖真实二级），必须允许无数据槽位兜底渲染，
                    // 否则样本会被整体跳过 —— 表现就是"调二级参数时预览里看不到样本"。
                    // 调一级参数时 previewSecondarySlots 为 null → 行为与原来完全一致。
                    allowDataLessSecondarySlots = previewSecondarySlots != null,
                    showPlaceholders = true,
                    // 轮盘预览里：红点跟随「隐藏二级红点」开关，与真机呼出一致。
                    showSecondaryDots = !wheel.hideSecondaryDots,
                    // 样本二级预览同样把一级容器压暗，避免背景已变淡、容器却保持全亮的假象。
                    primaryDimStrength = previewWheel.primaryDimPercent / 100f,
                    primaryDimProgress = {
                        if (previewLayout.expandedPrimaryIndex >= 0) 1f else 0f
                    },
                    expandedPrimaryIndex = previewLayout.expandedPrimaryIndex,
                )
            }

            // 居中弹窗：带未保存改动返回时询问「保存后退出 / 直接退出」。
            // 保持组合、由 show 驱动：写成 `if (showLeaveDialog) { ... }` 会丢退场动画。
            MiuixAdaptiveDialog(
                show = showLeaveDialog,
                onDismissRequest = { showLeaveDialog = false },
                title = stringResource(R.string.quick_wheel_unsaved_title),
                summary = stringResource(R.string.quick_wheel_unsaved_message),
                actions = listOf(
                    MiuixDialogAction(
                        text = stringResource(R.string.quick_wheel_exit_without_save),
                        onClick = {
                            showLeaveDialog = false
                            // 直接退出：草稿不落盘，设置里的值保持原样。
                            onBack()
                        },
                    ),
                    MiuixDialogAction(
                        text = stringResource(R.string.quick_wheel_save_and_exit),
                        onClick = {
                            showLeaveDialog = false
                            saveDraft()
                            onBack()
                        },
                        primary = true,
                    ),
                ),
            ) {}
        }
    }
}

/** 外观参数控件被按下时回调（[PointerEventPass.Initial]，不消费事件）。 */
@Composable
private fun Modifier.appearanceInteract(onInteract: () -> Unit): Modifier {
    val current by rememberUpdatedState(onInteract)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                current()
            }
        }
    }
}

/** 可点选的扇区配置行（一级轮盘为圆形时展示）。 */
@Composable
private fun QuickWheelSectorRow(
    sectorMask: Int,
    onToggleSector: (Int) -> Unit,
) {
    val interact = LocalQuickWheelAppearanceInteract.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appearanceInteract(interact)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.quick_wheel_sector_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.quick_wheel_sector_span,
                    QuickWheelLayoutEngine.sectorSpanDeg(sectorMask),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = QuickWheelAccent,
            )
        }
        Text(
            text = stringResource(R.string.quick_wheel_sector_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        QuickWheelSectorRing(
            sectorMask = sectorMask,
            onToggleSector = onToggleSector,
            activeColor = QuickWheelAccent,
            inactiveColor = MaterialTheme.colorScheme.outlineVariant,
            outlineColor = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        )
    }
}

@Composable
private fun quickWheelShapeLabel(shape: QuickWheelShape): String = stringResource(
    if (shape == QuickWheelShape.CIRCLE) R.string.quick_wheel_shape_circle else R.string.quick_wheel_shape_rect,
)

@Composable
private fun QuickWheelNavRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun <T> QuickWheelDropdownRow(
    title: String,
    description: String,
    value: T,
    options: List<T>,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    // 行内选值改用 miuix 的 GlassDropdownPreference（对齐 Mishka）：当前值显示在行尾，
    // 点击展开玻璃下拉面板。
    val labels = options.map { labelOf(it) }
    MiuixGlassDropdownPreference(
        title = title,
        summary = description,
        items = labels,
        selectedIndex = options.indexOf(value).coerceAtLeast(0),
        onSelectedIndexChange = { index -> options.getOrNull(index)?.let(onSelect) },
    )
}

/** 开关行（本页与「呼出形态」页共用）：标题 + 说明 + 右侧开关。 */
@Composable
internal fun QuickWheelSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    MiuixSwitchRow(
        title = title,
        summary = description,
        checked = checked,
        onCheckedChange = onCheckedChange,
    )
}

/**
 * 参数滑条：统一用设置页标准的 [MiuixSliderRow]（Miuix `SliderPreference` 行），
 * 与「快速启动器」等页面的拉动横条外观一致。
 */
@Composable
private fun QuickWheelSliderRow(
    title: String,
    description: String? = null,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
) {
    MiuixSliderRow(
        title = title,
        summary = description,
        value = value,
        enabled = enabled,
        valueRange = range,
        steps = quickWheelSliderSteps(range),
        formatLabel = { "${it.roundToInt()} $unit" },
        // 现在 1 个单位一档：存进样式的值也取整，避免滑条给出 100.9999 这类值
        // （显示已按 roundToInt 四舍五入，不取整会出现"显示 100、实际 100.99"）。
        onValueChange = { onValueChange(it.roundToInt().toFloat()) },
    )
}

/** 模糊强度滑条的行程上限（dp）；真实可设范围仍是引擎那套 0–72。 */
private const val BLUR_SLIDER_MAX_DP = 72f

/** 「一级压暗」滑条位置轴上限（0..1000 的整数位置）；真实可设范围仍是 0–100%。 */
private const val PRIMARY_DIM_SLIDER_POSITIONS = 1000f

/** 「一级压暗」的百分比上限。 */
private const val PRIMARY_DIM_PERCENT_MAX = 100f

/**
 * 滑条位置（0..1000）→ 压暗百分比：k=2 的凸映射，**拉伸高段行程**。
 *
 * 线性时 80–100 那 20% 的视觉变化最显眼却只占 20% 行程，拖起来过灵敏；
 * 映射后 80% 落在约 55.3% 位置，80–100 占约 44.7% 行程，低段则被压缩不会"拖半天没反应"。
 * 端点不变（0→0、100→100），存的值仍是 0–100 的百分比，渲染与 codec 完全不受影响。
 *
 * 位置轴必须细于 0..100：MiuixSliderRow 的连续路径也会把位置取整后再回调。
 * 粗轴在低段会跳着取整（46% 等值不可达），高段会多个位置回写同一个整数而跳位。
 */
internal fun primaryDimPercentFromPos(pos: Float): Float {
    val t = (pos / PRIMARY_DIM_SLIDER_POSITIONS).coerceIn(0f, 1f)
    return PRIMARY_DIM_PERCENT_MAX * (1f - (1f - t) * (1f - t))
}

/** 压暗百分比 → 滑条位置：[primaryDimPercentFromPos] 的逆运算。 */
internal fun primaryDimPosFromPercent(percent: Float): Float {
    val p = (percent / PRIMARY_DIM_PERCENT_MAX).coerceIn(0f, 1f)
    return PRIMARY_DIM_SLIDER_POSITIONS * (1f - kotlin.math.sqrt(1f - p))
}

/** 带非线性行程的「一级压暗」滑条：显示与回写都换算成真实百分比。 */
@Composable
private fun QuickWheelPrimaryDimSliderRow(
    title: String,
    description: String? = null,
    percent: Int,
    onValueChange: (Float) -> Unit,
) {
    MiuixSliderRow(
        title = title,
        summary = description,
        value = primaryDimPosFromPercent(percent.toFloat()),
        valueRange = 0f..PRIMARY_DIM_SLIDER_POSITIONS,
        // 非线性行程必须走连续滑条：离散档位会先在位置轴上吸附，
        // 再把位置换算成百分比取整，导致低段漏值、高段多档同值。
        steps = 0,
        formatLabel = { "${primaryDimPercentFromPos(it).roundToInt()} %" },
        onValueChange = { pos -> onValueChange(primaryDimPercentFromPos(pos).roundToInt().toFloat()) },
    )
}

/** 滑条位置（0..72）→ dp：平方映射，低段更细、高段更粗。 */
private fun blurSliderDp(pos: Float): Float =
    (pos * pos / BLUR_SLIDER_MAX_DP).coerceIn(0f, BLUR_SLIDER_MAX_DP)

/** dp → 滑条位置：上面那个映射的逆运算。 */
private fun blurSliderPos(dp: Float): Float =
    kotlin.math.sqrt(dp.coerceIn(0f, BLUR_SLIDER_MAX_DP) * BLUR_SLIDER_MAX_DP)

/** 整数滑条（步进离散），用于「矩形列数」这类小范围整数参数。 */
@Composable
private fun QuickWheelIntRow(
    title: String,
    description: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
) {
    MiuixSliderRow(
        title = title,
        summary = description,
        value = value.toFloat(),
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (range.last - range.first - 1).coerceAtLeast(0),
        formatLabel = { it.roundToInt().toString() },
        onValueChange = { onValueChange(it.roundToInt()) },
    )
}

@Composable
private fun QuickWheelPercentRow(
    title: String,
    description: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    MiuixSliderRow(
        title = title,
        summary = description,
        value = value.toFloat(),
        valueRange = QuickWheelLayoutEngine.MIN_PERCENT.toFloat()..
            QuickWheelLayoutEngine.MAX_PERCENT.toFloat(),
        // 1% 一档（区间 20–100 → 79 个中间档位）。
        steps = (QuickWheelLayoutEngine.MAX_PERCENT - QuickWheelLayoutEngine.MIN_PERCENT) - 1,
        formatLabel = { "${it.roundToInt()} %" },
        onValueChange = { onValueChange(it.roundToInt()) },
    )
}

/** 1 个单位一档（精度优先）：档位数 = 区间长度 − 1。 */
private fun quickWheelSliderSteps(range: ClosedFloatingPointRange<Float>): Int =
    ((range.endInclusive - range.start).roundToInt() - 1).coerceAtLeast(0)

/**
 * 二选一的「分段标签」行（与「取词 / 布局与行为」页同一套 [SegmentedControl] 外观）。
 *
 * 标签由调用方直接给字符串，所以形状名、层级名这类动态/非资源标签也能用。
 */
@Composable
private fun <T> SettingsCardScope.QuickWheelSegmentedRow(
    rowKey: String,
    title: String,
    description: String? = null,
    items: List<T>,
    selected: T,
    labels: List<String>,
    onSelect: (T) -> Unit,
) {
    SettingsCardRow(key = rowKey) { position ->
        BasicComponent(
            modifier = Modifier.settingsGroupedRowBackground(position.index, position.count),
            title = title,
            summary = description,
            bottomAction = {
                Box(modifier = Modifier.padding(top = 6.dp)) {
                    SegmentedControl(
                        items = items,
                        selected = selected,
                        labels = labels,
                        onSelect = onSelect,
                    )
                }
            },
        )
    }
}

/** 背景「作用范围」的两个选项：顺序即标签顺序。 */
private val BACKDROP_SCOPE_ITEMS = listOf(
    QuickWheelBackdropScope.FULL_SCREEN,
    QuickWheelBackdropScope.WHEEL_ONLY,
)

/**
 * 「作用范围」行：整个屏幕 / 仅轮盘区域。**模糊与色调各一份**，两者互不影响。
 *
 * 整屏 = 没有边界；仅轮盘 = 只在轮盘周围生效，边界靠「边缘羽化」柔化。
 */
@Composable
private fun SettingsCardScope.QuickWheelBackdropScopeRow(
    rowKey: String,
    title: String,
    scope: QuickWheelBackdropScope,
    onSelect: (QuickWheelBackdropScope) -> Unit,
) {
    SettingsCardRow(key = rowKey) { position ->
        BasicComponent(
            modifier = Modifier.settingsGroupedRowBackground(position.index, position.count),
            title = title,
            bottomAction = {
                // 与「取词 / 布局与行为 / 取词面板样式」页一致的分段标签样式。
                Box(modifier = Modifier.padding(top = 6.dp)) {
                    SegmentedControl(
                        items = BACKDROP_SCOPE_ITEMS,
                        selected = scope,
                        labelRes = { item ->
                            if (item == QuickWheelBackdropScope.FULL_SCREEN) {
                                R.string.quick_wheel_backdrop_scope_full
                            } else {
                                R.string.quick_wheel_backdrop_scope_wheel
                            }
                        },
                        onSelect = onSelect,
                    )
                }
            },
        )
    }
}

/**
 * 「背景色调」行：黑 / 白 / 深灰 / 主题色 四个常用色 + 自定义色轮。
 *
 * 色调是**叠在跨窗口模糊之上**的那层半透明色，透明度由「色调浓度」控制：
 * 浓度 0 = 不叠色（纯模糊）、模糊 0 + 有色 = 纯色调、两者都开 = 磨砂玻璃 + 色调。
 * 颜色恒按不透明处理（`or 0xFF000000`），避免和浓度两处同时控透明度。
 */
@Composable
private fun SettingsCardScope.QuickWheelBackdropTintRow(
    currentArgb: Int,
    onPick: (Int) -> Unit,
) {
    var customOpen by remember { mutableStateOf(false) }
    val themeColor = MaterialTheme.colorScheme.primary.toArgb()
    val presets = remember(themeColor) {
        listOf(
            0xFF000000.toInt(), // 黑（历史默认，压暗）
            0xFFFFFFFF.toInt(), // 白（浅色纱，提亮）
            0xFF6E6E73.toInt(), // 中灰（蒙一层雾）
            themeColor, // 跟随主题色（通常就是蓝色系，所以不再单列蓝）
            // 常用彩色调：配合浓度可做有色磨砂
            0xFF43A047.toInt(), // 绿
            0xFFE53935.toInt(), // 红
            0xFF8E24AA.toInt(), // 紫
        )
    }
    SettingsCardRow(key = "backdrop-tint") { position ->
        BasicComponent(
            modifier = Modifier.settingsGroupedRowBackground(position.index, position.count),
            title = stringResource(R.string.quick_wheel_backdrop_tint),
            bottomAction = {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { color ->
                        val selected = color == currentArgb
                        Surface(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) {
                                        // 纯红选中环：主题色是绿色，选到绿色预设时绿框会消失。
                                        Modifier.border(2.dp, Color.Red, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onPick(color) },
                            shape = CircleShape,
                            color = Color(color),
                        ) {}
                    }
                    // 自定义：彩虹圆（本身就是"取色器"的通用符号，不需要文字）。
                    // 当前色不在预设里时套红环，表示"当前用的是自定义色"。
                    val customSelected = currentArgb !in presets
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .then(
                                if (customSelected) {
                                    Modifier.border(2.dp, Color.Red, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { customOpen = true }
                            .background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color(0xFFE53935),
                                        Color(0xFFFFB300),
                                        Color(0xFF43A047),
                                        Color(0xFF00ACC1),
                                        Color(0xFF3949AB),
                                        Color(0xFF8E24AA),
                                        Color(0xFFE53935),
                                    ),
                                ),
                            ),
                    )
                }
            },
        )
    }
    MiuixColorPickerDialog(
        show = customOpen,
        title = stringResource(R.string.quick_wheel_backdrop_tint),
        initialColorArgb = currentArgb,
        onDismiss = { customOpen = false },
        onConfirm = { picked ->
            customOpen = false
            onPick(picked or 0xFF000000.toInt())
        },
    )
}

/** 浮层跨窗口模糊半径（px）上限，与 QuickWheelOverlayWindow 的 coerceIn(1, 80) 保持一致。 */
private const val OVERLAY_BLUR_MAX_RADIUS_PX = 80f

/**
 * 页内"背景模糊"实时预览该用的 **sigma**（以 dp 表示，喂给 `Modifier.blur`）。
 *
 * 两处口径本来不同，必须换算，否则页内会比真实呼出糊约一倍：
 * - 浮层：`setBlurBehindRadius(min(blurDp × density, 80))` —— 这是**半径**（px），且 clamp 在 1..80；
 * - Compose：`Modifier.blur(radius)` 的参数实际是 **sigma**（内部直接进 `RenderEffect.createBlurEffect`），
 *   而半径 ≈ 2 × sigma。
 *
 * 所以先把 dp 还原成浮层那个半径（含同样的 80px 上限），再换算成 sigma。
 */
private fun previewBlurSigmaDp(blurDp: Int, density: Float): Float {
    if (blurDp <= 0) return 0f
    val safeDensity = if (density > 0f) density else 1f
    val radiusPx = (blurDp * safeDensity).coerceIn(1f, OVERLAY_BLUR_MAX_RADIUS_PX)
    return radiusPx / 2f / safeDensity
}
