package com.slideindex.app.widget

const val ITEM_TYPE_WIDGET = "widget"
const val ITEM_TYPE_APP = "app"
const val ITEM_TYPE_SHORTCUT = "shortcut"
const val ITEM_TYPE_ACTION = "action"

/** 内置组件卡片（Compose 自绘，非系统 AppWidget）。 */
const val ITEM_TYPE_COMPONENT = "component"

data class WidgetPanelItem(
    val appWidgetId: Int,
    val x: Int,
    val y: Int,
    val spanX: Int,
    val spanY: Int,
    val label: String = "",
    val itemType: String = ITEM_TYPE_WIDGET,
    val packageName: String = "",
    val className: String = "",
    val intentUri: String = "",
    val shortcutId: String = "",
    /** 应用分身所属 user（0 = 主实例）。旧数据没有这个字段，解析出来就是 0。 */
    val cloneUserId: Int = 0,
    /** [ITEM_TYPE_COMPONENT] 的组件类型，例如 "hot_news"。旧数据为空串。 */
    val componentType: String = "",
    /** 堆叠槽位 ID（空串表示未堆叠）；同槽位条目共享同一 x/y/span 并横向轮播。 */
    val stackId: String = "",
    /** 堆叠内顺序（越小越靠前）。 */
    val stackOrder: Int = 0,
    /** 是否禁用堆叠循环翻页（默认 false = 允许循环）。 */
    val stackLoopDisabled: Boolean = false,
    /** 格子单击动作覆盖（空串表示使用默认目标）。 */
    val clickActionPayload: String = "",
    /** 格子长按动作覆盖（空串表示跟随单击动作）。 */
    val longPressActionPayload: String = "",
    /** 单击窗口模式：0=跟随设置，1=全屏，5=小窗。 */
    val clickLaunchMode: Int = LAUNCH_MODE_FOLLOW_GLOBAL,
    /** 长按窗口模式：0=跟随设置，1=全屏，5=小窗。 */
    val longPressLaunchMode: Int = LAUNCH_MODE_FOLLOW_GLOBAL,
) {
    val isStacked: Boolean get() = stackId.isNotBlank()

    companion object {
        const val LAUNCH_MODE_FOLLOW_GLOBAL = 0
        const val LAUNCH_MODE_FULLSCREEN = 1
        const val LAUNCH_MODE_FREEFORM = 5
    }
}

