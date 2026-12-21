package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.external.AppLinks
import com.slideindex.app.gesture.GestureAction
import com.slideindex.app.gesture.GestureActionType
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 单个微件组件详情页（参考一墨「微件组件 → 详情」交互）：
 * - 上半区：真实可交互的内置微件组件展示；
 * - 底部抽屉（折叠态）：上滑/点击查看更多设置 + 深度链接一键复制；
 * - 底部抽屉（展开态）：嵌入该组件专属设置项，修改后实时同步上方预览；
 * - 底部操作栏：「预览效果（弹出真实悬浮窗）」+「完成」。
 */
@Composable
fun BuiltinComponentDetailScreen(
    componentType: String,
    onBack: () -> Unit,
    onPreviewFloat: (GestureAction) -> Unit,
    onOpenAppLauncherFavorites: () -> Unit,
    /** 热点资讯：抽屉底部「数据源管理」跳数据源页（加源/删源/排序都在那边）。 */
    onOpenHotNewsSources: () -> Unit = {},
    /** 热点资讯：打开完整资讯页。 */
    onOpenHotNews: () -> Unit = {},
    /** 剪贴板：打开浮动剪贴板设置页。 */
    onOpenClipboardFloatSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val spec = remember(componentType) {
        BuiltinComponentCatalog.find(componentType) ?: BuiltinComponentCatalog.ALL.first()
    }
    val title = stringResource(spec.titleRes)
    val deeplink = remember(spec.type) {
        AppLinks.actionUriString(GestureActionType.FLOAT_COMPONENT.name, spec.type)
    }
    val deeplinkTitle = stringResource(R.string.action_center_deeplink)
    val expandHint = stringResource(R.string.builtin_component_expand_settings)
    val collapseHint = stringResource(R.string.builtin_component_collapse_settings)
    val previewLabel = stringResource(R.string.builtin_component_preview_effect)
    val doneLabel = stringResource(R.string.builtin_component_done)
    val copiedToast = stringResource(R.string.action_center_deeplink_copied)

    var settingsExpanded by remember(spec.type) { mutableStateOf(false) }
    var settingsVersion by remember(spec.type) { mutableIntStateOf(0) }

    fun copyDeeplink() {
        clipboard.setText(AnnotatedString(deeplink))
        Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
    }

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
        scrollContent = false,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazySettingsItem(key = "builtin-component-detail-root", fillParentMaxSize = true) {
            Column(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val totalHeight = maxHeight
                    val outerMaxWidth = maxWidth
                    val collapsedDrawerHeight = 128.dp
                    val expandedDrawerHeight = (totalHeight - 8.dp).coerceAtLeast(collapsedDrawerHeight)
                    val drawerHeight by animateDpAsState(
                        targetValue = if (settingsExpanded) expandedDrawerHeight else collapsedDrawerHeight,
                        animationSpec = spring(stiffness = 420f, dampingRatio = 0.86f),
                        label = "builtinComponentDrawerHeight",
                    )

                    // 上半区：真实可交互微件展示。
                    // 矮窗口（横屏 / 分屏 / 自由小窗）里 totalHeight 可能小于抽屉高度：预览区只能拿
                    // 「抽屉以上剩下的高度」，不能硬兜 180dp，否则下面卡片高度的上下界会反过来
                    // （coerceIn 空区间直接抛 IllegalArgumentException，见 2026-12-11 崩溃报告）。
                    val previewAreaHeight = (totalHeight - collapsedDrawerHeight).coerceAtLeast(0.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewAreaHeight)
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // 卡形必须等于预览内容比例（设计宽 384 × 悬浮窗高 420）：内容按设计画布布局再
                        // 整体缩放，否则固定 dp 的表头/行高不会缩，会被裁成半行（2026-12 预览扁掉的 bug）。
                        val aspect = BuiltinComponentCatalog.previewAspect(spec.type)
                        val availableWidth: Dp = (outerMaxWidth - 40.dp).coerceIn(0.dp, 360.dp)
                        val availableHeight: Dp = (previewAreaHeight - 16.dp).coerceAtLeast(0.dp)
                        val cardWidth: Dp = minOf(availableWidth, availableHeight * aspect)
                        val cardHeight: Dp = cardWidth / aspect
                        Box(
                            modifier = Modifier
                                .width(cardWidth)
                                .height(cardHeight)
                                .shadow(8.dp, RoundedCornerShape(24.dp))
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(24.dp),
                                ),
                        ) {
                            key(spec.type, settingsVersion) {
                                BuiltinComponentDesignCanvas(
                                    componentType = spec.type,
                                    modifier = Modifier.fillMaxSize(),
                                    isPreview = false,
                                    onDismissHost = {},
                                    onOpenFloat = {
                                        onPreviewFloat(GestureAction.FloatComponent(spec.type))
                                    },
                                )
                            }
                        }
                    }

                    // 底部可上拉设置抽屉
                    var dragDelta by remember { mutableFloatStateOf(0f) }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(drawerHeight),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        shadowElevation = 10.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // 顶部拖拽把手与提示行
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(settingsExpanded) {
                                        detectVerticalDragGestures(
                                            onDragStart = { dragDelta = 0f },
                                            onVerticalDrag = { _, dy -> dragDelta += dy },
                                            onDragEnd = {
                                                if (!settingsExpanded && dragDelta < -48f) {
                                                    settingsExpanded = true
                                                } else if (settingsExpanded && dragDelta > 48f) {
                                                    settingsExpanded = false
                                                }
                                                dragDelta = 0f
                                            },
                                        )
                                    }
                                    .clickable { settingsExpanded = !settingsExpanded }
                                    .padding(top = 10.dp, bottom = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (settingsExpanded) collapseHint else expandHint,
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }

                            if (!settingsExpanded) {
                                // 折叠态：仅展示深度链接行
                                DeeplinkRowCard(
                                    title = deeplinkTitle,
                                    deeplink = deeplink,
                                    onCopy = ::copyDeeplink,
                                )
                            } else {
                                // 展开态：深度链接 + 该组件专属设置列表
                                Column(modifier = Modifier.fillMaxSize()) {
                                    DeeplinkRowCard(
                                        title = deeplinkTitle,
                                        deeplink = deeplink,
                                        onCopy = ::copyDeeplink,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    BuiltinComponentDrawerSettingsBody(
                                        componentType = spec.type,
                                        onOpenAppLauncherFavorites = onOpenAppLauncherFavorites,
                                        onOpenHotNewsSources = onOpenHotNewsSources,
                                        onOpenHotNews = onOpenHotNews,
                                        onOpenClipboardFloatSettings = onOpenClipboardFloatSettings,
                                        onSettingChanged = { settingsVersion++ },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                // 底部固定操作栏
                Surface(
                    color = MiuixTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            text = previewLabel,
                            onClick = { onPreviewFloat(GestureAction.FloatComponent(spec.type)) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColors(),
                        )
                        TextButton(
                            text = doneLabel,
                            onClick = onBack,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeeplinkRowCard(
    title: String,
    deeplink: String,
    onCopy: () -> Unit,
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        outerHorizontalPadding = 12.dp,
        outerBottomPadding = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onCopy)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = deeplink,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = title,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun BuiltinComponentDrawerSettingsBody(
    componentType: String,
    onOpenAppLauncherFavorites: () -> Unit,
    onOpenHotNewsSources: () -> Unit,
    onOpenHotNews: () -> Unit,
    onOpenClipboardFloatSettings: () -> Unit,
    onSettingChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp)
    when (componentType) {
        BuiltinComponentCatalog.TYPE_APP_LAUNCHER -> AppLauncherSettingsBody(
            onOpenFavoriteApps = onOpenAppLauncherFavorites,
            modifier = modifier,
            contentPadding = contentPadding,
            onSettingChanged = onSettingChanged,
        )
        BuiltinComponentCatalog.TYPE_HOT_NEWS -> HotNewsSettingsBody(
            modifier = modifier,
            contentPadding = contentPadding,
            // 详情页只留组件级设置；源列表/自定义源/聚合都在数据源页，底部一行带过去。
            showSources = false,
            showAggregate = false,
            onOpenDataSources = onOpenHotNewsSources,
            onOpenHotNews = onOpenHotNews,
            onSettingChanged = onSettingChanged,
        )
        BuiltinComponentCatalog.TYPE_NOTIFICATION_CENTER -> NotificationCenterSettingsBody(
            modifier = modifier,
            contentPadding = contentPadding,
            onSettingChanged = onSettingChanged,
        )
        BuiltinComponentCatalog.TYPE_RUNNING_STATUS -> RunningStatusSettingsBody(
            modifier = modifier,
            contentPadding = contentPadding,
            onSettingChanged = onSettingChanged,
        )
        BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME ->
            com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumeSettingsBody(
                modifier = modifier,
                contentPadding = contentPadding,
                onSettingChanged = onSettingChanged,
            )
        BuiltinComponentCatalog.TYPE_CARRIER_USAGE ->
            com.slideindex.app.widget.component.carrier.CarrierUsageSettingsBody(
                modifier = modifier,
                contentPadding = contentPadding,
                onSettingChanged = onSettingChanged,
            )
        BuiltinComponentCatalog.TYPE_CLIPBOARD -> {
            LazyColumn(
                modifier = modifier,
                contentPadding = contentPadding,
            ) {
                groupedCardItems(
                    keyPrefix = "builtin-component-clipboard",
                    items = listOf(
                        settingsCardScopeItem("open-settings") {
                            BuiltinComponentClipboardOpenRow(onOpenClipboardFloatSettings)
                        },
                    ),
                )
            }
        }
        else -> {
            val noSettingsHint = stringResource(R.string.builtin_component_no_settings)
            LazyColumn(
                modifier = modifier,
                contentPadding = contentPadding,
            ) {
                settingsLazyTipCard(
                    key = "builtin-component-no-settings",
                    text = noSettingsHint,
                )
            }
        }
    }
}
