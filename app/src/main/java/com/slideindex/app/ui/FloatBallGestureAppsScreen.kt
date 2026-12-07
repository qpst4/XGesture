package com.slideindex.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold

/**
 * 悬浮球手势的「按应用」列表。
 *
 * 与触钮的「按应用分档」没有关系：这里只覆盖 16 个悬浮球手势动作，不碰触钮、也不碰球的
 * 位置/外观/显隐/取词面板。未列出的 App 一律跟随全局；删除某一项 = 该 App 恢复跟随全局。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatBallGestureAppsScreen(
    packages: Collection<String>,
    onBack: () -> Unit,
    onAddApp: () -> Unit,
    onRemoveApp: (String) -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val entries = rememberAppPackageEntries(packages)
    val sectionTitle = stringResource(R.string.float_ball_gesture_apps_configured)

    SettingsLazyScreenScaffold(
        title = stringResource(R.string.float_ball_gesture_apps_title),
        pageHint = stringResource(R.string.float_ball_gesture_apps_desc),
        onBack = onBack,
    ) {
        if (entries.isEmpty()) {
            managedAppListEmpty(key = "float-ball-app-gestures-empty") {
                stringResource(R.string.float_ball_gesture_apps_empty)
            }
        } else {
            managedAppListSectionTitle(
                key = "float-ball-app-gestures-section",
                title = { sectionTitle },
            )
            managedAppPackageRows(
                keyPrefix = "float-ball-app-gestures",
                entries = entries,
                actionIcon = Icons.Default.Close,
                actionDescription = { stringResource(R.string.float_ball_gesture_apps_remove) },
                missingIcon = Icons.Default.Block,
                onAction = { onRemoveApp(it.packageName) },
                subtitle = { stringResource(R.string.float_ball_gesture_app_row_summary) },
                onRowClick = { onOpenApp(it.packageName) },
            )
            // 「已配置应用」卡与「添加应用」卡之间补 12dp：两张独立圆角卡零间距贴在一起
            // 会出现"双圆角掐腰"（`managedAppListAddRow` 自身不带顶部外边距）。
            LazySettingsItem(key = "float-ball-app-gestures-gap") {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        managedAppListAddRow(
            key = "float-ball-app-gestures-add",
            title = { stringResource(R.string.float_ball_gesture_apps_add) },
            subtitle = { stringResource(R.string.float_ball_gesture_apps_add_desc) },
            onClick = onAddApp,
        )
    }
}
