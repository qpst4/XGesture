package com.slideindex.app.widget.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slideindex.app.R
import com.slideindex.app.di.AppGraphEntryPoint
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.notification.NotificationHistoryItem
import com.slideindex.app.notification.NotificationReplayResult
import com.slideindex.app.overlay.OverlayStatePort
import com.slideindex.app.overlay.WidgetPopupOverlayWindow
import com.slideindex.app.overlay.rememberOverlayMaterialSpec
import com.slideindex.app.service.MediaNotificationListener
import com.slideindex.app.settings.AppSettings
import com.slideindex.app.util.MediaSessionHelper
import com.slideindex.app.util.PickerAppIconBitmap
import dagger.hilt.android.EntryPointAccessors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 内置组件类型 id：面板落盘的是这个字符串（与 `"hot_news"` 同一语义）。 */
const val NOTIFICATION_CENTER_COMPONENT_TYPE = "notification_center"

/** 通知聚合卡片注册给 [com.slideindex.app.widget.WidgetCardContainer] 的滑动协商标签。 */
internal val NOTIFICATION_CENTER_SCROLL_PROBE_TAG: Int = "notification_center_scroll_probe".hashCode()

/** 与外层面板协商手势：`axis == 0` 纵向、`axis == 1` 横向（与面板现有探针语义一致）。 */
internal interface NotificationCenterScrollProbe {
    fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean
}

/**
 * 内置组件的中文显示名。
 *
 * 选择器把「组件类型」交给 [com.slideindex.app.service.WidgetPickerTrampoline.deliverComponentSuccess]，
 * 面板里落盘的是类型 id + 显示名；显示名必须按类型区分，不能像原先那样写死「热点资讯」。
 */
fun builtinComponentLabel(context: Context, componentType: String): String = when (componentType) {
    NOTIFICATION_CENTER_COMPONENT_TYPE -> context.getString(R.string.notification_center_title)
    else -> runCatching {
        BuiltinComponentCatalog.find(componentType)?.let { context.getString(it.titleRes) }
    }.getOrNull() ?: componentType
}

private const val NOTIFICATION_CENTER_WINDOW_MS = 24L * 60L * 60L * 1000L

private val NotificationCenterAccent = Color(0xFF4C6EF5)
private val NotificationCenterRowShape = RoundedCornerShape(14.dp)
private val NotificationCenterOuterShape = RoundedCornerShape(20.dp)

/** 两段式的两张卡（列表卡 / 底部栏卡）统一圆角。 */
private val NotificationCenterPanelShape = RoundedCornerShape(20.dp)

/** 两张卡玻璃外观的高光描边宽度。 */
private val NotificationCenterGlassBorderWidth = 1.dp

/** 分体式两张卡的区域模糊圆角（dp）：与 [NotificationCenterPanelShape] 保持一致。 */
private const val NotificationCenterRegionBlurCornerDp = 20f

/** 分体式两张卡各自的区域模糊半径（dp）。 */
private const val NotificationCenterRegionBlurRadiusDp = 30f

/**
 * 传给 `BackgroundBlurDrawable.setAlpha` 的模糊强度（0–1）。
 *
 * AOSP 里 `setAlpha` 只影响 BlurRegion 的混合强度，不改 tint；给 1f = 全量模糊。
 */
private const val NotificationCenterRegionBlurAlpha = 1f

/**
 * 区域模糊卡面 tint 的 alpha（0–1）。
 *
 * 卡片底色（[NotificationCenterPalette.cardGlassFill]）自身 alpha 是 0.65 / 0.8，
 * 直接拿去做 tint 会把模糊完全盖住；这里降到 0.55，既有卡面又看得见糊。
 */
private const val NotificationCenterRegionBlurTintAlpha = 0.55f

/** 全局材质不透明度基准值（`OverlayMaterialSpec.opacityPercent` 的默认 61%）。 */
private const val NotificationCenterMaterialOpacityBasePercent = 61f

/** 卡片底色 alpha 相对基准值的缩放系数：调高更实、调低更透。 */
private const val NotificationCenterMaterialOpacityFactorMin = 0.15f
private const val NotificationCenterMaterialOpacityFactorMax = 1.4f

/**
 * 全局材质不透明度 → 卡片底色 alpha 缩放系数。
 *
 * 默认 61% 时 factor = 1，填充色原样输出（与改动前观感完全一致）；
 * 调高最多 1.4 倍、调低最少 0.15 倍。
 */
private fun notificationCenterMaterialOpacityFactor(opacityPercent: Int): Float =
    (opacityPercent / NotificationCenterMaterialOpacityBasePercent)
        .coerceIn(NotificationCenterMaterialOpacityFactorMin, NotificationCenterMaterialOpacityFactorMax)

/** 只缩放 alpha（RGB 不变），按 0..255 夹取；factor = 1 时原样返回，保证默认观感不变。 */
private fun Color.withNotificationCenterMaterialOpacity(factor: Float): Color {
    if (factor == 1f) return this
    val scaled = (alpha * 255f * factor).roundToInt().coerceIn(0, 255)
    return copy(alpha = scaled / 255f)
}

/** 分体式区域模糊 tint 的 alpha：以 [NotificationCenterRegionBlurTintAlpha] 为基准按同一 factor 缩放。 */
private fun notificationCenterRegionBlurTintAlpha(factor: Float): Float {
    if (factor == 1f) return NotificationCenterRegionBlurTintAlpha
    val scaled = (NotificationCenterRegionBlurTintAlpha * 255f * factor).roundToInt().coerceIn(0, 255)
    return scaled / 255f
}

/**
 * 两张卡共用的「玻璃」：半透明填充 + 1dp 高光描边 + [NotificationCenterPanelShape] 圆角。
 *
 * 只给非分体式（面板宿主）用；分体式浮窗的两张卡改由 [RegionBlurBackdrop] 各自区域模糊，
 * 卡自身只画 1dp 高光描边（见 [NotificationCenterGlassSurface]）。
 */
