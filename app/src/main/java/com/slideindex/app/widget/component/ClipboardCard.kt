package com.slideindex.app.widget.component

import android.content.ClipData
import android.content.ClipDescription
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.DragEvent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.slideindex.app.R
import com.slideindex.app.clipboard.ClipboardDragClipHelper
import com.slideindex.app.clipboard.ClipboardDragShareFallback
import com.slideindex.app.clipboard.ClipboardEntry
import com.slideindex.app.clipboard.ClipboardEntryType
import com.slideindex.app.clipboard.ClipboardForeground
import com.slideindex.app.clipboard.ClipboardHtmlParser
import com.slideindex.app.clipboard.ClipboardImageStore
import com.slideindex.app.clipboard.ClipboardWriter
import com.slideindex.app.clipboard.hasImageContent
import com.slideindex.app.clipboard.isLocalFileUriEntry
import com.slideindex.app.clipboard.resolvedImageFileNames
import com.slideindex.app.clipboard.monitor.ClipboardMonitorStatusPort
import com.slideindex.app.clipboardfloat.ClipboardFloatHistoryAccess
import com.slideindex.app.clipboardfloat.ClipboardPasteCoordinator
import com.slideindex.app.clipboardfloat.PasteResult
import com.slideindex.app.clipboardoverlay.ClipboardOverlayIntents
import com.slideindex.app.iconpack.IconThemeStore
import com.slideindex.app.ui.AppIconOverride
import com.slideindex.app.ui.GlobalIconStore
import com.slideindex.app.di.OverlayDependencyAccess
import com.slideindex.app.ocr.MlKitTextRecognizer
import com.slideindex.app.overlay.FloatBallPickResult
import com.slideindex.app.overlay.FloatBallTextPick
import com.slideindex.app.overlay.FloatBallTranslateCoordinator
import com.slideindex.app.overlay.PickContentKind
import com.slideindex.app.overlay.PickResultContentOrigin
import com.slideindex.app.overlay.PickResultTextSource
import com.slideindex.app.overlay.ScreenPinManager
import com.slideindex.app.overlay.WidgetPopupOverlayWindow
import com.slideindex.app.overlay.overlayHostContext
import com.slideindex.app.overlay.pickresult.PickResultHostAccess
import com.slideindex.app.overlay.pickresult.PickResultTextMode
import com.slideindex.app.overlay.searchpanel.SearchPanelOverlayWindow
import com.slideindex.app.overlay.searchpanel.SearchPanelQueryBridge
import com.slideindex.app.service.SlideIndexAccessibilityService
import com.slideindex.app.settings.ClipboardFloatEntryClickAction
import com.slideindex.app.settings.ClipboardFloatListStyle
import com.slideindex.app.settings.ClipboardHistoryCapacity
import com.slideindex.app.translate.TranslateTargetLanguages
import com.slideindex.app.translate.TranslateTargetResolver
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 日期分组卡的圆角（对齐一墨的 16dp）。 */
internal val ClipboardGroupShape = RoundedCornerShape(16.dp)

/** 分类 tab / 搜索框的胶囊形状。 */
private val ClipboardCapsuleShape = RoundedCornerShape(percent = 50)

/** 卡内图片 / 工具条选中项的圆角。 */
private val ClipboardThumbShape = RoundedCornerShape(10.dp)

/** 长按工具条的圆角（胶囊）。 */
private val ClipboardActionBarShape = RoundedCornerShape(18.dp)

// 卡身菜单已移到窗口级 `ClipboardItemMenuOverlayWindow`：卡内原地渲染会被面板 / 浮窗
// 的边界裁掉，菜单必须是一层独立的全屏悬浮窗。

/** 拖影的圆角 / 细边 / 阴影（与卡身 16dp 圆角对齐）。 */
private const val ClipboardDragCornerDp = 16f
private const val ClipboardDragBorderDp = 1f
private const val ClipboardDragShadowDp = 2f

/**
 * 瀑布流一页的条数。
 *
 * 滚到底再按同样条数把 `loadPage(limit)` 的 limit 往上加（底层是 keyset 查询，不是 offset），
 * 首屏不一次拉完整个历史；上限由 [ClipboardHistoryCapacity] 的当前设置兜住。
 */
private const val ClipboardCardPageSize = 40

/** 瀑布流末尾「加载更多」哨兵 item 的 key：独立对象，不会和条目 id 撞。 */
private const val ClipboardLoadMoreKey = "__clipboard_load_more__"

/** 长按工具条下滑进入取消态所需的位移（dp）。 */
private const val ClipboardActionCancelDp = 48f

/** 「保存到相册」的目标相册目录（与 `ClipboardPreviewOverlayWindow` 一致）。 */
private const val ClipboardGalleryRelativePath = "Pictures/XGesture"

/** 图片缩略图宽高比的夹取范围：太扁 / 太长的截图都会把卡片压变形。 */
private const val ClipboardThumbnailRatioMin = 0.6f
private const val ClipboardThumbnailRatioMax = 1.8f
private const val ClipboardThumbnailRatioDefault = 0.75f

/** 图标字重：与仓库里 `MiuixIcons.Symbol.X.at(430f)` 的既有写法一致。 */
private const val ClipboardIconWeight = 430f

/** 收藏 / 取消收藏在工具条里的暖色（主题 primary 之外唯一允许的强调色）。 */
internal val ClipboardFavoriteWarmColor = Color(0xFFFF9A2E)

/** 底部类型栏右侧给浮窗右下角缩放手柄让出的宽度（dp）。 */
private const val ClipboardTabsBottomHandleInsetDp = 18f

/** 底部类型栏底部预留高度（dp，与中间上滑把手横条高度一致）。 */
private const val ClipboardTabsBottomReserveDp = 3.5f

/**
 * 拖拽投放成功后，给宿主的媒体镜像留的读取余量（毫秒）。
 *
 * 与 `HistoryEntryDragHelper` 同一口径：宿主松手时已经拿到 URI，但异步拷贝可能还没读完，
 * 立即回收会把正在读的文件删掉。
 */
private const val ClipboardDragMirrorGraceMs = 8_000L

/**
 * 菜单「粘贴」时「收起我们自己的窗口 → 调无障碍粘贴」之间的等待（毫秒）。
 *
 * `removeView` / composition 销毁都是排到主线程下一拍才真正生效的，无障碍窗口栈
 * 需要这段时间把焦点还回目标 App 的输入框；不留这段就会稳定拿到 `NO_EDITABLE_FOCUS`。
 */
private const val ClipboardPasteWindowSettleMs = 200L

/**
 * 原图解不出来时的兜底上限（最长边 px）。
 *
 * 卡片缩略图的预算是 384px（`loadEntryThumbnailsForPreview`），拿它去编辑 / 钉屏一定糊；
 * 原图解码按**不采样**走，只有超大图触发 OOM 才退回这个显示级上限（与
 * `ClipboardImageStore.loadBitmap` 的 `DISPLAY_MAX_SIDE_PX` 同档）。
 */
private const val ClipboardOriginalFallbackMaxSidePx = 2048

// ── 工具条（一墨反编译实证参数）──────────────────────────────────────────────

/** 工具条 / 卡头图标的统一边长：iconoir 原图 24 视口，按 16dp 渲染。 */
private val ClipboardActionIconSize = 16.dp

/**
 * 一墨工具条胶囊圆角半径（dp）。
 *
 * 它同时是**整套工具条尺寸的缩放基准**（[ClipboardActionBarScale]）；必须与
 * [ClipboardActionBarShape] 的 18dp 保持一致，否则滑块 / 内边距会和外壳圆角对不上。
 */
private const val ClipboardActionBarRadius = 18f

/** 一墨公式：`scale = radius * 0.75`（18dp → 13.5）。 */
private const val ClipboardActionBarScale = ClipboardActionBarRadius * 0.75f

/** 滑块位移 / 分割线淡出的动效时长（一墨 150ms）。 */
private const val ClipboardActionBarAnimMs = 150

/**
 * 选中项底色：`primary` 12% 的小圆角矩形（不是胶囊）。
 *
 * 一墨原来那套「白色 18% 滑块 + 150ms 位移动画」在浅色工具条上几乎看不见（白底白滑块），
 * 已整层去掉，改成选中项自己带主题色淡底。
 */
private const val ClipboardActionBarSelectedBgAlpha = 0.12f

/** 选中项底色的圆角：10~12dp 区间取 11dp，既不方也不会接近圆形。 */
private val ClipboardActionBarItemShape = RoundedCornerShape(11.dp)

/** 工具条一格的固定高度：只留 16dp 图标，格子按触摸目标给到 40dp。 */
private val ClipboardActionBarItemHeight = 40.dp

/** 工具条左右内边距：只留「项宽总和 + 左右各 6dp」，不再用一墨的 40×scale 大边距。 */
private val ClipboardActionBarPaddingH = 6.dp

/** 分割线：`outline` 60% 透明、1dp 宽、13dp 高、水平偏移 -0.5dp（压在两项交界上）。 */
private const val ClipboardActionBarDividerAlpha = 0.60f
private val ClipboardActionBarDividerHeight = 13.dp
private val ClipboardActionBarDividerOffsetX = (-0.5f).dp

/**
 * 一墨的项宽 / 图标 / 内边距参数：**渲染 dp = 参数 × [ClipboardActionBarScale]**。
 *
 * 一墨原始值是它自绘栅格上的 40 / 14 / 10.5 / 16（栅格 40 = 16dp），换算到 18dp 半径后即
 * 每项 35.1dp、图标 16dp、左右内边距 16dp、上下 5.5dp。保持「参数 × scale」的形状，改
 * 半径即可整套等比缩放。
 *
 * 图标不再自绘：改用一墨 APK 原样抽出的 iconoir 矢量，边长固定 [ClipboardActionIconSize]
 * = 16dp（原 `14 × scale` = 15.9975dp，落在同一像素栅格上）。工具条不再显示小字（文案只在
 * `contentDescription` 里），左右内边距也收紧到 [ClipboardActionBarPaddingH]。
 */
private const val MENU_ITEM_WIDTH = 2.6f
private const val MENU_PADDING_VERTICAL = 0.41f

/**
 * 卡片配色。
 *
 * 取值直接对齐 [HotNewsCard] / [NotificationCenterCard]：同一面板里三张内置卡片共用一套
 * 玻璃底色与描边，切来切去不会出现一张偏灰一张偏白。
 */
private data class ClipboardCardPalette(
    val container: Color,
    val border: Color,
    val titleColor: Color,
    val subColor: Color,
    val accentColor: Color,
    val badgeBg: Color,
)

private fun clipboardCardPalette(isDark: Boolean, isFloatBlurred: Boolean): ClipboardCardPalette = if (isDark) {
    ClipboardCardPalette(
        // 模糊不可用时兜成不透明实色（窗口层只剩一层 tint）；模糊可用时保持原来的玻璃档。
        container = if (isFloatBlurred) Color(0xB81E2026) else Color(0xFF1E2026),
        border = Color(0x3DFFFFFF),
        titleColor = Color(0xFFF5F6F8),
        subColor = Color(0xB3F5F6F8),
        accentColor = Color(0xFF4ED6A6),
        badgeBg = Color(0x1FFFFFFF),
    )
} else {
    ClipboardCardPalette(
        container = if (isFloatBlurred) Color(0xC8F4F6FA) else Color(0xFFF4F6FA),
        border = Color(0x70FFFFFF),
        titleColor = Color(0xFF1A1C20),
        subColor = Color(0x991A1C20),
        accentColor = Color(0xFF1E9E6A),
        badgeBg = Color(0x12000000),
    )
}

/** 卡片顶部的 7 个分类 tab（顺序即 pager 的页序）。 */
private enum class ClipboardCategory(@StringRes val labelRes: Int) {
    ALL(R.string.clipboard_card_tab_all),
    FAVORITE(R.string.clipboard_card_tab_favorite),
    IMAGE(R.string.clipboard_card_tab_image),
    FILE(R.string.clipboard_card_tab_file),
    LINK(R.string.clipboard_card_tab_link),
    CODE(R.string.clipboard_card_tab_code),
    TEXT(R.string.clipboard_card_tab_text),
}

/**
 * 工具条里的动作。
 *
 * [id] 与交互稿上的编号一一对应（0 置顶 / 1 收藏 / 2 分享 / 3 钉住 / 4 搜索 / 5 删除 /
 * 6 翻译 / 7 智能分词 / 8 编辑 / 9 保存到相册）。**编号只用于对表，不决定排布**：
 * 工具条里的先后顺序按 [clipboardEntryActions] 给的类型序列，后续接真实能力时按编号对表。
 * [labelRes] 保留动作名（2 个字），工具条**不再显示小字**，格子只剩 16dp 图标；
 * [descriptionRes] 是读屏用的完整语义（「取消收藏」这类状态词只出现在这里，不占布局宽度）。
 *
 * 图标全部是一墨 APK 里原样抽出的 iconoir 矢量（`res/drawable/ic_iconoir_*.xml`，24 视口、
 * 2px 圆头描边），不再取 Miuix 的导航字形（`TopNavigation` / `ArrowDown` / `Favorites` 这些
 * 要么带导航语义、要么线宽偏粗）；选中 / 未选中只换 tint，粗细由原图决定。
 */
internal enum class ClipboardAction(
    val id: Int,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    @StringRes val descriptionRes: Int = labelRes,
) {
    PIN_TOP(0, R.string.clipboard_card_action_pin_top, R.drawable.ic_iconoir_arrow_up),

    /** 已置顶时换成向下的箭头：同一个位置表达「取消置顶」。 */
    UNPIN_TOP(
        10,
        R.string.clipboard_card_action_pin_top,
        R.drawable.ic_iconoir_arrow_down,
        descriptionRes = R.string.clipboard_card_action_unpin_top,
    ),
    FAVORITE(1, R.string.clipboard_card_action_favorite, R.drawable.ic_iconoir_star),

    /** 已收藏时星心填暖色：同一个位置表达「取消收藏」。 */
    UNFAVORITE(
        11,
        R.string.clipboard_card_action_favorite,
        R.drawable.ic_star_filled,
        descriptionRes = R.string.clipboard_card_action_unfavorite,
    ),
    SHARE(2, R.string.clipboard_card_action_share, R.drawable.ic_iconoir_share_android),
    PIN(3, R.string.clipboard_card_action_pin, R.drawable.ic_iconoir_pin),
    SEARCH(4, R.string.clipboard_card_action_search, R.drawable.ic_iconoir_search),
    DELETE(5, R.string.clipboard_card_action_delete, R.drawable.ic_iconoir_trash),
    TRANSLATE(6, R.string.clipboard_card_action_translate, R.drawable.ic_iconoir_translate),

    /** 分词用「文本框里一个 T」，与一墨的 text-square 一致，不再用剪刀。 */
    SEGMENT(7, R.string.clipboard_card_action_segment, R.drawable.ic_iconoir_text_square),
    EDIT(8, R.string.clipboard_card_action_edit, R.drawable.ic_iconoir_edit_pencil),
    SAVE_IMAGE(9, R.string.clipboard_card_action_save_image, R.drawable.ic_iconoir_download),
    ;

    /** 收藏这一格：选中 / 未选中都用暖色（图标始终是细线星，只换颜色）。 */
    val favoriteToggle: Boolean get() = this == FAVORITE || this == UNFAVORITE
}

/**
 * 工具条的两种入口共用一份状态：
 * - 点「⋯」→ [show]：静态工具条，点按钮执行；
 * - 长按「⋯」→ [beginDrag]：跟手模式，手指横移按 **x 比例**切项、下滑 48dp 取消、松手执行。
 *
 * 选中项对齐一墨：不看「滑过了几个 40dp 格子」，而是把手势 x 落在工具条宽度上的比例映射到
 * 动作序号（见 [indexAt]）。展开瞬间的初始高亮也走同一套映射——**按的是哪一列的三点，
 * 就从工具条的哪一段开始高亮**（右列三点 → 初始最右）。
 *
 * 用普通类（不是 composable 局部变量堆一堆）是为了让 `pointerInput` 只持有**一个稳定对象**：
 * 手势协程不会因为某次重组拿了新 lambda 而读到过期的高亮项。
 */
@Stable
internal class ClipboardActionBarState {
    /** 工具条当前作用的那**一条**记录（一条记录 = 一张卡）。 */
    var entry by mutableStateOf<ClipboardEntry?>(null)
        private set

    var actions by mutableStateOf<List<ClipboardAction>>(emptyList())
        private set

    var highlight by mutableIntStateOf(0)
        private set

    var cancel by mutableStateOf(false)
        private set

    /** true = 长按跟手模式（按钮不吃点击，靠松手落点决定）；false = 点击弹出的静态工具条。 */
    var drag by mutableStateOf(false)
        private set

    /** 按下的窗口坐标：下滑取消按「相对按下点」的纵向位移判断。 */
    private var pressWindow = Offset.Zero

    /** 「⋯」在窗口里的中心 x：展开时按比例映射出初始高亮项。 */
    private var anchorWindowX = 0f

    /** 工具条在窗口里的左边界 / 宽度（px）：手指 x 的映射基准。 */
    private var barLeft = 0f
    private var barWidth = 0f

    /** 跟手时手指是否已经移动过：没动之前允许布局回调补正初始高亮。 */
    private var moved = false

    val visible: Boolean get() = entry != null

    /** 按下瞬间记一笔（长按起步的基准点，静态点击也用得到）。 */
    fun notePress(windowPosition: Offset) {
        pressWindow = windowPosition
    }

    fun show(target: ClipboardEntry, list: List<ClipboardAction>, anchorX: Float) {
        if (list.isEmpty()) return
        entry = target
        actions = list
        anchorWindowX = anchorX
        cancel = false
        drag = false
        moved = false
        highlight = indexAt(anchorX)
    }

    fun beginDrag(target: ClipboardEntry, list: List<ClipboardAction>, anchorX: Float) {
        if (list.isEmpty()) return
        entry = target
        actions = list
        anchorWindowX = anchorX
        cancel = false
        drag = true
        moved = false
        highlight = indexAt(anchorX)
    }

    /**
     * 图片预览浮窗用的静态工具条：动作与图标跟卡片完全一致，但没有“高亮某一项”
     * 的手势语义（预览底条是一次点击一条），所以 highlight = -1，所有格子都不带选中底色。
     */
    fun showStatic(target: ClipboardEntry, list: List<ClipboardAction>) {
        if (list.isEmpty()) return
        entry = target
        actions = list
        anchorWindowX = 0f
        pressWindow = Offset.Zero
        cancel = false
        drag = false
        moved = false
        highlight = -1
    }

