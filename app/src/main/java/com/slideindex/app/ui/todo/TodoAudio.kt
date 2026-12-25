package com.slideindex.app.ui.todo

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

object TodoVoiceRecorder {
    // 与 AI 识别测试共用 WAV 录音器，保证离线语音转文字可以直接读取。
    fun newPath(context: Context): String {
        val dir = File(context.filesDir, "todo_audio").apply { mkdirs() }
        return File(dir, "${System.currentTimeMillis()}.wav").absolutePath
    }

    fun start(context: Context, path: String): Boolean =
        com.slideindex.app.ui.ai.AiVoiceRecorder.start(path)

    fun stop(): String? = com.slideindex.app.ui.ai.AiVoiceRecorder.stop()

    fun isRecording(): Boolean =
        com.slideindex.app.ui.ai.AiVoiceRecorder.isRecording()
}

@Composable
fun TodoAudioBar(
    path: String,
    onRemove: (() -> Unit)? = null,
    showLabel: Boolean = true,
) {
    val context = LocalContext.current
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(path) { mutableStateOf(false) }

    DisposableEffect(path) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    Row(
        modifier = Modifier
            .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(50))
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clickable {
                    val p = player ?: runCatching {
                        MediaPlayer.create(context, Uri.fromFile(File(path)))
                    }.getOrNull()?.also {
                        it.setOnCompletionListener {
                            playing = false
                            runCatching { it.seekTo(0) }
                        }
                        player = it
                    }
                    if (p != null) {
                        if (playing) {
                            runCatching { p.pause() }
                            playing = false
                        } else {
                            runCatching { p.start() }
                            playing = true
                        }
                    }
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = stringResource(
                    if (playing) R.string.todo_audio_pause else R.string.todo_audio_play,
                ),
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            if (showLabel) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.todo_audio_label),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
        if (onRemove != null) {
            Text(
                text = "×",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier
                    .clickable(onClick = onRemove)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}