private fun Modifier.notificationCenterGlass(palette: NotificationCenterPalette): Modifier = this
    .clip(NotificationCenterPanelShape)
    .background(palette.cardGlassFill)
    .border(
        NotificationCenterGlassBorderWidth,
        palette.cardGlassBorder,
        NotificationCenterPanelShape,
    )

/**
 * 单张卡的玻璃底。
 *
 * - 非分体式：沿用 [notificationCenterGlass]（半透明填充 + 1dp 高光描边），外观与面板继续一致；
 * - 分体式：改用 [RegionBlurBackdrop] 的区域模糊，卡自身不再画半透明底色，只留 1dp 高光描边；
 *   注册成功且画上模糊后撤掉回退填充；反射失败 / 系统不支持时回退到原来的
 *   [NotificationCenterPalette.cardGlassFill]，不会出现「透明无底」。
 */
@Composable
private fun NotificationCenterGlassSurface(
    splitCards: Boolean,
    palette: NotificationCenterPalette,
    materialOpacityFactor: Float,
    modifier: Modifier = Modifier,
    drawChrome: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!drawChrome) {
        // 列表不再套一层卡片：每一行自己就是小卡，直接铺在浮窗模糊层上。
        Box(modifier = modifier, content = content)
        return
    }
    if (!splitCards) {
        Box(modifier = modifier.notificationCenterGlass(palette), content = content)
        return
    }
    // 区域模糊可用性：false 时画原来的半透明填充兜底（首帧也是先铺底，避免闪一下透明）。
    var blurReady by remember { mutableStateOf(false) }
    Box(modifier = modifier.clip(NotificationCenterPanelShape)) {
        if (!blurReady) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.cardGlassFill, NotificationCenterPanelShape),
            )
        }
        RegionBlurBackdrop(
            modifier = Modifier.matchParentSize(),
            radiusDp = NotificationCenterRegionBlurRadiusDp,
            cornerDp = NotificationCenterRegionBlurCornerDp,
            color = palette.cardGlassFill
                .copy(alpha = notificationCenterRegionBlurTintAlpha(materialOpacityFactor))
                .toArgb(),
            alpha = NotificationCenterRegionBlurAlpha,
            onBlurAvailableChanged = { blurReady = it },
        )
        content()
        // 描边最后画：区域模糊是真实 View，描边必须压在它和内容之上。
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    NotificationCenterGlassBorderWidth,
                    palette.cardGlassBorder,
                    NotificationCenterPanelShape,
                ),
        )
    }
}

/** 底部栏里单个筛选项的胶囊圆角。 */
private val NotificationCenterDockItemShape = RoundedCornerShape(16.dp)

/** 底部栏卡固定高度。 */
private val NotificationCenterDockHeight = 64.dp

private val NotificationCenterMenuShape = RoundedCornerShape(18.dp)
private val NotificationCenterClockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val EmptyHistory: StateFlow<List<NotificationHistoryItem>> = MutableStateFlow(emptyList())
private val EmptyMessageSettings: Flow<MessageSettings> = MutableStateFlow(MessageSettings())

/**
 * 卡片配色。
 *
 * [cardGlassFill] / [cardGlassBorder] 是两张卡（列表卡 + 底部栏卡）各自的「玻璃」：
 * 半透明填充（亮 / 暗各给一份 alpha）+ 1dp 高光描边，圆角统一用 [NotificationCenterPanelShape]；
 * 分体式时 [cardGlassFill] 同时作为区域模糊的着色与反射失败后的回退填充。
 * 卡与卡之间的间隙不铺任何底色。[outerContainer] / [outerBorder] 只给面板宿主的外壳用。
 */
private data class NotificationCenterPalette(
    val isDark: Boolean,
    val outerContainer: Color,
    val outerBorder: Color,
    val cardGlassFill: Color,
    val cardGlassBorder: Color,
    val titleColor: Color,
    val subColor: Color,
    val rowBg: Color,
    val rowBorder: Color,
    val dividerColor: Color,
    val accentColor: Color,
    val dangerColor: Color,
    val menuBg: Color,
    val menuBorder: Color,
    val menuScrim: Color,
    val chipBg: Color,
)

/**
 * 玻璃参数亮 / 暗各一套：`cardGlassFill` 的 alpha 就是「透出后面内容的程度」
 * （暗 0xA6≈65%、亮 0xCC≈80%），并随全局材质不透明度按 [materialOpacityFactor] 缩放；
 * `cardGlassBorder` 是对应的白色高光（暗 25%、亮 50%），不随透明度变化。
 */
private fun notificationCenterPalette(
    isDark: Boolean,
    hasWindowBlur: Boolean,
    materialOpacityFactor: Float,
): NotificationCenterPalette = if (isDark) {
    NotificationCenterPalette(
        isDark = true,
        outerContainer = if (hasWindowBlur) Color(0x521E2026) else Color(0xB81E2026),
        outerBorder = Color(0x3DFFFFFF),
        cardGlassFill = Color(0xA6252931).withNotificationCenterMaterialOpacity(materialOpacityFactor),
        cardGlassBorder = Color(0x40FFFFFF),
        titleColor = Color(0xFFF5F6F8),
        subColor = Color(0xB3F5F6F8),
        rowBg = Color(0x1FFFFFFF),
        rowBorder = Color(0x1AFFFFFF),
        dividerColor = Color(0x14FFFFFF),
        accentColor = NotificationCenterAccent,
        dangerColor = Color(0xFFFF6B6B),
        menuBg = Color(0xF22A2E36),
        menuBorder = Color(0x33FFFFFF),
        menuScrim = Color(0x73000000),
        chipBg = Color(0x1AFFFFFF),
    )
} else {
    NotificationCenterPalette(
        isDark = false,
        outerContainer = if (hasWindowBlur) Color(0x48F4F6FA) else Color(0xC8F4F6FA),
        outerBorder = Color(0x70FFFFFF),
        cardGlassFill = Color(0xCCFFFFFF).withNotificationCenterMaterialOpacity(materialOpacityFactor),
        cardGlassBorder = Color(0x80FFFFFF),
        titleColor = Color(0xFF1A1C20),
        subColor = Color(0x991A1C20),
        rowBg = Color(0x8AFFFFFF),
        rowBorder = Color(0x33FFFFFF),
        dividerColor = Color(0x14000000),
        accentColor = NotificationCenterAccent,
        dangerColor = Color(0xFFE53935),
        menuBg = Color(0xFAFFFFFF),
        menuBorder = Color(0x1F000000),
        menuScrim = Color(0x4D000000),
        chipBg = Color(0x12000000),
    )
}

