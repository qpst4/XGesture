package com.slideindex.app.widget.component.imagesearch

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 伴随式识图 WebView：
 * - 回灌 Google 上传返回的 Cookies；
 * - 注入 `WEBVIEW_CLEANSE_JS`（隐藏搜索框与导航）和 `WEBVIEW_ENABLE_ZOOM_JS`；
 * - 页面加载完成后 400ms 起每 600ms 轮询 `WEBVIEW_DOM_EXTRACT_JS`（最多 90 次）回传给 [ImageSearchSessionBus]。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CompanionSearchWebView(
    url: String,
    provider: WebImageSearchProvider,
    cookies: List<String>,
    enableDomExtraction: Boolean,
    modifier: Modifier = Modifier,
) {
    val latestProvider by rememberUpdatedState(provider)
    val latestExtract by rememberUpdatedState(enableDomExtraction)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var pollRunnable: Runnable? = remember { null }

    DisposableEffect(Unit) {
        onDispose {
            pollRunnable?.let(mainHandler::removeCallbacks)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    textZoom = 100
                    userAgentString = WebImageSearchClient.WEBVIEW_USER_AGENT
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        if (newProgress == 100 && view != null) {
                            view.evaluateJavascript(WebImageSearchClient.WEBVIEW_ENABLE_ZOOM_JS, null)
                        }
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(
                        view: WebView?,
                        pageUrl: String?,
                        favicon: android.graphics.Bitmap?,
                    ) {
                        pollRunnable?.let(mainHandler::removeCallbacks)
                        view?.evaluateJavascript(WebImageSearchClient.WEBVIEW_ENABLE_ZOOM_JS, null)
                    }

                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                        if (view == null) return
                        view.evaluateJavascript(WebImageSearchClient.WEBVIEW_CLEANSE_JS, null)
                        view.evaluateJavascript(WebImageSearchClient.WEBVIEW_ENABLE_ZOOM_JS, null)
                        if (!latestExtract) return

                        pollRunnable?.let(mainHandler::removeCallbacks)
                        var attempt = 0
                        val task = object : Runnable {
                            override fun run() {
                                if (!latestExtract) return
                                view.evaluateJavascript(WebImageSearchClient.WEBVIEW_DOM_EXTRACT_JS) { raw ->
                                    val items = WebImageSearchClient.parseWebViewExtractedJson(raw.orEmpty())
                                    if (items.isNotEmpty()) {
                                        ImageSearchSessionBus.onWebViewDomExtracted(
                                            provider = latestProvider,
                                            rawJson = raw.orEmpty(),
                                        )
                                    } else if (attempt < 90) {
                                        attempt++
                                        mainHandler.postDelayed(this, 600L)
                                    } else {
                                        Log.i(
                                            WebImageSearchClient.TRACE_TAG,
                                            "DOM 抽取超时放弃 provider=${latestProvider.id}", // i18n-ignore
                                        )
                                    }
                                }
                            }
                        }
                        pollRunnable = task
                        mainHandler.postDelayed(task, 400L)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val target = request?.url ?: return false
                        val scheme = target.scheme.orEmpty().lowercase()
                        if (scheme == "http" || scheme == "https") return false
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, target).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            ctx.startActivity(intent)
                        }
                        return true
                    }
                }

                if (url.isNotBlank()) {
                    tag = url
                    applyGoogleCookies(this, cookies)
                    loadUrl(url)
                }
            }
        },
        update = { webView ->
            if (url.isNotBlank() && webView.tag != url) {
                webView.tag = url
                applyGoogleCookies(webView, cookies)
                webView.loadUrl(url)
            }
        },
    )
}

private fun applyGoogleCookies(webView: WebView, cookies: List<String>) {
    if (cookies.isEmpty()) return
    runCatching {
        val manager = CookieManager.getInstance()
        manager.setAcceptCookie(true)
        manager.setAcceptThirdPartyCookies(webView, true)
        for (cookie in cookies) {
            manager.setCookie("https://www.google.com", cookie)
        }
        manager.flush()
    }
}
