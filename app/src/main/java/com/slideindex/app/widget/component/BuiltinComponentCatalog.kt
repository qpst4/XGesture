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
    )

    fun find(type: String): BuiltinComponentSpec? = ALL.firstOrNull { it.type == type }

    fun defaultSpan(type: String): Pair<Int, Int> = when (type) {
        TYPE_APP_LAUNCHER -> 4 to 4
        TYPE_RUNNING_STATUS -> 4 to 4
        TYPE_IMAGE_SEARCH -> 4 to 4
        TYPE_AI_TRANSLATION -> 4 to 3
        else -> 4 to 2
    }
}