/** 卡片里的一行通知（数据全部来自 [NotificationHistoryItem]，活跃小圆点来自通知栏快照）。 */
private data class NotificationCenterEntry(
    val id: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtMs: Long,
    val notificationKey: String?,
    val active: Boolean,
    val historyItem: NotificationHistoryItem,
)

/** 底部栏的一项应用筛选：包名 + 该应用在 24h 列表里的条数。 */
private data class NotificationCenterAppFilter(
    val packageName: String,
    val count: Int,
)

/**
 * 面板 / 独立宿主共用的「通知聚合」卡片（两段式）：
 * - 数据只读现有能力：`NotificationHistoryRepository.items`（全量历史）+ 通知栏快照（活跃集合）；
 * - 默认范围最近 24 小时，时间倒序平铺：筛选「全部」与选中某个应用都是同一条时间线，没有分组头；
 * - 排序方式（[NotificationCenterPrefs.layoutMode]，默认平铺事件）：
 *   0=平铺事件——不渲染底部来源条，列表卡直接占满，全部通知按时间倒序一条时间线；
 *   1=按应用分类——上=列表卡（weight 1，行，20dp 圆角），下=底部栏卡（90dp，20dp 圆角，
 *   横向「全部 / 各应用」筛选 + 最右固定「清除」），列表按所选来源过滤；顶部标题栏（标题 / ⋮）仍在两段之上；
 * - 两张卡各自一层玻璃（半透明填充 + 1dp 高光描边）；卡与卡之间的 8dp 间隙不铺底色。
 *   [splitCards] = true 时外壳（含标题栏区域）连底色/描边都不画，供分体式独立浮窗使用：
 *   两张卡各自挂 [RegionBlurBackdrop] 的区域模糊，卡自身只留 1dp 高光描边，缝隙透出后面的内容；
 *   区域模糊不可用时由卡片回退到原来的半透明填充，不会出现「透明无底」；
 * - 底部栏筛选只筛列表内容；角标 = 该筛选在 24h 列表里的条数；「清除」按当前筛选范围
 *   逐条 `cancelNotification(key)` 后删除历史（历史 Flow 自然刷新列表）；
 * - 行点击 → 按 [NotificationCenterPrefs.clickOpenMode] 打开（全屏 / 系统自由窗口，默认全屏）；
 *   窗口模式由 [NotificationCenterLauncher] 走仓库现有的
 *   [com.slideindex.app.util.FreeWindowLauncher] 通道，ROM 不支持时自动回退普通启动；
 *   长按 → 卡片内 Miuix 风格菜单（打开 / 复制文本 / 清除本条），菜单里的「打开」用与单击相反的方式；
 *   左滑超过 90% 宽 → `NotificationListenerService.cancelNotification(key)` 清除；
 * - 长按标题区域 → [onOpenFloat]（面板宿主据此弹出独立浮窗，独立浮窗里默认 no-op）；
 * - 顶部 ⋮ 菜单 → 「仅显示提醒应用」开关（默认开）+「排序方式」（平铺事件 / 按应用分类），
 *   两项都落盘 [NotificationCenterPrefs] 并即时刷新；
 * - 空态「暂无通知」，没开通知使用权时提示去开启（`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`）。
 *
 * 参数与 [HotNewsCard] 保持一致：面板宿主用 `ITEM_TYPE_COMPONENT` 分派后按 `componentType` 选择卡片。
 */