    /** 工具条每次布局都把窗口坐标报上来（宽度/左边界变了，比例映射的分母就变了）。 */
    fun updateBarBounds(left: Float, width: Float) {
        if (width <= 0f) return
        if (left == barLeft && width == barWidth) return
        barLeft = left
        barWidth = width
        if (!moved) highlight = indexAt(anchorWindowX)
    }

    /** [windowPoint] 是手指在窗口里的坐标；[cancelPx] 是下滑取消阈值。 */
    fun track(windowPoint: Offset, cancelPx: Float) {
        if (entry == null) return
        cancel = windowPoint.y - pressWindow.y > cancelPx
        if (cancel) return
        moved = true
        highlight = indexAt(windowPoint.x)
    }

    /** 松手：返回要执行的动作（取消态返回 null），并收起工具条。 */
    fun finish(): ClipboardAction? {
        val action = if (cancel) null else actions.getOrNull(highlight)
        dismiss()
        return action
    }

    fun dismiss() {
        entry = null
        actions = emptyList()
        highlight = 0
        cancel = false
        drag = false
        moved = false
    }

    /**
     * 同一条记录的收藏 / 置顶状态在工具条仍可见时就变了（写库成功后的本地即时同步）：
     * 换掉条目快照与动作集，保留展开态与当前高亮，避免工具条闪一下或高亮跳回第 0 项。
     */
    fun updateEntryActions(target: ClipboardEntry, list: List<ClipboardAction>) {
        if (entry?.id != target.id || list.isEmpty()) return
        entry = target
        actions = list
        highlight = highlight.coerceIn(0, list.lastIndex)
    }

    /** x 相对工具条左边缘的比例 → 动作序号；工具条还没量出来时先落在第 0 项。 */
    private fun indexAt(windowX: Float): Int {
        val lastIndex = actions.lastIndex.coerceAtLeast(0)
        if (actions.isEmpty() || barWidth <= 0f) return 0
        val ratio = ((windowX - barLeft) / barWidth).coerceIn(0f, 1f)
        return (ratio * actions.size).toInt().coerceIn(0, lastIndex)
    }
}

/**
 * 面板 / 独立宿主共用的「剪贴板」内置卡片（`componentType = "clipboard"`）。
 *
 * 布局对齐一墨的剪贴板面板：
 * - 顶部一行：20dp 剪贴板图标（一墨 iconoir 矢量）+ 标题 + 监听状态胶囊（未运行时显示
 *   「未运行」）+ 搜索图标（点开在当前卡内展开搜索框，过滤日期与正文）；
 * - 7 个纯文字分类 tab：宽度按文字自适应（绝不 weight 等分），放不下时横向滚动，
 *   选中项是蓝色填色胶囊 + 白字；主体是 [HorizontalPager]，**左右滑动切分类**，
 *   滑动时高亮同步跟手，点 tab 则 `animateScrollToPage`；
 * - 每页是两列瀑布流，**一条记录一张卡**：卡头 = 这条自己的日期 + 置顶 ↑ / 收藏 ★
 *   （纯状态、不可点）+ 预览（图片才显示）+ 横向三点，卡身是这条的缩略预览（图片按
 *   **真实宽高比**渲染，文本最多 4 行），点卡身 = 这条自己的菜单（复制 / 分享 / 浏览器）；
 * - 排序交给数据层（`pinned DESC, created_at DESC`）：置顶的自然排最前，不另造「置顶卡」；
 * - 三点：点击弹同一条横向工具条（初始高亮按三点的窗口 x 比例定位）、长按进跟手模式
 *   （手指横向按比例切项、下滑 48dp 取消、松手执行）。
 *
 * 数据走模块侧的端口 `ClipboardFloatHistoryAccess.source`：面板宿主是普通 `ComposeView`，
 * 拿不到 Hilt 单例；源没注入时显示「剪贴板历史未启用」而不是崩掉。主题在这里自带
 * （[OverlayAwareModuleTheme]）——面板宿主的 ComposeView 没有 Miuix 主题。
 */
@Composable
fun ClipboardCard(
    modifier: Modifier = Modifier,
    /**
     * 每次进入是否回到「全部」分类。
     *
     * 浮动剪贴板（`ComponentFloatOverlayWindow` 的三种唤起来源）传 true：收起成 chip 再展开、
     * 关闭后重新唤起，都应从「全部」开始，而不是停在上次选的类型。
     * 设置面板里的内置卡片保持 false，沿用「停在同一个分类」的既有行为。
     */
    resetCategoryOnEnter: Boolean = false,
) {
    OverlayAwareModuleTheme {
        ClipboardCardContent(modifier, resetCategoryOnEnter)
    }
}

