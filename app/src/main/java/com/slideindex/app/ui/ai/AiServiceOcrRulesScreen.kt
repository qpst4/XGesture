package com.slideindex.app.ui.ai

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.slideindex.app.ai.AiOcrRules
import com.slideindex.app.ai.AiServiceStore
import com.slideindex.app.ui.miuix.CardSegment
import com.slideindex.app.ui.miuix.MiuixLabeledTextField
import com.slideindex.app.ui.settings.components.SettingsScreenScaffold
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AiServiceOcrRulesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var rules by remember { mutableStateOf(AiServiceStore.loadOcrRules(context)) }
    val title = stringResource(R.string.ai_service_ocr_rules_title)
    val section = stringResource(R.string.ai_ocr_section)
    val takeout = stringResource(R.string.ai_ocr_tab_takeout)
    val express = stringResource(R.string.ai_ocr_tab_express)
    val brandsLabel = stringResource(R.string.ai_ocr_brands)
    val keywordsLabel = stringResource(R.string.ai_ocr_keywords)
    val regexesLabel = stringResource(R.string.ai_ocr_regexes)
    val resetLabel = stringResource(R.string.ai_ocr_reset)
    val saveLabel = stringResource(R.string.ai_ocr_save)
    val savedLabel = stringResource(R.string.ai_ocr_saved)
    val resetDone = stringResource(R.string.ai_ocr_reset_done)

    val current = if (tab == 0) rules.takeout else rules.express
    val updateCurrent: (com.slideindex.app.ai.AiOcrRuleSet) -> Unit = { updated ->
        rules = if (tab == 0) rules.copy(takeout = updated) else rules.copy(express = updated)
    }

    SettingsScreenScaffold(
        title = title,
        onBack = onBack,
    ) {
        item(key = "ai-ocr-section") {
            Text(
                text = section,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            )
        }
        item(key = "ai-ocr-card") {
            CardSegment(
                isFirst = true,
                isLast = true,
                insidePadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { tab = 0 },
                            modifier = Modifier.weight(1f),
                            colors = if (tab == 0) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                        ) { Text(takeout) }
                        Button(
                            onClick = { tab = 1 },
                            modifier = Modifier.weight(1f),
                            colors = if (tab == 1) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                        ) { Text(express) }
                    }
                    MiuixLabeledTextField(
                        value = current.brands,
                        onValueChange = { updateCurrent(current.copy(brands = it)) },
                        label = brandsLabel,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixLabeledTextField(
                        value = current.keywords,
                        onValueChange = { updateCurrent(current.copy(keywords = it)) },
                        label = keywordsLabel,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MiuixLabeledTextField(
                        value = current.regexes,
                        onValueChange = { updateCurrent(current.copy(regexes = it)) },
                        label = regexesLabel,
                        singleLine = false,
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = {
                                val defaults = AiServiceStore.defaultOcrRulesFor(context)
                                rules = if (tab == 0) {
                                    rules.copy(takeout = defaults.takeout)
                                } else {
                                    rules.copy(express = defaults.express)
                                }
                                Toast.makeText(context, resetDone, Toast.LENGTH_SHORT).show()
                            },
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
}
