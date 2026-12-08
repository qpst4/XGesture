package com.slideindex.app.widget.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.AdaptiveTopAppBar
import com.slideindex.app.ui.web.createConfiguredAppWebView
import com.slideindex.app.ui.web.prepareAndLoadUrl
import java.io.File
import org.json.JSONObject
import org.json.JSONTokener
import top.yukonga.miuix.kmp.basic.FloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 详情页 WebView 诊断日志标签；只看这一路：`adb logcat -s HotNewsWeb`。 */
private const val TAG = "HotNewsWeb"

/**
 * 诊断落盘文件名（`filesDir` 下）。这台机器 adb 抓不到 logcat，[Log] 只作辅助，
 * 真实证据以这个文件为准；每次写入都是覆盖写。
 */
private const val DIAG_FILE = "hotnews_diag.txt"

/**
 * 回填页面证据的脚本：href / sheets / scripts / ready / 早捕错误数组 / bodyLen / h1。
 *
 * 只读文档元信息，不改页面、不注入样式；返回值经 `evaluateJavascript` 包装后是一层
 * JSON 字符串字面量，所以外层还要再解一次。
 */
private const val DIAG_SCRIPT =
    "(function(){var h1=document.querySelector('h1');var r=h1?h1.getBoundingClientRect():null;" +
        "var vs=document.querySelector('.video-share');" +
        "var htmlFs=getComputedStyle(document.documentElement).fontSize;" +
        "var bodyH=document.body?document.body.getBoundingClientRect().height:0;" +
        "return JSON.stringify({href:location.href," +
        "sheets:document.styleSheets.length," +
        "scripts:document.scripts.length," +
        "ready:document.readyState," +
        "err:window.__xgErr," +
        "bodyLen:document.body.innerHTML.length," +
        "htmlFs:htmlFs,bodyH:bodyH," +
        "vsDisp:vs?getComputedStyle(vs).display:''," +
        "h1:(h1||{}).innerText,h1Top:r?r.top:null,h1H:r?r.height:null})})()"

/**
 * 渲染视口指标：判断「图片被放大成两列、正文看不见」到底是布局宽度、DPR 还是
 * visualViewport 缩放导致的（`viewport` 行只有 WebView 控件尺寸，不含页面内视口）。
 */
private const val VIEWPORT_SCRIPT =
    "JSON.stringify({" +
        "iw:innerWidth,ih:innerHeight," +
        "cw:document.documentElement.clientWidth," +
        "dpr:devicePixelRatio," +
        "vs:(visualViewport && visualViewport.scale) || 0," +
        "vw:(visualViewport && visualViewport.width) || 0," +
        "sw:screen.width,sh:screen.height})"

/**
 * `onPageStarted` 立刻注入的早捕错误脚本：
 * - `window.__xgErr` 作为幂等标记，重复注入直接返回；
 * - `error` 事件记录消息 / 文件 / 行号，`unhandledrejection` 记录 reason。
 */
private const val EARLY_ERROR_SCRIPT =
    "(function(){ if(window.__xgErr) return; window.__xgErr=[]; " +
        "window.addEventListener('error', function(e){" +
        " window.__xgErr.push('ERR:'+(e.message||'')+'@'+(e.filename||'')+':'+(e.lineno||0)); }); " +
        "window.addEventListener('unhandledrejection', function(e){" +
        " window.__xgErr.push('REJ:'+String(e.reason)); }); " +
        "})()"

