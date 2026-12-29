package com.kishore.kotatsu

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Current settings, so shared components can check which animations are on. */
val LocalAnimations = compositionLocalOf { AppSettings() }

private class AnimationOption(
    val label: String,
    val isOn: (AppSettings) -> Boolean,
    val set: (AppSettings, Boolean) -> AppSettings
)

private val animationOptions = listOf(
    AnimationOption("Screen and tab fades", { it.animScreens }, { s, on -> s.copy(animScreens = on) }),
    AnimationOption("Cover flight to details", { it.animCoverFlight }, { s, on -> s.copy(animCoverFlight = on) }),
    AnimationOption("Fade and rise between tabs", { it.animScreenRise }, { s, on -> s.copy(animScreenRise = on) }),
    AnimationOption("Bouncy toggles", { it.animBouncyToggles }, { s, on -> s.copy(animBouncyToggles = on) }),
    AnimationOption("Cover zoom on hover", { it.animCoverZoom }, { s, on -> s.copy(animCoverZoom = on) }),
    AnimationOption("Cover fade-in", { it.animCoverFade }, { s, on -> s.copy(animCoverFade = on) }),
    AnimationOption("Gliding list items", { it.animListGlide }, { s, on -> s.copy(animListGlide = on) }),
    AnimationOption("Expanding synopsis", { it.animTextExpand }, { s, on -> s.copy(animTextExpand = on) }),
    AnimationOption("Falling snow", { it.christmasSnowEnabled }, { s, on -> s.copy(christmasSnowEnabled = on) }),
)

@Composable
fun AnimationsDialog(
    settings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val anyOn = animationOptions.any { it.isOn(settings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Animations")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                animationOptions.forEach { option ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.width(16.dp))
                        OvershootSwitch(
                            checked = option.isOn(settings),
                            onCheckedChange = { onSettingsChanged(option.set(settings, it)) }
                        )
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text(t("Done")) } },
        dismissButton = {
            TextButton(onClick = {
                onSettingsChanged(animationOptions.fold(settings) { s, o -> o.set(s, !anyOn) })
            }) { Text(if (anyOn) "Turn all off" else "Turn all on") }
        }
    )
}
