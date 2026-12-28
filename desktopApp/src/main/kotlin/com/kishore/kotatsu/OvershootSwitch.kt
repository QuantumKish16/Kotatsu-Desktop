package com.kishore.kotatsu

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** A Material-style switch whose thumb springs past its target and settles back. */
@Composable
fun OvershootSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme

    // Lower dampingRatio = more bounce; higher stiffness = faster.
    val thumbCenter by animateDpAsState(
        targetValue = if (checked) 36.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow)
    )
    val thumbSize by animateDpAsState(
        targetValue = when {
            pressed -> 28.dp
            checked -> 24.dp
            else -> 16.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium)
    )
    val trackColor by animateColorAsState(if (checked) colors.primary else colors.surfaceContainerHighest)
    val borderColor by animateColorAsState(
        when {
            focused -> colors.onSurface
            checked -> colors.primary
            else -> colors.outline
        }
    )
    val thumbColor by animateColorAsState(if (checked) colors.onPrimary else colors.outline)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else 0.38f)
            .size(width = 52.dp, height = 32.dp)
            .background(trackColor, CircleShape)
            .border(2.dp, borderColor, CircleShape),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset(x = thumbCenter - thumbSize / 2)
                .size(thumbSize)
                .background(thumbColor, CircleShape)
        )
    }
}
