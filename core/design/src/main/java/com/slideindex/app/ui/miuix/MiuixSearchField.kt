package com.slideindex.app.ui.miuix

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slideindex.app.design.R
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix 风格搜索输入框，与外部 [query] 双向同步。
 */
@Composable
fun MiuixSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hintResId: Int = R.string.search_hint,
    focusRequester: FocusRequester? = null,
) {
    val state = rememberTextFieldState(initialText = query)
    val hint = stringResource(hintResId)
    val latestQuery by rememberUpdatedState(query)
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)

    LaunchedEffect(query) {
        val current = state.text.toString()
        if (current != query) {
            state.edit {
                replace(0, length, query)
            }
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                // 必须用最新 query：否则外部写入后会把旧闭包里的空串判定为「用户输入」写回 VM。
                if (text != latestQuery) {
                    latestOnQueryChange(text)
                }
            }
    }

    val fieldModifier = modifier
        .fillMaxWidth()
        .then(
            if (focusRequester != null) {
                Modifier.focusRequester(focusRequester)
            } else {
                Modifier
            },
        )
    val leading: @Composable (() -> Unit) = {
        MiuixSymbolIcon(
            icon = MiuixIcons.Symbol.Search.at(330f),
            contentDescription = hint,
            modifier = Modifier.padding(horizontal = 12.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
    val trailing: @Composable (() -> Unit) = {
        if (state.text.isNotEmpty()) {
            IconButton(onClick = { state.clearText() }) {
                MiuixSymbolIcon(
                    icon = MiuixIcons.Symbol.Close1.at(330f),
                    contentDescription = stringResource(R.string.search_clear),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
    // 玻璃浮层里必须跟着换玻璃件（与 MiuixLabeledTextField 同口径）：
    // 否则输入框画的是一块不透明的页面底色，在 GlassDialog 里材质明显不搭
    // （搜索面板文件页「添加黑名单文件夹」弹窗最明显）。
    if (LocalMiuixGlassSurface.current && !LocalMiuixInCard.current) {
        GlassTextField(
            state = state,
            modifier = fieldModifier,
            label = hint,
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            leadingIcon = leading,
            trailingIcon = trailing,
        )
    } else {
        TextField(
            state = state,
            modifier = fieldModifier,
            label = hint,
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            leadingIcon = leading,
            trailingIcon = trailing,
        )
    }
}
