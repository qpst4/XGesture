package com.slideindex.app.ui.todo

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.slideindex.app.ai.AiModule
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.todo.TodoRecognitionMode
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.todo.TodoStore
import com.slideindex.app.ui.ActionDeepLinkRow
import com.slideindex.app.ui.ActionInfoIntro
import com.slideindex.app.ui.ActionRunButton
import com.slideindex.app.ui.AiServiceIcons
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixGroupedTabSettingsCard
import com.slideindex.app.ui.settings.components.settingsCardItem
import com.slideindex.app.ui.settings.components.SettingsCardScopeContent
import com.slideindex.app.ui.SymbolsIcon
import com.slideindex.app.ui.settings.components.SettingNavigationRow
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.slideindex.app.ui.ai.aiModuleBindingSubtitle
import com.slideindex.app.ui.ai.rememberAiModuleBindingState
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val TODO_RECOGNIZE_DEEP_LINK_OCR =
    "floatwidget://action?id=app.todo_recognize&mode=ocr"
const val TODO_RECOGNIZE_DEEP_LINK_AI =
    "floatwidget://action?id=app.todo_recognize&mode=ai"

@Composable
fun TodoRecognitionSettingsScreen(
    onBack: () -> Unit,
    onOpenAiRecognition: () -> Unit,
    onOpenOcrRules: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(TodoStore.loadRecognitionMode(context)) }
    var running by remember { mutableStateOf(false) }
    val recognitionBinding = rememberAiModuleBindingState(AiModule.RECOGNITION)
    var aiScenesReady by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        aiScenesReady = AiServiceStore.loadScenes(context).any { it.enabled }
        onPauseOrDispose { }
    }
    val title = stringResource(R.string.todo_recognition_title)
    val basicSection = stringResource(R.string.todo_recognition_section_basic)
    val introTitle = stringResource(R.string.todo_recognition_intro)
    val introSub = stringResource(R.string.todo_recognition_intro_sub)
    val linkOcrTitle = stringResource(R.string.todo_recognition_link_ocr)
    val linkAiTitle = stringResource(R.string.todo_recognition_link_ai)
    val executeLabel = stringResource(R.string.todo_recognition_execute)
    val settingsSection = stringResource(R.string.todo_recognition_section_settings)
    val ocrLabel = stringResource(R.string.todo_recognition_mode_ocr)
    val aiLabel = stringResource(R.string.todo_recognition_mode_ai)
    val ocrSub = stringResource(R.string.todo_recognition_mode_ocr_sub)
    val aiSub = stringResource(R.string.todo_recognition_mode_ai_sub)
    val runningLabel = stringResource(R.string.todo_recognition_running)
    val successTemplate = stringResource(R.string.todo_recognition_success)
    val noneLabel = stringResource(R.string.todo_recognition_none)
    val failedTemplate = stringResource(R.string.todo_recognition_failed)
    val aiReady = recognitionBinding.isReady && aiScenesReady
    val recognitionSubtitle = if (recognitionBinding.isReady && !aiScenesReady) {
        stringResource(R.string.ai_recognition_no_scenes)
    } else {
        aiModuleBindingSubtitle(recognitionBinding)
    }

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

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
    ) {
        settingsLazySmallTitle(key = "todo-recognition-basic", title = basicSection)
        item(key = "todo-recognition-basic-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = PaddingValues(16.dp),
                outerBottomPadding = 12.dp,
            ) {
                Column {
                    ActionInfoIntro(introTitle, introSub)
                    ActionDeepLinkRow(linkOcrTitle, TODO_RECOGNIZE_DEEP_LINK_OCR)
                    ActionDeepLinkRow(linkAiTitle, TODO_RECOGNIZE_DEEP_LINK_AI)
                    ActionRunButton(
                        runLabel = if (running) runningLabel else executeLabel,
                        enabled = !running && (mode != TodoRecognitionMode.AI || aiReady),
                        onClick = {
                            if (running) return@ActionRunButton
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
                    )
                }
            }
        }
        settingsLazySmallTitle(key = "todo-recognition-settings", title = settingsSection)
        MiuixGroupedTabSettingsCard(
            keyPrefix = "todo-recognition-settings-card",
            tabs = listOf(ocrLabel, aiLabel),
            selectedTabIndex = pagerState.targetPage,
            onTabSelected = { index ->
                scope.launch { pagerState.springAnimateToPage(index) }
            },
            items = listOf(
                settingsCardItem("recognition-options") {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth().animateContentSize(),
                        verticalAlignment = Alignment.Top,
                        pageSpacing = 12.dp,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            snapAnimationSpec = PagerNavigationSpringSpec,
                        ),
                    ) { page ->
                        Column {
                            Text(
                                text = if (page == 0) ocrSub else aiSub,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                            SettingsCardScopeContent {
                                if (page == 0) {
                                    SettingNavigationRow(
                                        icon = { label -> SymbolsIcon("Rule", contentDescription = label) },
                                        title = stringResource(R.string.ai_service_ocr_rules_title),
                                        subtitle = stringResource(R.string.ai_service_ocr_rules_subtitle),
                                        onClick = onOpenOcrRules,
                                    )
                                } else {
                                    SettingNavigationRow(
                                        icon = { label ->
                                            Icon(
                                                imageVector = AiServiceIcons.ListAi,
                                                contentDescription = label,
                                            )
                                        },
                                        title = stringResource(R.string.todo_recognition_mode_ai),
                                        subtitle = recognitionSubtitle,
                                        onClick = onOpenAiRecognition,
                                    )
                                }
                            }
                        }
                    }
                },
            ),
        )
    }
}
