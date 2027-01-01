package com.slideindex.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.slideindex.app.clipboardfloat.ClipboardPasteHelper
import com.slideindex.app.overlay.FloatBallOcrRegions

/**
 * Accessibility text collection for float-ball point/rect pick.
 *
 * Point pick uses smallest text-bearing bounds at the coordinate (FV-style),
 * not QC [defpackage.vo] deepest-first-return, so large transparent overlays like
 * Douyin's full-screen "pause video" button do not mask comment TextViews beneath.
 *
 * Nodes with [AccessibilityNodeInfo.isVisibleToUser] false are still considered when they
 * carry primary [AccessibilityNodeInfo.getText] (WeChat 视频号 comment bodies).
 */
object AccessibilityTextExtractor {

    /** Lines shorter than this from a11y alone may trigger OCR when enabled. */
    private const val WEAK_A11Y_PICK_MIN_LONGEST_LINE = 24

    const val DEFAULT_MAX_TRAVERSAL_NODES = Int.MAX_VALUE

    private const val FV_SKIP_WINDOW_MARKER = "*FV_SKIP_WINDOW*"
    private const val SKIP_MARKER_SCAN_DEPTH = 4
    /** When exact preview match is this much shorter, prefer longer Reddit post metadata. */
    private const val PREVIEW_LONGEST_UPGRADE_MIN_EXTRA = 40
    /** Descendant aggregate only when the node's area is not much larger than the preview rect. */
    private const val PREVIEW_AGGREGATE_MAX_AREA_MULTIPLIER = 4
    /** Preview height at or below this (px) is treated as a horizontal band (comment expand row). */
    private const val PREVIEW_NARROW_BAND_MAX_HEIGHT_PX = 120
    /** 整块文本最大长度：超过视为跨块（列表/整屏），不再继续向上聚合；长推文也能整段取到。 */
    private const val TEXT_BLOCK_MAX_CHARS = 2000
    /** 从按压点所在节点向上最多找几层正文容器。 */
    private const val TEXT_BLOCK_MAX_ANCESTOR_STEPS = 6
    /** 整块聚合时子树递归的最大深度。 */
    private const val TEXT_BLOCK_MAX_SUBTREE_DEPTH = 8
    /** 归一化后原文本至少这么长才做重叠率兜底，避免三两个字被误配到无关块。 */
    private const val TEXT_BLOCK_MIN_OVERLAP_CHARS = 6
    /** 重叠率兜底阈值：归一化原文字符有八成出现在块文本里即认为是同一块。 */
    private const val TEXT_BLOCK_OVERLAP_RATIO = 0.8f
    /** 整块聚合遍历的节点上限，避免长列表页卡住取词。 */
    private const val TEXT_BLOCK_MAX_NODES = 400
    /** 内容块容器候选：宽度至少占屏宽比例。 */
    private const val CONTENT_BLOCK_MIN_WIDTH_FRACTION = 0.6f
    /** 内容块容器候选：高度至少占屏高比例（排除单行/按钮这类小块）。 */
    private const val CONTENT_BLOCK_MIN_HEIGHT_FRACTION = 0.18f
    /** 内容块容器候选：高度最多占屏高比例（排除整屏/全列表容器）。 */
    private const val CONTENT_BLOCK_MAX_HEIGHT_FRACTION = 0.75f
    /** 找内容块容器时向下遍历的最大层数。 */
    private const val CONTENT_BLOCK_MAX_DEPTH = 16
    /** 节点自身文字短于该长度且还有子节点时，认为只是标签，继续下钻合并正文。 */
    private const val TEXT_BLOCK_SELF_TEXT_MAX_FOR_DESCEND = 48
    /** 祖先容器高度上限（占屏高比例）：超过就当成整屏/列表容器。 */
    private const val TEXT_BLOCK_MAX_ANCESTOR_HEIGHT_FRACTION = 0.5f
    /** 泛化的图片/表情描述：整块聚合时跳过，避免把「图片」拼进正文。 */
    private val BLOCK_GENERIC_IMAGE_LABELS = setOf(
        "图片", "图像", "image", "photo", "picture", // i18n-ignore
        "表情", "动画表情", "表情包", "emoji", "sticker", // i18n-ignore
    )

    private class NodeTraversalBudget(private val maxNodes: Int) {
        var visited = 0
        fun consume(): Boolean {
            visited++
            return visited <= maxNodes
        }
    }

    private fun isSkipMarkerText(value: CharSequence?): Boolean =
        value?.toString() == FV_SKIP_WINDOW_MARKER

    private fun shouldSkipAccessibilityNode(node: AccessibilityNodeInfo): Boolean {
        if (isSkipMarkerText(node.contentDescription)) return true
        if (isSkipMarkerText(node.text)) return true
        if (isSkipMarkerText(node.stateDescription)) {
            return true
        }
        return false
    }

    /**
     * Visible nodes are always traversed. Invisible nodes are included only when they have
     * primary text — avoids hidden chrome while matching QC on WeChat comment TextViews.
     */
    private fun includeNodeForPickTraversal(node: AccessibilityNodeInfo): Boolean {
        if (node.isVisibleToUser) return true
        return !node.text.isNullOrBlank()
    }

    /** Preview pick also reads contentDescription on non-visible nodes (Reddit post headers). */
    private fun includeNodeForPreviewTextTraversal(node: AccessibilityNodeInfo): Boolean {
        if (includeNodeForPickTraversal(node)) return true
        return !node.contentDescription.isNullOrBlank()
    }

    internal fun isWeakA11yPickResult(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        val longestLine = trimmed.lines().maxOfOrNull { line -> line.trim().length } ?: 0
        return longestLine < WEAK_A11Y_PICK_MIN_LONGEST_LINE
    }

    internal fun preferLongerPickText(a11yText: String?, ocrText: String?): String? {
        if (ocrText.isNullOrBlank()) return a11yText?.let(::dedupeTextLines)
        if (a11yText.isNullOrBlank()) return dedupeTextLines(ocrText)
        val a11yLongest = a11yText.lines().maxOfOrNull { it.trim().length } ?: 0
        val ocrLongest = ocrText.lines().maxOfOrNull { it.trim().length } ?: 0
        return dedupeTextLines(if (ocrLongest > a11yLongest) ocrText else a11yText)
    }

