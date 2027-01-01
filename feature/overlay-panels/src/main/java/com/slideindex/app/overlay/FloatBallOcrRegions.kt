package com.slideindex.app.overlay

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.roundToInt

/** Screen-region helpers for float-ball OCR fallback. */
object FloatBallOcrRegions {
    private const val POINT_PICK_HALF_DP = 80f
    /** 内容块 OCR 区域总高度占屏高比例：覆盖整段正文，又不会把整屏 UI 都截进来。 */
    private const val CONTENT_BLOCK_HEIGHT_FRACTION = 0.58f
    /** 内容块 OCR 区域上下留白占屏高比例（避开状态栏/顶部栏与底部导航）。 */
    private const val CONTENT_BLOCK_VERTICAL_MARGIN_FRACTION = 0.06f
    private const val MIN_CROP_SIDE_PX = 24
    const val CROP_EDGE_PADDING_PX = 3
    /** Extra margin around pick rects for QR quiet zone before bitmap crop. */
    const val PICK_CROP_EXPAND_FRACTION = 0.12f
    /**
     * 智能取词的扩区阈值：
     * 首次 OCR 得到的有效字数（不计空白）低于该值时，自动扩大到整屏再识别一次。
     */
    const val AUTO_EXPAND_MIN_TEXT_CHARS = 40

    /** 智能取词：OCR 文本为空或有效字数过少，需要扩大到整屏再试一次。 */
    fun shouldAutoExpandPickText(text: String?): Boolean =
        countNonWhitespace(text) < AUTO_EXPAND_MIN_TEXT_CHARS

    /**
     * 自动扩大范围后的择优：扩大区域识别到的有效字数更多才替换原结果，否则保留原结果。
     * 原结果为空时直接采用扩大结果。
     */
    fun chooseExpandedPickText(original: String?, expanded: String?): String? {
        if (expanded.isNullOrBlank()) return original
        if (original.isNullOrBlank()) return expanded
        return if (countNonWhitespace(expanded) > countNonWhitespace(original)) expanded else original
    }

    private fun countNonWhitespace(text: String?): Int =
        text?.count { !it.isWhitespace() } ?: 0

    /** Matches [android.view.accessibility.AccessibilityNodeInfo.getBoundsInScreen] coordinate space. */
    fun accessibilityScreenSizePx(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: run {
            val metrics = context.resources.displayMetrics
            return metrics.widthPixels to metrics.heightPixels
        }
        val bounds = wm.maximumWindowMetrics.bounds
        return bounds.width() to bounds.height()
    }

    fun padScreenRect(rect: Rect, paddingPx: Int = CROP_EDGE_PADDING_PX): Rect {
        if (paddingPx <= 0) return Rect(rect)
        return Rect(
            rect.left - paddingPx,
            rect.top - paddingPx,
            rect.right + paddingPx,
            rect.bottom + paddingPx
        )
    }

    fun expandScreenRect(
        rect: Rect,
        fraction: Float,
        screenWidth: Int,
        screenHeight: Int
    ): Rect {
        if (fraction <= 0f) return Rect(rect)
        val padX = (rect.width() * fraction).roundToInt()
        val padY = (rect.height() * fraction).roundToInt()
        return clampToScreen(
            Rect(
                rect.left - padX,
                rect.top - padY,
                rect.right + padX,
                rect.bottom + padY
            ),
            screenWidth,
            screenHeight
        )
    }

    fun expandPoint(
        metrics: DisplayMetrics,
        x: Float,
        y: Float,
        screenWidth: Int = metrics.widthPixels,
        screenHeight: Int = metrics.heightPixels
    ): Rect {
        val halfPx = (POINT_PICK_HALF_DP * metrics.density).roundToInt()
        val cx = x.roundToInt()
        val cy = y.roundToInt()
        return clampToScreen(
            Rect(cx - halfPx, cy - halfPx, cx + halfPx, cy + halfPx),
            screenWidth,
            screenHeight
        )
    }

    /**
     * 点选处无障碍取不到文字（Compose / 自绘页面）时的 OCR 区域：整条内容块而不是按压点周边小方块。
     *
     * 以按压点为中心、全屏宽度、约 0.58 屏高；贴近屏幕边缘时整体平移而不是缩小，
     * 上下各留 6% 屏高避开状态栏/顶栏和底部导航。
     */
    fun expandPointToContentBlock(
        metrics: DisplayMetrics,
        x: Float,
        y: Float,
        screenWidth: Int = metrics.widthPixels,
        screenHeight: Int = metrics.heightPixels
    ): Rect = fullWidthBand(metrics, y, CONTENT_BLOCK_HEIGHT_FRACTION, 200f, screenWidth, screenHeight)