@Composable
private fun ClipboardCardContent(
    modifier: Modifier = Modifier,
    resetCategoryOnEnter: Boolean = false,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val cardDragView = LocalView.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val isFloatBlurred = LocalComponentFloatWindowBlur.current
    val palette = remember(isDark, isFloatBlurred) { clipboardCardPalette(isDark, isFloatBlurred) }
    val scheme = MiuixTheme.colorScheme
    val cardShape = componentFloatCardShape(20.dp)

    // 历史数据走 ClipboardFloatHistoryAccess 端口：没注入（仓库为空 / 极早期启动）时按「未启用」降级。
    val source = remember { ClipboardFloatHistoryAccess.source?.invoke(context) }
    // 切换来源时立即丢弃旧页，避免新查询完成前还能全选旧来源的记录。
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    var entries by remember(sourceFilter) { mutableStateOf<List<ClipboardEntry>>(emptyList()) }
    var loading by remember(sourceFilter) { mutableStateOf(source != null) }
    var loadingMore by remember(sourceFilter) { mutableStateOf(false) }
    // 仓库版本号每变一次就 ++：删除 / 外部复制 / 置顶都按当前已加载条数重拉，不重置分页。
    var refreshTick by remember { mutableIntStateOf(0) }

    // 历史容量上限与列表样式：复用现成的 ClipboardHistoryCapacity（UNLIMITED = 不限）。
    // 卡片是被动宿主、拿不到 Hilt 注入，走 overlay 的 EntryPoint 读一次设置快照；
    // 读不到（预览 / 极早期启动）按不限 / 单行处理，不让分页凭空少一截。
    val settingsSnapshot = remember(source) {
        runCatching {
            OverlayDependencyAccess.overlayDependencies(context)
                ?.settingsRepository
                ?.readSnapshot()
        }.getOrNull()
    }
    val historyCapacity = remember(settingsSnapshot) {
        settingsSnapshot?.clipboardHistoryMaxEntries?.let { ClipboardHistoryCapacity.coerce(it) }
    }
    /**
     * 列表样式（「浮动剪贴板 → 列表样式」）。
     *
     * `SINGLE_LINE` = 一条一行的紧凑列表；`CARD` = 一条一张卡的两列瀑布流（默认外观）；
     * `DETAIL_CARD` = 本仓库个性化的「多行列表」（单栏铺满），UI 在 [ClipboardDetailCardList]。
     * 卡片每次开窗重建，所以这里读一次快照即可；改完设置重开浮窗就生效。
     */
    val listStyle = remember(settingsSnapshot) {
        settingsSnapshot?.clipboardFloatListStyle ?: ClipboardFloatListStyle.SINGLE_LINE
    }
    /**
     * 「最新记录放在底部」：列表倒序渲染 —— `reverseLayout` 下 index 0 落在视觉底部，
     * 最新一条正好在缩放把手旁。默认开，与旧剪贴板浮窗的同名开关保持一致。
     */
    val newestAtBottom = remember(settingsSnapshot) {
        settingsSnapshot?.clipboardFloatNewestAtBottom ?: true
    }
    /** 「类型栏放在底部」：分类 tab 行从卡头下方搬到卡片最底部。默认关（保持上游位置）。 */
    val tabsAtBottom = remember(settingsSnapshot) {
        settingsSnapshot?.clipboardFloatTabsAtBottom ?: false
    }
    val maxLoaded = if (
        historyCapacity == null || historyCapacity == ClipboardHistoryCapacity.UNLIMITED
    ) {
        Int.MAX_VALUE
    } else {
        historyCapacity.coerceAtLeast(1)
    }

    // 已请求条数：每次滚到底 +[ClipboardCardPageSize]，loadPage 内部走 keyset 查询，
    // 卡片这边不抄 offset / cursor 那套分页。
    var loadedLimit by remember(source, maxLoaded) {
        mutableIntStateOf(minOf(ClipboardCardPageSize, maxLoaded))
    }
    var hasMore by remember(source, maxLoaded) { mutableStateOf(true) }
    // 「按来源筛选」（仅详细卡片样式显示入口）：null = 全部来源。
    // 筛选走 SQL（`source_package` 列），切换时重置分页并从第一页重新拉。
    var availableSources by remember { mutableStateOf<List<String>>(emptyList()) }
    // 来源胶囊行默认收起：卡头那颗筛选按钮点一下才展开，再点收起。
    var showSourceFilter by remember { mutableStateOf(false) }

    // 订阅仓库版本号：初始 0 是 StateFlow 的起点，跳过它避免和首屏加载重复；
    // 之后的删除 / 外部复制 / 置顶都触发按当前已加载条数重拉
    // （订阅仓库的 revision Flow，不要用一次性快照，见仓库 UI 硬规则 5.5）。
    LaunchedEffect(source) {
        source?.revision?.drop(1)?.collect { refreshTick++ }
    }

    LaunchedEffect(source, loadedLimit, refreshTick, sourceFilter) {
        val repo = source ?: return@LaunchedEffect
        val limit = loadedLimit.coerceAtLeast(1)
        val page = runCatching {
            withContext(Dispatchers.IO) { repo.loadPage(limit, sourcePackage = sourceFilter) }
        }.getOrDefault(emptyList())
        entries = page
        // 返回不足一页 => 到底了；已到容量上限也不再请求。
        hasMore = page.size >= limit && limit < maxLoaded
        loading = false
        loadingMore = false
    }

    // 来源列表只在详细卡片样式下需要（上游两种样式不显示来源筛选，一行都不改）。
    // 跟随仓库版本号刷新：新来源出现、某来源的记录被清空都会反映到筛选行。
    LaunchedEffect(source, refreshTick, listStyle) {
        val repo = source ?: return@LaunchedEffect
        if (listStyle != ClipboardFloatListStyle.DETAIL_CARD) return@LaunchedEffect
        val sources = runCatching {
            withContext(Dispatchers.IO) { repo.distinctSourcePackages() }
        }.getOrDefault(emptyList())
        availableSources = sources
        if (sourceFilter != null && sourceFilter !in sources) sourceFilter = null
    }

    // 「收藏」页单独走 SQL 分页（`starred = 1`）：收藏是记录属性，不能只过滤已加载的几页
    //（容量可以是"无限"，收藏一多就会"翻不到"）。
    var favoriteEntries by remember(source, sourceFilter) { mutableStateOf(emptyList<ClipboardEntry>()) }
    var favoriteLimit by remember(source, maxLoaded) {
        mutableIntStateOf(minOf(ClipboardCardPageSize, maxLoaded))
    }
    var favoriteHasMore by remember(source, maxLoaded) { mutableStateOf(true) }
    var favoriteLoadingMore by remember(source) { mutableStateOf(false) }

    LaunchedEffect(source, favoriteLimit, refreshTick, sourceFilter) {
        val repo = source ?: return@LaunchedEffect
        val limit = favoriteLimit.coerceAtLeast(1)
        val page = runCatching {
            withContext(Dispatchers.IO) {
                repo.loadPage(limit, starredOnly = true, sourcePackage = sourceFilter)
            }
        }.getOrDefault(emptyList())
        favoriteEntries = page
        favoriteHasMore = page.size >= limit && limit < maxLoaded
        favoriteLoadingMore = false
    }

    // 监听状态：真实状态由 ClipboardMonitorStatusPort 发布；还没发布时用「历史源是否可用」兜底。
    val monitorStatus by ClipboardMonitorStatusPort.status.collectAsState()
    val listening = monitorStatus?.listening
    val showStopped = listening == false || (listening == null && source == null)

    // 分类 tab 与搜索态仍在本卡片进程内；**收藏与置顶都读数据层**
    //（`ClipboardEntry.starred` / `pinned`，由仓库查询带回），卡片不再自己维护 id 集合。
    val categories = remember { ClipboardCategory.entries.toList() }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    // 批量清理面板：长按卡头「多选」进入；打开时覆盖整张卡片。
    // 注意：浮窗宿主是裸 ComposeView，没有 OnBackPressedDispatcherOwner，不能用 BackHandler。
    var cleanupOpen by remember { mutableStateOf(false) }
    val initialCategoryIndex = remember(categories, resetCategoryOnEnter) {
        if (resetCategoryOnEnter) {
            // 浮窗每次进入都从「全部」开始：不读 prefs，也就不会被上次选的类型带跑。
            0
        } else {
            ClipboardWidgetPrefs.selectedTab(context).coerceIn(categories.indices)
        }
    }

    LaunchedEffect(searchOpen) {
        if (!searchOpen) searchQuery = ""
        // 独立剪贴板浮窗：搜索态要能从键盘输入。只有本卡片确实长在 ComponentFloatOverlayWindow
        // 里时才改那扇窗的 flags；小组件面板等其它宿主没有这套能力，保持原样。
        if (ComponentFloatOverlayWindow.isHosting(cardDragView)) {
            ComponentFloatOverlayWindow.setSearchFocus(searchOpen)
        }
    }

    val todayLabel = stringResource(R.string.clipboard_card_today)
    val yesterdayLabel = stringResource(R.string.clipboard_card_yesterday)
    // 一条记录 = 一张卡，卡头日期就是这条自己的日期（今天 / 昨天 / M-d）。
    val dateLabeller = remember(todayLabel, yesterdayLabel) {
        ClipboardDateLabeller(todayLabel, yesterdayLabel)
    }
    // 每个 tab 一份过滤结果：pager 的 7 页共用同一份快照，滑过去不再重新过滤。
    // 排序完全交给数据层（`pinned DESC, created_at DESC`）：置顶的自然排最前，
    // 这边不再分组、也不再单独造一张「置顶卡」。
    val entriesByCategory = remember(entries, favoriteEntries, searchQuery, dateLabeller) {
        val query = searchQuery.trim()
        categories.map { category ->
            val bucket = if (category == ClipboardCategory.FAVORITE) favoriteEntries else entries
            bucket.filter { entry ->
                entry.matchesCategory(category) &&
                    (
                        query.isEmpty() ||
                            entry.matchesQuery(query) ||
                            dateLabeller.label(entry.createdAtEpochMs).contains(query, ignoreCase = true)
                        )
            }
        }
    }

    val actionBar = remember { ClipboardActionBarState() }

    /**
     * 瀑布流滚到底：把已请求条数加一页。
     *
     * 到容量上限（[maxLoaded]）或数据源已返回不足一页时不再请求；`loadingMore` 防同一帧
     * 重复触发。
     */
    val loadMore: () -> Unit = {
        if (source != null && hasMore && !loadingMore && loadedLimit < maxLoaded) {
            loadingMore = true
            loadedLimit = minOf(loadedLimit + ClipboardCardPageSize, maxLoaded)
        }
    }

    /** 「收藏」页的加载更多：与 [loadMore] 同一套节流，只是另一条数据流。 */
    val favoriteLoadMore: () -> Unit = {
        if (source != null && favoriteHasMore && !favoriteLoadingMore && favoriteLimit < maxLoaded) {
            favoriteLoadingMore = true
            favoriteLimit = minOf(favoriteLimit + ClipboardCardPageSize, maxLoaded)
        }
    }

    // 条目菜单是**独立窗口**，不随卡片的 Composition 一起消失：宿主拆卡片（面板关闭 /
    // 浮窗关闭 / 页面退出）时顺手收掉它，避免留下一层孤儿 scrim 盖在屏幕上。
    DisposableEffect(Unit) {
        onDispose {
            ClipboardItemMenuOverlayWindow.dismiss()
            // 卡片被拆（浮窗关闭 / 宿主换页）时把窗口焦点与键盘收回去，避免留下一扇可获焦 /
            // 键盘常驻的孤儿窗口。
            if (ComponentFloatOverlayWindow.isHosting(cardDragView)) {
                ComponentFloatOverlayWindow.setSearchFocus(false)
            }
        }
    }

    // tab 与 pager 双向同步：滑动 → 高亮 tab；点 tab → animateScrollToPage。
    // 设置面板里的卡片把当前页写回 prefs，下次打开停在同一个分类；
    // 浮窗（[resetCategoryOnEnter]）不参与记忆，读和写都跳过。
    val pagerState = rememberPagerState(initialPage = initialCategoryIndex) { categories.size }

    // 筛选条件或分类变化时同步重置选择。仓库刷新可能挤出已选记录，批量操作只取当前页交集。
    val currentPage = pagerState.currentPage
    var checkedIds by remember(sourceFilter, searchQuery, currentPage) { mutableStateOf<Set<String>>(emptySet()) }
    val currentPageIds = remember(entriesByCategory, currentPage, selecting) {
        if (!selecting) return@remember emptySet()
        entriesByCategory[currentPage].mapTo(mutableSetOf()) { it.id }
    }
    val selection = remember(currentPageIds, checkedIds) { ClipboardPageSelection(currentPageIds, checkedIds) }
    val selectedIds = selection.selectedIds

    // ── 与外层面板协商滑动权（契约见 WidgetScrollProbe）──────────────────────────
    // 横向：Tab 条 / pager 各自滚到头才把翻页交还面板；纵向：当前页的瀑布流或单行列表。
    // 没有这张 probe 时面板会把整段手势永久让给卡片，表现为「卡片上怎么滑都不翻页」。
    var categoryTabsBounds by remember { mutableStateOf(Rect.Zero) }
    var pagerBounds by remember { mutableStateOf(Rect.Zero) }
    val categoryTabsScrollState = rememberScrollState()
    val singleLineListStates = remember(categories.size) { List(categories.size) { LazyListState() } }
    val staggeredGridStates = remember(categories.size) { List(categories.size) { LazyStaggeredGridState() } }

    /**
     * 倒序模式下是否停在「最新」一端。
     *
     * `reverseLayout` 下 index 0 就是最新一条（视觉底部），所以「在最新端」=
     * 当前页列表停在 index 0 且偏移 ≤ 4px。非倒序模式永远算「在最新端」，
     * 这样「回到最新」气泡只在倒序且滚离底部时出现。
     */
    val atNewest by remember(newestAtBottom, listStyle) {
        derivedStateOf {
            if (!newestAtBottom) return@derivedStateOf true
            val page = pagerState.currentPage
            if (listStyle == ClipboardFloatListStyle.CARD) {
                val state = staggeredGridStates.getOrNull(page) ?: return@derivedStateOf true
                state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset <= 4
            } else {
                val state = singleLineListStates.getOrNull(page) ?: return@derivedStateOf true
                state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset <= 4
            }
        }
    }
    val currentPageCanScroll: (Boolean) -> Boolean = { backward ->
        val page = pagerState.currentPage
        // 单行样式与「多行列表」都是纵向 LazyColumn，共用同一组列表状态；
        // 只有上游的多行卡片走瀑布流状态。
        if (listStyle == ClipboardFloatListStyle.SINGLE_LINE ||
            listStyle == ClipboardFloatListStyle.DETAIL_CARD
        ) {
            val state = singleLineListStates.getOrNull(page)
            if (backward) state?.canScrollBackward == true else state?.canScrollForward == true
        } else {
            val state = staggeredGridStates.getOrNull(page)
            if (backward) state?.canScrollBackward == true else state?.canScrollForward == true
        }
    }
    RegisterWidgetScrollProbe(listStyle) {
        RegionScrollProbe {
            // 列表为空时不渲染 pager：区域作废，否则残留矩形会把翻页/滚动一直拦下来。
            val pagerVisible = entries.isNotEmpty()
            listOf(
                WidgetScrollArea(
                    horizontal = true,
                    bounds = { if (source != null) categoryTabsBounds else Rect.Zero },
                    canScrollBackward = { categoryTabsScrollState.canScrollBackward },
                    canScrollForward = { categoryTabsScrollState.canScrollForward },
                ),
                WidgetScrollArea(
                    horizontal = true,
                    bounds = { if (pagerVisible) pagerBounds else Rect.Zero },
                    canScrollBackward = { pagerState.canScrollBackward },
                    canScrollForward = { pagerState.canScrollForward },
                ),
                WidgetScrollArea(
                    horizontal = false,
                    bounds = { if (pagerVisible) pagerBounds else Rect.Zero },
                    canScrollBackward = { currentPageCanScroll(true) },
                    canScrollForward = { currentPageCanScroll(false) },
                ),
            )
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            // 浮窗不记分类：写了也只会在下次被忽略，还会把设置面板里的记忆覆盖成浮窗的页。
            if (!resetCategoryOnEnter) {
                ClipboardWidgetPrefs.setSelectedTab(context, page)
            }
            actionBar.dismiss()
            // 切 tab 后原来选中的条目可能已经不在当前页，清空多选，避免“看不见却仍被删”。
            selecting = false
            checkedIds = emptySet()
            ClipboardItemMenuOverlayWindow.dismiss()
        }
    }

    /** 卡内动作的短反馈：能接的动作失败时也不能静默。 */
    val toast: (Int) -> Unit = { messageRes ->
        Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
    }

    /**
     * 点卡身：把**被点条目自己的**窗口矩形换算成屏幕矩形，交给窗口级菜单按一墨公式定位。
     *
     * `boundsInWindow` 是**面板窗口根**坐标（条目卡片在面板里还有 top/left 偏移）；菜单是另一扇
     * 全屏浮层窗口，只认屏幕坐标。窗口原点 = `getLocationOnScreen()`（ComposeView 的屏幕位置）
     * 减去 `getLocationInWindow()`（ComposeView 在面板窗口里的位置）——直接把
     * `getLocationOnScreen` 加到 `boundsInWindow` 上会把面板里的偏移算两遍，菜单就会离卡片很远。
     * 锚点用条目卡片自己的 bounds（[ClipboardEntryCard] 的 `onGloballyPositioned`），
     * 不是整张面板卡根。菜单用应用层 overlay，x/y 由 [ClipboardItemMenuOverlayWindow] 在
     * `addView` 前按已知尺寸常量算好，不依赖显示后的测量回调。
     *
     * 菜单结构：复制 / 粘贴 / 系统分享 / ── 分割线 ── / 分享到当前 App 的目标（最多 6 个）/
     * 浏览器打开（仅链接）。分享目标按条目 mime 查 `ACTION_SEND`，前台包名可用时只保留
     * 当前前台 App 的目标；拿不到前台包名就不做过滤。
     */
    val openEntryMenu: (ClipboardEntry, Rect) -> Unit = { target, anchorBounds ->
        actionBar.dismiss()
        val screenRect = anchorBounds.toScreenRect(cardDragView)
        val link = target.browserLink()
        val shareTargets = resolveClipboardMenuShareTargets(context, target)
        val items = buildList<ClipboardItemMenuEntry> {
            add(
                ClipboardItemMenuEntry.Action(
                    R.drawable.ic_iconoir_copy,
                    resources.getString(R.string.clipboard_card_menu_copy),
                ) {
                    copyClipboardEntry(context, target)
                },
            )
            add(
                ClipboardItemMenuEntry.Action(
                    R.drawable.ic_iconoir_paste_clipboard,
                    resources.getString(R.string.clipboard_card_menu_paste),
                ) {
                    pasteClipboardEntry(context, target)
                },
            )
            add(
                ClipboardItemMenuEntry.Action(
                    R.drawable.ic_iconoir_share_android,
                    resources.getString(R.string.clipboard_card_menu_share),
                ) {
                    shareClipboardEntry(context, target)
                },
            )
            if (shareTargets.isNotEmpty()) {
                add(ClipboardItemMenuEntry.Divider)
                addAll(shareTargets)
            }
            if (link != null) {
                add(
                    ClipboardItemMenuEntry.Action(
                        R.drawable.ic_iconoir_nav_arrow_right,
                        resources.getString(R.string.clipboard_card_menu_browser),
                    ) {
                        openClipboardLink(context, link)
                    },
                )
            }
        }
        // 拿不到无障碍 overlay context 且没有悬浮窗权限的嵌入式宿主（例如仓库内的预览页）
        // 会拿到 false，此时没有卡内原地菜单可退化（已删除）。
        ClipboardItemMenuOverlayWindow.show(context, screenRect, items)
    }

    /**
     * 单击条目的实际动作（设置项「单击动作」）：
     * - [ClipboardFloatEntryClickAction.MENU]（默认）= 上游现状，弹 [openEntryMenu]；
     * - [ClipboardFloatEntryClickAction.PASTE] / `COPY_AND_PASTE` = 旧版个性化，直接粘贴 / 复制并粘贴。
     *
     * 三档对所有列表样式生效（设置是全局一份）；选后两档后条目菜单没有入口，这是已知取舍。
     */
    val openEntry: (ClipboardEntry, Rect) -> Unit = { target, anchorBounds ->
        when (settingsSnapshot?.clipboardEntryClickAction ?: ClipboardFloatEntryClickAction.MENU) {
            ClipboardFloatEntryClickAction.PASTE ->
                pasteClipboardEntry(context, target, promoteInHistory = false)
            ClipboardFloatEntryClickAction.COPY_AND_PASTE ->
                copyAndPasteClipboardEntry(context, target)
            else -> openEntryMenu(target, anchorBounds)
        }
    }

    /**
     * 收藏 / 取消收藏：直接落库（`ClipboardHistoryRepository.setStarred`）。
     *
     * 写成功 bump 仓库版本号 → 上面的版本号订阅重拉「全部」与「收藏」两条数据流，
     * 星标状态随新 page 回来，卡片不再维护本地 id 集合（避免和别的窗口不同步）。
     */
    val toggleEntryFavorite: (ClipboardEntry) -> Unit = { entry ->
        val repo = source
        if (repo == null) {
            toast(R.string.clipboard_card_save_failed)
        } else {
            scope.launch {
                val failed = runCatching {
                    repo.setStarred(setOf(entry.id), !entry.starred)
                }.isFailure
                if (failed) {
                    toast(R.string.clipboard_card_save_failed)
                } else {
                    // 写成功立刻同步当前帧：不等 revision 重拉，重开工具条就能拿到「取消收藏」。
                    val updated = ClipboardCardEntryFlags.applyStarred(
                        snapshot = ClipboardCardEntrySnapshot(entries, favoriteEntries),
                        id = entry.id,
                        starred = !entry.starred,
                        favoriteLimit = favoriteLimit,
                    )
                    entries = updated.entries
                    favoriteEntries = updated.favoriteEntries
                    // 工具条还开着时（预览浮窗等并发路径）也把动作集换成新状态。
                    if (actionBar.entry?.id == entry.id) {
                        val target = entry.copy(starred = !entry.starred)
                        actionBar.updateEntryActions(
                            target,
                            clipboardEntryActions(target, favorited = target.starred, pinned = target.pinned),
                        )
                    }
                }
            }
        }
    }

    /**
     * 单条置顶 / 取消置顶：直接落库（`ClipboardHistoryRepository.setPinned`）。
     *
     * 写成功会 bump 仓库版本号 → 上面的版本号订阅重新拉一页；「置顶排最前」由数据层的
     * `pinned DESC, created_at DESC` 决定，卡片这边不再自己排序、也不再造「置顶卡」。
     */
    val toggleEntryPinned: (ClipboardEntry) -> Unit = { entry ->
        val repo = source
        if (repo == null) {
            toast(R.string.clipboard_card_save_failed)
        } else {
            scope.launch {
                val failed = runCatching { repo.setPinned(entry.id, !entry.pinned) }.isFailure
                if (failed) {
                    toast(R.string.clipboard_card_save_failed)
                } else {
                    val updated = ClipboardCardEntryFlags.applyPinned(
                        snapshot = ClipboardCardEntrySnapshot(entries, favoriteEntries),
                        id = entry.id,
                        pinned = !entry.pinned,
                    )
                    entries = updated.entries
                    favoriteEntries = updated.favoriteEntries
                    if (actionBar.entry?.id == entry.id) {
                        val target = entry.copy(pinned = !entry.pinned)
                        actionBar.updateEntryActions(
                            target,
                            clipboardEntryActions(target, favorited = target.starred, pinned = target.pinned),
                        )
                    }
                }
            }
        }
    }

    val handleEntryAction: (ClipboardEntry, ClipboardAction) -> Unit = { entry, action ->
        when (action) {
            ClipboardAction.FAVORITE, ClipboardAction.UNFAVORITE -> toggleEntryFavorite(entry)

            ClipboardAction.SHARE -> shareClipboardEntry(context, entry)

            ClipboardAction.DELETE -> {
                // 收藏是条目自己的列，行删掉就没了；不再需要顺手从 prefs 里摘 id。
                val repo = source
                if (repo != null) {
                    scope.launch {
                        runCatching { repo.delete(entry.id) }
                        Toast.makeText(
                            context,
                            resources.getQuantityString(R.plurals.clipboard_card_deleted_group, 1, 1),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }

            // 置顶已接数据层：单条 `setPinned` 落库，排序由「置顶排最前」体现，
            // 不再弹「待接入」占位（失败由 toggleEntryPinned 自己给 toast）。
            ClipboardAction.PIN_TOP, ClipboardAction.UNPIN_TOP -> toggleEntryPinned(entry)

            ClipboardAction.SAVE_IMAGE -> {
                if (!entry.hasImageContent()) {
                    toast(R.string.clipboard_card_no_image)
                } else {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            saveClipboardImageToGallery(context.applicationContext, entry)
                        }
                        toast(
                            if (saved) {
                                R.string.clipboard_card_saved_to_gallery
                            } else {
                                R.string.clipboard_card_save_failed
                            },
                        )
                    }
                }
            }

            ClipboardAction.EDIT -> {
                if (!entry.hasImageContent()) {
                    toast(R.string.clipboard_card_no_image)
                } else {
                    scope.launch {
                        // 编辑器只收 Bitmap，所以在这里解码：**必须用原图**，
                        // 卡片上那张 384px 的预览图拿去编辑会糊成一片。
                        val bitmap = withContext(Dispatchers.IO) {
                            loadClipboardEntryOriginalBitmap(context.applicationContext, entry)
                        }
                        if (bitmap == null) {
                            toast(R.string.clipboard_card_edit_failed)
                        } else {
                            // 与剪贴板浮层 / 相册编辑共用同一个内置图片编辑器入口。
                            ClipboardOverlayIntents.launchBuiltinImageEditor(context, bitmap)
                        }
                    }
                }
            }

            ClipboardAction.PIN -> {
                if (!Settings.canDrawOverlays(context)) {
                    toast(R.string.clipboard_card_pin_failed)
                } else if (entry.hasImageContent()) {
                    scope.launch {
                        // 钉屏同样要原图：缩略图钉出来是一块糊的色块。
                        val bitmap = withContext(Dispatchers.IO) {
                            loadClipboardEntryOriginalBitmap(context.applicationContext, entry)
                        }
                        if (bitmap != null) {
                            ScreenPinManager.pinImage(context, bitmap)
                        } else {
                            ScreenPinManager.pinClipboardEntry(context, entry)
                        }
                        toast(R.string.clipboard_card_pinned)
                    }
                } else {
                    ScreenPinManager.pinClipboardEntry(context, entry)
                    toast(R.string.clipboard_card_pinned)
                }
            }

            ClipboardAction.TRANSLATE -> {
                val text = entry.actionText()
                if (text.isBlank()) {
                    toast(R.string.clipboard_card_no_text)
                } else {
                    // 与取词面板 / 拖拽流转栏同一条链路：引擎与「即时翻译」开关都生效；
                    // 选「本地 App」或关掉即时翻译时不打开面板，直接跳转。
                    FloatBallTranslateCoordinator.translateFromExternalEntry(
                        context = context,
                        text = text,
                        openTextPanel = { panelText ->
                            if (!openClipboardTextPanel(context, panelText)) {
                                FloatBallTextPick.translateText(
                                    context = context,
                                    text = panelText,
                                    targetLang = followAppTranslateTarget(),
                                )
                            }
                        },
                    )
                }
            }

            ClipboardAction.SEGMENT -> {
                // 图片条目「原图 → OCR → 分词面板」的整条链路已提成
                // [openClipboardSegmentPanel]，图片预览浮窗（ClipboardPreviewOverlayWindow）
                // 调的是同一个函数，两处行为不会再跑偏。
                scope.launch {
                    when (openClipboardSegmentPanel(context, entry)) {
                        ClipboardSegmentOutcome.OPENED -> Unit
                        ClipboardSegmentOutcome.NO_TEXT ->
                            toast(R.string.clipboard_card_no_text)
                        ClipboardSegmentOutcome.PANEL_UNAVAILABLE ->
                            toast(R.string.clipboard_card_segment_unavailable)
                    }
                }
            }

            ClipboardAction.SEARCH -> {
                val text = entry.actionText()
                if (text.isBlank()) {
                    toast(R.string.clipboard_card_no_text)
                } else {
                    searchClipboardText(context, text)
                }
            }
        }
    }

    /** 工具条动作序列按该条当前状态现算（收藏/置顶的图标方向跟着状态走）。 */
    val actionsForEntry: (ClipboardEntry) -> List<ClipboardAction> = { target ->
        clipboardEntryActions(
            entry = target,
            favorited = target.starred,
            pinned = target.pinned,
        )
    }

    /** 批量收藏：把当前选中项并入收藏（批量语义只增不减），一次写多行。 */
    val batchFavorite: () -> Unit = {
        val ids = selectedIds
        val repo = source
        if (ids.isNotEmpty()) {
            if (repo == null) {
                toast(R.string.clipboard_card_save_failed)
            } else {
                scope.launch {
                    val failed = runCatching { repo.setStarred(ids, true) }.isFailure
                    if (failed) toast(R.string.clipboard_card_save_failed)
                }
                actionBar.dismiss()
            }
        }
    }

    /** 批量删除：逐条落库，按实际成功数反馈。 */
    val batchDelete: () -> Unit = {
        val ids = selectedIds
        if (ids.isNotEmpty()) {
            val repo = source
            selecting = false
            checkedIds = emptySet()
            if (repo == null) {
                toast(R.string.clipboard_card_save_failed)
            } else {
                scope.launch {
                    val deleted = deleteClipboardSelection(ids, repo::delete)
                    val message = buildList {
                        if (deleted > 0) {
                            add(resources.getQuantityString(R.plurals.clipboard_card_deleted_group, deleted, deleted))
                        }
                        if (deleted < ids.size) {
                            add(resources.getString(R.string.clipboard_preview_delete_failed))
                        }
                    }.joinToString("\n")
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
                .background(palette.container)
                .border(1.dp, palette.border, cardShape)
                .padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        ) {
            // ── 顶部一行：图标 + 标题 + 状态胶囊 + 搜索 ──────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 标题左侧的剪贴板语义图标：一墨 APK 原样抽出的 iconoir 矢量
                // （`drawable/ic_iconoir_paste_clipboard`，24 视口 / 2px 圆头描边），
                // 不再用 Miuix 的 `Paste` 字形。20dp，直接吃主题强调色，不套底片。
                Icon(
                    painter = painterResource(R.drawable.ic_iconoir_paste_clipboard),
                    contentDescription = stringResource(R.string.clipboard_card_title),
                    tint = palette.accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.clipboard_card_title),
                    color = palette.titleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showStopped) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(ClipboardCapsuleShape)
                            .background(scheme.surfaceContainerHigh.copy(alpha = 0.92f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.clipboard_card_status_stopped),
                            color = scheme.onSurfaceVariantSummary,
                            fontSize = 9.sp,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                // 多选：进入后卡头出现勾选框、底部出现批量操作条。
                // 搜索与多选可以共存：搜索框要输入时键盘由 setSearchFocus 管理，
                // 用户搜完收起键盘即可操作底部批量条，不需要清空搜索词。
                Text(
                    text = stringResource(
                        if (selecting) R.string.clipboard_card_action_cancel else R.string.clipboard_card_action_multi_select,
                    ),
                    color = if (selecting) scheme.primary else palette.subColor,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(ClipboardCapsuleShape)
                        .combinedClickable(
                            onClick = {
                                selecting = !selecting
                                checkedIds = emptySet()
                                actionBar.dismiss()
                                ClipboardItemMenuOverlayWindow.dismiss()
                            },
                            onLongClick = {
                                selecting = false
                                checkedIds = emptySet()
                                actionBar.dismiss()
                                ClipboardItemMenuOverlayWindow.dismiss()
                                searchOpen = false
                                cleanupOpen = true
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
                if (!selecting) {
                    // 来源筛选（仅详细卡片样式）：默认收起，点一下才展开胶囊行；已筛选时图标取主色。
                    if (listStyle == ClipboardFloatListStyle.DETAIL_CARD && availableSources.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                showSourceFilter = !showSourceFilter
                                actionBar.dismiss()
                                ClipboardItemMenuOverlayWindow.dismiss()
                            },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_filter_list),
                                contentDescription = stringResource(R.string.clipboard_detail_source_filter),
                                tint = if (sourceFilter != null) {
                                    scheme.primary
                                } else {
                                    scheme.onSurfaceVariantSummary
                                },
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                // 搜索入口在多选态也保留：搜完收起键盘即可用底部批量条操作搜索结果。
                IconButton(
                    onClick = { searchOpen = !searchOpen },
                    modifier = Modifier.size(24.dp),
                ) {
                    MiuixSymbolIcon(
                        icon = (if (searchOpen) MiuixIcons.Symbol.Close1 else MiuixIcons.Symbol.Search)
                            .at(ClipboardIconWeight),
                        contentDescription = stringResource(R.string.clipboard_card_action_search),
                        tint = if (searchOpen) scheme.primary else scheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (source == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.clipboard_card_unavailable),
                        color = palette.subColor,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else {
                // 搜索框展开 / 收起走高度 + 淡入淡出，不再整块闪一下出现 / 消失。
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Column {
                        Spacer(Modifier.height(7.dp))
                        ClipboardSearchField(
                            query = searchQuery,
                            onQueryChange = {
                                searchQuery = it
                                actionBar.dismiss()
                            },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // ── 7 个纯文字 tab：宽度随文字自适应，放不下就横向滚 ──────────────
                // 「类型栏放在底部」打开时整行搬到列表下方（见主体之后的底部类型栏）。
                if (!tabsAtBottom) {
                    ClipboardCategoryTabs(
                        categories = categories,
                        pagerState = pagerState,
                        scrollState = categoryTabsScrollState,
                        onBounds = { categoryTabsBounds = it },
                        onSelect = { index ->
                            actionBar.dismiss()
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                    )

                    Spacer(Modifier.height(7.dp))
                }

                // ── 来源筛选（仅「详细卡片」样式）：上游两种样式完全不渲染这一段 ──
                if (
                    listStyle == ClipboardFloatListStyle.DETAIL_CARD &&
                    showSourceFilter &&
                    availableSources.isNotEmpty()
                ) {
                    ClipboardDetailSourceFilterRow(
                        sources = availableSources,
                        selected = sourceFilter,
                        onSelect = { picked ->
                            actionBar.dismiss()
                            ClipboardItemMenuOverlayWindow.dismiss()
                            sourceFilter = picked
                            // 筛选条件进 SQL，分页要回到第一页；收藏页同样重置。
                            loadedLimit = minOf(ClipboardCardPageSize, maxLoaded)
                            favoriteLimit = minOf(ClipboardCardPageSize, maxLoaded)
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                }

                // ── 主体：pager 的每一页是一条两列瀑布流，每格是**一条剪贴板记录** ────
                when {
                    entries.isEmpty() && loading -> ClipboardCardHint(
                        text = stringResource(R.string.clipboard_card_loading),
                        color = palette.subColor,
                        modifier = Modifier.weight(1f),
                    )

                    entries.isEmpty() -> ClipboardCardHint(
                        text = stringResource(R.string.clipboard_card_empty),
                        color = palette.subColor,
                        modifier = Modifier.weight(1f),
                    )

                    // 列表外面套一层 Box：只为了让「回到最新」气泡浮在列表上（不压底部类型栏）。
                    else -> Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { pagerBounds = it.boundsInRoot() },
                            // 页 key 必须是 Bundle 可存类型（String/Int）。显式给 String，不要传对象：
                            // SaveableStateHolder 会把对象 key 直接判成非法并抛
                            // "Type of the key ... is not supported"。
                            key = { page -> "clipboard_page_$page" },
                        ) { page ->
                        val pageEntries = entriesByCategory.getOrElse(page) { emptyList() }
                        // 「收藏」页有自己的数据流与分页游标，其余页共用「全部」那条。
                        val pageIsFavorites = categories[page] == ClipboardCategory.FAVORITE
                        val pageHasMore = if (pageIsFavorites) favoriteHasMore else hasMore
                        val pageLoadingMore = if (pageIsFavorites) favoriteLoadingMore else loadingMore
                        val pageLimit = if (pageIsFavorites) favoriteLimit else loadedLimit
                        val pageLoadMore = if (pageIsFavorites) favoriteLoadMore else loadMore
                        // 倒序模式下新条目插在视觉底部（index 0）：已滚上去看旧内容时，
                        // 绝对索引会被整体顶偏，这里按插入条数把位置补偿回去。
                        KeepNewestReadingPosition(
                            entries = pageEntries,
                            enabled = newestAtBottom,
                            listState = singleLineListStates.getOrNull(page),
                            staggeredState = staggeredGridStates.getOrNull(page),
                        )
                        if (pageEntries.isEmpty()) {
                            ClipboardCardHint(
                                text = stringResource(R.string.clipboard_card_empty_filtered),
                                color = palette.subColor,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (listStyle == ClipboardFloatListStyle.SINGLE_LINE) {
                            val startEntryDrag: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit = { target, snapshot ->
                                ClipboardItemMenuOverlayWindow.dismiss()
                                actionBar.dismiss()
                                WidgetPopupOverlayWindow.dismiss()
                                startClipboardEntryDrag(
                                    view = cardDragView,
                                    entry = target,
                                    label = target.dragLabel(context),
                                    snapshot = snapshot,
                                    onUnsupported = { toast(R.string.history_drag_unsupported) },
                                )
                            }
                            // ── 单行样式：一条记录一行，支持长按 Drag&Drop + 右侧竖向三点跟手菜单 ──
                            androidx.compose.foundation.lazy.LazyColumn(
                                state = singleLineListStates[page],
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                // 倒序：index 0 画在底部，最新一条落在右下角把手旁。
                                reverseLayout = newestAtBottom,
                            ) {
                                items(
                                    count = pageEntries.size,
                                    key = { index -> pageEntries[index].id },
                                ) { index ->
                                    val entry = pageEntries[index]
                                    ClipboardSingleLineRow(
                                        entry = entry,
                                        dateLabel = dateLabeller.label(entry.createdAtEpochMs),
                                        favorited = entry.starred,
                                        actionBar = actionBar,
                                        selectionMode = selecting,
                                        selected = entry.id in selectedIds,
                                        onToggleSelected = { checkedIds = selection.toggle(entry.id) },
                                        onOpen = openEntry,
                                        onPreview = { target ->
                                            actionBar.dismiss()
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            ClipboardPreviewOverlayWindow.show(context, target)
                                        },
                                        onShowToolbar = { target, anchorX ->
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            actionBar.show(target, actionsForEntry(target), anchorX)
                                        },
                                        onBeginToolbarDrag = { target, anchorX ->
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            actionBar.beginDrag(target, actionsForEntry(target), anchorX)
                                        },
                                        onToolbarAction = handleEntryAction,
                                        onDragStart = startEntryDrag,
                                    )
                                }
                                if (pageHasMore) {
                                    item(key = ClipboardLoadMoreKey) {
                                        LaunchedEffect(pageLimit, pageLoadingMore) {
                                            if (!pageLoadingMore) pageLoadMore()
                                        }
                                        ClipboardLoadMoreIndicator()
                                    }
                                }
                            }
                        } else if (listStyle == ClipboardFloatListStyle.DETAIL_CARD) {
                            // ── 多行列表样式（个性化）：单栏铺满，见 ClipboardDetailCard.kt ──
                            ClipboardDetailCardList(
                                entries = pageEntries,
                                listState = singleLineListStates[page],
                                reverseLayout = newestAtBottom,
                                dateLabel = { entry -> dateLabeller.label(entry.createdAtEpochMs) },
                                actionBar = actionBar,
                                selectionMode = selecting,
                                selectedIds = selectedIds,
                                onToggleSelected = { entry -> checkedIds = selection.toggle(entry.id) },
                                onOpen = openEntry,
                                onPreview = { target, imageIndex ->
                                    actionBar.dismiss()
                                    ClipboardItemMenuOverlayWindow.dismiss()
                                    ClipboardPreviewOverlayWindow.show(context, target, imageIndex)
                                },
                                onShowToolbar = { target, anchorX ->
                                    ClipboardItemMenuOverlayWindow.dismiss()
                                    actionBar.show(target, actionsForEntry(target), anchorX)
                                },
                                onBeginToolbarDrag = { target, anchorX ->
                                    ClipboardItemMenuOverlayWindow.dismiss()
                                    actionBar.beginDrag(target, actionsForEntry(target), anchorX)
                                },
                                onToolbarAction = handleEntryAction,
                                onDragStart = { target, snapshot ->
                                    ClipboardItemMenuOverlayWindow.dismiss()
                                    actionBar.dismiss()
                                    WidgetPopupOverlayWindow.dismiss()
                                    startClipboardEntryDrag(
                                        view = cardDragView,
                                        entry = target,
                                        label = target.dragLabel(context),
                                        snapshot = snapshot,
                                        onUnsupported = { toast(R.string.history_drag_unsupported) },
                                    )
                                },
                                hasMore = pageHasMore,
                                loadingMore = pageLoadingMore,
                                loadedLimit = pageLimit,
                                onLoadMore = pageLoadMore,
                            )
                        } else {
                            LazyVerticalStaggeredGrid(
                                state = staggeredGridStates[page],
                                columns = StaggeredGridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 2.dp),
                                reverseLayout = newestAtBottom,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalItemSpacing = 10.dp,
                            ) {
                                // key = 条目 id（String）：一条记录一张卡，列表 key 天然唯一，
                                // 不再需要「置顶组用 Long.MIN_VALUE 占位」那套。
                                // 硬约束：列表 / 分页 key 只能是 String / Int；传 Any() 之类的对象
                                // 会触发 SaveableStateHolder 的 "Type of the key ... is not supported"。
                                items(items = pageEntries, key = { entry -> entry.id }) { entry ->
                                    ClipboardEntryCard(
                                        entry = entry,
                                        dateLabel = dateLabeller.label(entry.createdAtEpochMs),
                                        favorited = entry.starred,
                                        actionBar = actionBar,
                                        selectionMode = selecting,
                                        selected = entry.id in selectedIds,
                                        onToggleSelected = { checkedIds = selection.toggle(entry.id) },
                                        onOpen = openEntry,
                                        onPreview = { target ->
                                            actionBar.dismiss()
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            ClipboardPreviewOverlayWindow.show(context, target)
                                        },
                                        onShowToolbar = { target, anchorX ->
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            actionBar.show(target, actionsForEntry(target), anchorX)
                                        },
                                        onBeginToolbarDrag = { target, anchorX ->
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            actionBar.beginDrag(target, actionsForEntry(target), anchorX)
                                        },
                                        onToolbarAction = handleEntryAction,
                                        onDragStart = { target, snapshot ->
                                            // 长按起拖前先把所有 scrim 收掉（工具条 scrim + 窗口级菜单）。
                                            // 组件浮窗不能在这里 dismiss：那会先 detach 源视图，startDragAndDrop
                                            // 只能返回 false；由 startClipboardEntryDrag 在起拖成功后原地隐藏、
                                            // 拖拽结束后恢复。小组件面板沿用其延迟拆窗的 dismiss。
                                            ClipboardItemMenuOverlayWindow.dismiss()
                                            actionBar.dismiss()
                                            WidgetPopupOverlayWindow.dismiss()
                                            startClipboardEntryDrag(
                                                view = cardDragView,
                                                entry = target,
                                                label = target.dragLabel(context),
                                                snapshot = snapshot,
                                                onUnsupported = { toast(R.string.history_drag_unsupported) },
                                            )
                                        },
                                    )
                                }
                                // 最后一项是「加载更多」哨兵：滚到底、进入组合时触发；
                                // loadMore 自己会判 hasMore / 容量上限 / 重复触发。
                                if (pageHasMore) {
                                    item(
                                        key = ClipboardLoadMoreKey,
                                        span = StaggeredGridItemSpan.FullLine,
                                    ) {
                                        // 页加载完成后（loadingMore 落回 false）若哨兵还在可视区，
                                        // 再补一页 —— 内容不足一屏时用户没法“滚到底”，只能由这里续上。
                                        LaunchedEffect(pageLimit, pageLoadingMore) {
                                            if (!pageLoadingMore) pageLoadMore()
                                        }
                                        ClipboardLoadMoreIndicator()
                                    }
                                }
                            }
                        }
                    }
                    // 倒序 + 已滚离「最新」端：浮出「回到最新」气泡（只覆盖列表区域，
                    // 不压底部的类型栏）。非倒序模式 atNewest 恒真，这里不会出现。
                    if (newestAtBottom && !atNewest) {
                        ClipboardJumpToNewestBubble(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp),
                            onClick = {
                                scope.launch {
                                    val page = pagerState.currentPage
                                    if (listStyle == ClipboardFloatListStyle.CARD) {
                                        staggeredGridStates.getOrNull(page)
                                            ?.animateScrollToItem(0)
                                    } else {
                                        singleLineListStates.getOrNull(page)
                                            ?.animateScrollToItem(0)
                                    }
                                }
                            },
                        )
                    }
                    }
                }
                // ── 类型栏在底部：0.5dp 分隔线 + 分类行；底部避开中间上滑把手、右侧避开缩放手柄。
                //    多选时隐藏：切 tab 本来就会清空选择，底栏让位给批量操作条。
                if (tabsAtBottom && !selecting) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(scheme.onSurface.copy(alpha = 0.08f)),
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                end = ClipboardTabsBottomHandleInsetDp.dp,
                                bottom = ClipboardTabsBottomReserveDp.dp,
                            ),
                    ) {
                        ClipboardCategoryTabs(
                            categories = categories,
                            pagerState = pagerState,
                            scrollState = categoryTabsScrollState,
                            onBounds = { categoryTabsBounds = it },
                            onSelect = { index ->
                                actionBar.dismiss()
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                        )
                    }
                }
            }
        }

        // ── 工具条展开时：整张卡盖一层 scrim，点击它收起工具条 ──────────────────
        if (actionBar.visible) {
            // scrim 自己吞掉全部事件：点它 = 关闭工具条，底下的卡片 / pager / 瀑布流不响应；
            // 圆角跟卡片一致，不会在四角露出没压暗的玻璃底。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .pointerInput(actionBar) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val down = event.changes.any { it.changedToDownIgnoreConsumed() }
                                event.changes.forEach { it.consume() }
                                if (down) actionBar.dismiss()
                            }
                        }
                    },
            )

            // 返回键关闭工具条。独立剪贴板浮窗的 ComposeView 没有 OnBackPressedDispatcherOwner
            // （返回在 View 层由 OverlayViewBackHandler 处理），这里必须判空，否则一挂钩就崩；
            // 有 owner 的宿主（Activity / 面板页）照常生效。
            if (LocalOnBackPressedDispatcherOwner.current != null) {
                BackHandler { actionBar.dismiss() }
            }

            // ── 顶部工具条（静态 / 跟手两种入口共用同一条横向条）─────────────────
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ClipboardActionBar(
                    state = actionBar,
                    onAction = { action ->
                        val target = actionBar.entry
                        actionBar.dismiss()
                        if (target != null) handleEntryAction(target, action)
                    },
                )
                if (actionBar.cancel) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.clipboard_card_release_to_cancel),
                        color = scheme.error,
                        fontSize = 9.sp,
                        maxLines = 1,
                    )
                }
            }
        }

        // ── 多选批量操作条：只在选择态出现，盖在列表底部 ────────────────────────
        if (selecting) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainer)
                    .border(
                        0.5.dp,
                        scheme.onSurface.copy(alpha = 0.10f),
                        RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.clipboard_card_selected_count, selectedIds.size),
                    color = scheme.onSurface,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                BatchActionButton(
                    iconRes = if (selection.allSelected) {
                        R.drawable.ic_iconoir_check_square
                    } else {
                        R.drawable.ic_iconoir_square
                    },
                    label = stringResource(R.string.clipboard_float_select_all),
                    tint = scheme.primary,
                    enabled = currentPageIds.isNotEmpty(),
                    onClick = { checkedIds = selection.toggleAll() },
                    stateDescription = if (selection.allSelected) {
                        stringResource(R.string.clipboard_card_unselect)
                    } else {
                        null
                    },
                )
                Spacer(Modifier.width(4.dp))
                BatchActionButton(
                    iconRes = R.drawable.ic_iconoir_star,
                    label = stringResource(R.string.clipboard_card_action_favorite),
                    tint = ClipboardFavoriteWarmColor,
                    enabled = selectedIds.isNotEmpty(),
                    onClick = batchFavorite,
                )
                Spacer(Modifier.width(4.dp))
                BatchActionButton(
                    iconRes = R.drawable.ic_iconoir_trash,
                    label = stringResource(R.string.clipboard_card_action_delete),
                    tint = scheme.error,
                    enabled = selectedIds.isNotEmpty(),
                    onClick = batchDelete,
                )
            }
        }

        // ── 批量清理面板：覆盖整张卡片，自身是触摸目标以挡住下层列表 ──────────
        if (cleanupOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(cardShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                ClipboardCleanupPanel(
                    source = source,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    onDismiss = { cleanupOpen = false },
                )
            }
        }
    }
}

