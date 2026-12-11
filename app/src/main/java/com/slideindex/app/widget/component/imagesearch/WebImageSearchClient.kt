package com.slideindex.app.widget.component.imagesearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Html
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * 搜狗 / Yandex / Google Lens 三家以图搜图协议客户端与 WebView 脚本集。
 */
object WebImageSearchClient {

    private const val TAG = "WebImageSearch"
    const val TRACE_TAG = "ImageSearchTrace"

    const val DEFAULT_SOGOU_TOKEN = "3dd0f65bb848429af2df7af5f393da34"
    const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val WEBVIEW_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private const val JPEG_QUALITY = 85
    private const val MAX_IMAGE_DIMENSION = 1200

    /**
     * 净化结果页：隐藏顶部导航栏、搜索框与页脚，并清零 body 上边距。
     */
    const val WEBVIEW_CLEANSE_JS = """
        (function() {
          try {
            var styleId = '__fw_cleanse_style';
            if (!document.getElementById(styleId)) {
              var style = document.createElement('style');
              style.id = styleId;
              style.textContent = 'header,footer,#searchform,#gb,.sfbg,.appbar,#top_nav,.search-header,.b-head,.serp-header,.cbir-intent,.ris-header,.top-bar,[role="navigation"],[role="banner"]{display:none !important;} body{padding-top:0 !important;margin-top:0 !important;}';
              (document.head || document.documentElement).appendChild(style);
            }
          } catch (e) {}
        })();
    """

    /**
     * 解锁 WebView 双指缩放。
     */
    const val WEBVIEW_ENABLE_ZOOM_JS = """
        (function() {
          try {
            var meta = document.querySelector('meta[name="viewport"]');
            if (!meta) {
              meta = document.createElement('meta');
              meta.name = 'viewport';
              (document.head || document.documentElement).appendChild(meta);
            }
            var parts = (meta.getAttribute('content') || '')
              .split(',')
              .map(function(s) { return s.trim(); })
              .filter(function(s) {
                return s && !/^((initial|minimum|maximum)-scale|user-scalable)=/i.test(s);
              });
            parts.push('maximum-scale=5');
            parts.push('user-scalable=yes');
            meta.setAttribute('content', parts.join(', '));
          } catch (e) {}
        })();
    """

    /**
     * 从 Google Lens 结果页抽取相似图卡片（上限 60 条，按 thumbUrl 去重）。
     */
    const val WEBVIEW_DOM_EXTRACT_JS = """
        (function() {
          try {
            var results = [];
            var seenThumbs = {};
            function realSrc(img) {
              if (!img) return '';
              var cand = img.currentSrc || img.getAttribute('src') || img.getAttribute('data-src') ||
                img.getAttribute('data-iurl') || img.getAttribute('data-ou') || img.getAttribute('data-lpage') || '';
              if (!cand || cand.indexOf('data:') === 0) return '';
              return cand;
            }
            function isBadLink(href, text) {
              if (!href || href.indexOf('http') !== 0) return true;
              if (/accounts\.google\.com|policies\.google\.com|support\.google\.com/i.test(href)) return true;
              if (text && /^(更多来源|全部来源|See more|All sources)$/i.test(text.trim())) return true;
              return false;
            }
            function pushResult(thumb, page, title, domain, w, h) {
              if (!thumb || !page || seenThumbs[thumb] || results.length >= 60) return;
              seenThumbs[thumb] = true;
              results.push({
                thumbUrl: thumb,
                originalUrl: thumb,
                pageUrl: page,
                title: title || '',
                domain: domain || '',
                width: w || 0,
                height: h || 0
              });
            }
            var imgs = document.querySelectorAll('img');
            for (var i = 0; i < imgs.length && results.length < 60; i++) {
              var img = imgs[i];
              var src = realSrc(img);
              if (!src) continue;
              if (/favicon/i.test(src)) continue;
              var rect = img.getBoundingClientRect ? img.getBoundingClientRect() : { width: 0, height: 0 };
              var w = Math.round(rect.width || img.naturalWidth || 0);
              var h = Math.round(rect.height || img.naturalHeight || 0);
              var isLensThumb = /(encrypted-tbn|gstatic\.com\/images|googleusercontent\.com)/i.test(src);
              if (!isLensThumb && (w < 48 || h < 48)) continue;
              var node = img;
              var link = null;
              for (var step = 0; step < 12 && node; step++) {
                if (node.tagName === 'A' && node.getAttribute('href')) {
                  link = node;
                  break;
                }
                node = node.parentElement;
              }
              if (!link) continue;
              var href = link.href || link.getAttribute('href') || '';
              var rawText = (link.innerText || img.alt || '').trim();
              if (isBadLink(href, rawText)) continue;
              var lines = rawText.split(/\n+/).map(function(s) { return s.trim(); }).filter(Boolean);
              var domain = lines.length >= 2 ? lines[0] : '';
              var title = lines.length >= 2 ? lines.slice(1).join(' ') : (lines[0] || '');
              pushResult(src, href, title, domain, w, h);
            }
            return JSON.stringify(results);
          } catch (e) {
            return '[]';
          }
        })();
    """

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val noRedirectClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val sogouTokenPattern = Pattern.compile("\"uploadToken\"\\s*:\\s*\"([^\"]+)\"")
    private val sogouUuidPattern = Pattern.compile("\"uuid\"\\s*:\\s*\"([^\"]+)\"")
    private val googleResultUrlPattern =
        Pattern.compile("https://(?:www|lens)\\.google\\.com/(?:search|uploadbyurl)\\?[^\\s\"'<>\\\\]+")
    private val yandexDataStatePattern = Pattern.compile("data-state=\"([^\"]{2000,})\"")