/**
 * 内置详情页：玻璃顶栏（返回 + 标题）+ 全屏 WebView + 悬浮六宫格操作栏。
 *
 * 对应一墨「单击动作 = 内置详情页」的行为；与浏览器打开二选一，由 [HotNewsPrefs.openInApp] 决定。
 *
 * 布局（两层，互不占位）：
 * - 底层 WebView `fillMaxSize()`（edge-to-edge），自身挂 `layerBackdrop` 供顶栏采样；
 * - 顶层 `Box` 里两个悬浮条：顶栏 `AdaptiveTopAppBar`（内部即 miuix `GlassTopAppBar`，
 *   带 `backdrop` 才有真模糊）、底栏 [FloatingToolbar]。二者都是 `align` 覆盖，
 *   **不给 WebView 加任何 padding**，页面从屏幕顶端开始、滚到顶栏下面。
 *
 * 边界处理：
 * - `setDecorFitsSystemWindows(false)` 让页面画到系统栏下面；
 * - 顶栏状态栏 inset 由 `GlassTopAppBar` 内部处理（等于 `statusBarsPadding()`），
 *   `contentModifier` 只再补 4dp；24dp 返回图标与标题同一行垂直居中；
 * - 底栏左右 16dp、圆角 20dp、距底 `navigationBars + 12dp`，背景半透明（内容从底下透出）；
 * - 状态栏 / 导航栏图标强制深色（页面是白底）。
 *
 * WebView 配置照抄一墨（APK 反编译确认）：JS / DOM Storage / 图片 / 宽视口 + overview /
 * 缩放，关闭文件与内容访问、多窗口；UA 抹掉 `; wv)` 与 `Version/4.0 ` 两处 WebView 指纹。
 * 站内 http(s) 一律交还 WebView，其它 scheme 直接交系统。
 *
 * 首次 `loadUrl` 等 WebView 首次布局完成、宽度大于 0 后才执行（`doOnLayout` + 标记），
 * 避免 0 宽视口把页面按错误视口渲染并一直保持；`hotnews_diag.txt` 额外记录实际 UA 与布局宽高。
 */
class HotNewsDetailActivity : ComponentActivity() {

    private var url: String = ""
    private var title: String = ""
    private var itemId: String = ""
    private var sourceName: String = ""

    /** 收藏状态由 Compose 观察：切换后图标立刻从 outline 变实心。 */
    private var favorite by mutableStateOf(false)

    /** WebView 实际 UA 与首次有效布局尺寸：落进诊断文件，用于确认「渲染视口」是否正常。 */
    private var diagUa: String = ""
    private var diagViewport: String = ""

    /** 首次布局诊断只写一次，避免后续布局把 onPageFinished 写下的 href/sheets/scripts 冲掉。 */
    private var layoutDiagWritten = false

    /** 当前页证据：onPageStarted 清空，onPageFinished 的 JS 回填。 */
    private var diagHref: String = ""
    private var diagSheets: String = ""
    private var diagScripts: String = ""
    private var diagReady: String = ""
    private var diagBodyLen: String = ""
    private var diagH1: String = ""
    private var diagJsErrors: String = ""
    private var diagError: String = ""

    /** 页面内视口指标（[VIEWPORT_SCRIPT] 回传的 JSON 字符串）。 */
    private var diagViewportJs: String = ""

    /** WebChromeClient 的 console 行；每次导航（onPageStarted）清空。 */
    private val diagConsole = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        url = intent.getStringExtra(EXTRA_URL).orEmpty().let { raw ->
            // 明文 http 会被系统拦（ERR_CLEARTEXT_NOT_PERMITTED），能升就升 https。
            if (raw.startsWith("http://")) "https://" + raw.removePrefix("http://") else raw
        }
        title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { url }
        itemId = intent.getStringExtra(EXTRA_ID).orEmpty()
        sourceName = intent.getStringExtra(EXTRA_SOURCE).orEmpty()

        // 画到系统栏下方，insets 交给顶栏 / 底栏各自处理。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        favorite = HotNewsPrefs.isFavorite(this, currentItem().id)

        // 进页面先落一条：adb 拿不到日志时，至少能确认「谁被打开了、透传的标题对不对」。
        diagError = if (url.isBlank()) "blank url" else ""
        writeDiag(pageTitle = title)

