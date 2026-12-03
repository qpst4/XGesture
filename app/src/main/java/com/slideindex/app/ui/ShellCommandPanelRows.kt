package com.slideindex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.privilege.PrivilegeGateway
import com.slideindex.app.privilege.PrivilegeUiStrings
import com.slideindex.app.shell.ShellCommand
import com.slideindex.app.shell.ShellCommandModeResolver
import com.slideindex.app.shell.ShellExecutionMode
import com.slideindex.app.ui.miuix.MiuixFormDialog
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.settings.components.SettingLinkRow
import com.slideindex.app.ui.settings.components.SettingsCardRow
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsCardSegmentContent
import com.slideindex.app.ui.settings.components.settingsCardItems
import com.slideindex.app.ui.settings.components.settingsGroupedRowBackground
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShellRootStatusCard(
    rootAvailable: Boolean?,
    checking: Boolean,
    onCheck: () -> Unit,
    embeddedInOverlay: Boolean = false,
) {
    val card = settingsCardItems(rootAvailable, checking) {
        SettingsCardRow(key = "shell_root_status") { position ->
            BasicComponent(
                modifier = Modifier.settingsGroupedRowBackground(position.index, position.count),
                title = stringResource(R.string.shell_panel_root_status_title),
                summary = when {
                    checking -> stringResource(R.string.shell_panel_root_unknown)
                    rootAvailable == true -> stringResource(R.string.shell_panel_root_ready)
                    rootAvailable == false -> stringResource(R.string.shell_panel_root_unavailable)
                    else -> stringResource(R.string.shell_panel_root_unknown)
                },
                startAction = {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    checking -> MaterialTheme.colorScheme.outline
                                    rootAvailable == true -> MaterialTheme.colorScheme.primary
                                    rootAvailable == false -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.outline
                                },
                            ),
                    )
                },
                endActions = {
                    if (checking) {
                        LoadingIndicator(modifier = Modifier.size(20.dp))
                    } else {
                        IconButton(onClick = onCheck) {
                            MiuixSymbolIcon(
                                MiuixIcons.Symbol.Refresh.at(430f),
                                contentDescription = stringResource(R.string.shell_panel_root_check),
                            )
                        }
                    }
                },
            )
        }
    }
    if (embeddedInOverlay) {
        SettingsCardSegmentContent { card.RenderRows() }
    } else {
        card.RenderRows()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShellShizukuStatusCard(
    shizukuGranted: Boolean,
    restartingService: Boolean,
    onRequestShizuku: () -> Unit,
    onRestartService: () -> Unit,
    embeddedInOverlay: Boolean = false,
) {
    val card = settingsCardItems(shizukuGranted, restartingService) {
        SettingsCardRow(key = "shell_shizuku_status") { position ->
            BasicComponent(
                modifier = Modifier.settingsGroupedRowBackground(position.index, position.count),
                title = stringResource(PrivilegeUiStrings.shellPanelLabelRes()),
                summary = if (shizukuGranted) {
                    stringResource(PrivilegeUiStrings.shellPanelActiveDescRes())
                } else {
                    stringResource(PrivilegeUiStrings.shellPanelInactiveDescRes())
                },
                startAction = {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (shizukuGranted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            ),
                    )
                },
                endActions = {
                    if (shizukuGranted && PrivilegeGateway.isShizukuMode()) {
                        if (restartingService) {
                            LoadingIndicator(modifier = Modifier.size(20.dp))
                        } else {
                            IconButton(onClick = onRestartService) {
                                MiuixSymbolIcon(
                                    MiuixIcons.Symbol.Refresh.at(430f),
                                    contentDescription = stringResource(R.string.shell_panel_restart_shizuku),
                                )
                            }
                        }
                    }
                },
            )
        }
        if (!shizukuGranted && PrivilegeGateway.isShizukuMode()) {
            SettingLinkRow(
                title = stringResource(PrivilegeUiStrings.shellPanelGrantTitleRes()),
                subtitle = stringResource(PrivilegeUiStrings.shellPanelGrantDescRes()),
                onClick = onRequestShizuku,
            )
        }
    }
    if (embeddedInOverlay) {
        SettingsCardSegmentContent { card.RenderRows() }
    } else {
        card.RenderRows()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShellExecutionEnvironmentCard(
    rootAvailable: Boolean?,
    checkingRoot: Boolean,
    onCheckRoot: () -> Unit,
    shizukuGranted: Boolean,
    restartingService: Boolean,
    onRequestShizuku: () -> Unit,
    onRestartService: () -> Unit,
) {
    val rootText = when {
        checkingRoot -> stringResource(R.string.shell_panel_root_unknown)
        rootAvailable == true -> stringResource(R.string.shell_panel_root_ready)
        rootAvailable == false -> stringResource(R.string.shell_panel_root_unavailable)
        else -> stringResource(R.string.shell_panel_root_unknown)
    }
    val shizukuText = if (shizukuGranted) {
        stringResource(R.string.shell_panel_shizuku_ready)
    } else {
        stringResource(R.string.shell_panel_shizuku_unavailable)
    }
    val shizukuNeedsGrant = !shizukuGranted && PrivilegeGateway.isShizukuMode()
    var showDetails by remember { mutableStateOf(false) }
    val statusColor = shellEnvironmentStatus(
        checking = checkingRoot || restartingService,
        rootAvailable = rootAvailable,
        shizukuGranted = shizukuGranted,
    ).color()

    val card = settingsCardItems(rootAvailable, checkingRoot, shizukuGranted, restartingService) {
        SettingsCardRow(key = "shell_environment") { position ->
            BasicComponent(
                modifier = Modifier.settingsGroupedRowBackground(position.index, position.count),
                title = stringResource(R.string.shell_panel_environment_title),
                summary = stringResource(
                    R.string.shell_panel_environment_summary,
                    shizukuText,
                    rootText,
                ),
                onClick = { showDetails = true },
                startAction = {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                },
                endActions = {
                    when {
                        checkingRoot || restartingService -> {
                            LoadingIndicator(modifier = Modifier.size(20.dp))
                        }
                        shizukuNeedsGrant -> {
                            MiuixTextButton(
                                text = stringResource(PrivilegeUiStrings.shellPanelGrantTitleRes()),
                                onClick = onRequestShizuku,
                            )
                        }
                        else -> {
                            IconButton(onClick = onCheckRoot) {
                                MiuixSymbolIcon(
                                    MiuixIcons.Symbol.Refresh.at(430f),
                                    contentDescription = stringResource(R.string.shell_panel_root_check),
                                )
                            }
                        }
                    }
                },
            )
        }
    }
    card.RenderRows()

    MiuixFormDialog(
        show = showDetails,
        onDismissRequest = { showDetails = false },
        title = stringResource(R.string.shell_panel_environment_title),
        confirmText = stringResource(R.string.confirm),
        onConfirm = { showDetails = false },
        dismissText = null,
    ) {
        Column {
            Text(
                stringResource(
                    R.string.shell_panel_environment_detail_shizuku,
                    shizukuText,
                ),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.shell_panel_environment_detail_root,
                    rootText,
                ),
            )
            Spacer(Modifier.height(16.dp))
            GlassDialogButton(
                onClick = onCheckRoot,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MiuixText(
                    text = stringResource(R.string.shell_panel_root_check),
                    style = MiuixTheme.textStyles.button,
                    maxLines = 1,
                )
            }
            if (shizukuGranted && PrivilegeGateway.isShizukuMode()) {
                Spacer(Modifier.height(8.dp))
                GlassDialogButton(
                    onClick = onRestartService,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MiuixText(
                        text = stringResource(R.string.shell_panel_restart_shizuku),
                        style = MiuixTheme.textStyles.button,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShellCommandCard(
    item: ShellCommand,
    running: Boolean,
    enabled: Boolean,
    available: Boolean = true,
    onEdit: () -> Unit,
    onRun: () -> Unit,
) {
    Card(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (item.hasCustomIcon()) {
                ShellCommandIcon(
                    command = item,
                    modifier = Modifier
                        .padding(top = 2.dp, end = 8.dp)
                        .size(32.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp),
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        when (item.executionMode ?: ShellCommandModeResolver.currentDefault()) {
                            ShellExecutionMode.ROOT -> R.string.shell_panel_mode_root
                            ShellExecutionMode.SHIZUKU -> R.string.shell_panel_mode_shizuku
                        },
                    ) + if (!available) {
                        " · " + stringResource(R.string.shell_panel_mode_status_unavailable)
                    } else {
                        ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (available) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.command,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (running) {
                LoadingIndicator(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(32.dp),
                )
            } else {
                IconButton(
                    onClick = onRun,
                    enabled = enabled,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.shell_panel_run),
                        tint = if (available) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
