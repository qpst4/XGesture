package com.slideindex.app.settings

import com.slideindex.app.widget.WidgetPanelCodec
import com.slideindex.app.widget.WidgetPanelPage
import java.util.UUID
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 用户创建的单个自定义微件组件（底层复用 [WidgetPanelPage] 承载小组件/应用/动作/快捷方式与跨格坐标）。 */
@Serializable
data class CustomWidgetConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val columns: Int = DEFAULT_COLUMNS,
    val rows: Int = DEFAULT_ROWS,
    /** 由 [WidgetPanelCodec.encodePage] 编码的画布页面内容（包含 items 与跨格信息）。 */
    val pageEncoded: String = "",
    /** 是否在图标下方显示应用/动作名称。 */
    val showAppLabels: Boolean = true,
    /** 独立悬浮窗中是否显示玻璃卡片底板（添加到小组件面板时一律强制透明）。 */
    val showCardBackground: Boolean = false,
) {
    /** 转成可直接交给 `WidgetCanvasLayout` / `WidgetPanelMutator` 的页面对象。 */
    fun toWidgetPanelPage(): WidgetPanelPage {
        val cols = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        val r = rows.coerceIn(MIN_ROWS, MAX_ROWS)
        val decoded = if (pageEncoded.isNotBlank()) {
            WidgetPanelCodec.decodePage(pageEncoded)
        } else {
            null
        }
        val stableId = (abs(id.hashCode().toLong()) + 10_000L)
        return (decoded ?: WidgetPanelPage()).copy(
            id = stableId,
            name = name,
            columnCount = cols,
            rowCount = r,
            visibleRowCount = r,
            marginLeftDp = 0,
            marginTopDp = 0,
        )
    }

    /** 将 `WidgetCanvasLayout` 或 `WidgetPanelMutator` 更新后的页面写回配置。 */
    fun withWidgetPanelPage(page: WidgetPanelPage): CustomWidgetConfig {
        val cols = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        val neededRows = page.items.maxOfOrNull { it.y + it.spanY } ?: rows
        val r = maxOf(rows, neededRows).coerceIn(MIN_ROWS, MAX_ROWS)
        val normalized = page.copy(
            name = name,
            columnCount = cols,
            rowCount = r,
            visibleRowCount = r,
        )
        return copy(
            columns = cols,
            rows = r,
            pageEncoded = WidgetPanelCodec.encodePage(normalized),
        )
    }

    companion object {
        const val MIN_COLUMNS = 2
        const val MAX_COLUMNS = 10
        const val DEFAULT_COLUMNS = 4
        const val MIN_ROWS = 2
        const val MAX_ROWS = 16
        const val DEFAULT_ROWS = 4
    }
}

object CustomWidgetCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun decode(raw: String?): List<CustomWidgetConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CustomWidgetConfig>>(raw) }
            .getOrDefault(emptyList())
    }

    fun encode(value: List<CustomWidgetConfig>): String =
        if (value.isEmpty()) "" else json.encodeToString(value)

    fun findById(raw: String?, id: String): CustomWidgetConfig? =
        decode(raw).firstOrNull { it.id == id }

    /** 缩小网格后起点超出新边界的条目数量。 */
    fun outOfBoundsCount(
        config: CustomWidgetConfig,
        newColumns: Int,
        newRows: Int,
    ): Int {
        val page = config.toWidgetPanelPage()
        return page.items.count { it.x >= newColumns || it.y >= newRows }
    }

    /** 调整网格尺寸：裁剪起点越界的条目，并把跨格宽高限制在新边界内。 */
    fun resize(
        config: CustomWidgetConfig,
        newColumns: Int,
        newRows: Int,
    ): CustomWidgetConfig {
        val cols = newColumns.coerceIn(CustomWidgetConfig.MIN_COLUMNS, CustomWidgetConfig.MAX_COLUMNS)
        val rows = newRows.coerceIn(CustomWidgetConfig.MIN_ROWS, CustomWidgetConfig.MAX_ROWS)
        val page = config.toWidgetPanelPage()
        val kept = page.items
            .filter { it.x in 0 until cols && it.y in 0 until rows }
            .map { item ->
                item.copy(
                    spanX = item.spanX.coerceIn(1, cols - item.x),
                    spanY = item.spanY.coerceIn(1, rows - item.y),
                )
            }
        return config.copy(columns = cols, rows = rows)
            .withWidgetPanelPage(page.copy(columnCount = cols, rowCount = rows, visibleRowCount = rows, items = kept))
    }
}