@Suppress("UNUSED_PARAMETER") // 与 HotNewsCard 共用组合签名，类型由面板宿主按 componentType 分派。
@Composable
fun NotificationCenterCard(
    componentType: String,
    modifier: Modifier = Modifier,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
    hasWindowBlur: Boolean = false,
    /** true = 分体式浮窗：外壳（底色 / 描边）全部不画，只由两张卡各自玻璃。 */
    splitCards: Boolean = false,
    onOpenFloat: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    // 卡片底色跟随全局材质不透明度：默认 61% 时 factor = 1，观感与改动前完全一致。
    val materialOpacityPercent = rememberOverlayMaterialSpec().opacityPercent
    val materialOpacityFactor = remember(materialOpacityPercent) {
        notificationCenterMaterialOpacityFactor(materialOpacityPercent)
    }
    val palette = remember(isDark, hasWindowBlur, materialOpacityFactor) {
        notificationCenterPalette(
            isDark = isDark,
            hasWindowBlur = hasWindowBlur,
            materialOpacityFactor = materialOpacityFactor,
        )
    }

    // 面板宿主是普通 ComposeView（没有 @AndroidEntryPoint），拿不到 @Inject 构造的仓库；
    // 从 application 的 Hilt EntryPoint 取，取不到就退回空数据而不是让卡片崩掉。
    val appDependencies = remember(context) {
        runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                AppGraphEntryPoint::class.java,
            ).dependencies()
        }.getOrNull()
    }
    val historyRepository = appDependencies?.notificationHistoryRepository
    val settingsRepository = appDependencies?.settingsRepository

    val history by (historyRepository?.items ?: EmptyHistory).collectAsState()
    // 「允许提醒的应用」名单来自主设置（enabledPackages 减去 disabledPackages）；
    // 面板是独立 ComposeView，拿不到 @HiltViewModel，只能直接收集仓库的 Flow。
    val messageSettings by (settingsRepository?.messageReminderSettings ?: EmptyMessageSettings)
        .collectAsState(
            initial = settingsRepository?.readSnapshot()?.messageReminderSettings
                ?: MessageSettings(),
        )

    var listenerEnabled by remember {
        mutableStateOf(MediaSessionHelper.isNotificationListenerEnabled(context))
    }
    // 面板不会因为去了系统设置而重建：没开启时每 1.5s 复查一次，开完回来立刻能用。
    LaunchedEffect(listenerEnabled) {
        if (listenerEnabled) return@LaunchedEffect
        while (!listenerEnabled) {
            delay(1_500L)
            listenerEnabled = MediaSessionHelper.isNotificationListenerEnabled(context)
        }
    }

    // 让监听服务重发一次「通知栏此刻有什么」，否则活跃小圆点要等下一次投递才出现。
    LaunchedEffect(Unit) {
        runCatching {
            OverlayStatePort.requestActiveNotificationsPublish(context.applicationContext)
        }
    }
    val activeSnapshots by OverlayStatePort.activeNotificationSnapshots.collectAsState()
    val activeKeys: Set<String> = remember(activeSnapshots) {
        val mirrored = activeSnapshots
        if (mirrored != null) {
            mirrored.mapTo(HashSet()) { it.key }
        } else {
            runCatching {
                MediaNotificationListener.instance?.activeNotifications?.mapTo(HashSet()) { it.key }
            }.getOrNull().orEmpty()
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    var onlyReminderApps by remember {
        mutableStateOf(NotificationCenterPrefs.onlyReminderApps(context))
    }
    // 排序方式：0=平铺事件（默认，不显示底部来源条）/ 1=按应用分类（显示来源条并按其过滤）。
    var layoutMode by remember { mutableIntStateOf(NotificationCenterPrefs.layoutMode(context)) }
    var showTopMenu by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<NotificationCenterEntry?>(null) }

    val selfPackage = context.packageName
    // null = 不过滤；否则只留「允许提醒的应用」名单里的包名。
    val allowedPackages = remember(onlyReminderApps, messageSettings) {
        if (onlyReminderApps) {
            messageSettings.enabledPackages - messageSettings.disabledPackages
        } else {
            null
        }
    }
    val entries = remember(history, activeKeys, nowMs, selfPackage, allowedPackages) {
        buildNotificationCenterEntries(
            history = history,
            activeKeys = activeKeys,
            nowMs = nowMs,
            selfPackage = selfPackage,
            allowedPackages = allowedPackages,
        )
    }
    // 两段式的筛选态：只筛列表内容，底部栏的应用清单与总数始终按未筛选的 entries 算。
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    // 设置页与卡片 ⋮ 菜单共享同一份 prefs：监听变更，任一入口改完另一处即时生效。
    DisposableEffect(context) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            onlyReminderApps = NotificationCenterPrefs.onlyReminderApps(context)
            val nextLayout = NotificationCenterPrefs.layoutMode(context)
            if (nextLayout == NotificationCenterPrefs.LAYOUT_MODE_FLAT) selectedPackage = null
            layoutMode = nextLayout
        }
        NotificationCenterPrefs.registerChangeListener(context, listener)
        onDispose { NotificationCenterPrefs.unregisterChangeListener(context, listener) }
    }
    val appFilters = remember(entries) { buildNotificationCenterAppFilters(entries) }
    // 选中的应用被清空 / 掉出 24h 窗口时先按「全部」渲染，避免清空筛选后闪一帧空态；
    // 状态本身由下面的 LaunchedEffect 复位。
    // 平铺模式不渲染来源条，也不参与来源过滤：即便之前选过某个应用，也按「全部」渲染。
    val activePackageFilter = selectedPackage?.takeIf { packageName ->
        layoutMode == NotificationCenterPrefs.LAYOUT_MODE_BY_APP &&
            appFilters.any { it.packageName == packageName }
    }
    // 平铺：筛选后仍是 entries 的时间倒序，不再按应用分组。
    val visibleEntries = remember(entries, activePackageFilter) {
        val packageFilter = activePackageFilter
        if (packageFilter == null) entries else entries.filter { it.packageName == packageFilter }
    }
    LaunchedEffect(appFilters, selectedPackage) {
        val packageFilter = selectedPackage ?: return@LaunchedEffect
        if (appFilters.none { it.packageName == packageFilter }) {
            selectedPackage = null
        }
    }
    val listState = rememberLazyListState()
    val dockListState = rememberLazyListState()

    // 和外层面板协商滑动：纵向到边界才交还面板；横向（行左滑清除、底部栏筛选条）
    // 一律由卡片接管，否则面板横向翻页会把底部栏的滚动抢走。
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var dockBounds by remember { mutableStateOf(Rect.Zero) }
    val composeHost = remember(view) {
        generateSequence(view as android.view.View?) { it.parent as? android.view.View }
            .firstOrNull { it is androidx.compose.ui.platform.ComposeView }
    }
    DisposableEffect(composeHost, listState, dockListState) {
        val probe = object : NotificationCenterScrollProbe {
            override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
                if (delta == 0f) return false
                val point = Offset(x, y)
                val inList = listBounds.contains(point)
                val inDock = dockBounds.contains(point)
                if (axis != 0) {
                    // 底部栏：只有筛选条还能往那一侧滚时才拦横向手势，滚到头就把翻页交还面板。
                    if (inDock) {
                        return if (delta < 0f) {
                            dockListState.canScrollForward
                        } else {
                            dockListState.canScrollBackward
                        }
                    }
                    // 行左滑清除：卡片自己消费，始终不交还。
                    return inList
                }
                if (!inList) return false
                return if (delta < 0f) {
                    listState.canScrollForward
                } else {
                    listState.canScrollBackward
                }
            }
        }
        composeHost?.setTag(NOTIFICATION_CENTER_SCROLL_PROBE_TAG, probe)
        onDispose {
            if (composeHost?.getTag(NOTIFICATION_CENTER_SCROLL_PROBE_TAG) === probe) {
                composeHost.setTag(NOTIFICATION_CENTER_SCROLL_PROBE_TAG, null)
            }
        }
    }

    // 打开：单击按设置的方式（全屏 / 自由窗口），长按菜单里的「打开」用相反方式。
    // 窗口模式统一走仓库的 FreeWindowLauncher 通道；失败则回退到这里：
    // 历史仓库的 replay 走 contentIntent / PendingIntent 那一整套链路，全部失败才退回「打开应用」。
    val openEntry: (NotificationCenterEntry, Boolean) -> Unit = { entry, windowed ->
        scope.launch {
            val result = NotificationCenterLauncher.open(
                context = context,
                item = entry.historyItem,
                windowed = windowed,
                // 每次点击现读设置：设置页改完自由窗口参数不需要重建卡片。
                settings = settingsRepository?.readSnapshot() ?: AppSettings(),
            ) {
                val replay = runCatching { historyRepository?.replay(entry.historyItem) }.getOrNull()
                replay is NotificationReplayResult.Success ||
                    runCatching { historyRepository?.openTargetApp(entry.packageName) == true }
                        .getOrDefault(false)
            }
            when (result) {
                NotificationCenterOpenResult.OPENED -> Unit
                NotificationCenterOpenResult.WINDOWED_FALLBACK -> Toast.makeText(
                    context,
                    R.string.notification_center_open_expired_fullscreen,
                    Toast.LENGTH_SHORT,
                ).show()
                NotificationCenterOpenResult.FAILED -> Toast.makeText(
                    context,
                    R.string.notification_center_open_failed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            runCatching { WidgetPopupOverlayWindow.dismiss() }
        }
    }

    val copyEntry: (NotificationCenterEntry) -> Unit = { entry ->
        val text = buildString {
            if (entry.title.isNotBlank()) append(entry.title.trim())
            if (entry.text.isNotBlank()) {
                if (isNotEmpty()) append('\n')
                append(entry.text.trim())
            }
        }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val copied = clipboard != null && runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText("notification", text))
        }.isSuccess
        Toast.makeText(
            context,
            if (copied) R.string.notification_center_copied else R.string.notification_center_copy_failed,
            Toast.LENGTH_SHORT,
        ).show()
    }

    val clearEntry: (NotificationCenterEntry) -> Unit = { entry ->
        val listener = MediaNotificationListener.instance
        val key = entry.notificationKey
        val cleared = when {
            // 没有 key：本来就不在通知栏里，直接从列表移除。
            key.isNullOrBlank() -> true
            listener == null -> false
            else -> runCatching { listener.cancelNotification(key) }.isSuccess
        }
        Toast.makeText(
            context,
            if (cleared) {
                R.string.notification_center_clear_done
            } else {
                R.string.notification_center_clear_unavailable
            },
            Toast.LENGTH_SHORT,
        ).show()
        scope.launch {
            runCatching { historyRepository?.delete(entry.historyItem.id) }
        }
    }

    // 底部栏「清除」：只清当前筛选范围内的条目。逐条 cancelNotification 后删除历史，
    // 历史仓库是 Flow，删除自然触发列表刷新（与单条清除同一条链路）。
    val clearScope: () -> Unit = {
        val targets = visibleEntries
        if (targets.isNotEmpty()) {
            val listener = MediaNotificationListener.instance
            val hasNotificationKey = targets.any { !it.notificationKey.isNullOrBlank() }
            targets.forEach { entry ->
                val key = entry.notificationKey
                if (!key.isNullOrBlank()) {
                    listener?.let { runCatching { it.cancelNotification(key) } }
                }
            }
            Toast.makeText(
                context,
                if (hasNotificationKey && listener == null) {
                    context.getString(R.string.notification_center_clear_unavailable)
                } else {
                    context.getString(R.string.notification_center_clear_batch_done, targets.size)
                },
                Toast.LENGTH_SHORT,
            ).show()
            scope.launch {
                targets.forEach { entry ->
                    runCatching { historyRepository?.delete(entry.historyItem.id) }
                }
            }
        }
    }

    val subtitle = stringResource(R.string.notification_center_subtitle, visibleEntries.size)

    Box(modifier = modifier.fillMaxSize().clip(NotificationCenterOuterShape)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    // 分体式浮窗：窗口是全透明的，外壳连底色/描边都不画（8dp 间隙因此能透出后面
                    // 的内容），玻璃下放到下面两张卡各自身上；面板宿主仍保留外壳底色。
                    if (splitCards) {
                        Modifier
                    } else {
                        Modifier
                            .background(palette.outerContainer)
                            .border(1.dp, palette.outerBorder, NotificationCenterOuterShape)
                    },
                )
                .padding(
                    start = 10.dp,
                    end = 10.dp,
                    // 外壳不再为顶部 chrome 预留高度：内容 7dp 贴顶，顶部给透明拖动热区（不占布局）。
                    top = 7.dp + topExtraPadding,
                    bottom = 9.dp + bottomExtraPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 长按标题区域 → 独立浮窗（与热点资讯卡片同一交互）；面板宿主传入的实现
                // 会先关面板再开窗，独立浮窗里默认 no-op。
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(onOpenFloat) {
                            detectTapGestures(onLongPress = { onOpenFloat() })
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(palette.accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = palette.accentColor,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.notification_center_title),
                            color = palette.titleColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            color = palette.subColor,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { showTopMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.notification_center_more),
                        tint = palette.subColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // 两段式第一段：列表卡（时间倒序的平铺行）。宽高由外层 Column 的 weight 分配。
            // 分体式时底色改由 RegionBlurBackdrop 的区域模糊负责，卡自身只留 1dp 描边。
            NotificationCenterGlassSurface(
                splitCards = splitCards,
                palette = palette,
                materialOpacityFactor = materialOpacityFactor,
                drawChrome = false,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    !listenerEnabled -> CardHint(
                        text = stringResource(R.string.notification_center_permission_hint),
                        palette = palette,
                        onClick = { openNotificationListenerSettings(context) },
                    )
                    visibleEntries.isEmpty() -> CardHint(
                        text = stringResource(
                            if (onlyReminderApps) {
                                R.string.notification_center_empty_filtered
                            } else {
                                R.string.notification_center_empty
                            },
                        ),
                        palette = palette,
                    )
                    // 「全部」与选中某个应用都是同一条时间线：不分组、没有组头。
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { listBounds = it.boundsInRoot() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(items = visibleEntries, key = { it.id }) { entry ->
                            NotificationCenterRow(
                                entry = entry,
                                palette = palette,
                                onClick = {
                                    // 每次点击现读 prefs：设置页改完回来不需要重建卡片。
                                    val windowed = NotificationCenterPrefs.clickOpenMode(context) ==
                                        NotificationCenterPrefs.CLICK_OPEN_WINDOW
                                    openEntry(entry, windowed)
                                },
                                onLongClick = { menuTarget = entry },
                                onSwipedOut = { clearEntry(entry) },
                            )
                        }
                    }
                }
            }

            // 两段式第二段：底部栏卡（全部 / 各应用筛选 + 最右固定「清除」）。
            // 只有「按应用分类」才渲染；平铺事件整块不显示，列表卡直接占满剩余高度。
            // 卡面（分体式时的区域模糊）由 NotificationCenterGlassSurface 统一提供。
            if (layoutMode == NotificationCenterPrefs.LAYOUT_MODE_BY_APP) {
                NotificationCenterGlassSurface(
                    splitCards = splitCards,
                    palette = palette,
                    materialOpacityFactor = materialOpacityFactor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(NotificationCenterDockHeight),
                ) {
                    NotificationCenterFilterDock(
                        apps = appFilters,
                        totalCount = entries.size,
                        selectedPackage = activePackageFilter,
                        palette = palette,
                        canClear = visibleEntries.isNotEmpty(),
                        state = dockListState,
                        onSelectAll = { selectedPackage = null },
                        onSelectApp = { packageName -> selectedPackage = packageName },
                        onClear = clearScope,
                        // 横向手势协商要用底部栏滚动区在根组合里的边界，见上方的 scroll probe。
                        scrollBoundsModifier = Modifier.onGloballyPositioned {
                            dockBounds = it.boundsInRoot()
                        },
                    )
                }
            }
        }

        val target = menuTarget
        if (target != null) {
            NotificationCenterActionMenu(
                palette = palette,
                onDismiss = { menuTarget = null },
                onOpen = {
                    menuTarget = null
                    // 与单击相反：单击全屏 → 菜单「打开」走窗口；单击窗口 → 菜单「打开」走全屏。
                    val windowed = NotificationCenterPrefs.clickOpenMode(context) !=
                        NotificationCenterPrefs.CLICK_OPEN_WINDOW
                    openEntry(target, windowed)
                },
                onCopy = {
                    menuTarget = null
                    copyEntry(target)
                },
                onClear = {
                    menuTarget = null
                    clearEntry(target)
                },
            )
        }

        if (showTopMenu) {
            NotificationCenterTopMenu(
                palette = palette,
                onlyReminderApps = onlyReminderApps,
                layoutMode = layoutMode,
                onToggleOnlyReminderApps = {
                    val next = !onlyReminderApps
                    onlyReminderApps = next
                    NotificationCenterPrefs.setOnlyReminderApps(context, next)
                    showTopMenu = false
                },
                onSelectLayoutMode = { next ->
                    layoutMode = next
                    NotificationCenterPrefs.setLayoutMode(context, next)
                    // 切回平铺时把来源筛选一起清掉，避免下次切回来还停在某个应用上。
                    if (next == NotificationCenterPrefs.LAYOUT_MODE_FLAT) selectedPackage = null
                    showTopMenu = false
                },
                onDismiss = { showTopMenu = false },
            )
        }
    }
}