        setContent {
            HotNewsDetailContent(
                url = url,
                title = title,
                favorite = favorite,
                onBack = { finish() },
                onClose = { finish() },
                onToggleFavorite = {
                    favorite = HotNewsPrefs.toggleFavorite(this, currentItem())
                },
                onCopy = { copyLink() },
                onShare = { shareLink() },
                onOpenInBrowser = { openInBrowser() },
                onOpenExternalUrl = { uri -> openExternal(uri) },
                onPageLoaded = { view -> capturePageDiagnostics(view) },
                onPageError = { message ->
                    diagError = message
                    writeDiag(pageTitle = title)
                },
                onWebViewLaidOut = { view -> handleWebViewLaidOut(view) },
                onWebPageStarted = { _ ->
                    // 每次导航清空上一页证据，不做 onPageStarted 脚本注入以免干扰页面水合。
                    resetDiagForNavigation()
                    writeDiag(pageTitle = title)
                },
                onWebConsoleMessage = { msg ->
                    appendConsole(
                        "${msg.messageLevel().name} | ${msg.message().orEmpty()} | " +
                            "${msg.sourceId().orEmpty()}:${msg.lineNumber()}",
                    )
                },
            )
        }
    }

    /**
     * 诊断覆盖写 [DIAG_FILE]：基础信息 + 当前页证据 + `error=` 行 + `console:` 段。
     *
     * 所有调用都归到主线程（WebChromeClient 的 console 可能来自别的线程）；
     * 没有 logcat 时这是唯一的证据来源，所以写失败也必须留下 [Log.e] 痕迹。
     */
    private fun writeDiag(pageTitle: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread { writeDiag(pageTitle) }
            return
        }
        val text = buildString {
            append("url=").append(url).append('\n')
            append("title=").append(pageTitle).append('\n')
            append("ua=").append(diagUa).append('\n')
            append("viewport=").append(diagViewport).append('\n')
            append("viewportjs=").append(diagViewportJs).append('\n')
            append("href=").append(diagHref).append('\n')
            append("sheets=").append(diagSheets).append('\n')
            append("scripts=").append(diagScripts).append('\n')
            append("ready=").append(diagReady).append('\n')
            append("bodyLen=").append(diagBodyLen).append('\n')
            append("h1=").append(diagH1).append('\n')
            append("err=").append(diagJsErrors).append('\n')
            append("error=").append(diagError).append('\n')
            append("console:").append('\n')
            diagConsole.lineSequence().filter { it.isNotEmpty() }.forEach { line ->
                append(line).append('\n')
            }
        }
        runCatching {
            File(filesDir, DIAG_FILE).writeText(text)
        }.onFailure {
            Log.e(TAG, "diag write failed: ${it.message}")
        }
    }

    /** 每次导航（onPageStarted）清空上一页证据；ua / viewport 保留，console 段重新开始。 */
    private fun resetDiagForNavigation() {
        diagHref = ""
        diagSheets = ""
        diagScripts = ""
        diagReady = ""
        diagBodyLen = ""
        diagH1 = ""
        diagJsErrors = ""
        diagError = ""
        diagViewportJs = ""
        diagConsole.setLength(0)
    }

    /** 追加一行 console 证据；WebChromeClient 回调可能不在主线程，统一回主线程写。 */
    private fun appendConsole(line: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread { appendConsole(line) }
            return
        }
        diagConsole.append(oneLine(line, 600)).append('\n')
        writeDiag(pageTitle = title)
    }

    /** 诊断是逐行文本：把换行压平并限长，避免一条长错误把后续行挤乱。 */
    private fun oneLine(value: String, maxLength: Int): String =
        value.replace('\n', ' ').replace('\r', ' ').take(maxLength)

    /**
     * WebView 布局完成回调：记录实际 `userAgentString` 与布局宽高，首次有效布局后落一次诊断。
     *
     * 只记录不加载；加载在 [HotNewsDetailContent] 的 `doOnLayout` 里，等宽度大于 0 才执行，
     * 避免 0 宽时加载把页面按错误视口渲染并一直保持（B 站花屏的排查点）。
     */
    private fun handleWebViewLaidOut(view: WebView) {
        diagUa = view.settings.userAgentString.orEmpty()
        diagViewport = "${view.width}x${view.height}"
        if (layoutDiagWritten) return
        layoutDiagWritten = true
        Log.e(TAG, "layout ${view.width}x${view.height} ua=$diagUa")
        writeDiag(pageTitle = title)
    }

    /** `onPageFinished`：先落基础信息，再向页面要 href / 脚本 / 早捕错误后整段重写。 */
    private fun capturePageDiagnostics(view: WebView) {
        val pageTitle = view.title.orEmpty()
        Log.e(TAG, "finished url=${view.url} title=$pageTitle")
        writeDiag(pageTitle = pageTitle)
        view.evaluateJavascript(DIAG_SCRIPT) { raw ->
            val page = parseDiagPayload(raw)
            diagHref = page.href
            diagSheets = page.sheets
            diagScripts = page.scripts
            diagReady = page.ready
            diagBodyLen = page.bodyLen
            diagH1 = oneLine("${page.h1} (htmlFs=${page.htmlFs}, bodyH=${page.bodyH}, vsDisp=${page.vsDisp}, h1Top=${page.h1Top}, h1H=${page.h1H})", 260)
            diagJsErrors = oneLine(page.errors, 4000)
            Log.e(
                TAG,
                "diag href=${page.href} sheets=${page.sheets} scripts=${page.scripts} " +
                    "ready=${page.ready} bodyLen=${page.bodyLen} err=${page.errors}",
            )
            writeDiag(pageTitle = view.title.orEmpty())
        }
        // 页面内视口：独立再取一次，避免把判断视口失真的字段混进上面的结构。
        view.evaluateJavascript(VIEWPORT_SCRIPT) { raw ->
            diagViewportJs = if (raw.isNullOrBlank() || raw == "null") {
                ""
            } else {
                val decoded = runCatching {
                    (JSONTokener(raw).nextValue() as? String).orEmpty()
                }.getOrElse { "" }
                oneLine(decoded, 400)
            }
            Log.e(TAG, "viewportjs=$diagViewportJs")
            writeDiag(pageTitle = view.title.orEmpty())
        }
    }

    /** JS 回传的页面证据；缺字段一律空串。 */
    private data class PageDiag(
        val href: String = "",
        val sheets: String = "",
        val scripts: String = "",
        val ready: String = "",
        val bodyLen: String = "",
        val h1: String = "",
        val htmlFs: String = "",
        val bodyH: String = "",
        val vsDisp: String = "",
        val h1Top: String = "",
        val h1H: String = "",
        val errors: String = "",
    )

    /**
     * 解 `evaluateJavascript` 的回传：外层是 JSON 字符串字面量（其中才是页面返回的对象），
     * 拿不到或不是预期结构时返回空 [PageDiag]，不抛给 WebView 线程。
     */
    private fun parseDiagPayload(raw: String?): PageDiag {
        if (raw.isNullOrBlank() || raw == "null") return PageDiag()
        return runCatching {
            val decoded = (JSONTokener(raw).nextValue() as? String).orEmpty()
            val json = JSONObject(decoded)
            val errors = json.optJSONArray("err")?.let { array ->
                (0 until array.length()).joinToString(" | ") { index -> array.optString(index) }
            }.orEmpty()
            PageDiag(
                href = json.optString("href"),
                sheets = json.optString("sheets"),
                scripts = json.optString("scripts"),
                ready = json.optString("ready"),
                bodyLen = json.optString("bodyLen"),
                h1 = json.optString("h1"),
                htmlFs = json.optString("htmlFs"),
                bodyH = json.optString("bodyH"),
                vsDisp = json.optString("vsDisp"),
                h1Top = json.optString("h1Top"),
                h1H = json.optString("h1H"),
                errors = errors,
            )
        }.getOrElse { PageDiag() }
    }

    private fun currentItem(): HotItem = HotItem(
        id = itemId.ifBlank { url },
        title = title.ifBlank { url },
        url = url,
        sourceId = "",
        sourceName = sourceName,
        rank = 0,
    )

    /** 非 http(s) 的 scheme 一律交给系统；没人接就静默失败，不影响 WebView。 */
    private fun openExternal(uri: Uri) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }

    private fun copyLink() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("hot_news", url))
        Toast.makeText(this, getString(R.string.hot_news_detail_copied), Toast.LENGTH_SHORT).show()
    }

    private fun shareLink() {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching {
            startActivity(Intent.createChooser(share, getString(R.string.hot_news_detail_share)))
        }
    }

    private fun openInBrowser() {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ID = "extra_id"
        const val EXTRA_SOURCE = "extra_source"

        fun intent(context: Context, item: HotItem): Intent =
            Intent(context, HotNewsDetailActivity::class.java).apply {
                putExtra(EXTRA_URL, item.url)
                putExtra(EXTRA_TITLE, item.title)
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_SOURCE, item.sourceName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }
}

