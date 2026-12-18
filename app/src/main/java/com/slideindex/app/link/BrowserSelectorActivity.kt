package com.slideindex.app.link

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.slideindex.app.R
import com.slideindex.app.ui.components.reorderable.ReorderableItem
import com.slideindex.app.ui.components.reorderable.rememberReorderableLazyGridState
import com.slideindex.app.ui.link.LinkAppIcon
import com.slideindex.app.ui.link.linkAppNameCache
import com.slideindex.app.ui.miuix.MiuixBottomSheet
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTabRowWithContour
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.at
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.ceil
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 未命中任何分发规则且未配置兜底浏览器时的多引擎选择弹窗（4列网格 BottomSheet，深度对标 LinkGo 原版）。
 * 支持管理模式：长按拖拽重排（Reorderable）、单击隐藏/显示、首位应用描边倒计时自启。
 */
class BrowserSelectorActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL) ?: run {
            finish()
            return
        }
        val bootstrap = intent.getStringExtra(EXTRA_BOOTSTRAP)
            ?.let { encoded -> runCatching { Json.decodeFromString<BrowserSelectorBootstrap>(encoded) }.getOrNull() }

        setContent {
            MiuixTheme {
                var sheetVisible by remember { mutableStateOf(true) }
                var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

                BrowserSelectorSheet(
                    url = url,
                    bootstrap = bootstrap,
                    show = sheetVisible,
                    onDismiss = {
                        pendingAction = null
                        sheetVisible = false
                    },
                    onPick = { app, forceWindowMode, historyLabel ->
                        if (pendingAction == null) {
                            pendingAction = PendingAction.Launch(
                                packageName = app.packageName,
                                forceWindowMode = forceWindowMode,
                                historyLabel = historyLabel,
                            )
                            sheetVisible = false
                        }
                    },
                    onCreateRule = { app ->
                        // 必须趁选择器窗口还可见时发起：面板一收，透明 Activity 就不算"可见窗口"，
                        // 系统会以 BAL 拒绝（真机：START ... result code=-92，界面毫无反应）。
                        // 与 LinkDispatcherActivity 拉起选择器同一套路：startActivity 后立刻 finish，
                        // 不等退场动画（MainActivity 已经盖在上面了）。
                        LinkRuleEditLauncher.open(
                            context = this@BrowserSelectorActivity,
                            url = url,
                            targetPackage = app.packageName,
                            label = app.label,
                        )
                        sheetVisible = false
                        finish()
                    },
                    onDismissFinished = {
                        when (val action = pendingAction) {
                            null -> finish()
                            is PendingAction.Launch -> {
                                pendingAction = null
                                lifecycleScope.launch {
                                    LinkLauncher.launch(
                                        context = this@BrowserSelectorActivity,
                                        url = url,
                                        targetPackage = action.packageName,
                                        excludeFromRecents = false,
                                        forceWindowMode = action.forceWindowMode,
                                    )
                                    LinkDispatchHistoryRepository.record(
                                        context = this@BrowserSelectorActivity,
                                        rawUrl = url,
                                        finalUrl = url,
                                        matchedRuleName = action.historyLabel,
                                        targetPackage = action.packageName,
                                        isSuccess = true,
                                    )
                                    finish()
                                }
                            }
                        }
                    },
                )
            }
        }
    }

    companion object {
        const val EXTRA_URL = "EXTRA_URL"
        const val EXTRA_BOOTSTRAP = "EXTRA_BOOTSTRAP"

        fun encodeBootstrap(bootstrap: BrowserSelectorBootstrap): String =
            Json.encodeToString(bootstrap)

        /** 已安装的外部浏览器。能响应当前链接的原生应用见 [querySchemeApps]。 */
        fun queryBrowsers(context: Context): List<BrowserAppOption> {
            val pm = context.packageManager
            val ownPkg = context.packageName

            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com"))
            val resolvedBrowsers = runCatching {
                pm.queryIntentActivities(browserIntent, PackageManager.MATCH_ALL)
            }.getOrDefault(emptyList())

            return resolvedBrowsers.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == ownPkg) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString() }.getOrNull().orEmpty().ifBlank { pkg }
                linkAppNameCache[pkg] = label
                BrowserAppOption(packageName = pkg, label = label, isBrowser = true)
            }.distinctBy { it.packageName }
        }

        /**
         * 探测「能打开当前链接」的原生应用（对标 LinkGo 的 recommendedApps）。
         *
         * 两道过滤缺一不可：
         * 1. 必须真的能被这个 URL 解析到（`queryIntentActivities(ACTION_VIEW, url, MATCH_ALL)`）；
         * 2. 必须声明了 data authority，或域名验证里确实声明了这个 host ——
         *    否则任何通用 http 处理器（"打开网页""查看"）都会被当成推荐应用。
         *
         * 只做「收窄」不做「补充」：域名已验证但解析不到该 URL 的包不列出来，
         * 因为点它最终必然落到 `ActivityNotFoundException` 再回退系统浏览器。
         */
        fun querySchemeApps(context: Context, url: String): List<BrowserAppOption> {
            val pm = context.packageManager
            val ownPkg = context.packageName
            val browserPkgs = runCatching { queryBrowsers(context).map { it.packageName }.toSet() }
                .getOrDefault(emptySet())
            val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return emptyList()
            val host = uri.host?.takeIf { it.isNotBlank() }

            val domainVerified = if (host == null) {
                emptySet()
            } else {
                runCatching {
                    val manager = context.getSystemService(DomainVerificationManager::class.java)
                    pm.getInstalledPackages(0).mapNotNullTo(mutableSetOf()) { pkg ->
                        if (pkg.packageName == ownPkg || pkg.packageName in browserPkgs) {
                            return@mapNotNullTo null
                        }
                        val state = runCatching {
                            manager?.getDomainVerificationUserState(pkg.packageName)
                        }.getOrNull()
                        val declaresHost = state?.hostToStateMap?.keys.orEmpty().any { domain ->
                            host.equals(domain, ignoreCase = true) ||
                                host.endsWith(".$domain", ignoreCase = true)
                        }
                        pkg.packageName.takeIf { declaresHost }
                    }
                }.getOrDefault(emptySet())
            }

            val resolved = runCatching {
                pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, uri), PackageManager.MATCH_ALL)
            }.getOrDefault(emptyList())

            val packages = resolved.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == ownPkg || pkg in browserPkgs) return@mapNotNull null
                val declaresAuthority = (info.filter?.countDataAuthorities() ?: 0) > 0
                pkg.takeIf { declaresAuthority || it in domainVerified }
            }.distinct()

            return packages.mapNotNull { pkg ->
                val label = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }
                    .getOrNull()
                    .orEmpty()
                    .ifBlank { pkg }
                linkAppNameCache[pkg] = label
                BrowserAppOption(packageName = pkg, label = label, isBrowser = false)
            }.sortedBy { it.label.lowercase() }
        }
    }
}