    /**
     * 「当前屏幕」OCR 区域：整屏宽，只避开状态栏/顶栏与底部导航（上下各留 6% 屏高）。
     *
     * 用于智能取词：内容块识别到的文字过少时，自动扩大到整屏重取。
     */
    fun expandPointToScreen(
        metrics: DisplayMetrics,
        x: Float,
        y: Float,
        screenWidth: Int = metrics.widthPixels,
        screenHeight: Int = metrics.heightPixels
    ): Rect {
        val margin = (screenHeight * CONTENT_BLOCK_VERTICAL_MARGIN_FRACTION).roundToInt()
        val top = margin.coerceIn(0, screenHeight)
        val bottom = (screenHeight - margin).coerceIn(top, screenHeight)
        return clampToScreen(Rect(0, top, screenWidth, bottom), screenWidth, screenHeight)
    }

    /** 全屏宽、以按压点垂直居中的横向条带：贴边时整体平移，上下各留 [CONTENT_BLOCK_VERTICAL_MARGIN_FRACTION]。 */
    private fun fullWidthBand(
        metrics: DisplayMetrics,
        y: Float,
        heightFraction: Float,
        minHeightDp: Float,
        screenWidth: Int,
        screenHeight: Int
    ): Rect {
        val cy = y.roundToInt().coerceIn(0, (screenHeight - 1).coerceAtLeast(0))
        val bandHeight = (screenHeight * heightFraction).roundToInt()
            .coerceAtLeast((metrics.density * minHeightDp).roundToInt())
            .coerceAtMost(screenHeight)
        val margin = (screenHeight * CONTENT_BLOCK_VERTICAL_MARGIN_FRACTION).roundToInt()
        val topMin = margin
        val topMax = (screenHeight - margin - bandHeight).coerceAtLeast(topMin)
        val top = (cy - bandHeight / 2).coerceIn(topMin, topMax)
        return clampToScreen(
            Rect(0, top, screenWidth, top + bandHeight),
            screenWidth,
            screenHeight
        )
    }

    /**
     * Maps logical screen coordinates to screenshot bitmap coordinates.
     * [takeScreenshot] buffer size can differ from the logical screen (e.g. gesture nav
     * excluded from capture while accessibility bounds still use full screen height).
     */
    fun mapScreenRectToBitmap(
        screenRect: Rect,
        screenWidth: Int,
        screenHeight: Int,
        bitmapWidth: Int,
        bitmapHeight: Int
    ): Rect {
        if (screenWidth <= 0 || screenHeight <= 0 || bitmapWidth <= 0 || bitmapHeight <= 0) {
            return Rect(screenRect)
        }
        if (screenWidth == bitmapWidth && screenHeight == bitmapHeight) {
            return Rect(screenRect)
        }
        val scaleX = bitmapWidth.toFloat() / screenWidth
        val scaleY = bitmapHeight.toFloat() / screenHeight
        val left = (screenRect.left * scaleX).roundToInt()
        val top = (screenRect.top * scaleY).roundToInt()
        val right = (screenRect.right * scaleX).roundToInt().coerceAtLeast(left + 1)
        val bottom = (screenRect.bottom * scaleY).roundToInt().coerceAtLeast(top + 1)
        return Rect(left, top, right, bottom)
    }

    fun clampToScreen(rect: Rect, screenWidth: Int, screenHeight: Int): Rect {
        val left = rect.left.coerceIn(0, screenWidth)
        val top = rect.top.coerceIn(0, screenHeight)
        val right = rect.right.coerceIn(0, screenWidth)
        val bottom = rect.bottom.coerceIn(0, screenHeight)
        val safe = Rect(left, top, right, bottom)
        if (safe.width() < MIN_CROP_SIDE_PX) {
            val pad = (MIN_CROP_SIDE_PX - safe.width()) / 2 + 1
            safe.left = (safe.left - pad).coerceAtLeast(0)
            safe.right = (safe.right + pad).coerceAtMost(screenWidth)
        }
        if (safe.height() < MIN_CROP_SIDE_PX) {
            val pad = (MIN_CROP_SIDE_PX - safe.height()) / 2 + 1
            safe.top = (safe.top - pad).coerceAtLeast(0)
            safe.bottom = (safe.bottom + pad).coerceAtMost(screenHeight)
        }
        return safe
    }
}