/**
 * 条目在**窗口根**坐标系里的矩形 → 屏幕矩形。
 *
 * 菜单是独立的全屏浮层窗口，只认屏幕坐标；`boundsInWindow()` 是窗口根坐标，不能直接加
 * `getLocationOnScreen()`（那会把 ComposeView 在面板窗口里的偏移算两遍）。窗口原点 =
 * 屏幕位置 - 窗口内位置，再把条目自身的 bounds 加上去。
 */
private fun Rect.toScreenRect(view: View): RectF {
    val screenLocation = IntArray(2)
    view.getLocationOnScreen(screenLocation)
    val windowLocation = IntArray(2)
    view.getLocationInWindow(windowLocation)
    val originX = (screenLocation[0] - windowLocation[0]).toFloat()
    val originY = (screenLocation[1] - windowLocation[1]).toFloat()
    return RectF(
        originX + left,
        originY + top,
        originX + right,
        originY + bottom,
    )
}

/**
 * 「回到最新」气泡：倒序渲染、且用户已滚离底部（最新端）时浮在列表下方。
 */
@Composable
private fun ClipboardJumpToNewestBubble(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Text(
        text = stringResource(R.string.clipboard_card_jump_to_newest),
        color = scheme.onPrimary,
        fontSize = 11.sp,
        maxLines = 1,
        modifier = modifier
            .clip(ClipboardCapsuleShape)
            .background(scheme.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/**
 * 倒序遍历时保持阅读位置。
 *
 * 数据是「整页替换」而不是增量 append：新条目到来后 `entries.first()` 会变化；
 * `reverseLayout` 下 index 0 在视觉底部，新条目插在下面会把用户正在看的旧条目整体顶偏。
 * 这里按「老的第一条在新列表里的位移」把 firstVisibleItemIndex 补回去；
 * 本来就停在 index 0（正看着最新）时不补偿，让新条目自然出现。
 */
@Composable
private fun KeepNewestReadingPosition(
    entries: List<ClipboardEntry>,
    enabled: Boolean,
    listState: LazyListState?,
    staggeredState: LazyStaggeredGridState?,
) {
    var prevFirstId by remember { mutableStateOf(entries.firstOrNull()?.id) }
    LaunchedEffect(entries, enabled) {
        val oldFirstId = prevFirstId
        prevFirstId = entries.firstOrNull()?.id
        if (!enabled || oldFirstId == null || entries.isEmpty()) return@LaunchedEffect
        val shift = entries.indexOfFirst { it.id == oldFirstId }
        if (shift <= 0) return@LaunchedEffect
        val maxIndex = entries.lastIndex
        listState?.let { state ->
            val index = state.firstVisibleItemIndex
            if (index > 0) state.scrollToItem((index + shift).coerceAtMost(maxIndex))
        }
        staggeredState?.let { state ->
            val index = state.firstVisibleItemIndex
            if (index > 0) state.scrollToItem((index + shift).coerceAtMost(maxIndex))
        }
    }
}

/** 7 个分类 tab：文字自带内边距 = 宽度自适应，绝不等分。 */
@Composable
private fun ClipboardCategoryTabs(
    categories: List<ClipboardCategory>,
    pagerState: PagerState,
    scrollState: ScrollState,
    onBounds: (Rect) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    // 每个 tab 在 Row 内容坐标系里的矩形：胶囊按它插值，不受横向滚动影响。
    val tabBounds = remember { mutableStateMapOf<Int, Rect>() }
    var viewportWidth by remember { mutableIntStateOf(0) }

    // 选中的 tab 翻到屏外时把它滚进可视区（只在翻页落定后做，拖动过程中不抢滚动）。
    LaunchedEffect(pagerState, scrollState) {
        snapshotFlow {
            val page = pagerState.settledPage
            val center = tabBounds[page]?.center?.x
            if (center == null || viewportWidth <= 0) null else Triple(page, center, viewportWidth)
        }.collect { target ->
            if (target != null) {
                val (_, center, width) = target
                val offset = (center - width / 2f).roundToInt()
                    .coerceIn(0, scrollState.maxValue)
                scrollState.animateScrollTo(offset)
            }
        }
    }

    // 外层 Box 才是滚动容器：内层 Row 是它的子节点，这样 tab 的 `boundsInParent()`
    // 落在**内容坐标系**里（滚动时不变），与 `drawBehind` 画胶囊的坐标系一致。
    // onSizeChanged 必须放在 horizontalScroll 之前（外层），否则量到的是内容宽度，不是视口宽度。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { viewportWidth = it.width }
            .onGloballyPositioned { onBounds(it.boundsInRoot()) }
            .horizontalScroll(scrollState),
    ) {
        Row(
            modifier = Modifier
                .drawBehind {
                    if (categories.isEmpty() || tabBounds.isEmpty()) return@drawBehind
                    // 连续页码 = currentPage + currentPageOffsetFraction：手指拖动时
                    // offsetFraction 每帧变化，胶囊在 A→B 之间线性移动（x 与宽度都插值），
                    // 不再等翻页落定后跳一下。
                    val lastIndex = categories.lastIndex
                    val rawPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
                    val position = rawPosition.coerceIn(0f, lastIndex.toFloat())
                    val from = position.toInt().coerceIn(0, lastIndex)
                    val to = (from + 1).coerceAtMost(lastIndex)
                    val fraction = (position - from).coerceIn(0f, 1f)
                    val start = tabBounds[from] ?: return@drawBehind
                    val end = tabBounds[to] ?: start
                    val left = start.left + (end.left - start.left) * fraction
                    val width = start.width + (end.width - start.width) * fraction
                    drawRoundRect(
                        color = scheme.primary,
                        topLeft = Offset(left, start.top),
                        size = Size(width, start.height),
                        cornerRadius = CornerRadius(start.height / 2f),
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            categories.forEachIndexed { index, category ->
                val selected = index == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .clip(ClipboardCapsuleShape)
                        .onGloballyPositioned { coordinates ->
                            tabBounds[index] = coordinates.boundsInParent()
                        }
                        .clickable { onSelect(index) }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(category.labelRes),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        // 选中 = 蓝色填色胶囊 + 白字；未选中 = 透明底 + 次级文字色。
                        color = if (selected) Color.White else scheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** 卡内搜索框：按日期标题 / 条目正文过滤。 */
@Composable
private fun ClipboardSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focusRequester.requestFocus() }
        // 窗口在搜索态才刚放开 FLAG_NOT_FOCUSABLE（见 ComponentFloatOverlayWindow.setSearchFocus），
        // 这里再补一次 show：部分 ROM 不会因为 Compose 文本框 focus 就自动起 IME。
        keyboard?.show()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(ClipboardCapsuleShape)
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.92f))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.Search.at(ClipboardIconWeight),
            contentDescription = null,
            tint = scheme.onSurfaceVariantSummary,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(6.dp))
        val searchState = androidx.compose.foundation.text.input.rememberTextFieldState(initialText = query)
        val currentQuery by androidx.compose.runtime.rememberUpdatedState(query)
        val currentOnQueryChange by androidx.compose.runtime.rememberUpdatedState(onQueryChange)
        LaunchedEffect(searchState) {
            androidx.compose.runtime.snapshotFlow { searchState.text.toString() }.collect { next ->
                if (next != currentQuery) currentOnQueryChange(next)
            }
        }
        LaunchedEffect(query) {
            if (searchState.text.toString() != query) {
                searchState.edit {
                    replace(0, length, query)
                    selection = androidx.compose.ui.text.TextRange(length)
                }
            }
        }
        BasicTextField(
            state = searchState,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            textStyle = MiuixTheme.textStyles.footnote1.copy(color = scheme.onSurface),
            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(scheme.primary),
            decorator = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (searchState.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.clipboard_card_search_hint),
                            style = MiuixTheme.textStyles.footnote1,
                            color = scheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Close1.at(ClipboardIconWeight),
                    contentDescription = stringResource(R.string.search_clear),
                    tint = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/**
 * 「按来源筛选」的横向胶囊行：第一个是「全部」，后面按出现顺序列出应用（带来源应用图标）。
 *
 * 只在详细卡片样式、且点了卡头筛选按钮之后展示。
 */
@Composable
private fun ClipboardDetailSourceFilterRow(
    sources: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        item(key = "source_all") {
            ClipboardDetailSourceChip(
                label = stringResource(R.string.clipboard_detail_source_all),
                selected = selected == null,
                onClick = { onSelect(null) },
            )
        }
        items(count = sources.size, key = { index -> "source_${sources[index]}" }) { index ->
            val packageName = sources[index]
            ClipboardDetailSourceChip(
                label = rememberClipboardDetailSourceLabel(packageName),
                icon = rememberClipboardDetailSourceChipIcon(packageName),
                selected = selected == packageName,
                onClick = { onSelect(packageName) },
            )
        }
    }
}

@Composable
private fun ClipboardDetailSourceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageBitmap? = null,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(ClipboardCapsuleShape)
            .background(
                if (selected) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainer
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(ClipboardDetailSourceChipIconSizeDp.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

private const val ClipboardDetailSourceChipIconSizeDp = 12
/** 与详细卡片来源徽标共用同一 px 尺寸，命中 [AppIconOverride] 内同一份缓存。 */
private const val ClipboardDetailSourceChipIconPx = 64

/**
 * 来源胶囊的图标：走 [AppIconOverride]（全局图标包 / 应用图标覆盖），未命中回退系统图标。
 *
 * 与徽标一样观察图标版本号，切换图标包后胶囊图标立即刷新。
 */
@Composable
private fun rememberClipboardDetailSourceChipIcon(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    val globalIconRevision = GlobalIconStore.revision
    val themeRevision = IconThemeStore.revision
    val icon by produceState<ImageBitmap?>(
        initialValue = null,
        packageName,
        globalIconRevision,
        themeRevision,
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                AppIconOverride.bitmap(context, packageName, ClipboardDetailSourceChipIconPx)
                    ?.asImageBitmap()
                    ?: context.packageManager
                        .getApplicationIcon(packageName)
                        .toBitmap(48, 48)
                        .asImageBitmap()
            }.getOrNull()
        }
    }
    return icon
}

/** 来源包名 → 应用名（解析失败就用包名本身）。 */
@Composable
private fun rememberClipboardDetailSourceLabel(packageName: String): String {
    val context = LocalContext.current
    return remember(packageName) {
        runCatching {
            val pm = context.applicationContext.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }
}

/** 空态 / 加载态的统一排版（整块卡片内居中）。 */
@Composable
private fun ClipboardCardHint(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

/**
 * 瀑布流末尾的「加载更多」哨兵：只占一条矮行，进入组合时由外层 `LaunchedEffect` 触发。
 *
 * 真正的结束判定在 [ClipboardCardContent] 的 `hasMore`：返回不足一页 / 到达历史容量上限后
 * 这个 item 就不会再挂出来。
 */
@Composable
private fun ClipboardLoadMoreIndicator() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.clipboard_card_loading),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

/**
 * 一条剪贴板记录 = 一张卡（一墨的结构）。
 *
 * 卡头 = 这条自己的日期 + 纯状态图标（置顶 ↑ / 收藏 ★，都不可点）+ 图片预览 👁 + ⋯ 三点；
 * 卡身 = 这条的缩略图（图片按**真实宽高比**裁切）或正文（最多 4 行）。
 *
 * 手势分工（长按三点的工具条入口不受影响，三点自己消费按下事件）：
 * - 点卡身 → [onOpen]，弹菜单（锚点 = 本条目自己的窗口矩形，按一墨公式摆在上 / 下方）；
 * - 长按卡身 → [onDragStart]，跨应用拖拽（ClipData + `View.startDragAndDrop`），
 *   拖影是卡片的 1:1 快照（[ClipboardDragSnapshot]），按哪儿抓哪儿。
 *
 * 两者必须是**同一个** `combinedClickable`：叠两个 clickable 之后长按会先被 click 认领，
 * 拖拽根本起不来（`HistoryEntryCardParts` 里记过同一个坑）。
 */
/**
 * 单行样式的条目行（「浮动剪贴板 → 列表样式 = 单行」）。
 *
 * 与 [ClipboardEntryCard] 是**同一份数据、同一套回调**的两种排版：
 * - 单行：一条记录一行，类型徽标 + 一行正文 + 状态图标 + 时间，列表是 `LazyColumn`；
 * - 多行卡片：每条一张卡、两列瀑布流，卡身最多 4 行正文（[ClipboardEntryCard]）。
 *
 * 交互与卡片对齐：点行 = 这条自己的菜单（复制 / 粘贴 / 分享 / 浏览器）；长按 = 顶部工具条；
 * 多选态下点 / 长按都变成勾选（与卡片的 `combinedClickable` 一致）。
 */
@Composable
private fun ClipboardSingleLineRow(
    entry: ClipboardEntry,
    dateLabel: String,
    favorited: Boolean,
    actionBar: ClipboardActionBarState,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelected: () -> Unit,
    onOpen: (ClipboardEntry, Rect) -> Unit,
    onPreview: (ClipboardEntry) -> Unit,
    onShowToolbar: (ClipboardEntry, Float) -> Unit,
    onBeginToolbarDrag: (ClipboardEntry, Float) -> Unit,
    onToolbarAction: (ClipboardEntry, ClipboardAction) -> Unit,
    onDragStart: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val currentPreview by rememberUpdatedState(onPreview)
    val hasImage = entry.hasImageContent()
    val bodyText = remember(entry) { entry.cardBodyText() }
    val typeLabel = stringResource(entry.cardTypeLabelRes())
    val moreDescription = stringResource(R.string.clipboard_card_more)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clipboardEntrySurfaceGestures(
                entry = entry,
                selectionMode = selectionMode,
                onToggleSelected = onToggleSelected,
                onOpen = onOpen,
                onDragStart = onDragStart,
            ),
        shape = ClipboardGroupShape,
        color = scheme.surfaceContainer.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, scheme.onSurface.copy(alpha = 0.06f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = typeLabel,
                color = scheme.onSurfaceVariantSummary,
                fontSize = 9.sp,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(scheme.onSurface.copy(alpha = 0.06f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = bodyText.ifBlank { entry.text }.ifBlank { typeLabel },
                color = scheme.onSurface,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (entry.pinned) {
                ClipboardGroupStateIcon(
                    iconRes = R.drawable.ic_iconoir_arrow_up,
                    description = stringResource(R.string.clipboard_card_action_pin_top),
                    tint = scheme.primary,
                )
            }
            if (favorited) {
                ClipboardGroupStateIcon(
                    iconRes = R.drawable.ic_star_filled,
                    description = stringResource(R.string.clipboard_card_action_favorite),
                    tint = ClipboardFavoriteWarmColor,
                )
            }
            if (selectionMode) {
                ClipboardSelectionCheck(selected = selected, onClick = onToggleSelected)
            } else if (hasImage) {
                ClipboardGroupHeaderIcon(
                    iconRes = R.drawable.ic_iconoir_eye,
                    description = stringResource(R.string.clipboard_card_preview_image),
                    onClick = { currentPreview(entry) },
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = dateLabel,
                color = scheme.onSurfaceVariantSummary,
                fontSize = 9.sp,
                maxLines = 1,
            )
            if (!selectionMode) {
                Spacer(Modifier.width(2.dp))
                ClipboardMoreMenuButton(
                    entry = entry,
                    actionBar = actionBar,
                    moreDescription = moreDescription,
                    vertical = true,
                    buttonSize = 22.dp,
                    onShowToolbar = onShowToolbar,
                    onBeginToolbarDrag = onBeginToolbarDrag,
                    onToolbarAction = onToolbarAction,
                )
            }
        }
    }
}

@Composable
private fun ClipboardEntryCard(
    entry: ClipboardEntry,
    dateLabel: String,
    favorited: Boolean,
    actionBar: ClipboardActionBarState,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelected: () -> Unit,
    onOpen: (ClipboardEntry, Rect) -> Unit,
    onPreview: (ClipboardEntry) -> Unit,
    onShowToolbar: (ClipboardEntry, Float) -> Unit,
    onBeginToolbarDrag: (ClipboardEntry, Float) -> Unit,
    onToolbarAction: (ClipboardEntry, ClipboardAction) -> Unit,
    onDragStart: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val hasImage = entry.hasImageContent()
    val bodyText = remember(entry) { entry.cardBodyText() }
    val typeLabel = stringResource(entry.cardTypeLabelRes())
    val moreDescription = stringResource(R.string.clipboard_card_more)
    val pinnedDescription = stringResource(R.string.clipboard_card_action_pin_top)
    val favoriteDescription = stringResource(R.string.clipboard_card_action_favorite)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clipboardEntrySurfaceGestures(
                entry = entry,
                selectionMode = selectionMode,
                onToggleSelected = onToggleSelected,
                onOpen = onOpen,
                onDragStart = onDragStart,
            ),
        shape = ClipboardGroupShape,
        color = scheme.surfaceContainer.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, scheme.onSurface.copy(alpha = 0.06f)),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // 卡头：日期 + 置顶 ↑ / 收藏 ★（纯状态，不可点）+ 图片预览 + 横向三点。
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dateLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (entry.pinned) {
                    ClipboardGroupStateIcon(
                        iconRes = R.drawable.ic_iconoir_arrow_up,
                        description = pinnedDescription,
                        tint = scheme.primary,
                    )
                }
                if (favorited) {
                    ClipboardGroupStateIcon(
                        iconRes = R.drawable.ic_star_filled,
                        description = favoriteDescription,
                        tint = ClipboardFavoriteWarmColor,
                    )
                }
                if (selectionMode) {
                    ClipboardSelectionCheck(
                        selected = selected,
                        onClick = onToggleSelected,
                    )
                }
                if (!selectionMode && hasImage) {
                    ClipboardGroupHeaderIcon(
                        iconRes = R.drawable.ic_iconoir_eye,
                        description = stringResource(R.string.clipboard_card_preview_image),
                        onClick = { onPreview(entry) },
                    )
                }
                if (!selectionMode) {
                    ClipboardMoreMenuButton(
                        entry = entry,
                        actionBar = actionBar,
                        moreDescription = moreDescription,
                        vertical = false,
                        buttonSize = 17.dp,
                        onShowToolbar = onShowToolbar,
                        onBeginToolbarDrag = onBeginToolbarDrag,
                        onToolbarAction = onToolbarAction,
                    )
                }
            }

            Spacer(Modifier.height(5.dp))

            // 卡身：图片按**真实宽高比**渲染缩略图（裁切），文本显示最多 4 行。
            if (hasImage) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val density = LocalDensity.current
                    val widthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
                    val thumbnail = rememberEntryThumbnail(
                        entry = entry,
                        enabled = true,
                        widthPx = widthPx,
                    )
                    val bitmap = thumbnail.bitmap
                    val imageModifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f / thumbnail.ratio)
                        .clip(ClipboardThumbShape)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = imageModifier,
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier = imageModifier.background(
                                scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            ),
                        )
                    }
                }
            } else {
                Text(
                    text = bodyText.ifBlank { typeLabel },
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 卡头的小图标按钮（17dp 触点 / 16dp iconoir 图标；卡片很窄，不能用标准 IconButton）。
 */
@Composable
internal fun ClipboardGroupHeaderIcon(
    @DrawableRes iconRes: Int,
    description: String,
    onClick: () -> Unit,
    tint: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
) {
    Box(
        modifier = Modifier
            .size(17.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(ClipboardActionIconSize),
        )
    }
}

/**
 * 卡头的**状态**图标（置顶 ↑ / 收藏 ★）：纯指示，不接点击、不给水波纹。
 *
 * 尺寸与 [ClipboardGroupHeaderIcon] 对齐（16dp iconoir 矢量），只靠 tint 表达状态：
 * 收藏用暖色 [ClipboardFavoriteWarmColor]，置顶用主题 primary 色。
 */
@Composable
internal fun ClipboardGroupStateIcon(
    @DrawableRes iconRes: Int,
    description: String,
    tint: Color,
) {
    Icon(
        painter = painterResource(iconRes),
        contentDescription = description,
        tint = tint,
        modifier = Modifier
            .padding(start = 3.dp)
            .size(ClipboardActionIconSize),
    )
}

/**
 * 横向三点（⋯）。
 *
 * Miuix 图标集里的 `More` 是**竖向**三点，与交互稿相反（一墨的卡头是 more-horiz），
 * 所以这里按 2.6dp 圆点横排画一遍：宽度 ≈ 12dp，和原来的图标槽位一样大。
 */
@Composable
private fun ClipboardMoreHorizGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(2.6.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
        }
    }
}

@Composable
private fun ClipboardMoreVertGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(2.6.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
        }
    }
}