@Serializable
data class BrowserAppOption(
    val packageName: String,
    val label: String,
    val isBrowser: Boolean = true,
)

/**
 * 选择器首帧所需的全部数据。由 [LinkDispatcherActivity] 在跳板里一次查好带过来，
 * 让 BottomSheet 一出现就是最终高度与最终内容，避免弹出动画播到一半被数据撑高。
 */
@Serializable
data class BrowserSelectorBootstrap(
    val apps: List<BrowserAppOption> = emptyList(),
    val hidden: List<String> = emptyList(),
    val timerEnabled: Boolean = false,
    val timerSeconds: Int = LinkRuleRepository.DEFAULT_SELECTOR_TIMER_SECONDS,
    val smallWindow: Boolean = false,
)

/** 选择器模式：跳转（默认，首位应用倒计时自启）/ 规则（点应用去建跳转规则）。 */
private enum class SelectorMode { JUMP, RULE }

/** 动画播完后再执行的动作（先让面板滑下去，再拉目标应用）。 */
private sealed interface PendingAction {
    data class Launch(
        val packageName: String,
        val forceWindowMode: Boolean,
        val historyLabel: String,
    ) : PendingAction
}

private sealed class SelectorGridItem {
    data class App(val app: BrowserAppOption) : SelectorGridItem()
    data class Header(val title: String) : SelectorGridItem()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowserSelectorSheet(
    url: String,
    bootstrap: BrowserSelectorBootstrap?,
    show: Boolean,
    onDismiss: () -> Unit,
    onPick: (app: BrowserAppOption, forceWindowMode: Boolean, historyLabel: String) -> Unit,
    onCreateRule: (app: BrowserAppOption) -> Unit,
    onDismissFinished: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf(bootstrap?.apps.orEmpty()) }
    var hiddenSet by remember { mutableStateOf(bootstrap?.hidden?.toSet().orEmpty()) }
    var isEditing by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(SelectorMode.JUMP) }
    var timerEnabled by remember { mutableStateOf(bootstrap?.timerEnabled ?: false) }
    var timerSeconds by remember {
        mutableStateOf(bootstrap?.timerSeconds ?: LinkRuleRepository.DEFAULT_SELECTOR_TIMER_SECONDS)
    }
    var defaultSmallWindow by remember { mutableStateOf(bootstrap?.smallWindow ?: false) }
    // 没有 bootstrap（例如从胶囊「手动选择」直接拉起）时，避免在列表加载完成前闪一下「暂无应用」。
    var bootstrapLoaded by remember { mutableStateOf(bootstrap != null) }

    /** 本次弹窗里用户已经做过别的动作（复制/分享/进管理/点了应用）：本次不再倒计时。 */
    var timerSuppressed by remember { mutableStateOf(false) }
    var remainingProgress by remember { mutableFloatStateOf(1f) }

    // 跳板带来完整数据时这里不再查询任何东西：首帧就是最终内容与最终高度。
    LaunchedEffect(url, bootstrap) {
        if (bootstrap == null) {
            val loadedBrowsers = withContext(Dispatchers.IO) {
                BrowserSelectorActivity.queryBrowsers(context)
            }
            val loadedSchemeApps = withContext(Dispatchers.IO) {
                BrowserSelectorActivity.querySchemeApps(context, url)
            }
            val isEnabled = withContext(Dispatchers.IO) {
                LinkRuleRepository.isSelectorTimerEnabled(context)
            }
            val seconds = withContext(Dispatchers.IO) {
                LinkRuleRepository.getSelectorTimerSeconds(context)
            }
            val savedOrder = withContext(Dispatchers.IO) {
                LinkRuleRepository.getBrowserOrderList(context)
            }
            val savedHidden = withContext(Dispatchers.IO) {
                LinkRuleRepository.getBrowserHiddenList(context)
            }
            val isSmallWindow = withContext(Dispatchers.IO) {
                LinkRuleRepository.isOpenInSmallWindowEnabled(context)
            }

            // 浏览器按用户自定义排序，能响应该链接的原生应用排在浏览器后面（对标 LinkGo）。
            val sortedBrowsers = loadedBrowsers.sortedBy { app ->
                val idx = savedOrder.indexOf(app.packageName)
                if (idx != -1) idx else 1000
            }
            apps = sortedBrowsers + loadedSchemeApps
            hiddenSet = savedHidden.toSet()
            timerEnabled = isEnabled
            timerSeconds = seconds
            defaultSmallWindow = isSmallWindow
            bootstrapLoaded = true
        }
    }

    // 排序/隐藏只属于浏览器：推荐应用不落盘，否则会污染用户的浏览器排序表。
    val saveOrderAndHidden = {
        val browserPackages = apps.filter { it.isBrowser }.map { it.packageName }
        val hiddenBrowsers = hiddenSet.filter { it in browserPackages }
        scope.launch(Dispatchers.IO) {
            LinkRuleRepository.setBrowserOrderList(context, browserPackages)
            LinkRuleRepository.setBrowserHiddenList(context, hiddenBrowsers)
        }
    }

    BackHandler(enabled = isEditing) {
        saveOrderAndHidden()
        isEditing = false
    }

    // 规则模式要把隐藏项也放出来（任何应用都能建规则）；管理/跳转模式只看「可见浏览器 + 推荐应用」。
    val visibleApps = remember(apps, hiddenSet, isEditing, mode) {
        when {
            isEditing -> apps.filter { it.isBrowser && it.packageName !in hiddenSet }
            mode == SelectorMode.RULE -> apps
            else -> apps.filter { !it.isBrowser || it.packageName !in hiddenSet }
        }
    }
    val hiddenApps = remember(apps, hiddenSet) {
        apps.filter { it.isBrowser && it.packageName in hiddenSet }
    }

    val flatList = remember(visibleApps, hiddenApps, isEditing) {
        if (isEditing) {
            val list = mutableListOf<SelectorGridItem>()
            visibleApps.forEach { list.add(SelectorGridItem.App(it)) }
            if (hiddenApps.isNotEmpty()) {
                list.add(SelectorGridItem.Header(resources.getString(R.string.browser_selector_hidden_apps_header)))
                hiddenApps.forEach { list.add(SelectorGridItem.App(it)) }
            }
            list
        } else {
            visibleApps.map { SelectorGridItem.App(it) }
        }
    }

    // 对标 LinkGo：倒计时是派生状态（跳转模式 + 弹窗可见 + 没被别的动作打断），
    // 切规则模式 / 关弹窗立刻停表，effect 的 else 分支把进度归满。
    val isTimerActive = mode == SelectorMode.JUMP &&
        show &&
        !isEditing &&
        !timerSuppressed &&
        timerEnabled &&
        timerSeconds > 0 &&
        visibleApps.isNotEmpty()

    // 首位应用倒计时驱动：每次激活都重新锚定墙钟，不允许跨弹窗/跨模式沿用上一次的起点。
    LaunchedEffect(isTimerActive, timerSeconds, visibleApps) {
        if (isTimerActive) {
            val totalMillis = timerSeconds * 1000L
            val startTime = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startTime
                val progress = 1f - (elapsed.toFloat() / totalMillis).coerceIn(0f, 1f)
                remainingProgress = progress
                if (progress <= 0f) {
                    break
                }
                withFrameMillis { }
            }
            if (visibleApps.isNotEmpty()) {
                val firstApp = visibleApps[0]
                onPick(
                    firstApp,
                    !defaultSmallWindow,
                    resources.getString(R.string.browser_selector_history_timer_dispatch, firstApp.label),
                )
            }
        } else {
            remainingProgress = 1f
        }
    }

    val gridState = rememberLazyGridState()
    val reorderableState = rememberReorderableLazyGridState(gridState) { from, to ->
        val fromItem = flatList.getOrNull(from.index) as? SelectorGridItem.App ?: return@rememberReorderableLazyGridState
        val toItem = flatList.getOrNull(to.index) ?: return@rememberReorderableLazyGridState

        // 场景 A：拖拽越过分割线
        if (toItem is SelectorGridItem.Header) {
            val isNowHidden = fromItem.app.packageName !in hiddenSet
            hiddenSet = if (isNowHidden) hiddenSet + fromItem.app.packageName else hiddenSet - fromItem.app.packageName
            return@rememberReorderableLazyGridState
        }

        // 场景 B：应用之间交换位置
        val toApp = (toItem as SelectorGridItem.App).app
        val fromIndex = apps.indexOfFirst { it.packageName == fromItem.app.packageName }
        val toIndex = apps.indexOfFirst { it.packageName == toApp.packageName }

        if (fromIndex != -1 && toIndex != -1) {
            val fromIsVisible = fromItem.app.packageName !in hiddenSet
            val toIsVisible = toApp.packageName !in hiddenSet
            if (fromIsVisible != toIsVisible) {
                hiddenSet = if (toIsVisible) hiddenSet - fromItem.app.packageName else hiddenSet + fromItem.app.packageName
            }
            val mutable = apps.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            apps = mutable
        }
    }

    val requestClose = {
        if (isEditing) {
            saveOrderAndHidden()
        }
        onDismiss()
    }

    MiuixBottomSheet(
        show = show,
        title = if (isEditing) {
            resources.getString(R.string.browser_selector_manage_apps_title)
        } else {
            resources.getString(R.string.browser_selector_pick_app_title)
        },
        startAction = {
            MiuixTopBarIconButton(onClick = requestClose) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Close1.at(430f),
                    contentDescription = resources.getString(R.string.browser_selector_close),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        },
        endAction = {
            MiuixTopBarIconButton(
                onClick = {
                    if (isEditing) {
                        saveOrderAndHidden()
                        isEditing = false
                    } else {
                        timerSuppressed = true
                        isEditing = true
                    }
                }
            ) {
                Icon(
                    imageVector = if (isEditing) Icons.Default.Check else Icons.Default.Settings,
                    contentDescription = if (isEditing) {
                        resources.getString(R.string.browser_selector_done)
                    } else {
                        resources.getString(R.string.browser_selector_manage)
                    },
                    tint = if (isEditing) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                )
            }
        },
        onDismissRequest = requestClose,
        onDismissFinished = onDismissFinished,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isEditing) {
                SelectorModeTabs(
                    mode = mode,
                    onSelect = { next ->
                        mode = next
                        if (next == SelectorMode.RULE) {
                            // 规则模式下倒计时必须停：切过去立刻就归零，避免残留进度。
                            remainingProgress = 1f
                        }
                    },
                )
            }
            if (isEditing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = resources.getString(R.string.browser_selector_hint_manage),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                // 1:1 对标 LinkGo 的精致单行横滑胶囊链接卡片
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MiuixTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            // 整行点击 = 复制链接（复制图标已让位给分享）。
                            timerSuppressed = true
                            copyLink(context, url)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MiuixTheme.colorScheme.primary,
                        )

                        MiuixText(
                            text = url,
                            style = MiuixTheme.textStyles.footnote1,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                        )

                        IconButton(
                            onClick = {
                                // 分享前先掐掉倒计时：系统分享面板会盖住本页，
                                // 回来时按墙钟算倒计时会立刻到期，把浏览器自己拉起来。
                                timerSuppressed = true
                                shareLink(context, url)
                            },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = resources.getString(R.string.browser_selector_share_link),
                                modifier = Modifier.size(16.dp),
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // 模式提示与倒计时状态
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = when {
                            mode == SelectorMode.RULE ->
                                resources.getString(R.string.browser_selector_hint_rule_mode)
                            defaultSmallWindow ->
                                resources.getString(R.string.browser_selector_hint_tap_small_longpress_full)
                            else ->
                                resources.getString(R.string.browser_selector_hint_tap_fullscreen_longpress_small)
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    if (mode == SelectorMode.JUMP && isTimerActive && visibleApps.isNotEmpty()) {
                        val sec = ceil(timerSeconds * remainingProgress).toInt()
                            .coerceIn(1, timerSeconds)
                        MiuixText(
                            text = resources.getString(R.string.browser_selector_auto_open_countdown, sec),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // 中间：4 列应用网格（支持长按拖动排序与隐藏分栏）
            if (flatList.isEmpty() && bootstrapLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixText(
                        text = resources.getString(R.string.browser_selector_no_external_apps),
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.72f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        items = flatList,
                        key = { item ->
                            when (item) {
                                is SelectorGridItem.App -> item.app.packageName
                                is SelectorGridItem.Header -> "grid_item_divider_header"
                            }
                        },
                        span = { item ->
                            GridItemSpan(if (item is SelectorGridItem.Header) 4 else 1)
                        }
                    ) { item ->
                        when (item) {
                            is SelectorGridItem.Header -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 16.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(0.5.dp)
                                            .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.3f))
                                    )
                                    MiuixText(
                                        text = item.title,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.outline,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(0.5.dp)
                                            .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.3f))
                                    )
                                }
                            }
                            is SelectorGridItem.App -> {
                                val app = item.app
                                val isHidden = app.packageName in hiddenSet
                                val isFirst = !isEditing && visibleApps.firstOrNull()?.packageName == app.packageName

                                ReorderableItem(
                                    state = reorderableState,
                                    key = app.packageName,
                                    enabled = isEditing,
                                ) { isDragging ->
                                    val scale by animateFloatAsState(if (isDragging) 1.15f else 1f, label = "dragScale")
                                    Column(
                                        modifier = Modifier
                                            .graphicsLayer {
                                                scaleX = scale
                                                scaleY = scale
                                            }
                                            .alpha(if (isHidden && mode == SelectorMode.JUMP) 0.45f else 1.0f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (mode == SelectorMode.RULE && !isEditing) {
                                                    MiuixTheme.colorScheme.primary.copy(alpha = 0.06f)
                                                } else {
                                                    Color.Transparent
                                                },
                                            )
                                            .then(
                                                if (isEditing) {
                                                    Modifier
                                                        .longPressDraggableHandle(enabled = true)
                                                        .clickable {
                                                            hiddenSet = if (isHidden) hiddenSet - app.packageName else hiddenSet + app.packageName
                                                        }
                                                } else {
                                                    Modifier.combinedClickable(
                                                        onClick = {
                                                            if (mode == SelectorMode.RULE) {
                                                                if (show) onCreateRule(app)
                                                            } else {
                                                                timerSuppressed = true
                                                                if (show) {
                                                                    onPick(
                                                                        app,
                                                                        !defaultSmallWindow,
                                                                        if (defaultSmallWindow) {
                                                                            resources.getString(
                                                                                R.string.browser_selector_history_small_window_open,
                                                                                app.label,
                                                                            )
                                                                        } else {
                                                                            resources.getString(
                                                                                R.string.browser_selector_history_fullscreen_open,
                                                                                app.label,
                                                                            )
                                                                        },
                                                                    )
                                                                }
                                                            }
                                                        },
                                                        onLongClick = {
                                                            timerSuppressed = true
                                                            if (show) {
                                                                val isSmallWindow = !defaultSmallWindow
                                                                onPick(
                                                                    app,
                                                                    !isSmallWindow,
                                                                    if (isSmallWindow) {
                                                                        resources.getString(
                                                                            R.string.browser_selector_history_longpress_small_window,
                                                                            app.label,
                                                                        )
                                                                    } else {
                                                                        resources.getString(
                                                                            R.string.browser_selector_history_longpress_fullscreen,
                                                                            app.label,
                                                                        )
                                                                    },
                                                                )
                                                            }
                                                        },
                                                    )
                                                }
                                            )
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier.size(60.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LinkAppIcon(packageName = app.packageName, size = 48.dp)

                                            // 推荐应用右上角小蓝点
                                            if (!app.isBrowser && !isEditing) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(4.dp)
                                                        .clip(CircleShape)
                                                        .background(MiuixTheme.colorScheme.primary)
                                                        .size(8.dp),
                                                )
                                            }

                                            // 编辑模式下的可见性角标
                                            if (isEditing) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isHidden) MiuixTheme.colorScheme.surfaceVariant
                                                            else MiuixTheme.colorScheme.primary
                                                        )
                                                        .size(18.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = null,
                                                        tint = if (isHidden) MiuixTheme.colorScheme.onSurfaceVariantSummary else Color.White,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                }
                                            }

                                            // 首位应用外轮廓描边倒计时 (非编辑模式下)
                                            if (isFirst && isTimerActive && remainingProgress > 0f) {
                                                val primaryColor = MiuixTheme.colorScheme.primary
                                                val trackColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                                Canvas(modifier = Modifier.size(60.dp)) {
                                                    val sw = 2.5.dp.toPx()
                                                    val iconRadius = 10.dp.toPx()
                                                    val inset = 2.dp.toPx()
                                                    val drawSize = size.width - inset * 2
                                                    val drawRadius = iconRadius + 3.dp.toPx()
                                                    val rect = Rect(Offset(inset, inset), Size(drawSize, drawSize))
                                                    val roundedRect = RoundRect(rect, CornerRadius(drawRadius))

                                                    drawRoundRect(
                                                        color = trackColor,
                                                        topLeft = rect.topLeft,
                                                        size = rect.size,
                                                        cornerRadius = CornerRadius(drawRadius),
                                                        style = Stroke(width = sw),
                                                    )

                                                    val path = Path().apply { addRoundRect(roundedRect) }
                                                    val pathMeasure = PathMeasure()
                                                    pathMeasure.setPath(path, false)
                                                    val pathLength = pathMeasure.length
                                                    val resultPath = Path()
                                                    pathMeasure.getSegment(0f, pathLength * remainingProgress, resultPath, true)
                                                    drawPath(
                                                        path = resultPath,
                                                        color = primaryColor,
                                                        style = Stroke(width = sw, cap = StrokeCap.Round),
                                                    )
                                                }
                                            }
                                        }

                                        // 单行应用标题
                                        MiuixText(
                                            text = app.label,
                                            style = MiuixTheme.textStyles.footnote2,
                                            fontWeight = if (isFirst) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isFirst) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 顶行「跳转 / 规则」分段切换（对标 LinkGo 的 SelectorMode）。 */
