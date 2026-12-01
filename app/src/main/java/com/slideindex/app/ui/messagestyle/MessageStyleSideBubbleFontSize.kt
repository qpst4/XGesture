@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.slideindex.app.ui.messagestyle

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.message.MessageSettings
import com.slideindex.app.message.SideBubbleFontSize
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingSegmentedRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem

/**
 * 侧边气泡字号：三档用自定义 [com.slideindex.app.ui.SegmentedControl] 一行呈现。
 *
 * 与「取词面板 / 布局与行为」等页同一套分段控件；卡片行自己带标题与说明，
 * 所以不再额外加小标题 + hint 两行（原来 3 个 radio 行也一并去掉）。
 */
fun LazyListScope.sideBubbleFontSizeSection(
    settings: MessageSettings,
    enabled: Boolean,
    sectionTitle: String,
    fontSizeHint: String,
    onFontSizeLevelChange: (Int) -> Unit,
) {
    groupedCardItems(
        keyPrefix = "message-side-font-size",
        items = listOf(
            settingsCardScopeItem("font-size") {
                SettingSegmentedRow(
                    title = sectionTitle,
                    subtitle = fontSizeHint,
                    items = listOf(
                        SideBubbleFontSize.SMALL,
                        SideBubbleFontSize.NORMAL,
                        SideBubbleFontSize.LARGE,
                    ),
                    selected = SideBubbleFontSize.coerce(settings.sideBubbleFontSizeLevel),
                    labelRes = { level ->
                        when (level) {
                            SideBubbleFontSize.SMALL -> R.string.message_style_side_font_size_small
                            SideBubbleFontSize.LARGE -> R.string.message_style_side_font_size_large
                            else -> R.string.message_style_side_font_size_normal
                        }
                    },
                    onSelect = onFontSizeLevelChange,
                    enabled = enabled,
                )
            },
        ),
    )
}