/** 白底详情页：全屏 WebView 之上浮着玻璃顶栏与六等分悬浮操作栏。 */
@Composable
private fun HotNewsDetailContent(
    url: String,
    title: String,
    favorite: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onOpenExternalUrl: (Uri) -> Unit,
    onPageLoaded: (WebView) -> Unit,
    onPageError: (String) -> Unit,
    onWebViewLaidOut: (WebView) -> Unit,
    onWebPageStarted: (WebView) -> Unit,
    onWebConsoleMessage: (ConsoleMessage) -> Unit,
) {
    // WebView 只在 AndroidView 的 factory 里创建一次；这里只保存引用给刷新 / 销毁用。
    var webView by remember { mutableStateOf<WebView?>(null) }
    val activeWebView = webView

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        // 第一层：WebView 铺满整屏（edge-to-edge），不套 layerBackdrop 离屏录制（防止视频/硬件层花屏）。
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { context ->
                    createConfiguredAppWebView(context).apply {
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val uri = request.url
                                val scheme = uri.scheme.orEmpty()
                                // 明文 http 会被系统拦（ERR_CLEARTEXT_NOT_PERMITTED）：站点自身
                                // 把我们重定向到 http 时，就地升级成 https 再加载，别交还 WebView。
                                if (scheme.equals("http", ignoreCase = true)) {
                                    val upgraded = "https://" + uri.toString().removePrefix("http://")
                                    view.loadUrl(upgraded)
                                    return true
                                }
                                if (scheme.equals("https", ignoreCase = true)) {
                                    return false
                                }
                                // bilibili:// 等自定义 scheme：直接交系统 Intent。
                                onOpenExternalUrl(uri)
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                onWebPageStarted(view)
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                onPageLoaded(view)
                            }

                            // 只记主框架错误：子资源失败（图片 / 统计脚本）量太大，且有噪音。
                            override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError,
                            ) {
                                if (!request.isForMainFrame) return
                                val message = "url=${request.url} code=${error.errorCode} " +
                                    "desc=${error.description}"
                                Log.d(TAG, "error $message")
                                onPageError(message)
                            }

                            override fun onReceivedHttpError(
                                view: WebView,
                                request: WebResourceRequest,
                                errorResponse: WebResourceResponse,
                            ) {
                                if (!request.isForMainFrame) return
                                val message = "url=${request.url} status=${errorResponse.statusCode}"
                                Log.d(TAG, "http error $message")
                                onPageError(message)
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                onWebConsoleMessage(msg)
                                return true
                            }
                        }
                        setBackgroundColor(android.graphics.Color.WHITE)
                        if (url.isNotBlank()) {
                            prepareAndLoadUrl(url) {
                                onWebViewLaidOut(this)
                                Log.e(TAG, "load url=$url size=${width}x$height")
                            }
                        }
                    }.also { webView = it }
                },
                // update 里不做任何加载 / 配置，避免每次重组重建页面。
                update = { },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 第二层：两个悬浮条，只覆盖、不占位。
        AdaptiveTopAppBar(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            // 玻璃顶栏内部已按 `systemBars.top` 做 statusBarsPadding，这里只再补 4dp；
            // 24dp 返回图标与标题同一行居中（GlassIconButton 提供同一套胶囊底）。
            contentModifier = Modifier.padding(top = 4.dp),
            title = title,
            backdrop = null,
            expandable = false,
            // WebView 内容永远铺在栏下，材质常驻，不随「是否滚动」闪进闪出。
            contentUnderBar = true,
            navigationIcon = {
                GlassIconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_navigate_back),
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
        )

        DetailToolbar(
            favorite = favorite,
            onClose = onClose,
            onRefresh = { activeWebView?.reload() },
            onToggleFavorite = onToggleFavorite,
            onCopy = onCopy,
            onShare = onShare,
            onOpenInBrowser = onOpenInBrowser,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    DisposableEffect(activeWebView) {
        onDispose {
            activeWebView?.let { view ->
                view.stopLoading()
                view.destroy()
            }
        }
    }
}