/**
 * 单行条目与瀑布流卡片共用的点按 / 长按 Drag&Drop 交互修饰符。
 */
@Composable
internal fun Modifier.clipboardEntrySurfaceGestures(
    entry: ClipboardEntry,
    selectionMode: Boolean,
    onToggleSelected: () -> Unit,
    onOpen: (ClipboardEntry, Rect) -> Unit,
    onDragStart: (ClipboardEntry, ClipboardDragSnapshot?) -> Unit,
): Modifier {
    val scheme = MiuixTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val localDensity = LocalDensity.current
    val snapshotLayer = rememberGraphicsLayer()
    val pressPoint = remember { mutableStateOf(Offset.Zero) }
    val entryBounds = remember { mutableStateOf(Rect.Zero) }
    val currentOpen by rememberUpdatedState(onOpen)
    val currentDragStart by rememberUpdatedState(onDragStart)

    return this
        .onGloballyPositioned { entryBounds.value = it.boundsInWindow() }
        .drawWithContent {
            if (size.width > 0f && size.height > 0f) {
                snapshotLayer.record(
                    size = androidx.compose.ui.unit.IntSize(
                        size.width.toInt(),
                        size.height.toInt(),
                    ),
                ) {
                    drawRect(color = scheme.surfaceContainer.copy(alpha = 1f))
                    this@drawWithContent.drawContent()
                }
                drawContent()
            } else {
                drawContent()
            }
        }
        .pointerInput(entry.id) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes
                        .firstOrNull { it.changedToDownIgnoreConsumed() }
                        ?.let { pressPoint.value = it.position }
                }
            }
        }
        .combinedClickable(
            onClick = {
                if (selectionMode) onToggleSelected() else currentOpen(entry, entryBounds.value)
            },
            onLongClick = {
                if (selectionMode) {
                    onToggleSelected()
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        val snapshot = runCatching {
                            val styled = buildClipboardDragShadowBitmap(
                                source = snapshotLayer.toImageBitmap(),
                                density = localDensity.density,
                                surfaceColor = scheme.surfaceContainer,
                                borderColor = scheme.onSurface.copy(alpha = 0.10f),
                            )
                            ClipboardDragSnapshot(
                                bitmap = styled.bitmap,
                                touchPoint = pressPoint.value + Offset(
                                    styled.insetPx.toFloat(),
                                    styled.insetPx.toFloat(),
                                ),
                            )
                        }.getOrNull()
                        currentDragStart(entry, snapshot)
                    }
                }
            },
        )
}

