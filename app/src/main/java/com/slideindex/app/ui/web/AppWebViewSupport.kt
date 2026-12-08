package com.slideindex.app.ui.web

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView

/**
 * 以图搜图面板与热点资讯内置详情页共用的 `WebView` 工厂。
 *
 * 对齐 `FloatBallImageSearchPanel` 已验证稳定的硬件层、混合内容、Cookie 与宽视口配置。
 */
fun createConfiguredAppWebView(
    context: Context,
    userAgent: String = WebSettings.getDefaultUserAgent(context),
    supportMultipleWindows: Boolean = false,
): WebView = WebView(context).apply {
    setLayerType(View.LAYER_TYPE_HARDWARE, null)
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    settings.userAgentString = userAgent
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = true
        allowContentAccess = true
        loadsImagesAutomatically = true
        javaScriptCanOpenWindowsAutomatically = true
        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        setSupportMultipleWindows(supportMultipleWindows)
        cacheMode = WebSettings.LOAD_DEFAULT
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

/**
 * 严格等待 `WebView` 拥有非零宽高后再执行加载（与 `FloatBallImageSearchPanel` 同一时序），
 * 避免 0x0 尺寸下加载页面导致移动端 H5 计算视口或播放器容器塌陷。
 */
fun WebView.runAfterLayout(action: WebView.() -> Unit) {
    post {
        if (width > 0 && height > 0) {
            action()
        } else {
            viewTreeObserver.addOnGlobalLayoutListener(
                object : ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        if (width <= 0 || height <= 0) return
                        viewTreeObserver.removeOnGlobalLayoutListener(this)
                        action()
                    }
                },
            )
        }
    }
}

/** 在有效布局尺寸就绪后恢复生命周期、刷入 Cookie 并加载目标 URL。 */
fun WebView.prepareAndLoadUrl(
    url: String,
    onBeforeLoad: WebView.() -> Unit = {},
) {
    runAfterLayout {
        stopLoading()
        onBeforeLoad()
        onResume()
        CookieManager.getInstance().flush()
        loadUrl(url)
    }
}
