package com.slideindex.app.widget

import com.slideindex.app.settings.CustomWidgetConfig
import com.slideindex.app.widget.component.BuiltinComponentCatalog

/**
 * 自定义微件之间「组件引用」的环检测。
 *
 * 自定义微件 A 的页面里可以放一个自定义微件组件。如果这个组件最终又指回 A，
 * 渲染链会变成 A → AndroidView → WidgetCardContainer → ComposeView → A → …
 * 每层都新建 ComposeView，主线程会在初次组合里无限嵌套（实测 600+ 层）直到 ANR。
 */
internal object CustomWidgetReferenceGraph {

    /**
     * 从 [startId] 出发，检查它能不能沿「组件引用」走回自己。
     *
     * [configs] 的顺序必须和 [com.slideindex.app.settings.CustomWidgetCodec] 解码出来的一致，
     * 因为旧版无 id 的 `custom_widget_component` 会被解析为列表里的第一个自定义微件。
     */
    fun hasCycleFrom(configs: List<CustomWidgetConfig>, startId: String): Boolean {
        if (startId.isBlank()) return false
        val byId = configs.associateBy { it.id }
        val legacyDefaultId = configs.firstOrNull()?.id
        val visiting = mutableSetOf<String>()
        val safe = mutableSetOf<String>()

        fun visit(id: String): Boolean {
            if (id in visiting) return true
            if (id in safe) return false
            val config = byId[id] ?: return false
            visiting.add(id)
            val items = runCatching { config.toWidgetPanelPage().items }.getOrElse { emptyList() }
            for (item in items) {
                if (item.itemType != ITEM_TYPE_COMPONENT) continue
                val targetId = if (item.componentType == BuiltinComponentCatalog.TYPE_CUSTOM_WIDGET) {
                    legacyDefaultId
                } else {
                    BuiltinComponentCatalog.extractCustomWidgetId(item.componentType)
                } ?: continue
                if (visit(targetId)) return true
            }
            visiting.remove(id)
            safe.add(id)
            return false
        }

        return visit(startId)
    }
}