/**
 * 剪贴板条目三点按钮（支持横/竖三点，点击静态工具条 + 长按跟手滑动工具条）。
 */
@Composable
internal fun ClipboardMoreMenuButton(
    entry: ClipboardEntry,
    actionBar: ClipboardActionBarState,
    moreDescription: String,
    vertical: Boolean,
    buttonSize: androidx.compose.ui.unit.Dp,
    onShowToolbar: (ClipboardEntry, Float) -> Unit,
    onBeginToolbarDrag: (ClipboardEntry, Float) -> Unit,
    onToolbarAction: (ClipboardEntry, ClipboardAction) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val dotBounds = remember { mutableStateOf(Rect.Zero) }
    val currentShowToolbar by rememberUpdatedState(onShowToolbar)
    val currentBeginToolbarDrag by rememberUpdatedState(onBeginToolbarDrag)
    val currentToolbarAction by rememberUpdatedState(onToolbarAction)
    // pointerInput 以 entry.id 为 key：同一条记录的收藏/置顶状态变化时不会重启手势协程，
    // 直接捕获 entry 会让「取消收藏」写库成功后仍读到旧快照。用 UpdatedState 取最新条目。
    val currentEntry by rememberUpdatedState(entry)

    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .onGloballyPositioned { dotBounds.value = it.boundsInWindow() }
            .pointerInput(entry.id) {
                val cancelPx = ClipboardActionCancelDp.dp.toPx()
                awaitPointerEventScope {
                    var activePointer: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                        if (down != null && activePointer == null) {
                            activePointer = down.id
                            actionBar.notePress(dotBounds.value.topLeft + down.position)
                        }
                        val pointer = activePointer ?: continue
                        val change = event.changes.firstOrNull { it.id == pointer } ?: continue
                        if (actionBar.drag && actionBar.entry?.id == currentEntry.id) {
                            change.consume()
                            val previousHighlight = actionBar.highlight
                            val wasCancel = actionBar.cancel
                            actionBar.track(
                                windowPoint = dotBounds.value.topLeft + change.position,
                                cancelPx = cancelPx,
                            )
                            if (actionBar.highlight != previousHighlight) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            if (!wasCancel && actionBar.cancel) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            if (!change.pressed) {
                                val action = actionBar.finish()
                                haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                activePointer = null
                                if (action != null) currentToolbarAction(currentEntry, action)
                            }
                        } else if (!change.pressed) {
                            activePointer = null
                        }
                    }
                }
            }
            .pointerInput(entry.id) {
                detectTapGestures(
                    onTap = {
                        currentShowToolbar(currentEntry, dotBounds.value.center.x)
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentBeginToolbarDrag(currentEntry, dotBounds.value.center.x)
                    },
                )
            }
            .semantics {
                contentDescription = moreDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        if (vertical) {
            ClipboardMoreVertGlyph(tint = scheme.onSurfaceVariantSummary)
        } else {
            ClipboardMoreHorizGlyph(tint = scheme.onSurfaceVariantSummary)
        }
    }
}

/**
 * 多选态的勾选框：与卡头其它小图标同尺寸（17dp 触点 / 16dp iconoir）。
 *
 * 方形复选框（`ic_iconoir_square` / `ic_iconoir_check_square`）而不是圆点，
 * 与「工具条 = 点按动作」在视觉上区分开：这里是勾选、不是执行。
 */