    /** Collapse repeated lines from duplicate WeChat 视频号 comment nodes. */
    internal fun dedupeTextLines(text: String): String {
        val seen = LinkedHashSet<String>()
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && seen.add(it) }
            .joinToString("\n")
    }

    private fun shouldSkipWindowRoot(root: AccessibilityNodeInfo, service: AccessibilityService): Boolean {
        return containsSkipMarker(root, SKIP_MARKER_SCAN_DEPTH)
    }

    private fun shouldSkipPickWindow(window: AccessibilityWindowInfo): Boolean {
        return when (window.type) {
            AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,
            AccessibilityWindowInfo.TYPE_INPUT_METHOD,
            -> true
            else -> false
        }
    }

    private fun containsSkipMarker(node: AccessibilityNodeInfo, depthRemaining: Int): Boolean {
        if (shouldSkipAccessibilityNode(node)) return true
        if (depthRemaining <= 0) return false
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                if (containsSkipMarker(child, depthRemaining - 1)) return true
            } finally {
                releaseNode(child)
            }
        }
        return false
    }

    fun collectTextAt(service: AccessibilityService, rawX: Float, rawY: Float): String? {
        val px = rawX.toInt()
        val py = rawY.toInt()
        var best: TextCandidate? = null
        val windowBounds = Rect()
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!windowBounds.contains(px, py)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                best = pickBetterCandidate(best, findTextCandidateAtNode(root, px, py))
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                best = pickBetterCandidate(best, findTextCandidateAtNode(active, px, py))
            } finally {
                releaseNode(active)
            }
        }
        val pointText = best?.text
        if (!pointText.isNullOrBlank()) return dedupeTextLines(pointText)

        val metrics = service.resources.displayMetrics
        val nearbyRect = FloatBallOcrRegions.expandPoint(metrics, rawX, rawY)
        val nearby = collectTextInRect(service, nearbyRect).trim()
        return nearby.ifBlank { null }?.let(::dedupeTextLines)
    }

    /** Point pick only — no nearby-rect fallback (preview rect pick). */
    internal fun collectTextAtPointOnly(service: AccessibilityService, rawX: Float, rawY: Float): String? {
        val px = rawX.toInt()
        val py = rawY.toInt()
        var best: TextCandidate? = null
        val windowBounds = Rect()
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!windowBounds.contains(px, py)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                best = pickBetterCandidate(best, findTextCandidateAtNode(root, px, py))
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                best = pickBetterCandidate(best, findTextCandidateAtNode(active, px, py))
            } finally {
                releaseNode(active)
            }
        }
        return best?.text?.trim()?.takeIf { it.isNotEmpty() }?.let(::dedupeTextLines)
    }

    /**
     * 松手取词的「整块文本」：口径对齐拖拽链路（PressContentCapture 的 extractText 子树聚合），
     * 从按压点所在最小节点开始聚合它及子树文本；仍不够完整时再向上最多 [maxAncestorSteps] 层
     * 找最近的正文容器（祖先需仍包含按压点、高度不超半屏、聚合文本不超 [maxChars]）。
     *
     * 松手取词默认用控件预览矩形调 collectTextForPreviewRect，在正文被拆成多行/多片段的
     * 应用（如 X）里只会命中手指下的那一小段；这里给出整块文本供上层择优。
     * 只读无障碍节点文本，不截图、不抢抓取锁。
     */
    fun collectTextBlockAt(
        service: AccessibilityService,
        rawX: Float,
        rawY: Float,
        maxChars: Int = TEXT_BLOCK_MAX_CHARS,
        maxAncestorSteps: Int = TEXT_BLOCK_MAX_ANCESTOR_STEPS
    ): String? {
        val root = service.rootInActiveWindow ?: return null
        try {
            if (shouldSkipWindowRoot(root, service)) return null
            val px = rawX.toInt()
            val py = rawY.toInt()
            val pointNode = findSmallestNodeContaining(
                root,
                px,
                py,
                NodeTraversalBudget(TEXT_BLOCK_MAX_NODES)
            ) ?: return null
            try {
                if (pointNode.isPassword) return null
                if (isBlockImageNode(pointNode)) return null
                val maxHeight = (
                    service.resources.displayMetrics.heightPixels *
                        TEXT_BLOCK_MAX_ANCESTOR_HEIGHT_FRACTION
                    ).toInt().coerceAtLeast(1)
                var best = aggregateBlockText(pointNode).orEmpty().trim()
                // 超长不丢：截断到上限即可，长推文正文也能进取词面板。
                if (best.length > maxChars) best = best.take(maxChars).trim()
                var current: AccessibilityNodeInfo? = pointNode
                var steps = 0
                while (current != null && steps < maxAncestorSteps) {
                    val parent = current.parent ?: break
                    if (current !== pointNode) releaseNode(current)
                    current = parent
                    steps++
                    val bounds = Rect().also { current.getBoundsInScreen(it) }
                    if (!bounds.contains(px, py) || bounds.height() > maxHeight) break
                    val aggregated = aggregateBlockText(current).orEmpty().trim()
                    if (aggregated.isEmpty()) continue
                    // 超过上限说明已经到列表/整屏容器，再往上只会更大，保留当前结果；
                    // 当前结果还是空的话，至少用截断后的内容兜底。
                    if (aggregated.length > maxChars) {
                        if (best.isEmpty()) best = aggregated.take(maxChars).trim()
                        break
                    }
                    if (aggregated.length > best.length &&
                        preferWholeBlockText(best, aggregated) == aggregated
                    ) {
                        best = aggregated
                    }
                }
                if (current != null && current !== pointNode) releaseNode(current)
                return best.takeIf { it.isNotEmpty() }?.let(::dedupeTextLines)
            } finally {
                releaseNode(pointNode)
            }
        } catch (_: Exception) {
            return null
        } finally {
            releaseNode(root)
        }
    }

    /**
     * 按压点所在的「内容块」容器 bounds：用于点选处无障碍取不到文字时（Compose/自绘页面，如 X）
     * 把 OCR 截图区从按压点小方块扩大成整条内容卡片。
     *
     * 候选条件：包含按压点、宽度 ≥ 0.6 屏宽、高度在 0.18~0.75 屏高之间，取其中面积最小的容器；
     * 整屏容器与单行/按钮这类小块都会被排除。没有合适容器时返回 null。
     */
    fun findContentBlockBoundsAt(
        service: AccessibilityService,
        rawX: Float,
        rawY: Float,
        screenWidth: Int,
        screenHeight: Int
    ): Rect? {
        val root = service.rootInActiveWindow ?: return null
        try {
            if (shouldSkipWindowRoot(root, service)) return null
            val px = rawX.toInt().coerceIn(0, (screenWidth - 1).coerceAtLeast(0))
            val py = rawY.toInt().coerceIn(0, (screenHeight - 1).coerceAtLeast(0))
            val minWidth = (screenWidth * CONTENT_BLOCK_MIN_WIDTH_FRACTION).toInt()
            val minHeight = (screenHeight * CONTENT_BLOCK_MIN_HEIGHT_FRACTION).toInt()
            val maxHeight = (screenHeight * CONTENT_BLOCK_MAX_HEIGHT_FRACTION).toInt()
            var best: Rect? = null
            var bestArea = Long.MAX_VALUE
            var visited = 0
            fun visit(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > CONTENT_BLOCK_MAX_DEPTH || visited >= TEXT_BLOCK_MAX_NODES) return
                visited++
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (!bounds.contains(px, py)) return
                val w = bounds.width()
                val h = bounds.height()
                if (w >= minWidth && h in minHeight..maxHeight) {
                    val area = w.toLong() * h
                    if (area < bestArea) {
                        bestArea = area
                        best = Rect(bounds)
                    }
                }
                if (depth == CONTENT_BLOCK_MAX_DEPTH) return
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    try {
                        visit(child, depth + 1)
                    } finally {
                        releaseNode(child)
                    }
                }
            }
            visit(root, 0)
            val found = best ?: return null
            found.intersect(Rect(0, 0, screenWidth, screenHeight))
            return found.takeIf { it.width() > 0 && it.height() > 0 }
        } catch (_: Exception) {
            return null
        } finally {
            releaseNode(root)
        }
    }

    /** 按压点处的节点是否为图片控件（图片取词保持小区域，不扩成内容块 OCR）。 */
    fun isImageNodeAt(service: AccessibilityService, rawX: Float, rawY: Float): Boolean {
        val root = service.rootInActiveWindow ?: return false
        try {
            if (shouldSkipWindowRoot(root, service)) return false
            val point = findSmallestNodeContaining(
                root,
                rawX.toInt(),
                rawY.toInt(),
                NodeTraversalBudget(TEXT_BLOCK_MAX_NODES)
            ) ?: return false
            try {
                return isBlockImageNode(point)
            } finally {
                releaseNode(point)
            }
        } catch (_: Exception) {
            return false
        } finally {
            releaseNode(root)
        }
    }

    /**
     * 整块文本择优：块文本为空保持原文本；当前文本为空直接用块文本；
     * 块文本更长且（忽略空白后）包含当前文本时才替换，避免把相邻无关内容拼进取词结果。
     */
    internal fun preferWholeBlockText(current: String?, block: String?): String? {
        val base = current?.trim().orEmpty()
        val candidate = block?.trim().orEmpty()
        if (candidate.isEmpty()) return base.takeIf { it.isNotEmpty() }
        if (base.isEmpty()) return candidate
        if (candidate.length <= base.length) return base
        val compactCandidate = normalizeForBlockCompare(candidate)
        val compactBase = normalizeForBlockCompare(base)
        if (compactBase.isEmpty()) return candidate
        if (compactCandidate.contains(compactBase)) return candidate
        // 富文本节点（emoji/特殊空白/省略号）会让「包含」判断失败：
        // 归一化后原文字符有足够比例出现在块文本里，也认为块文本是它的更大范围。
        if (compactBase.length >= TEXT_BLOCK_MIN_OVERLAP_CHARS) {
            val hit = compactBase.count { it in compactCandidate }
            if (hit >= (compactBase.length * TEXT_BLOCK_OVERLAP_RATIO).toInt()) return candidate
        }
        return base
    }

    /** 整块比较用的归一化：去空白/零宽字符，统一大小写与常见标点变体。 */
    private fun normalizeForBlockCompare(value: String): String = buildString(value.length) {
        for (c in value) {
            when {
                c.isWhitespace() -> Unit
                c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF' -> Unit
                else -> append(c.lowercaseChar())
            }
        }
    }

    /** 按压点所在最小节点（含按压点、面积最小的那个）。返回的节点由调用方释放。 */
    private fun findSmallestNodeContaining(
        node: AccessibilityNodeInfo,
        px: Int,
        py: Int,
        budget: NodeTraversalBudget
    ): AccessibilityNodeInfo? {
        if (!budget.consume()) return null
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.contains(px, py)) return null
        var best: AccessibilityNodeInfo? = copyNode(node)
        var bestArea = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                if (shouldSkipAccessibilityNode(child)) continue
                val found = findSmallestNodeContaining(child, px, py, budget) ?: continue
                val foundBounds = Rect()
                found.getBoundsInScreen(foundBounds)
                val area = foundBounds.width().coerceAtLeast(1) * foundBounds.height().coerceAtLeast(1)
                if (area in 1 until bestArea) {
                    best?.let { releaseNode(it) }
                    best = found
                    bestArea = area
                } else {
                    releaseNode(found)
                }
            } finally {
                releaseNode(child)
            }
        }
        return best
    }

    /**
     * 聚合节点子树文本（自身文字优先；容器无文字则按子节点顺序拼接）。
     * 与拖拽的 extractText 口径一致：节点自身有正文就不再下钻；密码节点跳过；
     * 图片/表情与可点击按钮的描述跳过。
     */
    private fun aggregateBlockText(root: AccessibilityNodeInfo): String? {
        val pieces = ArrayList<String>()
        val seen = LinkedHashSet<String>()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        stack.add(root to 0)
        var visited = 0
        while (stack.isNotEmpty() && visited < TEXT_BLOCK_MAX_NODES) {
            val (node, depth) = stack.removeFirst()
            val owned = node !== root
            visited++
            try {
                if (shouldSkipAccessibilityNode(node)) continue
                if (node.isPassword) continue
                val text = node.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    if (seen.add(text)) pieces.add(text)
                    // 自身文字只是一小段标签（如「显示更多」「翻译」）且还有子节点时，继续收集子树正文；
                    // 自身文字足够长则视为完整正文，不再下钻，避免把按钮文字拼进来。
                    if (node.childCount == 0 || text.length >= TEXT_BLOCK_SELF_TEXT_MAX_FOR_DESCEND) continue
                    if (depth < TEXT_BLOCK_MAX_SUBTREE_DEPTH) {
                        for (i in 0 until node.childCount) {
                            val child = node.getChild(i) ?: continue
                            stack.add(child to depth + 1)
                        }
                    }
                    continue
                }
                if (isBlockImageNode(node)) continue
                if (node.childCount == 0) {
                    val description = node.contentDescription?.toString()?.trim().orEmpty()
                    if (description.isNotEmpty() &&
                        description !in BLOCK_GENERIC_IMAGE_LABELS &&
                        !node.isClickable &&
                        seen.add(description)
                    ) {
                        pieces.add(description)
                    }
                    continue
                }
                if (depth < TEXT_BLOCK_MAX_SUBTREE_DEPTH) {
                    for (i in 0 until node.childCount) {
                        val child = node.getChild(i) ?: continue
                        stack.add(child to depth + 1)
                    }
                }
            } finally {
                if (owned) releaseNode(node)
            }
        }
        return pieces.joinToString("\n").takeIf { it.isNotBlank() }
    }

    /** 整块聚合里的图片节点：图片控件，或叶子节点带泛化图片/表情描述。 */
    private fun isBlockImageNode(node: AccessibilityNodeInfo): Boolean {
        if (!node.text.isNullOrBlank()) return false
        val className = node.className?.toString().orEmpty()
        if (className.endsWith("ImageView") ||
            className == "android.widget.Image" ||
            className.contains("ImageButton")
        ) {
            return true
        }
        if (node.childCount != 0) return false
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.isEmpty()) return false
        val lower = description.lowercase()
        if (lower in BLOCK_GENERIC_IMAGE_LABELS) return true
        val parts = lower.split(Regex("""[\[\]]""")).map { it.trim() }.filter { it.isNotEmpty() }
        return parts.isNotEmpty() && parts.all { it in BLOCK_GENERIC_IMAGE_LABELS }
    }

    internal fun collectTextAtPointInPreview(
        service: AccessibilityService,
        preview: Rect,
        px: Int,
        py: Int
    ): String? {
        var best: TextEntry? = null
        val windowBounds = Rect()
        fun consider(root: AccessibilityNodeInfo) {
            best = pickBetterBoundsTextEntry(
                best,
                findTextEntryAtPointInPreview(root, px, py, preview)
            )
        }
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!windowBounds.contains(px, py)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                consider(root)
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                consider(active)
            } finally {
                releaseNode(active)
            }
        }
        return best?.text?.trim()?.takeIf { it.isNotEmpty() }?.let(::dedupeTextLines)
    }

    internal fun findTextEntryAtPointInPreview(
        node: AccessibilityNodeInfo,
        px: Int,
        py: Int,
        preview: Rect
    ): TextEntry? {
        var best: TextEntry? = null
        val bounds = Rect()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(node)
        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            val owned = current !== node
            try {
                if (shouldSkipAccessibilityNode(current)) continue
                current.getBoundsInScreen(bounds)
                if (!bounds.contains(px, py)) continue
                nodeText(current)?.trim()?.takeIf { it.isNotEmpty() }?.let { text ->
                    val entry = TextEntry(text, bounds.top, bounds.left, bounds.right, bounds.bottom)
                    if (
                        filterEntriesContainedInPreview(listOf(entry), preview).isNotEmpty() ||
                            entryOverlapsPreviewBand(entry, preview)
                    ) {
                        best = pickBetterBoundsTextEntry(best, entry)
                    }
                }
                for (i in 0 until current.childCount) {
                    current.getChild(i)?.let { stack.add(it) }
                }
            } finally {
                if (owned) releaseNode(current)
            }
        }
        return best
    }

    fun findControlBoundsAt(
        service: AccessibilityService,
        rawX: Float,
        rawY: Float,
        activeWindowOnly: Boolean = false,
        maxNodes: Int = DEFAULT_MAX_TRAVERSAL_NODES
    ): Rect? = findControlPreviewAt(service, rawX, rawY, activeWindowOnly, maxNodes)?.rect

    fun findControlPreviewAt(
        service: AccessibilityService,
        rawX: Float,
        rawY: Float,
        activeWindowOnly: Boolean = false,
        maxNodes: Int = DEFAULT_MAX_TRAVERSAL_NODES
    ): PreviewBoundsEntry? {
        val px = rawX.toInt()
        val py = rawY.toInt()
        val nodeBounds = Rect()
        val budget = NodeTraversalBudget(maxNodes)
        if (activeWindowOnly) {
            val active = service.rootInActiveWindow ?: return null
            if (shouldSkipWindowRoot(active, service)) {
                releaseNode(active)
                return null
            }
            return try {
                findControlBoundsInNode(active, px, py, nodeBounds, budget)
            } finally {
                releaseNode(active)
            }
        }
        var best: PreviewBoundsEntry? = null
        val windowBounds = Rect()
        val visitedWindowIds = HashSet<Int>(8)
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!windowBounds.contains(px, py)) continue
            val root = window.root ?: continue
            visitedWindowIds.add(window.id)
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                best = pickBetterBoundsCandidate(
                    best,
                    findControlBoundsInNode(root, px, py, nodeBounds, budget)
                )
            } finally {
                releaseNode(root)
            }
            if (budget.visited >= maxNodes) break
        }
        val active = if (budget.visited < maxNodes) service.rootInActiveWindow else null
        if (active != null) {
            try {
                if (!visitedWindowIds.contains(active.windowId) &&
                    !shouldSkipWindowRoot(active, service)
                ) {
                    best = pickBetterBoundsCandidate(
                        best,
                        findControlBoundsInNode(active, px, py, nodeBounds, budget)
                    )
                }
            } finally {
                releaseNode(active)
            }
        }
        return best
    }

    data class PreviewBoundsEntry(
        val rect: Rect,
        val score: Int,
        val hasNodeText: Boolean = false,
        val isImage: Boolean = false
    )

    data class ScreenTextBlock(
        val text: String,
        val bounds: Rect
    )

    /**
     * Full-screen text blocks for universal copy: same traversal rules as float-ball pick
     * ([includeNodeForPickTraversal], [nodeText], ancestor filtering), with optional package exclusion.
     */
    fun collectAllScreenTextBlocks(
        service: AccessibilityService,
        excludePackageNames: Set<String> = emptySet()
    ): List<ScreenTextBlock> {
        val (screenW, screenH) = FloatBallOcrRegions.accessibilityScreenSizePx(service)
        if (screenW <= 0 || screenH <= 0) return emptyList()
        val screenRect = Rect(0, 0, screenW, screenH)
        val entries = collectScreenTextEntries(service, screenRect, excludePackageNames)
        return entriesToScreenTextBlocks(entries)
    }

    /** Text blocks from a single accessibility root (active window is a foreign app). */
    fun collectScreenTextBlocksFromRoot(
        root: AccessibilityNodeInfo?,
        service: AccessibilityService
    ): List<ScreenTextBlock> {
        if (root == null) return emptyList()
        val (screenW, screenH) = FloatBallOcrRegions.accessibilityScreenSizePx(service)
        if (screenW <= 0 || screenH <= 0) return emptyList()
        val screenRect = Rect(0, 0, screenW, screenH)
        val entries = ArrayList<TextEntry>()
        val seen = LinkedHashSet<String>()
        collectIntersectingTextsWithBoundsDedupe(
            root,
            screenRect,
            entries,
            seen,
            ::includeNodeForPickTraversal,
            ::nodeText
        )
        return entriesToScreenTextBlocks(entries)
    }

    data class FloatBallBoundsCacheSnapshot(
        val preview: List<PreviewBoundsEntry>,
        val editable: List<PreviewBoundsEntry>,
    )

    /**
     * One DFS pass for float-ball preview (and optional editable lists). FV u0/t0: active root
     * first, then other [AccessibilityService.getWindows] (single publish when this returns).
     */
    fun collectFloatBallBoundsCache(
        service: AccessibilityService,
        collectPreview: Boolean = true,
        collectEditable: Boolean = false,
    ): FloatBallBoundsCacheSnapshot {
        if (!collectPreview && !collectEditable) {
            return FloatBallBoundsCacheSnapshot(emptyList(), emptyList())
        }
        val previewResults = if (collectPreview) ArrayList<PreviewBoundsEntry>(256) else null
        val editableResults = if (collectEditable) ArrayList<PreviewBoundsEntry>(64) else null
        val nodeBounds = Rect()
        val budget = NodeTraversalBudget(DEFAULT_MAX_TRAVERSAL_NODES)
        val active = service.rootInActiveWindow
        var activeWindowId = Int.MIN_VALUE
        if (active != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                activeWindowId = active.windowId
            }
            appendFloatBallBoundsFromRoot(
                service = service,
                root = active,
                previewResults = previewResults,
                editableResults = editableResults,
                nodeBounds = nodeBounds,
                budget = budget
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val windows = service.windows
            if (windows != null) {
                for (window in windows) {
                    if (shouldSkipPickWindow(window)) continue
                    if (window.id == activeWindowId) continue
                    val root = window.root ?: continue
                    appendFloatBallBoundsFromRoot(
                        service = service,
                        root = root,
                        previewResults = previewResults,
                        editableResults = editableResults,
                        nodeBounds = nodeBounds,
                        budget = budget
                    )
                }
            }
        }
        return FloatBallBoundsCacheSnapshot(
            preview = previewResults ?: emptyList(),
            editable = editableResults ?: emptyList(),
        )
    }

    private fun appendFloatBallBoundsFromRoot(
        service: AccessibilityService,
        root: AccessibilityNodeInfo,
        previewResults: MutableList<PreviewBoundsEntry>?,
        editableResults: MutableList<PreviewBoundsEntry>?,
        nodeBounds: Rect,
        budget: NodeTraversalBudget
    ) {
        if (shouldSkipWindowRoot(root, service)) {
            releaseNode(root)
            return
        }
        try {
            collectFloatBallBoundsInNode(root, previewResults, editableResults, nodeBounds, budget)
        } finally {
            releaseNode(root)
        }
    }

    /**
     * Full-tree preview bounds cache (FV G4 / o1.u). Built once on a background thread,
     * then hit-tested on every drag MOVE via [hitTestPreviewBounds].
     */
    fun collectPreviewBoundsCache(service: AccessibilityService): List<PreviewBoundsEntry> {
        return collectFloatBallBoundsCache(service, collectPreview = true, collectEditable = false).preview
    }

    /** FV o1.getSelectedRect: point-in-rect over cached candidates, best score wins. */
    fun hitTestPreviewBounds(
        entries: List<PreviewBoundsEntry>,
        px: Int,
        py: Int
    ): PreviewBoundsEntry? {
        var best: PreviewBoundsEntry? = null
        for (entry in entries) {
            if (!entry.rect.contains(px, py)) continue
            if (best == null || entry.score < best.score) {
                best = entry
            }
        }
        return best
    }

    /**
     * Editable / paste-target bounds for float-ball drag-paste (FV p1 list).
     * Built once per cache refresh; hit-test prefers the smallest containing rect.
     */
    fun collectEditableBoundsCache(service: AccessibilityService): List<PreviewBoundsEntry> {
        return collectFloatBallBoundsCache(service, collectPreview = false, collectEditable = true).editable
    }

    fun hitTestEditableBounds(
        entries: List<PreviewBoundsEntry>,
        px: Int,
        py: Int
    ): Rect? {
        var best: PreviewBoundsEntry? = null
        for (entry in entries) {
            if (!entry.rect.contains(px, py)) continue
            if (best == null || entry.score < best.score) {
                best = entry
            }
        }
        return best?.rect
    }

    private fun collectFloatBallBoundsInNode(
        node: AccessibilityNodeInfo,
        previewResults: MutableList<PreviewBoundsEntry>?,
        editableResults: MutableList<PreviewBoundsEntry>?,
        bounds: Rect,
        budget: NodeTraversalBudget
    ) {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(node)
        while (stack.isNotEmpty()) {
            if (!budget.consume()) break
            val current = stack.removeLast()
            val owned = current !== node
            try {
                if (shouldSkipAccessibilityNode(current)) continue
                current.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    val area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1)
                    if (previewResults != null &&
                        includeNodeForPickTraversal(current) &&
                        isMeaningfulPickTarget(current)
                    ) {
                        previewResults.add(previewBoundsEntry(current, bounds, area))
                    }
                    if (editableResults != null && ClipboardPasteHelper.isPasteTarget(current)) {
                        editableResults.add(PreviewBoundsEntry(Rect(bounds), area))
                    }
                }
                for (i in current.childCount - 1 downTo 0) {
                    val child = current.getChild(i) ?: continue
                    stack.addLast(child)
                }
            } finally {
                if (owned) releaseNode(current)
            }
        }
    }

    private fun previewBoundsEntry(node: AccessibilityNodeInfo, bounds: Rect, area: Int): PreviewBoundsEntry {
        val isImage = when (node.className?.toString()) {
            "android.widget.Image", "android.widget.ImageView", "android.widget.ImageButton" -> true
            else -> false
        }
        val hasNodeText = if (isImage) {
            !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank()
        } else {
            nodeText(node) != null
        }
        return PreviewBoundsEntry(
            rect = Rect(bounds),
            score = controlTargetScore(node) * 1_000_000 + area,
            hasNodeText = hasNodeText,
            isImage = isImage,
        )
    }

    private fun pickBetterBoundsCandidate(
        current: PreviewBoundsEntry?,
        next: PreviewBoundsEntry?
    ): PreviewBoundsEntry? {
        if (next == null) return current
        if (current == null) return next
        return if (next.score < current.score) next else current
    }

    private fun controlTargetScore(node: AccessibilityNodeInfo): Int {
        if (!node.text.isNullOrBlank()) return 0
        if (!node.contentDescription.isNullOrBlank()) return 1
        val className = node.className?.toString().orEmpty()
        if (className.contains("TextView", ignoreCase = true)) return 2
        if (node.isClickable || node.isFocusable || node.isLongClickable) return 3
        return 4
    }

    private fun findControlBoundsInNode(
        node: AccessibilityNodeInfo,
        px: Int,
        py: Int,
        bounds: Rect,
        budget: NodeTraversalBudget
    ): PreviewBoundsEntry? {
        var best: PreviewBoundsEntry? = null
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val childBounds = Rect()
        stack.addLast(node)
        while (stack.isNotEmpty()) {
            if (!budget.consume()) break
            val current = stack.removeLast()
            val owned = current !== node
            try {
                if (shouldSkipAccessibilityNode(current)) continue
                current.getBoundsInScreen(bounds)
                if (!bounds.contains(px, py)) continue
                if (includeNodeForPickTraversal(current) && isMeaningfulPickTarget(current)) {
                    val area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1)
                    best = pickBetterBoundsCandidate(best, previewBoundsEntry(current, bounds, area))
                }
                for (i in current.childCount - 1 downTo 0) {
                    val child = current.getChild(i) ?: continue
                    var keepChild = false
                    try {
                        child.getBoundsInScreen(childBounds)
                        if (childBounds.contains(px, py)) {
                            stack.addLast(child)
                            keepChild = true
                        }
                    } finally {
                        if (!keepChild) releaseNode(child)
                    }
                }
            } finally {
                if (owned) releaseNode(current)
            }
        }
        return best
    }

    private fun isMeaningfulPickTarget(node: AccessibilityNodeInfo): Boolean {
        if (!node.text.isNullOrBlank()) return true
        if (!node.contentDescription.isNullOrBlank()) return true
        if (node.isClickable || node.isFocusable || node.isLongClickable) return true
        return false
    }

    fun collectTextInRect(service: AccessibilityService, rect: Rect): String {
        if (rect.width() <= 0 || rect.height() <= 0) return ""
        val normalized = Rect(rect)
        val entries = collectIntersectingTextEntries(service, normalized)
        return dedupeTextLines(joinSortedTexts(filterOutAncestorTextEntries(entries)))
    }

    /**
     * Text for a float-ball preview box: by default leaf text fully inside the preview rect;
     * parent-chain / longest metadata only when the box has no usable text (Reddit headers, etc.).
     */
    fun collectTextForPreviewRect(service: AccessibilityService, previewRect: Rect): String {
        if (previewRect.width() <= 0 || previewRect.height() <= 0) return ""
        val normalized = Rect(previewRect)
        val previewArea = normalized.width().coerceAtLeast(1) * normalized.height().coerceAtLeast(1)
        val px = normalized.exactCenterX().toInt()
        val py = normalized.exactCenterY().toInt()
        val scan = scanPreviewRect(service, normalized, px, py, previewArea)
        val exactEntry = scan.exactEntry
        if (exactEntry != null && boundsNearlyMatch(exactEntry, normalized)) {
            scan.deepestNode?.let { releaseNode(it) }
            return dedupeTextLines(exactEntry.text)
        }
        val containedEntries = filterEntriesContainedInPreview(scan.intersectingEntries, normalized)
        val primaryContained = collectPrimaryTextEntriesForPreview(service, normalized)
        val leafContained = primaryContained.ifEmpty {
            filterOutAncestorTextEntries(containedEntries)
        }
        val strictContainedText = joinSortedTexts(leafContained).trim()
        val exactMatchesPreview = exactEntry != null && boundsNearlyMatch(exactEntry, normalized)
        if (strictContainedText.isNotEmpty() &&
            !previewContainedNeedsMetadataExpansion(
                leafContained = leafContained,
                exactText = exactEntry?.text,
                exactMatchesPreview = exactMatchesPreview,
                previewArea = previewArea,
                exactArea = exactEntry?.area ?: 0
            )
        ) {
            scan.deepestNode?.let { releaseNode(it) }
            return dedupeTextLines(strictContainedText)
        }
        if (isPreviewNarrowBand(normalized)) {
            collectTextAtPointInPreview(service, normalized, px, py)?.let { pointText ->
                scan.deepestNode?.let { releaseNode(it) }
                return dedupeTextLines(pointText)
            }
            scan.deepestNode?.let { releaseNode(it) }
            if (strictContainedText.isNotEmpty()) {
                return dedupeTextLines(strictContainedText)
            }
            return dedupeTextLines(joinSortedTexts(leafContained))
        }
        val parentChainMetadata = scan.deepestNode?.let {
            findLongestMetadataOnParentChain(it, previewArea, normalized)
        }
        scan.deepestNode?.let { releaseNode(it) }
        val longestIntersecting = primaryContained.maxByOrNull { it.text.length }?.text
            ?: containedEntries.maxByOrNull { it.text.length }?.text
        pickBestPreviewMetadata(
            exactText = exactEntry?.text,
            exactMatchesPreview = exactMatchesPreview,
            exactArea = exactEntry?.area ?: 0,
            previewArea = previewArea,
            centerMetadata = scan.centerMetadata,
            parentChainMetadata = parentChainMetadata,
            intersectingLongest = longestIntersecting,
            primaryContainedJoined = strictContainedText.takeIf { it.isNotEmpty() }
        )?.let { matched ->
            return dedupeTextLines(matched)
        }
        scan.smallestContaining?.text?.takeIf { text ->
            text.isNotBlank() && !previewMetadataLikelyBeyondRect(text, previewArea)
        }?.let { matched ->
            return dedupeTextLines(matched)
        }
        val fallbackContained = primaryContained.ifEmpty {
            filterOutAncestorTextEntries(containedEntries)
        }
        return dedupeTextLines(joinSortedTexts(fallbackContained))
    }

    /**
     * Primary [nodeText] under the preview rect (no descendant metadata aggregation).
     * Includes entries whose bounds are inside the rect or cover the preview center (Douyin row chips).
     */
    internal fun collectPrimaryTextEntriesForPreview(
        service: AccessibilityService,
        preview: Rect
    ): List<TextEntry> {
        val intersecting = collectIntersectingTextEntries(service, preview)
        return filterOutAncestorTextEntries(filterPrimaryTextEntriesForPreview(intersecting, preview))
    }

    internal fun filterPrimaryTextEntriesForPreview(
        entries: List<TextEntry>,
        preview: Rect
    ): List<TextEntry> {
        if (entries.isEmpty()) return entries
        if (isPreviewNarrowBand(preview)) {
            return entries.filter { entry ->
                filterEntriesContainedInPreview(listOf(entry), preview).isNotEmpty() ||
                    entryOverlapsPreviewBand(entry, preview)
            }
        }
        val cx = preview.exactCenterX()
        val cy = preview.exactCenterY()
        return entries.filter { entry ->
            filterEntriesContainedInPreview(listOf(entry), preview).isNotEmpty() ||
                (
                    entry.left <= cx && entry.right >= cx &&
                        entry.top <= cy && entry.bottom >= cy
                    )
        }
    }

    internal fun entryOverlapsPreviewBand(
        entry: TextEntry,
        preview: Rect,
        minOverlapFraction: Float = 0.35f
    ): Boolean {
        val overlapTop = maxOf(entry.top, preview.top)
        val overlapBottom = minOf(entry.bottom, preview.bottom)
        if (overlapBottom <= overlapTop) return false
        val overlapHeight = overlapBottom - overlapTop
        val previewHeight = preview.height().coerceAtLeast(1)
        return overlapHeight >= previewHeight * minOverlapFraction
    }

    internal fun isPreviewNarrowBand(preview: Rect): Boolean {
        val height = preview.height().coerceAtLeast(1)
        val width = preview.width().coerceAtLeast(1)
        return height <= PREVIEW_NARROW_BAND_MAX_HEIGHT_PX || height * 4 <= width
    }

    internal fun shouldAllowPreviewDescendantAggregate(
        nodeBounds: Rect,
        preview: Rect,
        previewArea: Int
    ): Boolean {
        if (boundsNearlyMatch(nodeBounds, preview)) return true
        if (!rectContains(nodeBounds, preview)) return false
        val nodeArea = nodeBounds.width().coerceAtLeast(1) * nodeBounds.height().coerceAtLeast(1)
        return nodeArea <= previewArea * PREVIEW_AGGREGATE_MAX_AREA_MULTIPLIER
    }

    /** Reject list-wide aggregates when the preview box is a small target (comment expand row, etc.). */
    internal fun previewMetadataLikelyBeyondRect(text: String, previewArea: Int): Boolean {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size <= 2) return false
        return text.length > 80 && previewArea < 120_000
    }

    internal fun shouldRejectExpandedPreviewMetadata(
        candidate: String,
        primaryContainedJoined: String?,
        previewArea: Int
    ): Boolean {
        if (previewMetadataLikelyBeyondRect(candidate, previewArea)) return true
        val primary = primaryContainedJoined?.trim().orEmpty()
        if (primary.isEmpty()) return false
        val primaryLines = primary.lineSequence().map { it.trim() }.count { it.isNotEmpty() }
        val candidateLines = candidate.lineSequence().map { it.trim() }.count { it.isNotEmpty() }
        if (candidateLines > primaryLines + 1 &&
            candidate.length > primary.length + PREVIEW_LONGEST_UPGRADE_MIN_EXTRA
        ) {
            return true
        }
        return false
    }

    private data class PreviewRectScanResult(
        val exactEntry: TextEntry?,
        val intersectingEntries: List<TextEntry>,
        val centerMetadata: String?,
        val deepestNode: AccessibilityNodeInfo?,
        val smallestContaining: TextEntry?
    )

    private fun scanPreviewRect(
        service: AccessibilityService,
        preview: Rect,
        px: Int,
        py: Int,
        previewArea: Int
    ): PreviewRectScanResult {
        var exactEntry: TextEntry? = null
        var smallestContaining: TextEntry? = null
        var deepestNode: AccessibilityNodeInfo? = null
        var deepestArea = Int.MAX_VALUE
        var centerMetadata: String? = null
        var centerMetadataLen = 0
        val intersectingEntries = ArrayList<TextEntry>()
        val intersectSeen = LinkedHashSet<String>()
        val bounds = Rect()
        val childBounds = Rect()
        val windowBounds = Rect()
        val scannedRoots = HashSet<Int>()
        var qqExactReady = false

        fun visitNode(node: AccessibilityNodeInfo) {
            if (qqExactReady || shouldSkipAccessibilityNode(node)) return
            node.getBoundsInScreen(bounds)
            if (!Rect.intersects(bounds, preview) && !bounds.contains(px, py)) return
            val intersects = Rect.intersects(bounds, preview)
            val containsPoint = bounds.contains(px, py)
            if (includeNodeForPickTraversal(node) && boundsNearlyMatch(bounds, preview)) {
                nodeText(node)?.trim()?.takeIf { it.isNotEmpty() }?.let { text ->
                    exactEntry = pickBetterBoundsTextEntry(
                        exactEntry,
                        TextEntry(text, bounds.top, bounds.left, bounds.right, bounds.bottom)
                    )
                    exactEntry?.let { entry ->
                        if (boundsNearlyMatch(entry, preview) && entry.area >= previewArea / 2) {
                            qqExactReady = true
                            return
                        }
                    }
                }
            }
            if (includeNodeForPreviewTextTraversal(node)) {
                if (intersects) {
                    nodePreviewMetadata(node, preview)?.let { raw ->
                        val text = raw.trim()
                        if (text.isNotEmpty() && intersectSeen.add(text)) {
                            intersectingEntries.add(
                                TextEntry(text, bounds.top, bounds.left, bounds.right, bounds.bottom)
                            )
                        }
                    }
                }
                if (rectContains(bounds, preview)) {
                    nodePreviewMetadata(node, preview)?.let { raw ->
                        val text = raw.trim()
                        if (text.isNotEmpty()) {
                            smallestContaining = pickBetterBoundsTextEntry(
                                smallestContaining,
                                TextEntry(text, bounds.top, bounds.left, bounds.right, bounds.bottom)
                            )
                        }
                    }
                }
                if (containsPoint) {
                    val area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1)
                    if (area < deepestArea) {
                        deepestArea = area
                        deepestNode?.let { releaseNode(it) }
                        deepestNode = copyNode(node)
                    }
                    if (isMetadataBoundsRelevant(bounds, preview, previewArea)) {
                        nodePreviewMetadata(node, preview)?.let { raw ->
                            val text = raw.trim()
                            if (text.length > centerMetadataLen) {
                                centerMetadataLen = text.length
                                centerMetadata = text
                            }
                        }
                    }
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                try {
                    child.getBoundsInScreen(childBounds)
                    if (!Rect.intersects(childBounds, preview) && !childBounds.contains(px, py)) continue
                    visitNode(child)
                } finally {
                    releaseNode(child)
                }
            }
        }

        fun scanRoot(root: AccessibilityNodeInfo) {
            if (qqExactReady) return
            val token = System.identityHashCode(root)
            if (!scannedRoots.add(token)) return
            visitNode(root)
        }

        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!Rect.intersects(windowBounds, preview) && !windowBounds.contains(px, py)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                scanRoot(root)
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                scanRoot(active)
            } finally {
                releaseNode(active)
            }
        }
        return PreviewRectScanResult(
            exactEntry = exactEntry,
            intersectingEntries = intersectingEntries,
            centerMetadata = centerMetadata,
            deepestNode = deepestNode,
            smallestContaining = smallestContaining
        )
    }

    internal fun filterEntriesContainedInPreview(
        entries: List<TextEntry>,
        preview: Rect,
        slackPx: Int = 3
    ): List<TextEntry> {
        val left = preview.left - slackPx
        val top = preview.top - slackPx
        val right = preview.right + slackPx
        val bottom = preview.bottom + slackPx
        return entries.filter { entry ->
            entry.left >= left &&
                entry.top >= top &&
                entry.right <= right &&
                entry.bottom <= bottom
        }
    }

    internal fun boundsNearlyMatch(entry: TextEntry, target: Rect, slackPx: Int = 3): Boolean {
        return boundsNearlyMatch(
            Rect(entry.left, entry.top, entry.right, entry.bottom),
            target,
            slackPx
        )
    }

    /**
     * When false, [collectTextForPreviewRect] returns only leaf text inside the preview rect
     * (short video side counts, QQ rows). When true, allow parent-chain / longest metadata
     * (empty box, Reddit flair, multi-line weak labels).
     */
    internal fun previewContainedNeedsMetadataExpansion(
        leafContained: List<TextEntry>,
        exactText: String?,
        exactMatchesPreview: Boolean,
        previewArea: Int,
        exactArea: Int = 0
    ): Boolean {
        val joined = joinSortedTexts(leafContained).trim()
        if (joined.isEmpty()) return true
        if (exactMatchesPreview) return false

        val exact = exactText?.trim().orEmpty()
        val lines = joined.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

        if (exact.isNotEmpty() && lines.size == 1 &&
            lines[0].length < PREVIEW_LONGEST_UPGRADE_MIN_EXTRA &&
            (joined == exact || lines[0] == exact)
        ) {
            return true
        }

        if (isWeakA11yPickResult(joined) && lines.size > 1) {
            return true
        }

        if (exact.isNotEmpty() &&
            shouldUpgradePreviewExactToLongest(
                exact,
                joined.takeIf { it.length > exact.length },
                previewArea,
                exactArea
            )
        ) {
            return true
        }

        return false
    }

    internal fun shouldUpgradePreviewExactToLongest(
        exactText: String,
        longestText: String?,
        previewArea: Int,
        exactArea: Int
    ): Boolean {
        if (longestText.isNullOrBlank()) return false
        if (longestText.length < exactText.length + PREVIEW_LONGEST_UPGRADE_MIN_EXTRA) return false
        // QQ row: exact node already fills the preview — don't swap in list-wide metadata.
        if (previewArea > 0 && exactArea >= previewArea / 2) return false
        return true
    }

    internal fun pickBestPreviewMetadata(
        exactText: String?,
        exactMatchesPreview: Boolean,
        exactArea: Int = 0,
        previewArea: Int = 0,
        centerMetadata: String?,
        parentChainMetadata: String? = null,
        intersectingLongest: String?,
        primaryContainedJoined: String? = null
    ): String? {
        val exact = exactText?.trim()?.takeIf { it.isNotEmpty() }
        fun filtered(value: String?): String? {
            val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return if (shouldRejectExpandedPreviewMetadata(trimmed, primaryContainedJoined, previewArea)) {
                null
            } else {
                trimmed
            }
        }
        val center = filtered(centerMetadata)
        val parentChain = filtered(parentChainMetadata)
        val intersecting = filtered(intersectingLongest)
        val alternative = listOfNotNull(center, parentChain, intersecting).maxByOrNull { it.length }
        if (exact != null && exactMatchesPreview) {
            return exact
        }
        if (exact != null &&
            !shouldUpgradePreviewExactToLongest(exact, alternative, previewArea, exactArea)
        ) {
            return exact
        }
        return listOfNotNull(center, parentChain, intersecting, exact).maxByOrNull { it.length }
    }

    internal data class TextCandidate(
        val text: String,
        val area: Int,
        val isPrimaryText: Boolean
    )

    internal fun pickBetterCandidate(current: TextCandidate?, next: TextCandidate?): TextCandidate? {
        if (next == null) return current
        if (current == null) return next
        return TEXT_CANDIDATE_ORDER.compare(current, next).let { order ->
            if (order <= 0) current else next
        }
    }

    /**
     * Smallest text-bearing bounds at [px],[py]; scans the full subtree.
     */
    internal fun findTextAtNode(node: AccessibilityNodeInfo, px: Int, py: Int): String? =
        findTextCandidateAtNode(node, px, py)?.text

    internal fun findTextCandidateAtNode(
        node: AccessibilityNodeInfo,
        px: Int,
        py: Int
    ): TextCandidate? {
        var best: TextCandidate? = null
        val bounds = Rect()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(node)
        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            val owned = current !== node
            try {
                current.getBoundsInScreen(bounds)
                if (shouldSkipAccessibilityNode(current)) continue
                if (includeNodeForPickTraversal(current) && bounds.contains(px, py)) {
                    best = pickBetterCandidate(best, textCandidateAt(bounds, current))
                }
                for (i in 0 until current.childCount) {
                    current.getChild(i)?.let { stack.add(it) }
                }
            } finally {
                if (owned) releaseNode(current)
            }
        }
        return best
    }

    private val TEXT_CANDIDATE_ORDER = compareBy<TextCandidate> { it.area }
        .thenByDescending { it.isPrimaryText }
        .thenByDescending { it.text.length }

    internal fun joinSortedTexts(entries: List<TextEntry>, seen: LinkedHashSet<String> = LinkedHashSet()): String {
        return entries
            .sortedWith(compareBy<TextEntry> { it.top }.thenBy { it.left })
            .mapNotNull { entry ->
                val text = entry.text.trim()
                if (text.isEmpty() || !seen.add(text)) null else text
            }
            .joinToString("\n")
    }

    internal data class TextEntry(
        val text: String,
        val top: Int,
        val left: Int,
        val right: Int,
        val bottom: Int
    ) {
        val area: Int get() = (right - left).coerceAtLeast(1) * (bottom - top).coerceAtLeast(1)
    }

    internal fun filterOutAncestorTextEntries(entries: List<TextEntry>): List<TextEntry> {
        if (entries.size <= 1) return entries
        return entries.filter { candidate ->
            !entries.any { other ->
                candidate !== other &&
                    rectContains(candidate, other) &&
                    other.area < candidate.area
            }
        }
    }

    private fun entriesToScreenTextBlocks(entries: List<TextEntry>): List<ScreenTextBlock> {
        val filtered = filterOutAncestorTextEntries(entries)
        val seen = LinkedHashSet<String>()
        val result = ArrayList<ScreenTextBlock>(filtered.size)
        for (entry in filtered) {
            val bounds = Rect(entry.left, entry.top, entry.right, entry.bottom)
            if (bounds.isEmpty) continue
            val key = "$bounds|${entry.text}"
            if (!seen.add(key)) continue
            result.add(ScreenTextBlock(entry.text, bounds))
        }
        result.sortWith(compareBy({ it.bounds.top }, { it.bounds.left }))
        return result
    }

    private fun collectScreenTextEntries(
        service: AccessibilityService,
        rect: Rect,
        excludePackageNames: Set<String>
    ): List<TextEntry> {
        val entries = ArrayList<TextEntry>()
        val seen = LinkedHashSet<String>()
        val windowBounds = Rect()
        val scannedRoots = HashSet<Int>()
        fun scanRoot(root: AccessibilityNodeInfo) {
            val token = System.identityHashCode(root)
            if (!scannedRoots.add(token)) return
            val packageName = root.packageName?.toString()
            if (!packageName.isNullOrBlank() && packageName in excludePackageNames) return
            collectIntersectingTextsWithBoundsDedupe(
                root,
                rect,
                entries,
                seen,
                ::includeNodeForPickTraversal,
                ::nodeText
            )
        }
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!Rect.intersects(windowBounds, rect)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                scanRoot(root)
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                scanRoot(active)
            } finally {
                releaseNode(active)
            }
        }
        return entries
    }

    private fun collectIntersectingTextsWithBoundsDedupe(
        root: AccessibilityNodeInfo,
        rect: Rect,
        out: MutableList<TextEntry>,
        seen: MutableSet<String>,
        includeNode: (AccessibilityNodeInfo) -> Boolean,
        readNodeText: (AccessibilityNodeInfo) -> String?
    ) {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        val bounds = Rect()
        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            val owned = node !== root
            try {
                if (!includeNode(node)) continue
                if (shouldSkipAccessibilityNode(node)) continue
                node.getBoundsInScreen(bounds)
                if (!Rect.intersects(bounds, rect)) continue
                readNodeText(node)?.let { raw ->
                    val text = raw.trim()
                    if (text.isNotEmpty()) {
                        val key = "${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}|$text"
                        if (seen.add(key)) {
                            out.add(
                                TextEntry(
                                    text = text,
                                    top = bounds.top,
                                    left = bounds.left,
                                    right = bounds.right,
                                    bottom = bounds.bottom
                                )
                            )
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { stack.add(it) }
                }
            } finally {
                if (owned) releaseNode(node)
            }
        }
    }

    private fun rectContains(outer: TextEntry, inner: TextEntry): Boolean {
        return outer.left <= inner.left &&
            outer.top <= inner.top &&
            outer.right >= inner.right &&
            outer.bottom >= inner.bottom
    }

    private fun boundsNearlyMatch(a: Rect, b: Rect, slackPx: Int = 3): Boolean {
        return kotlin.math.abs(a.left - b.left) <= slackPx &&
            kotlin.math.abs(a.top - b.top) <= slackPx &&
            kotlin.math.abs(a.right - b.right) <= slackPx &&
            kotlin.math.abs(a.bottom - b.bottom) <= slackPx
    }

    private fun collectIntersectingTextEntries(
        service: AccessibilityService,
        rect: Rect,
        includeNode: (AccessibilityNodeInfo) -> Boolean = ::includeNodeForPickTraversal,
        readNodeText: (AccessibilityNodeInfo) -> String? = ::nodeText
    ): List<TextEntry> {
        val entries = ArrayList<TextEntry>()
        val seen = LinkedHashSet<String>()
        val windowBounds = Rect()
        val scannedRoots = HashSet<Int>()
        fun scanRoot(root: AccessibilityNodeInfo) {
            val token = System.identityHashCode(root)
            if (!scannedRoots.add(token)) return
            collectIntersectingTexts(root, rect, entries, seen, includeNode, readNodeText)
        }
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!Rect.intersects(windowBounds, rect)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                scanRoot(root)
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                scanRoot(active)
            } finally {
                releaseNode(active)
            }
        }
        return entries
    }

    private fun findExactBoundsMatchEntry(
        service: AccessibilityService,
        target: Rect
    ): TextEntry? {
        var best: TextEntry? = null
        val windowBounds = Rect()
        val scannedRoots = HashSet<Int>()
        fun scanRoot(root: AccessibilityNodeInfo) {
            val token = System.identityHashCode(root)
            if (!scannedRoots.add(token)) return
            best = pickBetterBoundsTextEntry(
                best,
                findBoundsTextEntry(
                    root,
                    target,
                    ::includeNodeForPickTraversal,
                    ::nodeText
                ) { nodeBounds, preview -> boundsNearlyMatch(nodeBounds, preview) }
            )
        }
        for (window in service.windows) {
            if (shouldSkipPickWindow(window)) continue
            window.getBoundsInScreen(windowBounds)
            if (!Rect.intersects(windowBounds, target)) continue
            val root = window.root ?: continue
            if (shouldSkipWindowRoot(root, service)) {
                releaseNode(root)
                continue
            }
            try {
                scanRoot(root)
            } finally {
                releaseNode(root)
            }
        }
        val active = service.rootInActiveWindow
        if (active != null && !shouldSkipWindowRoot(active, service)) {
            try {
                scanRoot(active)
            } finally {
                releaseNode(active)
            }
        }
        return best
    }

    private fun findTextOnBoundsMatch(service: AccessibilityService, target: Rect): String? =
        findExactBoundsMatchEntry(service, target)?.text

    private fun findLongestMetadataOnParentChain(
        leaf: AccessibilityNodeInfo,
        previewArea: Int,
        preview: Rect
    ): String? {
        var best: String? = null
        val owned = ArrayList<AccessibilityNodeInfo>()
        val bounds = Rect()
        var current: AccessibilityNodeInfo? = copyNode(leaf)
        try {
            while (current != null && owned.size < 16) {
                current.getBoundsInScreen(bounds)
                if (isMetadataBoundsRelevant(bounds, preview, previewArea)) {
                    previewMetadataForParentChain(current, bounds, preview, previewArea)?.let { text ->
                        val currentBest = best
                        if (currentBest == null || text.length > currentBest.length) best = text
                    }
                }
                owned.add(current)
                current = current.parent
            }
        } finally {
            owned.forEach { releaseNode(it) }
        }
        return best
    }

    private fun previewMetadataForParentChain(
        node: AccessibilityNodeInfo,
        bounds: Rect,
        preview: Rect,
        previewArea: Int
    ): String? {
        return if (shouldAllowPreviewDescendantAggregate(bounds, preview, previewArea)) {
            nodePreviewMetadata(node, preview)
        } else {
            nodeDirectPreviewMetadata(node)
        }
    }

    private fun nodeDirectPreviewMetadata(node: AccessibilityNodeInfo): String? {
        if (shouldSkipAccessibilityNode(node)) return null
        val candidates = ArrayList<String>()
        previewNodeText(node)?.let { candidates.add(it) }
        accessibilityActionLabels(node)?.let { candidates.add(it) }
        node.paneTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(it) }
        node.tooltipText?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(it) }
        return candidates.maxByOrNull { it.length }
    }

    private fun isMetadataBoundsRelevant(
        bounds: Rect,
        preview: Rect? = null,
        previewArea: Int,
        maxAreaMultiplier: Int = 40
    ): Boolean {
        val area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1)
        if (area > previewArea * maxAreaMultiplier) return false
        if (preview != null) {
            val containedInPreview = bounds.left >= preview.left - 3 &&
                bounds.top >= preview.top - 3 &&
                bounds.right <= preview.right + 3 &&
                bounds.bottom <= preview.bottom + 3
            if (containedInPreview) return true
        }
        return area <= previewArea * maxAreaMultiplier
    }

    private fun rectContains(outer: Rect, inner: Rect, slackPx: Int = 3): Boolean {
        return outer.left <= inner.left + slackPx &&
            outer.top <= inner.top + slackPx &&
            outer.right >= inner.right - slackPx &&
            outer.bottom >= inner.bottom - slackPx
    }

    private fun pickBetterBoundsTextEntry(current: TextEntry?, next: TextEntry?): TextEntry? {
        if (next == null) return current
        if (current == null) return next
        return if (next.area < current.area) next else current
    }

    private fun findBoundsTextEntry(
        node: AccessibilityNodeInfo,
        target: Rect,
        includeNode: (AccessibilityNodeInfo) -> Boolean,
        readNodeText: (AccessibilityNodeInfo) -> String?,
        boundsMatch: (nodeBounds: Rect, preview: Rect) -> Boolean
    ): TextEntry? {
        var best: TextEntry? = null
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val bounds = Rect()
        stack.add(node)
        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            val owned = current !== node
            try {
                if (!includeNode(current)) continue
                if (shouldSkipAccessibilityNode(current)) continue
                current.getBoundsInScreen(bounds)
                if (boundsMatch(bounds, target)) {
                    readNodeText(current)?.let { raw ->
                        val text = raw.trim()
                        if (text.isNotEmpty()) {
                            val entry = TextEntry(
                                text = text,
                                top = bounds.top,
                                left = bounds.left,
                                right = bounds.right,
                                bottom = bounds.bottom
                            )
                            best = pickBetterBoundsTextEntry(best, entry)
                        }
                    }
                }
                for (i in 0 until current.childCount) {
                    current.getChild(i)?.let { stack.add(it) }
                }
            } finally {
                if (owned) releaseNode(current)
            }
        }
        return best
    }

    private fun collectIntersectingTexts(
        root: AccessibilityNodeInfo,
        rect: Rect,
        out: MutableList<TextEntry>,
        seen: MutableSet<String>,
        includeNode: (AccessibilityNodeInfo) -> Boolean = ::includeNodeForPickTraversal,
        readNodeText: (AccessibilityNodeInfo) -> String? = ::nodeText
    ) {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        val bounds = Rect()
        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            val owned = node !== root
            try {
                if (!includeNode(node)) continue
                if (shouldSkipAccessibilityNode(node)) continue
                node.getBoundsInScreen(bounds)
                if (!Rect.intersects(bounds, rect)) continue
                readNodeText(node)?.let { raw ->
                    val text = raw.trim()
                    if (text.isNotEmpty() && seen.add(text)) {
                        out.add(
                            TextEntry(
                                text = text,
                                top = bounds.top,
                                left = bounds.left,
                                right = bounds.right,
                                bottom = bounds.bottom
                            )
                        )
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { stack.add(it) }
                }
            } finally {
                if (owned) releaseNode(node)
            }
        }
    }

    private fun textCandidateAt(bounds: Rect, node: AccessibilityNodeInfo): TextCandidate? {
        if (shouldSkipAccessibilityNode(node)) return null
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            return TextCandidate(
                text = text,
                area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1),
                isPrimaryText = true
            )
        }
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.isNotEmpty()) {
            return TextCandidate(
                text = description,
                area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1),
                isPrimaryText = false
            )
        }
        val stateDescription = node.stateDescription?.toString()?.trim().orEmpty()
        if (stateDescription.isNotEmpty()) {
            return TextCandidate(
                text = stateDescription,
                area = bounds.width().coerceAtLeast(1) * bounds.height().coerceAtLeast(1),
                isPrimaryText = false
            )
        }
        return null
    }

    private fun previewNodeText(node: AccessibilityNodeInfo): String? {
        if (shouldSkipAccessibilityNode(node)) return null
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.length > text.length) return description
        if (text.isNotEmpty()) return text
        if (description.isNotEmpty()) return description
        val stateDescription = node.stateDescription?.toString()?.trim().orEmpty()
        if (stateDescription.isNotEmpty()) return stateDescription
        return null
    }

    private fun accessibilityActionLabels(node: AccessibilityNodeInfo): String? {
        val labels = LinkedHashSet<String>()
        for (action in node.actionList) {
            action.label?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { labels.add(it) }
        }
        return labels.joinToString(", ").takeIf { it.isNotEmpty() }
    }

    private fun aggregateDescendantPreviewTexts(
        root: AccessibilityNodeInfo,
        maxDepth: Int = 6,
        clipToPreview: Rect? = null
    ): String? {
        val entries = ArrayList<TextEntry>()
        val seen = LinkedHashSet<String>()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        stack.add(root to 0)
        val bounds = Rect()
        while (stack.isNotEmpty()) {
            val (node, depth) = stack.removeFirst()
            val owned = node !== root
            try {
                if (!includeNodeForPreviewTextTraversal(node)) continue
                if (shouldSkipAccessibilityNode(node)) continue
                node.getBoundsInScreen(bounds)
                if (clipToPreview != null && !Rect.intersects(bounds, clipToPreview)) {
                    if (depth < maxDepth) {
                        for (i in 0 until node.childCount) {
                            node.getChild(i)?.let { stack.add(it to depth + 1) }
                        }
                    }
                    continue
                }
                previewNodeText(node)?.let { raw ->
                    val text = raw.trim()
                    if (text.isNotEmpty() && seen.add(text)) {
                        if (clipToPreview == null || Rect.intersects(bounds, clipToPreview)) {
                            entries.add(
                                TextEntry(
                                    text = text,
                                    top = bounds.top,
                                    left = bounds.left,
                                    right = bounds.right,
                                    bottom = bounds.bottom
                                )
                            )
                        }
                    }
                }
                if (depth < maxDepth) {
                    for (i in 0 until node.childCount) {
                        node.getChild(i)?.let { stack.add(it to depth + 1) }
                    }
                }
            } finally {
                if (owned) releaseNode(node)
            }
        }
        return joinSortedTexts(entries).takeIf { it.isNotBlank() }
    }

    private fun nodePreviewMetadata(node: AccessibilityNodeInfo, clipToPreview: Rect? = null): String? {
        if (shouldSkipAccessibilityNode(node)) return null
        val candidates = ArrayList<String>()
        previewNodeText(node)?.let { candidates.add(it) }
        accessibilityActionLabels(node)?.let { candidates.add(it) }
        node.paneTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(it) }
        node.tooltipText?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(it) }
        if (previewNodeText(node) == null && node.childCount > 0) {
            aggregateDescendantPreviewTexts(node, clipToPreview = clipToPreview)?.let { candidates.add(it) }
        }
        return candidates.maxByOrNull { it.length }
    }

    private fun nodeText(node: AccessibilityNodeInfo): String? {
        if (shouldSkipAccessibilityNode(node)) return null
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) return text
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.isNotEmpty()) return description
        val stateDescription = node.stateDescription?.toString()?.trim().orEmpty()
        if (stateDescription.isNotEmpty()) return stateDescription
        return null
    }

    private fun copyNode(source: AccessibilityNodeInfo): AccessibilityNodeInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AccessibilityNodeInfo(source)
        } else {
            @Suppress("DEPRECATION")
            AccessibilityNodeInfo.obtain(source)
        }

    private fun releaseNode(node: AccessibilityNodeInfo?) {
        if (node == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        @Suppress("DEPRECATION")
        node.recycle()
    }
}