/**
 * 悬浮操作栏：Miuix [FloatingToolbar]，**真正浮在 WebView 之上**（不占页面高度）。
 *
 * 几何：左右外距 16dp、底距 `navigationBars + 12dp`、圆角 20dp；背景是半透明的 surface，
 * 底下的网页内容会透出来，四周不存在挡住页面的白板。内容区固定 56dp，
 * 六个 item 等宽（outlined 图标 + 9sp 小字）。
 */
@Composable
private fun DetailToolbar(
    favorite: Boolean,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingToolbar(
        modifier = modifier
            .fillMaxWidth()
            // 先吃掉导航栏 inset，再交给 outSidePadding 补 12dp：底边距 = navigationBars + 12dp。
            .navigationBarsPadding(),
        color = MiuixTheme.colorScheme.surface.copy(alpha = 0.78f),
        cornerRadius = 20.dp,
        outSidePadding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 12.dp),
        shadowElevation = 8.dp,
        showDivider = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DetailAction(
                icon = Icons.Outlined.Close,
                label = stringResource(R.string.hot_news_detail_close),
                onClick = onClose,
                modifier = Modifier.weight(1f),
            )
            DetailAction(
                icon = Icons.Outlined.Refresh,
                label = stringResource(R.string.hot_news_detail_refresh),
                onClick = onRefresh,
                modifier = Modifier.weight(1f),
            )
            DetailAction(
                icon = if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                label = stringResource(
                    if (favorite) R.string.hot_news_detail_favorited else R.string.hot_news_detail_favorite,
                ),
                onClick = onToggleFavorite,
                modifier = Modifier.weight(1f),
            )
            DetailAction(
                icon = Icons.Outlined.ContentCopy,
                label = stringResource(R.string.hot_news_detail_copy),
                onClick = onCopy,
                modifier = Modifier.weight(1f),
            )
            DetailAction(
                icon = Icons.Outlined.Share,
                label = stringResource(R.string.hot_news_detail_share),
                onClick = onShare,
                modifier = Modifier.weight(1f),
            )
            DetailAction(
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                label = stringResource(R.string.hot_news_detail_browser),
                onClick = onOpenInBrowser,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 操作栏的一格：22dp 线性图标 + 9sp 小字，六格等宽。 */
@Composable
private fun DetailAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.Black,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.Black,
            fontSize = 9.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
