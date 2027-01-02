package com.slideindex.app.ui.quicklauncher

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.launcher.QuickLauncherPanel
import com.slideindex.app.launcher.QuickLauncherPanelDefaults
import com.slideindex.app.launcher.QuickLauncherPanelMutator
import com.slideindex.app.ui.ActionIconView
import com.slideindex.app.ui.GlobalIconStore
import com.slideindex.app.ui.materialSymbol
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixGlassIconDropdown
import com.slideindex.app.ui.miuix.MiuixInsetCardComponentMargin
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSliderRow
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.MiuixTabSettingsCard
import com.slideindex.app.ui.miuix.at
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickLauncherPanelManagementSection(
    panels: List<QuickLauncherPanel>,
    selectedIndex: Int,
    defaultColumns: Int,
    defaultRows: Int,
    onPanelsChange: (List<QuickLauncherPanel>) -> Unit,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 编辑器里由列表页负责面板切换/新建，这里只显示当前面板（不再用 TabRow）。 */
    showPanelSwitcher: Boolean = true,
    allowAddPanel: Boolean = true,
) {
    val latestPanels by rememberUpdatedState(panels)
    val safeIndex = selectedIndex.coerceIn(0, (panels.size - 1).coerceAtLeast(0))
    val currentPanel = panels.getOrElse(safeIndex) { QuickLauncherPanelDefaults.defaultPanel() }
    var renameTarget by remember { mutableStateOf<QuickLauncherPanel?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<QuickLauncherPanel?>(null) }
    var iconTarget by remember { mutableStateOf<QuickLauncherPanel?>(null) }
    val context = LocalContext.current
    // revision 进 key：弹窗里改完图标要立刻换图（prefs 本身不是 Compose 状态）。
    val panelIconKey = remember(currentPanel.id, GlobalIconStore.revision) {
        GlobalIconStore.panelIcon(context, currentPanel.id)
    }

    fun updatePanel(index: Int, updated: QuickLauncherPanel) {
        val panelId = latestPanels.getOrNull(index)?.id ?: return
        onPanelsChange(QuickLauncherPanelMutator.replacePanel(latestPanels, panelId, updated))
    }

    val renameLabel = stringResource(R.string.quick_launcher_panel_rename)
    LaunchedEffect(renameTarget?.id) {
        renameTarget?.let { renameText = it.name }
    }
    val duplicateLabel = stringResource(R.string.quick_launcher_panel_duplicate)
    val deleteLabel = stringResource(R.string.quick_launcher_panel_delete)
    val customIconLabel = stringResource(R.string.quick_launcher_panel_custom_icon)
    // 文案在组合期取好：LocalContext 取资源不跟随 Configuration（lint: LocalContextGetResourceValueCall）。
    val panelLimitReachedMessage = stringResource(
        R.string.quick_launcher_panel_limit_reached,
        QuickLauncherPanelDefaults.MAX_PANELS,
    )
    val panelMenuEntry = DropdownEntry(
        items = listOf(
            DropdownItem(
                text = renameLabel,
                onClick = {
                    renameTarget = currentPanel
                    renameText = currentPanel.name
                },
                icon = { modifier ->
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = null,
                        modifier = modifier.size(20.dp),
                    )
                },
            ),
            DropdownItem(
                text = customIconLabel,
                onClick = { iconTarget = currentPanel },
                icon = { modifier ->
                    Icon(
                        Icons.Outlined.Image,
                        contentDescription = null,
                        modifier = modifier.size(20.dp),
                    )
                },
            ),
            DropdownItem(
                text = duplicateLabel,
                enabled = panels.size < QuickLauncherPanelDefaults.MAX_PANELS,
                onClick = {
                    QuickLauncherPanelMutator.duplicatePanel(latestPanels, currentPanel.id)
                        ?.let { duplicated ->
                            onPanelsChange(duplicated)
                            onSelectedIndexChange(duplicated.lastIndex)
                        }
                },
                icon = { modifier ->
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = modifier.size(20.dp),
                    )
                },
            ),
            DropdownItem(
                text = deleteLabel,
                enabled = panels.size > 1,
                onClick = { deleteTarget = currentPanel },
                icon = { modifier ->
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = modifier.size(20.dp),
                    )
                },
            ),
        ),
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallTitle(stringResource(R.string.quick_launcher_panels_section))

        val displayName = currentPanel.name.ifBlank {
            stringResource(R.string.quick_launcher_panel_default_name, safeIndex + 1)
        }

        MiuixTabSettingsCard(
            tabs = if (showPanelSwitcher && panels.size > 1) {
                panels.mapIndexed { index, panel ->
                    panel.name.ifBlank {
                        stringResource(R.string.quick_launcher_panel_default_name, index + 1)
                    }
                }
            } else {
                null
            },
            selectedTabIndex = if (showPanelSwitcher) safeIndex else 0,
            onTabSelected = onSelectedIndexChange,
        ) {
            val panelPagerState = rememberPagerState(
                initialPage = safeIndex,
                pageCount = { panels.size.coerceAtLeast(1) },
            )
            LaunchedEffect(safeIndex, panels.size) {
                if (panelPagerState.currentPage != safeIndex && safeIndex in 0 until panelPagerState.pageCount) {
                    panelPagerState.springAnimateToPage(safeIndex)
                }
            }
            HorizontalPager(
                state = panelPagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                userScrollEnabled = false,
                verticalAlignment = Alignment.CenterVertically,
                key = { panels.getOrNull(it)?.id ?: it },
            ) { panelIndex ->
                val activePanel = panels.getOrNull(panelIndex) ?: currentPanel
                val activeName = activePanel.name.ifBlank {
                    stringResource(R.string.quick_launcher_panel_default_name, panelIndex + 1)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (panelIconKey != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { iconTarget = activePanel },
                            contentAlignment = Alignment.Center,
                        ) {
                            ActionIconView(
                                action = GestureAction.QuickLauncher(activePanel.id),
                                iconKey = panelIconKey,
                                sizeDp = 24,
                                showBackground = false,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = activeName,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                renameTarget = activePanel
                                renameText = activePanel.name
                            }
                            .padding(vertical = 8.dp),
                        style = MiuixTheme.textStyles.title4,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (allowAddPanel) {
                        IconButton(
                            onClick = {
                                val added = QuickLauncherPanelMutator.addPanel(
                                    panels = latestPanels,
                                    defaultColumns = defaultColumns,
                                    defaultRows = defaultRows,
                                )
                                if (added == null) {
                                    Toast.makeText(
                                        context,
                                        panelLimitReachedMessage,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return@IconButton
                                }
                                onPanelsChange(added)
                                onSelectedIndexChange(added.lastIndex)
                            },
                        ) {
                            MiuixSymbolIcon(
                                MiuixIcons.Symbol.Add.at(430f),
                                contentDescription = stringResource(R.string.quick_launcher_panel_add),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    MiuixGlassIconDropdown(
                        entries = listOf(panelMenuEntry),
                        icon = materialSymbol("MoreVert"),
                        contentDescription = renameLabel,
                        capsule = false,
                    )
                }
            }
            MiuixSliderRow(
                title = stringResource(R.string.quick_launcher_grid_columns),
                value = currentPanel.columnsPerPage.toFloat(),
                valueRange = 2f..6f,
                steps = 3,
                enabled = true,
                insideMargin = MiuixInsetCardComponentMargin,
                label = stringResource(R.string.quick_launcher_grid_columns_label, currentPanel.columnsPerPage),
                onValueChange = { updatePanel(safeIndex, currentPanel.copy(columnsPerPage = it.toInt())) },
            )
            MiuixSliderRow(
                title = stringResource(R.string.quick_launcher_grid_rows),
                value = currentPanel.rowsPerPage.toFloat(),
                valueRange = 2f..9f,
                steps = 6,
                enabled = true,
                insideMargin = MiuixInsetCardComponentMargin,
                label = stringResource(R.string.quick_launcher_grid_rows_label, currentPanel.rowsPerPage),
                onValueChange = { updatePanel(safeIndex, currentPanel.copy(rowsPerPage = it.toInt())) },
            )
        }
    }

    // 保留最后一次目标：关闭时先播完退场动画，内容不会瞬间消失。
    var lastIconTarget by remember { mutableStateOf(iconTarget) }
    if (iconTarget != null) lastIconTarget = iconTarget
    val iconTargetPanel = iconTarget ?: lastIconTarget
    if (iconTargetPanel != null) {
        val targetIndex = latestPanels.indexOfFirst { it.id == iconTargetPanel.id }
        PanelIconPickerDialog(
            show = iconTarget != null,
            panel = iconTargetPanel,
            displayName = iconTargetPanel.name.ifBlank {
                if (targetIndex >= 0) {
                    stringResource(R.string.quick_launcher_panel_default_name, targetIndex + 1)
                } else {
                    customIconLabel
                }
            },
            initialIconKey = GlobalIconStore.panelIcon(context, iconTargetPanel.id),
            onDismissRequest = { iconTarget = null },
            onIconChange = { key -> GlobalIconStore.setPanelIcon(context, iconTargetPanel.id, key) },
        )
    }

    MiuixFormDialog(
        show = renameTarget != null,
        onDismissRequest = { renameTarget = null },
        title = stringResource(R.string.quick_launcher_panel_rename),
        confirmText = stringResource(R.string.shell_panel_save),
        confirmEnabled = renameText.isNotBlank(),
        onConfirm = {
            val target = renameTarget ?: return@MiuixFormDialog
            val index = latestPanels.indexOfFirst { it.id == target.id }
            if (index >= 0) {
                updatePanel(index, target.copy(name = renameText.trim()))
            }
            renameTarget = null
        },
    ) {
        MiuixLabeledTextField(
            value = renameText,
            onValueChange = { renameText = it },
            label = stringResource(R.string.quick_launcher_panel_rename),
        )
    }

    MiuixConfirmDialog(
        show = deleteTarget != null,
        onDismissRequest = { deleteTarget = null },
        title = stringResource(R.string.quick_launcher_panel_delete),
        message = stringResource(R.string.quick_launcher_panel_delete_confirm),
        confirmText = stringResource(R.string.shell_panel_delete),
        onConfirm = {
            val target = deleteTarget ?: return@MiuixConfirmDialog
            val removed = QuickLauncherPanelMutator.removePanel(latestPanels, target.id)
            if (removed != null) {
                onPanelsChange(removed)
                onSelectedIndexChange(
                    safeIndex.coerceIn(0, (removed.size - 1).coerceAtLeast(0)),
                )
                // 面板没了，它的自定义图标也一并清掉（否则 prefs / 图片目录里留孤儿）。
                GlobalIconStore.setPanelIcon(context, target.id, null)
                com.slideindex.app.ui.ActionIconStorage.deleteForGlobalKey(
                    context,
                    panelIconStorageKey(target.id),
                )
            }
            deleteTarget = null
        },
    )
}