@Composable
internal fun ClipboardSelectionCheck(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val selectionCd = stringResource(
        if (selected) R.string.clipboard_card_unselect else R.string.clipboard_card_select,
    )
    Box(
        modifier = Modifier
            .size(17.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = selectionCd },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(
                if (selected) R.drawable.ic_iconoir_check_square else R.drawable.ic_iconoir_square,
            ),
            contentDescription = null,
            tint = if (selected) scheme.primary else scheme.onSurfaceVariantSummary,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** 批量操作条上的一个动作（图标 + 2 字文案）；没有选中项时置灰且不可点。 */
@Composable
private fun BatchActionButton(
    @DrawableRes iconRes: Int,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    stateDescription: String? = null,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .then(
                if (stateDescription != null) {
                    Modifier.semantics { this.stateDescription = stateDescription }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

/**
 * 横向工具条：一排「iconoir 图标 + 2 字小字」，整条宽度按一墨公式算。
 *
 * 选中项**自己带底色**：`primary` 12% 的圆角胶囊，未选中无底色。一墨原来的「白色 18% 滑块
 * 层 + 150ms 位移动画」在浅色工具条上几乎看不见，整层已去掉（[ClipboardActionBarSelectedBgAlpha]）。
 *
 * 项间是 1dp 竖线：与选中项相邻的左右两条同步淡出到 0，其余保持 `outline` 60%。
 *
 * 颜色只有一套：收藏这一格常亮暖色（[ClipboardFavoriteWarmColor]），删除选中为 `error`，
 * 其余选中 `primary`、未选中 `onSurfaceVariant` 85%。图标粗细不随选中变化。
 *
 * [ClipboardActionBarState.drag] = true 时是跟手模式：按钮不吃点击，高亮完全由手指的
 * x 比例决定，松手落到哪一项就执行哪一项。
 */
@Composable
internal fun ClipboardActionBar(
    state: ClipboardActionBarState,
    onAction: (ClipboardAction) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val actions = state.actions
    val cancel = state.cancel
    val highlight = state.highlight

    // 宽度 = 项宽总和 + 左右各 6dp（不再用一墨的 40×scale 大内边距，整条只比图标组宽 12dp）。
    val paddingVertical = (MENU_PADDING_VERTICAL * ClipboardActionBarScale).dp
    val desiredWidth = (MENU_ITEM_WIDTH * actions.size * ClipboardActionBarScale).dp +
        ClipboardActionBarPaddingH * 2

    // 卡片可能比一墨的固定宽度窄（窄面板）：按父约束夹一下，绝不横向溢出。
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val barWidth = if (maxWidth < desiredWidth) maxWidth else desiredWidth
        Surface(
            modifier = Modifier
                .width(barWidth)
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInWindow()
                    state.updateBarBounds(left = bounds.left, width = bounds.width)
                },
            shape = ClipboardActionBarShape,
            color = scheme.surfaceContainer,
            border = BorderStroke(0.5.dp, scheme.onSurface.copy(alpha = 0.10f)),
            shadowElevation = if (com.slideindex.app.overlay.rememberOverlayShadowEnabled()) 8.dp else 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ClipboardActionBarPaddingH,
                        vertical = paddingVertical,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.forEachIndexed { index, action ->
                    // 底色跟着选中项走：没有滑块层，选中项自己铺 `primary` 12%。
                    ClipboardActionBarItem(
                        action = action,
                        selected = !cancel && index == highlight,
                        clickEnabled = !state.drag,
                        onClick = { onAction(action) },
                    )
                    if (index < actions.lastIndex) {
                        // 与选中项相邻的两条（左、右）淡出到 0；取消态没有选中项，全部复原。
                        ClipboardActionBarDivider(
                            hidden = !cancel && (index == highlight - 1 || index == highlight),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 工具条的一格：只有 16dp 图标，**不显示小字**（文案留在 [contentDescription] 里）。
 *
 * 格子固定 40dp 高、按 `weight` 等分宽度；选中时自己铺 `primary` 12% 的小圆角矩形。
 */
@Composable
private fun RowScope.ClipboardActionBarItem(
    action: ClipboardAction,
    selected: Boolean,
    clickEnabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val description = stringResource(action.descriptionRes)
    val tint = when {
        // 收藏：选中 / 未选中都是暖色（粗细不变，只换颜色）。
        action.favoriteToggle -> ClipboardFavoriteWarmColor
        // 删除（id = 5）是危险动作：选中才换成 error。
        selected && action == ClipboardAction.DELETE -> scheme.error
        selected -> scheme.primary
        else -> scheme.onSurfaceVariantSummary.copy(alpha = 0.85f)
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .height(ClipboardActionBarItemHeight)
            .clip(ClipboardActionBarItemShape)
            // 选中底色：主题 primary 12%（暗色主题自动跟随），未选中完全透明。
            .background(
                if (selected) {
                    scheme.primary.copy(alpha = ClipboardActionBarSelectedBgAlpha)
                } else {
                    Color.Transparent
                },
            )
            .then(if (clickEnabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(action.iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(ClipboardActionIconSize),
        )
    }
}

/** 工具条项间 1dp 竖线：`outline` 60%、13dp 高、水平偏移 -0.5dp 压在两项交界上。 */
@Composable
private fun ClipboardActionBarDivider(hidden: Boolean) {
    val scheme = MiuixTheme.colorScheme
    val alpha by animateFloatAsState(
        targetValue = if (hidden) 0f else 1f,
        animationSpec = tween(ClipboardActionBarAnimMs, easing = LinearOutSlowInEasing),
        label = "clipboardActionBarDivider",
    )
    Box(
        modifier = Modifier
            .offset(x = ClipboardActionBarDividerOffsetX)
            .width(1.dp)
            .height(ClipboardActionBarDividerHeight)
            .background(scheme.outline.copy(alpha = ClipboardActionBarDividerAlpha * alpha)),
    )
}

/** 按这条记录的类型 + 收藏/置顶状态给出工具条的动作序列（顺序即跟手切换顺序）。 */
internal fun clipboardEntryActions(
    entry: ClipboardEntry,
    favorited: Boolean,
    pinned: Boolean,
): List<ClipboardAction> {
    val base = listOf(
        if (pinned) ClipboardAction.UNPIN_TOP else ClipboardAction.PIN_TOP,
        if (favorited) ClipboardAction.UNFAVORITE else ClipboardAction.FAVORITE,
        ClipboardAction.SHARE,
        ClipboardAction.PIN,
    )
    val extra = when {
        entry.hasImageContent() -> listOf(
            ClipboardAction.EDIT,
            ClipboardAction.SAVE_IMAGE,
            ClipboardAction.DELETE,
            ClipboardAction.SEGMENT,
        )

        entry.cardCategory() == ClipboardCategory.FILE -> listOf(
            ClipboardAction.DELETE,
            ClipboardAction.SEARCH,
        )

        // 链接 / 验证码 / 普通文本都按文本处理（只差分类 tab，工具条动作一致）。
        else -> listOf(
            ClipboardAction.TRANSLATE,
            ClipboardAction.SEARCH,
            ClipboardAction.DELETE,
            ClipboardAction.SEGMENT,
        )
    }
    return base + extra
}

// ── 日期 / 分类 ─────────────────────────────────────────────────────────────

/**
 * 一条记录的卡头日期：今天 / 昨天 / M-d / yyyy-M-d。
 *
 * 一墨是「一条记录一张卡」，日期属于条目本身，所以按 `createdAtEpochMs` 现算，
 * 不再有「按天分组」那一层。当天 0 点走 [clipboardDayStart]（Calendar，避开夏令时），
 * 结果按天缓存：一页 200 条也只算十几天，且列表滚动时不再重复建 formatter。
 */
private class ClipboardDateLabeller(todayLabel: String, yesterdayLabel: String) {
    private val today = todayLabel
    private val yesterday = yesterdayLabel
    private val todayStart = clipboardDayStart(System.currentTimeMillis())
    private val yesterdayStart = clipboardDayStart(todayStart - 1)
    private val todayYear = Calendar.getInstance().apply { timeInMillis = todayStart }.get(Calendar.YEAR)
    private val sameYearFormat = SimpleDateFormat("M-d", Locale.getDefault())
    private val otherYearFormat = SimpleDateFormat("yyyy-M-d", Locale.getDefault())
    private val cache = mutableMapOf<Long, String>()

    fun label(epochMs: Long): String {
        val dayStart = clipboardDayStart(epochMs)
        cache[dayStart]?.let { return it }
        val year = Calendar.getInstance().apply { timeInMillis = dayStart }.get(Calendar.YEAR)
        val label = when (dayStart) {
            todayStart -> today
            yesterdayStart -> yesterday
            else -> (if (year == todayYear) sameYearFormat else otherYearFormat).format(Date(dayStart))
        }
        cache[dayStart] = label
        return label
    }
}

/** 当天 0 点的时间戳（用 Calendar 而不是固定 86400000，避开夏令时）。 */
private fun clipboardDayStart(epochMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = epochMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun ClipboardEntry.cardCategory(): ClipboardCategory {
    if (hasImageContent()) return ClipboardCategory.IMAGE
    val mime = mimeType.orEmpty().lowercase()
    if (isFileEntry(mime)) return ClipboardCategory.FILE
    if (hasHttpLink()) return ClipboardCategory.LINK
    if (isVerificationCode()) return ClipboardCategory.CODE
    return ClipboardCategory.TEXT
}

private fun ClipboardEntry.matchesCategory(category: ClipboardCategory): Boolean = when (category) {
    ClipboardCategory.ALL -> true
    // 收藏页的数据已经由 SQL（`starred = 1`）筛过，这里不再二次判定。
    ClipboardCategory.FAVORITE -> true
    else -> cardCategory() == category
}

private val ClipboardHttpLinkRegex = Regex("""https?://""", RegexOption.IGNORE_CASE)

private fun ClipboardEntry.isFileEntry(mime: String): Boolean {
    if (mime.startsWith("image/") || mime.startsWith("text/")) return false
    if (type == ClipboardEntryType.INTENT) return false
    return isLocalFileUriEntry() || mime.isNotEmpty()
}

private fun ClipboardEntry.hasHttpLink(): Boolean =
    ClipboardHttpLinkRegex.containsMatchIn(text) ||
        ClipboardHttpLinkRegex.containsMatchIn(uri.orEmpty())

private fun ClipboardEntry.isVerificationCode(): Boolean {
    val trimmed = text.trim()
    return trimmed.length in 4..8 && trimmed.all { it.isDigit() }
}

/** 条目正文：图片条目的 `text` 可能是一整段 data URI，不能直接当正文画出来。 */
private fun ClipboardEntry.cardBodyText(): String {
    val raw = text.trim()
    if (raw.isNotEmpty() && !isOpaqueImagePayload(raw)) return raw
    val uriText = uri.orEmpty().trim()
    if (uriText.isNotEmpty() &&
        !uriText.startsWith("content://", ignoreCase = true) &&
        !uriText.startsWith("file://", ignoreCase = true)
    ) {
        return uriText
    }
    return ""
}

private fun ClipboardEntry.isOpaqueImagePayload(raw: String): Boolean {
    if (!hasImageContent()) return false
    return raw.startsWith("data:image", ignoreCase = true) || raw.length > 200
}

private fun ClipboardEntry.cardTypeLabelRes(): Int = when (cardCategory()) {
    ClipboardCategory.IMAGE -> R.string.clipboard_card_type_image
    ClipboardCategory.FILE -> R.string.clipboard_card_type_file
    ClipboardCategory.LINK -> R.string.clipboard_card_type_link
    ClipboardCategory.CODE -> R.string.clipboard_card_type_code
    else -> R.string.clipboard_card_type_text
}

// ── 缩略图 / 剪贴板动作 ──────────────────────────────────────────────────────

/** 单条卡片缩略图 + 它该用的宽高比。 */
private data class ClipboardEntryThumbnail(
    val bitmap: ImageBitmap?,
    val ratio: Float = ClipboardThumbnailRatioDefault,
)

/**
 * 单条卡片的缩略图：先按 [BitmapFactory] 读出的**真实宽高比**算出这一格该多高，再按
 * 「宽度 × 高度」解码（IO 线程，采样 + 裁切都在 [ClipboardImageStore] 里做）。
 *
 * 比例夹在 [ClipboardThumbnailRatioMin]..[ClipboardThumbnailRatioMax]：超宽全景图不会把卡片
 * 压成一条缝，超长截图也不会把瀑布流撑破一屏（多出来的部分裁掉）。
 */
@Composable
private fun rememberEntryThumbnail(
    entry: ClipboardEntry,
    enabled: Boolean,
    widthPx: Int,
): ClipboardEntryThumbnail {
    val context = LocalContext.current
    val imageEntry = remember(entry) { entry.takeIf { it.hasImageContent() } }
    var thumbnail by remember(imageEntry?.id) { mutableStateOf<ImageBitmap?>(null) }
    var ratio by remember(imageEntry?.id) { mutableStateOf(ClipboardThumbnailRatioDefault) }
    LaunchedEffect(imageEntry?.id, enabled, widthPx) {
        if (!enabled || imageEntry == null || widthPx <= 0) {
            thumbnail = null
            ratio = ClipboardThumbnailRatioDefault
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val ratio = clipboardImageRatio(appContext, imageEntry)
            val heightPx = (widthPx * ratio).toInt().coerceAtLeast(1)
            ratio to loadClipboardEntryThumbnail(appContext, imageEntry, widthPx, heightPx)
                ?.asImageBitmap()
        }
        ratio = loaded.first
        thumbnail = loaded.second
    }
    return ClipboardEntryThumbnail(bitmap = thumbnail, ratio = ratio)
}

/** 图片条目的真实高 / 宽比（读尺寸不解码像素），读不到时退回默认比例。 */
private fun clipboardImageRatio(context: Context, entry: ClipboardEntry): Float {
    val fileName = entry.resolvedImageFileNames().firstOrNull()
    val size = if (!fileName.isNullOrBlank()) {
        ClipboardImageStore.imageDimensions(context, fileName)
    } else {
        clipboardUriImageSize(context, entry.uri)
    }
    val dimensions = size ?: return ClipboardThumbnailRatioDefault
    val width = dimensions.first
    val height = dimensions.second
    if (width <= 0 || height <= 0) return ClipboardThumbnailRatioDefault
    return (height.toFloat() / width.toFloat())
        .coerceIn(ClipboardThumbnailRatioMin, ClipboardThumbnailRatioMax)
}

/** `content://` 图片的尺寸：`inJustDecodeBounds` 只读文件头，不分配整张位图。 */
private fun clipboardUriImageSize(context: Context, uriString: String?): Pair<Int, Int>? {
    if (uriString.isNullOrBlank() || !uriString.startsWith("content://", ignoreCase = true)) {
        return null
    }
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            bounds.outWidth to bounds.outHeight
        } else {
            null
        }
    }.getOrNull()
}

private fun loadClipboardEntryThumbnail(
    context: Context,
    entry: ClipboardEntry,
    targetWidthPx: Int,
    targetHeightPx: Int,
): Bitmap? = runCatching {
    val fileName = entry.resolvedImageFileNames().firstOrNull()
    if (!fileName.isNullOrBlank()) {
        return@runCatching ClipboardImageStore.loadThumbnailForCard(
            context = context,
            fileName = fileName,
            targetWidthPx = targetWidthPx,
            maxVisibleHeightPx = targetHeightPx,
        )
    }
    val uri = entry.uri
    if (!uri.isNullOrBlank() && uri.startsWith("content://", ignoreCase = true)) {
        return@runCatching ClipboardImageStore.loadUriThumbnailForCard(
            context = context,
            uriString = uri,
            targetWidthPx = targetWidthPx,
            maxVisibleHeightPx = targetHeightPx,
        )
    }
    null
}.getOrNull()

private fun copyClipboardEntry(context: Context, entry: ClipboardEntry) {
    ClipboardWriter.write(context, entry)
    Toast.makeText(context, context.getString(R.string.clipboard_card_copied), Toast.LENGTH_SHORT).show()
}

/**
 * 菜单「粘贴」：先写剪贴板，**收起我们自己的窗口**，再借浮窗那条无障碍粘贴链路把内容送进
 * 当前焦点输入框。
 *
 * 顺序是关键（旧实现少了第 2 步，所以稳定失败）：
 * 1. 写剪贴板用 [ClipboardWriter.write]（与「复制」同一份内容构造）；
 * 2. 先收窗口：菜单 / 独立浮窗 / 小组件面板本身都是我们自己的窗口，不收的话无障碍焦点
 *    一直在我们这扇窗里，`ClipboardPasteHelper.findFocusedEditableAcrossWindows` 只会拿到
 *    `NO_EDITABLE_FOCUS`。菜单是无障碍浮层、小组件面板是 `TYPE_ACCESSIBILITY_OVERLAY`，
 *    两者都会盖住目标 App 的焦点窗口；
 * 3. 窗口拆除（`removeView` / composition dispose）都要等主线程下一拍，所以延后
 *    [ClipboardPasteWindowSettleMs] 再粘。这里用 `Handler` 而不是 `rememberCoroutineScope`：
 *    窗口一收，卡片所在的 composition 就会被销毁，scope 里的 `delay` 会连协程一起取消；
 * 4. 粘贴入口是 `ClipboardPasteCoordinator.pasteEntry`：`fvStyle = false` 表示「只粘焦点框」，
 *    不弹多输入框的红框选择；`writeToClipboardFirst = false` 是因为上面已经写过一次；
 * 5. 粘成功就静默结束（**不重开窗口**）；无障碍服务没连上 / 没有可编辑焦点 / 插入失败
 *    才降级成「已复制」Toast：此时内容已经在系统剪贴板里，用户长按输入框仍能粘，
 *    不该报错打断。
 */
private fun pasteClipboardEntry(
    context: Context,
    entry: ClipboardEntry,
    promoteInHistory: Boolean = true,
) {
    // 「只粘贴」不把该条提到历史最前（那会把粘贴意图记成一次复制）；「复制并粘贴」才提升。
    if (promoteInHistory) {
        ClipboardWriter.write(context, entry)
    } else {
        ClipboardWriter.writeForPaste(context, entry)
    }
    pastePreparedEntry(context, entry)
}

/** 「复制并粘贴」：先按复制语义写剪贴板（提升到最前 + 「已复制」提示），再走粘贴。 */
private fun copyAndPasteClipboardEntry(context: Context, entry: ClipboardEntry) {
    copyClipboardEntry(context, entry)
    pastePreparedEntry(context, entry)
}

/**
 * 内容已经在系统剪贴板里时，只做「收窗口 → 延时 → 无障碍粘贴」。
 */
private fun pastePreparedEntry(context: Context, entry: ClipboardEntry) {
    // 菜单（点击层 + 菜单卡）先收；它是全屏无障碍浮层，不收则焦点一直压在我们这边。
    ClipboardItemMenuOverlayWindow.dismiss()
    // 卡片在独立组件浮窗里时，整扇浮窗也要收。
    if (ComponentFloatOverlayWindow.isShowing) {
        ComponentFloatOverlayWindow.dismiss()
    }
    // 卡片在小组件面板里时，面板本身（TYPE_ACCESSIBILITY_OVERLAY）同样得先收。
    if (WidgetPopupOverlayWindow.isShowing) {
        WidgetPopupOverlayWindow.dismiss()
    }
    Handler(Looper.getMainLooper()).postDelayed({
        val service = SlideIndexAccessibilityService.accessibilityInstance()
        if (service == null) {
            Toast.makeText(context, R.string.clipboard_card_copied, Toast.LENGTH_SHORT).show()
            return@postDelayed
        }
        ClipboardPasteCoordinator.pasteEntry(
            service = service,
            context = context,
            entry = entry,
            writeToClipboardFirst = false,
            fvStyle = false,
        ) { result ->
            // 只有真正失败（含拿不到结果）才降级提示；成功不重开任何窗口。
            if (result != PasteResult.Success) {
                Toast.makeText(context, R.string.clipboard_card_copied, Toast.LENGTH_SHORT).show()
            }
        }
    }, ClipboardPasteWindowSettleMs)
}

/**
 * 「发送这条剪贴板内容」的 IMPLICIT `ACTION_SEND`（图片 = `EXTRA_STREAM`，文本 = `EXTRA_TEXT`）。
 *
 * 系统分享与「分享到当前 App」共用这一份构造，避免两条路径的内容 / mime / 读权限不一致。
 */
private fun buildClipboardSendIntent(context: Context, entry: ClipboardEntry): Intent {
    val hasImage = entry.hasImageContent()
    return Intent(Intent.ACTION_SEND).apply {
        if (hasImage) {
            val fileUri = entry.resolvedImageFileNames().firstOrNull()
                ?.let { ClipboardImageStore.uriForFile(context, it) }
            if (fileUri != null) {
                type = context.contentResolver.getType(fileUri) ?: "image/*"
                putExtra(Intent.EXTRA_STREAM, fileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, entry.text)
            }
        } else {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, entry.text.ifBlank { entry.uri.orEmpty() })
        }
    }
}

internal fun shareClipboardEntry(context: Context, entry: ClipboardEntry): Boolean {
    val sendIntent = buildClipboardSendIntent(context, entry)
    val chooser = Intent.createChooser(sendIntent, context.getString(R.string.clipboard_card_action_share))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching { context.startActivity(chooser) }.isSuccess
}

/** 菜单里「分享到当前 App」最多展示的目标数。 */
private const val ClipboardMenuShareTargetLimit = 6

/**
 * 解析菜单里的「分享到当前 App」目标。
 *
 * - mime 跟条目走：文本 / 链接 = `text/plain`，图片 = `image` 通配（`image/` + 星号）；
 * - 用 `PackageManager.queryIntentActivities` 查 `ACTION_SEND`；每个 App 只保留一行
 *   （点击按包定向分享，同一 App 的多个分享 Activity 行为一样）；
 * - 前台包名来自无障碍侧维护的 `ClipboardForeground.resolvePackage`（实际接
 *   `AccessibilityForegroundResolver`）：拿得到就只留当前前台 App 的目标；拿不到就不过滤，
 *   列出全部可分享目标（无论哪条路径都限 [ClipboardMenuShareTargetLimit] 个）；
 * - 排除本 App 自己，避免菜单里出现「分享给自己」。
 *
 * 点击行直接 `ACTION_SEND + setPackage` 拉起目标，不弹 chooser。
 */
private fun resolveClipboardMenuShareTargets(
    context: Context,
    entry: ClipboardEntry,
): List<ClipboardItemMenuEntry.ShareTarget> {
    val pm = context.packageManager
    val sendIntent = runCatching { buildClipboardSendIntent(context, entry) }.getOrNull()
        ?: return emptyList()
    // 查询 mime 跟真正要发出去的内容一致：图片走 image 通配，文本 / 链接走 text/plain
    // （HTML 里只有图片地址、没有本地图片文件时，builder 会退回 text/plain）。
    val mime = if (sendIntent.type?.startsWith("image/") == true) "image/*" else "text/plain"
    val queryIntent = Intent(Intent.ACTION_SEND).apply { type = mime }
    val resolved = runCatching {
        pm.queryIntentActivities(queryIntent, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrDefault(emptyList())
    if (resolved.isEmpty()) return emptyList()
    val selfPackage = context.packageName
    // 拿不到前台包名（服务未连接 / 前台就是本 App）就不做过滤，展示全部可分享目标。
    val foreground = runCatching { ClipboardForeground.resolvePackage?.invoke(context) }.getOrNull()
        ?.takeIf { it.isNotBlank() && it != selfPackage }
    return resolved.asSequence()
        .mapNotNull { info ->
            val packageName = info.activityInfo?.packageName?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            packageName.takeIf { it != selfPackage }
        }
        .filter { foreground == null || it == foreground }
        .distinct()
        .take(ClipboardMenuShareTargetLimit)
        .map { packageName ->
            val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
            val label = appInfo
                ?.let { runCatching { pm.getApplicationLabel(it) }.getOrNull() }
                ?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: packageName
            val icon = runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
            ClipboardItemMenuEntry.ShareTarget(label = label, icon = icon) {
                runCatching {
                    context.startActivity(
                        Intent(sendIntent).apply {
                            setPackage(packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                    )
                }
            }
        }
        .toList()
}

// ── 卡身菜单：复制 / 系统分享 / 分享到当前 App / 浏览器打开 ──────────────────────

/**
 * 条目里能直接丢给浏览器打开的 http(s) 链接（没有就返回 null）。
 *
 * 正文里可能只是「看这个 https://…」这种夹带链接的文本，所以按正则从正文 / URI 里抽第一个；
 * 纯图片、验证码、本地文件条目都拿不到链接，「浏览器打开」这一项不出现。
 */
private fun ClipboardEntry.browserLink(): String? {
    val candidates = listOf(cardBodyText(), uri.orEmpty().trim())
    candidates.forEach { raw ->
        if (raw.isBlank()) return@forEach
        ClipboardHttpLinkRegex.find(raw)?.let { match ->
            val start = match.range.first
            val tail = raw.substring(start)
            val end = tail.indexOfFirst { it.isWhitespace() }
            val link = if (end < 0) tail else tail.substring(0, end)
            if (link.length > "https://".length) return link.trimEnd('.', ',', ';', ')', '）', '。')
        }
    }
    return null
}

/** 用系统浏览器打开链接；没有浏览器的设备上不静默失败。 */
private fun openClipboardLink(context: Context, link: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val opened = runCatching { context.startActivity(intent) }.isSuccess
    if (!opened) {
        Toast.makeText(context, R.string.clipboard_card_open_link_failed, Toast.LENGTH_SHORT).show()
    }
}

// ── 长按卡身：跨应用拖拽 ─────────────────────────────────────────────────────

/** 拖影上的文字：正文优先；图片 / 空正文退回类型名（「图片」「文件」…），避免拖影是一块空白。 */
private fun ClipboardEntry.dragLabel(context: Context): String {
    val body = cardBodyText()
    return body.ifBlank { context.getString(cardTypeLabelRes()) }
}

/**
 * 长按卡身发起一次跨应用拖拽。
 *
 * 链路：`ClipData`（图片 = 原图 FileProvider URI，多图逐条带上 / 文本 = 纯文本）→
 * [ClipboardDragClipHelper] 按当前前台宿主决定是否先把私有 URI 镜像到系统媒体库
 * （微信 / QQ / TIM 只认 MediaStore URI）→ `View.startDragAndDrop(..., DRAG_FLAG_GLOBAL)`。
 *
 * 拖影优先用 [snapshot]（长按瞬间从卡片自己的 graphics layer 合成的 1:1 位图，含圆角、
 * 缩略图、字号），拿不到时才退回 [ClipboardDragShadowBuilder] 的文字胶囊。
 *
 * 拖拽结束按「宿主是否接受」回收镜像：接受留一段读取余量，拒绝立即删。
 * 拖放被拒或起拖失败时尝试 [ClipboardDragShareFallback]（前台宿主优先，失败再系统分享面板）；
 * 分享也失败才调用 [onUnsupported] 提示，不静默。
 */
private fun startClipboardEntryDrag(
    view: View,
    entry: ClipboardEntry,
    label: String,
    snapshot: ClipboardDragSnapshot? = null,
    onUnsupported: () -> Unit,
) {
    val context = view.context
    val clipData = buildClipboardDragClip(context, entry)
    if (clipData == null) {
        onUnsupported()
        return
    }
    val hostPackage = runCatching { ClipboardForeground.resolvePackage?.invoke(context) }.getOrNull()
    val preparation = runCatching {
        ClipboardDragClipHelper.remapForHostIfNeeded(context, clipData, hostPackage)
    }.getOrNull()
    if (preparation == null) {
        shareClipboardEntryDragFallback(context, clipData, onUnsupported)
        return
    }
    val effectiveClip = preparation.clipData
    val hasUri = (0 until effectiveClip.itemCount)
        .any { effectiveClip.getItemAt(it).uri != null }
    val flags = if (hasUri) {
        View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
    } else {
        View.DRAG_FLAG_GLOBAL
    }
    // 拖拽结束的回收钩子：必须挂在真 View 上，拖放框架才会回调 ACTION_DRAG_ENDED。
    view.setOnDragListener { _, event ->
        if (event.action == DragEvent.ACTION_DRAG_ENDED) {
            view.setOnDragListener(null)
            ComponentFloatOverlayWindow.restoreAfterExternalDrag(view)
            runCatching {
                if (event.result) {
                    preparation.mirrorSession.releaseAfter(ClipboardDragMirrorGraceMs)
                } else {
                    preparation.mirrorSession.releaseNow()
                }
            }
            if (!event.result) {
                shareClipboardEntryDragFallback(context, clipData, onUnsupported)
            }
        }
        true
    }
    val started = runCatching {
        val shadow = snapshot
            ?.let { ClipboardCardDragShadowBuilder(view, it) }
            ?: ClipboardDragShadowBuilder(view, label)
        view.startDragAndDrop(effectiveClip, shadow, effectiveClip, flags)
    }.getOrDefault(false)
    if (started) {
        // 必须在起拖成功后再隐藏：提前 dismiss/removeViewImmediate 会 detach 源视图，
        // 安卓的 View.startDragAndDrop 对 detached view 直接返回 false。
        ComponentFloatOverlayWindow.hideForExternalDrag(view)
    } else {
        view.setOnDragListener(null)
        runCatching { preparation.mirrorSession.releaseNow() }
        shareClipboardEntryDragFallback(context, clipData, onUnsupported)
    }
}

/** 拖放被拒或起拖失败时的旧剪贴板浮窗兜底：优先让前台 App 接分享，不行再弹系统分享选择器。 */
private fun shareClipboardEntryDragFallback(
    context: Context,
    clipData: ClipData,
    onUnsupported: () -> Unit,
) {
    if (!ClipboardDragShareFallback.hasShareableContent(clipData) ||
        !ClipboardDragShareFallback.shareToForegroundHost(context, clipData)
    ) {
        onUnsupported()
    }
}

/**
 * 拖拽载荷：有原图就拖原图（多图全部带上），否则拖正文 / http 链接的纯文本。
 *
 * 图片只发**原图 URI**（`ClipboardImageStore.uriForFile`），不发缩略图；没有落盘文件、
 * 只有外部 `content://` 的条目直接把原 URI 交出去（配合 `DRAG_FLAG_GLOBAL_URI_READ`）。
 */
private fun buildClipboardDragClip(context: Context, entry: ClipboardEntry): ClipData? {
    val appContext = context.applicationContext
    val uris = ClipboardImageStore.localUrisForEntry(appContext, entry).ifEmpty {
        entry.uri?.trim()
            ?.takeIf { it.startsWith("content://", ignoreCase = true) }
            ?.let { listOf(Uri.parse(it)) }
            .orEmpty()
    }
    if (uris.isNotEmpty()) {
        val mime = runCatching { appContext.contentResolver.getType(uris.first()) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: "image/*"
        val label = entry.resolvedImageFileNames().firstOrNull() ?: "clipboard_image"
        val description = ClipDescription(label, arrayOf(mime, wildcardMimeFor(mime), "*/*"))
        val clip = ClipData(description, ClipData.Item(uris.first()))
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        return clip
    }
    val text = dragText(entry)
    return if (text.isBlank()) null else ClipData.newPlainText("clipboard", text)
}

private fun wildcardMimeFor(mime: String): String =
    if (mime.contains('/')) "${mime.substringBefore('/')}/*" else "*/*"

/** 可拖的文本：正文优先；正文为空时只接受 http(s) 链接（本地 URI 不是「文字」）。 */
private fun dragText(entry: ClipboardEntry): String {
    val body = entry.cardBodyText()
    if (body.isNotBlank()) return body
    val raw = entry.uri.orEmpty().trim()
    return if (raw.startsWith("http://", ignoreCase = true) ||
        raw.startsWith("https://", ignoreCase = true)
    ) {
        raw
    } else {
        ""
    }
}

/**
 * 长按卡身的 1:1 快照：位图是已经贴过不透明底 / 圆角 / 细边 / 阴影的拖影图，
 * [touchPoint] 是手指在卡内的落点（含位图的阴影留白偏移），保证「按哪儿抓哪儿」。
 */
internal class ClipboardDragSnapshot(
    val bitmap: Bitmap,
    val touchPoint: Offset,
)

/** 拖影位图 + 它的四周阴影留白（触摸点要加这个偏移，拖影才不会跳一下）。 */
private class ClipboardDragShadowBitmap(
    val bitmap: Bitmap,
    val insetPx: Int,
)

/**
 * 把 graphics layer 录出来的卡片快照贴到一张 **ARGB_8888** 软件位图上：
 * - 先铺不透明底色（[surfaceColor] 强制 alpha = 1），卡片区域不透明度恒为 255；
 * - 按 16dp 圆角裁切内容，外圈留出 2dp 阴影的位置；
 * - 最后描 1dp 细边，拖到桌面 / 其它应用上也有和卡片一致的轮廓。
 *
 * 源图可能是 HARDWARE / RGBA_F16 配置，软件 Canvas 不能直接画，先转成 ARGB_8888；
 * 转不出来时抛给调用方的 `runCatching`，由它退回文字拖影（宁可少一圈装饰，不能让拖拽崩）。
 */
private fun buildClipboardDragShadowBitmap(
    source: ImageBitmap,
    density: Float,
    surfaceColor: Color,
    borderColor: Color,
): ClipboardDragShadowBitmap {
    val sourceBitmap = source.asAndroidBitmap()
    val software = if (sourceBitmap.config == Bitmap.Config.ARGB_8888) {
        sourceBitmap
    } else {
        // 转不出来就抛给调用方的 runCatching：宁可退回文字拖影，也不要把 HARDWARE
        // 位图丢给系统拖影的软件 Canvas（那会在起拖时直接崩）。
        sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
            ?: error("drag snapshot is not ARGB_8888 and cannot be copied")
    }
    val width = software.width
    val height = software.height
    if (width <= 0 || height <= 0) {
        return ClipboardDragShadowBitmap(bitmap = software, insetPx = 0)
    }
    val cornerPx = ClipboardDragCornerDp * density
    val borderPx = (ClipboardDragBorderDp * density).coerceAtLeast(1f)
    val shadowPx = ClipboardDragShadowDp * density
    // 阴影层会画到形状外面，位图四周要留够余量（模糊半径 + 向下偏移），多留 1px 给抗锯齿。
    val insetPx = ceil(shadowPx * 2f).toInt().coerceAtLeast(1) + 1
    val out = Bitmap.createBitmap(
        width + insetPx * 2,
        height + insetPx * 2,
        Bitmap.Config.ARGB_8888,
    )
    out.eraseColor(0)
    val canvas = Canvas(out)
    val left = insetPx.toFloat()
    val top = insetPx.toFloat()
    val rect = RectF(left, top, left + width, top + height)

    // 1) 不透明底 + 2dp 阴影：阴影落在卡片外圈，卡片本体的 alpha 保持 255。
    val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = surfaceColor.copy(alpha = 1f).toArgb()
        alpha = 255
        setShadowLayer(shadowPx, 0f, shadowPx * 0.5f, 0x33000000)
    }
    canvas.drawRoundRect(rect, cornerPx, cornerPx, basePaint)
    basePaint.clearShadowLayer()

    // 2) 圆角裁切后贴卡片像素（Paint alpha 固定 255 = 明确的不透明合成）。
    val clip = Path().apply {
        addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW)
    }
    canvas.save()
    canvas.clipPath(clip)
    canvas.drawBitmap(
        software,
        left,
        top,
        Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 255 },
    )
    canvas.restore()

    // 3) 1dp 细边：压在圆角上，遮掉位图边缘的锯齿。
    canvas.drawRoundRect(
        rect,
        cornerPx,
        cornerPx,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderPx
            color = borderColor.toArgb()
        },
    )
    return ClipboardDragShadowBitmap(bitmap = out, insetPx = insetPx)
}

/**
 * 用卡片快照当拖影：位图已经带不透明底 / 16dp 圆角 / 1dp 细边 / 2dp 阴影，
 * 这里只把实际尺寸和触摸点交给系统，不再二次裁切（否则细边会被切掉一半）。
 */
private class ClipboardCardDragShadowBuilder(
    view: View,
    snapshot: ClipboardDragSnapshot,
) : View.DragShadowBuilder(view) {
    private val content = snapshot.bitmap
    private val shadowWidth = content.width.coerceAtLeast(1)
    private val shadowHeight = content.height.coerceAtLeast(1)
    private val touchX = snapshot.touchPoint.x.roundToInt().coerceIn(0, shadowWidth)
    private val touchY = snapshot.touchPoint.y.roundToInt().coerceIn(0, shadowHeight)

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(shadowWidth, shadowHeight)
        outShadowTouchPoint.set(touchX, touchY)
    }

    override fun onDrawShadow(canvas: Canvas) {
        canvas.drawBitmap(content, 0f, 0f, null)
    }
}

/**
 * 兜底拖影：一张小圆角卡片 + 最多 4 行文本（快照取不到时才用）。
 *
 * 不用 `DragShadowBuilder(view)` 直接截整棵 View：本卡的 View 可能是 400×620 的整块浮窗，
 * 拖影会撑满屏幕、手指位置也对不上。
 */
private class ClipboardDragShadowBuilder(
    view: View,
    label: String,
) : View.DragShadowBuilder(view) {
    private val density = view.resources.displayMetrics.density
    private val padPx = (density * 12f).toInt().coerceAtLeast(1)
    private val contentWidthPx = (density * 168f).toInt().coerceAtLeast(96)
    private val cornerPx = density * 14f
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A1C20.toInt()
        textSize = density * 13f
    }
    private val labelText = label.trim().ifBlank { " " }
    private val layout: StaticLayout = StaticLayout.Builder
        .obtain(labelText, 0, labelText.length, textPaint, contentWidthPx)
        .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .setLineSpacing(density * 2f, 1f)
        .setMaxLines(4)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    // 兜底拖影同样用不透明底色：半透明白拖到深色界面上会整块发灰。
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val shadowWidthPx = contentWidthPx + padPx * 2
    private val shadowHeightPx = layout.height + padPx * 2

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(shadowWidthPx, shadowHeightPx)
        outShadowTouchPoint.set(shadowWidthPx / 2, shadowHeightPx / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        canvas.drawRoundRect(
            0f,
            0f,
            shadowWidthPx.toFloat(),
            shadowHeightPx.toFloat(),
            cornerPx,
            cornerPx,
            cardPaint,
        )
        canvas.save()
        canvas.translate(padPx.toFloat(), padPx.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }
}

/**
 * 工具条文字类动作（翻译 / 分词 / 搜索）要处理的文本。
 *
 * 图片条目的 `text` 可能是整段 data URI，不能直接送出去；`content://` / `file://` 这类
 * 本地 URI 也不是可翻译的文字（图片分词会另走 OCR），所以正文为空时只接受 http(s) 链接。
 */
private fun ClipboardEntry.actionText(): String {
    val body = cardBodyText()
    if (body.isNotBlank()) return body
    val uri = uri.orEmpty().trim()
    return uri.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }.orEmpty()
}

/** 图片条目的预览级位图（最长边 384，见 `ClipboardImageStore` 的预览预算；只给 OCR 用）。 */
internal fun loadClipboardEntryBitmap(context: Context, entry: ClipboardEntry): Bitmap? =
    runCatching {
        ClipboardImageStore.loadEntryThumbnailsForPreview(context.applicationContext, entry).firstOrNull()
    }.getOrNull()

/**
 * 编辑 / 钉屏 / 保存要用的**原图**位图。
 *
 * 卡片上画的那张是 `loadEntryThumbnailsForPreview` 出来的 384px 预览，拿去编辑或钉屏一定糊。
 * 这里按 [ClipboardImageStore] 的**原图文件 / 原 URI** 直接解码：
 * 1. `imageFile(context, fileName)` —— 本应用落盘的原图，不采样整张解；
 * 2. 只有 `content://` / `file://` 的历史条目 —— 从原 URI 整张解；
 * 3. 只有内嵌 data URI 的老条目 —— 解内嵌字节。
 *
 * 整张解会 OOM 的超大图才退回 [ClipboardOriginalFallbackMaxSidePx] 的显示级采样
 * （`ClipboardImageStore.loadBitmap` / `loadUriBitmapScaled`），不会因为原图太大而什么都不做。
 */
internal fun loadClipboardEntryOriginalBitmap(context: Context, entry: ClipboardEntry): Bitmap? {
    val appContext = context.applicationContext
    val fileName = entry.resolvedImageFileNames().firstOrNull()
    if (!fileName.isNullOrBlank()) {
        val file = ClipboardImageStore.imageFile(appContext, fileName)
        if (file.exists()) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }
                .getOrNull()
                ?.let { return it }
        }
        ClipboardImageStore.loadBitmap(appContext, fileName)?.let { return it }
    }
    val uriString = entry.uri?.trim().orEmpty()
    if (uriString.startsWith("content://", ignoreCase = true) ||
        uriString.startsWith("file://", ignoreCase = true)
    ) {
        runCatching {
            appContext.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()?.let { return it }
        ClipboardImageStore.loadUriBitmapScaled(
            appContext,
            uriString,
            ClipboardOriginalFallbackMaxSidePx,
        )?.let { return it }
    }
    val dataUri = entry.htmlText
        ?.let { ClipboardHtmlParser.imageSources(it).firstOrNull() }
        ?.takeIf { it.startsWith("data:image", ignoreCase = true) }
        ?: return null
    val bytes = ClipboardHtmlParser.decodeDataUriImage(dataUri) ?: return null
    return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
}

/**
 * 保存到相册：`MediaStore.Images` 两段式写入（`IS_PENDING` 期间对相册不可见，写完再转正）。
 *
 * 与 [ClipboardPreviewOverlayWindow] 里已实现的保存逻辑同一口径；这里直接写解码后的位图，
 * 是因为剪贴板图片条目既可能是本地文件，也可能只有 `content://` URI，统一转 PNG 最稳。
 * 写的是**原图**（不是卡片那张 384px 预览），否则相册里拿到的是一张糊图。
 */
internal fun saveClipboardImageToGallery(context: Context, entry: ClipboardEntry): Boolean {
    val bitmap = loadClipboardEntryOriginalBitmap(context, entry) ?: return false
    val appContext = context.applicationContext
    val resolver = appContext.contentResolver
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "Clipboard_$timestamp.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, ClipboardGalleryRelativePath)
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return false
    return runCatching {
        resolver.openOutputStream(uri)?.use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                error("compress returned false")
            }
        } ?: error("openOutputStream returned null")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }.getOrElse {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}

/** [openClipboardSegmentPanel] 的三种出口；提示文案由调用方各自决定（卡片用 string 资源）。 */
internal enum class ClipboardSegmentOutcome {
    /** 分词面板已打开（图片条目的位图所有权已随 payload 交给面板）。 */
    OPENED,

    /** 文本为空，或图片打不开 / OCR 没认出字。 */
    NO_TEXT,

    /** 取词面板宿主不在（未注入 / 浮层权限缺失），面板没打开。 */
    PANEL_UNAVAILABLE,
}

/**
 * 「分词」动作的唯一实现：卡片卡身菜单与图片预览浮窗（`ClipboardPreviewOverlayWindow`）共用。
 *
 * 图片条目必须**先按原图取图再做 OCR**：图片条目的 `text` 往往只是文件名 / data URI，
 * 先看 text 会把它当正文送进分词面板（旧实现就是这么错的）；卡片上那张 384px 缩略图拿去
 * OCR 也会糊，所以走 [loadClipboardEntryOriginalBitmap]。
 *
 * 识别出的文字与原图一起交给 [openClipboardTextPanel]（`ownsImages = true`，面板 dismiss 时
 * 统一 recycle）；识别失败 / 面板没挂上时在这里回收位图，调用方只需按结果给提示。
 */
internal suspend fun openClipboardSegmentPanel(
    context: Context,
    entry: ClipboardEntry,
): ClipboardSegmentOutcome {
    if (!entry.hasImageContent()) {
        val text = entry.actionText()
        if (text.isBlank()) return ClipboardSegmentOutcome.NO_TEXT
        // 纯文本直接进取词面板的分词模式（复用现成的词块点选 / 复制）。
        return if (openClipboardTextPanel(context, text)) {
            ClipboardSegmentOutcome.OPENED
        } else {
            ClipboardSegmentOutcome.PANEL_UNAVAILABLE
        }
    }
    val bitmap = withContext(Dispatchers.IO) {
        loadClipboardEntryOriginalBitmap(context.applicationContext, entry)
    }
    val recognized = bitmap?.let { image ->
        withContext(Dispatchers.IO) {
            runCatching { MlKitTextRecognizer.recognize(image) }.getOrNull()
        }
    }
    if (recognized.isNullOrBlank()) {
        // 识别不出文字 / 图打不开：不弹空面板，回收位图后交给调用方提示。
        bitmap?.recycle()
        return ClipboardSegmentOutcome.NO_TEXT
    }
    return if (openClipboardTextPanel(context, recognized, image = bitmap)) {
        ClipboardSegmentOutcome.OPENED
    } else {
        bitmap.recycle()
        ClipboardSegmentOutcome.PANEL_UNAVAILABLE
    }
}

/**
 * 把一段文字（可带一张图）送进取词结果面板（分词模式）。
 *
 * 与拖拽流转栏的「分词 / 翻译」共用同一条入口：面板宿主由 `PickResultHostAccess` 提供，
 * 面板不在（宿主未注入）时返回 false，由调用方决定回退或提示。
 *
 * [image] 非空时按「图片 + 识别文字」的 MIXED payload 打开：图片区展示这张原图，文字区展示
 * 传入的 OCR 文字（`ocrText` / `activeSource = OCR`）。位图所有权随 payload 交给面板
 * （`ownsImages = true`），面板 dismiss 时统一 recycle；挂面板失败时由调用方回收。
 */
internal fun openClipboardTextPanel(
    context: Context,
    text: String,
    image: Bitmap? = null,
): Boolean {
    val host = PickResultHostAccess.host ?: return false
    if (text.isBlank()) return false
    val hostContext = overlayHostContext() ?: context
    val metrics = hostContext.resources.displayMetrics
    val images = image?.let { listOf(it) }.orEmpty()
    val hasImage = images.isNotEmpty()
    return runCatching {
        host.show(
            hostContext,
            metrics.widthPixels / 2f,
            metrics.heightPixels / 2f,
            FloatBallPickResult(
                // 纯文本仍按 A11Y 正文打开；图片分词把正文放进 OCR 槽，来源芯片也落在 OCR。
                a11yText = if (hasImage) null else text,
                ocrText = if (hasImage) text else null,
                screenshot = images.firstOrNull(),
                screenRect = null,
                activeSource = if (hasImage) PickResultTextSource.OCR else PickResultTextSource.A11Y,
                ocrAvailable = hasImage,
                a11ySourceEnabled = !hasImage,
                contentOrigin = if (hasImage) {
                    PickResultContentOrigin.STASH_CLIPBOARD
                } else {
                    PickResultContentOrigin.SCREEN_PICK
                },
                contentKind = if (hasImage) PickContentKind.MIXED else PickContentKind.TEXT_ONLY,
                images = images,
                initialImageIndex = 0,
                ownsImages = hasImage,
            ),
            PickResultTextMode.WORD_TAP,
        )
        true
    }.getOrDefault(false)
}

/**
 * 站内搜索：先把文字交给搜索面板的查询桥，再唤起搜索浮窗；浮窗起不来时退回系统
 * `ACTION_WEB_SEARCH`（`FloatBallTextPick.searchText`），保证点下去一定有事发生。
 */
private fun searchClipboardText(context: Context, text: String) {
    val hostContext = overlayHostContext() ?: context
    val opened = runCatching {
        SearchPanelQueryBridge.rememberQuery(hostContext.applicationContext, text)
        SearchPanelOverlayWindow.show(hostContext)
    }.getOrDefault(false)
    if (!opened) {
        FloatBallTextPick.searchText(context, text)
    }
}

/** 「即时翻译」以外的回退路径要一个目标语言：跟随应用语言即可（与翻译协调器的兜底一致）。 */
private fun followAppTranslateTarget(): String =
    TranslateTargetResolver.resolve(TranslateTargetLanguages.FOLLOW_APP, null)

/** 当前分类下已加载且符合筛选条件的记录，供勾选、计数和批量操作共用。 */
internal class ClipboardPageSelection(
    private val pageIds: Set<String>,
    checkedIds: Set<String>,
) {
    val selectedIds = checkedIds.intersect(pageIds)
    val allSelected = pageIds.isNotEmpty() && selectedIds.size == pageIds.size

    fun toggle(id: String): Set<String> =
        if (id in selectedIds) selectedIds - id else selectedIds + id

    fun toggleAll(): Set<String> = if (allSelected) emptySet() else pageIds
}

internal suspend fun deleteClipboardSelection(ids: Set<String>, delete: suspend (String) -> Unit): Int {
    var deleted = 0
    for (id in ids) {
        try {
            delete(id)
            deleted++
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 单条失败后继续处理其余记录，调用方按成功数提示失败。
        }
    }
    return deleted
}
