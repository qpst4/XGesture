package com.slideindex.app.ui.searchlibrary

import android.content.Context
import com.slideindex.app.gesture.ActionPickerCatalogPolicy
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.SearchLibraryExclusions
import com.slideindex.app.ui.gesturepicker.gestureActionLabelText
import com.slideindex.app.ui.picker.GestureActionCatalog
import com.slideindex.app.ui.picker.GestureActionCatalogScope
import java.text.Collator
import java.util.Locale

/** 搜索面板「库（动作与组件）」里的一条内置动作。 */
data class SearchLibraryAction(
    val type: GestureActionType,
    val label: String,
    /** 立即执行用的实例（payload 为空的代表实例）。 */
    val action: GestureAction,
    /** 是否有值得打开的配置页（「打开配置」只在有配置可改时出现）。 */
    val needsConfig: Boolean,
)

/**
 * 「库」里的内置动作清单。
 *
 * 生成方式与「图标库」一致：走 [GestureActionCatalog]，同一类型只保留一个代表，
 * 这样中文名、默认图标、排序都和手势选择器完全一致；再按 [SearchLibraryExclusions] 过滤。
 *
 * 额外再排除**必须先配置参数**才跑得起来的动作（启动应用 / 快捷方式 / 打开链接 /
 * 模拟按键 / 小组件）：库里没有参数可言，列出来点了也只会失败。
 */
object SearchLibraryActions {

    private val requiresConfiguration: Set<GestureActionType> = setOf(
        GestureActionType.LAUNCH_APP,
        GestureActionType.LAUNCH_SHORTCUT,
        GestureActionType.OPEN_LINK,
        GestureActionType.SIMULATE_KEY_EVENT,
        GestureActionType.WIDGET_POPUP_OVERLAY,
    )

    /**
     * 只有真能打开配置入口的动作才给「打开配置」。
     * 没有独立设置页、也没有内联表单/参数页的动作（例如需在选择时二次选择的
     * 移动光标、小米小窗）不再给一个点了没反应的开关。
     */
    fun needsConfiguration(type: GestureActionType): Boolean =
        searchLibraryActionConfigTarget(type) != SearchLibraryActionConfigTarget.None

    fun build(context: Context): List<SearchLibraryAction> {
        val collator = Collator.getInstance(Locale.CHINA)
        val built = GestureActionCatalog.build(
            scope = GestureActionCatalogScope.GesturePicker,
            catalogPolicy = ActionPickerCatalogPolicy.EdgeGesture,
        )
            .distinctBy { it.type }
            .filterNot { SearchLibraryExclusions.isExcluded(it.type) }
            .filterNot { it.type in requiresConfiguration }
        // 每项只取一次文案（放进比较器会反复 getString）
        val labels = built.associateWith { gestureActionLabelText(context, it) }
        return built
            .sortedWith(compareBy(collator) { labels.getValue(it) })
            .map { action ->
                SearchLibraryAction(
                    type = action.type,
                    label = labels.getValue(action),
                    action = action,
                    needsConfig = needsConfiguration(action.type),
                )
            }
    }
}
