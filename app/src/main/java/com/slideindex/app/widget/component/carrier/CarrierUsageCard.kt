package com.slideindex.app.widget.component.carrier

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.RegisterWidgetScrollProbe
import com.slideindex.app.widget.component.WidgetScrollProbe
import com.slideindex.app.widget.component.componentFloatCardShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

const val CARRIER_USAGE_COMPONENT_TYPE = BuiltinComponentCatalog.TYPE_CARRIER_USAGE
private const val POLL_INTERVAL_MS = 600_000L

private enum class GaugePaletteKind { DATA, BALANCE, VOICE, EXTRA }

private data class ThirdGaugeSpec(
    val title: String,
    val value: String,
    val unit: String,
    val ratio: Float?,
    val note: String,
    val palette: GaugePaletteKind,
    val isPlan: Boolean = false,
)

private data class DetailRowSpec(
    val label: String,
    val prefix: String,
    val number: String,
    val unit: String,
    val caption: String?,
    val ratio: Float?,
    val statusText: String?,
    val statusAccent: Boolean,
    val palette: GaugePaletteKind,
)

private data class ProfileCellSpec(
    val label: String,
    val value: String,
)

/**
 * 「话费流量」三网统一微件卡片（对齐一墨 2.0.11_7 设计，保留按 `accountId` 缓存优势）：
 * - 按 `278×139` 基准等比缩放（`scale ∈ [0.55, 2.5]`）。
 * - 顶栏：运营商色强调条 / 多账号滚动 Tabs + 当前子页名 `· HH:mm` + 旋转刷新按钮。
 * - 横向账号 Pager × 纵向动态 2/3 页 Pager（无档案数据时 2 页，有档案数据时 3 页）：
 *   - 0 · 总览：三个 240° 开口渐变弧（起点 150°），缺口百分比/状态标签，动态第三仪表（语音→定向→短信→套餐→空）
 *   - 1 · 明细：纵向最多 4 行（通用/定向/语音/短信 + 叠加包补位），前缀/单位拆字，右侧 `%`/`免流`，`<=2` 行大行模式
 *   - 2 · 档案：套餐全宽居中大标题 + 2 列网格（最多 6 项）
 */
