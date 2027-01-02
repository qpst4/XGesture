package com.slideindex.app.ui.ai

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ui.SegmentedControl
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixAdaptiveDialog
import com.slideindex.app.ui.miuix.MiuixDialogAction
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text

@Composable
fun AiServiceOcrRulesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var rules by remember { mutableStateOf(AiServiceStore.loadOcrRules(context)) }
    var showResetConfirm by remember { mutableStateOf(false) }
    val title = stringResource(R.string.ai_service_ocr_rules_title)
    val takeout = stringResource(R.string.ai_ocr_tab_takeout)
    val express = stringResource(R.string.ai_ocr_tab_express)
    val brandsLabel = stringResource(R.string.ai_ocr_brands)
    val keywordsLabel = stringResource(R.string.ai_ocr_keywords)
    val regexesLabel = stringResource(R.string.ai_ocr_regexes)
    val listHint = stringResource(R.string.ai_ocr_list_hint)
    val regexesHint = stringResource(R.string.ai_ocr_regexes_hint)
    val resetLabel = stringResource(R.string.ai_ocr_reset)
    val saveLabel = stringResource(R.string.ai_ocr_save)
    val savedLabel = stringResource(R.string.ai_ocr_saved)
    val resetDone = stringResource(R.string.ai_ocr_reset_done)
    val resetConfirmTitle = stringResource(R.string.ai_ocr_reset_confirm)
    val resetConfirmDesc = stringResource(R.string.ai_ocr_reset_confirm_desc)
    val cancelLabel = stringResource(R.string.cancel)

    val current = if (tab == 0) rules.takeout else rules.express
    val updateCurrent: (com.slideindex.app.ai.AiOcrRuleSet) -> Unit = { updated ->
        rules = if (tab == 0) rules.copy(takeout = updated) else rules.copy(express = updated)
    }

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
    ) {
        item(key = "ai-ocr-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SegmentedControl(
                        items = listOf(0, 1),
                        selected = tab,
                        labels = listOf(takeout, express),
                        onSelect = { tab = it },
                    )
                    MiuixLabeledTextField(
                        value = current.brands,
                        onValueChange = { updateCurrent(current.copy(brands = it)) },
                        label = brandsLabel,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        supportingText = listHint,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixLabeledTextField(
                        value = current.keywords,
                        onValueChange = { updateCurrent(current.copy(keywords = it)) },
                        label = keywordsLabel,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        supportingText = listHint,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixLabeledTextField(
                        value = current.regexes,
                        onValueChange = { updateCurrent(current.copy(regexes = it)) },
                        label = regexesLabel,
                        singleLine = false,
                        minLines = 4,
                        maxLines = 8,
                        supportingText = regexesHint,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(),
                        ) { Text(resetLabel) }
                        Button(
                            onClick = {
                                AiServiceStore.saveOcrRules(context, rules)
                                Toast.makeText(context, savedLabel, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) { Text(saveLabel) }
                    }
                }
            }
        }
        item(key = "ai-ocr-bottom") { Spacer(Modifier.height(24.dp)) }
    }

    MiuixAdaptiveDialog(
        show = showResetConfirm,
        onDismissRequest = { showResetConfirm = false },
        title = resetConfirmTitle,
        summary = resetConfirmDesc,
        actions = listOf(
            MiuixDialogAction(cancelLabel, { showResetConfirm = false }),
            MiuixDialogAction(
                resetLabel,
                onClick = {
                    val defaults = AiServiceStore.defaultOcrRulesFor(context)
                    rules = if (tab == 0) {
                        rules.copy(takeout = defaults.takeout)
                    } else {
                        rules.copy(express = defaults.express)
                    }
                    showResetConfirm = false
                    Toast.makeText(context, resetDone, Toast.LENGTH_SHORT).show()
                },
                destructive = true,
            ),
        ),
        content = {},
    )
}