data class WidgetPanelPage(
    val id: Long = 1L,
    val name: String = "",
    val columnCount: Int = 4,
    val rowCount: Int = 26,
    val visibleRowCount: Int = 6,
    val cellWidthDp: Int = 62,
    /**
     * 距屏幕左边的边距（dp）。[LEGACY_CENTERED_MARGIN_LEFT_DP] 与 0 都表示「居中」。
     *
     * 历史原因：这个字段在布局里从未被读取过，老数据的默认值一律是 18；如果直接把 18 当成
     * 「距左 18dp」，所有存量面板会从居中跳到左边。因此 18 被保留为「未设置 = 居中」的哨兵值。
     */
    val marginLeftDp: Int = LEGACY_CENTERED_MARGIN_LEFT_DP,
    val marginTopDp: Int = 100,
    val items: List<WidgetPanelItem> = emptyList(),
    val overlayAlpha: Float = 0.25f,
    val blurEnabled: Boolean = true,
    /** 格子宽度占屏幕短边的百分比（8..40）；[UNSET_PERCENT] 表示沿用 [cellWidthDp]。 */
    val cellWidthPercent: Int = UNSET_PERCENT,
    /** 左边距占屏宽的百分比（0..100）；[UNSET_PERCENT] 表示沿用 [marginLeftDp]。 */
    val marginLeftPercent: Int = UNSET_PERCENT,
    /** 上边距占屏高的百分比（0..100）；[UNSET_PERCENT] 表示沿用 [marginTopDp]。 */
    val marginTopPercent: Int = UNSET_PERCENT,
    /** 横屏可见行数独立覆盖；[UNSET_PERCENT] 表示跟随竖屏 [visibleRowCount]。 */
    val landDisplayRowCount: Int = UNSET_PERCENT,
    /** 横屏格子宽度百分比覆盖；[UNSET_PERCENT] 表示跟随竖屏。 */
    val landCellWidthPercent: Int = UNSET_PERCENT,
    /** 横屏左边距百分比覆盖；[UNSET_PERCENT] 表示跟随竖屏。 */
    val landMarginLeftPercent: Int = UNSET_PERCENT,
    /** 横屏上边距百分比覆盖；[UNSET_PERCENT] 表示跟随竖屏。 */
    val landMarginTopPercent: Int = UNSET_PERCENT,
) {
    /** 真正生效的左边距：0 = 居中。 */
    val resolvedMarginLeftDp: Int
        get() = if (marginLeftDp == LEGACY_CENTERED_MARGIN_LEFT_DP) 0 else marginLeftDp.coerceIn(0, 500)

    /** 是否有任意百分比或横屏覆盖字段被显式设置。 */
    val hasLayoutPercentOverrides: Boolean
        get() = cellWidthPercent != UNSET_PERCENT ||
            marginLeftPercent != UNSET_PERCENT ||
            marginTopPercent != UNSET_PERCENT ||
            landDisplayRowCount != UNSET_PERCENT ||
            landCellWidthPercent != UNSET_PERCENT ||
            landMarginLeftPercent != UNSET_PERCENT ||
            landMarginTopPercent != UNSET_PERCENT

    companion object {
        /** 旧数据里 `marginLeftDp` 的隐式默认值，语义等同「居中」。 */
        const val LEGACY_CENTERED_MARGIN_LEFT_DP = 18

        /** 百分比/横屏覆盖字段的未设置哨兵值。 */
        const val UNSET_PERCENT = -1
    }
}

object WidgetPanelDefaults {
    val defaultPage: WidgetPanelPage = WidgetPanelPage()

    fun effectivePages(pages: List<WidgetPanelPage>): List<WidgetPanelPage> =
        pages.ifEmpty { listOf(defaultPage) }
}

object WidgetPanelCodec {
    private const val PAGE_SEP = "\u001F"
    private const val FIELD_SEP = "\u001E"
    private const val ITEM_SEP = "\u001D"
    private const val EXT_SEP = "\u001C"

    fun encodePage(page: WidgetPanelPage): String {
        val header = listOf(
            page.id.toString(),
            page.name,
            page.columnCount.toString(),
            page.rowCount.toString(),
            page.overlayAlpha.toString(),
            page.blurEnabled.toString(),
            page.visibleRowCount.toString(),
            page.cellWidthDp.toString(),
            page.marginLeftDp.toString(),
            page.marginTopDp.toString(),
        ).joinToString(FIELD_SEP)
        val items = page.items.joinToString(ITEM_SEP) { encodeItem(it) }
        val body = if (items.isEmpty()) header else "$header$FIELD_SEP$items"
        if (!page.hasLayoutPercentOverrides) return body
        val ext = listOf(
            page.cellWidthPercent.toString(),
            page.marginLeftPercent.toString(),
            page.marginTopPercent.toString(),
            page.landDisplayRowCount.toString(),
            page.landCellWidthPercent.toString(),
            page.landMarginLeftPercent.toString(),
            page.landMarginTopPercent.toString(),
        ).joinToString(FIELD_SEP)
        return "$body$EXT_SEP$ext"
    }

