package com.slideindex.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.slideindex.app.R
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsCardScope

/**
 * 组件详情抽屉里跳转浮动剪贴板设置的行。
 *
 * 独立成文件：`gen-settings-search-index.py` 会从 `*Screen` 所在文件抽取
 * `SettingNavigationRow.title`。参数化路由 `BuiltinComponentDetail` 没有可写的
 * `AppNavKey` 常量，这里的通用「打开配置」不能作为设置行进搜索索引。
 */
@Composable
fun SettingsCardScope.BuiltinComponentClipboardOpenRow(
    onClick: () -> Unit,
) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Settings", contentDescription = label) },
        title = stringResource(R.string.action_center_open_settings),
        subtitle = stringResource(R.string.clipboard_float_settings_desc),
        onClick = onClick,
    )
}

/** 热点资讯组件详情抽屉：打开完整资讯页。 */
@Composable
fun SettingsCardScope.BuiltinComponentHotNewsOpenRow(
    onClick: () -> Unit,
) {
    SettingNavigationRow(
        icon = { label -> SymbolsIcon("Article", contentDescription = label, mirrored = true) },
        title = stringResource(R.string.hot_news_open_full_title),
        subtitle = stringResource(R.string.builtin_component_hot_news_desc),
        onClick = onClick,
    )
}
