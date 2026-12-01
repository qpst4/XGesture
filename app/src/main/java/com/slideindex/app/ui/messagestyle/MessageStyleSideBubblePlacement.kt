@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui.messagestyle

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.message.MessagePlacementFractions
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.message.SideBubbleHorizontalEdge
import com.slideindex.app.ui.SettingsSliderRow
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SETTINGS_SLIDER_PERCENT_KEY_POINTS_01
import com.slideindex.app.ui.settings.components.SettingSegmentedRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem

/**
 * 侧边气泡位置：左右贴边用自定义 [com.slideindex.app.ui.SegmentedControl] 一行切换，
 * 垂直位置仍用滑条（连续值不适合分段控件）。
 *
 * 两张行合成一张卡：第一段是分段控件（带标题与说明），第二段是垂直位置滑条。
 * 原来「左侧 / 右侧」两个 radio 行已删除，因此这张卡不再是单选组（去掉 selectableGroup）。
 */
fun LazyListScope.sideBubblePlacementSection(
    settings: MessageSettings,
    enabled: Boolean,
    sectionTitle: String,
    positionHint: String,
    onHorizontalEdgeChange: (SideBubbleHorizontalEdge) -> Unit,
    onYFractionPreviewChange: (Float) -> Unit = {},
    onYFractionPreviewCommit: () -> Unit = {},
    onYFractionChange: (Float) -> Unit,
) {
    groupedCardItems(
        keyPrefix = "message-side-placement",
        items = listOf(
            settingsCardScopeItem("edge") {
                SettingSegmentedRow(
                    title = sectionTitle,
                    subtitle = positionHint,
                    items = listOf(SideBubbleHorizontalEdge.Left, SideBubbleHorizontalEdge.Right),
                    selected = settings.sideBubbleHorizontalEdge,
                    labelRes = { edge ->
                        when (edge) {
                            SideBubbleHorizontalEdge.Left -> R.string.message_style_side_edge_left
                            SideBubbleHorizontalEdge.Right -> R.string.message_style_side_edge_right
                        }
                    },
                    onSelect = onHorizontalEdgeChange,
                    enabled = enabled,
                )
            },
            settingsCardScopeItem("position-y") {
                SettingsSliderRow(
                    title = stringResource(R.string.message_style_position_y),
                    value = settings.sideBubbleYFraction,
                    valueRange = MessagePlacementFractions.MIN_Y..MessagePlacementFractions.MAX_Y,
                    enabled = enabled,
                    label = "",
                    formatLabel = { "${(it * 100).toInt()}%" },
                    keyPoints = SETTINGS_SLIDER_PERCENT_KEY_POINTS_01,
                    triggersLayoutPreview = true,
                    onLayoutPreviewValueChange = onYFractionPreviewChange,
                    onValueChange = { fraction ->
                        onYFractionPreviewCommit()
                        onYFractionChange(fraction)
                    },
                )
            },
        ),
    )
}