    fun decodePage(raw: String): WidgetPanelPage? {
        val extIndex = raw.indexOf(EXT_SEP)
        val body = if (extIndex >= 0) raw.substring(0, extIndex) else raw
        val extRaw = if (extIndex >= 0) raw.substring(extIndex + 1) else null

        var cursor = 0
        fun nextHeaderField(): String? {
            if (cursor > body.length) return null
            val sep = body.indexOf(FIELD_SEP, cursor)
            return if (sep < 0) {
                body.substring(cursor).also { cursor = body.length }
            } else {
                body.substring(cursor, sep).also { cursor = sep + 1 }
            }
        }

        val id = nextHeaderField()?.toLongOrNull() ?: return null
        val name = nextHeaderField() ?: return null
        val columns = nextHeaderField()?.toIntOrNull()?.coerceIn(2, 20) ?: return null
        val rows = nextHeaderField()?.toIntOrNull()?.coerceIn(2, 60) ?: return null
        val alpha = nextHeaderField()?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.55f
        val blur = nextHeaderField()?.toBooleanStrictOrNull() ?: true
        val visibleRows = nextHeaderField()?.toIntOrNull()?.coerceIn(1, 60) ?: 6
        val cellWidth = nextHeaderField()?.toIntOrNull()?.coerceIn(20, 200) ?: 62
        val marginLeft = nextHeaderField()?.toIntOrNull()?.coerceIn(0, 500) ?: 18
        val marginTop = nextHeaderField()?.toIntOrNull()?.coerceIn(0, 500) ?: 100
        val itemsRaw = if (cursor < body.length) body.substring(cursor) else ""
        val items = if (itemsRaw.isNotBlank()) {
            itemsRaw.split(ITEM_SEP).mapNotNull { decodeItem(it) }
        } else {
            emptyList()
        }

        val extParts = extRaw?.split(FIELD_SEP).orEmpty()
        fun extInt(index: Int, min: Int, max: Int): Int {
            val v = extParts.getOrNull(index)?.toIntOrNull() ?: return WidgetPanelPage.UNSET_PERCENT
            return if (v == WidgetPanelPage.UNSET_PERCENT) WidgetPanelPage.UNSET_PERCENT else v.coerceIn(min, max)
        }

        return WidgetPanelPage(
            id = id,
            name = name,
            columnCount = columns,
            rowCount = rows,
            visibleRowCount = visibleRows,
            cellWidthDp = cellWidth,
            marginLeftDp = marginLeft,
            marginTopDp = marginTop,
            items = items,
            overlayAlpha = alpha,
            blurEnabled = blur,
            cellWidthPercent = extInt(0, 8, 40),
            marginLeftPercent = extInt(1, 0, 100),
            marginTopPercent = extInt(2, 0, 100),
            landDisplayRowCount = extInt(3, 1, 60),
            landCellWidthPercent = extInt(4, 8, 40),
            landMarginLeftPercent = extInt(5, 0, 100),
            landMarginTopPercent = extInt(6, 0, 100),
        )
    }

    private const val PAYLOAD_ESC_PREFIX = "esc:"

    private fun sanitizeField(value: String): String =
        value
            .replace(PAGE_SEP, "")
            .replace(FIELD_SEP, "")
            .replace(ITEM_SEP, "")
            .replace(EXT_SEP, "")

    /**
     * `QuickLauncherItemCodec.encodeActionPayload` 内部使用 `\u001C..\u001F` 作为分隔符，
     * 直接存进同分隔符的 [WidgetPanelCodec] 会被吞掉导致动作解码失败；
     * 这里用可逆转义完整保留所有控制分隔符。
     */
    private fun escapeActionPayload(value: String): String {
        if (value.isEmpty()) return ""
        val escaped = value
            .replace("%", "%25")
            .replace(EXT_SEP, "%1C")
            .replace(ITEM_SEP, "%1D")
            .replace(FIELD_SEP, "%1E")
            .replace(PAGE_SEP, "%1F")
        return "$PAYLOAD_ESC_PREFIX$escaped"
    }

    private fun unescapeActionPayload(raw: String): String {
        if (!raw.startsWith(PAYLOAD_ESC_PREFIX)) return raw
        return raw.removePrefix(PAYLOAD_ESC_PREFIX)
            .replace("%1F", PAGE_SEP)
            .replace("%1E", FIELD_SEP)
            .replace("%1D", ITEM_SEP)
            .replace("%1C", EXT_SEP)
            .replace("%25", "%")
    }

