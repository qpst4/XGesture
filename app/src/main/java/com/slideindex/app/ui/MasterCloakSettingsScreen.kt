package com.slideindex.app.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slideindex.app.R
import com.slideindex.app.cloak.MasterCloakController
import com.slideindex.app.cloak.MasterCloakStore
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingCheckboxRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一键隐身 / 银行风控避嫌模式设置页。
 *
 * 页面区域 → 组件 → 理由：
 * - 状态与快捷开关 → `groupedCardItems` + `SettingSwitchRow` / `SettingNavigationRow`
 * - 联动无障碍服务清单 → `groupedCardItems` + `SettingCheckboxRow`
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MasterCloakSettingsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val config by MasterCloakStore.state.collectAsStateWithLifecycle()
    var companions by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(Unit) {
        MasterCloakStore.reload(context)
        companions = withContext(Dispatchers.IO) {
            MasterCloakController.listCompanionAccessibilityServices(context)
        }
    }

    val statusTitle = stringResource(R.string.master_cloak_section_status)
    val servicesTitle = stringResource(R.string.master_cloak_section_services)

    SettingsScreenScaffold(
        title = stringResource(R.string.master_cloak_title),
        pageHint = stringResource(R.string.master_cloak_subtitle),
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "cloak-status-title", title = statusTitle)
        groupedCardItems(
            keyPrefix = "cloak_status",
            items = listOf(
                settingsCardScopeItem("cloak-toggle") {
                    SettingSwitchRow(
                        title = stringResource(R.string.master_cloak_toggle_title),
                        subtitle = stringResource(
                            if (config.cloaked) R.string.master_cloak_status_on else R.string.master_cloak_status_off,
                        ),
                        checked = config.cloaked,
                        enabled = true,
                        onCheckedChange = { enabled ->
                            if (enabled) MasterCloakController.cloak(context)
                            else MasterCloakController.restore(context)
                        },
                    )
                },
                settingsCardScopeItem("cloak-pause-overlays") {
                    SettingSwitchRow(
                        title = stringResource(R.string.master_cloak_pause_overlays_title),
                        subtitle = stringResource(R.string.master_cloak_pause_overlays_desc),
                        checked = config.pauseOverlays,
                        enabled = true,
                        onCheckedChange = { enabled ->
                            MasterCloakStore.update(context) { it.copy(pauseOverlays = enabled) }
                        },
                    )
                },
            ),
        )

        settingsLazySmallTitle(key = "cloak-services-title", title = servicesTitle)
        if (companions.isEmpty()) {
            groupedCardItems(
                keyPrefix = "cloak_services_empty",
                items = listOf(
                    settingsCardScopeItem("cloak-empty") {
                        SettingNavigationRow(
                            icon = { label -> androidx.compose.material3.Icon(ThinActionIcons.VisibilityOff, contentDescription = label) },
                            title = stringResource(R.string.master_cloak_no_other_services),
                            subtitle = stringResource(R.string.master_cloak_no_other_services_desc),
                            onClick = {},
                        )
                    },
                ),
            )
        } else {
            groupedCardItems(
                keyPrefix = "cloak_services",
                items = companions.map { (id, label) ->
                    settingsCardScopeItem("svc-$id") {
                        val selected = id in config.companionA11yServices
                        SettingCheckboxRow(
                            title = label,
                            subtitle = id,
                            checked = selected,
                            onCheckedChange = { checked ->
                                MasterCloakStore.update(context) { current ->
                                    val next = if (checked) {
                                        current.companionA11yServices + id
                                    } else {
                                        current.companionA11yServices - id
                                    }
                                    current.copy(companionA11yServices = next)
                                }
                            },
                        )
                    }
                },
            )
        }
    }
}
