package com.slideindex.app.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.settings.components.LocalSettingsCardScope
import com.slideindex.app.ui.settings.components.PermissionCard as PermissionCardImpl
import com.slideindex.app.ui.settings.components.SettingDropdownRow as SettingDropdownRowImpl
import com.slideindex.app.ui.settings.components.SettingLinkRow as SettingLinkRowImpl
import com.slideindex.app.ui.settings.components.SettingNavigationRow as SettingNavigationRowImpl
import com.slideindex.app.ui.settings.components.SettingSpinnerRow as SettingSpinnerRowImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import com.slideindex.app.ui.settings.components.SettingRadioRow as SettingRadioRowImpl
import com.slideindex.app.ui.settings.components.SettingSwitchNavigationRow as SettingSwitchNavigationRowImpl
import com.slideindex.app.ui.settings.components.SettingSwitchRow as SettingSwitchRowImpl
import com.slideindex.app.ui.settings.components.SettingToggleRow as SettingToggleRowImpl
import com.slideindex.app.ui.settings.components.SettingsCardScope
import com.slideindex.app.ui.settings.components.SettingsEmbeddedContent as SettingsEmbeddedContentImpl
import com.slideindex.app.ui.settings.components.SettingsLazyScreenScaffold as SettingsLazyScreenScaffoldImpl
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold as SettingsScreenScaffoldImpl
import com.slideindex.app.ui.settings.components.SettingsRangeSliderRow as SettingsRangeSliderRowImpl
import com.slideindex.app.ui.settings.components.SettingsSliderRow as SettingsSliderRowImpl
import com.slideindex.app.ui.settings.components.ThemeColorPicker as ThemeColorPickerImpl

@Composable
fun SettingsEmbeddedContent(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) = SettingsEmbeddedContentImpl(modifier, contentPadding, content)

@Composable
fun SettingsScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    pageHint: String? = null,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    embedded: Boolean = false,
    scrollContent: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    embeddedContentPadding: PaddingValues = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 12.dp),
    /** 悬浮按钮需要预留的底部空间，见 [com.slideindex.app.ui.miuix.MiuixSettingsFabInset]。 */
    fabInset: androidx.compose.ui.unit.Dp = 0.dp,
    /** 顶栏与第一张卡之间的额外间距，见 [com.slideindex.app.ui.miuix.MiuixTopBarContentDefaults]。 */
    contentTopPadding: androidx.compose.ui.unit.Dp = 0.dp,
    containerColor: Color? = null,
    imePaddingEnabled: Boolean = true,
    hideTopBar: Boolean = false,
    content: LazyListScope.() -> Unit,
) = SettingsScreenScaffoldImpl(
    title = title,
    modifier = modifier,
    pageHint = pageHint,
    subtitle = subtitle,
    onBack = onBack,
    embedded = embedded,
    scrollContent = scrollContent,
    actions = actions,
    floatingActionButton = floatingActionButton,
    bottomBar = bottomBar,
    embeddedContentPadding = embeddedContentPadding,
    fabInset = fabInset,
    contentTopPadding = contentTopPadding,
    containerColor = containerColor,
    imePaddingEnabled = imePaddingEnabled,
    hideTopBar = hideTopBar,
    content = content,
)

@Composable
fun SettingsLazyScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    pageHint: String? = null,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    userScrollEnabled: Boolean = true,
    /** 悬浮按钮需要预留的底部空间，见 [com.slideindex.app.ui.miuix.MiuixSettingsFabInset]。 */
    fabInset: androidx.compose.ui.unit.Dp = 0.dp,
    content: LazyListScope.() -> Unit,
) = SettingsLazyScreenScaffoldImpl(
    title = title,
    modifier = modifier,
    pageHint = pageHint,
    subtitle = subtitle,
    onBack = onBack,
    actions = actions,
    floatingActionButton = floatingActionButton,
    bottomContent = bottomContent,
    userScrollEnabled = userScrollEnabled,
    fabInset = fabInset,
    content = content,
)

@Composable
fun SettingsCardScope.SettingSwitchRow(
    title: String,
    subtitle: String? = null,
    icon: (@Composable (accessibilityLabel: String) -> Unit)? = null,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) = SettingSwitchRowImpl(title, subtitle, icon, checked, enabled, onCheckedChange)

@Composable
fun SettingsCardScope.SettingSwitchNavigationRow(
    title: String,
    subtitle: String,
    icon: (@Composable (accessibilityLabel: String) -> Unit)? = null,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onNavigate: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
) = SettingSwitchNavigationRowImpl(
    title,
    subtitle,
    icon,
    checked,
    enabled,
    onCheckedChange,
    onNavigate,
    onLongClick,
    subtitleContent,
)

