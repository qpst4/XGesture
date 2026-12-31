package com.slideindex.app.ui.todo

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ai.AiProviderStatus
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.eta.data.repository.ProviderRepository
import com.slideindex.app.eta.data.repository.RuntimeConfigRepository
import com.slideindex.app.todo.TodoRecognitionMode
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.CardItem
import com.slideindex.app.ui.miuix.MiuixGroupedTabSettingsCard
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val TODO_RECOGNIZE_DEEP_LINK_OCR =
    "floatwidget://action?id=app.todo_recognize&mode=ocr"
const val TODO_RECOGNIZE_DEEP_LINK_AI =
    "floatwidget://action?id=app.todo_recognize&mode=ai"

@Composable
fun TodoRecognitionSettingsScreen(
    onBack: () -> Unit,
    onOpenAiService: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(TodoStore.loadRecognitionMode(context)) }
    var running by remember { mutableStateOf(false) }
    val providers by ProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    var aiScenesReady by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        aiScenesReady = AiServiceStore.loadScenes(context).any { it.enabled }
        onPauseOrDispose { }
    }
    val selectedProvider = providers.firstOrNull { it.id == selectedProviderId }
    val aiConnectionReady = AiProviderStatus.isReady(selectedProvider)
    val aiModelReady = selectedProvider?.models?.any {
        it.id == selectedModelId && it.isEnabled
    } == true

    val title = stringResource(R.string.todo_recognition_title)
    val basicSection = stringResource(R.string.todo_recognition_section_basic)
    val introTitle = stringResource(R.string.todo_recognition_intro)
    val introSub = stringResource(R.string.todo_recognition_intro_sub)
    val linkOcrTitle = stringResource(R.string.todo_recognition_link_ocr)
    val linkAiTitle = stringResource(R.string.todo_recognition_link_ai)
    val executeLabel = stringResource(R.string.todo_recognition_execute)
    val settingsSection = stringResource(R.string.todo_recognition_section_settings)
    val modeTitle = stringResource(R.string.todo_recognition_mode)
    val ocrLabel = stringResource(R.string.todo_recognition_mode_ocr)
    val aiLabel = stringResource(R.string.todo_recognition_mode_ai)
    val ocrSub = stringResource(R.string.todo_recognition_mode_ocr_sub)
    val aiSub = stringResource(R.string.todo_recognition_mode_ai_sub)
    val runningLabel = stringResource(R.string.todo_recognition_running)
    val successTemplate = stringResource(R.string.todo_recognition_success)
    val noneLabel = stringResource(R.string.todo_recognition_none)
    val failedTemplate = stringResource(R.string.todo_recognition_failed)
    val setupNeededLabel = stringResource(R.string.ai_recognition_setup_needed)
    val aiReady = aiConnectionReady && aiModelReady && aiScenesReady
    val aiIssueSubtitle = when {
        !aiConnectionReady -> stringResource(R.string.ai_recognition_no_connection)
        !aiModelReady -> stringResource(R.string.ai_recognition_no_model)
        else -> stringResource(R.string.ai_recognition_no_scenes)
    }

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "todo-recognition-basic", title = basicSection)
        item(key = "todo-recognition-basic-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column {
                        Text(
                            text = introTitle,
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.padding(top = 2.dp))
                        Text(
                            text = introSub,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                    DeepLinkRow(
                        title = linkOcrTitle,
                        link = TODO_RECOGNIZE_DEEP_LINK_OCR,
                        onCopy = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("todo_recognize", TODO_RECOGNIZE_DEEP_LINK_OCR))
                            Toast.makeText(context, R.string.ai_recognition_copied, Toast.LENGTH_SHORT).show()
                        },
                    )
                    DeepLinkRow(
                        title = linkAiTitle,
                        link = TODO_RECOGNIZE_DEEP_LINK_AI,
                        onCopy = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("todo_recognize", TODO_RECOGNIZE_DEEP_LINK_AI))
                            Toast.makeText(context, R.string.ai_recognition_copied, Toast.LENGTH_SHORT).show()
                        },
                    )
                    Button(
                        onClick = {
                            if (running) return@Button
                            running = true
                            scope.launch {
                                val result = TodoRecognitionRunner.run(context, mode)
                                running = false
                                result.fold(
                                    onSuccess = { count ->
                                        Toast.makeText(
                                            context,
                                            if (count > 0) successTemplate.format(count) else noneLabel,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    onFailure = { error ->
                                        Toast.makeText(
                                            context,
                                            failedTemplate.format(error.message ?: ""),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                )
                            }
                        },
                        enabled = !running && (mode != TodoRecognitionMode.AI || aiReady),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(if (running) runningLabel else executeLabel)
                    }
                }
            }
        }
        settingsLazySmallTitle(key = "todo-recognition-settings", title = settingsSection)
        item(key = "todo-recognition-settings-card") {
            val pagerState = rememberPagerState(
                initialPage = if (mode == TodoRecognitionMode.OCR) 0 else 1,
                pageCount = { 2 },
            )
            LaunchedEffect(pagerState.settledPage) {
                val targetMode = if (pagerState.settledPage == 0) TodoRecognitionMode.OCR else TodoRecognitionMode.AI
                if (targetMode != mode) {
                    mode = targetMode
                    TodoStore.saveRecognitionMode(context, mode)
                }
            }
            com.slideindex.app.ui.miuix.MiuixTabSettingsCard(
                tabs = listOf(ocrLabel, aiLabel),
                selectedTabIndex = pagerState.currentPage,
                onTabSelected = { index ->
                    scope.launch {
                        pagerState.springAnimateToPage(index)
                    }
                },
            ) {
                val flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = PagerNavigationSpringSpec,
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    userScrollEnabled = true,
                    verticalAlignment = Alignment.Top,
                    pageSpacing = 12.dp,
                    flingBehavior = flingBehavior,
                    key = { it },
                ) { page ->
                    top.yukonga.miuix.kmp.basic.BasicComponent(
                        title = modeTitle,
                        summary = if (page == 0) ocrSub else aiSub,
                        insideMargin = PaddingValues(vertical = 8.dp),
                    )
                }
            }
        }
        if (mode == TodoRecognitionMode.AI && !aiReady) {
            groupedCardItems(
                keyPrefix = "todo-recognition-ai-setup",
                outerTopPadding = 12.dp,
                items = listOf(
                    settingsCardScopeItem("setup") {
                        SettingNavigationRow(
                            icon = { label -> SymbolsIcon("Warning", contentDescription = label) },
                            title = setupNeededLabel,
                            subtitle = aiIssueSubtitle,
                            onClick = onOpenAiService,
                        )
                    },
                ),
            )
        }
    }
}

@Composable
private fun DeepLinkRow(
    title: String,
    link: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCopy)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.padding(top = 2.dp))
            Text(
                text = link,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.Copy.at(305f),
            contentDescription = title,
            tint = MiuixTheme.colorScheme.primary,
        )
    }
}
