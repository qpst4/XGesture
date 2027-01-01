package com.slideindex.app.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.external.AppLinks
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.gesture.KeyEventPresets
import com.slideindex.app.overlay.MagnifierPrefs
import com.slideindex.app.overlay.floatnav.FloatNavFormSetting
import com.slideindex.app.overlay.floatnav.FloatNavPrefs
import com.slideindex.app.overlay.movescreen.MoveScreenPrefs
import com.slideindex.app.pagescroll.PageScrollPrefs
import com.slideindex.app.pagescroll.PageScrollSettings
import com.slideindex.app.screendraw.ScreenDrawPrefs
import com.slideindex.app.screendraw.ScreenDrawShape
import com.slideindex.app.settings.AppCarouselSwitcherSettings
import com.slideindex.app.settings.CircleToSearchSettings
import com.slideindex.app.settings.PreviousAppMode
import com.slideindex.app.settings.ScreenOffAnimationStyles
import com.slideindex.app.settings.TaskSwitcherCloseMode
import com.slideindex.app.settings.TaskSwitcherSettingsLimits
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SETTINGS_SLIDER_PERCENT_KEY_POINTS_01
import com.slideindex.app.ui.settings.components.SettingCheckboxRow
import com.slideindex.app.ui.settings.components.SettingDropdownRow
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingSwitchRow
import com.slideindex.app.ui.settings.components.SettingsSliderRow
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.util.InputMethodActionPrefs
import com.slideindex.app.util.InputMethodCatalog
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 动作详情页：基本信息（描述 / 深链 / 参数 / 立即执行）+ 设置（打开配置或提示）。
 *
 * 与旧分支保持同一张「基本信息」卡；区别是深链换成真实格式，内容型动作的参数放在
 * 同一张卡里，「立即执行」用表单值而不是空动作。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionDetailScreen(
    action: GestureAction,
    entry: BuiltInActionEntry,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onTest: ((GestureAction) -> Unit)?,
    taskSwitcherWidthDp: Int? = null,
    onTaskSwitcherWidthChange: ((Int) -> Unit)? = null,
    taskSwitcherCloseMode: TaskSwitcherCloseMode? = null,
    onTaskSwitcherCloseModeChange: ((TaskSwitcherCloseMode) -> Unit)? = null,
    taskSwitcherOffsetXDp: Int = TaskSwitcherSettingsLimits.DEFAULT_OFFSET_DP,
    onTaskSwitcherOffsetXDpChange: ((Int) -> Unit)? = null,
    taskSwitcherOffsetYDp: Int = TaskSwitcherSettingsLimits.DEFAULT_OFFSET_DP,
    onTaskSwitcherOffsetYDpChange: ((Int) -> Unit)? = null,
    taskSwitcherCursorEnabled: Boolean = false,
    onTaskSwitcherCursorEnabledChange: ((Boolean) -> Unit)? = null,
    taskSwitcherCursorScale: Float = TaskSwitcherSettingsLimits.DEFAULT_CURSOR_SCALE,
    onTaskSwitcherCursorScaleChange: ((Float) -> Unit)? = null,
    taskSwitcherCursorDismissSec: Float = TaskSwitcherSettingsLimits.DEFAULT_CURSOR_TIMEOUT_SEC,
    onTaskSwitcherCursorDismissSecChange: ((Float) -> Unit)? = null,
    taskSwitcherCursorCancelSec: Float = TaskSwitcherSettingsLimits.DEFAULT_CURSOR_TIMEOUT_SEC,
    onTaskSwitcherCursorCancelSecChange: ((Float) -> Unit)? = null,
    previousAppMode: PreviousAppMode? = null,
    onPreviousAppModeChange: ((PreviousAppMode) -> Unit)? = null,
    previousAppSmallWindow: Boolean = false,
    onPreviousAppSmallWindowChange: ((Boolean) -> Unit)? = null,
    musicRecognitionEngine: com.slideindex.app.settings.MusicRecognitionEngine =
        com.slideindex.app.settings.MusicRecognitionEngine.AUTO,
    onMusicRecognitionEngineChange: ((com.slideindex.app.settings.MusicRecognitionEngine) -> Unit)? = null,
    screenshotTrimStatusBar: Boolean = false,
    onScreenshotTrimStatusBarChange: ((Boolean) -> Unit)? = null,
    screenOffAnimationEnabled: Boolean = false,
    onScreenOffAnimationEnabledChange: ((Boolean) -> Unit)? = null,
    screenOffAnimationStyle: Int = 0,
    onScreenOffAnimationStyleChange: ((Int) -> Unit)? = null,
    screenOffAnimationDurationMs: Int = 2600,
    onScreenOffAnimationDurationChange: ((Int) -> Unit)? = null,
    remindPresetMinutes: List<Int> = emptyList(),
    onRemindPresetMinutesChange: ((List<Int>) -> Unit)? = null,
    remindUseSystemTimer: Boolean = false,
    onRemindUseSystemTimerChange: ((Boolean) -> Unit)? = null,
    appCarouselSwitcher: AppCarouselSwitcherSettings? = null,
    onAppCarouselSwitcherChange: ((AppCarouselSwitcherSettings) -> Unit)? = null,
    freeWindowSwapExisting: Boolean = false,
    onFreeWindowSwapExistingChange: ((Boolean) -> Unit)? = null,
    circleToSearch: CircleToSearchSettings = CircleToSearchSettings(),
    onCircleToSearchChange: ((CircleToSearchSettings) -> Unit)? = null,
    expandPanelCentered: Boolean = false,
    onExpandPanelCenteredChange: ((Boolean) -> Unit)? = null,
    expandPanelBottomMarginDp: Int = 0,
    onExpandPanelBottomMarginDpChange: ((Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val label = gestureActionLabel(action)
    val description = gestureActionDescription(action)
    val permissionHint = gestureActionPermissionHint(
        action,
        context,
        appCarouselSwitcher?.listSource,
    )
    val specialHint = entry.special?.let { stringResource(it.hintRes) }
        ?: when (entry.type) {
            GestureActionType.FINGERTIP_RING -> stringResource(R.string.action_center_special_fingertip)
            GestureActionType.REGIONAL_SCREENSHOT_PICK ->
                stringResource(R.string.action_center_special_regional)
            else -> null
        }
    val infoTitle = stringResource(R.string.action_center_info)
    val introTitle = stringResource(R.string.action_center_intro)
    val settingsTitle = stringResource(R.string.action_center_settings)
    val circleToSearchAppSettingsTitle = stringResource(R.string.circle_to_search_app_settings)
    val circleToSearchModuleSettingsTitle = stringResource(R.string.circle_to_search_module_settings)
    val cycleRotationTitle = stringResource(R.string.cycle_input_method_rotation_title)
    val cycleRotationTip = stringResource(R.string.cycle_input_method_rotation_tip)
    val openSettingsTitle = if (entry.type == GestureActionType.TODO_SIDEBAR) {
        stringResource(R.string.todo_sidebar_settings_title)
    } else {
        stringResource(R.string.action_center_open_settings)
    }
    val settingsDesc = stringResource(R.string.action_center_settings_desc)
    val deeplinkTitle = stringResource(R.string.action_center_deeplink)
    val runLabel = stringResource(R.string.action_center_test)
    val formNote = stringResource(R.string.action_center_test_note)
    val openSettings = onOpenSettings

    var url by rememberSaveable(action.type) { mutableStateOf("") }
    var linkLabel by rememberSaveable(action.type) { mutableStateOf("") }
    var command by rememberSaveable(action.type) { mutableStateOf("") }
    var keyCodeText by rememberSaveable(action.type) { mutableStateOf("82") }
    var isLongPress by rememberSaveable(action.type) { mutableStateOf(false) }
    var brightnessGamma by remember(context) {
        mutableStateOf(com.slideindex.app.util.BrightnessCurveStore.isGamma(context))
    }
    var brightnessPanelVisible by remember(context) {
        mutableStateOf(com.slideindex.app.util.BrightnessAdjustPanelStore.isPanelVisible(context))
    }
    var volumePanelVisible by remember(context) {
        mutableStateOf(com.slideindex.app.util.VolumeAdjustPanelStore.isPanelVisible(context))
    }
    var volumeSyncAlgorithm by remember(context) {
        mutableStateOf(com.slideindex.app.util.VolumeSyncAlgorithmStore.isEnabled(context))
    }
    var remindMinutes by rememberSaveable(action.type) { mutableIntStateOf(5) }
    var pageScroll by remember(context) { mutableStateOf(PageScrollPrefs.read(context)) }
    var voiceTodoPanelCenterPercent by remember(context) {
        mutableFloatStateOf(TodoStore.loadVoiceTodoPanelCenterPercent(context))
    }
    var screenDrawDefaultTool by remember(context) {
        mutableStateOf(com.slideindex.app.screendraw.ScreenDrawPrefs.readDefaultTool(context))
    }
    var screenDrawInitialOrientation by remember(context) {
        mutableStateOf(ScreenDrawPrefs.readInitialOrientation(context))
    }
    var screenDrawDefaultShape by remember(context) {
        mutableStateOf(ScreenDrawPrefs.readDefaultShape(context))
    }
    var floatNavInitialForm by remember(context) {
        mutableStateOf(FloatNavPrefs.readInitialForm(context))
    }
    var magnifierFullscreenScale by remember(context) {
        mutableFloatStateOf(MagnifierPrefs.readFullscreenScale(context))
    }
    var magnifierWindowScale by remember(context) {
        mutableFloatStateOf(MagnifierPrefs.readWindowScale(context))
    }
    var moveScreen by remember(context) {
        mutableStateOf(MoveScreenPrefs.read(context))
    }
    var pinCollageClosePins by remember(context) {
        mutableStateOf(
            com.slideindex.app.widget.component.collage.PinCollagePrefs.closePinsOnExecute(context),
        )
    }
    var pinCollageOpenPickerWhenEmpty by remember(context) {
        mutableStateOf(
            com.slideindex.app.widget.component.collage.PinCollagePrefs.openPickerWhenNoPins(context),
        )
    }
    // 输入法动作的配置：只在对应详情页查询，其它动作不白跑系统查询。
    val enabledInputMethods = remember(context, entry.type) {
        if (entry.type == GestureActionType.CYCLE_INPUT_METHOD ||
            entry.type == GestureActionType.SWITCH_INPUT_METHOD
        ) {
            InputMethodCatalog.enabled(context)
        } else {
            emptyList()
        }
    }
    var cycleTargetIme by remember(context) {
        mutableStateOf(InputMethodActionPrefs.readCycleTarget(context))
    }
    var switchTargetIme by remember(context) {
        mutableStateOf(InputMethodActionPrefs.readSwitchTarget(context))
    }
    var cycleExcludedImeIds by remember(context) {
        mutableStateOf(InputMethodActionPrefs.readCycleExcluded(context))
    }
    val taskWidth = taskSwitcherWidthDp ?: 226

    val keyCode = keyCodeText.toIntOrNull()
    val builtAction: GestureAction? = when (entry.testKind) {
        ActionTestKind.OPEN_LINK -> {
            val trimmed = url.trim()
            if (trimmed.isBlank()) null else GestureAction.OpenLink(trimmed, linkLabel.trim())
        }
        ActionTestKind.SHELL -> {
            if (command.isBlank()) null else GestureAction.ExecuteShellCommand(command)
        }
        ActionTestKind.KEY -> {
            keyCode?.takeIf { it > 0 }?.let { code ->
                GestureAction.SimulateKeyEvent(
                    keyCode = code,
                    keyName = KeyEventPresets.getDisplayName(context, code),
                    isLongPress = isLongPress,
                )
            }
        }
        ActionTestKind.REMIND -> when (remindMinutes) {
            1 -> GestureAction.Remind1m
            3 -> GestureAction.Remind3m
            5 -> GestureAction.Remind5m
            10 -> GestureAction.Remind10m
            15 -> GestureAction.Remind15m
            else -> GestureAction.Remind
        }
        ActionTestKind.DIRECT -> entry.sample
        ActionTestKind.DISABLED -> null
    }
    val runEnabled = onTest != null &&
        entry.testKind != ActionTestKind.DISABLED &&
        builtAction != null
    // 链接里带的是「当前表单里的参数」：填好再复制，外部调用就能直接执行；没填则只打开本页。
    // 微件组件按组件展开成多条 entry，payload 就是具体组件类型，不能跟着表单类动作一起留空。
    val deeplinkPayload = actionDeeplinkPayload(entry, builtAction)
    val deeplink = AppLinks.actionUriString(action.type.name, deeplinkPayload)
    // 只有这三类动作用户能在本页填参数，提示“先填参数”才有意义；
    // 启动器/轮盘/小组件要先去各自的配置页，别用同一句话误导。
    val hasInlinePayloadForm = entry.testKind == ActionTestKind.OPEN_LINK ||
        entry.testKind == ActionTestKind.SHELL ||
        entry.testKind == ActionTestKind.KEY
    val deeplinkHint = when {
        entry.testKind == ActionTestKind.DISABLED ->
            stringResource(R.string.action_center_deeplink_page_only)
        hasInlinePayloadForm && deeplinkPayload.isBlank() ->
            stringResource(R.string.action_center_deeplink_needs_payload)
        else -> null
    }
    val disabledReason = when {
        entry.testKind == ActionTestKind.DISABLED ->
            stringResource(entry.testDisabledReasonRes ?: R.string.action_center_test_unavailable)
        onTest == null -> stringResource(R.string.action_center_test_unavailable)
        else -> null
    }
    val settingsHint = when {
        entry.testKind == ActionTestKind.DISABLED ->
            stringResource(entry.testDisabledReasonRes ?: R.string.action_center_no_config)
        entry.needsParams -> stringResource(R.string.action_center_config_on_bind)
        else -> stringResource(R.string.action_center_no_config)
    }
    val showFormNote = entry.testKind == ActionTestKind.OPEN_LINK ||
        entry.testKind == ActionTestKind.SHELL ||
        entry.testKind == ActionTestKind.KEY ||
        entry.testKind == ActionTestKind.REMIND
    val circleToSearchAppItems = if (entry.type == GestureActionType.CIRCLE_TO_SEARCH) {
        circleToSearchAppSettingsCardItems(circleToSearch, onCircleToSearchChange)
    } else {
        emptyList()
    }
    val circleToSearchModuleItems = if (entry.type == GestureActionType.CIRCLE_TO_SEARCH) {
        circleToSearchModuleSettingsCardItems(circleToSearch, onCircleToSearchChange)
    } else {
        emptyList()
    }

    SettingsLazyScreenScaffold(
        title = label,
        // Quick Todo opens its own transparent Activity which owns the IME.
        modifier = if (entry.type == GestureActionType.QUICK_TODO) {
            Modifier.consumeWindowInsets(WindowInsets.ime)
        } else Modifier,
        onBack = onBack,
    ) {
        settingsLazySmallTitle(
            key = "action-detail-basic",
            title = infoTitle,
        )
        groupedCardItems(
            keyPrefix = "action-detail-basic",
            items = listOf(
                settingsCardScopeItem("info") {
                    Column(
                        modifier = Modifier.padding(16.dp),
                    ) {
                        if (!description.isNullOrBlank()) {
                            Text(
                                text = introTitle,
                                style = MiuixTheme.textStyles.title4,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurfaceContainer,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = description,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (specialHint != null) {
                            if (!description.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Text(
                                text = specialHint,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        if (permissionHint != null) {
                            if (specialHint != null || !description.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Text(
                                text = permissionHint,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deeplinkTitle,
                                    style = MiuixTheme.textStyles.title4,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = deeplink,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (deeplinkHint != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = deeplinkHint,
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(deeplink))
                                    Toast.makeText(
                                        context,
                                        R.string.action_center_deeplink_copied,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            ) {
                                MiuixSymbolIcon(
                                    icon = MiuixIcons.Symbol.Copy.at(430f),
                                    contentDescription = deeplinkTitle,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))

                        when (entry.testKind) {
                            ActionTestKind.OPEN_LINK -> {
                                MiuixLabeledTextField(
                                    value = url,
                                    onValueChange = { url = it },
                                    label = stringResource(R.string.gesture_open_link_url_field),
                                    singleLine = false,
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                MiuixLabeledTextField(
                                    value = linkLabel,
                                    onValueChange = { linkLabel = it },
                                    label = stringResource(R.string.gesture_open_link_label_field),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            ActionTestKind.SHELL -> {
                                MiuixLabeledTextField(
                                    value = command,
                                    onValueChange = { command = it },
                                    label = stringResource(R.string.action_center_command),
                                    singleLine = false,
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            ActionTestKind.KEY -> {
                                MiuixLabeledTextField(
                                    value = keyCodeText,
                                    onValueChange = { input ->
                                        keyCodeText = input.filter { it.isDigit() }
                                    },
                                    label = stringResource(R.string.key_event_code_label),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.key_event_presets_title),
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    KeyEventPresets.presets.forEach { preset ->
                                        RemindChip(
                                            label = preset.label(context),
                                            selected = keyCode == preset.keyCode,
                                            onClick = { keyCodeText = preset.keyCode.toString() },
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.key_event_long_press_title),
                                        style = MiuixTheme.textStyles.body1,
                                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = isLongPress,
                                        onCheckedChange = { isLongPress = it },
                                    )
                                }
                            }
                            ActionTestKind.REMIND -> {
                                Text(
                                    text = stringResource(R.string.action_center_remind_duration),
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(1, 3, 5, 10, 15).forEach { minutes ->
                                        RemindChip(
                                            label = stringResource(
                                                R.string.action_center_remind_minutes,
                                                minutes,
                                            ),
                                            selected = remindMinutes == minutes,
                                            onClick = { remindMinutes = minutes },
                                        )
                                    }
                                    RemindChip(
                                        label = stringResource(R.string.action_center_remind_custom),
                                        selected = remindMinutes == 0,
                                        onClick = { remindMinutes = 0 },
                                    )
                                }
                            }
                            else -> Unit
                        }

                        if (showFormNote) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = formNote,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (disabledReason != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = disabledReason,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (showFormNote || disabledReason != null) {
                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        Button(
                            onClick = { builtAction?.let { onTest?.invoke(it) } },
                            enabled = runEnabled,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = runLabel,
                                style = MiuixTheme.textStyles.button,
                            )
                        }
                    }
                },
            ),
        )

        if (entry.type == GestureActionType.CIRCLE_TO_SEARCH) {
            settingsLazySmallTitle(
                key = "action-detail-circle-to-search-app-settings",
                title = circleToSearchAppSettingsTitle,
            )
            groupedCardItems(
                keyPrefix = "action-detail-circle-to-search-app-settings",
                items = circleToSearchAppItems,
            )
            settingsLazySmallTitle(
                key = "action-detail-circle-to-search-module-settings",
                title = circleToSearchModuleSettingsTitle,
            )
            groupedCardItems(
                keyPrefix = "action-detail-circle-to-search-module-settings",
                items = circleToSearchModuleItems,
            )
        } else {
            settingsLazySmallTitle(
                key = "action-detail-settings",
                title = settingsTitle,
            )
        }
        groupedCardItems(
            keyPrefix = "action-detail-settings",
            items = buildList {
                when {
                    entry.type == GestureActionType.CIRCLE_TO_SEARCH -> Unit
                    entry.type == GestureActionType.VOICE_TODO -> {
                        add(
                            settingsCardScopeItem("voice-todo-panel-position") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.todo_voice_panel_position_title),
                                    summary = stringResource(R.string.todo_voice_panel_position_summary),
                                    value = voiceTodoPanelCenterPercent,
                                    valueRange = 0f..100f,
                                    steps = 19,
                                    enabled = true,
                                    label = stringResource(
                                        R.string.todo_voice_panel_position_value,
                                        voiceTodoPanelCenterPercent.roundToInt(),
                                    ),
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        val snapped = (value / 5f).roundToInt() * 5f
                                        if (snapped != voiceTodoPanelCenterPercent) {
                                            voiceTodoPanelCenterPercent = snapped
                                            TodoStore.saveVoiceTodoPanelCenterPercent(context, snapped)
                                        }
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.FREE_WINDOW_CURRENT_APP -> {
                        add(
                            settingsCardScopeItem("free-window-swap-existing") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.action_center_free_window_swap_title),
                                    subtitle = stringResource(R.string.gesture_action_free_window_swap),
                                    checked = freeWindowSwapExisting,
                                    enabled = onFreeWindowSwapExistingChange != null,
                                    onCheckedChange = { onFreeWindowSwapExistingChange?.invoke(it) },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.ADJUST_VOLUME -> {
                        add(
                            settingsCardScopeItem("volume-sync-algorithm") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.volume_sync_algorithm_title),
                                    subtitle = stringResource(R.string.volume_sync_algorithm_desc),
                                    checked = volumeSyncAlgorithm,
                                    enabled = true,
                                    onCheckedChange = {
                                        volumeSyncAlgorithm = it
                                        com.slideindex.app.util.VolumeSyncAlgorithmStore.setEnabled(
                                            context,
                                            it,
                                        )
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("volume-panel-visible") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.volume_panel_visible_title),
                                    subtitle = stringResource(R.string.volume_panel_visible_desc),
                                    checked = volumePanelVisible,
                                    enabled = true,
                                    onCheckedChange = {
                                        volumePanelVisible = it
                                        com.slideindex.app.util.VolumeAdjustPanelStore.setPanelVisible(
                                            context,
                                            it,
                                        )
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.ADJUST_BRIGHTNESS -> {
                        add(
                            settingsCardScopeItem("brightness-curve") {
                                SettingDropdownRow(
                                    title = stringResource(R.string.brightness_curve_title),
                                    items = listOf(
                                        stringResource(R.string.brightness_curve_linear),
                                        stringResource(R.string.brightness_curve_gamma),
                                    ),
                                    selectedIndex = if (brightnessGamma) 1 else 0,
                                    onSelectedIndexChange = { index ->
                                        brightnessGamma = index == 1
                                        com.slideindex.app.util.BrightnessCurveStore.setGamma(
                                            context,
                                            brightnessGamma,
                                        )
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("brightness-panel-visible") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.brightness_panel_visible_title),
                                    subtitle = stringResource(R.string.brightness_panel_visible_desc),
                                    checked = brightnessPanelVisible,
                                    enabled = true,
                                    onCheckedChange = {
                                        brightnessPanelVisible = it
                                        com.slideindex.app.util.BrightnessAdjustPanelStore.setPanelVisible(
                                            context,
                                            it,
                                        )
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.SCREENSHOT -> {
                        add(
                            settingsCardScopeItem("screenshot-trim-status-bar") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.screenshot_trim_status_bar_title),
                                    subtitle = stringResource(R.string.screenshot_trim_status_bar_desc),
                                    checked = screenshotTrimStatusBar,
                                    enabled = onScreenshotTrimStatusBarChange != null,
                                    onCheckedChange = { onScreenshotTrimStatusBarChange?.invoke(it) },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.REMIND -> {
                        add(
                            settingsCardScopeItem("remind-system-timer") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.remind_use_system_timer_title),
                                    subtitle = stringResource(R.string.remind_use_system_timer_desc),
                                    checked = remindUseSystemTimer,
                                    enabled = onRemindUseSystemTimerChange != null,
                                    onCheckedChange = { onRemindUseSystemTimerChange?.invoke(it) },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("remind-presets") {
                                var showEditor by remember { mutableStateOf(false) }
                                var draft by remember {
                                    mutableStateOf(remindPresetMinutes.joinToString(","))
                                }
                                SettingNavigationRow(
                                    icon = { contentDescription ->
                                        Icon(
                                            imageVector = gestureActionTypeOutlinedIcon(entry.type),
                                            contentDescription = contentDescription,
                                        )
                                    },
                                    title = stringResource(R.string.remind_presets_title),
                                    subtitle = remindPresetMinutes.joinToString(" / "),
                                    enabled = onRemindPresetMinutesChange != null,
                                    onClick = {
                                        draft = remindPresetMinutes.joinToString(",")
                                        showEditor = true
                                    },
                                )
                                // 弹窗保持组合、靠 show 驱动进出场：写成 `if (showEditor)` 会直接摘掉，
                                // 退场动画就没了（scripts/check-dialog-exit.py 会拦）。
                                MiuixAdaptiveDialog(
                                    show = showEditor,
                                    title = stringResource(R.string.remind_presets_title),
                                    summary = stringResource(R.string.remind_presets_desc),
                                    onDismissRequest = { showEditor = false },
                                    onDismissFinished = { draft = remindPresetMinutes.joinToString(",") },
                                    actions = listOf(
                                        MiuixDialogAction(
                                            text = stringResource(R.string.cancel),
                                            onClick = { showEditor = false },
                                        ),
                                        MiuixDialogAction(
                                            text = stringResource(R.string.shell_panel_save),
                                            primary = true,
                                            onClick = {
                                                val parsed = draft.split(',')
                                                    .mapNotNull { it.trim().toIntOrNull() }
                                                    .filter { it in 1..1440 }
                                                    .distinct()
                                                    .sorted()
                                                onRemindPresetMinutesChange?.invoke(parsed)
                                                showEditor = false
                                            },
                                        ),
                                    ),
                                ) {
                                    MiuixLabeledTextField(
                                        value = draft,
                                        onValueChange = { draft = it },
                                        label = stringResource(R.string.gesture_remind_picker_minutes_label),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                    )
                                }
                            },
                        )
                    }
                    entry.type == GestureActionType.LOCK_SCREEN -> {
                        add(
                            settingsCardScopeItem("screen-off-animation") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.screen_off_animation_title),
                                    subtitle = stringResource(R.string.screen_off_animation_desc),
                                    checked = screenOffAnimationEnabled,
                                    enabled = onScreenOffAnimationEnabledChange != null,
                                    onCheckedChange = { onScreenOffAnimationEnabledChange?.invoke(it) },
                                )
                            },
                        )
                        if (screenOffAnimationEnabled) {
                            add(
                                settingsCardScopeItem("screen-off-animation-style") {
                                    val styleIds = ScreenOffAnimationStyles.pickerOrder
                                    val styles = styleIds.map { style ->
                                        stringResource(screenOffStyleLabelRes(style))
                                    }
                                    SettingDropdownRow(
                                        title = stringResource(R.string.screen_off_style_title),
                                        items = styles,
                                        selectedIndex = styleIds
                                            .indexOf(screenOffAnimationStyle)
                                            .coerceAtLeast(0),
                                        enabled = onScreenOffAnimationStyleChange != null,
                                        onSelectedIndexChange = { index ->
                                            styleIds.getOrNull(index)?.let { style ->
                                                onScreenOffAnimationStyleChange?.invoke(style)
                                            }
                                        },
                                    )
                                },
                            )
                            add(
                                settingsCardScopeItem("screen-off-animation-duration") {
                                    SettingsSliderRow(
                                        title = stringResource(R.string.screen_off_duration_title),
                                        summary = stringResource(
                                            R.string.screen_off_duration_summary,
                                            screenOffAnimationDurationMs / 1000f,
                                        ),
                                        value = screenOffAnimationDurationMs.toFloat(),
                                        valueRange = 1000f..3000f,
                                        steps = 19,
                                        enabled = onScreenOffAnimationDurationChange != null,
                                        label = stringResource(
                                            R.string.screen_off_duration_summary,
                                            screenOffAnimationDurationMs / 1000f,
                                        ),
                                        onValueChange = {
                                            onScreenOffAnimationDurationChange?.invoke((it / 100f).toInt() * 100)
                                        },
                                    )
                                },
                            )
                            add(
                                settingsCardScopeItem("screen-off-animation-preview") {
                                    SettingNavigationRow(
                                        icon = { label ->
                                            Icon(
                                                imageVector = gestureActionTypeOutlinedIcon(entry.type),
                                                contentDescription = label,
                                            )
                                        },
                                        title = stringResource(R.string.screen_off_preview_title),
                                        subtitle = stringResource(R.string.screen_off_preview_desc),
                                        onClick = {
                                            com.slideindex.app.overlay.LockScreenTransitionOverlay.show(
                                                context = context,
                                                style = screenOffAnimationStyle,
                                                durationMs = screenOffAnimationDurationMs.toLong(),
                                            ) { }
                                        },
                                    )
                                },
                            )
                        }
                    }
                    entry.type == GestureActionType.VOLUME_PANEL -> {
                        add(
                            settingsCardScopeItem("expand-panel-centered") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.expand_panel_centered_title),
                                    subtitle = stringResource(R.string.expand_panel_centered_desc),
                                    checked = expandPanelCentered,
                                    enabled = onExpandPanelCenteredChange != null,
                                    onCheckedChange = { onExpandPanelCenteredChange?.invoke(it) },
                                )
                            },
                        )
                        if (!expandPanelCentered) {
                            add(
                                settingsCardScopeItem("expand-panel-bottom-margin") {
                                    SettingsSliderRow(
                                        title = stringResource(R.string.expand_panel_bottom_margin_title),
                                        summary = stringResource(
                                            R.string.expand_panel_bottom_margin_summary,
                                            expandPanelBottomMarginDp,
                                        ),
                                        value = expandPanelBottomMarginDp.toFloat(),
                                        valueRange = 0f..400f,
                                        steps = 39,
                                        enabled = onExpandPanelBottomMarginDpChange != null,
                                        label = "${expandPanelBottomMarginDp} dp",
                                        onValueChange = {
                                            val snapped = ((it / 10f).toInt() * 10).coerceIn(0, 400)
                                            onExpandPanelBottomMarginDpChange?.invoke(snapped)
                                        },
                                    )
                                },
                            )
                        }
                    }
                    entry.type == GestureActionType.PREVIOUS_APP -> {
                        add(
                            settingsCardScopeItem("previous-app-mode") {
                                val modes = listOf(
                                    PreviousAppMode.AUTO,
                                    PreviousAppMode.TASK,
                                    PreviousAppMode.RELAUNCH,
                                )
                                val options = listOf(
                                    stringResource(R.string.previous_app_mode_auto),
                                    stringResource(R.string.previous_app_mode_task),
                                    stringResource(R.string.previous_app_mode_relaunch),
                                )
                                val currentMode = previousAppMode ?: PreviousAppMode.AUTO
                                SettingDropdownRow(
                                    title = stringResource(R.string.previous_app_mode_title),
                                    subtitle = stringResource(R.string.previous_app_mode_desc),
                                    items = options,
                                    selectedIndex = modes.indexOf(currentMode).coerceAtLeast(0),
                                    enabled = onPreviousAppModeChange != null,
                                    onSelectedIndexChange = { index ->
                                        modes.getOrNull(index)?.let {
                                            onPreviousAppModeChange?.invoke(it)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("previous-app-small-window") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.previous_app_small_window_title),
                                    subtitle = stringResource(R.string.previous_app_small_window_desc),
                                    checked = previousAppSmallWindow,
                                    enabled = onPreviousAppSmallWindowChange != null,
                                    onCheckedChange = { checked ->
                                        onPreviousAppSmallWindowChange?.invoke(checked)
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.MUSIC_RECOGNITION -> {
                        add(
                            settingsCardScopeItem("music-recognition-engine") {
                                val engines = listOf(
                                    com.slideindex.app.settings.MusicRecognitionEngine.AUTO,
                                    com.slideindex.app.settings.MusicRecognitionEngine.SHAZAM_SINGLE,
                                    com.slideindex.app.settings.MusicRecognitionEngine.SHAZAM_AUTO,
                                    com.slideindex.app.settings.MusicRecognitionEngine.GOOGLE_SOUND_SEARCH,
                                )
                                val options = listOf(
                                    stringResource(R.string.music_recognition_engine_auto),
                                    stringResource(R.string.music_recognition_engine_shazam_single),
                                    stringResource(R.string.music_recognition_engine_shazam_auto),
                                    stringResource(R.string.music_recognition_engine_google),
                                )
                                SettingDropdownRow(
                                    title = stringResource(R.string.music_recognition_engine_title),
                                    subtitle = stringResource(R.string.music_recognition_engine_desc),
                                    items = options,
                                    selectedIndex = engines.indexOf(musicRecognitionEngine).coerceAtLeast(0),
                                    enabled = onMusicRecognitionEngineChange != null,
                                    onSelectedIndexChange = { index ->
                                        engines.getOrNull(index)?.let {
                                            onMusicRecognitionEngineChange?.invoke(it)
                                        }
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.TASK_SWITCHER -> {
                        add(
                            settingsCardScopeItem("task-switcher-width") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.task_switcher_panel_width),
                                    summary = stringResource(R.string.task_switcher_panel_width_desc),
                                    value = taskWidth.toFloat(),
                                    valueRange = 180f..340f,
                                    steps = 0,
                                    enabled = onTaskSwitcherWidthChange != null,
                                    label = stringResource(
                                        R.string.task_switcher_panel_width_value,
                                        taskWidth,
                                    ),
                                    commitOnFinish = true,
                                    onValueChange = { onTaskSwitcherWidthChange?.invoke(it.roundToInt()) },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-close-mode") {
                                val closeModes = listOf(
                                    TaskSwitcherCloseMode.DISMISS_RECENTS,
                                    TaskSwitcherCloseMode.FORCE_STOP,
                                    TaskSwitcherCloseMode.BOTH,
                                )
                                val options = listOf(
                                    stringResource(R.string.task_switcher_close_mode_dismiss_recents),
                                    stringResource(R.string.task_switcher_close_mode_force_stop),
                                    stringResource(R.string.task_switcher_close_mode_both),
                                )
                                val currentMode = taskSwitcherCloseMode ?: TaskSwitcherCloseMode.DISMISS_RECENTS
                                val selectedIndex = closeModes.indexOf(currentMode).coerceAtLeast(0)
                                SettingDropdownRow(
                                    title = stringResource(R.string.task_switcher_close_mode_title),
                                    subtitle = stringResource(R.string.task_switcher_close_mode_desc),
                                    items = options,
                                    selectedIndex = selectedIndex,
                                    enabled = onTaskSwitcherCloseModeChange != null,
                                    onSelectedIndexChange = { index ->
                                        closeModes.getOrNull(index)?.let {
                                            onTaskSwitcherCloseModeChange?.invoke(it)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-offset-x") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.task_switcher_offset_x_title),
                                    value = taskSwitcherOffsetXDp.toFloat(),
                                    valueRange = TaskSwitcherSettingsLimits.MIN_OFFSET_DP.toFloat()..
                                        TaskSwitcherSettingsLimits.MAX_OFFSET_DP.toFloat(),
                                    steps = TaskSwitcherSettingsLimits.MAX_OFFSET_DP -
                                        TaskSwitcherSettingsLimits.MIN_OFFSET_DP - 1,
                                    enabled = onTaskSwitcherOffsetXDpChange != null,
                                    label = taskSwitcherOffsetDpLabel(taskSwitcherOffsetXDp.toFloat()),
                                    formatLabel = ::taskSwitcherOffsetDpLabel,
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        onTaskSwitcherOffsetXDpChange?.invoke(
                                            TaskSwitcherSettingsLimits.coerceOffsetDp(value.roundToInt()),
                                        )
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-offset-y") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.task_switcher_offset_y_title),
                                    value = taskSwitcherOffsetYDp.toFloat(),
                                    valueRange = TaskSwitcherSettingsLimits.MIN_OFFSET_DP.toFloat()..
                                        TaskSwitcherSettingsLimits.MAX_OFFSET_DP.toFloat(),
                                    steps = TaskSwitcherSettingsLimits.MAX_OFFSET_DP -
                                        TaskSwitcherSettingsLimits.MIN_OFFSET_DP - 1,
                                    enabled = onTaskSwitcherOffsetYDpChange != null,
                                    label = taskSwitcherOffsetDpLabel(taskSwitcherOffsetYDp.toFloat()),
                                    formatLabel = ::taskSwitcherOffsetDpLabel,
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        onTaskSwitcherOffsetYDpChange?.invoke(
                                            TaskSwitcherSettingsLimits.coerceOffsetDp(value.roundToInt()),
                                        )
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-cursor") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.task_switcher_cursor_title),
                                    subtitle = stringResource(R.string.task_switcher_cursor_desc),
                                    checked = taskSwitcherCursorEnabled,
                                    enabled = onTaskSwitcherCursorEnabledChange != null,
                                    onCheckedChange = { onTaskSwitcherCursorEnabledChange?.invoke(it) },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-cursor-scale") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.task_switcher_cursor_scale_title),
                                    value = taskSwitcherCursorScale,
                                    valueRange = TaskSwitcherSettingsLimits.MIN_CURSOR_SCALE..
                                        TaskSwitcherSettingsLimits.MAX_CURSOR_SCALE,
                                    steps = 39,
                                    enabled = onTaskSwitcherCursorScaleChange != null &&
                                        taskSwitcherCursorEnabled,
                                    label = taskSwitcherCursorScaleLabel(taskSwitcherCursorScale),
                                    formatLabel = ::taskSwitcherCursorScaleLabel,
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        onTaskSwitcherCursorScaleChange?.invoke(
                                            TaskSwitcherSettingsLimits.coerceCursorScale(value),
                                        )
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-cursor-dismiss") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.task_switcher_cursor_dismiss_title),
                                    value = taskSwitcherCursorDismissSec,
                                    valueRange = TaskSwitcherSettingsLimits.MIN_CURSOR_TIMEOUT_SEC..
                                        TaskSwitcherSettingsLimits.MAX_CURSOR_TIMEOUT_SEC,
                                    steps = 14,
                                    enabled = onTaskSwitcherCursorDismissSecChange != null &&
                                        taskSwitcherCursorEnabled,
                                    label = taskSwitcherCursorTimeoutLabel(taskSwitcherCursorDismissSec),
                                    formatLabel = ::taskSwitcherCursorTimeoutLabel,
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        onTaskSwitcherCursorDismissSecChange?.invoke(
                                            TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(value),
                                        )
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("task-switcher-cursor-cancel") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.task_switcher_cursor_cancel_title),
                                    value = taskSwitcherCursorCancelSec,
                                    valueRange = TaskSwitcherSettingsLimits.MIN_CURSOR_TIMEOUT_SEC..
                                        TaskSwitcherSettingsLimits.MAX_CURSOR_TIMEOUT_SEC,
                                    steps = 14,
                                    enabled = onTaskSwitcherCursorCancelSecChange != null &&
                                        taskSwitcherCursorEnabled,
                                    label = taskSwitcherCursorTimeoutLabel(taskSwitcherCursorCancelSec),
                                    formatLabel = ::taskSwitcherCursorTimeoutLabel,
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        onTaskSwitcherCursorCancelSecChange?.invoke(
                                            TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(value),
                                        )
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.PAGE_SCROLL -> {
                        add(
                            settingsCardScopeItem("page-scroll-speed") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.page_scroll_speed_title),
                                    value = pageScroll.speedLevel.toFloat(),
                                    valueRange = PageScrollSettings.MIN_SPEED_LEVEL.toFloat()..
                                        PageScrollSettings.MAX_SPEED_LEVEL.toFloat(),
                                    steps = PageScrollSettings.MAX_SPEED_LEVEL -
                                        PageScrollSettings.MIN_SPEED_LEVEL - 1,
                                    enabled = true,
                                    label = stringResource(
                                        R.string.page_scroll_speed_value,
                                        pageScroll.speedLevel,
                                        PageScrollSettings.MAX_SPEED_LEVEL,
                                    ),
                                    commitOnFinish = true,
                                    onValueChange = { value ->
                                        val level = value.roundToInt().coerceIn(
                                            PageScrollSettings.MIN_SPEED_LEVEL,
                                            PageScrollSettings.MAX_SPEED_LEVEL,
                                        )
                                        if (level != pageScroll.speedLevel) {
                                            pageScroll = pageScroll.copy(speedLevel = level)
                                            PageScrollPrefs.saveSpeedLevel(context, level)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("page-scroll-alpha") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.page_scroll_bar_idle_alpha_title),
                                    summary = stringResource(R.string.page_scroll_bar_idle_alpha_summary),
                                    value = pageScroll.controlBarIdleAlpha,
                                    valueRange = PageScrollSettings.MIN_CONTROL_BAR_IDLE_ALPHA..
                                        PageScrollSettings.MAX_CONTROL_BAR_IDLE_ALPHA,
                                    enabled = true,
                                    label = idleAlphaPercentLabel(pageScroll.controlBarIdleAlpha),
                                    formatLabel = ::idleAlphaPercentLabel,
                                    keyPoints = SETTINGS_SLIDER_PERCENT_KEY_POINTS_01,
                                    commitOnFinish = true,
                                    onValueChange = { alpha ->
                                        val value = alpha.coerceIn(
                                            PageScrollSettings.MIN_CONTROL_BAR_IDLE_ALPHA,
                                            PageScrollSettings.MAX_CONTROL_BAR_IDLE_ALPHA,
                                        )
                                        if (value != pageScroll.controlBarIdleAlpha) {
                                            pageScroll = pageScroll.copy(controlBarIdleAlpha = value)
                                            PageScrollPrefs.saveControlBarIdleAlpha(context, value)
                                        }
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.MAGNIFIER -> {
                        add(
                            settingsCardScopeItem("magnifier-fullscreen-scale") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.magnifier_fullscreen_scale_title),
                                    summary = stringResource(R.string.magnifier_fullscreen_scale_summary),
                                    value = magnifierFullscreenScale,
                                    valueRange = MagnifierPrefs.MIN_SCALE..MagnifierPrefs.MAX_SCALE,
                                    steps = 14,
                                    enabled = true,
                                    label = String.format(LocalConfiguration.current.locales[0], "%.2f×", magnifierFullscreenScale),
                                    commitOnFinish = true,
                                    onValueChange = { raw ->
                                        val step = 0.25f
                                        val rounded = (round(raw / step) * step)
                                            .coerceIn(MagnifierPrefs.MIN_SCALE, MagnifierPrefs.MAX_SCALE)
                                        if (rounded != magnifierFullscreenScale) {
                                            magnifierFullscreenScale = rounded
                                            MagnifierPrefs.writeFullscreenScale(context, rounded)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("magnifier-window-scale") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.magnifier_window_scale_title),
                                    summary = stringResource(R.string.magnifier_window_scale_summary),
                                    value = magnifierWindowScale,
                                    valueRange = MagnifierPrefs.MIN_SCALE..MagnifierPrefs.MAX_SCALE,
                                    steps = 14,
                                    enabled = true,
                                    label = String.format(LocalConfiguration.current.locales[0], "%.2f×", magnifierWindowScale),
                                    commitOnFinish = true,
                                    onValueChange = { raw ->
                                        val step = 0.25f
                                        val rounded = (round(raw / step) * step)
                                            .coerceIn(MagnifierPrefs.MIN_SCALE, MagnifierPrefs.MAX_SCALE)
                                        if (rounded != magnifierWindowScale) {
                                            magnifierWindowScale = rounded
                                            MagnifierPrefs.writeWindowScale(context, rounded)
                                        }
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.MOVE_SCREEN -> {
                        add(
                            settingsCardScopeItem("move-screen-popup") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.move_screen_popup_enabled),
                                    subtitle = stringResource(R.string.move_screen_popup_enabled_summary),
                                    checked = moveScreen.popupEnabled,
                                    enabled = true,
                                    onCheckedChange = { checked ->
                                        val updated = moveScreen.copy(popupEnabled = checked)
                                        moveScreen = updated
                                        MoveScreenPrefs.save(context, updated)
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("move-screen-rate") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.move_screen_rate),
                                    value = moveScreen.rate,
                                    valueRange = MoveScreenPrefs.MIN_RATE..MoveScreenPrefs.MAX_RATE,
                                    steps = 0,
                                    enabled = true,
                                    label = String.format(
                                        LocalConfiguration.current.locales[0],
                                        "%.2f×",
                                        moveScreen.rate,
                                    ),
                                    commitOnFinish = false,
                                    onValueChange = { raw ->
                                        val next = (raw * 10f).roundToInt() / 10f
                                        if (next != moveScreen.rate) {
                                            val updated = moveScreen.copy(rate = next)
                                            moveScreen = updated
                                            MoveScreenPrefs.save(context, updated)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("move-screen-hover-delay") {
                                SettingsSliderRow(
                                    title = stringResource(R.string.move_screen_hover_delay),
                                    value = moveScreen.hoverDelayMs.toFloat(),
                                    valueRange = MoveScreenPrefs.MIN_HOVER_DELAY_MS.toFloat()..
                                        MoveScreenPrefs.MAX_HOVER_DELAY_MS.toFloat(),
                                    steps = 0,
                                    enabled = moveScreen.popupEnabled,
                                    label = "${moveScreen.hoverDelayMs} ms",
                                    formatLabel = { "${it.roundToInt()} ms" },
                                    commitOnFinish = false,
                                    onValueChange = { raw ->
                                        val next = raw.roundToInt().toLong().coerceIn(
                                            MoveScreenPrefs.MIN_HOVER_DELAY_MS,
                                            MoveScreenPrefs.MAX_HOVER_DELAY_MS,
                                        )
                                        if (next != moveScreen.hoverDelayMs) {
                                            val updated = moveScreen.copy(hoverDelayMs = next)
                                            moveScreen = updated
                                            MoveScreenPrefs.save(context, updated)
                                        }
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.APP_CAROUSEL_SWITCHER &&
                        appCarouselSwitcher != null &&
                        onAppCarouselSwitcherChange != null -> addAll(
                        appCarouselSwitcherSettingsCardItems(
                            keyPrefix = "action-center-app-carousel",
                            local = appCarouselSwitcher,
                            onUpdate = onAppCarouselSwitcherChange,
                        ),
                    )
                    entry.type == GestureActionType.FLOAT_NAV -> add(
                        settingsCardScopeItem("float-nav-initial-form") {
                            InitialFormSettingContent(
                                title = stringResource(R.string.action_initial_form_title),
                                summary = stringResource(R.string.float_nav_initial_form_summary),
                                items = listOf(
                                    FloatNavFormSetting.HORIZONTAL,
                                    FloatNavFormSetting.VERTICAL,
                                    FloatNavFormSetting.MEMORY,
                                ),
                                selected = floatNavInitialForm,
                                labelRes = { value ->
                                    when (value) {
                                        FloatNavFormSetting.HORIZONTAL -> R.string.action_form_horizontal
                                        FloatNavFormSetting.VERTICAL -> R.string.action_form_vertical
                                        FloatNavFormSetting.MEMORY -> R.string.action_form_memory
                                    }
                                },
                                onSelect = { value ->
                                    floatNavInitialForm = value
                                    FloatNavPrefs.writeInitialForm(context, value)
                                },
                            )
                        },
                    )
                    entry.type == GestureActionType.PIN_COLLAGE -> {
                        add(
                            settingsCardScopeItem("pin-collage-close-pins") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.pin_collage_close_pins_title),
                                    subtitle = stringResource(R.string.pin_collage_close_pins_summary),
                                    checked = pinCollageClosePins,
                                    enabled = true,
                                    onCheckedChange = { value ->
                                        pinCollageClosePins = value
                                        com.slideindex.app.widget.component.collage.PinCollagePrefs
                                            .setClosePinsOnExecute(context, value)
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("pin-collage-open-picker-when-empty") {
                                SettingSwitchRow(
                                    title = stringResource(R.string.pin_collage_open_picker_when_empty_title),
                                    subtitle = stringResource(R.string.pin_collage_open_picker_when_empty_summary),
                                    checked = pinCollageOpenPickerWhenEmpty,
                                    enabled = true,
                                    onCheckedChange = { value ->
                                        pinCollageOpenPickerWhenEmpty = value
                                        com.slideindex.app.widget.component.collage.PinCollagePrefs
                                            .setOpenPickerWhenNoPins(context, value)
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.SCREEN_DRAW -> {
                        add(
                            settingsCardScopeItem("screen-draw-default-tool") {
                                val toolValues = listOf(
                                    com.slideindex.app.screendraw.ScreenDrawTool.PEN.name,
                                    com.slideindex.app.screendraw.ScreenDrawTool.SHAPE.name,
                                    com.slideindex.app.screendraw.ScreenDrawTool.TEXT.name,
                                    com.slideindex.app.screendraw.ScreenDrawTool.MOSAIC.name,
                                    com.slideindex.app.screendraw.ScreenDrawTool.NUMBER.name,
                                    com.slideindex.app.screendraw.ScreenDrawTool.BOX_SELECT.name,
                                    com.slideindex.app.screendraw.ScreenDrawPrefs.MEMORY,
                                )
                                val toolLabels = listOf(
                                    stringResource(R.string.inspire_image_edit_mode_doodle),
                                    stringResource(R.string.inspire_image_edit_mode_shape),
                                    stringResource(R.string.inspire_image_edit_mode_text),
                                    stringResource(R.string.inspire_image_edit_mode_mosaic),
                                    stringResource(R.string.inspire_image_edit_mode_number),
                                    stringResource(R.string.inspire_image_edit_mode_crop),
                                    stringResource(R.string.screen_draw_tool_memory),
                                )
                                val toolDescs = listOf(
                                    stringResource(R.string.screen_draw_tool_desc_doodle),
                                    stringResource(R.string.screen_draw_tool_desc_shape),
                                    stringResource(R.string.screen_draw_tool_desc_text),
                                    stringResource(R.string.screen_draw_tool_desc_mosaic),
                                    stringResource(R.string.screen_draw_tool_desc_number),
                                    stringResource(R.string.screen_draw_tool_desc_crop),
                                    stringResource(R.string.screen_draw_tool_desc_memory),
                                )
                                val selectedIndex = toolValues.indexOf(screenDrawDefaultTool)
                                    .coerceIn(0, toolValues.lastIndex)
                                SettingDropdownRow(
                                    title = stringResource(R.string.screen_draw_default_tool_title),
                                    subtitle = toolDescs[selectedIndex],
                                    items = toolLabels,
                                    selectedIndex = selectedIndex,
                                    enabled = true,
                                    onSelectedIndexChange = { index ->
                                        toolValues.getOrNull(index)?.let { value ->
                                            screenDrawDefaultTool = value
                                            com.slideindex.app.screendraw.ScreenDrawPrefs
                                                .writeDefaultTool(context, value)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("screen-draw-default-shape") {
                                val shapeValues = listOf(
                                    ScreenDrawPrefs.MEMORY,
                                    ScreenDrawShape.RECTANGLE.name,
                                    ScreenDrawShape.OVAL.name,
                                    ScreenDrawShape.TRIANGLE.name,
                                    ScreenDrawShape.LINE.name,
                                    ScreenDrawShape.DASHED_LINE.name,
                                    ScreenDrawShape.ARROW.name,
                                )
                                val shapeLabels = listOf(
                                    stringResource(R.string.screen_draw_tool_memory),
                                    stringResource(R.string.screen_draw_shape_rectangle),
                                    stringResource(R.string.screen_draw_shape_oval),
                                    stringResource(R.string.screen_draw_shape_triangle),
                                    stringResource(R.string.screen_draw_shape_line),
                                    stringResource(R.string.screen_draw_shape_dashed_line),
                                    stringResource(R.string.screen_draw_shape_arrow),
                                )
                                val selectedShapeIndex = shapeValues
                                    .indexOf(screenDrawDefaultShape)
                                    .coerceIn(0, shapeValues.lastIndex)
                                SettingDropdownRow(
                                    title = stringResource(R.string.screen_draw_default_shape_title),
                                    subtitle = stringResource(
                                        R.string.screen_draw_default_shape_summary,
                                    ),
                                    items = shapeLabels,
                                    selectedIndex = selectedShapeIndex,
                                    enabled = true,
                                    onSelectedIndexChange = { index ->
                                        shapeValues.getOrNull(index)?.let { value ->
                                            screenDrawDefaultShape = value
                                            ScreenDrawPrefs.writeDefaultShape(context, value)
                                        }
                                    },
                                )
                            },
                        )
                        add(
                            settingsCardScopeItem("screen-draw-initial-form") {
                                InitialFormSettingContent(
                                    title = stringResource(R.string.action_initial_form_title),
                                    summary = stringResource(R.string.screen_draw_initial_form_summary),
                                    items = listOf(
                                        ScreenDrawPrefs.InitialOrientation.HORIZONTAL,
                                        ScreenDrawPrefs.InitialOrientation.VERTICAL,
                                        ScreenDrawPrefs.InitialOrientation.MEMORY,
                                    ),
                                    selected = screenDrawInitialOrientation,
                                    labelRes = { value ->
                                        when (value) {
                                            ScreenDrawPrefs.InitialOrientation.HORIZONTAL ->
                                                R.string.action_form_horizontal
                                            ScreenDrawPrefs.InitialOrientation.VERTICAL ->
                                                R.string.action_form_vertical
                                            ScreenDrawPrefs.InitialOrientation.MEMORY ->
                                                R.string.action_form_memory
                                        }
                                    },
                                    onSelect = { value ->
                                        screenDrawInitialOrientation = value
                                        ScreenDrawPrefs.writeInitialOrientation(context, value)
                                    },
                                )
                            },
                        )
                    }
                    entry.type == GestureActionType.CYCLE_INPUT_METHOD -> add(
                        settingsCardScopeItem("cycle-input-method-target") {
                            val targetIndex = enabledInputMethods.indexOfFirst { it.id == cycleTargetIme }
                            val selectedIndex = if (targetIndex >= 0) targetIndex + 1 else 0
                            val targetLabel = enabledInputMethods.getOrNull(targetIndex)?.label
                            SettingDropdownRow(
                                title = stringResource(R.string.cycle_input_method_target_title),
                                subtitle = if (targetLabel == null) {
                                    stringResource(R.string.cycle_input_method_target_summary_all)
                                } else {
                                    stringResource(
                                        R.string.cycle_input_method_target_summary,
                                        targetLabel,
                                    )
                                },
                                items = listOf(stringResource(R.string.input_method_target_all)) +
                                    enabledInputMethods.map { it.label },
                                selectedIndex = selectedIndex,
                                enabled = enabledInputMethods.isNotEmpty(),
                                onSelectedIndexChange = { index ->
                                    val newTarget = if (index <= 0) {
                                        ""
                                    } else {
                                        enabledInputMethods.getOrNull(index - 1)?.id.orEmpty()
                                    }
                                    if (newTarget != cycleTargetIme) {
                                        cycleTargetIme = newTarget
                                        InputMethodActionPrefs.writeCycleTarget(context, newTarget)
                                    }
                                },
                            )
                        },
                    )
                    entry.type == GestureActionType.SWITCH_INPUT_METHOD -> add(
                        settingsCardScopeItem("switch-input-method-target") {
                            val targetIndex = enabledInputMethods.indexOfFirst { it.id == switchTargetIme }
                            val selectedIndex = if (targetIndex >= 0) targetIndex + 1 else 0
                            val targetLabel = enabledInputMethods.getOrNull(targetIndex)?.label
                            SettingDropdownRow(
                                title = stringResource(R.string.switch_input_method_target_title),
                                subtitle = if (targetLabel == null) {
                                    stringResource(R.string.switch_input_method_target_summary_picker)
                                } else {
                                    stringResource(
                                        R.string.switch_input_method_target_summary,
                                        targetLabel,
                                    )
                                },
                                items = listOf(
                                    stringResource(R.string.switch_input_method_target_picker),
                                ) + enabledInputMethods.map { it.label },
                                selectedIndex = selectedIndex,
                                onSelectedIndexChange = { index ->
                                    val newTarget = if (index <= 0) {
                                        ""
                                    } else {
                                        enabledInputMethods.getOrNull(index - 1)?.id.orEmpty()
                                    }
                                    if (newTarget != switchTargetIme) {
                                        switchTargetIme = newTarget
                                        InputMethodActionPrefs.writeSwitchTarget(context, newTarget)
                                    }
                                },
                            )
                        },
                    )
                    openSettings != null -> add(
                        settingsCardScopeItem("settings") {
                            SettingNavigationRow(
                                icon = { contentDescription ->
                                    Icon(
                                        imageVector = gestureActionTypeOutlinedIcon(entry.type),
                                        contentDescription = contentDescription,
                                    )
                                },
                                title = openSettingsTitle,
                                subtitle = settingsDesc,
                                onClick = openSettings,
                            )
                        },
                    )
                    else -> add(
                        settingsCardScopeItem("settings") {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = settingsHint,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        },
                    )
                }
            },
        )

        // 「全部」轮换的排除列表：只影响轮换；明确指定目标输入法时不受影响。
        if (entry.type == GestureActionType.CYCLE_INPUT_METHOD && enabledInputMethods.size > 1) {
            settingsLazySmallTitle(
                key = "cycle-input-method-rotation-title",
                title = cycleRotationTitle,
            )
            settingsLazyTipCard(
                key = "cycle-input-method-rotation-tip",
                text = cycleRotationTip,
            )
            groupedCardItems(
                keyPrefix = "cycle-input-method-rotation",
                items = enabledInputMethods.map { ime ->
                    settingsCardScopeItem("cycle-input-method-rotation-${ime.id}") {
                        SettingCheckboxRow(
                            title = ime.label,
                            checked = ime.id !in cycleExcludedImeIds,
                            onCheckedChange = { checked ->
                                val updated = if (checked) {
                                    cycleExcludedImeIds - ime.id
                                } else {
                                    cycleExcludedImeIds + ime.id
                                }
                                cycleExcludedImeIds = updated
                                InputMethodActionPrefs.writeCycleExcluded(context, updated)
                            },
                        )
                    }
                },
            )
        }
    }

}

@Composable
private fun <T> InitialFormSettingContent(
    title: String,
    summary: String,
    items: List<T>,
    selected: T,
    labelRes: (T) -> Int,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.headline1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceContainer,
        )
        Text(
            text = summary,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        SegmentedControl(
            items = items,
            selected = selected,
            labelRes = labelRes,
            onSelect = onSelect,
            containerColor = MiuixTheme.colorScheme.surface,
            indicatorColor = MiuixTheme.colorScheme.surfaceContainer,
        )
    }
}

@Composable
private fun RemindChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (selected) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurfaceContainer
            },
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
        )
    }
}

private fun idleAlphaPercentLabel(alpha: Float): String =
    "${(alpha.coerceIn(0f, 1f) * 100f).roundToInt()}%"

private fun taskSwitcherOffsetDpLabel(value: Float): String {
    val dp = TaskSwitcherSettingsLimits.coerceOffsetDp(value.roundToInt())
    return if (dp > 0) "+$dp dp" else "$dp dp"
}

private fun taskSwitcherCursorScaleLabel(value: Float): String =
    String.format(
        Locale.US,
        "%.1fx",
        TaskSwitcherSettingsLimits.coerceCursorScale(value),
    )

private fun taskSwitcherCursorTimeoutLabel(value: Float): String =
    String.format(
        Locale.US,
        "%.1fs",
        TaskSwitcherSettingsLimits.coerceCursorTimeoutSec(value),
    )

@StringRes
private fun screenOffStyleLabelRes(style: Int): Int = when (style) {
    ScreenOffAnimationStyles.RADIAL -> R.string.screen_off_style_radial
    ScreenOffAnimationStyles.SCAN_DOWN -> R.string.screen_off_style_scan
    ScreenOffAnimationStyles.CURTAIN -> R.string.screen_off_style_curtain
    ScreenOffAnimationStyles.BLINDS -> R.string.screen_off_style_blinds
    ScreenOffAnimationStyles.CIRCLE_SHRINK -> R.string.screen_off_style_circle
    ScreenOffAnimationStyles.POWER_BUTTON_REVEAL -> R.string.screen_off_style_power
    ScreenOffAnimationStyles.MOSAIC -> R.string.screen_off_style_mosaic
    ScreenOffAnimationStyles.FIRE -> R.string.screen_off_style_fire
    ScreenOffAnimationStyles.GLASS -> R.string.screen_off_style_glass
    ScreenOffAnimationStyles.FIREWORKS -> R.string.screen_off_style_fireworks
    ScreenOffAnimationStyles.RANDOM -> R.string.screen_off_style_random
    else -> R.string.screen_off_style_radial
}

@get:StringRes
private val ActionSpecialMark.hintRes: Int
    get() = when (this) {
        ActionSpecialMark.POINTER -> R.string.action_center_special_pointer
        ActionSpecialMark.CORNER -> R.string.action_center_special_corner
        ActionSpecialMark.SINGLE_TAP -> R.string.action_center_special_single_tap
        ActionSpecialMark.SHAKE -> R.string.action_center_special_shake
    }
