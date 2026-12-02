package com.slideindex.app.ui.compose

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.slideindex.app.data.AppInfo
import com.slideindex.app.ui.LoadingContent
import com.slideindex.app.ui.Md3PickerAppLeading
import com.slideindex.app.ui.miuix.miuixGroupedCardItem
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Checkbox

/**
 * 应用多选清单（含加载 / 空态）。
 *
 * 全息启动器的「球面应用」页与搜索面板的「固定应用」页共用这一份行实现，
 * 避免出现第二个「精简版应用选择器」：每行一张独立卡片、左侧应用图标、右侧复选框，
 * 选中键由调用方给出（主实例裸包名，分身 `包名\u0002userId`）。
 *
 * 键统一由 [keyOf] 决定：它必须与应用身份一一对应（分身与主实例同包名，不能用包名当键）。
 */
fun LazyListScope.appChecklistItems(
    apps: List<AppInfo>,
    selectedKeys: Set<String>,
    isLoading: Boolean,
    loadingText: String,
    emptyText: String,
    keyOf: (AppInfo) -> String,
    onToggle: (AppInfo, String) -> Unit,
) {
    when {
        isLoading -> item(key = "app-checklist-loading") {
            LoadingContent(
                message = loadingText,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        apps.isEmpty() -> item(key = "app-checklist-empty") {
            Text(
                text = emptyText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
            )
        }
        else -> items(apps.size, key = { keyOf(apps[it]) }) { index ->
            val app = apps[index]
            val appKey = keyOf(app)
            val selected = appKey in selectedKeys
            val toggle = { onToggle(app, appKey) }
            // 每行**各自一张卡**（segmentIndex=0 / count=1 才会独立成卡）。
            // 横向边距由 `miuixGroupedCardItem` 自带的 12dp 负责，**不要再叠一层** ——
            // 叠了就是 24dp，比同一页的单选卡片更窄，看起来"边距不对"。
            BasicComponent(
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .miuixGroupedCardItem(0, 1),
                title = app.label,
                summary = app.packageName,
                onClick = toggle,
                startAction = { Md3PickerAppLeading(app) },
                endActions = {
                    Checkbox(
                        state = if (selected) ToggleableState.On else ToggleableState.Off,
                        onClick = toggle,
                    )
                },
            )
        }
    }
}
