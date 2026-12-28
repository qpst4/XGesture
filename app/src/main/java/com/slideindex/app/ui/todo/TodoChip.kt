package com.slideindex.app.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TodoChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    val fill by androidx.compose.animation.animateColorAsState(
        if (selected) colors.primary.copy(alpha = 0.14f) else colors.onSurface.copy(alpha = 0.065f),
        label = "todoChip",
    )
    Box(
        modifier = modifier.alpha(if (enabled) 1f else 0.45f).heightIn(min = 48.dp).selectable(
            enabled = enabled, selected = selected,
            interactionSource = interaction, indication = null, onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            // The click target stays at 48dp, but the ripple is drawn (and clipped) by
            // the visible pill itself so it cannot spill outside the chip silhouette.
            Modifier
                .clip(RoundedCornerShape(50))
                .background(fill, RoundedCornerShape(50))
                .indication(interaction, indication)
                .padding(horizontal = if (compact) 9.dp else 14.dp, vertical = if (compact) 4.dp else 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides if (selected) colors.primary else colors.onSurfaceSecondary) {
                val style = if (compact) MiuixTheme.textStyles.footnote2 else MiuixTheme.textStyles.body2
                androidx.compose.material3.ProvideTextStyle(style) { label() }
            }
        }
    }
}