@Composable
private fun SelectorModeTabs(
    mode: SelectorMode,
    onSelect: (SelectorMode) -> Unit,
) {
    val resources = LocalResources.current
    MiuixTabRowWithContour(
        tabs = listOf(
            resources.getString(R.string.browser_selector_mode_jump),
            resources.getString(R.string.browser_selector_mode_rule),
        ),
        selectedTabIndex = if (mode == SelectorMode.JUMP) 0 else 1,
        onTabSelected = { index ->
            val next = if (index == 0) SelectorMode.JUMP else SelectorMode.RULE
            if (next != mode) onSelect(next)
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        height = 38.dp,
        cornerRadius = 14.dp,
        colors = TabRowDefaults.tabRowColors(
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
            // 必须用 background 而不是 surface：miuix 的 BottomSheetDefaults.backgroundColor 取的是
            // colorScheme.background（深色/浅色下都比 surface 略偏色），用 surface 会在弹窗底上
            // 露出一块不同色的"脏白"滑块。
            selectedBackgroundColor = MiuixTheme.colorScheme.background,
            contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            selectedContentColor = MiuixTheme.colorScheme.primary,
        ),
    )
}

/** 复制链接到剪贴板：由链接行的整行点击触发。 */
private fun copyLink(context: Context, url: String) {
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboardManager.setPrimaryClip(ClipData.newPlainText("url", url))
    Toast.makeText(context, context.getString(R.string.browser_selector_link_copied), Toast.LENGTH_SHORT).show()
}

/** 把链接交给系统分享面板：由链接行右侧的分享按钮触发。 */
private fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.browser_selector_no_share_apps), Toast.LENGTH_SHORT).show()
    }
}
