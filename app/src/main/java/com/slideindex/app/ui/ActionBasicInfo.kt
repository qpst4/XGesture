package com.slideindex.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.MiuixSymbolIcon
import com.slideindex.app.ui.miuix.at
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ActionInfoIntro(
    introTitle: String,
    description: String?,
    specialHint: String? = null,
    permissionHint: String? = null,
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
}

@Composable
internal fun ActionDeepLinkRow(
    deeplinkTitle: String,
    deeplink: String,
    deeplinkHint: String? = null,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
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
}

@Composable
internal fun ActionRunButton(runLabel: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = runLabel,
            style = MiuixTheme.textStyles.button,
        )
    }
}
