package com.slideindex.app.ui.todo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.icon.symbol.Mic
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.slideindex.app.todo.TodoStore
import kotlin.math.roundToInt
import com.slideindex.app.R
import com.slideindex.app.todo.TodoRecognitionMode
import com.slideindex.app.todo.TodoRecognitionRunner
import com.slideindex.app.ui.ai.AiVoiceRecorder
import com.slideindex.app.ui.ai.SherpaAsr
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.theme.OverlayAwareModuleTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「语音转待办」：录音动画 → 离线转文字 → AI 识别并保存待办。 */
class TodoVoiceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OverlayAwareModuleTheme {
                TodoVoiceScreen(onClose = { finish() })
            }
        }
    }
}

@Composable
private fun TodoVoiceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf(context.getString(R.string.todo_voice_action_starting)) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    val panelCenterPercent = remember {
        TodoStore.loadVoiceTodoPanelCenterPercent(context)
    }

    val stopAndProcess: (Boolean, Boolean) -> Unit = { useAi, pinned ->
        if (!processing) {
            val path = AiVoiceRecorder.stop()
            recording = false
            if (path == null) {
                Toast.makeText(context, context.getString(R.string.todo_voice_action_failed), Toast.LENGTH_SHORT).show()
                onClose()
            } else {
                processing = true
                message = context.getString(R.string.todo_voice_action_transcribing)
                scope.launch {
                    val transcript = withContext(Dispatchers.IO) {
                        SherpaAsr.transcribe(context, path)
                    }
                    transcript.fold(
                        onSuccess = { text ->
                            if (useAi) {
                                message = context.getString(R.string.todo_voice_action_recognizing)
                                val result = TodoRecognitionRunner.runWithInput(
                                    context,
                                    text,
                                    TodoRecognitionMode.AI,
                                    audioPath = path,
                                )
                                result.fold(
                                    onSuccess = { count ->
                                        Toast.makeText(
                                            context,
                                            if (count > 0) {
                                                context.getString(R.string.todo_recognition_success, count)
                                            } else {
                                                context.getString(R.string.todo_recognition_none)
                                            },
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    onFailure = { error ->
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.todo_recognition_failed, error.message.orEmpty()),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    },
                                )
                            } else {
                                // 不经过 AI：转写文本直接作为待办标题/备注。
                                val added = TodoRecognitionRunner.addDirectTodo(
                                    context = context,
                                    text = text,
                                    pinned = pinned,
                                    audioPath = path,
                                )
                                Toast.makeText(
                                    context,
                                    if (added) {
                                        context.getString(R.string.pick_result_todo_added)
                                    } else {
                                        context.getString(R.string.todo_recognition_failed, "")
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onFailure = { error ->
                            val missing = error.message?.contains("engine_missing") == true
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (missing) R.string.ai_recognition_voice_engine_missing
                                    else R.string.todo_voice_action_failed,
                                ),
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                    )
                    onClose()
                }
            }
        }
    }

    val startRecording: () -> Unit = {
        if (!recording && !processing) {
            val path = AiVoiceRecorder.newPath(context)
            if (AiVoiceRecorder.start(path)) {
                recording = true
                elapsedSeconds = 0
                message = context.getString(R.string.todo_voice_action_recording)
            } else {
                Toast.makeText(context, context.getString(R.string.todo_voice_action_failed), Toast.LENGTH_SHORT).show()
                onClose()
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording()
        else {
            Toast.makeText(context, context.getString(R.string.ai_recognition_voice_failed), Toast.LENGTH_SHORT).show()
            onClose()
        }
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(recording) {
        while (recording) {
            kotlinx.coroutines.delay(1000L)
            if (recording) elapsedSeconds++
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (AiVoiceRecorder.isRecording()) AiVoiceRecorder.stop()
        }
    }

    val pulse by rememberInfiniteTransition(label = "todoVoicePulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "todoVoicePulseValue",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.38f)),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val screenHeightPx = with(density) { maxHeight.toPx() }
        var cardHeightPx by remember { mutableIntStateOf(0) }
        val desiredCenterPx = screenHeightPx * panelCenterPercent / 100f
        val clampedCenterPx = if (cardHeightPx > 0) {
            desiredCenterPx.coerceIn(
                cardHeightPx / 2f,
                (screenHeightPx - cardHeightPx / 2f).coerceAtLeast(cardHeightPx / 2f),
            )
        } else {
            desiredCenterPx
        }
        val offsetYPx = (clampedCenterPx - screenHeightPx / 2f).roundToInt()
        CardSegment(
            isFirst = true,
            isLast = true,
            modifier = Modifier
                .onSizeChanged { cardHeightPx = it.height }
                .offset { IntOffset(0, offsetYPx) },
            insidePadding = PaddingValues(22.dp),
            outerHorizontalPadding = 28.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (recording) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .scale(pulse)
                            .background(Color(0x33E86B7A), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(Color(0xFFE86B7A), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixSymbolIcon(
                                MiuixIcons.Symbol.Mic.at(SymbolWeights.Medium),
                                contentDescription = stringResource(R.string.todo_voice_action_recording),
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Text(
                    text = message,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                )
                if (recording) {
                    Text(
                        text = String.format("%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { stopAndProcess(false, false) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Text(stringResource(R.string.pick_result_todo_add))
                        }
                        Button(
                            onClick = { stopAndProcess(false, true) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Text(stringResource(R.string.pick_result_todo_pin))
                        }
                        Button(
                            onClick = { stopAndProcess(true, false) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Text(stringResource(R.string.pick_result_todo_ai))
                        }
                    }
                }
            }
        }
    }
}