    private fun encodeItem(item: WidgetPanelItem): String =
        listOf(
            item.appWidgetId.toString(),
            item.x.toString(),
            item.y.toString(),
            item.spanX.toString(),
            item.spanY.toString(),
            sanitizeField(item.label),
            item.itemType,
            sanitizeField(item.packageName),
            sanitizeField(item.className),
            // 动作格子（ITEM_TYPE_ACTION）把 encodeActionPayload 的负载存在 intentUri 里，
            // 其中的 \u001C 是动作 typeId 与正文的分隔符；不能交给 sanitizeField 直接删掉，
            // 必须和 clickActionPayload / longPressActionPayload 一样走可逆转义（否则动作解析失败）。
            escapeActionPayload(item.intentUri),
            sanitizeField(item.shortcutId),
            item.cloneUserId.toString(),
            sanitizeField(item.componentType),
            sanitizeField(item.stackId),
            item.stackOrder.toString(),
            item.stackLoopDisabled.toString(),
            escapeActionPayload(item.clickActionPayload),
            escapeActionPayload(item.longPressActionPayload),
            item.clickLaunchMode.toString(),
            item.longPressLaunchMode.toString(),
        ).joinToString(FIELD_SEP)

    private fun decodeItem(raw: String): WidgetPanelItem? {
        val parts = raw.split(FIELD_SEP)
        if (parts.size < 5) return null
        val id = parts[0].toIntOrNull() ?: return null
        val x = parts[1].toIntOrNull() ?: return null
        val y = parts[2].toIntOrNull() ?: return null
        val spanX = parts[3].toIntOrNull()?.coerceAtLeast(1) ?: return null
        val spanY = parts[4].toIntOrNull()?.coerceAtLeast(1) ?: return null
        val label = parts.getOrNull(5).orEmpty()
        val itemType = parts.getOrNull(6).takeUnless { it.isNullOrEmpty() } ?: ITEM_TYPE_WIDGET
        val packageName = parts.getOrNull(7).orEmpty()
        val className = parts.getOrNull(8).orEmpty()
        val intentUri = unescapeActionPayload(parts.getOrNull(9).orEmpty())
        val shortcutId = parts.getOrNull(10).orEmpty()
        val cloneUserId = parts.getOrNull(11)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val componentType = parts.getOrNull(12).orEmpty()
        val stackId = parts.getOrNull(13).orEmpty()
        val stackOrder = parts.getOrNull(14)?.toIntOrNull() ?: 0
        val stackLoopDisabled = parts.getOrNull(15)?.toBooleanStrictOrNull() ?: false
        val clickActionPayload = unescapeActionPayload(parts.getOrNull(16).orEmpty())
        val longPressActionPayload = unescapeActionPayload(parts.getOrNull(17).orEmpty())
        val clickLaunchMode = parts.getOrNull(18)?.toIntOrNull() ?: WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL
        val longPressLaunchMode = parts.getOrNull(19)?.toIntOrNull() ?: WidgetPanelItem.LAUNCH_MODE_FOLLOW_GLOBAL
        return WidgetPanelItem(
            id, x, y, spanX, spanY, label, itemType, packageName, className, intentUri, shortcutId, cloneUserId,
            componentType, stackId, stackOrder, stackLoopDisabled,
            clickActionPayload, longPressActionPayload, clickLaunchMode, longPressLaunchMode,
        )
    }

    fun encodeAll(pages: List<WidgetPanelPage>): Set<String> =
        if (pages.isEmpty()) emptySet() else setOf(pages.joinToString(PAGE_SEP) { encodePage(it) })

    fun decodeAll(raw: Set<String>): List<WidgetPanelPage> {
        if (raw.isEmpty()) return emptyList()
        val decoded = if (raw.size == 1) {
            val only = raw.first()
            if (PAGE_SEP in only) {
                only.split(PAGE_SEP).mapNotNull { decodePage(it) }
            } else {
                listOfNotNull(decodePage(only))
            }
        } else {
            raw.mapNotNull { decodePage(it) }
        }
        return decoded
    }
}
