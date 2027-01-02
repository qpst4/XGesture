package com.slideindex.app.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import com.slideindex.app.translate.TranslateResult
import com.slideindex.app.translate.translateTargetAutonym
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import top.yukonga.miuix.kmp.basic.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.CardSegment
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CloudTranslationTestCard(
    targetLang: String,
    input: String,
    onInputChange: (String) -> Unit,
    bindingReady: Boolean,
    testing: Boolean,
    result: TranslateResult?,
    onTest: () -> Unit,
    onClear: () -> Unit,
) {
    CardSegment(
        isFirst = true,
        isLast = true,
        outerBottomPadding = 12.dp,
        insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.float_ball_translate_target_lang) + " · " +
                    translateTargetAutonym(targetLang),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            MiuixLabeledTextField(
                value = input,
                onValueChange = onInputChange,
                label = stringResource(R.string.cloud_translate_test_input),
                singleLine = false,
                minLines = 2,
                maxLines = 6,
            )
            Button(
                onClick = onTest,
                enabled = bindingReady && !testing && input.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (testing) R.string.screen_translate_started else R.string.cloud_translate_test_start))
            }
            when (result) {
                is TranslateResult.Success -> CloudModelTestResult(result.translatedText, onClear)
                is TranslateResult.Failure -> Text(
                    text = stringResource(R.string.cloud_translate_test_failure, result.message),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.error,
                )
                null -> Unit
            }
        }
    }
}

@Composable
internal fun CloudModelTestResult(text: String, onClear: () -> Unit) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    SelectionContainer {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
    ) {
        TextButton(
            text = stringResource(R.string.ai_recognition_copy_result),
            onClick = {
                clipboard?.setPrimaryClip(ClipData.newPlainText("cloud_model_test", text))
                Toast.makeText(
                    context,
                    R.string.ai_recognition_copied,
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
        TextButton(
            text = stringResource(R.string.ocr_cloud_clear_test),
            onClick = onClear,
        )
    }
}
