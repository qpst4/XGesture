/*
 * 移植自 GestureEVO（https://github.com/LumiaGG/GestureEVO，GPL-3.0-only）
 *   源文件：drop/PressContentCapture.kt
 * 已按本项目的包结构、设置体系与流转栏集成层改写（部分逻辑为本项目新增）；
 * 版权与许可声明见 THIRD_PARTY_NOTICES.md，文件级映射见 docs/ATTRIBUTIONS.md。
 */

package com.slideindex.app.dragpress

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.slideindex.app.service.AccessibilityTextExtractor
import com.slideindex.app.service.ScreenshotCaptureOutcome
import com.slideindex.app.service.SlideIndexAccessibilityService
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 屏幕长按内容捕获器：安全判定源应用合法性，并通过无障碍节点树提取文本或图片区域。
 */
internal class PressContentCapture(
    private val service: AccessibilityService,
) {
    fun excludedPackage(packageName: String): Boolean {
        if (packageName == service.packageName || packageName == "com.android.systemui") return true
        val keyboard = runCatching {
            android.content.ComponentName.unflattenFromString(
                Settings.Secure.getString(service.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            )?.packageName
        }.getOrNull()
        val launcher = runCatching {
            service.packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
            )?.activityInfo?.packageName
        }.getOrNull()
        return packageName == keyboard || packageName == launcher
    }

    @Suppress("DEPRECATION")
    fun sourcePackageAt(x: Float, y: Float): String? {
        val windows = service.windows ?: return null
        try {
            for (window in windows) {
                val bounds = Rect().also(window::getBoundsInScreen)
                if (!bounds.contains(x.toInt(), y.toInt())) continue
                if (window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return null
                if (window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) {
                    val overlayRoot = window.root
                    try {
                        if (overlayRoot?.packageName?.toString() == service.packageName) return null
                    } finally {
                        overlayRoot?.recycle()
                    }
                }
                if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION || !window.isActive) continue
                val root = window.root ?: continue
                try {
                    if (!root.isVisibleToUser) return null
                    return root.packageName?.toString() ?: continue
                } finally {
                    root.recycle()
                }
            }
            return null
        } finally {
            windows.forEach { it.recycle() }
        }
    }

    @Suppress("DEPRECATION")
    fun isSourceAppCurrent(packageName: String): Boolean {
        val windows = service.windows ?: return true
        try {
            val applications = windows
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && (it.isActive || it.isFocused) }
                .sortedByDescending { it.isActive }
            for (window in applications) {
                val root = window.root ?: continue
                try {
                    val current = root.packageName?.toString() ?: continue
                    return current == packageName
                } finally {
                    root.recycle()
                }
            }
            return true
        } finally {
            windows.forEach { it.recycle() }
        }
    }

    suspend fun capture(x: Float, y: Float): ClipData? = withContext(Dispatchers.IO) {
        val root = service.rootInActiveWindow ?: return@withContext null
        try {
            val targetNode = findSmallestNodeAt(root, x.toInt(), y.toInt()) ?: root
            val text = extractText(targetNode)
            if (!text.isNullOrBlank()) {
                return@withContext ClipData.newPlainText("drag_text", text)
            }

            // 无文本时（如长按图片控件）：裁切当前控件区域并生成图片 URI
            val bounds = Rect()
            targetNode.getBoundsInScreen(bounds)
            if (bounds.width() >= 16 && bounds.height() >= 16) {
                val screenBitmap = captureScreen()
                if (screenBitmap != null) {
                    try {
                        val cropLeft = bounds.left.coerceIn(0, screenBitmap.width - 1)
                        val cropTop = bounds.top.coerceIn(0, screenBitmap.height - 1)
                        val cropRight = bounds.right.coerceIn(cropLeft + 1, screenBitmap.width)
                        val cropBottom = bounds.bottom.coerceIn(cropTop + 1, screenBitmap.height)
                        val cropWidth = cropRight - cropLeft
                        val cropHeight = cropBottom - cropTop
                        if (cropWidth >= 16 && cropHeight >= 16) {
                            val cropped = Bitmap.createBitmap(screenBitmap, cropLeft, cropTop, cropWidth, cropHeight)
                            val uri = com.slideindex.app.overlay.screenshot.ScreenshotStorage.createShareUri(service, cropped)
                            if (uri != null) {
                                return@withContext ClipData.newUri(service.contentResolver, "drag_image", uri)
                            }
                        }
                    } finally {
                        screenBitmap.recycle()
                    }
                }
            }
            null
        } finally {
            root.recycle()
        }
    }

    private suspend fun captureScreen(): Bitmap? = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        val initiated = runCatching {
            SlideIndexAccessibilityService.captureDisplayBitmap { outcome ->
                if (cont.isActive) {
                    val bitmap = if (outcome is ScreenshotCaptureOutcome.Success) outcome.bitmap else null
                    cont.resume(bitmap)
                }
            }
        }.getOrDefault(false)
        if (!initiated && cont.isActive) {
            cont.resume(null)
        }
    }

    @Suppress("DEPRECATION")
    fun longClickText(event: AccessibilityEvent, x: Float, y: Float, origin: String): String? {
        if (event.isPassword) return null
        val node = event.source ?: return null
        try {
            val bounds = Rect().also(node::getBoundsInScreen)
            if (node.isPassword || node.packageName?.toString() != origin || !bounds.contains(x.toInt(), y.toInt())) {
                return null
            }
            // 图片控件不走早取文本通道：否则聊天图片会被拖成「图片」两个字，
            // 且 earlyText 非空时 prepareDrag 直接用文本、根本不会再走 capture() 的图片裁切。
            if (isImageNode(node)) return null
            // 事件 source 可能是气泡容器而非图片控件本身（QQ 表情包长按）：
            // 按坐标再查一次节点树，坐标处是图片就不让容器把描述带进早取文本通道。
            if (isImageAt(x.toInt(), y.toInt())) return null
            return node.text?.toString()?.takeIf(String::isNotBlank)
                ?: event.text.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                    .joinToString("\n").takeIf(String::isNotBlank)
                    ?.takeIf { !isGenericImageDesc(it) }
        } finally {
            node.recycle()
        }
    }

    /**
     * 按坐标做廉价取词：只读节点文本，不触发内容抓取。
     *
     * 图片节点直接返回 null（与 [longClickText] 同一策略）：长按图片应该走拖拽，
     * 不该被当成"长按文本"弹胶囊。
     */
    fun textAt(x: Float, y: Float, origin: String): String? {
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return null
        return try {
            val node = findSmallestNodeAt(root, x.toInt(), y.toInt()) ?: return null
            try {
                if (node.isPassword) return null
                if (isImageNode(node)) return null
                if (node.packageName?.toString() != origin) return null
                node.text?.toString()?.takeIf(String::isNotBlank)
                    ?: node.contentDescription?.toString()
                        ?.takeIf { it.isNotBlank() && !isGenericImageDesc(it) }
            } finally {
                node.recycle()
            }
        } catch (_: Exception) {
            null
        } finally {
            root.recycle()
        }
    }

    /**
     * 长按点在空白处（无文本节点）时的聚合文本兜底：取坐标处最小节点并递归拼接其子树文本。
     *
     * 典型场景是文章页/WebView：手指落在段落间隙、右侧留白或容器空白上，最小节点是
     * 承载整段/整页文本的容器，节点自身 [AccessibilityNodeInfo.getText] 为空，但子节点里有
     * 正文与链接；聚合后交给链接胶囊做规则匹配，就能「按空白处也弹胶囊」。
     * 只读文本，不触发截图；密码节点与图片节点跳过。
     */
    fun aggregateTextAt(x: Float, y: Float, origin: String): String? {
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return null
        return try {
            val node = findSmallestNodeAt(root, x.toInt(), y.toInt()) ?: return null
            try {
                if (node.isPassword || isImageNode(node)) return null
                if (node.packageName?.toString() != origin) return null
                extractText(node, skipPasswordNodes = true)?.trim()?.takeIf(String::isNotEmpty)
            } finally {
                node.recycle()
            }
        } catch (_: Exception) {
            null
        } finally {
            root.recycle()
        }
    }

    /**
     * 长按点附近文字的横向条带兜底：聚合文本可能只覆盖命中容器（例如只取到「夸克」标题节点），
     * 这里按纵向条带收集邻近若干行文本，让标签/空白旁边的链接也能被匹配到。
     */
    fun nearbyTextAt(y: Float): String? {
        return try {
            val metrics = service.resources.displayMetrics
            val band = (NEARBY_TEXT_BAND_DP * metrics.density).toInt().coerceAtLeast(1)
            val top = (y - band).toInt().coerceIn(0, (metrics.heightPixels - 1).coerceAtLeast(0))
            val bottom = (y + band).toInt().coerceIn(top + 1, metrics.heightPixels.coerceAtLeast(top + 1))
            val rect = Rect(0, top, metrics.widthPixels.coerceAtLeast(1), bottom)
            AccessibilityTextExtractor.collectTextInRect(service, rect)
                .trim()
                .takeIf(String::isNotEmpty)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        /** 邻近文本条带上下半径（dp）：≈ 3~4 行正文，足够覆盖标签与相邻链接。 */
        const val NEARBY_TEXT_BAND_DP = 120f
    }

    /** 泛化的图片/表情无障碍描述：聊天 App 给图片控件打的标签，不是可拖拽的文本内容。 */
    private val genericImageLabels = setOf(
        "图片", "图像", "image", "photo", "picture", // i18n-ignore
        "表情", "动画表情", "表情包", "emoji", "sticker", // i18n-ignore
    )

    /** 表情[动画表情] / [动画表情] / [图片] 这类带括号的描述：拆开后每段都是泛化标签才算。 */
    private fun isGenericImageDesc(desc: String): Boolean {
        val d = desc.trim().lowercase()
        if (d in genericImageLabels) return true
        val parts = d.split(Regex("""[\[\]]""")).map { it.trim() }.filter { it.isNotEmpty() }
        return parts.isNotEmpty() && parts.all { it in genericImageLabels }
    }

    /** 坐标处是否图片节点：早取通道的 event.source 可能是容器，用节点树兜底判定。 */
    private fun isImageAt(x: Int, y: Int): Boolean {
        val root = service.rootInActiveWindow ?: return false
        try {
            val node = findSmallestNodeAt(root, x, y) ?: return false
            try {
                return isImageNode(node)
            } finally {
                node.recycle()
            }
        } finally {
            root.recycle()
        }
    }

    /**
     * 图片控件判定：类名以 ImageView 结尾（含 AppCompatImageView 等子类），
     * 或「无文本 + 泛化图片描述 + 叶子节点」（部分 App 用自定义 View 类名）。
     * 命中后跳过文本提取，让 capture() 走截图裁切拖图片的既有链路。
     */
    private fun isImageNode(node: AccessibilityNodeInfo): Boolean {
        val className = node.className?.toString()
        if (className != null && className.endsWith("ImageView")) return true
        val text = node.text?.toString()?.trim()
        if (!text.isNullOrBlank()) return false
        val desc = node.contentDescription?.toString()?.trim() ?: return false
        return node.childCount == 0 && isGenericImageDesc(desc)
    }

    private fun findSmallestNodeAt(node: AccessibilityNodeInfo, x: Int, y: Int): AccessibilityNodeInfo? {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(x, y)) return null

        var smallest: AccessibilityNodeInfo? = null
        var minArea = Int.MAX_VALUE

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSmallestNodeAt(child, x, y)
            if (found != null) {
                val foundBounds = Rect()
                found.getBoundsInScreen(foundBounds)
                val area = foundBounds.width() * foundBounds.height()
                if (area in 1 until minArea) {
                    smallest?.recycle()
                    smallest = found
                    minArea = area
                } else if (found !== child) {
                    found.recycle()
                }
            }
            if (found !== child) {
                child.recycle()
            }
        }
        return smallest ?: AccessibilityNodeInfo.obtain(node)
    }

    /**
     * [skipPasswordNodes] 只给开启后的松手取词胶囊兜底使用；旧拖拽/旧胶囊路径保持原行为，
     * 不让开关关闭时的文本提取结果发生变化。
     */
    private fun extractText(node: AccessibilityNodeInfo, skipPasswordNodes: Boolean = false): String? {
        if (skipPasswordNodes && node.isPassword) return null
        // 图片节点（含递归到的子节点）不当文本：聊天图片的 contentDescription 是「图片」，
        // 以前会被当文本拖出去；跳过后 capture() 自然落到截图裁切分支。
        if (isImageNode(node)) return null
        val text = node.text?.toString()?.trim()
        if (!text.isNullOrBlank()) return text

        val desc = node.contentDescription?.toString()?.trim()
        // 泛化图片/表情描述不当文本：容器边缘取到节点时也不把「表情[动画表情]」拖出去。
        if (!desc.isNullOrBlank() && !isGenericImageDesc(desc)) return desc

        val sb = StringBuilder()
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val childText = extractText(child, skipPasswordNodes)
            child.recycle()
            if (!childText.isNullOrBlank()) {
                if (sb.isNotEmpty()) sb.append(" ")
                sb.append(childText)
            }
        }
        return sb.toString().takeIf(String::isNotBlank)
    }
}
