package com.slideindex.app.widget.component.imagesearch

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * 以图搜图全局会话总线（单例状态机）。
 *
 * 负责维护待搜原图、各 provider 请求状态、API 与 WebView DOM 抽取结果分离存储，
 * 并通过单调递增 [requestCounter] 丢弃迟到响应。
 */
object ImageSearchSessionBus {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val requestCounter = AtomicLong(0L)

    private val _state = MutableStateFlow(ImageSearchSessionState())
    val state: StateFlow<ImageSearchSessionState> = _state.asStateFlow()

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    fun submitBitmap(
        bitmap: Bitmap,
        preferredProvider: WebImageSearchProvider? = null,
    ) {
        if (bitmap.isRecycled) return
        val copy = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) ?: bitmap
        val requestId = requestCounter.incrementAndGet()
        val settings = _state.value.sourceSettings
        val resolvedProvider = resolveProvider(
            preferred = preferredProvider ?: _state.value.activeProvider,
            settings = settings,
        )

        scope.launch {
            val jpegBytes = withContext(Dispatchers.IO) {
                WebImageSearchClient.encodeBitmapToJpeg(copy)
            }
            if (requestCounter.get() != requestId) return@launch
            _state.update {
                ImageSearchSessionState(
                    requestId = requestId,
                    sourceBitmap = copy,
                    jpegBytes = jpegBytes,
                    activeProvider = resolvedProvider,
                    loadingProviders = emptySet(),
                    responses = emptyMap(),
                    webViewExtractedItems = emptyMap(),
                    webViewExtractedTags = emptyMap(),
                    viewMode = ImageSearchViewMode.CARDS,
                    sourceSettings = settings,
                    activeTabIds = ImageSearchSessionState.defaultTabIds(),
                )
            }
            ensureProviderLoaded(resolvedProvider)
        }
    }

    fun submitUri(
        context: Context,
        uri: Uri,
        preferredProvider: WebImageSearchProvider? = null,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                WebImageSearchClient.decodeUriToBitmap(appContext, uri)
            } ?: return@launch
            submitBitmap(bitmap, preferredProvider)
        }
    }

    fun launchOverlay(
        context: Context,
        uri: Uri,
        preferredProvider: WebImageSearchProvider? = null,
    ) {
        submitUri(context, uri, preferredProvider)
        ImageSearchFloatOverlayWindow.show(context)
    }

    fun selectProvider(provider: WebImageSearchProvider) {
        val cur = _state.value
        val resolved = resolveProvider(provider, cur.sourceSettings)
        _state.update { it.copy(activeProvider = resolved) }
        val updated = _state.value
        val resp = updated.responses[resolved]
        val shouldLoad = resp == null || (resp.items.isEmpty() && resp.webFallbackUrl.isBlank())
        if (shouldLoad && updated.jpegBytes != null) {
            ensureProviderLoaded(resolved)
        }
    }

    fun selectTab(provider: WebImageSearchProvider, tabId: String) {
        val cur = _state.value
        val nextTabIds = cur.activeTabIds.toMutableMap().apply {
            put(provider.id, tabId)
        }
        val nextExtractedItems = cur.webViewExtractedItems.toMutableMap().apply {
            remove(provider)
        }
        val nextExtractedTags = cur.webViewExtractedTags.toMutableMap().apply {
            remove(provider)
        }
        val tab = provider.tabs().firstOrNull { it.id == tabId }
        val nextResponses = cur.responses.toMutableMap()
        val existingResp = nextResponses[provider]
        if (existingResp != null && provider == WebImageSearchProvider.GOOGLE && existingResp.webFallbackUrl.isNotBlank()) {
            nextResponses[provider] = existingResp.copy(
                webFallbackUrl = WebImageSearchClient.googleTabUrl(existingResp.webFallbackUrl, tab?.udm),
            )
        }
        val nextViewMode = if (tab?.opensWebView == true) {
            ImageSearchViewMode.WEB
        } else {
            cur.viewMode
        }
        _state.update {
            it.copy(
                activeTabIds = nextTabIds,
                webViewExtractedItems = nextExtractedItems,
                webViewExtractedTags = nextExtractedTags,
                responses = nextResponses,
                viewMode = nextViewMode,
            )
        }
    }

    fun setViewMode(mode: ImageSearchViewMode) {
        _state.update { it.copy(viewMode = mode) }
    }

    fun retryCurrentProvider() {
        val cur = _state.value
        val provider = cur.activeProvider
        _state.update {
            it.copy(
                responses = it.responses - provider,
                webViewExtractedItems = it.webViewExtractedItems - provider,
                webViewExtractedTags = it.webViewExtractedTags - provider,
            )
        }
        ensureProviderLoaded(provider)
    }

    fun ensureProviderLoaded(provider: WebImageSearchProvider) {
        val snapshot = _state.value
        val jpegBytes = snapshot.jpegBytes ?: return
        val sourceBitmap = snapshot.sourceBitmap ?: return
        if (provider in snapshot.loadingProviders) return

        val requestId = snapshot.requestId
        val tabId = snapshot.activeTabIds[provider.id]
        _state.update { it.copy(loadingProviders = it.loadingProviders + provider) }

        scope.launch {
            val response = runCatching {
                WebImageSearchClient.search(
                    provider = provider,
                    jpegBytes = jpegBytes,
                    imageWidth = sourceBitmap.width,
                    imageHeight = sourceBitmap.height,
                    tabId = tabId,
                )
            }.getOrElse { error ->
                val detail = error.message?.takeIf { it.isNotBlank() } ?: "Network error"
                ImageSearchResponse(
                    provider = provider,
                    errorMessage = "Image search failed: $detail",
                )
            }

            if (_state.value.requestId != requestId) return@launch
            _state.update { state ->
                state.copy(
                    loadingProviders = state.loadingProviders - provider,
                    responses = state.responses + (provider to response),
                )
            }
        }
    }

    fun onWebViewDomExtracted(provider: WebImageSearchProvider, rawJson: String) {
        Log.i(
            WebImageSearchClient.TRACE_TAG,
            "DOM 抽取回传 provider=${provider.id} len=${rawJson.length}", // i18n-ignore
        )
        if (rawJson.isBlank()) return
        val requestId = _state.value.requestId
        scope.launch {
            val items = withContext(Dispatchers.Default) {
                WebImageSearchClient.parseWebViewExtractedJson(rawJson)
            }
            Log.i(
                WebImageSearchClient.TRACE_TAG,
                "DOM 解析完成 provider=${provider.id} items=${items.size}", // i18n-ignore
            )
            if (items.isEmpty() || _state.value.requestId != requestId) return@launch
            _state.update { state ->
                state.copy(
                    webViewExtractedItems = state.webViewExtractedItems + (provider to items),
                )
            }
        }
    }

    fun configureSources(settings: ImageSearchSourceSettings) {
        _state.update { state ->
            val resolvedActive = resolveProvider(state.activeProvider, settings)
            state.copy(
                sourceSettings = settings,
                activeProvider = resolvedActive,
            )
        }
    }

    fun clearSession() {
        requestCounter.incrementAndGet()
        _state.update {
            ImageSearchSessionState(sourceSettings = it.sourceSettings)
        }
    }

    fun captureScreenForSearch(
        context: Context,
        onBeforeCapture: () -> Unit,
        onAfterCapture: () -> Unit,
    ) {
        scope.launch {
            ImageSearchPlatformActions.captureScreenForSearch(
                context = context,
                onBeforeCapture = onBeforeCapture,
                onAfterCapture = onAfterCapture,
            )
        }
    }

    suspend fun loadNetworkBitmapCached(url: String): Bitmap? {
        if (url.isBlank()) return null
        bitmapCache.get(url)?.takeIf { !it.isRecycled }?.let { return it }
        val loaded = WebImageSearchClient.loadNetworkBitmap(url) ?: return null
        bitmapCache.put(url, loaded)
        return loaded
    }

    private fun resolveProvider(
        preferred: WebImageSearchProvider,
        settings: ImageSearchSourceSettings,
    ): WebImageSearchProvider {
        return if (preferred in settings.enabledProviders) preferred else settings.defaultProvider
    }
}