@Composable
private fun CardHint(
    text: String,
    palette: NotificationCenterPalette,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (onClick != null) palette.accentColor else palette.subColor,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/**
 * 两段式的第二段：底部栏卡。
 *
 * 横向滚动区里依次是「全部」+ 每个有通知的应用；「清除」固定在最右、不参与滚动。
 * 角标就是该筛选在 24h 列表里的条数（与列表内容同一口径）。
 *
 * 卡面（非分体式的半透明填充 / 分体式的区域模糊 + 描边）由 [NotificationCenterGlassSurface] 提供，
 * 这里只负责铺满它、排底部栏内容。
 */
@Composable
private fun NotificationCenterFilterDock(
    apps: List<NotificationCenterAppFilter>,
    totalCount: Int,
    selectedPackage: String?,
    palette: NotificationCenterPalette,
    canClear: Boolean,
    state: LazyListState,
    onSelectAll: () -> Unit,
    onSelectApp: (String) -> Unit,
    onClear: () -> Unit,
    scrollBoundsModifier: Modifier = Modifier,
) {
    // 底部来源条：点「全部」/ 某应用 / 清除都给一次轻触感，和面板其它点按一致。
    val haptic = LocalHapticFeedback.current
    fun tick() {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            modifier = scrollBoundsModifier
                .weight(1f)
                .fillMaxHeight(),
            state = state,
            contentPadding = PaddingValues(start = 6.dp, end = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "filter:all") {
                NotificationCenterDockFilter(
                    label = stringResource(R.string.notification_center_filter_all),
                    count = totalCount,
                    selected = selectedPackage == null,
                    palette = palette,
                    onClick = {
                        tick()
                        onSelectAll()
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(palette.accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = palette.accentColor,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            items(items = apps, key = { it.packageName }) { app ->
                val label = rememberNotificationCenterAppLabel(app.packageName)
                val icon = rememberNotificationCenterAppIcon(app.packageName)
                NotificationCenterDockFilter(
                    label = label,
                    count = app.count,
                    selected = selectedPackage == app.packageName,
                    palette = palette,
                    onClick = {
                        tick()
                        onSelectApp(app.packageName)
                    },
                ) {
                    NotificationCenterDockAppGlyph(
                        icon = icon,
                        label = label,
                        palette = palette,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .width(0.5.dp)
                .height(40.dp)
                .background(palette.dividerColor),
        )
        NotificationCenterDockClear(
            enabled = canClear,
            palette = palette,
            onClick = {
                tick()
                onClear()
            },
        )
    }
}

/** 「全部」/ 单个应用：图标 + 文案 + 右上角条数角标；选中时整颗胶囊用强调色淡填充。 */
@Composable
private fun NotificationCenterDockFilter(
    label: String,
    count: Int,
    selected: Boolean,
    palette: NotificationCenterPalette,
    onClick: () -> Unit,
    glyph: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .clip(NotificationCenterDockItemShape)
            .background(
                if (selected) {
                    palette.accentColor.copy(alpha = if (palette.isDark) 0.26f else 0.13f)
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            glyph()
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-3).dp)
                        .heightIn(min = 13.dp)
                        .clip(CircleShape)
                        .background(palette.accentColor)
                        .padding(horizontal = 3.5.dp, vertical = 0.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (count > 99) "99+" else count.toString(),
                        color = Color.White,
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (selected) palette.accentColor else palette.titleColor,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 56.dp),
        )
    }
}

/** 侧栏里的应用图标：拿不到图标时退回首字母块，避免只剩一条空胶囊。 */
@Composable
private fun NotificationCenterDockAppGlyph(
    icon: ImageBitmap?,
    label: String,
    palette: NotificationCenterPalette,
) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit,
        )
    } else {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.chipBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.take(1),
                color = palette.subColor,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

/** 最右固定的「清除」项：清当前筛选范围。没有可清条目时置灰。 */
@Composable
private fun NotificationCenterDockClear(
    enabled: Boolean,
    palette: NotificationCenterPalette,
    onClick: () -> Unit,
) {
    val tint = if (enabled) palette.dangerColor else palette.subColor.copy(alpha = 0.45f)
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(min = 48.dp)
            .clip(NotificationCenterDockItemShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(palette.dangerColor.copy(alpha = if (palette.isDark) 0.20f else 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.notification_center_clear_all),
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun NotificationCenterRow(
    entry: NotificationCenterEntry,
    palette: NotificationCenterPalette,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipedOut: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 点击/长按/滑出都会触发“打开应用或清理条目”，可能当场拆掉这个 ComposeView；
    // 若在 pointer 事件分发过程中同步拆节点，Compose 会在 detach 时对已 resume 的
    // continuation 再 resume 一次，抛 "Already resumed"。统一 post 到下一帧执行。
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    fun defer(action: () -> Unit) {
        mainHandler.post(action)
    }
    val icon = rememberNotificationCenterAppIcon(entry.packageName)
    var swipeOffset by remember(entry.id) { mutableFloatStateOf(0f) }
    var titleLines by remember(entry.id) { mutableIntStateOf(1) }

    fun settleBack() {
        if (swipeOffset == 0f) return
        scope.launch {
            animate(
                initialValue = swipeOffset,
                targetValue = 0f,
                animationSpec = tween(durationMillis = 160),
            ) { value, _ -> swipeOffset = value }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(65.dp)
            .offset { IntOffset(swipeOffset.roundToInt(), 0) }
            .clip(NotificationCenterRowShape)
            .background(palette.rowBg)
            .border(0.5.dp, palette.rowBorder, NotificationCenterRowShape)
            .pointerInput(entry.id) {
                detectTapGestures(
                    onTap = { defer(onClick) },
                    onLongPress = { defer(onLongClick) },
                )
            }
            .pointerInput(entry.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        swipeOffset = (swipeOffset + dragAmount)
                            .coerceIn(-size.width.toFloat(), 0f)
                    },
                    onDragEnd = {
                        if (size.width > 0 && swipeOffset <= -size.width * 0.9f) {
                            swipeOffset = 0f
                            defer(onSwipedOut)
                        } else {
                            settleBack()
                        }
                    },
                    onDragCancel = { settleBack() },
                )
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Fit,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.chipBg),
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.active) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(palette.accentColor),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = entry.title.ifBlank { entry.packageName },
                    color = palette.titleColor,
                    fontSize = 13.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { titleLines = it.lineCount },
                )
            }
            if (entry.text.isNotBlank()) {
                Text(
                    text = entry.text,
                    color = palette.subColor,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = if (titleLines >= 2) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatNotificationCenterClock(entry.postedAtMs),
            color = palette.subColor,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

/**
 * 长按菜单。面板卡片挂在 WindowManager 的 ComposeView 里，既没有 MiuixTheme 也没有 TopLayer 宿主，
 * 因此这里用同一套卡片配色在卡片内部画一份 Miuix 风格的圆角菜单（行高、分隔线、取消项一致），
 * 不走 `OverlayDropdownDialog` / `Dialog`（浮层上下文起不了窗口对话）。
 */
@Composable
private fun NotificationCenterActionMenu(
    palette: NotificationCenterPalette,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
) {
    val noIndication = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.menuScrim)
            .clickable(
                interactionSource = noIndication,
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(NotificationCenterMenuShape)
                .background(palette.menuBg)
                .border(0.5.dp, palette.menuBorder, NotificationCenterMenuShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            ActionMenuRow(stringResource(R.string.notification_center_menu_open), palette.titleColor, onOpen)
            ActionMenuDivider(palette)
            ActionMenuRow(stringResource(R.string.notification_center_menu_copy), palette.titleColor, onCopy)
            ActionMenuDivider(palette)
            ActionMenuRow(stringResource(R.string.notification_center_menu_clear), palette.dangerColor, onClear)
            ActionMenuDivider(palette)
            ActionMenuRow(stringResource(R.string.notification_center_menu_cancel), palette.subColor, onDismiss)
        }
    }
}

/**
 * 卡片顶部菜单（点右上角 ⋮ 弹出）。
 *
 * 与长按菜单同一套卡内绘制：面板宿主是 WindowManager 里的普通 ComposeView，
 * 没有 MiuixTheme / TopLayer，起不了系统对话框。
 */
@Composable
private fun NotificationCenterTopMenu(
    palette: NotificationCenterPalette,
    onlyReminderApps: Boolean,
    layoutMode: Int,
    onToggleOnlyReminderApps: () -> Unit,
    onSelectLayoutMode: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val noIndication = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.menuScrim)
            .clickable(
                interactionSource = noIndication,
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(NotificationCenterMenuShape)
                .background(palette.menuBg)
                .border(0.5.dp, palette.menuBorder, NotificationCenterMenuShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            ActionMenuRow(
                label = stringResource(R.string.notification_center_menu_only_reminder_apps),
                color = palette.titleColor,
                onClick = onToggleOnlyReminderApps,
                trailing = if (onlyReminderApps) "✓" else null,
            )
            ActionMenuDivider(palette)
            ActionMenuSectionLabel(
                label = stringResource(R.string.notification_center_menu_sort_mode),
                palette = palette,
            )
            ActionMenuRow(
                label = stringResource(R.string.notification_center_layout_flat),
                color = palette.titleColor,
                onClick = { onSelectLayoutMode(NotificationCenterPrefs.LAYOUT_MODE_FLAT) },
                trailing = if (layoutMode == NotificationCenterPrefs.LAYOUT_MODE_FLAT) "✓" else null,
            )
            ActionMenuDivider(palette)
            ActionMenuRow(
                label = stringResource(R.string.notification_center_layout_by_app),
                color = palette.titleColor,
                onClick = { onSelectLayoutMode(NotificationCenterPrefs.LAYOUT_MODE_BY_APP) },
                trailing = if (layoutMode == NotificationCenterPrefs.LAYOUT_MODE_BY_APP) "✓" else null,
            )
        }
    }
}

@Composable
private fun ActionMenuRow(
    label: String,
    color: Color,
    onClick: () -> Unit,
    /** 行尾状态标记（如已开启的 ✓）；null 表示不显示。 */
    trailing: String? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(text = label, color = color, fontSize = 13.sp, maxLines = 1)
        if (trailing != null) {
            Text(
                text = trailing,
                color = color,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * 菜单里的分组标题（如「排序方式」）。
 *
 * 只做说明、不可点：不挂 clickable，避免被当成一个空动作项。
 */
@Composable
private fun ActionMenuSectionLabel(
    label: String,
    palette: NotificationCenterPalette,
) {
    Text(
        text = label,
        color = palette.subColor,
        fontSize = 11.sp,
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun ActionMenuDivider(palette: NotificationCenterPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(0.5.dp)
            .background(palette.dividerColor),
    )
}

@Composable
private fun rememberNotificationCenterAppIcon(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    var icon by remember(packageName) { mutableStateOf(PickerAppIconBitmap.peek(packageName)) }
    LaunchedEffect(packageName) {
        if (icon == null) {
            icon = PickerAppIconBitmap.load(context, packageName)
        }
    }
    return icon
}

@Composable
private fun rememberNotificationCenterAppLabel(packageName: String): String {
    val context = LocalContext.current
    var label by remember(packageName) { mutableStateOf<String?>(null) }
    LaunchedEffect(packageName) {
        label = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.applicationContext.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrNull()
        }
    }
    return label ?: packageName.substringAfterLast('.')
}

private fun buildNotificationCenterEntries(
    history: List<NotificationHistoryItem>,
    activeKeys: Set<String>,
    nowMs: Long,
    selfPackage: String,
    /** null = 不过滤；否则只保留该包名集合里的通知。 */
    allowedPackages: Set<String>? = null,
): List<NotificationCenterEntry> {
    val cutoff = nowMs - NOTIFICATION_CENTER_WINDOW_MS
    return history.asSequence()
        .filter { !it.hidden }
        .filter { it.packageName.isNotBlank() && it.packageName != selfPackage }
        .filter { allowedPackages == null || it.packageName in allowedPackages }
        .filter { it.postedAtMs >= cutoff }
        .sortedByDescending { it.postedAtMs }
        .map { item ->
            NotificationCenterEntry(
                id = item.id,
                packageName = item.packageName,
                title = item.title,
                text = item.text,
                postedAtMs = item.postedAtMs,
                notificationKey = item.notificationKey,
                active = item.notificationKey?.let { it in activeKeys } == true,
                historyItem = item,
            )
        }
        .toList()
}

/**
 * 底部栏的应用清单：每个应用一项 + 条数。
 *
 * [entries] 已是时间倒序，`groupBy` 保留首次出现顺序，所以这里天然也是「最近有通知的应用在前」。
 */
private fun buildNotificationCenterAppFilters(
    entries: List<NotificationCenterEntry>,
): List<NotificationCenterAppFilter> = entries
    .groupBy { it.packageName }
    .map { (packageName, items) -> NotificationCenterAppFilter(packageName, items.size) }

private fun formatNotificationCenterClock(postedAtMs: Long): String = runCatching {
    Instant.ofEpochMilli(postedAtMs).atZone(ZoneId.systemDefault())
        .format(NotificationCenterClockFormatter)
}.getOrDefault("")

private fun openNotificationListenerSettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // 部分 ROM 没实现该 Settings 动作：失败就保持原样，不能把面板一起拖崩。
    runCatching { context.startActivity(intent) }
}
