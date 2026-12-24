package com.slideindex.app.widget.component

import com.slideindex.app.R

/**
 * 统一的内置自定义微件目录：
 * - 小组件面板「添加内置组件」（[com.slideindex.app.ui.WidgetPickerScreen]）
 * - 选择操作类型「微件组件」（[com.slideindex.app.gesture.GestureAction.FloatComponent]）
 * 共用同一份目录，新增自定义 Compose 组件只需在此登记一项。
 */
data class BuiltinComponentSpec(
    val type: String,
    val titleRes: Int,
    val subtitleRes: Int,
)

object BuiltinComponentCatalog {
    const val TYPE_HOT_NEWS = "hot_news"
    const val TYPE_NOTIFICATION_CENTER = "notification_center"
    const val TYPE_CLIPBOARD = "clipboard"
    const val TYPE_APP_LAUNCHER = "app_launcher"
    const val TYPE_RUNNING_STATUS = "running_status"
    const val TYPE_IMAGE_SEARCH = "image_search"
    const val TYPE_AI_TRANSLATION = "ai_translation"

    /** 拼图工具：多图拼版 / 长图拼接（移植 combine-images 的能力）。 */
    const val TYPE_PHOTO_COLLAGE = "photo_collage"
    /** 旧版单一自定义组件占位类型（保留常量仅作旧配置兜底）。 */
    const val TYPE_CUSTOM_WIDGET = "custom_widget_component"
    /** 用户自建的多实例自定义微件类型前缀：`custom_widget:<id>`。 */
    const val CUSTOM_WIDGET_TYPE_PREFIX = "custom_widget:"

    fun customComponentType(id: String): String = "$CUSTOM_WIDGET_TYPE_PREFIX$id"

    fun isCustomComponentType(type: String): Boolean =
        type == TYPE_CUSTOM_WIDGET || type.startsWith(CUSTOM_WIDGET_TYPE_PREFIX)

    fun extractCustomWidgetId(type: String): String? =
        type.removePrefix(CUSTOM_WIDGET_TYPE_PREFIX)
            .takeIf { type.startsWith(CUSTOM_WIDGET_TYPE_PREFIX) && it.isNotBlank() }

    /** 亮度音量：双胶囊滑条（亮度 + 媒体音量 + 自动亮度/铃声模式切换）。 */
    const val TYPE_BRIGHTNESS_VOLUME = "brightness_volume"

    /** 话费流量：三网统一（中国联通 / 中国电信 / 中国移动），三层竖滑卡片。 */
    const val TYPE_CARRIER_USAGE = "carrier_usage"

    val ALL: List<BuiltinComponentSpec> = listOf(
        BuiltinComponentSpec(
            type = TYPE_APP_LAUNCHER,
            titleRes = R.string.app_launcher_title,
            subtitleRes = R.string.builtin_component_app_launcher_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_HOT_NEWS,
            titleRes = R.string.hot_news_title,
            subtitleRes = R.string.builtin_component_hot_news_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_NOTIFICATION_CENTER,
            titleRes = R.string.notification_center_title,
            subtitleRes = R.string.notification_center_picker_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_CLIPBOARD,
            titleRes = R.string.clipboard_card_title,
            subtitleRes = R.string.builtin_component_clipboard_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_RUNNING_STATUS,
            titleRes = R.string.running_status_title,
            subtitleRes = R.string.builtin_component_running_status_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_IMAGE_SEARCH,
            titleRes = R.string.image_search_title,
            subtitleRes = R.string.builtin_component_image_search_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_AI_TRANSLATION,
            titleRes = R.string.ai_translation_title,
            subtitleRes = R.string.builtin_component_ai_translation_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_PHOTO_COLLAGE,
            titleRes = R.string.builtin_component_photo_collage_title,
            subtitleRes = R.string.builtin_component_photo_collage_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_BRIGHTNESS_VOLUME,
            titleRes = R.string.brightness_volume_title,
            subtitleRes = R.string.builtin_component_brightness_volume_desc,
        ),
        BuiltinComponentSpec(
            type = TYPE_CARRIER_USAGE,
            titleRes = R.string.carrier_usage_title,
            subtitleRes = R.string.builtin_component_carrier_usage_desc,
        ),
    )