@Composable
fun CarrierUsageCard(
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
    topExtraPadding: Dp = 0.dp,
    bottomExtraPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val credVersion by CarrierCredentialStore.versionFlow.collectAsState()
    val prefHidePhone by CarrierPrefs.hidePhoneFlow.collectAsState()
    val hidePhone = prefHidePhone ?: remember(context) { CarrierPrefs.hidePhone(context) }

    var accounts by remember(credVersion) {
        mutableStateOf(
            if (isPreview) listOf(previewAccountMobile(), previewAccountTelecom())
            else CarrierCredentialStore.loadAccounts(context),
        )
    }
    var accountIndex by remember { mutableIntStateOf(0) }
    val snapshotsById = remember { mutableStateMapOf<String, CarrierUsageSnapshot>() }
    val pageByAccountId = remember { mutableStateMapOf<String, Int>() }
    var loading by remember { mutableStateOf(false) }
    var needReauthById by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var statusTip by remember { mutableStateOf<String?>(null) }

    if (isPreview && snapshotsById.isEmpty()) {
        snapshotsById["preview_mobile"] = previewCarrierSnapshotMobile()
        snapshotsById["preview_telecom"] = previewCarrierSnapshotTelecom()
    }

    val safeIndex = if (accounts.isEmpty()) 0 else accountIndex.coerceIn(0, accounts.lastIndex)
    val currentAccount = accounts.getOrNull(safeIndex)
    val currentSnap = currentAccount?.let { snapshotsById[it.id] }
    val currentNeedReauth = currentAccount?.let { needReauthById[it.id] == true } == true

    fun refreshNow(account: CarrierAccount?, manual: Boolean = false) {
        if (isPreview || account == null) return
        scope.launch {
            loading = true
            when (val res = CarrierCacheRepository.refresh(context, account, bypassThrottle = manual)) {
                is CarrierRefreshResult.Success -> {
                    snapshotsById[account.id] = res.snapshot
                    needReauthById = needReauthById - account.id
                    statusTip = null
                }
                is CarrierRefreshResult.CachedFallback -> {
                    snapshotsById[account.id] = res.snapshot
                    // 自动刷新命中本地 10s 节流时静默展示缓存，只在手动刷新或真实报错时提示。
                    statusTip = if (!manual && res.error == CarrierError.SERVER_BUSY) null else res.message
                }
                is CarrierRefreshResult.AuthExpired -> {
                    needReauthById = needReauthById + (account.id to true)
                    statusTip = res.message
                }
                is CarrierRefreshResult.Failure -> {
                    statusTip = res.message
                }
            }
            loading = false
        }
    }

    if (!isPreview) {
        LifecycleResumeEffect(credVersion) {
            val latest = CarrierCredentialStore.loadAccounts(context)
            accounts = latest
            latest.forEach { acc ->
                if (snapshotsById[acc.id] == null) {
                    CarrierCacheRepository.readCache(context, acc.id)?.let {
                        snapshotsById[acc.id] = it
                    }
                }
            }
            val justAdded = CarrierCredentialStore.lastAddedAccountId
            if (justAdded != null) {
                val idx = latest.indexOfFirst { it.id == justAdded }
                if (idx >= 0) accountIndex = idx
                CarrierCredentialStore.lastAddedAccountId = null
            }
            onPauseOrDispose { }
        }
        LaunchedEffect(currentAccount?.id, credVersion) {
            val acc = currentAccount ?: return@LaunchedEffect
            CarrierCacheRepository.readCache(context, acc.id)?.let {
                snapshotsById[acc.id] = it
            }
            while (true) {
                refreshNow(acc, manual = false)
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    val isDark = isSystemInDarkTheme()
    val tokens = remember(isDark) {
        if (isDark) {
            CarrierTokens(
                isDark = true,
                container = Color(0xFF1A1E24).copy(alpha = 0.88f),
                border = Color.White.copy(alpha = 0.14f),
                onSurface = Color(0xFFF3F5F9),
                onSurfaceVariant = Color(0xFF9AA3B2),
                track = Color.White.copy(alpha = 0.12f),
                hairline = Color.White.copy(alpha = 0.14f),
                primary = Color(0xFF60A5FA),
                error = Color(0xFFFF6B6B),
            )
        } else {
            CarrierTokens(
                isDark = false,
                container = Color(0xFFF8FAFC).copy(alpha = 0.94f),
                border = Color.Black.copy(alpha = 0.08f),
                onSurface = Color(0xFF181C24),
                onSurfaceVariant = Color(0xFF647080),
                track = Color.Black.copy(alpha = 0.09f),
                hairline = Color.Black.copy(alpha = 0.11f),
                primary = Color(0xFF2563EB),
                error = Color(0xFFE5484D),
            )
        }
    }

    val hPagerState = rememberPagerState(
        initialPage = safeIndex,
        pageCount = { accounts.size.coerceAtLeast(1) },
    )
    val hPagerPosition = (hPagerState.currentPage + hPagerState.currentPageOffsetFraction)
        .coerceIn(0f, (accounts.size - 1).coerceAtLeast(0).toFloat())
    val motionClockSeconds = rememberCarrierMotionClock(active = !isPreview)

    LaunchedEffect(safeIndex, accounts.size) {
        if (accounts.isNotEmpty() && hPagerState.currentPage != safeIndex) {
            hPagerState.animateScrollToPage(
                safeIndex.coerceIn(0, accounts.lastIndex),
                animationSpec = tween(240),
            )
        }
    }
    LaunchedEffect(hPagerState.settledPage, accounts.size) {
        if (accounts.isNotEmpty() && hPagerState.settledPage != accountIndex) {
            accountIndex = hPagerState.settledPage.coerceIn(0, accounts.lastIndex)
        }
    }

    var cardBounds by remember { mutableStateOf<Rect?>(null) }
    val activeSubPage = currentAccount?.let { pageByAccountId[it.id] ?: 0 } ?: 0
    val activePageCount = remember(currentSnap, resources) {
        val profile = buildProfileData(resources, currentSnap)
        if (profile.first != null || profile.second.isNotEmpty()) 3 else 2
    }

    if (!isPreview && currentAccount != null) {
        RegisterWidgetScrollProbe(activeSubPage, activePageCount, accounts.size, hPagerState.currentPage) {
            object : WidgetScrollProbe {
                override fun canScroll(x: Float, y: Float, axis: Int, delta: Float): Boolean {
                    val bounds = cardBounds
                    if (bounds != null && !bounds.contains(Offset(x, y))) return false
                    return if (axis != 0) {
                        if (accounts.size <= 1) false
                        else if (delta < 0f) hPagerState.canScrollForward
                        else hPagerState.canScrollBackward
                    } else {
                        when {
                            delta < 0f -> activeSubPage < activePageCount - 1
                            delta > 0f -> activeSubPage > 0
                            else -> false
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                cardBounds = Rect(0f, 0f, coords.size.width.toFloat(), coords.size.height.toFloat())
            },
    ) {
        // 上下避让属于内容区：放在卡片背景之外会让背景缩进，
        // 组件浮窗底部就会露出一条外壳底色（与卡片圆角叠成第二层边）。
        val contentHeight = (maxHeight - topExtraPadding - bottomExtraPadding).coerceAtLeast(0.dp)
        val w = if (maxWidth.value > 0f) maxWidth.value else 278f
        val h = if (contentHeight.value > 0f) contentHeight.value else 139f
        val scale = min(w / 278f, h / 139f).coerceIn(0.55f, 2.5f)
        val shape = componentFloatCardShape((16f * scale).dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(tokens.container)
                .border(1.dp, tokens.border, shape)
                .padding(top = topExtraPadding, bottom = bottomExtraPadding),
        ) {
            if (!isPreview && accounts.isEmpty()) {
                CarrierEmptyState(
                    tokens = tokens,
                    scale = scale,
                    onLoginClick = { CarrierLoginActivity.launch(context, CarrierType.TELECOM) },
                )
            } else {
                val activePageName = when (activeSubPage.coerceIn(0, 2)) {
                    0 -> stringResource(R.string.carrier_tab_overview)
                    1 -> stringResource(R.string.carrier_tab_details)
                    else -> stringResource(R.string.carrier_tab_profile)
                }
                val tabLabels = remember(accounts, resources) { buildTopBarTabLabels(resources, accounts) }

                Column(modifier = Modifier.fillMaxSize()) {
                    CarrierMinimalTopBar(
                        accounts = accounts,
                        tabLabels = tabLabels,
                        selectedIndex = safeIndex,
                        pagerPosition = hPagerPosition,
                        hidePhone = hidePhone,
                        pageName = activePageName,
                        updatedAtMs = currentSnap?.updatedAtMs ?: 0L,
                        loading = loading,
                        tokens = tokens,
                        scale = scale,
                        onSelectAccount = { idx ->
                            if (idx in accounts.indices) {
                                accountIndex = idx
                                scope.launch {
                                    hPagerState.animateScrollToPage(idx, animationSpec = tween(240))
                                }
                            }
                        },
                        onRefreshClick = {
                            if (currentNeedReauth && currentAccount != null) {
                                CarrierLoginActivity.launch(context, currentAccount.type)
                            } else {
                                refreshNow(currentAccount, manual = true)
                            }
                        },
                    )

                    HorizontalPager(
                        state = hPagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) { accIdx ->
                        val acc = accounts.getOrNull(accIdx) ?: return@HorizontalPager
                        val snap = snapshotsById[acc.id]
                        val reauth = needReauthById[acc.id] == true
                        val hasAlert = reauth || (snap != null && statusTip != null)
                        val profileData = remember(snap, resources) { buildProfileData(resources, snap) }
                        val pageCount = if (profileData.first != null || profileData.second.isNotEmpty()) 3 else 2
                        val vPagerState = rememberPagerState(
                            initialPage = (pageByAccountId[acc.id] ?: 0).coerceIn(0, pageCount - 1),
                            pageCount = { pageCount },
                        )

                        LaunchedEffect(vPagerState.currentPage) {
                            pageByAccountId[acc.id] = vPagerState.currentPage
                        }

                        val vPagerPosition = (vPagerState.currentPage + vPagerState.currentPageOffsetFraction)
                            .coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())
                        val overviewEntry = remember { Animatable(if (isPreview) 1f else 0f) }
                        val detailEntry = remember { Animatable(if (isPreview) 1f else 0f) }
                        val profileEntry = remember { Animatable(if (isPreview) 1f else 0f) }
                        LaunchedEffect(vPagerState.settledPage, isPreview) {
                            if (isPreview) {
                                overviewEntry.snapTo(1f)
                                detailEntry.snapTo(1f)
                                profileEntry.snapTo(1f)
                            } else {
                                val settled = vPagerState.settledPage
                                if (settled != 0) overviewEntry.snapTo(0f)
                                if (settled != 1) detailEntry.snapTo(0f)
                                if (settled != 2) profileEntry.snapTo(0f)
                                when (settled) {
                                    0 -> overviewEntry.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                                    )
                                    1 -> detailEntry.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                                    )
                                    else -> profileEntry.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                VerticalPageIndicator(
                                    pageCount = pageCount,
                                    pagerPosition = vPagerPosition,
                                    tokens = tokens,
                                    scale = scale,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = (5f * scale).dp),
                                )
                                VerticalPager(
                                    state = vPagerState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            start = (14f * scale).dp,
                                            end = (11f * scale).dp,
                                            bottom = (if (hasAlert) 2f else 7.5f).dp * scale,
                                        ),
                                ) { page ->
                                    when (page) {
                                        0 -> GaugeOverviewPage(
                                            snapshot = snap,
                                            compactForAlert = hasAlert,
                                            entryFraction = overviewEntry.value,
                                            clockSeconds = motionClockSeconds,
                                            tokens = tokens,
                                            scale = scale,
                                        )
                                        1 -> DetailListPage(
                                            snapshot = snap,
                                            entryFraction = detailEntry.value,
                                            clockSeconds = motionClockSeconds,
                                            tokens = tokens,
                                            scale = scale,
                                        )
                                        else -> ProfilePage(
                                            planTitle = profileData.first,
                                            cells = profileData.second,
                                            entryFraction = profileEntry.value,
                                            tokens = tokens,
                                            scale = scale,
                                        )
                                    }
                                }
                            }

                            if (reauth) {
                                CarrierAlertBar(
                                    text = stringResource(R.string.carrier_reauth_relogin),
                                    isError = true,
                                    tokens = tokens,
                                    scale = scale,
                                    onClick = { CarrierLoginActivity.launch(context, acc.type) },
                                )
                            } else if (snap != null && !statusTip.isNullOrBlank()) {
                                CarrierAlertBar(
                                    text = statusTip.orEmpty(),
                                    isError = false,
                                    tokens = tokens,
                                    scale = scale,
                                    onClick = { refreshNow(acc, manual = true) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarrierMinimalTopBar(
    accounts: List<CarrierAccount>,
    tabLabels: List<String>,
    selectedIndex: Int,
    pagerPosition: Float,
    hidePhone: Boolean,
    pageName: String,
    updatedAtMs: Long,
    loading: Boolean,
    tokens: CarrierTokens,
    scale: Float,
    onSelectAccount: (Int) -> Unit,
    onRefreshClick: () -> Unit,
) {
    val resources = LocalResources.current
    val timeText = remember(updatedAtMs) {
        if (updatedAtMs > 0L) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(updatedAtMs))
        else "--:--"
    }
    val spinTransition = rememberInfiniteTransition(label = "carrierRefreshSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "carrierRefreshAngle",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = (14f * scale).dp,
                top = (6.5f * scale).dp,
                end = (11f * scale).dp,
                bottom = (1.5f * scale).dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (accounts.size <= 1) {
            val acc = accounts.firstOrNull()
            val accent = carrierAccent(acc?.type ?: CarrierType.MOBILE, tokens.isDark)
            val fallbackLabel = acc?.type?.let { resources.getString(it.shortNameRes()) }
                ?: resources.getString(R.string.carrier_preview_card_label)
            val label = acc?.label?.ifBlank { fallbackLabel } ?: fallbackLabel
            val phone = acc?.phone.orEmpty().let { if (hidePhone) maskPhoneNumber(it) else it }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((5f * scale).dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .width((2.6f * scale).dp)
                        .height((9.5f * scale).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent),
                )
                Text(
                    text = label,
                    fontSize = (10.2f * scale).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.onSurface,
                    maxLines = 1,
                )
                if (phone.isNotBlank()) {
                    Text(
                        text = phone,
                        fontSize = (9.2f * scale).sp,
                        color = tokens.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            val tabCenters = remember(accounts.size) { mutableStateMapOf<Int, Float>() }
            var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
            ) {
                Column {
                    Row(
                        modifier = Modifier.onGloballyPositioned { rowCoords = it },
                        horizontalArrangement = Arrangement.spacedBy((8f * scale).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        accounts.forEachIndexed { idx, acc ->
                            val selected = idx == selectedIndex
                            val accent = carrierAccent(acc.type, tokens.isDark)
                            val blendDist = abs(idx - pagerPosition).coerceIn(0f, 1f)
                            val textColor = lerp(accent, tokens.onSurfaceVariant, blendDist)
                            Box(
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        val parent = rowCoords
                                        if (parent != null && parent.isAttached && coords.isAttached) {
                                            val left = parent.localPositionOf(coords, Offset.Zero).x
                                            tabCenters[idx] = left + coords.size.width / 2f
                                        }
                                    }
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onSelectAccount(idx) }
                                    .padding(vertical = 1.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tabLabels.getOrElse(idx) { acc.label },
                                    fontSize = (9.8f * scale).sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = textColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    // 跟随 HorizontalPager 连续滑动并插值运营商色的底部指示条
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((3f * scale).dp),
                    ) {
                        val lowerIdx = floor(pagerPosition).toInt().coerceIn(0, accounts.lastIndex)
                        val upperIdx = ceil(pagerPosition).toInt().coerceIn(0, accounts.lastIndex)
                        val frac = (pagerPosition - lowerIdx).coerceIn(0f, 1f)
                        val cxLower = tabCenters[lowerIdx]
                        val cxUpper = tabCenters[upperIdx]
                        if (cxLower != null && cxUpper != null) {
                            val cx = cxLower + (cxUpper - cxLower) * frac
                            val baseColor = lerp(
                                carrierAccent(accounts[lowerIdx].type, tokens.isDark),
                                carrierAccent(accounts[upperIdx].type, tokens.isDark),
                                frac,
                            )
                            val stretch = abs(frac - 0.5f).let { 1f - it * 2f }
                            val pillW = ((10f + 8f * stretch) * scale).dp.toPx()
                            val pillH = (2f * scale).dp.toPx()
                            drawRoundRect(
                                color = baseColor,
                                topLeft = Offset(cx - pillW / 2f, (size.height - pillH) / 2f),
                                size = Size(pillW, pillH),
                                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                            )
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((4f * scale).dp),
        ) {
            Crossfade(
                targetState = pageName,
                animationSpec = tween(150),
                label = "carrierTopBarPageName",
            ) { name ->
                Text(
                    text = name,
                    fontSize = (9.8f * scale).sp,
                    color = tokens.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                text = "· $timeText",
                fontSize = (9.6f * scale).sp,
                color = tokens.onSurfaceVariant,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .size((18f * scale).dp)
                    .clip(CircleShape)
                    .clickable(enabled = !loading, onClick = onRefreshClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.carrier_refresh),
                    tint = tokens.onSurface.copy(alpha = if (loading) 0.45f else 0.8f),
                    modifier = Modifier
                        .size((11.5f * scale).dp)
                        .graphicsLayer {
                            rotationZ = if (loading) spinAngle else 0f
                        },
                )
            }
        }
    }
}

@Composable
private fun VerticalPageIndicator(
    pageCount: Int,
    pagerPosition: Float,
    tokens: CarrierTokens,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val dotW = (3f * scale).dp
    val dotH = (4f * scale).dp
    val activeH = (10f * scale).dp
    val gap = (4f * scale).dp
    val totalH = activeH + (dotH + gap) * (pageCount - 1).coerceAtLeast(0)
    val pos = pagerPosition.coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())

    Canvas(
        modifier = modifier
            .width(dotW)
            .height(totalH),
    ) {
        val w = size.width
        val dotHPx = dotH.toPx()
        val activeHPx = activeH.toPx()
        val gapPx = gap.toPx()
        val stepPx = dotHPx + gapPx
        val r = CornerRadius(w / 2f, w / 2f)

        // 底点（固定槽位，浅色）
        val centerOffset = (activeHPx - dotHPx) / 2f
        val inactiveColor = tokens.onSurface.copy(alpha = 0.14f)
        for (i in 0 until pageCount) {
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(0f, centerOffset + i * stepPx),
                size = Size(w, dotHPx),
                cornerRadius = r,
            )
        }

        // 单条跟手上下平移 + 中途轻微拉伸的胶囊滑块
        val frac = pos - floor(pos)
        val stretch = 1f - abs(frac - 0.5f) * 2f
        val pillH = activeHPx + stepPx * 0.45f * stretch
        val centerY = activeHPx / 2f + pos * stepPx
        val topY = (centerY - pillH / 2f).coerceIn(0f, (size.height - pillH).coerceAtLeast(0f))
        drawRoundRect(
            color = tokens.onSurface.copy(alpha = 0.48f),
            topLeft = Offset(0f, topY),
            size = Size(w, pillH),
            cornerRadius = r,
        )
    }
}

@Composable
private fun rememberCarrierMotionClock(active: Boolean): Float {
    var clockSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs == 0L) {
                    lastNs = nowNs
                } else {
                    val deltaMs = (nowNs - lastNs) / 1_000_000L
                    if (deltaMs >= 33L) {
                        val dt = (deltaMs / 1000f).coerceIn(0f, 0.1f)
                        clockSeconds = (clockSeconds + dt) % 3600f
                        lastNs = nowNs
                    }
                }
            }
        }
    }
    return clockSeconds
}

private fun carrierRingProgress(entryFraction: Float, index: Int): Float {
    val start = index * 0.14f
    return ((entryFraction - start) / (1f - start)).coerceIn(0f, 1f)
}

private fun carrierStaggerFraction(entryFraction: Float, index: Int, count: Int): Float {
    if (count <= 1) return entryFraction.coerceIn(0f, 1f)
    val staggerSpan = 0.30f
    val start = (index.toFloat() / (count - 1).coerceAtLeast(1)) * staggerSpan
    return ((entryFraction - start) / (1f - staggerSpan)).coerceIn(0f, 1f)
}

@Composable
private fun GaugeOverviewPage(
    snapshot: CarrierUsageSnapshot?,
    compactForAlert: Boolean,
    entryFraction: Float,
    clockSeconds: Float,
    tokens: CarrierTokens,
    scale: Float,
) {
    val resources = LocalResources.current
    val diameter = (if (compactForAlert) 63f else 77f).dp * scale
    val dividerHeight = (if (compactForAlert) 8f else 10f).dp * scale

    // 仪表 0：数据流量
    val flowRemain = snapshot?.effectiveFlowRemainGb()
    val flowOver = flowRemain != null && flowRemain < 0.0
    val flowPct = snapshot?.let {
        if (it.flowTotalGb != null && it.flowTotalGb > 0.0 && flowRemain != null) {
            ((flowRemain / it.flowTotalGb) * 100.0).roundToInt().coerceIn(0, 100)
        } else null
    }
    val dataGapLabel = when {
        flowOver -> resources.getString(R.string.carrier_over_quota)
        flowPct != null -> resources.getString(R.string.carrier_data_percent_label, flowPct)
        else -> resources.getString(R.string.carrier_metric_flow)
    }
    val dataNote = when {
        snapshot == null -> resources.getString(R.string.carrier_no_usage_data)
        flowOver -> resources.getString(R.string.carrier_over_quota)
        snapshot.flowUsedGb != null -> resources.getString(R.string.carrier_used_gb_g, formatGbValue(snapshot.flowUsedGb))
        snapshot.flowTotalGb != null -> resources.getString(R.string.carrier_total_gb_g, formatGbValue(snapshot.flowTotalGb))
        else -> resources.getString(R.string.carrier_no_usage_data)
    }

    // 仪表 1：话费余额
    val bal = snapshot?.balanceYuan
    val monthFee = snapshot?.monthFeeYuan
    val balOver = bal != null && bal < 0.0
    val balRatio = when {
        snapshot == null -> null
        balOver -> 0f
        monthFee != null && bal != null -> {
            val denom = monthFee + bal
            if (denom > 0.0) (monthFee / denom).toFloat().coerceIn(0f, 1f) else 0f
        }
        bal != null -> 1f
        else -> null
    }
    val balValue = when {
        bal == null -> "--"
        kotlin.math.abs(bal) >= 1000.0 -> "%.0f".format(Locale.US, bal)
        else -> "%.2f".format(Locale.US, bal)
    }
    val balGapLabel = if (balOver) {
        resources.getString(R.string.carrier_balance_overdue)
    } else {
        resources.getString(R.string.carrier_metric_fee)
    }
    val balNote = if (monthFee != null) {
        resources.getString(R.string.carrier_this_month_amount, "%.2f".format(Locale.US, monthFee))
    } else {
        resources.getString(R.string.carrier_this_month_empty)
    }

    // 仪表 2：动态第三仪表（语音 → 定向 → 短信 → 套餐 → 空）
    val third = remember(snapshot, resources) { buildThirdGaugeSpec(resources, snapshot) }
    val thirdGapLabel = if (third.ratio != null && !third.isPlan) {
        "${third.title} ${(third.ratio * 100f).roundToInt().coerceIn(0, 100)}%"
    } else {
        third.title
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        GaugeItem(
            value = flowRemain?.let { formatGbValue(it) } ?: "--",
            unit = "GB",
            gapLabel = dataGapLabel,
            shortNote = dataNote,
            ratio = if (flowOver) 0f else flowPct?.div(100f),
            entryFraction = carrierRingProgress(entryFraction, 0),
            clockSeconds = clockSeconds,
            paletteKind = GaugePaletteKind.DATA,
            alert = flowOver,
            diameter = diameter,
            tokens = tokens,
            scale = scale,
            modifier = Modifier.weight(1f),
        )
        GaugeColumnDivider(height = dividerHeight, color = tokens.hairline, scale = scale)
        GaugeItem(
            value = balValue,
            unit = resources.getString(R.string.carrier_currency_unit),
            gapLabel = balGapLabel,
            shortNote = balNote,
            ratio = balRatio,
            entryFraction = carrierRingProgress(entryFraction, 1),
            clockSeconds = clockSeconds,
            paletteKind = GaugePaletteKind.BALANCE,
            alert = balOver,
            diameter = diameter,
            tokens = tokens,
            scale = scale,
            modifier = Modifier.weight(1f),
        )
        GaugeColumnDivider(height = dividerHeight, color = tokens.hairline, scale = scale)
        GaugeItem(
            value = third.value,
            unit = third.unit,
            gapLabel = thirdGapLabel,
            shortNote = third.note,
            ratio = third.ratio,
            entryFraction = carrierRingProgress(entryFraction, 2),
            clockSeconds = clockSeconds,
            paletteKind = third.palette,
            alert = false,
            diameter = diameter,
            tokens = tokens,
            scale = scale,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun GaugeColumnDivider(height: Dp, color: Color, scale: Float) {
    Box(
        modifier = Modifier
            .width((0.5f * scale).dp)
            .height(height)
            .clip(RoundedCornerShape(1.dp))
            .background(color),
    )
}

@Composable
private fun GaugeItem(
    value: String,
    unit: String,
    gapLabel: String,
    shortNote: String,
    ratio: Float?,
    entryFraction: Float,
    clockSeconds: Float,
    paletteKind: GaugePaletteKind,
    alert: Boolean,
    diameter: Dp,
    tokens: CarrierTokens,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val animatedArc by animateFloatAsState(
        targetValue = (ratio ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480),
        label = "carrierGaugeArc",
    )
    val arcColors = if (alert) {
        listOf(tokens.error, tokens.error)
    } else {
        gaugePaletteColors(paletteKind, tokens.isDark)
    }
    val valueFontSize = when {
        value.length <= 3 -> 19.5f
        value.length == 4 -> 17.0f
        else -> 14.8f
    } * scale

    val visualAlpha = 0.35f + 0.65f * entryFraction.coerceIn(0f, 1f)
    Column(
        modifier = modifier.graphicsLayer {
            alpha = visualAlpha
            translationY = (1f - entryFraction.coerceIn(0f, 1f)) * (7f * scale).dp.toPx()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(diameter),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = (4.6f * scale).dp.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                drawArc(
                    color = tokens.track,
                    startAngle = 150f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                val sweep = 240f * animatedArc * entryFraction
                if (alert) {
                    val pulse = 0.5f + 0.5f * sin((clockSeconds * 2.0 * Math.PI / 2.4).toFloat())
                    drawArc(
                        color = tokens.error.copy(alpha = 0.14f + 0.16f * pulse),
                        startAngle = 150f,
                        sweepAngle = 240f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx * 1.9f, cap = StrokeCap.Round),
                    )
                }
                if (sweep > 1.5f) {
                    drawArc(
                        brush = Brush.linearGradient(arcColors),
                        startAngle = 150f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(bottom = (4f * scale).dp),
            ) {
                Text(
                    text = value,
                    fontSize = valueFontSize.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (alert) tokens.error else tokens.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = unit,
                    fontSize = (8.5f * scale).sp,
                    color = if (alert) tokens.error else tokens.onSurfaceVariant,
                    modifier = Modifier.padding(start = (1.2f * scale).dp, bottom = (2.5f * scale).dp),
                )
            }
            Text(
                text = gapLabel,
                fontSize = (8.2f * scale).sp,
                fontWeight = if (alert) FontWeight.SemiBold else FontWeight.Normal,
                color = if (alert) tokens.error else tokens.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (1.5f * scale).dp),
            )
        }
        Text(
            text = shortNote,
            fontSize = (9.2f * scale).sp,
            color = if (alert) tokens.error else tokens.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailListPage(
    snapshot: CarrierUsageSnapshot?,
    entryFraction: Float,
    clockSeconds: Float,
    tokens: CarrierTokens,
    scale: Float,
) {
    val resources = LocalResources.current
    val rows = remember(snapshot, resources) { buildDetailRows(resources, snapshot) }
    if (rows.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.carrier_no_usage_details),
                fontSize = (10f * scale).sp,
                color = tokens.onSurfaceVariant,
            )
        }
        return
    }
    val largeMode = rows.size <= 2
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = (2f * scale).dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((0.5f * scale).dp)
                        .background(tokens.hairline),
                )
            }
            DetailRowItem(
                row = row,
                largeMode = largeMode,
                entryFraction = carrierStaggerFraction(entryFraction, index, rows.size),
                clockSeconds = clockSeconds,
                tokens = tokens,
                scale = scale,
            )
        }
    }
}

@Composable
private fun DetailRowItem(
    row: DetailRowSpec,
    largeMode: Boolean,
    entryFraction: Float,
    clockSeconds: Float,
    tokens: CarrierTokens,
    scale: Float,
) {
    val colors = gaugePaletteColors(row.palette, tokens.isDark)
    val animatedRatio by animateFloatAsState(
        targetValue = (row.ratio ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420),
        label = "carrierDetailProgress",
    )
    val barHeight = (if (largeMode) 3.5f else 2.5f).dp * scale

    val visualAlpha = 0.35f + 0.65f * entryFraction.coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = visualAlpha
                translationY = (1f - entryFraction.coerceIn(0f, 1f)) * (6f * scale).dp.toPx()
            }
            .padding(vertical = (if (largeMode) 3f else 1.5f).dp * scale),
        verticalArrangement = Arrangement.spacedBy((2f * scale).dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width((2.6f * scale).dp)
                    .height((if (largeMode) 12f else 10f).dp * scale)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Brush.verticalGradient(colors)),
            )
            Spacer(modifier = Modifier.width((6f * scale).dp))
            Text(
                text = row.label,
                fontSize = ((if (largeMode) 11.2f else 10.4f) * scale).sp,
                color = tokens.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.Bottom) {
                if (row.prefix.isNotBlank()) {
                    Text(
                        text = row.prefix,
                        fontSize = (8.8f * scale).sp,
                        color = tokens.onSurfaceVariant,
                        modifier = Modifier.padding(end = 2.dp, bottom = 1.dp),
                    )
                }
                Text(
                    text = row.number,
                    fontSize = ((if (largeMode) 14.8f else 12.2f) * scale).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = row.unit,
                    fontSize = (8.8f * scale).sp,
                    color = tokens.onSurfaceVariant,
                    modifier = Modifier.padding(start = 1.5.dp, bottom = 1.dp),
                )
            }
            Spacer(modifier = Modifier.width((6f * scale).dp))
            Text(
                text = row.statusText.orEmpty(),
                fontSize = (9.0f * scale).sp,
                color = if (row.statusAccent) tokens.primary else tokens.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.widthIn(min = (26f * scale).dp),
            )
        }
        if (row.ratio != null) {
            val fillFraction = (animatedRatio * entryFraction).coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (8.6f * scale).dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(barHeight)),
            ) {
                drawRoundRect(
                    color = tokens.track,
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
                val fillW = size.width * fillFraction
                if (fillW > 0.5f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(colors, startX = 0f, endX = fillW),
                        size = Size(fillW, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                    if (fillW > size.height * 2f) {
                        val bandW = fillW * 0.28f
                        val cycle = (clockSeconds / 5.5f) % 1f
                        val startX = (fillW + bandW) * cycle - bandW
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                                startX = startX,
                                endX = startX + bandW,
                            ),
                            topLeft = Offset(startX.coerceAtLeast(0f), 0f),
                            size = Size(
                                width = (min(startX + bandW, fillW) - startX.coerceAtLeast(0f)).coerceAtLeast(0f),
                                height = size.height,
                            ),
                        )
                    }
                }
            }
        }
        if (largeMode && !row.caption.isNullOrBlank()) {
            Text(
                text = row.caption,
                fontSize = (9.0f * scale).sp,
                color = tokens.onSurfaceVariant,
                modifier = Modifier.padding(start = (8.6f * scale).dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfilePage(
    planTitle: String?,
    cells: List<ProfileCellSpec>,
    entryFraction: Float,
    tokens: CarrierTokens,
    scale: Float,
) {
    val rows = remember(cells) { cells.chunked(2) }
    val totalSteps = (if (!planTitle.isNullOrBlank()) 1 else 0) + rows.size
    var stepIndex = 0

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!planTitle.isNullOrBlank()) {
            val t = carrierStaggerFraction(entryFraction, stepIndex++, totalSteps)
            Text(
                text = planTitle,
                fontSize = (12.0f * scale).sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = (6f * scale).dp)
                    .graphicsLayer {
                        alpha = 0.35f + 0.65f * t
                        translationY = (1f - t) * (6f * scale).dp.toPx()
                    },
            )
        }
        if (!planTitle.isNullOrBlank() && cells.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = (6f * scale).dp)
                    .height((0.5f * scale).dp)
                    .background(tokens.hairline),
            )
        }
        rows.forEachIndexed { rowIdx, pair ->
            val t = carrierStaggerFraction(entryFraction, stepIndex++, totalSteps)
            if (rowIdx > 0) {
                Spacer(modifier = Modifier.height((5f * scale).dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = 0.35f + 0.65f * t
                        translationY = (1f - t) * (6f * scale).dp.toPx()
                    },
                horizontalArrangement = Arrangement.spacedBy((12f * scale).dp),
            ) {
                pair.forEach { cell ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cell.label,
                            fontSize = (9.2f * scale).sp,
                            color = tokens.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = cell.value,
                            fontSize = (10.6f * scale).sp,
                            fontWeight = FontWeight.Medium,
                            color = tokens.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CarrierAlertBar(
    text: String,
    isError: Boolean,
    tokens: CarrierTokens,
    scale: Float,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (isError) tokens.error.copy(alpha = 0.12f)
                else tokens.onSurface.copy(alpha = 0.05f),
            )
            .padding(horizontal = (12f * scale).dp, vertical = (3.5f * scale).dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = (9.0f * scale).sp,
            color = if (isError) tokens.error else tokens.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CarrierEmptyState(
    tokens: CarrierTokens,
    scale: Float,
    onLoginClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = (16f * scale).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.carrier_empty_title),
            fontSize = (13.5f * scale).sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.onSurface,
        )
        Spacer(modifier = Modifier.height((4f * scale).dp))
        Text(
            text = stringResource(R.string.carrier_empty_subtitle),
            fontSize = (10.0f * scale).sp,
            color = tokens.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height((10f * scale).dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape((10f * scale).dp))
                .background(tokens.primary.copy(alpha = 0.14f))
                .clickable(onClick = onLoginClick)
                .padding(horizontal = (14f * scale).dp, vertical = (6f * scale).dp),
        ) {
            Text(
                text = stringResource(R.string.carrier_add_account),
                fontSize = (11.0f * scale).sp,
                fontWeight = FontWeight.Medium,
                color = tokens.primary,
            )
        }
    }
}

private fun buildTopBarTabLabels(resources: Resources, accounts: List<CarrierAccount>): List<String> {
    val countByType = accounts.groupingBy { it.type }.eachCount()
    val raw = accounts.map { acc ->
        val base = resources.getString(acc.type.shortNameRes())
        if ((countByType[acc.type] ?: 0) > 1) {
            acc.label.ifBlank { base }
        } else {
            base
        }
    }
    val seen = mutableMapOf<String, Int>()
    return raw.map { name ->
        val n = (seen[name] ?: 0) + 1
        seen[name] = n
        if (n == 1) name else "$name($n)"
    }
}

private fun buildThirdGaugeSpec(resources: Resources, snapshot: CarrierUsageSnapshot?): ThirdGaugeSpec {
    val voiceTitle = resources.getString(R.string.carrier_metric_voice)
    val minutesUnit = resources.getString(R.string.carrier_unit_minutes)
    val noData = resources.getString(R.string.carrier_no_data)
    if (snapshot == null) {
        return ThirdGaugeSpec(voiceTitle, "--", minutesUnit, null, noData, GaugePaletteKind.VOICE)
    }
    // 1. 语音
    val voiceRemain = snapshot.effectiveVoiceRemainMin()
    if (voiceRemain != null && ((snapshot.voiceTotalMin ?: 0) > 0 || (snapshot.voiceUsedMin ?: 0) > 0 || voiceRemain > 0)) {
        val ratio = if (snapshot.voiceTotalMin != null && snapshot.voiceTotalMin > 0) {
            (voiceRemain.toFloat() / snapshot.voiceTotalMin).coerceIn(0f, 1f)
        } else null
        val note = when {
            snapshot.voiceTotalMin != null ->
                resources.getString(R.string.carrier_total_minutes, snapshot.voiceTotalMin)
            snapshot.voiceUsedMin != null ->
                resources.getString(R.string.carrier_used_minutes, snapshot.voiceUsedMin)
            else -> resources.getString(R.string.carrier_remaining)
        }
        return ThirdGaugeSpec(voiceTitle, voiceRemain.toString(), minutesUnit, ratio, note, GaugePaletteKind.VOICE)
    }
    // 2. 定向流量
    if (snapshot.specialRemainGb != null) {
        val ratio = if (snapshot.specialTotalGb != null && snapshot.specialTotalGb > 0.0) {
            (snapshot.specialRemainGb / snapshot.specialTotalGb).toFloat().coerceIn(0f, 1f)
        } else null
        val note = when {
            snapshot.specialUsedGb != null ->
                resources.getString(R.string.carrier_used_gb_g, formatGbValue(snapshot.specialUsedGb))
            snapshot.specialTotalGb != null ->
                resources.getString(R.string.carrier_total_gb_g, formatGbValue(snapshot.specialTotalGb))
            else -> resources.getString(R.string.carrier_remaining)
        }
        return ThirdGaugeSpec(
            resources.getString(R.string.carrier_gauge_directed),
            formatGbValue(snapshot.specialRemainGb),
            "GB",
            ratio,
            note,
            GaugePaletteKind.EXTRA,
        )
    }
    // 3. 短信
    val smsRemain = snapshot.smsRemain ?: if (snapshot.smsTotal != null && snapshot.smsUsed != null) {
        (snapshot.smsTotal - snapshot.smsUsed).coerceAtLeast(0)
    } else null
    if (smsRemain != null && ((snapshot.smsTotal ?: 0) > 0 || (snapshot.smsUsed ?: 0) > 0 || smsRemain > 0)) {
        val ratio = if (snapshot.smsTotal != null && snapshot.smsTotal > 0) {
            (smsRemain.toFloat() / snapshot.smsTotal).coerceIn(0f, 1f)
        } else null
        val note = when {
            snapshot.smsTotal != null ->
                resources.getString(R.string.carrier_total_messages, snapshot.smsTotal)
            snapshot.smsUsed != null ->
                resources.getString(R.string.carrier_used_messages, snapshot.smsUsed)
            else -> resources.getString(R.string.carrier_remaining)
        }
        return ThirdGaugeSpec(
            resources.getString(R.string.carrier_gauge_sms),
            smsRemain.toString(),
            resources.getString(R.string.carrier_unit_messages),
            ratio,
            note,
            GaugePaletteKind.VOICE,
        )
    }
    // 4. 套餐总量
    if (snapshot.flowTotalGb != null && snapshot.flowTotalGb > 0.0) {
        val ratio = snapshot.effectiveFlowFraction()
        val note = snapshot.flowUsedGb?.let {
            resources.getString(R.string.carrier_used_gb_g, formatGbValue(it))
        } ?: resources.getString(R.string.carrier_plan_total)
        return ThirdGaugeSpec(
            resources.getString(R.string.carrier_gauge_plan),
            formatGbValue(snapshot.flowTotalGb),
            "GB",
            ratio,
            note,
            GaugePaletteKind.DATA,
            isPlan = true,
        )
    }
    return ThirdGaugeSpec(voiceTitle, "--", minutesUnit, null, noData, GaugePaletteKind.VOICE)
}

private fun buildDetailRows(resources: Resources, snapshot: CarrierUsageSnapshot?): List<DetailRowSpec> {
    if (snapshot == null) return emptyList()
    val rows = ArrayList<DetailRowSpec>(4)

    // 1. 通用流量
    val commonRemain = snapshot.commonRemainGb ?: snapshot.effectiveFlowRemainGb()
    if (commonRemain != null) {
        val total = snapshot.commonTotalGb ?: snapshot.flowTotalGb
        val used = snapshot.commonUsedGb ?: snapshot.flowUsedGb
        val ratio = if (total != null && total > 0.0) (commonRemain / total).toFloat().coerceIn(0f, 1f) else null
        val caption = listOfNotNull(
            used?.let { resources.getString(R.string.carrier_used_gb_full, formatGbValue(it)) },
            total?.let { resources.getString(R.string.carrier_total_gb_full, formatGbValue(it)) },
        ).joinToString(" · ").ifBlank { null }
        rows.add(
            DetailRowSpec(
                label = resources.getString(R.string.carrier_detail_common_flow),
                prefix = if (commonRemain < 0) resources.getString(R.string.carrier_over_quota) else "",
                number = formatGbValue(kotlin.math.abs(commonRemain)),
                unit = "GB",
                caption = caption,
                ratio = ratio,
                statusText = ratio?.let { "${(it * 100f).roundToInt()}%" },
                statusAccent = false,
                palette = GaugePaletteKind.DATA,
            ),
        )
    }

    // 2. 定向流量
    if (snapshot.specialRemainGb != null) {
        val total = snapshot.specialTotalGb
        val ratio = if (total != null && total > 0.0) (snapshot.specialRemainGb / total).toFloat().coerceIn(0f, 1f) else null
        rows.add(
            DetailRowSpec(
                label = resources.getString(R.string.carrier_detail_special_flow),
                prefix = "",
                number = formatGbValue(snapshot.specialRemainGb),
                unit = "GB",
                caption = if (total != null && total > 0.0) {
                    resources.getString(R.string.carrier_total_gb_full, formatGbValue(total))
                } else {
                    resources.getString(R.string.carrier_remaining)
                },
                ratio = ratio,
                statusText = ratio?.let { "${(it * 100f).roundToInt()}%" },
                statusAccent = false,
                palette = GaugePaletteKind.EXTRA,
            ),
        )
    }

    // 3. 国内语音
    val voiceRemain = snapshot.effectiveVoiceRemainMin()
    if (voiceRemain != null && ((snapshot.voiceTotalMin ?: 0) > 0 || (snapshot.voiceUsedMin ?: 0) > 0 || voiceRemain > 0)) {
        val ratio = if (snapshot.voiceTotalMin != null && snapshot.voiceTotalMin > 0) {
            (voiceRemain.toFloat() / snapshot.voiceTotalMin).coerceIn(0f, 1f)
        } else null
        val caption = listOfNotNull(
            snapshot.voiceUsedMin?.let { resources.getString(R.string.carrier_used_minutes, it) },
            snapshot.voiceTotalMin?.let { resources.getString(R.string.carrier_total_minutes, it) },
        ).joinToString(" · ").ifBlank { null }
        rows.add(
            DetailRowSpec(
                label = resources.getString(R.string.carrier_detail_voice),
                prefix = "",
                number = voiceRemain.toString(),
                unit = resources.getString(R.string.carrier_unit_minutes),
                caption = caption,
                ratio = ratio,
                statusText = ratio?.let { "${(it * 100f).roundToInt()}%" },
                statusAccent = false,
                palette = GaugePaletteKind.VOICE,
            ),
        )
    }

    // 4. 国内短信
    val smsRemain = snapshot.smsRemain ?: if (snapshot.smsTotal != null && snapshot.smsUsed != null) {
        (snapshot.smsTotal - snapshot.smsUsed).coerceAtLeast(0)
    } else null
    if (smsRemain != null && ((snapshot.smsTotal ?: 0) > 0 || (snapshot.smsUsed ?: 0) > 0 || smsRemain > 0)) {
        val ratio = if (snapshot.smsTotal != null && snapshot.smsTotal > 0) {
            (smsRemain.toFloat() / snapshot.smsTotal).coerceIn(0f, 1f)
        } else null
        val caption = listOfNotNull(
            snapshot.smsUsed?.let { resources.getString(R.string.carrier_used_messages, it) },
            snapshot.smsTotal?.let { resources.getString(R.string.carrier_total_messages, it) },
        ).joinToString(" · ").ifBlank { null }
        rows.add(
            DetailRowSpec(
                label = resources.getString(R.string.carrier_detail_sms),
                prefix = "",
                number = smsRemain.toString(),
                unit = resources.getString(R.string.carrier_unit_messages),
                caption = caption,
                ratio = ratio,
                statusText = ratio?.let { "${(it * 100f).roundToInt()}%" },
                statusAccent = false,
                palette = GaugePaletteKind.VOICE,
            ),
        )
    }

    // 5. 叠加包补位到 4 行
    val existingLabels = rows.map { it.label }.toMutableSet()
    for (pkg in snapshot.packages) {
        if (rows.size >= 4) break
        val name = pkg.name.trim()
        if (name.isEmpty() || name in existingLabels) continue
        if (pkg.totalGb <= 0.0 && pkg.usedGb <= 0.0 && pkg.remainGb <= 0.0) continue
        existingLabels.add(name)
        val isFreeFlow = pkg.totalGb <= 0.0 && pkg.usedGb > 0.0
        val ratio = if (!isFreeFlow && pkg.totalGb > 0.0) (pkg.remainGb / pkg.totalGb).toFloat().coerceIn(0f, 1f) else null
        rows.add(
            DetailRowSpec(
                label = name,
                prefix = if (isFreeFlow) {
                    resources.getString(R.string.carrier_used_prefix)
                } else if (pkg.remainGb < 0) {
                    resources.getString(R.string.carrier_over_quota)
                } else {
                    ""
                },
                number = formatGbValue(if (isFreeFlow) pkg.usedGb else kotlin.math.abs(pkg.remainGb)),
                unit = "GB",
                caption = if (isFreeFlow) {
                    resources.getString(R.string.carrier_free_data_exclusive)
                } else {
                    resources.getString(
                        R.string.carrier_used_total_gb_full,
                        formatGbValue(pkg.usedGb),
                        formatGbValue(pkg.totalGb),
                    )
                },
                ratio = ratio,
                statusText = if (isFreeFlow) {
                    resources.getString(R.string.carrier_free_data)
                } else {
                    ratio?.let { "${(it * 100f).roundToInt()}%" }
                },
                statusAccent = isFreeFlow,
                palette = if (isFreeFlow) GaugePaletteKind.EXTRA else GaugePaletteKind.DATA,
            ),
        )
    }
    return rows.take(4)
}

private fun buildProfileData(
    resources: Resources,
    snapshot: CarrierUsageSnapshot?,
): Pair<String?, List<ProfileCellSpec>> {
    if (snapshot == null) return null to emptyList()
    val planTitle = snapshot.planName.trim().takeIf { it.isNotEmpty() && it != "null" && it != "--" }
    val cells = ArrayList<ProfileCellSpec>(6)
    snapshot.balanceYuan?.let { bal ->
        cells.add(
            ProfileCellSpec(
                resources.getString(R.string.carrier_profile_available),
                "¥${"%.2f".format(Locale.US, bal)}",
            ),
        )
    }
    snapshot.monthFeeYuan?.let { fee ->
        cells.add(
            ProfileCellSpec(
                resources.getString(R.string.carrier_profile_this_month),
                "¥${"%.2f".format(Locale.US, fee)}",
            ),
        )
    }
    if (snapshot.smsTotal != null && snapshot.smsTotal > 0) {
        cells.add(
            ProfileCellSpec(
                resources.getString(R.string.carrier_gauge_sms),
                resources.getString(
                    R.string.carrier_profile_sms_usage,
                    snapshot.smsUsed ?: 0,
                    snapshot.smsTotal,
                ),
            ),
        )
    }
    if (snapshot.updatedAtMs > 0L) {
        val text = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(snapshot.updatedAtMs))
        cells.add(ProfileCellSpec(resources.getString(R.string.carrier_profile_updated), text))
    }
    return planTitle to cells.take(6)
}

private fun carrierAccent(type: CarrierType, isDark: Boolean): Color = when (type) {
    CarrierType.UNICOM -> if (isDark) Color(0xFFF06A6E) else Color(0xFFE5484D)
    CarrierType.TELECOM -> if (isDark) Color(0xFF5B9BFF) else Color(0xFF2F7CF6)
    CarrierType.MOBILE -> if (isDark) Color(0xFF34C7B6) else Color(0xFF12A594)
}

private fun gaugePaletteColors(kind: GaugePaletteKind, isDark: Boolean): List<Color> = when (kind) {
    GaugePaletteKind.DATA ->
        if (isDark) listOf(Color(0xFF74A9FF), Color(0xFF9D8DFF))
        else listOf(Color(0xFF6B9EFF), Color(0xFF8B7DFF))
    GaugePaletteKind.BALANCE ->
        if (isDark) listOf(Color(0xFFFFB470), Color(0xFFFF7C88))
        else listOf(Color(0xFFFFA45E), Color(0xFFFF6572))
    GaugePaletteKind.VOICE ->
        if (isDark) listOf(Color(0xFF3DE2C2), Color(0xFF59B4FF))
        else listOf(Color(0xFF26D6B2), Color(0xFF3EA6FF))
    GaugePaletteKind.EXTRA ->
        if (isDark) listOf(Color(0xFFA493FF), Color(0xFF67B4FF))
        else listOf(Color(0xFF8F7BFF), Color(0xFF5B9EFF))
}

/**
 * 「话费流量」微件设置区（嵌入 `BuiltinComponentDetailScreen`）。
 */
@Composable
fun CarrierUsageSettingsBody(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 4.dp, bottom = 20.dp),
    listState: LazyListState = rememberLazyListState(),
    onSettingChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val credVersion by CarrierCredentialStore.versionFlow.collectAsState()
    var hidePhone by remember { mutableStateOf(CarrierPrefs.hidePhone(context)) }
    var accounts by remember(credVersion) {
        mutableStateOf(CarrierCredentialStore.loadAccounts(context))
    }

    LifecycleResumeEffect(Unit) {
        hidePhone = CarrierPrefs.hidePhone(context)
        accounts = CarrierCredentialStore.loadAccounts(context)
        onPauseOrDispose { }
    }

    val sectionTitle = stringResource(R.string.carrier_settings_section)
    val accountsSectionTitle = stringResource(R.string.carrier_accounts_section)
    val refTitle = stringResource(R.string.carrier_settings_references)
    val refTip = stringResource(R.string.carrier_settings_references_desc)
    val hidePhoneTitle = stringResource(R.string.carrier_setting_hide_phone_title)
    val hidePhoneSubtitle = stringResource(R.string.carrier_setting_hide_phone_subtitle)
    val addAccountTitle = stringResource(R.string.carrier_add_account)
    val addAccountSubtitle = stringResource(R.string.carrier_add_account_subtitle)

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = contentPadding,
    ) {
        settingsLazySmallTitle(
            key = "carrier-settings-section",
            title = sectionTitle,
        )
        groupedCardItems(
            keyPrefix = "carrier-settings",
            items = buildList {
                add(
                    settingsCardScopeItem("hide-phone") {
                        SettingSwitchRow(
                            title = hidePhoneTitle,
                            subtitle = hidePhoneSubtitle,
                            checked = hidePhone,
                            enabled = true,
                            onCheckedChange = { checked ->
                                hidePhone = checked
                                CarrierPrefs.setHidePhone(context, checked)
                                onSettingChanged()
                            },
                        )
                    },
                )
                add(
                    settingsCardScopeItem("add-account") {
                        SettingNavigationRow(
                            icon = { label -> Icon(Icons.Rounded.Add, contentDescription = label) },
                            title = addAccountTitle,
                            subtitle = addAccountSubtitle,
                            onClick = { CarrierLoginActivity.launch(context, CarrierType.TELECOM) },
                        )
                    },
                )
            },
        )
        if (accounts.isNotEmpty()) {
            settingsLazySmallTitle(
                key = "carrier-accounts-section",
                title = accountsSectionTitle,
            )
            groupedCardItems(
                keyPrefix = "carrier-accounts",
                items = accounts.map { acc ->
                    settingsCardScopeItem("acc-${acc.id}") {
                        val masked = if (hidePhone && acc.phone.isNotBlank()) {
                            maskPhoneNumber(acc.phone)
                        } else {
                            acc.phone
                        }
                        SettingNavigationRow(
                            icon = { label -> Icon(Icons.Rounded.SimCard, contentDescription = label) },
                            title = "${acc.label} · ${stringResource(acc.type.displayNameRes())}",
                            subtitle = masked.ifBlank { stringResource(R.string.carrier_account_saved) },
                            onClick = { CarrierLoginActivity.launch(context, acc.type) },
                            trailingContent = {
                                IconButton(
                                    onClick = {
                                        val ok = CarrierCredentialStore.removeAccount(context, acc.id)
                                        accounts = CarrierCredentialStore.loadAccounts(context)
                                        Toast.makeText(
                                            context,
                                            if (ok) {
                                                resources.getString(R.string.carrier_account_deleted)
                                            } else {
                                                resources.getString(R.string.carrier_account_delete_failed)
                                            },
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onSettingChanged()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
        settingsLazySmallTitle(
            key = "carrier-ref-section",
            title = refTitle,
        )
        settingsLazyTipCard(
            key = "carrier-ref-tip",
            text = refTip,
        )
        groupedCardItems(
            keyPrefix = "carrier-refs",
            items = listOf(
                "Shaobor/Shaobo-Pocket-Carrier" to "https://github.com/Shaobor/Shaobo-Pocket-Carrier",
                "Cp0204/ChinaTelecomMonitor" to "https://github.com/Cp0204/ChinaTelecomMonitor",
                "shiranzby/ChinaMobileMonitor" to "https://github.com/shiranzby/ChinaMobileMonitor",
            ).map { (name, url) ->
                settingsCardScopeItem(name) {
                    SettingNavigationRow(
                        icon = { label -> Icon(Icons.Rounded.Link, contentDescription = label) },
                        title = name,
                        subtitle = url,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    )
                }
            },
        )
    }
}

private data class CarrierTokens(
    val isDark: Boolean,
    val container: Color,
    val border: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val track: Color,
    val hairline: Color,
    val primary: Color,
    val error: Color,
)

private fun formatGbValue(gb: Double): String = when {
    kotlin.math.abs(gb) >= 100.0 -> "%.0f".format(Locale.US, gb)
    kotlin.math.abs(gb) >= 10.0 -> "%.1f".format(Locale.US, gb)
    else -> "%.2f".format(Locale.US, gb)
}

private fun previewAccountMobile() = CarrierAccount(
    id = "preview_mobile",
    type = CarrierType.MOBILE,
    label = "主卡", // i18n-ignore preview fixture data
    phone = "13800000000",
)

private fun previewAccountTelecom() = CarrierAccount(
    id = "preview_telecom",
    type = CarrierType.TELECOM,
    label = "副卡", // i18n-ignore preview fixture data
    phone = "18900000000",
)

private fun previewCarrierSnapshotMobile(): CarrierUsageSnapshot = CarrierUsageSnapshot(
    carrierType = CarrierType.MOBILE,
    phone = "138****0000",
    planName = "移动全家享套餐79元档", // i18n-ignore preview fixture data
    balanceYuan = 1.75,
    monthFeeYuan = 34.81,
    flowTotalGb = 80.0,
    flowUsedGb = 0.0,
    flowRemainGb = 80.0,
    commonTotalGb = 80.0,
    commonUsedGb = 0.0,
    commonRemainGb = 80.0,
    specialTotalGb = 0.0,
    specialUsedGb = 0.0,
    specialRemainGb = 0.0,
    voiceTotalMin = 300,
    voiceUsedMin = 0,
    voiceRemainMin = 300,
    updatedAtMs = System.currentTimeMillis(),
)

private fun previewCarrierSnapshotTelecom(): CarrierUsageSnapshot = CarrierUsageSnapshot(
    carrierType = CarrierType.TELECOM,
    phone = "189****0000",
    planName = "电信 5G 畅享套餐", // i18n-ignore preview fixture data
    balanceYuan = 52.30,
    monthFeeYuan = 29.00,
    flowTotalGb = 60.0,
    flowUsedGb = 18.4,
    flowRemainGb = 41.6,
    commonTotalGb = 30.0,
    commonUsedGb = 18.4,
    commonRemainGb = 11.6,
    specialTotalGb = 30.0,
    specialUsedGb = 0.0,
    specialRemainGb = 30.0,
    voiceTotalMin = 500,
    voiceUsedMin = 120,
    voiceRemainMin = 380,
    updatedAtMs = System.currentTimeMillis(),
)
