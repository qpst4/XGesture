package com.slideindex.app.widget.component.imagesearch

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.slideindex.app.R

/**
 * 以图搜图支持的识图引擎。
 */
enum class WebImageSearchProvider(
    val id: String,
    @StringRes val shortLabelRes: Int,
    @StringRes val displayNameRes: Int,
    val defaultTabId: String,
) {
    SOGOU(
        id = "sogou",
        shortLabelRes = R.string.image_search_provider_sogou_short,
        displayNameRes = R.string.image_search_provider_sogou_name,
        defaultTabId = "all",
    ),
    YANDEX(
        id = "yandex",
        shortLabelRes = R.string.image_search_provider_yandex,
        displayNameRes = R.string.image_search_provider_yandex,
        defaultTabId = "all",
    ),
    GOOGLE(
        id = "google",
        shortLabelRes = R.string.image_search_provider_google_short,
        displayNameRes = R.string.image_search_provider_google_name,
        defaultTabId = "all",
    );

    fun tabs(): List<WebImageSearchTab> = when (this) {
        GOOGLE -> GOOGLE_TABS
        SOGOU, YANDEX -> emptyList()
    }

    companion object {
        val GOOGLE_TABS: List<WebImageSearchTab> = listOf(
            WebImageSearchTab(id = "ai", labelRes = R.string.image_search_tab_ai, udm = "50", opensWebView = true),
            WebImageSearchTab(id = "all", labelRes = R.string.image_search_tab_all, udm = "26", isDefault = true),
            WebImageSearchTab(id = "exact", labelRes = R.string.image_search_tab_exact, udm = "48"),
            WebImageSearchTab(id = "visual", labelRes = R.string.image_search_tab_visual, udm = "44"),
        )

        fun fromId(id: String?): WebImageSearchProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SOGOU
    }
}

data class WebImageSearchTab(
    val id: String,
    @StringRes val labelRes: Int,
    val udm: String? = null,
    val opensWebView: Boolean = false,
    val isDefault: Boolean = false,
)

enum class ImageSearchViewMode {
    CARDS,
    WEB,
}

data class ImageSearchResultItem(
    val id: String,
    val thumbUrl: String,
    val originalUrl: String,
    val pageUrl: String,
    val title: String,
    val domain: String,
    val width: Int = 0,
    val height: Int = 0,
    val sizeText: String = "",
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            1f
        }

    val dimensionText: String
        get() = when {
            width > 0 && height > 0 -> "${width}×${height}"
            sizeText.isNotBlank() -> sizeText
            else -> ""
        }
}

data class ImageSearchResponse(
    val provider: WebImageSearchProvider,
    val bestGuessTags: List<String> = emptyList(),
    val items: List<ImageSearchResultItem> = emptyList(),
    val webFallbackUrl: String = "",
    val uploadedImageUrl: String = "",
    val webViewCookies: List<String> = emptyList(),
    val requiresWebViewExtraction: Boolean = false,
    val errorMessage: String? = null,
)

data class ImageSearchSourceSettings(
    val enabledProviders: List<WebImageSearchProvider> = WebImageSearchProvider.entries,
    val defaultProvider: WebImageSearchProvider = WebImageSearchProvider.SOGOU,
) {
    companion object {
        val DEFAULT = ImageSearchSourceSettings()

        fun of(
            order: List<WebImageSearchProvider>,
            disabled: Set<WebImageSearchProvider>,
            target: WebImageSearchProvider,
        ): ImageSearchSourceSettings {
            val ordered = (order + WebImageSearchProvider.entries).distinct()
            val enabled = ordered.filterNot { it in disabled }.ifEmpty { WebImageSearchProvider.entries }
            val resolvedDefault = if (target in enabled) target else enabled.first()
            return ImageSearchSourceSettings(
                enabledProviders = enabled,
                defaultProvider = resolvedDefault,
            )
        }
    }
}

data class ImageSearchSessionState(
    val requestId: Long = 0L,
    val sourceBitmap: Bitmap? = null,
    val jpegBytes: ByteArray? = null,
    val activeProvider: WebImageSearchProvider = WebImageSearchProvider.SOGOU,
    val loadingProviders: Set<WebImageSearchProvider> = emptySet(),
    val responses: Map<WebImageSearchProvider, ImageSearchResponse> = emptyMap(),
    val webViewExtractedItems: Map<WebImageSearchProvider, List<ImageSearchResultItem>> = emptyMap(),
    val webViewExtractedTags: Map<WebImageSearchProvider, List<String>> = emptyMap(),
    val viewMode: ImageSearchViewMode = ImageSearchViewMode.CARDS,
    val sourceSettings: ImageSearchSourceSettings = ImageSearchSourceSettings.DEFAULT,
    val activeTabIds: Map<String, String> = defaultTabIds(),
) {
    val hasSourceImage: Boolean
        get() = sourceBitmap != null && !sourceBitmap.isRecycled

    companion object {
        fun defaultTabIds(): Map<String, String> =
            WebImageSearchProvider.entries.associate { it.id to it.defaultTabId }
    }
}