    fun encodeBitmapToJpeg(bitmap: Bitmap): ByteArray {
        val scaled = scaleBitmapIfNeeded(bitmap, MAX_IMAGE_DIMENSION)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return out.toByteArray()
    }

    fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int = MAX_IMAGE_DIMENSION): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDim || maxSide <= 0) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    suspend fun search(
        provider: WebImageSearchProvider,
        jpegBytes: ByteArray,
        imageWidth: Int,
        imageHeight: Int,
        tabId: String? = null,
    ): ImageSearchResponse = withContext(Dispatchers.IO) {
        when (provider) {
            WebImageSearchProvider.SOGOU -> searchSogou(jpegBytes)
            WebImageSearchProvider.YANDEX -> searchYandex(jpegBytes)
            WebImageSearchProvider.GOOGLE -> searchGoogle(jpegBytes, imageWidth, imageHeight, tabId)
        }
    }

    suspend fun loadNetworkBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_CHROME_UA)
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bytes = response.body?.bytes() ?: return@use null
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sampleSize = 1
                while (opts.outWidth / sampleSize > 2048 || opts.outHeight / sampleSize > 2048) {
                    sampleSize *= 2
                }
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    },
                )
            }
        }.getOrNull()
    }

    fun decodeUriToBitmap(context: Context, uri: Uri, maxDim: Int = 2048): Bitmap? {
        return runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    },
                )
            }
        }.getOrNull()
    }

    private fun searchSogou(jpegBytes: ByteArray): ImageSearchResponse {
        var token = DEFAULT_SOGOU_TOKEN
        var uuid = UUID.randomUUID().toString()

        runCatching {
            val homeReq = Request.Builder()
                .url("https://pic.sogou.com/")
                .header("User-Agent", DESKTOP_CHROME_UA)
                .build()
            httpClient.newCall(homeReq).execute().use { resp ->
                val html = resp.body?.string().orEmpty()
                sogouTokenPattern.matcher(html).let { m ->
                    if (m.find()) token = m.group(1).orEmpty().ifBlank { token }
                }
                sogouUuidPattern.matcher(html).let { m ->
                    if (m.find()) uuid = m.group(1).orEmpty().ifBlank { uuid }
                }
            }
        }

        val uploadBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "pic_path",
                "image.jpg",
                jpegBytes.toRequestBody("image/jpeg".toMediaType()),
            )
            .addFormDataPart("token", token)
            .build()

        val uploadUrl = "https://pic.sogou.com/pic/upload_pic.jsp?uuid=${urlEncode(uuid)}"
        val uploadReq = Request.Builder()
            .url(uploadUrl)
            .post(uploadBody)
            .header("User-Agent", DESKTOP_CHROME_UA)
            .header("Referer", "https://pic.sogou.com/")
            .build()

        val uploadedImageUrl = httpClient.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty().trim().trim('"')
            if (!resp.isSuccessful || !raw.startsWith("http")) {
                throw IllegalStateException("Sogou image upload failed (HTTP ${resp.code})")
            }
            raw
        }

        val encodedQuery = urlEncode(uploadedImageUrl)
        val webFallbackUrl = "https://pic.sogou.com/ris?query=$encodedQuery&flag=1&drag=0"
        val items = mutableListOf<ImageSearchResultItem>()
        val seen = HashSet<String>()

        fetchSogouApi(
            url = "https://pic.sogou.com/risapi/pc/sim?query=$encodedQuery&start=0&plevel=-1",
            items = items,
            seen = seen,
        )
        if (items.isEmpty()) {
            fetchSogouApi(
                url = "https://pic.sogou.com/risapi/pc/ris?query=$encodedQuery&start=0&plevel=-1&dm=0",
                items = items,
                seen = seen,
            )
        }

        return ImageSearchResponse(
            provider = WebImageSearchProvider.SOGOU,
            items = items,
            webFallbackUrl = webFallbackUrl,
            uploadedImageUrl = uploadedImageUrl,
            requiresWebViewExtraction = false,
        )
    }

    private fun fetchSogouApi(
        url: String,
        items: MutableList<ImageSearchResultItem>,
        seen: MutableSet<String>,
    ) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_CHROME_UA)
            .header("Referer", "https://pic.sogou.com/")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return
            val body = resp.body?.string().orEmpty()
            parseSogouItemsJson(body, items, seen)
        }
    }

    fun parseSogouItemsJson(
        rawJson: String,
        outItems: MutableList<ImageSearchResultItem>,
        seen: MutableSet<String>,
    ) {
        if (rawJson.isBlank()) return
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        if (root.optInt("status", -1) != 0) return
        val data = root.optJSONObject("data") ?: return
        val array = data.optJSONArray("items") ?: return
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val thumb = obj.optString("thumbUrl").ifBlank { obj.optString("pic_url") }.trim()
            if (thumb.isBlank()) continue
            val original = obj.optString("ori_pic_url")
                .ifBlank { obj.optString("pic_url") }
                .ifBlank { thumb }
                .trim()
            val dedupKey = original.ifBlank { thumb }
            if (!seen.add(dedupKey)) continue

            val page = obj.optString("page_url").ifBlank { original }.trim()
            val rawTitle = obj.optString("title")
                .ifBlank { obj.optString("markedTitle") }
                .ifBlank { obj.optString("content") }
            val domain = extractDomain(page).ifBlank { extractDomain(original) }
            val title = cleanHtmlText(rawTitle).ifBlank { domain }

            val width = obj.optString("width").toIntOrNull() ?: obj.optInt("width", 0)
            val height = obj.optString("height").toIntOrNull() ?: obj.optInt("height", 0)
            val sizeText = obj.optString("size").trim()
            val mfId = obj.optString("mf_id").ifBlank { i.toString() }

            outItems.add(
                ImageSearchResultItem(
                    id = "sg_${outItems.size}_$mfId",
                    thumbUrl = thumb,
                    originalUrl = original,
                    pageUrl = page,
                    title = title,
                    domain = domain,
                    width = width,
                    height = height,
                    sizeText = sizeText,
                ),
            )
        }
    }

    private fun searchYandex(jpegBytes: ByteArray): ImageSearchResponse {
        val uploadBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "upfile",
                "image.jpg",
                jpegBytes.toRequestBody("image/jpeg".toMediaType()),
            )
            .build()

        val uploadUrl =
            "https://yandex.com/images/search?rpt=imageview&format=json&request=${urlEncode("{\"blocks\":[{\"block\":\"b-page_type_search-by-image__link\"}]}")}"
        val uploadReq = Request.Builder()
            .url(uploadUrl)
            .post(uploadBody)
            .header("User-Agent", DESKTOP_CHROME_UA)
            .header("Origin", "https://yandex.com")
            .header("Referer", "https://yandex.com/images/")
            .build()

        var cbirId = ""
        var originalImageUrl = ""
        httpClient.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Yandex upload failed (HTTP ${resp.code})")
            }
            val json = runCatching { JSONObject(raw) }.getOrNull()
                ?: throw IllegalStateException("Yandex returned non-JSON response")
            val blocks = json.optJSONArray("blocks")
            val params = blocks?.optJSONObject(0)?.optJSONObject("params")
            cbirId = params?.optString("cbirId").orEmpty().trim()
            originalImageUrl = params?.optString("originalImageUrl").orEmpty().trim()
        }

        if (cbirId.isBlank()) {
            throw IllegalStateException("Yandex did not return a valid cbirId")
        }

        val resultUrl = "https://yandex.com/images/search?rpt=imageview&cbir_id=${urlEncode(cbirId)}"
        val pageReq = Request.Builder()
            .url(resultUrl)
            .header("User-Agent", DESKTOP_CHROME_UA)
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .build()

        val items = mutableListOf<ImageSearchResultItem>()
        val tags = mutableListOf<String>()
        httpClient.newCall(pageReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Yandex result page request failed (HTTP ${resp.code})")
            }
            val html = resp.body?.string().orEmpty()
            parseYandexHtml(html, items, tags)
        }

        return ImageSearchResponse(
            provider = WebImageSearchProvider.YANDEX,
            bestGuessTags = tags,
            items = items,
            webFallbackUrl = resultUrl,
            uploadedImageUrl = originalImageUrl,
            requiresWebViewExtraction = false,
        )
    }

    fun parseYandexHtml(
        html: String,
        outItems: MutableList<ImageSearchResultItem>,
        outTags: MutableList<String>,
    ) {
        if (html.isBlank()) return
        val matcher = yandexDataStatePattern.matcher(html)
        val siteItems = mutableListOf<ImageSearchResultItem>()
        val simItems = mutableListOf<ImageSearchResultItem>()
        val seenSite = HashSet<String>()
        val seenSim = HashSet<String>()
        val seenTags = HashSet<String>()

        while (matcher.find()) {
            val encoded = matcher.group(1) ?: continue
            if (!encoded.contains("cbirSites") && !encoded.contains("cbirSimilar")) continue
            val unescaped = cleanHtmlEntities(encoded)
            val root = runCatching { JSONObject(unescaped) }.getOrNull() ?: continue
            val initialState = root.optJSONObject("initialState") ?: root

            val tagsArray = initialState.optJSONObject("cbirTags")?.optJSONArray("tags")
            if (tagsArray != null) {
                for (i in 0 until tagsArray.length()) {
                    val text = tagsArray.optJSONObject(i)?.optString("pageText")?.trim().orEmpty()
                    if (text.isNotBlank() && seenTags.add(text)) {
                        outTags.add(text)
                    }
                }
            }

            val sitesArray = initialState.optJSONObject("cbirSites")?.optJSONArray("sites")
            if (sitesArray != null) {
                for (i in 0 until sitesArray.length()) {
                    val site = sitesArray.optJSONObject(i) ?: continue
                    val thumbObj = site.optJSONObject("thumb")
                    val origObj = site.optJSONObject("originalImage")
                    val thumb = normalizeYandexUrl(thumbObj?.optString("url").orEmpty())
                    val original = normalizeYandexUrl(origObj?.optString("url").orEmpty()).ifBlank { thumb }
                    val page = site.optString("url").trim().ifBlank { original }
                    if (thumb.isBlank() || page.isBlank()) continue
                    if (!seenSite.add(original.ifBlank { thumb })) continue

                    val width = origObj?.optInt("width", 0)?.takeIf { it > 0 }
                        ?: thumbObj?.optInt("width", 0) ?: 0
                    val height = origObj?.optInt("height", 0)?.takeIf { it > 0 }
                        ?: thumbObj?.optInt("height", 0) ?: 0
                    val domain = site.optString("domain").trim().ifBlank { extractDomain(page) }
                    val title = cleanHtmlText(site.optString("title")).ifBlank {
                        if (width > 0 && height > 0) "${width}×${height}" else domain
                    }

                    siteItems.add(
                        ImageSearchResultItem(
                            id = "yx_site_${siteItems.size}",
                            thumbUrl = thumb,
                            originalUrl = original,
                            pageUrl = page,
                            title = title,
                            domain = domain,
                            width = width,
                            height = height,
                        ),
                    )
                }
            }

            val simArray = initialState.optJSONObject("cbirSimilar")?.optJSONArray("thumbs")
            if (simArray != null) {
                for (i in 0 until simArray.length()) {
                    val sim = simArray.optJSONObject(i) ?: continue
                    val rawThumb = normalizeYandexUrl(sim.optString("imageUrl").orEmpty())
                    val rawLink = sim.optString("linkUrl").trim()
                    val page = when {
                        rawLink.startsWith("/") -> "https://yandex.com$rawLink"
                        rawLink.isNotBlank() -> rawLink
                        else -> rawThumb
                    }
                    val imgUrlParam = extractQueryParam(page, "img_url")
                    val original = imgUrlParam?.let(::normalizeYandexUrl).orEmpty().ifBlank { rawThumb }
                    val thumb = rawThumb.ifBlank { original }
                    if (thumb.isBlank() || page.isBlank()) continue
                    if (!seenSim.add(original.ifBlank { thumb })) continue

                    val width = sim.optInt("width", 0)
                    val height = sim.optInt("height", 0)
                    val domain = extractDomain(original).ifBlank { "yandex.com" }
                    val title = if (width > 0 && height > 0) "${width}×${height}" else domain

                    simItems.add(
                        ImageSearchResultItem(
                            id = "yx_sim_${simItems.size}",
                            thumbUrl = thumb,
                            originalUrl = original,
                            pageUrl = page,
                            title = title,
                            domain = domain,
                            width = width,
                            height = height,
                        ),
                    )
                }
            }
        }

        // 相似图非空时优先用相似图列表，否则用站点列表。
        if (simItems.isNotEmpty()) {
            outItems.addAll(simItems)
        } else {
            outItems.addAll(siteItems)
        }
    }

    private fun searchGoogle(
        jpegBytes: ByteArray,
        imageWidth: Int,
        imageHeight: Int,
        tabId: String?,
    ): ImageSearchResponse {
        val dims = "${imageWidth.coerceAtLeast(1)},${imageHeight.coerceAtLeast(1)}"
        val lensUpload = requestGoogleImageUpload(
            uploadUrl = "https://lens.google.com/v3/upload?hl=zh-CN",
            fieldName = "encoded_image",
            jpegBytes = jpegBytes,
            extraDimensions = dims,
        )
        val resultPair = if (lensUpload != null && lensUpload.first.isNotBlank()) {
            lensUpload
        } else {
            requestGoogleImageUpload(
                uploadUrl = "https://www.google.com/searchbyimage/upload?hl=zh-CN",
                fieldName = "encoded_image",
                jpegBytes = jpegBytes,
                extraDimensions = null,
            )
        } ?: throw IllegalStateException("Google Lens upload failed; check network")

        val udm = WebImageSearchProvider.GOOGLE_TABS
            .firstOrNull { it.id == tabId }
            ?.udm
            ?: "26"
        val finalUrl = googleTabUrl(resultPair.first, udm)

        return ImageSearchResponse(
            provider = WebImageSearchProvider.GOOGLE,
            items = emptyList(),
            webFallbackUrl = finalUrl,
            webViewCookies = resultPair.second,
            requiresWebViewExtraction = true,
        )
    }

    private fun requestGoogleImageUpload(
        uploadUrl: String,
        fieldName: String,
        jpegBytes: ByteArray,
        extraDimensions: String?,
    ): Pair<String, List<String>>? {
        return runCatching {
            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    fieldName,
                    "image.jpg",
                    jpegBytes.toRequestBody("image/jpeg".toMediaType()),
                )
            if (!extraDimensions.isNullOrBlank()) {
                bodyBuilder.addFormDataPart("processed_image_dimensions", extraDimensions)
            }
            val req = Request.Builder()
                .url(uploadUrl)
                .post(bodyBuilder.build())
                .header("User-Agent", WEBVIEW_USER_AGENT)
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .header("Origin", "https://www.google.com")
                .header("Referer", "https://www.google.com/")
                .build()

            noRedirectClient.newCall(req).execute().use { resp ->
                val location = resp.header("Location").orEmpty()
                val cookies = resp.headers("Set-Cookie")
                val resolved = if (location.isNotBlank()) {
                    resolveRedirectUrl(uploadUrl, location)
                } else if (resp.isSuccessful) {
                    extractGoogleResultUrl(resp.body?.string().orEmpty())
                } else {
                    ""
                }
                Log.i(
                    TRACE_TAG,
                    "谷歌上传响应 code=${resp.code} loc=${resolved.take(80)} cookies=${cookies.size}", // i18n-ignore
                )
                if (resolved.isBlank()) null else resolved to cookies
            }
        }.getOrNull()
    }

    fun resolveRedirectUrl(requestUrl: String, location: String): String {
        val trimmed = location.trim()
        return runCatching {
            URI(requestUrl).resolve(trimmed).toString()
        }.getOrDefault(trimmed)
    }

    fun extractGoogleResultUrl(html: String): String {
        if (html.isBlank()) return ""
        val matcher = googleResultUrlPattern.matcher(html)
        return if (matcher.find()) matcher.group().orEmpty() else ""
    }

    fun googleTabUrl(url: String, udm: String?): String {
        if (url.isBlank() || !url.contains("google.com/search")) return url
        if (udm == null) {
            return url.replace(Regex("([?&])udm=\\d+"), "")
        }
        val existing = Regex("([?&])udm=\\d+")
        return if (existing.containsMatchIn(url)) {
            url.replace(existing, "$1udm=$udm")
        } else {
            val sep = if (url.contains('?')) '&' else '?'
            "$url${sep}udm=$udm"
        }
    }

    fun parseWebViewExtractedJson(rawJson: String): List<ImageSearchResultItem> {
        val normalized = unwrapJsString(rawJson)
        if (normalized.isBlank()) return emptyList()
        val array = runCatching { JSONArray(normalized) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<ImageSearchResultItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val thumb = obj.optString("thumbUrl").trim()
            val page = obj.optString("pageUrl").trim()
            if (thumb.isBlank() || page.isBlank()) continue
            val original = obj.optString("originalUrl").trim().ifBlank { thumb }
            val domain = obj.optString("domain").trim().ifBlank { extractDomain(page) }
            val title = obj.optString("title").trim().ifBlank { domain }
            val width = obj.optInt("width", 0)
            val height = obj.optInt("height", 0)
            out.add(
                ImageSearchResultItem(
                    id = "wv_$i",
                    thumbUrl = thumb,
                    originalUrl = original,
                    pageUrl = page,
                    title = title,
                    domain = domain,
                    width = width,
                    height = height,
                ),
            )
        }
        return out
    }

    private fun unwrapJsString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ""
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return runCatching { JSONObject("{\"v\":$trimmed}").optString("v") }.getOrDefault("")
        }
        return trimmed
    }

    private fun normalizeYandexUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
    }

    private fun extractQueryParam(url: String, key: String): String? {
        return runCatching {
            val query = URI(url).rawQuery ?: return null
            query.split('&').firstNotNullOfOrNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@firstNotNullOfOrNull null
                val k = pair.substring(0, idx)
                if (k == key) URLDecoder.decode(pair.substring(idx + 1), "UTF-8") else null
            }
        }.getOrNull()
    }

    private fun extractDomain(url: String): String {
        if (url.isBlank()) return ""
        return runCatching {
            URI(url).host.orEmpty().removePrefix("www.")
        }.getOrDefault("")
    }

    private fun cleanHtmlEntities(raw: String): String {
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
    }

    private fun cleanHtmlText(raw: String): String {
        if (raw.isBlank()) return ""
        return cleanHtmlEntities(raw.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun urlEncode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8") }.getOrDefault(value)
}