@Composable
fun SettingsCardScope.SettingLinkRow(
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = SettingLinkRowImpl(title, subtitle, enabled, onClick)

@Composable
fun SettingsCardScope.SettingDropdownRow(
    title: String,
    subtitle: String? = null,
    items: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    icon: (@Composable (accessibilityLabel: String) -> Unit)? = null,
    onSelectedIndexChange: (Int) -> Unit,
) = SettingDropdownRowImpl(
    title = title,
    subtitle = subtitle,
    items = items,
    selectedIndex = selectedIndex,
    enabled = enabled,
    icon = icon,
    onSelectedIndexChange = onSelectedIndexChange,
)

@Composable
fun SettingsCardScope.SettingSpinnerRow(
    title: String,
    subtitle: String? = null,
    dialogButtonText: String,
    items: List<DropdownItem>,
    selectedIndex: Int,
    enabled: Boolean = true,
    icon: (@Composable (accessibilityLabel: String) -> Unit)? = null,
    onSelectedIndexChange: (Int) -> Unit,
) = SettingSpinnerRowImpl(
    title = title,
    subtitle = subtitle,
    dialogButtonText = dialogButtonText,
    items = items,
    selectedIndex = selectedIndex,
    enabled = enabled,
    icon = icon,
    onSelectedIndexChange = onSelectedIndexChange,
)

@Composable
fun SettingsCardScope.SettingToggleRow(
    icon: @Composable (accessibilityLabel: String) -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) = SettingToggleRowImpl(icon, title, subtitle, checked, enabled, onCheckedChange)

@Composable
fun SettingsCardScope.SettingNavigationRow(
    icon: @Composable (accessibilityLabel: String) -> Unit,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null,
) = SettingNavigationRowImpl(icon, title, subtitle, enabled, onClick, trailingContent)

@Composable
fun SettingsCardScope.SettingRadioRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    enabled: Boolean = true,
    segmentKey: Any = title,
    onClick: () -> Unit,
) = SettingRadioRowImpl(title, subtitle, selected, enabled, segmentKey, onClick)

@Composable
fun SettingsCardScope.SettingsSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean,
    label: String,
    formatLabel: ((Float) -> String)? = null,
    commitOnFinish: Boolean = true,
    snapValue: ((Float) -> Float)? = null,
    startLabel: String? = null,
    endLabel: String? = null,
    keyPoints: List<Float>? = null,
    summary: String? = null,
    triggersLayoutPreview: Boolean = false,
    onLayoutPreviewStart: () -> Unit = {},
    onLayoutPreviewStop: () -> Unit = {},
    onLayoutPreviewValueChange: (Float) -> Unit = {},
    onValueChange: (Float) -> Unit,
) = SettingsSliderRowImpl(
    title = title,
    value = value,
    valueRange = valueRange,
    steps = steps,
    enabled = enabled,
    label = label,
    formatLabel = formatLabel,
    commitOnFinish = commitOnFinish,
    snapValue = snapValue,
    startLabel = startLabel,
    endLabel = endLabel,
    keyPoints = keyPoints,
    summary = summary,
    triggersLayoutPreview = triggersLayoutPreview,
    onLayoutPreviewStart = onLayoutPreviewStart,
    onLayoutPreviewStop = onLayoutPreviewStop,
    onLayoutPreviewValueChange = onLayoutPreviewValueChange,
    onValueChange = onValueChange,
)

@Composable
fun SettingsCardScope.SettingsRangeSliderRow(
    title: String,
    values: ClosedFloatingPointRange<Float>,
    valueRange: ClosedFloatingPointRange<Float>,
    startLabel: String,
    endLabel: String,
    enabled: Boolean,
    triggersLayoutPreview: Boolean = false,
    onLayoutPreviewStart: () -> Unit = {},
    onLayoutPreviewStop: () -> Unit = {},
    onLayoutPreviewValueChange: (ClosedFloatingPointRange<Float>) -> Unit = {},
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
) = SettingsRangeSliderRowImpl(
    title, values, valueRange, startLabel, endLabel, enabled,
    triggersLayoutPreview, onLayoutPreviewStart, onLayoutPreviewStop,
    onLayoutPreviewValueChange, onValueChange,
)

@Composable
fun PermissionCard(
    title: String,
    description: String,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier,
    grantLabel: String = stringResource(R.string.grant_permission),
) = PermissionCardImpl(title, description, onGrant, modifier, grantLabel)

@Composable
fun SettingsCardScope.ThemeColorPicker(
    selected: Int,
    enabled: Boolean,
    onColorSelected: (Int) -> Unit,
) = ThemeColorPickerImpl(selected, enabled, onColorSelected)