    fun find(type: String): BuiltinComponentSpec? = ALL.firstOrNull { it.type == type }

    fun defaultSpan(type: String): Pair<Int, Int> = when (type) {
        TYPE_APP_LAUNCHER -> 4 to 7
        TYPE_HOT_NEWS -> 4 to 8
        TYPE_NOTIFICATION_CENTER -> 4 to 5
        TYPE_CLIPBOARD -> 5 to 5
        TYPE_RUNNING_STATUS -> 4 to 5
        TYPE_IMAGE_SEARCH -> 4 to 4
        TYPE_AI_TRANSLATION -> 4 to 4
        // 拼图需要一片预览区 + 版式/滑条/底色，给 5×5。
        TYPE_PHOTO_COLLAGE -> 5 to 5
        TYPE_BRIGHTNESS_VOLUME -> 4 to 2
        TYPE_CARRIER_USAGE -> 4 to 2
        TYPE_CUSTOM_WIDGET -> 4 to 4
        else -> 4 to 2
    }

    /**
     * 悬浮窗的设计画布单元格（dp）：与 `ScalableFrameLayout` 的 `STANDARD_CELL_*` 保持一致。
     * 组件的真实布局永远按这个画布尺寸算，再整体缩放；预览也必须按它渲染，否则内容会被裁。
     */
    const val DESIGN_CELL_DP = 90
    const val DESIGN_CELL_GAP_DP = 8

    /**
     * 悬浮窗默认尺寸（dp），与 `ComponentFloatOverlayWindow` 的 `DEFAULT_WIDTH_DP/HEIGHT_DP`
     * 一致。组件预览（详情页 / 微件组件画廊）按这个比例出卡，才是“缩小版真实悬浮窗”。
     */
    const val FLOAT_DEFAULT_WIDTH_DP = 310
    const val FLOAT_DEFAULT_HEIGHT_DP = 420

    /** 该组件的设计画布尺寸（dp）：`spanX*90 + (spanX-1)*8` × `spanY*90 + (spanY-1)*8`。 */
    fun designSizeDp(type: String): Pair<Int, Int> {
        val (spanX, spanY) = defaultSpan(type)
        return (spanX * DESIGN_CELL_DP + (spanX - 1) * DESIGN_CELL_GAP_DP) to
            (spanY * DESIGN_CELL_DP + (spanY - 1) * DESIGN_CELL_GAP_DP)
    }

    /**
     * 悬浮窗预览的**内容**画布：宽按 span 设计宽度，高按悬浮窗默认高度。
     *
     * 与 `ScalableFrameLayout` 的 `max(设计尺寸, 槽位)` 对齐——悬浮窗默认是 310×420，
     * 比 4×2 的 188 高得多，所以内容按 384×420 布局再缩放到卡里，才和真机一致。
     */
    fun previewContentSizeDp(type: String): Pair<Int, Int> =
        designSizeDp(type).first to FLOAT_DEFAULT_HEIGHT_DP

    fun designSizeDp(columns: Int, rows: Int): Pair<Int, Int> {
        val spanX = columns.coerceAtLeast(1)
        val spanY = rows.coerceAtLeast(1)
        return (spanX * DESIGN_CELL_DP + (spanX - 1) * DESIGN_CELL_GAP_DP) to
            (spanY * DESIGN_CELL_DP + (spanY - 1) * DESIGN_CELL_GAP_DP)
    }

    fun previewContentSizeDp(columns: Int, rows: Int): Pair<Int, Int> =
        designSizeDp(columns, rows).first to FLOAT_DEFAULT_HEIGHT_DP

    fun previewAspect(columns: Int, rows: Int): Float =
        designSizeDp(columns, rows).first.toFloat() / FLOAT_DEFAULT_HEIGHT_DP

    /** 预览卡（与悬浮窗同比例）的宽高。 */
    fun previewAspect(type: String): Float =
        designSizeDp(type).first.toFloat() / FLOAT_DEFAULT_HEIGHT_DP
}
