package com.kishore.kotatsu

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalCoverSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalCoverVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The Home card that was clicked. A title can appear in several Home sections, so only that one flies. */
var homeFlightSlot by mutableStateOf<String?>(null)

fun coverFlightKey(slot: String?, url: String?): String? =
    if (slot == null || url.isNullOrBlank()) url else "$slot|$url"

/** Lets covers with the same key glide into each other when the screen changes. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.coverFlight(key: String?): Modifier {
    val shared = LocalCoverSharedScope.current ?: return this
    val visibility = LocalCoverVisibilityScope.current ?: return this
    if (key.isNullOrBlank() || !LocalAnimations.current.animCoverFlight) return this
    return with(shared) {
        this@coverFlight.sharedElement(
            sharedContentState = rememberSharedContentState(key = "cover:$key"),
            animatedVisibilityScope = visibility,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(8.dp))
        )
    }
}
