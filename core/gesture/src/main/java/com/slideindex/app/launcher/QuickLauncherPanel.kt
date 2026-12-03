package com.slideindex.app.launcher

import java.util.UUID

data class QuickLauncherPanel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val columnsPerPage: Int = 3,
    val rowsPerPage: Int = 4,
    val items: List<QuickLauncherItem> = emptyList(),
)

object QuickLauncherPanelDefaults {
    /**
     * 面板总数上限（快速启动器与小组件面板分页共用）。
     *
     * 2026-11 用户反馈上限 12 不够用，放宽到 30；数据结构是 List + 运行时索引，
     * 没有按 12 定长的数组或位掩码，因此只需改这个常量（新增/复制入口都读它）。
     */
    const val MAX_PANELS = 30
    const val DEFAULT_PANEL_ID = "default"

    fun defaultPanel(
        name: String = "",
        columnsPerPage: Int = 3,
        rowsPerPage: Int = 4,
        items: List<QuickLauncherItem> = emptyList(),
        id: String = DEFAULT_PANEL_ID,
    ): QuickLauncherPanel = QuickLauncherPanel(
        id = id,
        name = name,
        columnsPerPage = columnsPerPage,
        rowsPerPage = rowsPerPage,
        items = items,
    )

    fun effectivePanels(panels: List<QuickLauncherPanel>): List<QuickLauncherPanel> =
        panels.ifEmpty { listOf(defaultPanel()) }

    fun resolvePanel(panels: List<QuickLauncherPanel>, panelId: String): QuickLauncherPanel {
        val effective = effectivePanels(panels)
        if (panelId.isNotBlank()) {
            effective.firstOrNull { it.id == panelId }?.let { return it }
        }
        return effective.first()
    }

    fun resolvePanelId(panels: List<QuickLauncherPanel>, panelId: String): String =
        resolvePanel(panels, panelId).id

    fun migrateFromLegacyItems(
        items: List<QuickLauncherItem>,
        columnsPerPage: Int = 3,
        rowsPerPage: Int = 4,
        name: String = "",
    ): List<QuickLauncherPanel> = listOf(
        defaultPanel(
            name = name,
            columnsPerPage = columnsPerPage,
            rowsPerPage = rowsPerPage,
            items = items,
        ),
    )

    fun nextPanelName(existingCount: Int): String = "Panel ${existingCount + 1}"
}

object QuickLauncherPanelCodec {
    private const val FIELD_SEP = "\u001E"

    /**
     * 元素内的顺序前缀分隔符：`<order>\u0001<面板编码>`。
     *
     * 面板 id 是 UUID / `default`，开头不会是控制符，所以老格式（没有前缀、直接以 id 开头）
     * 能靠"第一个 `\u0001` 之前是不是数字"区分出来。
     */
    private const val ORDER_SEP = "\u0001"

    fun encodePanel(panel: QuickLauncherPanel): String {
        val sanitized = panel.copy(items = QuickLauncherItemCodec.sanitizeQuickLauncherItems(panel.items))
        val header = listOf(
            sanitized.id,
            sanitized.name,
            sanitized.columnsPerPage.toString(),
            sanitized.rowsPerPage.toString(),
        ).joinToString(FIELD_SEP)
        val itemsBlob = QuickLauncherItemCodec.encodeAll(sanitized.items).singleOrNull().orEmpty()
        return if (itemsBlob.isEmpty()) header else "$header$FIELD_SEP$itemsBlob"
    }

    fun decodePanel(raw: String): QuickLauncherPanel? {
        var cursor = 0
        fun nextField(): String? {
            if (cursor > raw.length) return null
            val sep = raw.indexOf(FIELD_SEP, cursor)
            return if (sep < 0) {
                raw.substring(cursor).also { cursor = raw.length }
            } else {
                raw.substring(cursor, sep).also { cursor = sep + 1 }
            }
        }

        val id = nextField()?.takeIf { it.isNotBlank() } ?: return null
        val name = nextField() ?: return null
        val columns = nextField()?.toIntOrNull()?.coerceIn(2, 6) ?: return null
        val rows = nextField()?.toIntOrNull()?.coerceIn(2, 9) ?: return null
        val itemsRaw = if (cursor < raw.length) raw.substring(cursor) else ""
        val items = QuickLauncherItemCodec.sanitizeQuickLauncherItems(
            QuickLauncherItemCodec.decodeAll(
                if (itemsRaw.isBlank()) emptySet() else setOf(itemsRaw),
            ),
        )
        return QuickLauncherPanel(id, name, columns, rows, items)
    }

    /**
     * 整份面板列表 → 带顺序前缀的 Set（一个面板一个元素）。
     *
     * ⚠️ 顺序必须写进**每根字符串**里，不能只靠 Set 的迭代顺序：
     * [QuickLauncherPanel] 没有 order 字段，而 DataStore 的 `updateData` 在"新值 == 旧值"时会
     * 整笔跳过写盘（`DataStoreImpl.transformAndWrite`），`Set.equals` 又不比较顺序 ——
     * "只换序、没改内容"的写盘会被静默丢弃，用户看到的是"列表页里排好了，返回再进来又恢复原顺序"
     * （快捷轮盘就是因为把 order 编进了每根字符串才没事）。
     *
     * 顺序放在**元素前缀**而不是"整份列表拼一根串"：`OverlaySettingsMutator` 删除面板时会对
     * 这个键做**纯字符串替换**（`QuickLauncherItemCodec.remapPanelReferences`），
     * 拼串（尤其长度前缀）会被改坏。
     */
    fun encodeAll(panels: List<QuickLauncherPanel>): Set<String> =
        panels.mapIndexedTo(LinkedHashSet(panels.size)) { index, panel ->
            "$index$ORDER_SEP${encodePanel(panel)}"
        }

    /**
     * 解析 [encodeAll] 的产物；同时兼容老格式（一个 Set 元素 = 一个面板，元素没有顺序前缀）。
     *
     * 老数据的顺序只能按 Set 的迭代顺序给个下标兜底；新格式按前缀里的 order 排序，
     * 即使 Set 迭代顺序被打乱也不会错位。
     */
    fun decodeAll(raw: Set<String>): List<QuickLauncherPanel> {
        if (raw.isEmpty()) return emptyList()
        return raw.mapIndexedNotNull { index, element ->
            val (order, panelRaw) = splitOrder(element, index)
            decodePanel(panelRaw)?.let { order to it }
        }.sortedBy { it.first }.map { it.second }
    }

    private fun splitOrder(raw: String, fallbackIndex: Int): Pair<Int, String> {
        val sep = raw.indexOf(ORDER_SEP)
        if (sep <= 0) return fallbackIndex to raw
        val order = raw.substring(0, sep).toIntOrNull() ?: return fallbackIndex to raw
        return order to raw.substring(sep + 1)
    }
}
